package com.intrus.minigame.woolbow;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Woolbow, repris du Woolbow de Celestia en individuel (document : « Épreuve 2 »). Des ballons de couleur apparaissent dans
 * une zone, les joueurs les éclatent à l'arc : une bonne couleur rapporte des points au tireur, un malus en retire à tous
 * les autres joueurs. Trois manches, multiplicateurs ×1, ×2 et ×3. L'intrus voit chaque ballon 0,5 s avant son
 * apparition. Le classement suit le total des trois manches.
 *
 * <p>Du Java pur : le monde passe par {@link WoolbowField}, le temps par le {@link Ticker} du contexte.
 */
public final class WoolbowGame implements MiniGame, WoolbowField.Events {

    private final WoolbowField field;
    private final GameDisplay display;
    private final Random random;

    private MiniGameContext ctx;
    private List<UUID> players = new ArrayList<>();
    private final Map<UUID, Integer> totals = new LinkedHashMap<>();
    /** Les ballons en l'air (identifiant du monde → couleur). */
    private final Map<Integer, WoolbowColor> active = new HashMap<>();
    /** Les ballons prévus (visibles de l'intrus seul), pas encore apparus. */
    private final Map<Integer, WoolbowColor> pending = new HashMap<>();
    private final List<Ticker.Handle> handles = new ArrayList<>();
    private final List<Ticker.Handle> roundHandles = new ArrayList<>();
    private int round;
    private boolean roundActive;
    private boolean over;
    private boolean finished;

