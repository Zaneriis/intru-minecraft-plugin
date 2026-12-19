package com.intrus.minigame.couloir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Les durées, le nombre de rangées et les événements du Couloir des portes (document : « Épreuve 6 »). Du Java pur. */
public final class CouloirRules {

    private CouloirRules() {}

    public static final int DOORS_PER_ROW = 3;
    public static final int MIN_ROWS = 3;
    public static final int MAX_ROWS = 10;
    public static final double ROWS_PER_PLAYER = 0.6;

    /** En dessous de ce nombre de rangées jouées, le trajet jusqu'à l'arrivée se fait avec speed 2. */
    public static final int FAST_RUN_BELOW_ROWS = 7;
    /** Avant le premier effondrement (la plateforme de départ) : 20 s. */
    public static final long FIRST_COLLAPSE_TICKS = 400;
    /** Entre deux effondrements : 15 s. */
    public static final long SECTION_INTERVAL_TICKS = 300;
    /** Les blocs se fissurent pendant les 2 s qui précèdent l'effondrement. */
    public static final long CRACK_TICKS = 40;
    /** Cadence des fissures pendant ces 2 s. */
    public static final long CRACK_STEP_TICKS = 10;
    /** Ce qui reste de temps après le dernier effondrement avant de classer ceux qui sont encore là. */
    public static final long TAIL_TICKS = 400;

    /** Sondage des portes, des chutes et des départs. */
    public static final long POLL_TICKS = 2;
    /** La barre d'action « Rangée n/N » est renvoyée tous les 10 ticks. */
    public static final long ACTION_BAR_TICKS = 10;
    /** Deux joueurs éliminés par la même porte à moins de 5 ticks sont ex æquo. */
    public static final long TIE_WINDOW_TICKS = 5;
    /** Durée maximale d'un événement d'élimination : 3 s. */
    public static final long ELIMINATION_TICKS = 60;
    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    /** Un joueur franchit une porte quand il passe à moins de ce rayon (blocs, à l'horizontale) du centre de l'embrasure. */
    public static final double DOOR_RADIUS = 0.75;
    /** Écart de hauteur toléré avec le point de la porte (saut, escalier). */
    public static final double DOOR_HEIGHT = 2.5;
    /** Deux portes d'une même rangée plus proches que cela se chevaucheraient : refusé par {@code /intrus verifier}. */
    public static final double MIN_DOOR_SPACING = 1.5;

    /** Chance que la porte révélée à l'intrus soit la bonne. */
    public static final double REVEAL_GOOD_CHANCE = 0.5;

    /** Les événements d'élimination : chacun s'adresse au seul joueur qui a franchi la porte. */
    public enum Animation {
        PISTON("Catapulté par un piston"),
        GOLEM("Envoyé valser par un golem"),
        THUNDER("Foudroyé"),
        TRAPDOOR("Tombé dans une trappe"),
        ANVIL("Aplati par une enclume"),
        ROCKET("Envoyé en orbite"),
        FANGS("Croqué"),
        CHICKEN("Transformé en poulet"),
        EXPLOSION("Pulvérisé");

        private final String subtitle;

        Animation(String subtitle) {
            this.subtitle = subtitle;
        }

        /** Le sous-titre du titre « Éliminé ». */
        public String subtitle() {
            return subtitle;
        }
    }

    /** Nombre de rangées : 0,6 × joueurs arrondi au-dessus, entre 3 et 10, sans dépasser ce que l'admin a posé. */
    public static int rows(int players, int available) {
        int wanted = (int) Math.ceil(ROWS_PER_PLAYER * players);
        return Math.min(available, Math.max(MIN_ROWS, Math.min(MAX_ROWS, wanted)));
    }

    /** Tire, pour chaque porte de chaque rangée, un événement : un sac mélangé qui se remplit quand il est vide. */
    public static List<List<Animation>> drawAnimations(int rows, Random random) {
        List<Animation> bag = new ArrayList<>();
        List<List<Animation>> out = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            List<Animation> row = new ArrayList<>();
            for (int d = 0; d < DOORS_PER_ROW; d++) {
                if (bag.isEmpty()) {
                    bag.addAll(List.of(Animation.values()));
                    Collections.shuffle(bag, random);
                }
                row.add(bag.remove(bag.size() - 1));
            }
            out.add(row);
        }
        return out;
    }

    /** Le rang écrit à la française : « 1er », « 2e », « 3e »… */
    public static String ordinal(int rank) {
        return rank == 1 ? "1er" : rank + "e";
    }

    /** Le moment où la section {@code index} (de 0) s'effondre, en ticks depuis le départ. */
    public static long collapseAt(int index) {
        return FIRST_COLLAPSE_TICKS + index * SECTION_INTERVAL_TICKS;
    }

    /** Une durée en ticks écrite en secondes pour les textes. */
    public static String seconds(long ticks) {
        return String.valueOf(Math.round(ticks / 20.0));
    }
}
