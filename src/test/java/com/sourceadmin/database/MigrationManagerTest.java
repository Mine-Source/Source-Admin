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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MigrationManagerTest {

    @TempDir
    Path tempDir;

    @Test
    void versionFourStaffRecoveryRowsSurviveTheArmorAndExtraSlotsMigration() throws Exception {
        DatabaseManager database = new DatabaseManager(tempDir.resolve("legacy-staff-mode.db"), true,
                Logger.getLogger("SourceAdmin-LegacyStaffMigrationTest"));
        UUID uuid = UUID.randomUUID();
        try {
            database.open();
            database.supplyBlocking(connection -> {
                try (PreparedStatement version = connection.prepareStatement(
                        "CREATE TABLE schema_version (version INTEGER PRIMARY KEY, description TEXT NOT NULL, applied_at INTEGER NOT NULL)")) {
                    version.execute();
                }
                try (PreparedStatement version = connection.prepareStatement(
                        "INSERT INTO schema_version(version, description, applied_at) VALUES(4, 'legacy', 1)")) {
                    version.executeUpdate();
                }
                try (var statement = connection.createStatement()) {
                    statement.execute("CREATE TABLE punishments (id INTEGER PRIMARY KEY AUTOINCREMENT, uuid TEXT NOT NULL, name TEXT NOT NULL, "
                            + "type TEXT NOT NULL, reason TEXT NOT NULL, actor_uuid TEXT, actor_name TEXT NOT NULL, "
                            + "created_at INTEGER NOT NULL, expires_at INTEGER, active INTEGER NOT NULL DEFAULT 1, "
                            + "revoked_at INTEGER, revoked_by TEXT, revoke_reason TEXT)");
                    statement.execute("INSERT INTO punishments(uuid, name, type, reason, actor_name, created_at) "
                            + "VALUES('legacy-player', 'LegacyPlayer', 'BAN', 'legacy reason', 'LegacyStaff', 123)");
                }
                // A valid schema-v4 database already contains the community tables created by migration 3.
                // This fixture keeps only the columns referenced by migration-7 indexes.
                try (var statement = connection.createStatement()) {
                    statement.execute("CREATE TABLE reports (id INTEGER PRIMARY KEY, reporter_uuid TEXT, target_uuid TEXT, target_name TEXT, status TEXT, assigned_uuid TEXT)");
                    statement.execute("CREATE TABLE report_comments (id INTEGER PRIMARY KEY, report_id INTEGER)");
                    statement.execute("CREATE TABLE helpop_tickets (id INTEGER PRIMARY KEY, player_uuid TEXT, status TEXT, priority TEXT, assigned_uuid TEXT)");
                    statement.execute("CREATE TABLE helpop_messages (id INTEGER PRIMARY KEY, ticket_id INTEGER, staff INTEGER, player_notified INTEGER)");
                    statement.execute("CREATE TABLE suggestions (id INTEGER PRIMARY KEY, author_uuid TEXT, status TEXT)");
                    statement.execute("CREATE TABLE suggestion_comments (id INTEGER PRIMARY KEY, suggestion_id INTEGER)");
                    statement.execute("CREATE TABLE audit_logs (id INTEGER PRIMARY KEY, timestamp INTEGER, actor_uuid TEXT, target_uuid TEXT, action TEXT)");
                }
                try (PreparedStatement table = connection.prepareStatement(
                        "CREATE TABLE staff_mode (uuid TEXT PRIMARY KEY, data BLOB NOT NULL, gamemode TEXT NOT NULL, "
                                + "world TEXT NOT NULL, x REAL NOT NULL, y REAL NOT NULL, z REAL NOT NULL, "
                                + "yaw REAL NOT NULL, pitch REAL NOT NULL, allow_flight INTEGER NOT NULL, "
                                + "created_at INTEGER NOT NULL, flying INTEGER NOT NULL DEFAULT 0, "
                                + "vanished_before INTEGER NOT NULL DEFAULT 0)")) {
                    table.execute();
                }
                try (PreparedStatement row = connection.prepareStatement(
                        "INSERT INTO staff_mode(uuid, data, gamemode, world, x, y, z, yaw, pitch, allow_flight, "
                                + "created_at, flying, vanished_before) VALUES(?, ?, 'SURVIVAL', 'world', 1, 64, 2, "
                                + "0, 0, 1, 1, 1, 0)")) {
                    row.setString(1, uuid.toString());
                    row.setBytes(2, new byte[]{9, 8, 7});
                    row.executeUpdate();
                }
                return null;
            });

            new MigrationManager(database, Logger.getLogger("SourceAdmin-LegacyStaffMigrationTest")).migrate();
            StaffModeRepository.Saved legacy = new StaffModeRepository(database).load(uuid).join().orElseThrow();

            assertArrayEquals(new byte[]{9, 8, 7}, legacy.data());
            assertEquals(null, legacy.armorData(), "Legacy recovery rows have no separate armor blob");
            assertEquals(null, legacy.extraData(), "Legacy recovery rows have no separate extra-slot blob");
            assertTrue(legacy.allowFlight());
            assertTrue(legacy.flying());
        } finally {
            database.close();
        }
    }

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
            Set<String> indexes = database.supplyBlocking(connection -> {
                Set<String> names = new java.util.HashSet<>();
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT name FROM sqlite_master WHERE type = 'index'");
                     ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        names.add(result.getString(1));
                    }
                }
                return names;
            });
            assertTrue(indexes.containsAll(Set.of(
                    "idx_reports_status_id", "idx_reports_target_name", "idx_reports_assigned_status_id",
                    "idx_helpop_status_priority_id", "idx_helpop_assigned_status_priority",
                    "idx_helpop_messages_unread", "idx_suggestions_status_id",
                    "idx_audit_actor_timeline", "idx_audit_target_timeline", "idx_audit_action_timeline"
            )), "Migration 7 must install the composite indexes used by staff queues and audit searches");
            assertTrue(tables.containsAll(Set.of(
                    "schema_version", "legacy_punishments", "staff_mode", "inventory_snapshots",
                    "reports", "helpop_tickets", "suggestions", "audit_logs"
            )), "All owned persistence tables and the legacy sanction archive must exist after migrations");
            int archivedPunishments = database.supplyBlocking(connection -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT COUNT(*) FROM legacy_punishments WHERE uuid = 'legacy-player' AND reason = 'legacy reason'");
                     ResultSet result = statement.executeQuery()) {
                    return result.next() ? result.getInt(1) : 0;
                }
            });
            assertEquals(1, archivedPunishments,
                    "Migration 6 must preserve historical sanctions when archiving the legacy table");
            assertFalse(tables.contains("punishments"),
                    "SourceAdmin must not retain an active native punishment table");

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

    @Test
    void newerDatabaseSchemaIsRejectedWithoutChangingItsVersion() throws Exception {
        DatabaseManager database = new DatabaseManager(tempDir.resolve("future-schema.db"), true,
                Logger.getLogger("SourceAdmin-FutureSchemaTest"));
        try {
            database.open();
            database.supplyBlocking(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.execute("CREATE TABLE schema_version (version INTEGER PRIMARY KEY, description TEXT NOT NULL, applied_at INTEGER NOT NULL)");
                    statement.execute("INSERT INTO schema_version(version, description, applied_at) VALUES(10, 'future schema', 1)");
                }
                return null;
            });

            MigrationManager migrations = new MigrationManager(database,
                    Logger.getLogger("SourceAdmin-FutureSchemaTest"));
            java.sql.SQLException failure = assertThrows(java.sql.SQLException.class, migrations::migrate);
            assertTrue(failure.getMessage().contains("newer than this SourceAdmin build supports"));

            int version = database.supplyBlocking(connection -> {
                try (var statement = connection.createStatement();
                     var result = statement.executeQuery("SELECT MAX(version) FROM schema_version")) {
                    return result.next() ? result.getInt(1) : 0;
                }
            });
            assertEquals(10, version, "A downgrade attempt must not rewrite or lower the stored schema version");
        } finally {
            database.close();
        }
    }
}
