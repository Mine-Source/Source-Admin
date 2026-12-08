package com.sourceadmin.modules.community;

import com.sourceadmin.database.DatabaseManager;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class SuggestionRepository {

    private static int safeLimit(int requested) {
        return Math.max(1, Math.min(300, requested));
    }

    public enum Status { PENDING, UNDER_REVIEW, APPROVED, REJECTED, PLANNED, IMPLEMENTED }

    public record Suggestion(long id, UUID authorUuid, String authorName, String category, String text,
                             Status status, String response, long createdAt, long updatedAt, int votes) {
    }

    public record Comment(long id, String authorName, String text, long createdAt) {
    }

    private static final String SELECT = "SELECT s.id, s.author_uuid, s.author_name, s.category, s.text, s.status, "
            + "s.response, s.created_at, s.updated_at, "
            + "(SELECT COUNT(*) FROM suggestion_votes v WHERE v.suggestion_id = s.id) FROM suggestions s ";

    private final DatabaseManager database;

    public SuggestionRepository(DatabaseManager database) {
        this.database = database;
    }

    private static Suggestion read(ResultSet rs) throws SQLException {
        return new Suggestion(rs.getLong(1), UUID.fromString(rs.getString(2)), rs.getString(3), rs.getString(4),
                rs.getString(5), Status.valueOf(rs.getString(6)), rs.getString(7), rs.getLong(8), rs.getLong(9),
                rs.getInt(10));
    }

    private static long insert(java.sql.Connection conn, UUID author, String name, String category,
                               String text, String normalized) throws SQLException {
        long now = System.currentTimeMillis();
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO suggestions(author_uuid, author_name, category, text, text_norm, status, created_at, updated_at) "
                        + "VALUES(?, ?, ?, ?, ?, 'PENDING', ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, author.toString());
            ps.setString(2, name);
            ps.setString(3, category);
            ps.setString(4, text);
            ps.setString(5, normalized);
            ps.setLong(6, now);
            ps.setLong(7, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Suggestion insert did not return a generated ID");
                }
                return keys.getLong(1);
            }
        }
    }

    public CompletableFuture<Long> create(UUID author, String name, String category, String text, String normalized) {
        return database.transaction(conn -> insert(conn, author, name, category, text, normalized));
    }

    /**
     * Checks the pending quota and normalized duplicate in the same transaction as insertion.
     * Returns -1 for quota reached and -2 for a duplicate suggestion.
     */
    public CompletableFuture<Long> createIfAllowed(UUID author, String name, String category, String text,
                                                    String normalized, int maxPending) {
        int safeLimit = Math.max(1, Math.min(50, maxPending));
        return database.transaction(conn -> {
            try (PreparedStatement count = conn.prepareStatement(
                    "SELECT COUNT(*) FROM suggestions WHERE author_uuid = ? AND status IN ('PENDING','UNDER_REVIEW')")) {
                count.setString(1, author.toString());
                try (ResultSet rs = count.executeQuery()) {
                    if (rs.next() && rs.getInt(1) >= safeLimit) {
                        return -1L;
                    }
                }
            }
            try (PreparedStatement duplicate = conn.prepareStatement(
                    "SELECT 1 FROM suggestions WHERE text_norm = ? LIMIT 1")) {
                duplicate.setString(1, normalized);
                try (ResultSet rs = duplicate.executeQuery()) {
                    if (rs.next()) {
                        return -2L;
                    }
                }
            }
            return insert(conn, author, name, category, text, normalized);
        });
    }

    public CompletableFuture<Boolean> existsNormalized(String normalized) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM suggestions WHERE text_norm = ? LIMIT 1")) {
                ps.setString(1, normalized);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    public CompletableFuture<Integer> countPending(UUID author) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM suggestions WHERE author_uuid = ? AND status IN ('PENDING','UNDER_REVIEW')")) {
                ps.setString(1, author.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    /** Newest first, bounded; filters may be null. */
    public CompletableFuture<List<Suggestion>> search(List<Status> statuses, UUID author, int limit) {
        return database.supply(conn -> {
            StringBuilder sql = new StringBuilder(SELECT + "WHERE 1 = 1");
            List<String> args = new ArrayList<>();
            if (statuses != null && !statuses.isEmpty()) {
                sql.append(" AND s.status IN (");
                for (int i = 0; i < statuses.size(); i++) {
                    sql.append(i == 0 ? "?" : ", ?");
                    args.add(statuses.get(i).name());
                }
                sql.append(")");
            }
            if (author != null) {
                sql.append(" AND s.author_uuid = ?");
                args.add(author.toString());
            }
            sql.append(" ORDER BY s.id DESC LIMIT ?");
            List<Suggestion> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                int index = 1;
                for (String arg : args) {
                    ps.setString(index++, arg);
                }
                ps.setInt(index, safeLimit(limit));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(read(rs));
                    }
                }
            }
            return result;
        });
    }

    public CompletableFuture<Optional<Suggestion>> get(long id) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(SELECT + "WHERE s.id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(read(rs));
                    }
                }
            }
            return Optional.<Suggestion>empty();
        });
    }

    /** One vote per player: the primary key (suggestion, voter) rejects duplicates. */
    public CompletableFuture<Boolean> vote(long id, UUID voter) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT OR IGNORE INTO suggestion_votes(suggestion_id, voter_uuid, created_at) VALUES(?, ?, ?)")) {
                ps.setLong(1, id);
                ps.setString(2, voter.toString());
                ps.setLong(3, System.currentTimeMillis());
                return ps.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<Boolean> setStatus(long id, Status status, String response) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE suggestions SET status = ?, response = COALESCE(?, response), updated_at = ?, author_notified = 0 "
                            + "WHERE id = ?")) {
                ps.setString(1, status.name());
                if (response == null) {
                    ps.setNull(2, Types.VARCHAR);
                } else {
                    ps.setString(2, response);
                }
                ps.setLong(3, System.currentTimeMillis());
                ps.setLong(4, id);
                return ps.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<Void> addComment(long id, UUID author, String name, String text) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO suggestion_comments(suggestion_id, author_uuid, author_name, text, created_at) VALUES(?, ?, ?, ?, ?)")) {
                ps.setLong(1, id);
                if (author == null) {
                    ps.setNull(2, Types.VARCHAR);
                } else {
                    ps.setString(2, author.toString());
                }
                ps.setString(3, name);
                ps.setString(4, text);
                ps.setLong(5, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<List<Comment>> comments(long id, int limit) {
        return database.supply(conn -> {
            List<Comment> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, author_name, text, created_at FROM suggestion_comments WHERE suggestion_id = ? "
                            + "ORDER BY id DESC LIMIT ?")) {
                ps.setLong(1, id);
                ps.setInt(2, safeLimit(limit));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(new Comment(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4)));
                    }
                }
            }
            return result;
        });
    }

    /** Suggestions of the author whose status changed since the author was last told; marks them as told. */
    public CompletableFuture<List<Suggestion>> claimUpdates(UUID author) {
        return database.transaction(conn -> {
            List<Suggestion> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(SELECT
                    + "WHERE s.author_uuid = ? AND s.author_notified = 0 AND s.status <> 'PENDING' ORDER BY s.id LIMIT 20")) {
                ps.setString(1, author.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(read(rs));
                    }
                }
            }
            if (!result.isEmpty()) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE suggestions SET author_notified = 1 WHERE author_uuid = ? AND author_notified = 0 AND status <> 'PENDING'")) {
                    ps.setString(1, author.toString());
                    ps.executeUpdate();
                }
            }
            return result;
        });
    }

    public CompletableFuture<Integer> countPendingTotal() {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM suggestions WHERE status = 'PENDING'");
                 ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        });
    }
}
