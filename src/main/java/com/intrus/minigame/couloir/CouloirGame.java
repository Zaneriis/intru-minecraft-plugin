package com.intrus.minigame.couloir;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.couloir.CouloirRules.Animation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Le couloir des portes (document : « Épreuve 6 »). Les joueurs franchissent des rangées de trois portes dont une seule
 * est sûre ; les autres déclenchent un événement spectaculaire puis l'élimination. Le sol s'effondre section par section
 * derrière eux. Le classement : les arrivés par ordre d'arrivée, puis les éliminés du dernier au premier. L'intrus voit,
 * à chaque rangée, une porte entourée de vert (bonne) ou de rouge (piégée).
 *
 * <p>Du Java pur : le monde passe par {@link CouloirField}, le temps par le {@link Ticker} du contexte.
 */
public final class CouloirGame implements MiniGame {

    /** Des joueurs éliminés (ou arrivés) ensemble : ex æquo. */
    private static final class Group {
        final String key;
        final long tick;
        final List<UUID> members = new ArrayList<>();

        Group(String key, long tick) {
            this.key = key;
            this.tick = tick;
        }
    }

    private final CouloirField field;
    private final GameDisplay display;
    private final Random random;

    private MiniGameContext ctx;
    private int rows;
    private int[] goodDoor = new int[0];
    private int[] revealDoor = new int[0];
    private boolean[] revealGood = new boolean[0];
    private List<List<Animation>> animations = List.of();

    private final Set<UUID> players = new LinkedHashSet<>();
    private final Set<UUID> alive = new LinkedHashSet<>();
    private final Set<UUID> animating = new LinkedHashSet<>();
    private final Set<UUID> spectating = new LinkedHashSet<>();
    private final Map<UUID, Integer> progress = new LinkedHashMap<>();
    private final List<Group> arrivals = new ArrayList<>();
    private final List<Group> eliminated = new ArrayList<>();
    /** Ceux qui ont franchi la dernière rangée et courent vers l'arrivée. */
    private final Set<UUID> running = new LinkedHashSet<>();
    /** Sous-titre du titre « Éliminé », montré à la fin de l'animation de mort. */
    private final java.util.Map<UUID, String> pendingSubtitle = new java.util.HashMap<>();
    private final List<List<UUID>> leftovers = new ArrayList<>();
    private final List<Ticker.Handle> handles = new ArrayList<>();
    private Ticker.Handle poll;
    private long elapsed;
    private boolean started;
    private boolean timeUp;
    private boolean over;

    public CouloirGame(CouloirField field, GameDisplay display, Random random) {
        this.field = field;
        this.display = display;
        this.random = random;
    }

    /** Arrivée : les joueurs sont protégés dès les règles (la partie les a déjà placés sur les spawns). */
    @Override
    public void prepare(MiniGameContext context) {
        this.ctx = context;
        if (field.availableRows() > 0) {
            field.prepare(new ArrayList<>(context.participants()));
        }
    }

    @Override
    public void start(MiniGameContext context) {
        this.ctx = context;
        players.addAll(context.participants());
        players.forEach(id -> progress.put(id, 0));
        int wanted = CouloirRules.rows(players.size(), field.availableRows());
        if (wanted <= 0 || players.isEmpty()) {
            cancel("aucune rangée posée");
            return;
        }
        field.prepare(new ArrayList<>(players));
        rows = field.setup(wanted);
        if (rows <= 0) {
            cancel("arène introuvable");
            return;
        }
        started = true;
        alive.addAll(players);
        goodDoor = new int[rows];
        revealDoor = new int[rows];
        revealGood = new boolean[rows];
        for (int r = 0; r < rows; r++) {
            goodDoor[r] = random.nextInt(CouloirRules.DOORS_PER_ROW);
            revealGood[r] = random.nextDouble() < CouloirRules.REVEAL_GOOD_CHANCE;
            if (revealGood[r]) {
                revealDoor[r] = goodDoor[r];
            } else {
                int bad = random.nextInt(CouloirRules.DOORS_PER_ROW - 1);
                revealDoor[r] = bad >= goodDoor[r] ? bad + 1 : bad;
            }
        }
        animations = CouloirRules.drawAnimations(rows, random);
        for (UUID intrus : context.intrus()) {
            if (alive.contains(intrus)) {
                reveal(intrus, 1);
            }
        }
        if (!context.intrus().isEmpty()) {
            display.actionBar(context.intrus(), MessageKind.ROLE,
                    "Ton pouvoir : à chaque rangée, une porte s'éclaire pour toi, verte si elle est bonne, rouge si elle est piégée");
        }
        display.title(audience(), MessageKind.INFO, "Choisis ta porte", "Rangée 1/" + rows);
        scheduleCollapses();
        later(CouloirRules.collapseAt(rows - 1) + CouloirRules.TAIL_TICKS, this::timeUp);
        startPolling();
    }

