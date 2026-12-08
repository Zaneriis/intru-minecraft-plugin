package com.intrus.minigame;

/**
 * Contrat commun des épreuves : préparer l'arène, démarrer, appliquer le pouvoir de l'intrus, rendre le
 * classement, nettoyer (document : « Architecture technique »).
 */
public interface MiniGame {

    /**
     * Démarre l'épreuve. L'arène et le décompte « prêt » sont déjà passés. L'épreuve appelle
     * {@link MiniGameContext#finish} exactement une fois, avec son classement.
     */
    void start(MiniGameContext context);

    /** Arrête l'épreuve et nettoie tout ce qu'elle a créé. Appelé à la fin normale, au skip et au stop. */
    default void stop() {}
}
