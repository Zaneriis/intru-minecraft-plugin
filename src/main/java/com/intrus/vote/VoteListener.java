package com.intrus.vote;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/**
 * Pendant le vote, frapper un joueur vote pour lui et ne lui fait ni coup ni dégât. Les deux événements sont
 * écoutés : le premier précède le coup (même si le PvP est désactivé), le second garantit qu'aucun dégât ne passe.
 * Enregistrer deux fois le même vote ne change rien.
 */
public final class VoteListener implements Listener {

    private final HitVote vote;

    public VoteListener(HitVote vote) {
        this.vote = vote;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        if (event.getAttacked() instanceof Player victim
                && vote.hit(event.getPlayer().getUniqueId(), victim.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player attacker
                && event.getEntity() instanceof Player victim
                && vote.hit(attacker.getUniqueId(), victim.getUniqueId())) {
            event.setCancelled(true);
        }
    }
}
