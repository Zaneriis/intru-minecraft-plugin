package com.intrus.game;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/** {@link GameEnvironment} branché sur le serveur Paper. */
public final class BukkitEnvironment implements GameEnvironment {

    private final Map<UUID, GameMode> previousModes = new HashMap<>();
    private final Set<UUID> packLoaded = new HashSet<>();

    /** Appelé par l'écouteur de statut du pack de ressources. */
    public void setResourcePackLoaded(UUID player, boolean loaded) {
        if (loaded) {
            packLoaded.add(player);
        } else {
            packLoaded.remove(player);
        }
    }

    @Override
    public boolean hasResourcePack(UUID player) {
        return packLoaded.contains(player);
    }

    @Override
    public void setSpectatorMode(UUID player, boolean spectating) {
        Player p = Bukkit.getPlayer(player);
        if (p == null) {
            return;
        }
        if (spectating) {
            if (p.getGameMode() != GameMode.SPECTATOR) {
                previousModes.putIfAbsent(player, p.getGameMode());
                p.setGameMode(GameMode.SPECTATOR);
            }
        } else {
            GameMode previous = previousModes.remove(player);
            if (previous != null) {
                p.setGameMode(previous);
            }
        }
    }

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
