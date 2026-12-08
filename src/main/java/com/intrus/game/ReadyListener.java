package com.intrus.game;

import com.intrus.display.BukkitDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Le bloc « prêt » : clic droit pour basculer, toute autre interaction avec l'objet est annulée. */
public final class ReadyListener implements Listener {

    private final GameManager manager;
    private final BukkitDisplay display;

    public ReadyListener(GameManager manager, BukkitDisplay display) {
        this.manager = manager;
        this.display = display;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (!display.readyItems().isReadyItem(event.getItem())) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
        event.setUseInteractedBlock(Event.Result.DENY);
        if (event.getHand() == EquipmentSlot.HAND
                && (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)) {
            manager.toggleReady(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (display.readyItems().isReadyItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (display.readyItems().isReadyItem(event.getMainHandItem())
                || display.readyItems().isReadyItem(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (display.readyItems().isReadyItem(event.getCurrentItem())
                || display.readyItems().isReadyItem(event.getCursor())) {
            event.setCancelled(true);
            return;
        }
        // Touche numérique : échange l'emplacement cliqué avec la barre rapide, objet « prêt » compris.
        if (event.getClick() == ClickType.NUMBER_KEY
                && event.getWhoClicked() instanceof Player player
                && event.getHotbarButton() >= 0
                && display.readyItems().isReadyItem(player.getInventory().getItem(event.getHotbarButton()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (display.readyItems().isReadyItem(event.getOldCursor())
                || event.getNewItems().values().stream().anyMatch(display.readyItems()::isReadyItem)) {
            event.setCancelled(true);
        }
    }

    /** Un joueur qui part en plein « prêt » retrouve son emplacement. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        display.release(event.getPlayer().getUniqueId());
    }

    /** Filet de sécurité : un objet « prêt » resté dans l'inventaire (crash, redémarrage) est retiré à la connexion. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        display.restore(player);
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            if (display.readyItems().isReadyItem(player.getInventory().getItem(slot))) {
                player.getInventory().setItem(slot, null);
            }
        }
    }
}
