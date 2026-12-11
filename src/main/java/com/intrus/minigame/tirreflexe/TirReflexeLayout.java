package com.intrus.minigame.tirreflexe;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import java.util.ArrayList;
import java.util.List;

/**
 * Cohérence des emplacements de cibles de Tir réflexe : apparition, sortie et trappe se correspondent par leur rang de
 * pose ; retirer puis reposer un seul des trois décalerait l'ordre. On vérifie donc que les trois points du même rang
 * sont proches et que la sortie est sous l'apparition.
 */
public final class TirReflexeLayout {

    private TirReflexeLayout() {}

    /** Distance horizontale maximale entre l'apparition et la sortie ou la trappe du même emplacement. */
    public static final double MAX_DISTANCE = 4.0;

    public static List<String> issues(Arenas arenas) {
        List<Spot> spawns = arenas.spots(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_SPAWN);
        List<Spot> exits = arenas.spots(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_SORTIE);
        List<Spot> traps = arenas.spots(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_TRAPPE);
        List<String> issues = new ArrayList<>();
        int n = Math.min(spawns.size(), Math.min(exits.size(), traps.size()));
        for (int i = 0; i < n; i++) {
            Spot spawn = spawns.get(i);
            Spot exit = exits.get(i);
            Spot trap = traps.get(i);
            String label = "Emplacement de cible " + (i + 1);
            if (horizontal(spawn, exit) > MAX_DISTANCE || horizontal(spawn, trap) > MAX_DISTANCE) {
                issues.add(label + " : apparition, sortie et trappe ne sont pas au même endroit. Les trois se correspondent par leur ordre de pose :"
                        + " si tu en as retiré un, retire et repose les trois de cet emplacement.");
            } else if (exit.y() > spawn.y() + 0.01 || trap.y() > exit.y() + 0.01) {
                issues.add(label + " : la sortie doit être sous l'apparition, et la trappe sous la sortie.");
            }
        }
        return issues;
    }

    private static double horizontal(Spot a, Spot b) {
        if (!a.world().equals(b.world())) {
            return Double.MAX_VALUE;
        }
        return Math.hypot(a.x() - b.x(), a.z() - b.z());
    }
}
