package com.intrus.minigame.woolbow;

/** Les durées et le barème de Woolbow, repris du Woolbow de Celestia. Du Java pur, facile à tester. */
public final class WoolbowRules {

    private WoolbowRules() {}

    public static final int ROUNDS = 3;

    /** Multiplicateur des points de chaque manche. */
    public static final int[] MULTIPLIERS = {1, 2, 3};

    /** Durée d'une manche : 45 s (Celestia : 90 s). */
    public static final long ROUND_TICKS = 900;

    /** Pause entre deux manches : 10 s (Celestia : 30 s). */
    public static final long BETWEEN_ROUNDS_TICKS = 200;

    /** Le 3, 2, 1 qui clôt la pause : 1 s par chiffre, comme au départ d'une épreuve. */
    public static final long COUNTDOWN_TICKS = 60;

    /** L'intrus voit chaque ballon 0,5 s avant son apparition. */
    public static final long INTRUS_LEAD_TICKS = 10;

    /** Nombre maximum de ballons en l'air en même temps. */
    public static final int MAX_BALLOONS = 50;

    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    /** La barre d'action du rang est renvoyée toutes les 2 s. */
    public static final long BAR_REFRESH_TICKS = 40;

    public static int multiplier(int round) {
        return MULTIPLIERS[Math.max(1, Math.min(ROUNDS, round)) - 1];
    }

    /** Ballons déjà en place au début d'une manche : deux par joueur. */
    public static int initialBalloons(int players) {
        return Math.max(1, players) * 2;
    }

    /** Délai entre deux ballons : un rythme qui suit le nombre de joueurs (au moins 2 ticks), comme chez Celestia. */
    public static long spawnInterval(int players) {
        return Math.max((long) Math.ceil(60.0 / Math.max(1, players)), 2);
    }

    /** « 1er », « 2e », « 3e »… */
    public static String ordinal(int rank) {
        return rank == 1 ? "1er" : rank + "e";
    }
}
