package com.intrus.minigame.bonbloc;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import java.util.ArrayList;
import java.util.Collection;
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
import org.bukkit.inventory.ItemStack;

/**
 * Le monde du Bon bloc sur Paper. Chaque map est photographiée en mémoire la première fois qu'elle sert, puis remise
 * à neuf avant chaque passage et à la fin de l'épreuve. Sur de grandes maps cela lit une fois chaque bloc ; ensuite
 * seuls les blocs du sol qui ne sont pas du type annoncé sont touchés (liste gardée en mémoire par type).
 */
public final class BukkitBonBlocField implements BonBlocField {

    private static final int HOTBAR = 9;
    private static final long MAX_CELLS = 500_000;

    /** Une map posée par l'admin : sol et spawns. */
    private record MapDef(String id, Region region, List<Spot> spawns) {}

    /** L'état d'origine du sol d'une map. */
    private static final class Snapshot {
        final World world;
        final Region region;
        final BlockData[] data;
        final Map<Material, List<int[]>> positions = new LinkedHashMap<>();

        Snapshot(World world, Region region) {
            this.world = world;
            this.region = region;
            this.data = new BlockData[(int) region.cells()];
            int i = 0;
            for (int x = region.minX(); x <= region.maxX(); x++) {
                for (int y = region.minY(); y <= region.maxY(); y++) {
                    for (int z = region.minZ(); z <= region.maxZ(); z++) {
                        Block block = world.getBlockAt(x, y, z);
                        data[i++] = block.getBlockData();
                        if (!block.getType().isAir()) {
                            positions.computeIfAbsent(block.getType(), k -> new ArrayList<>()).add(new int[] {x, y, z});
                        }
                    }
                }
            }
        }

        /** Remet chaque bloc de la région dans son état d'origine. */
        void restore() {
            int i = 0;
            for (int x = region.minX(); x <= region.maxX(); x++) {
                for (int y = region.minY(); y <= region.maxY(); y++) {
                    for (int z = region.minZ(); z <= region.maxZ(); z++) {
                        Block block = world.getBlockAt(x, y, z);
                        if (!block.getBlockData().equals(data[i])) {
                            block.setBlockData(data[i], false);
                        }
                        i++;
                    }
                }
            }
        }
    }

    private final Arenas arenas;
    private final Random random;
    private final BonBlocGuard guard;
    private final Map<String, Snapshot> snapshots = new HashMap<>();
    private final Map<UUID, ItemStack[]> hotbars = new HashMap<>();
    private final Set<UUID> protectedPlayers = new HashSet<>();

    public BukkitBonBlocField(Arenas arenas, Random random, BonBlocGuard guard) {
        this.arenas = arenas;
        this.random = random;
        this.guard = guard;
        guard.onQuit(this::release);
    }

    // ---------------------------------------------------------------- maps

    private Optional<MapDef> map(int number) {
        List<Spot> corners = arenas.spots(ArenaDefinitions.BON_BLOC, ArenaDefinitions.bonBlocCorner(number));
        List<Spot> spawns = arenas.spots(ArenaDefinitions.BON_BLOC, ArenaDefinitions.bonBlocSpawn(number));
        if (corners.size() < 2 || spawns.isEmpty() || !corners.get(0).world().equals(corners.get(1).world())) {
            return Optional.empty();
        }
        Region region = Region.of(corners.get(0), corners.get(1));
        if (region.cells() > MAX_CELLS || Bukkit.getWorld(region.world()) == null) {
            return Optional.empty();
        }
        return Optional.of(new MapDef("map" + number, region, spawns));
    }

