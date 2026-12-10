package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.config.GameSettings;
import com.intrus.config.GameSettings.IntrusMode;
import com.intrus.display.Sounds;
import com.intrus.minigame.DummyMiniGame;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.vote.HitVote;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Le vote par coup : annonce, 30 s, vote changeable, croix/check, barre d'action, puis dépouillement. */
class HitVoteTest {

    private FakeEnvironment env;
    private ManualTicker ticker;
    private RecordingDisplay display;
    private HitVote vote;
    private UUID alice;
    private UUID bob;
    private UUID carol;
    private UUID spectator;
    private final List<Map<UUID, UUID>> results = new ArrayList<>();
    private Collection<UUID> whoVoted;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        display = new RecordingDisplay();
        vote = new HitVote(display, () -> 30);
        alice = env.join("Alice");
        bob = env.join("Bob");
        carol = env.join("Carol");
        spectator = env.join("Spectateur");
    }

    private void start() {
        vote.start(List.of(alice, bob, carol), Set.of(alice), env, ticker, (votes, voters) -> {
            results.add(votes);
            whoVoted = voters;
        });
    }

    private void open() {
        start();
        ticker.advance(HitVote.INTRO_TICKS);
    }

    @Test
    void theVoteIsAnnouncedThreeSecondsAfterTheArrival() {
        start();
        ticker.advance(HitVote.INTRO_TICKS - 1);
        assertFalse(env.said("Qui est l'intrus"));
        assertFalse(vote.isVoting(bob));
        ticker.advance(1);
        assertTrue(env.said("Qui est l'intrus"));
        assertEquals(1, display.titles.size());
        assertEquals("Qui est l'intrus ?", display.titles.get(0).title());
        assertEquals("Frappe le joueur pour l'accuser", display.titles.get(0).subtitle());
        assertTrue(vote.isVoting(bob));
        assertFalse(vote.isVoting(spectator));
        // Compte à rebours de 30 s en boss bar pour tout le monde (spectateur compris), son d'appel.
        assertEquals(List.of("Vote:600"), display.countdowns);
        assertEquals(1, display.soundCount(Sounds.VOTE_CALL));
    }

    @Test
    void everyoneStartsWithACrossAndHitsTurnIntoChecks() {
        open();
        assertEquals(Set.of(), display.marks.get(display.marks.size() - 1));
        assertTrue(vote.hit(bob, alice));
        assertEquals(Set.of(bob), display.marks.get(display.marks.size() - 1));
        assertTrue(vote.hit(carol, alice));
        assertEquals(Set.of(bob, carol), display.marks.get(display.marks.size() - 1));
        assertEquals(2, display.soundCount(Sounds.VOTE_CAST));
    }

    @Test
    void anAccusedPlayerGlowsForTheAccuserOnlyAndItEndsWithTheVote() {
        open();
        assertTrue(vote.hit(bob, alice));
        assertEquals(Map.of(bob, alice), display.accusations.get(display.accusations.size() - 1));
        assertTrue(vote.hit(bob, carol));
        assertEquals(Map.of(bob, carol), display.accusations.get(display.accusations.size() - 1));
        assertTrue(vote.hit(carol, alice));
        assertEquals(Map.of(bob, carol, carol, alice), display.accusations.get(display.accusations.size() - 1));
        assertEquals(0, display.accusationsCleared);
        ticker.advance(30 * 20);
        assertEquals(1, display.accusationsCleared);
    }

    @Test
    void theActionBarTellsWhatToDoThenWhoIsAccused() {
        open();
        assertTrue(display.actionBars.stream()
                .anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().equals("Frappe le joueur que tu accuses")));
        vote.hit(bob, alice);
        assertTrue(display.actionBars.stream()
                .anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().equals("Joueur accusé : Alice")));
        // Renvoyée chaque seconde pour ne pas disparaître.
        display.actionBars.clear();
        ticker.advance(HitVote.REFRESH_TICKS);
        assertTrue(display.actionBars.stream()
                .anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().equals("Joueur accusé : Alice")));
        assertTrue(display.actionBars.stream()
                .anyMatch(a -> a.to().equals(Set.of(carol)) && a.text().equals("Frappe le joueur que tu accuses")));
    }

    @Test
    void aVoteCanBeChangedUntilTheEnd() {
        open();
        vote.hit(bob, carol);
        vote.hit(bob, alice);
        ticker.advance(30 * 20 - 1);
        assertTrue(results.isEmpty());
        ticker.advance(1);
        assertEquals(1, results.size());
        assertEquals(Map.of(bob, alice), results.get(0));
        assertEquals(Set.of(alice, bob, carol), Set.copyOf(whoVoted));
    }

    @Test
    void theVoteEndsEarlyOnceEveryoneIncludingTheIntrusHasVoted() {
        open();
        vote.hit(bob, alice);
        vote.hit(carol, alice);
        ticker.advance(HitVote.ALL_VOTED_TICKS + 100);
        assertTrue(results.isEmpty(), "l'intrus n'a pas encore voté : le chrono continue");
        vote.hit(alice, bob);
        // Un court délai pour voir le dernier vote, puis le dépouillement : bien avant les 30 s.
        ticker.advance(HitVote.ALL_VOTED_TICKS - 1);
        assertTrue(results.isEmpty());
        ticker.advance(1);
        assertEquals(1, results.size());
        assertEquals(Map.of(bob, alice, carol, alice, alice, bob), results.get(0));
        assertEquals(0, ticker.pending());
    }

    @Test
    void aVoteCanStillBeChangedDuringTheShortDelayAfterTheLastVote() {
        open();
        vote.hit(bob, alice);
        vote.hit(carol, alice);
        vote.hit(alice, bob);
        ticker.advance(HitVote.ALL_VOTED_TICKS / 2);
        vote.hit(carol, bob);
        ticker.advance(HitVote.ALL_VOTED_TICKS);
        assertEquals(1, results.size());
        assertEquals(bob, results.get(0).get(carol));
    }

    @Test
    void aVoterWhoLeftIsNotWaitedForButTheIntrusIs() {
        open();
        env.quit(carol);
        vote.hit(bob, alice);
        ticker.advance(HitVote.ALL_VOTED_TICKS);
        assertTrue(results.isEmpty(), "l'intrus n'a pas voté");
        vote.hit(alice, bob);
        ticker.advance(HitVote.ALL_VOTED_TICKS);
        assertEquals(1, results.size());
        assertEquals(Map.of(bob, alice, alice, bob), results.get(0));
    }

    @Test
    void hitsOutsideTheVoteOrFromSpectatorsAreIgnored() {
        start();
        assertFalse(vote.hit(bob, alice)); // l'annonce n'a pas encore eu lieu
        ticker.advance(HitVote.INTRO_TICKS);
        assertFalse(vote.hit(spectator, alice)); // pas un joueur de la partie
        assertTrue(vote.hit(bob, spectator)); // le coup est un vote en cours mais n'a aucun effet
        assertTrue(vote.hit(bob, bob)); // se frapper soi-même n'a pas de sens non plus
        ticker.advance(30 * 20);
        assertEquals(Map.of(), results.get(0));
    }

    @Test
    void noHitIsAVoteOnceTheVoteHasEnded() {
        open();
        ticker.advance(30 * 20);
        assertFalse(vote.isVoting(bob));
        assertFalse(vote.hit(bob, alice));
        assertTrue(display.marksCleared >= 1);
        assertTrue(display.cleared >= 1); // boss bar retirée
    }

    @Test
    void cancelStopsTheVoteWithoutResultAndCleansTheScreen() {
        open();
        vote.hit(bob, alice);
        vote.cancel();
        assertFalse(vote.isVoting(bob));
        assertTrue(display.marksCleared >= 1);
        ticker.advance(100_000);
        assertTrue(results.isEmpty());
        assertNull(whoVoted);
    }

    @Test
    void cancelBeforeTheAnnouncementNeverAnnounces() {
        start();
        vote.cancel();
        ticker.advance(100_000);
        assertFalse(env.said("Qui est l'intrus"));
        assertTrue(display.countdowns.isEmpty());
    }

    // ---------------------------------------- dans une partie complète

    private GameSession session(HitVote hitVote) {
        MiniGameRegistry registry = new MiniGameRegistry();
        DummyMiniGame.registerIn(registry);
        GameSettings settings =
                new GameSettings(1, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, true, 3, 30, false);
        return new GameSession(
                settings, env, ticker, registry, hitVote, display, Teleporter.NONE, new Random(5),
                List.of(alice, bob, carol), registry.draw(new Random(1), 1), 2, () -> {});
    }

    @Test
    void goodVotesRevealTheIntrusAndMovePointsInAFullGame() {
        GameSession s = session(vote);
        s.start();
        ticker.autoReady(() -> s, env);
        for (int i = 0; i < 100_000 && !vote.isVoting(alice) && !s.isOver(); i++) {
            ticker.advance(1);
        }
        assertEquals(GameSession.Phase.VOTE, s.phase());
        // Les points de placement de l'épreuve sont déjà versés : on ne compare que les transferts du vote.
        Map<UUID, Integer> before = Map.copyOf(s.scores().snapshot());
        UUID intrus = s.intrus().iterator().next();
        List<UUID> others = List.of(alice, bob, carol).stream().filter(p -> !p.equals(intrus)).toList();
        // Un innocent se trompe d'abord puis corrige, l'autre s'abstient, l'intrus accuse quelqu'un (sans effet).
        vote.hit(others.get(0), others.get(1));
        vote.hit(others.get(0), intrus);
        vote.hit(intrus, others.get(0));
        ticker.advance(30 * 20);
        // Révélation : l'intrus brille en rouge, sous-titre pour tout le monde.
        assertEquals(1, display.highlights.stream().filter(RecordingDisplay.Highlight::on).count());
        assertEquals(Set.of(intrus), display.highlights.get(0).to());
        assertTrue(display.titles.stream().anyMatch(t -> t.subtitle().equals("L'intrus était : " + env.name(intrus))));
        assertTrue(env.said(env.name(intrus) + " donne 20 points à " + env.name(others.get(0))));
        assertTrue(env.said(env.name(others.get(1)) + " perd 20 points (pas de vote)"));
        assertEquals(before.get(intrus) - 20, s.scores().get(intrus));
        assertEquals(before.get(others.get(0)) + 20, s.scores().get(others.get(0)));
        assertEquals(before.get(others.get(1)) - 20, s.scores().get(others.get(1)));
        // Un faisceau part de l'intrus vers le seul innocent qui l'a bien désigné (pas vers l'abstentionniste).
        assertEquals(List.of(new RecordingDisplay.Beam(intrus, Set.of(others.get(0)))), display.beams);
        // La lueur est retirée avant la fin de la partie.
        ticker.advance(100_000);
        assertTrue(s.isOver());
        assertEquals(1, display.highlights.stream().filter(h -> !h.on()).count());
    }

    @Test
    void skipDuringTheVoteCancelsItAndSkipsToTheNextStep() {
        GameSession s = session(vote);
        s.start();
        ticker.autoReady(() -> s, env);
        for (int i = 0; i < 100_000 && !vote.isVoting(alice) && !s.isOver(); i++) {
            ticker.advance(1);
        }
        s.skip();
        assertFalse(vote.isVoting(alice));
        assertTrue(display.marksCleared >= 1);
        ticker.advance(100_000);
        assertTrue(s.isOver());
        assertTrue(results.isEmpty()); // le vote annulé ne rend jamais de résultat
    }
}
