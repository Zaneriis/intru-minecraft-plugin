package com.intrus.minigame.infection;

import com.intrus.minigame.bonbloc.HeldItemHider;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.plugin.Plugin;

/**
 * Le monde de l'Infection sur Paper. Pendant l'épreuve les joueurs ne subissent ni dégâts, ni faim, ni chute, et leur
 * inventaire est verrouillé (la tête de zombie ne s'enlève pas). Un coup entre deux joueurs est annulé et signalé à
 * l'épreuve. La vitesse passe par un modificateur de l'attribut de vitesse (sans particules ni icône) ; les objets de
 * l'intrus sont cachés aux autres par ProtocolLib comme dans Le bon bloc. L'inventaire d'origine est rendu à la fin
 * de l'épreuve, et quand un joueur part.
 */
public final class BukkitInfectionField implements InfectionField, Listener {

    private static final int HOTBAR = 9;
    private static final Material[] SPEED_ITEMS = {Material.GLASS_BOTTLE, Material.IRON_NUGGET, Material.IRON_INGOT, Material.IRON_BLOCK};
    private static final Color INFECTED_GREEN = Color.fromRGB(0x2E, 0x8B, 0x2E);

    private final NamespacedKey speedKey;
    /** Nul si ProtocolLib n'est pas là (tests sans serveur) : sur un vrai serveur le plugin en dépend. */
    private final HeldItemHider hider;

    private Events events;
    private final Set<UUID> protectedPlayers = new HashSet<>();
    /** Les joueurs qui ont les objets de vitesse (l'intrus). */
    private final Set<UUID> speedPlayers = new HashSet<>();
    private final Set<UUID> speeded = new HashSet<>();
    private final Set<UUID> glowed = new HashSet<>();
    private final Map<UUID, ItemStack[]> hotbars = new HashMap<>();
    private final Map<UUID, ItemStack[]> armors = new HashMap<>();

    public BukkitInfectionField(Plugin plugin) {
        this.speedKey = new NamespacedKey(plugin, "infection_speed");
        if (Bukkit.getPluginManager().getPlugin("ProtocolLib") != null) {
            this.hider = new HeldItemHider(plugin);
            hider.register();
        } else {
            this.hider = null;
            plugin.getLogger().warning("ProtocolLib est absent : les objets de vitesse de l'intrus seront visibles des autres joueurs.");
        }
    }

    // ------------------------------------------------------- InfectionField

    @Override
    public void listen(Events handler) {
        this.events = handler;
    }

