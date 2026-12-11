package com.intrus.minigame.coffres;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Les durées et le barème des Coffres de mémoire (document : « Épreuve 8 : Les coffres de mémoire »). Du Java pur. */
public final class CoffresRules {

    private CoffresRules() {}

    /** Les objets flottent 3 s au-dessus des coffres ouverts. */
    public static final long MEMORIZE_TICKS = 60;

    /** Une minute pour ouvrir des coffres. */
    public static final long PLAY_TICKS = 1200;

    /** Immobilisation pendant le déverrouillage : 2,5 s. */
    public static final long UNLOCK_TICKS = 50;

    /** La barre de progression se met à jour tous les 5 ticks (10 étapes). */
    public static final long UNLOCK_STEP_TICKS = 5;

    /** Sondage de la visée de l'intrus, des déconnexions et de la position des immobilisés. */
    public static final long POLL_TICKS = 2;

    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    /** Distance à laquelle l'intrus entend la note. */
    public static final double HINT_RANGE = 6.0;

    public static final int MIN_CHESTS = 16;
    public static final int CHESTS_PER_PLAYER = 4;
    public static final int MAX_APPLES = 4;
    public static final int ROTTEN_POINTS = -5;
    /** Part des coffres qui contiennent de la chair putréfiée. */
    public static final double ROTTEN_SHARE = 0.25;

    /** Le contenu d'un coffre : 1 à 4 pommes, ou de la chair putréfiée ({@code apples == 0}). */
    public record Content(int apples) {

        public boolean rotten() {
            return apples == 0;
        }

        public int points() {
            return rotten() ? ROTTEN_POINTS : apples;
        }
    }

    /** Nombre de coffres en jeu : joueurs × 4, au moins 16, jamais plus que ce que l'admin a posé. */
    public static int chestCount(int players, int available) {
        return Math.min(available, Math.max(MIN_CHESTS, players * CHESTS_PER_PLAYER));
    }

    /** Tire le contenu de {@code count} coffres : 25 % de chair putréfiée, sinon 1 à 4 pommes. */
    public static List<Content> draw(int count, Random random) {
        List<Content> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            out.add(random.nextDouble() < ROTTEN_SHARE ? new Content(0) : new Content(1 + random.nextInt(MAX_APPLES)));
        }
        return out;
    }

    /** Hauteur de la note de l'intrus : grave pour 1 pomme, de plus en plus aiguë jusqu'à 4. */
    public static float hintPitch(int apples) {
        return switch (Math.max(1, Math.min(MAX_APPLES, apples))) {
            case 1 -> 0.6f;
            case 2 -> 0.85f;
            case 3 -> 1.2f;
            default -> 1.7f;
        };
    }

    /** Une durée en ticks écrite en secondes pour les textes (« 3 », « 2,5 »). */
    public static String seconds(long ticks) {
        long tenths = Math.round(ticks / 2.0);
        return tenths % 10 == 0 ? String.valueOf(tenths / 10) : (tenths / 10) + "," + (tenths % 10);
    }

    /** Jauge de 10 cases : {@code done} pleines sur {@code total}. */
    public static String bar(int done, int total) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < total; i++) {
            sb.append(i < done ? '■' : '□');
        }
        return sb.toString();
    }
}
