package com.intrus.minigame.sumo;

import java.util.Locale;

/**
 * Les durées et réglages du Sumo (document : « Épreuve 10 : Sumo »), repris du Sumo de Celestia : la plateforme
 * rétrécit toute seule, un coup ne fait aucun dégât mais repousse, et le recul de chaque joueur grandit avec ses coups.
 * Du Java pur, facile à tester.
 */
public final class SumoRules {

    private SumoRules() {}

    /** La plateforme perd une couche de blocs toutes les 20 s (compte à rebours affiché). */
    public static final long SHRINK_INTERVAL_TICKS = 400;

    /** Avant de disparaître, la couche clignote en rouge pendant 3 s. */
    public static final long BLINK_TICKS = 60;

    /** Un changement de couleur toutes les 8 ticks pendant le clignotement. */
    public static final long BLINK_STEP_TICKS = 8;

    /** Filet de sécurité : l'épreuve s'arrête au bout de 5 min, les survivants sont alors ex æquo. */
    public static final long MAX_TICKS = 6000;

    /** On regarde toutes les 2 ticks qui est tombé : ceux d'une même vérification sont éliminés ensemble (ex æquo). */
    public static final long POLL_TICKS = 2;

    /** Un joueur frappé ne peut pas être repoussé de nouveau pendant 0,5 s (comme l'invulnérabilité vanilla). */
    public static final long HIT_IMMUNITY_TICKS = 10;

    /** Délai minimal entre deux bascules des pieds lourds (évite les doubles clics). */
    public static final long TOGGLE_COOLDOWN_TICKS = 10;

    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    /** Force de recul d'un coup au départ (celle d'un coup normal). */
    public static final double BASE_KNOCKBACK = 0.4;

    /** Tous les 25 coups donnés, le joueur gagne +0,25 de recul pour le reste de l'épreuve. */
    public static final int EXTRA_KNOCKBACK_EACH_PUNCHES = 25;

    public static final double EXTRA_KNOCKBACK_BONUS = 0.25;

    /** Pouvoir de l'intrus (les pieds lourds) : part du recul supprimée quand il est actif (0 = rien, 1 = tout). */
    public static final double HEAVY_FEET_RESISTANCE = 0.4;

    /** Le bonus de recul accumulé après {@code punches} coups donnés. */
    public static double bonus(int punches) {
        return (punches / EXTRA_KNOCKBACK_EACH_PUNCHES) * EXTRA_KNOCKBACK_BONUS;
    }

    /** Force du recul d'un coup donné par un joueur qui en est à son {@code punches}-ième coup. */
    public static double strength(int punches, boolean victimHeavy) {
        double resistance = victimHeavy ? HEAVY_FEET_RESISTANCE : 0;
        return (BASE_KNOCKBACK + bonus(punches)) * (1 - resistance);
    }

    /** Barre d'action de celui qui frappe : le bonus de recul et la progression vers le suivant. */
    public static String punchBar(int punches) {
        int percent = (punches % EXTRA_KNOCKBACK_EACH_PUNCHES) * 100 / EXTRA_KNOCKBACK_EACH_PUNCHES;
        return String.format(Locale.ROOT, "+%.2f | %d%%", bonus(punches), percent).replace('.', ',');
    }

    /** « 40 » : la part de recul supprimée, telle qu'on l'affiche à l'intrus. */
    public static int heavyPercent() {
        return (int) Math.round(HEAVY_FEET_RESISTANCE * 100);
    }

    /**
     * Un joueur dont les pieds passent sous cette hauteur est tombé de la plateforme. Une plateforme plate (tous les
     * blocs à la même hauteur) élimine dès qu'on descend d'un demi-bloc sous sa surface : un joueur repoussé qui atterrit
     * sur le sol juste en dessous, ou dans l'eau, est éliminé tout de suite et n'a pas besoin de tomber dans le vide.
     * Une plateforme en relief garde la limite d'avant (deux blocs sous son point le plus bas), car on peut y marcher
     * plus bas que sa surface la plus haute.
     */
    public static double fallY(int minBlockY, int maxBlockY) {
        return minBlockY == maxBlockY ? maxBlockY + 0.5 : minBlockY - 1;
    }
}
