package com.intrus.minigame.sumo;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Le Sumo (document : « Épreuve 10 : Sumo », repris du Sumo de Celestia). Les joueurs se repoussent à coups de poing
 * (aucun dégât) sur une plateforme qui rétrécit toutes les 20 s ; celui qui tombe est éliminé. Plus on frappe, plus on
 * repousse. Le classement suit l'ordre d'élimination, les chutes d'une même vérification étant ex æquo. L'intrus a les
 * pieds lourds : un clic droit avec l'objet de sa seconde main lui fait reculer moins loin.
 *
 * <p>Du Java pur : le monde passe par {@link SumoField}, le temps par le {@link Ticker} du contexte.
 */
public final class SumoGame implements MiniGame, SumoField.Events {

    private final SumoField field;
    private final GameDisplay display;

    private MiniGameContext ctx;
    private boolean prepared;
    private boolean platformReady;
    private boolean started;
    private boolean over;
    private boolean solo;
    private final Set<UUID> alive = new LinkedHashSet<>();
    /** Les éliminations dans l'ordre : un groupe par vérification (ex æquo). */
    private final List<List<UUID>> eliminated = new ArrayList<>();
    private final Set<UUID> spectators = new LinkedHashSet<>();
    private final Map<UUID, Integer> punches = new HashMap<>();
    private final Set<UUID> immune = new HashSet<>();
    /** Les intrus qui ont l'objet, et ceux dont le pouvoir est actif. */
    private final Set<UUID> heavyOwners = new LinkedHashSet<>();
    private final Set<UUID> heavyOn = new HashSet<>();
    private final Set<UUID> toggleCooldown = new HashSet<>();
    private final List<Ticker.Handle> handles = new ArrayList<>();
    private Ticker.Handle poll;

    public SumoGame(SumoField field, GameDisplay display) {
        this.field = field;
        this.display = display;
    }

    /** Arrivée : les joueurs sont déjà protégés pendant qu'ils lisent les règles, et la plateforme est mémorisée. */
    @Override
    public void prepare(MiniGameContext context) {
        this.ctx = context;
        field.listen(this);
        field.protect(new ArrayList<>(context.participants()));
        platformReady = field.capture();
        prepared = true;
    }

    @Override
    public void start(MiniGameContext context) {
        this.ctx = context;
        if (!prepared) {
            field.listen(this);
            field.protect(new ArrayList<>(context.participants()));
            platformReady = field.capture();
        }
        started = true;
        alive.addAll(context.participants());
        solo = context.participants().size() == 1;
        if (!platformReady) {
            env().broadcast(MessageKind.ERROR, "Sumo : plateforme introuvable (/intrus verifier), l'épreuve est annulée.");
            finish(List.of(new ArrayList<>(alive)), "", "");
            return;
        }
        for (UUID intrus : context.intrus()) {
            if (alive.contains(intrus)) {
                heavyOwners.add(intrus);
                field.giveHeavyFeet(intrus); // le pouvoir est coupé au départ
            }
        }
        if (!heavyOwners.isEmpty()) {
            display.actionBar(new ArrayList<>(heavyOwners), MessageKind.ROLE,
                    "Clic droit : reculer " + SumoRules.heavyPercent() + " % moins loin");
        }
        shrinkCountdown();
        later(SumoRules.MAX_TICKS, this::endGame);
        startPolling();
    }

    @Override
    public void stop() {
        over = true;
        cancelAll();
        field.cleanup();
        // Ceux qui regardaient reprennent leur mode une fois la plateforme remise à neuf sous leurs pieds.
        if (ctx != null) {
            spectators.forEach(id -> ctx.environment().setSpectatorMode(id, false));
        }
        spectators.clear();
        display.clearCountdown();
    }

    // ------------------------------------------------- la plateforme rétrécit

    private void shrinkCountdown() {
        if (!field.hasNextShrink()) {
            return; // plus aucune couche à retirer : pas de réduction annoncée pour rien
        }
        display.countdown(audience(), MessageKind.COUNTDOWN, "Réduction de la plateforme", SumoRules.SHRINK_INTERVAL_TICKS);
        later(SumoRules.SHRINK_INTERVAL_TICKS, this::warnShrink);
    }

    private void warnShrink() {
        display.clearCountdown();
        if (field.nextShrink() == 0) {
            return; // il ne reste qu'une colonne : plus de réduction
        }
        display.sound(audience(), Sounds.BONBLOC_TICK);
        for (long at = 0, i = 0; at < SumoRules.BLINK_TICKS; at += SumoRules.BLINK_STEP_TICKS, i++) {
            boolean red = i % 2 == 0;
            later(at, () -> field.blink(red));
        }
        later(SumoRules.BLINK_TICKS, () -> {
            field.removeShrink();
            display.sound(audience(), Sounds.BONBLOC_POP);
            shrinkCountdown();
        });
    }

    // --------------------------------------------------------------- coups

