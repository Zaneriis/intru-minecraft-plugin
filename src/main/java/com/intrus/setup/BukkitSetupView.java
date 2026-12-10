package com.intrus.setup;

import com.intrus.setup.SetupKit.Tool;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Le setup côté Bukkit : l'inventaire de l'admin est sauvegardé sur disque (il survit à un crash) puis remplacé
 * par le kit ; les points posés sont des textes flottants et des particules que l'admin est seul à voir.
 */
public final class BukkitSetupView implements SetupManager.View {

    private static final double LABEL_HEIGHT = 1.6;

    private final Plugin plugin;
    private final File inventoryDir;
    private final SetupKit kit;
    private final Map<UUID, SetupSession> sessions = new HashMap<>();
    private final Map<UUID, List<TextDisplay>> markers = new HashMap<>();
    private BukkitTask task;
    private int tick;

    public BukkitSetupView(Plugin plugin, File inventoryDir) {
        this.plugin = plugin;
        this.inventoryDir = inventoryDir;
        this.kit = new SetupKit(plugin);
    }

    public SetupKit kit() {
        return kit;
    }

    // ------------------------------------------------------------------ cycle de vie

    @Override
    public void open(UUID admin, SetupSession session) {
        Player player = Bukkit.getPlayer(admin);
        if (player == null) {
            return;
        }
        if (inventoryFile(admin).isFile()) {
            restoreInventory(player); // une sauvegarde jamais rendue (crash) : on la restitue avant de repartir de zéro
        }
        saveInventory(player);
        PlayerInventory inventory = player.getInventory();
        inventory.clear();
        for (Tool tool : Tool.values()) {
            if (tool != Tool.POINT && tool != Tool.POINT_PLAYER) {
                inventory.setItem(tool.slot(), kit.create(tool));
            }
        }
        inventory.setHeldItemSlot(Tool.POINT.slot());
        sessions.put(admin, session);
        redraw(player, session);
        startTask();
    }

    @Override
    public void refresh(UUID admin, SetupSession session) {
        Player player = Bukkit.getPlayer(admin);
        if (player == null) {
            return;
        }
        sessions.put(admin, session);
        redraw(player, session);
    }

    @Override
    public void close(UUID admin) {
        sessions.remove(admin);
        clearMarkers(admin);
        Player player = Bukkit.getPlayer(admin);
        if (player != null) {
            restoreInventory(player);
            player.sendActionBar(Component.empty());
        }
        if (sessions.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    /** Filet de sécurité à la connexion : un inventaire sauvegardé et jamais rendu (crash) est restitué. */
    public void restoreIfPending(Player player) {
        if (inventoryFile(player.getUniqueId()).isFile() && !sessions.containsKey(player.getUniqueId())) {
            restoreInventory(player);
        }
    }

    // ------------------------------------------------------------------ inventaire

    private File inventoryFile(UUID id) {
        return new File(inventoryDir, id + ".yml");
    }

    private void saveInventory(Player player) {
        File file = inventoryFile(player.getUniqueId());
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("contents", Arrays.asList(player.getInventory().getContents()));
        try {
            inventoryDir.mkdirs();
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Impossible de sauvegarder l'inventaire de " + player.getName(), e);
        }
    }

    private void restoreInventory(Player player) {
        File file = inventoryFile(player.getUniqueId());
        if (!file.isFile()) {
            return;
        }
        List<?> saved = YamlConfiguration.loadConfiguration(file).getList("contents", List.of());
        ItemStack[] contents = new ItemStack[player.getInventory().getContents().length];
        for (int i = 0; i < contents.length && i < saved.size(); i++) {
            contents[i] = saved.get(i) instanceof ItemStack stack ? stack : null;
        }
        player.getInventory().setContents(contents);
        if (!file.delete()) {
            plugin.getLogger().warning("Impossible de supprimer " + file + " : il sera restitué à la prochaine connexion.");
        }
    }

    // ------------------------------------------------------------------ marqueurs

    private void redraw(Player admin, SetupSession session) {
        // L'objet de pose suit le type choisi : blaze rod pour un bloc, totem pour la position du joueur.
        admin.getInventory().setItem(Tool.POINT.slot(), kit.createPointTool(session.selectedType().onBlock()));
        clearMarkers(admin.getUniqueId());
        List<TextDisplay> created = new ArrayList<>();
        String selected = session.selectedType().id();
        for (SetupSession.Marker marker : session.markers()) {
            World world = Bukkit.getWorld(marker.spot().world());
            if (world == null) {
                continue;
            }
            Location at = new Location(world, marker.spot().x(), marker.spot().y() + LABEL_HEIGHT, marker.spot().z());
            NamedTextColor color = marker.typeId().equals(selected) ? NamedTextColor.GOLD : NamedTextColor.AQUA;
            TextDisplay label = world.spawn(at, TextDisplay.class, td -> {
                td.setVisibleByDefault(false); // personne ne le voit, sauf l'admin à qui on le montre juste après
                td.setPersistent(false);
                td.setBillboard(Display.Billboard.CENTER);
                td.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
                td.text(Component.text(marker.label() + " " + marker.number(), color));
            });
            admin.showEntity(plugin, label);
            created.add(label);
        }
        markers.put(admin.getUniqueId(), created);
        admin.sendActionBar(Component.text(session.progress(), NamedTextColor.YELLOW));
    }

    private void clearMarkers(UUID admin) {
        List<TextDisplay> old = markers.remove(admin);
        if (old != null) {
            old.forEach(TextDisplay::remove);
        }
    }

    // ------------------------------------------------------------------ particules et barre d'action

    private void startTask() {
        if (task != null) {
            return;
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::pulse, 10L, 10L);
    }

    private void pulse() {
        tick++;
        for (Map.Entry<UUID, SetupSession> entry : sessions.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                continue;
            }
            String selected = entry.getValue().selectedType().id();
            for (SetupSession.Marker marker : entry.getValue().markers()) {
                World world = Bukkit.getWorld(marker.spot().world());
                if (world == null || !world.equals(player.getWorld())) {
                    continue;
                }
                Particle particle = marker.typeId().equals(selected) ? Particle.FLAME : Particle.END_ROD;
                for (int i = 0; i < 4; i++) {
                    player.spawnParticle(particle, marker.spot().x(), marker.spot().y() + 0.25 * i, marker.spot().z(),
                            1, 0, 0, 0, 0);
                }
            }
            if (tick % 2 == 0) { // la barre d'action s'efface au bout de quelques secondes : on la renvoie
                player.sendActionBar(Component.text(entry.getValue().progress(), NamedTextColor.YELLOW));
            }
        }
    }
}
