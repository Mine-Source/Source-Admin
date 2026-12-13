package com.sourceadmin.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.logging.Logger;

/**
 * Versioned schema migrations. Every migration runs in its own transaction and is recorded
 * in schema_version. Never edit an existing migration: add a new one.
 */
public final class MigrationManager {

    public record Migration(int version, String description, List<String> statements) {
    }

    private static final List<Migration> MIGRATIONS = List.of(
            new Migration(1, "Initial schema: players, preferences, audit logs", List.of(
                    "CREATE TABLE players ("
                            + "uuid TEXT PRIMARY KEY, "
                            + "name TEXT NOT NULL, "
                            + "first_seen INTEGER NOT NULL, "
                            + "last_seen INTEGER NOT NULL)",
                    "CREATE INDEX idx_players_name ON players(name COLLATE NOCASE)",
                    "CREATE TABLE player_preferences ("
                            + "uuid TEXT PRIMARY KEY, "
                            + "language TEXT, "
                            + "sounds_enabled INTEGER NOT NULL DEFAULT 1, "
                            + "updated_at INTEGER NOT NULL)",
                    "CREATE TABLE audit_logs ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "timestamp INTEGER NOT NULL, "
                            + "actor_uuid TEXT, "
                            + "actor_name TEXT NOT NULL, "
                            + "action TEXT NOT NULL, "
                            + "target_uuid TEXT, "
                            + "details TEXT)",
                    "CREATE INDEX idx_audit_timestamp ON audit_logs(timestamp)",
                    "CREATE INDEX idx_audit_actor ON audit_logs(actor_uuid)",
                    "CREATE INDEX idx_audit_target ON audit_logs(target_uuid)",
                    "CREATE INDEX idx_audit_action ON audit_logs(action)"
            )),
            new Migration(2, "Punishments, player notes, inventory snapshots, staff mode", List.of(
                    "CREATE TABLE punishments ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "uuid TEXT NOT NULL, name TEXT NOT NULL, "
                            + "type TEXT NOT NULL, reason TEXT NOT NULL, "
                            + "actor_uuid TEXT, actor_name TEXT NOT NULL, "
                            + "created_at INTEGER NOT NULL, expires_at INTEGER, "
                            + "active INTEGER NOT NULL DEFAULT 1, "
                            + "revoked_at INTEGER, revoked_by TEXT, revoke_reason TEXT)",
                    "CREATE INDEX idx_punish_uuid ON punishments(uuid, type, active)",
                    "CREATE INDEX idx_punish_created ON punishments(created_at)",
                    "CREATE TABLE player_notes ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "uuid TEXT NOT NULL, text TEXT NOT NULL, "
                            + "author_uuid TEXT, author_name TEXT NOT NULL, "
                            + "created_at INTEGER NOT NULL, edited_at INTEGER, edited_by TEXT)",
                    "CREATE INDEX idx_notes_uuid ON player_notes(uuid)",
                    "CREATE TABLE inventory_snapshots ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "uuid TEXT NOT NULL, kind TEXT NOT NULL, "
                            + "created_at INTEGER NOT NULL, created_by TEXT NOT NULL, "
                            + "data BLOB NOT NULL, restored_at INTEGER)",
                    "CREATE INDEX idx_snapshots_uuid ON inventory_snapshots(uuid, created_at)",
                    "CREATE TABLE staff_mode ("
                            + "uuid TEXT PRIMARY KEY, data BLOB NOT NULL, gamemode TEXT NOT NULL, "
                            + "world TEXT NOT NULL, x REAL NOT NULL, y REAL NOT NULL, z REAL NOT NULL, "
                            + "yaw REAL NOT NULL, pitch REAL NOT NULL, allow_flight INTEGER NOT NULL, "
                            + "created_at INTEGER NOT NULL)"
            )),
            new Migration(3, "Community: reports, HelpOP, suggestions", List.of(
                    "CREATE TABLE reports ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "reporter_uuid TEXT NOT NULL, reporter_name TEXT NOT NULL, "
                            + "target_uuid TEXT NOT NULL, target_name TEXT NOT NULL, "
                            + "reason TEXT NOT NULL, description TEXT, status TEXT NOT NULL, "
                            + "assigned_uuid TEXT, assigned_name TEXT, "
                            + "world TEXT, x REAL, y REAL, z REAL, "
                            + "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, "
                            + "resolution TEXT, reporter_notified INTEGER NOT NULL DEFAULT 0)",
                    "CREATE INDEX idx_reports_status ON reports(status, created_at)",
                    "CREATE INDEX idx_reports_reporter ON reports(reporter_uuid)",
                    "CREATE INDEX idx_reports_target ON reports(target_uuid)",
                    "CREATE TABLE report_comments ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "report_id INTEGER NOT NULL REFERENCES reports(id) ON DELETE CASCADE, "
                            + "author_uuid TEXT, author_name TEXT NOT NULL, text TEXT NOT NULL, "
                            + "created_at INTEGER NOT NULL)",
                    "CREATE INDEX idx_report_comments ON report_comments(report_id)",
                    "CREATE TABLE helpop_tickets ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "player_uuid TEXT NOT NULL, player_name TEXT NOT NULL, "
                            + "category TEXT NOT NULL, subject TEXT NOT NULL, priority TEXT NOT NULL, "
                            + "status TEXT NOT NULL, assigned_uuid TEXT, assigned_name TEXT, "
                            + "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)",
                    "CREATE INDEX idx_helpop_status ON helpop_tickets(status, created_at)",
                    "CREATE INDEX idx_helpop_player ON helpop_tickets(player_uuid)",
                    "CREATE TABLE helpop_messages ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "ticket_id INTEGER NOT NULL REFERENCES helpop_tickets(id) ON DELETE CASCADE, "
                            + "author_uuid TEXT, author_name TEXT NOT NULL, staff INTEGER NOT NULL, "
                            + "text TEXT NOT NULL, created_at INTEGER NOT NULL, "
                            + "player_notified INTEGER NOT NULL DEFAULT 1)",
                    "CREATE INDEX idx_helpop_messages ON helpop_messages(ticket_id)",
                    "CREATE TABLE suggestions ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "author_uuid TEXT NOT NULL, author_name TEXT NOT NULL, "
                            + "category TEXT NOT NULL, text TEXT NOT NULL, text_norm TEXT NOT NULL, "
                            + "status TEXT NOT NULL, response TEXT, "
                            + "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, "
                            + "author_notified INTEGER NOT NULL DEFAULT 1)",
                    "CREATE INDEX idx_suggestions_status ON suggestions(status, created_at)",
                    "CREATE INDEX idx_suggestions_author ON suggestions(author_uuid)",
                    "CREATE INDEX idx_suggestions_norm ON suggestions(text_norm)",
                    "CREATE TABLE suggestion_votes ("
                            + "suggestion_id INTEGER NOT NULL REFERENCES suggestions(id) ON DELETE CASCADE, "
                            + "voter_uuid TEXT NOT NULL, created_at INTEGER NOT NULL, "
                            + "PRIMARY KEY (suggestion_id, voter_uuid))",
                    "CREATE TABLE suggestion_comments ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "suggestion_id INTEGER NOT NULL REFERENCES suggestions(id) ON DELETE CASCADE, "
                            + "author_uuid TEXT, author_name TEXT NOT NULL, text TEXT NOT NULL, "
                            + "created_at INTEGER NOT NULL)",
                    "CREATE INDEX idx_suggestion_comments ON suggestion_comments(suggestion_id)"
            )),
            new Migration(4, "Staff mode recovery preserves flight and vanish state", List.of(
                    "ALTER TABLE staff_mode ADD COLUMN flying INTEGER NOT NULL DEFAULT 0",
                    "ALTER TABLE staff_mode ADD COLUMN vanished_before INTEGER NOT NULL DEFAULT 0"
            )),
            new Migration(5, "Staff mode recovery preserves armor and extra inventory slots", List.of(
                    "ALTER TABLE staff_mode ADD COLUMN armor_data BLOB",
                    "ALTER TABLE staff_mode ADD COLUMN extra_data BLOB"
            )),
            new Migration(6, "Archive legacy native punishment records; specialist providers own sanctions", List.of(
                    "ALTER TABLE punishments RENAME TO legacy_punishments"
            )),
            new Migration(7, "Composite indexes for staff queues, case timelines and audit searches", List.of(
                    "CREATE INDEX idx_reports_status_id ON reports(status, id DESC)",
                    "CREATE INDEX idx_reports_target_name ON reports(target_name COLLATE NOCASE, id DESC)",
                    "CREATE INDEX idx_reports_assigned_status_id ON reports(assigned_uuid, status, id DESC)",
                    "CREATE INDEX idx_reports_reporter_status_target ON reports(reporter_uuid, status, target_uuid)",
                    "CREATE INDEX idx_report_comments_timeline ON report_comments(report_id, id DESC)",
                    "CREATE INDEX idx_helpop_status_priority_id ON helpop_tickets(status, priority, id DESC)",
                    "CREATE INDEX idx_helpop_assigned_status_priority ON helpop_tickets(assigned_uuid, status, priority, id DESC)",
                    "CREATE INDEX idx_helpop_player_status ON helpop_tickets(player_uuid, status, id DESC)",
                    "CREATE INDEX idx_helpop_messages_timeline ON helpop_messages(ticket_id, id DESC)",
                    "CREATE INDEX idx_helpop_messages_unread ON helpop_messages(player_notified, staff, ticket_id)",
                    "CREATE INDEX idx_suggestions_status_id ON suggestions(status, id DESC)",
                    "CREATE INDEX idx_suggestions_author_status ON suggestions(author_uuid, status, id DESC)",
                    "CREATE INDEX idx_suggestion_comments_timeline ON suggestion_comments(suggestion_id, id DESC)",
                    "CREATE INDEX idx_audit_actor_timeline ON audit_logs(actor_uuid, id DESC)",
                    "CREATE INDEX idx_audit_target_timeline ON audit_logs(target_uuid, id DESC)",
                    "CREATE INDEX idx_audit_action_timeline ON audit_logs(action, id DESC)",
                    "CREATE INDEX idx_audit_timestamp_timeline ON audit_logs(timestamp DESC, id DESC)"
            )),
            new Migration(8, "Moderation cases with linked reports and private investigation timeline", List.of(
                    "CREATE TABLE moderation_cases ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, target_uuid TEXT NOT NULL, target_name TEXT NOT NULL, "
                            + "title TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'OPEN', "
                            + "assigned_uuid TEXT, assigned_name TEXT, created_by_uuid TEXT, created_by_name TEXT NOT NULL, "
                            + "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, resolution TEXT)",
                    "CREATE INDEX idx_moderation_cases_status ON moderation_cases(status, id DESC)",
                    "CREATE INDEX idx_moderation_cases_target ON moderation_cases(target_uuid, id DESC)",
                    "CREATE INDEX idx_moderation_cases_assigned ON moderation_cases(assigned_uuid, status, id DESC)",
                    "CREATE TABLE moderation_case_reports ("
                            + "case_id INTEGER NOT NULL REFERENCES moderation_cases(id) ON DELETE CASCADE, "
                            + "report_id INTEGER NOT NULL UNIQUE REFERENCES reports(id) ON DELETE CASCADE, "
                            + "linked_at INTEGER NOT NULL, linked_by_uuid TEXT, linked_by_name TEXT NOT NULL, "
                            + "PRIMARY KEY(case_id, report_id))",
                    "CREATE INDEX idx_case_reports_case ON moderation_case_reports(case_id, linked_at DESC)",
                    "CREATE TABLE moderation_case_comments ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, case_id INTEGER NOT NULL "
                            + "REFERENCES moderation_cases(id) ON DELETE CASCADE, author_uuid TEXT, "
                            + "author_name TEXT NOT NULL, text TEXT NOT NULL, created_at INTEGER NOT NULL)",
                    "CREATE INDEX idx_case_comments_timeline ON moderation_case_comments(case_id, id DESC)"
            )),
            new Migration(9, "External screenshot and evidence links for moderation cases", List.of(
                    "CREATE TABLE moderation_case_attachments ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, case_id INTEGER NOT NULL "
                            + "REFERENCES moderation_cases(id) ON DELETE CASCADE, author_uuid TEXT, "
                            + "author_name TEXT NOT NULL, label TEXT NOT NULL, url TEXT NOT NULL, created_at INTEGER NOT NULL)",
                    "CREATE INDEX idx_case_attachments_timeline ON moderation_case_attachments(case_id, id DESC)"
            ))
    );

