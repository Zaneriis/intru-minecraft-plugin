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
        assertEquals(20, BonBlocRules.delayTicks(20));
        for (int r = 2; r <= 20; r++) {
            assertTrue(BonBlocRules.delayTicks(r) < BonBlocRules.delayTicks(r - 1), "round " + r);
        }
        // Environ 0,2 s de moins par round.
        long step = BonBlocRules.delayTicks(1) - BonBlocRules.delayTicks(2);
        assertTrue(step >= 4 && step <= 5, "écart : " + step);
        assertEquals(20, BonBlocRules.delayTicks(99));
        assertEquals(100, BonBlocRules.delayTicks(0));
    }

    @Test
    void theTimerSaysOneNumberPerSecondUntilTheFloorVanishes() {
        List<long[]> voices = BonBlocRules.secondVoices(100);
        assertEquals(5, voices.size());
        assertEquals(0L, voices.get(0)[0]);
        assertEquals(5L, voices.get(0)[1]);
        assertEquals(80L, voices.get(4)[0]);
        assertEquals(1L, voices.get(4)[1]);
        // 10 s : de 10 à 1, jamais plus de dix voix.
        assertEquals(10, BonBlocRules.secondVoices(200).size());
        assertEquals(10, BonBlocRules.secondVoices(400).size());
        // Moins d'une seconde : rien à dire.
        assertEquals(0, BonBlocRules.secondVoices(19).size());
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
}
