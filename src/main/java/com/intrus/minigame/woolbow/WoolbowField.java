package com.intrus.minigame.woolbow;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Tout ce que Woolbow demande au monde : arcs, ballons et silhouettes. {@link BukkitWoolbowField} l'adapte à
 * Paper ; les tests utilisent une version simulée.
 */
public interface WoolbowField {

    /** Ce que le monde raconte à l'épreuve : une flèche qui touche un ballon. */
    interface Events {
        void hit(UUID shooter, int balloonId);
    }

    /** La zone d'apparition des ballons est-elle posée et utilisable ? */
    boolean hasZone();

    /** Où l'épreuve est avertie des tirs. */
    void listen(Events events);

    /** Arrivée : protections et inventaire gardé, tirs interdits. */
    void equip(List<UUID> players);

    /** Autorise ou interdit les tirs ; à l'autorisation, l'arc et la flèche sont donnés. */
    void setShooting(boolean on);

    /** Choisit une position libre dans la zone pour un ballon de cette couleur ; rend son identifiant, ou -1 s'il n'y a pas de place. */
    int plan(WoolbowColor color);

    /** Montre la silhouette lumineuse du ballon prévu à ces joueurs seuls. */
    void preview(int id, Collection<UUID> viewers);

    /** Le ballon apparaît à sa position (la silhouette disparaît). */
    void spawn(int id);

    /** Le ballon éclate (particules, son de laine joué à son endroit) et disparaît. */
    void pop(int id);

    /** Texte éphémère (1 s) devant les yeux de ce joueur seul : « +3 » en vert, ou le malus infligé en bleu. */
    void popup(UUID player, String text, boolean malus);

    /** Retire tous les ballons et silhouettes (fin de manche). */
    void clearBalloons();

    /** Fin : ballons et flèches retirés, inventaires et protections rendus. */
    void cleanup();

    /** Rend à ces joueurs leur inventaire (ils partent ou l'épreuve est finie). */
    default void release(Collection<UUID> players) {}
}
