package com.intrus.minigame.bonbloc;

/** Les durées et le barème du Bon bloc (document : « Épreuve 5 : Le bon bloc »). Du Java pur, facile à tester. */
public final class BonBlocRules {

    private BonBlocRules() {}

    /** L'épreuve s'arrête après ce round au plus tard. */
    public static final int MAX_ROUNDS = 15;

    /** 5 s pour observer la map avant l'annonce. */
    public static final long OBSERVE_TICKS = 100;

    /** L'intrus reçoit l'annonce 1 s avant les autres. */
    public static final long INTRUS_LEAD_TICKS = 20;

    /** Entre la disparition du sol et le round suivant (les joueurs qui tombent sont éliminés pendant ce temps). */
    public static final long AFTER_VANISH_TICKS = 140;

    /** Le son de notification part 2 s après la disparition du sol. */
    public static final long NOTIF_AFTER_VANISH_TICKS = 40;

    /** Un tic par seconde entre l'annonce du bloc et la disparition du sol. */
    public static final long FUSE_TICK_INTERVAL = 20;

    /** Fondu au noir à chaque changement de map. */
    public static final long FADE_TICKS = 10;

    /** On regarde toutes les 2 ticks qui est tombé. */
    public static final long POLL_TICKS = 2;

    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    /** Délai avant la disparition, en ticks : 5 s au round 1, 1 s au dernier round (15), régulier entre les deux. */
    public static long delayTicks(int round) {
        int r = Math.max(1, Math.min(MAX_ROUNDS, round));
        return Math.round(100 - 80.0 * (r - 1) / (MAX_ROUNDS - 1));
    }
}
