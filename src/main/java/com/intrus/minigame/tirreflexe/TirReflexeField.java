package com.intrus.minigame.tirreflexe;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Tout ce que Tir réflexe demande au monde : arbalètes, cibles qui tombent des capsules, trappes. {@link
 * BukkitTirReflexeField} l'adapte à Paper ; les tests utilisent une version simulée.
 */
public interface TirReflexeField {

    /** Ce que le monde raconte à l'épreuve : un tir qui touche une cible, un tir perdu. */
    interface Events {
        /** {@code tick} est le tick serveur de l'impact : même tick, ex æquo. */
        void hit(UUID shooter, int targetId, long tick);

        void miss(UUID shooter);
    }

    /** Nombre d'emplacements de cibles utilisables (0 si l'arène est vide). */
    int slots();

    /** Arrivée : arbalètes chargées en main, protections, tirs interdits tant que {@link #setShooting} n'est pas vrai. */
    void equip(List<UUID> players);

    /** Autorise ou interdit les tirs. */
    void setShooting(boolean on);

    /** Où l'épreuve est avertie des tirs. */
    void listen(Events events);

    /** Fait apparaître une cible dans la capsule de {@code slot} ; rend son identifiant. */
    int spawn(int slot, boolean good);

    /** La cible est-elle sortie de sa capsule (visible des joueurs) ? */
    boolean emerged(int targetId);

    /** Étincelles de coup critique sur la cible touchée. */
    void sparkle(int targetId);

    /** Ouvre la trappe sous la cible : elle tombe hors de vue. */
    void openTrap(int targetId);

    /** Supprime la cible tombée et referme la trappe. */
    void discard(int targetId);

    /** Fin : cibles supprimées, trappes refermées, flèches retirées, inventaires et protections rendus. */
    void cleanup();

    /** Rend à ces joueurs leur inventaire (ils partent ou l'épreuve est finie). */
    default void release(Collection<UUID> players) {}
}
