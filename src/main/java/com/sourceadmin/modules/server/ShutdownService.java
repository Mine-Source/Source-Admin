package com.sourceadmin.modules.server;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.PlatformText;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Restart or shutdown with a cancellable countdown. Restart needs a start script that relaunches the server. */
public final class ShutdownService {

    private final SourceAdmin plugin;
    private BukkitTask task;
    private int remaining;
    private boolean restart;

    public ShutdownService(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    public boolean running() {
        return task != null;
    }

    public int remaining() {
        return remaining;
    }

    public void start(CommandSender actor, boolean restartServer) {
        if (!plugin.permissions().require(actor, Permissions.SERVER_RESTART)) {
            return;
        }
        if (task != null) {
            plugin.languages().send(actor, "server.msg.countdown-running");
            return;
        }
        restart = restartServer;
        remaining = Math.max(1, plugin.configuration().get("server.yml").getInt("restart.countdown-seconds", 30));
        List<Integer> marks = plugin.configuration().get("server.yml").getIntegerList("restart.announce-at");
        Set<Integer> announce = new HashSet<>(marks);
        plugin.audit().ifPresent(a -> a.log(actor, restart ? "server.restart" : "server.shutdown", null, remaining + "s"));
        plugin.languages().send(actor, "server.msg.countdown-started", Placeholders.of("seconds", String.valueOf(remaining)));
        broadcast(announce, true);
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            remaining--;
            if (remaining <= 0) {
                finish();
                return;
            }
            broadcast(announce, false);
        }, 20L, 20L);
    }

    private void broadcast(Set<Integer> announce, boolean force) {
        if (!force && !announce.contains(remaining)) {
            return;
        }
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            plugin.languages().send(player, restart ? "server.countdown.restart" : "server.countdown.shutdown",
                    Placeholders.of("seconds", String.valueOf(remaining)));
        }
    }

    public void cancel(CommandSender actor) {
        if (!plugin.permissions().require(actor, Permissions.SERVER_RESTART)) {
            return;
        }
        if (task == null) {
            return;
        }
        task.cancel();
        task = null;
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            plugin.languages().send(player, "server.countdown.cancelled");
        }
        plugin.audit().ifPresent(a -> a.log(actor, "server.countdown.cancel", null, null));
    }

    private void finish() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            player.kickPlayer(PlatformText.legacy(plugin.languages().component(player, restart ? "server.kick.restart" : "server.kick.shutdown")));
        }
        if (restart) {
            try {
                plugin.getServer().getClass().getMethod("restart").invoke(plugin.getServer());
                return;
            } catch (NoSuchMethodException ignored) {
                plugin.getLogger().warning("This server does not expose a restart API; shutting down so the host panel can restart it.");
            } catch (ReflectiveOperationException ex) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "Server restart API failed; falling back to shutdown.", ex);
            }
        }
        plugin.getServer().shutdown();
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
