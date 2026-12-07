package com.sourceadmin.database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * SQLite access. A single connection is used by a single dedicated thread, so every
 * operation is serialised and never touches the server main thread. Repositories receive
 * a {@link Connection} and know nothing about the engine beyond standard SQL, which keeps
 * a future MySQL/MariaDB implementation possible.
 */
public final class DatabaseManager implements AutoCloseable {

    private final Path file;
    private final boolean wal;
    private final Logger logger;
    private final ExecutorService executor;
    private volatile Connection connection;

    public DatabaseManager(Path file, boolean wal, Logger logger) {
        this.file = file;
        this.wal = wal;
        this.logger = logger;
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "SourceAdmin-Database");
            thread.setDaemon(true);
            return thread;
        });
    }

    public void open() throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException ex) {
            throw new SQLException("SQLite JDBC driver not found", ex);
        }
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException ex) {
            throw new SQLException("Could not create database folder", ex);
        }
        Connection opened = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement statement = opened.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
            if (wal) {
                statement.execute("PRAGMA journal_mode = WAL");
                statement.execute("PRAGMA synchronous = NORMAL");
            }
        }
        this.connection = opened;
    }

    /** Runs a database operation asynchronously on the database thread. */
    public <T> CompletableFuture<T> supply(SqlFunction<Connection, T> function) {
        CompletableFuture<T> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    Connection current = connection;
                    if (current == null) {
                        throw new IllegalStateException("Database is not open");
                    }
                    future.complete(function.apply(current));
                } catch (Throwable throwable) {
                    logger.log(Level.SEVERE, "Database operation failed", throwable);
                    future.completeExceptionally(throwable);
                }
            });
        } catch (RejectedExecutionException ex) {
            future.completeExceptionally(ex);
        }
        return future;
    }

    /** Like {@link #supply} but inside a transaction (commit on success, rollback on failure). */
    public <T> CompletableFuture<T> transaction(SqlFunction<Connection, T> function) {
        return supply(conn -> {
            boolean previous = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                T result = function.apply(conn);
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(previous);
            }
        });
    }

    /** Blocking variant for startup, shutdown and tests. Never call it from the main thread at runtime. */
    public <T> T supplyBlocking(SqlFunction<Connection, T> function) throws SQLException {
        try {
            return supply(function).get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new SQLException("Interrupted while waiting for the database", ex);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof SQLException sql) {
                throw sql;
            }
            throw new SQLException("Database operation failed", cause);
        }
    }

    /**
     * Writes a consistent copy of the database into the folder and keeps only the newest
     * {@code keep} backups. Timestamps in file names are UTC.
     */
    public Path backup(Path folder, int keep) throws SQLException, IOException {
        Files.createDirectories(folder);
        String stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
                .withZone(ZoneOffset.UTC).format(Instant.now());
        Path target = folder.resolve("sourceadmin-" + stamp + ".db");
        String sql = "VACUUM INTO '" + target.toAbsolutePath().toString().replace("'", "''") + "'";
        supplyBlocking(conn -> {
            try (Statement statement = conn.createStatement()) {
                statement.execute(sql);
            }
            return null;
        });

        try (Stream<Path> stream = Files.list(folder)) {
            List<Path> backups = stream
                    .filter(path -> {
                        String name = path.getFileName().toString();
                        return name.startsWith("sourceadmin-") && name.endsWith(".db");
                    })
                    .sorted(Comparator.comparing((Path path) -> path.getFileName().toString()).reversed())
                    .toList();
            for (int i = Math.max(keep, 1); i < backups.size(); i++) {
                Files.deleteIfExists(backups.get(i));
            }
        }
        return target;
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                logger.warning("Database tasks did not finish in time; forcing shutdown.");
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        Connection current = connection;
        if (current != null) {
            try {
                current.close();
            } catch (SQLException ex) {
                logger.log(Level.WARNING, "Error closing the database connection", ex);
            }
            connection = null;
        }
    }
}
