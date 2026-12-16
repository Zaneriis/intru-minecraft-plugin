package com.intrus.minigame.sumo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PlatformShrinkTest {

    private static Set<String> keys(List<PlatformShrink.Column> columns) {
        Set<String> out = new HashSet<>();
        for (PlatformShrink.Column c : columns) {
            assertTrue(out.add(c.x() + "," + c.z()), "colonne en double : " + c);
        }
        return out;
    }

    /** Joue toutes les étapes et rend les colonnes retirées, étape par étape. */
    private static List<List<PlatformShrink.Column>> all(PlatformShrink shrink) {
        java.util.ArrayList<List<PlatformShrink.Column>> steps = new java.util.ArrayList<>();
        while (shrink.hasNext()) {
            steps.add(shrink.next());
        }
        return steps;
    }

    @Test
    void anOddSquareLosesItsBorderEachStepAndKeepsTheCentre() {
        PlatformShrink shrink = new PlatformShrink(0, 4, 0, 4); // 5 × 5
        List<PlatformShrink.Column> first = shrink.next();
        assertEquals(16, first.size(), "le tour d'un carré de 5 × 5");
        assertFalse(keys(first).contains("2,2"));
        List<PlatformShrink.Column> second = shrink.next();
        assertEquals(8, second.size(), "le tour d'un carré de 3 × 3");
        assertFalse(shrink.hasNext(), "il ne reste que la colonne du centre");
        assertTrue(shrink.next().isEmpty());
    }

    @Test
    void everyColumnButOneIsRemovedExactlyOnce() {
        for (int w = 1; w <= 8; w++) {
            for (int d = 1; d <= 8; d++) {
                PlatformShrink shrink = new PlatformShrink(10, 10 + w - 1, -5, -5 + d - 1);
                Set<String> removed = new HashSet<>();
                for (List<PlatformShrink.Column> step : all(shrink)) {
                    assertFalse(step.isEmpty());
                    for (String k : keys(step)) {
                        assertTrue(removed.add(k), "retirée deux fois : " + k + " (" + w + "×" + d + ")");
                    }
                }
                assertEquals(w * d - 1, removed.size(), "il reste exactement une colonne (" + w + "×" + d + ")");
            }
        }
    }

    @Test
    void anEvenWidthNeverDisappearsEntirely() {
        PlatformShrink shrink = new PlatformShrink(0, 1, 0, 1); // 2 × 2
        List<PlatformShrink.Column> step = shrink.next();
        assertEquals(3, step.size());
        assertFalse(shrink.hasNext());
    }

    @Test
    void aRectangleShrinksBothAxesUntilOneColumnIsLeft() {
        PlatformShrink shrink = new PlatformShrink(0, 6, 0, 2); // 7 × 3
        List<List<PlatformShrink.Column>> steps = all(shrink);
        assertEquals(3, steps.size(), "3 étapes pour passer de 7 de large à 1");
        assertEquals(7 * 3 - 1, steps.stream().mapToInt(List::size).sum());
    }

    @Test
    void aSingleColumnIsNeverRemoved() {
        PlatformShrink shrink = new PlatformShrink(3, 3, 3, 3);
        assertFalse(shrink.hasNext());
        assertTrue(shrink.next().isEmpty());
    }
}
