package com.intrus.minigame.coffres;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.coffres.CoffresRules.Content;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Les coffres de mémoire (document : « Épreuve 8 »). Le contenu des coffres flotte 3 s, puis chacun a une minute pour
 * en déverrouiller autant qu'il veut (2,5 s immobile par coffre) : +1 par pomme, −5 pour de la chair putréfiée.
 * L'intrus entend une note plus aiguë quand il vise un coffre plus riche. Le classement suit le total de points.
 *
 * <p>Du Java pur : le monde passe par {@link CoffresField}, le temps par le {@link Ticker} du contexte.
 */
public final class CoffresGame implements MiniGame {

    /** Un déverrouillage en cours. */
    private static final class Unlock {
        final int chest;
        Ticker.Handle handle;

        Unlock(int chest) {
            this.chest = chest;
        }
    }

    private final CoffresField field;
    private final GameDisplay display;
    private final Random random;

    private MiniGameContext ctx;
    private List<Content> contents = List.of();
    private boolean[] taken = new boolean[0];
    private final Set<UUID> players = new LinkedHashSet<>();
    private final Map<UUID, Integer> scores = new LinkedHashMap<>();
    private final Map<UUID, Unlock> unlocking = new HashMap<>();
    private final Map<UUID, Integer> lastAim = new HashMap<>();
    private final List<Ticker.Handle> handles = new ArrayList<>();
    private Ticker.Handle poll;
    private boolean playing;
    private boolean timeUp;
    private boolean over;

    public CoffresGame(CoffresField field, GameDisplay display, Random random) {
        this.field = field;
        this.display = display;
        this.random = random;
    }

    /** Arrivée : les joueurs sont protégés dès les règles (la partie les a déjà placés sur les spawns). */
    @Override
    public void prepare(MiniGameContext context) {
        this.ctx = context;
        if (field.available() > 0) {
            field.prepare(new ArrayList<>(context.participants()));
        }
    }

    @Override
    public void start(MiniGameContext context) {
        this.ctx = context;
        players.addAll(context.participants());
        players.forEach(id -> scores.put(id, 0));
        int count = CoffresRules.chestCount(players.size(), field.available());
        if (count <= 0 || players.isEmpty()) {
            env().broadcast(MessageKind.ERROR, "Les coffres de mémoire : aucun coffre posé (/intrus verifier), l'épreuve est annulée.");
            finish(List.of(new ArrayList<>(players)), "");
            return;
        }
        contents = CoffresRules.draw(count, random);
        taken = new boolean[count];
        field.prepare(new ArrayList<>(players));
        int usable = field.load(contents);
        if (usable <= 0) {
            env().broadcast(MessageKind.ERROR, "Les coffres de mémoire : aucun coffre utilisable (/intrus verifier), l'épreuve est annulée.");
            finish(List.of(new ArrayList<>(players)), "");
            return;
        }
        contents = contents.subList(0, usable);
        taken = new boolean[usable];
        field.onChestClick(this::onClick);
        if (!context.intrus().isEmpty()) {
            display.actionBar(context.intrus(), MessageKind.ROLE, "Ton pouvoir : vise un coffre, la note monte avec le nombre de pommes");
        }
        display.title(audience(), MessageKind.RULES, "Mémorise les coffres", "Ils se referment dans " + CoffresRules.seconds(CoffresRules.MEMORIZE_TICKS) + " secondes");
        display.sound(audience(), Sounds.BONBLOC_ANNOUNCE);
        field.showAll();
        later(CoffresRules.MEMORIZE_TICKS, this::beginPlay);
    }

    @Override
    public void stop() {
        over = true;
        cancelAll();
        field.cleanup();
        unlocking.clear();
        display.clearCountdown();
    }

    // ------------------------------------------------------------- le jeu

    private void beginPlay() {
        field.hideAll();
        playing = true;
        display.title(audience(), MessageKind.INFO, "Ouvre les coffres", "Un clic droit, puis reste immobile " + CoffresRules.seconds(CoffresRules.UNLOCK_TICKS) + " s");
        display.countdown(audience(), MessageKind.COUNTDOWN, "Temps restant", CoffresRules.PLAY_TICKS);
        for (int s = 10; s >= 1; s--) {
            int seconds = s;
            later(CoffresRules.PLAY_TICKS - seconds * 20L, () -> display.sound(audience(), Sounds.voice(seconds)));
        }
        later(CoffresRules.PLAY_TICKS, this::timeUp);
        startPolling();
    }

    private void onClick(UUID id, int chest) {
        if (over || !playing || timeUp || !players.contains(id) || unlocking.containsKey(id)) {
            return;
        }
        if (chest < 0 || chest >= contents.size()) {
            return;
        }
        if (taken[chest]) {
            display.actionBar(List.of(id), MessageKind.ALERT, "Ce coffre est déjà pris");
            return;
        }
        taken[chest] = true; // réservé : personne d'autre ne peut le cliquer
        Unlock unlock = new Unlock(chest);
        unlocking.put(id, unlock);
        field.freeze(id);
        display.sound(List.of(id), Sounds.COFFRES_UNLOCK);
        display.actionBar(List.of(id), MessageKind.INFO, "Crochetage " + CoffresRules.bar(0, steps()));
        scheduleStep(id, unlock, 0);
    }

