package com.intrus.minigame.trouvebloc;

import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.display.Style;
import com.intrus.minigame.trouvebloc.TrouveBlocLayout.Pos;
import com.intrus.minigame.trouvebloc.TrouveBlocLayout.Row;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Trouve ton bloc sur Paper. Les rangées sont de vrais blocs posés par l'admin (terracotta jaune vernissée pendant l'épreuve). Le clic
 * gauche sur un bloc est intercepté (jamais de vrai cassage) : la tête du propriétaire apparaît alors sur du béton à sa
 * couleur. Le plateau est remis à neuf à la fin (l'état d'origine des blocs est gardé en mémoire). Le joueur actif
 * reçoit la pioche dans la case 1 de sa barre (l'objet qui s'y trouvait est rendu à la fin de son tour).
 */
public final class BukkitTrouveBlocField implements TrouveBlocField, Listener {

    private static final String TEAM_PREFIX = "itb_";

    /** Le bloc caché : de la terracotta jaune vernissée. */
    private static final Material HIDDEN = Material.YELLOW_GLAZED_TERRACOTTA;

    private final Arenas arenas;

    private World world;
    private List<Row> loaded = List.of();
    private int used;
    private int perRow;
    /** Pour chaque rangée en jeu, position (dans la rangée posée) du premier bloc utilisé : les blocs en jeu sont ceux du centre. */
    private int[] offsets = new int[0];
    private final Map<Pos, int[]> index = new HashMap<>();
    private final Map<Pos, BlockData> original = new HashMap<>();
    private final Map<Integer, List<Entity>> heads = new HashMap<>();
    private final Set<UUID> locked = new HashSet<>();
    private final Set<UUID> invulnerable = new HashSet<>();
    private final Map<UUID, Location> origins = new HashMap<>();
    /** La case 1 d'origine de ceux qui tiennent la pioche (le tableau a un seul élément, éventuellement nul). */
    private final Map<UUID, ItemStack[]> savedSlot = new HashMap<>();
    private final Set<UUID> glowing = new HashSet<>();
    private final Map<String, String> previousTeams = new HashMap<>();
    private final Set<String> madeTeams = new HashSet<>();
    private BreakHandler handler = (id, row, idx) -> {};

    public BukkitTrouveBlocField(Arenas arenas) {
        this.arenas = arenas;
    }

    @Override
    public int usableRows(int players) {
        int count = 0;
        for (Row row : TrouveBlocLayout.rows(arenas)) {
            if (row.blocks().size() < players) {
                break;
            }
            count++;
        }
        return count;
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

    // ----------------------------------------------------------- couleurs

    @Override
    public void assignColors(Map<UUID, PlayerColor> colors) {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        colors.forEach((id, color) -> {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                return;
            }
            String name = player.getName();
            Team previous = board.getEntryTeam(name);
            if (previous != null && !previous.getName().startsWith(TEAM_PREFIX)) {
                previousTeams.put(name, previous.getName());
            }
            String teamName = TEAM_PREFIX + color.name();
            Team team = board.getTeam(teamName);
            if (team == null) {
                team = board.registerNewTeam(teamName);
            }
            madeTeams.add(teamName);
            team.color(NamedTextColor.NAMES.valueOr(color.teamColor().toLowerCase(), NamedTextColor.WHITE));
            team.addEntry(name);
        });
    }

