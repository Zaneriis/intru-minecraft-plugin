package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.config.ConfigService;
import com.intrus.minigame.DummyMiniGame;
import com.intrus.minigame.MiniGameRegistry;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GameManagerTest {

    private FakeEnvironment env;
    private ManualTicker ticker;
    private GameManager manager;
    private UUID alice;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        MiniGameRegistry registry = new MiniGameRegistry();
        DummyMiniGame.registerIn(registry);
        manager = new GameManager(
                new ConfigService(new YamlConfiguration(), () -> {}), env, ticker, registry, new Random(1));
        alice = env.join("Alice");
    }

    @Test
    void startNeedsAtLeastThreePlayers() {
        env.join("Bob");
        GameManager.Result result = manager.start();
        assertFalse(result.ok());
        assertTrue(manager.session().isEmpty());
    }

    @Test
    void startNeedsAtMostFifteenPlayers() {
        for (int i = 0; i < 15; i++) {
            env.join("P" + i);
        }
        assertFalse(manager.start().ok());
    }

    @Test
    void startLaunchesAPartyAndRefusesASecondOne() {
        env.join("Bob");
        env.join("Carol");
        assertTrue(manager.start().ok());
        assertTrue(manager.session().isPresent());
        assertFalse(manager.start().ok());
        assertFalse(manager.force("test-a").ok());
    }

    @Test
    void forceRunsASingleGameEvenWithOnePlayer() {
        assertTrue(manager.force("test-a").ok());
        GameSession s = manager.session().orElseThrow();
        assertEquals(1, s.totalRounds());
        assertEquals(Set.of(alice), s.intrus());
        manager.skip();
        manager.skip();
        manager.skip();
        manager.skip();
        assertTrue(manager.session().isEmpty());
    }

    @Test
    void forceRejectsUnknownGames() {
        GameManager.Result result = manager.force("nimporte-quoi");
        assertFalse(result.ok());
        assertTrue(result.message().contains("test-a"));
    }

    @Test
    void stopEndsThePartyAndAllowsANewOne() {
        env.join("Bob");
        env.join("Carol");
        manager.start();
        assertTrue(manager.stop().ok());
        assertTrue(manager.session().isEmpty());
        assertFalse(manager.stop().ok());
        assertTrue(manager.start().ok());
    }

    @Test
    void skipAndSetIntrusNeedARunningParty() {
        assertFalse(manager.skip().ok());
        assertFalse(manager.setIntrus(Set.of(alice)).ok());
        assertEquals("Aucune partie en cours.", manager.status());
    }

    @Test
    void setIntrusRejectsPlayersOutsideTheParty() {
        env.join("Bob");
        env.join("Carol");
        manager.start();
        assertFalse(manager.setIntrus(Set.of(UUID.randomUUID())).ok());
        assertTrue(manager.setIntrus(Set.of(alice)).ok());
        assertEquals(Set.of(alice), manager.session().orElseThrow().intrus());
        assertTrue(manager.status().contains("Alice"));
    }

    @Test
    void setIntrusRejectsPlayersWhoAreOffline() {
        UUID bob = env.join("Bob");
        env.join("Carol");
        manager.start();
        env.quit(bob);
        GameManager.Result result = manager.setIntrus(Set.of(bob));
        assertFalse(result.ok());
        assertTrue(result.message().contains("connectés"));
        assertTrue(manager.setIntrus(Set.of(alice)).ok());
    }

    @Test
    void partyEndsByItselfAndFreesTheSlot() {
        env.join("Bob");
        env.join("Carol");
        manager.start();
        // Une partie de 3 manches maximum (3 épreuves factices) : largement assez de temps simulé.
        ticker.advance(30 * 20 + 3 * 400);
        assertTrue(manager.session().isEmpty());
    }
}