    @Override
    public void protect(Collection<UUID> players) {
        for (UUID id : players) {
            protectedPlayers.add(id);
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                player.setFoodLevel(20);
            }
        }
    }

    @Override
    public void infect(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            return;
        }
        saveInventory(player);
        player.getInventory().setHelmet(new ItemStack(Material.ZOMBIE_HEAD));
        player.getInventory().setChestplate(green(Material.LEATHER_CHESTPLATE));
        player.getInventory().setLeggings(green(Material.LEATHER_LEGGINGS));
        player.getInventory().setBoots(green(Material.LEATHER_BOOTS));
    }

    private static ItemStack green(Material material) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof LeatherArmorMeta leather) {
            leather.setColor(INFECTED_GREEN);
            item.setItemMeta(leather);
        }
        return item;
    }

    @Override
    public void particles(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1, 0), 12, 0.4, 0.6, 0.4, 0);
        }
    }

    @Override
    public void giveSpeedItems(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            return;
        }
        saveInventory(player);
        speedPlayers.add(id);
        if (hider != null) {
            hider.hide(player.getEntityId());
        }
        for (int i = 0; i < SPEED_ITEMS.length; i++) {
            ItemStack item = new ItemStack(SPEED_ITEMS[i]);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(Component.text("Vitesse " + InfectionRules.speedLabel(InfectionRules.INTRUS_SPEEDS[i]))
                    .decoration(TextDecoration.ITALIC, false));
            item.setItemMeta(meta);
            player.getInventory().setItem(i, item);
        }
        player.getInventory().setHeldItemSlot(0);
    }

    @Override
    public void setSpeed(UUID id, double multiplier) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            return;
        }
        AttributeInstance attribute = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (attribute == null) {
            return;
        }
        removeSpeedModifier(attribute);
        if (Math.abs(multiplier - 1.0) > 1e-9) {
            // Multiplicateur de la vitesse de base : ×1,1 = +10 %, sans particules ni icône.
            attribute.addModifier(new AttributeModifier(speedKey, multiplier - 1.0, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.ANY));
            speeded.add(id);
        }
    }

    private void removeSpeedModifier(AttributeInstance attribute) {
        for (AttributeModifier modifier : new ArrayList<>(attribute.getModifiers())) {
            if (speedKey.equals(modifier.getKey())) {
                attribute.removeModifier(modifier);
            }
        }
    }

    @Override
    public void glow(Collection<UUID> players, boolean on) {
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            player.setGlowing(on);
            if (on) {
                glowed.add(id);
            } else {
                glowed.remove(id);
            }
        }
    }

    @Override
    public void cleanup() {
        events = null;
        Set<UUID> everyone = new HashSet<>(protectedPlayers);
        everyone.addAll(speedPlayers);
        everyone.addAll(speeded);
        everyone.addAll(glowed);
        everyone.addAll(hotbars.keySet());
        everyone.addAll(armors.keySet());
        for (UUID id : everyone) {
            release(id);
        }
        if (hider != null) {
            hider.clear();
        }
    }

    // ------------------------------------------------------------ inventaire

    /** Garde la barre et l'armure d'origine du joueur la première fois (rendues à la fin de l'épreuve). */
    private void saveInventory(Player player) {
        hotbars.computeIfAbsent(player.getUniqueId(), k -> {
            ItemStack[] saved = new ItemStack[HOTBAR];
            for (int i = 0; i < HOTBAR; i++) {
                ItemStack item = player.getInventory().getItem(i);
                saved[i] = item == null ? null : item.clone();
            }
            return saved;
        });
        armors.computeIfAbsent(player.getUniqueId(), k -> {
            ItemStack[] worn = player.getInventory().getArmorContents();
            ItemStack[] saved = new ItemStack[worn.length];
            for (int i = 0; i < worn.length; i++) {
                saved[i] = worn[i] == null ? null : worn[i].clone();
            }
            return saved;
        });
    }

    /** Rend à un joueur son inventaire, sa vitesse, sa lueur et sa vulnérabilité. */
    private void release(UUID id) {
        Player player = Bukkit.getPlayer(id);
        ItemStack[] hotbar = hotbars.remove(id);
        ItemStack[] armor = armors.remove(id);
        if (player != null) {
            if (hider != null) {
                hider.show(player.getEntityId());
            }
            if (hotbar != null) {
                for (int i = 0; i < HOTBAR; i++) {
                    player.getInventory().setItem(i, hotbar[i]);
                }
            }
            if (armor != null) {
                player.getInventory().setArmorContents(armor);
            }
            if (speeded.contains(id)) {
                AttributeInstance attribute = player.getAttribute(Attribute.MOVEMENT_SPEED);
                if (attribute != null) {
                    removeSpeedModifier(attribute);
                }
            }
            if (glowed.contains(id)) {
                player.setGlowing(false);
            }
        }
        protectedPlayers.remove(id);
        speedPlayers.remove(id);
        speeded.remove(id);
        glowed.remove(id);
    }

    // -------------------------------------------------------------- écouteurs

    private boolean playing(Player player) {
        return protectedPlayers.contains(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        if (events != null && event.getAttacked() instanceof Player victim && playing(event.getPlayer()) && playing(victim)) {
            events.hit(event.getPlayer().getUniqueId(), victim.getUniqueId());
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHit(EntityDamageByEntityEvent event) {
        // Même coup, vu par l'événement de dégâts (déjà annulé par « pas de PvP » : on le lit quand même).
        if (events != null && event.getDamager() instanceof Player attacker && event.getEntity() instanceof Player victim
                && playing(attacker) && playing(victim)) {
            events.hit(attacker.getUniqueId(), victim.getUniqueId());
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && playing(player) && event.getCause() != EntityDamageEvent.DamageCause.VOID) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFood(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && playing(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (events == null || !speedPlayers.contains(player.getUniqueId()) || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        ItemStack item = event.getItem();
        if ((action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) || item == null) {
            return;
        }
        for (int level = 0; level < SPEED_ITEMS.length; level++) {
            if (SPEED_ITEMS[level] == item.getType()) {
                event.setCancelled(true); // la fiole ne se remplit pas près de l'eau
                events.speedChosen(player.getUniqueId(), level);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && playing(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && playing(player)) {
            event.setCancelled(true);
        }
    }

    /** Filet de sécurité (crash en pleine épreuve) : à la connexion, un bonus de vitesse oublié est retiré. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (protectedPlayers.contains(player.getUniqueId())) {
            return;
        }
        AttributeInstance attribute = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (attribute != null) {
            removeSpeedModifier(attribute);
        }
    }

    /** Un joueur qui part rend son inventaire avant de quitter, pour qu'il ne soit pas sauvegardé en vert. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (!protectedPlayers.contains(id)) {
            return;
        }
        Events handler = events;
        release(id);
        if (handler != null) {
            handler.left(id);
        }
    }
}
