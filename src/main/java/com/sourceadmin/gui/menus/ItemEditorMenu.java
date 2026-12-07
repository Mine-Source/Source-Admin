package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.function.BiConsumer;

/** Edits the item in the viewer's main hand. The top slot previews the current result. */
public final class ItemEditorMenu extends Menu {

    public ItemEditorMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "item-editor", parent);
    }

    @Override
    protected int rows() {
        return 4;
    }

    private void prompt(String key, BiConsumer<PlayerToolsService, String> apply) {
        plugin.prompts().ask(viewer, key, Placeholders.EMPTY, text -> {
            plugin.service(PlayerToolsService.class).ifPresent(t -> apply.accept(t, text));
            plugin.menus().open(viewer, new ItemEditorMenu(plugin, viewer, parent));
        });
    }

    private void change(java.util.function.Consumer<PlayerToolsService> action) {
        plugin.service(PlayerToolsService.class).ifPresent(action);
        render();
    }

    @Override
    protected void build() {
        PlayerToolsService tools = plugin.service(PlayerToolsService.class).orElse(null);
        ItemStack held = viewer.getInventory().getItemInMainHand();
        if (tools == null || held.getType().isAir()) {
            put(13, plugin.icons().build(viewer, "item-none", Placeholders.EMPTY), null);
            back(31);
            return;
        }
        put(4, held.clone(), null);
        String perm = Permissions.ITEMS_EDIT;
        item("rename", "item-rename", Placeholders.EMPTY, 10, "navigate", perm,
                click -> prompt("prompts.item-rename", (t, text) -> t.renameItem(viewer, text)));
        item("lore-add", "item-lore-add", Placeholders.EMPTY, 11, "navigate", perm,
                click -> prompt("prompts.item-lore", (t, text) -> t.addLore(viewer, text)));
        item("lore-remove", "item-lore-remove", Placeholders.EMPTY, 12, "navigate", perm,
                click -> change(t -> t.removeLastLore(viewer)));
        item("lore-clear", "item-lore-clear", Placeholders.EMPTY, 13, "navigate", perm,
                click -> change(t -> t.clearLore(viewer)));
        item("enchant", "item-enchant", Placeholders.EMPTY, 14, "navigate", perm,
                click -> prompt("prompts.item-enchant", (t, text) -> t.setEnchantment(viewer, text)));
        item("flags", "item-flags", Placeholders.EMPTY, 15, "navigate", perm,
                click -> plugin.menus().open(viewer, new ItemFlagsMenu(plugin, viewer, this)));
        item("unbreakable", "item-unbreakable", Placeholders.EMPTY.withRaw("state",
                plugin.languages().template(viewer, tools.isUnbreakable(viewer) ? "gui.state.on" : "gui.state.off")),
                16, "toggle", perm, click -> change(t -> t.toggleUnbreakable(viewer)));
        item("repair", "item-repair", Placeholders.EMPTY, 22, "navigate", Permissions.ITEMS_REPAIR,
                click -> change(t -> t.repairHand(viewer)));
        back(31);
    }
}
