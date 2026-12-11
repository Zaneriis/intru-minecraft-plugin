package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.config.GameSettings;
import com.intrus.config.GameSettings.IntrusMode;
import com.intrus.display.MessageKind;
import com.intrus.minigame.DummyMiniGame;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.vote.VotePhase;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Chaque message de la partie porte le type de la charte graphique. */
class GameSessionStyleTest {

    private FakeEnvironment env;
    private ManualTicker ticker;
    private GameSession session;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        MiniGameRegistry registry = new MiniGameRegistry();
        DummyMiniGame.registerIn(registry);
        List<UUID> players = List.of(env.join("Alice"), env.join("Bob"), env.join("Carol"));
        GameSettings settings =
                new GameSettings(1, 100, 10, 20, 0, 20, 200, IntrusMode.FIXED, 1, 0.15, true, 30, false);
        Teleporter teleporter = new Teleporter() {
            @Override
            public void toCouncil(Collection<UUID> everyone) {}

            @Override
            public void toArena(String gameId, Collection<UUID> players, Collection<UUID> spectators) {}
        };
        session = new GameSession(
                settings, env, ticker, registry, VotePhase.NONE, new RecordingDisplay(), teleporter,
                new Random(5), players, registry.draw(new Random(1), 1), 2, () -> {});
    }

    @Test
    void onlyTheFirstPresenterLineCarriesTheNameThenTheRestIsWhiteItalic() {
        session.start();
        ticker.advance(100_000);
        assertEquals(MessageKind.PRESENTER_FIRST, env.kindOf("Présentateur : " + Presenter.LINES.get(0)));
        for (String line : Presenter.LINES.subList(1, Presenter.LINES.size())) {
            assertEquals(MessageKind.PRESENTER_NEXT, env.kindOf(line));
        }
    }

    @Test
    void roleRulesResultsAndRanksUseTheirKinds() {
        session.start();
        ticker.autoReady(() -> session, env);
        ticker.advance(100_000);
        assertTrue(session.isOver());
        assertEquals(MessageKind.RULES, env.kindOf("Règles :"));
        assertEquals(MessageKind.ROLE, env.kindOf("L'intrus était"));
        assertEquals(MessageKind.RESULT, env.kindOf("Classement de l'épreuve"));
        assertEquals(MessageKind.RESULT, env.kindOf("Classement final"));
        assertEquals(MessageKind.RESULT, env.kindOf("Vainqueur"));
        assertEquals(MessageKind.RANK_1, env.kindOf("1. "));
        assertEquals(MessageKind.RANK_2, env.kindOf("2. "));
        assertEquals(MessageKind.RANK_3, env.kindOf("3. "));
    }

    @Test
    void stoppingIsAnAlert() {
        session.start();
        session.stop();
        assertEquals(MessageKind.ALERT, env.kindOf("La partie est arrêtée."));
    }
}
