package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class ItemFlagsMenu extends PaginatedMenu<ItemFlag> {

    public ItemFlagsMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "item-flags", parent);
    }

    @Override
    protected List<ItemFlag> entries() {
        return List.of(ItemFlag.values());
    }

    @Override
    protected ItemStack icon(ItemFlag flag) {
        boolean on = plugin.service(PlayerToolsService.class).map(t -> t.hasFlag(viewer, flag)).orElse(false);
        Placeholders ph = Placeholders.of("flag", TextUtil.pretty(flag.name()))
                .withRaw("state", plugin.languages().template(viewer, on ? "gui.state.on" : "gui.state.off"));
        return plugin.icons().simple(on ? Material.LIME_DYE : Material.GRAY_DYE,
                plugin.languages().component(viewer, "gui.flags.name", ph),
                plugin.languages().components(viewer, "gui.flags.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.ITEMS_EDIT;
    }

    @Override
    protected void onEntryClick(ItemFlag flag, MenuClick click) {
        plugin.service(PlayerToolsService.class).ifPresent(t -> t.toggleFlag(viewer, flag));
        render();
    }
}
