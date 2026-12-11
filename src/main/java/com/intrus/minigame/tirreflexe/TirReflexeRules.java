package com.intrus.minigame.tirreflexe;

/** Les durées et le barème de Tir réflexe (document : « Épreuve 7 : Tir réflexe »). Du Java pur, facile à tester. */
public final class TirReflexeRules {

    private TirReflexeRules() {}

    public static final int MIN_TARGETS = 10;
    public static final int MAX_TARGETS = 20;

    /** Part approximative de mauvaises cibles (villageois). */
    public static final double BAD_RATIO = 0.3;

    /** Durée de présence d'une cible, à partir de sa sortie de la capsule : 3 s. */
    public static final long LIFETIME_TICKS = 60;

    /** Délai aléatoire entre deux cibles : de 1 à 3 s. */
    public static final long MIN_GAP_TICKS = 20;
    public static final long MAX_GAP_TICKS = 60;

    /** Le son d'alerte de l'intrus précède l'apparition d'une mauvaise cible de 0,2 s. */
    public static final long WARNING_LEAD_TICKS = 4;

    /** On regarde toutes les 2 ticks si la cible est sortie de sa capsule. */
    public static final long EMERGE_POLL_TICKS = 2;

    /** Une cible qui n'est pas sortie au bout de ce délai est comptée sortie (cible coincée). */
    public static final long EMERGE_TIMEOUT_TICKS = 100;

    /** Entre l'ouverture de la trappe et la suppression de la cible tombée. */
    public static final long DISCARD_AFTER_TRAP_TICKS = 40;

    /** Pause après la disparition de la dernière cible avant « Fin ! » : 1,5 s. */
    public static final long END_DELAY_TICKS = 30;

    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    /** La barre d'action « 2e / 15 · 34 points » est renvoyée toutes les 2 s. */
    public static final long BAR_REFRESH_TICKS = 40;

    public static final int BEST_POINTS = 10;
    public static final int WORST_POINTS = 1;
    public static final int BAD_TARGET_POINTS = -10;
    public static final int MISS_POINTS = -5;

    /**
     * Points d'un joueur qui touche une bonne cible au rang {@code rank} (1 = premier) parmi {@code players}
     * joueurs : arrondi de 10 − 9 × (rang − 1) / (joueurs − 1).
     */
    public static int rankPoints(int rank, int players) {
        if (players <= 1) {
            return BEST_POINTS;
        }
        int r = Math.max(1, Math.min(players, rank));
        return (int) Math.round(BEST_POINTS - (BEST_POINTS - WORST_POINTS) * (r - 1) / (double) (players - 1));
    }

    /** Nombre de mauvaises cibles pour {@code total} cibles (environ 30 %, jamais toutes). */
    public static int badCount(int total) {
        return Math.max(0, Math.min(total - 1, (int) Math.round(total * BAD_RATIO)));
    }

    /** « 1er », « 2e », « 3e »… */
    public static String ordinal(int rank) {
        return rank == 1 ? "1er" : rank + "e";
    }
}
