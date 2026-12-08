package com.intrus.game;

import com.intrus.config.ConfigService;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.vote.VotePhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Lance et arrête la partie : une seule à la fois sur le serveur. */
public final class GameManager {

    public static final int MIN_PLAYERS = 3;
    public static final int MAX_PLAYERS = 15;

    /** Réponse d'une commande : {@code ok} dit si l'action a eu lieu, {@code message} est à montrer à l'hôte. */
    public record Result(boolean ok, String message) {}

    private final ConfigService config;
    private final GameEnvironment env;
    private final Ticker ticker;
    private final MiniGameRegistry registry;
    private final Random random;
    private VotePhase votePhase = VotePhase.NONE;
    private GameSession session;

    public GameManager(
            ConfigService config, GameEnvironment env, Ticker ticker, MiniGameRegistry registry, Random random) {
        this.config = config;
        this.env = env;
        this.ticker = ticker;
        this.registry = registry;
        this.random = random;
    }

    public void setVotePhase(VotePhase votePhase) {
        this.votePhase = votePhase;
    }

    public MiniGameRegistry registry() {
        return registry;
    }

    public Optional<GameSession> session() {
        return Optional.ofNullable(session).filter(s -> !s.isOver());
    }

    /** {@code /intrus start} : une partie complète avec tous les joueurs connectés. */
    public Result start() {
        if (session().isPresent()) {
            return new Result(false, "Une partie est déjà en cours.");
        }
        List<UUID> players = env.onlinePlayers();
        if (players.size() < MIN_PLAYERS) {
            return new Result(false, "Il faut au moins " + MIN_PLAYERS + " joueurs connectés.");
        }
        if (players.size() > MAX_PLAYERS) {
            return new Result(false, "Il y a trop de joueurs : " + MAX_PLAYERS + " au maximum.");
        }
        List<String> plan = registry.draw(random, config.settings().rounds());
        if (plan.isEmpty()) {
            return new Result(false, "Aucune épreuve n'est enregistrée.");
        }
        launch(players, plan, MIN_PLAYERS);
        return new Result(true, "Partie lancée : " + plan.size() + " manche(s).");
    }

    /**
     * {@code /intrus force <épreuve>} (debug) : une partie d'une seule manche sur cette épreuve, même avec un
     * seul joueur, sans passer par la roue.
     */
    public Result force(String gameId) {
        if (session().isPresent()) {
            return new Result(false, "Une partie est déjà en cours : /intrus stop d'abord.");
        }
        if (registry.get(gameId).isEmpty()) {
            return new Result(false, "Épreuve inconnue : " + gameId + " (disponibles : " + String.join(", ", registry.ids()) + ")");
        }
        List<UUID> players = env.onlinePlayers();
        if (players.isEmpty() || players.size() > MAX_PLAYERS) {
            return new Result(false, "Il faut entre 1 et " + MAX_PLAYERS + " joueurs connectés.");
        }
        launch(players, List.of(gameId), 1);
        return new Result(true, "Épreuve « " + gameId + " » lancée seule.");
    }

    public Result stop() {
        Optional<GameSession> current = session();
        if (current.isEmpty()) {
            return new Result(false, "Aucune partie en cours.");
        }
        current.get().stop();
        return new Result(true, "Partie arrêtée.");
    }

    public Result skip() {
        Optional<GameSession> current = session();
        if (current.isEmpty()) {
            return new Result(false, "Aucune partie en cours.");
        }
        GameSession.Phase before = current.get().phase();
        current.get().skip();
        return new Result(true, "Étape passée (" + before + ").");
    }

    public Result setIntrus(Set<UUID> chosen) {
        Optional<GameSession> current = session();
        if (current.isEmpty()) {
            return new Result(false, "Aucune partie en cours.");
        }
        if (chosen.isEmpty() || !current.get().players().containsAll(chosen)) {
            return new Result(false, "Ces joueurs ne participent pas à la partie.");
        }
        if (!env.onlinePlayers().containsAll(chosen)) {
            return new Result(false, "Ces joueurs ne sont pas connectés : un intrus absent ne pourrait pas jouer.");
        }
        current.get().setIntrus(chosen);
        return new Result(true, chosen.size() + " intrus imposé(s).");
    }

    /** Résumé pour {@code /intrus status}. */
    public String status() {
        Optional<GameSession> current = session();
        if (current.isEmpty()) {
            return "Aucune partie en cours.";
        }
        GameSession s = current.get();
        List<String> intrusNames = new ArrayList<>();
        s.intrus().forEach(id -> intrusNames.add(env.name(id)));
        return "Manche " + s.round() + "/" + s.totalRounds() + ", étape " + s.phase()
                + ", intrus : " + String.join(", ", intrusNames);
    }

    private void launch(List<UUID> players, List<String> plan, int minPlayers) {
        session = new GameSession(
                config.settings(), env, ticker, registry, votePhase, random, players, plan, minPlayers, () -> {});
        session.start();
    }
}
