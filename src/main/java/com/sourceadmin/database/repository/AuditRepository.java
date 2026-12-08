package com.sourceadmin.database.repository;

import com.sourceadmin.database.DatabaseManager;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class AuditRepository {

    /** Search filters; null / false means "any". actionPrefix matches the start of the action id. */
    public record Filter(UUID actor, boolean console, UUID target, String actionPrefix, Long from, Long to) {
        public static final Filter ANY = new Filter(null, false, null, null, null, null);

        public boolean empty() {
            return actor == null && !console && target == null && (actionPrefix == null || actionPrefix.isBlank())
                    && from == null && to == null;
        }
    }

    private final DatabaseManager database;

    public AuditRepository(DatabaseManager database) {
        this.database = database;
    }

    public CompletableFuture<Void> insert(AuditEntry entry) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO audit_logs(timestamp, actor_uuid, actor_name, action, target_uuid, details) "
                            + "VALUES(?, ?, ?, ?, ?, ?)")) {
                ps.setLong(1, entry.timestamp());
                setNullableUuid(ps, 2, entry.actorUuid());
                ps.setString(3, entry.actorName());
                ps.setString(4, entry.action());
                setNullableUuid(ps, 5, entry.targetUuid());
                if (entry.details() == null) {
                    ps.setNull(6, Types.VARCHAR);
                } else {
                    ps.setString(6, entry.details());
                }
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Real pagination: newest first, zero-based page index. */
    public CompletableFuture<List<AuditEntry>> findPage(int page, int size) {
        final int limit = safeLimit(size);
        final long offset = (long) Math.max(0, page) * limit;
        return database.supply(conn -> {
            List<AuditEntry> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, timestamp, actor_uuid, actor_name, action, target_uuid, details "
                            + "FROM audit_logs ORDER BY id DESC LIMIT ? OFFSET ?")) {
                ps.setInt(1, limit);
                ps.setLong(2, offset);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(new AuditEntry(
                                rs.getLong(1), rs.getLong(2), parseUuid(rs.getString(3)),
                                rs.getString(4), rs.getString(5), parseUuid(rs.getString(6)), rs.getString(7)));
                    }
                }
            }
            return result;
        });
    }

    public CompletableFuture<Long> count() {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM audit_logs");
                 ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        });
    }

    private static int safeLimit(int requested) {
        return Math.max(1, Math.min(5000, requested));
    }

    private static void setNullableUuid(PreparedStatement ps, int index, UUID uuid) throws SQLException {
        if (uuid == null) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, uuid.toString());
        }
    }

    private static UUID parseUuid(String value) {
        return value == null ? null : UUID.fromString(value);
    }

    private static String where(Filter f, List<Object> args) {
        StringBuilder sql = new StringBuilder(" WHERE 1 = 1");
        if (f.actor() != null) {
            sql.append(" AND actor_uuid = ?");
            args.add(f.actor().toString());
        }
        if (f.console()) {
            sql.append(" AND actor_uuid IS NULL");
        }
        if (f.target() != null) {
            sql.append(" AND target_uuid = ?");
            args.add(f.target().toString());
        }
        if (f.actionPrefix() != null && !f.actionPrefix().isBlank()) {
            sql.append(" AND action LIKE ? ESCAPE '\\'");
            args.add(f.actionPrefix().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
        }
        if (f.from() != null) {
            sql.append(" AND timestamp >= ?");
            args.add(f.from());
        }
        if (f.to() != null) {
            sql.append(" AND timestamp <= ?");
            args.add(f.to());
        }
        return sql.toString();
    }

    private static void bind(PreparedStatement ps, List<Object> args) throws SQLException {
        int index = 1;
        for (Object arg : args) {
            if (arg instanceof Long value) {
                ps.setLong(index++, value);
            } else {
                ps.setString(index++, String.valueOf(arg));
            }
        }
    }

    /** Filtered, newest first, real SQL pagination (zero-based page). */
    public CompletableFuture<List<AuditEntry>> search(Filter filter, int page, int size) {
        final int limit = safeLimit(size);
        final long offset = (long) Math.max(0, page) * limit;
        return database.supply(conn -> {
            List<Object> args = new ArrayList<>();
            String sql = "SELECT id, timestamp, actor_uuid, actor_name, action, target_uuid, details FROM audit_logs"
                    + where(filter, args) + " ORDER BY id DESC LIMIT ? OFFSET ?";
            args.add((long) limit);
            args.add(offset);
            List<AuditEntry> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                bind(ps, args);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(new AuditEntry(rs.getLong(1), rs.getLong(2), parseUuid(rs.getString(3)),
                                rs.getString(4), rs.getString(5), parseUuid(rs.getString(6)), rs.getString(7)));
                    }
                }
            }
            return result;
        });
    }

    public CompletableFuture<Long> count(Filter filter) {
        return database.supply(conn -> {
            List<Object> args = new ArrayList<>();
            String sql = "SELECT COUNT(*) FROM audit_logs" + where(filter, args);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                bind(ps, args);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getLong(1) : 0L;
                }
            }
        });
    }
}
