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
}
