package com.intrus;

import org.bukkit.plugin.java.JavaPlugin;

/**
 * Point d'entrée du plugin « L'intrus ».
 *
 * <p>Le câblage des services (partie, score, vote…) arrive dans les PR suivantes.
 */
public final class IntrusPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getLogger().info("L'intrus est prêt.");
    }

    @Override
    public void onDisable() {
        getLogger().info("L'intrus est arrêté.");
    }
}
