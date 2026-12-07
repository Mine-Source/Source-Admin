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
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Counts of non-player entities around the viewer; clicking a type asks to remove them. */
public final class EntityManagerMenu extends PaginatedMenu<Map.Entry<EntityType, Integer>> {

    public EntityManagerMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "entities", parent);
    }

    @Override
    protected List<Map.Entry<EntityType, Integer>> entries() {
        List<Map.Entry<EntityType, Integer>> list = new ArrayList<>(
                plugin.service(PlayerToolsService.class)
                        .map(t -> t.nearbyEntities(viewer.getLocation())).orElse(Map.of()).entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());
        return list;
    }

    @Override
    protected ItemStack icon(Map.Entry<EntityType, Integer> entry) {
        Material egg = Material.matchMaterial(entry.getKey().name() + "_SPAWN_EGG");
        Placeholders ph = Placeholders.of("type", TextUtil.pretty(entry.getKey().name()),
                "count", String.valueOf(entry.getValue()));
        return plugin.icons().simple(egg == null ? Material.PAPER : egg,
                plugin.languages().component(viewer, "gui.entities.name", ph),
                plugin.languages().components(viewer, "gui.entities.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.TOOLS_ENTITIES;
    }

    @Override
    protected void onEntryClick(Map.Entry<EntityType, Integer> entry, MenuClick click) {
        EntityType type = entry.getKey();
        Placeholders ph = Placeholders.of("type", TextUtil.pretty(type.name()), "count", String.valueOf(entry.getValue()));
        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "entities", ph,
                Permissions.TOOLS_ENTITIES, p -> plugin.service(PlayerToolsService.class)
                .ifPresent(t -> t.removeEntities(p, type))));
    }
}
