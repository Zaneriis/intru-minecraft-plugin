package com.intrus.minigame.escalier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class EscalierRulesTest {

    private static EscalierRules.Outcome of(Integer... picks) {
        return EscalierRules.resolve(List.of(picks));
    }

    @Test
    void theSmallestGroupAdvances() {
        EscalierRules.Outcome o = of(1, 3, 3, 5, 5, 5);
        assertEquals(Set.of(1), o.advancing());
        assertEquals(EscalierRules.Reason.MINORITY, o.reason());
        assertEquals(1, o.counts().get(1));
        assertEquals(2, o.counts().get(3));
        assertEquals(3, o.counts().get(5));
    }

    @Test
    void anEmptyGroupIsIgnored() {
        assertEquals(Set.of(5), of(1, 1, 1, 5).advancing());
        assertEquals(Set.of(3), of(3, 5, 5).advancing());
    }

    @Test
    void twoGroupsTiedForTheMinorityBothAdvance() {
        EscalierRules.Outcome o = of(1, 3, 5, 5);
        assertEquals(Set.of(1, 3), o.advancing());
        assertEquals(Set.of(1, 3), of(1, 3).advancing(), "deux groupes de même taille : les deux avancent");
    }

    @Test
    void threeEqualGroupsMeanNobodyAdvances() {
        EscalierRules.Outcome o = of(1, 3, 5);
        assertTrue(o.nobody());
        assertEquals(EscalierRules.Reason.ALL_EQUAL, o.reason());
        assertTrue(of(1, 1, 3, 3, 5, 5).nobody());
    }

    @Test
    void aSingleNonEmptyGroupIsTheOnlyMinorityAndAdvances() {
        EscalierRules.Outcome o = of(3, 3, 3);
        assertEquals(Set.of(3), o.advancing());
        assertEquals(EscalierRules.Reason.SAME, o.reason());
        assertEquals(Set.of(1), of(1).advancing(), "0, 0 et 1 : seul le groupe non vide compte");
        assertEquals(Set.of(5), of(5, 5).advancing());
    }

    @Test
    void noChoiceMeansNobodyAdvances() {
        EscalierRules.Outcome o = of();
        assertTrue(o.nobody());
        assertEquals(EscalierRules.Reason.NO_CHOICE, o.reason());
    }

    @Test
    void climbingStopsAtTheTop() {
        assertEquals(8, EscalierRules.climb(3, 5));
        assertEquals(20, EscalierRules.climb(18, 5));
        assertEquals(20, EscalierRules.climb(20, 1));
    }

    @Test
    void countsLineReadsLikeTheDocument() {
        assertEquals("1 marche : 4 · 3 marches : 6 · 5 marches : 2", EscalierRules.countsLine(of(1, 1, 1, 1, 3, 3, 3, 3, 3, 3, 5, 5).counts()));
    }

    @Test
    void notesRiseWithTheStep() {
        float last = 0;
        for (int row = 1; row <= 20; row++) {
            float pitch = EscalierRules.notePitch(row);
            assertTrue(pitch > last, "case " + row);
            last = pitch;
        }
        assertTrue(EscalierRules.notePitch(1) >= 0.5f && EscalierRules.notePitch(20) <= 2.0f);
    }

    @Test
    void fifteenDistinctColoursWithDistinctTeamColoursAndDarkOnesLast() {
        assertEquals(15, EscalierRules.PALETTE.size());
        Set<String> concretes = new HashSet<>();
        Set<String> teams = new HashSet<>();
        for (EscalierRules.Hue hue : EscalierRules.PALETTE) {
            concretes.add(hue.concrete());
            teams.add(hue.teamColor());
        }
        assertEquals(15, concretes.size());
        assertEquals(15, teams.size());
        assertEquals("black", EscalierRules.PALETTE.get(14).teamColor());
        assertEquals("dark_gray", EscalierRules.PALETTE.get(13).teamColor());
    }

    @Test
    void thePanelFitsFifteenColumnsInTwentyNineBlocks() {
        assertEquals(15, EscalierLayout.capacity(29));
        assertEquals(14, EscalierLayout.capacity(28));
        assertEquals(29, EscalierLayout.lengthFor(15));
        assertEquals(0, EscalierLayout.offset(0, 15, 29));
        assertEquals(28, EscalierLayout.offset(14, 15, 29));
    }

    @Test
    void fewerPlayersAreCentred() {
        // 3 colonnes = 5 blocs sur un mur de 29 : début à 12, colonnes à 12, 14, 16.
        assertEquals(12, EscalierLayout.offset(0, 3, 29));
        assertEquals(16, EscalierLayout.offset(2, 3, 29));
    }

    @Test
    void thePanelMustBeFlatAndTallEnough() {
        assertNull(EscalierLayout.problem(29, 21, 1));
        assertNull(EscalierLayout.problem(1, 25, 29));
        assertNotNull(EscalierLayout.problem(29, 21, 3));
        assertNotNull(EscalierLayout.problem(29, 20, 1));
    }
}
