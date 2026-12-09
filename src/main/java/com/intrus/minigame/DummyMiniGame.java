package com.intrus.minigame;

import com.intrus.game.Ticker;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Épreuve factice pour dérouler une partie complète sans vraie épreuve : annonce à tout le monde qui est
 * l'intrus, dure 2 s puis tire le classement au sort parmi les joueurs (la partie l'affiche aussitôt). Sert aux
 * premiers tests sur serveur, aux commandes de debug et aux scénarios de bots.
 */
public final class DummyMiniGame implements MiniGame {

    private Ticker.Handle timer;

    @Override
    public void start(MiniGameContext context) {
        String intrus = context.intrus().stream().map(context.environment()::name).collect(Collectors.joining(", "));
        if (intrus.isEmpty()) {
            intrus = "(déconnecté)";
        }
        context.environment().broadcast("[Épreuve factice] L'intrus de cette manche : " + intrus
                + ". Classement tiré au sort dans 2 s.");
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
                    "Rien à faire : l'intrus est annoncé à tous et le classement est tiré au sort.",
                    true,
                    DummyMiniGame::new));
        }
    }
}
