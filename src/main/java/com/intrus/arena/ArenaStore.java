package com.intrus.arena;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Un fichier par épreuve : {@code plugins/Intrus/arenes/<épreuve>.yml} (monde, coordonnées, orientation), à côté de
 * {@code config.yml} qui garde les règles. On peut copier tout le dossier d'un serveur de test vers l'event.
 */
public final class ArenaStore {

    private ArenaStore() {}

    public static File file(File dir, String gameId) {
        return new File(dir, gameId + ".yml");
    }

    public static ArenaData load(File dir, String gameId) {
        ArenaData data = new ArenaData();
        File file = file(dir, gameId);
        if (!file.isFile()) {
            return data;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection points = yaml.getConfigurationSection("points");
        if (points == null) {
            return data;
        }
        for (String type : points.getKeys(false)) {
            for (Map<?, ?> m : points.getMapList(type)) {
                Spot spot = parse(m);
                if (spot != null) {
                    data.add(type, spot);
                }
            }
        }
        return data;
    }

    public static void save(File dir, String gameId, ArenaData data) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<String, List<Spot>> e : data.all().entrySet()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Spot s : e.getValue()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("world", s.world());
                m.put("x", s.x());
                m.put("y", s.y());
                m.put("z", s.z());
                m.put("yaw", (double) s.yaw());
                m.put("pitch", (double) s.pitch());
                list.add(m);
            }
            yaml.set("points." + e.getKey(), list);
        }
        File file = file(dir, gameId);
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Impossible de créer " + parent);
        }
        yaml.save(file);
    }

    private static Spot parse(Map<?, ?> m) {
        try {
            return new Spot(
                    String.valueOf(m.get("world")),
                    number(m.get("x")),
                    number(m.get("y")),
                    number(m.get("z")),
                    (float) number(m.get("yaw")),
                    (float) number(m.get("pitch")));
        } catch (RuntimeException e) {
            return null; // ligne abîmée : ignorée plutôt que de bloquer tout le chargement
        }
    }

    private static double number(Object o) {
        if (o instanceof Number n) {
            return n.doubleValue();
        }
        return Double.parseDouble(String.valueOf(o));
    }
}
