package com.intrus.minigame;

/**
 * Contrat commun des épreuves : préparer l'arène, démarrer, appliquer le pouvoir de l'intrus, rendre le
 * classement, nettoyer (document : « Architecture technique »).
 */
public interface MiniGame {

    /**
     * Arrivée sur l'épreuve : appelé sous le fondu au noir, après une attente de 3 s sans compte à rebours dans la
     * salle du conseil. L'épreuve y place ses joueurs (téléportation sur sa map, protection, remise à neuf du
     * décor) pour qu'ils lisent les règles et se mettent « prêts » directement dans l'arène. Par défaut la partie
     * téléporte les joueurs sur les points « spawn » de l'arène et l'épreuve n'a rien à faire ici.
     * {@code context.participants()} donne les joueurs présents à cet instant. Si l'épreuve prépare quelque chose, elle
     * le nettoie dans {@link #stop()} même si elle n'a jamais démarré. Limite : un joueur qui se reconnecte pendant les règles
     * est seulement téléporté sur les points « spawn » de l'arène, sans passer par {@code prepare}. Si l'épreuve
     * lève une exception ici, elle n'est pas démarrée : la manche se termine avec tous les joueurs ex æquo.
     */
    default void prepare(MiniGameContext context) {}

    /**
     * Démarre l'épreuve. L'arène et le décompte « prêt » sont déjà passés. L'épreuve appelle
     * {@link MiniGameContext#finish} exactement une fois, avec son classement.
     */
    void start(MiniGameContext context);

    /** Arrête l'épreuve et nettoie tout ce qu'elle a créé. Appelé à la fin normale, au skip et au stop. */
    default void stop() {}
}
