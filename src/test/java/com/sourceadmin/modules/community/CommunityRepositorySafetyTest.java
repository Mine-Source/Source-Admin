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

class CommunityRepositorySafetyTest {

    @TempDir
    Path tempDir;

    private DatabaseManager openDatabase(String name) throws Exception {
        DatabaseManager database = new DatabaseManager(tempDir.resolve(name), true,
                Logger.getLogger("SourceAdmin-CommunitySafetyTest"));
        database.open();
        new MigrationManager(database, Logger.getLogger("SourceAdmin-CommunitySafetyTest")).migrate();
        return database;
    }

    private static ReportRepository.Report report(UUID reporter, UUID target, int index) {
        long now = System.currentTimeMillis();
        return new ReportRepository.Report(0L, reporter, "Reporter", target, "Target-" + index,
                "spam", "description", ReportRepository.Status.PENDING, null, null,
                "world", true, 1.0, 64.0, 1.0, now, now, null);
    }

    @Test
    void communitySearchLimitsAreClampedToPreventUnboundedReads() {
        assertEquals(1, ReportRepository.safeLimit(-10));
        assertEquals(300, ReportRepository.safeLimit(10_000));
        assertEquals(1, HelpopRepository.safeLimit(0));
        assertEquals(300, HelpopRepository.safeLimit(10_000));
        assertEquals(1, SuggestionRepository.safeLimit(-1));
        assertEquals(300, SuggestionRepository.safeLimit(10_000));
    }

    @Test
    void concurrentReportsCannotExceedQuota() throws Exception {
        DatabaseManager database = openDatabase("report-quota.db");
        try {
            ReportRepository repository = new ReportRepository(database);
            UUID reporter = UUID.randomUUID();
            List<CompletableFuture<Long>> attempts = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                attempts.add(repository.createIfEligible(report(reporter, UUID.randomUUID(), i), 1, false));
            }
            CompletableFuture.allOf(attempts.toArray(CompletableFuture[]::new)).join();
            long created = attempts.stream().mapToLong(CompletableFuture::join).filter(id -> id > 0).count();
            assertEquals(1L, created);
        } finally {
            database.close();
        }
    }

    @Test
    void concurrentDuplicateReportsProduceOnlyOneOpenReport() throws Exception {
        DatabaseManager database = openDatabase("report-duplicates.db");
        try {
            ReportRepository repository = new ReportRepository(database);
            UUID reporter = UUID.randomUUID();
            UUID target = UUID.randomUUID();
            List<CompletableFuture<Long>> attempts = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                attempts.add(repository.createIfEligible(report(reporter, target, i), 20, true));
            }
            CompletableFuture.allOf(attempts.toArray(CompletableFuture[]::new)).join();
            long created = attempts.stream().mapToLong(CompletableFuture::join).filter(id -> id > 0).count();
            long duplicates = attempts.stream().mapToLong(CompletableFuture::join).filter(id -> id == -2L).count();
            assertEquals(1L, created);
            assertEquals(11L, duplicates);
        } finally {
            database.close();
        }
    }

    @Test
    void reportMetricsSummarizeBacklogAssignmentsAndResolutionWithoutLoadingRows() throws Exception {
        DatabaseManager database = openDatabase("report-metrics.db");
        try {
            ReportRepository repository = new ReportRepository(database);
            UUID reporter = UUID.randomUUID();
            UUID target = UUID.randomUUID();
            long resolvedId = repository.create(report(reporter, target, 1)).join();
            repository.setStatus(resolvedId, ReportRepository.Status.RESOLVED, "Reviewed").join();
            repository.create(report(reporter, UUID.randomUUID(), 2)).join();

            ReportRepository.Metrics metrics = repository.metrics().join();
            assertEquals(1L, metrics.pending());
            assertEquals(0L, metrics.inReview());
            assertEquals(1L, metrics.resolved());
            assertEquals(1L, metrics.unassignedOpen());
            assertEquals(2L, metrics.open() + metrics.resolved());
            assertTrue(metrics.averageResolutionMinutes() >= 0L);
        } finally {
            database.close();
        }
    }

    @Test
    void concurrentSuggestionsCannotExceedQuota() throws Exception {
        DatabaseManager database = openDatabase("suggestion-quota.db");
        try {
            SuggestionRepository repository = new SuggestionRepository(database);
            UUID author = UUID.randomUUID();
            List<CompletableFuture<Long>> attempts = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                String text = "Different suggestion " + i;
                attempts.add(repository.createIfAllowed(author, "Author", "features", text, text.toLowerCase(), 1));
            }
            CompletableFuture.allOf(attempts.toArray(CompletableFuture[]::new)).join();
            long created = attempts.stream().mapToLong(CompletableFuture::join).filter(id -> id > 0).count();
            assertEquals(1L, created);
        } finally {
            database.close();
        }
    }

    @Test
    void concurrentDuplicateSuggestionsProduceOnlyOneRecord() throws Exception {
        DatabaseManager database = openDatabase("suggestion-duplicates.db");
        try {
            SuggestionRepository repository = new SuggestionRepository(database);
            UUID author = UUID.randomUUID();
            List<CompletableFuture<Long>> attempts = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                attempts.add(repository.createIfAllowed(author, "Author", "features",
                        "same proposal", "same proposal", 20));
            }
            CompletableFuture.allOf(attempts.toArray(CompletableFuture[]::new)).join();
            long created = attempts.stream().mapToLong(CompletableFuture::join).filter(id -> id > 0).count();
            long duplicates = attempts.stream().mapToLong(CompletableFuture::join).filter(id -> id == -2L).count();
            assertEquals(1L, created);
            assertEquals(11L, duplicates);
        } finally {
            database.close();
        }
    }
}
