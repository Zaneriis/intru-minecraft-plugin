package com.intrus.minigame.bonbloc;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.bonbloc.BonBlocField.Target;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Le bon bloc (document : « Épreuve 5 »). À chaque round un bloc est annoncé, tous les autres blocs du sol
 * disparaissent après un délai qui raccourcit de 5 s à 1 s, et ceux qui tombent sont éliminés. L'intrus reçoit
 * l'annonce 1 s avant les autres. Le classement suit le round d'élimination (ex æquo dans un même round).
 *
 * <p>Du Java pur : le monde passe par {@link BonBlocField}, le temps par le {@link Ticker} du contexte.
 */
public final class BonBlocGame implements MiniGame {

    private final BonBlocField field;
    private final GameDisplay display;
    private final Random random;

    private MiniGameContext ctx;
    private final Set<UUID> alive = new LinkedHashSet<>();
    /** Éliminés par round, dans l'ordre des rounds. */
    private final Map<Integer, List<UUID>> eliminated = new LinkedHashMap<>();
    private final Set<UUID> spectators = new LinkedHashSet<>();
    private final List<Ticker.Handle> handles = new ArrayList<>();
    private Ticker.Handle poll;
    private boolean solo;
    private boolean over;
    private int round;
    private String floor;

    public BonBlocGame(BonBlocField field, GameDisplay display, Random random) {
        this.field = field;
        this.display = display;
        this.random = random;
    }

    /** Arrivée : le premier plancher est copié dans l'arène et les joueurs y sont déjà, sous le fondu de la partie. */
    @Override
    public void prepare(MiniGameContext context) {
        this.ctx = context;
        String chosen = field.pickFloor(null);
        if (chosen != null) {
            floor = chosen;
            field.enter(chosen, new ArrayList<>(context.participants()));
        }
    }

    @Override
    public void start(MiniGameContext context) {
        this.ctx = context;
        alive.addAll(context.participants());
        solo = context.participants().size() == 1;
        if (!context.intrus().isEmpty()) {
            display.actionBar(context.intrus(), MessageKind.ROLE, "Ton pouvoir : tu reçois l'annonce 1 s avant les autres");
        }
        nextRound();
    }

    @Override
    public void stop() {
        over = true;
        cancelAll();
        field.cleanup();
        // Ceux qui regardaient reprennent leur mode une fois l'arène remise à neuf sous leurs pieds.
        if (ctx != null) {
            spectators.forEach(id -> ctx.environment().setSpectatorMode(id, false));
        }
        spectators.clear();
        display.clearCountdown();
    }

    // ------------------------------------------------------------- rounds

    private void nextRound() {
        if (over) {
            return;
        }
        round++;
        if (round == 1 && floor != null) {
            beginRound(); // déjà sur le premier plancher : l'arrivée l'a préparée
            return;
        }
        String chosen = field.pickFloor(floor);
        if (chosen == null) {
            env().broadcast(MessageKind.ERROR, "Le bon bloc : aucun plancher utilisable (/intrus verifier), l'épreuve est annulée.");
            finish(List.of(new ArrayList<>(alive)), "", "");
            return;
        }
        // Sous le fondu le plancher change : plus de sondage, et `floor` (le plancher en place) ne change qu'à la copie.
        if (poll != null) {
            poll.cancel();
            poll = null;
        }
        List<UUID> players = new ArrayList<>(alive);
        display.sound(audience(), Sounds.FADE_WHOOSH);
        display.black(audience(), true);
        later(BonBlocRules.FADE_TICKS, () -> {
            floor = chosen;
            field.enter(chosen, players);
            // Les éliminés regardent la nouvelle arène, pas le sol vidé du round précédent.
            spectators.forEach(id -> field.spectate(id, chosen));
            display.black(audience(), false);
            beginRound();
        });
    }

    /** Les joueurs sont sur l'arène : titre du round, 5 s pour l'observer, puis l'annonce. */
    private void beginRound() {
        // Le bloc du round précédent ne reste pas en main : les barres sont vidées avant l'observation.
        field.clearHotbar(alivePlayers());
        display.title(audience(), MessageKind.INFO, "Round " + round + "/" + BonBlocRules.MAX_ROUNDS, "Joueurs restants : " + alive.size());
        display.countdown(audience(), MessageKind.INFO, "Observe la map", BonBlocRules.OBSERVE_TICKS);
        startPolling();
        later(BonBlocRules.OBSERVE_TICKS, this::announce);
    }

    private void announce() {
        display.clearCountdown();
        Target target = field.pickTarget(floor);
        if (target == null) {
            env().broadcast(MessageKind.ERROR, "Le bon bloc : le plancher est vide, l'épreuve est annulée.");
            finish(List.of(new ArrayList<>(alive)), "", "");
            return;
        }
        long delay = BonBlocRules.delayTicks(round);
        Set<UUID> intrusAlive = ctx.intrus().stream().filter(alive::contains).collect(Collectors.toCollection(LinkedHashSet::new));
        Set<UUID> others = alive.stream().filter(id -> !intrusAlive.contains(id)).collect(Collectors.toCollection(LinkedHashSet::new));
        if (intrusAlive.isEmpty()) {
            announceTo(others, target);
            startFuse(target, delay);
            return;
        }
        announceTo(intrusAlive, target);
        later(BonBlocRules.INTRUS_LEAD_TICKS, () -> {
            announceTo(others, target);
            startFuse(target, delay);
        });
    }

