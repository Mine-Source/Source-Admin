package com.sourceadmin.modules.punishments;

import com.sourceadmin.SourceAdmin;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;
import java.util.Optional;

/** Enforces bans at login and mutes in chat and in configured commands. */
public final class PunishmentListener implements Listener {

    private final SourceAdmin plugin;
    private final PunishmentService service;

    public PunishmentListener(SourceAdmin plugin, PunishmentService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        Optional<Component> screen = service.checkLogin(event.getUniqueId());
        screen.ifPresent(message -> event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, message));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        // LiteBans already cancels chat and emits its configured feedback. SourceAdmin still
        // publishes sourceadmin.muted for SourceChat, but must not double-enforce the same chat.
        if ("litebans".equals(service.backendId())) {
            return;
        }
        Player player = event.getPlayer();
        Optional<Punishment> mute = service.activeMute(player.getUniqueId());
        if (mute.isPresent()) {
            event.setCancelled(true);
            Punishment active = mute.get();
            // AsyncChatEvent may run off-thread. Cancel immediately, but perform all player-facing
            // Bukkit/Adventure work on the server thread.
            plugin.sync(() -> {
                if (player.isOnline()) {
                    player.sendMessage(plugin.languages().component(player, "punish.msg.muted-chat",
                            service.placeholders(active)));
                }
            });
        }
    }

    static boolean isBlockedCommand(String message, List<String> blocked) {
        if (message == null || message.length() < 2 || message.charAt(0) != '/' || blocked == null || blocked.isEmpty()) {
            return false;
        }
        String commandLine = message.substring(1).stripLeading();
        int end = 0;
        while (end < commandLine.length() && !Character.isWhitespace(commandLine.charAt(end))) {
            end++;
        }
        if (end == 0) {
            return false;
        }
        String command = commandLine.substring(0, end);
        int colon = command.lastIndexOf(':');
        if (colon >= 0) {
            command = command.substring(colon + 1);
        }
        return blocked.stream().anyMatch(command::equalsIgnoreCase);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if ("litebans".equals(service.backendId())) {
            return;
        }
        Player player = event.getPlayer();
        Optional<Punishment> mute = service.activeMute(player.getUniqueId());
        if (mute.isEmpty()) {
            return;
        }
        List<String> blocked = plugin.configuration().get("punishments.yml").getStringList("muted-blocked-commands");
        if (isBlockedCommand(event.getMessage(), blocked)) {
            event.setCancelled(true);
            player.sendMessage(plugin.languages().component(player, "punish.msg.muted-chat",
                    service.placeholders(mute.get())));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        service.syncGlobalMuteMarker(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        service.forget(event.getPlayer());
    }
}
