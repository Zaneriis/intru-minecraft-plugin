package com.intrus.minigame.bonbloc;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

/**
 * Pendant Le bon bloc, les joueurs ont la barre pleine de blocs : ils ne doivent ni les poser (le sol serait
 * modifié), ni casser le sol, ni les jeter ou les déplacer. Un joueur qui part rend sa barre d'inventaire avant de
 * quitter, pour qu'elle ne soit pas sauvegardée remplie.
 */
public final class BonBlocGuard implements Listener {

    private final Set<UUID> locked = new HashSet<>();
    private Consumer<UUID> onQuit = id -> {};
    private Consumer<UUID> onHeld = id -> {};

    public void lock(UUID id) {
        locked.add(id);
    }

    public void clear() {
        locked.clear();
    }

    public void unlock(UUID id) {
        locked.remove(id);
    }

    /** Appelé quand un joueur verrouillé change d'emplacement de barre (le serveur diffuse alors l'objet en main). */
    public void onHeld(Consumer<UUID> handler) {
        this.onHeld = handler;
    }

    public void onQuit(Consumer<UUID> handler) {
        this.onQuit = handler;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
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
    public void onInventoryClick(InventoryClickEvent event) {
        if (locked.contains(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (locked.contains(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onHeldChange(PlayerItemHeldEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (locked.contains(id)) {
            onHeld.accept(id);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (locked.contains(id)) {
            onQuit.accept(id);
        }
    }
}
