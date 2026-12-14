package com.sourceadmin.gui;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Builds menu items from the icon definitions in menu-icons.yml. */
public final class IconFactory {

    private final SourceAdmin plugin;
    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    public IconFactory(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    public ItemStack build(CommandSender viewer, String iconId, Placeholders placeholders) {
        FileConfiguration cfg = plugin.configuration().get("menu-icons.yml");
        String base = "icons." + iconId + ".";
        Component name = plugin.languages().text(viewer, cfg.getString(base + "name", iconId), placeholders);
        List<Component> lore = new ArrayList<>();
        for (String line : cfg.getStringList(base + "lore")) {
            if (line.startsWith("lang:")) {
                lore.addAll(plugin.languages().components(viewer, line.substring(5), placeholders));
            } else {
                lore.add(plugin.languages().text(viewer, line, placeholders));
            }
        }
        return create(cfg, iconId, name, lore);
    }

    /** Uses the icon's material and style but replaces its texts. */
    public ItemStack build(CommandSender viewer, String iconId, Component name, List<Component> lore) {
        return create(plugin.configuration().get("menu-icons.yml"), iconId, name, lore);
    }

    /** An item that is not defined in menu-icons.yml (e.g. entity or enchantment entries). */
    public ItemStack simple(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        com.sourceadmin.utilities.PlatformText.setDisplayName(meta, noItalic(name));
        List<Component> styled = new ArrayList<>();
        for (Component line : lore) {
            styled.add(noItalic(line));
        }
        com.sourceadmin.utilities.PlatformText.setLore(meta, styled);
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack create(FileConfiguration cfg, String iconId, Component name, List<Component> lore) {
        String base = "icons." + iconId + ".";
        Material material = Material.matchMaterial(cfg.getString(base + "material", "STONE"));
        if (material == null || material.isAir() || !material.isItem()) {
            if (warned.add(iconId)) {
                plugin.getLogger().warning("Icon '" + iconId + "' has an invalid material; using STONE.");
            }
            material = Material.STONE;
        }

        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        com.sourceadmin.utilities.PlatformText.setDisplayName(meta, noItalic(name));
        if (!lore.isEmpty()) {
            List<Component> styled = new ArrayList<>();
            for (Component line : lore) {
                styled.add(noItalic(line));
            }
            com.sourceadmin.utilities.PlatformText.setLore(meta, styled);
        }
        int modelData = cfg.getInt(base + "custom-model-data", 0);
        if (modelData > 0) {
            CustomModelDataComponent component = meta.getCustomModelDataComponent();
            component.setFloats(List.of((float) modelData));
            meta.setCustomModelDataComponent(component);
        }
        if (cfg.getBoolean(base + "glow", false)) {
            meta.setEnchantmentGlintOverride(true);
        }
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private static Component noItalic(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
