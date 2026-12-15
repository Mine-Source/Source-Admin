package com.sourceadmin.modules.player;

import com.sourceadmin.SourceAdmin;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Prevents staff from editing a player's live inventory through an already-open invsee
 * after SourceGames has captured its authoritative match snapshot. No peer plugin dependency.
 */
public final class ActiveGameInventoryGuard implements Listener {
    private static final String SESSION_MARKER = "sourcegames:active-session";
    private static final long NOTICE_INTERVAL_MS = 1000L;

    private final SourceAdmin plugin;
    private final Map<UUID, Long> lastNotice = new HashMap<>();

    public ActiveGameInventoryGuard(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (blocks(event.getView(), event.getWhoClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (blocks(event.getView(), event.getWhoClicked())) event.setCancelled(true);
    }

    private boolean blocks(InventoryView view, HumanEntity viewer) {
        Inventory top = view.getTopInventory();
        if (top.getType() != InventoryType.PLAYER || !(top.getHolder() instanceof Player target)
                || target.equals(viewer) || !target.hasMetadata(SESSION_MARKER)) {
            return false;
        }
        if (viewer instanceof Player staff) {
            long now = System.currentTimeMillis();
            long last = lastNotice.getOrDefault(staff.getUniqueId(), 0L);
            if (now - last >= NOTICE_INTERVAL_MS) {
                lastNotice.put(staff.getUniqueId(), now);
                plugin.languages().send(staff, "messages.player-in-game");
            }
        }
        return true;
    }
}
