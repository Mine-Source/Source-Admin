package com.sourceadmin.modules.punishments;

import com.sourceadmin.database.DatabaseManager;
import com.sourceadmin.database.MigrationManager;
import com.sourceadmin.modules.punishments.Punishment.Type;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PunishmentRepositoryTest {

    @TempDir
    Path tempDir;

    private DatabaseManager database;
    private PunishmentBackend backend;

    @BeforeEach
    void setUp() throws Exception {
        Logger logger = Logger.getLogger("SourceAdmin-PunishmentRepositoryTest");
        database = new DatabaseManager(tempDir.resolve("punishments.db"), true, logger);
        database.open();
        new MigrationManager(database, logger).migrate();
        backend = new PunishmentRepository(database);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    private static Punishment draft(UUID uuid, Type type, long createdAt, Long expiresAt) {
        return new Punishment(0, uuid, "Target", type, "test reason", UUID.randomUUID(),
                "Moderator", createdAt, expiresAt, true, null, null, null);
    }

    @Test
    void providerContractUsesAnExplicitStableIdentifier() {
        assertEquals("sqlite", backend.providerId());
    }

    @Test
    void concurrentBanOrMuteRequestsCannotCreateTwoEffectiveRows() {
        UUID target = UUID.randomUUID();
        long now = System.currentTimeMillis();
        CompletableFuture<Optional<Punishment>> first =
                backend.createExclusive(draft(target, Type.MUTE, now, null), now);
        CompletableFuture<Optional<Punishment>> second =
                backend.createExclusive(draft(target, Type.MUTE, now + 1, null), now + 1);

        CompletableFuture.allOf(first, second).join();

        assertEquals(1, List.of(first.join(), second.join()).stream().filter(Optional::isPresent).count());
        assertEquals(1, backend.count(target, Type.MUTE).join());
        assertEquals(1, backend.history(target, 200).join().size());
    }

    @Test
    void revokePersistsActorReasonAndInactiveState() {
        UUID target = UUID.randomUUID();
        long now = System.currentTimeMillis();
        backend.createExclusive(draft(target, Type.BAN, now, null), now).join().orElseThrow();

        assertTrue(backend.revoke(target, Type.BAN, "SeniorModerator", "appeal accepted", now + 10).join());

        Punishment revoked = backend.history(target, 200).join().get(0);
        assertFalse(revoked.active());
        assertEquals(now + 10, revoked.revokedAt());
        assertEquals("SeniorModerator", revoked.revokedBy());
        assertEquals("appeal accepted", revoked.revokeReason());
        assertTrue(backend.findEffective(target, Type.BAN, now + 11).join().isEmpty());
    }

    @Test
    void expiryMarksTemporaryPunishmentsInactiveWithoutTreatingThemAsRevoked() {
        UUID target = UUID.randomUUID();
        long now = System.currentTimeMillis();
        long expires = now + 1000;
        backend.createExclusive(draft(target, Type.MUTE, now, expires), now).join().orElseThrow();

        assertEquals(1, backend.expireDue(expires).join());

        Punishment expired = backend.history(target, 200).join().get(0);
        assertFalse(expired.active());
        assertTrue(expired.revokedAt() == null);
        assertTrue(backend.findEffective(target, Type.MUTE, expires).join().isEmpty());
    }

    @Test
    void warningsAndKicksAreHistoricalRecordsAndDoNotBlockEachOther() {
        UUID target = UUID.randomUUID();
        long now = System.currentTimeMillis();

        backend.record(draft(target, Type.WARN, now, null)).join();
        backend.record(draft(target, Type.KICK, now + 1, null)).join();

        List<Punishment> history = backend.history(target, 200).join();
        assertEquals(2, history.size());
        assertEquals(2, backend.count(target, Type.WARN).join() + backend.count(target, Type.KICK).join());
    }
}
