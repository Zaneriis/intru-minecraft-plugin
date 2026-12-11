package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.config.ConfigService;
import com.intrus.minigame.DummyMiniGame;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.roster.Roster;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GameManagerTest {

    private FakeEnvironment env;
    private ManualTicker ticker;
    private GameManager manager;
    private ConfigService config;
    private Roster roster;
    private AtomicInteger saves;
    private UUID alice;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        MiniGameRegistry registry = new MiniGameRegistry();
        DummyMiniGame.registerIn(registry);
        config = new ConfigService(new YamlConfiguration(), () -> {});
        saves = new AtomicInteger();
        roster = new Roster(Set.of(), spectators -> saves.incrementAndGet());
        manager = new GameManager(config, env, ticker, registry, new Random(1), roster);
        alice = env.join("Alice");
    }

    @Test
    void startNeedsAtLeastThreePlayers() {
        env.join("Bob");
        GameManager.Result result = manager.start(false);
        assertFalse(result.ok());
        assertTrue(manager.session().isEmpty());
    }

    @Test
    void startIsRefusedWhileTheCouncilRoomIsNotSetUp() {
        env.join("Bob");
        env.join("Carol");
        manager.setSetup(new SetupChecker() {
            @Override
            public List<String> councilBlockers(int players) {
                return List.of("La salle du conseil n'est pas posée.");
            }

            @Override
            public boolean isPlayable(String gameId) {
                return true;
            }
        });
        GameManager.Result result = manager.start(false);
        assertFalse(result.ok());
        assertTrue(result.message().contains("salle du conseil"), result.message());
        // Un blocage ne se contourne pas avec « force ».
        assertFalse(manager.start(true).ok());
        assertTrue(manager.session().isEmpty());
    }

    @Test
    void startWithNoPlayableGameIsRefused() {
        env.join("Bob");
        env.join("Carol");
        MiniGameRegistry real = new MiniGameRegistry();
        real.register(new MiniGameRegistry.Entry("infection", "Infection", "règles", false, DummyMiniGame::new));
        GameManager m = new GameManager(config, env, ticker, real, new Random(1), roster);
        m.setSetup(new SetupChecker() {
            @Override
            public List<String> councilBlockers(int players) {
                return List.of();
            }

            @Override
            public boolean isPlayable(String gameId) {
                return false; // arène incomplète
            }
        });
        // L'épreuve incomplète est signalée (avertissement) puis, sans aucune autre, la partie est refusée.
        GameManager.Result warned = m.start(false);
        assertFalse(warned.ok());
        assertTrue(warned.message().contains("infection"), warned.message());
        GameManager.Result forced = m.start(true);
        assertFalse(forced.ok());
        assertTrue(forced.message().contains("Aucune épreuve complète"), forced.message());
    }

    @Test
    void startNeedsAtMostFifteenPlayers() {
        for (int i = 0; i < 15; i++) {
            env.join("P" + i);
        }
        assertFalse(manager.start(false).ok());
    }

    @Test
    void startLaunchesAPartyAndRefusesASecondOne() {
        env.join("Bob");
        env.join("Carol");
        assertTrue(manager.start(false).ok());
        assertTrue(manager.session().isPresent());
        assertFalse(manager.start(false).ok());
        assertFalse(manager.force("test-a").ok());
    }

    @Test
    void forceRunsASingleGameEvenWithOnePlayer() {
        assertTrue(manager.force("test-a").ok());
        GameSession s = manager.session().orElseThrow();
        assertEquals(1, s.totalRounds());
        assertEquals(Set.of(alice), s.intrus());
        manager.skip();
        manager.skip(); // attribution de l'intrus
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
        manager.start(false);
        assertTrue(manager.stop().ok());
        assertTrue(manager.session().isEmpty());
        assertFalse(manager.stop().ok());
        assertTrue(manager.start(false).ok());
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
        manager.start(false);
        assertFalse(manager.setIntrus(Set.of(UUID.randomUUID())).ok());
        assertTrue(manager.setIntrus(Set.of(alice)).ok());
        assertEquals(Set.of(alice), manager.session().orElseThrow().intrus());
        assertTrue(manager.status().contains("Alice"));
    }

    @Test
    void setIntrusRejectsPlayersWhoAreOffline() {
        UUID bob = env.join("Bob");
        env.join("Carol");
        manager.start(false);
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
        manager.start(false);
        ticker.autoReady(() -> manager.session().orElse(null), env);
        // Une partie de 3 manches maximum (3 épreuves factices) : largement assez de temps simulé.
        ticker.advance(100_000);
        assertTrue(manager.session().isEmpty());
    }

    @Test
    void testerRefusesAnUnknownGameAndAnIncompleteArena() {
        assertFalse(manager.tester("nimporte-quoi", null).ok());
        MiniGameRegistry real = new MiniGameRegistry();
        real.register(new MiniGameRegistry.Entry("infection", "Infection", "règles", false, DummyMiniGame::new));
        GameManager withReal = new GameManager(config, env, ticker, real, new Random(1), roster);
        withReal.setSetup(new SetupChecker() {
            @Override
            public List<String> councilBlockers(int players) {
                return List.of();
            }

            @Override
            public boolean isPlayable(String gameId) {
                return false;
            }
        });
        GameManager.Result result = withReal.tester("infection", null);
        assertFalse(result.ok());
        assertTrue(result.message().contains("/intrus verifier"), result.message());
        assertTrue(withReal.session().isEmpty());
    }

    @Test
    void testerPlaysTheGameAloneWithTheChosenIntrus() {
        env.join("Bob");
        env.join("Carol");
        UUID bob = env.join("Dave");
        GameManager.Result result = manager.tester("test-a", bob);
        assertTrue(result.ok(), result.message());
        assertTrue(result.message().contains("Intrus imposé : Dave"), result.message());
        assertEquals(Set.of(bob), manager.session().orElseThrow().intrus());
    }

    @Test
    void testerWithoutIntrusLeavesTheDrawAlone() {
        GameManager.Result result = manager.tester("test-a", null);
        assertTrue(result.ok(), result.message());
        assertFalse(result.message().contains("Intrus imposé"));
    }

    @Test
    void testerCannotImposeSomeoneWhoDoesNotPlay() {
        UUID spectator = env.join("Zed");
        manager.setSpectator(spectator, "Zed", true);
        GameManager.Result result = manager.tester("test-a", spectator);
        assertTrue(result.ok(), result.message());
        assertTrue(result.message().contains("Intrus non imposé"), result.message());
    }

    private void threePlayers() {
        env.join("Bob");
        env.join("Carol");
    }

    @Test
    void spectatorsDoNotCountAsPlayers() {
        threePlayers();
        UUID dave = env.join("Dave");
        manager.setSpectator(dave, "Dave", true);
        manager.setSpectator(env.join("Eve"), "Eve", true);
        // 3 joueurs + 2 spectateurs : le lancement est accepté, et seuls les 3 joueurs jouent.
        assertTrue(manager.start(false).ok());
        assertEquals(3, manager.session().orElseThrow().players().size());
        assertFalse(manager.session().orElseThrow().players().contains(dave));
    }

    @Test
    void tooFewPlayersOnceSpectatorsAreExcluded() {
        env.join("Bob");
        UUID carol = env.join("Carol");
        manager.setSpectator(carol, "Carol", true);
        GameManager.Result result = manager.start(false);
        assertFalse(result.ok());
        assertTrue(result.message().contains("au moins 3"));
    }

    @Test
    void spectatorsAreNeverDrawnAsIntrus() {
        threePlayers();
        UUID dave = env.join("Dave");
        manager.setSpectator(dave, "Dave", true);
        for (int i = 0; i < 20; i++) {
            manager.start(false);
            assertFalse(manager.session().orElseThrow().intrus().contains(dave));
            manager.stop();
        }
    }

    @Test
    void spectatorsWatchInSpectatorModeUntilTheEnd() {
        threePlayers();
        UUID dave = env.join("Dave");
        manager.setSpectator(dave, "Dave", true);
        assertTrue(env.spectatorMode.isEmpty()); // hors partie : pas de mode spectateur
        manager.start(false);
        assertEquals(Set.of(dave), env.spectatorMode);
        manager.stop();
        assertTrue(env.spectatorMode.isEmpty());
    }

    @Test
    void aPlayerWhoJoinsDuringAPartyWatchesUntilItEnds() {
        threePlayers();
        manager.start(false);
        UUID late = env.join("Late");
        manager.onJoin(late);
        assertEquals(Set.of(late), env.spectatorMode);
        assertFalse(manager.session().orElseThrow().players().contains(late));
        assertTrue(env.privates.get(late).get(0).contains("spectateur"));
        assertTrue(manager.listing().spectators().contains(late));
        manager.stop();
        assertTrue(env.spectatorMode.isEmpty());
        // Il n'est pas devenu spectateur pour de bon : il jouera à la partie suivante.
        assertFalse(roster.isSpectator(late));
        assertTrue(manager.listing().players().contains(late));
    }

    @Test
    void joiningWithoutAPartyChangesNothing() {
        UUID bob = env.join("Bob");
        manager.onJoin(bob);
        assertTrue(env.spectatorMode.isEmpty());
        assertTrue(manager.listing().players().contains(bob));
    }

    @Test
    void aParticipantCannotBecomeSpectatorDuringTheParty() {
        threePlayers();
        manager.start(false);
        GameManager.Result result = manager.setSpectator(alice, "Alice", true);
        assertFalse(result.ok());
        assertFalse(roster.isSpectator(alice));
    }

    @Test
    void spectatorStatusIsSavedAndReversible() {
        UUID bob = env.join("Bob");
        assertTrue(manager.setSpectator(bob, "Bob", true).ok());
        assertEquals(1, saves.get());
        assertFalse(manager.setSpectator(bob, "Bob", true).ok()); // déjà spectateur
        assertEquals(1, saves.get());
        assertTrue(manager.setSpectator(bob, "Bob", false).ok());
        assertEquals(2, saves.get());
        assertFalse(roster.isSpectator(bob));
    }

    @Test
    void spectatorStatusSurvivesALeaveAndReturn() {
        UUID bob = env.join("Bob");
        manager.setSpectator(bob, "Bob", true);
        env.quit(bob);
        env.join("Bob");
        assertTrue(roster.isSpectator(bob));
    }

    @Test
    void resourcePackIsOnlyRequiredWhenConfigured() {
        threePlayers();
        assertTrue(manager.start(false).ok());
        manager.stop();

        config.set("resource-pack.required", "true");
        GameManager.Result refused = manager.start(false);
        assertFalse(refused.ok());
        assertTrue(refused.message().contains("Alice"));
        assertTrue(refused.message().contains("Pack de ressources"));

        env.onlinePlayers().forEach(env.withPack::add);
        assertTrue(manager.start(false).ok());
    }

    @Test
    void forceDoesNotOverrideABlocker() {
        env.join("Bob");
        assertFalse(manager.start(true).ok());
    }

    @Test
    void listingSeparatesPlayersAndSpectators() {
        UUID bob = env.join("Bob");
        manager.setSpectator(bob, "Bob", true);
        GameManager.Listing listing = manager.listing();
        assertEquals(List.of(alice), listing.players());
        assertEquals(List.of(bob), listing.spectators());
    }

    @Test
    void aLateArrivalCannotBePromotedBeforeTheEndAndTheMessageSaysWhy() {
        threePlayers();
        manager.start(false);
        UUID late = env.join("Late");
        manager.onJoin(late);
        GameManager.Result result = manager.setSpectator(late, "Late", false);
        assertFalse(result.ok());
        assertTrue(result.message().contains("regarde jusqu'à la fin"));
    }

    @Test
    void unknownPackStateOnlyWarnsAndForceLetsTheGameStart() {
        threePlayers();
        config.set("resource-pack.required", "true");
        env.onlinePlayers().forEach(env.withPack::add);
        env.withPack.remove(alice);
        env.packUnknown.add(alice);
        GameManager.Result refused = manager.start(false);
        assertFalse(refused.ok());
        assertTrue(refused.message().contains("inconnu"));
        assertTrue(refused.message().contains("start force"));
        assertTrue(manager.start(true).ok());
    }

    @Test
    void gamesKeyIgnoresExcludedIncompleteArenasAndRefusesWhenNothingPlayable() {
        MiniGameRegistry real = new MiniGameRegistry();
        real.register(new MiniGameRegistry.Entry("infection", "Infection", "règles", false, DummyMiniGame::new));
        real.register(new MiniGameRegistry.Entry("coffres", "Coffres", "règles", false, DummyMiniGame::new));
        config.setKnownGames(real::realIds);
        GameManager m = new GameManager(config, env, ticker, real, new Random(1), roster);
        m.setSetup(new SetupChecker() {
            @Override
            public List<String> councilBlockers(int players) {
                return List.of();
            }

            @Override
            public boolean isPlayable(String gameId) {
                return gameId.equals("coffres");
            }
        });
        env.join("Bob");
        env.join("Carol");
        // infection est incomplète : sans filtre, l'avertissement bloque le lancement.
        assertFalse(m.start(false).ok());
        assertTrue(config.set("games", "coffres").ok());
        GameManager.Result ok = m.start(false);
        assertTrue(ok.ok(), ok.message());
        m.stop();
        assertTrue(config.set("games", "infection").ok());
        assertFalse(m.start(true).ok());
    }
}
