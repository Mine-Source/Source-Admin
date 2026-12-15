package com.sourceadmin.modules.punishments;

import com.sourceadmin.SourceAdmin;
import litebans.api.Database;
import litebans.api.Entry;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.plugin.Plugin;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.TimeZone;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

/**
 * LiteBans bridge. LiteBans remains the sole source of truth; reads use its public API
 * off-thread and mutations use its namespaced console commands on the server thread.
 */
public final class LiteBansPunishmentBackend implements PunishmentBackend {

    private final SourceAdmin owner;
    private final com.sourceadmin.utilities.AsyncKeyedSerialExecutor<UUID> mutationSerial =
            new com.sourceadmin.utilities.AsyncKeyedSerialExecutor<>();

    public LiteBansPunishmentBackend(SourceAdmin owner) {
        this.owner = owner;
        if (Bukkit.getPluginManager().getPlugin("LiteBans") == null
                || !Bukkit.getPluginManager().isPluginEnabled("LiteBans")) {
            throw new IllegalStateException("LiteBans must be enabled before its backend is created");
        }
    }

    @Override
    public PunishmentCapabilities capabilities() {
        return PunishmentCapabilities.liteBans();
    }

    @Override
    public String providerId() {
        return "litebans";
    }

    @Override
    public CompletableFuture<Optional<Punishment>> createExclusive(Punishment p, long now) {
        if (p.type() != Punishment.Type.BAN && p.type() != Punishment.Type.MUTE) {
            return failed(new IllegalArgumentException("LiteBans exclusive creation supports BAN and MUTE only"));
        }
        // Serialize asynchronous check-and-create per UUID without blocking a worker thread.
        // This prevents duplicate GUI/command submissions in this process; LiteBans remains the
        // sole source of truth; this queue serializes SourceAdmin operations for this UUID on this server.
        return mutationSerial.submit(p.uuid(), () -> findEffective(p.uuid(), p.type(), now)
                .thenCompose(existing -> {
                    if (existing.isPresent()) {
                        return CompletableFuture.completedFuture(Optional.empty());
                    }
                    return dispatch(mutationCommand(p)).thenCompose(accepted -> {
                        if (!accepted) {
                            return failed(new IllegalStateException("LiteBans rejected " + p.type() + " command"));
                        }
                        return awaitEffective(p.uuid(), p.type(), true, System.nanoTime() + TimeUnit.SECONDS.toNanos(5))
                                .thenApply(created -> Optional.of(created.orElseThrow(() -> new CompletionException(
                                        new IllegalStateException("LiteBans accepted the command but no active entry became visible within 5 seconds")))));
                    });
                }));
    }

    @Override
    public CompletableFuture<Punishment> record(Punishment p) {
        if (p.type() != Punishment.Type.KICK && p.type() != Punishment.Type.WARN) {
            return failed(new IllegalArgumentException("LiteBans record supports KICK and WARN only"));
        }
        return mutationSerial.submit(p.uuid(), () -> dispatch(mutationCommand(p)).thenCompose(ok -> {
            if (!ok) {
                return failed(new IllegalStateException("LiteBans rejected " + p.type() + " command"));
            }
            return awaitEntry(p.uuid(), p.type(), System.nanoTime() + TimeUnit.SECONDS.toNanos(5))
                    .thenApply(entry -> entry.orElseThrow(() -> new CompletionException(
                            new IllegalStateException("LiteBans accepted the command but no entry became visible within 5 seconds"))));
        }));
    }

    /**
     * LiteBans command handlers acknowledge mutations before the async database write is
     * necessarily visible through Database.getBan/getMute. Poll its public API briefly rather
     * than treating that normal write/read race as a failed sanction or revocation.
     */
    private CompletableFuture<Optional<Punishment>> awaitEffective(
            UUID uuid, Punishment.Type type, boolean expectedPresent, long deadlineNanos) {
        return findEffective(uuid, type, System.currentTimeMillis()).thenCompose(current -> {
            if (current.isPresent() == expectedPresent || System.nanoTime() >= deadlineNanos) {
                return CompletableFuture.completedFuture(current);
            }
            return CompletableFuture.supplyAsync(
                    () -> null, CompletableFuture.delayedExecutor(100, TimeUnit.MILLISECONDS))
                    .thenCompose(ignored -> awaitEffective(uuid, type, expectedPresent, deadlineNanos));
        });
    }

