package com.sourceadmin.modules.staff;

import com.sourceadmin.database.DatabaseManager;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Persistent copy of a staff member's complete inventory and state for crash recovery. */
public final class StaffModeRepository {

    public record Saved(byte[] data, byte[] armorData, byte[] extraData,
                        String gamemode, String world, double x, double y, double z,
                        float yaw, float pitch, boolean allowFlight, boolean flying, boolean vanishedBefore) {
    }

    private final DatabaseManager database;

    public StaffModeRepository(DatabaseManager database) {
        this.database = database;
    }

    public CompletableFuture<Void> save(UUID uuid, Saved saved) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO staff_mode(uuid, data, gamemode, world, x, y, z, yaw, pitch, allow_flight, "
                            + "flying, vanished_before, created_at, armor_data, extra_data) "
                            + "VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT(uuid) DO NOTHING")) {
                ps.setString(1, uuid.toString());
                ps.setBytes(2, saved.data());
                ps.setString(3, saved.gamemode());
                ps.setString(4, saved.world());
                ps.setDouble(5, saved.x());
                ps.setDouble(6, saved.y());
                ps.setDouble(7, saved.z());
                ps.setDouble(8, saved.yaw());
                ps.setDouble(9, saved.pitch());
                ps.setInt(10, saved.allowFlight() ? 1 : 0);
                ps.setInt(11, saved.flying() ? 1 : 0);
                ps.setInt(12, saved.vanishedBefore() ? 1 : 0);
                ps.setLong(13, System.currentTimeMillis());
                ps.setBytes(14, saved.armorData());
                ps.setBytes(15, saved.extraData());
                if (ps.executeUpdate() != 1) {
                    throw new java.sql.SQLException("A staff-mode recovery record already exists; refusing to overwrite it");
                }
            }
            return null;
        });
    }

    public CompletableFuture<Optional<Saved>> load(UUID uuid) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT data, gamemode, world, x, y, z, yaw, pitch, allow_flight, flying, vanished_before, "
                            + "armor_data, extra_data FROM staff_mode WHERE uuid = ?")) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(new Saved(rs.getBytes(1), rs.getBytes(12), rs.getBytes(13),
                                rs.getString(2), rs.getString(3), rs.getDouble(4), rs.getDouble(5),
                                rs.getDouble(6), (float) rs.getDouble(7), (float) rs.getDouble(8),
                                rs.getInt(9) != 0, rs.getInt(10) != 0, rs.getInt(11) != 0));
                    }
                }
            }
            return Optional.<Saved>empty();
        });
    }

    /** Deletes the durable recovery snapshot without blocking the server thread. */
    public CompletableFuture<Boolean> delete(UUID uuid) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM staff_mode WHERE uuid = ?")) {
                ps.setString(1, uuid.toString());
                return ps.executeUpdate() > 0;
            }
        });
    }
}
