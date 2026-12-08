package com.sourceadmin.modules.staff;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaffPendingEntryTest {

    @Test
    void successfulSaveDeletesOnlyTheSnapshotCreatedByThatEntry() {
        AtomicInteger deleteCalls = new AtomicInteger();

        boolean deleted = StaffService.deleteAfterSuccessfulSave(
                CompletableFuture.completedFuture(null),
                () -> {
                    deleteCalls.incrementAndGet();
                    return CompletableFuture.completedFuture(true);
                }).join();

        assertTrue(deleted);
        assertEquals(1, deleteCalls.get());
    }

    @Test
    void cleanupWaitsUntilTheAsynchronousSaveHasFinished() {
        AtomicInteger deleteCalls = new AtomicInteger();
        CompletableFuture<Void> pendingSave = new CompletableFuture<>();

        CompletableFuture<Boolean> cleanup = StaffService.deleteAfterSuccessfulSave(
                pendingSave,
                () -> {
                    deleteCalls.incrementAndGet();
                    return CompletableFuture.completedFuture(true);
                });

        assertFalse(cleanup.isDone());
        assertEquals(0, deleteCalls.get());

        pendingSave.complete(null);

        assertTrue(cleanup.join());
        assertEquals(1, deleteCalls.get());
    }

    @Test
    void failedSaveNeverDeletesAnExistingRecoverySnapshot() {
        AtomicInteger deleteCalls = new AtomicInteger();
        CompletableFuture<Void> failedSave = new CompletableFuture<>();
        failedSave.completeExceptionally(new IllegalStateException("duplicate recovery row"));

        assertThrows(CompletionException.class, () -> StaffService.deleteAfterSuccessfulSave(
                failedSave,
                () -> {
                    deleteCalls.incrementAndGet();
                    return CompletableFuture.completedFuture(true);
                }).join());

        assertEquals(0, deleteCalls.get());
    }
}
