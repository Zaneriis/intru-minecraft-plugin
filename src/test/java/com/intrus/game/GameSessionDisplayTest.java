package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.config.GameSettings;
import com.intrus.config.GameSettings.IntrusMode;
import com.intrus.display.PresenterPose;
import com.intrus.display.Sounds;
import com.intrus.minigame.DummyMiniGame;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.vote.VotePhase;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Ce que la partie montre et fait entendre, et sous quel fondu elle téléporte. */
class GameSessionDisplayTest {

    private FakeEnvironment env;
    private ManualTicker ticker;
    private RecordingDisplay display;
    private MiniGameRegistry registry;
    private UUID alice;
    private UUID bob;
    private UUID carol;
    private UUID spectator;
    private final List<String> teleports = new ArrayList<>();

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        display = new RecordingDisplay();
        registry = new MiniGameRegistry();
        DummyMiniGame.registerIn(registry);
        alice = env.join("Alice");
        bob = env.join("Bob");
        carol = env.join("Carol");
        spectator = env.join("Spectateur");
    }

    private GameSession session(int rounds) {
        GameSettings settings =
                new GameSettings(rounds, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, true, 30, false);
        Teleporter teleporter = new Teleporter() {
            @Override
            public void toCouncil(Collection<UUID> everyone) {
                teleports.add("conseil:" + everyone.size() + ":noir=" + lastBlack());
            }

            @Override
            public void toArena(String gameId, Collection<UUID> players, Collection<UUID> spectators) {
                teleports.add("arene:" + gameId + ":" + players.size() + "+" + spectators.size() + ":noir=" + lastBlack());
            }
        };
        return new GameSession(
                settings, env, ticker, registry, VotePhase.NONE, display, teleporter, new Random(5),
                List.of(alice, bob, carol), registry.draw(new Random(1), rounds), 2, () -> {});
    }

    private boolean lastBlack() {
        return !display.blacks.isEmpty() && display.blacks.get(display.blacks.size() - 1);
    }

    @Test
    void everyTeleportationHappensWhileTheScreenIsBlack() {
        GameSession s = session(2);
        s.start();
        ticker.autoReady(() -> s, env);
        ticker.advance(100_000);
        assertTrue(s.isOver());
        assertFalse(teleports.isEmpty());
        teleports.forEach(t -> assertTrue(t.endsWith("noir=true"), t));
        // Chaque fondu vers le noir est suivi de son retour : l'écran n'est jamais laissé noir.
        long on = display.blacks.stream().filter(b -> b).count();
        long off = display.blacks.stream().filter(b -> !b).count();
        assertEquals(on, off);
        assertFalse(lastBlack());
    }

    @Test
    void pointsUnderTheNamesAreShownInTheCouncilOnlyAndClearedAtTheEnd() {
        GameSession s = session(2);
        s.start();
        ticker.autoReady(() -> s, env);
        ticker.advance(100_000);
        assertTrue(s.isOver());
        // Visibles à l'arrivée au conseil, cachés à chacune des deux arrivées dans l'arène, rendus au vote.
        assertTrue(display.scoreVisibility.get(0));
        assertEquals(2, display.scoreVisibility.stream().filter(v -> !v).count());
        assertTrue(display.scoreVisibility.contains(true));
        // Les valeurs affichées sont celles du tableau de score, pour tous les joueurs.
        assertEquals(Set.of(alice, bob, carol), display.scoreUpdates.get(display.scoreUpdates.size() - 1).keySet());
        assertEquals(1, display.scoresCleared);
        // Les points du dernier vote sont aussi montrés : la dernière mise à jour est le score final.
        assertEquals(s.scores().snapshot(), display.scoreUpdates.get(display.scoreUpdates.size() - 1));
    }

    @Test
    void stoppingTheGameClearsThePointsUnderTheNames() {
        GameSession s = session(2);
        s.start();
        ticker.advance(100);
        s.stop();
        assertEquals(1, display.scoresCleared);
    }

    @Test
    void teleportsGoToTheCouncilThenTheArenaThenBackToTheCouncil() {
        GameSession s = session(1);
        s.start();
        ticker.autoReady(() -> s, env);
        ticker.advance(100_000);
        assertEquals(3, teleports.size());
        assertTrue(teleports.get(0).startsWith("conseil:4"), teleports.get(0)); // spectateur compris
        assertTrue(teleports.get(1).startsWith("arene:test-"), teleports.get(1));
        assertTrue(teleports.get(1).contains(":3+1:"), teleports.get(1)); // 3 joueurs, 1 spectateur
        assertTrue(teleports.get(2).startsWith("conseil:4"), teleports.get(2));
    }

    @Test
    void presenterSpeaksEachLineWithTheTalkSoundThenHandsOverToTheWheel() {
        GameSession s = session(1);
        s.start();
        ticker.advance(2 * GameSession.FADE_TICKS + GameSession.COUNCIL_PAUSE_TICKS + 1);
        assertTrue(display.countdowns.isEmpty(), "plus de boss bar d'attente");
        // Première phrase : son joué tout de suite, poses « parle » dans l'ordre, puis repos.
        assertEquals(1, display.sounds.stream().filter(x -> x.key().equals(Sounds.PRESENTER_TALK)).count());
        assertEquals(PresenterPose.TALK_1, display.presenterPoses.get(0));
        ticker.advance(Presenter.POSE_TICKS);
        assertEquals(PresenterPose.TALK_2, display.presenterPoses.get(1));
        ticker.advance(Presenter.POSE_TICKS);
        assertEquals(PresenterPose.TALK_3, display.presenterPoses.get(2));
        ticker.advance(Presenter.TALK_TICKS); // le son est fini : retour au repos
        assertEquals(PresenterPose.QUIET, display.presenterPoses.get(display.presenterPoses.size() - 1));
        // Toutes les phrases passent par le chat, et la roue prend la suite.
        ticker.advance(Presenter.totalTicks() + GameSession.COUNCIL_PAUSE_TICKS + GameSession.ATTRIBUTION_TITLE_TICKS
                + GameSession.ROLE_TICKS + GameSession.PRE_WHEEL_TICKS);
        assertEquals(Presenter.LINES.size(),
                display.sounds.stream().filter(x -> x.key().equals(Sounds.PRESENTER_TALK)).count());
        assertTrue(display.presenterCleared >= 1);
        assertEquals(GameSession.Phase.WHEEL, s.phase());
    }

    @Test
    void skippingThePresentationStopsThePresenter() {
        GameSession s = session(1);
        s.start();
        ticker.advance(2 * GameSession.FADE_TICKS + GameSession.COUNCIL_PAUSE_TICKS + 1);
        int before = display.presenterCleared;
        s.skip();
        assertTrue(display.presenterCleared > before);
        assertTrue(display.stoppedSounds.contains(Sounds.PRESENTER_TALK));
    }

    @Test
    void skippingDuringTheArrivalPauseNeverStartsThePresenter() {
        GameSession s = session(1);
        s.start();
        ticker.advance(2 * GameSession.FADE_TICKS + 1); // arrivé, le présentateur n'a pas encore parlé
        assertEquals(0, display.soundCount(Sounds.PRESENTER_TALK));
        s.skip();
        ticker.advance(GameSession.COUNCIL_PAUSE_TICKS + Presenter.totalTicks());
        assertEquals(0, display.soundCount(Sounds.PRESENTER_TALK));
    }

    @Test
    void onlyTheIntrusGetsTheRoleTitleAndSound() {
        GameSession s = session(1);
        s.start();
        ticker.advance(2 * GameSession.FADE_TICKS + GameSession.COUNCIL_PAUSE_TICKS + Presenter.totalTicks()
                + GameSession.COUNCIL_PAUSE_TICKS + GameSession.ATTRIBUTION_TITLE_TICKS + 1);
        UUID intrus = s.intrus().iterator().next();
        RecordingDisplay.Title role = display.titles.stream()
                .filter(t -> t.title().equals("Tu es l'intrus"))
                .findFirst()
                .orElseThrow();
        assertEquals(Set.of(intrus), role.to());
        RecordingDisplay.Title notRole = display.titles.stream()
                .filter(t -> t.title().equals("Tu n'es pas l'intrus"))
                .findFirst()
                .orElseThrow();
        assertFalse(notRole.to().contains(intrus));
        assertFalse(notRole.to().isEmpty());
        RecordingDisplay.Sound sound = display.sounds.stream()
                .filter(x -> x.key().equals(Sounds.ROLE))
                .findFirst()
                .orElseThrow();
        assertEquals(Set.of(intrus), sound.to());
    }

    @Test
    void theRoleTitleStaysAloneOnScreenBeforeTheWheelStarts() {
        GameSession s = session(1);
        s.start();
        ticker.advance(2 * GameSession.FADE_TICKS + GameSession.COUNCIL_PAUSE_TICKS + Presenter.totalTicks()
                + GameSession.COUNCIL_PAUSE_TICKS + 1);
        // D'abord « Attribution de l'intrus : » pour tout le monde, sans rôle encore.
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Attribution de l'intrus :")));
        assertTrue(display.titles.stream().noneMatch(t -> t.title().equals("Tu es l'intrus")));
        ticker.advance(GameSession.ATTRIBUTION_TITLE_TICKS);
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Tu es l'intrus")));
        assertTrue(display.wheels.isEmpty());
        ticker.advance(GameSession.ROLE_TICKS + GameSession.PRE_WHEEL_TICKS - 2);
        assertTrue(display.wheels.isEmpty());
        ticker.advance(1);
        assertFalse(display.wheels.isEmpty());
    }

    @Test
    void theFinalRevealStaysOnScreenBeforeTheWinnerIsAnnounced() {
        GameSession s = session(1);
        s.start();
        ticker.autoReady(() -> s, env);
        for (int i = 0; i < 100_000 && display.soundCount(Sounds.REVEAL) == 0; i++) {
            ticker.advance(1);
        }
        assertEquals(1, display.soundCount(Sounds.REVEAL));
        assertEquals(0, display.soundCount(Sounds.VICTORY));
        assertFalse(s.isOver());
        ticker.advance(GameSession.BETWEEN_ROUNDS_TICKS - 1);
        assertEquals(0, display.soundCount(Sounds.VICTORY));
        ticker.advance(1);
        assertEquals(1, display.soundCount(Sounds.VICTORY));
        assertTrue(s.isOver());
    }

    /** Avance jusqu'à ce que les joueurs puissent cliquer « prêt ». */
    private GameSession sessionWaitingForReady() {
        GameSession s = session(1);
        s.start();
        for (int i = 0; i < 100_000 && display.readies.isEmpty(); i++) {
            ticker.advance(1);
        }
        assertEquals(GameSession.Phase.BRIEFING, s.phase());
        return s;
    }

    @Test
    void everyoneReadyStartsACountdownThenTheGame() {
        GameSession s = sessionWaitingForReady();
        assertEquals(Set.of(), display.readies.get(0));
        assertTrue(s.toggleReady(alice));
        assertTrue(s.toggleReady(bob));
        assertFalse(s.toggleReady(spectator)); // un spectateur ne joue pas
        assertTrue(display.countdowns.stream().noneMatch(c -> c.startsWith("L'épreuve démarre")));
        assertTrue(s.toggleReady(carol));
        assertEquals(Set.of(alice, bob, carol), display.readies.get(display.readies.size() - 1));
        // Le son d'attente retentit tout de suite, le 3, 2, 1 démarre 2,5 s plus tard.
        assertEquals(1, display.soundCount(Sounds.PRE_CHRONO));
        assertTrue(display.countdowns.stream().noneMatch(c -> c.startsWith("L'épreuve démarre")));
        ticker.advance(GameSession.PRE_COUNTDOWN_TICKS);
        assertTrue(display.countdowns.contains("L'épreuve démarre:" + GameSession.COUNTDOWN_TICKS));
        ticker.advance(GameSession.COUNTDOWN_TICKS - 1);
        assertEquals(GameSession.Phase.BRIEFING, s.phase());
        ticker.advance(1);
        assertEquals(GameSession.Phase.RUNNING, s.phase());
        assertTrue(display.readyCleared >= 1);
        assertFalse(s.toggleReady(alice)); // trop tard
        // 3, 2, 1 en titre, vus de tout le monde.
        assertEquals(
                List.of("3", "2", "1"),
                display.titles.stream().map(RecordingDisplay.Title::title).filter(t -> t.matches("[123]")).toList());
        // Une voix par chiffre, puis au départ la voix et l'effet « Go » ensemble.
        assertEquals(1, display.soundCount(Sounds.voice(3)));
        assertEquals(1, display.soundCount(Sounds.voice(2)));
        assertEquals(1, display.soundCount(Sounds.voice(1)));
        assertEquals(1, display.soundCount(Sounds.START_VOICE));
        assertEquals(1, display.soundCount(Sounds.START_GO));
    }

    @Test
    void goingBackToNotReadyCancelsTheCountdown() {
        GameSession s = sessionWaitingForReady();
        s.toggleReady(alice);
        s.toggleReady(bob);
        s.toggleReady(carol);
        ticker.advance(10);
        s.toggleReady(bob); // il change d'avis
        ticker.advance(GameSession.COUNTDOWN_TICKS * 2);
        assertEquals(GameSession.Phase.BRIEFING, s.phase());
        assertTrue(env.said("n'est plus prêt"));
        s.toggleReady(bob);
        ticker.advance(GameSession.PRE_COUNTDOWN_TICKS + GameSession.COUNTDOWN_TICKS);
        assertEquals(GameSession.Phase.RUNNING, s.phase());
    }

    @Test
    void theGameWaitsForeverForTheLastPlayerToGetReady() {
        GameSession s = sessionWaitingForReady();
        s.toggleReady(alice);
        s.toggleReady(bob);
        ticker.advance(60 * 60 * 20);
        assertEquals(GameSession.Phase.BRIEFING, s.phase());
        assertFalse(env.said("Temps écoulé"));
        s.toggleReady(carol);
        ticker.advance(GameSession.PRE_COUNTDOWN_TICKS + GameSession.COUNTDOWN_TICKS);
        assertEquals(GameSession.Phase.RUNNING, s.phase());
    }

    @Test
    void theGameEndsWhenTooFewPlayersRemainWhileWaitingForReady() {
        GameSession s = sessionWaitingForReady();
        s.toggleReady(alice);
        s.onPlayerQuit(bob);
        assertFalse(s.isOver()); // Alice et Carol attendent encore
        s.onPlayerQuit(carol);
        assertTrue(s.isOver());
        assertTrue(env.said("pas assez de joueurs"));
    }

    @Test
    void cancellingTheCountdownClearsTheTitleAndStopsTheCountdownSoundAtOnce() {
        GameSession s = sessionWaitingForReady();
        s.toggleReady(alice);
        s.toggleReady(bob);
        s.toggleReady(carol);
        ticker.advance(GameSession.PRE_COUNTDOWN_TICKS + GameSession.COUNTDOWN_TICKS / 3 + 5); // le 2 est à l'écran
        int clearedBefore = display.titlesCleared;
        s.toggleReady(bob);
        assertEquals(clearedBefore + 1, display.titlesCleared);
        assertEquals(
                List.of(Sounds.PRE_CHRONO, Sounds.voice(1), Sounds.voice(2), Sounds.voice(3)), display.stoppedSounds);
        // Aucun 1 n'apparaît ensuite, et l'épreuve ne démarre pas.
        long ones = display.titles.stream().filter(t -> t.title().equals("1")).count();
        ticker.advance(GameSession.COUNTDOWN_TICKS * 2);
        assertEquals(ones, display.titles.stream().filter(t -> t.title().equals("1")).count());
        assertEquals(GameSession.Phase.BRIEFING, s.phase());
    }

    @Test
    void skipAndStopRemoveTheReadyItems() {
        GameSession s = sessionWaitingForReady();
        int before = display.readyCleared;
        s.skip();
        assertEquals(GameSession.Phase.RUNNING, s.phase());
        assertTrue(display.readyCleared > before);
        s.stop();
        assertTrue(display.readyCleared > before + 1);
    }

    @Test
    void theDrawnGameIsAnnouncedInTheChatOnlyOnceTheWheelHasStopped() {
        GameSession s = session(1);
        s.start();
        boolean stopped = false;
        for (int i = 0; i < 100_000 && !stopped; i++) {
            ticker.advance(1);
            stopped = display.wheels.stream().anyMatch(RecordingDisplay.Wheel::last);
            if (!stopped) {
                assertFalse(env.said("la roue s'arrête sur"), "annoncé avant l'arrêt de la roue");
            }
        }
        assertTrue(stopped);
        assertTrue(env.said("la roue s'arrête sur"));
    }

    @Test
    void skippingTheWheelStillAnnouncesTheDrawnGameOnce() {
        GameSession s = session(1);
        s.start();
        s.skip(); // conseil → roue (le titre de rôle d'abord)
        while (s.phase() != GameSession.Phase.WHEEL) {
            s.skip();
        }
        s.skip(); // roue → arrivée
        assertTrue(env.said("la roue s'arrête sur"));
        ticker.advance(100_000);
        long count = env.broadcasts.stream().filter(m -> m.contains("la roue s'arrête sur")).count();
        assertEquals(1, count);
    }

    @Test
    void theWheelIsShownToEveryoneAndStopsOnTheDrawnGame() {
        GameSession s = session(1);
        s.start();
        ticker.advance(100_000);
        assertFalse(display.wheels.isEmpty());
        display.wheels.forEach(w -> assertEquals(Set.of(alice, bob, carol, spectator), w.to()));
        RecordingDisplay.Wheel last = display.wheels.get(display.wheels.size() - 1);
        assertTrue(last.last());
        assertEquals(1, display.wheels.stream().filter(RecordingDisplay.Wheel::last).count());
        // Le nom de l'épreuve tirée remplace la flèche sur l'image finale, et seulement là.
        assertEquals(1, display.wheelResults.size());
        assertTrue(display.wheelResults.get(0).contains(registry.get(last.center()).orElseThrow().displayName()));
        assertTrue(env.said("la roue s'arrête sur « " + registry.get(last.center()).orElseThrow().displayName()));
        // Un tick par image, puis le son d'arrêt une seule fois.
        assertEquals(display.wheels.size() - 1, display.soundCount(Sounds.WHEEL_TICK));
        assertEquals(1, display.soundCount(Sounds.WHEEL_STOP));
    }

    @Test
    void theEndAnnouncesTheWinnerToEveryone() {
        GameSession s = session(1);
        s.start();
        ticker.autoReady(() -> s, env);
        ticker.advance(100_000);
        RecordingDisplay.Title winner = display.titles.stream()
                .filter(t -> t.title().equals("Vainqueur"))
                .findFirst()
                .orElseThrow();
        assertEquals(Set.of(alice, bob, carol, spectator), winner.to());
        assertEquals(1, display.soundCount(Sounds.VICTORY));
        assertEquals(1, display.soundCount(Sounds.REVEAL));
    }

    @Test
    void spectatorsDoNotGetTheNotIntrusTitleAndSkippingTheAttributionTitleGoesToTheWheel() {
        GameSession s = session(1);
        s.start();
        ticker.advance(2 * GameSession.FADE_TICKS + GameSession.COUNCIL_PAUSE_TICKS + Presenter.totalTicks()
                + GameSession.COUNCIL_PAUSE_TICKS + GameSession.ATTRIBUTION_TITLE_TICKS + 1);
        RecordingDisplay.Title notRole = display.titles.stream()
                .filter(t -> t.title().equals("Tu n'es pas l'intrus"))
                .findFirst()
                .orElseThrow();
        assertFalse(notRole.to().contains(spectator));

        GameSession s2 = session(1);
        s2.start();
        s2.skip(); // présentation passée : titre « Attribution de l'intrus : »
        assertEquals(GameSession.Phase.COUNCIL, s2.phase());
        s2.skip(); // /skip pendant ce titre : direct à la roue
        assertEquals(GameSession.Phase.WHEEL, s2.phase());
    }

    @Test
    void skipNeverLeavesTheScreenBlackAndSkipsTheFades() {
        GameSession s = session(1);
        s.start();
        ticker.advance(5); // en plein fondu vers le noir
        assertTrue(lastBlack());
        s.skip();
        assertFalse(lastBlack());
        s.skip();
        s.skip();
        s.skip();
        s.skip();
        assertTrue(s.isOver());
        assertFalse(lastBlack());
    }

    @Test
    void stopClearsTheScreenAndTheBossBar() {
        GameSession s = session(1);
        s.start();
        ticker.advance(2 * GameSession.FADE_TICKS + 5); // pendant la présentation
        int clearedBefore = display.cleared;
        s.stop();
        assertTrue(display.cleared > clearedBefore);
        assertFalse(lastBlack());
    }
}
