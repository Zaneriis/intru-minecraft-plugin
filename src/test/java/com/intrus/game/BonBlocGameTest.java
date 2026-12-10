package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.Sounds;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.bonbloc.BonBlocField;
import com.intrus.minigame.bonbloc.BonBlocGame;
import com.intrus.minigame.bonbloc.BonBlocRules;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BonBlocGameTest {

    /** Monde simulé : note ce qu'on lui demande, et fait tomber ceux qu'on lui dit de faire tomber. */
    private static final class FakeField implements BonBlocField {
        final List<String> picks = new ArrayList<>();
        final List<List<UUID>> entered = new ArrayList<>();
        final List<Set<UUID>> fills = new ArrayList<>();
        int vanished;
        int cleanups;
        final Set<UUID> toFall = new HashSet<>();
        final Set<UUID> spectating = new HashSet<>();
        boolean noMap;
        String current;
        final List<String> mismatches = new ArrayList<>();
        final List<String> spectateMaps = new ArrayList<>();

        @Override
        public String pickFloor(String previous) {
            picks.add(String.valueOf(previous));
            return noMap ? null : (previous == null || previous.equals("m2") ? "m1" : "m2");
        }

        @Override
        public void enter(String map, List<UUID> players) {
            entered.add(new ArrayList<>(players));
            current = map;
        }

        @Override
        public Target pickTarget(String map) {
            return new Target("BLUE_WOOL", "Laine bleue");
        }

        @Override
        public void fillHotbar(Collection<UUID> players, Target target) {
            fills.add(new HashSet<>(players));
        }

        final List<Set<UUID>> clears = new ArrayList<>();

        @Override
        public void clearHotbar(Collection<UUID> players) {
            clears.add(new HashSet<>(players));
        }

        @Override
        public void vanish(String map, Target target) {
            vanished++;
        }

        @Override
        public Set<UUID> fallen(String map, Collection<UUID> alive) {
            if (current != null && !current.equals(map)) {
                mismatches.add("sondage sur " + map + " alors que les joueurs sont sur " + current);
            }
            Set<UUID> out = new HashSet<>(toFall);
            out.retainAll(alive);
            toFall.removeAll(out);
            return out;
        }

        @Override
        public void spectate(UUID player, String map) {
            spectating.add(player);
            spectateMaps.add(map);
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

    private BonBlocGame start(Set<UUID> intrus, List<UUID> participants) {
        BonBlocGame game = new BonBlocGame(field, display, new Random(1));
        game.start(context(intrus, participants));
        return game;
    }

    private BonBlocGame startAll(Set<UUID> intrus) {
        return start(intrus, List.of(alice, bob, carol));
    }

    /** Joue le round jusqu'à la disparition du sol (le round courant a le délai {@code round}). */
    private void advanceToVanish(int round) {
        ticker.advance(BonBlocRules.OBSERVE_TICKS + BonBlocRules.INTRUS_LEAD_TICKS + BonBlocRules.delayTicks(round));
    }

    @Test
    void arrivalPlacesThePlayersOnTheFirstMapAndStartThenObservesWithoutAnotherFade() {
        MiniGameContext ctx = context(Set.of(bob), List.of(alice, bob, carol));
        BonBlocGame game = new BonBlocGame(field, display, new Random(1));
        game.prepare(ctx);
        assertEquals(List.of(List.of(alice, bob, carol)), field.entered, "placés dès l'arrivée");
        assertTrue(display.titles.isEmpty());
        game.start(ctx);
        // Pas de second fondu ni de seconde téléportation : le round 1 commence tout de suite.
        assertEquals(1, field.entered.size());
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Round 1/15")));
        assertTrue(display.countdowns.contains("Observe la map:" + BonBlocRules.OBSERVE_TICKS));
        assertTrue(display.blacks.isEmpty());
        ticker.advance(BonBlocRules.OBSERVE_TICKS);
        assertEquals(List.of(Set.of(bob)), field.fills);
    }

    @Test
    void stoppingAGamePreparedButNeverStartedStillCleansTheWorld() {
        BonBlocGame game = new BonBlocGame(field, display, new Random(1));
        game.prepare(context(Set.of(), List.of(alice, bob, carol)));
        game.stop();
        assertEquals(1, field.cleanups);
    }

    @Test
    void roundOneFadesInObservesThenAnnouncesToTheIntrusFirst() {
        startAll(Set.of(bob));
        assertTrue(field.entered.isEmpty());
        ticker.advance(BonBlocRules.FADE_TICKS);
        assertEquals(List.of(List.of(alice, bob, carol)), field.entered);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Round 1/15") && t.subtitle().equals("Joueurs restants : 3")));
        assertTrue(display.countdowns.contains("Observe la map:" + BonBlocRules.OBSERVE_TICKS));
        // Rien n'est annoncé pendant les 5 s d'observation.
        ticker.advance(BonBlocRules.OBSERVE_TICKS - 1);
        assertTrue(field.fills.isEmpty());
        ticker.advance(1);
        assertEquals(List.of(Set.of(bob)), field.fills, "l'intrus d'abord");
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Laine bleue") && t.to().equals(Set.of(bob))));
        // Les autres 1 s plus tard.
        ticker.advance(BonBlocRules.INTRUS_LEAD_TICKS - 1);
        assertEquals(1, field.fills.size());
        ticker.advance(1);
        assertEquals(Set.of(alice, carol), field.fills.get(1));
        assertEquals(0, field.vanished);
    }

    @Test
    void ticksEverySecondWhileTheTargetIsKnownThenNotifTwoSecondsAfterTheVanish() {
        startAll(Set.of(bob));
        ticker.advance(BonBlocRules.FADE_TICKS + BonBlocRules.OBSERVE_TICKS + BonBlocRules.INTRUS_LEAD_TICKS);
        // Round 1 : 5 s de délai, un tic à l'annonce puis chaque seconde (5 tics), aucun une fois le sol disparu.
        assertEquals(1, display.soundCount(Sounds.BONBLOC_TICK));
        ticker.advance(BonBlocRules.delayTicks(1) - 1);
        assertEquals(5, display.soundCount(Sounds.BONBLOC_TICK));
        assertEquals(0, display.soundCount(Sounds.BONBLOC_NOTIF));
        ticker.advance(1);
        assertEquals(1, field.vanished);
        ticker.advance(BonBlocRules.NOTIF_AFTER_VANISH_TICKS - 1);
        assertEquals(0, display.soundCount(Sounds.BONBLOC_NOTIF));
        ticker.advance(1);
        assertEquals(1, display.soundCount(Sounds.BONBLOC_NOTIF));
        assertEquals(5, display.soundCount(Sounds.BONBLOC_TICK));
    }

    @Test
    void theFloorVanishesAfterTheRoundDelayThenTheNextRoundStartsOnAnotherMap() {
        startAll(Set.of(bob));
        ticker.advance(BonBlocRules.FADE_TICKS);
        advanceToVanish(1);
        assertEquals(1, field.vanished);
        assertEquals(1, display.soundCount(Sounds.BONBLOC_POP));
        assertEquals(1, display.soundCount(Sounds.BONBLOC_VANISH));
        // Pas de voix dans les comptes à rebours du bon bloc (seul le 3, 2, 1 de départ en a).
        for (int n = 1; n <= 10; n++) {
            assertEquals(0, display.soundCount(Sounds.voice(n)), "voix " + n);
        }
        assertEquals(1, field.entered.size());
        ticker.advance(BonBlocRules.AFTER_VANISH_TICKS + BonBlocRules.FADE_TICKS);
        assertEquals(2, field.entered.size());
        assertEquals(List.of("null", "m1"), field.picks);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Round 2/15")));
    }

    @Test
    void thePlayersAreNeverCheckedAgainstTheNextMapWhileTheyAreStillOnTheOldOne() {
        startAll(Set.of(bob));
        ticker.advance(BonBlocRules.FADE_TICKS);
        advanceToVanish(1);
        for (long i = 0; i < BonBlocRules.AFTER_VANISH_TICKS + BonBlocRules.FADE_TICKS + 5; i++) {
            ticker.advance(1);
        }
        assertEquals(2, field.entered.size());
        assertEquals(List.of(), field.mismatches);
    }

    @Test
    void thoseWhoFellWatchTheNewMapOnceTheNextRoundStarts() {
        startAll(Set.of(bob));
        ticker.advance(BonBlocRules.FADE_TICKS);
        field.toFall.add(bob);
        ticker.advance(BonBlocRules.POLL_TICKS);
        for (int i = 0; i < 100_000 && field.entered.size() < 2; i++) {
            ticker.advance(1);
        }
        assertEquals(2, field.entered.size());
        assertEquals(List.of("m1", "m2"), field.spectateMaps);
    }

    @Test
    void anIntrusWhoFellIsNotWaitedForAndOthersGetTheAnnounceAtOnce() {
        startAll(Set.of(bob));
        ticker.advance(BonBlocRules.FADE_TICKS);
        field.toFall.add(bob);
        ticker.advance(BonBlocRules.POLL_TICKS);
        assertTrue(env.said("Bob est tombé (round 1)"));
        assertTrue(env.spectatorMode.contains(bob));
        assertTrue(field.spectating.contains(bob));
        ticker.advance(BonBlocRules.OBSERVE_TICKS);
        assertEquals(List.of(Set.of(alice, carol)), field.fills);
    }

    @Test
    void ranksFollowTheEliminationRoundAndSameRoundFallsAreTied() {
        BonBlocGame game = startAll(Set.of());
        ticker.advance(BonBlocRules.FADE_TICKS);
        // Round 1 : Carol tombe.
        advanceToVanish(1);
        field.toFall.add(carol);
        ticker.advance(BonBlocRules.AFTER_VANISH_TICKS + BonBlocRules.FADE_TICKS);
        assertEquals(2, field.entered.size());
        assertTrue(env.said("Carol est tombé (round 1)"));
        // Round 2 : Alice et Bob tombent ensemble, donc ex æquo pour la première place.
        advanceToVanish(2);
        field.toFall.addAll(List.of(alice, bob));
        ticker.advance(BonBlocRules.POLL_TICKS);
        assertEquals(0, finishes, "le titre de fin reste un instant à l'écran");
        ticker.advance(BonBlocRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(2, result.size());
        assertEquals(Set.of(alice, bob), new HashSet<>(result.get(0)));
        assertEquals(List.of(carol), result.get(1));
        game.stop();
        assertEquals(1, field.cleanups);
        assertFalse(env.spectatorMode.contains(carol), "le mode de jeu est rendu à la fin");
    }

    @Test
    void theLastSurvivorWinsAndEndsTheGameWithoutWaitingForRoundTwenty() {
        startAll(Set.of());
        ticker.advance(BonBlocRules.FADE_TICKS);
        field.toFall.addAll(List.of(bob, carol));
        ticker.advance(BonBlocRules.POLL_TICKS);
        ticker.advance(BonBlocRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(alice), result.get(0));
        assertEquals(Set.of(bob, carol), new HashSet<>(result.get(1)));
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Survivant :") && t.subtitle().equals("Alice")));
        // Fin de l'épreuve : l'effet et la voix de fin, une seule fois.
        assertEquals(1, display.soundCount(Sounds.END_SFX));
        assertEquals(1, display.soundCount(Sounds.END_VOICE));
    }

    @Test
    void nobodyFallingForAllRoundsLeavesEveryoneTiedFirst() {
        startAll(Set.of(bob));
        for (int i = 0; i < 20_000 && finishes == 0; i++) {
            ticker.advance(20);
        }
        assertEquals(1, finishes);
        assertEquals(1, result.size());
        assertEquals(Set.of(alice, bob, carol), new HashSet<>(result.get(0)));
        assertEquals(15, field.entered.size());
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Round 15/15")));
    }

    @Test
    void aSoloDebugPlayerPlaysUntilHeFalls() {
        start(Set.of(alice), List.of(alice));
        ticker.advance(BonBlocRules.FADE_TICKS);
        advanceToVanish(1);
        assertEquals(0, finishes);
        field.toFall.add(alice);
        ticker.advance(BonBlocRules.POLL_TICKS + BonBlocRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice)), result);
    }

    @Test
    void noUsableMapCancelsTheGameWithEveryoneTied() {
        field.noMap = true;
        startAll(Set.of());
        ticker.advance(1);
        assertEquals(1, finishes);
        assertEquals(1, result.size());
        assertTrue(env.said("aucun plancher utilisable"));
        assertTrue(field.entered.isEmpty());
    }

    @Test
    void stoppingCancelsEverythingAndCleansTheWorld() {
        BonBlocGame game = startAll(Set.of(bob));
        ticker.advance(BonBlocRules.FADE_TICKS + BonBlocRules.OBSERVE_TICKS);
        game.stop();
        assertEquals(1, field.cleanups);
        int fills = field.fills.size();
        ticker.advance(100_000);
        assertEquals(fills, field.fills.size());
        assertEquals(0, field.vanished);
        assertNull(result);
    }

    @Test
    void theIntrusIsToldAboutHisPowerAtTheStart() {
        startAll(Set.of(bob));
        assertTrue(display.actionBars.stream().anyMatch(b -> b.to().equals(Set.of(bob)) && b.text().contains("1 s")));
    }

    @Test
    void theHotbarIsClearedForTheSurvivorsAtTheStartOfEachRound() {
        startAll(Set.of(bob));
        ticker.advance(BonBlocRules.FADE_TICKS);
        assertEquals(List.of(Set.of(alice, bob, carol)), field.clears);
        advanceToVanish(1);
        ticker.advance(BonBlocRules.AFTER_VANISH_TICKS + BonBlocRules.FADE_TICKS);
        assertEquals(2, field.clears.size(), "vidée de nouveau au round 2");
    }
}