    @Override
    public void hit(UUID attacker, UUID victim) {
        if (over || !started || attacker.equals(victim) || !alive.contains(attacker) || !alive.contains(victim)
                || immune.contains(victim)) {
            return;
        }
        immune.add(victim);
        later(SumoRules.HIT_IMMUNITY_TICKS, () -> immune.remove(victim));
        int count = punches.merge(attacker, 1, Integer::sum);
        field.knock(attacker, victim, SumoRules.strength(count, heavyOn.contains(victim)));
        if (count % SumoRules.EXTRA_KNOCKBACK_EACH_PUNCHES == 0) {
            display.sound(List.of(attacker), Sounds.SUMO_LEVEL_UP);
        }
        display.actionBar(List.of(attacker), MessageKind.INFO, SumoRules.punchBar(count));
    }

    @Override
    public void toggle(UUID player) {
        if (over || !started || !heavyOwners.contains(player) || !alive.contains(player) || toggleCooldown.contains(player)) {
            return;
        }
        toggleCooldown.add(player);
        later(SumoRules.TOGGLE_COOLDOWN_TICKS, () -> toggleCooldown.remove(player));
        boolean on = !heavyOn.contains(player);
        if (on) {
            heavyOn.add(player);
        } else {
            heavyOn.remove(player);
        }
        field.setHeavyFeet(player, on);
        display.sound(List.of(player), on ? Sounds.READY_ON : Sounds.READY_OFF);
        display.actionBar(List.of(player), MessageKind.ROLE, "Pieds lourds : " + (on ? "actifs" : "coupés"));
    }

    @Override
    public void left(UUID player) {
        if (over || !alive.contains(player)) {
            return;
        }
        eliminate(List.of(player));
    }

    // ------------------------------------------------------ éliminations

    private void startPolling() {
        if (poll != null) {
            poll.cancel();
        }
        poll = ctx.ticker().schedule(SumoRules.POLL_TICKS, () -> {
            checkFallen();
            if (!over) {
                startPolling();
            }
        });
    }

    private void checkFallen() {
        if (over) {
            return;
        }
        Set<UUID> fallen = field.fallen(new ArrayList<>(alive));
        List<UUID> batch = alive.stream().filter(fallen::contains).toList();
        if (!batch.isEmpty()) {
            eliminate(batch);
        }
    }

    /** Élimine ces joueurs ensemble (ex æquo) et termine l'épreuve s'il ne reste plus assez de joueurs. */
    private void eliminate(List<UUID> batch) {
        List<UUID> group = new ArrayList<>();
        for (UUID id : batch) {
            if (alive.remove(id)) {
                group.add(id);
            }
        }
        if (group.isEmpty()) {
            return;
        }
        eliminated.add(group);
        for (UUID id : group) {
            spectators.add(id);
            heavyOn.remove(id);
            display.title(List.of(id), MessageKind.LOSS, "Éliminé", "Il reste " + alive.size() + " joueur" + (alive.size() > 1 ? "s" : ""));
            display.sound(List.of(id), Sounds.BONBLOC_FALL);
            env().broadcast(MessageKind.ALERT, env().name(id) + " est tombé");
            env().setSpectatorMode(id, true);
            field.spectate(id);
        }
        if (alive.size() <= (solo ? 0 : 1)) {
            endGame();
        }
    }

    // --------------------------------------------------------------- fin

    private void endGame() {
        if (over) {
            return;
        }
        // Les survivants sont premiers (ex æquo si le temps est écoulé), puis les éliminés du dernier au premier groupe.
        // Si tous les derniers tombent ensemble, ils partagent la première place.
        List<List<UUID>> groups = new ArrayList<>();
        if (!alive.isEmpty()) {
            groups.add(new ArrayList<>(alive));
        }
        for (int i = eliminated.size() - 1; i >= 0; i--) {
            groups.add(eliminated.get(i));
        }
        ctx.stopMusic();
        display.sound(audience(), Sounds.END_SFX);
        display.sound(audience(), Sounds.END_VOICE);
        List<UUID> winners = groups.isEmpty() ? List.of() : groups.get(0);
        String names = winners.stream().map(env()::name).collect(Collectors.joining(", "));
        finish(groups, winners.size() > 1 ? "Survivants :" : "Survivant :", names);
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
        ctx.ticker().schedule(names.isEmpty() ? 0 : SumoRules.END_TITLE_TICKS, () -> ctx.finish(groups));
    }

    // ------------------------------------------------------------- outils

    private GameEnvironment env() {
        return ctx.environment();
    }

    private List<UUID> audience() {
        return env().onlinePlayers();
    }

    private void later(long ticks, Runnable task) {
        // Les tâches déjà exécutées sont retirées : les coups ne font pas grossir la liste.
        Ticker.Handle[] self = new Ticker.Handle[1];
        self[0] = ctx.ticker().schedule(ticks, () -> {
            handles.remove(self[0]);
            if (!over) {
                task.run();
            }
        });
        handles.add(self[0]);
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
