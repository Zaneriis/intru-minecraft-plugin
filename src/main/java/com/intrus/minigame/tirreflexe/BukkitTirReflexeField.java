package com.intrus.minigame.tirreflexe;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Le monde de Tir réflexe sur Paper. L'admin pose, par emplacement (dans l'ordre), un point d'apparition dans la
 * capsule, un point de sortie (le trou) et un bloc de trappe. Les joueurs ont une arbalète chargée en case 1 et une
 * pile de flèches en main secondaire (rendue après chaque tir) ; leurs tirs sont suivis flèche par flèche.
 */
public final class BukkitTirReflexeField implements TirReflexeField, Listener {

    private static final int HOTBAR = 9;
    /** Une flèche qui n'a rien touché au bout de ce délai est retirée et comptée perdue (tir vers le ciel). */
    private static final long ARROW_LIFETIME_TICKS = 100;
    private static final int QUICK_CHARGE_LEVEL = 1;

    private record Slot(Spot spawn, Spot exit, Spot trap) {}

    private static final class Target {
        final Entity entity;
        final Slot slot;
        boolean emerged;

        Target(Entity entity, Slot slot) {
            this.entity = entity;
            this.slot = slot;
        }
    }

    private final Plugin plugin;
    private final Arenas arenas;
    private final Random random;

    private Events events = new Events() {
        @Override
        public void hit(UUID shooter, int targetId, long tick) {}

        @Override
        public void miss(UUID shooter) {}
    };
    private boolean shooting;
    private final Map<Integer, Target> targets = new HashMap<>();
    private final Map<UUID, Integer> targetByEntity = new HashMap<>();
    private int nextId = 1;
    private final Map<UUID, UUID> arrows = new HashMap<>();
    private final List<BukkitTask> tasks = new ArrayList<>();
    private final Map<UUID, ItemStack[]> saved = new HashMap<>();
    private final Map<UUID, ItemStack> savedOffHand = new HashMap<>();
    private final Set<UUID> protectedPlayers = new HashSet<>();
    private final Map<Block, Boolean> trapOriginal = new HashMap<>();

