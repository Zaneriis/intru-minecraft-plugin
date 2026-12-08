package com.intrus.score;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Scores généraux de la partie. Les scores négatifs sont autorisés : l'intrus paie même s'il n'a plus de points.
 * Un joueur déconnecté garde son score, et le retrouve à son retour.
 */
public final class ScoreBook<P> {

    private final int startScore;
    private final Map<P, Integer> scores = new LinkedHashMap<>();

    public ScoreBook(int startScore) {
        this.startScore = startScore;
    }

    /** Ajoute le joueur avec le score de départ s'il n'est pas déjà connu. */
    public void register(P player) {
        scores.putIfAbsent(player, startScore);
    }

    public boolean has(P player) {
        return scores.containsKey(player);
    }

    public int get(P player) {
        Integer score = scores.get(player);
        if (score == null) {
            throw new IllegalArgumentException("joueur inconnu : " + player);
        }
        return score;
    }

    public void add(P player, int delta) {
        scores.put(player, get(player) + delta);
    }

    public void addAll(Map<P, Integer> deltas) {
        deltas.forEach(this::add);
    }

    /** Applique les transferts d'un vote : l'émetteur perd, le destinataire (s'il y en a un) gagne. */
    public void apply(Iterable<VoteResolver.Transfer<P>> transfers) {
        for (VoteResolver.Transfer<P> transfer : transfers) {
            add(transfer.from(), -transfer.amount());
            if (transfer.to() != null) {
                add(transfer.to(), transfer.amount());
            }
        }
    }

    public Map<P, Integer> snapshot() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(scores));
    }
}
