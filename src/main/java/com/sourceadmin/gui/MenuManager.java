package com.sourceadmin.gui;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.RateLimiter;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

import java.util.UUID;

/**
 * Opens menus and protects them: every click or drag inside a SourceAdmin menu is cancelled
 * (no item can be taken or inserted), sessions are validated, and clicks are rate limited.
 */
public final class MenuManager implements Listener {

    private final SourceAdmin plugin;
    private final RateLimiter<UUID> clicks;

    public MenuManager(SourceAdmin plugin) {
        this.plugin = plugin;
        this.clicks = new RateLimiter<>(150L);
        reloadSettings();
    }

    public void reloadSettings() {
        clicks.setCooldownMillis(plugin.configuration().get("config.yml").getLong("gui.click-cooldown-ms", 150L));
    }

    public void open(Player player, Menu menu) {
        menu.open();
    }

    /** Opens a menu whose data is loaded asynchronously; the menu is opened on the main thread. */
    public void openAsync(Player viewer, java.util.concurrent.CompletableFuture<? extends Menu> future) {
        future.whenComplete((menu, error) -> plugin.sync(() -> {
            if (error != null || menu == null) {
                plugin.languages().send(viewer, "messages.internal-error");
                return;
            }
            if (viewer.isOnline()) {
                open(viewer, menu);
            }
        }));
    }

    public void forget(UUID uuid) {
        clicks.remove(uuid);
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu) {
                player.closeInventory();
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof Menu menu)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!menu.isSessionValid(player)) {
            player.closeInventory();
            return;
        }
        if (event.getClickedInventory() != top) {
            return;
        }
        if (!clicks.tryAcquire(player.getUniqueId())) {
            return;
        }
        menu.handleClick(player, event.getSlot(), event.getClick());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Menu menu) {
            menu.handleClose(event.getInventory());
        }
    }
}
