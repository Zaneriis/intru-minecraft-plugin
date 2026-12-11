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
import org.bukkit.entity.ArmorStand;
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
import org.bukkit.event.entity.EntityDismountEvent;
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
 * Le monde de Tir réflexe sur Paper. L'admin pose une seule position de cible : un point d'apparition en hauteur, où la cible tombe, et la trappe qui
 * la reçoit puis s'ouvre. Les joueurs ont une arbalète chargée en case 1 et une
 * pile de flèches en main secondaire (rendue après chaque tir) ; leurs tirs sont suivis flèche par flèche.
 */
public final class BukkitTirReflexeField implements TirReflexeField, Listener {

    private static final int HOTBAR = 9;
    /** Une flèche qui n'a rien touché au bout de ce délai est retirée et comptée perdue (tir vers le ciel). */
    private static final long ARROW_LIFETIME_TICKS = 100;
    private static final int QUICK_CHARGE_LEVEL = 1;
    /** Hauteur du siège par rapport au haut du bloc coussin (à régler à l'œil : 0 = assis dans le coussin). */
    private static final double SEAT_OFFSET = 0.0;
    private int seatIndex;

    /** La cible et le bloc de trappe qui la reçoit, mémorisé à l'apparition (retirer le point en cours d'épreuve n'y change rien). */
    private record Target(Entity entity, Block trap) {}

    private final Map<Block, Boolean> trapOriginal = new HashMap<>();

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
    /** Le siège invisible de chaque joueur assis sur son coussin. */
    private final Map<UUID, ArmorStand> seats = new HashMap<>();

    public BukkitTirReflexeField(Plugin plugin, Arenas arenas, Random random) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.random = random;
    }

    // ------------------------------------------------------------ position

    private Spot position() {
        Spot spot = arenas.first(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_SPAWN).orElse(null);
        Spot trap = trapSpot();
        return spot != null && trap != null && trap.world().equals(spot.world()) && Bukkit.getWorld(spot.world()) != null ? spot : null;
    }

    private Spot trapSpot() {
        return arenas.first(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_TRAPPE).orElse(null);
    }

    private Block trapBlock(World world) {
        Spot trap = trapSpot();
        return world.getBlockAt((int) Math.floor(trap.x()), (int) Math.floor(trap.y()) - 1, (int) Math.floor(trap.z()));
    }

    @Override
    public boolean hasTarget() {
        return position() != null;
    }

    private static Location location(World world, Spot spot) {
        return new Location(world, spot.x(), spot.y(), spot.z(), spot.yaw(), spot.pitch());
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
            player.setInvulnerable(true);
            protectedPlayers.add(id);
            seat(player, seatIndex++);
        }
    }

    /** Téléporte le joueur assis sur son coussin (un par joueur, dans l'ordre) : un siège invisible le retient. */
    private void seat(Player player, int index) {
        List<Spot> cushions = arenas.spots(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_COUSSIN);
        if (cushions.isEmpty()) {
            plugin.getLogger().warning("Tir réflexe : aucun coussin posé, les joueurs ne sont pas assis (/intrus verifier).");
            return;
        }
        Spot spot = cushions.get(index % cushions.size());
        World world = Bukkit.getWorld(spot.world());
        if (world == null) {
            plugin.getLogger().warning("Tir réflexe : monde du coussin introuvable (" + spot.world() + "), les joueurs ne sont pas assis.");
            return;
        }
        Location at = location(world, spot);
        Spot target = position();
        if (target != null && target.world().equals(spot.world())) {
            // Face à la cible.
            at.setDirection(new org.bukkit.util.Vector(target.x() - spot.x(), target.y() - spot.y() - 1.0, target.z() - spot.z()));
        }
        player.teleport(at);
        ArmorStand stand = world.spawn(at.clone().add(0, SEAT_OFFSET, 0), ArmorStand.class, s -> {
            s.setInvisible(true);
            s.setMarker(true);
            s.setGravity(false);
            s.setInvulnerable(true);
            s.setSilent(true);
            s.setPersistent(false);
            s.addScoreboardTag("intrus_siege");
        });
        seats.put(player.getUniqueId(), stand);
        stand.addPassenger(player);
    }

    /** Un joueur assis ne peut pas se relever. */
    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (event.getEntity() instanceof Player player) {
            ArmorStand stand = seats.get(player.getUniqueId());
            if (stand != null && stand.equals(event.getDismounted())) {
                event.setCancelled(true);
            }
        }
    }

    private void unseat(UUID id) {
        ArmorStand stand = seats.remove(id); // d'abord retiré de la liste : le départ du siège n'est plus refusé
        if (stand != null) {
            stand.eject();
            stand.remove();
        }
    }

    @Override
    public void setShooting(boolean on) {
        shooting = on;
        if (on) {
            // Le départ est donné (tout le monde est prêt) : l'arbalète chargée arrive en case 1 et est prise en main,
            // les flèches en main secondaire.
            for (UUID id : protectedPlayers) {
                Player player = Bukkit.getPlayer(id);
                if (player != null) {
                    player.getInventory().setItem(0, crossbow());
                    player.getInventory().setItemInOffHand(new ItemStack(Material.ARROW, 64));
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
    public int spawn(boolean good) {
        Spot spot = position();
        World world = Bukkit.getWorld(spot.world());
        Location at = location(world, spot);
        Entity entity = good
                ? world.spawn(at, ZombieVillager.class, false, z -> {
                    z.setShouldBurnInDay(false);
                    z.setBaby(false);
                    z.setVillagerType(randomOf(Registry.VILLAGER_TYPE.stream().toList()));
                    z.setVillagerProfession(randomOf(Registry.VILLAGER_PROFESSION.stream().toList()));
                    calm(z);
                })
                : world.spawn(at, Villager.class, false, v -> {
                    v.setVillagerType(randomOf(Registry.VILLAGER_TYPE.stream().toList()));
                    v.setProfession(randomOf(Registry.VILLAGER_PROFESSION.stream().toList()));
                    calm(v);
                });
        // randomizeData = false : pas de tirage du jeu (zombie sur poulet, bébé, équipement) ; au cas où, on descend de toute monture.
        Entity vehicle = entity.getVehicle();
        if (vehicle != null) {
            entity.leaveVehicle();
            vehicle.remove();
        }
        int id = nextId++;
        targets.put(id, new Target(entity, trapBlock(world)));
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
        Block block = target.trap();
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
        Block block = target.trap();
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
        new ArrayList<>(seats.keySet()).forEach(this::unseat);
        protectedPlayers.clear();
        seatIndex = 0;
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
            unseat(id);
            protectedPlayers.remove(id);
        }
    }
}
