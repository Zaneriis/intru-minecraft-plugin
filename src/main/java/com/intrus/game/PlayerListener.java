package com.intrus.game;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

/** Connexions, déconnexions et état du pack de ressources des joueurs. */
public final class PlayerListener implements Listener {

    private final GameManager manager;
    private final BukkitEnvironment environment;

    public PlayerListener(GameManager manager, BukkitEnvironment environment) {
        this.manager = manager;
        this.environment = environment;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        manager.onJoin(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        environment.setResourcePackLoaded(event.getPlayer().getUniqueId(), false);
        manager.onQuit(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onResourcePack(PlayerResourcePackStatusEvent event) {
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> environment.setResourcePackLoaded(event.getPlayer().getUniqueId(), true);
            case DECLINED, FAILED_DOWNLOAD, FAILED_RELOAD, INVALID_URL, DISCARDED ->
                    environment.setResourcePackLoaded(event.getPlayer().getUniqueId(), false);
            default -> {}
        }
    }
}
