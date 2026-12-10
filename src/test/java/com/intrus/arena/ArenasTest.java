package com.intrus.arena;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArenasTest {

    private File dir;
    private Arenas arenas;

    @BeforeEach
    void setUp(@TempDir Path tmp) {
        dir = tmp.resolve("arenes").toFile();
        arenas = new Arenas(dir);
    }

    private static Spot at(double x) {
        return new Spot("world", x, 64, 0.5, 90f, 10f);
    }

    @Test
    void pointsAreSavedAndReloadedByANewInstance() {
        assertTrue(arenas.place("commun", ArenaDefinitions.CONSEIL_SPAWN, at(1)).ok());
        assertTrue(arenas.place("commun", ArenaDefinitions.CONSEIL_PLACE, at(2)).ok());
        assertTrue(arenas.place("commun", ArenaDefinitions.CONSEIL_PLACE, at(3)).ok());
        assertTrue(ArenaStore.file(dir, "commun").isFile());

        Arenas reloaded = new Arenas(dir);
        assertEquals(1, reloaded.count("commun", ArenaDefinitions.CONSEIL_SPAWN));
        assertEquals(List.of(at(2), at(3)), reloaded.spots("commun", ArenaDefinitions.CONSEIL_PLACE));
        assertEquals(90f, reloaded.first("commun", ArenaDefinitions.CONSEIL_SPAWN).orElseThrow().yaw());
    }

    @Test
    void oneFilePerGame() {
        arenas.place("commun", ArenaDefinitions.CONSEIL_SPAWN, at(1));
        arenas.place("infection", ArenaDefinitions.SPAWN, at(1));
        assertTrue(ArenaStore.file(dir, "commun").isFile());
        assertTrue(ArenaStore.file(dir, "infection").isFile());
    }

    @Test
    void unknownTypesAreRefusedWithTheListOfValidOnes() {
        Arenas.Result result = arenas.place("commun", "n_importe_quoi", at(1));
        assertFalse(result.ok());
        assertTrue(result.message().contains("conseil_spawn"), result.message());
    }

    @Test
    void theMaximumOfEachTypeIsEnforced() {
        assertTrue(arenas.place("commun", ArenaDefinitions.CONSEIL_SPAWN, at(1)).ok());
        Arenas.Result second = arenas.place("commun", ArenaDefinitions.CONSEIL_SPAWN, at(2));
        assertFalse(second.ok());
        assertEquals(1, arenas.count("commun", ArenaDefinitions.CONSEIL_SPAWN));
    }

    @Test
    void removeTakesTheNearestPointOfThatType() {
        arenas.place("commun", ArenaDefinitions.CONSEIL_PLACE, at(1));
        arenas.place("commun", ArenaDefinitions.CONSEIL_PLACE, at(10));
        assertTrue(arenas.removeNearest("commun", ArenaDefinitions.CONSEIL_PLACE, at(9)).ok());
        assertEquals(List.of(at(1)), arenas.spots("commun", ArenaDefinitions.CONSEIL_PLACE));
        assertFalse(arenas.removeNearest("commun", ArenaDefinitions.CONSEIL_SPAWN, at(1)).ok()); // rien de ce type
        // Et le retrait est enregistré.
        assertEquals(1, new Arenas(dir).count("commun", ArenaDefinitions.CONSEIL_PLACE));
    }

    @Test
    void pointsInAnotherWorldAreNeverTheNearest() {
        arenas.place("commun", ArenaDefinitions.CONSEIL_PLACE, new Spot("nether", 9, 64, 0.5, 0, 0));
        arenas.place("commun", ArenaDefinitions.CONSEIL_PLACE, at(100));
        arenas.removeNearest("commun", ArenaDefinitions.CONSEIL_PLACE, at(9));
        assertEquals("nether", arenas.spots("commun", ArenaDefinitions.CONSEIL_PLACE).get(0).world());
    }

    @Test
    void councilBlocksUntilTheSpawnAndOnePlacePerPlayerAreSet() {
        assertEquals(2, arenas.councilBlockers(3).size());
        arenas.place("commun", ArenaDefinitions.CONSEIL_SPAWN, at(0));
        assertEquals(1, arenas.councilBlockers(3).size());
        for (int i = 0; i < 3; i++) {
            arenas.place("commun", ArenaDefinitions.CONSEIL_PLACE, at(i));
        }
        assertTrue(arenas.councilBlockers(3).isEmpty());
        assertEquals(1, arenas.councilBlockers(4).size()); // une place de moins que de joueurs
    }

    @Test
    void aGameIsCompleteOnlyWhenEveryTypeIsAtItsMaximum() {
        assertFalse(arenas.isComplete("infection"));
        for (int i = 0; i < ArenaDefinitions.MAX_PLAYERS; i++) {
            arenas.place("infection", ArenaDefinitions.SPAWN, at(i));
        }
        assertFalse(arenas.isComplete("infection")); // il manque le point spectateur
        arenas.place("infection", ArenaDefinitions.SPECTATEUR, at(0));
        assertTrue(arenas.isComplete("infection"));
        assertTrue(arenas.line("infection").ok());
    }

    @Test
    void theVerifierLineSaysWhatIsMissingAndWhichCommandFixesIt() {
        arenas.place("infection", ArenaDefinitions.SPAWN, at(1));
        Arenas.Line line = arenas.line("infection");
        assertFalse(line.ok());
        assertTrue(line.detail().contains("Spawn joueur 1/15"), line.detail());
        assertEquals("/intrus point poser infection spawn", line.command());
        assertEquals("Salle du conseil", arenas.line("commun").title());
    }

    @Test
    void aDamagedFileIsIgnoredLineByLine() throws Exception {
        File file = ArenaStore.file(dir, "commun");
        dir.mkdirs();
        java.nio.file.Files.writeString(file.toPath(), """
                points:
                  conseil_place:
                    - {world: world, x: 1.0, y: 64.0, z: 2.0, yaw: 0.0, pitch: 0.0}
                    - {world: world, x: pas_un_nombre, y: 64.0, z: 2.0}
                """);
        assertEquals(1, new Arenas(dir).count("commun", ArenaDefinitions.CONSEIL_PLACE));
    }

    private static Spot spot(double x, double y, double z) {
        return new Spot("world", x, y, z, 0, 0);
    }

    @Test
    void theBonBlocNeedsAnArenaASpawnTheFirstFloorAndTheSpectatorPoint() {
        String g = ArenaDefinitions.BON_BLOC;
        assertFalse(arenas.isComplete(g));
        assertTrue(arenas.place(g, ArenaDefinitions.ARENE_COIN, spot(0, 65, 0)).ok());
        assertTrue(arenas.place(g, ArenaDefinitions.ARENE_COIN, spot(5, 65, 5)).ok());
        assertTrue(arenas.place(g, ArenaDefinitions.BON_BLOC_SPAWN, spot(2.5, 66, 2.5)).ok());
        assertTrue(arenas.place(g, ArenaDefinitions.plancherCorner(1), spot(100, 65, 0)).ok());
        assertTrue(arenas.place(g, ArenaDefinitions.plancherCorner(1), spot(105, 65, 5)).ok());
        assertFalse(arenas.isComplete(g), "le point spectateur manque encore");
        assertTrue(arenas.place(g, ArenaDefinitions.SPECTATEUR, spot(0, 70, 0)).ok());
        // Les planchers suivants sont facultatifs : leurs points manquants ne bloquent rien.
        assertTrue(arenas.isComplete(g));
        assertTrue(arenas.summary(g).contains("(facultatif)"));
        assertEquals("/intrus point poser bon_bloc arene_coin", new Arenas(new File(dir, "vide")).line(g).command());
    }

    @Test
    void aFloorOfAnotherSizeOrOverlappingTheArenaMakesTheBonBlocUnplayable() {
        String g = ArenaDefinitions.BON_BLOC;
        arenas.place(g, ArenaDefinitions.ARENE_COIN, spot(0, 65, 0));
        arenas.place(g, ArenaDefinitions.ARENE_COIN, spot(5, 65, 5));
        arenas.place(g, ArenaDefinitions.BON_BLOC_SPAWN, spot(2.5, 66, 2.5));
        arenas.place(g, ArenaDefinitions.SPECTATEUR, spot(0, 70, 0));
        arenas.place(g, ArenaDefinitions.plancherCorner(1), spot(100, 65, 0));
        arenas.place(g, ArenaDefinitions.plancherCorner(1), spot(105, 65, 5));
        assertTrue(arenas.isComplete(g));
        // Un deuxième plancher plus petit : refusé, et dit pourquoi.
        arenas.place(g, ArenaDefinitions.plancherCorner(2), spot(200, 65, 0));
        arenas.place(g, ArenaDefinitions.plancherCorner(2), spot(203, 65, 3));
        assertFalse(arenas.isComplete(g));
        assertTrue(arenas.problems(g).get(0).contains("Plancher 2"), arenas.problems(g).toString());
        assertTrue(arenas.line(g).detail().contains("⚠ Plancher 2"), arenas.line(g).detail());
        arenas.removeNearest(g, ArenaDefinitions.plancherCorner(2), spot(203, 65, 3));
        arenas.removeNearest(g, ArenaDefinitions.plancherCorner(2), spot(200, 65, 0));
        assertTrue(arenas.isComplete(g));
        // Un plancher posé dans l'arène la recouvrirait.
        arenas.place(g, ArenaDefinitions.plancherCorner(3), spot(1, 65, 1));
        arenas.place(g, ArenaDefinitions.plancherCorner(3), spot(6, 65, 6));
        assertFalse(arenas.isComplete(g));
        assertTrue(arenas.problems(g).get(0).contains("recouvre"), arenas.problems(g).toString());
    }

    @Test
    void aSpawnOutsideTheArenaOrBelowItsFloorMakesTheBonBlocUnplayable() {
        String g = ArenaDefinitions.BON_BLOC;
        arenas.place(g, ArenaDefinitions.ARENE_COIN, spot(0, 65, 0));
        arenas.place(g, ArenaDefinitions.ARENE_COIN, spot(5, 65, 5));
        arenas.place(g, ArenaDefinitions.plancherCorner(1), spot(100, 65, 0));
        arenas.place(g, ArenaDefinitions.plancherCorner(1), spot(105, 65, 5));
        arenas.place(g, ArenaDefinitions.SPECTATEUR, spot(0, 70, 0));
        arenas.place(g, ArenaDefinitions.BON_BLOC_SPAWN, spot(50, 66, 50));
        assertFalse(arenas.isComplete(g));
        assertTrue(arenas.problems(g).get(0).contains("hors de l'arène"), arenas.problems(g).toString());
        arenas.removeNearest(g, ArenaDefinitions.BON_BLOC_SPAWN, spot(50, 66, 50));
        arenas.place(g, ArenaDefinitions.BON_BLOC_SPAWN, spot(2.5, 40, 2.5));
        assertFalse(arenas.isComplete(g));
        assertTrue(arenas.problems(g).get(0).contains("sous le sol"), arenas.problems(g).toString());
        arenas.removeNearest(g, ArenaDefinitions.BON_BLOC_SPAWN, spot(2.5, 40, 2.5));
        arenas.place(g, ArenaDefinitions.BON_BLOC_SPAWN, spot(2.5, 66, 2.5));
        assertTrue(arenas.isComplete(g));
    }
}
