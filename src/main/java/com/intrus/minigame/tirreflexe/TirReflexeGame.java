package com.intrus.minigame.tirreflexe;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Tir réflexe (document : « Épreuve 7 »). Des cibles tombent une à une de leur capsule : zombies villageois (à
 * toucher, plus tôt = plus de points) et villageois (à éviter). Un tir perdu coûte 5 points. L'intrus entend un son
 * 0,2 s avant chaque villageois. Le classement suit le total de points internes.
 *
 * <p>Du Java pur : le monde passe par {@link TirReflexeField}, le temps par le {@link Ticker} du contexte.
 */
public final class TirReflexeGame implements MiniGame, TirReflexeField.Events {

    /** La cible en jeu : qui l'a touchée et à quel tick. */
    private static final class Active {
        final int id;
        final boolean good;
        final Map<UUID, Long> hits = new LinkedHashMap<>();

        Active(int id, boolean good) {
            this.id = id;
            this.good = good;
        }
    }

    private final TirReflexeField field;
    private final GameDisplay display;
    private final Random random;

    private MiniGameContext ctx;
    private List<UUID> players = new ArrayList<>();
    private final Map<UUID, Integer> totals = new LinkedHashMap<>();
    private final List<Ticker.Handle> handles = new ArrayList<>();
    private List<Boolean> plan = new ArrayList<>();
    private int next;
    private int lastSlot = -1;
    private Active active;
    private boolean over;
    private boolean finished;

