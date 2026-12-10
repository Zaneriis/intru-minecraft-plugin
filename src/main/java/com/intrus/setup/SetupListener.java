package com.intrus.setup;

import com.intrus.display.MessageKind;
import com.intrus.display.Style;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.setup.SetupKit.Tool;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Les clics du kit de setup, et tout ce qui pourrait déplacer ses objets pendant le mode setup. */
public final class SetupListener implements Listener {

    private final SetupManager manager;
    private final BukkitSetupView view;

    public SetupListener(SetupManager manager, BukkitSetupView view) {
        this.manager = manager;
        this.view = view;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Tool tool = view.kit().toolOf(event.getItem());
        if (tool == null) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
        event.setUseInteractedBlock(Event.Result.DENY);
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() == Action.PHYSICAL) {
            return;
        }
        Player player = event.getPlayer();
        if (!manager.inSetup(player.getUniqueId())) {
            // Un objet du kit resté après un plantage : on le retire plutôt que de le laisser traîner.
            player.getInventory().setItemInMainHand(null);
            player.sendMessage(Style.chat(MessageKind.ALERT, "Objet de setup orphelin retiré (tu n'es pas en mode setup)."));
            return;
        }
        boolean right = event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK;
        Arenas.Result result = switch (tool) {
            case POINT_PLAYER -> right
                    ? manager.place(player.getUniqueId(), here(player))
                    : manager.removeNearest(player.getUniqueId(), here(player));
            case POINT -> {
                Block clicked = event.getClickedBlock();
                if (clicked == null) {
                    yield new Arenas.Result(false, "Clique sur un bloc avec la blaze rod (le point se pose sur ce bloc).");
                }
                Spot onBlock = onTopOf(clicked);
                yield right
                        ? manager.place(player.getUniqueId(), onBlock)
                        : manager.removeNearest(player.getUniqueId(), onBlock);
            }
            case TYPE -> manager.cycleType(player.getUniqueId(), right ? 1 : -1);
            case STATUS -> manager.status(player.getUniqueId());
            case QUIT -> right ? manager.leave(player.getUniqueId()) : null;
        };
        if (result != null) {
            player.sendMessage(Style.chat(result.ok() ? MessageKind.SUCCESS : MessageKind.ERROR, result.message()));
        }
    }

    /** Le point d'un bloc : debout sur sa face du dessus, au centre. */
    private static Spot onTopOf(Block block) {
        return new Spot(block.getWorld().getName(), block.getX() + 0.5, block.getY() + 1, block.getZ() + 0.5, 0f, 0f);
    }

    private static Spot here(Player player) {
        Location l = player.getLocation();
        return new Spot(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }

    /** Rien ne se ramasse pendant le setup : l'inventaire sauvegardé serait écrasé à la sortie. */
    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && manager.inSetup(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (manager.inSetup(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (manager.inSetup(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (manager.inSetup(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (manager.inSetup(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** Mort en plein setup : le kit ne tombe pas au sol, l'inventaire sauvegardé sera rendu à la sortie. */
    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        if (manager.inSetup(event.getPlayer().getUniqueId())) {
            event.setKeepInventory(true);
            event.getDrops().clear();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        manager.forget(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        view.restoreIfPending(event.getPlayer());
    }
}
