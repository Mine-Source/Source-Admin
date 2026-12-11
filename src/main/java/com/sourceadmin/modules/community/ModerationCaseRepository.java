package com.sourceadmin.modules.community;

import com.sourceadmin.database.DatabaseManager;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Persistent moderation cases. Reports remain immutable evidence and are linked, never copied. */
public final class ModerationCaseRepository {
    public enum Status { OPEN, IN_REVIEW, RESOLVED, CLOSED }
    public record Case(long id, UUID targetUuid, String targetName, String title, Status status,
                       UUID assignedUuid, String assignedName, String createdByName,
                       long createdAt, long updatedAt, String resolution, int reportCount) {}
    public record Comment(long id, long caseId, String authorName, String text, long createdAt) {}
    public record Attachment(long id, long caseId, String authorName, String label, String url, long createdAt) {}

    private static final String SELECT = """
            SELECT c.id, c.target_uuid, c.target_name, c.title, c.status, c.assigned_uuid,
                   c.assigned_name, c.created_by_name, c.created_at, c.updated_at, c.resolution,
                   (SELECT COUNT(*) FROM moderation_case_reports cr WHERE cr.case_id = c.id)
            FROM moderation_cases c
            """;
    private final DatabaseManager database;

    public ModerationCaseRepository(DatabaseManager database) { this.database = database; }

    private static Case read(ResultSet rs) throws java.sql.SQLException {
        String assigned = rs.getString(6);
        return new Case(rs.getLong(1), UUID.fromString(rs.getString(2)), rs.getString(3),
                rs.getString(4), Status.valueOf(rs.getString(5)),
                assigned == null ? null : UUID.fromString(assigned), rs.getString(7),
                rs.getString(8), rs.getLong(9), rs.getLong(10), rs.getString(11), rs.getInt(12));
    }

    /** Creates one case for a report, or returns the case that already owns that report. */
    public CompletableFuture<Long> createFromReport(long reportId, UUID actor, String actorName, String title) {
        String cleanTitle = title == null ? "" : title.trim();
        if (cleanTitle.isBlank() || cleanTitle.length() > 100)
            return CompletableFuture.failedFuture(new IllegalArgumentException("Case title must contain 1–100 characters"));
        return database.transaction(conn -> {
            try (PreparedStatement existing = conn.prepareStatement(
                    "SELECT case_id FROM moderation_case_reports WHERE report_id = ?")) {
                existing.setLong(1, reportId);
                try (ResultSet rs = existing.executeQuery()) { if (rs.next()) return rs.getLong(1); }
            }
            String targetUuid;
            String targetName;
            try (PreparedStatement report = conn.prepareStatement(
                    "SELECT target_uuid, target_name FROM reports WHERE id = ?")) {
                report.setLong(1, reportId);
                try (ResultSet rs = report.executeQuery()) {
                    if (!rs.next()) throw new IllegalArgumentException("Report does not exist");
                    targetUuid = rs.getString(1);
                    targetName = rs.getString(2);
                }
            }
            long now = System.currentTimeMillis();
            long caseId;
            try (PreparedStatement insert = conn.prepareStatement(
                    "INSERT INTO moderation_cases(target_uuid, target_name, title, status, created_by_uuid, created_by_name, created_at, updated_at) " +
                            "VALUES(?, ?, ?, 'OPEN', ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                insert.setString(1, targetUuid);
                insert.setString(2, targetName);
                insert.setString(3, cleanTitle);
                if (actor == null) insert.setNull(4, Types.VARCHAR); else insert.setString(4, actor.toString());
                insert.setString(5, actorName == null ? "Console" : actorName);
                insert.setLong(6, now);
                insert.setLong(7, now);
                insert.executeUpdate();
                try (ResultSet keys = insert.getGeneratedKeys()) {
                    if (!keys.next()) throw new IllegalStateException("Moderation case insert returned no id");
                    caseId = keys.getLong(1);
                }
            }
            try (PreparedStatement link = conn.prepareStatement(
                    "INSERT INTO moderation_case_reports(case_id, report_id, linked_at, linked_by_uuid, linked_by_name) VALUES(?, ?, ?, ?, ?)")) {
                link.setLong(1, caseId);
                link.setLong(2, reportId);
                link.setLong(3, now);
                if (actor == null) link.setNull(4, Types.VARCHAR); else link.setString(4, actor.toString());
                link.setString(5, actorName == null ? "Console" : actorName);
                link.executeUpdate();
            }
            return caseId;
        });
    }

    /** Links another report to an existing case only when both refer to the same target. */
    public CompletableFuture<Boolean> linkReport(long caseId, long reportId, UUID actor, String actorName) {
        return database.transaction(conn -> {
            String caseTarget;
            String reportTarget;
            try (PreparedStatement ps = conn.prepareStatement("SELECT target_uuid FROM moderation_cases WHERE id = ?")) {
                ps.setLong(1, caseId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return false;
                    caseTarget = rs.getString(1);
                }
            }
            try (PreparedStatement ps = conn.prepareStatement("SELECT target_uuid FROM reports WHERE id = ?")) {
                ps.setLong(1, reportId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return false;
                    reportTarget = rs.getString(1);
                }
            }
            if (!caseTarget.equals(reportTarget)) return false;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT OR IGNORE INTO moderation_case_reports(case_id, report_id, linked_at, linked_by_uuid, linked_by_name) VALUES(?, ?, ?, ?, ?)")) {
                ps.setLong(1, caseId);
                ps.setLong(2, reportId);
                ps.setLong(3, System.currentTimeMillis());
                if (actor == null) ps.setNull(4, Types.VARCHAR); else ps.setString(4, actor.toString());
                ps.setString(5, actorName == null ? "Console" : actorName);
                boolean linked = ps.executeUpdate() == 1;
                if (linked) {
                    try (PreparedStatement touch = conn.prepareStatement(
                            "UPDATE moderation_cases SET updated_at = ? WHERE id = ?")) {
                        touch.setLong(1, System.currentTimeMillis());
                        touch.setLong(2, caseId);
                        touch.executeUpdate();
                    }
                }
                return linked;
            }
        });
    }

