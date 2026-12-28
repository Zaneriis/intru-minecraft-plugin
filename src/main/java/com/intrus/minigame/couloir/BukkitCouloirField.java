package com.intrus.minigame.couloir;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.minigame.bonbloc.Region;
import com.intrus.minigame.couloir.CouloirRules.Animation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.Firework;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Le monde du Couloir des portes sur Paper. Les portes sont des points posés par l'admin (le détecteur est une simple
 * distance au centre de l'embrasure, rien d'invisible dans le monde) ; le sol de chaque section est lu une fois puis remis
 * à neuf à la fin. Chaque événement d'élimination ne touche que le joueur qui a franchi la porte : entités sans
 * collision, effets visuels, aucun bloc modifié, aucune vraie explosion.
 */
public final class BukkitCouloirField implements CouloirField, Listener {

    private static final BlockData AIR = Material.AIR.createBlockData();

    /** Les vitesses d'origine d'un joueur immobilisé. */
    private record Frozen(float walkSpeed, double jump) {}

    /** Ce qu'un événement a créé, pour tout défaire à sa fin. */
    private static final class Playing {
        final List<Entity> entities = new ArrayList<>();
        final List<BukkitTask> tasks = new ArrayList<>();
        final List<Runnable> undo = new ArrayList<>();
    }

    private final Plugin plugin;
    private final Arenas arenas;
    private final Random random;

    private CouloirLayout.Layout layout;
    private World world;
    private double eliminationY;
    private final List<BlockData[]> originals = new ArrayList<>();
    private final Set<Integer> collapsed = new HashSet<>();
    private final List<Entity> boards = new ArrayList<>();
    private final Map<UUID, Entity> reveals = new HashMap<>();
    private final Map<UUID, Frozen> frozen = new HashMap<>();
    private final Map<UUID, Playing> playing = new HashMap<>();
    private final Set<UUID> invulnerable = new HashSet<>();
    private final Set<UUID> locked = new HashSet<>();
    private final Set<UUID> speeding = new HashSet<>();
    /** Sol des rangées posées mais non jouées, retiré pour la partie puis remis à neuf. */
    private final List<Region> hiddenRegions = new ArrayList<>();
    private final List<BlockData[]> hiddenOriginals = new ArrayList<>();

