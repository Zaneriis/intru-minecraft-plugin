package com.intrus.minigame.sumo;

import com.comphenix.protocol.wrappers.EnumWrappers;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.minigame.bonbloc.HeldItemHider;
import com.intrus.minigame.bonbloc.Region;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/**
 * Le monde du Sumo sur Paper. Pendant l'épreuve les joueurs ne subissent ni dégâts, ni faim, et leur inventaire est
 * verrouillé. Un coup entre deux joueurs est annulé (aucun dégât) et signalé à l'épreuve, qui décide du recul : il est
 * appliqué ici par une vitesse donnée au joueur frappé. La plateforme (deux coins posés par l'admin) est mémorisée
 * bloc par bloc et remise à neuf à la fin, même après avoir rétréci. L'objet des pieds lourds de l'intrus est dans sa
 * seconde main, caché aux autres joueurs par ProtocolLib ; un clic droit de cette main est annulé (l'enclume n'est
 * jamais posée) et signalé à l'épreuve.
 */
public final class BukkitSumoField implements SumoField, Listener {

    private static final Material HEAVY_ITEM = Material.ANVIL;
    private static final BlockData AIR = Material.AIR.createBlockData();
    private static final BlockData RED = Material.RED_CONCRETE.createBlockData();

    private final Arenas arenas;
    /** Nul si ProtocolLib n'est pas là (tests sans serveur) : sur un vrai serveur le plugin en dépend. */
    private final HeldItemHider hider;

    private Events events;
    private final Set<UUID> protectedPlayers = new HashSet<>();
    private final Set<UUID> heavyOwners = new HashSet<>();
    /** La seconde main d'origine de chaque joueur qui a reçu l'objet (rendue à la fin, même si elle était vide). */
    private final Map<UUID, ItemStack> offhands = new HashMap<>();

    // La plateforme en cours (vidée par cleanup).
    private SumoLayout.Layout layout;
    private World world;
    private BlockData[] original;
    private PlatformShrink shrink;
    private List<PlatformShrink.Column> pending = List.of();
    private final List<PlatformShrink.Column> touched = new ArrayList<>();

    public BukkitSumoField(Plugin plugin, Arenas arenas) {
        this.arenas = arenas;
        if (Bukkit.getPluginManager().getPlugin("ProtocolLib") != null) {
            this.hider = new HeldItemHider(plugin, EnumWrappers.ItemSlot.OFFHAND);
            hider.register();
        } else {
            this.hider = null;
            plugin.getLogger().warning("ProtocolLib est absent : l'objet de la seconde main de l'intrus sera visible des autres joueurs.");
        }
    }

    // --------------------------------------------------------------- SumoField

    @Override
    public void listen(Events handler) {
        this.events = handler;
    }

