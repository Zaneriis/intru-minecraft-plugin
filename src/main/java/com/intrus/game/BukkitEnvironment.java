package com.intrus.game;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import com.intrus.display.MessageKind;
import com.intrus.display.Style;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/** {@link GameEnvironment} branché sur le serveur Paper. */
public final class BukkitEnvironment implements GameEnvironment {

    /** Modes de jeu d'avant le passage en spectateur, gardés sur disque pour survivre à un plantage. */
    private final Map<UUID, GameMode> previousModes = new HashMap<>();

    private final Set<UUID> packLoaded = new HashSet<>();
    private final Set<UUID> packUnknown = new HashSet<>();
    private final File modesFile;

    /**
     * @param modesFile fichier où sont gardés les modes de jeu d'avant spectateur
     */
    public BukkitEnvironment(File modesFile) {
        this.modesFile = modesFile;
        loadModes();
        // Les joueurs déjà connectés (plugin activé après coup, /reload) n'ont pas envoyé leur statut de pack.
        Bukkit.getOnlinePlayers().forEach(p -> packUnknown.add(p.getUniqueId()));
    }

    /** Appelé par l'écouteur de statut du pack de ressources. */
    public void setResourcePackLoaded(UUID player, boolean loaded) {
        packUnknown.remove(player);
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
    public boolean isResourcePackStatusUnknown(UUID player) {
        return packUnknown.contains(player);
    }

    @Override
    public void setSpectatorMode(UUID player, boolean spectating) {
        Player p = Bukkit.getPlayer(player);
        if (p == null) {
            return; // hors ligne : le mode d'avant reste noté, il sera rendu à la prochaine connexion
        }
        if (spectating) {
            if (p.getGameMode() != GameMode.SPECTATOR) {
                previousModes.putIfAbsent(player, p.getGameMode());
                saveModes();
                p.setGameMode(GameMode.SPECTATOR);
            }
        } else {
            GameMode previous = previousModes.remove(player);
            if (previous != null) {
                saveModes();
                p.setGameMode(previous);
            }
        }
    }

    private void loadModes() {
        if (!modesFile.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(modesFile);
        for (String key : yaml.getKeys(false)) {
            try {
                previousModes.put(UUID.fromString(key), GameMode.valueOf(yaml.getString(key, "SURVIVAL")));
            } catch (IllegalArgumentException ignored) {
                // ligne invalide dans un fichier édité à la main
            }
        }
    }

    private void saveModes() {
        YamlConfiguration yaml = new YamlConfiguration();
        previousModes.forEach((id, mode) -> yaml.set(id.toString(), mode.name()));
        try {
            File parent = modesFile.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            yaml.save(modesFile);
        } catch (IOException e) {
            Bukkit.getLogger().warning("Impossible de sauvegarder " + modesFile.getName() + " : " + e);
        }
    }

    @Override
    public List<UUID> onlinePlayers() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).toList();
    }

    /**
     * Le pseudo, repéré pour la mise en valeur : à n'envoyer qu'à {@code send/broadcast} ou à {@code Style}. Pour un
     * journal ou une comparaison, passer par {@code Style.strip}.
     */
    @Override
    public String name(UUID player) {
        OfflinePlayer p = Bukkit.getOfflinePlayer(player);
        return Style.name(p.getName() != null ? p.getName() : player.toString());
    }

    @Override
    public String gameName(String displayName) {
        return Style.game(displayName);
    }

    @Override
    public void send(UUID player, String message) {
        send(player, MessageKind.INFO, message);
    }

    @Override
    public void send(UUID player, MessageKind kind, String message) {
        Player p = Bukkit.getPlayer(player);
        if (p != null) {
            p.sendMessage(Style.chat(kind, message));
        }
    }

    @Override
    public void broadcast(String message) {
        broadcast(MessageKind.INFO, message);
    }

    @Override
    public void broadcast(MessageKind kind, String message) {
        Component text = Style.chat(kind, message);
        Bukkit.getOnlinePlayers().forEach(p -> p.sendMessage(text));
        Bukkit.getConsoleSender().sendMessage(text);
    }
}