    @Override
    public CompletableFuture<Optional<Punishment>> findEffective(UUID uuid, Punishment.Type type, long now) {
        if (type != Punishment.Type.BAN && type != Punishment.Type.MUTE) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return async(() -> {
            Database db = Database.get();
            Entry entry = type == Punishment.Type.BAN
                    ? db.getBan(uuid, null, Database.ANY_SERVER_SCOPE)
                    : db.getMute(uuid, null, Database.ANY_SERVER_SCOPE);
            if (entry == null || !entry.isActive() || entry.isExpired(now)) {
                return Optional.empty();
            }
            return Optional.of(convert(entry, type));
        });
    }

    @Override
    public CompletableFuture<Boolean> revoke(UUID uuid, String targetName, Punishment.Type type, UUID revokedByUuid, String revokedBy, String reason, long now) {
        if (type != Punishment.Type.BAN && type != Punishment.Type.MUTE) {
            return failed(new IllegalArgumentException("Only BAN and MUTE can be revoked"));
        }
        return mutationSerial.submit(uuid, () -> findEffective(uuid, type, now).thenCompose(existing -> {
            if (existing.isEmpty()) {
                return CompletableFuture.completedFuture(false);
            }
            String command = configuredCommand(type == Punishment.Type.BAN ? "unban" : "unmute",
                    type == Punishment.Type.BAN ? "litebans:unban" : "litebans:unmute") + " ";
            String sender = "--sender=" + safeToken(revokedBy);
            if (revokedByUuid != null) sender += " --sender-uuid=" + revokedByUuid;
            return dispatch(command + uuid + " " + sender + " " + safeReason(reason))
                    .thenCompose(ok -> {
                        if (!ok) {
                            return failed(new IllegalStateException("LiteBans rejected revoke command"));
                        }
                        return awaitEffective(uuid, type, false, System.nanoTime() + TimeUnit.SECONDS.toNanos(5))
                                .thenApply(after -> after.isEmpty());
                    });
        }));
    }

