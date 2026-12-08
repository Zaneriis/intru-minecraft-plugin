package com.intrus.score;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PlacementTest {

    @Test
    void fourPlayersGive40_30_20_10() {
        assertEquals(40, Placement.points(1, 4, 10));
        assertEquals(30, Placement.points(2, 4, 10));
        assertEquals(20, Placement.points(3, 4, 10));
        assertEquals(10, Placement.points(4, 4, 10));
    }

    @Test
    void fifteenPlayersGive150ToFirstAnd10ToLast() {
        assertEquals(150, Placement.points(1, 15, 10));
        assertEquals(10, Placement.points(15, 15, 10));
    }

    @Test
    void rankOutOfRangeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> Placement.points(0, 4, 10));
        assertThrows(IllegalArgumentException.class, () -> Placement.points(5, 4, 10));
    }

    @Test
    void tiedFirstPlacesSkipTheNextRank() {
        List<List<String>> groups = List.of(List.of("a", "b"), List.of("c"), List.of("d"));
        assertEquals(Map.of("a", 1, "b", 1, "c", 3, "d", 4), Placement.ranks(groups));
        assertEquals(Map.of("a", 40, "b", 40, "c", 20, "d", 10), Placement.pointsFor(groups, 10));
    }

    @Test
    void everyoneTiedShareTheBestPlace() {
        List<List<String>> groups = List.of(List.of("a", "b", "c"));
        assertEquals(Map.of("a", 30, "b", 30, "c", 30), Placement.pointsFor(groups, 10));
    }

    @Test
    void noTiesKeepsTheOrder() {
        assertEquals(Map.of("x", 30, "y", 20, "z", 10), Placement.pointsFor(Placement.noTies(List.of("x", "y", "z")), 10));
    }

    @Test
    void playerInTwoGroupsIsRejected() {
        assertThrows(
                IllegalArgumentException.class, () -> Placement.ranks(List.of(List.of("a"), List.of("a"))));
    }
}
