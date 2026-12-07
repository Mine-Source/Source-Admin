package com.sourceadmin.modules.player;

import com.sourceadmin.database.DatabaseManager;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class NoteRepository {

    public record Note(long id, UUID uuid, String text, String authorName, long createdAt, Long editedAt, String editedBy) {
    }

    private final DatabaseManager database;

    public NoteRepository(DatabaseManager database) {
        this.database = database;
    }

    public CompletableFuture<Void> add(UUID uuid, String text, UUID authorUuid, String authorName) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO player_notes(uuid, text, author_uuid, author_name, created_at) VALUES(?, ?, ?, ?, ?)")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, text);
                if (authorUuid == null) {
                    ps.setNull(3, Types.VARCHAR);
                } else {
                    ps.setString(3, authorUuid.toString());
                }
                ps.setString(4, authorName);
                ps.setLong(5, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<Boolean> edit(long id, String text, String editor) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE player_notes SET text = ?, edited_at = ?, edited_by = ? WHERE id = ?")) {
                ps.setString(1, text);
                ps.setLong(2, System.currentTimeMillis());
                ps.setString(3, editor);
                ps.setLong(4, id);
                return ps.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<Boolean> delete(long id) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM player_notes WHERE id = ?")) {
                ps.setLong(1, id);
                return ps.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<List<Note>> list(UUID uuid, int limit) {
        return database.supply(conn -> {
            List<Note> notes = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, text, author_name, created_at, edited_at, edited_by FROM player_notes "
                            + "WHERE uuid = ? ORDER BY id DESC LIMIT ?")) {
                ps.setString(1, uuid.toString());
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        notes.add(read(uuid, rs));
                    }
                }
            }
            return notes;
        });
    }

    private static Note read(UUID uuid, ResultSet rs) throws SQLException {
        long edited = rs.getLong(5);
        Long editedAt = rs.wasNull() ? null : edited;
        return new Note(rs.getLong(1), uuid, rs.getString(2), rs.getString(3), rs.getLong(4), editedAt, rs.getString(6));
    }
}
