package com.intrus.minigame;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.minigame.tirreflexe.TirReflexeLayout;
import com.intrus.minigame.tirreflexe.TirReflexeRules;
import java.io.File;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TirReflexeLayoutTest {

    @TempDir
    File dir;

    private Arenas arenas(Spot spawn, Spot trap) {
        Arenas arenas = new Arenas(dir);
        if (spawn != null) {
            arenas.place(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_SPAWN, spawn);
        }
        if (trap != null) {
            arenas.place(ArenaDefinitions.TIR_REFLEXE, ArenaDefinitions.TIR_CIBLE_TRAPPE, trap);
        }
        return arenas;
    }

    private static Spot spot(String world, double x, double y, double z) {
        return new Spot(world, x, y, z, 0, 0);
    }

    @Test
    void spawnAboveTheTrapIsFine() {
        assertEquals(List.of(), TirReflexeLayout.issues(arenas(spot("w", 10.5, -56, 10.5), spot("w", 10.5, -60, 10.5))));
    }

    @Test
    void nothingToCheckUntilBothPointsArePlaced() {
        assertEquals(List.of(), TirReflexeLayout.issues(arenas(spot("w", 10.5, -56, 10.5), null)));
        assertEquals(List.of(), TirReflexeLayout.issues(arenas(null, spot("w", 10.5, -60, 10.5))));
    }

    @Test
    void tooFarApartIsReported() {
        List<String> issues = TirReflexeLayout.issues(arenas(spot("w", 10.5, -56, 10.5), spot("w", 30.5, -60, 10.5)));
        assertEquals(1, issues.size());
        assertTrue(issues.get(0).contains("au-dessus de la trappe"));
    }

    @Test
    void otherWorldIsReported() {
        List<String> issues = TirReflexeLayout.issues(arenas(spot("w", 10.5, -56, 10.5), spot("nether", 10.5, -60, 10.5)));
        assertEquals(1, issues.size());
    }

    @Test
    void spawnNotAboveTheTrapIsReported() {
        List<String> issues = TirReflexeLayout.issues(arenas(spot("w", 10.5, -60, 10.5), spot("w", 10.5, -60, 10.5)));
        assertEquals(1, issues.size());
        assertTrue(issues.get(0).contains("plus haute"));
    }

    @Test
    void theTargetIsRemovedBeforeTheNextOneCanAppear() {
        assertTrue(TirReflexeRules.DISCARD_AFTER_TRAP_TICKS < TirReflexeRules.MIN_GAP_TICKS);
    }

    @Test
    void targetsAppearWithAnAmplitudeOfOneAndAHalfSeconds() {
        assertEquals(30, TirReflexeRules.MAX_GAP_TICKS - TirReflexeRules.MIN_GAP_TICKS);
    }
}
