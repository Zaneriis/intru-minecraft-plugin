package com.intrus.vote;

import com.intrus.display.MessageKind;
import com.intrus.game.GameEnvironment;
import com.intrus.game.Ticker;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Le vote qui suit chaque épreuve. La vraie implémentation (frapper un joueur) est {@link HitVote}. */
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

    /** Pas de vote : personne ne vote, personne n'est pénalisé. Sert aux tests de la boucle de jeu. */
    VotePhase NONE = (voters, intrus, environment, ticker, done) -> {
        environment.broadcast(MessageKind.VOTE, "[Vote] Pas encore disponible : aucun point n'est transféré.");
        done.accept(Map.of(), Set.of());
    };
}
