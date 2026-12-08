package com.intrus.game;

import com.intrus.config.GameSettings;
import com.intrus.draw.IntrusDraw;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.score.Placement;
import com.intrus.score.ScoreBook;
import com.intrus.score.VoteResolver;
import com.intrus.vote.VotePhase;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Une partie, de l'arrivée dans la salle du conseil au classement final (document : « Déroulé d'une
 * partie », étapes 2 à 10). Aucune dépendance directe à Bukkit : le serveur arrive par
 * {@link GameEnvironment} et le temps par {@link Ticker}, ce qui permet de tester toute la boucle.
 *
 * <p>Boucle d'une manche : COUNCIL (tirage de l'intrus) → WHEEL (épreuve tirée) → BRIEFING (règles) → RUNNING
 * (épreuve) → VOTE (vote et révélation) → manche suivante ou fin.
 */
public final class GameSession {

    public enum Phase {
        COUNCIL,
        WHEEL,
        BRIEFING,
        RUNNING,
        VOTE,
        ENDED
    }

    static final long WHEEL_TICKS = 80; // environ 4 s, étape 3
    static final long BRIEFING_TICKS = 100; // 5 s de règles ; le système « prêt » arrive à la PR « Affichages »
    static final long BETWEEN_ROUNDS_TICKS = 60;

    private final GameSettings settings;
    private final GameEnvironment env;
    private final Ticker ticker;
    private final MiniGameRegistry registry;
    private final VotePhase votePhase;
    private final Random random;
    private final Set<UUID> players;
    private final List<String> plan;
    private final int minPlayers;
    private final Runnable onEnd;
    private final ScoreBook<UUID> scores;

    private Phase phase = Phase.COUNCIL;
    private int round;
    private Set<UUID> intrus = new LinkedHashSet<>();
    private Set<UUID> forcedIntrus = new LinkedHashSet<>();
    private Ticker.Handle pending;
    private MiniGame currentGame;
    private List<UUID> participants = List.of();
    private int runToken;
    private int voteToken;

    public GameSession(
            GameSettings settings,
            GameEnvironment env,
            Ticker ticker,
            MiniGameRegistry registry,
            VotePhase votePhase,
            Random random,
            Collection<UUID> players,
            List<String> plan,
            int minPlayers,
            Runnable onEnd) {
        this.settings = settings;
        this.env = env;
        this.ticker = ticker;
        this.registry = registry;
        this.votePhase = votePhase;
        this.random = random;
        this.players = new LinkedHashSet<>(players);
        this.plan = List.copyOf(plan);
        this.minPlayers = minPlayers;
        this.onEnd = onEnd;
        this.scores = new ScoreBook<>(settings.startScore());
    }

    // ------------------------------------------------------------------ état

    public Phase phase() {
        return phase;
    }

    public int round() {
        return round;
    }

    public int totalRounds() {
        return plan.size();
    }

    public Set<UUID> intrus() {
        return Set.copyOf(intrus);
    }

    public Set<UUID> players() {
        return Set.copyOf(players);
    }

    public ScoreBook<UUID> scores() {
        return scores;
    }

    public boolean isOver() {
        return phase == Phase.ENDED;
    }

    // ----------------------------------------------------------- commandes

    public void start() {
        players.forEach(scores::register);
        env.broadcast("L'intrus : la partie commence ! " + plan.size() + " manche(s), " + players.size() + " joueurs.");
        nextRound();
    }

    /** Arrête la partie tout de suite, sans classement. */
    public void stop() {
        if (phase == Phase.ENDED) {
            return;
        }
        cancelPending();
        stopCurrentGame();
        votePhase.cancel();
        runToken++;
        voteToken++;
        env.broadcast("La partie est arrêtée.");
        phase = Phase.ENDED;
        onEnd.run();
    }

    /** Passe à l'étape suivante (debug). Dans une épreuve, tous les joueurs sont ex æquo ; au vote, personne ne vote. */
    public void skip() {
        switch (phase) {
            case COUNCIL -> startWheel();
            case WHEEL -> startBriefing();
            case BRIEFING -> startRunning();
            case RUNNING -> {
                stopCurrentGame();
                finishRunning(runToken, List.of(participants));
            }
            case VOTE -> {
                votePhase.cancel();
                resolveVote(voteToken, Map.of(), Set.of());
            }
            case ENDED -> {}
        }
    }

