package com.intrus.minigame.tirreflexe;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Tout ce que Tir réflexe demande au monde : arbalètes, cible qui tombe et trappe. {@link
 * BukkitTirReflexeField} l'adapte à Paper ; les tests utilisent une version simulée.
 */
public interface TirReflexeField {

    /** Ce que le monde raconte à l'épreuve : un tir qui touche une cible, un tir perdu. */
    interface Events {
        /** {@code tick} est le tick serveur de l'impact : même tick, ex æquo. */
        void hit(UUID shooter, int targetId, long tick);

        void miss(UUID shooter);
    }

    /** La position de la cible est-elle posée et utilisable ? */
    boolean hasTarget();

    /** Arrivée : protections et inventaire gardé, tirs interdits. L'arbalète n'est donnée qu'au départ ({@link #setShooting} vrai), après le « prêt ». */
    void equip(List<UUID> players);

    /** Autorise ou interdit les tirs. */
    void setShooting(boolean on);

    /** Où l'épreuve est avertie des tirs. */
    void listen(Events events);

    /** Fait apparaître une cible au point d'apparition (en hauteur : elle tombe sur la trappe) ; rend son identifiant. */
    int spawn(boolean good);

    /** Étincelles de coup critique sur la cible touchée. */
    void sparkle(int targetId);

    /** Ouvre la trappe sous la cible : elle tombe hors de vue. */
    void openTrap(int targetId);

    /** Supprime la cible tombée et referme la trappe. */
    void discard(int targetId);

    /** Fin : cibles supprimées, flèches retirées, inventaires et protections rendus. */
    void cleanup();

    /** Rend à ces joueurs leur inventaire (ils partent ou l'épreuve est finie). */
    default void release(Collection<UUID> players) {}
}
