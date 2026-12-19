package com.intrus.minigame.couloir;

import com.intrus.minigame.couloir.CouloirRules.Animation;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Tout ce que Le couloir des portes demande au monde : portes, sections de sol, événements d'élimination.
 * {@link BukkitCouloirField} l'adapte à Paper ; les tests utilisent une version simulée.
 */
public interface CouloirField {

    /** Nombre de rangées posées en entier (portes et sol), à partir de la première. */
    int availableRows();

    /** Protège les joueurs de l'épreuve (invulnérables, rien à casser ni poser). Peut être appelé plusieurs fois. */
    void prepare(List<UUID> players);

    /**
     * Lit l'arène pour {@code rows} rangées : garde l'état d'origine du sol de chaque section et affiche « Rangée n/N » au-dessus
     * des portes. Rend le nombre de rangées utilisables (0 si le monde est introuvable).
     */
    int setup(int rows);

    /** La porte (de 0 à 2) de la rangée {@code row} (à partir de 1) que ce joueur est en train de franchir, ou -1. */
    int doorAt(UUID player, int row);

    /** Ceux de {@code alive} passés sous le sol (ou plus connectés) : ils sont tombés. */
    Set<UUID> fallen(Collection<UUID> alive);

    /** Les blocs de la section {@code section} (à partir de 0) se fissurent : particules et craquements. */
    void crack(int section);

    /** Le sol de la section disparaît. */
    void collapse(int section);

    /** Montre à l'intrus, à lui seul, une porte entourée d'un contour vert (bonne) ou rouge (piégée). */
    void reveal(UUID intrus, int row, int door, boolean good);

    /** Retire le contour montré à l'intrus. */
    void unreveal(UUID intrus);

    /** Joue l'événement sur ce joueur seul : il ne bouge plus et ne prend aucun dégât. Ne dure pas plus de 3 s. */
    void startElimination(UUID player, Animation animation);

    /** Fin de l'événement : le joueur est libéré, les entités de l'événement sont retirées. */
    void endElimination(UUID player);

    /** Le joueur a franchi la dernière rangée : il court vers l'arrivée, avec speed 2 si {@code fast}. */
    void startRun(UUID player, boolean fast);

    /** Vrai si le joueur est dans la zone d'arrivée. */
    boolean inArrival(UUID player);

    /** Le joueur est arrivé : plus de speed, feu d'artifice là où il se trouve. */
    void arrive(UUID player);

    /** Le joueur éliminé regarde la suite depuis le point spectateur. */
    void spectate(UUID player);

    /** Un joueur part : il retrouve ses vitesses et sa vulnérabilité (sinon elles seraient sauvegardées). */
    void release(UUID player);

    /** Fin de l'épreuve : sol remis à neuf, panneaux, contours et entités retirés, joueurs libérés. */
    void cleanup();
}
