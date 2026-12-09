package com.intrus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

class IntrusCommandTest {

    private ServerMock server;
    private IntrusPlugin plugin;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(IntrusPlugin.class);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void opCanChangeTheConfig() {
        PlayerMock host = server.addPlayer();
        host.setOp(true);
        host.performCommand("intrus config rounds 7");
        assertEquals(7, plugin.configService().settings().rounds());
    }

    @Test
    void opCanForceAGameAndItRunsToTheEnd() {
        PlayerMock host = server.addPlayer();
        host.setOp(true);
        host.performCommand("intrus force test-a");
        assertTrue(plugin.gameManager().session().isPresent());
        // La phase « prêt » n'a pas de délai maximum : on passe les étapes avec /intrus skip jusqu'à la fin de la partie.
        for (int i = 0; i < 60 && plugin.gameManager().session().isPresent(); i++) {
            server.getScheduler().performTicks(40);
            host.performCommand("intrus skip");
        }
        server.getScheduler().performTicks(400);
        assertTrue(plugin.gameManager().session().isEmpty());
    }

    @Test
    void opCanMakeAPlayerASpectatorAndBringHimBack() {
        PlayerMock host = server.addPlayer();
        host.setOp(true);
        PlayerMock bob = server.addPlayer("Bob");
        host.performCommand("intrus spectateur Bob");
        assertTrue(plugin.gameManager().roster().isSpectator(bob.getUniqueId()));
        assertTrue(new java.io.File(plugin.getDataFolder(), "spectateurs.yml").exists());
        host.performCommand("intrus joueur Bob");
        assertEquals(false, plugin.gameManager().roster().isSpectator(bob.getUniqueId()));
    }

    @Test
    void startIsRefusedWithoutEnoughPlayers() {
        PlayerMock host = server.addPlayer();
        host.setOp(true);
        host.performCommand("intrus start");
        assertTrue(plugin.gameManager().session().isEmpty());
    }

    @Test
    void aPlayerJoiningDuringAPartyBecomesASpectator() {
        PlayerMock host = server.addPlayer();
        host.setOp(true);
        host.performCommand("intrus force test-a");
        PlayerMock late = server.addPlayer("Late");
        assertEquals(org.bukkit.GameMode.SPECTATOR, late.getGameMode());
        host.performCommand("intrus stop");
        assertEquals(org.bukkit.GameMode.SURVIVAL, late.getGameMode());
    }

    @Test
    void listCommandRuns() {
        PlayerMock host = server.addPlayer();
        host.setOp(true);
        host.performCommand("intrus liste");
        assertTrue(plugin.gameManager().listing().players().contains(host.getUniqueId()));
    }

    @Test
    void nonAdminCannotStartAGame() {
        PlayerMock player = server.addPlayer();
        player.performCommand("intrus force test-a");
        assertTrue(plugin.gameManager().session().isEmpty());
    }

    @Test
    void nonAdminCannotChangeTheConfig() {
        PlayerMock player = server.addPlayer();
        player.performCommand("intrus config rounds 7");
        assertEquals(10, plugin.configService().settings().rounds());
    }
}
