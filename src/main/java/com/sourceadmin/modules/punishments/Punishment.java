package com.sourceadmin.modules.punishments;

import java.util.UUID;

/** A row of the punishments table. Timestamps are UTC epoch milliseconds; expiresAt null means permanent. */
public record Punishment(long id, UUID uuid, String name, Type type, String reason, UUID actorUuid,
                         String actorName, long createdAt, Long expiresAt, boolean active,
                         Long revokedAt, String revokedBy, String revokeReason) {

    public enum Type { BAN, MUTE, KICK, WARN }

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
