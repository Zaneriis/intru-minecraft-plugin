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
    /** Croix (icon_cross.png) et check (icon_check.png) du pack : à afficher en blanc pour garder leurs couleurs. */
    public static final String MARK_NO = "\uE001";
    public static final String MARK_YES = "\uE002";
    public static final String WHEEL_FRAME = "";
    public static final String WHEEL_ARROW = "";
    public static final String LOGO = "";

    /** Image du présentateur (police {@code dulia:hud}, \uE014 à \uE017). */
    public static String presenter(PresenterPose pose) {
        return switch (pose) {
            case QUIET -> "\uE014";
            case TALK_1 -> "\uE015";
            case TALK_2 -> "\uE016";
            case TALK_3 -> "\uE017";
        };
    }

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
