package com.intrus.minigame;

import com.intrus.game.Ticker;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Épreuve factice pour dérouler une partie complète sans vraie épreuve : dure 2 s puis classe les joueurs au
 * hasard. Sert aux commandes de debug et aux tests.
 */
public final class DummyMiniGame implements MiniGame {

    private Ticker.Handle timer;

    @Override
    public void start(MiniGameContext context) {
        context.environment().broadcast("[Épreuve factice] Elle se termine toute seule dans 2 s.");
        timer = context.ticker().schedule(40, () -> {
            List<UUID> order = new ArrayList<>(context.participants());
            Collections.shuffle(order);
            List<List<UUID>> groups = new ArrayList<>();
            order.forEach(p -> groups.add(List.of(p)));
            context.finish(groups);
        });
    }

    @Override
    public void stop() {
        if (timer != null) {
            timer.cancel();
        }
    }

    public static void registerIn(MiniGameRegistry registry) {
        for (String letter : List.of("a", "b", "c")) {
            registry.register(new MiniGameRegistry.Entry(
                    "test-" + letter,
                    "Épreuve factice " + letter.toUpperCase(),
                    "Rien à faire : l'épreuve factice se termine toute seule.",
                    true,
                    DummyMiniGame::new));
        }
    }
}
