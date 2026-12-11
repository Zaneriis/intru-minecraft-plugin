package com.intrus.minigame.infection;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * L'Infection (document : « Épreuve 1 : Infection »). Un patient zéro est tiré après 5 s (jamais l'intrus) ; chaque
 * coup d'un infecté sur un survivant l'infecte. L'épreuve s'arrête quand il reste un survivant ou après 5 min. Le
 * classement suit l'ordre d'infection : le dernier survivant gagne le plus, le premier infecté le moins, le patient
 * zéro reçoit la moyenne. L'intrus règle sa vitesse avec 4 objets invisibles pour les autres.
 *
 * <p>Du Java pur : le monde passe par {@link InfectionField}, le temps par le {@link Ticker} du contexte.
 */
public final class InfectionGame implements MiniGame, InfectionField.Events {

    private final InfectionField field;
    private final GameDisplay display;
    private final Random random;

    private MiniGameContext ctx;
    private boolean prepared;
    private boolean started;
    private boolean over;
    private boolean zeroDrawn;
    private UUID patientZero;
    private final Set<UUID> alive = new LinkedHashSet<>();
    /** Les infectés dans l'ordre d'infection, le patient zéro en tête. */
    private final List<UUID> infected = new ArrayList<>();
    private final Map<UUID, Integer> speedLevel = new HashMap<>();
    private final List<Ticker.Handle> handles = new ArrayList<>();

    public InfectionGame(InfectionField field, GameDisplay display, Random random) {
        this.field = field;
        this.display = display;
        this.random = random;
    }

    /** Arrivée : les joueurs sont déjà protégés pendant qu'ils lisent les règles. */
    @Override
    public void prepare(MiniGameContext context) {
        this.ctx = context;
        field.listen(this);
        field.protect(new ArrayList<>(context.participants()));
        prepared = true;
    }

    @Override
    public void start(MiniGameContext context) {
        this.ctx = context;
        if (!prepared) {
            field.listen(this);
        }
        field.protect(new ArrayList<>(context.participants()));
        started = true;
        alive.addAll(context.participants());
        for (UUID intrus : context.intrus()) {
            if (alive.contains(intrus)) {
                speedLevel.put(intrus, 0);
                field.giveSpeedItems(intrus);
                field.setSpeed(intrus, 1.0);
            }
        }
        if (!context.intrus().isEmpty()) {
            display.actionBar(context.intrus(), MessageKind.ROLE, "Ton pouvoir : 4 objets pour régler ta vitesse");
        }
        display.countdown(audience(), MessageKind.INFO, "Un joueur va être infecté", InfectionRules.PATIENT_ZERO_TICKS);
        later(InfectionRules.PATIENT_ZERO_TICKS, this::drawPatientZero);
        later(InfectionRules.MAX_TICKS, this::timeUp);
        later(InfectionRules.MAX_TICKS - InfectionRules.GLOW_TICKS, this::lastSeconds);
        infoLoop();
    }

    @Override
    public void stop() {
        over = true;
        cancelAll();
        display.clearCountdown();
        display.highlight(new ArrayList<>(infected), false);
        field.cleanup();
    }

    // ------------------------------------------------------------ déroulé

    private void drawPatientZero() {
        List<UUID> candidates = new ArrayList<>();
        for (UUID id : alive) {
            if (!ctx.intrus().contains(id) && ctx.environment().onlinePlayers().contains(id)) {
                candidates.add(id);
            }
        }
        zeroDrawn = true;
        if (candidates.isEmpty()) {
            env().broadcast(MessageKind.ALERT, "Infection : personne ne peut être patient zéro, l'épreuve s'arrête.");
            end();
            return;
        }
        patientZero = candidates.get(random.nextInt(candidates.size()));
        display.clearCountdown();
        display.countdown(audience(), MessageKind.COUNTDOWN, "Temps restant", InfectionRules.MAX_TICKS - InfectionRules.PATIENT_ZERO_TICKS);
        infect(patientZero, null);
    }

    /** {@code by} est nul pour le patient zéro et pour un remplaçant tiré d'office. */
    private void infect(UUID victim, UUID by) {
        infected.add(victim);
        field.infect(victim);
        field.glow(List.of(victim), false);
        applySpeed(victim);
        display.highlight(List.of(victim), true);
        for (int i = 0; i < InfectionRules.PARTICLE_BURSTS; i++) {
            later(i * InfectionRules.PARTICLE_INTERVAL, () -> field.particles(victim));
        }
        display.sound(audience(), Sounds.INFECTION_CONVERT);
        if (by == null) {
            display.title(List.of(victim), MessageKind.LOSS, "Infecté !", "Tu es le patient zéro");
            env().broadcast(MessageKind.ALERT, env().name(victim) + " est le patient zéro");
        } else {
            display.title(List.of(victim), MessageKind.LOSS, "Infecté !", "Par " + env().name(by));
            env().broadcast(MessageKind.ALERT, env().name(victim) + " a été infecté par " + env().name(by));
        }
        checkEnd();
    }

    @Override
    public void hit(UUID attacker, UUID victim) {
        if (over || !started || !zeroDrawn) {
            return;
        }
        if (infected.contains(attacker) && alive.contains(attacker) && alive.contains(victim) && !infected.contains(victim)) {
            infect(victim, attacker);
        }
    }

