package com.intrus.minigame.woolbow;

import java.util.Random;

/**
 * Les couleurs de ballon, reprises du Woolbow de Celestia : cinq bonnes couleurs (points pour le tireur) et trois
 * malus (points perdus par tous les autres joueurs). {@code key} sert à nommer le modèle du pack ({@code dulia:woolbow.balloon_<key>}).
 */
public enum WoolbowColor {
    LIME("lime", 1, false, 30),
    YELLOW("yellow", 2, false, 25),
    ORANGE("orange", 3, false, 18),
    RED("red", 4, false, 12),
    PURPLE("purple", 5, false, 5),
    LIGHT_GRAY("light_gray", 1, true, 5),
    GRAY("gray", 2, true, 3),
    BLACK("black", 3, true, 2);

    private static final int TOTAL_WEIGHT;

    static {
        int sum = 0;
        for (WoolbowColor c : values()) {
            sum += c.weight;
        }
        TOTAL_WEIGHT = sum;
    }

    private final String key;
    private final int points;
    private final boolean malus;
    private final int weight;

    WoolbowColor(String key, int points, boolean malus, int weight) {
        this.key = key;
        this.points = points;
        this.malus = malus;
        this.weight = weight;
    }

    public String key() {
        return key;
    }

    /** Valeur absolue des points, avant le multiplicateur de la manche. */
    public int points() {
        return points;
    }

    public boolean malus() {
        return malus;
    }

    /** Tirage pondéré : les bonnes couleurs sont plus fréquentes, les malus rares. */
    public static WoolbowColor random(Random random) {
        int roll = random.nextInt(TOTAL_WEIGHT);
        for (WoolbowColor c : values()) {
            roll -= c.weight;
            if (roll < 0) {
                return c;
            }
        }
        return LIME;
    }
}
