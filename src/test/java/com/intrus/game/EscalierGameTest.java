package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.Sounds;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.escalier.EscalierField;
import com.intrus.minigame.escalier.EscalierGame;
import com.intrus.minigame.escalier.EscalierRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EscalierGameTest {

    /** Monde simulé : note ce qu'on lui demande et laisse le test cliquer. */
    private static final class FakeField implements EscalierField {
        int capacity = 15;
        BiConsumer<UUID, Integer> handler = (a, b) -> {};
        int gives;
        int prepares;
        int builds;
        int cleanups;
        List<UUID> built = List.of();
        final Map<UUID, Tag> tags = new HashMap<>();
        final Map<UUID, Integer> values = new HashMap<>();
        final Map<UUID, Integer> filled = new HashMap<>();
        final List<String> paints = new ArrayList<>();
        final List<Integer> notes = new ArrayList<>();
        final List<UUID> fireworks = new ArrayList<>();
        final List<UUID> released = new ArrayList<>();
        final List<UUID> cleared = new ArrayList<>();

        @Override
        public int capacity() {
            return capacity;
        }

        @Override
        public String problem() {
            return capacity == 0 ? "le panneau n'est pas posé" : null;
        }

        @Override
        public void prepare(List<UUID> players) {
            prepares++;
        }

        int nights;

        @Override
        public void night() {
            nights++;
        }

        @Override
        public void build(List<UUID> players) {
            builds++;
            built = new ArrayList<>(players);
        }

        @Override
        public void giveChoices(List<UUID> players) {
            gives++;
        }

        @Override
        public void clearChoices(List<UUID> players) {
            cleared.addAll(players);
        }

        @Override
        public void onChoice(BiConsumer<UUID, Integer> handler) {
            this.handler = handler;
        }

        @Override
        public void tag(UUID player, Tag tag) {
            tags.put(player, tag);
            values.remove(player);
        }

        @Override
        public void showValue(UUID player, int value) {
            values.put(player, value);
        }

        @Override
        public void paint(UUID player, int fromRow, int toRow, boolean white) {
            paints.add(player + ":" + fromRow + "-" + toRow + (white ? ":white" : ":colour"));
            if (!white) {
                filled.merge(player, 0, (a, b) -> a);
                filled.put(player, Math.max(filled.get(player), toRow));
            }
        }

        @Override
        public void note(int row) {
            notes.add(row);
        }

        @Override
        public void headPop(UUID player, boolean big) {}

        @Override
        public void fireworks(UUID player) {
            fireworks.add(player);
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

    private EscalierGame start(Set<UUID> intrus) {
        EscalierGame game = new EscalierGame(field, display);
        game.start(context(intrus, List.of(alice, bob, carol)));
        return game;
    }

    private int played;

    /** Avance jusqu'au début du prochain tour (les objets de choix sont donnés) et le compte comme joué. */
    private void toNextRound() {
        for (int i = 0; i < 3000 && field.gives <= played; i++) {
            ticker.advance(1);
        }
        assertTrue(field.gives > played, "le tour n'a pas commencé");
        played++;
    }

    /** Laisse finir la montée du tour en cours : s'arrête au début du tour suivant (ou à la fin de l'épreuve). */
    private void settle() {
        for (int i = 0; i < 1000 && field.gives <= played && finishes == 0; i++) {
            ticker.advance(1);
        }
    }

    private void choose(UUID id, int value) {
        field.handler.accept(id, value);
    }

    /** Joue un tour entier : les choix donnés, puis la fin du chrono, le dépouillement, la révélation et la montée. */
    private void playRound(int a, int b, int c) {
        toNextRound();
        choose(alice, a);
        choose(bob, b);
        choose(carol, c);
        ticker.advance(EscalierRules.CHOICE_TICKS + EscalierRules.COUNT_TICKS); // jusqu'à la révélation
    }

    @Test
    void aWallTooSmallCancelsTheGameWithEveryoneTied() {
        field.capacity = 2;
        start(Set.of());
        ticker.advance(1);
        assertEquals(1, finishes);
        assertEquals(1, result.size());
        assertEquals(3, result.get(0).size());
        assertTrue(env.kinded.stream().anyMatch(s -> s.contains("l'épreuve est annulée")), env.kinded.toString());
        assertEquals(0, field.builds);
    }

    @Test
    void aMissingWallExplainsWhy() {
        field.capacity = 0;
        start(Set.of());
        ticker.advance(1);
        assertEquals(1, finishes);
        assertTrue(env.kinded.stream().anyMatch(s -> s.contains("le panneau n'est pas posé")), env.kinded.toString());
    }

    @Test
    void startBuildsThePanelForEveryParticipantInOrder() {
        start(Set.of());
        assertEquals(1, field.builds);
        assertEquals(List.of(alice, bob, carol), field.built);
        assertTrue(env.privates.get(alice).stream().anyMatch(s -> s.contains("Blanc")), "la première couleur est le blanc");
        assertTrue(env.privates.get(bob).stream().anyMatch(s -> s.contains("Orange")));
    }

    @Test
    void aRoundGivesTheThreeChoicesAndWaitsTenSeconds() {
        start(Set.of());
        assertEquals(0, field.gives);
        toNextRound();
        assertEquals(EscalierField.Tag.WAITING, field.tags.get(alice));
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Tour 1") && t.subtitle().contains("1, 3 ou 5")));
        assertTrue(display.countdowns.contains("Choisis:" + EscalierRules.CHOICE_TICKS));
    }

    @Test
    void choosingShowsACheckAndYourChoiceAndYouCanChangeYourMind() {
        start(Set.of());
        toNextRound();
        choose(alice, 3);
        assertEquals(EscalierField.Tag.CHOSEN, field.tags.get(alice));
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().contains(alice) && a.text().equals("Ton choix : 3")));
        choose(alice, 5);
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().contains(alice) && a.text().equals("Ton choix : 5")));
    }

    @Test
    void choicesOutsideARoundOrWithAnUnknownValueAreIgnored() {
        start(Set.of());
        choose(alice, 3); // pas encore de tour
        assertTrue(field.tags.isEmpty());
        toNextRound();
        choose(alice, 4);
        assertEquals(EscalierField.Tag.WAITING, field.tags.get(alice));
    }

    @Test
    void theMinorityAdvancesByItsValueAndItsNewCellsFlash() {
        start(Set.of());
        playRound(5, 1, 1);
        settle();
        assertEquals(5, field.filled.get(alice));
        assertFalse(field.filled.containsKey(bob));
        assertEquals(List.of(1, 2, 3, 4, 5), field.notes.subList(0, 5));
        assertTrue(field.paints.contains(alice + ":1-5:white"));
        assertTrue(field.paints.contains(alice + ":1-5:colour"));
        assertTrue(display.titles.stream().anyMatch(t -> t.to().contains(alice) && t.title().equals("+5 marches")));
        assertTrue(display.titles.stream().anyMatch(t -> t.to().contains(bob) && t.title().equals("Pas cette fois")));
    }

    @Test
    void choicesAreRevealedAboveEveryHead() {
        start(Set.of());
        playRound(5, 1, 3);
        assertEquals(5, field.values.get(alice));
        assertEquals(1, field.values.get(bob));
        assertEquals(3, field.values.get(carol));
    }

    @Test
    void threeEqualGroupsMeanNobodyAdvances() {
        start(Set.of());
        playRound(1, 3, 5);
        settle();
        assertTrue(field.filled.isEmpty());
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Égalité : personne n'avance")));
        assertTrue(env.broadcasts.stream().anyMatch(s -> s.contains("égalité")) || env.privates.get(alice).stream().anyMatch(s -> s.contains("égalité")));
    }

    @Test
    void aPlayerWhoDoesNotChooseDoesNotCountAndDoesNotAdvance() {
        start(Set.of());
        toNextRound();
        choose(alice, 1);
        choose(bob, 3);
        ticker.advance(EscalierRules.CHOICE_TICKS + EscalierRules.COUNT_TICKS);
        assertEquals(EscalierField.Tag.MISSED, field.tags.get(carol));
        settle();
        // 1 : un joueur, 3 : un joueur : les deux groupes avancent ; Carol, sans choix, reste en bas.
        assertEquals(1, field.filled.get(alice));
        assertEquals(3, field.filled.get(bob));
        assertFalse(field.filled.containsKey(carol));
    }

    @Test
    void theIntrusSeesTheCountsLive() {
        start(Set.of(bob));
        toNextRound();
        choose(alice, 1);
        choose(carol, 3);
        ticker.advance(EscalierRules.POLL_TICKS);
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().contains(bob) && a.text().equals("1 marche : 1 · 3 marches : 1 · 5 marches : 0")),
                display.actionBars.toString());
        assertTrue(display.actionBars.stream().noneMatch(a -> a.to().contains(alice) && a.text().contains("5 marches : 0")));
    }

    @Test
    void theIntrusKeepsOneMoreSecondButTheOthersAreLocked() {
        start(Set.of(bob));
        toNextRound();
        choose(alice, 1);
        choose(bob, 1);
        choose(carol, 3);
        ticker.advance(EscalierRules.CHOICE_TICKS); // fin du chrono : « Dépouillement… »
        assertTrue(display.countdowns.contains("Dépouillement…:" + EscalierRules.COUNT_TICKS));
        choose(alice, 5); // verrouillée
        choose(bob, 5); // la seconde de l'intrus : 1 → 5, les trois groupes sont égaux
        ticker.advance(EscalierRules.COUNT_TICKS);
        assertEquals(1, field.values.get(alice));
        assertEquals(5, field.values.get(bob));
        settle();
        assertTrue(field.filled.isEmpty(), "1, 3, 5 : égalité, personne n'avance");
        assertFalse(field.cleared.isEmpty());
    }

    @Test
    void theDrumrollPlaysDuringTheCounting() {
        start(Set.of());
        playRound(1, 1, 3);
        long rolls = display.sounds.stream().filter(s -> s.key().equals(Sounds.ESCALIER_DRUMROLL)).count();
        assertTrue(rolls >= 5, "roulement : " + rolls);
    }

    @Test
    void theFirstToTheTopWinsAndTheRankingFollowsTheSteps() {
        start(Set.of());
        for (int round = 0; round < 4; round++) {
            playRound(5, 1, 1); // Alice seule dans la minorité : +5 par tour
            settle();
        }
        ticker.advance(EscalierRules.END_TITLE_TICKS + 5);
        assertEquals(20, field.filled.get(alice));
        assertEquals(List.of(alice), field.fireworks);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice), List.of(bob, carol)), result);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().contains("Alice atteint") && t.subtitle().contains("sommet")));
    }

    @Test
    void severalPlayersReachingTheTopTheSameRoundShareFirstPlace() {
        UUID dave = env.join("Dave");
        EscalierGame game = new EscalierGame(field, display);
        game.start(context(Set.of(), List.of(alice, bob, carol, dave)));
        for (int round = 0; round < 4; round++) {
            toNextRound();
            // deux groupes de deux à égalité (1 et 5) : les deux avancent
            choose(alice, 5);
            choose(dave, 5);
            choose(bob, 1);
            choose(carol, 1);
            ticker.advance(EscalierRules.CHOICE_TICKS + EscalierRules.COUNT_TICKS);
            settle();
        }
        ticker.advance(EscalierRules.END_TITLE_TICKS + 5);
        assertEquals(20, field.filled.get(alice));
        assertEquals(20, field.filled.get(dave));
        assertTrue(field.fireworks.containsAll(List.of(alice, dave)));
        assertEquals(1, finishes);
        assertEquals(2, result.get(0).size());
        assertTrue(result.get(0).containsAll(List.of(alice, dave)));
    }

    @Test
    void playersWhoLeaveAreReleasedAndTheGameGoesOnWithTheOthers() {
        start(Set.of());
        toNextRound();
        env.quit(carol);
        ticker.advance(EscalierRules.POLL_TICKS);
        assertEquals(List.of(carol), field.released);
        choose(carol, 3); // ignoré
        choose(alice, 1);
        choose(bob, 3);
        ticker.advance(EscalierRules.CHOICE_TICKS + EscalierRules.COUNT_TICKS);
        settle();
        assertEquals(1, field.filled.get(alice));
        assertEquals(3, field.filled.get(bob));
    }

    @Test
    void everyoneLeavingEndsTheGame() {
        start(Set.of());
        toNextRound();
        env.quit(alice);
        env.quit(bob);
        env.quit(carol);
        ticker.advance(EscalierRules.POLL_TICKS + EscalierRules.END_TITLE_TICKS + 5);
        assertEquals(1, finishes);
    }

    @Test
    void theGameStopsAfterTheRoundCapEvenIfNobodyEverAdvances() {
        start(Set.of());
        for (int round = 0; round < EscalierRules.MAX_ROUNDS; round++) {
            playRound(1, 3, 5); // égalité à trois : personne n'avance
            settle();
        }
        ticker.advance(EscalierRules.END_TITLE_TICKS + 5);
        assertEquals(1, finishes);
        assertEquals(1, result.size(), "tout le monde à égalité à 0 marche");
    }

    @Test
    void stopCleansUpAndNothingRunsAfterwards() {
        EscalierGame game = start(Set.of());
        toNextRound();
        game.stop();
        game.stop();
        assertEquals(2, field.cleanups);
        int gives = field.gives;
        ticker.advance(5000);
        assertEquals(gives, field.gives);
        assertEquals(0, finishes);
    }

    @Test
    void prepareProtectsPlayersBeforeTheStart() {
        EscalierGame game = new EscalierGame(field, display);
        game.prepare(context(Set.of(), List.of(alice, bob, carol)));
        assertEquals(1, field.prepares);
        game.stop();
        assertEquals(1, field.cleanups);
    }

    @Test
    void theNightFallsOnArrivalAndIsKeptByEveryPoll() {
        EscalierGame game = new EscalierGame(field, display);
        game.prepare(context(Set.of(), List.of(alice, bob, carol)));
        assertEquals(1, field.nights, "minuit dès l'arrivée");
        game.start(context(Set.of(), List.of(alice, bob, carol)));
        ticker.advance(EscalierRules.POLL_TICKS * 3);
        assertTrue(field.nights >= 4, "le sondage remet minuit : " + field.nights);
        game.stop();
        assertEquals(1, field.cleanups, "cleanup remet midi côté Paper");
    }

    @Test
    void whenEveryoneChoosesTheSameTheOnlyNonEmptyGroupAdvances() {
        start(Set.of());
        playRound(3, 3, 3);
        settle();
        assertEquals(3, field.filled.get(alice));
        assertEquals(3, field.filled.get(bob));
        assertEquals(3, field.filled.get(carol));
        assertTrue(display.titles.stream().anyMatch(t -> t.to().contains(alice) && t.title().equals("+3 marches")));
    }
}
