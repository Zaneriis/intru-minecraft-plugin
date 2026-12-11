package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.config.GameSettings;
import com.intrus.config.GameSettings.IntrusMode;
import com.intrus.display.WheelAnimation;
import com.intrus.game.GameSession.Phase;
import com.intrus.minigame.DummyMiniGame;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.minigame.MiniGameRegistry.Entry;
import com.intrus.vote.VotePhase;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GameSessionTest {

    private FakeEnvironment env;
    private ManualTicker ticker;
    private MiniGameRegistry registry;
    private AtomicInteger ended;
    private UUID alice;
    private UUID bob;
    private UUID carol;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        registry = new MiniGameRegistry();
        DummyMiniGame.registerIn(registry);
        ended = new AtomicInteger();
        alice = env.join("Alice");
        bob = env.join("Bob");
        carol = env.join("Carol");
    }

    private static GameSettings settings(int rounds, boolean redraw) {
        return new GameSettings(rounds, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, redraw, 30, false);
    }

    private GameSession session(GameSettings s, List<String> plan, VotePhase vote, int min) {
        return new GameSession(
                s, env, ticker, registry, vote, new Random(7), List.of(alice, bob, carol), plan, min, ended::incrementAndGet);
    }

    /** Fait avancer le temps simulé jusqu'à la manche {@code round} (ou la fin de la partie). */
    private void advanceToRound(GameSession s, int round) {
        for (int i = 0; i < 5000 && !s.isOver() && s.round() < round; i++) {
            ticker.advance(20);
        }
    }

    private GameSession session(int rounds) {
        List<String> plan = registry.draw(new Random(1), rounds);
        return session(settings(rounds, true), plan, VotePhase.NONE, 2);
    }

    /** Vote simulé : chacun accuse {@code accused}, sauf les absents de {@code abstain}. */
    private static VotePhase everyoneAccuses(UUID accused, Set<UUID> abstain) {
        return new VotePhase() {
            @Override
            public void start(
                    Collection<UUID> voters,
                    Set<UUID> intrus,
                    GameEnvironment environment,
                    Ticker t,
                    BiConsumer<Map<UUID, UUID>, Collection<UUID>> done) {
                Map<UUID, UUID> votes = new java.util.LinkedHashMap<>();
                voters.stream().filter(v -> !abstain.contains(v)).forEach(v -> votes.put(v, accused));
                done.accept(votes, voters);
            }
        };
    }

    @Test
    void sessionStartsInTheCouncilRoomWithOneSecretIntrus() {
        GameSession s = session(3);
        s.start();
        assertEquals(Phase.COUNCIL, s.phase());
        assertEquals(1, s.round());
        assertEquals(1, s.intrus().size());
        // Le rôle n'est révélé qu'à la fin de la présentation (ici : on la passe).
        assertTrue(env.privates.isEmpty());
        s.skip();
        s.skip(); // attribution de l'intrus
        UUID intrus = s.intrus().iterator().next();
        assertEquals(List.of("Tu es l'intrus !"), env.privates.get(intrus));
        // Personne d'autre ne reçoit rien en privé.
        assertEquals(1, env.privates.size());
        assertFalse(env.said("Tu es l'intrus"));
    }

    @Test
    void everyonePlaysStartScore() {
        GameSession s = session(2);
        s.start();
        assertEquals(100, s.scores().get(alice));
        assertEquals(100, s.scores().get(carol));
    }

    @Test
    void firstRoundWaitsForThePresentationThenRunsTheWheelBriefingAndGame() {
        GameSession s = session(2);
        s.start();
        // Fondu au noir (2 × 10 ticks) puis le discours du présentateur.
        ticker.advance(2 * GameSession.FADE_TICKS + GameSession.COUNCIL_PAUSE_TICKS + Presenter.totalTicks() - 1);
        assertEquals(Phase.COUNCIL, s.phase());
        ticker.advance(1);
        // Le rôle de l'intrus reste seul à l'écran un moment avant la roue.
        assertEquals(Phase.COUNCIL, s.phase());
        ticker.advance(GameSession.COUNCIL_PAUSE_TICKS + GameSession.ATTRIBUTION_TITLE_TICKS + GameSession.ROLE_TICKS + GameSession.PRE_WHEEL_TICKS - 1);
        assertEquals(Phase.COUNCIL, s.phase());
        ticker.advance(1);
        assertEquals(Phase.WHEEL, s.phase());
        // La roue tourne, marque une pause sur l'image finale, puis on passe aux règles.
        long wheel = 50 + GameSession.BRIEFING_WAIT_TICKS;
        ticker.advance(wheel - 1);
        assertEquals(Phase.WHEEL, s.phase());
        ticker.advance(1);
        assertEquals(Phase.BRIEFING, s.phase());
        // Pas de délai maximum : sans « prêt » de tout le monde l'épreuve n'est jamais lancée d'elle-même.
        ticker.advance(60 * 60 * 20);
        assertEquals(Phase.BRIEFING, s.phase());
    }

    @Test
    void fullGameRunsEveryRoundAndEnds() {
        GameSession s = session(3);
        s.start();
        ticker.autoReady(() -> s, env);
        ticker.advance(100_000);
        assertTrue(s.isOver());
        assertEquals(1, ended.get());
        assertEquals(3, env.count("Manche ") - env.count("nouvel intrus"));
        assertTrue(env.said("Classement final"));
        assertTrue(env.said("Vainqueur"));
        assertEquals(0, ticker.pending());
    }

    @Test
    void placementPointsAreAwardedAfterEachGame() {
        GameSession s = session(1);
        s.start();
        ticker.autoReady(() -> s, env);
        ticker.advance(100_000);
        // 3 joueurs, un seul classement : 30 + 20 + 10 = 60 points distribués, sans vote.
        int total = s.scores().snapshot().values().stream().mapToInt(Integer::intValue).sum();
        assertEquals(300 + 60, total);
        assertTrue(s.isOver());
    }

    @Test
    void neverTheSameGameTwiceInOneParty() {
        List<String> plan = registry.draw(new Random(3), 3);
        assertEquals(3, plan.stream().distinct().count());
    }

    @Test
    void mockGamesRepeatToFillTheRoundsWhenNoRealGameExists() {
        for (long seed = 0; seed < 20; seed++) {
            List<String> plan = registry.draw(new Random(seed), 10);
            assertEquals(10, plan.size());
            for (int i = 1; i < plan.size(); i++) {
                assertNotEquals(plan.get(i - 1), plan.get(i), "jamais deux fois la même d'affilée : " + plan);
            }
        }
    }

    @Test
    void realGamesStillNeverRepeatAndShrinkTheParty() {
        MiniGameRegistry real = new MiniGameRegistry();
        real.register(new Entry("a", "A", "r", false, DummyMiniGame::new));
        real.register(new Entry("b", "B", "r", false, DummyMiniGame::new));
        assertEquals(2, real.draw(new Random(3), 10).size());
    }

    @Test
    void theMockGameAnnouncesTheIntrusToEveryone() {
        GameSession s = session(settings(1, false), List.of("test-a"), VotePhase.NONE, 2);
        s.start();
        s.setIntrus(Set.of(bob));
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        assertTrue(env.broadcasts.stream().anyMatch(m -> m.contains("[Épreuve factice] L'intrus de cette manche : Bob")),
                env.broadcasts.toString());
    }

    @Test
    void debugGamesAreOnlyDrawnWhenNoRealGameExists() {
        registry.register(new Entry("vrai", "Vrai jeu", "règles", false, DummyMiniGame::new));
        assertEquals(List.of("vrai"), registry.draw(new Random(1), 5));
    }

    @Test
    void intrusIsRedrawnEachRoundWhenConfigured() {
        // Sur beaucoup de manches, un tirage à chaque manche finit par désigner plusieurs joueurs différents.
        List<String> plan = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            registry.register(new Entry("g" + i, "G" + i, "r", false, DummyMiniGame::new));
            plan.add("g" + i);
        }
        GameSession s = new GameSession(
                settings(6, true), env, ticker, registry, VotePhase.NONE, new Random(11),
                List.of(alice, bob, carol), plan, 2, () -> {});
        Set<UUID> seen = new java.util.HashSet<>();
        s.start();
        ticker.autoReady(() -> s, env);
        for (int i = 0; i < 6; i++) {
            seen.addAll(s.intrus());
            advanceToRound(s, i + 2);
        }
        assertTrue(seen.size() >= 2);
    }

    @Test
    void intrusStaysTheSameWhenRedrawIsOff() {
        GameSession s = session(settings(3, false), registry.draw(new Random(1), 3), VotePhase.NONE, 2);
        s.start();
        ticker.autoReady(() -> s, env);
        Set<UUID> first = s.intrus();
        advanceToRound(s, 2);
        assertEquals(2, s.round());
        assertEquals(first, s.intrus());
    }

    @Test
    void offlinePlayersAreNeverDrawnAsIntrus() {
        env.quit(alice);
        env.quit(bob);
        for (int seed = 0; seed < 30; seed++) {
            GameSession s = new GameSession(
                    settings(1, true), env, new ManualTicker(), registry, VotePhase.NONE, new Random(seed),
                    List.of(alice, bob, carol), List.of("test-a"), 1, () -> {});
            s.start();
            assertEquals(Set.of(carol), s.intrus());
        }
    }

    @Test
    void setIntrusReplacesTheCurrentRoundIntrus() {
        GameSession s = session(2);
        s.start();
        s.setIntrus(Set.of(bob));
        assertEquals(Set.of(bob), s.intrus());
        // Rien n'est annoncé avant la révélation du rôle, qui ne le fait qu'une seule fois.
        assertTrue(env.privates.isEmpty());
        s.skip();
        s.skip(); // attribution de l'intrus
        assertEquals(List.of("Tu es l'intrus !"), env.privates.get(bob));
    }

    @Test
    void setIntrusIgnoresPeopleWhoDoNotPlay() {
        GameSession s = session(2);
        s.start();
        s.setIntrus(Set.of(UUID.randomUUID()));
        assertTrue(s.intrus().isEmpty());
    }

    @Test
    void setIntrusDuringTheGameAppliesToTheNextRound() {
        GameSession s = session(2);
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        assertEquals(Phase.RUNNING, s.phase());
        s.setIntrus(Set.of(carol));
        advanceToRound(s, 2);
        // Le vote factice est passé : on est à la manche 2 avec l'intrus imposé.
        assertEquals(2, s.round());
        assertEquals(Set.of(carol), s.intrus());
    }

    @Test
    void skipWalksThroughEveryPhase() {
        GameSession s = session(1);
        s.start();
        assertEquals(Phase.COUNCIL, s.phase());
        s.skip(); // coupe la présentation : l'attribution de l'intrus a lieu
        assertEquals(Phase.COUNCIL, s.phase());
        s.skip(); // saute l'attribution
        assertEquals(Phase.WHEEL, s.phase());
        s.skip();
        assertEquals(Phase.BRIEFING, s.phase());
        s.skip();
        assertEquals(Phase.RUNNING, s.phase());
        s.skip(); // l'épreuve se termine, tous ex æquo
        assertTrue(s.isOver());
        // 3 joueurs ex æquo à la 1re place : 30 points chacun.
        assertEquals(130, s.scores().get(alice));
        assertEquals(130, s.scores().get(bob));
        assertEquals(130, s.scores().get(carol));
    }

    @Test
    void stopCancelsEverythingAndNothingRunsAfterwards() {
        GameSession s = session(3);
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        assertEquals(Phase.RUNNING, s.phase());
        s.stop();
        assertTrue(s.isOver());
        assertEquals(1, ended.get());
        long messages = env.broadcasts.size();
        ticker.advance(10_000);
        assertEquals(messages, env.broadcasts.size());
        assertEquals(1, ended.get());
        s.stop(); // idempotent
        assertEquals(1, ended.get());
    }

    @Test
    void gameEndsWhenNotEnoughPlayersAreOnlineToPlay() {
        GameSession s = session(2);
        s.start();
        env.quit(alice);
        env.quit(bob);
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        assertTrue(s.isOver());
        assertTrue(env.said("pas assez de joueurs"));
    }

    @Test
    void soloDebugGameRunsWithOnePlayer() {
        env.quit(bob);
        env.quit(carol);
        GameSession s = new GameSession(
                settings(1, true), env, ticker, registry, VotePhase.NONE, new Random(1), List.of(alice),
                List.of("test-a"), 1, ended::incrementAndGet);
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        assertEquals(Phase.RUNNING, s.phase());
        s.skip();
        assertTrue(s.isOver());
        assertEquals(1, ended.get());
    }

    @Test
    void goodVotesMoveThePointsFromTheIntrusAndAnnounceTheReveal() {
        // Tous les votants accusent l'intrus tiré.
        GameSession withVote = new GameSession(
                settings(1, true), env, ticker, registry,
                new VotePhase() {
                    @Override
                    public void start(
                            Collection<UUID> voters, Set<UUID> intrus, GameEnvironment e, Ticker t,
                            BiConsumer<Map<UUID, UUID>, Collection<UUID>> done) {
                        UUID accused = intrus.iterator().next();
                        Map<UUID, UUID> votes = new java.util.LinkedHashMap<>();
                        voters.forEach(v -> votes.put(v, accused));
                        done.accept(votes, voters);
                    }
                },
                new Random(7), List.of(alice, bob, carol), List.of("test-a"), 2, () -> {});
        withVote.start();
        UUID intrus = withVote.intrus().iterator().next();
        withVote.skip();
        withVote.skip(); // attribution de l'intrus
        withVote.skip();
        withVote.skip();
        withVote.skip();
        // Tous ex æquo : +30 chacun, puis l'intrus donne 20 à chacun des 2 autres.
        assertEquals(130 - 40, withVote.scores().get(intrus));
        UUID other = withVote.players().stream().filter(p -> !p.equals(intrus)).findFirst().orElseThrow();
        assertEquals(130 + 20, withVote.scores().get(other));
        assertTrue(env.said("L'intrus était : " + env.name(intrus)));
        assertTrue(env.said("donne 20 points"));
    }

    @Test
    void abstainingCostsPointsButTheIntrusIsNeverCharged() {
        GameSession s = new GameSession(
                settings(1, true), env, ticker, registry, everyoneAccuses(alice, Set.of(bob)),
                new Random(7), List.of(alice, bob, carol), List.of("test-a"), 2, () -> {});
        s.start();
        s.setIntrus(Set.of(alice));
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        s.skip();
        // +30 chacun. Bob s'abstient : −20. Carol accuse Alice : +20 pour elle, −20 pour Alice. Alice (intrus) ne vote pas.
        assertEquals(130 - 20, s.scores().get(alice));
        assertEquals(130 - 20, s.scores().get(bob));
        assertEquals(130 + 20, s.scores().get(carol));
    }

    @Test
    void aGameThatThrowsDoesNotBlockTheParty() {
        registry.register(new Entry("boom", "Boom", "r", true, () -> new MiniGame() {
            @Override
            public void start(MiniGameContext context) {
                throw new IllegalStateException("oups");
            }
        }));
        GameSession s = new GameSession(
                settings(1, true), env, ticker, registry, VotePhase.NONE, new Random(1),
                List.of(alice, bob, carol), List.of("boom"), 2, ended::incrementAndGet);
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        assertTrue(s.isOver());
        assertTrue(env.said("Erreur dans l'épreuve"));
    }

    @Test
    void finishingTwiceOrAfterSkipIsIgnored() {
        List<MiniGameContext> contexts = new ArrayList<>();
        registry.register(new Entry("capture", "Capture", "r", true, () -> new MiniGame() {
            @Override
            public void start(MiniGameContext context) {
                contexts.add(context);
            }
        }));
        GameSession s = new GameSession(
                settings(2, true), env, ticker, registry, VotePhase.NONE, new Random(1),
                List.of(alice, bob, carol), List.of("capture", "test-a"), 2, () -> {});
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        MiniGameContext ctx = contexts.get(0);
        ctx.finish(List.of(List.of(alice), List.of(bob), List.of(carol)));
        int aliceScore = s.scores().get(alice);
        assertEquals(130, aliceScore);
        ctx.finish(List.of(List.of(carol), List.of(bob), List.of(alice))); // ignoré
        assertEquals(aliceScore, s.scores().get(alice));
    }

    @Test
    void anAveragedPlayerGetsTheAverageOfTheOthersWhoAreScoredAmongNMinusOne() {
        List<MiniGameContext> contexts = new ArrayList<>();
        registry.register(new Entry("capture", "Capture", "r", true, () -> new MiniGame() {
            @Override
            public void start(MiniGameContext context) {
                contexts.add(context);
            }
        }));
        GameSession s = new GameSession(
                settings(2, true), env, ticker, registry, VotePhase.NONE, new Random(1),
                List.of(alice, bob, carol), List.of("capture", "test-a"), 2, () -> {});
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        // Bob (patient zéro) est classé au milieu pour l'affichage : Alice et Carol suivent le barème à 2 joueurs
        // (20 et 10 points), Bob reçoit leur moyenne sur 3 joueurs : 10 × 3 / 2 = 15.
        contexts.get(0).finish(List.of(List.of(alice), List.of(bob), List.of(carol)), bob);
        assertEquals(120, s.scores().get(alice));
        assertEquals(115, s.scores().get(bob));
        assertEquals(110, s.scores().get(carol));
    }

    @Test
    void playersMissingFromTheRankingAreLastAndUnknownOnesAreIgnored() {
        List<MiniGameContext> contexts = new ArrayList<>();
        registry.register(new Entry("capture", "Capture", "r", true, () -> new MiniGame() {
            @Override
            public void start(MiniGameContext context) {
                contexts.add(context);
            }
        }));
        GameSession s = new GameSession(
                settings(1, true), env, ticker, registry, VotePhase.NONE, new Random(1),
                List.of(alice, bob, carol), List.of("capture"), 2, () -> {});
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        contexts.get(0).finish(List.of(List.of(UUID.randomUUID()), List.of(carol)));
        assertEquals(100 + 30, s.scores().get(carol));
        // Alice et Bob manquent : derniers ex æquo, rang 2 → 20 points chacun.
        assertEquals(100 + 20, s.scores().get(alice));
        assertEquals(100 + 20, s.scores().get(bob));
    }
}
