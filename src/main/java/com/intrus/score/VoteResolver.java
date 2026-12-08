package com.intrus.score;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dépouillement d'un vote (document : « Score et vote », étapes 7 et 8).
 *
 * <ul>
 *   <li>Bon vote : l'intrus désigné transfère {@code goodVote} points au votant.
 *   <li>Désigner un innocent : aucun effet par défaut (malus réglable).
 *   <li>Un intrus qui vote, ou qui s'abstient, n'est jamais pénalisé.
 *   <li>Abstention d'un joueur qui devait voter : il perd {@code abstainPenalty} points.
 *   <li>Un intrus ne perd jamais plus de {@code intrusLossCap} points par manche.
 * </ul>
 */
public final class VoteResolver {

    private VoteResolver() {}

    public enum Reason {
        GOOD_VOTE,
        BAD_VOTE,
        ABSTENTION
    }

    /** Transfert de {@code amount} points ; {@code to} vaut {@code null} quand les points sont simplement perdus. */
    public record Transfer<P>(P from, P to, int amount, Reason reason) {}

    public record Rules(int goodVote, int badVotePenalty, int abstainPenalty, int intrusLossCap) {}

    /**
     * @param intrus les intrus de la manche
     * @param votes vote de chaque votant (votant → joueur accusé), dans l'ordre où ils ont voté
     * @param voters les joueurs qui devaient voter ; les autres votes sont ignorés
     */
    public static <P> List<Transfer<P>> resolve(
            Set<P> intrus, Map<P, P> votes, Collection<P> voters, Rules rules) {
        List<Transfer<P>> transfers = new ArrayList<>();
        Map<P, Integer> paid = new HashMap<>();
        for (P voter : voters) {
            if (intrus.contains(voter)) {
                continue;
            }
            P target = votes.get(voter);
            if (target == null) {
                if (rules.abstainPenalty() > 0) {
                    transfers.add(new Transfer<>(voter, null, rules.abstainPenalty(), Reason.ABSTENTION));
                }
            } else if (intrus.contains(target)) {
                int already = paid.getOrDefault(target, 0);
                int amount = Math.min(rules.goodVote(), Math.max(0, rules.intrusLossCap() - already));
                if (amount > 0) {
                    paid.put(target, already + amount);
                    transfers.add(new Transfer<>(target, voter, amount, Reason.GOOD_VOTE));
                }
            } else if (rules.badVotePenalty() > 0) {
                transfers.add(new Transfer<>(voter, null, rules.badVotePenalty(), Reason.BAD_VOTE));
            }
        }
        return transfers;
    }
}
