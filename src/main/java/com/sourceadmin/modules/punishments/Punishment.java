package com.sourceadmin.modules.punishments;

import java.util.UUID;

/** A row of the punishments table. Timestamps are UTC epoch milliseconds; expiresAt null means permanent. */
public record Punishment(long id, UUID uuid, String name, Type type, String reason, UUID actorUuid,
                         String actorName, long createdAt, Long expiresAt, boolean active,
                         Long revokedAt, String revokedBy, String revokeReason) {

    public enum Type { BAN, MUTE, KICK, WARN }

    /**
     * Converts a requested duration to an expiry timestamp. Null means permanent.
     * Only bans and mutes support durations; invalid or overflowing values are rejected.
     */
    static Long expiryAt(Type type, long now, Long durationMillis) {
        if (durationMillis == null) {
            return null;
        }
        if (type != Type.BAN && type != Type.MUTE) {
            throw new IllegalArgumentException("Only bans and mutes can have a duration");
        }
        if (durationMillis <= 0) {
            throw new IllegalArgumentException("Punishment duration must be positive");
        }
        return Math.addExact(now, durationMillis);
    }

    public boolean expired(long now) {
        return expiresAt != null && expiresAt <= now;
    }

    /** Active in the database and not past its expiry. */
    public boolean effective(long now) {
        return active && !expired(now);
    }

    public boolean temporary() {
        return expiresAt != null;
    }
}
