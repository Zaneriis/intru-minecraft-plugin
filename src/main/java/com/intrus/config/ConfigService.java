package com.intrus.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.bukkit.configuration.file.FileConfiguration;

/** Lecture et modification validée de config.yml, utilisée par {@code /intrus config <clé> <valeur>}. */
public final class ConfigService {

    private enum Type {
        INT,
        NON_NEGATIVE_INT,
        POSITIVE_INT,
        RATIO,
        BOOLEAN,
        MODE,
        GAMES
    }

    private static final Map<String, Type> KEYS = new LinkedHashMap<>();

    static {
        KEYS.put("rounds", Type.POSITIVE_INT);
        KEYS.put("start-score", Type.INT);
        KEYS.put("placement.step", Type.POSITIVE_INT);
        KEYS.put("vote.good", Type.NON_NEGATIVE_INT);
        KEYS.put("vote.bad-penalty", Type.NON_NEGATIVE_INT);
        KEYS.put("vote.abstain-penalty", Type.NON_NEGATIVE_INT);
        KEYS.put("vote.intrus-loss-cap", Type.NON_NEGATIVE_INT);
        KEYS.put("intrus.mode", Type.MODE);
        KEYS.put("intrus.count", Type.POSITIVE_INT);
        KEYS.put("intrus.ratio", Type.RATIO);
        KEYS.put("intrus.redraw-each-round", Type.BOOLEAN);
        KEYS.put("games", Type.GAMES);
        KEYS.put("timing.vote-seconds", Type.POSITIVE_INT);
        KEYS.put("resource-pack.required", Type.BOOLEAN);
    }

    private final FileConfiguration config;
    private final Runnable save;
    private java.util.function.Supplier<java.util.Collection<String>> knownGames = List::of;

    /** Les identifiants d'épreuves acceptés par la clé {@code games} (fournis par le registre). */
    public void setKnownGames(java.util.function.Supplier<java.util.Collection<String>> known) {
        this.knownGames = known;
    }

