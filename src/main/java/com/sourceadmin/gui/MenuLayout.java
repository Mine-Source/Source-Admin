package com.sourceadmin.gui;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;

/** Reads slots, rows, titles and permissions from menus.yml. */
public final class MenuLayout {

    private final SourceAdmin plugin;

    public MenuLayout(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    private FileConfiguration cfg() {
        return plugin.configuration().get("menus.yml");
    }

    public int rows(String menu, int defaultRows) {
        return Math.max(1, Math.min(6, cfg().getInt("menus." + menu + ".rows", defaultRows)));
    }

    public int slot(String menu, String item, int defaultSlot) {
        return cfg().getInt("menus." + menu + ".items." + item + ".slot", defaultSlot);
    }

    /** @return the permission required to see/use the item, or null if none */
    public String permission(String menu, String item) {
        String permission = cfg().getString("menus." + menu + ".items." + item + ".permission", "");
        return permission == null || permission.isBlank() ? null : permission;
    }

    public Component title(CommandSender viewer, String menu, Placeholders placeholders) {
        String text = cfg().getString("menus." + menu + ".title", "lang:gui." + menu + ".title");
        return plugin.languages().text(viewer, text, placeholders);
    }

    public boolean fillEmpty() {
        return cfg().getBoolean("filler.enabled", true);
    }

    public int pageSize() {
        return Math.max(1, Math.min(45, cfg().getInt("paginated.size", 45)));
    }

    public int paginatedSlot(String name, int defaultSlot) {
        return cfg().getInt("paginated.slots." + name, defaultSlot);
    }
}
