package com.intrus.game;

import com.intrus.display.MessageKind;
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

    /** Comme {@link #send(UUID, String)}, avec le type de message de la charte (couleur, symbole, préfixe). */
    default void send(UUID player, MessageKind kind, String message) {
        send(player, message);
    }

    /** Comme {@link #broadcast(String)}, avec le type de message de la charte. */
    default void broadcast(MessageKind kind, String message) {
        broadcast(message);
    }

    /** Le nom d'une épreuve prêt à être inséré dans un message (mis en valeur à l'écran, tel quel ailleurs). */
    default String gameName(String displayName) {
        return displayName;
    }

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
