package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.Sounds;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.couloir.CouloirField;
import com.intrus.minigame.couloir.CouloirGame;
import com.intrus.minigame.couloir.CouloirRules;
import com.intrus.minigame.couloir.CouloirRules.Animation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CouloirGameTest {

    /** Monde simulé : le test dit qui franchit quelle porte et qui tombe ; il note ce qu'on lui demande. */
    private static final class FakeField implements CouloirField {
        int rows = 10;
        int usable = 10;
        final Map<UUID, Integer> standingAt = new HashMap<>();
        final Set<UUID> toFall = new HashSet<>();
        final List<Integer> cracked = new ArrayList<>();
        final List<Integer> collapsed = new ArrayList<>();
        final Map<UUID, List<String>> reveals = new LinkedHashMap<>();
        final Map<UUID, Animation> eliminations = new LinkedHashMap<>();
        final List<UUID> endedEliminations = new ArrayList<>();
        final List<UUID> arrived = new ArrayList<>();
        final List<UUID> spectated = new ArrayList<>();
        final List<UUID> released = new ArrayList<>();
        int cleanups;
        int setupRows = -1;

        @Override
        public int availableRows() {
            return rows;
        }

        @Override
        public void prepare(List<UUID> players) {}

        @Override
        public int setup(int wanted) {
            setupRows = wanted;
            return Math.min(wanted, usable);
        }

        @Override
        public int doorAt(UUID player, int row) {
            Integer door = standingAt.remove(player); // la porte n'est franchie qu'une fois
            return door == null ? -1 : door;
        }

        @Override
        public Set<UUID> fallen(Collection<UUID> alive) {
            Set<UUID> out = new HashSet<>();
            for (UUID id : alive) {
                if (toFall.remove(id)) {
                    out.add(id);
                }
            }
            return out;
        }

        @Override
        public void crack(int section) {
            cracked.add(section);
        }

        @Override
        public void collapse(int section) {
            collapsed.add(section);
        }

        @Override
        public void reveal(UUID intrus, int row, int door, boolean good) {
            reveals.computeIfAbsent(intrus, k -> new ArrayList<>()).add(row + ":" + door + ":" + good);
        }

        @Override
        public void unreveal(UUID intrus) {
            reveals.computeIfAbsent(intrus, k -> new ArrayList<>()).add("off");
        }

        @Override
        public void startElimination(UUID player, Animation animation) {
            eliminations.put(player, animation);
        }

        @Override
        public void endElimination(UUID player) {
            endedEliminations.add(player);
        }

        final Map<UUID, Boolean> runs = new LinkedHashMap<>();
        final Set<UUID> inArrival = new HashSet<>();

        @Override
        public void startRun(UUID player, boolean fast) {
            runs.put(player, fast);
        }

        @Override
        public boolean inArrival(UUID player) {
            return inArrival.contains(player);
        }

        @Override
        public void arrive(UUID player) {
            arrived.add(player);
        }

        @Override
        public void spectate(UUID player) {
            spectated.add(player);
        }

        @Override
        public void release(UUID player) {
            released.add(player);
        }

        @Override
        public void cleanup() {
            cleanups++;
        }
    }

    private FakeEnvironment env;
    private ManualTicker ticker;
    private RecordingDisplay display;
    private FakeField field;
    private UUID alice;
    private UUID bob;
    private UUID carol;
    private List<List<UUID>> result;
    private int finishes;
    private int musicStops;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        display = new RecordingDisplay();
        field = new FakeField();
        alice = env.join("Alice");
        bob = env.join("Bob");
        carol = env.join("Carol");
    }

    private MiniGameContext context(Set<UUID> intrus, List<UUID> participants) {
        return new MiniGameContext() {
            @Override
            public List<UUID> participants() {
                return participants;
            }

            @Override
            public Set<UUID> intrus() {
                return intrus;
            }

            @Override
            public GameEnvironment environment() {
                return env;
            }

            @Override
            public Ticker ticker() {
                return ticker;
            }

            @Override
            public void stopMusic() {
                musicStops++;
            }

            @Override
            public void finish(List<List<UUID>> rankingGroups) {
                finishes++;
                result = rankingGroups;
            }
        };
    }

    private CouloirGame start(Set<UUID> intrus) {
        CouloirGame game = new CouloirGame(field, display, new Random(1));
        game.start(context(intrus, List.of(alice, bob, carol)));
        return game;
    }

    private int bad(CouloirGame game, int row) {
        return (game.goodDoorOf(row) + 1) % 3;
    }

    // ------------------------------------------------------------------ règles

    @Test
    void rowsFollowThePlayersWithinTheBoundsAndWhatIsPlaced() {
        assertEquals(3, CouloirRules.rows(3, 10));
        assertEquals(3, CouloirRules.rows(4, 10));
        assertEquals(5, CouloirRules.rows(8, 10));
        assertEquals(8, CouloirRules.rows(12, 10));
        assertEquals(9, CouloirRules.rows(15, 10));
        assertEquals(10, CouloirRules.rows(40, 10));
        assertEquals(5, CouloirRules.rows(15, 5));
        assertEquals(0, CouloirRules.rows(4, 0));
    }

    @Test
    void ordinalsAreWrittenInFrench() {
        assertEquals("1er", CouloirRules.ordinal(1));
        assertEquals("2e", CouloirRules.ordinal(2));
        assertEquals("10e", CouloirRules.ordinal(10));
    }

    @Test
    void everyAnimationIsDrawnBeforeAnyIsRepeated() {
        List<List<Animation>> drawn = CouloirRules.drawAnimations(3, new Random(5));
        assertEquals(3, drawn.size());
        Set<Animation> seen = EnumSet.noneOf(Animation.class);
        drawn.forEach(row -> {
            assertEquals(3, row.size());
            seen.addAll(row);
        });
        assertEquals(EnumSet.allOf(Animation.class), seen, "9 portes, 9 événements différents");
    }

    // ------------------------------------------------------------------ déroulé

    @Test
    void theGameAsksForTheRightNumberOfRowsAndAnnouncesTheStart() {
        field.rows = 10;
        start(Set.of());
        assertEquals(3, field.setupRows);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Choisis ta porte") && t.subtitle().equals("Rangée 1/3")));
        assertTrue(display.countdowns.stream().anyMatch(c -> c.contains("Le sol s'effondre dans 20 s")), display.countdowns.toString());
    }

    @Test
    void theFloorCracksThenCollapsesSectionBySectionAndTheBossBarFollows() {
        start(Set.of());
        ticker.advance(CouloirRules.collapseAt(0) - CouloirRules.CRACK_TICKS - 2);
        assertTrue(field.cracked.isEmpty());
        ticker.advance(2);
        assertEquals(List.of(0), field.cracked, "les fissures commencent 2 s avant");
        ticker.advance(CouloirRules.CRACK_TICKS);
        assertEquals(List.of(0), field.collapsed);
        assertEquals(4, field.cracked.size());
        assertTrue(display.countdowns.stream().anyMatch(c -> c.contains("Effondrement : section 2/3")), display.countdowns.toString());
        ticker.advance(CouloirRules.SECTION_INTERVAL_TICKS);
        assertEquals(List.of(0, 1), field.collapsed);
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.COULOIR_COLLAPSE)));
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.COULOIR_CRACK)));
    }

    @Test
    void aGoodDoorAdvancesAndFinishingTheLastRowArrives() {
        CouloirGame game = start(Set.of());
        for (int row = 1; row <= 3; row++) {
            field.standingAt.put(alice, game.goodDoorOf(row));
            ticker.advance(2);
        }
        assertEquals(Map.of(alice, true), field.runs, "3 rangées : il court avec speed 2");
        assertTrue(field.arrived.isEmpty(), "il doit encore rejoindre la zone");
        field.inArrival.add(alice);
        ticker.advance(2);
        assertEquals(List.of(alice), field.arrived);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Arrivé !") && t.subtitle().equals("1er") && t.to().contains(alice)));
        assertTrue(env.said("Alice a traversé le couloir (1er)"));
        assertEquals(3, display.sounds.stream().filter(s -> s.key().equals(Sounds.COULOIR_GOOD)).count());
        assertEquals(0, finishes, "Bob et Carol sont encore en jeu");
    }

    @Test
    void aBadDoorPlaysTheEventThenTurnsThePlayerIntoASpectator() {
        CouloirGame game = start(Set.of());
        ticker.advance(2);
        field.standingAt.put(bob, bad(game, 1));
        ticker.advance(2);
        Animation animation = field.eliminations.get(bob);
        assertNotNull(animation);
        assertFalse(display.titles.stream().anyMatch(t -> t.title().equals("Éliminé")), "le titre attend la fin de l'animation");
        assertTrue(env.said("Bob a pris la mauvaise porte (rangée 1)"));
        assertFalse(env.spectatorMode.contains(bob), "il reste en jeu pendant l'événement");
        ticker.advance(CouloirRules.ELIMINATION_TICKS);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Éliminé") && t.subtitle().equals(animation.subtitle()) && t.to().equals(Set.of(bob))));
        assertEquals(List.of(bob), field.endedEliminations);
        assertEquals(List.of(bob), field.spectated);
        assertTrue(env.spectatorMode.contains(bob));
    }

    @Test
    void theSameDoorAlwaysPlaysTheSameEvent() {
        CouloirGame game = start(Set.of());
        int door = bad(game, 1);
        field.standingAt.put(alice, door);
        ticker.advance(2);
        field.standingAt.put(bob, door);
        ticker.advance(2);
        assertEquals(field.eliminations.get(alice), field.eliminations.get(bob));
    }

    @Test
    void aFallenPlayerIsAnnouncedAndSentToTheSpectators() {
        start(Set.of());
        field.toFall.add(carol);
        ticker.advance(2);
        assertTrue(env.said("Carol est tombé dans le vide"));
        assertEquals(List.of(carol), field.spectated);
        assertTrue(env.spectatorMode.contains(carol));
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.BONBLOC_FALL) && s.to().equals(Set.of(carol))));
    }

    @Test
    void rankingPutsArrivalsFirstThenTheLastEliminatedAndTiesShareARank() {
        CouloirGame game = start(Set.of());
        ticker.advance(2);
        // Bob et Carol prennent la même mauvaise porte au même instant ; Alice termine ensuite.
        field.standingAt.put(bob, bad(game, 1));
        field.standingAt.put(carol, bad(game, 1));
        ticker.advance(2);
        for (int row = 1; row <= 3; row++) {
            field.standingAt.put(alice, game.goodDoorOf(row));
            ticker.advance(2);
        }
        field.inArrival.add(alice);
        ticker.advance(2);
        ticker.advance(CouloirRules.ELIMINATION_TICKS);
        ticker.advance(CouloirRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(2, result.size());
        assertEquals(List.of(alice), result.get(0));
        assertEquals(Set.of(bob, carol), new HashSet<>(result.get(1)));
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Arrivés :") && t.subtitle().equals("Alice")));
        assertEquals(1, musicStops);
    }

    @Test
    void laterEliminationsRankBetterThanEarlierOnes() {
        CouloirGame game = start(Set.of());
        field.standingAt.put(alice, bad(game, 1));
        ticker.advance(2);
        ticker.advance(10);
        field.standingAt.put(bob, bad(game, 1));
        ticker.advance(2);
        ticker.advance(10);
        field.toFall.add(carol);
        ticker.advance(2);
        ticker.advance(CouloirRules.ELIMINATION_TICKS + CouloirRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(carol), List.of(bob), List.of(alice)), result);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Personne n'est arrivé")));
    }

    @Test
    void theGameWaitsForTheLastEventBeforeEnding() {
        CouloirGame game = start(Set.of());
        field.toFall.add(alice);
        field.toFall.add(carol);
        ticker.advance(2);
        field.standingAt.put(bob, bad(game, 1));
        ticker.advance(2);
        ticker.advance(CouloirRules.ELIMINATION_TICKS - 10);
        assertEquals(0, finishes);
        ticker.advance(10 + CouloirRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
    }

    @Test
    void ifNobodyMovesTheFloorEndsItAndTheMostAdvancedRankFirst() {
        CouloirGame game = start(Set.of());
        field.standingAt.put(alice, game.goodDoorOf(1));
        ticker.advance(2);
        ticker.advance(CouloirRules.collapseAt(2) + CouloirRules.TAIL_TICKS + CouloirRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice), List.of(bob, carol)), result);
        assertEquals(List.of(0, 1, 2), field.collapsed);
    }

    @Test
    void aPlayerWhoLeavesIsReleasedAndRankedWithTheEliminated() {
        CouloirGame game = start(Set.of());
        env.quit(carol);
        ticker.advance(2);
        assertEquals(List.of(carol), field.released);
        field.standingAt.put(alice, bad(game, 1));
        ticker.advance(2);
        field.standingAt.put(bob, bad(game, 1));
        ticker.advance(2);
        ticker.advance(CouloirRules.ELIMINATION_TICKS + CouloirRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(carol, result.get(result.size() - 1).get(0), "le joueur parti est dernier");
    }

    // ------------------------------------------------------------ pouvoir de l'intrus

    @Test
    void theIntrusSeesADoorOfTheRowHeIsOnAndItFollowsHim() {
        CouloirGame game = start(Set.of(bob));
        List<String> seen = field.reveals.get(bob);
        assertNotNull(seen);
        assertTrue(seen.get(seen.size() - 1).startsWith("1:"), seen.toString());
        assertNull(field.reveals.get(alice), "les autres ne voient rien");
        assertTrue(display.actionBars.stream().anyMatch(a -> a.text().startsWith("Ton pouvoir") && a.to().equals(Set.of(bob))));
        field.standingAt.put(bob, game.goodDoorOf(1));
        ticker.advance(2);
        seen = field.reveals.get(bob);
        assertTrue(seen.get(seen.size() - 1).startsWith("2:"), seen.toString());
        assertTrue(seen.contains("off"));
    }

    @Test
    void theRevealedDoorIsGoodAboutHalfTheTimeAndWhenGoodItIsTheRightOne() {
        int good = 0;
        int total = 0;
        for (int seed = 0; seed < 60; seed++) {
            FakeField f = new FakeField();
            CouloirGame g = new CouloirGame(f, new RecordingDisplay(), new Random(seed));
            g.start(context(Set.of(bob), List.of(alice, bob, carol)));
            String[] parts = f.reveals.get(bob).get(f.reveals.get(bob).size() - 1).split(":");
            int door = Integer.parseInt(parts[1]);
            boolean isGood = Boolean.parseBoolean(parts[2]);
            assertEquals(isGood, door == g.goodDoorOf(1));
            total++;
            good += isGood ? 1 : 0;
            g.stop();
        }
        assertTrue(good > 15 && good < 45, "environ une fois sur deux : " + good + "/" + total);
    }

    // ----------------------------------------------------------------- cas limites

    @Test
    void withoutAnyRowTheGameIsCancelledAndEveryoneTies() {
        field.rows = 0;
        start(Set.of());
        assertEquals(1, finishes);
        assertEquals(1, result.size());
        assertEquals(3, result.get(0).size());
        assertTrue(env.said("épreuve est annulée"));
    }

    @Test
    void ifTheWorldCannotBeReadTheGameIsCancelled() {
        field.usable = 0;
        start(Set.of());
        assertEquals(1, finishes);
        assertTrue(env.said("épreuve est annulée"));
    }

    @Test
    void stopIsIdempotentRestoresSpectatorsAndCleansTheField() {
        CouloirGame game = start(Set.of());
        field.toFall.add(alice);
        ticker.advance(2);
        assertTrue(env.spectatorMode.contains(alice));
        game.stop();
        game.stop();
        assertFalse(env.spectatorMode.contains(alice));
        assertTrue(field.cleanups >= 1);
        ticker.advance(10_000);
        assertEquals(0, finishes, "stop ne rend jamais le classement");
    }

    @Test
    void stopBeforeStartIsHarmless() {
        CouloirGame game = new CouloirGame(field, display, new Random(1));
        game.stop();
        game.stop();
        assertEquals(0, finishes);
    }
}
