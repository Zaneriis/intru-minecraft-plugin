package com.intrus.display;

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

/**
 * L'objet « Pas prêt » (béton rouge) / « Prêt » (béton vert) de la barre rapide. Avec le pack, le modèle
 * {@code dulia:ready_off} / {@code dulia:ready_on} remplace l'apparence ; sans pack on garde le béton.
 */
public final class ReadyItems {

    private final NamespacedKey marker;

    public ReadyItems(Plugin plugin) {
        this.marker = new NamespacedKey(plugin, "ready_item");
    }

    public ItemStack create(boolean ready) {
        ItemStack item = new ItemStack(ready ? Material.LIME_CONCRETE : Material.RED_CONCRETE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(ready ? "Prêt" : "Pas prêt", ready ? NamedTextColor.GREEN : NamedTextColor.RED)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Clic droit pour changer", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
        meta.setItemModel(NamespacedKey.fromString(ready ? "dulia:ready_on" : "dulia:ready_off"));
        meta.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isReadyItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(marker, PersistentDataType.BYTE);
    }
}