    /**
     * Impose les intrus (debug). Avant le lancement de l'épreuve ils remplacent ceux de la manche en cours ;
     * ensuite ils s'appliquent à la manche suivante.
     */
    public void setIntrus(Set<UUID> chosen) {
        Set<UUID> valid = chosen.stream().filter(players::contains).collect(Collectors.toCollection(LinkedHashSet::new));
        if (phase == Phase.COUNCIL || phase == Phase.WHEEL || phase == Phase.BRIEFING) {
            intrus = valid;
            announceIntrus();
        } else {
            forcedIntrus = valid;
        }
    }

    // ---------------------------------------------------------- les phases

    private void nextRound() {
        round++;
        phase = Phase.COUNCIL;
        drawIntrus();
        long delay;
        if (round == 1) {
            env.broadcast("Salle du conseil : présentation du mode (" + settings.councilSeconds() + " s).");
            delay = settings.councilSeconds() * 20L;
        } else {
            env.broadcast("Manche " + round + "/" + plan.size() + " : nouvel intrus tiré au sort.");
            delay = BETWEEN_ROUNDS_TICKS;
        }
        later(delay, this::startWheel);
    }

    private void drawIntrus() {
        List<UUID> candidates = onlinePlayers();
        if (!forcedIntrus.isEmpty()) {
            intrus = forcedIntrus;
            forcedIntrus = new LinkedHashSet<>();
        } else {
            Set<UUID> kept = intrus.stream().filter(candidates::contains).collect(Collectors.toCollection(LinkedHashSet::new));
            if (round == 1 || settings.redrawEachRound() || kept.isEmpty()) {
                intrus = IntrusDraw.draw(random, candidates, IntrusDraw.count(settings, candidates.size()));
            } else {
                intrus = kept;
            }
        }
        announceIntrus();
    }

    /** Seuls les intrus le savent : un message privé, sans rien montrer aux autres. */
    private void announceIntrus() {
        intrus.forEach(id -> env.send(id, "Tu es l'intrus !"));
    }

    private void startWheel() {
        phase = Phase.WHEEL;
        MiniGameRegistry.Entry entry = currentEntry();
        env.broadcast("Manche " + round + "/" + plan.size() + " : la roue s'arrête sur « " + entry.displayName() + " ».");
        later(WHEEL_TICKS, this::startBriefing);
    }

    private void startBriefing() {
        phase = Phase.BRIEFING;
        env.broadcast("Règles : " + currentEntry().rules());
        later(BRIEFING_TICKS, this::startRunning);
    }

    private void startRunning() {
        cancelPending();
        participants = onlinePlayers();
        if (participants.size() < minPlayers) {
            env.broadcast("Il ne reste pas assez de joueurs connectés : la partie s'arrête.");
            end();
            return;
        }
        phase = Phase.RUNNING;
        int token = ++runToken;
        currentGame = currentEntry().factory().get();
        try {
            currentGame.start(new Context(token));
        } catch (RuntimeException e) {
            env.broadcast("Erreur dans l'épreuve « " + currentEntry().displayName() + " » : " + e);
            stopCurrentGame();
            finishRunning(token, List.of(participants));
        }
    }

    private void finishRunning(int token, List<List<UUID>> groups) {
        if (token != runToken || phase != Phase.RUNNING) {
            return;
        }
        runToken++;
        stopCurrentGame();

        // Seuls les participants comptent, une seule fois ; ceux qui manquent au classement sont derniers.
        Set<UUID> placed = new LinkedHashSet<>();
        List<List<UUID>> clean = new ArrayList<>();
        for (List<UUID> group : groups) {
            List<UUID> g = group.stream()
                    .filter(participants::contains)
                    .filter(placed::add)
                    .toList();
            if (!g.isEmpty()) {
                clean.add(g);
            }
        }
        List<UUID> missing = participants.stream().filter(p -> !placed.contains(p)).toList();
        if (!missing.isEmpty()) {
            clean.add(missing);
        }

        Map<UUID, Integer> ranks = Placement.ranks(clean);
        Map<UUID, Integer> points = Placement.pointsFor(clean, settings.placementStep());
        scores.addAll(points);

        env.broadcast("Classement de l'épreuve « " + currentEntry().displayName() + " » :");
        ranks.entrySet().stream()
                .sorted(Map.Entry.comparingByValue())
                .forEach(e -> env.broadcast(
                        e.getValue() + ". " + env.name(e.getKey()) + " : +" + points.get(e.getKey()) + " points"));
        startVote();
    }

