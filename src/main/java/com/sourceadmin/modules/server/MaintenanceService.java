package com.sourceadmin.modules.server;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.PlatformText;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.CommandSender;
import org.bukkit.scheduler.BukkitTask;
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
    private BukkitTask countdownTask;
    private BossBar countdownBar;
    private int countdownRemaining;
    private CommandSender countdownActor;

    public MaintenanceService(SourceAdmin plugin) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "state.yml");
        this.enabled = loadState();
        enforceOnlinePlayers();
    }

    private boolean loadState() {
        if (!stateFile.isFile()) {
            return false;
        }
        YamlConfiguration state = new YamlConfiguration();
        try {
            state.load(stateFile);
            return state.getBoolean("maintenance", false);
        } catch (IOException | InvalidConfigurationException ex) {
            // A corrupt state file must not silently disable a protection feature.
            plugin.getLogger().log(Level.SEVERE,
                    "Could not read maintenance state; enabling maintenance mode as a fail-closed safeguard.", ex);
            return true;
        }
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean countdownRunning() {
        return countdownTask != null;
    }

    public int countdownRemaining() {
        return countdownRunning() ? countdownRemaining : 0;
    }

    public void showCountdown(Player player) {
        if (countdownRunning() && countdownBar != null) countdownBar.addPlayer(player);
    }

    public void stop() {
        clearCountdown();
    }

    /** Starts a configurable maintenance countdown; zero seconds means immediate activation. */
    public void startCountdown(CommandSender actor) {
        int configured = Math.max(0, Math.min(3600,
                plugin.configuration().get("server.yml").getInt("maintenance.countdown-seconds", 30)));
        startCountdown(actor, configured);
    }

    /** Starts a GUI-selected delay; 0 activates immediately and values above one hour are rejected. */
    public void startCountdown(CommandSender actor, int seconds) {
        if (!plugin.permissions().require(actor, Permissions.SERVER_MAINTENANCE) || enabled || countdownRunning()) return;
        if (seconds < 0 || seconds > 3600) {
            plugin.languages().send(actor, "maintenance.countdown.invalid-delay");
            return;
        }
        if (seconds == 0) {
            toggle(actor);
            return;
        }
        countdownActor = actor;
        countdownRemaining = seconds;
        countdownBar = Bukkit.createBossBar("", BarColor.YELLOW, BarStyle.SOLID);
        countdownBar.setVisible(true);
        for (Player player : plugin.getServer().getOnlinePlayers()) countdownBar.addPlayer(player);
        announceCountdown();
        countdownTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (countdownRemaining <= 1) {
                CommandSender initiator = countdownActor;
                clearCountdown();
                if (!enabled) toggleAfterAuthorizedCountdown(initiator == null ? Bukkit.getConsoleSender() : initiator);
                return;
            }
            countdownRemaining--;
            if (countdownBar != null) countdownBar.setProgress(Math.max(0.0, Math.min(1.0,
                    (double) countdownRemaining / Math.max(1, seconds))));
            if (countdownRemaining <= 10 || countdownRemaining % 10 == 0) announceCountdown();
        }, 20L, 20L);
    }

    public void cancelCountdown(CommandSender actor) {
        if (!plugin.permissions().require(actor, Permissions.SERVER_MAINTENANCE) || !countdownRunning()) return;
        clearCountdown();
        plugin.languages().send(actor, "maintenance.countdown.cancelled");
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            plugin.languages().send(player, "maintenance.countdown.cancelled-broadcast");
            plugin.sounds().play(player, "maintenance-cancel");
        }
        plugin.audit().ifPresent(a -> a.log(actor, "server.maintenance.countdown-cancel", null, "cancelled"));
    }

    private void announceCountdown() {
        Placeholders placeholders = Placeholders.of("seconds", String.valueOf(countdownRemaining));
        if (countdownBar != null) {
            countdownBar.setTitle(plugin.languages().template(Bukkit.getConsoleSender(), "maintenance.countdown.bossbar")
                    .replace("{seconds}", String.valueOf(countdownRemaining)));
        }
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            plugin.languages().send(player, "maintenance.countdown.broadcast", placeholders);
            if (countdownRemaining <= 5 || countdownRemaining == 10 || countdownRemaining % 30 == 0) {
                plugin.sounds().play(player, "maintenance-countdown");
            }
        }
    }

    private void clearCountdown() {
        if (countdownTask != null) {
            countdownTask.cancel();
            countdownTask = null;
        }
        if (countdownBar != null) {
            countdownBar.removeAll();
            countdownBar.setVisible(false);
            countdownBar = null;
        }
        countdownRemaining = 0;
        countdownActor = null;
    }

    public void toggle(CommandSender actor) {
        if (!plugin.permissions().require(actor, Permissions.SERVER_MAINTENANCE)) return;
        toggleState(actor);
    }

    /** The countdown was authorized when started; it must still complete if its initiator disconnects. */
    private void toggleAfterAuthorizedCountdown(CommandSender actor) {
        toggleState(actor);
    }

    private void toggleState(CommandSender actor) {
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
                plugin.sounds().play(player, "maintenance-start");
            }
            enforceOnlinePlayers();
        }
        plugin.languages().send(actor, next ? "maintenance.msg.on" : "maintenance.msg.off");
        plugin.notifications().notifyStaff(Permissions.SERVER_MAINTENANCE,
                actor instanceof Player p ? p.getUniqueId() : null,
                next ? "maintenance.notify.on" : "maintenance.notify.off", Placeholders.of("player", actor.getName()));
        plugin.audit().ifPresent(a -> a.log(actor, "server.maintenance", null, String.valueOf(next)));
    }

    /** Applies persisted maintenance immediately when the module is enabled during a live reload. */
    private void enforceOnlinePlayers() {
        if (!enabled) {
            return;
        }
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (!player.hasPermission(Permissions.MAINTENANCE_BYPASS)) {
                player.kickPlayer(PlatformText.legacy(plugin.languages().component(player, "maintenance.kick")));
            }
        }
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