    public WoolbowGame(WoolbowField field, GameDisplay display, Random random) {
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
            display.actionBar(context.intrus(), MessageKind.ROLE, "Ton pouvoir : tu vois chaque ballon 0,5 s avant son apparition");
        }
    }

    @Override
    public void start(MiniGameContext context) {
        this.ctx = context;
        field.listen(this);
        players = new ArrayList<>(context.participants());
        players.forEach(id -> totals.put(id, 0));
        if (!field.hasZone()) {
            env().broadcast(MessageKind.ERROR, "Woolbow : la zone des ballons n'est pas posée (/intrus verifier), l'épreuve est annulée.");
            finish(ranking());
            return;
        }
        beginRound();
    }

    @Override
    public void stop() {
        over = true;
        cancelAll();
        field.setShooting(false);
        field.cleanup();
        if (ctx != null) {
            display.clearCountdown();
            display.actionBar(env().onlinePlayers(), "");
        }
    }

    // ------------------------------------------------------------- manches

    private void beginRound() {
        if (over) {
            return;
        }
        round++;
        roundActive = true;
        if (round > 1) {
            ctx.startMusic(); // la musique repart au début de chaque manche (la 1re démarre au « Go »)
        }
        int mult = WoolbowRules.multiplier(round);
        display.title(audience(), MessageKind.INFO, "Manche " + round + "/" + WoolbowRules.ROUNDS, "Points ×" + mult);
        display.countdown(audience(), MessageKind.COUNTDOWN, "Manche " + round + "/" + WoolbowRules.ROUNDS, WoolbowRules.ROUND_TICKS);
        field.setShooting(true);
        refreshBars();
        keepBars();
        int initial = WoolbowRules.initialBalloons(players.size());
        for (int i = 0; i < initial; i++) {
            launch();
        }
        spawnLoop();
        roundLater(WoolbowRules.ROUND_TICKS, this::endRound);
    }

    private void spawnLoop() {
        roundLater(WoolbowRules.spawnInterval(players.size()), () -> {
            launch();
            spawnLoop();
        });
    }

    /** Un ballon est prévu : l'intrus en voit la silhouette tout de suite, il apparaît pour tous 0,5 s plus tard. */
    private void launch() {
        if (active.size() + pending.size() >= WoolbowRules.MAX_BALLOONS) {
            return;
        }
        WoolbowColor color = WoolbowColor.random(random);
        int id = field.plan(color);
        if (id < 0) {
            return;
        }
        pending.put(id, color);
        if (!ctx.intrus().isEmpty()) {
            field.preview(id, ctx.intrus());
        }
        roundLater(WoolbowRules.INTRUS_LEAD_TICKS, () -> {
            if (pending.remove(id) != null) {
                field.spawn(id);
                active.put(id, color);
            }
        });
    }

    private void endRound() {
        roundActive = false;
        roundHandles.forEach(Ticker.Handle::cancel);
        roundHandles.clear();
        active.clear();
        pending.clear();
        field.setShooting(false);
        field.clearBalloons();
        display.clearCountdown();
        ctx.stopMusic(); // silence entre les manches
        if (round >= WoolbowRules.ROUNDS) {
            endGame();
            return;
        }
        display.sound(audience(), Sounds.WOOLBOW_ROUND_END);
        display.title(audience(), MessageKind.INFO, "Fin de la manche " + round + "/" + WoolbowRules.ROUNDS, "Prochaine manche dans "
                + WoolbowRules.BETWEEN_ROUNDS_TICKS / 20 + " s");
        broadcastRanking();
        // La pause : une boss bar donne le départ de la prochaine manche, puis 3, 2, 1 et le « Go » juste avant.
        display.countdown(audience(), MessageKind.COUNTDOWN, "Manche " + (round + 1) + "/" + WoolbowRules.ROUNDS + " dans…",
                WoolbowRules.BETWEEN_ROUNDS_TICKS);
        later(WoolbowRules.BETWEEN_ROUNDS_TICKS - WoolbowRules.COUNTDOWN_TICKS, () -> nextRoundStep(3));
    }

    /** Le 3, 2, 1 avant la manche suivante, puis le « Go » : même titre et mêmes voix que le départ d'une épreuve. */
    private void nextRoundStep(int n) {
        if (n == 0) {
            display.sound(audience(), Sounds.START_GO);
            beginRound();
            return;
        }
        display.title(audience(), MessageKind.COUNTDOWN, String.valueOf(n), "");
        display.sound(audience(), Sounds.voice(n));
        later(WoolbowRules.COUNTDOWN_TICKS / 3, () -> nextRoundStep(n - 1));
    }

    // ------------------------------------------------------------------ tirs

    @Override
    public void hit(UUID shooter, int balloonId) {
        if (over || !roundActive || !totals.containsKey(shooter)) {
            return;
        }
        WoolbowColor color = active.remove(balloonId);
        if (color == null) {
            return; // ballon déjà éclaté ou inconnu
        }
        field.pop(balloonId);
        int magnitude = color.points() * WoolbowRules.multiplier(round);
        List<UUID> one = List.of(shooter);
        if (color.malus()) {
            for (UUID id : players) {
                if (!id.equals(shooter)) {
                    totals.merge(id, -magnitude, Integer::sum);
                }
            }
            field.popup(shooter, "−" + magnitude, true);
            display.sound(one, Sounds.WOOLBOW_MALUS);
        } else {
            totals.merge(shooter, magnitude, Integer::sum);
            field.popup(shooter, "+" + magnitude, false);
            display.sound(one, Sounds.WOOLBOW_HIT);
        }
        refreshBars();
    }

    // ------------------------------------------------------ classement, fin

    /** Classement par total décroissant ; égalité de total = ex æquo. */
    private List<List<UUID>> ranking() {
        Map<Integer, List<UUID>> byTotal = new TreeMap<>(Comparator.reverseOrder());
        for (UUID id : players) {
            byTotal.computeIfAbsent(totals.getOrDefault(id, 0), k -> new ArrayList<>()).add(id);
        }
        return new ArrayList<>(byTotal.values());
    }

    private int rankOf(UUID id) {
        int mine = totals.getOrDefault(id, 0);
        int better = 0;
        for (UUID other : players) {
            if (totals.getOrDefault(other, 0) > mine) {
                better++;
            }
        }
        return better + 1;
    }

    /** « 2e / 15 · 34 points · manche 1/3 (×1) » en permanence, pour chacun le sien. */
    private void refreshBars() {
        if (!roundActive) {
            return;
        }
        for (UUID id : players) {
            display.actionBar(List.of(id), MessageKind.INFO, WoolbowRules.ordinal(rankOf(id)) + " / " + players.size() + " · "
                    + signed(totals.getOrDefault(id, 0)) + " points · manche " + round + "/" + WoolbowRules.ROUNDS
                    + " (×" + WoolbowRules.multiplier(round) + ")");
        }
    }

    /** La barre d'action disparaît au bout de quelques secondes : on la renvoie régulièrement. */
    private void keepBars() {
        roundLater(WoolbowRules.BAR_REFRESH_TICKS, () -> {
            refreshBars();
            keepBars();
        });
    }

    /** Le vrai signe moins (U+2212), comme les titres de points. */
    private static String signed(int value) {
        return value < 0 ? "−" + -value : String.valueOf(value);
    }

    private void broadcastRanking() {
        int place = 1;
        for (List<UUID> group : ranking()) {
            String names = group.stream().map(env()::name).collect(Collectors.joining(", "));
            env().broadcast(MessageKind.RESULT, WoolbowRules.ordinal(place) + " : " + names + " (" + signed(totals.get(group.get(0))) + " points)");
            place += group.size();
        }
    }

    private void endGame() {
        if (over) {
            return;
        }
        display.sound(audience(), Sounds.END_SFX);
        display.sound(audience(), Sounds.END_VOICE);
        for (UUID id : players) {
            display.title(List.of(id), "Fin !", "Ton score : " + signed(totals.getOrDefault(id, 0)) + " points");
        }
        broadcastRanking();
        finish(ranking());
    }

    private void finish(List<List<UUID>> groups) {
        if (finished) {
            return;
        }
        finished = true;
        over = true;
        cancelAll();
        field.setShooting(false);
        // Gardé dans `handles` : un arrêt pendant le titre de fin l'annule (le garde `over` de later() l'empêcherait de partir).
        handles.add(ctx.ticker().schedule(WoolbowRules.END_TITLE_TICKS, () -> ctx.finish(groups)));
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

    /** Une tâche de la manche : annulée à la fin de la manche. */
    private void roundLater(long ticks, Runnable task) {
        roundHandles.add(ctx.ticker().schedule(ticks, () -> {
            if (!over && roundActive) {
                task.run();
            }
        }));
    }

    private void cancelAll() {
        handles.forEach(Ticker.Handle::cancel);
        handles.clear();
        roundHandles.forEach(Ticker.Handle::cancel);
        roundHandles.clear();
    }
}
