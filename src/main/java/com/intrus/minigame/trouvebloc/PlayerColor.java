package com.intrus.minigame.trouvebloc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Les 15 couleurs des joueurs : béton de cette couleur sous la tête révélée, pseudo écrit dans cette couleur.
 * {@code concrete} est le préfixe du matériau ({@code LIGHT_BLUE} pour {@code LIGHT_BLUE_CONCRETE}), {@code teamColor}
 * le nom de la couleur de chat la plus proche (les équipes n'en connaissent que 16).
 */
public enum PlayerColor {
    WHITE("Blanc", 0xF9FFFE, "WHITE", "WHITE"),
    ORANGE("Orange", 0xF9801D, "ORANGE", "GOLD"),
    MAGENTA("Magenta", 0xC74EBD, "MAGENTA", "LIGHT_PURPLE"),
    LIGHT_BLUE("Bleu clair", 0x3AB3DA, "LIGHT_BLUE", "AQUA"),
    YELLOW("Jaune", 0xFED83D, "YELLOW", "YELLOW"),
    LIME("Vert clair", 0x80C71F, "LIME", "GREEN"),
    PINK("Rose", 0xF38BAA, "PINK", "LIGHT_PURPLE"),
    GRAY("Gris", 0x474F52, "GRAY", "DARK_GRAY"),
    LIGHT_GRAY("Gris clair", 0x9D9D97, "LIGHT_GRAY", "GRAY"),
    CYAN("Cyan", 0x169C9C, "CYAN", "DARK_AQUA"),
    PURPLE("Violet", 0x8932B8, "PURPLE", "DARK_PURPLE"),
    BLUE("Bleu", 0x3C44AA, "BLUE", "BLUE"),
    BROWN("Marron", 0x835432, "BROWN", "DARK_RED"),
    GREEN("Vert", 0x5E7C16, "GREEN", "DARK_GREEN"),
    RED("Rouge", 0xB02E26, "RED", "RED");

    private final String label;
    private final int rgb;
    private final String concrete;
    private final String teamColor;

    PlayerColor(String label, int rgb, String concrete, String teamColor) {
        this.label = label;
        this.rgb = rgb;
        this.concrete = concrete;
        this.teamColor = teamColor;
    }

    /** Le nom français, écrit dans le titre d'arrivée. */
    public String label() {
        return label;
    }

    public int rgb() {
        return rgb;
    }

    /** Nom du matériau du béton de cette couleur. */
    public String concreteMaterial() {
        return concrete + "_CONCRETE";
    }

    /** Nom (en majuscules) de la couleur de chat pour l'équipe : pseudo et lueur. */
    public String teamColor() {
        return teamColor;
    }

    /** Les couleurs attribuées en premier : rouge, bleu, vert, jaune (à 4 joueurs ou plus elles sont toutes données ; en dessous, seulement une partie d'entre elles). */
    public static final List<PlayerColor> PRIORITY = List.of(RED, BLUE, GREEN, YELLOW);

    /**
     * {@code count} couleurs distinctes pour {@code count} joueurs, dans un ordre tiré au hasard : d'abord celles de
     * {@link #PRIORITY}, puis les autres tirées au hasard ; au plus 15.
     */
    public static List<PlayerColor> assign(int count, Random random) {
        List<PlayerColor> chosen = new ArrayList<>(PRIORITY);
        List<PlayerColor> others = new ArrayList<>(List.of(values()));
        others.removeAll(PRIORITY);
        Collections.shuffle(others, random);
        chosen.addAll(others);
        chosen = new ArrayList<>(chosen.subList(0, Math.max(0, Math.min(count, chosen.size()))));
        Collections.shuffle(chosen, random);
        return chosen;
    }
}
