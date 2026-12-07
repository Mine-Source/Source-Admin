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
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;
import java.util.Locale;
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

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        Optional<Punishment> mute = service.activeMute(player.getUniqueId());
        if (mute.isEmpty()) {
            return;
        }
        String message = event.getMessage().trim();
        String label = message.startsWith("/") ? message.substring(1) : message;
        int space = label.indexOf(' ');
        String command = (space < 0 ? label : label.substring(0, space)).toLowerCase(Locale.ROOT);
        int colon = command.indexOf(':');
        if (colon >= 0) {
            command = command.substring(colon + 1);
        }
        List<String> blocked = plugin.configuration().get("punishments.yml").getStringList("muted-blocked-commands");
        for (String entry : blocked) {
            if (entry.equalsIgnoreCase(command)) {
                event.setCancelled(true);
                player.sendMessage(plugin.languages().component(player, "punish.msg.muted-chat",
                        service.placeholders(mute.get())));
                return;
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        service.forget(event.getPlayer().getUniqueId());
    }
}
