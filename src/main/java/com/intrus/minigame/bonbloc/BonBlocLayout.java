package com.intrus.minigame.bonbloc;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ce que l'admin a posé pour Le bon bloc, lu et vérifié sans toucher au monde : le sol de l'arène, le spawn et les
 * planchers à copier dedans. Chaque plancher doit avoir exactement les dimensions du sol de l'arène et ne pas le
 * recouvrir. Les anomalies sont rendues en français pour {@code /intrus verifier}.
 */
public final class BonBlocLayout {

    private BonBlocLayout() {}

    /** Un sol ne doit pas dépasser ce nombre de blocs (la copie se fait sur le thread principal). */
    public static final long MAX_CELLS = 500_000;

    public record Floor(String id, int number, Region region) {}

    public record Layout(Region arena, Spot spawn, List<Floor> floors) {}

    private static Optional<Region> region(Arenas arenas, String type, List<String> issues, String label) {
        List<Spot> corners = arenas.spots(ArenaDefinitions.BON_BLOC, type);
        if (corners.size() < 2) {
            return Optional.empty();
        }
        if (!corners.get(0).world().equals(corners.get(1).world())) {
            issues.add(label + " : les deux coins ne sont pas dans le même monde.");
            return Optional.empty();
        }
        return Optional.of(Region.of(corners.get(0), corners.get(1)));
    }

    /** Ce qui empêche de jouer, parmi ce qui est déjà posé (ce qui manque encore est dit par le résumé des points). */
    public static List<String> issues(Arenas arenas) {
        List<String> issues = new ArrayList<>();
        Optional<Region> arena = region(arenas, ArenaDefinitions.ARENE_COIN, issues, "Arène");
        if (arena.isPresent() && arena.get().cells() > MAX_CELLS) {
            issues.add("Arène trop grande : " + arena.get().cells() + " blocs (maximum " + MAX_CELLS + ").");
        }
        Optional<Spot> spawn = arenas.first(ArenaDefinitions.BON_BLOC, ArenaDefinitions.BON_BLOC_SPAWN);
        if (spawn.isPresent() && arena.isPresent()) {
            Spot sp = spawn.get();
            Region a = arena.get();
            int x = (int) Math.floor(sp.x());
            int z = (int) Math.floor(sp.z());
            if (!sp.world().equals(a.world()) || x < a.minX() || x > a.maxX() || z < a.minZ() || z > a.maxZ()) {
                issues.add("Spawn des joueurs : hors de l'arène, il doit être posé au-dessus de son sol.");
            } else if (sp.y() < a.eliminationY()) {
                issues.add("Spawn des joueurs : sous le sol de l'arène, les joueurs seraient éliminés aussitôt.");
            }
        }
        for (int n = 1; n <= ArenaDefinitions.BON_BLOC_FLOORS; n++) {
            String label = "Plancher " + n;
            int placed = arenas.count(ArenaDefinitions.BON_BLOC, ArenaDefinitions.plancherCorner(n));
            if (placed == 1) {
                issues.add(label + " : un seul coin posé, il en faut deux.");
                continue;
            }
            Optional<Region> floor = region(arenas, ArenaDefinitions.plancherCorner(n), issues, label);
            if (floor.isEmpty() || arena.isEmpty()) {
                continue;
            }
            Region f = floor.get();
            Region a = arena.get();
            if (!f.world().equals(a.world())) {
                issues.add(label + " : dans un autre monde que l'arène (la copie se fait dans un seul monde).");
            } else if (!f.sameSize(a)) {
                issues.add(label + " : " + f.sizeX() + "×" + f.sizeY() + "×" + f.sizeZ() + " blocs, l'arène fait "
                        + a.sizeX() + "×" + a.sizeY() + "×" + a.sizeZ() + ".");
            } else if (f.intersects(a)) {
                issues.add(label + " : recouvre l'arène, il doit être posé ailleurs.");
            }
        }
        return issues;
    }

    /** L'arène prête à jouer, ou vide si quelque chose manque ou ne va pas. */
    public static Optional<Layout> read(Arenas arenas) {
        if (!issues(arenas).isEmpty()) {
            return Optional.empty();
        }
        List<Spot> corners = arenas.spots(ArenaDefinitions.BON_BLOC, ArenaDefinitions.ARENE_COIN);
        Optional<Spot> spawn = arenas.first(ArenaDefinitions.BON_BLOC, ArenaDefinitions.BON_BLOC_SPAWN);
        if (corners.size() < 2 || spawn.isEmpty()) {
            return Optional.empty();
        }
        List<Floor> floors = new ArrayList<>();
        for (int n = 1; n <= ArenaDefinitions.BON_BLOC_FLOORS; n++) {
            List<Spot> f = arenas.spots(ArenaDefinitions.BON_BLOC, ArenaDefinitions.plancherCorner(n));
            if (f.size() >= 2) {
                floors.add(new Floor("plancher" + n, n, Region.of(f.get(0), f.get(1))));
            }
        }
        if (floors.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Layout(Region.of(corners.get(0), corners.get(1)), spawn.get(), floors));
    }
}
