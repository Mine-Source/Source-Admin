package com.sourceadmin.modules.community;

import com.sourceadmin.database.DatabaseManager;

import java.sql.Connection;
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

public final class ReportRepository {

    static int safeLimit(int requested) {
        return Math.max(1, Math.min(300, requested));
    }

    public enum Status { PENDING, IN_REVIEW, RESOLVED, REJECTED, DUPLICATE }

    public record Report(long id, UUID reporterUuid, String reporterName, UUID targetUuid, String targetName,
                         String reason, String description, Status status, UUID assignedUuid, String assignedName,
                         String world, boolean hasLocation, double x, double y, double z,
                         long createdAt, long updatedAt, String resolution) {
        public boolean open() {
            return status == Status.PENDING || status == Status.IN_REVIEW;
        }
    }

    public record Comment(long id, long reportId, String authorName, String text, long createdAt) {
    }

    /** Aggregate moderation workload; never exposes player content or ranks staff by punishment volume. */
    public record Metrics(long pending, long inReview, long resolved, long rejected,
                          long duplicate, long unassignedOpen, long averageResolutionMinutes) {
        public long open() { return pending + inReview; }
    }

    private static final String COLUMNS = "id, reporter_uuid, reporter_name, target_uuid, target_name, reason, description, "
            + "status, assigned_uuid, assigned_name, world, x, y, z, created_at, updated_at, resolution";

    private final DatabaseManager database;

    public ReportRepository(DatabaseManager database) {
        this.database = database;
    }

    private static Report read(ResultSet rs) throws SQLException {
        String assigned = rs.getString(9);
        String world = rs.getString(11);
        double x = rs.getDouble(12);
        boolean hasLocation = world != null && !rs.wasNull();
        return new Report(rs.getLong(1), UUID.fromString(rs.getString(2)), rs.getString(3),
                UUID.fromString(rs.getString(4)), rs.getString(5), rs.getString(6), rs.getString(7),
                Status.valueOf(rs.getString(8)), assigned == null ? null : UUID.fromString(assigned),
                rs.getString(10), world, hasLocation, x, rs.getDouble(13), rs.getDouble(14),
                rs.getLong(15), rs.getLong(16), rs.getString(17));
    }

