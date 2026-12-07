package com.sourceadmin.modules.player;

import com.sourceadmin.database.DatabaseManager;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class SnapshotRepository {

    public record Snapshot(long id, UUID uuid, String kind, long createdAt, String createdBy, boolean restored) {
    }

    public record Claimed(UUID uuid, byte[] data) {
    }

    private final DatabaseManager database;

    public SnapshotRepository(DatabaseManager database) {
        this.database = database;
    }

    public CompletableFuture<Long> insert(UUID uuid, String kind, String createdBy, byte[] data, int keep) {
        return database.transaction(conn -> {
            long id;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO inventory_snapshots(uuid, kind, created_at, created_by, data) VALUES(?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, uuid.toString());
                ps.setString(2, kind);
                ps.setLong(3, System.currentTimeMillis());
                ps.setString(4, createdBy);
                ps.setBytes(5, data);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    id = keys.next() ? keys.getLong(1) : -1L;
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM inventory_snapshots WHERE uuid = ? AND id NOT IN ("
                            + "SELECT id FROM inventory_snapshots WHERE uuid = ? ORDER BY id DESC LIMIT ?)")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, uuid.toString());
                ps.setInt(3, Math.max(1, keep));
                ps.executeUpdate();
            }
            return id;
        });
    }

    public CompletableFuture<List<Snapshot>> list(UUID uuid, int limit) {
        return database.supply(conn -> {
            List<Snapshot> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, kind, created_at, created_by, restored_at FROM inventory_snapshots "
                            + "WHERE uuid = ? ORDER BY id DESC LIMIT ?")) {
                ps.setString(1, uuid.toString());
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rs.getLong(5);
                        boolean restored = !rs.wasNull();
                        result.add(new Snapshot(rs.getLong(1), uuid, rs.getString(2), rs.getLong(3),
                                rs.getString(4), restored));
                    }
                }
            }
            return result;
        });
    }

    public CompletableFuture<Boolean> existsUnrestored(long id) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT 1 FROM inventory_snapshots WHERE id = ? AND restored_at IS NULL")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    /** Releases a claim if the target disconnected between the atomic claim and inventory update. */
    public CompletableFuture<Void> releaseClaim(long id) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE inventory_snapshots SET restored_at = NULL WHERE id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /**
     * Atomically marks a snapshot as restored and returns its data. A snapshot can be claimed
     * only once, which protects against duplication by double clicks or concurrent restores.
     */
    public CompletableFuture<Optional<Claimed>> claim(long id) {
        return database.transaction(conn -> {
            UUID uuid;
            byte[] data;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT uuid, data FROM inventory_snapshots WHERE id = ? AND restored_at IS NULL")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.<Claimed>empty();
                    }
                    uuid = UUID.fromString(rs.getString(1));
                    data = rs.getBytes(2);
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE inventory_snapshots SET restored_at = ? WHERE id = ? AND restored_at IS NULL")) {
                ps.setLong(1, System.currentTimeMillis());
                ps.setLong(2, id);
                if (ps.executeUpdate() != 1) {
                    return Optional.<Claimed>empty();
                }
            }
            return Optional.of(new Claimed(uuid, data));
        });
    }
}