    @Override
    public void protect(Collection<UUID> players) {
        for (UUID id : players) {
            protectedPlayers.add(id);
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                player.setFoodLevel(20);
            }
        }
    }

    @Override
    public boolean capture() {
        if (layout != null) {
            return true;
        }
        Optional<SumoLayout.Layout> read = SumoLayout.read(arenas);
        if (read.isEmpty()) {
            return false;
        }
        World w = Bukkit.getWorld(read.get().platform().world());
        if (w == null) {
            return false;
        }
        Region p = read.get().platform();
        BlockData[] saved = new BlockData[(int) p.cells()];
        int i = 0;
        for (int x = p.minX(); x <= p.maxX(); x++) {
            for (int y = p.minY(); y <= p.maxY(); y++) {
                for (int z = p.minZ(); z <= p.maxZ(); z++) {
                    saved[i++] = w.getBlockAt(x, y, z).getBlockData();
                }
            }
        }
        layout = read.get();
        world = w;
        original = saved;
        shrink = new PlatformShrink(p.minX(), p.maxX(), p.minZ(), p.maxZ());
        return true;
    }

    @Override
    public void giveHeavyFeet(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            return;
        }
        offhands.computeIfAbsent(id, k -> {
            ItemStack current = player.getInventory().getItemInOffHand();
            return current == null || current.getType().isAir() ? null : current.clone();
        });
        heavyOwners.add(id);
        if (hider != null) {
            hider.hide(player.getEntityId());
        }
        player.getInventory().setItemInOffHand(heavyItem(false));
    }

    private static ItemStack heavyItem(boolean on) {
        ItemStack item = new ItemStack(HEAVY_ITEM);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Pieds lourds").decoration(TextDecoration.ITALIC, false));
        meta.setEnchantmentGlintOverride(on);
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public void setHeavyFeet(UUID id, boolean on) {
        Player player = Bukkit.getPlayer(id);
        if (player != null && heavyOwners.contains(id)) {
            player.getInventory().setItemInOffHand(heavyItem(on));
        }
    }

    @Override
    public void knock(UUID attackerId, UUID victimId, double strength) {
        Player attacker = Bukkit.getPlayer(attackerId);
        Player victim = Bukkit.getPlayer(victimId);
        if (attacker == null || victim == null) {
            return;
        }
        Vector away = victim.getLocation().toVector().subtract(attacker.getLocation().toVector()).setY(0);
        if (away.lengthSquared() < 1e-6) {
            away = attacker.getLocation().getDirection().setY(0);
        }
        if (away.lengthSquared() < 1e-6) {
            return;
        }
        away.normalize();
        // Comme le recul vanilla : la vitesse actuelle est divisée par deux, puis on ajoute la poussée.
        Vector now = victim.getVelocity();
        double y = victim.isOnGround() ? Math.min(0.4, now.getY() / 2 + strength) : now.getY();
        victim.setVelocity(new Vector(now.getX() / 2 + away.getX() * strength, y, now.getZ() / 2 + away.getZ() * strength));
    }

    @Override
    public boolean hasNextShrink() {
        return layout != null && shrink != null && shrink.hasNext();
    }

    @Override
    public int nextShrink() {
        if (layout == null || shrink == null || !shrink.hasNext()) {
            return 0;
        }
        pending = shrink.next();
        touched.addAll(pending);
        return pending.size();
    }

    @Override
    public void blink(boolean red) {
        apply(pending, red ? RED : null);
    }

    @Override
    public void removeShrink() {
        apply(pending, AIR);
        pending = List.of();
    }

    /** Pose {@code data} sur ces colonnes (toute la hauteur) ; sans {@code data}, l'aspect d'origine de chaque bloc. */
    private void apply(List<PlatformShrink.Column> columns, BlockData data) {
        if (layout == null) {
            return;
        }
        Region p = layout.platform();
        for (PlatformShrink.Column c : columns) {
            for (int y = p.minY(); y <= p.maxY(); y++) {
                BlockData wanted = data != null ? data : original[index(p, c.x(), y, c.z())];
                Block block = world.getBlockAt(c.x(), y, c.z());
                if (!block.getBlockData().equals(wanted)) {
                    block.setBlockData(wanted, false);
                }
            }
        }
    }

    /** Position d'un bloc dans la mémoire de la plateforme (x, puis y, puis z, comme la lecture). */
    private static int index(Region p, int x, int y, int z) {
        return ((x - p.minX()) * p.sizeY() + (y - p.minY())) * p.sizeZ() + (z - p.minZ());
    }

    @Override
    public Set<UUID> fallen(Collection<UUID> alive) {
        Set<UUID> out = new HashSet<>();
        for (UUID id : alive) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                out.add(id);
            } else if (layout != null && inEliminationArea(player)) {
                out.add(id);
            }
        }
        return out;
    }

    /** Sous la plateforme, ou dans la zone d'élimination facultative (debout dessus compris). */
    private boolean inEliminationArea(Player player) {
        Location at = player.getLocation();
        Region platform = layout.platform();
        if (at.getY() < SumoRules.fallY(platform.minY(), platform.maxY())) {
            return true;
        }
        Optional<Region> zone = layout.eliminationZone();
        return zone.isPresent() && at.getWorld().getName().equals(zone.get().world())
                && zone.get().containsStanding(at.getX(), at.getY(), at.getZ());
    }

    @Override
    public void spectate(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null || layout == null) {
            return;
        }
        Location target;
        if (layout.spectator().isPresent()) {
            Spot s = layout.spectator().get();
            target = new Location(world, s.x(), s.y(), s.z(), s.yaw(), s.pitch());
        } else {
            Region p = layout.platform();
            target = new Location(world, (p.minX() + p.maxX()) / 2.0 + 0.5, p.maxY() + 5, (p.minZ() + p.maxZ()) / 2.0 + 0.5);
        }
        player.setVelocity(new Vector(0, 0, 0));
        player.teleport(target);
    }

    @Override
    public void cleanup() {
        events = null;
        if (layout != null) {
            apply(touched, null);
        }
        layout = null;
        world = null;
        original = null;
        shrink = null;
        pending = List.of();
        touched.clear();
        Set<UUID> everyone = new HashSet<>(protectedPlayers);
        everyone.addAll(heavyOwners);
        everyone.addAll(offhands.keySet());
        for (UUID id : everyone) {
            release(id);
        }
        if (hider != null) {
            hider.clear();
        }
    }

    /** Rend à un joueur sa seconde main et sa vulnérabilité. */
    private void release(UUID id) {
        Player player = Bukkit.getPlayer(id);
        boolean had = offhands.containsKey(id);
        ItemStack saved = offhands.remove(id);
        if (player != null) {
            if (hider != null) {
                hider.show(player.getEntityId());
            }
            if (had || heavyOwners.contains(id)) {
                player.getInventory().setItemInOffHand(saved);
            }
        }
        protectedPlayers.remove(id);
        heavyOwners.remove(id);
    }

    // -------------------------------------------------------------- écouteurs

    private boolean playing(Player player) {
        return protectedPlayers.contains(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        if (events != null && event.getAttacked() instanceof Player victim && playing(event.getPlayer()) && playing(victim)) {
            events.hit(event.getPlayer().getUniqueId(), victim.getUniqueId());
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHit(EntityDamageByEntityEvent event) {
        // Même coup, vu par l'événement de dégâts : l'immunité de l'épreuve évite de le compter deux fois.
        if (events != null && event.getDamager() instanceof Player attacker && event.getEntity() instanceof Player victim
                && playing(attacker) && playing(victim)) {
            events.hit(attacker.getUniqueId(), victim.getUniqueId());
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && playing(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFood(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && playing(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (events == null || !heavyOwners.contains(player.getUniqueId()) || event.getHand() != EquipmentSlot.OFF_HAND) {
            return;
        }
        ItemStack item = event.getItem();
        if (item == null || item.getType() != HEAVY_ITEM) {
            return;
        }
        // L'enclume n'est jamais posée : l'action normale de l'objet est annulée.
        event.setCancelled(true);
        events.toggle(player.getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && playing(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && playing(player)) {
            event.setCancelled(true);
        }
    }

    /** Un joueur qui part rend sa seconde main avant de quitter, pour que l'enclume ne soit pas sauvegardée. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (!protectedPlayers.contains(id)) {
            return;
        }
        Events handler = events;
        release(id);
        if (handler != null) {
            handler.left(id);
        }
    }
}