    @Override
    public void speedChosen(UUID player, int level) {
        if (over || !speedLevel.containsKey(player) || level < 0 || level >= InfectionRules.INTRUS_SPEEDS.length) {
            return;
        }
        speedLevel.put(player, level);
        applySpeed(player);
        display.actionBar(List.of(player), MessageKind.ROLE, speedText(player));
    }

    @Override
    public void left(UUID player) {
        if (over || !alive.remove(player)) {
            return;
        }
        speedLevel.remove(player);
        if (!zeroDrawn) {
            return;
        }
        // Plus aucun infecté en jeu : un survivant est infecté d'office pour que l'épreuve continue.
        boolean anyInfected = alive.stream().anyMatch(infected::contains);
        if (!anyInfected && survivors().size() > 1) {
            List<UUID> pool = survivors().stream().filter(id -> !ctx.intrus().contains(id)).toList();
            if (!pool.isEmpty()) {
                infect(pool.get(random.nextInt(pool.size())), null);
                return;
            }
        }
        checkEnd();
    }

    private void applySpeed(UUID id) {
        double intrus = InfectionRules.INTRUS_SPEEDS[speedLevel.getOrDefault(id, 0)];
        field.setSpeed(id, InfectionRules.speed(intrus, infected.contains(id)));
    }

    /** Un survivant est un joueur en jeu qui n'est pas infecté. */
    private List<UUID> survivors() {
        return alive.stream().filter(id -> !infected.contains(id)).toList();
    }

    private void checkEnd() {
        if (!over && zeroDrawn && survivors().size() <= 1) {
            end();
        }
    }

    // ------------------------------------------------- 30 dernières secondes

    private void lastSeconds() {
        field.glow(survivors(), true);
        beat(InfectionRules.GLOW_TICKS);
    }

    private void beat(long remaining) {
        display.sound(audience(), Sounds.INFECTION_HEARTBEAT);
        long next = InfectionRules.heartbeatInterval(remaining);
        if (remaining - next > 0) {
            later(next, () -> beat(remaining - next));
        }
    }

    private void infoLoop() {
        if (over) {
            return;
        }
        List<UUID> survivors = survivors();
        String general = "Survivants : " + survivors.size() + " · Infectés : " + infected.stream().filter(alive::contains).count();
        Set<UUID> intrusPlaying = new LinkedHashSet<>(speedLevel.keySet());
        List<UUID> others = audience().stream().filter(id -> !intrusPlaying.contains(id)).toList();
        display.actionBar(others, MessageKind.INFO, general);
        for (UUID id : intrusPlaying) {
            display.actionBar(List.of(id), MessageKind.ROLE, speedText(id) + " · " + general);
        }
        later(InfectionRules.INFO_INTERVAL, this::infoLoop);
    }

    private String speedText(UUID id) {
        return "Vitesse " + InfectionRules.speedLabel(InfectionRules.INTRUS_SPEEDS[speedLevel.getOrDefault(id, 0)]);
    }

    // --------------------------------------------------------------- fin

    private void timeUp() {
        if (!zeroDrawn) {
            return;
        }
        end();
    }

    private void end() {
        if (over) {
            return;
        }
        // Les survivants sont premiers (ex æquo), puis les infectés du dernier au premier infecté ; le patient zéro
        // est glissé au milieu pour l'affichage : la partie lui donne la moyenne des points.
        List<List<UUID>> groups = new ArrayList<>();
        List<UUID> survivors = new ArrayList<>(survivors());
        if (!survivors.isEmpty()) {
            groups.add(survivors);
        }
        for (int i = infected.size() - 1; i >= 0; i--) {
            UUID id = infected.get(i);
            if (!id.equals(patientZero) && alive.contains(id)) {
                groups.add(new ArrayList<>(List.of(id)));
            }
        }
        if (patientZero != null && alive.contains(patientZero)) {
            groups.add(Math.max(survivors.isEmpty() ? 0 : 1, groups.size() / 2), new ArrayList<>(List.of(patientZero)));
        }
        over = true;
        cancelAll();
        display.clearCountdown();
        display.sound(audience(), Sounds.END_SFX);
        display.sound(audience(), Sounds.END_VOICE);
        String names = survivors.stream().map(env()::name).collect(Collectors.joining(", "));
        if (!names.isEmpty()) {
            display.title(audience(), survivors.size() > 1 ? "Survivants :" : "Survivant :", names);
        }
        // Un patient zéro parti n'est pas dans le classement : pas de joueur « moyenné » dans ce cas.
        UUID averaged = patientZero != null && alive.contains(patientZero) ? patientZero : null;
        // La partie nous arrêtera (stop) en recevant le classement : on le rend après la pause du titre.
        ctx.ticker().schedule(names.isEmpty() ? 0 : InfectionRules.END_TITLE_TICKS, () -> {
            if (averaged == null) {
                ctx.finish(groups);
            } else {
                ctx.finish(groups, averaged);
            }
        });
    }

    // ------------------------------------------------------------- outils

    private GameEnvironment env() {
        return ctx.environment();
    }

    private List<UUID> audience() {
        return env().onlinePlayers();
    }

    private void later(long ticks, Runnable task) {
        // Les tâches déjà exécutées sont retirées : les boucles (infos, battements) n'empilent pas de poignées.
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
    }
}
