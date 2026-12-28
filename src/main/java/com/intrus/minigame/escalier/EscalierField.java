package com.intrus.minigame.escalier;

import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Tout ce que L'escalier de la minorité demande au monde : le panneau, les têtes, les pseudos colorés, les objets de
 * choix. {@link BukkitEscalierField} l'adapte à Paper ; les tests utilisent une version simulée.
 */
public interface EscalierField {

    /** Ce qu'on lit au-dessus de la tête d'un joueur pendant un tour (en plus de son pseudo coloré). */
    enum Tag {
        /** Croix rouge : n'a pas encore choisi. */
        WAITING,
        /** Check vert : a choisi. */
        CHOSEN,
        /** Rien de lisible : n'a pas choisi à temps. */
        MISSED
    }

    /** Nombre de colonnes que le panneau posé peut porter (0 s'il manque ou s'il est inutilisable). */
    int capacity();

    /** Pourquoi le panneau est inutilisable, ou {@code null}. */
    String problem();

    /** Protège les joueurs (invulnérables, rien à casser, poser, jeter) dès les règles. Peut être appelé plusieurs fois. */
    void prepare(List<UUID> players);

    /**
     * Met le monde de l'épreuve à minuit. Appelé à l'arrivée puis à chaque sondage : le temps qui passe ne ramène pas
     * le jour pendant l'épreuve. {@link #cleanup()} remet midi.
     */
    void night();

    /** Monte le panneau vide pour ces joueurs (une colonne chacun, dans l'ordre), les têtes et les pseudos colorés. */
    void build(List<UUID> players);

    /** Donne les objets 1, 3 et 5 (leur barre est sauvegardée à la première fois). */
    void giveChoices(List<UUID> players);

    /** Retire les objets de choix de ces joueurs. */
    void clearChoices(List<UUID> players);

    /** Appelé à chaque clic droit d'un joueur de l'épreuve sur un objet de choix (1, 3 ou 5). */
    void onChoice(BiConsumer<UUID, Integer> handler);

    /** Croix rouge, check vert ou rien au-dessus de la tête. */
    void tag(UUID player, Tag tag);

    /** Le nombre choisi, lisible au-dessus de la tête de tout le monde. */
    void showValue(UUID player, int value);

    /** Peint les cases {@code fromRow} à {@code toRow} (de 1 à 20) de sa colonne : en blanc ou de sa couleur. */
    void paint(UUID player, int fromRow, int toRow, boolean white);

    /** Joue la note de la case {@code row} pour tous les joueurs. */
    void note(int row);

    /** Grossit brièvement la tête du joueur ({@code big}) ou la remet à sa taille. */
    void headPop(UUID player, boolean big);

    /** Feu d'artifice au sommet de sa colonne. */
    void fireworks(UUID player);

    /** Un joueur part : il retrouve sa barre, son équipe et sa vulnérabilité. */
    void release(UUID player);

    /** Fin de l'épreuve : panneau remis à neuf, têtes retirées, équipes et barres rendues. */
    void cleanup();
}
