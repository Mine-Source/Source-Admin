package com.sourceadmin.database.repository;

import java.util.UUID;

/** A row of audit_logs. actorUuid / targetUuid may be null (console / no target). */
public record AuditEntry(long id, long timestamp, UUID actorUuid, String actorName,
                         String action, UUID targetUuid, String details) {
}
