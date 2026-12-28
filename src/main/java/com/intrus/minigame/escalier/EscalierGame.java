package com.intrus.minigame.escalier;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.escalier.EscalierField.Tag;
import com.intrus.minigame.escalier.EscalierRules.Outcome;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * L'escalier de la minorité (document : « Épreuve 3 »). À chaque tour chacun choisit en secret 1, 3 ou 5 ; seul le
 * groupe le moins nombreux avance, de la valeur choisie ; le premier en haut des 20 marches gagne. L'intrus voit les
 * comptes en direct et garde une seconde de plus, cachée par le « Dépouillement… » que tout le monde voit.
 *
 * <p>Du Java pur : le monde passe par {@link EscalierField}, le temps par le {@link Ticker} du contexte.
 */
public final class EscalierGame implements MiniGame {

    private enum Phase { IDLE, CHOOSING, COUNTING, REVEALING }

    private final EscalierField field;
    private final GameDisplay display;

    private MiniGameContext ctx;
    private Phase phase = Phase.IDLE;
    private final List<UUID> players = new ArrayList<>();
    private final Set<UUID> active = new LinkedHashSet<>();
    private final Map<UUID, Integer> steps = new LinkedHashMap<>();
    private final Map<UUID, Integer> choices = new HashMap<>();
    private final List<Ticker.Handle> handles = new ArrayList<>();
    private Ticker.Handle poll;
    private int round;
    private boolean over;

    public EscalierGame(EscalierField field, GameDisplay display) {
        this.field = field;
        this.display = display;
    }

    /** Arrivée : les joueurs sont protégés dès les règles (la partie les a déjà placés sur les spawns). */
    @Override
    public void prepare(MiniGameContext context) {
        this.ctx = context;
        field.prepare(new ArrayList<>(context.participants()));
        field.night();
    }

    @Override
    public void start(MiniGameContext context) {
        this.ctx = context;
        players.addAll(context.participants());
        active.addAll(players);
        players.forEach(id -> steps.put(id, 0));
        if (players.isEmpty()) {
            finish(List.of(), "");
            return;
        }
        if (field.capacity() < players.size()) {
            String why = field.problem();
            if (why == null) {
                why = "le mur ne porte que " + field.capacity() + " colonnes pour " + players.size() + " joueurs";
            }
            env().broadcast(MessageKind.ERROR, "L'escalier de la minorité : " + why + " (/intrus verifier), l'épreuve est annulée.");
            finish(List.of(new ArrayList<>(players)), "");
            return;
        }
        field.prepare(new ArrayList<>(players));
        field.build(new ArrayList<>(players));
        field.onChoice(this::onChoice);
        for (int i = 0; i < players.size(); i++) {
            env().send(players.get(i), MessageKind.INFO, "Ta couleur : " + EscalierRules.hue(i).name());
        }
        if (!context.intrus().isEmpty()) {
            display.actionBar(context.intrus(), MessageKind.ROLE, "Ton pouvoir : tu vois les choix des autres et tu as 1 s de plus");
        }
        later(EscalierRules.FIRST_ROUND_TICKS, this::beginRound);
        startPolling();
    }

    @Override
    public void stop() {
        over = true;
        cancelAll();
        field.cleanup();
        display.clearCountdown();
    }

    // -------------------------------------------------------------- un tour

    private void beginRound() {
        if (active.isEmpty()) {
            endGame();
            return;
        }
        round++;
        choices.clear();
        phase = Phase.CHOOSING;
        List<UUID> list = new ArrayList<>(active);
        field.giveChoices(list);
        list.forEach(id -> field.tag(id, Tag.WAITING));
        display.title(audience(), MessageKind.INFO, "Tour " + round, "Choisis : 1, 3 ou 5");
        display.sound(audience(), Sounds.BONBLOC_ANNOUNCE);
        display.countdown(audience(), MessageKind.COUNTDOWN, "Choisis", EscalierRules.CHOICE_TICKS);
        for (int s = 3; s >= 1; s--) {
            int seconds = s;
            later(EscalierRules.CHOICE_TICKS - seconds * 20L, () -> display.sound(audience(), Sounds.voice(seconds)));
        }
        later(EscalierRules.CHOICE_TICKS, this::endChoosing);
        refreshIntrus();
    }

    private void onChoice(UUID id, int value) {
        if (over || !active.contains(id) || !EscalierRules.CHOICES.contains(value)) {
            return;
        }
        boolean intrusBonus = phase == Phase.COUNTING && ctx.intrus().contains(id);
        if (phase != Phase.CHOOSING && !intrusBonus) {
            return;
        }
        Integer previous = choices.put(id, value);
        if (previous != null && previous == value) {
            return;
        }
        field.tag(id, Tag.CHOSEN);
        display.actionBar(List.of(id), MessageKind.INFO, "Ton choix : " + value);
        display.sound(List.of(id), Sounds.VOTE_CAST);
        refreshIntrus();
    }

