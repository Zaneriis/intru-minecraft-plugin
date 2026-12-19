package com.intrus.minigame.woolbow;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.display.Sounds;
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
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Le monde de Woolbow sur Paper. La zone des ballons est un pavé posé par deux coins ; chaque ballon est une entité
 * d'affichage d'objet qui porte le modèle 3D du pack ({@code dulia:woolbow.balloon_<couleur>}). Les flèches sont suivies
 * à chaque tick : un ballon est touché quand le trajet de la flèche traverse sa boîte. La silhouette de l'intrus est une copie
 * lumineuse du ballon, visible de lui seul.
 */
public final class BukkitWoolbowField implements WoolbowField, Listener {

    private static final int HOTBAR = 9;
    /** Une flèche qui n'a rien touché au bout de ce délai est retirée. */
    private static final long ARROW_LIFETIME_TICKS = 100;
    /** Taille du modèle affiché (à régler à l'œil : 1 = taille d'origine du modèle). */
    private static final float BALLOON_SCALE = 0.7f;
    /** Moitié de la boîte de touche (largeur, hauteur, profondeur), centrée sur la position du ballon. */
    private static final double HALF_WIDTH = 0.7;
    private static final double HALF_HEIGHT = 0.85;
    /** Distance minimale entre deux ballons, pour qu'ils ne se superposent pas. */
    private static final double MIN_SPACING = 1.7;
    private static final int PLACE_ATTEMPTS = 12;
    /** Portée du son d'éclatement (volume 2 : environ 32 blocs), comme chez Celestia. */
    private static final float POP_VOLUME = 2f;
    /** Le texte « +N » est ancré à 2 blocs devant les yeux du tireur et reste 1 s. */
    private static final double POPUP_DISTANCE = 2.0;
    private static final long POPUP_TICKS = 20;

    /** Un ballon (ou sa silhouette tant qu'il n'est pas apparu). */
    private static final class Balloon {
        final int id;
        final WoolbowColor color;
        final Location center;
        final BoundingBox box;
        ItemDisplay preview;
        ItemDisplay entity;

        Balloon(int id, WoolbowColor color, Location center) {
            this.id = id;
            this.color = color;
            this.center = center;
            this.box = BoundingBox.of(center, HALF_WIDTH, HALF_HEIGHT, HALF_WIDTH);
        }
    }

    /** Une flèche suivie : qui l'a tirée et où elle était au tick précédent. */
    private static final class Tracked {
        final UUID shooter;
        Vector last;
        long age;

        Tracked(UUID shooter, Vector last) {
            this.shooter = shooter;
            this.last = last;
        }
    }

    private final Plugin plugin;
    private final Arenas arenas;
    private final Random random;

    private Events events = (shooter, balloonId) -> {};
    private boolean shooting;
    private int nextId = 1;
    private final Map<Integer, Balloon> balloons = new HashMap<>();
    private final Map<UUID, Tracked> arrows = new HashMap<>();
    private BukkitTask sweeper;
    private final List<BukkitTask> popups = new ArrayList<>();
    private final List<TextDisplay> popupEntities = new ArrayList<>();
    private final Map<UUID, ItemStack[]> saved = new HashMap<>();
    private final Map<UUID, ItemStack> savedOffHand = new HashMap<>();
    private final Set<UUID> protectedPlayers = new HashSet<>();

