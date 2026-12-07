package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Resolves a player name to a UUID: online players first, then the players table (UUID is the key everywhere). */
public final class PlayerLookupService {

    public record Target(UUID uuid, String name, boolean online) {
    }

    private final SourceAdmin plugin;

    public PlayerLookupService(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    public CompletableFuture<Optional<Target>> resolve(String name) {
        Player online = plugin.getServer().getPlayerExact(name);
        if (online != null) {
            return CompletableFuture.completedFuture(
                    Optional.of(new Target(online.getUniqueId(), online.getName(), true)));
        }
        return plugin.players().findByName(name).thenApply(record -> record.map(
                r -> new Target(r.uuid(), r.name(), plugin.getServer().getPlayer(r.uuid()) != null)));
    }
}
