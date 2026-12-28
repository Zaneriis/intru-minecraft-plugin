package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.Sounds;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.trouvebloc.PlayerColor;
import com.intrus.minigame.trouvebloc.TrouveBlocField;
import com.intrus.minigame.trouvebloc.TrouveBlocGame;
import com.intrus.minigame.trouvebloc.TrouveBlocRules;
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

class TrouveBlocGameTest {

    /** Monde simulé : note ce qu'on lui demande. */
    private static final class FakeField implements TrouveBlocField {
        int usableRows = 5;
        int loadedRows;
        int loadedPerRow;
        Map<UUID, PlayerColor> colors = Map.of();
        final List<String> attempts = new ArrayList<>();
        final List<UUID> endedTurns = new ArrayList<>();
        final List<String> revealed = new ArrayList<>();
        final List<String> concealed = new ArrayList<>();
        final List<Integer> celebrations = new ArrayList<>();
        final List<UUID> released = new ArrayList<>();
        final Map<UUID, Integer> aim = new HashMap<>();
        final List<String> colorTitles = new ArrayList<>();
        int hints;
        int cleanups;
        int prepares;
        BreakHandler handler = (a, b, c) -> {};

        @Override
        public int usableRows(int players) {
            return usableRows;
        }

        @Override
        public void prepare(List<UUID> players) {
            prepares++;
        }

        @Override
        public void assignColors(Map<UUID, PlayerColor> colors) {
            this.colors = colors;
        }

        @Override
        public void load(int rows, int blocksPerRow) {
            loadedRows = rows;
            loadedPerRow = blocksPerRow;
        }

        @Override
        public void colorTitle(UUID player, String title, String subtitle, PlayerColor color) {
            colorTitles.add(player + "|" + title + "|" + subtitle);
        }

        @Override
        public void beginAttempt(UUID player, int row, PlayerColor color) {
            attempts.add(player + ":" + row);
        }

        @Override
        public void endTurn(UUID player) {
            endedTurns.add(player);
        }

        @Override
        public void reveal(int row, int index, UUID owner, PlayerColor color) {
            revealed.add(row + ":" + index + ":" + owner);
        }

        @Override
        public void conceal(int row, int index) {
            concealed.add(row + ":" + index);
        }

        @Override
        public void onBreak(BreakHandler handler) {
            this.handler = handler;
        }

        @Override
        public int aimedIndex(UUID player, int row) {
            return aim.getOrDefault(player, -1);
        }

        @Override
        public void playHint(UUID player) {
            hints++;
        }

