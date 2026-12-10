package com.intrus.minigame.bonbloc;

import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Le monde du Bon bloc sur Paper. L'arène est un seul sol ; à chaque round un plancher posé ailleurs (hors d'accès)
 * y est copié. L'état d'origine de l'arène est gardé en mémoire et remis à la fin de l'épreuve. Pour la copie et la
 * disparition, seuls les blocs qui diffèrent sont touchés ; la liste des blocs de chaque plancher est gardée par type.
 */
public final class BukkitBonBlocField implements BonBlocField {

    private static final int HOTBAR = 9;
    private static final BlockData AIR = Material.AIR.createBlockData();

    /** Le contenu d'un plancher, lu une fois par épreuve : un bloc par case, rangés comme l'arène (x, puis y, puis z). */
    private static final class FloorData {
        final BlockData[] data;
        final Map<Material, int[]> positions;

        FloorData(World world, Region region) {
            this.data = new BlockData[(int) region.cells()];
            Map<Material, List<Integer>> found = new LinkedHashMap<>();
            int i = 0;
            for (int x = region.minX(); x <= region.maxX(); x++) {
                for (int y = region.minY(); y <= region.maxY(); y++) {
                    for (int z = region.minZ(); z <= region.maxZ(); z++) {
                        Block block = world.getBlockAt(x, y, z);
                        data[i] = block.getBlockData();
                        if (!block.getType().isAir()) {
                            found.computeIfAbsent(block.getType(), k -> new ArrayList<>()).add(i);
                        }
                        i++;
                    }
                }
            }
            this.positions = new LinkedHashMap<>();
            found.forEach((material, list) -> positions.put(material, list.stream().mapToInt(Integer::intValue).toArray()));
        }
    }

    private final Plugin plugin;
    private final Arenas arenas;
    private final Random random;
    private final BonBlocGuard guard;
    private final Map<UUID, ItemStack[]> hotbars = new HashMap<>();
    private final Set<UUID> protectedPlayers = new HashSet<>();

    // L'épreuve en cours (vidé par cleanup).
    private BonBlocLayout.Layout layout;
    private World world;
    private BlockData[] original;
    private BlockData[] current;
    private final Map<String, FloorData> floors = new HashMap<>();
    private final Deque<String> bag = new ArrayDeque<>();
    private FloorData active;
    private BukkitTask hideTask;

