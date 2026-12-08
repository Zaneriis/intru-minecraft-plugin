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
