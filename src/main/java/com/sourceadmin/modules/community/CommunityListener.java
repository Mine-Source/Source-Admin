package com.sourceadmin.modules.community;

import com.sourceadmin.SourceAdmin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;
import java.util.function.Consumer;

/** Delivers one module's pending notifications shortly after a player joins and frees state on quit. */
public final class CommunityListener implements Listener {

    private final SourceAdmin plugin;
    private final Consumer<Player> onJoin;
    private final Consumer<UUID> onQuit;

    public CommunityListener(SourceAdmin plugin, Consumer<Player> onJoin, Consumer<UUID> onQuit) {
        this.plugin = plugin;
        this.onJoin = onJoin;
        this.onQuit = onQuit;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                onJoin.accept(player);
            }
        }, 60L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        onQuit.accept(event.getPlayer().getUniqueId());
    }
}