    private static int steps() {
        return (int) (CoffresRules.UNLOCK_TICKS / CoffresRules.UNLOCK_STEP_TICKS);
    }

    private void scheduleStep(UUID id, Unlock unlock, int done) {
        unlock.handle = ctx.ticker().schedule(CoffresRules.UNLOCK_STEP_TICKS, () -> {
            if (over || unlocking.get(id) != unlock) {
                return;
            }
            int next = done + 1;
            if (next >= steps()) {
                complete(id, unlock);
            } else {
                display.actionBar(List.of(id), MessageKind.INFO, "Crochetage " + CoffresRules.bar(next, steps()));
                scheduleStep(id, unlock, next);
            }
        });
    }

    private void complete(UUID id, Unlock unlock) {
        unlocking.remove(id);
        field.unfreeze(id);
        Content content = contents.get(unlock.chest);
        field.reveal(unlock.chest);
        scores.merge(id, content.points(), Integer::sum);
        if (content.rotten()) {
            display.sound(List.of(id), Sounds.COFFRES_LOSS);
            display.actionBar(List.of(id), MessageKind.LOSS, "Chair putréfiée : " + CoffresRules.ROTTEN_POINTS + " points (total " + scores.get(id) + ")");
        } else {
            display.sound(List.of(id), Sounds.COFFRES_GAIN);
            display.actionBar(List.of(id), MessageKind.SUCCESS,
                    "+" + content.apples() + (content.apples() > 1 ? " pommes" : " pomme") + " (total " + scores.get(id) + ")");
        }
        if (timeUp && unlocking.isEmpty()) {
            endGame();
        }
    }

    /** Fin de la minute : plus aucun déverrouillage ne commence, ceux en cours vont jusqu'au bout. */
    private void timeUp() {
        timeUp = true;
        display.clearCountdown();
        display.title(audience(), MessageKind.ALERT, "Temps écoulé", "");
        if (unlocking.isEmpty()) {
            endGame();
        }
    }

    // ------------------------------------------------- sondage : visée, départs

    private void startPolling() {
        if (poll != null) {
            poll.cancel();
        }
        poll = ctx.ticker().schedule(CoffresRules.POLL_TICKS, () -> {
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
        for (UUID id : new ArrayList<>(unlocking.keySet())) {
            if (!online.contains(id)) {
                Unlock unlock = unlocking.remove(id);
                if (unlock.handle != null) {
                    unlock.handle.cancel();
                }
                taken[unlock.chest] = false; // le déverrouillage n'a pas abouti : le coffre est libre
                field.release(id);
            }
        }
        field.hold();
        if (timeUp && unlocking.isEmpty()) {
            endGame();
            return;
        }
        for (UUID id : ctx.intrus()) {
            if (!online.contains(id) || !players.contains(id)) {
                continue;
            }
            int chest = field.aimedChest(id, CoffresRules.HINT_RANGE);
            Integer last = lastAim.put(id, chest);
            if (chest >= 0 && (last == null || last != chest) && !taken[chest]) {
                int apples = contents.get(chest).apples();
                if (apples > 0) {
                    field.playHint(id, apples); // la chair putréfiée ne fait aucun son
                }
            }
        }
    }

    // --------------------------------------------------------------- fin

    private void endGame() {
        if (over) {
            return;
        }
        playing = false;
        Map<Integer, List<UUID>> byScore = new java.util.TreeMap<>(java.util.Comparator.reverseOrder());
        for (UUID id : players) {
            byScore.computeIfAbsent(scores.getOrDefault(id, 0), k -> new ArrayList<>()).add(id);
        }
        List<List<UUID>> groups = new ArrayList<>(byScore.values());
        for (UUID id : players) {
            env().send(id, MessageKind.RESULT, "Ton total : " + scores.getOrDefault(id, 0) + " points");
        }
        display.sound(audience(), Sounds.END_SFX);
        display.sound(audience(), Sounds.END_VOICE);
        List<UUID> winners = groups.isEmpty() ? List.of() : groups.get(0);
        int best = byScore.isEmpty() ? 0 : byScore.keySet().iterator().next();
        String names = winners.stream().map(env()::name).collect(Collectors.joining(", ")) + " (" + best + ")";
        finish(groups, winners.isEmpty() ? "" : names);
    }

    /** Rend le classement après une pause sur le titre de fin. */
    private void finish(List<List<UUID>> groups, String names) {
        over = true;
        cancelAll();
        display.clearCountdown();
        if (!names.isEmpty()) {
            display.title(audience(), MessageKind.RESULT, "Meilleur :", names);
        }
        ctx.ticker().schedule(names.isEmpty() ? 0 : CoffresRules.END_TITLE_TICKS, () -> ctx.finish(groups));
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
        unlocking.values().forEach(u -> {
            if (u.handle != null) {
                u.handle.cancel();
            }
        });
        if (poll != null) {
            poll.cancel();
            poll = null;
        }
    }
}
