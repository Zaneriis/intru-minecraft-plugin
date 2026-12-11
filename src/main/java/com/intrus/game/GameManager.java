package com.intrus.game;

import com.intrus.config.ConfigService;
import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.roster.Roster;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.vote.VotePhase;
import java.util.ArrayList;
import java.util.LinkedHashSet;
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
    private final Roster roster;
    /** Joueurs mis en spectateur par la partie en cours : arrivés en cours de route ou exclus par l'admin. */
    private final Set<UUID> watching = new LinkedHashSet<>();
    private VotePhase votePhase = VotePhase.NONE;
    private GameDisplay display = GameDisplay.NONE;
    private Teleporter teleporter = Teleporter.NONE;
    private SetupChecker setup = SetupChecker.NONE;
    private GameSession session;

    public GameManager(
            ConfigService config,
            GameEnvironment env,
            Ticker ticker,
            MiniGameRegistry registry,
            Random random,
            Roster roster) {
        this.config = config;
        this.env = env;
        this.ticker = ticker;
        this.registry = registry;
        this.random = random;
        this.roster = roster;
    }

    public void setDisplay(GameDisplay display) {
        this.display = display;
    }

    public void setTeleporter(Teleporter teleporter) {
        this.teleporter = teleporter;
    }

    public void setSetup(SetupChecker setup) {
        this.setup = setup;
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

    public boolean hasResourcePack(UUID player) {
        return env.hasResourcePack(player);
    }

    public boolean isResourcePackStatusUnknown(UUID player) {
        return env.isResourcePackStatusUnknown(player);
    }

    public Roster roster() {
        return roster;
    }

    /** {@code /intrus start} : une partie complète avec tous les joueurs connectés qui ne sont pas spectateurs. */
    public Result start(boolean force) {
        if (session().isPresent()) {
            return new Result(false, "Une partie est déjà en cours.");
        }
        List<UUID> players = roster.players(env.onlinePlayers());
        List<String> withoutPack = players.stream()
                .filter(p -> !env.hasResourcePack(p) && !env.isResourcePackStatusUnknown(p))
                .map(env::name)
                .toList();
        List<String> unknownPack = players.stream()
                .filter(env::isResourcePackStatusUnknown)
                .map(env::name)
                .toList();
        StartChecks.Report base = StartChecks.check(
                players.size(), MIN_PLAYERS, MAX_PLAYERS, config.settings().resourcePackRequired(), withoutPack,
                unknownPack);
        // Arènes posées par l'admin : la salle du conseil bloque, une épreuve incomplète est seulement retirée de la roue.
        List<String> blockers = new ArrayList<>(base.blockers());
        blockers.addAll(setup.councilBlockers(players.size()));
        List<String> warnings = new ArrayList<>(base.warnings());
        // Clé games : seules les vraies épreuves activées comptent (liste vide = toutes).
        java.util.Set<String> enabled = config.enabledGames();
        java.util.function.Predicate<String> allowed = id -> enabled.isEmpty() || enabled.contains(id);
        if (!enabled.isEmpty()) {
            boolean anyPlayable = enabled.stream().anyMatch(id -> registry.get(id).map(e -> !e.debugOnly()).orElse(false)
                    && setup.isPlayable(id));
            if (!anyPlayable) {
                return new Result(false, "Aucune épreuve activée n'est jouable (clé games : "
                        + String.join(", ", enabled) + "). /intrus verifier ou /intrus config games all.");
            }
        }
        List<String> removed = registry.ids().stream()
                .filter(id -> registry.get(id).map(e -> !e.debugOnly()).orElse(false) && !setup.isPlayable(id) && allowed.test(id))
                .toList();
        boolean realPlayable = registry.ids().stream()
                .anyMatch(id -> registry.get(id).map(e -> !e.debugOnly()).orElse(false) && setup.isPlayable(id));
        boolean hasMock = registry.ids().stream().anyMatch(id -> registry.get(id).map(e -> e.debugOnly()).orElse(false));
        // Sans aucune vraie épreuve jouable, la partie se joue avec les épreuves factices : rien à signaler.
        if (!removed.isEmpty() && (realPlayable || !hasMock)) {
            warnings.add("Épreuve(s) retirée(s) de la roue, arène incomplète : " + String.join(", ", removed)
                    + " (/intrus verifier).");
        }
        StartChecks.Report report = new StartChecks.Report(blockers, warnings);
        if (!report.canStart(force)) {
            List<String> all = new ArrayList<>(report.blockers());
            all.addAll(report.warnings());
            String hint = report.blockers().isEmpty() ? " (/intrus start force pour passer outre)" : "";
            return new Result(false, "Lancement refusé : " + String.join(" ", all) + hint);
        }
        List<String> plan = registry.draw(random, config.settings().rounds(),
                id -> setup.isPlayable(id) && allowed.test(id));
        if (plan.isEmpty()) {
            return new Result(false, "Aucune épreuve complète : /intrus verifier.");
        }
        launch(players, plan, MIN_PLAYERS);
        return new Result(true, "Partie lancée : " + plan.size() + " manche(s), " + players.size() + " joueurs.");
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
        List<UUID> players = roster.players(env.onlinePlayers());
        if (players.isEmpty() || players.size() > MAX_PLAYERS) {
            return new Result(false, "Il faut entre 1 et " + MAX_PLAYERS + " joueurs connectés, spectateurs exclus.");
        }
        launch(players, List.of(gameId), 1);
        return new Result(true, "Épreuve « " + gameId + " » lancée seule.");
    }

    /**
     * {@code /intrus tester <épreuve> [intrus <joueur>]} : joue cette épreuve seule, comme {@link #force}, mais
     * seulement si son arène est complète (sinon on testerait dans le vide), avec un intrus imposé au besoin.
     */
    public Result tester(String gameId, UUID intrus) {
        if (registry.get(gameId).isEmpty()) {
            return new Result(false, "Épreuve inconnue : " + gameId + " (disponibles : " + String.join(", ", registry.ids()) + ")");
        }
        if (!setup.isPlayable(gameId)) {
            return new Result(false, "L'arène de « " + gameId + " » est incomplète : /intrus verifier, puis /intrus setup " + gameId + ".");
        }
        Result launched = force(gameId);
        if (!launched.ok() || intrus == null) {
            return launched;
        }
        Result imposed = setIntrus(Set.of(intrus));
        if (!imposed.ok()) {
            return new Result(true, launched.message() + " Intrus non imposé : " + imposed.message());
        }
        return new Result(true, launched.message() + " Intrus imposé : " + env.name(intrus) + ".");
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

    /** Un joueur clique son objet « prêt ». Faux si aucune partie n'attend de « prêt » ou qu'il n'y joue pas. */
    public boolean toggleReady(UUID player) {
        return session().map(s -> s.toggleReady(player)).orElse(false);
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

    /**
     * Un joueur se connecte. Pendant une partie il devient spectateur jusqu'à la fin ; hors partie il est
     * simplement inscrit (tout joueur connecté l'est automatiquement).
     */
    public void onJoin(UUID player) {
        Optional<GameSession> current = session();
        if (current.isEmpty()) {
            env.setSpectatorMode(player, false);
            return;
        }
        if (current.get().players().contains(player)) {
            // Un tick plus tard : les autres écouteurs de connexion (nettoyage de l'objet « prêt ») passent d'abord.
            GameSession s = current.get();
            ticker.schedule(1, () -> s.onPlayerJoin(player));
            return;
        }
        watching.add(player);
        env.setSpectatorMode(player, true);
        env.send(player, MessageKind.ALERT, "Une partie est en cours : tu regardes en spectateur jusqu'à la fin.");
    }

    /** Un joueur se déconnecte : la partie en cours le note (classé dernier, intrus remplacé, « prêt » revérifié). */
    public void onQuit(UUID player) {
        session().ifPresent(s -> s.onPlayerQuit(player));
    }

    /**
     * {@code /intrus spectateur} et {@code /intrus joueur}. Un joueur déjà dans la partie en cours ne peut pas
     * changer de statut avant la fin.
     */
    public Result setSpectator(UUID player, String name, boolean spectator) {
        Optional<GameSession> current = session();
        if (current.isPresent() && current.get().players().contains(player)) {
            return new Result(false, name + " joue la partie en cours : /intrus stop d'abord.");
        }
        boolean changed = roster.setSpectator(player, spectator);
        if (current.isPresent() && spectator) {
            watching.add(player);
            env.setSpectatorMode(player, true);
        }
        String now = spectator ? "spectateur" : "joueur";
        if (!changed && !spectator && watching.contains(player)) {
            return new Result(false, name + " regarde jusqu'à la fin de la partie (arrivé en cours de route), puis il jouera.");
        }
        if (!changed) {
            return new Result(false, name + " est déjà " + now + ".");
        }
        if (current.isPresent() && !spectator) {
            return new Result(true, name + " est de nouveau joueur : il jouera à la prochaine partie.");
        }
        return new Result(true, name + " est maintenant " + now + ".");
    }

    /** Joueurs et spectateurs connectés, pour {@code /intrus liste}. */
    public record Listing(List<UUID> players, List<UUID> spectators) {}

    public Listing listing() {
        List<UUID> online = env.onlinePlayers();
        Set<UUID> late = Set.copyOf(watching);
        List<UUID> spectators = online.stream()
                .filter(p -> roster.isSpectator(p) || late.contains(p))
                .toList();
        List<UUID> players = online.stream().filter(p -> !spectators.contains(p)).toList();
        return new Listing(players, spectators);
    }

    private void launch(List<UUID> players, List<String> plan, int minPlayers) {
        watching.clear();
        env.onlinePlayers().stream()
                .filter(p -> !players.contains(p))
                .forEach(watching::add);
        watching.forEach(p -> env.setSpectatorMode(p, true));
        session = new GameSession(
                config.settings(), env, ticker, registry, votePhase, display, teleporter, random, players, plan,
                minPlayers, this::releaseSpectators);
        session.start();
    }

    /** Fin de partie : tous ceux qui regardaient reprennent leur mode de jeu. */
    private void releaseSpectators() {
        watching.forEach(p -> env.setSpectatorMode(p, false));
        watching.clear();
    }
}
