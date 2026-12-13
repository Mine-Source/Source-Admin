package com.sourceadmin.database;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseBackupRestoreTest {
    @TempDir Path tempDir;

    @Test
    void backupIsConsistentRestorableAndRetentionKeepsNewestFiles() throws Exception {
        Path liveFile = tempDir.resolve("sourceadmin.db");
        Path backupDir = tempDir.resolve("backups");
        DatabaseManager live = new DatabaseManager(liveFile, true, Logger.getLogger("SourceAdmin-BackupTest"));
        Path backup;
        try {
            live.open();
            new MigrationManager(live, Logger.getLogger("SourceAdmin-BackupTest")).migrate();
            live.supplyBlocking(connection -> {
                try (Statement statement = connection.createStatement()) {
                    statement.executeUpdate("INSERT INTO players(uuid,name,first_seen,last_seen) VALUES('player-1','BackupProbe',1,2)");
                    statement.executeUpdate("INSERT INTO audit_logs(timestamp,actor_name,action,details) VALUES(3,'BackupProbe','BACKUP_TEST','durable-row')");
                }
                return null;
            });
            backup = live.backup(backupDir, 2);
            assertTrue(Files.size(backup) > 0);
        } finally {
            live.close();
        }

        try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite:" + backup)) {
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery("PRAGMA integrity_check")) {
                assertTrue(result.next());
                assertEquals("ok", result.getString(1));
            }
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery("SELECT name FROM players WHERE uuid='player-1'")) {
                assertTrue(result.next(), "backup must include committed player data");
                assertEquals("BackupProbe", result.getString(1));
            }
        }

        Path restoredFile = tempDir.resolve("restored/sourceadmin.db");
        Files.createDirectories(restoredFile.getParent());
        Files.copy(backup, restoredFile);
        DatabaseManager restored = new DatabaseManager(restoredFile, true, Logger.getLogger("SourceAdmin-RestoreTest"));
        try {
            restored.open();
            new MigrationManager(restored, Logger.getLogger("SourceAdmin-RestoreTest")).migrate();
            long rows = restored.supplyBlocking(connection -> {
                try (Statement statement = connection.createStatement();
                     ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM audit_logs WHERE details='durable-row'")) {
                    assertTrue(result.next());
                    return result.getLong(1);
                }
            });
            assertEquals(1L, rows, "restored database must preserve audit data");
            assertTrue(restored.healthCheck().get(), "restored database must pass the live health probe");
        } finally {
            restored.close();
        }

        DatabaseManager retention = new DatabaseManager(tempDir.resolve("retention.db"), true,
                Logger.getLogger("SourceAdmin-BackupRetentionTest"));
        try {
            retention.open();
            Path first = retention.backup(backupDir, 2);
            Thread.sleep(5);
            Path second = retention.backup(backupDir, 2);
            Thread.sleep(5);
            Path third = retention.backup(backupDir, 2);
            assertNotEquals(first, second);
            assertNotEquals(second, third);
            try (var files = Files.list(backupDir)) {
                assertEquals(2L, files.filter(path -> path.getFileName().toString().startsWith("sourceadmin-")
                        && path.getFileName().toString().endsWith(".db")).count(),
                        "retention must keep only the configured newest backups");
            }
            assertTrue(Files.exists(third));
            assertTrue(Files.exists(second));
        } finally {
            retention.close();
        }
    }
}
