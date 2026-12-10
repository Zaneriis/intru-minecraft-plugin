package com.intrus.setup;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Les objets de la barre rapide en mode setup, reconnus par une marque invisible. */
public final class SetupKit {

    /** Chaque objet du kit et son emplacement dans la barre rapide. */
    public enum Tool {
        /** Types de point qui désignent un bloc. Clic droit sur un bloc : poser. Clic gauche sur un bloc : retirer. */
        POINT(0, Material.BLAZE_ROD, "Poser / retirer un point (bloc)", NamedTextColor.GOLD,
                "Clic droit sur un bloc : pose le point sur ce bloc", "Clic gauche sur un bloc : retire le point le plus proche"),
        /** Types de point qui sont la position du joueur. Même emplacement que la blaze rod : l'une remplace l'autre. */
        POINT_PLAYER(0, Material.TOTEM_OF_UNDYING, "Poser / retirer un point (ta position)", NamedTextColor.GOLD,
                "Clic droit : pose le point à ta position", "Clic gauche : retire le point le plus proche"),
        /** Clic droit : type suivant. Clic gauche : type précédent. */
        TYPE(1, Material.PAPER, "Type de point", NamedTextColor.AQUA,
                "Clic droit : type suivant", "Clic gauche : type précédent"),
        /** Clic : ce qui manque dans l'arène. */
        STATUS(2, Material.BOOK, "État de l'arène", NamedTextColor.GREEN, "Clic : ce qui reste à poser"),
        /** Clic droit : sortir du mode setup. */
        QUIT(8, Material.BARRIER, "Quitter le setup", NamedTextColor.RED, "Clic droit : rend ton inventaire");

        private final int slot;
        private final Material material;
        private final String label;
        private final NamedTextColor color;
        private final List<String> help;

        Tool(int slot, Material material, String label, NamedTextColor color, String... help) {
            this.slot = slot;
            this.material = material;
            this.label = label;
            this.color = color;
            this.help = List.of(help);
        }

        public int slot() {
            return slot;
        }
    }

    private final NamespacedKey marker;

    public SetupKit(Plugin plugin) {
        this.marker = new NamespacedKey(plugin, "setup_tool");
    }

    /** L'objet de pose qui convient au type de point : blaze rod pour un bloc, totem pour la position du joueur. */
    public ItemStack createPointTool(boolean onBlock) {
        return create(onBlock ? Tool.POINT : Tool.POINT_PLAYER);
    }

    public ItemStack create(Tool tool) {
        ItemStack item = new ItemStack(tool.material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(tool.label, tool.color).decoration(TextDecoration.ITALIC, false));
        meta.lore(tool.help.stream()
                .map(line -> Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false))
                .toList());
        meta.getPersistentDataContainer().set(marker, PersistentDataType.STRING, tool.name());
        item.setItemMeta(meta);
        return item;
    }

    /** L'outil que cet objet représente, ou {@code null} si ce n'est pas un objet du kit. */
    public Tool toolOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        String name = item.getItemMeta().getPersistentDataContainer().get(marker, PersistentDataType.STRING);
        if (name == null) {
            return null;
        }
        try {
            return Tool.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
