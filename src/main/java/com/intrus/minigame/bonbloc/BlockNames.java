package com.intrus.minigame.bonbloc;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Nom français d'un bloc pour le titre d'annonce (« Laine bleue »). Les blocs inconnus gardent un nom lisible. */
public final class BlockNames {

    private BlockNames() {}

    private record Color(String masculine, String feminine) {}

    private record Noun(String label, boolean feminine) {}

    private static final Map<String, Color> COLORS = new LinkedHashMap<>();
    private static final Map<String, Noun> NOUNS = new LinkedHashMap<>();
    private static final Map<String, String> BASICS = new LinkedHashMap<>();

    static {
        // Les couleurs composées d'abord : « LIGHT_BLUE » doit passer avant « BLUE ».
        COLORS.put("LIGHT_BLUE", new Color("bleu clair", "bleue claire"));
        COLORS.put("LIGHT_GRAY", new Color("gris clair", "grise claire"));
        COLORS.put("WHITE", new Color("blanc", "blanche"));
        COLORS.put("ORANGE", new Color("orange", "orange"));
        COLORS.put("MAGENTA", new Color("magenta", "magenta"));
        COLORS.put("YELLOW", new Color("jaune", "jaune"));
        COLORS.put("LIME", new Color("vert clair", "verte claire"));
        COLORS.put("PINK", new Color("rose", "rose"));
        COLORS.put("GRAY", new Color("gris", "grise"));
        COLORS.put("CYAN", new Color("cyan", "cyan"));
        COLORS.put("PURPLE", new Color("violet", "violette"));
        COLORS.put("BLUE", new Color("bleu", "bleue"));
        COLORS.put("BROWN", new Color("marron", "marron"));
        COLORS.put("GREEN", new Color("vert", "verte"));
        COLORS.put("RED", new Color("rouge", "rouge"));
        COLORS.put("BLACK", new Color("noir", "noire"));

        NOUNS.put("WOOL", new Noun("Laine", true));
        NOUNS.put("CONCRETE", new Noun("Béton", false));
        NOUNS.put("CONCRETE_POWDER", new Noun("Poudre de béton", true));
        NOUNS.put("TERRACOTTA", new Noun("Terre cuite", true));
        NOUNS.put("GLAZED_TERRACOTTA", new Noun("Terre cuite émaillée", true));
        NOUNS.put("STAINED_GLASS", new Noun("Verre", false));
        NOUNS.put("CARPET", new Noun("Tapis", false));
        NOUNS.put("CANDLE", new Noun("Bougie", true));
        NOUNS.put("SHULKER_BOX", new Noun("Boîte de shulker", true));

        BASICS.put("STONE", "Pierre");
        BASICS.put("COBBLESTONE", "Pierre taillée");
        BASICS.put("DIRT", "Terre");
        BASICS.put("GRASS_BLOCK", "Bloc d'herbe");
        BASICS.put("SAND", "Sable");
        BASICS.put("RED_SAND", "Sable rouge");
        BASICS.put("GRAVEL", "Gravier");
        BASICS.put("CLAY", "Argile");
        BASICS.put("SNOW_BLOCK", "Bloc de neige");
        BASICS.put("ICE", "Glace");
        BASICS.put("NETHERRACK", "Netherrack");
        BASICS.put("OAK_PLANKS", "Planches de chêne");
        BASICS.put("SPRUCE_PLANKS", "Planches de sapin");
        BASICS.put("BIRCH_PLANKS", "Planches de bouleau");
        BASICS.put("GLASS", "Verre");
        BASICS.put("OBSIDIAN", "Obsidienne");
        BASICS.put("SANDSTONE", "Grès");
    }

    /** @param materialName nom du matériau Bukkit, par exemple {@code BLUE_WOOL} */
    public static String french(String materialName) {
        String name = materialName.toUpperCase(Locale.ROOT);
        String basic = BASICS.get(name);
        if (basic != null) {
            return basic;
        }
        for (Map.Entry<String, Color> color : COLORS.entrySet()) {
            String prefix = color.getKey() + "_";
            if (name.startsWith(prefix)) {
                Noun noun = NOUNS.get(name.substring(prefix.length()));
                if (noun != null) {
                    Color c = color.getValue();
                    return noun.label() + " " + (noun.feminine() ? c.feminine() : c.masculine());
                }
            }
        }
        String plain = name.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(plain.charAt(0)) + plain.substring(1);
    }
}