    @Override
    public void stop() {
        over = true;
        cancelAll();
        field.cleanup();
        // Les éliminés reprennent leur mode une fois le sol remis à neuf sous leurs pieds.
        if (ctx != null) {
            spectating.forEach(id -> ctx.environment().setSpectatorMode(id, false));
        }
        spectating.clear();
        animating.clear();
        pendingSubtitle.clear();
        running.clear();
        display.clearCountdown();
    }

    private void cancel(String reason) {
        env().broadcast(MessageKind.ERROR, "Le couloir des portes : " + reason + " (/intrus verifier), l'épreuve est annulée.");
        over = true;
        ctx.finish(List.of(new ArrayList<>(players)));
    }

    /** La bonne porte (de 0 à 2) de la rangée {@code row} (à partir de 1) : tirée au départ, pour les tests. */
    public int goodDoorOf(int row) {
        return goodDoor[row - 1];
    }

    // ------------------------------------------------------------ effondrement

    private void scheduleCollapses() {
        display.countdown(audience(), MessageKind.ALERT, "Le sol s'effondre dans " + CouloirRules.seconds(CouloirRules.FIRST_COLLAPSE_TICKS) + " s", CouloirRules.FIRST_COLLAPSE_TICKS);
        for (int k = 0; k < rows; k++) {
            int section = k;
            for (long before = CouloirRules.CRACK_TICKS; before > 0; before -= CouloirRules.CRACK_STEP_TICKS) {
                later(CouloirRules.collapseAt(section) - before, () -> {
                    field.crack(section);
                    display.sound(audience(), Sounds.COULOIR_CRACK);
                });
            }
            later(CouloirRules.collapseAt(section), () -> {
                field.collapse(section);
                display.sound(audience(), Sounds.COULOIR_COLLAPSE);
                if (section + 1 < rows) {
                    display.countdown(audience(), MessageKind.ALERT, "Effondrement : section " + (section + 2) + "/" + rows, CouloirRules.SECTION_INTERVAL_TICKS);
                } else {
                    display.clearCountdown();
                }
            });
        }
    }

    // ----------------------------------------------------------------- sondage

