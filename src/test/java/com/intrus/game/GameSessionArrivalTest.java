package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.config.GameSettings;
import com.intrus.config.GameSettings.IntrusMode;
import com.intrus.game.GameSession.Phase;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.minigame.MiniGameRegistry.Entry;
import com.intrus.vote.VotePhase;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Arrivée sur l'épreuve : attente de 3 s sans compte à rebours au conseil, puis l'épreuve place ses joueurs. */
class GameSessionArrivalTest {

    private FakeEnvironment env;
    private ManualTicker ticker;
    private RecordingDisplay display;
    private final List<String> events = new ArrayList<>();
    private final List<List<UUID>> prepared = new ArrayList<>();
    private UUID alice;
    private UUID bob;
    private UUID carol;
    private MiniGameRegistry registry;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        display = new RecordingDisplay();
        registry = new MiniGameRegistry();
        alice = env.join("Alice");
        bob = env.join("Bob");
        carol = env.join("Carol");
        registry.register(new Entry("arrivee", "Arrivée", "règles", true, () -> new MiniGame() {
            @Override
            public void prepare(MiniGameContext context) {
                events.add("prepare");
                prepared.add(new ArrayList<>(context.participants()));
            }

            @Override
            public void start(MiniGameContext context) {
                events.add("start");
            }

            @Override
            public void stop() {
                events.add("stop");
            }
        }));
    }

    private GameSession session() {
        GameSettings settings =
                new GameSettings(1, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, true, 3, 30, false);
        Teleporter recording = new Teleporter() {
            @Override
            public void toCouncil(Collection<UUID> everyone) {
                events.add("conseil");
            }

            @Override
            public void toArena(String gameId, Collection<UUID> players, Collection<UUID> spectators) {
                events.add("arène");
            }
        };
        return new GameSession(settings, env, ticker, registry, VotePhase.NONE, display, recording, new Random(1),
                List.of(alice, bob, carol), List.of("arrivee"), 2, () -> {});
    }

    @Test
    void thePlayersWaitThreeSecondsWithoutACountdownThenArriveOnTheGame() {
        GameSession s = session();
        s.start();
        s.skip(); // rôle puis roue
        assertEquals(Phase.WHEEL, s.phase());
        events.clear();
        display.countdowns.clear();
        // La roue s'arrête (images puis dernière image) ; on avance jusqu'à juste avant la fin de l'attente de 3 s.
        for (int i = 0; i < 200 && s.phase() == Phase.WHEEL && !events.contains("prepare"); i++) {
            ticker.advance(1);
        }
        assertEquals(Phase.WHEEL, s.phase(), "toujours dans la salle du conseil pendant l'attente");
        assertTrue(display.countdowns.isEmpty(), "aucun compte à rebours pendant l'attente");
        assertFalse(events.contains("prepare"));
    }

    @Test
    void theGamePreparesItsPlayersOnArrivalBeforeTheReadyPhaseAndStartsOnlyAfterwards() {
        GameSession s = session();
        s.start();
        s.skip();
        s.skip(); // arrivée sur l'épreuve
        assertEquals(Phase.BRIEFING, s.phase());
        assertEquals(List.of("arène", "prepare"), events.subList(events.indexOf("arène"), events.size()));
        assertEquals(List.of(List.of(alice, bob, carol)), prepared);
        assertFalse(events.contains("start"));
        s.skip();
        assertEquals(Phase.RUNNING, s.phase());
        assertEquals(1, events.stream().filter("start"::equals).count());
        assertEquals(1, events.stream().filter("prepare"::equals).count());
    }

    @Test
    void aPlayerWhoLeftBeforeTheArrivalIsNotPrepared() {
        GameSession s = session();
        s.start();
        s.skip();
        env.quit(bob);
        s.onPlayerQuit(bob);
        s.skip();
        assertEquals(List.of(List.of(alice, carol)), prepared);
    }

    @Test
    void aGameThatNeverStartedIsStoppedWhenThePartyIsStopped() {
        GameSession s = session();
        s.start();
        s.skip();
        s.skip();
        s.stop();
        assertTrue(events.contains("stop"));
        assertFalse(events.contains("start"));
    }

    @Test
    void aGameWhosePrepareThrowsDoesNotBlockTheParty() {
        registry = new MiniGameRegistry();
        registry.register(new Entry("boum", "Boum", "r", true, () -> new MiniGame() {
            @Override
            public void prepare(MiniGameContext context) {
                throw new IllegalStateException("oups");
            }

            @Override
            public void start(MiniGameContext context) {
                events.add("start");
                context.finish(List.of(context.participants()));
            }
        }));
        GameSettings settings =
                new GameSettings(1, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, true, 3, 30, false);
        GameSession s = new GameSession(settings, env, ticker, registry, VotePhase.NONE, display, Teleporter.NONE,
                new Random(1), List.of(alice, bob, carol), List.of("boum"), 2, () -> {});
        s.start();
        s.skip();
        s.skip();
        assertTrue(env.said("Erreur dans l'épreuve"));
        s.skip();
        ticker.advance(100_000);
        assertTrue(s.isOver());
    }
}
