package com.intrus.minigame;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.minigame.trouvebloc.TrouveBlocLayout;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TrouveBlocLayoutTest {

    private static final String G = ArenaDefinitions.TROUVE_BLOC;
    private Arenas arenas;

    @BeforeEach
    void setUp(@TempDir Path tmp) {
        arenas = new Arenas(tmp.resolve("arenes").toFile());
    }

    /** Un point debout sur le bloc (x, y, z). */
    private static Spot on(double x, int y, double z) {
        return new Spot("world", x + 0.5, y + 1, z + 0.5, 0f, 0f);
    }

    private void row(int r, Spot first, Spot last) {
        assertTrue(arenas.place(G, ArenaDefinitions.rowStart(r), first).ok());
        assertTrue(arenas.place(G, ArenaDefinitions.rowEnd(r), last).ok());
        assertTrue(arenas.place(G, ArenaDefinitions.rowPlace(r), new Spot("world", 0.5, 64, 10.5, 180f, 0f)).ok());
    }

    @Test
    void aRowRunsFromTheFirstToTheLastBlockInEitherDirection() {
        var along = TrouveBlocLayout.blocks(on(0, 63, 0), on(14, 63, 0)).orElseThrow();
        assertEquals(15, along.size());
        assertEquals(new TrouveBlocLayout.Pos(0, 63, 0), along.get(0));
        assertEquals(new TrouveBlocLayout.Pos(14, 63, 0), along.get(14));
        var back = TrouveBlocLayout.blocks(on(0, 63, 5), on(0, 63, 1)).orElseThrow();
        assertEquals(5, back.size());
        assertEquals(new TrouveBlocLayout.Pos(0, 63, 4), back.get(1));
    }

    @Test
    void theBlocksInPlayAreThoseOfTheCenterWithAnAirBlockBetweenThem() {
        assertEquals(2, TrouveBlocLayout.stride(15, 4));
        assertEquals(4, TrouveBlocLayout.centerOffset(15, 4), "4 sur 15 : positions 4, 6, 8, 10 (à partir de 0)");
        assertEquals(5, TrouveBlocLayout.centerOffset(15, 3), "3 sur 15 : positions 5, 7, 9");
        assertEquals(3, TrouveBlocLayout.centerOffset(15, 5), "5 sur 15 : positions 3, 5, 7, 9, 11");
        assertEquals(1, TrouveBlocLayout.centerOffset(10, 4));
    }

    @Test
    void whenTheRowIsTooShortTheBlocksTouch() {
        assertEquals(1, TrouveBlocLayout.stride(15, 15));
        assertEquals(1, TrouveBlocLayout.stride(10, 6));
        assertEquals(0, TrouveBlocLayout.centerOffset(15, 15));
        assertEquals(0, TrouveBlocLayout.centerOffset(4, 6), "jamais de décalage négatif");
        assertEquals(2, TrouveBlocLayout.stride(15, 8));
        assertEquals(0, TrouveBlocLayout.centerOffset(15, 8));
    }

    @Test
    void aRowIsCappedAtFifteenBlocks() {
        assertEquals(15, TrouveBlocLayout.blocks(on(0, 63, 0), on(30, 63, 0)).orElseThrow().size());
    }

    @Test
    void crookedOrDegenerateRowsAreRefused() {
        assertTrue(TrouveBlocLayout.blocks(on(0, 63, 0), on(5, 63, 3)).isEmpty(), "en diagonale");
        assertTrue(TrouveBlocLayout.blocks(on(0, 63, 0), on(5, 64, 0)).isEmpty(), "pas à la même hauteur");
        assertTrue(TrouveBlocLayout.blocks(on(2, 63, 2), on(2, 63, 2)).isEmpty(), "un seul bloc");
        assertTrue(TrouveBlocLayout.blocks(on(0, 63, 0), new Spot("autre", 5.5, 64, 0.5, 0f, 0f)).isEmpty(), "deux mondes");
    }

    @Test
    void onlyCompleteRowsFromTheFirstOnAreUsed() {
        row(1, on(0, 63, 0), on(14, 63, 0));
        row(2, on(0, 63, 2), on(14, 63, 2));
        assertEquals(2, TrouveBlocLayout.rows(arenas).size());
        row(4, on(0, 63, 6), on(14, 63, 6));
        assertEquals(2, TrouveBlocLayout.rows(arenas).size(), "la rangée 3 manque : on s'arrête avant la 4");
    }

    @Test
    void theArenaNeedsThreeRowsAndFifteenSpawnsAndRowsFourAndFiveAreOptional() {
        for (int i = 0; i < 15; i++) {
            arenas.place(G, ArenaDefinitions.SPAWN, new Spot("world", i + 0.5, 64, 20.5, 0f, 0f));
        }
        arenas.place(G, ArenaDefinitions.SPECTATEUR, new Spot("world", 0.5, 64, 30.5, 0f, 0f));
        row(1, on(0, 63, 0), on(14, 63, 0));
        row(2, on(0, 63, 2), on(14, 63, 2));
        assertFalse(arenas.isComplete(G), "trois rangées obligatoires");
        row(3, on(0, 63, 4), on(14, 63, 4));
        assertTrue(arenas.isComplete(G));
        arenas.place(G, ArenaDefinitions.rowStart(4), on(0, 63, 6));
        assertFalse(arenas.isComplete(G), "une rangée 4 à moitié posée est signalée");
        assertTrue(arenas.problems(G).get(0).contains("Rangée 4"));
    }

    @Test
    void aCrookedRequiredRowBlocksTheArenaAndIsExplained() {
        for (int i = 0; i < 15; i++) {
            arenas.place(G, ArenaDefinitions.SPAWN, new Spot("world", i + 0.5, 64, 20.5, 0f, 0f));
        }
        arenas.place(G, ArenaDefinitions.SPECTATEUR, new Spot("world", 0.5, 64, 30.5, 0f, 0f));
        row(1, on(0, 63, 0), on(14, 63, 0));
        row(2, on(0, 63, 2), on(14, 63, 2));
        row(3, on(0, 63, 4), on(10, 63, 9));
        assertFalse(arenas.isComplete(G));
        assertTrue(arenas.problems(G).get(0).contains("ligne droite"));
    }
}
