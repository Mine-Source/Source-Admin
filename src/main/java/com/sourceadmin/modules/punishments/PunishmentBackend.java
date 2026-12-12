package com.sourceadmin.modules.punishments;

import com.sourceadmin.modules.punishments.Punishment.Type;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Storage/provider contract for sanctions.
 *
 * Implementations must never block the Bukkit main thread. Every operation returns a future and
 * must complete exceptionally on provider/database errors rather than silently treating errors as
 * "not punished". createExclusive must atomically reject a second effective BAN or MUTE.
 */
public interface PunishmentBackend {

    CompletableFuture<Optional<Punishment>> createExclusive(Punishment punishment, long now);

    CompletableFuture<Punishment> record(Punishment punishment);

    CompletableFuture<Optional<Punishment>> findEffective(UUID uuid, Type type, long now);

    CompletableFuture<Boolean> revoke(UUID uuid, String targetName, Type type, UUID revokedByUuid, String revokedBy, String reason, long now);

    CompletableFuture<List<Punishment>> history(UUID uuid, int limit);

    CompletableFuture<Integer> count(UUID uuid, Type type);

    CompletableFuture<Integer> expireDue(long now);

    /** Declares only capabilities that this backend actually implements and guarantees. */
    PunishmentCapabilities capabilities();

    /** Stable provider identifier for diagnostics and future adapter selection. */
    String providerId();
}
