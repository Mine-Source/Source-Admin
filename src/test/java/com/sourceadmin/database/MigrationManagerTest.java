package com.sourceadmin.database;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Set;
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
                    "reports", "helpop_requests", "suggestions", "audit_log"
            )), "All core persistence tables must exist after migrations");
        } finally {
            database.close();
        }
    }
}
