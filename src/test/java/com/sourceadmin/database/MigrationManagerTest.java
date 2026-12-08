package com.sourceadmin.database;

import com.sourceadmin.modules.staff.StaffModeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MigrationManagerTest {

    @TempDir
    Path tempDir;

    @Test
    void migrationsCreateRequiredTablesAndAreIdempotent() throws Exception {
        DatabaseManager database = new DatabaseManager(tempDir.resolve("sourceadmin-test.db"), true,
                Logger.getLogger("SourceAdmin-MigrationTest"));
        try {
            database.open();
            MigrationManager migrations = new MigrationManager(database,
                    Logger.getLogger("SourceAdmin-MigrationTest"));

            migrations.migrate();
            migrations.migrate();

            int currentVersion = database.supplyBlocking(connection -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT COALESCE(MAX(version), 0) FROM schema_version");
                     ResultSet result = statement.executeQuery()) {
                    return result.next() ? result.getInt(1) : 0;
                }
            });

            Set<String> tables = database.supplyBlocking(connection -> {
                Set<String> names = new java.util.HashSet<>();
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT name FROM sqlite_master WHERE type = 'table'");
                     ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        names.add(result.getString(1));
                    }
                }
                return names;
            });

            assertEquals(MigrationManager.latestVersion(), currentVersion);
            assertTrue(tables.containsAll(Set.of(
                    "schema_version", "punishments", "staff_mode", "inventory_snapshots",
                    "reports", "helpop_tickets", "suggestions", "audit_logs"
            )), "All core persistence tables must exist after migrations");

            Set<String> staffColumns = database.supplyBlocking(connection -> {
                Set<String> names = new java.util.HashSet<>();
                try (PreparedStatement statement = connection.prepareStatement("PRAGMA table_info(staff_mode)");
                     ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        names.add(result.getString("name"));
                    }
                }
                return names;
            });
            assertTrue(staffColumns.containsAll(Set.of("flying", "vanished_before", "armor_data", "extra_data")),
                    "Staff recovery migrations must preserve flight, vanish, armor and extra slots");

            StaffModeRepository repository = new StaffModeRepository(database);
            UUID uuid = UUID.randomUUID();
            StaffModeRepository.Saved saved = new StaffModeRepository.Saved(
                    new byte[]{1, 2, 3}, new byte[]{4, 5}, new byte[]{6},
                    "SURVIVAL", "world", 1.0, 64.0, 2.0, 90.0f, 10.0f, true, true, true);
            repository.save(uuid, saved).join();
            assertThrows(java.util.concurrent.CompletionException.class,
                    () -> repository.save(uuid, saved).join(),
                    "An unresolved recovery row must never be overwritten");
            StaffModeRepository.Saved loaded = repository.load(uuid).join().orElseThrow();
            assertArrayEquals(new byte[]{1, 2, 3}, loaded.data());
            assertArrayEquals(new byte[]{4, 5}, loaded.armorData());
            assertArrayEquals(new byte[]{6}, loaded.extraData());
            assertTrue(loaded.allowFlight());
            assertTrue(loaded.flying());
            assertTrue(loaded.vanishedBefore());
            assertEquals("world", loaded.world());
            assertEquals(64.0, loaded.y(), 0.001);
            assertTrue(repository.delete(uuid).join(), "Recovery snapshot should be deleted asynchronously");
        } finally {
            database.close();
        }
    }
}
