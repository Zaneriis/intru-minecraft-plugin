package com.intrus.score;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.score.VoteResolver.Reason;
import com.intrus.score.VoteResolver.Rules;
import com.intrus.score.VoteResolver.Transfer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class VoteResolverTest {

    private static final Rules DEFAULTS = new Rules(20, 0, 20, 200);

    private static List<String> players(int n) {
        List<String> out = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            out.add("p" + i);
        }
        return out;
    }

    @Test
    void goodVoteMakesTheIntrusPayTheVoter() {
        List<String> all = List.of("a", "b", "c");
        List<Transfer<String>> t = VoteResolver.resolve(Set.of("c"), Map.of("a", "c", "b", "c"), all, DEFAULTS);
        assertEquals(
                List.of(
                        new Transfer<>("c", "a", 20, Reason.GOOD_VOTE),
                        new Transfer<>("c", "b", 20, Reason.GOOD_VOTE)),
                t);
    }

    @Test
    void accusingAnInnocentHasNoEffectByDefault() {
        List<Transfer<String>> t =
                VoteResolver.resolve(Set.of("c"), Map.of("a", "b", "b", "a"), List.of("a", "b", "c"), DEFAULTS);
        assertTrue(t.isEmpty());
    }

    @Test
    void accusingAnInnocentCanCostPointsWhenConfigured() {
        Rules rules = new Rules(20, 5, 20, 200);
        List<Transfer<String>> t = VoteResolver.resolve(Set.of("c"), Map.of("a", "b"), List.of("a"), rules);
        assertEquals(List.of(new Transfer<String>("a", null, 5, Reason.BAD_VOTE)), t);
    }

    @Test
    void accusingYourselfWhenInnocentCountsAsABadVote() {
        Rules rules = new Rules(20, 5, 20, 200);
        List<Transfer<String>> t = VoteResolver.resolve(Set.of("c"), Map.of("a", "a"), List.of("a"), rules);
        assertEquals(Reason.BAD_VOTE, t.get(0).reason());
    }

    @Test
    void intrusIsNeverPenalisedWhateverTheyDo() {
        // L'intrus vote pour un innocent, puis s'abstient dans un autre cas.
        assertTrue(VoteResolver.resolve(Set.of("c"), Map.of("c", "a"), List.of("c"), new Rules(20, 5, 20, 200))
                .isEmpty());
        assertTrue(VoteResolver.resolve(Set.of("c"), Map.of(), List.of("c"), DEFAULTS).isEmpty());
        assertTrue(VoteResolver.resolve(Set.of("c"), Map.of("c", "c"), List.of("c"), DEFAULTS).isEmpty());
    }

    @Test
    void abstentionCostsAsMuchAsAGoodVoteWouldHaveEarned() {
        List<Transfer<String>> t = VoteResolver.resolve(Set.of("c"), Map.of("a", "c"), List.of("a", "b", "c"), DEFAULTS);
        assertEquals(
                List.of(
                        new Transfer<>("c", "a", 20, Reason.GOOD_VOTE),
                        new Transfer<String>("b", null, 20, Reason.ABSTENTION)),
                t);
    }

    @Test
    void votesFromPlayersWhoDidNotHaveToVoteAreIgnored() {
        List<Transfer<String>> t = VoteResolver.resolve(Set.of("c"), Map.of("late", "c"), List.of("a", "c"), new Rules(20, 0, 0, 200));
        assertTrue(t.isEmpty());
    }

    @Test
    void anyIntrusDesignatedCountsAsAGoodVote() {
        List<Transfer<String>> t = VoteResolver.resolve(Set.of("c", "d"), Map.of("a", "d"), List.of("a"), DEFAULTS);
        assertEquals(List.of(new Transfer<>("d", "a", 20, Reason.GOOD_VOTE)), t);
    }

    @Test
    void sevenVotersTakeBackTheIntrusGain() {
        // 15 joueurs, 7 démasquent l'intrus : il donne 140 points.
        List<String> all = players(15);
        Map<String, String> votes = new LinkedHashMap<>();
        all.subList(0, 7).forEach(p -> votes.put(p, "p15"));
        all.subList(7, 14).forEach(p -> votes.put(p, "p1"));
        int paid = VoteResolver.resolve(Set.of("p15"), votes, all, DEFAULTS).stream()
                .filter(t -> t.reason() == Reason.GOOD_VOTE)
                .mapToInt(Transfer::amount)
                .sum();
        assertEquals(140, paid);
    }

    @Test
    void lossOfAnIntrusIsCappedAt200PerRound() {
        // 14 votants sur 14 démasquent l'intrus : 280 points dus, 200 payés.
        List<String> all = players(15);
        Map<String, String> votes = new LinkedHashMap<>();
        all.subList(0, 14).forEach(p -> votes.put(p, "p15"));
        List<Transfer<String>> t = VoteResolver.resolve(Set.of("p15"), votes, all, DEFAULTS);
        assertEquals(200, t.stream().mapToInt(Transfer::amount).sum());
        assertEquals(10, t.size());
    }

    @Test
    void capLeavesAPartialPaymentToTheLastVoterWhoStillGetsPaid() {
        Rules rules = new Rules(20, 0, 20, 50);
        List<Transfer<String>> t = VoteResolver.resolve(
                Set.of("x"), Map.of("a", "x", "b", "x", "c", "x", "d", "x"), List.of("a", "b", "c", "d"), rules);
        assertEquals(List.of(20, 20, 10), t.stream().map(Transfer::amount).toList());
    }

    @Test
    void capIsPerIntrus() {
        Rules rules = new Rules(20, 0, 20, 20);
        List<Transfer<String>> t = VoteResolver.resolve(
                Set.of("x", "y"), Map.of("a", "x", "b", "x", "c", "y"), List.of("a", "b", "c"), rules);
        assertEquals(2, t.size());
        assertEquals("x", t.get(0).from());
        assertEquals("y", t.get(1).from());
    }
}
