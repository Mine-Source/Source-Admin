package com.sourceadmin.utilities;

import com.sourceadmin.database.DatabaseManager;
import org.bukkit.inventory.ItemStack;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Converts legacy Paper NBT inventory blobs to the portable Bukkit serialization format.
 * This is intentionally best-effort: on Spigot, legacy Paper blobs cannot be decoded, so
 * they are left untouched and can be migrated by opening the same database once on Paper.
 */
public final class InventoryDataMigration {

    public record Result(int snapshotsMigrated, int staffRowsMigrated, int legacyRowsDeferred) {
    }

    private record SnapshotRow(long id, byte[] data) {
    }

    private record StaffRow(String uuid, byte[] data, byte[] armor, byte[] extra) {
    }

    private InventoryDataMigration() {
    }

    public static Result migrate(DatabaseManager database, Logger logger) throws SQLException {
        return database.supplyBlocking(connection -> {
            int snapshotsMigrated = 0;
            int staffRowsMigrated = 0;
            int deferred = 0;

            long lastSnapshotId = 0L;
            while (true) {
                List<SnapshotRow> batch = new ArrayList<>(100);
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT id, data FROM inventory_snapshots WHERE id > ? AND data IS NOT NULL "
                                + "ORDER BY id LIMIT 100")) {
                    query.setLong(1, lastSnapshotId);
                    try (ResultSet rows = query.executeQuery()) {
                        while (rows.next()) {
                            batch.add(new SnapshotRow(rows.getLong(1), rows.getBytes(2)));
                        }
                    }
                }
                if (batch.isEmpty()) {
                    break;
                }
                for (SnapshotRow row : batch) {
                    lastSnapshotId = row.id();
                    if (ItemStackCodec.isPortable(row.data())) {
                        continue;
                    }
                    try {
                        byte[] portable = ItemStackCodec.serialize(ItemStackCodec.deserialize(row.data()));
                        try (PreparedStatement update = connection.prepareStatement(
                                "UPDATE inventory_snapshots SET data = ? WHERE id = ?")) {
                            update.setBytes(1, portable);
                            update.setLong(2, row.id());
                            snapshotsMigrated += update.executeUpdate();
                        }
                    } catch (RuntimeException | LinkageError ex) {
                        deferred++;
                        if (deferred <= 3) {
                            logger.warning("Inventory snapshot " + row.id()
                                    + " uses legacy or invalid data that this server cannot migrate. "
                                    + "Keep the database intact and open it once on Paper 1.21.11 to migrate it. "
                                    + "Reason: " + ex.getMessage());
                        }
                    }
                }
            }

            List<StaffRow> staffRows = new ArrayList<>();
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT uuid, data, armor_data, extra_data FROM staff_mode");
                 ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    staffRows.add(new StaffRow(rows.getString(1), rows.getBytes(2),
                            rows.getBytes(3), rows.getBytes(4)));
                }
            }

            for (StaffRow row : staffRows) {
                if (ItemStackCodec.isPortable(row.data())
                        && (row.armor() == null || ItemStackCodec.isPortable(row.armor()))
                        && (row.extra() == null || ItemStackCodec.isPortable(row.extra()))) {
                    continue;
                }
                try {
                    byte[] data = convert(row.data());
                    byte[] armor = convertNullable(row.armor());
                    byte[] extra = convertNullable(row.extra());
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE staff_mode SET data = ?, armor_data = ?, extra_data = ? WHERE uuid = ?")) {
                        update.setBytes(1, data);
                        update.setBytes(2, armor);
                        update.setBytes(3, extra);
                        update.setString(4, row.uuid());
                        staffRowsMigrated += update.executeUpdate();
                    }
                } catch (RuntimeException ex) {
                    deferred++;
                    logger.log(Level.SEVERE, "Staff-mode recovery data for " + row.uuid()
                            + " could not be migrated on this server. The recovery row was preserved. "
                            + "Open the database once on Paper 1.21.11 before using it on Spigot.", ex);
                }
            }

            if (snapshotsMigrated > 0 || staffRowsMigrated > 0 || deferred > 0) {
                logger.info("Inventory data migration: " + snapshotsMigrated + " snapshots, "
                        + staffRowsMigrated + " staff recovery rows converted; "
                        + deferred + " legacy/invalid rows preserved for migration.");
            }
            return new Result(snapshotsMigrated, staffRowsMigrated, deferred);
        });
    }

    private static byte[] convertNullable(byte[] data) {
        return data == null ? null : convert(data);
    }

    private static byte[] convert(byte[] data) {
        if (data == null || ItemStackCodec.isPortable(data)) {
            return data;
        }
        ItemStack[] decoded = ItemStackCodec.deserialize(data);
        return ItemStackCodec.serialize(decoded);
    }
}
