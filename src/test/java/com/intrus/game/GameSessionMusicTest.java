package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.config.GameSettings;
import com.intrus.config.GameSettings.IntrusMode;
import com.intrus.display.Musics;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.vote.VotePhase;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** La musique de l'épreuve démarre au « Go », boucle, puis s'arrête avec l'épreuve ou quand un joueur part. */
class GameSessionMusicTest {

    private static final String KEY = Musics.SPOT_THE_SNEAK.key();
    private static final long LOOP = Musics.SPOT_THE_SNEAK.durationTicks();

    private FakeEnvironment env;
    private ManualTicker ticker;
    private RecordingDisplay display;
    private UUID alice;
    private UUID bob;
    private UUID carol;
    private MiniGameContext context;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        display = new RecordingDisplay();
        alice = env.join("Alice");
        bob = env.join("Bob");
        carol = env.join("Carol");
    }

    private GameSession runningSession(String gameId) {
        MiniGameRegistry registry = new MiniGameRegistry();
        registry.register(new MiniGameRegistry.Entry(gameId, "Épreuve", "règles", false, () -> new MiniGame() {
            @Override
            public void start(MiniGameContext c) {
                context = c; // ne se termine pas toute seule
            }
        }));
        GameSettings settings =
                new GameSettings(1, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, true, 30, 30, false);
        Teleporter teleporter = new Teleporter() {
            @Override
            public void toCouncil(Collection<UUID> everyone) {}

            @Override
            public void toArena(String id, Collection<UUID> players, Collection<UUID> spectators) {}
        };
        GameSession s = new GameSession(
                settings, env, ticker, registry, VotePhase.NONE, display, teleporter, new Random(5),
                List.of(alice, bob, carol), registry.draw(new Random(1), 1), 2, () -> {});
        s.start();
        ticker.autoReady(() -> s, env);
        for (int i = 0; i < 100_000 && s.phase() != GameSession.Phase.RUNNING; i++) {
            ticker.advance(1);
        }
        assertEquals(GameSession.Phase.RUNNING, s.phase());
        return s;
    }

    @Test
    void theMusicStartsAtGoThenLoopsUntilTheGameEnds() {
        GameSession s = runningSession(ArenaDefinitions.BON_BLOC);
        assertEquals(1, display.musics.size());
        assertEquals(KEY, display.musics.get(0).key());
        assertEquals(Set.of(alice, bob, carol), display.musics.get(0).to());
        ticker.advance(LOOP - 1);
        assertEquals(1, display.musics.size());
        ticker.advance(1);
        assertEquals(2, display.musics.size());
        ticker.advance(LOOP);
        assertEquals(3, display.musics.size());

        context.finish(List.of(List.of(alice), List.of(bob), List.of(carol)));
        assertTrue(display.stoppedSounds.contains(KEY));
        ticker.advance(LOOP * 2);
        assertEquals(3, display.musics.size());
        assertTrue(s.phase() != GameSession.Phase.RUNNING);
    }

    @Test
    void theGameCanCutTheMusicBeforeItFinishes() {
        GameSession s = runningSession(ArenaDefinitions.BON_BLOC);
        context.stopMusic();
        assertTrue(display.stoppedSounds.contains(KEY));
        ticker.advance(LOOP * 2);
        assertEquals(1, display.musics.size());
        assertEquals(GameSession.Phase.RUNNING, s.phase());
    }

    @Test
    void stoppingTheGameCutsTheMusic() {
        GameSession s = runningSession(ArenaDefinitions.BON_BLOC);
        s.stop();
        assertTrue(display.stoppedSounds.contains(KEY));
        ticker.advance(LOOP * 2);
        assertEquals(1, display.musics.size());
    }

    @Test
    void aGameWithoutMusicPlaysNone() {
        runningSession("sans-musique");
        ticker.advance(LOOP * 2);
        assertTrue(display.musics.isEmpty());
    }

    @Test
    void aPlayerWhoComesBackMidGameHearsTheMusicAtOnce() {
        GameSession s = runningSession(ArenaDefinitions.BON_BLOC);
        env.quit(carol);
        s.onPlayerQuit(carol);
        ticker.advance(100);
        assertEquals(1, display.musics.size());
        env.online.add(carol);
        s.onPlayerJoin(carol);
        assertEquals(2, display.musics.size());
        assertEquals(KEY, display.musics.get(1).key());
        assertEquals(Set.of(carol), display.musics.get(1).to());
    }
}
