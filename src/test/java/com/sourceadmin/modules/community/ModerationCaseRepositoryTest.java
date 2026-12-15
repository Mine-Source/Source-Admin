package com.sourceadmin.modules.community;

import com.sourceadmin.database.DatabaseManager;
import com.sourceadmin.database.MigrationManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class ModerationCaseRepositoryTest {
    @TempDir Path tempDir;

    private DatabaseManager database;
    private ModerationCaseRepository repository;

    @BeforeEach
    void openDatabase() throws Exception {
        database = new DatabaseManager(tempDir.resolve("sourceadmin.db"), true,
                Logger.getLogger("SourceAdmin-ModerationCaseTest"));
        database.open();
        new MigrationManager(database, Logger.getLogger("SourceAdmin-ModerationCaseTest")).migrate();
        repository = new ModerationCaseRepository(database);
    }

    @AfterEach
    void closeDatabase() {
        if (database != null) database.close();
    }

    private long insertReport(String targetUuid, String targetName) throws Exception {
        return database.supplyBlocking(connection -> {
            try (var statement = connection.prepareStatement(
                    "INSERT INTO reports(reporter_uuid, reporter_name, target_uuid, target_name, reason, status, created_at, updated_at) " +
                            "VALUES(?, ?, ?, ?, ?, 'OPEN', ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, UUID.randomUUID().toString());
                statement.setString(2, "Reporter");
                statement.setString(3, targetUuid);
                statement.setString(4, targetName);
                statement.setString(5, "Test report");
                statement.setLong(6, System.currentTimeMillis());
                statement.setLong(7, System.currentTimeMillis());
                assertEquals(1, statement.executeUpdate());
                try (var keys = statement.getGeneratedKeys()) {
                    assertTrue(keys.next());
                    return keys.getLong(1);
                }
            }
        });
    }

    @Test
    void createsCaseOnceLinksOnlySameTargetAndPersistsStaffWorkflow() throws Exception {
        UUID target = UUID.randomUUID();
        UUID moderator = UUID.randomUUID();
        long firstReport = insertReport(target.toString(), "Target");
        long secondReport = insertReport(target.toString(), "Target");
        long unrelatedReport = insertReport(UUID.randomUUID().toString(), "OtherTarget");

        long caseId = repository.createFromReport(firstReport, moderator, "Moderator", "  Investigation  ")
                .get(5, TimeUnit.SECONDS);
        assertTrue(caseId > 0);
        assertEquals(caseId, repository.createFromReport(firstReport, moderator, "Moderator", "Duplicate")
                .get(5, TimeUnit.SECONDS), "a report must not create duplicate cases");

        assertTrue(repository.linkReport(caseId, secondReport, moderator, "Moderator")
                .get(5, TimeUnit.SECONDS));
        assertFalse(repository.linkReport(caseId, secondReport, moderator, "Moderator")
                .get(5, TimeUnit.SECONDS), "the same report cannot be linked twice");
        assertFalse(repository.linkReport(caseId, unrelatedReport, moderator, "Moderator")
                .get(5, TimeUnit.SECONDS), "reports for another target cannot be attached");
        assertEquals(List.of(firstReport, secondReport),
                repository.linkedReports(caseId).get(5, TimeUnit.SECONDS));

        assertTrue(repository.assign(caseId, moderator, "Moderator").get(5, TimeUnit.SECONDS));
        assertFalse(repository.assign(Long.MAX_VALUE, moderator, "Moderator").get(5, TimeUnit.SECONDS));
        assertTrue(repository.setStatus(caseId, ModerationCaseRepository.Status.RESOLVED, "Reviewed and resolved")
                .get(5, TimeUnit.SECONDS));
        var resolved = repository.get(caseId).get(5, TimeUnit.SECONDS).orElseThrow();
        assertEquals(ModerationCaseRepository.Status.RESOLVED, resolved.status());
        assertEquals(moderator, resolved.assignedUuid());
        assertEquals(2, resolved.reportCount());
        assertEquals("Reviewed and resolved", resolved.resolution());
        assertEquals(1, repository.search(ModerationCaseRepository.Status.RESOLVED, 10)
                .get(5, TimeUnit.SECONDS).size());
        assertTrue(repository.search(ModerationCaseRepository.Status.OPEN, 10)
                .get(5, TimeUnit.SECONDS).isEmpty());
    }

    @Test
    void storesPrivateNotesAndHttpsEvidenceAndRejectsMissingCase() throws Exception {
        long report = insertReport(UUID.randomUUID().toString(), "EvidenceTarget");
        long caseId = repository.createFromReport(report, null, "Console", "Evidence review")
                .get(5, TimeUnit.SECONDS);

        repository.addComment(caseId, null, "Console", "Internal investigation note")
                .get(5, TimeUnit.SECONDS);
        var comments = repository.comments(caseId, 10).get(5, TimeUnit.SECONDS);
        assertEquals(1, comments.size());
        assertEquals("Internal investigation note", comments.get(0).text());

        repository.addAttachment(caseId, null, "Console", "Screenshot",
                "https://evidence.example.test/case-1.png").get(5, TimeUnit.SECONDS);
        var attachments = repository.attachments(caseId, 10).get(5, TimeUnit.SECONDS);
        assertEquals(1, attachments.size());
        assertEquals("Screenshot", attachments.get(0).label());
        assertEquals("https://evidence.example.test/case-1.png", attachments.get(0).url());

        assertThrows(Exception.class, () -> repository.addComment(Long.MAX_VALUE, null, "Console", "Note")
                .get(5, TimeUnit.SECONDS));
        assertThrows(Exception.class, () -> repository.addAttachment(Long.MAX_VALUE, null, "Console", "Evidence",
                "https://evidence.example.test/missing.png").get(5, TimeUnit.SECONDS));
    }

    @Test
    void rejectsBlankAndOversizedCaseTitlesWithoutWritingRows() throws Exception {
        long report = insertReport(UUID.randomUUID().toString(), "InvalidTitleTarget");
        assertThrows(Exception.class, () -> repository.createFromReport(report, null, "Console", "  ")
                .get(5, TimeUnit.SECONDS));
        assertThrows(Exception.class, () -> repository.createFromReport(report, null, "Console", "x".repeat(101))
                .get(5, TimeUnit.SECONDS));
        assertTrue(repository.search(null, 10).get(5, TimeUnit.SECONDS).isEmpty());
    }
}
