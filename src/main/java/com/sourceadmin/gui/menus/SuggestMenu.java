package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.community.SuggestionService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

/** Player hub for suggestions. */
public final class SuggestMenu extends Menu {

    public SuggestMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "suggest", parent);
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected void build() {
        boolean publicList = plugin.service(SuggestionService.class).map(SuggestionService::publicListEnabled).orElse(false);
        item("new", "suggest-new", Placeholders.EMPTY, 10, "navigate", Permissions.SUGGEST,
                click -> plugin.menus().open(viewer, new SuggestionCategoryMenu(plugin, viewer, this)));
        item("mine", "suggest-mine", Placeholders.EMPTY, 12, "navigate", Permissions.SUGGEST,
                click -> SuggestionListMenu.open(plugin, viewer, this, SuggestionListMenu.Mode.MINE, null));
        if (publicList) {
            item("public", "suggest-public", Placeholders.EMPTY, 14, "navigate", Permissions.SUGGEST,
                    click -> SuggestionListMenu.open(plugin, viewer, this, SuggestionListMenu.Mode.PUBLIC, null));
        }
        item("center", "suggest-center", Placeholders.EMPTY, 16, "navigate", Permissions.SUGGEST_MANAGE,
                click -> SuggestionListMenu.open(plugin, viewer, this, SuggestionListMenu.Mode.STAFF, null));
        back(22);
    }
}
