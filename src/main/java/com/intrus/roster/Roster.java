package com.intrus.roster;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Qui joue et qui regarde (document : « Inscription des joueurs »). Tous les joueurs connectés sont inscrits
 * automatiquement ; l'admin peut en exclure en les passant spectateurs. Ce statut survit aux déconnexions
 * (il est sauvegardé à chaque changement).
 */
public final class Roster {

    private final Set<UUID> spectators;
    private final Consumer<Set<UUID>> saver;

    public Roster(Collection<UUID> spectators, Consumer<Set<UUID>> saver) {
        this.spectators = new LinkedHashSet<>(spectators);
        this.saver = saver;
    }

    public boolean isSpectator(UUID player) {
        return spectators.contains(player);
    }

    /** Change le statut ; renvoie {@code false} si le joueur avait déjà ce statut. */
    public boolean setSpectator(UUID player, boolean spectator) {
        boolean changed = spectator ? spectators.add(player) : spectators.remove(player);
        if (changed) {
            saver.accept(Set.copyOf(spectators));
        }
        return changed;
    }

    public Set<UUID> spectators() {
        return Set.copyOf(spectators);
    }

    /** Les joueurs connectés qui jouent (tous sauf les spectateurs). */
    public List<UUID> players(Collection<UUID> online) {
        return online.stream().filter(p -> !spectators.contains(p)).toList();
    }

    /** Les spectateurs connectés. */
    public List<UUID> watchers(Collection<UUID> online) {
        return online.stream().filter(spectators::contains).toList();
    }
}
