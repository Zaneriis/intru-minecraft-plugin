package com.intrus.game;

import com.intrus.display.MessageKind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Serveur simulé : joueurs connectés et messages reçus. */
final class FakeEnvironment implements GameEnvironment {

    final Map<UUID, String> names = new HashMap<>();
    final Set<UUID> online = new LinkedHashSet<>();
    final List<String> broadcasts = new ArrayList<>();
    final Map<UUID, List<String>> privates = new HashMap<>();

    UUID join(String name) {
        UUID id = UUID.nameUUIDFromBytes(name.getBytes());
        names.put(id, name);
        online.add(id);
        return id;
    }

    void quit(UUID id) {
        online.remove(id);
    }

    @Override
    public List<UUID> onlinePlayers() {
        return new ArrayList<>(online);
    }

    @Override
    public String name(UUID player) {
        return names.getOrDefault(player, player.toString());
    }

    @Override
    public void send(UUID player, String message) {
        privates.computeIfAbsent(player, k -> new ArrayList<>()).add(message);
    }

    @Override
    public void broadcast(String message) {
        broadcasts.add(message);
    }

    /** Type de message choisi pour chaque diffusion, dans l'ordre ({@code "TYPE|texte"}). */
    final List<String> kinded = new ArrayList<>();

    @Override
    public void broadcast(MessageKind kind, String message) {
        kinded.add(kind + "|" + message);
        broadcast(message);
    }

    @Override
    public void send(UUID player, MessageKind kind, String message) {
        kinded.add(kind + "|" + message);
        send(player, message);
    }

    /** Le type du premier message qui commence par {@code fragment}, ou {@code null}. */
    MessageKind kindOf(String fragment) {
        return kinded.stream()
                .filter(m -> m.substring(m.indexOf('|') + 1).startsWith(fragment))
                .findFirst()
                .map(m -> MessageKind.valueOf(m.substring(0, m.indexOf('|'))))
                .orElse(null);
    }

    final Set<UUID> spectatorMode = new LinkedHashSet<>();
    final Set<UUID> withPack = new LinkedHashSet<>();

    @Override
    public void setSpectatorMode(UUID player, boolean spectating) {
        if (spectating) {
            spectatorMode.add(player);
        } else {
            spectatorMode.remove(player);
        }
    }

    @Override
    public boolean hasResourcePack(UUID player) {
        return withPack.contains(player);
    }

    final Set<UUID> packUnknown = new LinkedHashSet<>();

    @Override
    public boolean isResourcePackStatusUnknown(UUID player) {
        return packUnknown.contains(player);
    }

    boolean said(String fragment) {
        return broadcasts.stream().anyMatch(m -> m.contains(fragment));
    }

    long count(String fragment) {
        return broadcasts.stream().filter(m -> m.contains(fragment)).count();
    }
}
