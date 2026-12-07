package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

/** Player hub for HelpOP, with a shortcut to the staff center for moderators. */
public final class HelpopMenu extends Menu {

    public HelpopMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "helpop", parent);
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected void build() {
        item("new", "helpop-new", Placeholders.EMPTY, 11, "navigate", Permissions.HELPOP,
                click -> plugin.menus().open(viewer, new HelpopCategoryMenu(plugin, viewer, this)));
        item("mine", "helpop-mine", Placeholders.EMPTY, 13, "navigate", Permissions.HELPOP,
                click -> HelpopListMenu.open(plugin, viewer, this, false, null, false));
        item("center", "helpop-center", Placeholders.EMPTY, 15, "navigate", Permissions.HELPOP_MANAGE,
                click -> HelpopListMenu.open(plugin, viewer, this, true, null, false));
        back(22);
    }
}
