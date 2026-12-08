package com.intrus.game;

import java.util.Collection;
import java.util.UUID;

/**
 * Téléportations entre la salle du conseil et les arènes, faites sous le fondu au noir. Les points posés par
 * l'admin (kit de setup) sont utilisés par {@code ArenaTeleporter} ; {@link #NONE} ne déplace personne.
 */
public interface Teleporter {

    /** Tout le monde, spectateurs compris, dans la salle du conseil. */
    void toCouncil(Collection<UUID> everyone);

    /**
     * Les joueurs et les spectateurs dans la salle du conseil : les joueurs à leur place, les spectateurs au point
     * spectateur. Par défaut tout le monde va au même endroit, comme {@link #toCouncil(Collection)}.
     */
    default void toCouncil(Collection<UUID> players, Collection<UUID> spectators) {
        java.util.List<UUID> everyone = new java.util.ArrayList<>(players);
        everyone.addAll(spectators);
        toCouncil(everyone);
    }

    /** Tout le monde sur l'épreuve : joueurs à leur place, spectateurs au point spectateur. */
    void toArena(String gameId, Collection<UUID> players, Collection<UUID> spectators);

    Teleporter NONE = new Teleporter() {
        @Override
        public void toCouncil(Collection<UUID> everyone) {}

        @Override
        public void toArena(String gameId, Collection<UUID> players, Collection<UUID> spectators) {}
    };
}
