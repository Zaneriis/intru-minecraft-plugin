package com.intrus.game;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/** {@link GameEnvironment} branché sur le serveur Paper. */
public final class BukkitEnvironment implements GameEnvironment {

    @Override
    public List<UUID> onlinePlayers() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).toList();
    }

    @Override
    public String name(UUID player) {
        OfflinePlayer p = Bukkit.getOfflinePlayer(player);
        return p.getName() != null ? p.getName() : player.toString();
    }

    @Override
    public void send(UUID player, String message) {
        Player p = Bukkit.getPlayer(player);
        if (p != null) {
            p.sendMessage(Component.text(message));
        }
    }

    @Override
    public void broadcast(String message) {
        Component text = Component.text(message);
        Bukkit.getOnlinePlayers().forEach(p -> p.sendMessage(text));
        Bukkit.getConsoleSender().sendMessage(text);
    }
}
