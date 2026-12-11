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

    /** Identifiants des vraies épreuves (hors épreuves de test). */
    public List<String> realIds() {
        return entries.values().stream().filter(e -> !e.debugOnly()).map(Entry::id).toList();
    }

    /** Épreuves autorisées par la config (clé games) ; vide = toutes. Limite aussi la roue affichée. */
    public void setEnabledFilter(Supplier<java.util.Set<String>> enabled) {
        this.enabledFilter = enabled;
    }

    private Supplier<java.util.Set<String>> enabledFilter = java.util.Set::of;

    public List<String> ids() {
        return new ArrayList<>(entries.keySet());
    }

    /** Les épreuves qui défilent sur la roue : toutes les vraies épreuves (celles de test s'il n'y en a aucune). */
    public List<String> wheelIds() {
        List<String> real = entries.values().stream().filter(e -> !e.debugOnly()).map(Entry::id).toList();
        return real.isEmpty() ? ids() : real;
    }

    /** Les épreuves qui défilent sur la roue d'une partie qui joue {@code gameId} : les vraies, ou les factices. */
    public List<String> wheelIds(String gameId) {
        boolean debug = get(gameId).map(Entry::debugOnly).orElse(false);
        java.util.Set<String> enabled = enabledFilter.get();
        List<String> same = entries.values().stream().filter(e -> e.debugOnly() == debug)
                .filter(e -> debug || enabled.isEmpty() || enabled.contains(e.id()) || e.id().equals(gameId))
                .map(Entry::id).toList();
        return same.isEmpty() ? ids() : same;
    }

    /**
     * Tire {@code rounds} épreuves sans jamais deux fois la même dans une partie. S'il y en a moins que de
     * manches, la partie compte autant de manches que d'épreuves. Les épreuves de test ne sont tirées que
     * s'il n'existe aucune vraie épreuve jouable ; elles se répètent alors pour atteindre le nombre de manches.
     */
    public List<String> draw(Random random, int rounds) {
        return draw(random, rounds, id -> true);
    }

    /** Comme {@link #draw(Random, int)} mais seules les vraies épreuves acceptées par {@code playable} sont tirées. */
    public List<String> draw(Random random, int rounds, java.util.function.Predicate<String> playable) {
        List<String> pool = new ArrayList<>();
        entries.values().stream().filter(e -> !e.debugOnly() && playable.test(e.id())).forEach(e -> pool.add(e.id()));
        if (pool.isEmpty()) {
            // Aucune vraie épreuve jouable (aucune n'existe, ou leur arène est incomplète) : les factices, s'il y en a.
            entries.values().stream().filter(Entry::debugOnly).forEach(e -> pool.add(e.id()));
            return cycle(random, pool, rounds);
        }
        Collections.shuffle(pool, random);
        return new ArrayList<>(pool.subList(0, Math.min(rounds, pool.size())));
    }

    /**
     * Sans aucune vraie épreuve, les épreuves factices se répètent pour atteindre le nombre de manches voulu
     * (jamais deux fois la même d'affilée quand il y en a plusieurs) : on peut tester une partie de dix manches.
     */
    private static List<String> cycle(Random random, List<String> pool, int rounds) {
        List<String> plan = new ArrayList<>();
        while (plan.size() < rounds && !pool.isEmpty()) {
            List<String> lap = new ArrayList<>(pool);
            Collections.shuffle(lap, random);
            if (!plan.isEmpty() && lap.size() > 1 && lap.get(0).equals(plan.get(plan.size() - 1))) {
                Collections.swap(lap, 0, 1);
            }
            for (String id : lap) {
                if (plan.size() < rounds) {
                    plan.add(id);
                }
            }
        }
        return plan;
    }
}
