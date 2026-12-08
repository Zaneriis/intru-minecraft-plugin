package com.intrus.game;

/** Planificateur de tâches différées, abstrait pour pouvoir simuler le temps dans les tests. */
public interface Ticker {

    interface Handle {
        void cancel();
    }

    /** Exécute {@code task} dans {@code ticks} ticks (20 ticks = 1 s). */
    Handle schedule(long ticks, Runnable task);
}
