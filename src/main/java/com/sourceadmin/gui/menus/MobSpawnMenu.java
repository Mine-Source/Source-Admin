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

import java.util.List;

/** Left 1, right 5, shift-left 10, shift-right max. Spawns where the viewer is looking. */
public final class MobSpawnMenu extends PaginatedMenu<EntityType> {

    public MobSpawnMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "mob-spawn", parent);
    }

    @Override
    protected List<EntityType> entries() {
        return plugin.service(PlayerToolsService.class).map(PlayerToolsService::spawnableTypes).orElse(List.of());
    }

    @Override
    protected ItemStack icon(EntityType type) {
        Material egg = Material.matchMaterial(type.name() + "_SPAWN_EGG");
        Placeholders ph = Placeholders.of("type", TextUtil.pretty(type.name()));
        return plugin.icons().simple(egg == null ? Material.EGG : egg,
                plugin.languages().component(viewer, "gui.mobs.name", ph),
                plugin.languages().components(viewer, "gui.mobs.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.TOOLS_MOBSPAWN;
    }

    @Override
    protected void onEntryClick(EntityType type, MenuClick click) {
        plugin.service(PlayerToolsService.class).ifPresent(t -> {
            int amount = switch (click.type()) {
                case RIGHT -> 5;
                case SHIFT_LEFT -> 10;
                case SHIFT_RIGHT -> t.maxSpawnAmount();
                default -> 1;
            };
            t.spawnMobs(viewer, type, amount);
        });
    }
}
