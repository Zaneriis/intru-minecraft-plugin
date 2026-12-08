package com.intrus.game;

import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** {@link Ticker} branché sur le planificateur du serveur. */
public final class BukkitTicker implements Ticker {

    private final Plugin plugin;

    public BukkitTicker(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Handle schedule(long ticks, Runnable task) {
        BukkitTask bukkitTask = plugin.getServer().getScheduler().runTaskLater(plugin, task, Math.max(1, ticks));
        return bukkitTask::cancel;
    }
}
