package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

import java.util.function.Consumer;

/** Personal tools: virtual containers, movement, spawn, items, mobs, entities and armor. */
public final class ToolsMenu extends Menu {

    public ToolsMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "tools", parent);
    }

    @Override
    protected int rows() {
        return 5;
    }

    private com.sourceadmin.gui.MenuAction use(Consumer<PlayerToolsService> action) {
        return click -> plugin.service(PlayerToolsService.class).ifPresent(action);
    }

    @Override
    protected void build() {
        if (!module("player-tools")) {
            back(40);
            return;
        }
        Placeholders none = Placeholders.EMPTY;
        item("anvil", "tool-anvil", none, 10, "navigate", Permissions.TOOLS_ANVIL, use(t -> t.openAnvil(viewer)));
        item("enchanting", "tool-enchanting", none, 11, "navigate", Permissions.TOOLS_ENCHANTING, use(t -> t.openEnchanting(viewer)));
        item("workbench", "tool-workbench", none, 12, "navigate", Permissions.TOOLS_WORKBENCH, use(t -> t.openWorkbench(viewer)));
        item("enderchest", "tool-enderchest", none, 13, "navigate", Permissions.TOOLS_ENDERCHEST, use(t -> t.openOwnEnderChest(viewer)));
        item("top", "tool-top", none, 14, "navigate", Permissions.TOOLS_TOP, use(t -> {
            viewer.closeInventory();
            t.top(viewer);
        }));
        item("spawn", "tool-spawn", none, 15, "navigate", Permissions.TOOLS_SPAWN, use(t -> {
            viewer.closeInventory();
            t.spawn(viewer);
        }));
        item("back-teleport", "tool-back", Placeholders.of("count", String.valueOf(
                plugin.service(PlayerToolsService.class).map(t -> t.historySize(viewer)).orElse(0))),
                16, "navigate", Permissions.PLAYER_TELEPORT, use(t -> {
                    viewer.closeInventory();
                    t.back(viewer);
                }));

        item("spawn-set", "tool-spawn-set", none, 19, "navigate", Permissions.TOOLS_SPAWN_SET, use(t -> t.setSpawn(viewer)));
        item("spawn-reset", "tool-spawn-reset", none, 20, "navigate", Permissions.TOOLS_SPAWN_SET,
                click -> plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "spawn-reset",
                        Placeholders.of("world", viewer.getWorld().getName()), Permissions.TOOLS_SPAWN_SET,
                        p -> plugin.service(PlayerToolsService.class).ifPresent(t -> t.resetSpawn(p)))));
        item("repair-hand", "tool-repair-hand", none, 21, "navigate", Permissions.ITEMS_REPAIR, use(t -> t.repairHand(viewer)));
        item("repair-all", "tool-repair-all", none, 22, "navigate", Permissions.ITEMS_REPAIR, use(t -> t.repairInventory(viewer, false)));
        item("repair-armor", "tool-repair-armor", none, 23, "navigate", Permissions.ITEMS_REPAIR, use(t -> t.repairInventory(viewer, true)));
        item("item-editor", "tool-item-editor", none, 24, "navigate", Permissions.ITEMS_EDIT,
                click -> plugin.menus().open(viewer, new ItemEditorMenu(plugin, viewer, this)));

        item("mob-spawn", "tool-mob-spawn", none, 28, "navigate", Permissions.TOOLS_MOBSPAWN,
                click -> plugin.menus().open(viewer, new MobSpawnMenu(plugin, viewer, this)));
        item("entities", "tool-entities", none, 29, "navigate", Permissions.TOOLS_ENTITIES,
                click -> plugin.menus().open(viewer, new EntityManagerMenu(plugin, viewer, this)));
        item("armor", "tool-armor", none, 30, "navigate", Permissions.TOOLS_ARMOR,
                click -> plugin.menus().open(viewer, new ArmorCreatorMenu(plugin, viewer, this)));
        item("my-equipment", "tool-my-eq", none, 31, "navigate", Permissions.PLAYER_VIEW,
                click -> plugin.menus().open(viewer, new PlayerMenu(plugin, viewer, this, viewer)));
        back(40);
    }
}