    public CompletableFuture<List<Case>> search(Status status, int requestedLimit) {
        int limit = Math.max(1, Math.min(200, requestedLimit));
        return database.supply(conn -> {
            String sql = SELECT + (status == null ? "" : " WHERE c.status = ?") + " ORDER BY c.updated_at DESC, c.id DESC LIMIT ?";
            List<Case> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                int index = 1;
                if (status != null) ps.setString(index++, status.name());
                ps.setInt(index, limit);
                try (ResultSet rs = ps.executeQuery()) { while (rs.next()) result.add(read(rs)); }
            }
            return List.copyOf(result);
        });
    }

    public CompletableFuture<Optional<Case>> get(long id) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(SELECT + " WHERE c.id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) { return rs.next() ? Optional.of(read(rs)) : Optional.empty(); }
            }
        });
    }

    public CompletableFuture<List<Long>> linkedReports(long caseId) {
        return database.supply(conn -> {
            List<Long> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT report_id FROM moderation_case_reports WHERE case_id = ? ORDER BY linked_at, report_id")) {
                ps.setLong(1, caseId);
                try (ResultSet rs = ps.executeQuery()) { while (rs.next()) result.add(rs.getLong(1)); }
            }
            return List.copyOf(result);
        });
    }

    /** Atomic claim: only an open case can be claimed or taken over. */
    public CompletableFuture<Boolean> assign(long id, UUID moderator, String name) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE moderation_cases SET assigned_uuid = ?, assigned_name = ?, status = 'IN_REVIEW', updated_at = ? " +
                            "WHERE id = ? AND status IN ('OPEN','IN_REVIEW')")) {
                ps.setString(1, moderator.toString());
                ps.setString(2, name);
                ps.setLong(3, System.currentTimeMillis());
                ps.setLong(4, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    public CompletableFuture<Boolean> setStatus(long id, Status status, String resolution) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE moderation_cases SET status = ?, resolution = ?, updated_at = ? WHERE id = ?")) {
                ps.setString(1, status.name());
                String clean = resolution == null ? "" : resolution.trim();
                if (clean.isBlank()) ps.setNull(2, Types.VARCHAR);
                else ps.setString(2, clean.substring(0, Math.min(1000, clean.length())));
                ps.setLong(3, System.currentTimeMillis());
                ps.setLong(4, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    public CompletableFuture<Void> addComment(long caseId, UUID author, String authorName, String text) {
        String clean = text == null ? "" : text.trim();
        if (clean.isBlank() || clean.length() > 2000)
            return CompletableFuture.failedFuture(new IllegalArgumentException("Case note must contain 1–2000 characters"));
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO moderation_case_comments(case_id, author_uuid, author_name, text, created_at) " +
                            "SELECT ?, ?, ?, ?, ? WHERE EXISTS(SELECT 1 FROM moderation_cases WHERE id = ?)")) {
                ps.setLong(1, caseId);
                if (author == null) ps.setNull(2, Types.VARCHAR); else ps.setString(2, author.toString());
                ps.setString(3, authorName == null ? "Console" : authorName);
                ps.setString(4, clean);
                ps.setLong(5, System.currentTimeMillis());
                ps.setLong(6, caseId);
                if (ps.executeUpdate() != 1) throw new IllegalArgumentException("Moderation case does not exist");
            }
            return null;
        });
    }

    public CompletableFuture<List<Comment>> comments(long caseId, int requestedLimit) {
        int limit = Math.max(1, Math.min(100, requestedLimit));
        return database.supply(conn -> {
            List<Comment> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, case_id, author_name, text, created_at FROM moderation_case_comments WHERE case_id = ? ORDER BY id DESC LIMIT ?")) {
                ps.setLong(1, caseId);
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) result.add(new Comment(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getLong(5)));
                }
            }
            return List.copyOf(result);
        });
    }
    /** Stores a reference to externally hosted evidence; the server never attempts to fetch the URL. */
    public CompletableFuture<Void> addAttachment(long caseId, UUID author, String authorName, String label, String url) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO moderation_case_attachments(case_id, author_uuid, author_name, label, url, created_at) " +
                            "SELECT ?, ?, ?, ?, ?, ? WHERE EXISTS(SELECT 1 FROM moderation_cases WHERE id = ?)")) {
                ps.setLong(1, caseId);
                if (author == null) ps.setNull(2, Types.VARCHAR); else ps.setString(2, author.toString());
                ps.setString(3, authorName == null ? "Console" : authorName);
                ps.setString(4, label);
                ps.setString(5, url);
                ps.setLong(6, System.currentTimeMillis());
                ps.setLong(7, caseId);
                if (ps.executeUpdate() != 1) throw new IllegalArgumentException("Moderation case does not exist");
            }
            return null;
        });
    }

    public CompletableFuture<List<Attachment>> attachments(long caseId, int requestedLimit) {
        int limit = Math.max(1, Math.min(50, requestedLimit));
        return database.supply(conn -> {
            List<Attachment> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, case_id, author_name, label, url, created_at FROM moderation_case_attachments " +
                            "WHERE case_id = ? ORDER BY id DESC LIMIT ?")) {
                ps.setLong(1, caseId);
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) result.add(new Attachment(rs.getLong(1), rs.getLong(2), rs.getString(3),
                            rs.getString(4), rs.getString(5), rs.getLong(6)));
                }
            }
            return List.copyOf(result);
        });
    }

}