    private void startVote() {
        phase = Phase.VOTE;
        int token = ++voteToken;
        votePhase.start(participants, intrus, env, ticker, (votes, voters) -> resolveVote(token, votes, voters));
    }

    private void resolveVote(int token, Map<UUID, UUID> votes, Collection<UUID> voters) {
        if (token != voteToken || phase != Phase.VOTE) {
            return;
        }
        voteToken++;
        env.broadcast("L'intrus était : " + names(intrus));

        VoteResolver.Rules rules = new VoteResolver.Rules(
                settings.goodVote(), settings.badVotePenalty(), settings.abstainPenalty(), settings.intrusLossCap());
        List<VoteResolver.Transfer<UUID>> transfers = VoteResolver.resolve(intrus, votes, voters, rules);
        scores.apply(transfers);
        for (VoteResolver.Transfer<UUID> t : transfers) {
            switch (t.reason()) {
                case GOOD_VOTE -> env.broadcast(
                        env.name(t.from()) + " donne " + t.amount() + " points à " + env.name(t.to()));
                case BAD_VOTE -> env.broadcast(env.name(t.from()) + " perd " + t.amount() + " points (mauvais vote)");
                case ABSTENTION -> env.broadcast(env.name(t.from()) + " perd " + t.amount() + " points (pas de vote)");
            }
        }
        broadcastStandings("Classement général :");

        if (round >= plan.size()) {
            end();
        } else {
            nextRound();
        }
    }

    private void end() {
        cancelPending();
        phase = Phase.ENDED;
        broadcastStandings("Classement final :");
        List<UUID> ranked = standings();
        if (!ranked.isEmpty()) {
            int top = scores.get(ranked.get(0));
            env.broadcast("Vainqueur : " + names(ranked.stream().filter(id -> scores.get(id) == top).toList()));
        }
        onEnd.run();
    }

    // -------------------------------------------------------------- outils

    private MiniGameRegistry.Entry currentEntry() {
        String id = plan.get(round - 1);
        return registry.get(id).orElseThrow(() -> new IllegalStateException("épreuve inconnue : " + id));
    }

    private List<UUID> onlinePlayers() {
        List<UUID> online = env.onlinePlayers();
        return players.stream().filter(online::contains).toList();
    }

    private List<UUID> standings() {
        return scores.snapshot().entrySet().stream()
                .sorted(Map.Entry.<UUID, Integer>comparingByValue(Comparator.reverseOrder()))
                .map(Map.Entry::getKey)
                .toList();
    }

    private void broadcastStandings(String title) {
        env.broadcast(title);
        int place = 0;
        Integer previous = null;
        int shown = 0;
        for (UUID id : standings()) {
            shown++;
            int score = scores.get(id);
            if (previous == null || score != previous) {
                place = shown;
            }
            previous = score;
            env.broadcast(place + ". " + env.name(id) + " : " + score + " points");
        }
    }

    private String names(Collection<UUID> ids) {
        return ids.stream().map(env::name).collect(Collectors.joining(", "));
    }

    private void later(long ticks, Runnable task) {
        cancelPending();
        pending = ticker.schedule(ticks, task);
    }

    private void cancelPending() {
        if (pending != null) {
            pending.cancel();
            pending = null;
        }
    }

    private void stopCurrentGame() {
        if (currentGame != null) {
            MiniGame game = currentGame;
            currentGame = null;
            game.stop();
        }
    }

    private final class Context implements MiniGameContext {

        private final int token;

        Context(int token) {
            this.token = token;
        }

        @Override
        public List<UUID> participants() {
            return participants;
        }

        @Override
        public Set<UUID> intrus() {
            return intrus.stream().filter(participants::contains).collect(Collectors.toUnmodifiableSet());
        }

        @Override
        public GameEnvironment environment() {
            return env;
        }

        @Override
        public Ticker ticker() {
            return ticker;
        }

        @Override
        public void finish(List<List<UUID>> rankingGroups) {
            finishRunning(token, rankingGroups);
        }
    }
}
