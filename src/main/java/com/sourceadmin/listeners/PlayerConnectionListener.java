package com.sourceadmin.listeners;

import com.sourceadmin.SourceAdmin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

/** Loads preferences before the player joins and keeps the players table up to date. */
public final class PlayerConnectionListener implements Listener {

    private final SourceAdmin plugin;

    public PlayerConnectionListener(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    /** Runs on an async thread, so waiting for the database here is safe. */
    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        plugin.preferences().loadBlocking(event.getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        plugin.preferences().ensureLoaded(uuid);
        plugin.players().touch(uuid, event.getPlayer().getName());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        plugin.preferences().evict(uuid);
        plugin.menus().forget(uuid);
    }
}
