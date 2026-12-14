package com.sourceadmin.utilities;

import com.sourceadmin.database.DatabaseManager;
import com.sourceadmin.database.MigrationManager;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.util.Arrays;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class InventoryDataMigrationTest {

    @TempDir
    Path tempDir;

    @Test
    void portableRowsAreLeftUntouchedAndUnmigratableRowsArePreserved() throws Exception {
        DatabaseManager database = new DatabaseManager(tempDir.resolve("sourceadmin.db"), true,
                Logger.getLogger("SourceAdmin-InventoryMigrationTest"));
        try {
            database.open();
            new MigrationManager(database, Logger.getLogger("SourceAdmin-InventoryMigrationTest")).migrate();

            byte[] portable = ItemStackCodec.serialize(new ItemStack[]{
                    new ItemStack(Material.DIAMOND, 4),
                    new ItemStack(Material.IRON_INGOT, 9)
            });
            byte[] legacy = new byte[]{0x01, 0x02, 0x03, 0x04};

            database.supplyBlocking(connection -> {
                try (PreparedStatement snapshot = connection.prepareStatement(
                        "INSERT INTO inventory_snapshots(uuid, kind, created_at, created_by, data) "
                                + "VALUES(?, ?, ?, ?, ?)")) {
                    snapshot.setString(1, "00000000-0000-0000-0000-000000000001");
                    snapshot.setString(2, "migration-test");
                    snapshot.setLong(3, 1L);
                    snapshot.setString(4, "test");
                    snapshot.setBytes(5, legacy);
                    snapshot.executeUpdate();
                }
                try (PreparedStatement staff = connection.prepareStatement(
                        "INSERT INTO staff_mode(uuid, data, gamemode, world, x, y, z, yaw, pitch, "
                                + "allow_flight, flying, vanished_before, created_at, armor_data, extra_data) "
                                + "VALUES(?, ?, ?, ?, 0, 64, 0, 0, 0, 0, 0, 0, 1, NULL, NULL)")) {
                    staff.setString(1, "00000000-0000-0000-0000-000000000002");
                    staff.setBytes(2, legacy);
                    staff.executeUpdate();
                }
                try (PreparedStatement snapshot = connection.prepareStatement(
                        "INSERT INTO inventory_snapshots(uuid, kind, created_at, created_by, data) "
                                + "VALUES(?, ?, ?, ?, ?)")) {
                    snapshot.setString(1, "00000000-0000-0000-0000-000000000003");
                    snapshot.setString(2, "portable-test");
                    snapshot.setLong(3, 2L);
                    snapshot.setString(4, "test");
                    snapshot.setBytes(5, portable);
                    snapshot.executeUpdate();
                }
                return null;
            });

            InventoryDataMigration.Result result = InventoryDataMigration.migrate(database,
                    Logger.getLogger("SourceAdmin-InventoryMigrationTest"));
            assertEquals(0, result.snapshotsMigrated());
            assertEquals(0, result.staffRowsMigrated());
            assertEquals(2, result.legacyRowsDeferred());

            byte[][] stored = database.supplyBlocking(connection -> {
                byte[][] values = new byte[3][];
                try (var query = connection.createStatement();
                     var rows = query.executeQuery("SELECT data FROM inventory_snapshots ORDER BY id")) {
                    rows.next();
                    values[0] = rows.getBytes(1);
                    rows.next();
                    values[1] = rows.getBytes(1);
                }
                try (var query = connection.createStatement();
                     var rows = query.executeQuery("SELECT data FROM staff_mode WHERE uuid="
                             + "'00000000-0000-0000-0000-000000000002'")) {
                    rows.next();
                    values[2] = rows.getBytes(1);
                }
                return values;
            });
            assertArrayEquals(legacy, stored[0], "unmigratable snapshot data must be preserved");
            assertArrayEquals(portable, stored[1], "portable snapshot data must remain unchanged");
            assertArrayEquals(legacy, stored[2], "unmigratable staff recovery data must be preserved");
            assertTruePortable(portable);
        } finally {
            database.close();
        }
    }

    private static void assertTruePortable(byte[] data) {
        if (!ItemStackCodec.isPortable(data)) {
            throw new AssertionError("new inventory data must use the portable format");
        }
    }
}