    @Override
    public CompletableFuture<List<Punishment>> history(UUID uuid, int limit) {
        int bounded = Math.max(1, Math.min(limit, 200));
        return async(() -> {
            String sql = """
                    SELECT id, uuid, reason, banned_by_uuid AS actor_uuid, banned_by_name AS actor_name,
                           time AS created_at, until AS expires_at, removed_by_date AS revoked_at,
                           removed_by_name AS revoked_by, removed_by_uuid AS revoked_by_uuid,
                           removed_by_reason AS revoke_reason, active AS provider_active, 'BAN' AS type
                    FROM {bans} WHERE uuid = ?
                    UNION ALL
                    SELECT id, uuid, reason, banned_by_uuid, banned_by_name, time, until,
                           removed_by_date, removed_by_name, removed_by_uuid, removed_by_reason, active, 'MUTE'
                    FROM {mutes} WHERE uuid = ?
                    UNION ALL
                    SELECT id, uuid, reason, banned_by_uuid, banned_by_name, time, until,
                           removed_by_date, removed_by_name, removed_by_uuid, removed_by_reason, active, 'WARN'
                    FROM {warnings} WHERE uuid = ?
                    UNION ALL
                    SELECT id, uuid, reason, banned_by_uuid, banned_by_name, time, until,
                           NULL, NULL, NULL, NULL, active, 'KICK'
                    FROM {kicks} WHERE uuid = ?
                    ORDER BY created_at DESC LIMIT ?
                    """;
            List<Punishment> result = new ArrayList<>();
            long now = System.currentTimeMillis();
            String playerName = Optional.ofNullable(Database.get().getPlayerName(uuid)).orElse(uuid.toString());
            try (PreparedStatement statement = Database.get().prepareStatement(sql)) {
                for (int i = 1; i <= 4; i++) {
                    statement.setString(i, uuid.toString());
                }
                statement.setInt(5, bounded);
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        String actorUuid = rs.getString("actor_uuid");
                        long expiry = rs.getLong("expires_at");
                        Long expiresAt = rs.wasNull() || expiry <= 0L ? null : expiry;
                        String revokedBy = rs.getString("revoked_by");
                        String revokedByUuid = rs.getString("revoked_by_uuid");
                        Timestamp revokedTimestamp = rs.getTimestamp("revoked_at",
                                Calendar.getInstance(TimeZone.getTimeZone("UTC")));
                        Long revokedAt = revocationTimestamp(revokedBy, revokedByUuid, revokedTimestamp);
                        Punishment.Type entryType = Punishment.Type.valueOf(rs.getString("type"));
                        boolean active = historyActive(entryType, rs.getBoolean("provider_active"), expiresAt, now);
                        result.add(new Punishment(rs.getLong("id"), uuid, playerName, entryType,
                                rs.getString("reason"), parseUuid(actorUuid), rs.getString("actor_name"),
                                rs.getLong("created_at"), expiresAt, active,
                                revokedAt, revokedBy, rs.getString("revoke_reason")));
                    }
                }
            } catch (SQLException ex) {
                throw new CompletionException(ex);
            }
            return List.copyOf(result);
        });
    }

    @Override
    public CompletableFuture<Integer> count(UUID uuid, Punishment.Type type) {
        String table = table(type);
        return async(() -> {
            try (PreparedStatement statement = Database.get().prepareStatement(
                    "SELECT COUNT(*) FROM {" + table + "} WHERE uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            } catch (SQLException ex) {
                throw new CompletionException(ex);
            }
        });
    }

    /** Expiration is owned by LiteBans; SourceAdmin must never mutate its tables. */
    @Override
    public CompletableFuture<Integer> expireDue(long now) {
        return CompletableFuture.completedFuture(0);
    }

    private CompletableFuture<Optional<Punishment>> awaitEntry(
            UUID uuid, Punishment.Type type, long deadlineNanos) {
        return readEntry(uuid, type).thenCompose(current -> {
            if (current.isPresent() || System.nanoTime() >= deadlineNanos) {
                return CompletableFuture.completedFuture(current);
            }
            return CompletableFuture.supplyAsync(
                    () -> null, CompletableFuture.delayedExecutor(100, TimeUnit.MILLISECONDS))
                    .thenCompose(ignored -> awaitEntry(uuid, type, deadlineNanos));
        });
    }

    private CompletableFuture<Optional<Punishment>> readEntry(UUID uuid, Punishment.Type type) {
        return async(() -> {
            Database db = Database.get();
            Entry entry = switch (type) {
                case WARN -> db.getWarning(uuid, null, Database.ANY_SERVER_SCOPE);
                case KICK -> db.getKick(uuid, null, Database.ANY_SERVER_SCOPE);
                default -> null;
            };
            return entry == null ? Optional.empty() : Optional.of(convert(entry, type));
        });
    }

    private Punishment convert(Entry entry, Punishment.Type type) {
        String rawUuid = entry.getUuid();
        UUID uuid = parseUuid(rawUuid);
        if (uuid == null) {
            throw new IllegalStateException("LiteBans returned an entry without a player UUID");
        }
        long start = entry.getDateStart();
        long end = entry.getDateEnd();
        Long expires = entry.isPermanent() || end <= 0L ? null : end;
        // LiteBans API 0.6.1 exposes current-entry metadata, but not revocation timestamp/reason.
        // Historical revocation details are read from LiteBans' documented prepared-statement API.
        return new Punishment(entry.getId(), uuid,
                Optional.ofNullable(Database.get().getPlayerName(uuid)).orElse(uuid.toString()),
                type, entry.getReason(), parseUuid(entry.getExecutorUUID()),
                Optional.ofNullable(entry.getExecutorName()).orElse("Console"), start, expires,
                entry.isActive(), null, null, null);
    }

    private String configuredCommand(String key, String fallback) {
        String command = owner.configuration().get("punishments.yml")
                .getString("provider-commands.litebans." + key, fallback).trim();
        if (!command.matches("litebans:[A-Za-z0-9_-]{1,64}"))
            throw new IllegalArgumentException("Invalid LiteBans command mapping: " + key);
        return command;
    }

    private String mutationCommand(Punishment p) {
        String actor = "--sender=" + safeToken(p.actorName());
        if (p.actorUuid() != null) {
            actor += " --sender-uuid=" + p.actorUuid();
        }
        String base = switch (p.type()) {
            case BAN -> configuredCommand(p.expiresAt() == null ? "ban" : "tempban", p.expiresAt() == null ? "litebans:ban" : "litebans:tempban") + " ";
            case MUTE -> configuredCommand(p.expiresAt() == null ? "mute" : "tempmute", p.expiresAt() == null ? "litebans:mute" : "litebans:tempmute") + " ";
            case KICK -> configuredCommand("kick", "litebans:kick") + " ";
            case WARN -> configuredCommand("warn", "litebans:warn") + " ";
        };
        String duration = p.expiresAt() == null ? "" : compactDuration(Math.max(1L, p.expiresAt() - p.createdAt())) + " ";
        return base + p.uuid() + " " + duration + actor + " " + safeReason(p.reason());
    }

    private CompletableFuture<Boolean> dispatch(String command) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        Runnable action = () -> {
            if (!owner.isEnabled()) {
                result.completeExceptionally(new IllegalStateException("SourceAdmin is disabling"));
                return;
            }
            ConsoleCommandSender console = Bukkit.getConsoleSender();
            try {
                result.complete(Bukkit.dispatchCommand(console, command));
            } catch (RuntimeException ex) {
                result.completeExceptionally(ex);
            }
        };
        if (Bukkit.isPrimaryThread()) {
            action.run();
        } else {
            try {
                Bukkit.getScheduler().runTask(owner, action);
            } catch (RuntimeException ex) {
                result.completeExceptionally(ex);
            }
        }
        return result;
    }

    private static String compactDuration(long millis) {
        long seconds = Math.max(1L, (millis + 999L) / 1000L);
        return seconds + "s";
    }

    private static String safeReason(String reason) {
        String cleaned = reason == null ? "" : reason.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        return cleaned.length() > 200 ? cleaned.substring(0, 200) : cleaned;
    }

    private static String safeToken(String value) {
        String cleaned = value == null ? "Console" : value.replaceAll("[^A-Za-z0-9_\\-]", "_");
        return cleaned.isBlank() ? "Console" : cleaned;
    }

    static Long revocationTimestamp(String revokedBy, String revokedByUuid, Timestamp timestamp) {
        boolean hasRevoker = (revokedBy != null && !revokedBy.isBlank())
                || (revokedByUuid != null && !revokedByUuid.isBlank());
        return hasRevoker && timestamp != null ? timestamp.getTime() : null;
    }

    static boolean historyActive(boolean providerActive, Long expiresAt, long now) {
        return providerActive && (expiresAt == null || expiresAt > now);
    }

    static boolean historyActive(Punishment.Type type, boolean providerActive, Long expiresAt, long now) {
        return type != Punishment.Type.KICK && historyActive(providerActive, expiresAt, now);
    }

    private static String table(Punishment.Type type) {
        return switch (type) {
            case BAN -> "bans";
            case MUTE -> "mutes";
            case WARN -> "warnings";
            case KICK -> "kicks";
        };
    }

    private static UUID parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static <T> CompletableFuture<T> async(java.util.concurrent.Callable<T> operation) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return operation.call();
            } catch (Exception ex) {
                throw new CompletionException(ex);
            }
        });
    }

    private static <T> CompletableFuture<T> failed(Throwable error) {
        return CompletableFuture.failedFuture(error);
    }

}
