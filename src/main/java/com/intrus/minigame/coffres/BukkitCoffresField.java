package com.intrus.minigame.coffres;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.display.Sounds;
import com.intrus.minigame.coffres.CoffresRules.Content;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.Lidded;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Les coffres de mémoire sur Paper. Les coffres sont de vrais blocs posés par l'admin (un point « coffre » debout sur
 * chacun) ; leur inventaire n'est jamais ouvert : le clic droit est intercepté. Le contenu est montré par des entités
 * d'affichage (objet + nombre), les couvercles s'ouvrent par l'API {@link Lidded}.
 */
public final class BukkitCoffresField implements CoffresField, Listener {

    private record Pos(int x, int y, int z) {}

    /** Les vitesses d'origine d'un joueur immobilisé, et l'endroit où il doit rester. */
    private record Frozen(float walkSpeed, double jump, Location where) {}

    private final Arenas arenas;
    private final Random random;

    private World world;
    private List<Spot> chosen = List.of();
    private final Map<Pos, Integer> indexByBlock = new HashMap<>();
    private final Map<Integer, List<Entity>> shown = new HashMap<>();
    private final Set<UUID> locked = new HashSet<>();
    private final Set<UUID> invulnerable = new HashSet<>();
    private final Map<UUID, Frozen> frozen = new HashMap<>();
    private List<Content> contents = List.of();
    private BiConsumer<UUID, Integer> handler = (id, chest) -> {};

    public BukkitCoffresField(Arenas arenas, Random random) {
        this.arenas = arenas;
        this.random = random;
    }