    public BukkitCouloirField(Plugin plugin, Arenas arenas, Random random) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.random = random;
    }

    @Override
    public int availableRows() {
        if (!CouloirLayout.arrivalReady(arenas) || !CouloirLayout.issues(arenas).isEmpty()) {
            return 0;
        }
        return CouloirLayout.usableRows(arenas);
    }

    @Override
    public void prepare(List<UUID> players) {
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            player.setInvulnerable(true);
            invulnerable.add(id);
            locked.add(id);
        }
    }

    // ------------------------------------------------------------------- arène

    private static Location at(World world, Spot spot) {
        return new Location(world, spot.x(), spot.y(), spot.z(), spot.yaw(), spot.pitch());
    }

    @Override
    public int setup(int rows) {
        Optional<CouloirLayout.Layout> read = CouloirLayout.read(arenas, rows);
        if (read.isEmpty()) {
            return 0;
        }
        World w = Bukkit.getWorld(read.get().arrival().world());
        if (w == null) {
            return 0;
        }
        for (CouloirLayout.Row row : read.get().rows()) {
            if (Bukkit.getWorld(row.section().world()) != w || row.doors().stream().anyMatch(d -> !d.world().equals(w.getName()))) {
                return 0; // tout l'arène doit être dans le même monde
            }
        }
        layout = read.get();
        world = w;
        collapsed.clear();
        originals.clear();
        int lowest = Integer.MAX_VALUE;
        for (CouloirLayout.Row row : layout.rows()) {
            Region region = row.section();
            BlockData[] saved = new BlockData[(int) region.cells()];
            int i = 0;
            for (int x = region.minX(); x <= region.maxX(); x++) {
                for (int y = region.minY(); y <= region.maxY(); y++) {
                    for (int z = region.minZ(); z <= region.maxZ(); z++) {
                        saved[i++] = world.getBlockAt(x, y, z).getBlockData();
                    }
                }
            }
            originals.add(saved);
            lowest = Math.min(lowest, region.minY());
        }
        eliminationY = lowest - 1;
        hiddenRegions.clear();
        hiddenOriginals.clear();
        // Rangées non jouées : le sol de leur section et leur décor (portes, murs) sont retirés, puis remis à la fin.
        // Tout est lu avant de rien vider, pour que deux volumes qui se recouvrent se restaurent correctement.
        int played = layout.rows().size();
        Optional<CouloirLayout.Layout> full = CouloirLayout.read(arenas, ArenaDefinitions.COULOIR_ROWS);
        if (full.isPresent()) {
            for (CouloirLayout.Row extra : full.get().rows()) {
                Region r = extra.section();
                if (extra.number() > played && r.world().equals(w.getName())) {
                    hiddenRegions.add(r);
                }
            }
        }
        for (int number = played + 1; number <= ArenaDefinitions.COULOIR_ROWS; number++) {
            Optional<Region> decor = CouloirLayout.decor(arenas, number);
            if (decor.isPresent() && decor.get().world().equals(w.getName())) {
                hiddenRegions.add(decor.get());
            }
        }
        for (Region r : hiddenRegions) {
            hiddenOriginals.add(save(r));
        }
        for (Region r : hiddenRegions) {
            fill(r, AIR);
        }
        int total = layout.rows().size();
        for (CouloirLayout.Row row : layout.rows()) {
            double cx = 0;
            double cz = 0;
            double top = Double.NEGATIVE_INFINITY;
            for (Region door : row.doors()) {
                cx += (door.minX() + door.maxX() + 1) / 2.0;
                cz += (door.minZ() + door.maxZ() + 1) / 2.0;
                top = Math.max(top, door.maxY() + 1);
            }
            cx /= row.doors().size();
            cz /= row.doors().size();
            Location above = new Location(world, cx, top + 0.2, cz);
            boolean fixed = row.panel().isPresent() && row.panel().get().world().equals(world.getName());
            if (fixed) {
                Spot s = row.panel().get();
                above = new Location(world, s.x(), s.y() + 1.62, s.z(), s.yaw(), 0f);
            }
            final boolean fixedPanel = fixed;
            int number = row.number();
            boards.add(world.spawn(above, TextDisplay.class, td -> {
                td.setPersistent(false);
                td.setBillboard(fixedPanel ? Display.Billboard.FIXED : Display.Billboard.CENTER);
                td.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
                td.text(Component.text("Rangée " + number + "/" + total, NamedTextColor.GOLD));
                td.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2f, 2f, 2f), new AxisAngle4f()));
            }));
        }
        return total;
    }

    @Override
    public int doorAt(UUID id, int row) {
        Player player = Bukkit.getPlayer(id);
        if (player == null || layout == null || row < 1 || row > layout.rows().size() || player.getWorld() != world) {
            return -1;
        }
        Location l = player.getLocation();
        List<Region> doors = layout.rows().get(row - 1).doors();
        double m = CouloirRules.DOOR_MARGIN;
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < doors.size(); i++) {
            Region d = doors.get(i);
            if (l.getY() < d.minY() - CouloirRules.DOOR_BELOW || l.getY() > d.maxY() + 1 + CouloirRules.DOOR_ABOVE) {
                continue;
            }
            // Distance horizontale au pavé de la porte (0 dedans) : avec la marge, deux portes collées se chevauchent, on prend la plus proche.
            double dx = Math.max(Math.max(d.minX() - l.getX(), 0), l.getX() - (d.maxX() + 1));
            double dz = Math.max(Math.max(d.minZ() - l.getZ(), 0), l.getZ() - (d.maxZ() + 1));
            if (dx <= m && dz <= m && dx * dx + dz * dz < bestDistance) {
                best = i;
                bestDistance = dx * dx + dz * dz;
            }
        }
        return best;
    }

    private BlockData[] save(Region region) {
        BlockData[] saved = new BlockData[(int) region.cells()];
        int i = 0;
        for (int x = region.minX(); x <= region.maxX(); x++) {
            for (int y = region.minY(); y <= region.maxY(); y++) {
                for (int z = region.minZ(); z <= region.maxZ(); z++) {
                    saved[i++] = world.getBlockAt(x, y, z).getBlockData();
                }
            }
        }
        return saved;
    }

    private void fill(Region region, BlockData data) {
        for (int x = region.minX(); x <= region.maxX(); x++) {
            for (int y = region.minY(); y <= region.maxY(); y++) {
                for (int z = region.minZ(); z <= region.maxZ(); z++) {
                    world.getBlockAt(x, y, z).setBlockData(data, false);
                }
            }
        }
    }

    private void restore(Region region, BlockData[] saved) {
        int i = 0;
        for (int x = region.minX(); x <= region.maxX(); x++) {
            for (int y = region.minY(); y <= region.maxY(); y++) {
                for (int z = region.minZ(); z <= region.maxZ(); z++) {
                    BlockData data = saved[i++];
                    Block block = world.getBlockAt(x, y, z);
                    if (!block.getBlockData().equals(data)) {
                        block.setBlockData(data, false);
                    }
                }
            }
        }
    }

    @Override
    public Set<UUID> fallen(Collection<UUID> alive) {
        Set<UUID> out = new HashSet<>();
        for (UUID id : alive) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                out.add(id);
            } else if (layout != null && player.getLocation().getY() < eliminationY) {
                out.add(id);
            }
        }
        return out;
    }

    @Override
    public void crack(int section) {
        if (layout == null || section < 0 || section >= layout.rows().size() || collapsed.contains(section)) {
            return;
        }
        Region region = layout.rows().get(section).section();
        int seen = 0;
        for (int x = region.minX(); x <= region.maxX(); x++) {
            for (int y = region.minY(); y <= region.maxY(); y++) {
                for (int z = region.minZ(); z <= region.maxZ(); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (!block.getType().isAir() && seen++ % 7 == 0) {
                        world.spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 1.0, 0.5), 4, 0.3, 0.1, 0.3, block.getBlockData());
                    }
                }
            }
        }
    }

    @Override
    public void collapse(int section) {
        if (layout == null || section < 0 || section >= layout.rows().size() || !collapsed.add(section)) {
            return;
        }
        Region region = layout.rows().get(section).section();
        int seen = 0;
        for (int x = region.minX(); x <= region.maxX(); x++) {
            for (int y = region.minY(); y <= region.maxY(); y++) {
                for (int z = region.minZ(); z <= region.maxZ(); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (block.getType().isAir()) {
                        continue;
                    }
                    if (seen++ % 7 == 0) {
                        world.spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 8, 0.3, 0.3, 0.3, block.getBlockData());
                    }
                    block.setType(Material.AIR, false);
                }
            }
        }
    }

    // ---------------------------------------------------------------- l'intrus

    @Override
    public void reveal(UUID intrus, int row, int door, boolean good) {
        Player player = Bukkit.getPlayer(intrus);
        if (player == null || layout == null || row < 1 || row > layout.rows().size()) {
            return;
        }
        Region zone = layout.rows().get(row - 1).doors().get(door);
        // Le contour couvre toute la porte, du coin bas au coin haut (légèrement rentré pour ne pas faire de z-fighting).
        Location corner = new Location(world, zone.minX(), zone.minY(), zone.minZ());
        BlockDisplay outline = world.spawn(corner, BlockDisplay.class, e -> {
            e.setVisibleByDefault(false); // personne ne le voit, sauf l'intrus à qui on le montre juste après
            e.setPersistent(false);
            e.setBlock(Material.WHITE_STAINED_GLASS.createBlockData());
            e.setTransformation(new Transformation(new Vector3f(0.05f, 0.05f, 0.05f), new AxisAngle4f(), new Vector3f(zone.sizeX() - 0.1f, zone.sizeY() - 0.1f, zone.sizeZ() - 0.1f), new AxisAngle4f()));
            e.setGlowing(true);
            e.setGlowColorOverride(good ? Color.LIME : Color.RED);
        });
        player.showEntity(plugin, outline);
        Entity old = reveals.put(intrus, outline);
        if (old != null) {
            old.remove();
        }
    }

    @Override
    public void unreveal(UUID intrus) {
        Entity old = reveals.remove(intrus);
        if (old != null) {
            old.remove();
        }
    }

    // ------------------------------------------------------------- éliminations

    private void freeze(Player player) {
        UUID id = player.getUniqueId();
        if (frozen.containsKey(id)) {
            return;
        }
        AttributeInstance jump = player.getAttribute(Attribute.JUMP_STRENGTH);
        frozen.put(id, new Frozen(player.getWalkSpeed(), jump == null ? 0 : jump.getBaseValue()));
        player.setWalkSpeed(0f);
        if (jump != null) {
            jump.setBaseValue(0);
        }
    }

    private void unfreeze(UUID id) {
        Frozen saved = frozen.remove(id);
        Player player = Bukkit.getPlayer(id);
        if (saved == null || player == null) {
            return;
        }
        player.setWalkSpeed(saved.walkSpeed());
        AttributeInstance jump = player.getAttribute(Attribute.JUMP_STRENGTH);
        if (jump != null) {
            jump.setBaseValue(saved.jump());
        }
    }

    private void later(Playing p, long ticks, Runnable task) {
        p.tasks.add(Bukkit.getScheduler().runTaskLater(plugin, task, ticks));
    }

    private void sound(Location at, String key, float pitch) {
        world.playSound(at, key, SoundCategory.WEATHER, 1f, pitch);
    }

    @Override
    public void startElimination(UUID id, Animation animation) {
        Player player = Bukkit.getPlayer(id);
        if (player == null || world == null) {
            return;
        }
        endElimination(id);
        Playing p = new Playing();
        playing.put(id, p);
        freeze(player);
        player.setVelocity(new Vector(0, 0, 0));
        Location base = player.getLocation();
        switch (animation) {
            case PISTON -> piston(player, p, base);
            case GOLEM -> golem(player, p, base);
            case THUNDER -> thunder(player, p, base);
            case TRAPDOOR -> trapdoor(player, p, base);
            case ANVIL -> anvil(player, p, base);
            case ROCKET -> rocket(player, p, base);
            case FANGS -> fangs(p, base);
            case CHICKEN -> chicken(player, p, base);
            case EXPLOSION -> explosion(player, p, base);
        }
    }

    private BlockDisplay display(Playing p, Location at, BlockData data, float sx, float sy, float sz) {
        BlockDisplay d = world.spawn(at, BlockDisplay.class, e -> {
            e.setPersistent(false);
            e.setBlock(data);
            e.setTransformation(new Transformation(new Vector3f(-sx / 2f, 0f, -sz / 2f), new AxisAngle4f(), new Vector3f(sx, sy, sz), new AxisAngle4f()));
        });
        p.entities.add(d);
        return d;
    }

    private void piston(Player player, Playing p, Location base) {
        Location foot = new Location(world, base.getX(), Math.floor(base.getY()) - 1, base.getZ());
        BlockDisplay head = display(p, foot, Bukkit.createBlockData("minecraft:piston_head[facing=up]"), 1f, 1f, 1f);
        sound(base, "minecraft:block.piston.extend", 1f);
        later(p, 3, () -> head.teleport(foot.clone().add(0, 0.5, 0)));
        later(p, 5, () -> {
            player.setVelocity(new Vector(0, 2.2, 0));
            world.spawnParticle(Particle.CLOUD, base, 12, 0.3, 0.1, 0.3, 0.05);
        });
        later(p, 30, () -> world.spawnParticle(Particle.CLOUD, player.getLocation(), 30, 0.4, 0.4, 0.4, 0.05));
    }

    private void golem(Player player, Playing p, Location base) {
        Vector dir = base.getDirection().setY(0);
        if (dir.lengthSquared() < 1.0E-4) {
            dir = new Vector(0, 0, 1);
        }
        dir.normalize();
        Location spot = base.clone().add(dir.clone().multiply(1.8));
        spot.setDirection(dir.clone().multiply(-1));
        IronGolem golem = world.spawn(spot, IronGolem.class, g -> {
            g.setAI(false);
            g.setSilent(true);
            g.setInvulnerable(true);
            g.setPersistent(false);
            g.setCollidable(false);
        });
        p.entities.add(golem);
        Vector push = dir.clone().multiply(1.6).setY(1.1);
        later(p, 8, () -> {
            golem.attack(player); // joue le coup ; le joueur est invulnérable, c'est nous qui l'envoyons valser
            sound(base, "minecraft:entity.iron_golem.attack", 1f);
        });
        later(p, 10, () -> player.setVelocity(push));
        later(p, 40, () -> {
            world.spawnParticle(Particle.CLOUD, golem.getLocation().add(0, 1, 0), 25, 0.5, 0.8, 0.5, 0.05);
            golem.remove();
        });
    }

    private void thunder(Player player, Playing p, Location base) {
        world.strikeLightningEffect(base);
        player.setFireTicks(20);
        p.undo.add(() -> player.setFireTicks(0));
        for (int t = 2; t <= 20; t += 6) {
            later(p, t, () -> world.spawnParticle(Particle.FLAME, player.getLocation().add(0, 1, 0), 10, 0.3, 0.6, 0.3, 0.02));
        }
        later(p, 22, () -> world.spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.02));
    }

    private void trapdoor(Player player, Playing p, Location base) {
        Location floor = new Location(world, base.getX(), Math.floor(base.getY()) + 0.01, base.getZ());
        sound(base, "minecraft:block.wooden_trapdoor.open", 1f);
        display(p, floor, Material.BLACK_CONCRETE.createBlockData(), 1.6f, 0.02f, 1.6f);
        for (int i = 1; i <= 12; i++) {
            int step = i;
            later(p, 5 + i, () -> {
                Location down = base.clone().add(0, -0.3 * step, 0);
                down.setYaw(player.getLocation().getYaw());
                down.setPitch(player.getLocation().getPitch());
                player.teleport(down);
            });
        }
    }

    private void anvil(Player player, Playing p, Location base) {
        BlockDisplay anvil = display(p, base.clone().add(0, 6, 0), Material.ANVIL.createBlockData(), 1f, 1f, 1f);
        for (int i = 1; i <= 6; i++) {
            double y = 6 - (6 - 1.8) * i / 6.0;
            later(p, i, () -> anvil.teleport(base.clone().add(0, y, 0)));
        }
        later(p, 7, () -> {
            sound(base, "minecraft:block.anvil.land", 1f);
            AttributeInstance scale = player.getAttribute(Attribute.SCALE);
            if (scale != null) {
                double before = scale.getBaseValue();
                p.undo.add(() -> scale.setBaseValue(before));
                scale.setBaseValue(0.15);
            }
            anvil.teleport(base.clone().add(0, 0.2, 0));
        });
    }

    private void rocket(Player player, Playing p, Location base) {
        sound(base, "minecraft:entity.firework_rocket.launch", 1f);
        for (int i = 1; i <= 25; i++) {
            later(p, i, () -> {
                player.setVelocity(new Vector(0, 0.9, 0));
                world.spawnParticle(Particle.FIREWORK, player.getLocation(), 6, 0.1, 0.1, 0.1, 0.02);
            });
        }
        later(p, 27, () -> {
            Firework firework = world.spawn(player.getLocation(), Firework.class, f -> {
                FireworkMeta meta = f.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder().withColor(Color.ORANGE, Color.YELLOW).with(FireworkEffect.Type.BALL_LARGE).build());
                f.setFireworkMeta(meta);
            });
            p.entities.add(firework);
            firework.detonate();
        });
    }

    private void fangs(Playing p, Location base) {
        for (int i = 0; i < 6; i++) {
            double angle = i * Math.PI / 3.0;
            Location around = base.clone().add(Math.cos(angle) * 1.3, 0, Math.sin(angle) * 1.3);
            later(p, 2 + i * 2, () -> p.entities.add(world.spawn(around, EvokerFangs.class, f -> f.setPersistent(false))));
        }
    }

    private void chicken(Player player, Playing p, Location base) {
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other != player) {
                other.hidePlayer(plugin, player);
            }
        }
        p.undo.add(() -> {
            for (Player other : Bukkit.getOnlinePlayers()) {
                other.showPlayer(plugin, player);
            }
        });
        world.spawnParticle(Particle.CLOUD, base.clone().add(0, 1, 0), 40, 0.4, 0.6, 0.4, 0.05);
        sound(base, "minecraft:entity.chicken.ambient", 1f);
        Chicken chicken = world.spawn(base, Chicken.class, c -> {
            c.setPersistent(false);
            c.setInvulnerable(true);
        });
        p.entities.add(chicken);
        double angle = random.nextDouble() * Math.PI * 2;
        Vector away = new Vector(Math.cos(angle) * 0.35, 0.25, Math.sin(angle) * 0.35);
        for (int t = 6; t <= 54; t += 8) {
            later(p, t, () -> chicken.setVelocity(away));
        }
    }

    private void explosion(Player player, Playing p, Location base) {
        BlockDisplay tnt = display(p, base, Material.TNT.createBlockData(), 0.9f, 0.9f, 0.9f);
        sound(base, "minecraft:entity.tnt.primed", 1f);
        later(p, 15, () -> {
            tnt.remove();
            world.spawnParticle(Particle.EXPLOSION_EMITTER, base.clone().add(0, 0.5, 0), 1);
            world.spawnParticle(Particle.SMOKE, base.clone().add(0, 0.5, 0), 30, 0.4, 0.4, 0.4, 0.05);
            sound(base, "minecraft:entity.generic.explode", 1f);
            double angle = random.nextDouble() * Math.PI * 2;
            player.setVelocity(new Vector(Math.cos(angle) * 0.5, 1.2, Math.sin(angle) * 0.5));
        });
    }

    @Override
    public void endElimination(UUID id) {
        Playing p = playing.remove(id);
        unfreeze(id);
        if (p == null) {
            return;
        }
        p.tasks.forEach(BukkitTask::cancel);
        p.entities.forEach(Entity::remove);
        p.undo.forEach(Runnable::run);
    }

    // ---------------------------------------------------------------- arrivée

    @Override
    public void startRun(UUID id, boolean fast) {
        Player player = Bukkit.getPlayer(id);
        if (player != null && fast) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 1, false, false));
            speeding.add(id);
        }
    }

    @Override
    public boolean inArrival(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null || layout == null || world == null || !player.getWorld().equals(world)) {
            return false;
        }
        Region z = layout.arrival();
        Location l = player.getLocation();
        return l.getX() >= z.minX() && l.getX() < z.maxX() + 1 && l.getZ() >= z.minZ() && l.getZ() < z.maxZ() + 1
                && l.getY() >= z.minY() && l.getY() <= layout.standY() + 3;
    }

    private void clearSpeed(UUID id) {
        if (speeding.remove(id)) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                player.removePotionEffect(PotionEffectType.SPEED);
            }
        }
    }

    @Override
    public void arrive(UUID id) {
        Player player = Bukkit.getPlayer(id);
        clearSpeed(id);
        if (player == null || layout == null) {
            return;
        }
        world.spawn(player.getLocation(), Firework.class, f -> {
            FireworkMeta meta = f.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().withColor(Color.LIME, Color.WHITE, Color.AQUA).with(FireworkEffect.Type.BALL).build());
            f.setFireworkMeta(meta);
            f.detonate();
        });
    }

    @Override
    public void spectate(UUID id) {
        Player player = Bukkit.getPlayer(id);
        Optional<Spot> spot = arenas.first(ArenaDefinitions.COULOIR, ArenaDefinitions.SPECTATEUR);
        if (player != null && spot.isPresent()) {
            World w = Bukkit.getWorld(spot.get().world());
            if (w != null) {
                player.teleport(at(w, spot.get()));
            }
        }
    }

    // ---------------------------------------------------------------------- fin

    @Override
    public void release(UUID id) {
        clearSpeed(id);
        endElimination(id);
        unreveal(id);
        Player player = Bukkit.getPlayer(id);
        if (player != null && invulnerable.contains(id)) {
            player.setInvulnerable(false);
        }
        invulnerable.remove(id);
        locked.remove(id);
    }

    @Override
    public void cleanup() {
        for (UUID id : new ArrayList<>(playing.keySet())) {
            endElimination(id);
        }
        for (UUID id : new ArrayList<>(frozen.keySet())) {
            unfreeze(id);
        }
        for (UUID id : new ArrayList<>(reveals.keySet())) {
            unreveal(id);
        }
        boards.forEach(Entity::remove);
        boards.clear();
        if (layout != null && world != null) {
            for (int s = 0; s < originals.size(); s++) {
                Region region = layout.rows().get(s).section();
                BlockData[] saved = originals.get(s);
                int i = 0;
                for (int x = region.minX(); x <= region.maxX(); x++) {
                    for (int y = region.minY(); y <= region.maxY(); y++) {
                        for (int z = region.minZ(); z <= region.maxZ(); z++) {
                            BlockData data = saved[i++];
                            Block block = world.getBlockAt(x, y, z);
                            if (!block.getBlockData().equals(data)) {
                                block.setBlockData(data, false);
                            }
                        }
                    }
                }
            }
        }
        originals.clear();
        if (world != null) {
            for (int h = 0; h < hiddenRegions.size(); h++) {
                restore(hiddenRegions.get(h), hiddenOriginals.get(h));
            }
        }
        hiddenRegions.clear();
        hiddenOriginals.clear();
        for (UUID id : new ArrayList<>(speeding)) {
            clearSpeed(id);
        }
        collapsed.clear();
        layout = null;
        world = null;
        for (UUID id : new ArrayList<>(invulnerable)) {
            release(id);
        }
        locked.clear();
    }

    // -------------------------------------------------------------- écouteurs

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

    /** Ni bouton, ni porte, ni trappe réels à manipuler pendant l'épreuve. */
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getClickedBlock() != null && locked.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && locked.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (locked.contains(id) || playing.containsKey(id)) {
            release(id);
        }
    }
}
