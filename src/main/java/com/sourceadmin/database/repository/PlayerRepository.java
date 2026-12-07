package com.sourceadmin.database.repository;

import com.sourceadmin.database.DatabaseManager;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class PlayerRepository {

    public record PlayerRecord(UUID uuid, String name, long firstSeen, long lastSeen) {
    }

    private final DatabaseManager database;

    public PlayerRepository(DatabaseManager database) {
        this.database = database;
    }

    /** Inserts the player or refreshes name and last-seen time. Timestamps are UTC epoch millis. */
    public CompletableFuture<Void> touch(UUID uuid, String name) {
        final long now = System.currentTimeMillis();
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO players(uuid, name, first_seen, last_seen) VALUES(?, ?, ?, ?) "
                            + "ON CONFLICT(uuid) DO UPDATE SET name = excluded.name, last_seen = excluded.last_seen")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, name);
                ps.setLong(3, now);
                ps.setLong(4, now);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<Optional<PlayerRecord>> find(UUID uuid) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT name, first_seen, last_seen FROM players WHERE uuid = ?")) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(new PlayerRecord(uuid, rs.getString(1), rs.getLong(2), rs.getLong(3)));
                    }
                }
            }
            return Optional.<PlayerRecord>empty();
        });
    }

    public CompletableFuture<Optional<PlayerRecord>> findByName(String name) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT uuid, name, first_seen, last_seen FROM players WHERE name = ? COLLATE NOCASE "
                            + "ORDER BY last_seen DESC LIMIT 1")) {
                ps.setString(1, name);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(new PlayerRecord(UUID.fromString(rs.getString(1)), rs.getString(2),
                                rs.getLong(3), rs.getLong(4)));
                    }
                }
            }
            return Optional.<PlayerRecord>empty();
        });
    }
}
