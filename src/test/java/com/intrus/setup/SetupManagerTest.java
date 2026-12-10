package com.intrus.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SetupManagerTest {

    /** Une vue qui note ce qu'on lui demande. */
    private static final class RecordingView implements SetupManager.View {
        final List<String> calls = new ArrayList<>();

        @Override
        public void open(UUID admin, SetupSession session) {
            calls.add("open:" + session.gameId());
        }

        @Override
        public void refresh(UUID admin, SetupSession session) {
            calls.add("refresh:" + session.gameId());
        }

        @Override
        public void close(UUID admin) {
            calls.add("close");
        }
    }

    private Arenas arenas;
    private RecordingView view;
    private SetupManager manager;
    private final UUID admin = UUID.randomUUID();

    private static Spot at(double x) {
        return new Spot("world", x, 64, 0.5, 0f, 0f);
    }

    @BeforeEach
    void setUp(@TempDir Path tmp) {
        File dir = tmp.resolve("arenes").toFile();
        arenas = new Arenas(dir);
        view = new RecordingView();
        manager = new SetupManager(arenas, id -> id.equals("test-a"), view);
    }

    @Test
    void entersAndLeavesTheSetupOfAKnownGame() {
        assertTrue(manager.enter(admin, "test-a").ok());
        assertTrue(manager.inSetup(admin));
        assertEquals(List.of("open:test-a"), view.calls);
        assertTrue(manager.leave(admin).ok());
        assertFalse(manager.inSetup(admin));
        assertEquals(List.of("open:test-a", "close"), view.calls);
    }

    @Test
    void theCouncilRoomIsAlwaysKnownButAnUnknownGameIsRefused() {
        assertTrue(manager.enter(admin, ArenaDefinitions.COMMUN).ok());
        manager.leave(admin);
        Arenas.Result unknown = manager.enter(admin, "nimporte-quoi");
        assertFalse(unknown.ok());
        assertTrue(unknown.message().contains("nimporte-quoi"));
        assertFalse(manager.inSetup(admin));
    }

    @Test
    void enteringAnotherGameWhileInSetupOnlyRefreshesTheView() {
        manager.enter(admin, "test-a");
        manager.enter(admin, ArenaDefinitions.COMMUN);
        assertEquals(List.of("open:test-a", "refresh:commun"), view.calls);
    }

    @Test
    void rightClickPlacesAPointOfTheSelectedTypeAndLeftClickRemovesTheNearest() {
        manager.enter(admin, "test-a");
        assertTrue(manager.place(admin, at(1)).ok());
        assertTrue(manager.place(admin, at(5)).ok());
        assertEquals(2, arenas.count("test-a", ArenaDefinitions.SPAWN));
        assertTrue(manager.removeNearest(admin, at(4.5)).ok());
        assertEquals(List.of(at(1)), arenas.spots("test-a", ArenaDefinitions.SPAWN));
    }

    @Test
    void cyclingTheTypeChangesWhereTheNextPointGoes() {
        manager.enter(admin, "test-a");
        Arenas.Result next = manager.cycleType(admin, 1);
        assertTrue(next.message().contains("Point spectateur"), next.message());
        manager.place(admin, at(2));
        assertEquals(1, arenas.count("test-a", ArenaDefinitions.SPECTATEUR));
        assertEquals(0, arenas.count("test-a", ArenaDefinitions.SPAWN));
        manager.cycleType(admin, -1);
        manager.place(admin, at(3));
        assertEquals(1, arenas.count("test-a", ArenaDefinitions.SPAWN));
    }

    @Test
    void everyChangeRedrawsTheView() {
        manager.enter(admin, "test-a");
        manager.place(admin, at(1));
        manager.removeNearest(admin, at(1));
        manager.cycleType(admin, 1);
        assertEquals(List.of("open:test-a", "refresh:test-a", "refresh:test-a", "refresh:test-a"), view.calls);
    }

    @Test
    void actionsOutsideTheSetupAreRefused() {
        assertFalse(manager.place(admin, at(1)).ok());
        assertFalse(manager.removeNearest(admin, at(1)).ok());
        assertFalse(manager.cycleType(admin, 1).ok());
        assertFalse(manager.status(admin).ok());
        assertFalse(manager.leave(admin).ok());
        assertTrue(view.calls.isEmpty());
    }

    @Test
    void statusSaysWhatIsStillMissing() {
        manager.enter(admin, "test-a");
        Arenas.Result status = manager.status(admin);
        assertFalse(status.ok());
        assertTrue(status.message().contains("0/" + ArenaDefinitions.MAX_PLAYERS), status.message());
    }

    @Test
    void enteringListsEachPointTypeOnItsOwnLine() {
        String message = manager.enter(admin, "test-a").message();
        assertTrue(message.startsWith("Mode setup : "), message);
        assertTrue(message.contains("\n• Spawn joueur 0/" + ArenaDefinitions.MAX_PLAYERS), message);
        assertTrue(message.lines().count() >= 4, message);
    }

    @Test
    void progressShowsTheSelectedTypeAndTheCount() {
        SetupSession session = new SetupSession("test-a", arenas);
        session.place(at(1));
        assertTrue(session.progress().contains("Spawn joueur : 1/" + ArenaDefinitions.MAX_PLAYERS), session.progress());
        session.cycle(1);
        assertTrue(session.progress().contains("Point spectateur : 0/1"), session.progress());
        assertEquals(1, session.markers().size());
    }

    @Test
    void disconnectingLeavesTheSetupAndGivesTheInventoryBack() {
        manager.enter(admin, "test-a");
        manager.forget(admin);
        assertFalse(manager.inSetup(admin));
        assertEquals("close", view.calls.get(view.calls.size() - 1));
        manager.forget(admin); // déjà sorti : rien de plus
        assertEquals(2, view.calls.size());
    }

    @Test
    void closingEverythingGivesEveryInventoryBack() {
        UUID other = UUID.randomUUID();
        manager.enter(admin, "test-a");
        manager.enter(other, ArenaDefinitions.COMMUN);
        manager.closeAll();
        assertFalse(manager.inSetup(admin));
        assertFalse(manager.inSetup(other));
        assertEquals(2, view.calls.stream().filter("close"::equals).count());
    }
}
