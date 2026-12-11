package com.intrus.minigame.infection;

import java.util.Collection;
import java.util.UUID;

/**
 * Tout ce que l'Infection demande au monde : protections, apparence des infectés, vitesse, objets de l'intrus.
 * {@link BukkitInfectionField} l'adapte à Paper ; les tests utilisent une version simulée.
 */
public interface InfectionField {

    /** Ce que le monde signale à l'épreuve. */
    interface Events {

        /** {@code attacker} a frappé {@code victim} (les dégâts sont déjà annulés par le monde). */
        void hit(UUID attacker, UUID victim);

        /** L'intrus a fait un clic droit avec l'objet de vitesse {@code level} (0 à 3). */
        void speedChosen(UUID player, int level);

        /** Un joueur de l'épreuve se déconnecte. */
        void left(UUID player);
    }

    void listen(Events events);

    /** Ni dégâts, ni faim, ni chute, inventaire verrouillé : pour tous les joueurs de l'épreuve. */
    void protect(Collection<UUID> players);

    /** Tête de zombie et armure de cuir verte (le contenu d'origine est gardé). */
    void infect(UUID player);

    /** Une salve de particules vertes sur ce joueur. */
    void particles(UUID player);

    /** Donne à l'intrus ses 4 objets de vitesse (invisibles pour les autres). */
    void giveSpeedItems(UUID intrus);

    /** Fixe la vitesse de ce joueur : 1 = normale, 1,1 = +10 %. */
    void setSpeed(UUID player, double multiplier);

    /** Fait briller (blanc) ou non ces joueurs : les survivants des 30 dernières secondes. */
    void glow(Collection<UUID> players, boolean on);

    /** Fin de l'épreuve : inventaires, vitesses, lueurs et protections rendus. */
    void cleanup();
}
