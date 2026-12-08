package com.intrus.arena;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Les points posés pour une épreuve, par type. */
public final class ArenaData {

    private final Map<String, List<Spot>> points = new LinkedHashMap<>();

    public List<Spot> spots(String type) {
        return List.copyOf(points.getOrDefault(type, List.of()));
    }

    public int count(String type) {
        return points.getOrDefault(type, List.of()).size();
    }

    public void add(String type, Spot spot) {
        points.computeIfAbsent(type, k -> new ArrayList<>()).add(spot);
    }

    /** Retire et rend le point de ce type le plus proche de {@code near}. */
    public Optional<Spot> removeNearest(String type, Spot near) {
        List<Spot> list = points.get(type);
        if (list == null || list.isEmpty()) {
            return Optional.empty();
        }
        Spot best = list.get(0);
        for (Spot s : list) {
            if (s.distanceSquared(near) < best.distanceSquared(near)) {
                best = s;
            }
        }
        list.remove(best);
        return Optional.of(best);
    }

    public Map<String, List<Spot>> all() {
        Map<String, List<Spot>> copy = new LinkedHashMap<>();
        points.forEach((k, v) -> copy.put(k, List.copyOf(v)));
        return copy;
    }
}
