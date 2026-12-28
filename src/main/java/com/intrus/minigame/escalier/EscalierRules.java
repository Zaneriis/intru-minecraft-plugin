package com.intrus.minigame.escalier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Les durées, la règle de la minorité et les couleurs de L'escalier de la minorité (document : « Épreuve 3 »).
 * Du Java pur.
 */
public final class EscalierRules {

    private EscalierRules() {}

    /** Nombre de marches (et de cases par colonne) : le premier arrivé en haut gagne. */
    public static final int STEPS_TO_WIN = 20;

    /** Les trois choix possibles, du plus petit au plus grand. */
    public static final List<Integer> CHOICES = List.of(1, 3, 5);

    /** Dix secondes pour choisir. */
    public static final long CHOICE_TICKS = 200;

    /** « Dépouillement… » : 1 s pour tous ; c'est la seconde en plus de l'intrus. */
    public static final long COUNT_TICKS = 20;

    /** Les choix restent affichés au-dessus des têtes avant que la colonne ne monte (2 s). */
    public static final long REVEAL_PAUSE_TICKS = 40;

    /** Une case de la colonne se remplit tous les 4 ticks. */
    public static final long FILL_STEP_TICKS = 4;

    /** Clignotement des nouvelles cases : 3 fois blanc puis couleur, 5 ticks par état (1,5 s en tout). */
    public static final long FLASH_STEP_TICKS = 5;

    public static final int FLASH_CYCLES = 3;

    /** La tête reste grossie ce temps après la montée. */
    public static final long HEAD_POP_TICKS = 10;

    /** Minuit pendant l'épreuve (heure du jeu en ticks), midi une fois finie. */
    public static final long NIGHT_TIME = 18000;

    public static final long NOON_TIME = 6000;

    /** Pause entre la fin d'une montée et le tour suivant. */
    public static final long NEXT_ROUND_TICKS = 30;

    /** Pause avant le premier tour (le temps de lire la couleur). */
    public static final long FIRST_ROUND_TICKS = 40;

    /** Pause sur le titre de fin avant de rendre le classement. */
    public static final long END_TITLE_TICKS = 40;

    /** Sondage des déconnexions et de la barre d'action de l'intrus. */
    public static final long POLL_TICKS = 10;

    /**
     * Garde-fou : le document n'impose aucune limite de tours, mais une partie où personne ne peut avancer ne doit pas
     * durer indéfiniment. Passé ce nombre de tours, le classement se fait au nombre de marches.
     */
    public static final int MAX_ROUNDS = 40;

    /** Pourquoi personne n'avance (ou qui avance). */
    public enum Reason {
        /** Personne n'a choisi. */
        NO_CHOICE,
        /** Un seul groupe non vide (tous les choix sont identiques) : ce groupe est la seule minorité non nulle et avance. */
        SAME,
        /** Les trois groupes ont la même taille. */
        ALL_EQUAL,
        /** Un ou deux groupes (à égalité) sont la minorité. */
        MINORITY
    }

    /**
     * Le résultat d'un tour : la taille de chaque groupe et les valeurs qui avancent (vide si personne n'avance).
     */
    public record Outcome(Map<Integer, Integer> counts, Set<Integer> advancing, Reason reason) {

        public boolean nobody() {
            return advancing.isEmpty();
        }
    }

