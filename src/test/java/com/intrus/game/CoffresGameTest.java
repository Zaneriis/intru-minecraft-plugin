package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.Sounds;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.coffres.CoffresField;
import com.intrus.minigame.coffres.CoffresGame;
import com.intrus.minigame.coffres.CoffresRules;
import com.intrus.minigame.coffres.CoffresRules.Content;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CoffresGameTest {

    /** Monde simulé : note ce qu'on lui demande, et laisse le test cliquer et viser. */
    private static final class FakeField implements CoffresField {
        int available = 60;
        int usable = 1000;
        List<Content> loaded = List.of();
        boolean shown;
        int showAlls;
        int hideAlls;
        final List<Integer> revealed = new ArrayList<>();
        final Set<UUID> frozen = new HashSet<>();
        final List<UUID> released = new ArrayList<>();
        final List<String> hints = new ArrayList<>();
        final java.util.Map<UUID, Integer> aim = new java.util.HashMap<>();
        BiConsumer<UUID, Integer> handler = (a, b) -> {};
        int cleanups;
        int prepares;

        @Override
        public int available() {
            return available;
        }

        @Override
        public void prepare(List<UUID> players) {
            prepares++;
        }

        @Override
        public int load(List<Content> contents) {
            loaded = new ArrayList<>(contents.subList(0, Math.min(contents.size(), usable)));
            return loaded.size();
        }

        @Override
        public void showAll() {
            shown = true;
            showAlls++;
        }

        @Override
        public void hideAll() {
            shown = false;
            hideAlls++;
        }

        @Override
        public void reveal(int chest) {
            revealed.add(chest);
        }

        @Override
        public void onChestClick(BiConsumer<UUID, Integer> handler) {
            this.handler = handler;
        }

        @Override
        public void freeze(UUID player) {
            frozen.add(player);
        }

        @Override
        public void unfreeze(UUID player) {
            frozen.remove(player);
        }

        @Override
        public void hold() {}

        @Override
        public int aimedChest(UUID player, double range) {
            return aim.getOrDefault(player, -1);
        }

        @Override
        public void playHint(UUID player, int apples) {
            hints.add(player + ":" + apples);
        }

        @Override
        public void release(UUID player) {
            released.add(player);
            frozen.remove(player);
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

    private CoffresGame start(Set<UUID> intrus) {
        CoffresGame game = new CoffresGame(field, display, new Random(1));
        game.start(context(intrus, List.of(alice, bob, carol)));
        return game;
    }

    /** Fait passer la mémorisation : les joueurs peuvent maintenant ouvrir des coffres. */
    private void play(Set<UUID> intrus) {
        start(intrus);
        ticker.advance(CoffresRules.MEMORIZE_TICKS);
    }

    private int firstChest(boolean rotten) {
        for (int i = 0; i < field.loaded.size(); i++) {
            if (field.loaded.get(i).rotten() == rotten) {
                return i;
            }
        }
        throw new AssertionError("aucun coffre de ce type");
    }

    @Test
    void chestCountIsFourPerPlayerWithAMinimumOfSixteenCappedByWhatIsPlaced() {
        assertEquals(16, CoffresRules.chestCount(3, 60));
        assertEquals(16, CoffresRules.chestCount(4, 60));
        assertEquals(32, CoffresRules.chestCount(8, 60));
        assertEquals(60, CoffresRules.chestCount(15, 60));
        assertEquals(20, CoffresRules.chestCount(15, 20));
    }

    @Test
    void contentIsMostlyApplesOneToFourWithSomeRottenFlesh() {
        List<Content> drawn = CoffresRules.draw(4000, new Random(7));
        long rotten = drawn.stream().filter(Content::rotten).count();
        assertTrue(rotten > 800 && rotten < 1200, "environ 25 % de chair : " + rotten);
        assertTrue(drawn.stream().filter(c -> !c.rotten()).allMatch(c -> c.apples() >= 1 && c.apples() <= 4));
        assertEquals(-5, new Content(0).points());
        assertEquals(3, new Content(3).points());
    }

    @Test
    void hintPitchRisesWithTheNumberOfApples() {
        assertTrue(CoffresRules.hintPitch(1) < CoffresRules.hintPitch(2));
        assertTrue(CoffresRules.hintPitch(2) < CoffresRules.hintPitch(3));
        assertTrue(CoffresRules.hintPitch(3) < CoffresRules.hintPitch(4));
    }

    @Test
    void startShowsTheContentThenHidesItAfterThreeSeconds() {
        start(Set.of());
        assertEquals(16, field.loaded.size());
        assertTrue(field.shown);
        ticker.advance(CoffresRules.MEMORIZE_TICKS - 1);
        assertTrue(field.shown);
        ticker.advance(1);
        assertFalse(field.shown);
        assertTrue(display.countdowns.contains("Temps restant:" + CoffresRules.PLAY_TICKS));
    }

    @Test
    void clicksDuringTheMemorisationAreIgnored() {
        start(Set.of());
        field.handler.accept(alice, 0);
        assertTrue(field.frozen.isEmpty());
    }

    @Test
    void unlockingFreezesThePlayerForTwoAndAHalfSecondsThenRevealsAndScores() {
        play(Set.of());
        int apples = firstChest(false);
        field.handler.accept(alice, apples);
        assertTrue(field.frozen.contains(alice));
        assertEquals(1, display.soundCount(Sounds.COFFRES_UNLOCK));
        ticker.advance(CoffresRules.UNLOCK_TICKS - 1);
        assertTrue(field.frozen.contains(alice));
        assertTrue(field.revealed.isEmpty());
        ticker.advance(1);
        assertFalse(field.frozen.contains(alice));
        assertEquals(List.of(apples), field.revealed);
        assertEquals(1, display.soundCount(Sounds.COFFRES_GAIN));
    }

    @Test
    void aReservedChestCannotBeClickedByAnotherPlayerAndAFrozenPlayerCannotStartAnother() {
        play(Set.of());
        int chest = firstChest(false);
        field.handler.accept(alice, chest);
        field.handler.accept(bob, chest);
        assertFalse(field.frozen.contains(bob));
        int other = chest == 0 ? 1 : 0;
        field.handler.accept(alice, other);
        ticker.advance(CoffresRules.UNLOCK_TICKS);
        assertEquals(List.of(chest), field.revealed, "un seul coffre ouvert");
        // Une fois ouvert il reste pris.
        field.handler.accept(bob, chest);
        assertFalse(field.frozen.contains(bob));
    }

    @Test
    void rankingFollowsTheTotalAndTiesShareARank() {
        play(Set.of());
        int apples = firstChest(false);
        int rotten = firstChest(true);
        int pointsApples = field.loaded.get(apples).points();
        // Alice ouvre des pommes (+), Bob de la chair (−), Carol rien : Alice > Carol > Bob.
        field.handler.accept(alice, apples);
        field.handler.accept(bob, rotten);
        ticker.advance(CoffresRules.PLAY_TICKS);
        assertTrue(pointsApples > 0);
        ticker.advance(CoffresRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice), List.of(carol), List.of(bob)), result);
    }

    @Test
    void playersWithTheSameTotalAreTied() {
        play(Set.of());
        ticker.advance(CoffresRules.PLAY_TICKS + CoffresRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(1, result.size());
        assertEquals(Set.of(alice, bob, carol), new HashSet<>(result.get(0)));
    }

    @Test
    void anUnlockStartedBeforeTheEndRunsToTheEndAndCounts() {
        play(Set.of());
        int apples = firstChest(false);
        ticker.advance(CoffresRules.PLAY_TICKS - 10);
        field.handler.accept(alice, apples);
        ticker.advance(10); // la minute est écoulée, le déverrouillage continue
        assertEquals(0, finishes);
        assertTrue(field.frozen.contains(alice));
        ticker.advance(CoffresRules.UNLOCK_TICKS - 10);
        assertEquals(List.of(apples), field.revealed);
        ticker.advance(CoffresRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(alice), result.get(0));
    }

    @Test
    void noNewUnlockStartsAfterTheMinute() {
        play(Set.of());
        ticker.advance(CoffresRules.PLAY_TICKS);
        field.handler.accept(alice, 0);
        assertTrue(field.frozen.isEmpty());
    }

    @Test
    void theIntrusHearsANoteForApplesButNeverForRottenFleshAndOncePerChest() {
        play(Set.of(bob));
        int apples = firstChest(false);
        int rotten = firstChest(true);
        field.aim.put(bob, apples);
        ticker.advance(CoffresRules.POLL_TICKS);
        ticker.advance(CoffresRules.POLL_TICKS);
        assertEquals(List.of(bob + ":" + field.loaded.get(apples).apples()), field.hints, "une seule fois par coffre visé");
        field.aim.put(bob, rotten);
        ticker.advance(CoffresRules.POLL_TICKS);
        assertEquals(1, field.hints.size(), "rien pour la chair putréfiée");
        field.aim.put(alice, apples);
        ticker.advance(CoffresRules.POLL_TICKS);
        assertEquals(1, field.hints.size(), "les autres n'entendent rien");
    }

    @Test
    void aPlayerWhoLeavesMidUnlockFreesTheChestAndLosesNothingElse() {
        play(Set.of());
        int chest = firstChest(false);
        field.handler.accept(alice, chest);
        env.quit(alice);
        ticker.advance(CoffresRules.POLL_TICKS);
        assertEquals(List.of(alice), field.released);
        ticker.advance(CoffresRules.UNLOCK_TICKS);
        assertTrue(field.revealed.isEmpty(), "le déverrouillage interrompu n'ouvre rien");
        field.handler.accept(bob, chest);
        assertTrue(field.frozen.contains(bob), "le coffre est de nouveau libre");
    }

    @Test
    void chestsThatAreNoLongerChestsAreSkippedAndTheGameUsesWhatRemains() {
        field.usable = 5;
        play(Set.of());
        assertEquals(5, field.loaded.size());
        field.handler.accept(alice, 7);
        assertTrue(field.frozen.isEmpty(), "un numéro hors des coffres retenus est ignoré");
        field.handler.accept(alice, 4);
        assertTrue(field.frozen.contains(alice));
    }

    @Test
    void noUsableChestCancelsTheGame() {
        field.usable = 0;
        start(Set.of());
        ticker.advance(1);
        assertEquals(1, finishes);
    }

    @Test
    void secondsAreWrittenFromTheTicks() {
        assertEquals("3", CoffresRules.seconds(60));
        assertEquals("2,5", CoffresRules.seconds(50));
    }

    @Test
    void noChestPlacedCancelsTheGameWithEveryoneTied() {
        field.available = 0;
        start(Set.of());
        ticker.advance(1);
        assertEquals(1, finishes);
        assertEquals(1, result.size());
    }

    @Test
    void stopAfterPrepareWithoutStartStillCleansAndStopTwiceIsHarmless() {
        CoffresGame game = new CoffresGame(field, display, new Random(1));
        game.prepare(context(Set.of(), List.of(alice, bob, carol)));
        assertEquals(1, field.prepares);
        game.stop();
        game.stop();
        assertEquals(2, field.cleanups);
        assertEquals(0, finishes);
    }

    @Test
    void stoppingMidGameStopsEverythingAndNeverFinishes() {
        CoffresGame game = start(Set.of(bob));
        ticker.advance(CoffresRules.MEMORIZE_TICKS);
        field.handler.accept(alice, firstChest(false));
        game.stop();
        ticker.advance(CoffresRules.PLAY_TICKS + 500);
        assertEquals(0, finishes);
        assertTrue(field.revealed.isEmpty());
    }
}
