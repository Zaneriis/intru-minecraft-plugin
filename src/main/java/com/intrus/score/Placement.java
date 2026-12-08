package com.intrus.score;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Points de placement d'une épreuve (document : « Score et vote »).
 *
 * <p>Points = pas × (nombre de joueurs − rang + 1). Avec un pas de 10 et 4 joueurs on retrouve 40/30/20/10.
 * Les ex æquo prennent le même rang et les mêmes points, et le rang suivant est sauté (1, 1, 3, 4).
 */
public final class Placement {

    private Placement() {}

    /** Points du rang {@code rank} (à partir de 1) dans une épreuve à {@code players} joueurs. */
    public static int points(int rank, int players, int step) {
        if (rank < 1 || rank > players) {
            throw new IllegalArgumentException("rang " + rank + " hors de 1.." + players);
        }
        return step * (players - rank + 1);
    }

    /**
     * Calcule les rangs à partir de groupes classés du meilleur au moins bon ; les joueurs d'un même groupe
     * sont ex æquo.
     */
    public static <P> Map<P, Integer> ranks(List<? extends List<P>> groups) {
        Map<P, Integer> ranks = new LinkedHashMap<>();
        int before = 0;
        for (List<P> group : groups) {
            for (P player : group) {
                if (ranks.put(player, before + 1) != null) {
                    throw new IllegalArgumentException("joueur présent dans deux groupes : " + player);
                }
            }
            before += group.size();
        }
        return ranks;
    }

    /** Points de chaque joueur pour des groupes classés du meilleur au moins bon. */
    public static <P> Map<P, Integer> pointsFor(List<? extends List<P>> groups, int step) {
        Map<P, Integer> ranks = ranks(groups);
        int players = ranks.size();
        Map<P, Integer> points = new LinkedHashMap<>();
        ranks.forEach((player, rank) -> points.put(player, points(rank, players, step)));
        return points;
    }

    /** Classement sans ex æquo : un joueur par groupe. */
    public static <P> List<List<P>> noTies(List<P> orderedPlayers) {
        List<List<P>> groups = new ArrayList<>();
        for (P player : orderedPlayers) {
            groups.add(List.of(player));
        }
        return groups;
    }
}