        @Override
        public void celebrate(int row, PlayerColor color) {
            celebrations.add(row);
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
    private TrouveBlocGame game;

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

    /** Lance l'épreuve à trois joueurs et laisse passer le titre d'arrivée : le premier tour est en cours. */
    private void play(Set<UUID> intrus) {
        game = new TrouveBlocGame(field, display, new Random(3));
        game.start(context(intrus, List.of(alice, bob, carol)));
        ticker.advance(TrouveBlocRules.FIRST_TURN_TICKS);
    }

    private int blockOf(UUID id, int row) {
        for (int i = 0; i < 3; i++) {
            if (id.equals(game.ownerOf(row, i))) {
                return i;
            }
        }
        throw new AssertionError("pas de bloc pour ce joueur");
    }

    private final Set<UUID> done = new HashSet<>();

    /** Un bloc qui n'est pas le sien et qui est encore caché (ceux de ceux qui ont fini restent révélés). */
    private int wrongBlock(UUID id, int row) {
        for (int i = 0; i < 3; i++) {
            UUID owner = game.ownerOf(row, i);
            if (!id.equals(owner) && !done.contains(owner)) {
                return i;
            }
        }
        throw new AssertionError("tous les blocs sont à lui");
    }

    private boolean titled(String title) {
        return display.titles.stream().anyMatch(t -> t.title().equals(title));
    }

    private long count(String title) {
        return display.titles.stream().filter(t -> t.title().equals(title)).count();
    }

    /** Le joueur actif se trompe : son tour s'arrête et la main passe. */
    private void failTurn() {
        UUID id = game.activePlayer();
        field.handler.broke(id, 0, wrongBlock(id, 0));
        ticker.advance(TrouveBlocRules.HIDE_AFTER_TICKS + TrouveBlocRules.NEXT_TURN_TICKS);
    }

    /** Passe les tours jusqu'à ce que {@code target} joue, puis le fait finir sans une erreur. */
    private void finishPlayer(UUID target) {
        for (int guard = 0; guard < 60; guard++) {
            UUID id = game.activePlayer();
            if (id == null) {
                return; // l'épreuve est terminée
            }
            if (id.equals(target)) {
                done.add(id);
                for (int row = 0; row < 5; row++) {
                    field.handler.broke(id, row, blockOf(id, row));
                    ticker.advance(row == 4
                            ? TrouveBlocRules.HIDE_AFTER_TICKS + TrouveBlocRules.NEXT_TURN_TICKS
                            : TrouveBlocRules.NEXT_ATTEMPT_TICKS);
                }
                return;
            }
            failTurn();
        }
        throw new AssertionError("le joueur n'a jamais eu la main");
    }

    @Test
    void rowCountDependsOnThePlayerCount() {
        assertEquals(5, TrouveBlocRules.rowsFor(2));
        assertEquals(5, TrouveBlocRules.rowsFor(5));
        assertEquals(4, TrouveBlocRules.rowsFor(6));
        assertEquals(4, TrouveBlocRules.rowsFor(10));
        assertEquals(3, TrouveBlocRules.rowsFor(11));
        assertEquals(3, TrouveBlocRules.rowsFor(15));
    }

    @Test
    void ordinalsAreWrittenInFrench() {
        assertEquals("1er", TrouveBlocRules.ordinal(1));
        assertEquals("2e", TrouveBlocRules.ordinal(2));
        assertEquals("4e", TrouveBlocRules.ordinal(4));
    }

    @Test
    void colorsAreDistinctAndEveryRowHoldsOneBlockPerPlayer() {
        play(Set.of());
        assertEquals(3, new HashSet<>(field.colors.values()).size());
        assertEquals(5, field.loadedRows);
        assertEquals(3, field.loadedPerRow);
        for (int row = 0; row < 5; row++) {
            Set<UUID> owners = new HashSet<>();
            for (int i = 0; i < 3; i++) {
                owners.add(game.ownerOf(row, i));
            }
            assertEquals(Set.of(alice, bob, carol), owners, "un bloc par joueur dans la rangée " + row);
        }
        assertNull(game.ownerOf(0, 3));
        assertEquals(3, field.colorTitles.size());
        assertTrue(field.colorTitles.stream().allMatch(t -> t.contains("Trouve ton bloc") && t.contains("Ta couleur : ■ ")));
        assertTrue(env.broadcasts.stream().anyMatch(m -> m.startsWith("Ordre de passage : ")));
    }

    @Test
    void theFirstColorsGivenAreRedBlueGreenYellow() {
        play(Set.of());
        assertTrue(PlayerColor.PRIORITY.containsAll(field.colors.values()), "trois joueurs : trois des quatre couleurs prioritaires");
        for (int seed = 0; seed < 20; seed++) {
            List<PlayerColor> four = PlayerColor.assign(4, new Random(seed));
            assertEquals(new HashSet<>(PlayerColor.PRIORITY), new HashSet<>(four), "quatre joueurs : exactement rouge, bleu, vert, jaune");
            List<PlayerColor> seven = PlayerColor.assign(7, new Random(seed));
            assertEquals(7, new HashSet<>(seven).size());
            assertTrue(seven.containsAll(PlayerColor.PRIORITY), "les quatre prioritaires sont toujours données");
        }
        assertEquals(15, new HashSet<>(PlayerColor.assign(15, new Random(1))).size());
    }

    @Test
    void fewerRowsArePlayedWhenFewerArePlaced() {
        field.usableRows = 3;
        play(Set.of());
        assertEquals(3, field.loadedRows);
    }

    @Test
    void theGameIsCancelledWithoutAnyUsableRow() {
        field.usableRows = 0;
        play(Set.of());
        ticker.advance(5);
        assertEquals(1, finishes);
        assertEquals(1, result.size(), "tous ex æquo");
        assertEquals(3, result.get(0).size());
    }

    @Test
    void theIntrusLearnsHisPowerAndNobodyElseDoes() {
        play(Set.of(bob));
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().contains("un son t'avertit")));
        assertFalse(display.actionBars.stream().anyMatch(a -> !a.to().equals(Set.of(bob)) && a.text().contains("un son t'avertit")));
    }

