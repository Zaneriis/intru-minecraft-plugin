package com.intrus.game;

import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/**
 * Pas de PvP : un joueur ne peut pas en blesser un autre, au lobby comme dans les épreuves, tant qu'une épreuve ne
 * l'autorise pas explicitement. Les projectiles tirés par un joueur sont couverts aussi. Le vote par coup reste
 * possible : il écoute l'événement d'attaque, qui précède les dégâts.
 */
public final class NoPvpListener implements Listener {

    @EventHandler(priority = EventPriority.LOW)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        boolean byPlayer = event.getDamager() instanceof Player
                || (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player);
        if (byPlayer) {
            event.setCancelled(true);
        }
    }
}
