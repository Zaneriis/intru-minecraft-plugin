package com.intrus.minigame.chrono;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Chrono caché (document : « Épreuve 4 »). Un objectif de temps est annoncé (10,0 à 20,0 s), un chrono part de 0 et
 * disparaît à 5 s ; chaque joueur arrête son chrono (objet en main, son mannequin abaisse son levier) quand il pense avoir atteint l'objectif. Trois
 * manches ; le classement suit la somme des écarts absolus. L'intrus entend un tic-tac à chaque seconde pleine.
 *
 * <p>Du Java pur : le monde passe par {@link ChronoField}, le temps par le {@link Ticker} du contexte. Les temps se
 * mesurent en millisecondes réelles ({@link ChronoField#currentMillis()}), l'appui étant daté à sa réception ; les
 * écarts sont arrondis au centième, comme à l'affichage. Seuls les délais du déroulé passent par les ticks.
 */
public final class ChronoGame implements MiniGame, ChronoField.Events {

    private final ChronoField field;
    private final GameDisplay display;
    private final Random random;

    private MiniGameContext ctx;
    private List<UUID> players = new ArrayList<>();
    private final Map<UUID, Long> totals = new LinkedHashMap<>();
    /** Appuis de la manche en cours : joueur → temps écoulé (ms) à l'appui. */
    private final Map<UUID, Long> pressed = new LinkedHashMap<>();
    private final List<Ticker.Handle> handles = new ArrayList<>();
    /** Le prochain tick programmé (un seul à la fois). */
    private Ticker.Handle tickHandle;
    /** Joueurs qui ont manqué au moins une manche (aucun appui). */
    private final Set<UUID> missed = new HashSet<>();
    /** La fin anticipée de la manche (tout le monde a appuyé) est déjà programmée. */
    private boolean endScheduled;

    private int round;
    private int target;
    private long startTick;
    private long startMillis;
    private long nextSecond;
    private boolean hidden;
    private boolean running;
    private boolean over;
    private boolean finished;

    public ChronoGame(ChronoField field, GameDisplay display, Random random) {
        this.field = field;
        this.display = display;
        this.random = random;
    }

    @Override
    public void prepare(MiniGameContext context) {
        this.ctx = context;
        field.listen(this);
        field.equip(new ArrayList<>(context.participants()));
        if (!context.intrus().isEmpty()) {
            display.actionBar(context.intrus(), MessageKind.ROLE, "Ton pouvoir : tu entends un tic-tac à chaque seconde");
        }
    }

    @Override
    public void start(MiniGameContext context) {
        this.ctx = context;
        field.listen(this);
        players = new ArrayList<>(context.participants());
        players.forEach(id -> totals.put(id, 0L));
        if (!field.usable()) {
            env().broadcast(MessageKind.ERROR, "Chrono caché : la cage, les pupitres, les leviers ou les affichages (objectif, chrono) ne sont pas posés (/intrus verifier), l'épreuve est annulée.");
            finish(ranking());
            return;
        }
        field.arm();
        beginRound(1);
    }

    @Override
    public void stop() {
        over = true;
        running = false;
        cancelAll();
        if (ctx != null) {
            display.clearCountdown();
            display.actionBar(env().onlinePlayers(), "");
        }
        field.cleanup();
    }

    // ------------------------------------------------------------ les manches

    private void beginRound(int n) {
        round = n;
        running = false;
        pressed.clear();
        endScheduled = false;
        target = ChronoRules.randomTarget(random);
        display.clearCountdown();
        field.clearGaps();
        field.resetPresses();
        field.setPanel("Objectif : " + ChronoRules.seconds(target), "");
        display.title(audience(), MessageKind.INFO, ChronoRules.seconds(target), "Manche " + n + "/" + ChronoRules.ROUNDS + " – Objectif");
        int r = n;
        later(ChronoRules.ANNOUNCE_TICKS, () -> count(r, 3));
    }

    private void count(int r, int n) {
        if (r != round) {
            return;
        }
        display.title(audience(), MessageKind.COUNTDOWN, String.valueOf(n), "");
        display.sound(audience(), Sounds.voice(n));
        later(ChronoRules.COUNT_STEP_TICKS, () -> {
            if (n > 1) {
                count(r, n - 1);
            } else {
                go(r);
            }
        });
    }

    private void go(int r) {
        if (r != round) {
            return;
        }
        running = true;
        hidden = false;
        nextSecond = 0;
        startTick = field.currentTick();
        startMillis = field.currentMillis();
        display.title(audience(), MessageKind.SUCCESS, "Go !", "");
        later(ChronoRules.timeoutTicks(target), () -> endRound(r));
        tick(r);
    }

    /** À chaque tick de la manche : chrono (visible puis caché), sons des secondes, tic-tac de l'intrus. */
    private void tick(int r) {
        if (!running || r != round || over) {
            return;
        }
        long elapsed = Math.max(0, field.currentTick() - startTick);
        while (nextSecond * 20 <= elapsed) {
            long at = nextSecond * 20;
            nextSecond++;
            if (at < ChronoRules.HIDE_TICKS) {
                display.sound(audience(), Sounds.CHRONO_SECOND);
            }
            if (!ctx.intrus().isEmpty()) {
                display.sound(ctx.intrus(), Sounds.CHRONO_TICK);
            }
        }
        if (!hidden && elapsed >= ChronoRules.HIDE_TICKS) {
            hidden = true;
            display.sound(audience(), Sounds.CHRONO_HIDDEN);
        }
        String shown = hidden ? "???" : ChronoRules.secondsMillis(Math.max(0, field.currentMillis() - startMillis));
        field.setPanel("Objectif : " + ChronoRules.seconds(target), shown);
        List<UUID> waiting = new ArrayList<>(audience());
        waiting.removeAll(pressed.keySet());
        display.actionBar(waiting, MessageKind.INFO, shown);
        display.actionBar(new ArrayList<>(pressed.keySet()), MessageKind.SUCCESS, "Appuyé !");
        scheduleEarlyEnd(r);
        tickHandle = ctx.ticker().schedule(1, () -> tick(r));
    }

    @Override
    public void press(UUID player) {
        if (over || !running || !totals.containsKey(player) || pressed.containsKey(player)) {
            return; // avant le « Go », hors manche, ou déjà appuyé : le temps enregistré ne change plus
        }
        pressed.put(player, Math.max(0, field.currentMillis() - startMillis));
        field.showPress(player);
        display.sound(List.of(player), Sounds.CHRONO_PRESS);
        display.actionBar(List.of(player), MessageKind.SUCCESS, "Appuyé !");
        scheduleEarlyEnd(round);
    }

    /** Termine la manche 10 ticks après le dernier appui des joueurs encore connectés (aussi quand le dernier retardataire part). */
    private void scheduleEarlyEnd(int r) {
        if (endScheduled || !running || over || pressed.isEmpty() || !allPressed()) {
            return;
        }
        endScheduled = true;
        later(10, () -> endRound(r));
    }

    private boolean allPressed() {
        List<UUID> online = env().onlinePlayers();
        for (UUID id : players) {
            if (online.contains(id) && !pressed.containsKey(id)) {
                return false;
            }
        }
        return true;
    }

    private void endRound(int r) {
        if (!running || r != round || over) {
            return;
        }
        running = false;
        List<UUID> byGap = new ArrayList<>(players);
        Map<UUID, Long> gaps = new LinkedHashMap<>();
        for (UUID id : players) {
            Long at = pressed.get(id);
            long gap = at == null ? ChronoRules.NO_PRESS_GAP_MS : ChronoRules.gapMillis(at, target);
            if (at == null) {
                missed.add(id);
            }
            gaps.put(id, gap);
            totals.merge(id, gap, Long::sum);
        }
        byGap.sort(Comparator.comparingLong(gaps::get));
        display.actionBar(audience(), "");
        Map<UUID, String> labels = new LinkedHashMap<>();
        for (UUID id : players) {
            Long at = pressed.get(id);
            if (at == null) {
                display.title(List.of(id), MessageKind.LOSS, "Trop tard !", "Tu n'as pas appuyé");
                env().send(id, MessageKind.LOSS, "Tu n'as pas appuyé à temps.");
            } else {
                display.title(List.of(id), ChronoRules.secondsMillis(at), "Écart : " + ChronoRules.secondsMillis(gaps.get(id)));
                env().send(id, MessageKind.INFO, "Ton temps : " + ChronoRules.secondsMillis(at) + " (" + ChronoRules.signedMillis(at - target * ChronoRules.TICK_MS) + ")");
                labels.put(id, ChronoRules.secondsMillis(at) + "\n" + ChronoRules.signedMillis(at - target * ChronoRules.TICK_MS));
            }
        }
        env().broadcast(MessageKind.RESULT, "Manche " + round + "/" + ChronoRules.ROUNDS + " – objectif " + ChronoRules.seconds(target) + " :");
        for (UUID id : byGap) {
            Long at = pressed.get(id);
            env().broadcast(MessageKind.RESULT, env().name(id) + " : "
                    + (at == null ? "pas appuyé" : ChronoRules.secondsMillis(at) + " (" + ChronoRules.signedMillis(at - target * ChronoRules.TICK_MS) + ")"));
        }
        field.showGaps(labels);
        field.setPanel("Objectif : " + ChronoRules.seconds(target), "Résultats");
        if (round < ChronoRules.ROUNDS) {
            display.countdown(audience(), MessageKind.INFO, "Manche " + (round + 1) + "/" + ChronoRules.ROUNDS, ChronoRules.RESULT_PAUSE_TICKS);
            int next = round + 1;
            later(ChronoRules.RESULT_PAUSE_TICKS, () -> beginRound(next));
        } else {
            later(ChronoRules.LAST_RESULT_PAUSE_TICKS, this::endGame);
        }
    }

    // ------------------------------------------------------ classement, fin

    /** Classement par somme d'écarts croissante ; égalité de somme = ex æquo. */
    private List<List<UUID>> ranking() {
        Map<Long, List<UUID>> byTotal = new TreeMap<>();
        for (UUID id : players) {
            byTotal.computeIfAbsent(totals.getOrDefault(id, 0L), k -> new ArrayList<>()).add(id);
        }
        return new ArrayList<>(byTotal.values());
    }

    private String totalText(UUID id) {
        long total = totals.getOrDefault(id, 0L);
        return missed.contains(id) ? "au moins une manche sans appui" : "écart total " + ChronoRules.secondsMillis(total);
    }

    private void endGame() {
        if (over) {
            return;
        }
        display.clearCountdown();
        field.clearGaps();
        display.sound(audience(), Sounds.END_SFX);
        display.sound(audience(), Sounds.END_VOICE);
        for (UUID id : players) {
            display.title(List.of(id), "Fin !", totalText(id));
        }
        List<List<UUID>> groups = ranking();
        int place = 1;
        for (List<UUID> group : groups) {
            String names = String.join(", ", group.stream().map(env()::name).toList());
            env().broadcast(MessageKind.RESULT, ChronoRules.ordinal(place) + " : " + names + " (" + totalText(group.get(0)) + ")");
            place += group.size();
        }
        finish(groups);
    }

    private void finish(List<List<UUID>> groups) {
        if (finished) {
            return;
        }
        finished = true;
        over = true;
        running = false;
        cancelAll();
        ctx.ticker().schedule(ChronoRules.END_TITLE_TICKS, () -> ctx.finish(groups));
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
        if (tickHandle != null) {
            tickHandle.cancel();
            tickHandle = null;
        }
    }
}