    /** Fin du chrono : les choix des autres sont verrouillés, l'intrus a encore la seconde du « Dépouillement… ». */
    private void endChoosing() {
        phase = Phase.COUNTING;
        display.clearCountdown();
        List<UUID> locked = active.stream().filter(id -> !ctx.intrus().contains(id)).collect(Collectors.toList());
        field.clearChoices(locked);
        display.countdown(audience(), MessageKind.ALERT, "Dépouillement…", EscalierRules.COUNT_TICKS);
        display.sound(audience(), Sounds.ESCALIER_DRUMROLL);
        for (long t = 2; t < EscalierRules.COUNT_TICKS; t += 2) {
            later(t, () -> display.sound(audience(), Sounds.ESCALIER_DRUMROLL));
        }
        later(EscalierRules.COUNT_TICKS, this::reveal);
    }

    private void reveal() {
        phase = Phase.REVEALING;
        display.clearCountdown();
        field.clearChoices(new ArrayList<>(active));
        choices.keySet().retainAll(active);
        Outcome outcome = EscalierRules.resolve(choices.values());
        for (UUID id : active) {
            Integer value = choices.get(id);
            if (value == null) {
                field.tag(id, Tag.MISSED);
            } else {
                field.showValue(id, value);
            }
        }
        String counts = EscalierRules.countsLine(outcome.counts());
        String detail = counts;
        Map<UUID, Integer> gains = new LinkedHashMap<>();
        for (UUID id : active) {
            Integer value = choices.get(id);
            if (value != null && outcome.advancing().contains(value)) {
                gains.put(id, Math.min(value, EscalierRules.STEPS_TO_WIN - steps.get(id)));
            }
        }
        for (UUID id : active) {
            if (outcome.reason() == EscalierRules.Reason.ALL_EQUAL || outcome.reason() == EscalierRules.Reason.SAME) {
                display.title(List.of(id), MessageKind.ALERT, "Égalité : personne n'avance", detail);
            } else if (gains.containsKey(id)) {
                display.title(List.of(id), MessageKind.SUCCESS, "+" + EscalierRules.stepsLabel(gains.get(id)), detail);
            } else {
                display.title(List.of(id), MessageKind.INFO, "Pas cette fois", detail);
            }
        }
        for (UUID id : audience()) {
            env().send(id, MessageKind.INFO, "Tour " + round + " : " + counts);
        }
        String verdict;
        if (outcome.reason() == EscalierRules.Reason.NO_CHOICE) {
            verdict = "→ personne n'a choisi, personne n'avance.";
        } else if (outcome.nobody()) {
            verdict = "→ égalité, personne n'avance.";
        } else if (outcome.advancing().size() == 1) {
            verdict = "→ le groupe " + outcome.advancing().iterator().next() + " avance !";
        } else {
            verdict = "→ les groupes " + outcome.advancing().stream().map(String::valueOf).collect(Collectors.joining(" et ")) + " avancent !";
        }
        for (UUID id : audience()) {
            env().send(id, MessageKind.INFO, verdict);
        }
        later(EscalierRules.REVEAL_PAUSE_TICKS, () -> climb(gains));
    }

    // ------------------------------------------------------------- la montée

    /** Les colonnes se remplissent case par case, puis les nouvelles cases clignotent. */
    private void climb(Map<UUID, Integer> gains) {
        Map<UUID, Integer> from = new HashMap<>();
        Map<UUID, Integer> to = new HashMap<>();
        int maxGain = 0;
        for (Map.Entry<UUID, Integer> e : gains.entrySet()) {
            int old = steps.get(e.getKey());
            int now = EscalierRules.climb(old, e.getValue());
            if (now <= old) {
                continue;
            }
            from.put(e.getKey(), old);
            to.put(e.getKey(), now);
            steps.put(e.getKey(), now);
            maxGain = Math.max(maxGain, now - old);
        }
        if (to.isEmpty()) {
            later(EscalierRules.NEXT_ROUND_TICKS, this::afterRound);
            return;
        }
        for (int k = 1; k <= maxGain; k++) {
            int step = k;
            later((k - 1) * EscalierRules.FILL_STEP_TICKS, () -> {
                Set<Integer> rows = new java.util.TreeSet<>();
                for (UUID id : to.keySet()) {
                    int row = from.get(id) + step;
                    if (row <= to.get(id)) {
                        field.paint(id, row, row, false);
                        rows.add(row);
                        if (step == 1) {
                            field.headPop(id, true);
                        }
                    }
                }
                rows.forEach(field::note);
            });
        }
        long flashStart = maxGain * EscalierRules.FILL_STEP_TICKS;
        for (int c = 0; c < EscalierRules.FLASH_CYCLES; c++) {
            long at = flashStart + c * 2 * EscalierRules.FLASH_STEP_TICKS;
            later(at, () -> to.forEach((id, now) -> field.paint(id, from.get(id) + 1, now, true)));
            later(at + EscalierRules.FLASH_STEP_TICKS, () -> to.forEach((id, now) -> field.paint(id, from.get(id) + 1, now, false)));
        }
        long end = flashStart + EscalierRules.FLASH_CYCLES * 2 * EscalierRules.FLASH_STEP_TICKS;
        later(end + EscalierRules.HEAD_POP_TICKS, () -> {
            to.keySet().forEach(id -> field.headPop(id, false));
            afterRound();
        });
    }

