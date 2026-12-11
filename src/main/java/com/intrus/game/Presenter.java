package com.intrus.game;

import java.util.List;

/**
 * Le présentateur de la salle du conseil : le texte qu'il dit au début de la partie et le rythme de son animation.
 * Une phrase = un message dans le chat + le son de parole + les poses « parle » qui s'enchaînent ; ensuite il se
 * tait (pose « repos ») le temps que les joueurs lisent, puis une courte pause avant la phrase suivante.
 */
final class Presenter {

    private Presenter() {}

    /** Ce qu'il dit, phrase par phrase (un message de chat chacune). */
    static final List<String> LINES = List.of(
            "Bienvenue à tous dans l'événement Intrus !",
            "Vous allez enchaîner plusieurs épreuves, pour tenter de gagner des points.",
            "Mais attention : un intrus s'est glissé parmi vous.",
            "Lui seul connaît son rôle, il possède un avantage significatif pour gagner les épreuves.",
            "À la fin de chaque manche, vous votez pour le démasquer.",
            "Trouver l'intrus rapporte des points, et le meilleur total remporte la partie.",
            "Bonne chance… et méfiez-vous de tout le monde !");

    /** Durée du son de parole (1,85 s) arrondie : les images « parle » tournent pendant ce temps. */
    static final long TALK_TICKS = 38;

    /** Une pose « parle » dure 4 ticks : 5 changements d'image par seconde (contre ~3 avant). */
    static final long POSE_TICKS = 4;

    /** Temps de lecture minimum après le son, et en plus par caractère de la phrase. */
    static final long MIN_READ_TICKS = 20;
    static final long READ_TICKS_PER_CHAR = 1;

    /** Silence entre la fin de la lecture et la phrase suivante (1,5 s). */
    static final long GAP_TICKS = 30;

    /** Le présentateur (« repos ») est renvoyé à l'écran toutes les secondes pour que l'image ne s'efface pas. */
    static final long REFRESH_TICKS = 20;

    /** Durée de la phrase {@code line} en tout : son, lecture et pause. */
    static long lineTicks(String line) {
        long talk = (TALK_TICKS + POSE_TICKS - 1) / POSE_TICKS * POSE_TICKS; // les poses « parle » sont entières
        return talk + quietTicks(line);
    }

    /** Durée du discours entier. */
    static long totalTicks() {
        return LINES.stream().mapToLong(Presenter::lineTicks).sum();
    }

    /** Durée de silence après le son pour la phrase {@code line}, lecture et pause comprises. */
    static long quietTicks(String line) {
        return Math.max(MIN_READ_TICKS, line.length() * READ_TICKS_PER_CHAR) + GAP_TICKS;
    }
}
