package com.intrus.minigame.coffres;

import com.intrus.minigame.coffres.CoffresRules.Content;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Tout ce que Les coffres de mémoire demandent au monde : coffres posés par l'admin, objets flottants, couvercles,
 * immobilisation. {@link BukkitCoffresField} l'adapte à Paper ; les tests utilisent une version simulée.
 */
public interface CoffresField {

    /** Nombre de coffres posés par l'admin. */
    int available();

    /** Protège les joueurs de l'épreuve (invulnérables, rien à casser ni poser). Peut être appelé plusieurs fois. */
    void prepare(List<UUID> players);

    /**
     * Prend les premiers coffres posés (dans l'ordre de pose), au plus {@code contents.size()}, leur donne ce contenu (dans l'ordre) et ferme
     * leurs couvercles. Un point dont le bloc n'est plus un coffre est ignoré. Rend le nombre de coffres retenus ; le
     * jeu ne garde que les premiers contenus.
     */
    int load(List<Content> contents);

    /** Ouvre tous les coffres choisis et fait flotter leur contenu (phase de mémorisation). */
    void showAll();

    /** Retire tout le contenu flottant et referme les coffres. */
    void hideAll();

    /** Ouvre le coffre {@code chest} et fait surgir son contenu, visible par tous. */
    void reveal(int chest);

    /** Appelé à chaque clic droit d'un joueur de l'épreuve sur un coffre choisi (le numéro est l'index du contenu). */
    void onChestClick(BiConsumer<UUID, Integer> handler);

    /** Immobilise le joueur (ni marche, ni saut, ni poussée). */
    void freeze(UUID player);

    /** Lui rend sa liberté de mouvement. */
    void unfreeze(UUID player);

    /** Ramène à leur place les immobilisés qu'on a poussés. */
    void hold();

    /** Index du coffre choisi que ce joueur vise à moins de {@code range} blocs, ou -1. */
    int aimedChest(UUID player, double range);

    /** La note de l'intrus : plus la valeur est grande, plus elle est aiguë. Pour lui seul. */
    void playHint(UUID player, int apples);

    /** Un joueur part : il retrouve ses vitesses et sa vulnérabilité (sinon elles seraient sauvegardées). */
    void release(UUID player);

    /** Fin de l'épreuve : contenu retiré, coffres refermés, joueurs libérés. */
    void cleanup();
}
