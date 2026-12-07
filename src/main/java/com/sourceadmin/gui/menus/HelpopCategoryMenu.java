package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.community.CommunityText;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class HelpopCategoryMenu extends PaginatedMenu<String> {

    public HelpopCategoryMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "helpop-categories", parent);
    }

    @Override
    protected List<String> entries() {
        return CommunityText.ids(plugin, "helpop.yml", "categories");
    }

    @Override
    protected ItemStack icon(String id) {
        return plugin.icons().simple(Material.BOOK,
                plugin.languages().text(viewer, CommunityText.label(plugin, "helpop.yml", "categories", id), Placeholders.EMPTY),
                plugin.languages().components(viewer, "gui.helpop-categories.lore", Placeholders.EMPTY));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected void onEntryClick(String id, MenuClick click) {
        plugin.menus().open(viewer, new HelpopPriorityMenu(plugin, viewer, this, id));
    }
}
