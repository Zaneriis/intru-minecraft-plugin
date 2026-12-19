package com.intrus.minigame;

import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Ce que la partie donne à une épreuve qui démarre. */
public interface MiniGameContext {

    /** Joueurs présents au départ de l'épreuve : barème, nombre de rangées, de coffres… se calculent dessus. */
    List<UUID> participants();

    /** Intrus de la manche (déjà tirés, parmi les participants). */
    Set<UUID> intrus();

    GameEnvironment environment();

    Ticker ticker();

    /**
     * Coupe la musique de l'épreuve (si elle en a une) : à appeler au moment où le son de fin d'épreuve démarre,
     * sans attendre {@link #finish}. Sans effet s'il n'y a pas de musique.
     */
    default void stopMusic() {}

    /** (Re)lance la musique de l'épreuve depuis le début, après un {@link #stopMusic()}. Sans effet s'il n'y a pas de musique. */
    default void startMusic() {}

    /**
     * Rend le classement du meilleur au moins bon ; les joueurs d'un même groupe sont ex æquo. Un participant
     * absent du classement est classé dernier. Ne fait rien si l'épreuve est déjà terminée.
     */
    void finish(List<List<UUID>> rankingGroups);

    /**
     * Comme {@link #finish(List)}, mais {@code averaged} ne prend pas part au barème : les autres joueurs sont
     * classés comme dans une épreuve à N − 1 joueurs, et lui reçoit la moyenne de ces points (Infection : le patient
     * zéro). Il doit figurer dans {@code rankingGroups} (sa place n'est qu'indicative dans l'affichage du classement).
     */
    default void finish(List<List<UUID>> rankingGroups, UUID averaged) {
        finish(rankingGroups);
    }
}
