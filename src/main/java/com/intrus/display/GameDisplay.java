package com.intrus.display;

import java.util.Collection;
import java.util.UUID;

/**
 * Tout ce que la partie montre ou fait entendre aux joueurs : titres, roue, fondu au noir, sons, compte à
 * rebours. Les destinataires sont toujours donnés : les messages communs vont à tout le monde (spectateurs
 * compris), ce qui est réservé à l'intrus ne va qu'à lui.
 */
public interface GameDisplay {

    /** Titre et sous-titre en texte simple (les épreuves peuvent y mettre ce qu'elles veulent). */
    void title(Collection<UUID> to, String title, String subtitle);

    /** Une image de la roue ; {@code last} marque l'image finale qui reste affichée un peu plus longtemps. */
    void wheel(Collection<UUID> to, String left, String center, String right, boolean last);

    /**
     * Comme {@link #wheel(Collection, String, String, String, boolean)}, avec le nom de l'épreuve tirée sur
     * l'image finale ({@code resultName} est nul sur les autres images) : il remplace la flèche en sous-titre.
     */
    default void wheel(Collection<UUID> to, String left, String center, String right, boolean last, String resultName) {
        wheel(to, left, center, right, last);
    }

    /** Fondu vers le noir ({@code on}) ou retour à l'image ({@code !on}), pour masquer les téléportations. */
    void black(Collection<UUID> to, boolean on);

    /** Joue un son du pack ({@code dulia:…}) aux destinataires. */
    void sound(Collection<UUID> to, String key);

    /** Affiche un compte à rebours dans la boss bar, qui se vide pendant {@code ticks} ticks. */
    void countdown(Collection<UUID> to, String label, long ticks);

    /** Retire la boss bar du compte à rebours. */
    void clearCountdown();

    /**
     * Système « prêt » : donne (ou met à jour) l'objet « Pas prêt / Prêt » dans la barre de chaque joueur de
     * {@code players} et la croix rouge ou le check vert au-dessus de sa tête, selon qu'il est dans {@code ready}.
     */
    void ready(Collection<UUID> players, java.util.Set<UUID> ready);

    /** Retire les objets « prêt » et les indicateurs au-dessus des têtes. */
    void clearReady();

    /** Message dans la barre d'action (en bas de l'écran), à renvoyer régulièrement pour qu'il reste affiché. */
    void actionBar(Collection<UUID> to, String message);

    /**
     * Croix rouge ou check vert au-dessus de la tête de chacun des {@code players} : check s'il est dans
     * {@code done}. Sert au « prêt » et au vote.
     */
    void marks(Collection<UUID> players, java.util.Set<UUID> done);

    /** Retire les croix et les checks au-dessus des têtes. */
    void clearMarks();

    /**
     * Contour jaune d'un joueur accusé, visible par son seul accusateur : {@code accusations} associe chaque votant
     * au joueur qu'il accuse. Remplace l'état précédent (un accusé qui change perd son contour chez cet accusateur).
     */
    default void accusations(java.util.Map<UUID, UUID> accusations) {}

    /** Retire tous les contours d'accusation. */
    default void clearAccusations() {}

    /**
     * Faisceaux de particules jaunes en arc, de la tête de {@code from} (l'intrus) vers la tête de chacun des
     * {@code to} (ceux qui l'ont bien désigné). Visibles par tous, animés quelques instants.
     */
    default void beams(UUID from, Collection<UUID> to) {}

    /** Titre dans la couleur du type de message ; sous-titre gris. */
    default void title(Collection<UUID> to, MessageKind kind, String title, String subtitle) {
        title(to, title, subtitle);
    }

    /** Barre d'action dans la couleur du type de message. */
    default void actionBar(Collection<UUID> to, MessageKind kind, String message) {
        actionBar(to, message);
    }

    /** Compte à rebours dont la boss bar a la couleur du type de message. */
    default void countdown(Collection<UUID> to, MessageKind kind, String label, long ticks) {
        countdown(to, label, ticks);
    }

    /** Fait briller en rouge (effet lumineux avec une équipe rouge) ou arrête : la révélation de l'intrus. */
    void highlight(Collection<UUID> players, boolean on);

    /** Met à jour les points de chaque joueur, affichés sous son pseudo quand {@link #showScores} est actif. */
    default void scores(java.util.Map<UUID, Integer> points) {}

    /** Montre ({@code on}) ou cache les points sous les pseudos : visibles dans la salle du conseil seulement. */
    default void showScores(boolean on) {}

    /** Retire les points sous les pseudos (fin ou arrêt de la partie). */
    default void clearScores() {}

    /** Efface tout de suite le titre affiché (par exemple le chiffre du 3, 2, 1 quand le départ est annulé). */
    default void clearTitle(Collection<UUID> to) {}

    /** Joue une musique (catégorie « Musique custom », réglable à part des effets sonores). */
    default void music(Collection<UUID> to, String key) {}

    /** Coupe un son du pack encore en cours chez les destinataires. */
    default void stopSound(Collection<UUID> to, String key) {}

    /**
     * Affiche le présentateur au-dessus de la barre d'objets, dans la pose donnée. À renvoyer régulièrement
     * (comme la barre d'action) pour qu'il reste affiché.
     */
    default void presenter(Collection<UUID> to, PresenterPose pose) {}

    /** Retire le présentateur de l'écran. */
    default void clearPresenter(Collection<UUID> to) {}

    /** Affichage qui ne fait rien : tests et épreuves lancées sans écran. */
    GameDisplay NONE = new GameDisplay() {
        @Override
        public void title(Collection<UUID> to, String title, String subtitle) {}

        @Override
        public void wheel(Collection<UUID> to, String left, String center, String right, boolean last) {}

        @Override
        public void black(Collection<UUID> to, boolean on) {}

        @Override
        public void sound(Collection<UUID> to, String key) {}

        @Override
        public void countdown(Collection<UUID> to, String label, long ticks) {}

        @Override
        public void clearCountdown() {}

        @Override
        public void actionBar(Collection<UUID> to, String message) {}

        @Override
        public void marks(Collection<UUID> players, java.util.Set<UUID> done) {}

        @Override
        public void clearMarks() {}

        @Override
        public void highlight(Collection<UUID> players, boolean on) {}

        @Override
        public void ready(Collection<UUID> players, java.util.Set<UUID> ready) {}

        @Override
        public void clearReady() {}
    };
}
