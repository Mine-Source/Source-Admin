package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.community.HelpopRepository.Priority;
import com.sourceadmin.modules.community.HelpopService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

/** Last step before writing the request: choose its priority, then type the message in chat. */
public final class HelpopPriorityMenu extends Menu {

    private final String category;

    public HelpopPriorityMenu(SourceAdmin plugin, Player viewer, Menu parent, String category) {
        super(plugin, viewer, "helpop-priority", parent);
        this.category = category;
    }

    @Override
    protected int rows() {
        return 3;
    }

    private void choose(Priority priority) {
        plugin.prompts().ask(viewer, "prompts.helpop-message", Placeholders.EMPTY, text ->
                plugin.service(HelpopService.class).ifPresent(s -> s.create(viewer, category, priority, text)));
    }

    @Override
    protected void build() {
        item("low", "priority-low", Placeholders.EMPTY, 10, "navigate", Permissions.HELPOP, click -> choose(Priority.LOW));
        item("normal", "priority-normal", Placeholders.EMPTY, 12, "navigate", Permissions.HELPOP, click -> choose(Priority.NORMAL));
        item("high", "priority-high", Placeholders.EMPTY, 14, "navigate", Permissions.HELPOP, click -> choose(Priority.HIGH));
        item("urgent", "priority-urgent", Placeholders.EMPTY, 16, "navigate", Permissions.HELPOP, click -> choose(Priority.URGENT));
        back(22);
    }
}
