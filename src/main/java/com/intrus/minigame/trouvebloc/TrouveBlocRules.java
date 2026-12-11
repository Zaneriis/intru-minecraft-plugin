package com.intrus.minigame.trouvebloc;

/** Durées et barème de Trouve ton bloc (document : « Épreuve 9 : Trouve ton bloc »). Du Java pur. */
public final class TrouveBlocRules {

    private TrouveBlocRules() {}

    /** Dix secondes pour casser un bloc de sa rangée (le délai repart à chaque rangée trouvée). */
    public static final long TURN_TICKS = 200;

    /** Pause entre le titre d'arrivée et le premier tour. */
    public static final long FIRST_TURN_TICKS = 60;

    /** Pause sur « Trouvé ! » avant de rejouer tout de suite sur la rangée suivante. */
    public static final long NEXT_ATTEMPT_TICKS = 20;

    /** Un tour est fini : les blocs révélés pendant ce tour redeviennent de la pierre une seconde plus tard. */
    public static final long HIDE_AFTER_TICKS = 20;

    /** Pause entre le recachage des blocs et le tour suivant. */
    public static final long NEXT_TURN_TICKS = 20;

    /** Sondage : visée de l'intrus, départs de joueurs. */
    public static final long POLL_TICKS = 2;

    /** La barre d'action « Au tour de … » est renvoyée à ce rythme (en sondages). */
    public static final int ACTION_BAR_EVERY_POLLS = 10;

    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    public static final int MAX_ROWS = 5;
    public static final int MIN_ROWS = 3;

    /** Nombre de rangées selon le nombre de joueurs : 2 à 5 → 5, 6 à 10 → 4, 11 à 15 → 3. */
    public static int rowsFor(int players) {
        if (players <= 5) {
            return MAX_ROWS;
        }
        return players <= 10 ? 4 : MIN_ROWS;
    }

    /** « 1er », « 2e », « 3e »… */
    public static String ordinal(int rank) {
        return rank == 1 ? "1er" : rank + "e";
    }

    /** Une durée en ticks écrite en secondes pour les textes. */
    public static String seconds(long ticks) {
        return String.valueOf(ticks / 20);
    }
}