    private void releaseTeams() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        for (String teamName : madeTeams) {
            Team team = board.getTeam(teamName);
            if (team != null) {
                team.unregister();
            }
        }
        madeTeams.clear();
        previousTeams.forEach((entry, teamName) -> {
            Team team = board.getTeam(teamName);
            if (team != null && board.getEntryTeam(entry) == null) {
                team.addEntry(entry);
            }
        });
        previousTeams.clear();
    }

    @Override
    public void colorTitle(UUID id, String title, String subtitle, PlayerColor color) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            return;
        }
        player.showTitle(Title.title(
                Style.title(MessageKind.RULES, title),
                Component.text(subtitle, TextColor.color(color.rgb())),
                Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(2500), Duration.ofMillis(500))));
    }

    // ---------------------------------------------------------------- plateau

    @Override
    public void load(int rows, int blocksPerRow) {
        restoreBoard();
        List<Row> all = TrouveBlocLayout.rows(arenas);
        this.loaded = all;
        this.used = Math.min(rows, all.size());
        this.perRow = blocksPerRow;
        this.world = all.isEmpty() ? null : Bukkit.getWorld(all.get(0).world());
        index.clear();
        offsets = new int[all.size()];
        if (world == null) {
            return;
        }
        for (int r = 0; r < all.size(); r++) {
            List<Pos> blocks = all.get(r).blocks();
            offsets[r] = TrouveBlocLayout.centerOffset(blocks.size(), blocksPerRow);
            for (int i = 0; i < blocks.size(); i++) {
                Pos p = blocks.get(i);
                Block block = world.getBlockAt(p.x(), p.y(), p.z());
                original.putIfAbsent(p, block.getBlockData());
                // Seuls les blocs du centre, autant que de joueurs, restent : les autres sont retirés jusqu'à la fin.
                int rel = i - offsets[r];
                int step = TrouveBlocLayout.stride(blocks.size(), blocksPerRow);
                boolean inPlay = r < used && rel >= 0 && rel % step == 0 && rel / step < blocksPerRow;
                block.setType(inPlay ? HIDDEN : Material.AIR, false);
                if (inPlay) {
                    index.put(p, new int[] {r, rel / step});
                }
            }
        }
    }

    private void restoreBoard() {
        removeHeads();
        if (world != null) {
            original.forEach((p, data) -> world.getBlockAt(p.x(), p.y(), p.z()).setBlockData(data, false));
        }
        original.clear();
    }

    private void removeHeads() {
        heads.values().forEach(list -> list.forEach(Entity::remove));
        heads.clear();
    }

    private Block blockAt(int row, int idx) {
        List<Pos> line = loaded.get(row).blocks();
        Pos p = line.get(offsets[row] + idx * TrouveBlocLayout.stride(line.size(), perRow));
        return world.getBlockAt(p.x(), p.y(), p.z());
    }

    @Override
    public void reveal(int row, int idx, UUID owner, PlayerColor color) {
        if (world == null || row < 0 || row >= used || idx < 0 || idx >= perRow) {
            return;
        }
        Block block = blockAt(row, idx);
        Material concrete = Material.matchMaterial(color.concreteMaterial());
        block.setType(concrete == null ? Material.WHITE_CONCRETE : concrete, false);
        Location top = block.getLocation().add(0.5, 1.5, 0.5);
        List<Entity> made = new ArrayList<>();
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof SkullMeta meta) {
            Player online = Bukkit.getPlayer(owner);
            try {
                if (online != null) {
                    meta.setPlayerProfile(online.getPlayerProfile());
                } else {
                    meta.setOwningPlayer(Bukkit.getOfflinePlayer(owner));
                }
            } catch (RuntimeException ignored) {
                // sans profil la tête reste une tête par défaut : l'épreuve se joue quand même
            }
            head.setItemMeta(meta);
        }
        made.add(world.spawn(top, ItemDisplay.class, e -> {
            e.setItemStack(head);
            e.setBillboard(Display.Billboard.CENTER);
            // Tourné d'un demi-tour sur lui-même : l'objet d'affichage fait face au joueur avec le dos de la tête, il faut donc
            // la retourner pour que la tête regarde celui qui la regarde.
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f((float) Math.PI, 0f, 1f, 0f), new Vector3f(1f, 1f, 1f), new AxisAngle4f()));
            e.setPersistent(false);
        }));
        heads.computeIfAbsent(row * 100 + idx, k -> new ArrayList<>()).addAll(made);
        world.spawnParticle(Particle.CLOUD, top, 10, 0.25, 0.25, 0.25, 0.02);
        world.playSound(top, Sounds.TROUVEBLOC_REVEAL, SoundCategory.WEATHER, 1f, 1f);
    }

    @Override
    public void conceal(int row, int idx) {
        if (world == null || row < 0 || row >= used || idx < 0 || idx >= perRow) {
            return;
        }
        List<Entity> made = heads.remove(row * 100 + idx);
        if (made != null) {
            made.forEach(Entity::remove);
        }
        Block block = blockAt(row, idx);
        block.setType(HIDDEN, false);
        world.spawnParticle(Particle.LARGE_SMOKE, block.getLocation().add(0.5, 1.1, 0.5), 8, 0.25, 0.2, 0.25, 0.01);
    }

    @Override
    public void celebrate(int row, PlayerColor color) {
        if (world == null || row < 0 || row >= used) {
            return;
        }
        List<Pos> blocks = loaded.get(row).blocks();
        Pos mid = blocks.get(Math.min(blocks.size() - 1,
                offsets[row] + (perRow / 2) * TrouveBlocLayout.stride(blocks.size(), perRow)));
        Location at = new Location(world, mid.x() + 0.5, mid.y() + 3, mid.z() + 0.5);
        Firework firework = world.spawn(at, Firework.class, fw -> {
            var meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().withColor(Color.fromRGB(color.rgb())).with(FireworkEffect.Type.BALL).build());
            fw.setFireworkMeta(meta);
            fw.setPersistent(false);
        });
        firework.detonate();
    }

    // ------------------------------------------------------------ joueur actif

    private static ItemStack pickaxe() {
        ItemStack item = new ItemStack(Material.IRON_PICKAXE);
        var meta = item.getItemMeta();
        meta.displayName(Component.text("Pioche", NamedTextColor.WHITE));
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public void beginAttempt(UUID id, int row, PlayerColor color) {
        Player player = Bukkit.getPlayer(id);
        if (player == null || row < 0 || row >= used) {
            return;
        }
        origins.putIfAbsent(id, player.getLocation().clone());
        if (!savedSlot.containsKey(id)) {
            savedSlot.put(id, new ItemStack[] {player.getInventory().getItem(0)});
            player.getInventory().setItem(0, pickaxe());
        }
        player.getInventory().setHeldItemSlot(0);
        player.setGlowing(true);
        glowing.add(id);
        Spot place = loaded.get(row).place();
        World target = Bukkit.getWorld(place.world());
        if (target != null) {
            player.teleport(new Location(target, place.x(), place.y(), place.z(), place.yaw(), place.pitch()));
        }
    }

    @Override
    public void endTurn(UUID id) {
        Player player = Bukkit.getPlayer(id);
        giveBack(player, id);
        Location origin = origins.remove(id);
        if (player != null && origin != null) {
            player.teleport(origin);
        }
    }

    private void giveBack(Player player, UUID id) {
        ItemStack[] saved = savedSlot.remove(id);
        if (player != null && saved != null) {
            player.getInventory().setItem(0, saved[0]);
        }
        if (glowing.remove(id) && player != null) {
            player.setGlowing(false);
        }
    }

    // ---------------------------------------------------------------- intrus

    @Override
    public void onBreak(BreakHandler handler) {
        this.handler = handler;
    }

    @Override
    public int aimedIndex(UUID id, int row) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            return -1;
        }
        Block target = player.getTargetBlockExact(8);
        if (target == null) {
            return -1;
        }
        int[] at = index.get(new Pos(target.getX(), target.getY(), target.getZ()));
        return at != null && at[0] == row ? at[1] : -1;
    }

    @Override
    public void playHint(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            player.playSound(Sound.sound(Key.key(Sounds.TROUVEBLOC_HINT), Sound.Source.WEATHER, 1f, 1f));
        }
    }

    // ------------------------------------------------------------------- fin

    @Override
    public void release(UUID id) {
        Player player = Bukkit.getPlayer(id);
        giveBack(player, id);
        origins.remove(id);
        if (player != null && invulnerable.contains(id)) {
            player.setInvulnerable(false);
        }
        invulnerable.remove(id);
        locked.remove(id);
    }

    @Override
    public void cleanup() {
        for (UUID id : new ArrayList<>(locked)) {
            Player player = Bukkit.getPlayer(id);
            giveBack(player, id);
        }
        for (UUID id : new ArrayList<>(invulnerable)) {
            release(id);
        }
        for (UUID id : new ArrayList<>(savedSlot.keySet())) {
            giveBack(Bukkit.getPlayer(id), id);
        }
        origins.clear();
        locked.clear();
        restoreBoard();
        releaseTeams();
        index.clear();
        loaded = List.of();
        used = 0;
        perRow = 0;
        offsets = new int[0];
        world = null;
        handler = (id, row, idx) -> {};
    }

    // --------------------------------------------------------------- écouteurs

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (!locked.contains(id) || event.getClickedBlock() == null) {
            return;
        }
        event.setCancelled(true); // ni bouton, ni porte, ni vrai cassage pendant l'épreuve
        if (event.getAction() != Action.LEFT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block b = event.getClickedBlock();
        int[] at = index.get(new Pos(b.getX(), b.getY(), b.getZ()));
        if (at != null) {
            handler.broke(id, at[0], at[1]);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(BlockDamageEvent event) {
        if (locked.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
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

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (locked.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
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

    /** Un joueur qui part rend la case qu'il avait prêtée, sa lueur et sa vulnérabilité (sinon elles seraient sauvegardées). */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (locked.contains(id) || savedSlot.containsKey(id)) {
            release(id);
        }
    }
}
