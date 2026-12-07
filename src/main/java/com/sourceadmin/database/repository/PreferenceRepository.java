package com.sourceadmin.database.repository;

import com.sourceadmin.database.DatabaseManager;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Types;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class PreferenceRepository {

    private final DatabaseManager database;

    public PreferenceRepository(DatabaseManager database) {
        this.database = database;
    }

    /** Loads the preferences of a player, or {@link PlayerPreferences#DEFAULT} if none are stored. */
    public CompletableFuture<PlayerPreferences> load(UUID uuid) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT language, sounds_enabled FROM player_preferences WHERE uuid = ?")) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return new PlayerPreferences(rs.getString(1), rs.getInt(2) != 0);
                    }
                }
            }
            return PlayerPreferences.DEFAULT;
        });
    }

    public CompletableFuture<Void> save(UUID uuid, PlayerPreferences preferences) {
        return database.supply(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO player_preferences(uuid, language, sounds_enabled, updated_at) VALUES(?, ?, ?, ?) "
                            + "ON CONFLICT(uuid) DO UPDATE SET language = excluded.language, "
                            + "sounds_enabled = excluded.sounds_enabled, updated_at = excluded.updated_at")) {
                ps.setString(1, uuid.toString());
                if (preferences.language() == null) {
                    ps.setNull(2, Types.VARCHAR);
                } else {
                    ps.setString(2, preferences.language());
                }
                ps.setInt(3, preferences.soundsEnabled() ? 1 : 0);
                ps.setLong(4, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return null;
        });
    }
}