    private void startPolling() {
        poll = ctx.ticker().schedule(CouloirRules.POLL_TICKS, () -> {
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
        elapsed += CouloirRules.POLL_TICKS;
        Set<UUID> online = new LinkedHashSet<>(env().onlinePlayers());
        for (UUID id : new ArrayList<>(alive)) {
            if (!online.contains(id)) {
                dropOffline(id);
            }
        }
        for (UUID id : field.fallen(new ArrayList<>(alive))) {
            if (alive.contains(id)) {
                fall(id);
            }
        }
        for (UUID id : new ArrayList<>(running)) {
            if (alive.contains(id) && field.inArrival(id)) {
                running.remove(id);
                arrive(id);
            }
        }
        for (UUID id : new ArrayList<>(alive)) {
            if (running.contains(id)) {
                continue;
            }
            int row = progress.getOrDefault(id, 0) + 1;
            int door = field.doorAt(id, row);
            if (door >= 0) {
                passDoor(id, row, door);
            }
        }
        if (elapsed % CouloirRules.ACTION_BAR_TICKS == 0) {
            for (UUID id : alive) {
                display.actionBar(List.of(id), MessageKind.INFO, "Rangée " + (progress.getOrDefault(id, 0) + 1) + "/" + rows);
            }
        }
        checkEnd();
    }

    private void dropOffline(UUID id) {
        alive.remove(id);
        running.remove(id);
        field.unreveal(id);
        field.release(id);
        join(eliminated, "quit:" + id, id);
    }

    private void fall(UUID id) {
        alive.remove(id);
        running.remove(id);
        field.unreveal(id);
        join(eliminated, "fall", id);
        env().broadcast(MessageKind.ALERT, env().name(id) + " est tombé dans le vide");
        display.title(List.of(id), MessageKind.LOSS, "Éliminé", "Tombé dans le vide");
        display.sound(List.of(id), Sounds.BONBLOC_FALL);
        sendToSpectators(id);
    }

    private void passDoor(UUID id, int row, int door) {
        if (door == goodDoor[row - 1]) {
            int now = progress.merge(id, 1, Integer::sum);
            display.sound(List.of(id), Sounds.COULOIR_GOOD);
            if (now >= rows) {
                field.unreveal(id);
                running.add(id);
                field.startRun(id, rows < CouloirRules.FAST_RUN_BELOW_ROWS);
            } else if (ctx.intrus().contains(id)) {
                reveal(id, now + 1);
            }
            return;
        }
        alive.remove(id);
        field.unreveal(id);
        join(eliminated, "door:" + row + ":" + door, id);
        Animation animation = animations.get(row - 1).get(door);
        env().broadcast(MessageKind.ALERT, env().name(id) + " a pris la mauvaise porte (rangée " + row + ")");
        pendingSubtitle.put(id, animation.subtitle());
        animating.add(id);
        field.startElimination(id, animation);
        later(CouloirRules.ELIMINATION_TICKS, () -> endAnimation(id));
    }

    private void endAnimation(UUID id) {
        if (!animating.remove(id)) {
            return;
        }
        field.endElimination(id);
        String subtitle = pendingSubtitle.remove(id);
        if (subtitle != null && env().onlinePlayers().contains(id)) {
            display.title(List.of(id), MessageKind.LOSS, "Éliminé", subtitle);
        }
        if (env().onlinePlayers().contains(id)) {
            sendToSpectators(id);
        }
        checkEnd();
    }

    private void sendToSpectators(UUID id) {
        spectating.add(id);
        env().setSpectatorMode(id, true);
        field.spectate(id);
    }

    private void arrive(UUID id) {
        alive.remove(id);
        field.unreveal(id);
        int before = arrivals.stream().mapToInt(g -> g.members.size()).sum();
        Group group = arrivals.isEmpty() ? null : arrivals.get(arrivals.size() - 1);
        int rank;
        if (group != null && group.tick == elapsed) {
            rank = before - group.members.size() + 1; // ex æquo avec ceux de la même vérification
            group.members.add(id);
        } else {
            rank = before + 1;
            Group created = new Group("arrival", elapsed);
            created.members.add(id);
            arrivals.add(created);
        }
        field.arrive(id);
        display.title(List.of(id), MessageKind.SUCCESS, "Arrivé !", CouloirRules.ordinal(rank));
        env().broadcast(MessageKind.SUCCESS, env().name(id) + " a traversé le couloir (" + CouloirRules.ordinal(rank) + ")");
    }

    private void reveal(UUID intrus, int row) {
        field.unreveal(intrus);
        field.reveal(intrus, row, revealDoor[row - 1], revealGood[row - 1]);
    }

    /** Range le joueur dans le groupe en cours s'il a la même clé et arrive dans la fenêtre d'ex æquo. */
    private void join(List<Group> groups, String key, UUID id) {
        Group last = groups.isEmpty() ? null : groups.get(groups.size() - 1);
        if (last != null && last.key.equals(key) && elapsed - last.tick <= CouloirRules.TIE_WINDOW_TICKS) {
            last.members.add(id);
            return;
        }
        Group group = new Group(key, elapsed);
        group.members.add(id);
        groups.add(group);
    }

    // --------------------------------------------------------------------- fin

    /** Les derniers instants : ceux qui sont encore là sont classés selon leur avancée. */
    private void timeUp() {
        timeUp = true;
        Map<Integer, List<UUID>> byProgress = new java.util.TreeMap<>(java.util.Comparator.reverseOrder());
        for (UUID id : alive) {
            byProgress.computeIfAbsent(progress.getOrDefault(id, 0), k -> new ArrayList<>()).add(id);
        }
        leftovers.addAll(byProgress.values());
        alive.clear();
        checkEnd();
    }

    private void checkEnd() {
        if (over || !started) {
            return;
        }
        if (alive.isEmpty() && animating.isEmpty()) {
            endGame();
        }
    }

    private void endGame() {
        List<List<UUID>> groups = new ArrayList<>();
        arrivals.forEach(g -> groups.add(new ArrayList<>(g.members)));
        leftovers.forEach(g -> groups.add(new ArrayList<>(g)));
        List<Group> out = new ArrayList<>(eliminated);
        Collections.reverse(out);
        out.forEach(g -> groups.add(new ArrayList<>(g.members)));
        over = true;
        cancelAll();
        display.clearCountdown();
        ctx.stopMusic();
        display.sound(audience(), Sounds.END_SFX);
        display.sound(audience(), Sounds.END_VOICE);
        List<UUID> arrived = arrivals.stream().flatMap(g -> g.members.stream()).toList();
        if (arrived.isEmpty()) {
            display.title(audience(), MessageKind.RESULT, "Personne n'est arrivé", "");
        } else {
            display.title(audience(), MessageKind.RESULT, "Arrivés :", arrived.stream().map(env()::name).collect(Collectors.joining(", ")));
        }
        ctx.ticker().schedule(CouloirRules.END_TITLE_TICKS, () -> ctx.finish(groups));
    }

    // ------------------------------------------------------------------ outils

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
