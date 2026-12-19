package com.intrus.minigame.trouvebloc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tout ce que Trouve ton bloc demande au monde : rangées de blocs posées par l'admin, têtes révélées, joueur actif.
 * {@link BukkitTrouveBlocField} l'adapte à Paper ; les tests utilisent une version simulée.
 */
public interface TrouveBlocField {

    /** Un clic gauche d'un joueur de l'épreuve sur un bloc d'une rangée en jeu. */
    interface BreakHandler {
        void broke(UUID player, int row, int index);
    }

    /**
     * Nombre de rangées utilisables pour {@code players} joueurs : rangées complètes et valides, à la suite depuis la
     * première, qui ont au moins {@code players} blocs.
     */
    int usableRows(int players);

    /** Protège les joueurs de l'épreuve (invulnérables, rien à casser ni poser). Peut être appelé plusieurs fois. */
    void prepare(List<UUID> players);

    /** Pseudo et lueur de chaque joueur dans sa couleur (équipes). */
    void assignColors(Map<UUID, PlayerColor> colors);

    /**
     * Prépare le plateau : les {@code blocksPerRow} blocs du <b>centre</b> de chacune des {@code rows} premières rangées
     * sont de la terracotta jaune vernissée ; tout le reste des rangées posées (blocs en trop, rangées inutilisées) est retiré jusqu'à
     * {@link #cleanup()}.
     */
    void load(int rows, int blocksPerRow);

    /** Titre d'arrivée du joueur : le sous-titre est écrit dans sa couleur. */
    void colorTitle(UUID player, String title, String subtitle, PlayerColor color);

    /**
     * Début d'un essai : le joueur est placé devant la rangée {@code row}, reçoit la pioche (s'il ne l'a pas déjà) et
     * brille de sa couleur. Rappelé à chaque rangée trouvée.
     */
    void beginAttempt(UUID player, int row, PlayerColor color);

    /** Fin du tour : pioche reprise, lueur éteinte, le joueur retrouve sa place d'attente. */
    void endTurn(UUID player);

    /** Le bloc devient du béton de la couleur du propriétaire, surmonté de sa tête. */
    void reveal(int row, int index, UUID owner, PlayerColor color);

    /** Le bloc redevient un bloc caché (terracotta jaune vernissée), avec une bouffée de fumée. */
    void conceal(int row, int index);

    /** Où l'épreuve est avertie des clics sur les blocs. */
    void onBreak(BreakHandler handler);

    /** Index du bloc de la rangée {@code row} que ce joueur vise, ou -1. */
    int aimedIndex(UUID player, int row);

    /** La note de l'intrus quand il vise son bloc. Pour lui seul. */
    void playHint(UUID player);

    /** Petit feu d'artifice de la couleur du joueur au-dessus de la rangée {@code row}. */
    void celebrate(int row, PlayerColor color);

    /** Un joueur part : il retrouve inventaire, lueur et vulnérabilité (sinon ils seraient sauvegardés). */
    void release(UUID player);

    /** Fin de l'épreuve : plateau remis à neuf, têtes retirées, joueurs libérés. */
    void cleanup();
}
