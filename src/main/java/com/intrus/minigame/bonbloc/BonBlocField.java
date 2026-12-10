package com.intrus.minigame.bonbloc;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Tout ce que Le bon bloc demande au monde : maps, blocs, téléportations. {@link BukkitBonBlocField} l'adapte à
 * Paper ; les tests utilisent une version simulée, ce qui permet de vérifier toute la logique de l'épreuve.
 */
public interface BonBlocField {

    /** Un type de bloc annoncé : {@code key} l'identifie, {@code name} est affiché aux joueurs. */
    record Target(String key, String name) {}

    /**
     * Choisit la map du round parmi celles qui ont assez de spawns pour {@code players} joueurs, sans reprendre
     * {@code previous} s'il y a le choix. Rend {@code null} si aucune map n'est utilisable.
     */
    String pickMap(String previous, int players);

    /** Remet la map à neuf puis y téléporte les joueurs, sur des points sûrs, et les protège pour l'épreuve. */
    void enter(String map, List<UUID> players);

    /** Tire le type de bloc du round parmi ceux du sol de la map, ou {@code null} si le sol est vide. */
    Target pickTarget(String map);

    /** Remplit toute la barre d'inventaire de ces joueurs avec le bloc annoncé. */
    void fillHotbar(Collection<UUID> players, Target target);

    /** Fait disparaître tous les blocs du sol qui ne sont pas du type annoncé. */
    void vanish(String map, Target target);

    /** Ceux de {@code alive} qui sont passés sous la hauteur d'élimination (ou qui ne sont plus connectés). */
    Set<UUID> fallen(String map, Collection<UUID> alive);

    /** Un joueur éliminé regarde la suite depuis la map. */
    void spectate(UUID player, String map);

    /** Fin de l'épreuve : maps remises à neuf, barres d'inventaire et protections rendues. */
    void cleanup();
}
