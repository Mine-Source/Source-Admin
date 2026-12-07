package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.community.CommunityText;
import com.sourceadmin.modules.community.SuggestionService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Choose the category, then write the suggestion in chat. */
public final class SuggestionCategoryMenu extends PaginatedMenu<String> {

    public SuggestionCategoryMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "suggest-categories", parent);
    }

    @Override
    protected List<String> entries() {
        return CommunityText.ids(plugin, "suggestions.yml", "categories");
    }

    @Override
    protected ItemStack icon(String id) {
        return plugin.icons().simple(Material.BOOK,
                plugin.languages().text(viewer, CommunityText.label(plugin, "suggestions.yml", "categories", id), Placeholders.EMPTY),
                plugin.languages().components(viewer, "gui.suggest-categories.lore", Placeholders.EMPTY));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected void onEntryClick(String id, MenuClick click) {
        String stored = CommunityText.plain(plugin, CommunityText.label(plugin, "suggestions.yml", "categories", id));
        plugin.prompts().ask(viewer, "prompts.suggestion-text", Placeholders.EMPTY, text ->
                plugin.service(SuggestionService.class).ifPresent(s -> s.submit(viewer, stored, text)));
    }
}