    public BukkitTirReflexeField(Plugin plugin, Arenas arenas, Random random) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.random = random;
    }

    // ------------------------------------------------------------ emplacements

    private List<Slot> readSlots() {
        List<Spot> spawns = arenas.spots(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_SPAWN);
        List<Spot> exits = arenas.spots(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_SORTIE);
        List<Spot> traps = arenas.spots(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_TRAPPE);
        List<Slot> slots = new ArrayList<>();
        int n = Math.min(spawns.size(), Math.min(exits.size(), traps.size()));
        for (int i = 0; i < n; i++) {
            if (Bukkit.getWorld(spawns.get(i).world()) != null) {
                slots.add(new Slot(spawns.get(i), exits.get(i), traps.get(i)));
            }
        }
        return slots;
    }

    @Override
    public int slots() {
        return readSlots().size();
    }

    private static Location location(World world, Spot spot) {
        return new Location(world, spot.x(), spot.y(), spot.z(), spot.yaw(), spot.pitch());
    }

    private static Block trapBlock(World world, Spot trap) {
        return world.getBlockAt((int) Math.floor(trap.x()), (int) Math.floor(trap.y()) - 1, (int) Math.floor(trap.z()));
    }

    // ---------------------------------------------------------------- joueurs

    private ItemStack crossbow() {
        ItemStack item = new ItemStack(Material.CROSSBOW);
        if (item.getItemMeta() instanceof CrossbowMeta meta) {
            meta.addChargedProjectile(new ItemStack(Material.ARROW));
            meta.setUnbreakable(true);
            meta.addEnchant(Enchantment.QUICK_CHARGE, QUICK_CHARGE_LEVEL, true);
            item.setItemMeta(meta);
        }
        return item;
    }

    @Override
    public void equip(List<UUID> players) {
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            saved.computeIfAbsent(id, k -> {
                ItemStack[] copy = new ItemStack[HOTBAR];
                for (int i = 0; i < HOTBAR; i++) {
                    ItemStack item = player.getInventory().getItem(i);
                    copy[i] = item == null ? null : item.clone();
                }
                ItemStack off = player.getInventory().getItemInOffHand();
                savedOffHand.put(id, off.getType().isAir() ? null : off.clone());
                return copy;
            });
            for (int i = 0; i < HOTBAR; i++) {
                player.getInventory().setItem(i, null);
            }
            player.getInventory().setItem(0, crossbow());
            player.getInventory().setItemInOffHand(new ItemStack(Material.ARROW, 64));
            player.getInventory().setHeldItemSlot(0);
            player.setInvulnerable(true);
            protectedPlayers.add(id);
        }
    }

    @Override
    public void setShooting(boolean on) {
        shooting = on;
        if (on) {
            // Le système « prêt » a pu changer la case tenue : chacun reprend l'arbalète en main.
            for (UUID id : protectedPlayers) {
                Player player = Bukkit.getPlayer(id);
                if (player != null) {
                    player.getInventory().setHeldItemSlot(0);
                }
            }
        }
    }

    @Override
    public void listen(Events events) {
        this.events = events;
    }

    // ----------------------------------------------------------------- cibles

    @Override
    public int spawn(int slotIndex, boolean good) {
        List<Slot> slots = readSlots();
        Slot slot = slots.get(Math.floorMod(slotIndex, slots.size()));
        World world = Bukkit.getWorld(slot.spawn().world());
        Location at = location(world, slot.spawn());
        Entity entity = good
                ? world.spawn(at, ZombieVillager.class, z -> {
                    z.setShouldBurnInDay(false);
                    z.setBaby(false);
                    z.setVillagerType(randomOf(Registry.VILLAGER_TYPE.stream().toList()));
                    z.setVillagerProfession(randomOf(Registry.VILLAGER_PROFESSION.stream().toList()));
                    calm(z);
                })
                : world.spawn(at, Villager.class, v -> {
                    v.setVillagerType(randomOf(Registry.VILLAGER_TYPE.stream().toList()));
                    v.setProfession(randomOf(Registry.VILLAGER_PROFESSION.stream().toList()));
                    calm(v);
                });
        int id = nextId++;
        targets.put(id, new Target(entity, slot));
        targetByEntity.put(entity.getUniqueId(), id);
        return id;
    }

    /** Invulnérable, silencieuse, sans volonté propre mais soumise à la gravité (setAware plutôt que couper l'IA). */
    private static void calm(org.bukkit.entity.Mob mob) {
        mob.setInvulnerable(true);
        mob.setSilent(true);
        mob.setAware(false);
        mob.setPersistent(false); // un plantage ne laisse pas de cibles : elles ne survivent pas au redémarrage
        mob.setRemoveWhenFarAway(false);
        mob.setCanPickupItems(false);
    }

    private <T> T randomOf(List<T> list) {
        return list.get(random.nextInt(list.size()));
    }

    @Override
    public boolean emerged(int targetId) {
        Target target = targets.get(targetId);
        if (target == null) {
            return true;
        }
        if (!target.emerged && target.entity.getLocation().getY() <= target.slot.exit().y()) {
            target.emerged = true;
            target.entity.getWorld().spawnParticle(Particle.CLOUD, target.entity.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.02);
        }
        return target.emerged;
    }

    @Override
    public void sparkle(int targetId) {
        Target target = targets.get(targetId);
        if (target != null) {
            target.entity.getWorld().spawnParticle(Particle.CRIT, target.entity.getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.2);
        }
    }

    @Override
    public void openTrap(int targetId) {
        Target target = targets.get(targetId);
        if (target == null) {
            return;
        }
        Block block = trapBlock(target.entity.getWorld(), target.slot.trap());
        if (block.getBlockData() instanceof TrapDoor door) {
            trapOriginal.putIfAbsent(block, door.isOpen());
            door.setOpen(true);
            block.setBlockData(door, false);
            block.getWorld().playSound(block.getLocation(), org.bukkit.Sound.BLOCK_WOODEN_TRAPDOOR_OPEN, 1f, 1f);
        }
    }

    @Override
    public void discard(int targetId) {
        Target target = targets.remove(targetId);
        if (target == null) {
            return;
        }
        targetByEntity.remove(target.entity.getUniqueId());
        Block block = trapBlock(target.entity.getWorld(), target.slot.trap());
        target.entity.remove();
        closeTrap(block);
    }

    private void closeTrap(Block block) {
        Boolean original = trapOriginal.remove(block);
        if (original != null && block.getBlockData() instanceof TrapDoor door) {
            door.setOpen(original);
            block.setBlockData(door, false);
        }
    }

    // ------------------------------------------------------------------- tirs

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (shooting || !protectedPlayers.contains(event.getPlayer().getUniqueId())) {
            return;
        }
        if ((event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)
                && event.getPlayer().getInventory().getItemInMainHand().getType() == Material.CROSSBOW) {
            event.setUseItemInHand(Event.Result.DENY);
        }
    }

    @EventHandler
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !protectedPlayers.contains(player.getUniqueId())) {
            return;
        }
        if (!shooting) {
            event.setCancelled(true);
            return;
        }
        if (event.getProjectile() instanceof AbstractArrow arrow) {
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            arrow.setCritical(false);
            UUID arrowId = arrow.getUniqueId();
            arrows.put(arrowId, player.getUniqueId());
            tasks.add(Bukkit.getScheduler().runTaskLater(plugin, () -> {
                UUID shooter = arrows.remove(arrowId);
                if (shooter != null) {
                    Entity gone = Bukkit.getEntity(arrowId);
                    if (gone != null) {
                        gone.remove();
                    }
                    events.miss(shooter);
                }
            }, ARROW_LIFETIME_TICKS));
        }
        // Une flèche est rendue après chaque tir : la main secondaire redevient pleine, l'arbalète se recharge.
        tasks.add(Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && protectedPlayers.contains(player.getUniqueId())) {
                player.getInventory().setItemInOffHand(new ItemStack(Material.ARROW, 64));
            }
        }));
    }

    @EventHandler
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) {
            return;
        }
        UUID shooter = arrows.remove(arrow.getUniqueId());
        if (shooter == null) {
            return;
        }
        event.setCancelled(true);
        arrow.remove();
        Entity hit = event.getHitEntity();
        Integer id = hit == null ? null : targetByEntity.get(hit.getUniqueId());
        if (id != null) {
            events.hit(shooter, id, Bukkit.getCurrentTick());
        } else {
            events.miss(shooter);
        }
    }

    // ---------------------------------------------------- protections du décor

    private boolean locked(UUID id) {
        return protectedPlayers.contains(id);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (locked(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (locked(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (locked(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (locked(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (locked(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (locked(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (protectedPlayers.contains(id)) {
            release(List.of(id));
        }
    }

    // -------------------------------------------------------------------- fin

    @Override
    public void cleanup() {
        shooting = false;
        tasks.forEach(BukkitTask::cancel);
        tasks.clear();
        for (Target target : new ArrayList<>(targets.values())) {
            target.entity.remove();
        }
        targets.clear();
        targetByEntity.clear();
        for (Block block : new ArrayList<>(trapOriginal.keySet())) {
            closeTrap(block);
        }
        for (UUID arrowId : arrows.keySet()) {
            Entity arrow = Bukkit.getEntity(arrowId);
            if (arrow != null) {
                arrow.remove();
            }
        }
        arrows.clear();
        release(new ArrayList<>(saved.keySet()));
        protectedPlayers.clear();
    }

    /** Rend à ces joueurs leur barre d'inventaire, leur main secondaire et leur vulnérabilité. */
    @Override
    public void release(Collection<UUID> players) {
        for (UUID id : new ArrayList<>(players)) {
            Player player = Bukkit.getPlayer(id);
            ItemStack[] items = saved.remove(id);
            ItemStack off = savedOffHand.remove(id);
            if (player != null && items != null) {
                for (int i = 0; i < HOTBAR; i++) {
                    player.getInventory().setItem(i, items[i]);
                }
                player.getInventory().setItemInOffHand(off);
            }
            if (player != null && protectedPlayers.contains(id)) {
                player.setInvulnerable(false);
            }
            protectedPlayers.remove(id);
        }
    }
}
