package com.sourceadmin.modules.player;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;

/** God mode, read-only enforcement for inspected inventories, and state cleanup. */
public final class PlayerListeners implements Listener {

    private final SourceAdmin plugin;
    private final PlayerToolsService tools;

    public PlayerListeners(SourceAdmin plugin, PlayerToolsService tools) {
        this.plugin = plugin;
        this.tools = tools;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && tools.isGod(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** Returns the permission needed to modify the inventory the player is looking at, or null. */
    private String editPermissionFor(Player clicker, Inventory top) {
        if (!(top.getHolder() instanceof Player owner) || owner.getUniqueId().equals(clicker.getUniqueId())) {
            return null;
        }
        return top.getType() == org.bukkit.event.inventory.InventoryType.ENDER_CHEST ? Permissions.PLAYER_ENDERCHEST_EDIT : Permissions.PLAYER_INVENTORY_EDIT;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player clicker)) {
            return;
        }
        String permission = editPermissionFor(clicker, event.getView().getTopInventory());
        if (permission != null && !clicker.hasPermission(permission)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player clicker)) {
            return;
        }
        String permission = editPermissionFor(clicker, event.getView().getTopInventory());
        if (permission != null && !clicker.hasPermission(permission)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        tools.forget(event.getPlayer().getUniqueId());
    }
}
