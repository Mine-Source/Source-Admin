package com.sourceadmin.modules.community;

import com.sourceadmin.database.DatabaseManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class HelpopRepository {

    private static int safeLimit(int requested) {
        return Math.max(1, Math.min(300, requested));
    }

    public enum Status { PENDING, CLAIMED, IN_PROGRESS, RESOLVED, CLOSED }

    public enum Priority { LOW, NORMAL, HIGH, URGENT }

    public record Ticket(long id, UUID playerUuid, String playerName, String category, String subject,
                         Priority priority, Status status, UUID assignedUuid, String assignedName,
                         long createdAt, long updatedAt) {
        public boolean open() {
            return status == Status.PENDING || status == Status.CLAIMED || status == Status.IN_PROGRESS;
        }
    }

    public record Message(long id, long ticketId, String authorName, boolean staff, String text, long createdAt) {
    }

    private static final String COLUMNS = "id, player_uuid, player_name, category, subject, priority, status, "
            + "assigned_uuid, assigned_name, created_at, updated_at";

    private final DatabaseManager database;

    public HelpopRepository(DatabaseManager database) {
        this.database = database;
    }

    private static Ticket read(ResultSet rs) throws SQLException {
        String assigned = rs.getString(8);
        return new Ticket(rs.getLong(1), UUID.fromString(rs.getString(2)), rs.getString(3), rs.getString(4),
                rs.getString(5), Priority.valueOf(rs.getString(6)), Status.valueOf(rs.getString(7)),
                assigned == null ? null : UUID.fromString(assigned), rs.getString(9), rs.getLong(10), rs.getLong(11));
    }

    /**
     * Enforces the per-player open-ticket limit in the same transaction as the insert.
     * Counting in the service before creating allowed two concurrent submissions to exceed the limit.
     */
    public CompletableFuture<Optional<Long>> createIfBelowLimit(UUID player, String name, String category,
                                                                  Priority priority, String text, int maxOpen) {
        int safeLimit = Math.max(1, Math.min(20, maxOpen));
        return database.transaction(conn -> {
            try (PreparedStatement count = conn.prepareStatement(
                    "SELECT COUNT(*) FROM helpop_tickets WHERE player_uuid = ? "
                            + "AND status IN ('PENDING','CLAIMED','IN_PROGRESS')")) {
                count.setString(1, player.toString());
                try (ResultSet rs = count.executeQuery()) {
                    if (rs.next() && rs.getInt(1) >= safeLimit) {
                        return Optional.empty();
                    }
                }
            }

            long now = System.currentTimeMillis();
            long id;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO helpop_tickets(player_uuid, player_name, category, subject, priority, status, created_at, updated_at) "
                            + "VALUES(?, ?, ?, ?, ?, 'PENDING', ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, player.toString());
                ps.setString(2, name);
                ps.setString(3, category);
                ps.setString(4, text.length() > 60 ? text.substring(0, 60) : text);
                ps.setString(5, priority.name());
                ps.setLong(6, now);
                ps.setLong(7, now);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("HelpOP ticket insert did not return a generated ID");
                    }
                    id = keys.getLong(1);
                }
            }
            insertMessage(conn, id, player, name, false, text, true);
            return Optional.of(id);
        });
    }

    private static void insertMessage(Connection conn, long ticketId, UUID author, String name, boolean staff,
                                      String text, boolean playerNotified) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO helpop_messages(ticket_id, author_uuid, author_name, staff, text, created_at, player_notified) "
                        + "VALUES(?, ?, ?, ?, ?, ?, ?)")) {
            ps.setLong(1, ticketId);
            if (author == null) {
                ps.setNull(2, Types.VARCHAR);
            } else {
                ps.setString(2, author.toString());
            }
            ps.setString(3, name);
            ps.setInt(4, staff ? 1 : 0);
            ps.setString(5, text);
            ps.setLong(6, System.currentTimeMillis());
            ps.setInt(7, playerNotified ? 1 : 0);
            ps.executeUpdate();
        }
    }

    public CompletableFuture<Void> addMessage(long ticketId, UUID author, String name, boolean staff, String text) {
        return database.transaction(conn -> {
            insertMessage(conn, ticketId, author, name, staff, text, !staff);
            try (PreparedStatement ps = conn.prepareStatement("UPDATE helpop_tickets SET updated_at = ? WHERE id = ?")) {
                ps.setLong(1, System.currentTimeMillis());
                ps.setLong(2, ticketId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<Integer> countOpen(UUID player) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM helpop_tickets WHERE player_uuid = ? AND status IN ('PENDING','CLAIMED','IN_PROGRESS')")) {
                ps.setString(1, player.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    public CompletableFuture<Integer> countPending() {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM helpop_tickets WHERE status = 'PENDING'");
                 ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        });
    }

    public CompletableFuture<List<Ticket>> search(Status status, UUID player, UUID assigned, int limit) {
        return database.supply(conn -> {
            StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM helpop_tickets WHERE 1 = 1");
            List<String> args = new ArrayList<>();
            if (status != null) {
                sql.append(" AND status = ?");
                args.add(status.name());
            }
            if (player != null) {
                sql.append(" AND player_uuid = ?");
                args.add(player.toString());
            }
            if (assigned != null) {
                sql.append(" AND assigned_uuid = ?");
                args.add(assigned.toString());
            }
            sql.append(" ORDER BY CASE priority WHEN 'URGENT' THEN 0 WHEN 'HIGH' THEN 1 WHEN 'NORMAL' THEN 2 ELSE 3 END, id DESC LIMIT ?");
            List<Ticket> result = new ArrayList<>();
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

    public CompletableFuture<Optional<Ticket>> get(long id) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT " + COLUMNS + " FROM helpop_tickets WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(read(rs));
                    }
                }
            }
            return Optional.<Ticket>empty();
        });
    }

    public CompletableFuture<Boolean> claim(long id, UUID moderator, String name) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE helpop_tickets SET assigned_uuid = ?, assigned_name = ?, status = 'CLAIMED', updated_at = ? "
                            + "WHERE id = ? AND status IN ('PENDING','CLAIMED')")) {
                ps.setString(1, moderator.toString());
                ps.setString(2, name);
                ps.setLong(3, System.currentTimeMillis());
                ps.setLong(4, id);
                return ps.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<Boolean> setStatus(long id, Status status) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE helpop_tickets SET status = ?, updated_at = ? WHERE id = ?")) {
                ps.setString(1, status.name());
                ps.setLong(2, System.currentTimeMillis());
                ps.setLong(3, id);
                return ps.executeUpdate() > 0;
            }
        });
    }

    /** Only the owner can cancel, and only while the request is still PENDING. */
    public CompletableFuture<Boolean> cancel(long id, UUID owner) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE helpop_tickets SET status = 'CLOSED', updated_at = ? "
                            + "WHERE id = ? AND player_uuid = ? AND status = 'PENDING'")) {
                ps.setLong(1, System.currentTimeMillis());
                ps.setLong(2, id);
                ps.setString(3, owner.toString());
                return ps.executeUpdate() > 0;
            }
        });
    }

    /** Oldest-first list of the latest messages of a ticket. */
    public CompletableFuture<List<Message>> messages(long ticketId, int limit) {
        return database.supply(conn -> {
            List<Message> result = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, ticket_id, author_name, staff, text, created_at FROM helpop_messages "
                            + "WHERE ticket_id = ? ORDER BY id DESC LIMIT ?")) {
                ps.setLong(1, ticketId);
                ps.setInt(2, safeLimit(limit));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(new Message(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getInt(4) != 0,
                                rs.getString(5), rs.getLong(6)));
                    }
                }
            }
            Collections.reverse(result);
            return result;
        });
    }

    /** Tickets of a player with staff replies that the player has not seen yet; marks them as seen. */
    public CompletableFuture<Integer> claimUnseenReplies(UUID player) {
        return database.transaction(conn -> {
            int count;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM helpop_messages m JOIN helpop_tickets t ON t.id = m.ticket_id "
                            + "WHERE t.player_uuid = ? AND m.staff = 1 AND m.player_notified = 0")) {
                ps.setString(1, player.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    count = rs.next() ? rs.getInt(1) : 0;
                }
            }
            if (count > 0) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE helpop_messages SET player_notified = 1 WHERE staff = 1 AND player_notified = 0 "
                                + "AND ticket_id IN (SELECT id FROM helpop_tickets WHERE player_uuid = ?)")) {
                    ps.setString(1, player.toString());
                    ps.executeUpdate();
                }
            }
            return count;
        });
    }

    /** Marks the staff messages of one ticket as seen (the player is reading the conversation). */
    public CompletableFuture<Void> markSeen(long ticketId) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE helpop_messages SET player_notified = 1 WHERE ticket_id = ? AND staff = 1")) {
                ps.setLong(1, ticketId);
                ps.executeUpdate();
            }
            return null;
        });
    }
}
