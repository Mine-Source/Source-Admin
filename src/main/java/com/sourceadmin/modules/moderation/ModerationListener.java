package com.sourceadmin.modules.moderation;

import com.sourceadmin.SourceAdmin;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Locale;
import java.util.Optional;

public final class ModerationListener implements Listener {

    private final SourceAdmin plugin;
    private final ModerationService service;

    public ModerationListener(SourceAdmin plugin, ModerationService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        Optional<ModerationService.Result> result = service.check(player, message);
        if (result.isEmpty()) {
            return;
        }
        ModerationService.Result violation = result.get();
        if (violation.block()) {
            event.setCancelled(true);
            player.sendMessage(plugin.languages().component(player,
                    "moderation.blocked." + violation.kind().name().toLowerCase(Locale.ROOT)));
        } else {
            event.message(Component.text(violation.replacement()));
            player.sendMessage(plugin.languages().component(player,
                    "moderation.fixed." + violation.kind().name().toLowerCase(Locale.ROOT)));
        }
        plugin.sync(() -> service.report(player, violation, message));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        service.forget(event.getPlayer().getUniqueId());
    }
}