    /**
     * Applique la règle : le plus petit groupe non vide avance de sa valeur. Deux groupes à égalité pour la minorité
     * avancent tous les deux ; trois groupes égaux ou aucun choix : personne n'avance. Un seul groupe non vide (0, 0 et 1) : il avance, les groupes vides ne comptent jamais.
     */
    public static Outcome resolve(Collection<Integer> picks) {
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        for (int value : CHOICES) {
            counts.put(value, 0);
        }
        for (int pick : picks) {
            counts.computeIfPresent(pick, (k, n) -> n + 1);
        }
        List<Integer> filled = new ArrayList<>();
        for (int value : CHOICES) {
            if (counts.get(value) > 0) {
                filled.add(value);
            }
        }
        if (filled.isEmpty()) {
            return new Outcome(counts, Set.of(), Reason.NO_CHOICE);
        }
        if (filled.size() == 1) {
            return new Outcome(counts, Set.of(filled.get(0)), Reason.SAME);
        }
        int min = Integer.MAX_VALUE;
        int max = 0;
        for (int value : filled) {
            min = Math.min(min, counts.get(value));
            max = Math.max(max, counts.get(value));
        }
        if (filled.size() == CHOICES.size() && min == max) {
            return new Outcome(counts, Set.of(), Reason.ALL_EQUAL);
        }
        Set<Integer> advancing = new TreeSet<>();
        for (int value : filled) {
            if (counts.get(value) == min) {
                advancing.add(value);
            }
        }
        return new Outcome(counts, advancing, Reason.MINORITY);
    }

    /** Marches après un gain : plafonné au sommet. */
    public static int climb(int steps, int gain) {
        return Math.min(STEPS_TO_WIN, steps + gain);
    }

    /** « 1 marche » ou « 3 marches ». */
    public static String stepsLabel(int n) {
        return n + (n > 1 ? " marches" : " marche");
    }

    /** « 1 marche : 4 · 3 marches : 6 · 5 marches : 2 » : les comptes de chaque groupe. */
    public static String countsLine(Map<Integer, Integer> counts) {
        StringBuilder sb = new StringBuilder();
        for (int value : CHOICES) {
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append(stepsLabel(value)).append(" : ").append(counts.getOrDefault(value, 0));
        }
        return sb.toString();
    }

    /** Pitch de la note de la case {@code row} (de 1 à 20) : du grave à l'aigu, sur l'étendue d'une octave et demie. */
    public static float notePitch(int row) {
        int r = Math.max(1, Math.min(STEPS_TO_WIN, row));
        return 0.5f + (r - 1) * 1.5f / (STEPS_TO_WIN - 1);
    }

    // ---------------------------------------------------------------- couleurs

    /**
     * Une couleur de joueur : le béton de sa colonne, et la couleur d'équipe de son pseudo (les 16 couleurs d'équipe
     * de Minecraft, sans le marron).
     */
    public record Hue(String name, String concrete, String teamColor) {}

    /** Les 15 couleurs, dans l'ordre d'attribution : gris foncé et noir, les moins visibles, viennent en dernier. */
    public static final List<Hue> PALETTE = List.of(
            new Hue("Blanc", "WHITE_CONCRETE", "white"),
            new Hue("Orange", "ORANGE_CONCRETE", "gold"),
            new Hue("Magenta", "MAGENTA_CONCRETE", "light_purple"),
            new Hue("Bleu clair", "LIGHT_BLUE_CONCRETE", "aqua"),
            new Hue("Jaune", "YELLOW_CONCRETE", "yellow"),
            new Hue("Vert clair", "LIME_CONCRETE", "green"),
            new Hue("Rose", "PINK_CONCRETE", "red"),
            new Hue("Gris clair", "LIGHT_GRAY_CONCRETE", "gray"),
            new Hue("Cyan", "CYAN_CONCRETE", "dark_aqua"),
            new Hue("Violet", "PURPLE_CONCRETE", "dark_purple"),
            new Hue("Bleu", "BLUE_CONCRETE", "dark_blue"),
            new Hue("Vert", "GREEN_CONCRETE", "dark_green"),
            new Hue("Rouge", "RED_CONCRETE", "dark_red"),
            new Hue("Gris foncé", "GRAY_CONCRETE", "dark_gray"),
            new Hue("Noir", "BLACK_CONCRETE", "black"));

    public static Hue hue(int index) {
        return PALETTE.get(Math.floorMod(index, PALETTE.size()));
    }
}
