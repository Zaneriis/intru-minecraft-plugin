package com.intrus.minigame.chrono;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.minigame.bonbloc.HeldItemHider;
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
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.Display;
import org.bukkit.entity.Mannequin;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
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
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Chrono caché sur Paper. Les joueurs sont invisibles dans une même cage, avec un objet en main : son clic droit arrête
 * leur chrono. Devant le panneau, chaque joueur a un pupitre : un mannequin à sa skin, et un vrai levier devant lui que le
 * mannequin « abaisse » (bras + levier) quand l'appui est pris en compte. Les leviers ne réagissent à aucun joueur.
 */
public final class BukkitChronoField implements ChronoField, Listener {

    private record Pos(int x, int y, int z) {}

    /** Hauteur du centre du texte au-dessus du point posé par l'admin (hauteur d'yeux d'un joueur debout). */
    private static final double PANEL_HEIGHT = 1.62;
    /**
     * Un texte d'échelle 1 fait 0,25 bloc de haut par ligne (10 pixels de police × 0,025) : l'échelle donne la hauteur
     * d'une ligne en blocs × 4. L'objectif est à l'échelle 10, le chrono à 6.
     */
    private static final float GOAL_SCALE = 10f;
    private static final float TIME_SCALE = 6f;
    /** Hauteur du texte de résultat au-dessus des pieds du mannequin. */
    private static final double GAP_HEIGHT = 2.3;

    private final Plugin plugin;
    private final Arenas arenas;

    private final Set<UUID> locked = new HashSet<>();
    /** Joueurs dont l'objet d'arrêt est donné (épreuve lancée) : avant, le « prêt » reste utilisable. */
    private final Set<UUID> armed = new HashSet<>();
    private final Set<UUID> invulnerable = new HashSet<>();
    /** Mannequin et levier de chaque joueur. */
    private final Map<UUID, Mannequin> mannequinOf = new HashMap<>();
    private final Map<UUID, Pos> leverOf = new HashMap<>();
    /** Centre du texte des résultats de chaque joueur (point « score » le plus proche de son pupitre). */
    private final Map<UUID, Spot> scoreOf = new HashMap<>();
    private final NamespacedKey stopKey;
    /** Cache l'objet d'arrêt aux autres joueurs. Nul si ProtocolLib est absent (tests sans serveur). */
    private final HeldItemHider hider;
    /** Inventaire et invisibilité d'avant l'épreuve, rendus à la fin. */
    private final Map<UUID, ItemStack[]> savedInventory = new HashMap<>();
    private final Map<UUID, Boolean> wasInvisible = new HashMap<>();
    /** Vitesse, saut et collision d'avant l'épreuve. */
    private record Motion(float walkSpeed, double jump, boolean collidable) {}

    private final Map<UUID, Motion> motionOf = new HashMap<>();
    /** Écarts affichés : le texte suit son joueur (il se déplace pendant la pause entre deux manches). */
    private final Map<UUID, TextDisplay> gapLabels = new HashMap<>();
    private TextDisplay goalPanel;
    private final Map<String, TextDisplay> timePanels = new HashMap<>();
    private Events events = player -> {};