    public BukkitBonBlocField(Plugin plugin, Arenas arenas, Random random, BonBlocGuard guard) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.random = random;
        this.guard = guard;
        guard.onQuit(this::release);
        // Le serveur diffuse l'objet en main à chaque changement d'emplacement : on le recache aussitôt après.
        guard.onHeld(id -> Bukkit.getScheduler().runTask(plugin, () -> hideHeldItem(id)));
    }

    /**
     * Le bloc annoncé est en main de chaque joueur : l'intrus le reçoit avant les autres, donc un bloc en main le
     * trahirait. Les autres joueurs voient une main vide (le joueur, lui, voit son bloc).
     */
    private void hideHeldItem(UUID id) {
        Player holder = Bukkit.getPlayer(id);
        // Seuls les joueurs qui tiennent un bloc de l'épreuve : après la fin, plus rien ne rediffuserait leur vraie main.
        if (holder == null || !hotbars.containsKey(id) || holder.getInventory().getItemInMainHand().getType().isAir()) {
            return;
        }
        ItemStack none = new ItemStack(Material.AIR);
        for (Player viewer : holder.getWorld().getPlayers()) {
            if (!viewer.getUniqueId().equals(id)) {
                viewer.sendEquipmentChange(holder, EquipmentSlot.HAND, none);
            }
        }
    }

    /** Remontre aux autres la vraie main d'un joueur dont la barre vient d'être rendue. */
    private void showHeldItem(Player holder) {
        ItemStack real = holder.getInventory().getItemInMainHand();
        for (Player viewer : holder.getWorld().getPlayers()) {
            if (!viewer.getUniqueId().equals(holder.getUniqueId())) {
                viewer.sendEquipmentChange(holder, EquipmentSlot.HAND, real);
            }
        }
    }

    private void startHiding() {
        if (hideTask == null) {
            hideTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> new ArrayList<>(hotbars.keySet()).forEach(this::hideHeldItem), 1L, 2L);
        }
    }

    // ------------------------------------------------------------- planchers

    /** Lit la pose de l'admin la première fois de l'épreuve ; rend faux si rien n'est jouable. */
    private boolean load() {
        if (layout != null) {
            return true;
        }
        Optional<BonBlocLayout.Layout> read = BonBlocLayout.read(arenas);
        if (read.isEmpty()) {
            return false;
        }
        World w = Bukkit.getWorld(read.get().arena().world());
        if (w == null || read.get().floors().stream().anyMatch(f -> Bukkit.getWorld(f.region().world()) == null)) {
            return false;
        }
        layout = read.get();
        world = w;
        return true;
    }

    @Override
    public String pickFloor(String previous) {
        if (!load()) {
            return null;
        }
        if (bag.isEmpty()) {
            List<String> ids = new ArrayList<>(layout.floors().stream().map(BonBlocLayout.Floor::id).toList());
            Collections.shuffle(ids, random);
            if (ids.size() > 1 && ids.get(0).equals(previous)) {
                Collections.swap(ids, 0, 1);
            }
            bag.addAll(ids);
        }
        return bag.pollFirst();
    }

    private FloorData floor(String id) {
        return floors.computeIfAbsent(id, k -> {
            BonBlocLayout.Floor floor = layout.floors().stream().filter(f -> f.id().equals(k)).findFirst().orElseThrow();
            return new FloorData(Bukkit.getWorld(floor.region().world()), floor.region());
        });
    }

    /** Copie le plancher dans l'arène : seuls les blocs qui diffèrent de ce qui s'y trouve sont posés. */
    private void paste(String floorId) {
        Region arena = layout.arena();
        if (original == null) {
            original = new BlockData[(int) arena.cells()];
            int i = 0;
            for (int x = arena.minX(); x <= arena.maxX(); x++) {
                for (int y = arena.minY(); y <= arena.maxY(); y++) {
                    for (int z = arena.minZ(); z <= arena.maxZ(); z++) {
                        original[i++] = world.getBlockAt(x, y, z).getBlockData();
                    }
                }
            }
            current = original.clone();
        }
        active = floor(floorId);
        int i = 0;
        for (int x = arena.minX(); x <= arena.maxX(); x++) {
            for (int y = arena.minY(); y <= arena.maxY(); y++) {
                for (int z = arena.minZ(); z <= arena.maxZ(); z++) {
                    if (!current[i].equals(active.data[i])) {
                        world.getBlockAt(x, y, z).setBlockData(active.data[i], false);
                        current[i] = active.data[i];
                    }
                    i++;
                }
            }
        }
    }

    // ------------------------------------------------------------- le round

    @Override
    public void enter(String floorId, List<UUID> players) {
        if (!load()) {
            throw new IllegalStateException("arène introuvable");
        }
        paste(floorId);
        Location spawn = location(world, layout.spawn());
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            player.teleport(spawn);
            player.setInvulnerable(true);
            protectedPlayers.add(id);
            guard.lock(id);
        }
    }

    private static Location location(World world, Spot spot) {
        return new Location(world, spot.x(), spot.y(), spot.z(), spot.yaw(), spot.pitch());
    }

    @Override
    public Target pickTarget(String floorId) {
        if (active == null) {
            return null;
        }
        List<Material> kinds = active.positions.keySet().stream().filter(Material::isItem).toList();
        if (kinds.isEmpty()) {
            return null;
        }
        Material chosen = kinds.get(random.nextInt(kinds.size()));
        return new Target(chosen.name(), BlockNames.french(chosen.name()));
    }

    /** Garde la barre d'origine du joueur la première fois (rendue à la fin de l'épreuve). */
    private void saveHotbar(Player player) {
        hotbars.computeIfAbsent(player.getUniqueId(), k -> {
            ItemStack[] saved = new ItemStack[HOTBAR];
            for (int i = 0; i < HOTBAR; i++) {
                ItemStack item = player.getInventory().getItem(i);
                saved[i] = item == null ? null : item.clone();
            }
            return saved;
        });
    }

    @Override
    public void fillHotbar(Collection<UUID> players, Target target) {
        Material material = Material.valueOf(target.key());
        startHiding();
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            saveHotbar(player);
            for (int i = 0; i < HOTBAR; i++) {
                player.getInventory().setItem(i, new ItemStack(material, 1));
            }
            hideHeldItem(id); // aussitôt, puis au tick suivant : le serveur diffuse le vrai bloc en fin de tick
            Bukkit.getScheduler().runTask(plugin, () -> hideHeldItem(id));
        }
    }

    @Override
    public void clearHotbar(Collection<UUID> players) {
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || !hotbars.containsKey(id)) {
                continue; // rien n'a encore été donné à ce joueur
            }
            for (int i = 0; i < HOTBAR; i++) {
                player.getInventory().setItem(i, null);
            }
        }
    }

    @Override
    public void vanish(String floorId, Target target) {
        if (active == null) {
            return;
        }
        Region arena = layout.arena();
        int sy = arena.sizeY();
        int sz = arena.sizeZ();
        Material keep = Material.valueOf(target.key());
        int removed = 0;
        for (Map.Entry<Material, int[]> entry : active.positions.entrySet()) {
            if (entry.getKey() == keep) {
                continue;
            }
            for (int i : entry.getValue()) {
                int x = arena.minX() + i / (sy * sz);
                int y = arena.minY() + (i / sz) % sy;
                int z = arena.minZ() + i % sz;
                Block block = world.getBlockAt(x, y, z);
                // Un bloc retiré sur 7 envoie des éclats : l'effet sans faire ramer.
                if (removed++ % 7 == 0) {
                    world.spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 8, 0.3, 0.3, 0.3, block.getBlockData());
                }
                block.setType(Material.AIR, false);
                current[i] = AIR;
            }
        }
    }

    @Override
    public Set<UUID> fallen(String floorId, Collection<UUID> alive) {
        Set<UUID> out = new HashSet<>();
        for (UUID id : alive) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                out.add(id);
            } else if (layout != null && player.getLocation().getY() < layout.arena().eliminationY()) {
                out.add(id);
            }
        }
        return out;
    }

    @Override
    public void spectate(UUID id, String floorId) {
        Player player = Bukkit.getPlayer(id);
        if (player != null && layout != null) {
            player.teleport(location(world, layout.spawn()));
        }
    }

    // ---------------------------------------------------------------- fin

    @Override
    public void cleanup() {
        if (hideTask != null) {
            hideTask.cancel();
            hideTask = null;
        }
        if (original != null) {
            Region arena = layout.arena();
            int i = 0;
            for (int x = arena.minX(); x <= arena.maxX(); x++) {
                for (int y = arena.minY(); y <= arena.maxY(); y++) {
                    for (int z = arena.minZ(); z <= arena.maxZ(); z++) {
                        if (!current[i].equals(original[i])) {
                            world.getBlockAt(x, y, z).setBlockData(original[i], false);
                        }
                        i++;
                    }
                }
            }
        }
        layout = null;
        world = null;
        original = null;
        current = null;
        active = null;
        floors.clear();
        bag.clear();
        for (UUID id : new ArrayList<>(protectedPlayers)) {
            release(id);
        }
        for (UUID id : new ArrayList<>(hotbars.keySet())) {
            release(id);
        }
        guard.clear();
    }

    /** Rend à un joueur sa barre d'inventaire et sa vulnérabilité. */
    private void release(UUID id) {
        Player player = Bukkit.getPlayer(id);
        ItemStack[] saved = hotbars.remove(id);
        if (player != null) {
            if (saved != null) {
                for (int i = 0; i < HOTBAR; i++) {
                    player.getInventory().setItem(i, saved[i]);
                }
                showHeldItem(player);
            }
            if (protectedPlayers.contains(id)) {
                player.setInvulnerable(false);
            }
        }
        protectedPlayers.remove(id);
        guard.unlock(id);
    }
}
