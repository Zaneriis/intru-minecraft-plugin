package com.intrus.arena;

import com.intrus.game.Teleporter;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Les vraies téléportations, vers les points posés par l'admin. Un point absent ou dans un monde introuvable est
 * ignoré : le joueur reste où il est plutôt que de provoquer une erreur en pleine partie.
 */
public final class ArenaTeleporter implements Teleporter {

    private final Arenas arenas;

    public ArenaTeleporter(Arenas arenas) {
        this.arenas = arenas;
    }

    @Override
    public void toCouncil(Collection<UUID> everyone) {
        toCouncil(List.of(), everyone);
    }

    @Override
    public void toCouncil(Collection<UUID> players, Collection<UUID> spectators) {
        String c = ArenaDefinitions.COMMUN;
        Optional<Spot> spawn = arenas.first(c, ArenaDefinitions.CONSEIL_SPAWN);
        List<Spot> places = arenas.spots(c, ArenaDefinitions.CONSEIL_PLACE);
        Optional<Spot> watch = arenas.first(c, ArenaDefinitions.SPECTATEUR);
        int i = 0;
        for (UUID id : players) {
            Optional<Spot> target = i < places.size() ? Optional.of(places.get(i)) : spawn;
            i++;
            target.ifPresent(s -> teleport(id, s));
        }
        for (UUID id : spectators) {
            watch.or(() -> spawn).ifPresent(s -> teleport(id, s));
        }
    }

    @Override
    public void toArena(String gameId, Collection<UUID> players, Collection<UUID> spectators) {
        List<Spot> spawns = arenas.spots(gameId, ArenaDefinitions.SPAWN);
        Optional<Spot> watch = arenas.first(gameId, ArenaDefinitions.SPECTATEUR)
                .or(() -> arenas.first(ArenaDefinitions.COMMUN, ArenaDefinitions.SPECTATEUR));
        int i = 0;
        for (UUID id : players) {
            if (!spawns.isEmpty()) {
                teleport(id, spawns.get(i % spawns.size()));
            }
            i++;
        }
        watch.ifPresent(s -> spectators.forEach(id -> teleport(id, s)));
    }

    private static void teleport(UUID id, Spot spot) {
        Player player = Bukkit.getPlayer(id);
        World world = Bukkit.getWorld(spot.world());
        if (player != null && world != null) {
            player.teleport(new Location(world, spot.x(), spot.y(), spot.z(), spot.yaw(), spot.pitch()));
        }
    }
}
