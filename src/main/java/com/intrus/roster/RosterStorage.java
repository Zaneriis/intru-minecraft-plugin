package com.intrus.roster;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;

/** Fichier {@code spectateurs.yml} : la liste des spectateurs, gardée d'un redémarrage à l'autre. */
public final class RosterStorage {

    private RosterStorage() {}

    public static Set<UUID> load(File file) {
        Set<UUID> out = new LinkedHashSet<>();
        if (!file.exists()) {
            return out;
        }
        List<String> raw = YamlConfiguration.loadConfiguration(file).getStringList("spectateurs");
        for (String id : raw) {
            try {
                out.add(UUID.fromString(id));
            } catch (IllegalArgumentException ignored) {
                // ligne invalide dans un fichier édité à la main : on l'ignore
            }
        }
        return out;
    }

    public static void save(File file, Set<UUID> spectators) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("spectateurs", spectators.stream().map(UUID::toString).toList());
        File parent = file.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        yaml.save(file);
    }
}
