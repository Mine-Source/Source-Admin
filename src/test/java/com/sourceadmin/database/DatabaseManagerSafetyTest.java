package com.sourceadmin.database;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.concurrent.CompletionException;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DatabaseManagerSafetyTest {

    @TempDir
    Path tempDir;

    @Test
    void failedTransactionsRollbackAndAllWorkRunsOnTheDedicatedDatabaseThread() throws Exception {
        DatabaseManager database = new DatabaseManager(tempDir.resolve("safety.db"), true,
                Logger.getLogger("SourceAdmin-DatabaseSafetyTest"));
        try {
            database.open();
            database.supplyBlocking(connection -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        "CREATE TABLE safety_probe (id INTEGER PRIMARY KEY, value TEXT NOT NULL)")) {
                    statement.execute();
                }
                return null;
            });

            assertThrows(CompletionException.class, () -> database.transaction(connection -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO safety_probe(value) VALUES(?)")) {
                    statement.setString(1, "must-roll-back");
                    statement.executeUpdate();
                }
                throw new IllegalStateException("simulated transaction failure");
            }).join());

            int rows = database.supplyBlocking(connection -> {
                try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM safety_probe");
                     ResultSet result = statement.executeQuery()) {
                    return result.next() ? result.getInt(1) : -1;
                }
            });
            assertEquals(0, rows, "A failed transaction must not leave partial writes");
            assertEquals("SourceAdmin-Database", database.supply(
                    connection -> Thread.currentThread().getName()).join());
        } finally {
            database.close();
        }
    }

    @Test
    void closeIsIdempotentAndRejectsNewWork() throws Exception {
        DatabaseManager database = new DatabaseManager(tempDir.resolve("close.db"), true,
                Logger.getLogger("SourceAdmin-DatabaseSafetyTest"));
        database.open();

        database.close();
        database.close();

        assertThrows(CompletionException.class, () -> database.supply(connection -> 1).join());
    }
}