    public TirReflexeGame(TirReflexeField field, GameDisplay display, Random random) {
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
            display.actionBar(context.intrus(), MessageKind.ROLE, "Un son t'avertit avant chaque villageois");
        }
    }

    @Override
    public void start(MiniGameContext context) {
        this.ctx = context;
        field.listen(this);
        players = new ArrayList<>(context.participants());
        players.forEach(id -> totals.put(id, 0));
        if (field.slots() <= 0) {
            env().broadcast(MessageKind.ERROR, "Tir réflexe : aucun emplacement de cible posé (/intrus verifier), l'épreuve est annulée.");
            finish(ranking());
            return;
        }
        int total = TirReflexeRules.MIN_TARGETS + random.nextInt(TirReflexeRules.MAX_TARGETS - TirReflexeRules.MIN_TARGETS + 1);
        int bad = TirReflexeRules.badCount(total);
        List<Boolean> kinds = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            kinds.add(i >= bad); // vrai = bonne cible
        }
        java.util.Collections.shuffle(kinds, random);
        plan = kinds;
        field.setShooting(true);
        refreshBars();
        keepBars();
        scheduleNext();
    }

    /** La barre d'action disparaît au bout de quelques secondes : on la renvoie régulièrement. */
    private void keepBars() {
        later(TirReflexeRules.BAR_REFRESH_TICKS, () -> {
            refreshBars();
            keepBars();
        });
    }

    @Override
    public void stop() {
        over = true;
        cancelAll();
        field.setShooting(false);
        field.cleanup();
        display.actionBar(env0(), "");
    }

    // ------------------------------------------------------------ les cibles

    private void scheduleNext() {
        if (over) {
            return;
        }
        if (next >= plan.size()) {
            later(TirReflexeRules.END_DELAY_TICKS, this::endGame);
            return;
        }
        boolean good = plan.get(next++);
        long gap = TirReflexeRules.MIN_GAP_TICKS
                + random.nextInt((int) (TirReflexeRules.MAX_GAP_TICKS - TirReflexeRules.MIN_GAP_TICKS) + 1);
        if (!good) {
            long lead = Math.min(TirReflexeRules.WARNING_LEAD_TICKS, gap);
            later(gap - lead, () -> warn());
            later(gap, () -> spawn(false));
        } else {
            later(gap, () -> spawn(true));
        }
    }

    /** Le pouvoir de l'intrus : un son discret pour lui seul, juste avant un villageois. */
    private void warn() {
        if (!ctx.intrus().isEmpty()) {
            display.sound(ctx.intrus(), Sounds.TIR_WARNING);
        }
    }

    private void spawn(boolean good) {
        int slots = field.slots();
        int slot = random.nextInt(slots);
        if (slots > 1 && slot == lastSlot) {
            slot = (slot + 1 + random.nextInt(slots - 1)) % slots;
        }
        lastSlot = slot;
        int id = field.spawn(slot, good);
        waitForExit(id, good, 0);
    }

    private void waitForExit(int id, boolean good, long waited) {
        if (over) {
            return;
        }
        if (field.emerged(id) || waited >= TirReflexeRules.EMERGE_TIMEOUT_TICKS) {
            display.sound(audience(), Sounds.TIR_POP);
            active = new Active(id, good);
            later(TirReflexeRules.LIFETIME_TICKS, this::vanish);
            return;
        }
        later(TirReflexeRules.EMERGE_POLL_TICKS, () -> waitForExit(id, good, waited + TirReflexeRules.EMERGE_POLL_TICKS));
    }

    private void vanish() {
        if (active == null) {
            return;
        }
        int id = active.id;
        active = null;
        field.openTrap(id);
        display.sound(audience(), Sounds.TIR_TRAP);
        // Pas dans `handles` : la cible tombée est supprimée même si l'épreuve se termine entre-temps (stop nettoie le reste).
        ctx.ticker().schedule(TirReflexeRules.DISCARD_AFTER_TRAP_TICKS, () -> field.discard(id));
        scheduleNext();
    }

    // ------------------------------------------------------------------ tirs

    @Override
    public void hit(UUID shooter, int targetId, long tick) {
        if (over || active == null || active.id != targetId || !totals.containsKey(shooter) || active.hits.containsKey(shooter)) {
            return; // cible inconnue, disparue ou déjà touchée par ce joueur : ni gain ni perte
        }
        List<UUID> one = List.of(shooter);
        if (active.good) {
            int rank = 1;
            for (long other : active.hits.values()) {
                if (other < tick) {
                    rank++;
                }
            }
            active.hits.put(shooter, tick);
            int points = TirReflexeRules.rankPoints(rank, players.size());
            totals.merge(shooter, points, Integer::sum);
            display.title(one, MessageKind.SUCCESS, "+" + points, TirReflexeRules.ordinal(rank));
            display.sound(one, Sounds.TIR_HIT);
            field.sparkle(targetId);
        } else {
            active.hits.put(shooter, tick);
            totals.merge(shooter, TirReflexeRules.BAD_TARGET_POINTS, Integer::sum);
            display.title(one, MessageKind.LOSS, "−" + -TirReflexeRules.BAD_TARGET_POINTS, "C'était un villageois");
            display.sound(audience(), Sounds.TIR_VILLAGER_HURT);
        }
        refreshBars();
    }

    @Override
    public void miss(UUID shooter) {
        if (over || !totals.containsKey(shooter)) {
            return;
        }
        totals.merge(shooter, TirReflexeRules.MISS_POINTS, Integer::sum);
        display.title(List.of(shooter), MessageKind.LOSS, "−" + -TirReflexeRules.MISS_POINTS, "Raté");
        display.sound(List.of(shooter), Sounds.TIR_MISS);
        refreshBars();
    }

    // ------------------------------------------------------ classement, fin

    /** Classement par total décroissant ; égalité de total = ex æquo. */
    private List<List<UUID>> ranking() {
        Map<Integer, List<UUID>> byTotal = new java.util.TreeMap<>(java.util.Comparator.reverseOrder());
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

    /** « 2e / 15 · 34 points » en permanence, pour chacun le sien. */
    private void refreshBars() {
        for (UUID id : players) {
            display.actionBar(List.of(id), MessageKind.INFO,
                    TirReflexeRules.ordinal(rankOf(id)) + " / " + players.size() + " · " + totals.getOrDefault(id, 0) + " points");
        }
    }

    /** Le vrai signe moins (U+2212), comme les titres de tir. */
    private static String signed(int value) {
        return value < 0 ? "−" + -value : String.valueOf(value);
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
        List<List<UUID>> groups = ranking();
        int place = 1;
        for (List<UUID> group : groups) {
            String names = group.stream().map(env()::name).collect(Collectors.joining(", "));
            env().broadcast(MessageKind.RESULT, TirReflexeRules.ordinal(place) + " : " + names + " (" + totals.get(group.get(0)) + " points)");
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
        cancelAll();
        field.setShooting(false);
        ctx.ticker().schedule(TirReflexeRules.END_TITLE_TICKS, () -> ctx.finish(groups));
    }

    // ------------------------------------------------------------- outils

    private GameEnvironment env() {
        return ctx.environment();
    }

    private List<UUID> env0() {
        return ctx == null ? List.of() : env().onlinePlayers();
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
    }
}