    private final DatabaseManager database;
    private final Logger logger;

    public MigrationManager(DatabaseManager database, Logger logger) {
        this.database = database;
        this.logger = logger;
    }

    public static int latestVersion() {
        return MIGRATIONS.get(MIGRATIONS.size() - 1).version();
    }

    public void migrate() throws SQLException {
        database.supplyBlocking(conn -> {
            applyAll(conn);
            return null;
        });
    }

    private void applyAll(Connection conn) throws SQLException {
        try (Statement statement = conn.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS schema_version ("
                    + "version INTEGER PRIMARY KEY, description TEXT NOT NULL, applied_at INTEGER NOT NULL)");
        }
        int current;
        try (Statement statement = conn.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_version")) {
            current = rs.next() ? rs.getInt(1) : 0;
        }
        int latestSupported = latestVersion();
        if (current > latestSupported) {
            throw new SQLException("Database schema version " + current
                    + " is newer than this SourceAdmin build supports (latest " + latestSupported
                    + "). Refusing to start with an older plugin to protect existing data.");
        }
        for (Migration migration : MIGRATIONS) {
            if (migration.version() <= current) {
                continue;
            }
            logger.info("Applying database migration " + migration.version() + ": " + migration.description());
            boolean previous = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (Statement statement = conn.createStatement()) {
                    for (String sql : migration.statements()) {
                        statement.execute(sql);
                    }
                }
                try (PreparedStatement insert = conn.prepareStatement(
                        "INSERT INTO schema_version(version, description, applied_at) VALUES(?, ?, ?)")) {
                    insert.setInt(1, migration.version());
                    insert.setString(2, migration.description());
                    insert.setLong(3, System.currentTimeMillis());
                    insert.executeUpdate();
                }
                conn.commit();
            } catch (SQLException | RuntimeException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(previous);
            }
        }
    }
}
