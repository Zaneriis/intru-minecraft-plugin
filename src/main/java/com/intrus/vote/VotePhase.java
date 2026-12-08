package com.intrus.vote;

import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Le vote qui suit chaque épreuve. La vraie implémentation (frapper un joueur) arrive à la PR « Vote ». */
public interface VotePhase {

    /**
     * Lance le vote et appelle {@code done} une fois fini avec les votes (votant → accusé) et les joueurs qui
     * devaient voter.
     */
    void start(
            Collection<UUID> voters,
            Set<UUID> intrus,
            GameEnvironment environment,
            Ticker ticker,
            BiConsumer<Map<UUID, UUID>, Collection<UUID>> done);

    /** Annule un vote en cours (skip ou arrêt de la partie). */
    default void cancel() {}

    /** Pas de vote : personne ne vote, personne n'est pénalisé. Sert en attendant la PR « Vote ». */
    VotePhase NONE = (voters, intrus, environment, ticker, done) -> {
        environment.broadcast("[Vote] Pas encore disponible : aucun point n'est transféré.");
        done.accept(Map.of(), Set.of());
    };
}
