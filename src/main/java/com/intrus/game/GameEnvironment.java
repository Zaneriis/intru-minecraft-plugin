package com.intrus.game;

import java.util.List;
import java.util.UUID;

/**
 * Ce dont la partie a besoin du serveur : qui est connecté et comment lui parler. Les affichages riches
 * (titres, boss bars, fondu) arrivent à la PR « Affichages communs » derrière cette interface.
 */
public interface GameEnvironment {

    List<UUID> onlinePlayers();

    String name(UUID player);

    void send(UUID player, String message);

    void broadcast(String message);

    /** Met le joueur en mode spectateur (ou lui rend son mode de jeu d'avant). Sans effet s'il est hors ligne. */
    void setSpectatorMode(UUID player, boolean spectating);

    /** Le joueur a-t-il accepté et chargé le pack de ressources du serveur ? */
    boolean hasResourcePack(UUID player);

    /**
     * Vrai si le serveur ne peut pas savoir si le joueur a le pack : il était déjà connecté quand le plugin s'est
     * activé (par exemple après un /reload), donc son événement de statut a été manqué.
     */
    default boolean isResourcePackStatusUnknown(UUID player) {
        return false;
    }
}
