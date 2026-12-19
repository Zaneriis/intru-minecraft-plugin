package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.Sounds;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.chrono.ChronoField;
import com.intrus.minigame.chrono.ChronoGame;
import com.intrus.minigame.chrono.ChronoRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChronoGameTest {

    /** Monde simulé : le tick serveur est piloté par le test, les appels sont notés. */
    private static final class FakeField implements ChronoField {
        boolean usable = true;
        long tick = 5000;
        final List<List<UUID>> equipped = new ArrayList<>();
        final List<String> panels = new ArrayList<>();
        final List<Map<UUID, String>> gaps = new ArrayList<>();
        int gapsCleared;
        int cleanups;
        Events events;

        @Override
        public boolean usable() {
            return usable;
        }

        @Override
        public long currentTick() {
            return tick;
        }

        @Override
        public void equip(List<UUID> players) {
            equipped.add(new ArrayList<>(players));
        }

        final List<UUID> shownPresses = new ArrayList<>();
        int leverResets;

        @Override
        public void showPress(UUID player) {
            shownPresses.add(player);
        }

        @Override
        public void resetPresses() {
            leverResets++;
        }

        @Override
        public void listen(Events events) {
            this.events = events;
        }

        @Override
        public void setPanel(String line1, String line2) {
            panels.add(line1 + "|" + line2);
        }

        @Override
        public void showGaps(Map<UUID, String> labels) {
            gaps.add(Map.copyOf(labels));
        }

        @Override
        public void clearGaps() {
            gapsCleared++;
        }

        @Override
        public void cleanup() {
            cleanups++;
        }
    }

    private static final long SEED = 5;

    private FakeEnvironment env;
    private ManualTicker ticker;
    private RecordingDisplay display;
    private FakeField field;
    private UUID alice;
    private UUID bob;
    private UUID carol;
    private List<List<UUID>> result;
    private int finishes;
    private Random mirror;
    private long goTick;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        display = new RecordingDisplay();
        field = new FakeField();
        alice = env.join("Alice");
        bob = env.join("Bob");
        carol = env.join("Carol");
        mirror = new Random(SEED);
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

    private ChronoGame startAll(Set<UUID> intrus) {
        ChronoGame game = new ChronoGame(field, display, new Random(SEED));
        MiniGameContext ctx = context(intrus, List.of(alice, bob, carol));
        game.prepare(ctx);
        game.start(ctx);
        return game;
    }

    private void step() {
        field.tick++;
        ticker.advance(1);
    }

    private void steps(long n) {
        for (long i = 0; i < n; i++) {
            step();
        }
    }

    private long goes() {
        return display.titles.stream().filter(t -> t.title().equals("Go !")).count();
    }

    private void untilGo(int n) {
        int guard = 0;
        while (goes() < n && guard++ < 5000) {
            step();
        }
        assertEquals(n, goes(), "le « Go ! » de la manche " + n);
        goTick = field.tick;
    }

    private long elapsed() {
        return field.tick - goTick;
    }

    /** Joue une manche : chaque décalage est l'appui par rapport à l'objectif (en ticks), nul = pas d'appui. */
    private int playRound(int roundNumber, Long offsetAlice, Long offsetBob, Long offsetCarol) {
        int target = ChronoRules.randomTarget(mirror);
        untilGo(roundNumber);
        record Press(UUID id, long at) {}
        List<Press> presses = new ArrayList<>();
        if (offsetAlice != null) {
            presses.add(new Press(alice, target + offsetAlice));
        }
        if (offsetBob != null) {
            presses.add(new Press(bob, target + offsetBob));
        }
        if (offsetCarol != null) {
            presses.add(new Press(carol, target + offsetCarol));
        }
        presses.sort(java.util.Comparator.comparingLong(Press::at));
        for (Press p : presses) {
            steps(p.at() - elapsed());
            field.events.press(p.id());
        }
        if (presses.size() < 3) {
            steps(ChronoRules.timeoutTicks(target) - elapsed() + 1);
        } else {
            steps(11);
        }
        return target;
    }

    private void finishGame() {
        steps(ChronoRules.LAST_RESULT_PAUSE_TICKS + ChronoRules.END_TITLE_TICKS + 1);
    }

    // ------------------------------------------------------------- déroulé

    @Test
    void announcesTargetThenCountdownThenGo() {
        startAll(Set.of());
        int target = ChronoRules.randomTarget(new Random(SEED));
        assertEquals(List.of(alice, bob, carol), field.equipped.get(0));
        assertEquals(ChronoRules.seconds(target) + "|", field.panels.get(0));
        RecordingDisplay.Title first = display.titles.get(0);
        assertEquals(ChronoRules.seconds(target), first.title());
        assertEquals("Manche 1/3 – Objectif", first.subtitle());
        assertTrue(ChronoRules.MIN_TARGET_TICKS <= target && target <= ChronoRules.MAX_TARGET_TICKS && target % 2 == 0);
        untilGo(1);
        List<String> titles = display.titles.stream().map(RecordingDisplay.Title::title).toList();
        assertEquals(List.of(ChronoRules.seconds(target), "3", "2", "1", "Go !"), titles);
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.voice(3))));
    }

    @Test
    void chronoHidesAtFiveSecondsAndSecondsBeepZeroToFour() {
        startAll(Set.of());
        untilGo(1);
        steps(ChronoRules.HIDE_TICKS - 1);
        String before = field.panels.get(field.panels.size() - 1);
        assertTrue(before.endsWith("|" + ChronoRules.seconds(ChronoRules.HIDE_TICKS - 1)), before);
        long beeps = display.sounds.stream().filter(s -> s.key().equals(Sounds.CHRONO_SECOND)).count();
        assertEquals(5, beeps, "un bip pour chaque seconde 0, 1, 2, 3, 4");
        assertFalse(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.CHRONO_HIDDEN)));
        steps(1);
        assertTrue(field.panels.get(field.panels.size() - 1).endsWith("|???"));
        assertEquals(1, display.sounds.stream().filter(s -> s.key().equals(Sounds.CHRONO_HIDDEN)).count());
        steps(60);
        assertEquals(5, display.sounds.stream().filter(s -> s.key().equals(Sounds.CHRONO_SECOND)).count(), "plus de bip après 5 s");
    }

    @Test
    void onlyTheIntrusHearsTheTicking() {
        startAll(Set.of(bob));
        untilGo(1);
        steps(100);
        List<RecordingDisplay.Sound> ticks = display.sounds.stream().filter(s -> s.key().equals(Sounds.CHRONO_TICK)).toList();
        assertEquals(6, ticks.size(), "secondes 0 à 5");
        assertTrue(ticks.stream().allMatch(s -> s.to().equals(Set.of(bob))));
        assertTrue(display.actionBars.stream().anyMatch(b -> b.to().equals(Set.of(bob)) && b.text().contains("tic-tac")));
    }

    @Test
    void noTickingWithoutIntrus() {
        startAll(Set.of());
        untilGo(1);
        steps(60);
        assertTrue(display.sounds.stream().noneMatch(s -> s.key().equals(Sounds.CHRONO_TICK)));
    }

    // -------------------------------------------------------------- appuis

    @Test
    void leverMovesOnlyForAcceptedPressAndResetsEachRound() {
        startAll(Set.of());
        assertEquals(1, field.leverResets);
        field.events.press(alice); // avant le « Go » : ignoré
        untilGo(1);
        steps(40);
        field.events.press(alice);
        field.events.press(alice); // second appui ignoré
        assertEquals(List.of(alice), field.shownPresses);
    }

    @Test
    void chronoScreensAreHiddenAtRoundEndAndShownAgainNextRound() {
        startAll(Set.of());
        untilGo(1);
        steps(40);
        assertTrue(field.panels.get(field.panels.size() - 1).split("\\|", -1)[1].length() > 0, "chrono visible pendant la manche");
        field.events.press(alice);
        field.events.press(bob);
        field.events.press(carol);
        steps(11);
        String last = field.panels.get(field.panels.size() - 1);
        assertTrue(last.endsWith("|"), "fin de manche : écrans du chrono cachés (ligne vide) : " + last);
        untilGo(2);
        steps(2);
        assertTrue(field.panels.get(field.panels.size() - 1).split("\\|", -1)[1].length() > 0, "le chrono revient à la manche suivante");
    }

    @Test
    void pressBeforeGoAndSecondPressAreIgnored() {
        startAll(Set.of());
        field.events.press(alice); // pendant l'annonce
        steps(ChronoRules.ANNOUNCE_TICKS + 30);
        field.events.press(alice); // pendant le 3, 2, 1
        untilGo(1);
        steps(40);
        field.events.press(alice);
        steps(20);
        field.events.press(alice); // le temps enregistré ne change plus
        field.events.press(bob);
        field.events.press(carol);
        steps(11);
        assertTrue(env.broadcasts.stream().anyMatch(m -> m.startsWith("Alice : 2,00 s")), env.broadcasts.toString());
    }

    @Test
    void roundEndsAsSoonAsEveryoneHasPressed() {
        startAll(Set.of());
        int target = ChronoRules.randomTarget(new Random(SEED));
        untilGo(1);
        steps(target);
        field.events.press(alice);
        field.events.press(bob);
        steps(5);
        assertTrue(display.titles.stream().noneMatch(t -> t.subtitle().startsWith("Écart")), "pas encore : Carol n'a pas appuyé");
        field.events.press(carol);
        steps(11);
        assertEquals(2, display.titles.stream().filter(t -> t.subtitle().equals("Écart : 0,00 s")).count());
        assertEquals(1, display.titles.stream().filter(t -> t.subtitle().equals("Écart : 0,25 s")).count());
        assertEquals(Set.of(alice, bob, carol), field.gaps.get(0).keySet());
        assertTrue(field.gaps.get(0).get(alice).endsWith("\n0,00 s"), field.gaps.get(0).get(alice));
        assertEquals(1, display.countdowns.size(), "la pause avant la manche suivante est affichée");
    }

    @Test
    void roundEndsAtTimeoutAndNonPresserIsMarked() {
        startAll(Set.of());
        int target = ChronoRules.randomTarget(new Random(SEED));
        untilGo(1);
        steps(target);
        field.events.press(alice);
        steps(ChronoRules.TIMEOUT_AFTER_TARGET_TICKS - 1);
        assertTrue(display.titles.stream().noneMatch(t -> t.title().equals("Trop tard !")));
        steps(2);
        assertEquals(2, display.titles.stream().filter(t -> t.title().equals("Trop tard !")).count());
        assertTrue(env.broadcasts.contains("Bob : pas appuyé"), env.broadcasts.toString());
        assertEquals(Set.of(alice), field.gaps.get(0).keySet());
    }

    @Test
    void personalMessageShowsSignedGap() {
        startAll(Set.of());
        int target = ChronoRules.randomTarget(new Random(SEED));
        untilGo(1);
        steps(target - 6);
        field.events.press(alice); // 0,30 s trop tôt
        steps(7);
        field.events.press(bob); // 0,05 s trop tard
        field.events.press(carol);
        steps(11);
        assertTrue(env.privates.get(alice).contains("Ton temps : " + ChronoRules.seconds(target - 6) + " (−0,30 s)"), env.privates.get(alice).toString());
        assertTrue(env.privates.get(bob).contains("Ton temps : " + ChronoRules.seconds(target + 1) + " (+0,05 s)"), env.privates.get(bob).toString());
        assertTrue(field.gaps.get(0).get(alice).endsWith("\n−0,30 s"), field.gaps.get(0).get(alice));
    }

    // ---------------------------------------------------------- classement

    @Test
    void ranksBySumOfAbsoluteGapsOverThreeRounds() {
        startAll(Set.of());
        playRound(1, 2L, 10L, 4L);
        playRound(2, -4L, -10L, 4L);
        playRound(3, 0L, 10L, null); // Carol n'appuie pas : dernière
        finishGame();
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice), List.of(bob), List.of(carol)), result);
    }

    @Test
    void tooEarlyAndTooLateCountTheSame() {
        startAll(Set.of());
        playRound(1, 6L, -6L, 40L);
        playRound(2, 6L, -6L, 40L);
        playRound(3, 6L, -6L, 40L);
        finishGame();
        assertEquals(List.of(List.of(alice, bob), List.of(carol)), result, "0,30 s trop tôt ou trop tard : ex aequo");
    }

    @Test
    void roundsHaveDifferentTargetsAndAreAnnounced() {
        startAll(Set.of());
        int t1 = playRound(1, 0L, 0L, 0L);
        int t2 = playRound(2, 0L, 0L, 0L);
        playRound(3, 0L, 0L, 0L);
        List<String> announces = display.titles.stream().filter(t -> t.subtitle().endsWith("Objectif")).map(RecordingDisplay.Title::subtitle).toList();
        assertEquals(List.of("Manche 1/3 – Objectif", "Manche 2/3 – Objectif", "Manche 3/3 – Objectif"), announces);
        assertTrue(t1 > 0 && t2 > 0);
        finishGame();
        assertEquals(List.of(List.of(alice, bob, carol)), result);
        assertEquals("Fin !", display.titles.get(display.titles.size() - 1).title());
    }

    // ----------------------------------------------------- cas particuliers

    @Test
    void disconnectedPlayerDoesNotHoldTheRoundAndRanksLast() {
        startAll(Set.of());
        env.quit(carol);
        playRound(1, 0L, 4L, null);
        // pas d'attente du timeout : Carol est partie, la manche s'arrête quand Alice et Bob ont appuyé
        assertEquals(2, display.titles.stream().filter(t -> t.subtitle().startsWith("Écart")).count());
        playRound(2, 0L, 4L, null);
        playRound(3, 0L, 4L, null);
        finishGame();
        assertEquals(List.of(List.of(alice), List.of(bob), List.of(carol)), result);
    }

    @Test
    void unusableFieldCancelsTheGameWithEveryoneTied() {
        field.usable = false;
        startAll(Set.of());
        steps(ChronoRules.END_TITLE_TICKS + 1);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice, bob, carol)), result);
        assertTrue(env.kinded.stream().anyMatch(m -> m.startsWith("ERROR|Chrono caché")));
    }

    @Test
    void stopBeforeStartIsSafeAndIdempotent() {
        ChronoGame game = new ChronoGame(field, display, new Random(SEED));
        game.stop();
        MiniGameContext ctx = context(Set.of(), List.of(alice, bob, carol));
        game.prepare(ctx);
        game.stop();
        game.stop();
        assertEquals(3, field.cleanups);
        assertEquals(0, finishes);
    }

    @Test
    void stopDuringRoundCancelsEverythingWithoutFinishing() {
        ChronoGame game = startAll(Set.of(bob));
        untilGo(1);
        steps(30);
        game.stop();
        long sounds = display.sounds.size();
        field.events.press(alice);
        steps(1000);
        assertEquals(sounds, display.sounds.size(), "plus aucun son après l'arrêt");
        assertEquals(0, finishes);
        assertEquals(1, field.cleanups);
        assertEquals(0, ticker.pending());
    }

    // -------------------------------------------------------------- règles

    @Test
    void formatsMillisecondsAtTheHundredth() {
        assertEquals("13,80 s", ChronoRules.secondsMillis(13_804));
        assertEquals("13,81 s", ChronoRules.secondsMillis(13_805));
        assertEquals("0,05 s", ChronoRules.secondsMillis(50));
        assertEquals("0,07 s", ChronoRules.secondsMillis(70));
        assertEquals("0,00 s", ChronoRules.secondsMillis(4));
        assertEquals("0,00 s", ChronoRules.signedMillis(-4));
        assertEquals("+0,05 s", ChronoRules.signedMillis(50));
        assertEquals("−0,37 s", ChronoRules.signedMillis(-370));
    }

    @Test
    void gapIsRoundedToTheHundredthSoTotalsMatchTheDisplay() {
        assertEquals(370, ChronoRules.gapMillis(10_000 - 370 + 3, 200));
        assertEquals(370, ChronoRules.gapMillis(10_000 + 366, 200));
        assertEquals(0, ChronoRules.gapMillis(10_004, 200));
    }

    @Test
    void formatsTimesAtTheHundredth() {
        assertEquals("13,80 s", ChronoRules.seconds(276));
        assertEquals("13,85 s", ChronoRules.seconds(277));
        assertEquals("0,05 s", ChronoRules.seconds(1));
        assertEquals("10,00 s", ChronoRules.seconds(200));
        assertEquals("+0,05 s", ChronoRules.signedSeconds(1));
        assertEquals("−0,30 s", ChronoRules.signedSeconds(-6));
        assertEquals("0,00 s", ChronoRules.signedSeconds(0));
    }

    @Test
    void targetsAreBetweenTenAndTwentySecondsAtTheTenth() {
        Random random = new Random(1);
        for (int i = 0; i < 500; i++) {
            int t = ChronoRules.randomTarget(random);
            assertTrue(t >= 200 && t <= 400 && t % 2 == 0, "objectif " + t);
        }
        assertEquals(60, ChronoRules.gap(ChronoRules.MIN_TARGET_TICKS + 60, ChronoRules.MIN_TARGET_TICKS));
        assertEquals(60, ChronoRules.gap(ChronoRules.MIN_TARGET_TICKS - 60, ChronoRules.MIN_TARGET_TICKS));
    }
}
