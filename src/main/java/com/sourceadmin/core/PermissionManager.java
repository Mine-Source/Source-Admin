package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Central permission checks. Call them at execution time, not only when a menu opens. */
public final class PermissionManager {

    private final SourceAdmin plugin;

    public PermissionManager(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    public boolean has(CommandSender sender, String node) {
        return sender.hasPermission(node);
    }

    /** Checks the permission and informs the sender when it is missing. */
    public boolean require(CommandSender sender, String node) {
        if (has(sender, node)) {
            return true;
        }
        plugin.languages().send(sender, "messages.no-permission");
        if (sender instanceof Player player) {
            plugin.sounds().play(player, "error");
        }
        return false;
    }
}
