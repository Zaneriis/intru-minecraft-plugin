package com.intrus;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
    void nonAdminCannotChangeTheConfig() {
        PlayerMock player = server.addPlayer();
        player.performCommand("intrus config rounds 7");
        assertEquals(10, plugin.configService().settings().rounds());
    }
}