    @Override
    public int available() {
        return arenas.count(ArenaDefinitions.COFFRES, ArenaDefinitions.COFFRE);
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

    // ---------------------------------------------------------------- coffres

    private static Pos blockOf(Spot spot) {
        return new Pos((int) Math.floor(spot.x()), (int) Math.floor(spot.y()) - 1, (int) Math.floor(spot.z()));
    }

    @Override
    public int load(List<Content> contents) {
        closeAll();
        List<Spot> all = new ArrayList<>(arenas.spots(ArenaDefinitions.COFFRES, ArenaDefinitions.COFFRE));
        Collections.shuffle(all, random);
        // Un point dont le bloc n'est plus un coffre (retiré ou cassé sans retirer le point) n'est jamais tiré.
        all.removeIf(spot -> !isChest(spot));
        int count = Math.min(all.size(), contents.size());
        this.contents = List.copyOf(contents.subList(0, count));
        this.chosen = new ArrayList<>(all.subList(0, count));
        this.world = chosen.isEmpty() ? null : Bukkit.getWorld(chosen.get(0).world());
        indexByBlock.clear();
        for (int i = 0; i < chosen.size(); i++) {
            indexByBlock.put(blockOf(chosen.get(i)), i);
            setLid(i, false);
        }
        return count;
    }

    private static boolean isChest(Spot spot) {
        World w = Bukkit.getWorld(spot.world());
        if (w == null) {
            return false;
        }
        Pos p = blockOf(spot);
        return w.getBlockAt(p.x(), p.y(), p.z()).getState(false) instanceof Lidded;
    }

    private void setLid(int chest, boolean open) {
        if (world == null) {
            return;
        }
        Pos p = blockOf(chosen.get(chest));
        Block block = world.getBlockAt(p.x(), p.y(), p.z());
        try {
            if (block.getState(false) instanceof Lidded lidded) {
                if (open) {
                    lidded.open();
                } else {
                    lidded.close();
                }
            }
        } catch (RuntimeException ignored) {
            // un bloc qui n'est pas un coffre : pas de couvercle à animer
        }
    }

    private void closeAll() {
        removeDisplays();
        for (int i = 0; i < chosen.size(); i++) {
            setLid(i, false);
        }
    }

    private void spawnContent(int chest) {
        if (world == null || shown.containsKey(chest)) {
            return;
        }
        Content content = contents.get(chest);
        Spot spot = chosen.get(chest);
        Location base = new Location(world, spot.x(), spot.y() + 0.9, spot.z());
        List<Entity> made = new ArrayList<>();
        ItemStack stack = new ItemStack(content.rotten() ? Material.ROTTEN_FLESH : Material.APPLE);
        made.add(world.spawn(base, ItemDisplay.class, e -> {
            e.setItemStack(stack);
            e.setBillboard(Display.Billboard.CENTER);
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.7f, 0.7f, 0.7f), new AxisAngle4f()));
            e.setPersistent(false);
        }));
        Component label = content.rotten()
                ? Component.text(CoffresRules.ROTTEN_POINTS + "", NamedTextColor.RED)
                : Component.text("×" + content.apples(), NamedTextColor.GOLD);
        made.add(world.spawn(base.clone().add(0, 0.5, 0), TextDisplay.class, e -> {
            e.text(label);
            e.setBillboard(Display.Billboard.CENTER);
            e.setPersistent(false);
        }));
        shown.put(chest, made);
    }

    private void removeDisplays() {
        shown.values().forEach(list -> list.forEach(Entity::remove));
        shown.clear();
    }

    @Override
    public void showAll() {
        for (int i = 0; i < chosen.size(); i++) {
            spawnContent(i);
            setLid(i, true);
        }
    }

    @Override
    public void hideAll() {
        closeAll();
    }

    @Override
    public void reveal(int chest) {
        if (chest < 0 || chest >= chosen.size()) {
            return;
        }
        spawnContent(chest);
        setLid(chest, true);
        // Le son d'ouverture vient du coffre : il s'atténue avec la distance.
        Spot spot = chosen.get(chest);
        world.playSound(new Location(world, spot.x(), spot.y(), spot.z()), Sounds.COFFRES_OPEN, org.bukkit.SoundCategory.WEATHER, 1f, 1f);
    }

    @Override
    public void onChestClick(BiConsumer<UUID, Integer> handler) {
        this.handler = handler;
    }

    // ------------------------------------------------------------ immobilisation

    @Override
    public void freeze(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null || frozen.containsKey(id)) {
            return;
        }
        AttributeInstance jump = player.getAttribute(Attribute.JUMP_STRENGTH);
        frozen.put(id, new Frozen(player.getWalkSpeed(), jump == null ? 0 : jump.getBaseValue(), player.getLocation()));
        player.setWalkSpeed(0f);
        if (jump != null) {
            jump.setBaseValue(0);
        }
    }

    @Override
    public void unfreeze(UUID id) {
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

    @Override
    public void hold() {
        frozen.forEach((id, saved) -> {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                return;
            }
            Location now = player.getLocation();
            double dx = now.getX() - saved.where().getX();
            double dz = now.getZ() - saved.where().getZ();
            if (dx * dx + dz * dz > 0.04) {
                Location back = saved.where().clone();
                back.setYaw(now.getYaw());
                back.setPitch(now.getPitch());
                player.teleport(back);
            }
        });
    }

    // ----------------------------------------------------------------- intrus

    @Override
    public int aimedChest(UUID id, double range) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            return -1;
        }
        Block target = player.getTargetBlockExact((int) Math.ceil(range));
        if (target == null) {
            return -1;
        }
        return indexByBlock.getOrDefault(new Pos(target.getX(), target.getY(), target.getZ()), -1);
    }

    @Override
    public void playHint(UUID id, int apples) {
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            player.playSound(Sound.sound(Key.key(Sounds.COFFRES_HINT), Sound.Source.WEATHER, 1f, CoffresRules.hintPitch(apples)));
        }
    }

    // ------------------------------------------------------------------- fin

    @Override
    public void release(UUID id) {
        unfreeze(id);
        Player player = Bukkit.getPlayer(id);
        if (player != null && invulnerable.contains(id)) {
            player.setInvulnerable(false);
        }
        invulnerable.remove(id);
        locked.remove(id);
    }

    @Override
    public void cleanup() {
        for (UUID id : new ArrayList<>(frozen.keySet())) {
            unfreeze(id);
        }
        for (UUID id : new ArrayList<>(invulnerable)) {
            release(id);
        }
        closeAll();
        locked.clear();
        chosen = List.of();
        contents = List.of();
        indexByBlock.clear();
        world = null;
        handler = (id, chest) -> {};
    }

    // --------------------------------------------------------------- écouteurs

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (!locked.contains(id) || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) {
            return;
        }
        event.setCancelled(true); // jamais d'inventaire de coffre, ni de bouton ou de porte pendant l'épreuve
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block b = event.getClickedBlock();
        Integer chest = indexByBlock.get(new Pos(b.getX(), b.getY(), b.getZ()));
        if (chest != null) {
            handler.accept(id, chest);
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

    /**
     * Un joueur qui part rend ses vitesses avant de quitter, pour qu'elles ne soient pas sauvegardées à 0. S'il revient
     * en cours d'épreuve il est spectateur (règle commune) : il n'est donc ni protégé ni verrouillé de nouveau.
     */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (locked.contains(id) || frozen.containsKey(id)) {
            release(id);
        }
    }
}
