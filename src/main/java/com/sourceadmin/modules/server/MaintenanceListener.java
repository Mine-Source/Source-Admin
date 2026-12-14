package com.sourceadmin.modules.server;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.PlatformText;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;

public final class MaintenanceListener implements Listener {

    private final SourceAdmin plugin;
    private final MaintenanceService service;

    public MaintenanceListener(SourceAdmin plugin, MaintenanceService service) {
        this.plugin = plugin;
        this.service = service;
    }

    /**
     * Retained for permission-aware maintenance bypass: Paper's replacement
     * connection-validation event exposes a PlayerProfile rather than Bukkit's
     * Permissible context, so permission providers cannot be evaluated here
     * without blocking login on an external lookup.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        service.showCountdown(event.getPlayer());
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGH)
    public void onLogin(PlayerLoginEvent event) {
        if (service.enabled() && !event.getPlayer().hasPermission(Permissions.MAINTENANCE_BYPASS)) {
            event.disallow(PlayerLoginEvent.Result.KICK_OTHER, PlatformText.legacy(plugin.languages().componentFor(
                    plugin.languages().codeOf(event.getPlayer().getUniqueId()), "maintenance.kick",
                    com.sourceadmin.utilities.Placeholders.EMPTY)));
        }
    }
}
