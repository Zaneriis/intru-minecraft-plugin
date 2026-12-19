package com.intrus.minigame.sumo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SumoRulesTest {

    @Test
    void theKnockbackBonusGrowsEvery25Punches() {
        assertEquals(0.0, SumoRules.bonus(1), 1e-9);
        assertEquals(0.0, SumoRules.bonus(24), 1e-9);
        assertEquals(0.25, SumoRules.bonus(25), 1e-9);
        assertEquals(0.25, SumoRules.bonus(49), 1e-9);
        assertEquals(0.5, SumoRules.bonus(50), 1e-9);
    }

    @Test
    void heavyFeetRemove40PercentOfTheKnockback() {
        assertEquals(0.4, SumoRules.strength(1, false), 1e-9);
        assertEquals(0.4 * 0.6, SumoRules.strength(1, true), 1e-9);
        assertEquals(0.65 * 0.6, SumoRules.strength(25, true), 1e-9);
        assertEquals(40, SumoRules.heavyPercent());
    }

    @Test
    void thePunchBarShowsTheBonusAndTheProgress() {
        assertEquals("+0,00 | 4%", SumoRules.punchBar(1));
        assertEquals("+0,25 | 0%", SumoRules.punchBar(25));
        assertEquals("+0,25 | 40%", SumoRules.punchBar(35));
    }

    @Test
    void aFlatPlatformEliminatesAsSoonAsAPlayerDropsBelowItsSurface() {
        // Blocs à y = -61 : la surface est à -60, les pieds d'un joueur debout dessus à -60.
        assertEquals(-60.5, SumoRules.fallY(-61, -61), 1e-9);
        // Un joueur atterri sur un sol un bloc plus bas (pieds à -61) est éliminé, pas celui qui saute sur la plateforme.
        assertEquals(true, -61.0 < SumoRules.fallY(-61, -61));
        assertEquals(false, -60.0 < SumoRules.fallY(-61, -61));
    }

    @Test
    void aPlatformWithReliefKeepsTheLowLimit() {
        assertEquals(-63, SumoRules.fallY(-62, -61), 1e-9);
    }

    @Test
    void aRegionContainsTheBlocksBetweenItsCornersIncluded() {
        com.intrus.minigame.bonbloc.Region zone = new com.intrus.minigame.bonbloc.Region("w", 0, -61, 0, 4, -59, 4);
        assertEquals(true, zone.contains(0.2, -60.0, 4.9), "dans le pavé, bords compris");
        assertEquals(true, zone.contains(2.5, -58.1, 2.5), "le bloc des pieds compte : -58,1 est dans le bloc -59");
        assertEquals(false, zone.contains(5.0, -60.0, 2.0), "un bloc trop loin en x");
        assertEquals(false, zone.contains(2.0, -58.0, 2.0), "au-dessus du pavé");
        assertEquals(false, zone.contains(-0.1, -60.0, 2.0), "juste avant le bord");
    }

    @Test
    void aPlayerStandingOnTheEliminationZoneIsInsideIt() {
        com.intrus.minigame.bonbloc.Region zone = new com.intrus.minigame.bonbloc.Region("w", 0, -61, 0, 4, -61, 4);
        assertEquals(true, zone.containsStanding(2.5, -60.0, 2.5), "debout sur le dessus du pavé : pieds à maxY + 1");
        assertEquals(false, zone.contains(2.5, -60.0, 2.5), "contains seul ne prend que les blocs du pavé");
        assertEquals(false, zone.containsStanding(2.5, -58.0, 2.5), "deux blocs au-dessus : hors zone");
        assertEquals(false, zone.containsStanding(5.5, -60.0, 2.5), "à côté du pavé");
    }
}
