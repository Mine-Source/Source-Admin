package com.sourceadmin.modules.audit;

import com.sourceadmin.database.repository.AuditEntry;
import com.sourceadmin.database.repository.AuditRepository;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.logging.Logger;

/** Records administrative actions asynchronously. Never blocks the main thread. */
public final class AuditService {

    private static final int MAX_DETAILS = 512;

    private final AuditRepository repository;
    private final Logger logger;

    public AuditService(AuditRepository repository, Logger logger) {
        this.repository = repository;
        this.logger = logger;
    }

    public AuditRepository repository() {
        return repository;
    }

    public void log(CommandSender actor, String action, UUID target, String details) {
        UUID actorUuid = actor instanceof Player player ? player.getUniqueId() : null;
        String actorName = actor == null ? "SYSTEM" : actor.getName();
        String safeDetails = details == null ? null
                : (details.length() > MAX_DETAILS ? details.substring(0, MAX_DETAILS) : details);
        AuditEntry entry = new AuditEntry(0L, System.currentTimeMillis(), actorUuid, actorName, action, target, safeDetails);
        repository.insert(entry).exceptionally(throwable -> {
            logger.warning("Could not store audit entry '" + action + "': " + throwable.getMessage());
            return null;
        });
    }
}
