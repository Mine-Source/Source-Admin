package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.server.ServerService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Rules listed in server.yml. Left click sets true, right click sets false (applied through /gamerule). */
public final class GameRulesMenu extends PaginatedMenu<String> {

    public GameRulesMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "gamerules", parent);
    }

    @Override
    protected List<String> entries() {
        return plugin.service(ServerService.class).map(ServerService::gameRules).orElse(List.of());
    }

    @Override
    protected ItemStack icon(String rule) {
        Placeholders ph = Placeholders.of("rule", rule);
        return plugin.icons().simple(Material.COMMAND_BLOCK, plugin.languages().component(viewer, "gui.gamerules.name", ph),
                plugin.languages().components(viewer, "gui.gamerules.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.SERVER_MANAGE;
    }

    @Override
    protected void onEntryClick(String rule, MenuClick click) {
        plugin.service(ServerService.class).ifPresent(s -> s.setGameRule(viewer, rule, !click.type().isRightClick()));
    }
}