    private Optional<MapDef> map(String id) {
        try {
            return map(Integer.parseInt(id.substring(3)));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    @Override
    public String pickMap(String previous, int players) {
        List<String> usable = new ArrayList<>();
        for (int n = 1; n <= ArenaDefinitions.BON_BLOC_MAPS; n++) {
            Optional<MapDef> def = map(n);
            if (def.isPresent() && def.get().spawns().size() >= players) {
                usable.add(def.get().id());
            }
        }
        if (usable.size() > 1) {
            usable.remove(previous);
        }
        return usable.isEmpty() ? null : usable.get(random.nextInt(usable.size()));
    }

    /** La photo de la map : prise la première fois, sinon la map est remise à neuf. */
    private Snapshot snapshot(MapDef def) {
        Snapshot existing = snapshots.get(def.id());
        if (existing != null) {
            existing.restore();
            return existing;
        }
        Snapshot created = new Snapshot(Bukkit.getWorld(def.region().world()), def.region());
        snapshots.put(def.id(), created);
        return created;
    }

    // ------------------------------------------------------------- le round

    @Override
    public void enter(String mapId, List<UUID> players) {
        MapDef def = map(mapId).orElseThrow(() -> new IllegalStateException("map introuvable : " + mapId));
        Snapshot snap = snapshot(def);
        List<Spot> spawns = safeSpawns(snap.world, def.spawns());
        int next = 0;
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            Spot spot = spawns.get(next % spawns.size());
            next++;
            player.teleport(location(snap.world, spot));
            player.setInvulnerable(true);
            protectedPlayers.add(id);
            guard.lock(id);
        }
    }

    /**
     * Les spawns utilisables (bloc solide sous les pieds, deux blocs d'air au-dessus), pour répartir les joueurs
     * chacun sur le sien ; à défaut, tous les spawns de la map.
     */
    private static List<Spot> safeSpawns(World world, List<Spot> spawns) {
        List<Spot> safe = new ArrayList<>();
        for (Spot spot : spawns) {
            Block feet = world.getBlockAt((int) Math.floor(spot.x()), (int) Math.floor(spot.y()), (int) Math.floor(spot.z()));
            if (feet.getRelative(0, -1, 0).getType().isSolid() && feet.getType().isAir()
                    && feet.getRelative(0, 1, 0).getType().isAir()) {
                safe.add(spot);
            }
        }
        return safe.isEmpty() ? spawns : safe;
    }

    private static Location location(World world, Spot spot) {
        return new Location(world, spot.x(), spot.y(), spot.z(), spot.yaw(), spot.pitch());
    }

    @Override
    public Target pickTarget(String mapId) {
        Snapshot snap = snapshots.get(mapId);
        if (snap == null) {
            return null;
        }
        List<Material> kinds = snap.positions.keySet().stream().filter(Material::isItem).toList();
        if (kinds.isEmpty()) {
            return null;
        }
        Material chosen = kinds.get(random.nextInt(kinds.size()));
        return new Target(chosen.name(), BlockNames.french(chosen.name()));
    }

    @Override
    public void fillHotbar(Collection<UUID> players, Target target) {
        Material material = Material.valueOf(target.key());
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            hotbars.computeIfAbsent(id, k -> {
                ItemStack[] saved = new ItemStack[HOTBAR];
                for (int i = 0; i < HOTBAR; i++) {
                    ItemStack item = player.getInventory().getItem(i);
                    saved[i] = item == null ? null : item.clone();
                }
                return saved;
            });
            for (int i = 0; i < HOTBAR; i++) {
                player.getInventory().setItem(i, new ItemStack(material, 64));
            }
        }
    }

    @Override
    public void vanish(String mapId, Target target) {
        Snapshot snap = snapshots.get(mapId);
        if (snap == null) {
            return;
        }
        Material keep = Material.valueOf(target.key());
        int removed = 0;
        for (Map.Entry<Material, List<int[]>> entry : snap.positions.entrySet()) {
            if (entry.getKey() == keep) {
                continue;
            }
            for (int[] p : entry.getValue()) {
                Block block = snap.world.getBlockAt(p[0], p[1], p[2]);
                // Un bloc retiré sur 7 envoie des éclats : l'effet sans faire ramer.
                if (removed++ % 7 == 0) {
                    snap.world.spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 8, 0.3, 0.3, 0.3, block.getBlockData());
                }
                block.setType(Material.AIR, false);
            }
        }
    }

    @Override
    public Set<UUID> fallen(String mapId, Collection<UUID> alive) {
        Snapshot snap = snapshots.get(mapId);
        Set<UUID> out = new HashSet<>();
        for (UUID id : alive) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                out.add(id);
            } else if (snap != null && player.getLocation().getY() < snap.region.eliminationY()) {
                out.add(id);
            }
        }
        return out;
    }

    @Override
    public void spectate(UUID id, String mapId) {
        Player player = Bukkit.getPlayer(id);
        Optional<MapDef> def = map(mapId);
        Snapshot snap = snapshots.get(mapId);
        if (player != null && def.isPresent() && snap != null) {
            player.teleport(location(snap.world, def.get().spawns().get(0)));
        }
    }

    // ---------------------------------------------------------------- fin

    @Override
    public void cleanup() {
        snapshots.values().forEach(Snapshot::restore);
        snapshots.clear();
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
            }
            if (protectedPlayers.contains(id)) {
                player.setInvulnerable(false);
            }
        }
        protectedPlayers.remove(id);
        guard.unlock(id);
    }
}
