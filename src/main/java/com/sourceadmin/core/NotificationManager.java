package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

import java.util.UUID;

/** Sends translated notifications to online players holding a permission. Main thread only. */
public final class NotificationManager {

    private final SourceAdmin plugin;

    public NotificationManager(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    /** @param exclude player that should not be notified (usually the actor), may be null */
    public void notifyStaff(String permission, UUID exclude, String key, Placeholders placeholders) {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.getUniqueId().equals(exclude) || !player.hasPermission(permission)) {
                continue;
            }
            plugin.languages().send(player, key, placeholders);
        }
    }
}
