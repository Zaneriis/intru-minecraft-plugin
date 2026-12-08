package com.intrus.display;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Animation de la roue des épreuves (document : « La roue des épreuves »). Trois cases côte à côte ; à chaque
 * décalage la 2e case prend la place de la 1re, la 3e celle de la 2e et une nouvelle image entre en 3e case.
 * Rapide au début (un décalage tous les 2 ticks pendant 1 s) puis de plus en plus lent, jusqu'à l'arrêt sur
 * l'épreuve tirée dans la case du centre.
 */
public final class WheelAnimation {

    private WheelAnimation() {}

    /** Une image : {@code delay} est le nombre de ticks depuis le début de l'animation. */
    public record Frame(long delay, String left, String center, String right) {}

    /** Écart en ticks entre deux décalages successifs : 10 × 2 ticks (1 s), puis 4, 6, 8, 12. */
    static final int[] INTERVALS = {2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 4, 6, 8, 12};

    /** Pause sur l'image finale avant de continuer. */
    public static final long HOLD_TICKS = 30;

    /**
     * @param items les épreuves qui défilent sur la roue (sans doublon)
     * @param target l'épreuve tirée, qui finit dans la case du centre
     */
    public static List<Frame> frames(List<String> items, String target, Random random) {
        List<String> order = new ArrayList<>(items);
        if (!order.contains(target)) {
            order.add(target);
        }
        Collections.shuffle(order, random);
        int n = order.size();
        int steps = INTERVALS.length + 1;
        // L'image k montre seq[k], seq[k+1], seq[k+2] : la dernière doit avoir la cible au centre.
        int offset = Math.floorMod(order.indexOf(target) - steps, n);

        List<Frame> frames = new ArrayList<>();
        long delay = 0;
        for (int k = 0; k < steps; k++) {
            frames.add(new Frame(
                    delay,
                    order.get(Math.floorMod(k + offset, n)),
                    order.get(Math.floorMod(k + 1 + offset, n)),
                    order.get(Math.floorMod(k + 2 + offset, n))));
            if (k < INTERVALS.length) {
                delay += INTERVALS[k];
            }
        }
        return frames;
    }

    /** Durée de l'animation jusqu'à l'image finale comprise, pause exclue. */
    public static long duration(List<Frame> frames) {
        return frames.get(frames.size() - 1).delay();
    }
}
