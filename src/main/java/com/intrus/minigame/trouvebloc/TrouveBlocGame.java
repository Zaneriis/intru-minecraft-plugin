package com.intrus.minigame.trouvebloc;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Trouve ton bloc (document : « Épreuve 9 »). Plusieurs rangées cachent chacune un bloc par joueur ; à tour de rôle
 * chacun casse un bloc de sa rangée actuelle (10 s) pour retrouver le sien et passer à la suivante. Une erreur
 * renvoie à la première rangée et passe la main ; à la fin de chaque tour tous les blocs révélés sont recachés. Un
 * joueur qui a trouvé son bloc partout a fini : ses blocs restent révélés. L'épreuve dure jusqu'à ce que tous les
 * joueurs sauf un aient fini ; le classement suit l'ordre d'arrivée. L'intrus entend une note quand il vise son bloc.
 *
 * <p>Du Java pur : le monde passe par {@link TrouveBlocField}, le temps par le {@link Ticker} du contexte.
 */
public final class TrouveBlocGame implements MiniGame {

    private static final int HIDDEN = 0;
    private static final int TEMPORARY = 1;
    private static final int PERMANENT = 2;

    private final TrouveBlocField field;
    private final GameDisplay display;
    private final Random random;

    private MiniGameContext ctx;
    private final List<UUID> order = new ArrayList<>();
    private final Map<UUID, Integer> seat = new HashMap<>();
    private final Map<UUID, PlayerColor> colors = new LinkedHashMap<>();
    /** {@code owner[row][index]} : indice (dans {@link #order}) du propriétaire du bloc. */
    private int[][] owner = new int[0][0];
    /** {@code state[row][index]} : caché, révélé pour ce tour, ou révélé jusqu'à la fin. */
    private int[][] state = new int[0][0];
    private int rows;
    private final Map<UUID, Integer> progress = new HashMap<>();
    private final List<UUID> finished = new ArrayList<>();
    private final Set<UUID> gone = new HashSet<>();
    private final List<int[]> revealedThisTurn = new ArrayList<>();
    private final List<Ticker.Handle> handles = new ArrayList<>();
    private Ticker.Handle turnTimer;
    private final List<Ticker.Handle> turnTicks = new ArrayList<>();
    private Ticker.Handle poll;
    private int pollCount;
    private int cursor = -1;
    private UUID active;
    private boolean resolving;
    /** Vrai quand la fin du tour est déjà programmée (recachage puis tour suivant) : le départ du joueur n'y change rien. */
    private boolean endingTurn;
    private int lastAim = -1;
    private boolean over;

    public TrouveBlocGame(TrouveBlocField field, GameDisplay display, Random random) {
        this.field = field;
        this.display = display;
        this.random = random;
    }

    /** Arrivée : les joueurs sont protégés dès les règles (la partie les a déjà placés sur les spawns). */
    @Override
    public void prepare(MiniGameContext context) {
        this.ctx = context;
        field.prepare(new ArrayList<>(context.participants()));
    }

