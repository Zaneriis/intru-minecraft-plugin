package com.intrus.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Temps simulé : les tâches ne s'exécutent que quand le test avance l'horloge. */
final class ManualTicker implements Ticker {

    private static final class Task implements Handle {
        final long due;
        final Runnable run;
        boolean cancelled;

        Task(long due, Runnable run) {
            this.due = due;
            this.run = run;
        }

        @Override
        public void cancel() {
            cancelled = true;
        }
    }

    private final List<Task> tasks = new ArrayList<>();
    private long now;

    @Override
    public Handle schedule(long ticks, Runnable task) {
        Task t = new Task(now + ticks, task);
        tasks.add(t);
        return t;
    }

    /** Avance de {@code ticks} ticks en exécutant, dans l'ordre, les tâches qui arrivent à échéance. */
    void advance(long ticks) {
        long target = now + ticks;
        while (true) {
            Task next = tasks.stream()
                    .filter(t -> !t.cancelled && t.due <= target)
                    .min(Comparator.comparingLong(t -> t.due))
                    .orElse(null);
            if (next == null) {
                break;
            }
            tasks.remove(next);
            now = Math.max(now, next.due);
            next.run.run();
        }
        now = target;
    }

    long pending() {
        return tasks.stream().filter(t -> !t.cancelled).count();
    }
}
