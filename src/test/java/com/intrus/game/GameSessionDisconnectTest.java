package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.config.GameSettings;
import com.intrus.config.GameSettings.IntrusMode;
import com.intrus.game.GameSession.Phase;
import com.intrus.minigame.DummyMiniGame;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.minigame.MiniGameRegistry.Entry;
import com.intrus.vote.VotePhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Déconnexions et reconnexions pendant une partie. */
class GameSessionDisconnectTest {

    private FakeEnvironment env;
    private ManualTicker ticker;
    private MiniGameRegistry registry;
    private final List<MiniGameContext> contexts = new ArrayList<>();
    private UUID alice;
    private UUID bob;
    private UUID carol;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        registry = new MiniGameRegistry();
        DummyMiniGame.registerIn(registry);
        registry.register(new Entry("capture", "Capture", "r", true, () -> new MiniGame() {
            @Override
            public void start(MiniGameContext context) {
                contexts.add(context);
            }
        }));
        alice = env.join("Alice");
        bob = env.join("Bob");
        carol = env.join("Carol");
    }

    private GameSession session(VotePhase vote) {
        GameSettings settings =
                new GameSettings(1, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, true, 30, false);
        return new GameSession(settings, env, ticker, registry, vote, new Random(7), List.of(alice, bob, carol),
                List.of("capture"), 2, new AtomicInteger()::incrementAndGet);
    }

    /** Démarre la partie et passe conseil, roue et règles : l'épreuve « capture » tourne. */
    private GameSession running(VotePhase vote) {
        GameSession s = session(vote);
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        assertEquals(Phase.RUNNING, s.phase());
        return s;
    }

    private void quit(GameSession s, UUID id) {
        env.quit(id);
        s.onPlayerQuit(id);
    }

    @Test
    void aPlayerWhoLeavesDuringTheGameIsRankedLast() {
        GameSession s = running(VotePhase.NONE);
        quit(s, bob);
        // L'épreuve classe Bob premier, mais il est parti : il est dernier.
        contexts.get(0).finish(List.of(List.of(bob), List.of(alice), List.of(carol)));
        assertEquals(130, s.scores().get(alice));
        assertEquals(120, s.scores().get(carol));
        assertEquals(110, s.scores().get(bob));
        assertTrue(env.said("Bob s'est déconnecté"));
    }

    @Test
    void aPlayerAbsentSinceBeforeTheGameStartsIsAlsoLast() {
        GameSession s = session(VotePhase.NONE);
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        quit(s, bob);
        s.skip();
        s.skip();
        contexts.get(0).finish(List.of(List.of(alice), List.of(carol)));
        assertEquals(130, s.scores().get(alice));
        assertEquals(120, s.scores().get(carol));
        assertEquals(110, s.scores().get(bob));
    }

    @Test
    void aReturningPlayerWatchesUntilTheEndOfTheRoundAndKeepsHisLastRank() {
        GameSession s = running(VotePhase.NONE);
        quit(s, bob);
        env.online.add(bob);
        s.onPlayerJoin(bob);
        assertTrue(env.spectatorMode.contains(bob));
        assertTrue(env.privates.get(bob).stream().anyMatch(m -> m.contains("100 points")), env.privates.toString());
        contexts.get(0).finish(List.of(List.of(bob), List.of(alice), List.of(carol)));
        assertTrue(env.spectatorMode.contains(bob), "spectateur jusqu'à l'arrivée au conseil");
        ticker.advance(GameSession.FADE_TICKS);
        assertFalse(env.spectatorMode.contains(bob));
        assertEquals(110, s.scores().get(bob));
        assertEquals(130, s.scores().get(alice));
    }

    @Test
    void anIntrusWhoLeavesAfterTheDrawIsNotReplaced() {
        GameSession s = session(VotePhase.NONE);
        s.start();
        s.setIntrus(Set.of(bob));
        s.skip();
        s.skip(); // attribution de l'intrus
        quit(s, bob);
        assertEquals(Set.of(bob), s.intrus());
        assertFalse(env.privates.containsKey(alice));
        assertFalse(env.privates.containsKey(carol));
    }

    @Test
    void aPlayerWhoLeavesAndComesBackBeforeTheGameStaysOutOfThatGame() {
        GameSession s = session(VotePhase.NONE);
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        quit(s, bob);
        env.online.add(bob);
        s.onPlayerJoin(bob);
        assertTrue(env.spectatorMode.contains(bob));
        s.skip();
        s.skip();
        assertEquals(Phase.RUNNING, s.phase());
        assertEquals(List.of(alice, carol), contexts.get(0).participants().stream().sorted(
                java.util.Comparator.comparing(env::name)).toList());
        contexts.get(0).finish(List.of(List.of(bob), List.of(alice), List.of(carol)));
        assertEquals(110, s.scores().get(bob));
        ticker.advance(GameSession.FADE_TICKS);
        assertFalse(env.spectatorMode.contains(bob));
    }

    @Test
    void aPlayerWhoLeftBeforeTheDrawAndComesBackPlaysTheNextGameNormally() {
        // Départ pendant le vote de la manche 1 : la manche 2 est tirée sans lui, il revient pendant ses règles.
        GameSettings two =
                new GameSettings(2, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, true, 30, false);
        VotePhase endless = (voters, intrus, environment, t, done) -> {};
        GameSession s = new GameSession(two, env, ticker, registry, endless, new Random(7),
                List.of(alice, bob, carol), List.of("capture", "capture"), 2, new AtomicInteger()::incrementAndGet);
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        contexts.get(0).finish(List.of(List.of(alice), List.of(bob), List.of(carol)));
        ticker.advance(GameSession.FADE_TICKS * 2 + 1);
        assertEquals(Phase.VOTE, s.phase());
        quit(s, bob);
        s.skip(); // fin du vote : manche 2
        assertEquals(2, s.round());
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        assertEquals(Phase.BRIEFING, s.phase());
        env.online.add(bob);
        s.onPlayerJoin(bob);
        assertFalse(env.spectatorMode.contains(bob));
        assertTrue(s.toggleReady(bob));
        assertFalse(s.intrus().contains(bob));
    }

    @Test
    void anIntrusWhoLeavesDuringTheGameStaysAndTheVoteIsSkipped() {
        VotePhase failing = (voters, intrus, environment, t, done) -> {
            throw new AssertionError("pas de vote sans intrus connecté");
        };
        GameSession s = session(failing);
        s.start();
        s.setIntrus(Set.of(bob));
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        s.skip();
        quit(s, bob);
        contexts.get(0).finish(List.of(List.of(alice), List.of(carol)));
        ticker.advance(100_000);
        assertTrue(env.said("L'intrus ne joue pas cette manche : pas de vote"), env.broadcasts.toString());
        assertTrue(env.said("L'intrus était : Bob"));
    }

    @Test
    void theCountdownStartsWhenTheOnlyPlayerNotReadyLeaves() {
        GameSession s = session(VotePhase.NONE);
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        assertEquals(Phase.BRIEFING, s.phase());
        assertTrue(s.toggleReady(alice));
        assertTrue(s.toggleReady(carol));
        ticker.advance(GameSession.COUNTDOWN_TICKS * 2);
        assertEquals(Phase.BRIEFING, s.phase());
        quit(s, bob);
        ticker.advance(GameSession.PRE_COUNTDOWN_TICKS + GameSession.COUNTDOWN_TICKS);
        assertEquals(Phase.RUNNING, s.phase());
    }

    @Test
    void aPlayerWhoCameBackDuringTheBriefingCannotGetReadyAgain() {
        GameSession s = session(VotePhase.NONE);
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        assertTrue(s.toggleReady(bob));
        quit(s, bob);
        env.online.add(bob);
        s.onPlayerJoin(bob);
        // Il a quitté : sa participation à l'épreuve est annulée, il regarde et ne peut plus se mettre prêt.
        assertFalse(s.toggleReady(bob));
        assertTrue(env.spectatorMode.contains(bob));
        assertEquals(Phase.BRIEFING, s.phase());
    }
}
