package com.sourceadmin.modules.punishments;

import com.sourceadmin.database.DatabaseManager;
import com.sourceadmin.modules.punishments.Punishment.Type;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class PunishmentRepository implements PunishmentBackend {

    private static final String COLUMNS = "id, uuid, name, type, reason, actor_uuid, actor_name, created_at, "
            + "expires_at, active, revoked_at, revoked_by, revoke_reason";

    private final DatabaseManager database;

    public PunishmentRepository(DatabaseManager database) {
        this.database = database;
    }

    private static Punishment read(ResultSet rs) throws SQLException {
        String actor = rs.getString(6);
        long expires = rs.getLong(9);
        Long expiresAt = rs.wasNull() ? null : expires;
        long revoked = rs.getLong(11);
        Long revokedAt = rs.wasNull() ? null : revoked;
        return new Punishment(rs.getLong(1), UUID.fromString(rs.getString(2)), rs.getString(3),
                Type.valueOf(rs.getString(4)), rs.getString(5), actor == null ? null : UUID.fromString(actor),
                rs.getString(7), rs.getLong(8), expiresAt, rs.getInt(10) != 0, revokedAt,
                rs.getString(12), rs.getString(13));
    }

    @Override
    public com.sourceadmin.api.PunishmentCapabilities capabilities() {
        return com.sourceadmin.api.PunishmentCapabilities.nativeLocal();
    }

    @Override
    public String providerId() {
        return "sqlite";
    }

    private static long insert(Connection conn, Punishment p) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO punishments(uuid, name, type, reason, actor_uuid, actor_name, created_at, expires_at, active) "
                        + "VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, p.uuid().toString());
            ps.setString(2, p.name());
            ps.setString(3, p.type().name());
            ps.setString(4, p.reason());
            if (p.actorUuid() == null) {
                ps.setNull(5, Types.VARCHAR);
            } else {
                ps.setString(5, p.actorUuid().toString());
            }
            ps.setString(6, p.actorName());
            ps.setLong(7, p.createdAt());
            if (p.expiresAt() == null) {
                ps.setNull(8, Types.INTEGER);
            } else {
                ps.setLong(8, p.expiresAt());
            }
            ps.setInt(9, p.active() ? 1 : 0);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    /**
     * Creates a BAN or MUTE only if the player has no effective one. Check and insert run in one
     * transaction on the single database thread, so concurrent requests cannot create duplicates
     * and a failure leaves no half-written state.
     *
     * @return the stored punishment, or empty if one is already active
     */
    public CompletableFuture<Optional<Punishment>> createExclusive(Punishment p, long now) {
        return database.transaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE punishments SET active = 0 WHERE uuid = ? AND type = ? AND active = 1 "
                            + "AND expires_at IS NOT NULL AND expires_at <= ?")) {
                ps.setString(1, p.uuid().toString());
                ps.setString(2, p.type().name());
                ps.setLong(3, now);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT 1 FROM punishments WHERE uuid = ? AND type = ? AND active = 1")) {
                ps.setString(1, p.uuid().toString());
                ps.setString(2, p.type().name());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.<Punishment>empty();
                    }
                }
            }
            long id = insert(conn, p);
            return Optional.of(new Punishment(id, p.uuid(), p.name(), p.type(), p.reason(), p.actorUuid(),
                    p.actorName(), p.createdAt(), p.expiresAt(), p.active(), null, null, null));
        });
    }

    /** Records a KICK or WARN (no exclusivity). */
    public CompletableFuture<Punishment> record(Punishment p) {
        return database.transaction(conn -> {
            long id = insert(conn, p);
            return new Punishment(id, p.uuid(), p.name(), p.type(), p.reason(), p.actorUuid(), p.actorName(),
                    p.createdAt(), p.expiresAt(), p.active(), null, null, null);
        });
    }

    public CompletableFuture<Optional<Punishment>> findEffective(UUID uuid, Type type, long now) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT " + COLUMNS + " FROM punishments WHERE uuid = ? AND type = ? AND active = 1 "
                            + "AND (expires_at IS NULL OR expires_at > ?) ORDER BY id DESC LIMIT 1")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, type.name());
                ps.setLong(3, now);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(read(rs));
                    }
                }
            }
            return Optional.<Punishment>empty();
        });
    }

    public CompletableFuture<Boolean> revoke(UUID uuid, Type type, String revokedBy, String reason, long now) {
        return database.transaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE punishments SET active = 0, revoked_at = ?, revoked_by = ?, revoke_reason = ? "
                            + "WHERE uuid = ? AND type = ? AND active = 1 AND (expires_at IS NULL OR expires_at > ?)")) {
                ps.setLong(1, now);
                ps.setString(2, revokedBy);
                ps.setString(3, reason);
                ps.setString(4, uuid.toString());
                ps.setString(5, type.name());
                ps.setLong(6, now);
                return ps.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<List<Punishment>> history(UUID uuid, int limit) {
        return database.supply(conn -> {
            List<Punishment> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT " + COLUMNS + " FROM punishments WHERE uuid = ? ORDER BY id DESC LIMIT ?")) {
                ps.setString(1, uuid.toString());
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(read(rs));
                    }
                }
            }
            return result;
        });
    }

    public CompletableFuture<Integer> count(UUID uuid, Type type) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM punishments WHERE uuid = ? AND type = ?")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, type.name());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    /** Housekeeping: marks naturally expired temporary punishments as inactive. */
    public CompletableFuture<Integer> expireDue(long now) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE punishments SET active = 0 WHERE active = 1 AND expires_at IS NOT NULL AND expires_at <= ?")) {
                ps.setLong(1, now);
                return ps.executeUpdate();
            }
        });
    }
}