    private static long insert(Connection conn, Report r) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO reports(reporter_uuid, reporter_name, target_uuid, target_name, reason, description, "
                        + "status, world, x, y, z, created_at, updated_at) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, r.reporterUuid().toString());
            ps.setString(2, r.reporterName());
            ps.setString(3, r.targetUuid().toString());
            ps.setString(4, r.targetName());
            ps.setString(5, r.reason());
            if (r.description() == null) {
                ps.setNull(6, Types.VARCHAR);
            } else {
                ps.setString(6, r.description());
            }
            ps.setString(7, Status.PENDING.name());
            if (r.hasLocation()) {
                ps.setString(8, r.world());
                ps.setDouble(9, r.x());
                ps.setDouble(10, r.y());
                ps.setDouble(11, r.z());
            } else {
                ps.setNull(8, Types.VARCHAR);
                ps.setNull(9, Types.REAL);
                ps.setNull(10, Types.REAL);
                ps.setNull(11, Types.REAL);
            }
            ps.setLong(12, r.createdAt());
            ps.setLong(13, r.createdAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Report insert did not return a generated ID");
                }
                return keys.getLong(1);
            }
        }
    }

    public CompletableFuture<Long> create(Report r) {
        return database.transaction(conn -> insert(conn, r));
    }

    /**
     * Checks the open-report quota and duplicate target inside the same transaction as insertion.
     * Returns -1 for quota reached and -2 for an existing open report against this target.
     */
    public CompletableFuture<Long> createIfEligible(Report report, int maxOpen, boolean detectDuplicates) {
        int safeLimit = Math.max(1, Math.min(50, maxOpen));
        return database.transaction(conn -> {
            try (PreparedStatement count = conn.prepareStatement(
                    "SELECT COUNT(*) FROM reports WHERE reporter_uuid = ? AND status IN ('PENDING','IN_REVIEW')")) {
                count.setString(1, report.reporterUuid().toString());
                try (ResultSet rs = count.executeQuery()) {
                    if (rs.next() && rs.getInt(1) >= safeLimit) {
                        return -1L;
                    }
                }
            }
            if (detectDuplicates) {
                try (PreparedStatement duplicate = conn.prepareStatement(
                        "SELECT 1 FROM reports WHERE reporter_uuid = ? AND target_uuid = ? "
                                + "AND status IN ('PENDING','IN_REVIEW') LIMIT 1")) {
                    duplicate.setString(1, report.reporterUuid().toString());
                    duplicate.setString(2, report.targetUuid().toString());
                    try (ResultSet rs = duplicate.executeQuery()) {
                        if (rs.next()) {
                            return -2L;
                        }
                    }
                }
            }
            return insert(conn, report);
        });
    }

    public CompletableFuture<Integer> countOpen(UUID reporter) {
        return database.supply(conn -> scalar(conn,
                "SELECT COUNT(*) FROM reports WHERE reporter_uuid = ? AND status IN ('PENDING','IN_REVIEW')", reporter.toString()));
    }

    public CompletableFuture<Boolean> hasOpenAgainst(UUID reporter, UUID target) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT 1 FROM reports WHERE reporter_uuid = ? AND target_uuid = ? AND status IN ('PENDING','IN_REVIEW') LIMIT 1")) {
                ps.setString(1, reporter.toString());
                ps.setString(2, target.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    public CompletableFuture<Integer> countByStatus(Status status) {
        return database.supply(conn -> scalar(conn, "SELECT COUNT(*) FROM reports WHERE status = ?", status.name()));
    }

    /** One bounded aggregate query for the live report workload dashboard. */
    public CompletableFuture<Metrics> metrics() {
        return database.supply(conn -> {
            String sql = "SELECT "
                    + "COALESCE(SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END), 0), "
                    + "COALESCE(SUM(CASE WHEN status = 'IN_REVIEW' THEN 1 ELSE 0 END), 0), "
                    + "COALESCE(SUM(CASE WHEN status = 'RESOLVED' THEN 1 ELSE 0 END), 0), "
                    + "COALESCE(SUM(CASE WHEN status = 'REJECTED' THEN 1 ELSE 0 END), 0), "
                    + "COALESCE(SUM(CASE WHEN status = 'DUPLICATE' THEN 1 ELSE 0 END), 0), "
                    + "COALESCE(SUM(CASE WHEN status IN ('PENDING','IN_REVIEW') AND assigned_uuid IS NULL THEN 1 ELSE 0 END), 0), "
                    + "COALESCE(AVG(CASE WHEN status IN ('RESOLVED','REJECTED','DUPLICATE') "
                    + "THEN MAX(0, updated_at - created_at) END), 0) FROM reports";
            try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return new Metrics(0, 0, 0, 0, 0, 0, 0);
                return new Metrics(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4),
                        rs.getLong(5), rs.getLong(6), rs.getLong(7) / 60_000L);
            }
        });
    }

    private static int scalar(Connection conn, String sql, String arg) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, arg);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** Newest first, bounded. Any filter may be null. */
    public CompletableFuture<List<Report>> search(Status status, UUID assigned, String targetName, int limit) {
        return database.supply(conn -> {
            StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM reports WHERE 1 = 1");
            List<String> args = new ArrayList<>();
            if (status != null) {
                sql.append(" AND status = ?");
                args.add(status.name());
            }
            if (assigned != null) {
                sql.append(" AND assigned_uuid = ?");
                args.add(assigned.toString());
            }
            if (targetName != null && !targetName.isBlank()) {
                sql.append(" AND target_name = ? COLLATE NOCASE");
                args.add(targetName);
            }
            sql.append(" ORDER BY id DESC LIMIT ?");
            List<Report> result = new ArrayList<>();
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

    public CompletableFuture<List<Report>> byReporter(UUID reporter, int limit) {
        return database.supply(conn -> {
            List<Report> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT " + COLUMNS + " FROM reports WHERE reporter_uuid = ? ORDER BY id DESC LIMIT ?")) {
                ps.setString(1, reporter.toString());
                ps.setInt(2, safeLimit(limit));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(read(rs));
                    }
                }
            }
            return result;
        });
    }

    public CompletableFuture<Optional<Report>> get(long id) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT " + COLUMNS + " FROM reports WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(read(rs));
                    }
                }
            }
            return Optional.<Report>empty();
        });
    }

    /** Claims an unassigned open report (or takes it over); the status becomes IN_REVIEW. */
    public CompletableFuture<Boolean> claim(long id, UUID moderator, String name) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE reports SET assigned_uuid = ?, assigned_name = ?, status = 'IN_REVIEW', updated_at = ? "
                            + "WHERE id = ? AND status IN ('PENDING','IN_REVIEW')")) {
                ps.setString(1, moderator.toString());
                ps.setString(2, name);
                ps.setLong(3, System.currentTimeMillis());
                ps.setLong(4, id);
                return ps.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<Boolean> setStatus(long id, Status status, String resolution) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE reports SET status = ?, resolution = ?, updated_at = ?, reporter_notified = 0 WHERE id = ?")) {
                ps.setString(1, status.name());
                if (resolution == null) {
                    ps.setNull(2, Types.VARCHAR);
                } else {
                    ps.setString(2, resolution);
                }
                ps.setLong(3, System.currentTimeMillis());
                ps.setLong(4, id);
                return ps.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<Void> addComment(long reportId, UUID author, String authorName, String text) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO report_comments(report_id, author_uuid, author_name, text, created_at) VALUES(?, ?, ?, ?, ?)")) {
                ps.setLong(1, reportId);
                if (author == null) {
                    ps.setNull(2, Types.VARCHAR);
                } else {
                    ps.setString(2, author.toString());
                }
                ps.setString(3, authorName);
                ps.setString(4, text);
                ps.setLong(5, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<List<Comment>> comments(long reportId, int limit) {
        return database.supply(conn -> {
            List<Comment> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, report_id, author_name, text, created_at FROM report_comments "
                            + "WHERE report_id = ? ORDER BY id DESC LIMIT ?")) {
                ps.setLong(1, reportId);
                ps.setInt(2, safeLimit(limit));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(new Comment(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getLong(5)));
                    }
                }
            }
            return result;
        });
    }

    /** Closed reports whose reporter has not been told yet. */
    public CompletableFuture<List<Report>> unnotified(UUID reporter) {
        return database.supply(conn -> {
            List<Report> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT " + COLUMNS + " FROM reports WHERE reporter_uuid = ? AND reporter_notified = 0 "
                            + "AND status IN ('RESOLVED','REJECTED','DUPLICATE') ORDER BY id LIMIT 20")) {
                ps.setString(1, reporter.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(read(rs));
                    }
                }
            }
            return result;
        });
    }

    public CompletableFuture<Void> markNotified(long id) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("UPDATE reports SET reporter_notified = 1 WHERE id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
            return null;
        });
    }
}