    /** Épreuves autorisées à être tirées (clé {@code games}) ; vide = toutes. */
    public java.util.Set<String> enabledGames() {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        Object raw = config.get("games");
        if (raw instanceof java.util.Collection<?> c) {
            c.forEach(o -> out.add(String.valueOf(o).trim().toLowerCase(Locale.ROOT)));
        } else if (raw instanceof String str) {
            for (String part : str.split("[,;\\s]+")) {
                if (!part.isBlank()) {
                    out.add(part.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        out.remove("all");
        out.remove("");
        return out;
    }

    public ConfigService(FileConfiguration config, Runnable save) {
        this.config = config;
        this.save = save;
    }

    public GameSettings settings() {
        return GameSettings.from(config);
    }

    public List<String> keys() {
        return new ArrayList<>(KEYS.keySet());
    }

    /** Valeur actuelle de la clé ; si elle manque dans config.yml, la valeur par défaut qui s'applique. */
    public Optional<String> get(String key) {
        if (!KEYS.containsKey(key)) {
            return Optional.empty();
        }
        if (key.equals("games")) {
            java.util.Set<String> on = enabledGames();
            return Optional.of(on.isEmpty() ? "toutes" : String.join(", ", on));
        }
        Object value = config.get(key);
        return Optional.of(value != null ? String.valueOf(value) : defaultOf(key));
    }

    private String defaultOf(String key) {
        GameSettings s = settings();
        return switch (key) {
            case "rounds" -> String.valueOf(s.rounds());
            case "start-score" -> String.valueOf(s.startScore());
            case "placement.step" -> String.valueOf(s.placementStep());
            case "vote.good" -> String.valueOf(s.goodVote());
            case "vote.bad-penalty" -> String.valueOf(s.badVotePenalty());
            case "vote.abstain-penalty" -> String.valueOf(s.abstainPenalty());
            case "vote.intrus-loss-cap" -> String.valueOf(s.intrusLossCap());
            case "intrus.mode" -> s.intrusMode().name().toLowerCase(Locale.ROOT);
            case "intrus.count" -> String.valueOf(s.intrusCount());
            case "intrus.ratio" -> String.valueOf(s.intrusRatio());
            case "intrus.redraw-each-round" -> String.valueOf(s.redrawEachRound());
            case "games" -> "toutes";
            case "timing.vote-seconds" -> String.valueOf(s.voteSeconds());
            case "resource-pack.required" -> String.valueOf(s.resourcePackRequired());
            default -> throw new IllegalStateException("clé sans valeur par défaut : " + key);
        };
    }

    /** Résultat d'une modification : {@code ok} dit si elle a été appliquée, {@code message} est à montrer à l'hôte. */
    public record Result(boolean ok, String message) {}

    public Result set(String key, String raw) {
        Type type = KEYS.get(key);
        if (type == null) {
            return new Result(false, "Clé inconnue : " + key);
        }
        Object value;
        try {
            value = type == Type.GAMES ? parseGames(raw) : parse(type, raw);
        } catch (IllegalArgumentException e) {
            return new Result(false, e.getMessage());
        }
        config.set(key, value);
        save.run();
        if (type == Type.GAMES && value instanceof List<?> l && l.isEmpty()) {
            return new Result(true, key + " = toutes les épreuves");
        }
        return new Result(true, key + " = " + value);
    }

    /** Liste d'identifiants séparés par des virgules ; « all » (ou rien) = toutes les épreuves. */
    private List<String> parseGames(String raw) {
        List<String> ids = new ArrayList<>();
        for (String part : raw.trim().split("[,;\\s]+")) {
            String id = part.trim().toLowerCase(Locale.ROOT);
            if (id.isEmpty() || id.equals("all") || id.equals("toutes") || id.equals("tout")) {
                continue;
            }
            if (!knownGames.get().contains(id)) {
                throw new IllegalArgumentException(
                        "Épreuve inconnue : " + id + " (disponibles : " + String.join(", ", knownGames.get()) + ")");
            }
            if (!ids.contains(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static Object parse(Type type, String raw) {
        String text = raw.trim();
        switch (type) {
            case INT:
                return parseInt(text, Integer.MIN_VALUE);
            case NON_NEGATIVE_INT:
                return parseInt(text, 0);
            case POSITIVE_INT:
                return parseInt(text, 1);
            case RATIO:
                // Uniquement des chiffres avec un séparateur décimal : refuse NaN, 0.5f, 0x1p-1…
                if (!text.matches("\\d*[.,]?\\d+")) {
                    throw new IllegalArgumentException("Nombre invalide : " + raw);
                }
                try {
                    double ratio = Double.parseDouble(text.replace(',', '.'));
                    if (!(ratio > 0 && ratio <= 1)) {
                        throw new IllegalArgumentException("Il faut un nombre entre 0 (exclu) et 1 : " + raw);
                    }
                    return ratio;
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Nombre invalide : " + raw);
                }
            case BOOLEAN:
                String lower = text.toLowerCase(Locale.ROOT);
                if (lower.equals("true") || lower.equals("oui")) {
                    return true;
                }
                if (lower.equals("false") || lower.equals("non")) {
                    return false;
                }
                throw new IllegalArgumentException("Il faut true ou false : " + raw);
            case MODE:
                String mode = text.toLowerCase(Locale.ROOT);
                if (mode.equals("fixed") || mode.equals("ratio")) {
                    return mode;
                }
                throw new IllegalArgumentException("Il faut fixed ou ratio : " + raw);
            default:
                throw new IllegalStateException();
        }
    }

    /** Entier supérieur ou égal à {@code min}. */
    private static int parseInt(String text, int min) {
        try {
            int value = Integer.parseInt(text);
            if (value < min) {
                throw new IllegalArgumentException("Il faut un entier d'au moins " + min + " : " + text);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Entier invalide : " + text);
        }
    }
}
