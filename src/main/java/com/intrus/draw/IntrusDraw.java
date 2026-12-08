package com.intrus.draw;

import com.intrus.config.GameSettings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Tirage des intrus parmi les joueurs connectés (document : « Boucle de jeu »). */
public final class IntrusDraw {

    private IntrusDraw() {}

    /**
     * Nombre d'intrus pour {@code players} joueurs : fixe ou proportionnel, au moins 1 et jamais tous les joueurs.
     * Exception : avec un seul joueur (épreuve lancée seule pour le debug) il est l'intrus, sinon le pouvoir ne
     * pourrait pas être testé. Une vraie partie demande plusieurs joueurs.
     */
    public static int count(GameSettings settings, int players) {
        if (players <= 1) {
            return Math.max(0, players);
        }
        int wanted = switch (settings.intrusMode()) {
            case FIXED -> settings.intrusCount();
            case RATIO -> (int) Math.round(players * settings.intrusRatio());
        };
        return Math.min(Math.max(1, wanted), players - 1);
    }

    /** Tire {@code count} intrus parmi les candidats, sans doublon. */
    public static <P> Set<P> draw(Random random, List<P> candidates, int count) {
        List<P> pool = new ArrayList<>(candidates);
        Collections.shuffle(pool, random);
        return new LinkedHashSet<>(pool.subList(0, Math.min(Math.max(0, count), pool.size())));
    }
}
