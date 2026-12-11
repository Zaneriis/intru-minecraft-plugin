package com.intrus.minigame.bonbloc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.arena.Spot;
import java.util.List;
import org.junit.jupiter.api.Test;

class BonBlocRulesTest {

    @Test
    void theDelayShrinksFromFiveSecondsToOneSecond() {
        assertEquals(100, BonBlocRules.delayTicks(1));
        assertEquals(20, BonBlocRules.delayTicks(BonBlocRules.MAX_ROUNDS));
        for (int r = 2; r <= BonBlocRules.MAX_ROUNDS; r++) {
            assertTrue(BonBlocRules.delayTicks(r) < BonBlocRules.delayTicks(r - 1), "round " + r);
        }
        // Environ 0,3 s de moins par round (5 s au premier, 1 s au quinzième).
        long step = BonBlocRules.delayTicks(1) - BonBlocRules.delayTicks(2);
        assertTrue(step >= 5 && step <= 6, "écart : " + step);
        assertEquals(20, BonBlocRules.delayTicks(99));
        assertEquals(100, BonBlocRules.delayTicks(0));
    }

    @Test
    void frenchNamesAgreeWithTheColor() {
        assertEquals("Laine bleue", BlockNames.french("BLUE_WOOL"));
        assertEquals("Béton bleu clair", BlockNames.french("LIGHT_BLUE_CONCRETE"));
        assertEquals("Terre cuite verte claire", BlockNames.french("LIME_TERRACOTTA"));
        assertEquals("Pierre", BlockNames.french("STONE"));
        assertEquals("Mud bricks", BlockNames.french("MUD_BRICKS"));
    }

    @Test
    void theRegionCoversTheBlocksUnderTheFeetOfBothCorners() {
        Region region = Region.of(new Spot("w", 10.5, -60, 4.5, 0, 0), new Spot("w", 2.5, -58, 9.5, 0, 0));
        assertEquals(2, region.minX());
        assertEquals(10, region.maxX());
        assertEquals(4, region.minZ());
        assertEquals(9, region.maxZ());
        assertEquals(-61, region.minY());
        assertEquals(-59, region.maxY());
        assertEquals(9L * 3 * 6, region.cells());
        assertEquals(-62, region.eliminationY());
    }

    @Test
    void fuseTicksFollowTheWholeSecondsOfTheBossBar() {
        assertEquals(List.of(0L, 20L, 40L, 60L, 80L), BonBlocRules.fuseTickOffsets(100));
        // 94 ticks : la barre passe à 4 s quand il en reste 80, soit au tick 14.
        assertEquals(List.of(0L, 14L, 34L, 54L, 74L), BonBlocRules.fuseTickOffsets(94));
        // Délai impair : la barre ne bouge que les ticks pairs, le tic suit.
        assertEquals(List.of(0L, 14L, 34L, 54L, 74L), BonBlocRules.fuseTickOffsets(93));
        assertEquals(List.of(0L), BonBlocRules.fuseTickOffsets(20));
    }
}
