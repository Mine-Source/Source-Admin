package com.sourceadmin.modules.server;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;

/**
 * Maintenance mode: players without sourceadmin.maintenance.bypass are kicked and cannot join.
 * State changes are persisted atomically before becoming visible, so a failed write cannot
 * leave the running server and the next restart with contradictory maintenance states.
 */
public final class MaintenanceService {

    private final SourceAdmin plugin;
    private final File stateFile;
    private volatile boolean enabled;

    public MaintenanceService(SourceAdmin plugin) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "state.yml");
        this.enabled = loadState();
    }

    private boolean loadState() {\n        if (!stateFile.isFile()) {\n            return false;\n        }\n        YamlConfiguration state = new YamlConfiguration();\n        try {\n            state.load(stateFile);\n            return state.getBoolean("maintenance", false);\n        } catch (IOException | InvalidConfigurationException ex) {\n            // A corrupt state file must not silently disable a protection feature.\n            plugin.getLogger().log(Level.SEVERE,\n                    "Could not read maintenance state; enabling maintenance mode as a fail-closed safeguard.", ex);\n            return true;\n        }\n    }\n\n    public boolean enabled() {
        return enabled;
    }

    public void toggle(CommandSender actor) {
        if (!plugin.permissions().require(actor, Permissions.SERVER_MAINTENANCE)) {
            return;
        }

        boolean next = !enabled;
        try {
            persist(next);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE,
                    "Maintenance state was not changed because state.yml could not be persisted.", ex);
            plugin.languages().send(actor, "messages.internal-error");
            return;
        }

        // Publish the new state only after its durable write succeeds (Poka-Yoke).
        enabled = next;
        if (next) {
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                if (!player.hasPermission(Permissions.MAINTENANCE_BYPASS)) {
                    player.kick(plugin.languages().component(player, "maintenance.kick"));
                }
            }
        }
        plugin.languages().send(actor, next ? "maintenance.msg.on" : "maintenance.msg.off");
        plugin.notifications().notifyStaff(Permissions.SERVER_MAINTENANCE,
                actor instanceof Player p ? p.getUniqueId() : null,
                next ? "maintenance.notify.on" : "maintenance.notify.off", Placeholders.of("player", actor.getName()));
        plugin.audit().ifPresent(a -> a.log(actor, "server.maintenance", null, String.valueOf(next)));
    }

    /**
     * Writes a complete replacement beside the target and atomically renames it into place.
     * This tiny administrative state file is intentionally synchronous: the state transition
     * must not race another toggle or be lost when the server shuts down immediately afterward.
     */
    private void persist(boolean value) throws IOException {
        Path target = stateFile.toPath().toAbsolutePath();
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temporary = Files.createTempFile(parent, "state-", ".yml.tmp");
        boolean moved = false;
        try {
            YamlConfiguration state = new YamlConfiguration();
            state.set("maintenance", value);
            state.save(temporary.toFile());
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } finally {
            if (!moved) {
                Files.deleteIfExists(temporary);
            }
        }
    }
}
