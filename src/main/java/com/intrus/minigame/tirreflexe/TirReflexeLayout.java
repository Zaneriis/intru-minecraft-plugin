package com.intrus.minigame.tirreflexe;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import java.util.List;
import java.util.Optional;

/** Cohérence de la position de la cible de Tir réflexe : l'apparition est au-dessus de la trappe, pas loin d'elle. */
public final class TirReflexeLayout {

    private TirReflexeLayout() {}

    /** Distance horizontale maximale entre l'apparition et la trappe. */
    public static final double MAX_DISTANCE = 4.0;

    public static List<String> issues(Arenas arenas) {
        Optional<Spot> spawn = arenas.first(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_SPAWN);
        Optional<Spot> trap = arenas.first(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_TRAPPE);
        if (spawn.isEmpty() || trap.isEmpty()) {
            return List.of();
        }
        Spot a = spawn.get();
        Spot t = trap.get();
        if (!a.world().equals(t.world()) || Math.hypot(a.x() - t.x(), a.z() - t.z()) > MAX_DISTANCE) {
            return List.of("Cible : l'apparition doit être au-dessus de la trappe (à moins de " + (int) MAX_DISTANCE + " blocs à l'horizontale).");
        }
        if (a.y() <= t.y()) {
            return List.of("Cible : l'apparition doit être plus haute que la trappe, la cible tombe de l'une vers l'autre.");
        }
        return List.of();
    }
}
