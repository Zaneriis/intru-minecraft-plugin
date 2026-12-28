package com.intrus.minigame.couloir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.minigame.bonbloc.Region;
import java.io.File;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CouloirLayoutTest {

    @TempDir
    File dir;

    private static Spot spot(double x, double y, double z) {
        return new Spot("world", x, y, z, 0f, 0f);
    }

    @Test
    void decorCornersAreOptionalAndNeverBlockTheArena() {
        assertTrue(ArenaDefinitions.type(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDecor(4)).orElseThrow().optional());
        assertTrue(ArenaDefinitions.type(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDecor(1)).orElseThrow().optional());
        assertEquals(2, ArenaDefinitions.type(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDecor(4)).orElseThrow().needed());
    }

    @Test
    void aLoneDecorCornerIsReportedAndTwoGiveAVolumeTallEnoughForTheWalls() {
        Arenas arenas = new Arenas(dir);
        String id = ArenaDefinitions.couloirDecor(4);
        assertTrue(CouloirLayout.decor(arenas, 4).isEmpty());
        arenas.place(ArenaDefinitions.COULOIR, id, spot(500.5, -50, 535.5));
        assertTrue(CouloirLayout.issues(arenas).isEmpty(), "un décor mal posé ne bloque jamais l'arène");
        assertTrue(CouloirLayout.warnings(arenas).stream().anyMatch(i -> i.contains("Rangée 4") && i.contains("un seul coin de décor")));
        assertTrue(arenas.line(ArenaDefinitions.COULOIR).detail().contains("un seul coin de décor"));
        assertTrue(CouloirLayout.decor(arenas, 4).isEmpty());
        arenas.place(ArenaDefinitions.COULOIR, id, spot(506.5, -46, 535.5));
        assertTrue(CouloirLayout.warnings(arenas).isEmpty());
        Optional<Region> decor = CouloirLayout.decor(arenas, 4);
        assertTrue(decor.isPresent());
        assertEquals(-51, decor.get().minY());
        assertEquals(-47, decor.get().maxY());
        assertEquals(7, decor.get().sizeX());
        assertEquals(1, decor.get().sizeZ());
    }

    @Test
    void arrivalCornersAtDifferentHeightsDoNotBlockTheArena() {
        Arenas arenas = new Arenas(dir);
        arenas.place(ArenaDefinitions.COULOIR, ArenaDefinitions.COULOIR_ARRIVEE, spot(500.5, -50, 535.5));
        assertTrue(CouloirLayout.issues(arenas).stream().anyMatch(i -> i.contains("un seul coin")));
        arenas.place(ArenaDefinitions.COULOIR, ArenaDefinitions.COULOIR_ARRIVEE, spot(506.5, -46, 540.5));
        assertTrue(CouloirLayout.issues(arenas).isEmpty(), "une zone en pente reste jouable : on court jusqu'à elle");
        assertTrue(CouloirLayout.arrivalReady(arenas));
    }

    @Test
    void decorsOfDifferentRowsAreKeptApart() {
        Arenas arenas = new Arenas(dir);
        arenas.place(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDecor(5), spot(10.5, -50, 10.5));
        arenas.place(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDecor(5), spot(12.5, -50, 10.5));
        assertTrue(CouloirLayout.decor(arenas, 5).isPresent());
        assertTrue(CouloirLayout.decor(arenas, 4).isEmpty());
    }

    @Test
    void aDoorIsAZoneMadeOfTwoCornersAndTheRowNeedsThreeOfThem() {
        Arenas arenas = new Arenas(dir);
        String first = ArenaDefinitions.couloirDoor(1, 1);
        assertEquals(2, ArenaDefinitions.type(ArenaDefinitions.COULOIR, first).orElseThrow().needed());
        arenas.place(ArenaDefinitions.COULOIR, first, spot(10.5, -50, 10.5));
        assertTrue(CouloirLayout.issues(arenas).stream().anyMatch(i -> i.contains("Rangée 1") && i.contains("porte 1") && i.contains("un seul coin")));
        arenas.place(ArenaDefinitions.COULOIR, first, spot(11.5, -48, 10.5));
        Optional<Region> door = CouloirLayout.door(arenas, 1, 1);
        assertTrue(door.isPresent());
        assertEquals(2, door.get().sizeX());
        assertEquals(3, door.get().sizeY());
        assertEquals(1, door.get().sizeZ());
        assertTrue(CouloirLayout.issues(arenas).stream().anyMatch(i -> i.contains("1/3 portes")));
        assertEquals(1, CouloirLayout.doors(arenas, 1).size());
    }

    @Test
    void overlappingDoorsOfTheSameRowAreRefused() {
        Arenas arenas = new Arenas(dir);
        for (int d = 1; d <= 2; d++) {
            arenas.place(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDoor(2, d), spot(10.5 + d, -50, 10.5));
            arenas.place(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDoor(2, d), spot(11.5 + d, -48, 10.5));
        }
        assertTrue(CouloirLayout.issues(arenas).stream().anyMatch(i -> i.contains("Rangée 2") && i.contains("chevauchent")));
    }

    @Test
    void oldSinglePointDoorsAreReportedSoTheyGetPlacedAgain() throws java.io.IOException {
        com.intrus.arena.ArenaData old = new com.intrus.arena.ArenaData();
        old.add(ArenaDefinitions.couloirLegacyDoor(1), spot(10.5, -50, 10.5));
        com.intrus.arena.ArenaStore.save(dir, ArenaDefinitions.COULOIR, old);
        Arenas arenas = new Arenas(dir);
        assertTrue(CouloirLayout.issues(arenas).stream().anyMatch(i -> i.contains("Rangée 1") && i.contains("anciennes portes")));
    }
}