    public BukkitChronoField(Plugin plugin, Arenas arenas) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.stopKey = new NamespacedKey(plugin, "chrono_stop");
        if (Bukkit.getPluginManager().getPlugin("ProtocolLib") != null) {
            this.hider = new HeldItemHider(plugin);
            hider.register();
        } else {
            this.hider = null;
            plugin.getLogger().warning("ProtocolLib est absent : l'objet d'arrêt du Chrono sera visible dans la main des joueurs.");
        }
    }

    private static Pos blockOf(Spot spot) {
        return new Pos((int) Math.floor(spot.x()), (int) Math.floor(spot.y()) - 1, (int) Math.floor(spot.z()));
    }

    @Override
    public boolean usable() {
        return arenas.count(ArenaDefinitions.CHRONO, ArenaDefinitions.SPAWN) > 0
                && arenas.count(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_PUPITRE) > 0
                && arenas.count(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_LEVIER) > 0
                && arenas.first(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_OBJECTIF).isPresent()
                && arenas.first(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_TEMPS).isPresent();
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
        List<Spot> desks = arenas.spots(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_PUPITRE);
        List<Spot> levers = new ArrayList<>(arenas.spots(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_LEVIER));
        List<Spot> scores = new ArrayList<>(arenas.spots(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_SCORE));
        int i = 0;
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            player.setInvulnerable(true);
            wasInvisible.put(id, player.isInvisible());
            AttributeInstance jump = player.getAttribute(Attribute.JUMP_STRENGTH);
            motionOf.put(id, new Motion(player.getWalkSpeed(), jump == null ? 0 : jump.getBaseValue(), player.isCollidable()));
            player.setWalkSpeed(0f);
            player.setCollidable(false);
            if (jump != null) {
                jump.setBaseValue(0);
            }
            player.setInvisible(true);
            invulnerable.add(id);
            locked.add(id);
            if (i < desks.size()) {
                Spot desk = desks.get(i++);
                World world = Bukkit.getWorld(desk.world());
                if (world != null) {
                    mannequinOf.put(id, spawnMannequin(world, desk, player));
                }
                Spot score = nearest(scores, desk);
                if (score != null) {
                    scores.remove(score);
                    scoreOf.put(id, score);
                }
                Spot best = null;
                double bestDistance = Double.MAX_VALUE;
                for (Spot lever : levers) {
                    double d = Math.pow(lever.x() - desk.x(), 2) + Math.pow(lever.y() - desk.y(), 2) + Math.pow(lever.z() - desk.z(), 2);
                    if (d < bestDistance) {
                        bestDistance = d;
                        best = lever;
                    }
                }
                if (best != null) {
                    levers.remove(best);
                    leverOf.put(id, blockOf(best));
                    setLever(blockOf(best), world, false);
                }
            }
        }
    }

    @Override
    public void arm() {
        for (UUID id : locked) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || savedInventory.containsKey(id)) {
                continue;
            }
            armed.add(id);
            if (hider != null) {
                hider.hide(player.getEntityId());
            }
            savedInventory.put(id, player.getInventory().getContents());
            player.getInventory().clear();
            player.getInventory().setItem(0, stopItem());
            player.getInventory().setHeldItemSlot(0);
        }
    }

    /**
     * Orientation d'un texte fixe : sa face regarde dans le sens du regard de l'admin à la pose du point (l'admin se
     * place à l'emplacement du texte et regarde vers les joueurs qui doivent le lire).
     */
    private static float facing(float adminYaw) {
        return adminYaw;
    }

    private static Spot nearest(List<Spot> spots, Spot from) {
        Spot best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Spot spot : spots) {
            double d = Math.pow(spot.x() - from.x(), 2) + Math.pow(spot.y() - from.y(), 2) + Math.pow(spot.z() - from.z(), 2);
            if (d < bestDistance) {
                bestDistance = d;
                best = spot;
            }
        }
        return best;
    }

    private ItemStack stopItem() {
        ItemStack item = new ItemStack(Material.REDSTONE_BLOCK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Arrêter le chrono", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Clic droit quand tu penses avoir atteint l'objectif", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(stopKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isStopItem(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(stopKey, PersistentDataType.BYTE);
    }

    private Mannequin spawnMannequin(World world, Spot desk, Player player) {
        Location at = new Location(world, desk.x(), desk.y(), desk.z(), desk.yaw(), desk.pitch());
        return world.spawn(at, Mannequin.class, m -> {
            m.setProfile(ResolvableProfile.resolvableProfile(player.getPlayerProfile()));
            m.setDescription(Component.text(player.getName()));
            m.setImmovable(true);
            m.setInvulnerable(true);
            m.setPersistent(false);
        });
    }

    private static void setLever(Pos pos, World world, boolean powered) {
        if (world == null) {
            return;
        }
        Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
        if (block.getBlockData() instanceof Switch lever && lever.isPowered() != powered) {
            lever.setPowered(powered);
            block.setBlockData(lever, true); // avec mise à jour : le levier alimente la redstone autour (lampes, etc.)
            refreshLamps(block, lever);
        }
    }

    /**
     * Le levier alimente surtout le bloc qui le porte, dont les voisins (lampes) ne sont pas prévenus par un simple
     * changement de données : on remet à jour à la main les lampes autour du levier et de son support.
     */
    private static final BlockFace[] SIX_FACES = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    private static void refreshLamps(Block lever, Switch data) {
        Block support = switch (data.getAttachedFace()) {
            case FLOOR -> lever.getRelative(BlockFace.DOWN);
            case CEILING -> lever.getRelative(BlockFace.UP);
            default -> lever.getRelative(data.getFacing().getOppositeFace());
        };
        for (Block center : new Block[] {lever, support}) {
            for (BlockFace face : SIX_FACES) {
                Block near = center.getRelative(face);
                if (near.getType() == Material.REDSTONE_LAMP && near.getBlockData() instanceof Lightable lamp) {
                    boolean lit = near.isBlockIndirectlyPowered();
                    if (lamp.isLit() != lit) {
                        lamp.setLit(lit);
                        near.setBlockData(lamp, false);
                    }
                }
            }
        }
    }

    private World chronoWorld() {
        return arenas.first(ArenaDefinitions.CHRONO, ArenaDefinitions.CHRONO_OBJECTIF).map(sp -> Bukkit.getWorld(sp.world())).orElse(null);
    }

    @Override
    public void showPress(UUID id) {
        Mannequin mannequin = mannequinOf.get(id);
        if (mannequin != null && mannequin.isValid()) {
            mannequin.swingMainHand();
        }
        Pos lever = leverOf.get(id);
        World world = mannequin != null ? mannequin.getWorld() : chronoWorld();
        if (lever != null && world != null) {
            setLever(lever, world, true);
            world.playSound(new Location(world, lever.x() + 0.5, lever.y() + 0.5, lever.z() + 0.5), Sound.BLOCK_LEVER_CLICK, 1f, 0.6f);
        }
    }

    @Override
    public void resetPresses() {
        World world = chronoWorld();
        leverOf.values().forEach(pos -> setLever(pos, world, false));
    }

    // --------------------------------------------------------------- affichage

    /** Affichage de l'objectif (ligne 1) et du chrono en cours (ligne 2, sur un ou deux écrans identiques). */
    @Override
    public void setPanel(String line1, String line2) {
        goalPanel = show(goalPanel, ArenaDefinitions.CHRONO_OBJECTIF, Component.text(line1, NamedTextColor.YELLOW, TextDecoration.BOLD, TextDecoration.UNDERLINED), GOAL_SCALE);
        if (line2 == null || line2.isEmpty()) {
            // pas de chrono à montrer (avant le départ, fin de manche) : les écrans du chrono sont retirés
            timePanels.values().stream().filter(java.util.Objects::nonNull).forEach(Entity::remove);
            timePanels.clear();
            return;
        }
        Component time = Component.text(line2, NamedTextColor.GOLD);
        timePanels.put(ArenaDefinitions.CHRONO_TEMPS, show(timePanels.get(ArenaDefinitions.CHRONO_TEMPS), ArenaDefinitions.CHRONO_TEMPS, time, TIME_SCALE));
        timePanels.put(ArenaDefinitions.CHRONO_TEMPS2, show(timePanels.get(ArenaDefinitions.CHRONO_TEMPS2), ArenaDefinitions.CHRONO_TEMPS2, time, TIME_SCALE));
    }

    /** Pose (ou met à jour) un texte fixe au point d'arène donné ; sans point posé, rien ne s'affiche. */
    private TextDisplay show(TextDisplay current, String type, Component text, float scale) {
        Spot spot = arenas.first(ArenaDefinitions.CHRONO, type).orElse(null);
        World world = spot == null ? null : Bukkit.getWorld(spot.world());
        if (world == null) {
            return null;
        }
        TextDisplay display = current;
        if (display == null || !display.isValid()) {
            display = world.spawn(new Location(world, spot.x(), spot.y() + PANEL_HEIGHT, spot.z(), facing(spot.yaw()), 0f), TextDisplay.class, e -> {
                e.setBillboard(Display.Billboard.FIXED);
                e.setPersistent(false);
                e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
                e.setViewRange(3f);
            });
        }
        display.text(text);
        return display;
    }

    @Override
    public void showGaps(Map<UUID, String> labels) {
        clearGaps();
        labels.forEach((id, label) -> {
            Mannequin mannequin = mannequinOf.get(id);
            if (mannequin == null || !mannequin.isValid()) {
                return;
            }
            // à l'endroit configuré (point « score ») ; à défaut, au-dessus du mannequin
            Spot score = scoreOf.get(id);
            World scoreWorld = score == null ? null : Bukkit.getWorld(score.world());
            Location at = scoreWorld != null ? new Location(scoreWorld, score.x(), score.y(), score.z(), facing(score.yaw()), 0f)
                    : mannequin.getLocation().add(0, GAP_HEIGHT, 0).setRotation(mannequin.getLocation().getYaw(), 0f);
            Component text = Component.empty();
            String[] lines = label.split("\n");
            for (int i = 0; i < lines.length; i++) {
                text = text.append(i == 0 ? Component.text(lines[i], NamedTextColor.WHITE) : Component.newline().append(Component.text(lines[i], NamedTextColor.GOLD)));
            }
            Component shown = text;
            gapLabels.put(id, mannequin.getWorld().spawn(at, TextDisplay.class, e -> {
                e.text(shown);
                e.setBillboard(Display.Billboard.FIXED);
                e.setPersistent(false);
            }));
        });
    }

    @Override
    public void clearGaps() {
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
        Motion motion = motionOf.remove(id);
        if (player != null && motion != null) {
            player.setWalkSpeed(motion.walkSpeed());
            player.setCollidable(motion.collidable());
            AttributeInstance jump = player.getAttribute(Attribute.JUMP_STRENGTH);
            if (jump != null) {
                jump.setBaseValue(motion.jump());
            }
        }
        if (player != null && hider != null) {
            hider.show(player.getEntityId());
        }
        ItemStack[] saved = savedInventory.remove(id);
        Boolean invisible = wasInvisible.remove(id);
        if (player != null && saved != null) {
            player.getInventory().setContents(saved);
        }
        if (player != null && invisible != null) {
            player.setInvisible(invisible);
        }
        invulnerable.remove(id);
        locked.remove(id);
        armed.remove(id);
        Mannequin mannequin = mannequinOf.remove(id);
        if (mannequin != null) {
            mannequin.remove();
        }
        scoreOf.remove(id);
        Pos lever = leverOf.remove(id);
        if (lever != null) {
            setLever(lever, chronoWorld(), false);
        }
    }

    @Override
    public void cleanup() {
        for (UUID id : new ArrayList<>(invulnerable)) {
            release(id);
        }
        locked.clear();
        armed.clear();
        if (hider != null) {
            hider.clear();
        }
        motionOf.clear();
        savedInventory.clear();
        wasInvisible.clear();
        mannequinOf.clear();
        leverOf.clear();
        scoreOf.clear();
        clearGaps();
        if (goalPanel != null) {
            goalPanel.remove();
            goalPanel = null;
        }
        timePanels.values().stream().filter(java.util.Objects::nonNull).forEach(Entity::remove);
        timePanels.clear();
        events = player -> {};
    }

    // --------------------------------------------------------------- écouteurs

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (!armed.contains(id)) {
            return;
        }
        event.setCancelled(true); // aucun bouton, porte ou levier ne fonctionne pendant l'épreuve
        if ((event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)
                && event.getHand() == EquipmentSlot.HAND && isStopItem(event.getItem())) {
            events.press(id);
        }
    }

    /** Les leviers sont de vrais blocs : personne (spectateur compris) ne les bascule pendant l'épreuve. */
    @EventHandler
    public void onLeverTouch(PlayerInteractEvent event) {
        var b = event.getClickedBlock();
        if (b != null && !leverOf.isEmpty() && leverOf.containsValue(new Pos(b.getX(), b.getY(), b.getZ()))) {
            event.setCancelled(true);
        }
    }

    /** Personne ne bouge pendant l'épreuve (la tête peut tourner). */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (locked.contains(event.getPlayer().getUniqueId()) && event.hasChangedPosition()) {
            event.setTo(event.getFrom().clone().setDirection(event.getTo().getDirection()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventory(InventoryClickEvent event) {
        if (armed.contains(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (armed.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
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
