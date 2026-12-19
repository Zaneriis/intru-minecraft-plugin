package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.Sounds;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.woolbow.WoolbowColor;
import com.intrus.minigame.woolbow.WoolbowField;
import com.intrus.minigame.woolbow.WoolbowGame;
import com.intrus.minigame.woolbow.WoolbowRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WoolbowGameTest {

    /** Monde simulé : note ce qu'on lui demande. {@code colors} impose les couleurs tirées (sinon : lime). */
    private static final class FakeField implements WoolbowField {
        boolean hasZone = true;
        final Map<Integer, WoolbowColor> planned = new HashMap<>();
        final Map<Integer, Set<UUID>> previewed = new HashMap<>();
        final Set<Integer> spawned = new HashSet<>();
        final List<Integer> popped = new ArrayList<>();
        record Popup(UUID player, String text, boolean malus) {}

        final List<Popup> popups = new ArrayList<>();
        final List<List<UUID>> equipped = new ArrayList<>();
        boolean shooting;
        int clears;
        int cleanups;
        int next = 1;
        Events events;

        @Override
        public boolean hasZone() {
            return hasZone;
        }

        @Override
        public void listen(Events events) {
            this.events = events;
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
        public int plan(WoolbowColor color) {
            planned.put(next, color);
            return next++;
        }

        @Override
        public void preview(int id, java.util.Collection<UUID> viewers) {
            previewed.put(id, new HashSet<>(viewers));
        }

        @Override
        public void spawn(int id) {
            spawned.add(id);
        }

        @Override
        public void pop(int id) {
            popped.add(id);
            spawned.remove(id);
        }

        @Override
        public void popup(UUID player, String text, boolean malus) {
            popups.add(new Popup(player, text, malus));
        }

        @Override
        public void clearBalloons() {
            clears++;
            spawned.clear();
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

    private WoolbowGame startAll(Set<UUID> intrus) {
        WoolbowGame game = new WoolbowGame(field, display, new Random(5));
        MiniGameContext ctx = context(intrus, List.of(alice, bob, carol));
        game.prepare(ctx);
        game.start(ctx);
        return game;
    }

    /** Avance jusqu'à ce qu'un ballon de cette sorte (malus ou non) soit en l'air ; rend son identifiant. */
    private int advanceToBalloon(boolean malus) {
        for (int guard = 0; guard < 5_000; guard++) {
            for (int id : field.spawned) {
                if (field.planned.get(id).malus() == malus) {
                    return id;
                }
            }
            ticker.advance(1);
        }
        throw new AssertionError("aucun ballon " + (malus ? "malus" : "à points") + " apparu");
    }

    @Test
    void rulesFollowCelestiaPacing() {
        assertEquals(1, WoolbowRules.multiplier(1));
        assertEquals(3, WoolbowRules.multiplier(3));
        assertEquals(6, WoolbowRules.initialBalloons(3));
        assertEquals(4, WoolbowRules.spawnInterval(15));
        assertEquals(15, WoolbowRules.spawnInterval(4));
        assertEquals(2, WoolbowRules.spawnInterval(60));
    }

    @Test
    void colorsDrawFollowTheWeightsAndMalusAreRare() {
        Random random = new Random(1);
        int malus = 0;
        for (int i = 0; i < 10_000; i++) {
            if (WoolbowColor.random(random).malus()) {
                malus++;
            }
        }
        assertTrue(malus > 800 && malus < 1_200, "malus : " + malus + " sur 10000 (10 % attendus)");
    }

    @Test
    void arrivalEquipsEveryoneAndTellsOnlyTheIntrusItsPower() {
        WoolbowGame game = new WoolbowGame(field, display, new Random(5));
        game.prepare(context(Set.of(bob), List.of(alice, bob, carol)));
        assertEquals(List.of(List.of(alice, bob, carol)), field.equipped);
        assertFalse(field.shooting, "pas de tir avant le départ");
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().contains("0,5 s avant")));
        game.stop();
        assertEquals(1, field.cleanups, "arrêt après l'arrivée sans départ : tout est nettoyé");
    }

    @Test
    void startOpensTheFirstRoundWithBalloonsPlannedBeforeTheyAppear() {
        startAll(Set.of());
        assertTrue(field.shooting);
        assertEquals(WoolbowRules.initialBalloons(3), field.planned.size());
        assertTrue(field.spawned.isEmpty(), "rien n'est encore apparu : les ballons ont 0,5 s d'avance");
        ticker.advance(WoolbowRules.INTRUS_LEAD_TICKS);
        assertEquals(WoolbowRules.initialBalloons(3), field.spawned.size());
    }

    @Test
    void onlyTheIntrusSeesEachBalloonHalfASecondBeforeItAppears() {
        startAll(Set.of(bob));
        assertEquals(WoolbowRules.initialBalloons(3), field.previewed.size());
        assertTrue(field.previewed.values().stream().allMatch(v -> v.equals(Set.of(bob))));
        ticker.advance(WoolbowRules.INTRUS_LEAD_TICKS - 1);
        assertTrue(field.spawned.isEmpty());
        ticker.advance(1);
        assertFalse(field.spawned.isEmpty());
    }

    @Test
    void withoutAnIntrusNobodyGetsAPreview() {
        startAll(Set.of());
        assertTrue(field.previewed.isEmpty());
    }

    @Test
    void balloonsAreCappedAtFifty() {
        startAll(Set.of());
        ticker.advance(WoolbowRules.ROUND_TICKS - 1);
        assertTrue(field.spawned.size() <= WoolbowRules.MAX_BALLOONS, "en l'air : " + field.spawned.size());
        assertTrue(field.spawned.size() >= WoolbowRules.MAX_BALLOONS - 3, "la zone se remplit : " + field.spawned.size());
    }

    @Test
    void goodBalloonGivesPointsTimesTheRoundMultiplier() {
        startAll(Set.of());
        int id = advanceToBalloon(false);
        int points = field.planned.get(id).points();
        field.events.hit(alice, id);
        assertEquals(List.of(id), field.popped);
        assertEquals(List.of(new FakeField.Popup(alice, "+" + points, false)), field.popups, "le popup n'est montré qu'au tireur");
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.WOOLBOW_HIT) && s.to().equals(Set.of(alice))));
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(alice)) && a.text().contains("1er / 3 · " + points + " points")));
    }

    @Test
    void malusTakesPointsFromEveryoneButTheShooter() {
        startAll(Set.of());
        int id = advanceToBalloon(true);
        int points = field.planned.get(id).points();
        field.events.hit(alice, id);
        assertEquals(List.of(new FakeField.Popup(alice, "−" + points, true)), field.popups);
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(alice)) && a.text().contains("1er / 3 · 0 points")));
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().contains("2e / 3 · −" + points + " points")));
    }

    @Test
    void aBalloonCanOnlyBeHitOnce() {
        startAll(Set.of());
        int id = advanceToBalloon(false);
        field.events.hit(alice, id);
        field.events.hit(bob, id);
        assertEquals(1, field.popups.size(), "déjà éclaté : rien pour le deuxième tireur");
        assertEquals(List.of(id), field.popped);
    }

    @Test
    void aPlannedBalloonCannotBeHitBeforeItAppears() {
        startAll(Set.of(bob));
        int id = field.planned.keySet().iterator().next();
        field.events.hit(alice, id);
        assertTrue(field.popped.isEmpty());
    }

    @Test
    void threeRoundsWithPausesAndMultipliersThenTheRanking() {
        startAll(Set.of());
        // Manche 1 : Alice éclate un bon ballon (×1).
        int first = advanceToBalloon(false);
        field.events.hit(alice, first);
        int p1 = field.planned.get(first).points();
        ticker.advance(WoolbowRules.ROUND_TICKS);
        assertFalse(field.shooting, "plus de tir entre les manches");
        assertEquals(1, field.clears);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Fin de la manche 1/3")));
        assertEquals(1, display.soundCount(Sounds.WOOLBOW_ROUND_END), "le son de niveau gagné à la fin de la manche 1");
        ticker.advance(WoolbowRules.BETWEEN_ROUNDS_TICKS);
        for (String n : List.of("3", "2", "1")) {
            assertTrue(display.titles.stream().anyMatch(t -> t.title().equals(n)), "décompte " + n + " avant la manche 2");
        }
        assertEquals(1, display.soundCount(Sounds.START_GO), "le « Go » au départ de la manche 2");
        assertTrue(field.shooting);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Manche 2/3") && t.subtitle().equals("Points ×2")));
        // Manche 2 : Bob éclate un bon ballon (×2).
        int second = advanceToNewBalloon(first);
        field.events.hit(bob, second);
        int p2 = field.planned.get(second).points() * 2;
        ticker.advance(WoolbowRules.ROUND_TICKS);
        ticker.advance(WoolbowRules.BETWEEN_ROUNDS_TICKS);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Manche 3/3") && t.subtitle().equals("Points ×3")));
        ticker.advance(WoolbowRules.ROUND_TICKS);
        assertEquals(2, display.soundCount(Sounds.WOOLBOW_ROUND_END), "pas de niveau gagné à la fin de la dernière manche");
        assertFalse(field.shooting);
        assertEquals(0, finishes, "le classement est rendu après la pause sur le titre de fin");
        ticker.advance(WoolbowRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        List<UUID> winner = p1 == p2 ? List.of(alice, bob) : (p1 > p2 ? List.of(alice) : List.of(bob));
        assertEquals(winner, result.get(0));
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(alice)) && t.title().equals("Fin !") && t.subtitle().equals("Ton score : " + p1 + " points")));
    }

    /** Comme {@link #advanceToBalloon} pour un ballon à points, en ignorant ceux d'avant (identifiants plus petits ou égaux). */
    private int advanceToNewBalloon(int after) {
        for (int guard = 0; guard < 5_000; guard++) {
            for (int id : field.spawned) {
                if (id > after && !field.planned.get(id).malus()) {
                    return id;
                }
            }
            ticker.advance(1);
        }
        throw new AssertionError("aucun nouveau ballon");
    }

    @Test
    void noRoundTaskSurvivesTheEndOfTheRound() {
        startAll(Set.of(bob));
        ticker.advance(WoolbowRules.ROUND_TICKS);
        int planned = field.planned.size();
        ticker.advance(WoolbowRules.BETWEEN_ROUNDS_TICKS - 1);
        assertEquals(planned, field.planned.size(), "aucun ballon entre les manches");
        assertTrue(field.spawned.isEmpty());
    }

    @Test
    void noZoneCancelsTheTestWithAMessageAndEveryoneTied() {
        field.hasZone = false;
        startAll(Set.of());
        ticker.advance(WoolbowRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice, bob, carol)), result);
        assertTrue(env.kinded.stream().anyMatch(k -> k.contains("zone des ballons n'est pas posée")));
    }

    @Test
    void stopMidRoundCleansUpAndIsIdempotentAndNothingFinishesAfter() {
        WoolbowGame game = startAll(Set.of());
        ticker.advance(100);
        game.stop();
        game.stop();
        assertEquals(2, field.cleanups);
        int planned = field.planned.size();
        ticker.advance(20_000);
        assertEquals(0, finishes);
        assertEquals(planned, field.planned.size());
        field.events.hit(alice, 1);
        assertTrue(field.popped.isEmpty());
    }

    @Test
    void stopDuringTheFinalTitleCancelsTheRanking() {
        WoolbowGame game = startAll(Set.of());
        for (int r = 0; r < WoolbowRules.ROUNDS; r++) {
            ticker.advance(WoolbowRules.ROUND_TICKS + (r < WoolbowRules.ROUNDS - 1 ? WoolbowRules.BETWEEN_ROUNDS_TICKS : 0));
        }
        game.stop();
        ticker.advance(WoolbowRules.END_TITLE_TICKS);
        assertEquals(0, finishes, "arrêté pendant le titre de fin : le classement ne part pas");
    }

    @Test
    void anUnknownShooterCannotScore() {
        startAll(Set.of());
        int id = advanceToBalloon(false);
        field.events.hit(UUID.randomUUID(), id);
        assertTrue(field.popped.isEmpty(), "un inconnu ne marque pas");
    }
}