    public BukkitWoolbowField(Plugin plugin, Arenas arenas, Random random) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.random = random;
    }

    // ------------------------------------------------------------------ zone

    /** Les deux coins de la zone, ou {@code null} si elle n'est pas posée ou si le monde est absent. */
    private Spot[] corners() {
        List<Spot> spots = arenas.spots(ArenaDefinitions.WOOLBOW, ArenaDefinitions.WOOLBOW_COIN);
        if (spots.size() < 2) {
            return null;
        }
        Spot a = spots.get(0);
        Spot b = spots.get(1);
        if (!a.world().equals(b.world()) || Bukkit.getWorld(a.world()) == null) {
            return null;
        }
        return new Spot[] {a, b};
    }

    @Override
    public boolean hasZone() {
        return corners() != null;
    }

    // ---------------------------------------------------------------- joueurs

    @Override
    public void listen(Events events) {
        this.events = events;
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
        }
        if (sweeper == null) {
            sweeper = Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 1, 1);
        }
    }

    private ItemStack bow() {
        ItemStack item = new ItemStack(Material.BOW);
        ItemMeta meta = item.getItemMeta();
        meta.setUnbreakable(true);
        meta.addEnchant(Enchantment.INFINITY, 1, true);
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public void setShooting(boolean on) {
        shooting = on;
        if (!on) {
            return;
        }
        // Une manche commence : l'arc en case 1 (pris en main) et la flèche en main secondaire.
        for (UUID id : protectedPlayers) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                player.getInventory().setItem(0, bow());
                player.getInventory().setItemInOffHand(new ItemStack(Material.ARROW, 64));
                player.getInventory().setHeldItemSlot(0);
            }
        }
    }

    // ---------------------------------------------------------------- ballons

    @Override
    public int plan(WoolbowColor color) {
        Spot[] c = corners();
        if (c == null) {
            return -1;
        }
        World world = Bukkit.getWorld(c[0].world());
        for (int attempt = 0; attempt < PLACE_ATTEMPTS; attempt++) {
            Location at = new Location(world,
                    between(c[0].x(), c[1].x()), between(c[0].y(), c[1].y()), between(c[0].z(), c[1].z()));
            boolean free = true;
            for (Balloon other : balloons.values()) {
                if (other.center.distanceSquared(at) < MIN_SPACING * MIN_SPACING) {
                    free = false;
                    break;
                }
            }
            if (free) {
                int id = nextId++;
                balloons.put(id, new Balloon(id, color, at));
                return id;
            }
        }
        return -1;
    }

    /** Un point au hasard entre les deux coins, à l'écart des bords quand la zone est assez grande. */
    private double between(double a, double b) {
        double min = Math.min(a, b);
        double max = Math.max(a, b);
        double margin = Math.min(HALF_WIDTH, (max - min) / 2);
        return min + margin + random.nextDouble() * (max - min - 2 * margin);
    }

    private ItemDisplay display(Balloon balloon, boolean visibleByDefault) {
        ItemStack stack = new ItemStack(wool(balloon.color));
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(model(balloon.color)));
        stack.setItemMeta(meta);
        return balloon.center.getWorld().spawn(balloon.center, ItemDisplay.class, d -> {
            d.setVisibleByDefault(visibleByDefault);
            d.setPersistent(false);
            d.setItemStack(stack);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(BALLOON_SCALE), new Quaternionf()));
            d.addScoreboardTag("intrus_ballon");
        });
    }

    /** Le modèle 3D du ballon dans le pack (un littéral par couleur : le test du pack vérifie chacun). */
    private static String model(WoolbowColor color) {
        return switch (color) {
            case LIME -> "dulia:woolbow.balloon_lime";
            case YELLOW -> "dulia:woolbow.balloon_yellow";
            case ORANGE -> "dulia:woolbow.balloon_orange";
            case RED -> "dulia:woolbow.balloon_red";
            case PURPLE -> "dulia:woolbow.balloon_purple";
            case LIGHT_GRAY -> "dulia:woolbow.balloon_light_gray";
            case GRAY -> "dulia:woolbow.balloon_gray";
            case BLACK -> "dulia:woolbow.balloon_black";
        };
    }

    /** La laine de la couleur : ce qu'on voit sans le pack de ressources. */
    private static Material wool(WoolbowColor color) {
        return switch (color) {
            case LIME -> Material.LIME_WOOL;
            case YELLOW -> Material.YELLOW_WOOL;
            case ORANGE -> Material.ORANGE_WOOL;
            case RED -> Material.RED_WOOL;
            case PURPLE -> Material.PURPLE_WOOL;
            case LIGHT_GRAY -> Material.LIGHT_GRAY_WOOL;
            case GRAY -> Material.GRAY_WOOL;
            case BLACK -> Material.BLACK_WOOL;
        };
    }

    private static Color glow(WoolbowColor color) {
        return switch (color) {
            case LIME -> Color.LIME;
            case YELLOW -> Color.YELLOW;
            case ORANGE -> Color.ORANGE;
            case RED -> Color.RED;
            case PURPLE -> Color.PURPLE;
            case LIGHT_GRAY -> Color.SILVER;
            case GRAY -> Color.GRAY;
            case BLACK -> Color.BLACK;
        };
    }

    @Override
    public void preview(int id, Collection<UUID> viewers) {
        Balloon balloon = balloons.get(id);
        if (balloon == null) {
            return;
        }
        // Créée cachée : seuls les joueurs désignés la reçoivent (voir l'entité d'affichage privée du Bon bloc).
        ItemDisplay silhouette = display(balloon, false);
        silhouette.setGlowing(true);
        silhouette.setGlowColorOverride(glow(balloon.color));
        balloon.preview = silhouette;
        for (UUID viewer : viewers) {
            Player player = Bukkit.getPlayer(viewer);
            if (player != null) {
                player.showEntity(plugin, silhouette);
            }
        }
    }

    @Override
    public void spawn(int id) {
        Balloon balloon = balloons.get(id);
        if (balloon == null) {
            return;
        }
        if (balloon.preview != null) {
            balloon.preview.remove();
            balloon.preview = null;
        }
        balloon.entity = display(balloon, true);
    }

    @Override
    public void pop(int id) {
        Balloon balloon = balloons.remove(id);
        if (balloon == null) {
            return;
        }
        balloon.center.getWorld().playSound(balloon.center, Sounds.WOOLBOW_POP, SoundCategory.WEATHER, POP_VOLUME, 1f);
        balloon.center.getWorld().spawnParticle(Particle.BLOCK, balloon.center, 30, 0.3, 0.3, 0.3, 0.1,
                wool(balloon.color).createBlockData());
        remove(balloon);
    }

    private static void remove(Balloon balloon) {
        if (balloon.preview != null) {
            balloon.preview.remove();
            balloon.preview = null;
        }
        if (balloon.entity != null) {
            balloon.entity.remove();
            balloon.entity = null;
        }
    }

    @Override
    public void popup(UUID id, String text, boolean malus) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            return;
        }
        Location at = player.getEyeLocation().add(player.getEyeLocation().getDirection().normalize().multiply(POPUP_DISTANCE));
        // Créé caché, montré à ce joueur seul ; figé là où il apparaît, tourné vers le joueur (billboard).
        TextDisplay popup = at.getWorld().spawn(at, TextDisplay.class, t -> {
            t.setVisibleByDefault(false);
            t.setPersistent(false);
            t.text(Component.text(text, malus ? NamedTextColor.BLUE : NamedTextColor.GREEN));
            t.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(2f), new Quaternionf()));
            t.addScoreboardTag("intrus_popup");
        });
        player.showEntity(plugin, popup);
        popups.add(Bukkit.getScheduler().runTaskLater(plugin, popup::remove, POPUP_TICKS));
        popupEntities.add(popup);
    }

    @Override
    public void clearBalloons() {
        balloons.values().forEach(BukkitWoolbowField::remove);
        balloons.clear();
    }

    // ------------------------------------------------------------------- tirs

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
            arrows.put(arrow.getUniqueId(), new Tracked(player.getUniqueId(), arrow.getLocation().toVector()));
        }
        // Une flèche est rendue après chaque tir : la main secondaire redevient pleine.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && protectedPlayers.contains(player.getUniqueId()) && shooting) {
                player.getInventory().setItemInOffHand(new ItemStack(Material.ARROW, 64));
            }
        });
    }

    /** Chaque tick : le trajet de chaque flèche depuis le tick précédent est testé contre la boîte de chaque ballon. */
    private void sweep() {
        for (UUID arrowId : new ArrayList<>(arrows.keySet())) {
            Entity entity = Bukkit.getEntity(arrowId);
            Tracked tracked = arrows.get(arrowId);
            if (tracked == null) {
                continue;
            }
            if (entity == null || entity.isDead() || ++tracked.age > ARROW_LIFETIME_TICKS) {
                arrows.remove(arrowId);
                if (entity != null) {
                    entity.remove();
                }
                continue;
            }
            if (test(entity, tracked)) {
                arrows.remove(arrowId);
                entity.remove();
            }
        }
    }

    /** Vrai si la flèche a touché un ballon (le coup est alors signalé à l'épreuve). */
    private boolean test(Entity arrow, Tracked tracked) {
        Vector now = arrow.getLocation().toVector();
        Vector from = tracked.last;
        tracked.last = now;
        Vector path = now.clone().subtract(from);
        double length = path.length();
        Balloon best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Balloon balloon : balloons.values()) {
            if (balloon.entity == null) {
                continue; // pas encore apparu : seule une silhouette de l'intrus, impossible à toucher
            }
            double distance;
            if (length < 1.0e-6) {
                if (!balloon.box.contains(now)) {
                    continue;
                }
                distance = 0;
            } else {
                RayTraceResult hit = balloon.box.rayTrace(from, path.clone().normalize(), length);
                if (hit == null) {
                    continue;
                }
                distance = hit.getHitPosition().distance(from);
            }
            if (distance < bestDistance) {
                bestDistance = distance;
                best = balloon;
            }
        }
        if (best == null) {
            return false;
        }
        events.hit(tracked.shooter, best.id);
        return true;
    }

    @EventHandler
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) {
            return;
        }
        Tracked tracked = arrows.get(arrow.getUniqueId());
        if (tracked == null) {
            return;
        }
        // La flèche s'arrête sur un bloc : on teste d'abord le trajet jusqu'au point d'impact, puis on la retire.
        test(arrow, tracked);
        arrows.remove(arrow.getUniqueId());
        event.setCancelled(true);
        arrow.remove();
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
        if (sweeper != null) {
            sweeper.cancel();
            sweeper = null;
        }
        clearBalloons();
        popups.forEach(BukkitTask::cancel);
        popups.clear();
        popupEntities.forEach(Entity::remove);
        popupEntities.clear();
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
