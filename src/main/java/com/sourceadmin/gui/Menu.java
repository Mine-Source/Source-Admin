package com.sourceadmin.gui;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.PlatformText;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;

/**
 * Base class of every SourceAdmin menu. It is the inventory holder, owns the slot-to-action
 * map and validates the session (owner + currently open inventory) before running actions.
 * Menus contain no business logic: actions delegate to services.
 */
public abstract class Menu implements InventoryHolder {

    protected final SourceAdmin plugin;
    protected final Player viewer;
    protected final String menuId;
    protected final Menu parent;

    private final Map<Integer, MenuButton> buttons = new HashMap<>();
    private Inventory inventory;
    private boolean valid;

    protected Menu(SourceAdmin plugin, Player viewer, String menuId, Menu parent) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.menuId = menuId;
        this.parent = parent;
    }

    protected int rows() {
        return plugin.layout().rows(menuId, 3);
    }

    protected Component title() {
        return plugin.layout().title(viewer, menuId, Placeholders.EMPTY);
    }

    /** Fills the inventory using {@link #put}, {@link #item} and friends. */
    protected abstract void build();

    public final void open() {
        inventory = PlatformText.createInventory(this, rows() * 9, title());
        valid = true;
        render();
        viewer.openInventory(inventory);
    }

    /** Rebuilds the contents in place (no reopening, no flicker). */
    public final void render() {
        if (inventory == null) {
            return;
        }
        buttons.clear();
        inventory.clear();
        build();
        if (plugin.layout().fillEmpty()) {
            ItemStack filler = plugin.icons().build(viewer, "filler", Placeholders.EMPTY);
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                if (inventory.getItem(slot) == null) {
                    inventory.setItem(slot, filler);
                }
            }
        }
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    // ------------------------------------------------------------------ building helpers

    protected final void put(int slot, ItemStack item, MenuButton button) {
        if (slot < 0 || slot >= inventory.getSize()) {
            plugin.getLogger().warning("Menu '" + menuId + "' has an item outside the inventory (slot " + slot + ").");
            return;
        }
        inventory.setItem(slot, item);
        if (button != null) {
            buttons.put(slot, button);
        } else {
            buttons.remove(slot);
        }
    }

    protected final void putIcon(int slot, String iconId, Placeholders placeholders,
                                 String permission, String sound, MenuAction action) {
        put(slot, plugin.icons().build(viewer, iconId, placeholders), new MenuButton(action, permission, sound));
    }

    /** Adds a configurable button: slot and permission come from menus.yml, hidden without permission. */
    protected final void item(String itemId, String iconId, Placeholders placeholders,
                              int defaultSlot, String sound, MenuAction action) {
        item(itemId, iconId, placeholders, defaultSlot, sound, null, action);
    }

    /** Same, with a default permission used when menus.yml does not define one for the item. */
    protected final void item(String itemId, String iconId, Placeholders placeholders,
                              int defaultSlot, String sound, String defaultPermission, MenuAction action) {
        String permission = plugin.layout().permission(menuId, itemId);
        if (permission == null) {
            permission = defaultPermission;
        }
        if (permission != null && !plugin.permissions().has(viewer, permission)) {
            return;
        }
        int slot = plugin.layout().slot(menuId, itemId, defaultSlot);
        putIcon(slot, iconId, placeholders, permission, sound, action);
    }

    protected final boolean module(String id) {
        return plugin.modules().isActive(id);
    }

    protected final void back(int defaultSlot) {
        item("back", "nav-back", Placeholders.EMPTY, defaultSlot, "navigate", click -> goBack());
    }

    protected final void goBack() {
        if (parent != null) {
            plugin.menus().open(viewer, parent);
        } else {
            viewer.closeInventory();
        }
    }

    // ------------------------------------------------------------------ event handling

    final boolean isSessionValid(Player player) {
        return valid
                && inventory != null
                && viewer.getUniqueId().equals(player.getUniqueId())
                && player.getOpenInventory().getTopInventory() == inventory;
    }

    final void handleClick(Player player, int slot, ClickType type) {
        MenuButton button = buttons.get(slot);
        if (button == null) {
            return;
        }
        if (button.permission() != null && !plugin.permissions().has(player, button.permission())) {
            plugin.sounds().play(player, "error");
            plugin.languages().send(player, "messages.no-permission");
            return;
        }
        plugin.sounds().play(player, button.sound());
        try {
            button.action().run(new MenuClick(player, type, this));
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "Error running a menu action in '" + menuId + "'", ex);
            plugin.languages().send(player, "messages.internal-error");
        }
    }

    final void handleClose(Inventory closed) {
        if (closed == inventory) {
            valid = false;
        }
    }
}
