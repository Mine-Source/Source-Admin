package com.sourceadmin.gui;

import com.sourceadmin.SourceAdmin;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;

/** Player head icons. */
public final class Heads {

    private Heads() {
    }

    public static ItemStack of(SourceAdmin plugin, OfflinePlayer owner, Component name, List<Component> lore) {
        ItemStack item = plugin.icons().simple(Material.PLAYER_HEAD, name, lore);
        return withOwner(item, owner);
    }

    public static ItemStack withOwner(ItemStack item, OfflinePlayer owner) {
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof SkullMeta skull) {
            skull.setOwningPlayer(owner);
            item.setItemMeta(skull);
        }
        return item;
    }
}
