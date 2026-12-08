package com.intrus.roster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RosterTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();

    @Test
    void everyoneIsAPlayerByDefault() {
        Roster roster = new Roster(Set.of(), s -> {});
        assertEquals(List.of(a, b, c), roster.players(List.of(a, b, c)));
        assertTrue(roster.watchers(List.of(a, b, c)).isEmpty());
    }

    @Test
    void spectatorsAreExcludedFromPlayers() {
        Roster roster = new Roster(Set.of(b), s -> {});
        assertEquals(List.of(a, c), roster.players(List.of(a, b, c)));
        assertEquals(List.of(b), roster.watchers(List.of(a, b, c)));
    }

    @Test
    void offlineSpectatorsKeepTheirStatus() {
        Roster roster = new Roster(Set.of(b), s -> {});
        assertEquals(List.of(a), roster.players(List.of(a)));
        assertTrue(roster.isSpectator(b));
    }

    @Test
    void changesAreSavedOnlyWhenSomethingChanges() {
        List<Set<UUID>> saved = new ArrayList<>();
        Roster roster = new Roster(Set.of(), saved::add);
        assertTrue(roster.setSpectator(a, true));
        assertFalse(roster.setSpectator(a, true));
        assertFalse(roster.setSpectator(b, false));
        assertTrue(roster.setSpectator(a, false));
        assertEquals(List.of(Set.of(a), Set.<UUID>of()), saved);
    }

    @Test
    void storageRoundTrips(@TempDir Path dir) throws IOException {
        File file = dir.resolve("sous/dossier/spectateurs.yml").toFile();
        assertTrue(RosterStorage.load(file).isEmpty());
        RosterStorage.save(file, Set.of(a, b));
        assertEquals(Set.of(a, b), RosterStorage.load(file));
        RosterStorage.save(file, Set.of());
        assertTrue(RosterStorage.load(file).isEmpty());
    }

    @Test
    void storageIgnoresInvalidLines(@TempDir Path dir) throws IOException {
        File file = dir.resolve("spectateurs.yml").toFile();
        Files.writeString(file.toPath(), "spectateurs:\n  - pas-un-uuid\n  - " + a + "\n");
        assertEquals(Set.of(a), RosterStorage.load(file));
    }
}
