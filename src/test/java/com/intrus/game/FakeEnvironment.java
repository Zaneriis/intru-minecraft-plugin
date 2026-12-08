package com.intrus.game;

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

    boolean said(String fragment) {
        return broadcasts.stream().anyMatch(m -> m.contains(fragment));
    }

    long count(String fragment) {
        return broadcasts.stream().filter(m -> m.contains(fragment)).count();
    }
}
