package com.sourceadmin.database;

import com.sourceadmin.modules.staff.StaffModeRepository;
import com.sourceadmin.modules.staff.StaffModeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Set;
import java.util.UUID;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
            assertTrue(staffColumns.containsAll(Set.of("flying", "vanished_before")),
                    "Staff recovery migration must preserve flight and vanish state");

            StaffModeRepository repository = new StaffModeRepository(database);
            UUID uuid = UUID.randomUUID();
            StaffModeRepository.Saved saved = new StaffModeRepository.Saved(
                    new byte[]{1, 2, 3}, "SURVIVAL", "world", 1.0, 64.0, 2.0,
                    90.0f, 10.0f, true, true, true);
            repository.save(uuid, saved).join();
            StaffModeRepository.Saved loaded = repository.load(uuid).join().orElseThrow();
            assertTrue(loaded.allowFlight());
            assertTrue(loaded.flying());
            assertTrue(loaded.vanishedBefore());
            assertEquals("world", loaded.world());
            assertEquals(64.0, loaded.y());
            repository.deleteBlocking(uuid);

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
            assertTrue(staffColumns.containsAll(Set.of("flying", "vanished_before")),
                    "Staff recovery migration must preserve flight and vanish state");

            StaffModeRepository repository = new StaffModeRepository(database);
            UUID uuid = UUID.randomUUID();
            StaffModeRepository.Saved saved = new StaffModeRepository.Saved(
                    new byte[]{1, 2, 3}, "SURVIVAL", "world", 1.0, 64.0, 2.0,
                    90.0f, 10.0f, true, true, true);
            repository.save(uuid, saved).join();
            StaffModeRepository.Saved loaded = repository.load(uuid).join().orElseThrow();
            assertTrue(loaded.allowFlight());
            assertTrue(loaded.flying());
            assertTrue(loaded.vanishedBefore());
            assertEquals("world", loaded.world());
            assertEquals(64.0, loaded.y());
            repository.deleteBlocking(uuid);
        } finally {
            database.close();
        }
    }
}
