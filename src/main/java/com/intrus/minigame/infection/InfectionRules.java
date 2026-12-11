package com.intrus.minigame.infection;

/** Les durées et réglages de l'Infection (document : « Épreuve 1 : Infection »). Du Java pur, facile à tester. */
public final class InfectionRules {

    private InfectionRules() {}

    /** Le patient zéro est tiré 5 s après le départ. */
    public static final long PATIENT_ZERO_TICKS = 100;

    /** L'épreuve s'arrête au bout de 5 min au plus. */
    public static final long MAX_TICKS = 6000;

    /** Les survivants brillent pendant les 30 dernières secondes. */
    public static final long GLOW_TICKS = 600;

    /** Bonus de vitesse des infectés (5 %). */
    public static final double INFECTED_SPEED_BONUS = 0.05;

    /** Particules vertes sur le joueur qui vient d'être infecté : une salve tous les 5 ticks pendant 1 s. */
    public static final long PARTICLE_INTERVAL = 5;
    public static final int PARTICLE_BURSTS = 4;

    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    /** Mise à jour de la barre d'action (infos et vitesse de l'intrus). */
    public static final long INFO_INTERVAL = 20;

    /** Vitesse de l'intrus selon l'objet : fiole vide, pépite, lingot, bloc de fer. */
    public static final double[] INTRUS_SPEEDS = {1.0, 1.1, 1.3, 1.5};

    /** Battement de cœur : toutes les 2 s au début des 30 dernières secondes, toutes les 0,4 s à la fin. */
    public static final long HEARTBEAT_SLOW = 40;
    public static final long HEARTBEAT_FAST = 8;

    /** Délai avant le prochain battement, selon le temps qui reste (en ticks, de {@link #GLOW_TICKS} à 0). */
    public static long heartbeatInterval(long remainingTicks) {
        long r = Math.max(0, Math.min(GLOW_TICKS, remainingTicks));
        return Math.round(HEARTBEAT_FAST + (double) (HEARTBEAT_SLOW - HEARTBEAT_FAST) * r / GLOW_TICKS);
    }

    /** Multiplicateur de vitesse d'un joueur : le réglage de l'intrus et le bonus d'infecté se cumulent. */
    public static double speed(double intrusMultiplier, boolean infected) {
        return intrusMultiplier * (infected ? 1 + INFECTED_SPEED_BONUS : 1);
    }

    /** « ×1,3 » : la vitesse telle qu'on l'affiche à l'intrus. */
    public static String speedLabel(double multiplier) {
        String text = String.format(java.util.Locale.ROOT, "%.2f", multiplier);
        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        if (text.endsWith(".")) {
            text = text.substring(0, text.length() - 1);
        }
        return "×" + text.replace('.', ',');
    }
}
