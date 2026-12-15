package com.sourceadmin.modules.community;

import com.sourceadmin.database.DatabaseManager;
import com.sourceadmin.database.MigrationManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HelpopRepositorySafetyTest {

    @TempDir
    Path tempDir;

    @Test
    void concurrentSubmissionsCannotExceedTheOpenTicketLimit() throws Exception {
        DatabaseManager database = new DatabaseManager(tempDir.resolve("helpop.db"), true,
                Logger.getLogger("SourceAdmin-HelpopSafetyTest"));
        try {
            database.open();
            new MigrationManager(database, Logger.getLogger("SourceAdmin-HelpopSafetyTest")).migrate();
            HelpopRepository repository = new HelpopRepository(database);
            UUID player = UUID.randomUUID();

            List<CompletableFuture<java.util.Optional<Long>>> attempts = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                attempts.add(repository.createIfBelowLimit(player, "Player", "general",
                        HelpopRepository.Priority.NORMAL, "Request " + i, 1));
            }
            CompletableFuture.allOf(attempts.toArray(CompletableFuture[]::new)).join();

            long created = attempts.stream().map(CompletableFuture::join).filter(java.util.Optional::isPresent).count();
            assertEquals(1L, created, "Only one concurrent request may consume the single open-ticket slot");
            assertEquals(1, repository.countOpen(player).join());
        } finally {
            database.close();
        }
    }

    @Test
    void aClosedTicketDoesNotConsumeTheOpenTicketQuota() throws Exception {
        DatabaseManager database = new DatabaseManager(tempDir.resolve("helpop-closed.db"), true,
                Logger.getLogger("SourceAdmin-HelpopSafetyTest"));
        try {
            database.open();
            new MigrationManager(database, Logger.getLogger("SourceAdmin-HelpopSafetyTest")).migrate();
            HelpopRepository repository = new HelpopRepository(database);
            UUID player = UUID.randomUUID();

            long id = repository.createIfBelowLimit(player, "Player", "general",
                    HelpopRepository.Priority.NORMAL, "First request", 1).join().orElseThrow();
            assertTrue(repository.setStatus(id, HelpopRepository.Status.CLOSED).join());
            assertTrue(repository.createIfBelowLimit(player, "Player", "general",
                    HelpopRepository.Priority.NORMAL, "Second request", 1).join().isPresent());
        } finally {
            database.close();
        }
    }
}
