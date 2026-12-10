package com.intrus.minigame.bonbloc;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Tout ce que Le bon bloc demande au monde : plancher à copier, blocs, téléportations. {@link BukkitBonBlocField} l'adapte à
 * Paper ; les tests utilisent une version simulée, ce qui permet de vérifier toute la logique de l'épreuve.
 */
public interface BonBlocField {

    /** Un type de bloc annoncé : {@code key} l'identifie, {@code name} est affiché aux joueurs. */
    record Target(String key, String name) {}

    /**
     * Choisit le plancher du round : au hasard, sans reprendre un plancher avant d'avoir joué tous les autres
     * (et jamais deux fois de suite s'il y a le choix). Rend {@code null} si aucun plancher n'est utilisable.
     */
    String pickFloor(String previous);

    /** Copie ce plancher dans l'arène, puis y téléporte les joueurs sur le spawn, et les protège pour l'épreuve. */
    void enter(String floor, List<UUID> players);

    /** Tire le type de bloc du round parmi ceux du plancher en place, ou {@code null} si le sol est vide. */
    Target pickTarget(String map);

    /** Remplit toute la barre d'inventaire de ces joueurs avec le bloc annoncé. */
    void fillHotbar(Collection<UUID> players, Target target);

    /** Vide la barre d'inventaire de ces joueurs (le bloc du round précédent), leur barre d'origine reste gardée. */
    void clearHotbar(Collection<UUID> players);

    /** Fait disparaître tous les blocs du sol de l'arène qui ne sont pas du type annoncé. */
    void vanish(String map, Target target);

    /** Ceux de {@code alive} qui sont passés sous la hauteur d'élimination (ou qui ne sont plus connectés). */
    Set<UUID> fallen(String map, Collection<UUID> alive);

    /** Un joueur éliminé regarde la suite depuis la map. */
    void spectate(UUID player, String map);

    /** Fin de l'épreuve : arène remise à neuf, barres d'inventaire et protections rendues. */
    void cleanup();
}
