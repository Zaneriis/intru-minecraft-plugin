package com.intrus.draw;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.config.GameSettings;
import com.intrus.config.GameSettings.IntrusMode;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class IntrusDrawTest {

    private static GameSettings settings(IntrusMode mode, int count, double ratio) {
        return new GameSettings(10, 100, 10, 20, 0, 20, 200, mode, count, ratio, true, 30, 30, false);
    }

    @Test
    void fixedModeUsesTheConfiguredCount() {
        assertEquals(2, IntrusDraw.count(settings(IntrusMode.FIXED, 2, 0.15), 10));
    }

    @Test
    void ratioModeScalesWithPlayersAndHasAtLeastOne() {
        GameSettings s = settings(IntrusMode.RATIO, 1, 0.2);
        assertEquals(3, IntrusDraw.count(s, 15));
        assertEquals(1, IntrusDraw.count(s, 2));
    }

    @Test
    void thereIsAlwaysAtLeastOneInnocent() {
        assertEquals(2, IntrusDraw.count(settings(IntrusMode.FIXED, 9, 0.15), 3));
        assertEquals(1, IntrusDraw.count(settings(IntrusMode.FIXED, 1, 0.15), 2));
    }

    @Test
    void aSoloDebugGameMakesThePlayerTheIntrus() {
        assertEquals(1, IntrusDraw.count(settings(IntrusMode.FIXED, 1, 0.15), 1));
        assertEquals(0, IntrusDraw.count(settings(IntrusMode.FIXED, 1, 0.15), 0));
    }

    @Test
    void drawPicksDistinctCandidatesOnly() {
        List<String> candidates = List.of("a", "b", "c", "d", "e");
        for (int seed = 0; seed < 50; seed++) {
            Set<String> drawn = IntrusDraw.draw(new Random(seed), candidates, 3);
            assertEquals(3, drawn.size());
            assertTrue(candidates.containsAll(drawn));
        }
    }

    @Test
    void drawNeverReturnsMoreThanTheCandidates() {
        assertEquals(2, IntrusDraw.draw(new Random(1), List.of("a", "b"), 5).size());
        assertTrue(IntrusDraw.draw(new Random(1), List.<String>of(), 1).isEmpty());
    }

    @Test
    void everyCandidateCanBeDrawn() {
        List<String> candidates = List.of("a", "b", "c", "d");
        Set<String> seen = new HashSet<>();
        // Un seul générateur pour tous les tirages : des graines consécutives donnent des premiers tirages corrélés.
        Random random = new Random(1234);
        for (int i = 0; i < 400; i++) {
            seen.addAll(IntrusDraw.draw(random, candidates, 1));
        }
        assertEquals(Set.copyOf(candidates), seen);
    }

    @Test
    void drawIsDeterministicForASeed() {
        List<String> candidates = List.of("a", "b", "c", "d", "e", "f");
        assertEquals(
                IntrusDraw.draw(new Random(42), candidates, 2), IntrusDraw.draw(new Random(42), candidates, 2));
    }
}
