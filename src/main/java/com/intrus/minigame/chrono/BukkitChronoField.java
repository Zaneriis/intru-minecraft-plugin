package com.intrus.minigame.chrono;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Chrono caché sur Paper. Chaque joueur a une cabine : son bouton est le bouton posé le plus proche de lui à l'arrivée.
 * Le clic droit sur ce bouton est intercepté (aucun signal de redstone, aucun autre bouton ne compte). Le panneau
 * d'affichage et les écarts au-dessus des têtes sont des entités d'affichage de texte.
 */
public final class BukkitChronoField implements ChronoField, Listener {

    private record Pos(int x, int y, int z) {}

    /** Hauteur du centre du texte au-dessus du point posé par l'admin (hauteur d'yeux d'un joueur debout). */
    private static final double PANEL_HEIGHT = 1.62;
    private static final float PANEL_SCALE = 3f;
    /** Hauteur de l'écart au-dessus de la tête du joueur (au-dessus de son pseudo). */
    private static final double GAP_HEIGHT = 2.6;

    private final Plugin plugin;
    private final Arenas arenas;

    private final Set<UUID> locked = new HashSet<>();
    private final Set<UUID> invulnerable = new HashSet<>();
    private final Map<UUID, Pos> buttonOf = new HashMap<>();
    /** Écarts affichés : le texte suit son joueur (il se déplace pendant la pause entre deux manches). */
    private final Map<UUID, TextDisplay> gapLabels = new HashMap<>();
    private BukkitTask followTask;
    private TextDisplay panel;
    private Events events = player -> {};

    public BukkitChronoField(Plugin plugin, Arenas arenas) {
        this.plugin = plugin;
        this.arenas = arenas;
    }

    private static Pos blockOf(Spot spot) {
        return new Pos((int) Math.floor(spot.x()), (int) Math.floor(spot.y()) - 1, (int) Math.floor(spot.z()));
    }

    @Override
    public boolean usable() {
        return arenas.count(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_BOUTON) > 0
                && arenas.first(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_PANNEAU).isPresent();
    }

    @Override
    public long currentTick() {
        return Bukkit.getCurrentTick();
    }

    @Override
    public long currentMillis() {
        return System.nanoTime() / 1_000_000L;
    }

    @Override
    public void listen(Events events) {
        this.events = events;
    }

    @Override
    public void equip(List<UUID> players) {
        List<Spot> free = new ArrayList<>(arenas.spots(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_BOUTON));
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            player.setInvulnerable(true);
            invulnerable.add(id);
            locked.add(id);
            Location at = player.getLocation();
            Spot best = null;
            double bestDistance = Double.MAX_VALUE;
            for (Spot button : free) {
                if (!button.world().equals(at.getWorld().getName())) {
                    continue;
                }
                double d = Math.pow(button.x() - at.getX(), 2) + Math.pow(button.y() - at.getY(), 2) + Math.pow(button.z() - at.getZ(), 2);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = button;
                }
            }
            if (best != null) {
                free.remove(best);
                buttonOf.put(id, blockOf(best));
            }
        }
    }

    // --------------------------------------------------------------- affichage

    @Override
    public void setPanel(String line1, String line2) {
        Spot spot = arenas.first(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_PANNEAU).orElse(null);
        World world = spot == null ? null : Bukkit.getWorld(spot.world());
        if (world == null) {
            return;
        }
        Component text = line2 == null || line2.isEmpty()
                ? Component.text(line1, NamedTextColor.WHITE)
                : Component.text(line1, NamedTextColor.WHITE).appendNewline().append(Component.text(line2, NamedTextColor.GOLD));
        if (panel == null || !panel.isValid()) {
            panel = world.spawn(new Location(world, spot.x(), spot.y() + PANEL_HEIGHT, spot.z()), TextDisplay.class, e -> {
                e.setBillboard(Display.Billboard.CENTER);
                e.setPersistent(false);
                e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(PANEL_SCALE, PANEL_SCALE, PANEL_SCALE), new AxisAngle4f()));
            });
        }
        panel.text(text);
    }

    @Override
    public void showGaps(Map<UUID, String> labels) {
        clearGaps();
        labels.forEach((id, label) -> {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                return;
            }
            Location at = player.getLocation().add(0, GAP_HEIGHT, 0);
            gapLabels.put(id, player.getWorld().spawn(at, TextDisplay.class, e -> {
                e.text(Component.text(label, NamedTextColor.GOLD));
                e.setBillboard(Display.Billboard.CENTER);
                e.setPersistent(false);
            }));
        });
        if (!gapLabels.isEmpty()) {
            followTask = Bukkit.getScheduler().runTaskTimer(plugin, this::followPlayers, 1L, 1L);
        }
    }

    /** Replace chaque texte au-dessus de la tête de son joueur. */
    private void followPlayers() {
        gapLabels.forEach((id, label) -> {
            Player player = Bukkit.getPlayer(id);
            if (player != null && label.isValid()) {
                label.teleport(player.getLocation().add(0, GAP_HEIGHT, 0));
            }
        });
    }

    @Override
    public void clearGaps() {
        if (followTask != null) {
            followTask.cancel();
            followTask = null;
        }
        gapLabels.values().forEach(Entity::remove);
        gapLabels.clear();
    }

    // ------------------------------------------------------------------- fin

    @Override
    public void release(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player != null && invulnerable.contains(id)) {
            player.setInvulnerable(false);
        }
        invulnerable.remove(id);
        locked.remove(id);
        buttonOf.remove(id);
    }

    @Override
    public void cleanup() {
        for (UUID id : new ArrayList<>(invulnerable)) {
            release(id);
        }
        locked.clear();
        buttonOf.clear();
        clearGaps();
        if (panel != null) {
            panel.remove();
            panel = null;
        }
        events = player -> {};
    }

    // --------------------------------------------------------------- écouteurs

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (!locked.contains(id) || event.getClickedBlock() == null) {
            return;
        }
        event.setCancelled(true); // aucun bouton, porte ou levier ne fonctionne pendant l'épreuve
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        var b = event.getClickedBlock();
        if (new Pos(b.getX(), b.getY(), b.getZ()).equals(buttonOf.get(id))) {
            events.press(id);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (locked.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (locked.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (locked.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** Un joueur qui part n'est plus protégé ; s'il revient en cours d'épreuve il est spectateur (règle commune). */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (locked.contains(id)) {
            release(id);
        }
    }
}
