package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.Placeholders;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Text input through chat. The next chat message of a player is captured (never broadcast),
 * handed to the callback on the main thread, and "cancel" aborts. Used wherever a menu needs text.
 */
public final class ChatPromptService implements Listener {

    private static final long TIMEOUT_MILLIS = 120_000L;

    private record Prompt(Consumer<String> callback, long expiresAt) {
    }

    private final SourceAdmin plugin;
    private final Map<UUID, Prompt> prompts = new ConcurrentHashMap<>();

    public ChatPromptService(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    /** @param promptKey language key of the instruction shown to the player */
    public void ask(Player player, String promptKey, Placeholders placeholders, Consumer<String> callback) {
        player.closeInventory();
        prompts.put(player.getUniqueId(), new Prompt(callback, System.currentTimeMillis() + TIMEOUT_MILLIS));
        plugin.languages().send(player, promptKey, placeholders);
        plugin.languages().send(player, "messages.prompt.hint");
    }

    public boolean isPrompting(UUID uuid) {
        return prompts.containsKey(uuid);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Prompt prompt = prompts.remove(event.getPlayer().getUniqueId());
        if (prompt == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        plugin.sync(() -> {
            if (!player.isOnline()) {
                return;
            }
            if (System.currentTimeMillis() > prompt.expiresAt()) {
                plugin.languages().send(player, "messages.prompt.expired");
            } else if (text.equalsIgnoreCase("cancel") || text.isEmpty()) {
                plugin.languages().send(player, "messages.prompt.cancelled");
            } else {
                prompt.callback().accept(text);
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        prompts.remove(event.getPlayer().getUniqueId());
    }
}
