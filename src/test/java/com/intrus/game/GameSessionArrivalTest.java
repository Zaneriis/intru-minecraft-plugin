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
                new GameSettings(1, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, true, 30, false);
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
        s.skip(); // attribution de l'intrus
        assertEquals(Phase.WHEEL, s.phase());
        events.clear();
        display.countdowns.clear();
        // La roue (50 ticks) s'arrête, puis 3 s d'attente au conseil : aucun compte à rebours, aucune téléportation.
        ticker.advance(50 + GameSession.BRIEFING_WAIT_TICKS - 1);
        assertEquals(Phase.WHEEL, s.phase(), "toujours dans la salle du conseil pendant l'attente");
        assertTrue(display.countdowns.isEmpty(), "aucun compte à rebours pendant l'attente");
        assertFalse(events.contains("prepare"));
        assertFalse(events.contains("arène"));
        ticker.advance(1);
        assertEquals(Phase.BRIEFING, s.phase());
        // Fondu au noir puis arrivée : l'épreuve place ses joueurs, sans que l'épreuve ait démarré.
        ticker.advance(GameSession.FADE_TICKS);
        assertEquals(List.of("arène", "prepare"), events);
    }

    @Test
    void theGamePreparesItsPlayersOnArrivalBeforeTheReadyPhaseAndStartsOnlyAfterwards() {
        GameSession s = session();
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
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
        s.skip(); // attribution de l'intrus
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
        s.skip(); // attribution de l'intrus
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
                new GameSettings(1, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, true, 30, false);
        GameSession s = new GameSession(settings, env, ticker, registry, VotePhase.NONE, display, Teleporter.NONE,
                new Random(1), List.of(alice, bob, carol), List.of("boum"), 2, () -> {});
        s.start();
        s.skip();
        s.skip(); // attribution de l'intrus
        s.skip();
        assertTrue(env.said("Erreur dans l'épreuve"));
        s.skip();
        ticker.advance(100_000);
        assertTrue(s.isOver());
        // Une épreuve qui n'a pas pu être préparée n'est jamais démarrée.
        assertFalse(events.contains("start"));
    }

    @Test
    void skippingDuringTheArrivalFadeStillPreparesTheGameBeforeStartingIt() {
        GameSession s = session();
        s.start();
        s.skip(); // conseil → roue
        s.skip(); // attribution de l'intrus
        // On laisse la roue se jouer jusqu'à l'arrivée en phase « règles », avant la fin du fondu.
        for (int i = 0; i < 100_000 && s.phase() != Phase.BRIEFING; i++) {
            ticker.advance(1);
        }
        assertEquals(Phase.BRIEFING, s.phase());
        assertFalse(events.contains("prepare"), "la préparation attend le noir complet : " + events);
        s.skip(); // l'épreuve démarre sans attendre la fin du fondu
        assertEquals(List.of("arène", "prepare", "start"), events.stream().filter(e -> !e.equals("conseil")).toList());
        ticker.advance(100_000);
    }
}
