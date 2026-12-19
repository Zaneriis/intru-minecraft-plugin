package com.intrus.minigame.sumo;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.minigame.bonbloc.Region;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ce que l'admin a posé pour le Sumo, lu et vérifié sans toucher au monde : la plateforme (deux coins), les spawns
 * posés dessus et le point spectateur. Les anomalies sont rendues en français pour {@code /intrus verifier}.
 */
public final class SumoLayout {

    private SumoLayout() {}

    /** La plateforme ne doit pas dépasser ce nombre de blocs (la copie et la remise à neuf se font sur le thread principal). */
    public static final long MAX_CELLS = 500_000;

    public record Layout(Region platform, List<Spot> spawns, Optional<Spot> spectator) {}

    private static Optional<Region> platform(Arenas arenas, List<String> issues) {
        List<Spot> corners = arenas.spots(ArenaDefinitions.SUMO, ArenaDefinitions.ARENE_COIN);
        if (corners.size() < 2) {
            return Optional.empty();
        }
        if (!corners.get(0).world().equals(corners.get(1).world())) {
            issues.add("Plateforme : les deux coins ne sont pas dans le même monde.");
            return Optional.empty();
        }
        return Optional.of(Region.of(corners.get(0), corners.get(1)));
    }

    /** Ce qui empêche de jouer, parmi ce qui est déjà posé (ce qui manque encore est dit par le résumé des points). */
    public static List<String> issues(Arenas arenas) {
        List<String> issues = new ArrayList<>();
        Optional<Region> found = platform(arenas, issues);
        if (found.isEmpty()) {
            return issues;
        }
        Region p = found.get();
        if (p.cells() > MAX_CELLS) {
            issues.add("Plateforme trop grande : " + p.cells() + " blocs (maximum " + MAX_CELLS + ").");
        }
        int bad = 0;
        for (Spot spawn : arenas.spots(ArenaDefinitions.SUMO, ArenaDefinitions.SPAWN)) {
            int x = (int) Math.floor(spawn.x());
            int z = (int) Math.floor(spawn.z());
            if (!spawn.world().equals(p.world()) || x < p.minX() || x > p.maxX() || z < p.minZ() || z > p.maxZ()
                    || spawn.y() < SumoRules.fallY(p.minY(), p.maxY())) {
                bad++;
            }
        }
        if (bad > 0) {
            issues.add(bad + " spawn" + (bad > 1 ? "s" : "") + " hors de la plateforme (ou sous son sol) : "
                    + "ils doivent être posés dessus, sinon les joueurs seraient éliminés aussitôt.");
        }
        return issues;
    }

    /** La plateforme prête à jouer, ou vide si quelque chose manque ou ne va pas. */
    public static Optional<Layout> read(Arenas arenas) {
        if (!issues(arenas).isEmpty()) {
            return Optional.empty();
        }
        List<Spot> corners = arenas.spots(ArenaDefinitions.SUMO, ArenaDefinitions.ARENE_COIN);
        if (corners.size() < 2) {
            return Optional.empty();
        }
        return Optional.of(new Layout(
                Region.of(corners.get(0), corners.get(1)),
                arenas.spots(ArenaDefinitions.SUMO, ArenaDefinitions.SPAWN),
                arenas.first(ArenaDefinitions.SUMO, ArenaDefinitions.SPECTATEUR)));
    }
}
