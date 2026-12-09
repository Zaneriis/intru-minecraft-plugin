package com.intrus.minigame.bonbloc;

import java.util.ArrayList;
import java.util.List;

/** Les durées et le barème du Bon bloc (document : « Épreuve 5 : Le bon bloc »). Du Java pur, facile à tester. */
public final class BonBlocRules {

    private BonBlocRules() {}

    /** L'épreuve s'arrête après ce round au plus tard. */
    public static final int MAX_ROUNDS = 20;

    /** 10 s pour observer la map avant l'annonce. */
    public static final long OBSERVE_TICKS = 200;

    /** L'intrus reçoit l'annonce 0,5 s avant les autres. */
    public static final long INTRUS_LEAD_TICKS = 10;

    /** Entre la disparition du sol et le round suivant (les joueurs qui tombent sont éliminés pendant ce temps). */
    public static final long AFTER_VANISH_TICKS = 60;

    /** Fondu au noir à chaque changement de map. */
    public static final long FADE_TICKS = 10;

    /** On regarde toutes les 2 ticks qui est tombé. */
    public static final long POLL_TICKS = 2;

    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    /** Délai avant la disparition, en ticks : 5 s au round 1, 1 s au round 20, régulier entre les deux. */
    public static long delayTicks(int round) {
        int r = Math.max(1, Math.min(MAX_ROUNDS, round));
        return Math.round(100 - 80.0 * (r - 1) / (MAX_ROUNDS - 1));
    }

    /**
     * Les « tics » du minuteur, en ticks après le début du délai : l'écart entre deux tics passe de 0,5 s (10 ticks)
     * au début à 0,2 s (4 ticks) juste avant la disparition.
     */
    public static List<Long> tickOffsets(long delay) {
        List<Long> offsets = new ArrayList<>();
        double t = 0;
        while (t < delay) {
            offsets.add(Math.round(t));
            double progress = t / delay;
            t += 10 - 6 * progress;
        }
        return offsets;
    }
}
