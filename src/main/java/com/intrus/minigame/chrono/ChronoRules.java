package com.intrus.minigame.chrono;

import java.util.Random;

/**
 * Les durées et le barème de Chrono caché (document : « Épreuve 4 : Chrono caché »). Tout se mesure en ticks (20 par
 * seconde) : 13,8 s = 276 ticks. Du Java pur, facile à tester.
 */
public final class ChronoRules {

    private ChronoRules() {}

    public static final int ROUNDS = 3;

    /** L'objectif est tiré entre 10,0 et 20,0 s, au dixième (donc un nombre pair de ticks). */
    public static final int MIN_TARGET_TICKS = 200;
    public static final int MAX_TARGET_TICKS = 400;
    private static final int TARGET_STEP = 2;

    /** Le chrono disparaît à 5,0 s. */
    public static final long HIDE_TICKS = 100;

    /** Le chrono s'arrête 10 s après l'objectif. */
    public static final long TIMEOUT_AFTER_TARGET_TICKS = 200;

    /** L'objectif reste affiché en titre 3 s avant le 3, 2, 1. */
    public static final long ANNOUNCE_TICKS = 60;

    /** Un chiffre du 3, 2, 1 dure 1 s. */
    public static final long COUNT_STEP_TICKS = 20;

    /** Pause entre deux manches pour lire les résultats : 15 s. */
    public static final long RESULT_PAUSE_TICKS = 300;

    /** Pause après la dernière manche, avant « Fin ! » : 5 s. */
    public static final long LAST_RESULT_PAUSE_TICKS = 100;

    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    /** Écart compté à un joueur qui n'a pas appuyé : supérieur à tout écart possible (400 ticks au plus), donc dernier. */
    public static final long NO_PRESS_GAP_TICKS = 1000;

    /** Un objectif au hasard, au dixième de seconde. */
    public static int randomTarget(Random random) {
        int steps = (MAX_TARGET_TICKS - MIN_TARGET_TICKS) / TARGET_STEP;
        return MIN_TARGET_TICKS + TARGET_STEP * random.nextInt(steps + 1);
    }

    /** Écart absolu entre l'appui et l'objectif, en ticks (appuyer trop tôt ou trop tard revient au même). */
    public static long gap(long pressTick, long targetTicks) {
        return Math.abs(pressTick - targetTicks);
    }

    /** Le moment où la manche s'arrête d'elle-même. */
    public static long timeoutTicks(long targetTicks) {
        return targetTicks + TIMEOUT_AFTER_TARGET_TICKS;
    }

    /** Un temps au centième : 276 ticks → « 13,80 » (un tick = 5 centièmes). */
    public static String format(long ticks) {
        long hundredths = Math.abs(ticks) * 5;
        return (ticks < 0 ? "−" : "") + hundredths / 100 + "," + (hundredths % 100 < 10 ? "0" : "") + hundredths % 100;
    }

    /** Durée d'un tick serveur en millisecondes. */
    public static final long TICK_MS = 50;

    /** Écart compté à un joueur sans appui, en millisecondes. */
    public static final long NO_PRESS_GAP_MS = NO_PRESS_GAP_TICKS * TICK_MS;

    /**
     * Écart absolu entre l'appui et l'objectif (en ticks), en millisecondes arrondies au centième : ce que le joueur
     * lit est exactement ce qui est cumulé et classé, donc les totaux se recoupent et l'ex æquo reste possible.
     */
    public static long gapMillis(long pressMillis, long targetTicks) {
        return Math.round(Math.abs(pressMillis - targetTicks * TICK_MS) / 10.0) * 10;
    }

    /** Un temps en millisecondes, arrondi au centième : 13 804 ms → « 13,80 ». */
    public static String formatMillis(long millis) {
        long hundredths = Math.round(Math.abs(millis) / 10.0);
        return (millis < 0 && hundredths > 0 ? "−" : "") + hundredths / 100 + "," + (hundredths % 100 < 10 ? "0" : "") + hundredths % 100;
    }

    public static String secondsMillis(long millis) {
        return formatMillis(millis) + " s";
    }

    /** Écart signé en millisecondes : « +0,05 s » / « −0,30 s » ; « 0,00 s » s'il arrondit à zéro. */
    public static String signedMillis(long diffMillis) {
        if (Math.round(Math.abs(diffMillis) / 10.0) == 0) {
            return "0,00 s";
        }
        return (diffMillis > 0 ? "+" : "−") + secondsMillis(Math.abs(diffMillis));
    }

    /** Un temps avec son unité : « 13,80 s ». */
    public static String seconds(long ticks) {
        return format(ticks) + " s";
    }

    /** Un écart signé : « +0,05 s » (trop tard) ou « −0,30 s » (trop tôt) ; le vrai signe moins (U+2212). */
    public static String signedSeconds(long diffTicks) {
        if (diffTicks == 0) {
            return "0,00 s";
        }
        return (diffTicks > 0 ? "+" : "−") + seconds(Math.abs(diffTicks));
    }

    /** « 1er », « 2e », « 3e »… */
    public static String ordinal(int rank) {
        return rank == 1 ? "1er" : rank + "e";
    }
}
