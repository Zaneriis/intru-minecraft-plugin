package com.intrus;

import com.intrus.command.IntrusCommand;
import com.intrus.config.ConfigService;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Point d'entrée du plugin « L'intrus ».
 *
 * <p>Le câblage des autres services (partie, vote…) arrive dans les PR suivantes. Cette classe n'est pas
 * {@code final} car MockBukkit la sous-classe dans les tests.
 */
public class IntrusPlugin extends JavaPlugin {

    private ConfigService configService;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        configService = new ConfigService(getConfig(), this::saveConfig);

        PluginCommand command = getCommand("intrus");
        if (command != null) {
            IntrusCommand handler = new IntrusCommand(configService);
            command.setExecutor(handler);
            command.setTabCompleter(handler);
        }
        getLogger().info("L'intrus est prêt.");
    }

    @Override
    public void onDisable() {
        getLogger().info("L'intrus est arrêté.");
    }

    public ConfigService configService() {
        return configService;
    }
}
