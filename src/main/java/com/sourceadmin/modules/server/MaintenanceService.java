package com.sourceadmin.modules.server;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;

/** Maintenance mode: players without sourceadmin.maintenance.bypass are kicked and cannot join. */
public final class MaintenanceService {

    private final SourceAdmin plugin;
    private final File stateFile;
    private volatile boolean enabled;

    public MaintenanceService(SourceAdmin plugin) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "state.yml");
        this.enabled = YamlConfiguration.loadConfiguration(stateFile).getBoolean("maintenance", false);
    }

    public boolean enabled() {
        return enabled;
    }

    public void toggle(CommandSender actor) {
        if (!plugin.permissions().require(actor, Permissions.SERVER_MAINTENANCE)) {
            return;
        }
        enabled = !enabled;
        persist();
        if (enabled) {
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                if (!player.hasPermission(Permissions.MAINTENANCE_BYPASS)) {
                    player.kick(plugin.languages().component(player, "maintenance.kick"));
                }
            }
        }
        plugin.languages().send(actor, enabled ? "maintenance.msg.on" : "maintenance.msg.off");
        plugin.notifications().notifyStaff(Permissions.SERVER_MAINTENANCE,
                actor instanceof Player p ? p.getUniqueId() : null,
                enabled ? "maintenance.notify.on" : "maintenance.notify.off", Placeholders.of("player", actor.getName()));
        plugin.audit().ifPresent(a -> a.log(actor, "server.maintenance", null, String.valueOf(enabled)));
    }

    private void persist() {
        final boolean value = enabled;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            YamlConfiguration state = new YamlConfiguration();
            state.set("maintenance", value);
            try {
                state.save(stateFile);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.WARNING, "Could not save state.yml", ex);
            }
        });
    }
}
