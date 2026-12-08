package com.intrus.minigame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;

/** Les épreuves connues du plugin. */
public final class MiniGameRegistry {

    /**
     * @param rules règles affichées avant l'épreuve
     * @param debugOnly épreuve de test : jamais tirée tant qu'une vraie épreuve existe
     */
    public record Entry(String id, String displayName, String rules, boolean debugOnly, Supplier<MiniGame> factory) {}

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public void register(Entry entry) {
        if (entries.putIfAbsent(entry.id(), entry) != null) {
            throw new IllegalArgumentException("épreuve déjà enregistrée : " + entry.id());
        }
    }

    public Optional<Entry> get(String id) {
        return Optional.ofNullable(entries.get(id));
    }

    public List<String> ids() {
        return new ArrayList<>(entries.keySet());
    }

    /** Les épreuves qui défilent sur la roue : toutes les vraies épreuves (celles de test s'il n'y en a aucune). */
    public List<String> wheelIds() {
        List<String> real = entries.values().stream().filter(e -> !e.debugOnly()).map(Entry::id).toList();
        return real.isEmpty() ? ids() : real;
    }

    /**
     * Tire {@code rounds} épreuves sans jamais deux fois la même dans une partie. S'il y en a moins que de
     * manches, la partie compte autant de manches que d'épreuves. Les épreuves de test ne sont tirées que
     * s'il n'existe aucune vraie épreuve.
     */
    public List<String> draw(Random random, int rounds) {
        return draw(random, rounds, id -> true);
    }

    /** Comme {@link #draw(Random, int)} mais seules les vraies épreuves acceptées par {@code playable} sont tirées. */
    public List<String> draw(Random random, int rounds, java.util.function.Predicate<String> playable) {
        List<String> pool = new ArrayList<>();
        boolean hasReal = entries.values().stream().anyMatch(e -> !e.debugOnly());
        if (hasReal) {
            entries.values().stream().filter(e -> !e.debugOnly() && playable.test(e.id())).forEach(e -> pool.add(e.id()));
        } else {
            entries.values().forEach(e -> pool.add(e.id()));
        }
        Collections.shuffle(pool, random);
        return new ArrayList<>(pool.subList(0, Math.min(rounds, pool.size())));
    }
}
