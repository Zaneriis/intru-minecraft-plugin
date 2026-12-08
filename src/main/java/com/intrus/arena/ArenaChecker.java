package com.intrus.arena;

import com.intrus.game.SetupChecker;
import com.intrus.minigame.MiniGameRegistry;
import java.util.List;

/** Les vérifications du lancement, branchées sur les arènes posées. Les épreuves de test n'ont pas d'arène à poser. */
public final class ArenaChecker implements SetupChecker {

    private final MiniGameRegistry registry;
    private final Arenas arenas;

    public ArenaChecker(MiniGameRegistry registry, Arenas arenas) {
        this.registry = registry;
        this.arenas = arenas;
    }

    @Override
    public List<String> councilBlockers(int players) {
        return arenas.councilBlockers(players);
    }

    @Override
    public boolean isPlayable(String gameId) {
        return registry.get(gameId).map(e -> e.debugOnly() || arenas.isComplete(gameId)).orElse(false);
    }
}