    @Override
    public void start(MiniGameContext context) {
        this.ctx = context;
        order.addAll(context.participants());
        Collections.shuffle(order, random);
        int n = order.size();
        for (int i = 0; i < n; i++) {
            seat.put(order.get(i), i);
        }
        rows = Math.min(TrouveBlocRules.rowsFor(n), field.usableRows(n));
        if (n == 0 || rows <= 0) {
            env().broadcast(MessageKind.ERROR, "Trouve ton bloc : aucune rangée utilisable pour " + n + " joueurs (/intrus verifier), l'épreuve est annulée.");
            finishNow(List.of(new ArrayList<>(order)));
            return;
        }
        field.prepare(new ArrayList<>(order));
        List<PlayerColor> palette = PlayerColor.assign(n, random);
        for (int i = 0; i < n; i++) {
            colors.put(order.get(i), palette.get(i % palette.size()));
            progress.put(order.get(i), 0);
        }
        field.assignColors(colors);
        owner = new int[rows][n];
        state = new int[rows][n];
        for (int r = 0; r < rows; r++) {
            List<Integer> shuffle = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                shuffle.add(i);
            }
            Collections.shuffle(shuffle, random);
            for (int idx = 0; idx < n; idx++) {
                owner[r][idx] = shuffle.get(idx);
            }
        }
        field.load(rows, n);
        field.onBreak(this::onBreak);
        // Arrivée : la couleur de chacun, le pouvoir de l'intrus, l'ordre de passage.
        for (UUID id : order) {
            PlayerColor color = colors.get(id);
            field.colorTitle(id, "Trouve ton bloc", "Ta couleur : ■ " + color.label(), color);
        }
        if (!ctx.intrus().isEmpty()) {
            display.actionBar(new ArrayList<>(ctx.intrus()), MessageKind.ROLE, "Ton pouvoir : un son t'avertit quand tu vises ton bloc");
        }
        env().broadcast(MessageKind.INFO, "Ordre de passage : " + String.join(", ", order.stream().map(env()::name).toList()));
        later(TrouveBlocRules.FIRST_TURN_TICKS, this::nextTurn);
        startPolling();
    }

    @Override
    public void stop() {
        over = true;
        cancelAll();
        field.cleanup();
        display.clearCountdown();
    }

    /** Le joueur dont c'est le tour, ou nul entre deux tours (lecture seule, pour les tests et l'état de la partie). */
    public UUID activePlayer() {
        return active;
    }

    /** Propriétaire du bloc {@code index} de la rangée {@code row} (à partir de 0), ou nul hors plateau (pour les tests). */
    public UUID ownerOf(int row, int index) {
        if (row < 0 || row >= owner.length || index < 0 || index >= order.size()) {
            return null;
        }
        return order.get(owner[row][index]);
    }

    // ----------------------------------------------------------- les tours

    private boolean unfinished(UUID id) {
        return !finished.contains(id) && !gone.contains(id);
    }

    private int remaining() {
        int count = 0;
        for (UUID id : order) {
            if (unfinished(id)) {
                count++;
            }
        }
        return count;
    }

    private void nextTurn() {
        if (over) {
            return;
        }
        refreshGone();
        // Avec 2 joueurs ou plus on s'arrête quand il n'en reste qu'un ; un joueur seul va jusqu'au bout.
        if (remaining() <= (order.size() >= 2 ? 1 : 0)) {
            endGame();
            return;
        }
        int n = order.size();
        for (int i = 1; i <= n; i++) {
            UUID candidate = order.get((cursor + i) % n);
            if (unfinished(candidate)) {
                cursor = (cursor + i) % n;
                revealedThisTurn.clear();
                startAttempt(candidate);
                return;
            }
        }
        endGame();
    }

    private void startAttempt(UUID id) {
        active = id;
        resolving = false;
        endingTurn = false;
        lastAim = -1;
        int row = progress.get(id);
        field.beginAttempt(id, row, colors.get(id));
        display.title(List.of(id), MessageKind.SUCCESS, "À toi !", "Casse un bloc de la rangée " + (row + 1) + " sur " + rows);
        display.sound(List.of(id), Sounds.BONBLOC_ANNOUNCE);
        display.countdown(audience(), MessageKind.COUNTDOWN, "Tour de " + env().name(id), TrouveBlocRules.TURN_TICKS);
        announceTurnToOthers();
        cancelTurnTimer();
        turnTimer = ctx.ticker().schedule(TrouveBlocRules.TURN_TICKS, () -> {
            if (!over && active != null && active.equals(id) && !resolving) {
                timeUp(id);
            }
        });
        // Un tic par seconde pendant les dernières secondes du tour.
        for (int second = TrouveBlocRules.TICK_SECONDS; second >= 1; second--) {
            turnTicks.add(ctx.ticker().schedule(TrouveBlocRules.TURN_TICKS - second * 20L, () -> {
                if (!over && active != null && active.equals(id) && !resolving) {
                    display.sound(audience(), Sounds.BONBLOC_TICK);
                }
            }));
        }
    }

    private void announceTurnToOthers() {
        if (active == null) {
            return;
        }
        List<UUID> others = new ArrayList<>(audience());
        others.remove(active);
        display.actionBar(others, MessageKind.INFO, "Au tour de " + env().name(active));
    }

    private void onBreak(UUID id, int row, int index) {
        if (over || active == null || !active.equals(id) || resolving) {
            return;
        }
        int current = progress.get(id);
        if (row != current) {
            display.actionBar(List.of(id), MessageKind.ALERT, "Ce n'est pas ta rangée : la rangée " + (current + 1));
            return;
        }
        if (index < 0 || index >= order.size() || state[row][index] != HIDDEN) {
            display.actionBar(List.of(id), MessageKind.ALERT, "Ce bloc est déjà révélé");
            return;
        }
        resolving = true;
        cancelTurnTimer();
        display.clearCountdown();
        int ownerSeat = owner[row][index];
        UUID ownerId = order.get(ownerSeat);
        state[row][index] = TEMPORARY;
        revealedThisTurn.add(new int[] {row, index});
        field.reveal(row, index, ownerId, colors.get(ownerId));
        if (ownerId.equals(id)) {
            int done = current + 1;
            progress.put(id, done);
            if (done >= rows) {
                finishPlayer(id);
                endTurnSoon(id);
            } else {
                display.title(List.of(id), MessageKind.SUCCESS, "Trouvé !", "Rangée " + done + "/" + rows);
                display.sound(List.of(id), Sounds.BONBLOC_NOTIF);
                later(TrouveBlocRules.NEXT_ATTEMPT_TICKS, () -> {
                    if (active != null && active.equals(id)) {
                        startAttempt(id);
                    }
                });
            }
        } else {
            progress.put(id, 0);
            display.title(List.of(id), MessageKind.ERROR, "Raté",
                    "C'était le bloc de " + env().name(ownerId) + " · retour à la rangée 1");
            display.sound(audience(), Sounds.TIR_MISS);
            endTurnSoon(id);
        }
    }

    private void timeUp(UUID id) {
        resolving = true;
        display.clearCountdown();
        progress.put(id, 0);
        display.title(List.of(id), MessageKind.ALERT, "Temps écoulé", "Tour perdu");
        endTurnSoon(id);
    }

    private void finishPlayer(UUID id) {
        finished.add(id);
        int rank = finished.size();
        int seatOf = seat.get(id);
        // Ses blocs restent révélés jusqu'à la fin : ils réduisent les choix des autres.
        for (int r = 0; r < rows; r++) {
            for (int idx = 0; idx < order.size(); idx++) {
                if (owner[r][idx] != seatOf) {
                    continue;
                }
                if (state[r][idx] == HIDDEN) {
                    field.reveal(r, idx, id, colors.get(id));
                } else {
                    final int row = r;
                    final int col = idx;
                    revealedThisTurn.removeIf(p -> p[0] == row && p[1] == col);
                }
                state[r][idx] = PERMANENT;
            }
        }
        display.title(List.of(id), MessageKind.SUCCESS, "Terminé !", "Tu finis " + TrouveBlocRules.ordinal(rank));
        display.sound(List.of(id), Sounds.BONBLOC_NOTIF);
        env().broadcast(MessageKind.SUCCESS, styled(env().name(id)) + " a fini " + TrouveBlocRules.ordinal(rank));
        field.celebrate(rows - 1, colors.get(id));
    }

    private static String styled(String name) {
        return com.intrus.display.Style.name(name);
    }

    /** Fin du tour : une seconde plus tard les blocs révélés redeviennent des blocs cachés, puis la main passe. */
    private void endTurnSoon(UUID id) {
        endingTurn = true;
        later(TrouveBlocRules.HIDE_AFTER_TICKS, () -> {
            concealTurn();
            field.endTurn(id);
            active = null;
            later(TrouveBlocRules.NEXT_TURN_TICKS, this::nextTurn);
        });
    }

    private void concealTurn() {
        for (int[] p : revealedThisTurn) {
            if (state[p[0]][p[1]] == TEMPORARY) {
                state[p[0]][p[1]] = HIDDEN;
                field.conceal(p[0], p[1]);
            }
        }
        revealedThisTurn.clear();
    }

    // ------------------------------------------------- sondage : visée, départs

    private void startPolling() {
        poll = ctx.ticker().schedule(TrouveBlocRules.POLL_TICKS, () -> {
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
        pollCount++;
        refreshGone();
        if (active != null && !endingTurn && gone.contains(active)) {
            // Le joueur actif est parti : son tour s'arrête sans pénalité, les blocs révélés sont recachés.
            UUID id = active;
            active = null;
            resolving = true;
            cancelTurnTimer();
            display.clearCountdown();
            concealTurn();
            field.release(id);
            later(TrouveBlocRules.NEXT_TURN_TICKS, this::nextTurn);
            return;
        }
        if (active == null) {
            return;
        }
        if (pollCount % TrouveBlocRules.ACTION_BAR_EVERY_POLLS == 0) {
            announceTurnToOthers();
        }
        if (resolving || !ctx.intrus().contains(active)) {
            return;
        }
        int row = progress.get(active);
        int aimed = field.aimedIndex(active, row);
        int last = lastAim;
        lastAim = aimed;
        if (aimed >= 0 && aimed != last && aimed < order.size() && state[row][aimed] == HIDDEN
                && owner[row][aimed] == seat.get(active)) {
            field.playHint(active);
        }
    }

    private void refreshGone() {
        Set<UUID> online = new HashSet<>(env().onlinePlayers());
        for (UUID id : order) {
            if (!online.contains(id) && gone.add(id)) {
                field.release(id);
            }
        }
    }

    // --------------------------------------------------------------- fin

    private void endGame() {
        if (over) {
            return;
        }
        active = null;
        cancelAll();
        over = true;
        display.clearCountdown();
        List<List<UUID>> groups = new ArrayList<>();
        for (UUID id : finished) {
            groups.add(new ArrayList<>(List.of(id)));
        }
        int rank = finished.size();
        for (UUID id : order) {
            if (unfinished(id)) {
                groups.add(new ArrayList<>(List.of(id))); // le dernier restant finit dernier
            }
        }
        List<UUID> ranked = new ArrayList<>();
        groups.forEach(ranked::addAll);
        for (int i = 0; i < ranked.size(); i++) {
            UUID id = ranked.get(i);
            display.title(List.of(id), MessageKind.RESULT, "Fin !", "Tu finis " + TrouveBlocRules.ordinal(i + 1));
        }
        display.sound(audience(), Sounds.END_SFX);
        display.sound(audience(), Sounds.END_VOICE);
        ctx.ticker().schedule(TrouveBlocRules.END_TITLE_TICKS, () -> ctx.finish(groups));
    }

    private void finishNow(List<List<UUID>> groups) {
        over = true;
        cancelAll();
        ctx.ticker().schedule(0, () -> ctx.finish(groups));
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

    private void cancelTurnTimer() {
        if (turnTimer != null) {
            turnTimer.cancel();
            turnTimer = null;
        }
        turnTicks.forEach(Ticker.Handle::cancel);
        turnTicks.clear();
    }

    private void cancelAll() {
        handles.forEach(Ticker.Handle::cancel);
        handles.clear();
        cancelTurnTimer();
        if (poll != null) {
            poll.cancel();
            poll = null;
        }
    }
}