    private void afterRound() {
        phase = Phase.IDLE;
        List<UUID> top = players.stream().filter(id -> steps.getOrDefault(id, 0) >= EscalierRules.STEPS_TO_WIN).collect(Collectors.toList());
        if (!top.isEmpty()) {
            summit(top);
            return;
        }
        if (round >= EscalierRules.MAX_ROUNDS || active.isEmpty()) {
            endGame();
            return;
        }
        later(0, this::beginRound);
    }

    private void summit(List<UUID> top) {
        String names = top.stream().map(env()::name).collect(Collectors.joining(" et "));
        display.sound(audience(), Sounds.END_SFX);
        display.sound(audience(), Sounds.END_VOICE);
        top.forEach(field::fireworks);
        for (UUID id : audience()) {
            env().send(id, MessageKind.RESULT, names + (top.size() > 1 ? " atteignent le sommet !" : " atteint le sommet !"));
        }
        finishRanking(names + (top.size() > 1 ? " atteignent" : " atteint"), "le sommet !");
    }

    // -------------------------------------------- intrus, déconnexions

    private void refreshIntrus() {
        if (phase != Phase.CHOOSING && phase != Phase.COUNTING) {
            return;
        }
        List<UUID> seers = ctx.intrus().stream().filter(active::contains).collect(Collectors.toList());
        if (seers.isEmpty()) {
            return;
        }
        display.actionBar(seers, MessageKind.ROLE, EscalierRules.countsLine(EscalierRules.resolve(choices.values()).counts()));
    }

    private void startPolling() {
        if (poll != null) {
            poll.cancel();
        }
        poll = ctx.ticker().schedule(EscalierRules.POLL_TICKS, () -> {
            if (over) {
                return;
            }
            pollOnce();
            if (!over) {
                startPolling();
            }
        });
    }

    private void pollOnce() {
        Set<UUID> online = new LinkedHashSet<>(env().onlinePlayers());
        for (UUID id : new ArrayList<>(active)) {
            if (!online.contains(id)) {
                active.remove(id);
                choices.remove(id);
                field.release(id);
            }
        }
        if (active.isEmpty()) {
            endGame();
            return;
        }
        refreshIntrus();
    }

    // --------------------------------------------------------------- fin

    /** Fin sans sommet (plus personne, ou garde-fou) : classement au nombre de marches. */
    private void endGame() {
        if (over) {
            return;
        }
        for (UUID id : audience()) {
            env().send(id, MessageKind.RESULT, "Tu es monté de " + EscalierRules.stepsLabel(steps.getOrDefault(id, 0)) + ".");
        }
        display.sound(audience(), Sounds.END_SFX);
        display.sound(audience(), Sounds.END_VOICE);
        finishRanking("Fin de l'épreuve", "");
    }

    private void finishRanking(String title, String subtitle) {
        Map<Integer, List<UUID>> bySteps = new TreeMap<>(Comparator.reverseOrder());
        for (UUID id : players) {
            bySteps.computeIfAbsent(steps.getOrDefault(id, 0), k -> new ArrayList<>()).add(id);
        }
        finish(new ArrayList<>(bySteps.values()), title, subtitle);
    }

    private void finish(List<List<UUID>> groups, String names) {
        finish(groups, names, "");
    }

    private void finish(List<List<UUID>> groups, String title, String subtitle) {
        over = true;
        cancelAll();
        display.clearCountdown();
        if (!title.isEmpty()) {
            display.title(audience(), MessageKind.RESULT, title, subtitle);
        }
        ctx.ticker().schedule(title.isEmpty() ? 0 : EscalierRules.END_TITLE_TICKS, () -> ctx.finish(groups));
    }

    // ------------------------------------------------------------- outils

    private GameEnvironment env() {
        return ctx.environment();
    }

    private List<UUID> audience() {
        return env().onlinePlayers();
    }

    private void later(long ticks, Runnable task) {
        handles.add(ctx.ticker().schedule(ticks, () -> {
            if (!over) {
                task.run();
            }
        }));
    }

    private void cancelAll() {
        handles.forEach(Ticker.Handle::cancel);
        handles.clear();
        if (poll != null) {
            poll.cancel();
            poll = null;
        }
    }
}
