package com.intrus.display;

import java.util.Map;
import java.util.Optional;

/**
 * Caractères de la police {@code dulia:hud} du pack de ressources (voir le README du pack). Chaque image du pack
 * est un caractère privé ; écrire ce caractère dans cette police affiche l'image.
 */
public final class Glyphs {

    private Glyphs() {}

    public static final String FONT_NAMESPACE = "dulia";
    public static final String FONT_NAME = "hud";

    public static final String FADE_BLACK = "";
    /** Symboles du préfixe de pseudo (texte courant, lisible dans la police par défaut). */
    public static final String MARK_YES = "✔";
    public static final String MARK_NO = "✘";
    public static final String ICON_CROSS = "";
    public static final String ICON_CHECK = "";
    public static final String WHEEL_FRAME = "";
    public static final String WHEEL_ARROW = "";
    public static final String LOGO = "";

    /** Vignette de la roue de chaque épreuve, par identifiant d'épreuve. */
    private static final Map<String, String> WHEEL = Map.ofEntries(
            Map.entry("infection", ""),
            Map.entry("woolbow", ""),
            Map.entry("escalier", ""),
            Map.entry("chrono", ""),
            Map.entry("bon_bloc", ""),
            Map.entry("couloir", ""),
            Map.entry("tir_reflexe", ""),
            Map.entry("coffres", ""),
            Map.entry("trouve_bloc", ""),
            Map.entry("sumo", ""));

    /** Vignette de l'épreuve, ou vide si elle n'en a pas (épreuve de test) : on affiche alors son nom. */
    public static Optional<String> wheel(String gameId) {
        return Optional.ofNullable(WHEEL.get(gameId));
    }
}
