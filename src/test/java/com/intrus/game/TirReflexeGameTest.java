package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.Sounds;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.tirreflexe.TirReflexeField;
import com.intrus.minigame.tirreflexe.TirReflexeGame;
import com.intrus.minigame.tirreflexe.TirReflexeRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TirReflexeGameTest {

    /** Monde simulé : les cibles sortent tout de suite de leur capsule, sauf si le test dit le contraire. */
    private static final class FakeField implements TirReflexeField {
        int slots = 4;
        boolean emergeAtOnce = true;
        final List<Boolean> spawned = new ArrayList<>();
        final List<Integer> traps = new ArrayList<>();
        final List<Integer> discarded = new ArrayList<>();
        final Set<Integer> emerged = new HashSet<>();
        final List<List<UUID>> equipped = new ArrayList<>();
        boolean shooting;
        int cleanups;
        int sparkles;
        Events events;

        @Override
        public int slots() {
            return slots;
        }

        @Override
        public void equip(List<UUID> players) {
            equipped.add(new ArrayList<>(players));
        }

        @Override
        public void setShooting(boolean on) {
            shooting = on;
        }

        @Override
        public void listen(Events events) {
            this.events = events;
        }

        @Override
        public int spawn(int slot, boolean good) {
            spawned.add(good);
            int id = spawned.size();
            if (emergeAtOnce) {
                emerged.add(id);
            }
            return id;
        }

        @Override
        public boolean emerged(int targetId) {
            return emerged.contains(targetId);
        }

        @Override
        public void sparkle(int targetId) {
            sparkles++;
        }

        @Override
        public void openTrap(int targetId) {
            traps.add(targetId);
        }

        @Override
        public void discard(int targetId) {
            discarded.add(targetId);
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
            public void finish(List<List<UUID>> rankingGroups) {
                finishes++;
                result = rankingGroups;
            }
        };
    }

    private TirReflexeGame startAll(Set<UUID> intrus) {
        TirReflexeGame game = new TirReflexeGame(field, display, new Random(3));
        MiniGameContext ctx = context(intrus, List.of(alice, bob, carol));
        game.prepare(ctx);
        game.start(ctx);
        return game;
    }

    @Test
    void rankPointsFollowTheDocumentTable() {
        assertEquals(List.of(10, 1), List.of(TirReflexeRules.rankPoints(1, 2), TirReflexeRules.rankPoints(2, 2)));
        List<Integer> four = new ArrayList<>();
        for (int r = 1; r <= 4; r++) {
            four.add(TirReflexeRules.rankPoints(r, 4));
        }
        assertEquals(List.of(10, 7, 4, 1), four);
        List<Integer> fifteen = new ArrayList<>();
        for (int r = 1; r <= 15; r++) {
            fifteen.add(TirReflexeRules.rankPoints(r, 15));
        }
        assertEquals(List.of(10, 9, 9, 8, 7, 7, 6, 6, 5, 4, 4, 3, 2, 2, 1), fifteen);
        assertEquals(10, TirReflexeRules.rankPoints(1, 1));
    }

    @Test
    void arrivalEquipsEveryoneAndWarnsOnlyTheIntrus() {
        TirReflexeGame game = new TirReflexeGame(field, display, new Random(3));
        game.prepare(context(Set.of(bob), List.of(alice, bob, carol)));
        assertEquals(List.of(List.of(alice, bob, carol)), field.equipped);
        assertFalse(field.shooting, "pas de tir avant le départ");
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().contains("Un son t'avertit")));
        game.stop();
        assertEquals(1, field.cleanups, "arrêt après l'arrivée sans départ : tout est nettoyé");
    }

    @Test
    void shootingOpensAtStartAndTargetsAreTenToTwentyWithAboutThirtyPercentBad() {
        startAll(Set.of());
        assertTrue(field.shooting);
        ticker.advance(20_000);
        int total = field.spawned.size();
        assertTrue(total >= TirReflexeRules.MIN_TARGETS && total <= TirReflexeRules.MAX_TARGETS, "cibles : " + total);
        long bad = field.spawned.stream().filter(good -> !good).count();
        assertEquals(TirReflexeRules.badCount(total), bad);
        assertEquals(total, field.traps.size());
        assertEquals(total, field.discarded.size());
        assertFalse(field.shooting, "plus de tir à la fin");
        assertEquals(1, finishes);
    }

    @Test
    void firstShooterGetsTenSecondGetsSixPlusTheOrdinalTitle() {
        startAll(Set.of());
        advanceToFirstGood();
        int target = field.spawned.size();
        field.events.hit(alice, target, 100);
        field.events.hit(bob, target, 105);
        field.events.hit(carol, target, 105); // même tick que Bob : ex æquo, mêmes points
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(alice)) && t.title().equals("+10") && t.subtitle().equals("1er")));
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(bob)) && t.title().equals("+6") && t.subtitle().equals("2e")));
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(carol)) && t.title().equals("+6") && t.subtitle().equals("2e")));
        assertEquals(3, field.sparkles);
    }

    /** Une cible est en jeu : sortie de sa capsule (le « pop » est joué) et sa trappe n'est pas encore ouverte. */
    private boolean targetInPlay() {
        return !field.spawned.isEmpty()
                && display.soundCount(Sounds.TIR_POP) == field.spawned.size()
                && field.traps.size() < field.spawned.size();
    }

    private void advanceToFirstGood() {
        int guard = 0;
        while (guard++ < 20_000 && !(targetInPlay() && field.spawned.get(field.spawned.size() - 1))) {
            ticker.advance(1);
        }
        assertTrue(targetInPlay());
    }

    @Test
    void secondHitOnTheSameTargetCostsNothingAndMissCostsFive() {
        startAll(Set.of());
        advanceToFirstGood();
        int target = field.spawned.size();
        field.events.hit(alice, target, 100);
        int titles = display.titles.size();
        field.events.hit(alice, target, 101);
        assertEquals(titles, display.titles.size(), "déjà touchée : ni gain ni perte");
        field.events.miss(bob);
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(bob)) && t.title().equals("−5") && t.subtitle().equals("Raté")));
    }

    @Test
    void hittingAVillagerCostsTenAndEveryoneHearsIt() {
        startAll(Set.of());
        int guard = 0;
        while (guard++ < 20_000 && !(targetInPlay() && !field.spawned.get(field.spawned.size() - 1))) {
            ticker.advance(1);
        }
        assertTrue(targetInPlay());
        int target = field.spawned.size();
        assertFalse(field.spawned.get(target - 1), "la cible en jeu est un villageois");
        field.events.hit(carol, target, 50);
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(carol)) && t.title().equals("−10") && t.subtitle().equals("C'était un villageois")));
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.TIR_VILLAGER_HURT) && s.to().containsAll(Set.of(alice, bob, carol))));
    }

    @Test
    void onlyTheIntrusHearsTheWarningFourTicksBeforeEachVillager() {
        startAll(Set.of(bob));
        ticker.advance(20_000);
        long villagers = field.spawned.stream().filter(good -> !good).count();
        assertEquals(villagers, display.sounds.stream().filter(s -> s.key().equals(Sounds.TIR_WARNING) && s.to().equals(Set.of(bob))).count());
        assertTrue(display.sounds.stream().noneMatch(s -> s.key().equals(Sounds.TIR_WARNING) && s.to().contains(alice)));
    }

    @Test
    void theWarningArrivesExactlyFourTicksBeforeTheSpawn() {
        startAll(Set.of(bob));
        int guard = 0;
        while (guard++ < 20_000 && display.soundCount(Sounds.TIR_WARNING) == 0) {
            ticker.advance(1);
        }
        int before = field.spawned.size();
        ticker.advance(TirReflexeRules.WARNING_LEAD_TICKS - 1);
        assertEquals(before, field.spawned.size());
        ticker.advance(1);
        assertEquals(before + 1, field.spawned.size());
        assertFalse(field.spawned.get(before));
    }

    @Test
    void theTargetStaysThreeSecondsFromItsExitThenTheTrapOpens() {
        startAll(Set.of());
        int guard = 0;
        while (guard++ < 5000 && display.soundCount(Sounds.TIR_POP) == 0) {
            ticker.advance(1);
        }
        assertTrue(field.traps.isEmpty());
        ticker.advance(TirReflexeRules.LIFETIME_TICKS - 1);
        assertTrue(field.traps.isEmpty());
        ticker.advance(1);
        assertEquals(List.of(1), field.traps);
        assertTrue(field.discarded.isEmpty());
        ticker.advance(TirReflexeRules.DISCARD_AFTER_TRAP_TICKS);
        assertEquals(List.of(1), field.discarded);
    }

    @Test
    void aTargetStuckInItsCapsuleStartsCountingAfterTheTimeout() {
        field.emergeAtOnce = false;
        startAll(Set.of());
        ticker.advance(TirReflexeRules.MAX_GAP_TICKS + TirReflexeRules.EMERGE_TIMEOUT_TICKS + TirReflexeRules.EMERGE_POLL_TICKS);
        assertEquals(1, display.soundCount(Sounds.TIR_POP));
    }

    @Test
    void finishRanksByTotalWithTiesAndGivesEachTheirScore() {
        startAll(Set.of());
        advanceToFirstGood();
        int target = field.spawned.size();
        field.events.hit(alice, target, 10);
        field.events.miss(carol);
        ticker.advance(20_000);
        assertEquals(1, finishes);
        // Alice +10, Bob 0, Carol −5 (le reste de l'épreuve ne rapporte rien : personne ne tire).
        assertEquals(List.of(List.of(alice), List.of(bob), List.of(carol)), result);
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(alice)) && t.title().equals("Fin !") && t.subtitle().equals("Ton score : 10 points")));
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(carol)) && t.subtitle().equals("Ton score : −5 points")));
    }

    @Test
    void tiedTotalsShareARank() {
        startAll(Set.of());
        ticker.advance(20_000);
        assertEquals(List.of(List.of(alice, bob, carol)), result);
    }

    @Test
    void actionBarShowsTheOwnRankAndPoints() {
        startAll(Set.of());
        advanceToFirstGood();
        field.events.hit(alice, field.spawned.size(), 10);
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(alice)) && a.text().contains("1er / 3 · 10 points")));
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().contains("2e / 3 · 0 points")));
    }

    @Test
    void noSlotsCancelsTheTestWithAMessageAndEveryoneTied() {
        field.slots = 0;
        startAll(Set.of());
        ticker.advance(TirReflexeRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice, bob, carol)), result);
        assertTrue(env.kinded.stream().anyMatch(k -> k.contains("aucun emplacement")));
    }

    @Test
    void stopMidGameCleansUpAndIsIdempotentAndNothingFinishesAfter() {
        TirReflexeGame game = startAll(Set.of());
        ticker.advance(100);
        game.stop();
        game.stop();
        assertEquals(2, field.cleanups);
        ticker.advance(20_000);
        assertEquals(0, finishes);
        field.events.miss(alice);
        assertFalse(display.titles.stream().anyMatch(t -> t.title().equals("−5")));
    }
}