    @Test
    void theFirstTurnStartsAfterTheArrivalTitleAndGivesTheHandToOnePlayer() {
        game = new TrouveBlocGame(field, display, new Random(3));
        game.start(context(Set.of(), List.of(alice, bob, carol)));
        assertNull(game.activePlayer(), "personne ne joue pendant le titre d'arrivée");
        ticker.advance(TrouveBlocRules.FIRST_TURN_TICKS);
        UUID first = game.activePlayer();
        assertNotNull(first);
        assertEquals(List.of(first + ":0"), field.attempts);
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(first)) && t.title().equals("À toi !")));
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.BONBLOC_ANNOUNCE)));
        assertTrue(display.countdowns.stream().anyMatch(c -> c.startsWith("Tour de ")), display.countdowns.toString());
    }

    @Test
    void theLastThreeSecondsOfATurnAreTicked() {
        game = new TrouveBlocGame(field, display, new Random(3));
        game.start(context(Set.of(), List.of(alice, bob, carol)));
        ticker.advance(TrouveBlocRules.FIRST_TURN_TICKS);
        long before = display.sounds.stream().filter(s -> s.key().equals(Sounds.BONBLOC_TICK)).count();
        ticker.advance(TrouveBlocRules.TURN_TICKS - TrouveBlocRules.TICK_SECONDS * 20L - 1);
        assertEquals(before, display.sounds.stream().filter(s -> s.key().equals(Sounds.BONBLOC_TICK)).count(), "pas de tic avant");
        ticker.advance(1 + 20L * TrouveBlocRules.TICK_SECONDS - 1);
        assertEquals(before + TrouveBlocRules.TICK_SECONDS,
                display.sounds.stream().filter(s -> s.key().equals(Sounds.BONBLOC_TICK)).count(), "un tic par seconde");
    }

    @Test
    void findingYourBlockMovesYouToTheNextRowRightAway() {
        play(Set.of());
        UUID id = game.activePlayer();
        field.handler.broke(id, 0, blockOf(id, 0));
        assertTrue(titled("Trouvé !"));
        assertEquals("Rangée 1/5", display.titles.stream().filter(t -> t.title().equals("Trouvé !")).findFirst().orElseThrow().subtitle());
        assertTrue(field.revealed.get(0).endsWith(":" + id));
        ticker.advance(TrouveBlocRules.NEXT_ATTEMPT_TICKS);
        assertEquals(id + ":1", field.attempts.get(1));
        assertEquals(id, game.activePlayer());
        assertTrue(field.concealed.isEmpty(), "rien n'est recaché tant que le tour continue");
    }

    @Test
    void aMistakeEndsTheTurnThenHidesEverythingRevealedThatTurn() {
        play(Set.of());
        UUID id = game.activePlayer();
        field.handler.broke(id, 0, blockOf(id, 0));
        ticker.advance(TrouveBlocRules.NEXT_ATTEMPT_TICKS);
        int wrong = wrongBlock(id, 1);
        UUID culprit = game.ownerOf(1, wrong);
        field.handler.broke(id, 1, wrong);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Raté")
                && t.subtitle().equals("C'était le bloc de " + env.name(culprit) + " · retour à la rangée 1")));
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.TIR_MISS)));
        assertTrue(field.concealed.isEmpty());
        ticker.advance(TrouveBlocRules.HIDE_AFTER_TICKS);
        assertEquals(2, field.concealed.size(), "le bloc trouvé et le bloc raté redeviennent cachés");
        assertEquals(List.of(id), field.endedTurns);
        ticker.advance(TrouveBlocRules.NEXT_TURN_TICKS);
        assertNotEquals(id, game.activePlayer(), "la main passe");
        assertNotNull(game.activePlayer());
    }

    @Test
    void afterAMistakeThePlayerStartsAgainFromTheFirstRow() {
        play(Set.of());
        UUID id = game.activePlayer();
        failTurn();
        failTurn();
        failTurn();
        assertEquals(id, game.activePlayer(), "le tour de table est revenu");
        assertTrue(field.attempts.get(field.attempts.size() - 1).equals(id + ":0"));
    }

    @Test
    void clicksFromOtherPlayersOrOnTheWrongRowAreIgnored() {
        play(Set.of());
        UUID id = game.activePlayer();
        UUID other = id.equals(alice) ? bob : alice;
        field.handler.broke(other, 0, 0);
        assertTrue(field.revealed.isEmpty());
        field.handler.broke(id, 1, 0);
        assertTrue(field.revealed.isEmpty(), "ce n'est pas sa rangée");
        field.handler.broke(id, 0, 5);
        assertTrue(field.revealed.isEmpty(), "hors plateau");
        field.handler.broke(id, 0, 0);
        assertEquals(1, field.revealed.size());
        field.handler.broke(id, 0, 1);
        assertEquals(1, field.revealed.size(), "un seul bloc par essai");
    }

    @Test
    void timeRunningOutLosesTheTurnAndSendsTheMainPlayerBackToRowOne() {
        play(Set.of());
        UUID id = game.activePlayer();
        field.handler.broke(id, 0, blockOf(id, 0));
        ticker.advance(TrouveBlocRules.NEXT_ATTEMPT_TICKS);
        ticker.advance(TrouveBlocRules.TURN_TICKS);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Temps écoulé") && t.subtitle().equals("Tour perdu")));
        ticker.advance(TrouveBlocRules.HIDE_AFTER_TICKS);
        assertEquals(List.of(id), field.endedTurns);
        assertEquals(1, field.concealed.size(), "le bloc trouvé est recaché aussi");
        ticker.advance(TrouveBlocRules.NEXT_TURN_TICKS);
        assertNotEquals(id, game.activePlayer());
    }

    @Test
    void theTenSecondsRestartForEachRow() {
        play(Set.of());
        UUID id = game.activePlayer();
        ticker.advance(TrouveBlocRules.TURN_TICKS - 20);
        field.handler.broke(id, 0, blockOf(id, 0));
        ticker.advance(TrouveBlocRules.NEXT_ATTEMPT_TICKS + TrouveBlocRules.TURN_TICKS - 20);
        assertEquals(id, game.activePlayer(), "dix secondes toutes neuves sur la rangée 2");
        assertFalse(titled("Temps écoulé"));
        ticker.advance(20);
        assertTrue(titled("Temps écoulé"));
    }

    @Test
    void aFinishedPlayerKeepsAllHisBlocksRevealedAndStopsPlaying() {
        play(Set.of());
        UUID target = game.activePlayer();
        finishPlayer(target);
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(target))
                && t.title().equals("Terminé !") && t.subtitle().equals("Tu finis 1er")));
        assertTrue(env.broadcasts.stream().anyMatch(m -> m.contains("a fini 1er")));
        assertEquals(List.of(4), field.celebrations, "feu d'artifice au-dessus de la dernière rangée");
        long reveals = field.revealed.stream().filter(r -> r.endsWith(":" + target)).count();
        assertEquals(5, reveals, "ses 5 blocs sont montrés (chacun une seule fois)");
        assertEquals(0, field.concealed.stream().filter(c -> {
            String[] p = c.split(":");
            return target.equals(game.ownerOf(Integer.parseInt(p[0]), Integer.parseInt(p[1])));
        }).count(), "ses blocs ne sont jamais recachés");
        for (int i = 0; i < 8 && game.activePlayer() != null; i++) {
            assertNotEquals(target, game.activePlayer());
            failTurn();
        }
    }

    @Test
    void aFinishedPlayersRevealedBlockCannotBeBrokenAgain() {
        play(Set.of());
        UUID target = game.activePlayer();
        finishPlayer(target);
        UUID id = game.activePlayer();
        int before = field.revealed.size();
        field.handler.broke(id, 0, blockOf(target, 0));
        assertEquals(before, field.revealed.size());
    }

    @Test
    void theGameEndsWhenAllButOneHaveFinishedAndTheRankingFollowsTheFinishOrder() {
        play(Set.of());
        UUID first = game.activePlayer();
        finishPlayer(first);
        UUID second = game.activePlayer();
        assertNotNull(second);
        finishPlayer(second);
        assertNull(game.activePlayer());
        assertEquals(0, finishes, "le titre de fin se lit d'abord");
        UUID last = List.of(alice, bob, carol).stream().filter(p -> !p.equals(first) && !p.equals(second)).findFirst().orElseThrow();
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(last)) && t.title().equals("Fin !") && t.subtitle().equals("Tu finis 3e")));
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.END_SFX)));
        ticker.advance(TrouveBlocRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(first), List.of(second), List.of(last)), result);
    }

    @Test
    void thereIsNoLimitOnTheNumberOfTurns() {
        play(Set.of());
        for (int i = 0; i < 40; i++) {
            failTurn();
        }
        assertEquals(0, finishes);
        assertNotNull(game.activePlayer());
    }

    @Test
    void theIntrusHearsANoteOnceEachTimeHeAimsAtHisOwnBlock() {
        UUID intrus = bob;
        play(Set.of(intrus));
        while (!intrus.equals(game.activePlayer())) {
            failTurn();
        }
        int mine = blockOf(intrus, 0);
        int other = wrongBlock(intrus, 0);
        field.aim.put(intrus, other);
        ticker.advance(TrouveBlocRules.POLL_TICKS);
        assertEquals(0, field.hints, "pas de note sur le bloc d'un autre");
        field.aim.put(intrus, mine);
        ticker.advance(TrouveBlocRules.POLL_TICKS);
        assertEquals(1, field.hints);
        ticker.advance(TrouveBlocRules.POLL_TICKS * 3);
        assertEquals(1, field.hints, "une fois par visée");
        field.aim.put(intrus, -1);
        ticker.advance(TrouveBlocRules.POLL_TICKS);
        field.aim.put(intrus, mine);
        ticker.advance(TrouveBlocRules.POLL_TICKS);
        assertEquals(2, field.hints, "à chaque fois que la visée y revient");
    }

    @Test
    void thePowerOnlyWorksForTheIntrusAndDuringHisTurn() {
        play(Set.of(bob));
        UUID id = game.activePlayer();
        if (id.equals(bob)) {
            failTurn();
            id = game.activePlayer();
        }
        field.aim.put(id, blockOf(id, 0));
        ticker.advance(TrouveBlocRules.POLL_TICKS * 3);
        assertEquals(0, field.hints, "un joueur ordinaire n'entend rien");
        field.aim.put(bob, blockOf(bob, 0));
        ticker.advance(TrouveBlocRules.POLL_TICKS * 3);
        assertEquals(0, field.hints, "l'intrus n'entend rien quand ce n'est pas son tour");
    }

    @Test
    void theActivePlayerLeavingEndsTheTurnWithoutPenaltyAndTheGameGoesOn() {
        play(Set.of());
        UUID id = game.activePlayer();
        field.handler.broke(id, 0, blockOf(id, 0));
        ticker.advance(TrouveBlocRules.NEXT_ATTEMPT_TICKS);
        env.quit(id);
        ticker.advance(TrouveBlocRules.POLL_TICKS);
        assertTrue(field.released.contains(id));
        assertEquals(1, field.concealed.size(), "ce qu'il avait révélé est recaché");
        ticker.advance(TrouveBlocRules.NEXT_TURN_TICKS);
        assertNotNull(game.activePlayer());
        assertNotEquals(id, game.activePlayer());
        for (int i = 0; i < 10; i++) {
            failTurn();
            assertNotEquals(id, game.activePlayer());
        }
    }

    @Test
    void leavingWhileTheTurnIsAlreadyEndingDoesNotStartTwoTurns() {
        play(Set.of());
        UUID id = game.activePlayer();
        field.handler.broke(id, 0, wrongBlock(id, 0));
        env.quit(id);
        ticker.advance(TrouveBlocRules.POLL_TICKS);
        int before = field.attempts.size();
        ticker.advance(TrouveBlocRules.HIDE_AFTER_TICKS + TrouveBlocRules.NEXT_TURN_TICKS + 10);
        assertEquals(before + 1, field.attempts.size(), "un seul tour suivant");
        UUID next = game.activePlayer();
        assertNotNull(next);
        assertNotEquals(id, next);
        ticker.advance(5);
        assertEquals(next, game.activePlayer());
        assertEquals(before + 1, field.attempts.size());
    }

    @Test
    void whenOnlyOnePlayerIsLeftTheGameEndsAndTheOthersAreRankedAfterTheFinishers() {
        play(Set.of());
        UUID first = game.activePlayer();
        finishPlayer(first);
        UUID next = game.activePlayer();
        UUID gone = List.of(alice, bob, carol).stream().filter(p -> !p.equals(first) && !p.equals(next)).findFirst().orElseThrow();
        env.quit(gone);
        ticker.advance(TrouveBlocRules.TURN_TICKS + 200);
        assertEquals(1, finishes);
        assertEquals(List.of(first), result.get(0));
        assertFalse(result.stream().anyMatch(g -> g.contains(gone)), "le parti est classé dernier par la partie");
    }

    @Test
    void aLonePlayerPlaysUntilHeFinishes() {
        game = new TrouveBlocGame(field, display, new Random(1));
        game.start(context(Set.of(), List.of(alice)));
        ticker.advance(TrouveBlocRules.FIRST_TURN_TICKS);
        assertEquals(alice, game.activePlayer());
        for (int row = 0; row < 5; row++) {
            int idx = 0;
            field.handler.broke(alice, row, idx);
            ticker.advance(TrouveBlocRules.NEXT_ATTEMPT_TICKS);
        }
        ticker.advance(TrouveBlocRules.HIDE_AFTER_TICKS + TrouveBlocRules.NEXT_TURN_TICKS + TrouveBlocRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice)), result);
    }

    @Test
    void stopCleansUpAndNothingMoreHappensAfterwards() {
        play(Set.of());
        UUID id = game.activePlayer();
        game.stop();
        game.stop();
        assertEquals(2, field.cleanups, "idempotent");
        field.handler.broke(id, 0, 0);
        ticker.advance(2000);
        assertEquals(0, finishes);
        assertTrue(field.revealed.isEmpty());
    }

    @Test
    void stopAfterPrepareButBeforeStartIsTolerated() {
        game = new TrouveBlocGame(field, display, new Random(1));
        game.prepare(context(Set.of(), List.of(alice, bob, carol)));
        assertEquals(1, field.prepares);
        game.stop();
        assertEquals(1, field.cleanups);
    }
}