    private void announceTo(Set<UUID> players, Target target) {
        display.title(players, MessageKind.RULES, target.name(), "");
        display.sound(players, Sounds.BONBLOC_ANNOUNCE);
        field.fillHotbar(players, target);
    }

    /** Le chrono de disparition part de l'annonce aux autres joueurs. */
    private void startFuse(Target target, long delay) {
        display.countdown(audience(), MessageKind.COUNTDOWN, "Le sol va disparaître", delay);
        tick(0, delay);
        later(delay, () -> vanish(target));
    }

    /** Un tic à l'annonce puis chaque seconde, tant que le sol n'a pas disparu. */
    private void tick(long elapsed, long delay) {
        if (elapsed >= delay) {
            return;
        }
        display.sound(audience(), Sounds.BONBLOC_TICK);
        later(BonBlocRules.FUSE_TICK_INTERVAL, () -> tick(elapsed + BonBlocRules.FUSE_TICK_INTERVAL, delay));
    }

    private void vanish(Target target) {
        display.clearCountdown();
        field.vanish(floor, target);
        display.sound(audience(), Sounds.BONBLOC_POP);
        display.sound(audience(), Sounds.BONBLOC_VANISH);
        later(BonBlocRules.NOTIF_AFTER_VANISH_TICKS, () -> display.sound(audience(), Sounds.BONBLOC_NOTIF));
        later(BonBlocRules.AFTER_VANISH_TICKS, this::endRound);
    }

    private void endRound() {
        if (checkFallen() || over) {
            return;
        }
        display.actionBar(audience(), MessageKind.INFO, "Survivants : " + alive.size());
        if (round >= BonBlocRules.MAX_ROUNDS) {
            endGame();
        } else {
            nextRound();
        }
    }

    // ------------------------------------------------------ éliminations

    private void startPolling() {
        if (poll != null) {
            poll.cancel();
        }
        poll = ctx.ticker().schedule(BonBlocRules.POLL_TICKS, () -> {
            if (!checkFallen() && !over) {
                startPolling();
            }
        });
    }

    /** Élimine ceux qui sont tombés. Rend vrai si cela a mis fin à l'épreuve. */
    private boolean checkFallen() {
        if (over || floor == null) {
            return over;
        }
        Set<UUID> fallen = field.fallen(floor, alive);
        for (UUID id : fallen) {
            if (!alive.remove(id)) {
                continue;
            }
            eliminated.computeIfAbsent(round, r -> new ArrayList<>()).add(id);
            spectators.add(id);
            display.title(List.of(id), MessageKind.LOSS, "Éliminé", "Round " + round);
            display.sound(List.of(id), Sounds.BONBLOC_FALL);
            env().broadcast(MessageKind.ALERT, env().name(id) + " est tombé (round " + round + ")");
            env().setSpectatorMode(id, true);
            field.spectate(id, floor);
        }
        if (alive.size() <= (solo ? 0 : 1)) {
            endGame();
            return true;
        }
        return false;
    }

    // --------------------------------------------------------------- fin

    private void endGame() {
        if (over) {
            return;
        }
        // Les survivants sont premiers ; ensuite les éliminés du round le plus tardif au plus précoce, ex æquo
        // dans un même round. Si tous les derniers tombent ensemble, ils partagent la première place.
        List<List<UUID>> groups = new ArrayList<>();
        if (!alive.isEmpty()) {
            groups.add(new ArrayList<>(alive));
        }
        List<Integer> rounds = new ArrayList<>(eliminated.keySet());
        for (int i = rounds.size() - 1; i >= 0; i--) {
            groups.add(eliminated.get(rounds.get(i)));
        }
        // Fin de l'épreuve : l'effet et la voix de fin, ensemble.
        ctx.stopMusic();
        display.sound(audience(), Sounds.END_SFX);
        display.sound(audience(), Sounds.END_VOICE);
        List<UUID> winners = groups.isEmpty() ? List.of() : groups.get(0);
        String names = winners.stream().map(env()::name).collect(Collectors.joining(", "));
        finish(groups, "Survivant :", names);
    }

    /** Rend le classement après une pause sur le titre de fin. */
    private void finish(List<List<UUID>> groups, String title, String names) {
        over = true;
        cancelAll();
        display.clearCountdown();
        if (!names.isEmpty()) {
            display.title(audience(), title, names);
        }
        // La partie nous arrêtera (stop) en recevant le classement : on le rend après la pause du titre.
        ctx.ticker().schedule(names.isEmpty() ? 0 : BonBlocRules.END_TITLE_TICKS, () -> ctx.finish(groups));
    }

    // ------------------------------------------------------------- outils

    private GameEnvironment env() {
        return ctx.environment();
    }

    private List<UUID> audience() {
        return env().onlinePlayers();
    }

    private List<UUID> alivePlayers() {
        return new ArrayList<>(alive);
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
