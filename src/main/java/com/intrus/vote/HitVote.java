package com.intrus.vote;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.IntSupplier;

/**
 * Le vote par coup (document : « Étape 7 : le vote »). 3 s après l'arrivée dans la salle du conseil un message
 * annonce qu'il faut trouver l'intrus, puis les joueurs ont {@code voteSeconds} secondes (compte à rebours dans
 * la boss bar) pour frapper le joueur qu'ils accusent. On peut changer son vote en frappant un autre joueur
 * jusqu'à la fin. Le joueur frappé ne prend aucun dégât : c'est l'écouteur Bukkit qui l'annule.
 *
 * <p>Sans dépendance à Bukkit : le serveur arrive par {@link GameEnvironment}, le temps par {@link Ticker} et
 * l'affichage par {@link GameDisplay}.
 */
public final class HitVote implements VotePhase {

    /** Délai entre l'arrivée dans la salle du conseil et l'annonce du vote. */
    public static final long INTRO_TICKS = 60;

    /** Quand tous les votants ont voté, le vote se termine après ce court délai (le dernier vote reste visible). */
    public static final long ALL_VOTED_TICKS = 20;

    /** La barre d'action disparaît seule au bout de quelques secondes : on la renvoie chaque seconde. */
    public static final long REFRESH_TICKS = 20;

    private final GameDisplay display;
    private final IntSupplier voteSeconds;

    private GameEnvironment env;
    private Ticker ticker;
    private BiConsumer<Map<UUID, UUID>, Collection<UUID>> done;
    private Set<UUID> voters = Set.of();
    private Set<UUID> intrus = Set.of();
    private boolean closing;
    private final Map<UUID, UUID> votes = new LinkedHashMap<>();
    private boolean active;
    private boolean open;
    private int token;
    private Ticker.Handle pending;
    private Ticker.Handle refreshTask;

    public HitVote(GameDisplay display, IntSupplier voteSeconds) {
        this.display = display;
        this.voteSeconds = voteSeconds;
    }

    @Override
    public void start(
            Collection<UUID> voters,
            Set<UUID> intrus,
            GameEnvironment environment,
            Ticker ticker,
            BiConsumer<Map<UUID, UUID>, Collection<UUID>> done) {
        cancel();
        int mine = ++token;
        this.env = environment;
        this.ticker = ticker;
        this.done = done;
        this.voters = new LinkedHashSet<>(voters);
        this.intrus = Set.copyOf(intrus);
        this.closing = false;
        this.votes.clear();
        this.active = true;
        pending = ticker.schedule(INTRO_TICKS, () -> open(mine));
    }

    private void open(int mine) {
        if (mine != token) {
            return;
        }
        open = true;
        long ticks = voteSeconds.getAsInt() * 20L;
        env.broadcast(MessageKind.VOTE, "Qui est l'intrus ? Frappe le joueur que tu accuses (" + voteSeconds.getAsInt() + " s).");
        // Le même message à l'écran, pour ceux qui ne regardent pas le chat.
        display.title(env.onlinePlayers(), MessageKind.VOTE, "Qui est l'intrus ?", "Frappe le joueur pour l'accuser");
        display.sound(env.onlinePlayers(), Sounds.VOTE_CALL);
        display.countdown(env.onlinePlayers(), MessageKind.VOTE, "Vote", ticks);
        display.marks(voters, Set.of());
        refresh(mine);
        pending = ticker.schedule(ticks, () -> close(mine));
    }

    /** Renvoie la barre d'action de chaque votant : ce qu'il doit faire, ou qui il accuse. */
    private void refresh(int mine) {
        if (mine != token || !open) {
            return;
        }
        for (UUID voter : voters) {
            UUID target = votes.get(voter);
            String text = target == null ? "Frappe le joueur que tu accuses" : "Joueur accusé : " + env.name(target);
            display.actionBar(List.of(voter), MessageKind.VOTE, text);
        }
        display.accusations(votes); // renvoyé chaque seconde : le serveur réécrit les états du joueur quand il bouge
        refreshTask = ticker.schedule(REFRESH_TICKS, () -> refresh(mine));
    }

    /** Vrai tant que {@code player} peut voter : l'écouteur annule alors les dégâts de son coup. */
    public boolean isVoting(UUID player) {
        return open && voters.contains(player);
    }

    /**
     * Un coup de {@code attacker} sur {@code victim}. Enregistre (ou change) son vote si les deux jouent la
     * partie. Rend vrai si le coup était un vote en cours, même sans effet (frapper un spectateur par exemple).
     */
    public boolean hit(UUID attacker, UUID victim) {
        if (!isVoting(attacker)) {
            return false;
        }
        if (voters.contains(victim) && !attacker.equals(victim)) {
            votes.put(attacker, victim);
            display.sound(List.of(attacker), Sounds.VOTE_CAST);
            display.actionBar(List.of(attacker), MessageKind.VOTE, "Joueur accusé : " + env.name(victim));
            display.marks(voters, votes.keySet());
            display.accusations(votes);
            closeEarlyIfEveryoneVoted();
        }
        return true;
    }

    /**
     * Tous les votants connectés ont voté, l'intrus compris (son vote est sans effet, mais l'attendre évite de
     * révéler son rôle par la fin anticipée du chrono) : inutile d'attendre la fin du chrono. Un joueur qui a changé son vote reste pris en compte jusqu'à la fermeture.
     */
    private void closeEarlyIfEveryoneVoted() {
        if (closing) {
            return;
        }
        List<UUID> online = env.onlinePlayers();
        List<UUID> expected = voters.stream().filter(online::contains).toList();
        if (expected.isEmpty() || !expected.stream().allMatch(votes::containsKey)) {
            return;
        }
        closing = true;
        int mine = token;
        if (pending != null) {
            pending.cancel();
        }
        pending = ticker.schedule(ALL_VOTED_TICKS, () -> close(mine));
    }

    private void close(int mine) {
        if (mine != token || !open) {
            return;
        }
        Map<UUID, UUID> result = new LinkedHashMap<>(votes);
        // Un votant déconnecté en cours de vote n'est pas pénalisé pour son abstention.
        List<UUID> online = env.onlinePlayers();
        Collection<UUID> who = new LinkedHashSet<>(voters);
        who.removeIf(id -> !online.contains(id) && !votes.containsKey(id));
        BiConsumer<Map<UUID, UUID>, Collection<UUID>> callback = done;
        tearDown();
        token++;
        callback.accept(result, who);
    }

    @Override
    public void cancel() {
        if (!active) {
            return;
        }
        token++;
        tearDown();
    }

    private void tearDown() {
        boolean wasOpen = open;
        active = false;
        open = false;
        if (pending != null) {
            pending.cancel();
            pending = null;
        }
        if (refreshTask != null) {
            refreshTask.cancel();
            refreshTask = null;
        }
        if (wasOpen) {
            display.actionBar(voters, MessageKind.VOTE, "");
            display.clearMarks();
            display.clearAccusations();
            display.clearCountdown();
        }
    }
}
