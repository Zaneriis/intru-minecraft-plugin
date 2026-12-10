package com.intrus.pack;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.intrus.display.Sounds;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Le pack de ressources ({@code resourcepack/dulia-pack}) est versionné avec le code : ce test échoue si le plugin
 * appelle un identifiant {@code dulia:…} que le pack ne contient pas, ou si le pack cite un fichier absent.
 *
 * <p>Limites : seuls les littéraux {@code "dulia:…"} écrits en entier dans le code sont repérés (un identifiant
 * construit par concaténation n'est pas vu, sauf {@code Sounds.voice}, vérifié à part), et les caractères de
 * {@code Glyphs} ne sont pas comparés à {@code font/hud.json}.
 */
class PackConsistencyTest {

    private static final Path PACK = Path.of("resourcepack", "dulia-pack");
    private static final Path DULIA = PACK.resolve("assets").resolve("dulia");
    private static final Path SOURCES = Path.of("src", "main", "java");
    private static final Pattern LITERAL = Pattern.compile("\"dulia:([a-z0-9_./-]+)\"");

    private static JsonObject json(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static JsonObject sounds() throws IOException {
        return json(DULIA.resolve("sounds.json"));
    }

    @Test
    void packIsPresent() {
        assertTrue(Files.isRegularFile(PACK.resolve("pack.mcmeta")), "resourcepack/dulia-pack/pack.mcmeta est introuvable");
        assertTrue(Files.isRegularFile(DULIA.resolve("sounds.json")), "assets/dulia/sounds.json est introuvable");
    }

    @Test
    void everySoundFileCitedBySoundsJsonExists() throws IOException {
        List<String> missing = new ArrayList<>();
        for (var event : sounds().entrySet()) {
            for (JsonElement sound : event.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
                String name = sound.isJsonObject() ? sound.getAsJsonObject().get("name").getAsString() : sound.getAsString();
                if (!name.startsWith("dulia:")) {
                    continue; // sons vanilla réutilisés
                }
                Path file = DULIA.resolve("sounds").resolve(name.substring("dulia:".length()) + ".ogg");
                if (!Files.isRegularFile(file)) {
                    missing.add(event.getKey() + " -> " + file);
                }
            }
        }
        assertTrue(missing.isEmpty(), "Fichiers de son cités par sounds.json mais absents : " + missing);
    }

    @Test
    void everyFontTextureExists() throws IOException {
        List<String> missing = new ArrayList<>();
        try (Stream<Path> fonts = Files.list(DULIA.resolve("font"))) {
            for (Path font : fonts.filter(f -> f.toString().endsWith(".json")).toList()) {
                for (JsonElement provider : json(font).getAsJsonArray("providers")) {
                    JsonObject p = provider.getAsJsonObject();
                    if (!p.has("file") || !p.get("file").getAsString().startsWith("dulia:")) {
                        continue;
                    }
                    String file = p.get("file").getAsString().substring("dulia:".length());
                    Path texture = DULIA.resolve("textures").resolve(file);
                    if (!Files.isRegularFile(texture)) {
                        missing.add(font.getFileName() + " -> " + texture);
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "Textures de police citées mais absentes : " + missing);
    }

    /** Suit chaque objet : {@code items/x.json} → modèle → modèle parent → textures. */
    @Test
    void everyItemModelAndTextureExists() throws IOException {
        List<String> missing = new ArrayList<>();
        try (Stream<Path> items = Files.list(DULIA.resolve("items"))) {
            for (Path item : items.filter(f -> f.toString().endsWith(".json")).toList()) {
                List<String> models = new ArrayList<>();
                collect(json(item), "model", models);
                for (String model : models) {
                    checkModel(model, item.getFileName().toString(), missing);
                }
            }
        }
        assertTrue(missing.isEmpty(), "Modèles ou textures d'objets cités mais absents : " + missing);
    }

    /** Vérifie le modèle {@code dulia:…} puis son parent et ses textures ; ignore les ressources vanilla. */
    private static void checkModel(String id, String from, List<String> missing) throws IOException {
        if (!id.startsWith("dulia:")) {
            return;
        }
        Path file = DULIA.resolve("models").resolve(id.substring("dulia:".length()) + ".json");
        if (!Files.isRegularFile(file)) {
            missing.add(from + " -> " + file);
            return;
        }
        JsonObject model = json(file);
        if (model.has("parent")) {
            checkModel(model.get("parent").getAsString(), file.getFileName().toString(), missing);
        }
        if (model.has("textures")) {
            for (var texture : model.getAsJsonObject("textures").entrySet()) {
                String value = texture.getValue().getAsString();
                if (value.startsWith("dulia:")) {
                    Path png = DULIA.resolve("textures").resolve(value.substring("dulia:".length()) + ".png");
                    if (!Files.isRegularFile(png)) {
                        missing.add(file.getFileName() + " -> " + png);
                    }
                }
            }
        }
    }

    /** Ajoute à {@code out} toutes les valeurs texte de la clé {@code key}, à n'importe quelle profondeur. */
    private static void collect(JsonElement node, String key, List<String> out) {
        if (node.isJsonObject()) {
            for (var entry : node.getAsJsonObject().entrySet()) {
                if (entry.getKey().equals(key) && entry.getValue().isJsonPrimitive()) {
                    out.add(entry.getValue().getAsString());
                }
                collect(entry.getValue(), key, out);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement element : node.getAsJsonArray()) {
                collect(element, key, out);
            }
        }
    }

    @Test
    void everyIdentifierUsedByThePluginExistsInThePack() throws IOException {
        Set<String> soundEvents = sounds().keySet();
        Set<String> used = new TreeSet<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                Matcher m = LITERAL.matcher(Files.readString(file));
                while (m.find()) {
                    if (!m.group(1).endsWith(".")) { // « dulia:voice. » est un préfixe, vérifié plus bas
                        used.add(m.group(1));
                    }
                }
            }
        }
        for (int n = 1; n <= 10; n++) {
            used.add(Sounds.voice(n).substring("dulia:".length()));
        }
        List<String> missing = new ArrayList<>();
        for (String id : used) {
            boolean sound = soundEvents.contains(id);
            boolean item = Files.isRegularFile(DULIA.resolve("items").resolve(id + ".json"));
            if (!sound && !item) {
                missing.add("dulia:" + id);
            }
        }
        assertTrue(missing.isEmpty(),
                "Identifiants utilisés par le plugin mais absents du pack (sounds.json ou items/) : " + missing);
    }
}
