package com.intrus.minigame.escalier;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.display.Sounds;
import com.intrus.minigame.bonbloc.Region;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Firework;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * L'escalier de la minorité sur Paper. Le panneau est un pavé plat posé par l'admin (deux coins) : la rangée du bas
 * porte les têtes (entités d'affichage), les 20 rangées au-dessus sont les marches. Les blocs touchés sont
 * sauvegardés au montage et remis à la fin. Chaque joueur a une équipe de scoreboard à sa couleur, dont le préfixe
 * porte la croix, le check ou le nombre choisi au-dessus de sa tête.
 */
public final class BukkitEscalierField implements EscalierField, Listener {

    private record Pos(int x, int y, int z) {}

    /** La colonne d'un joueur : sa position le long du mur et sa couleur. */
    private record Column(int index, int along, EscalierRules.Hue hue) {}

    private static final int[] CHOICE_SLOTS = {3, 4, 5};
    /** Modèles d'objet du pack pour 1, 3 et 5 (écrits en entier : le test du pack les cherche). */
    private static final Map<Integer, String> CHOICE_MODELS =
            Map.of(1, "dulia:escalier.choice_1", 3, "dulia:escalier.choice_3", 5, "dulia:escalier.choice_5");
    private static final float HEAD_SCALE = 1.5f;
    private static final float HEAD_BIG = 2.2f;

    private final Plugin plugin;
    private final Arenas arenas;
    private final NamespacedKey choiceKey;

    private World world;
    private Region wall;
    private boolean alongX;
    private final Map<UUID, Column> columns = new LinkedHashMap<>();
    private final Map<Pos, BlockData> saved = new HashMap<>();
    private final Map<UUID, ItemDisplay> heads = new HashMap<>();
    private final Map<UUID, Team> teams = new HashMap<>();
    private final Map<String, String> originalTeams = new HashMap<>();
    private final Map<UUID, ItemStack[]> savedItems = new HashMap<>();
    private final Set<UUID> locked = new HashSet<>();
    /** Les mondes passés à minuit : remis à midi à la fin. */
    private final Map<UUID, World> nightWorlds = new HashMap<>();
    private final Set<UUID> invulnerable = new HashSet<>();
    private BiConsumer<UUID, Integer> handler = (id, value) -> {};

    public BukkitEscalierField(Plugin plugin, Arenas arenas) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.choiceKey = new NamespacedKey(plugin, "escalier_choice");
    }

    // ------------------------------------------------------------------ mur

    private Region region() {
        List<Spot> corners = arenas.spots(ArenaDefinitions.ESCALIER, ArenaDefinitions.MUR_COIN);
        if (corners.size() < 2) {
            return null;
        }
        return Region.of(corners.get(0), corners.get(1));
    }

    @Override
    public String problem() {
        Region r = region();
        if (r == null) {
            return "le panneau n'est pas posé (deux coins « mur_coin »)";
        }
        return EscalierLayout.problem(r.sizeX(), r.sizeY(), r.sizeZ());
    }

    @Override
    public int capacity() {
        Region r = region();
        if (r == null || EscalierLayout.problem(r.sizeX(), r.sizeY(), r.sizeZ()) != null) {
            return 0;
        }
        return EscalierLayout.capacity(Math.max(r.sizeX(), r.sizeZ()));
    }

    private Block cell(Column column, int row) {
        int x = alongX ? wall.minX() + column.along() : wall.minX();
        int z = alongX ? wall.minZ() : wall.minZ() + column.along();
        return world.getBlockAt(x, wall.minY() + row, z);
    }

    private Location center(Column column, int row) {
        Block b = cell(column, row);
        return new Location(world, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5);
    }

    private void set(Block block, Material material) {
        Pos pos = new Pos(block.getX(), block.getY(), block.getZ());
        saved.putIfAbsent(pos, block.getBlockData());
        block.setType(material, false);
    }

    // ----------------------------------------------------------- montage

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
            nightWorlds.putIfAbsent(player.getWorld().getUID(), player.getWorld());
        }
    }

    @Override
    public void night() {
        nightWorlds.values().forEach(w -> w.setTime(EscalierRules.NIGHT_TIME));
    }

    @Override
    public void build(List<UUID> players) {
        wall = region();
        if (wall == null || players.isEmpty()) {
            return;
        }
        world = Bukkit.getWorld(wall.world());
        if (world == null) {
            return;
        }
        alongX = wall.sizeX() >= wall.sizeZ();
        int length = alongX ? wall.sizeX() : wall.sizeZ();
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        for (int i = 0; i < players.size(); i++) {
            UUID id = players.get(i);
            Column column = new Column(i, EscalierLayout.offset(i, players.size(), length), EscalierRules.hue(i));
            columns.put(id, column);
            // Rangée des têtes : de l'air ; au-dessus, du verre teinté, la dernière case (l'arrivée) en verre jaune.
            set(cell(column, 0), Material.AIR);
            for (int row = 1; row <= EscalierRules.STEPS_TO_WIN; row++) {
                set(cell(column, row), row == EscalierRules.STEPS_TO_WIN ? Material.YELLOW_STAINED_GLASS : Material.TINTED_GLASS);
            }
            spawnHead(id, column);
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                Team team = board.getTeam("esc_" + i);
                if (team == null) {
                    team = board.registerNewTeam("esc_" + i);
                }
                team.color(NamedTextColor.NAMES.value(column.hue().teamColor()));
                team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
                team.prefix(Component.empty());
                Team previous = board.getEntryTeam(player.getName());
                if (previous != null && !previous.getName().startsWith("esc_")) {
                    originalTeams.put(player.getName(), previous.getName());
                }
                team.addEntry(player.getName());
                teams.put(id, team);
            }
        }
    }

    private void spawnHead(UUID id, Column column) {
        Location where = center(column, 0);
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        if (skull.getItemMeta() instanceof SkullMeta meta) {
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
            skull.setItemMeta(meta);
        }
        ItemDisplay display = world.spawn(where, ItemDisplay.class, e -> {
            e.setItemStack(skull);
            e.setBillboard(Display.Billboard.VERTICAL);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            e.setTransformation(scale(HEAD_SCALE));
            e.setPersistent(false);
        });
        heads.put(id, display);
    }

    private static Transformation scale(float s) {
        return new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(s, s, s), new AxisAngle4f());
    }

    // ------------------------------------------------------------- choix

    private ItemStack choiceItem(int value) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(EscalierRules.stepsLabel(value), NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Clic droit pour choisir", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        meta.setItemModel(NamespacedKey.fromString(CHOICE_MODELS.get(value)));
        meta.getPersistentDataContainer().set(choiceKey, PersistentDataType.INTEGER, value);
        item.setItemMeta(meta);
        return item;
    }

    private int choiceOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return 0;
        }
        Integer value = item.getItemMeta().getPersistentDataContainer().get(choiceKey, PersistentDataType.INTEGER);
        return value == null ? 0 : value;
    }

    @Override
    public void giveChoices(List<UUID> players) {
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            savedItems.computeIfAbsent(id, k -> {
                ItemStack[] copy = new ItemStack[CHOICE_SLOTS.length];
                for (int i = 0; i < CHOICE_SLOTS.length; i++) {
                    copy[i] = player.getInventory().getItem(CHOICE_SLOTS[i]);
                }
                return copy;
            });
            for (int i = 0; i < CHOICE_SLOTS.length; i++) {
                player.getInventory().setItem(CHOICE_SLOTS[i], choiceItem(EscalierRules.CHOICES.get(i)));
            }
            player.getInventory().setHeldItemSlot(CHOICE_SLOTS[1]);
        }
    }

    @Override
    public void clearChoices(List<UUID> players) {
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            for (int slot : CHOICE_SLOTS) {
                if (choiceOf(player.getInventory().getItem(slot)) != 0) {
                    player.getInventory().setItem(slot, null);
                }
            }
        }
    }

    private void restoreItems(UUID id) {
        ItemStack[] items = savedItems.remove(id);
        Player player = Bukkit.getPlayer(id);
        if (items == null || player == null) {
            return;
        }
        for (int i = 0; i < CHOICE_SLOTS.length; i++) {
            player.getInventory().setItem(CHOICE_SLOTS[i], items[i]);
        }
    }

    @Override
    public void onChoice(BiConsumer<UUID, Integer> handler) {
        this.handler = handler;
    }

    // --------------------------------------------------------- affichage

    @Override
    public void tag(UUID id, Tag tag) {
        Team team = teams.get(id);
        if (team == null) {
            return;
        }
        team.prefix(switch (tag) {
            case WAITING -> Component.text("✘ ", NamedTextColor.RED);
            case CHOSEN -> Component.text("✔ ", NamedTextColor.GREEN);
            case MISSED -> Component.text("– ", NamedTextColor.GRAY);
        });
    }

    @Override
    public void showValue(UUID id, int value) {
        Team team = teams.get(id);
        if (team != null) {
            team.prefix(Component.text(value + " ", NamedTextColor.WHITE, TextDecoration.BOLD));
        }
    }

    @Override
    public void paint(UUID id, int fromRow, int toRow, boolean white) {
        Column column = columns.get(id);
        if (column == null || world == null) {
            return;
        }
        Material material = white ? Material.WHITE_CONCRETE : Material.valueOf(column.hue().concrete());
        for (int row = Math.max(1, fromRow); row <= Math.min(EscalierRules.STEPS_TO_WIN, toRow); row++) {
            set(cell(column, row), material);
        }
    }

    @Override
    public void note(int row) {
        if (world == null) {
            return;
        }
        float pitch = EscalierRules.notePitch(row);
        for (Player player : world.getPlayers()) {
            player.playSound(player.getLocation(), Sounds.ESCALIER_NOTE, SoundCategory.WEATHER, 1f, pitch);
        }
    }

    @Override
    public void headPop(UUID id, boolean big) {
        ItemDisplay head = heads.get(id);
        if (head == null || !head.isValid()) {
            return;
        }
        head.setInterpolationDelay(0);
        head.setInterpolationDuration(big ? 4 : 8);
        head.setTransformation(scale(big ? HEAD_BIG : HEAD_SCALE));
    }

    @Override
    public void fireworks(UUID id) {
        Column column = columns.get(id);
        if (column == null || world == null) {
            return;
        }
        Location top = center(column, EscalierRules.STEPS_TO_WIN).add(0, 2, 0);
        Firework firework = world.spawn(top, Firework.class, f -> {
            org.bukkit.inventory.meta.FireworkMeta meta = f.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder()
                    .with(FireworkEffect.Type.BALL_LARGE)
                    .withColor(Color.YELLOW, Color.ORANGE, Color.WHITE)
                    .flicker(true)
                    .build());
            f.setFireworkMeta(meta);
            f.setPersistent(false);
        });
        firework.detonate();
    }

    // ------------------------------------------------------------------- fin

    @Override
    public void release(UUID id) {
        restoreItems(id);
        Player player = Bukkit.getPlayer(id);
        if (player != null && invulnerable.contains(id)) {
            player.setInvulnerable(false);
        }
        invulnerable.remove(id);
        locked.remove(id);
        Team team = teams.remove(id);
        if (team != null && player != null) {
            team.removeEntry(player.getName());
            restoreTeam(player.getName());
        }
    }

    private void restoreTeam(String name) {
        String original = originalTeams.remove(name);
        Team team = original == null ? null : Bukkit.getScoreboardManager().getMainScoreboard().getTeam(original);
        if (team != null) {
            team.addEntry(name);
        }
    }

    @Override
    public void cleanup() {
        for (UUID id : new ArrayList<>(locked)) {
            release(id);
        }
        for (UUID id : new ArrayList<>(savedItems.keySet())) {
            restoreItems(id);
        }
        for (Map.Entry<UUID, Team> e : new ArrayList<>(teams.entrySet())) {
            String name = Bukkit.getOfflinePlayer(e.getKey()).getName();
            if (name != null) {
                e.getValue().removeEntry(name);
                restoreTeam(name);
            }
        }
        teams.clear();
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        for (int i = 0; i < EscalierRules.PALETTE.size(); i++) {
            Team team = board.getTeam("esc_" + i);
            if (team != null) {
                team.unregister();
            }
        }
        originalTeams.clear();
        heads.values().forEach(head -> head.remove());
        heads.clear();
        if (world != null) {
            saved.forEach((pos, data) -> world.getBlockAt(pos.x(), pos.y(), pos.z()).setBlockData(data, false));
        }
        saved.clear();
        nightWorlds.values().forEach(w -> w.setTime(EscalierRules.NOON_TIME));
        nightWorlds.clear();
        columns.clear();
        invulnerable.clear();
        locked.clear();
        world = null;
        wall = null;
        handler = (id, value) -> {};
    }

    // --------------------------------------------------------------- écouteurs

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (!locked.contains(id)) {
            return;
        }
        Action action = event.getAction();
        if (action == Action.PHYSICAL) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND || (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK)) {
            return;
        }
        int value = choiceOf(event.getItem());
        if (value != 0) {
            handler.accept(id, value);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (locked.contains(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (locked.contains(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (locked.contains(event.getPlayer().getUniqueId())) {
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

    /** Un joueur qui part rend sa barre et son équipe avant de quitter ; s'il revient en cours d'épreuve il est spectateur. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (locked.contains(id) || savedItems.containsKey(id)) {
            release(id);
        }
    }
}
