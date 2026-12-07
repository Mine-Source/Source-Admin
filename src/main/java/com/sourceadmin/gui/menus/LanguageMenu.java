package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Paginated language selector: lists every language file found in the lang folder. */
public final class LanguageMenu extends PaginatedMenu<String> {

    public LanguageMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "language", parent);
    }

    @Override
    protected List<String> entries() {
        return plugin.languages().availableLanguages();
    }

    @Override
    protected ItemStack icon(String code) {
        boolean selected = code.equals(plugin.languages().languageOf(viewer));
        Placeholders placeholders = Placeholders.of("name", plugin.languages().displayName(code), "code", code);
        return plugin.icons().build(viewer, selected ? "language-selected" : "language-entry", placeholders);
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.SETTINGS_LANGUAGE;
    }

    @Override
    protected void onEntryClick(String code, MenuClick click) {
        if (!plugin.settings().changeLanguage(viewer, code)) {
            return;
        }
        // Reopen so the title and every icon are shown in the new language immediately.
        LanguageMenu refreshed = new LanguageMenu(plugin, viewer, parent);
        refreshed.setPage(page);
        plugin.menus().open(viewer, refreshed);
    }
}
