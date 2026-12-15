package com.sourceadmin.modules.community;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class ModerationCaseServiceTest {

    @Test
    void refreshesEvidenceViewWhenPersistenceFails() {
        AtomicBoolean refreshed = new AtomicBoolean();

        assertDoesNotThrow(() -> ModerationCaseService.completeAttachment(
                () -> {
                    // Mirrors the failed-save branch: report the error and return.
                    return;
                },
                () -> refreshed.set(true)));

        assertTrue(refreshed.get(), "the open case GUI must refresh even when evidence persistence fails");
    }

    @Test
    void refreshesEvidenceViewWhenCompletionThrows() {
        AtomicBoolean refreshed = new AtomicBoolean();

        assertThrows(IllegalStateException.class, () -> ModerationCaseService.completeAttachment(
                () -> { throw new IllegalStateException("simulated completion failure"); },
                () -> refreshed.set(true)));

        assertTrue(refreshed.get(), "the GUI callback must run from finally even on exceptional completion");
    }

    @Test
    void allowsMissingRefreshCallback() {
        assertDoesNotThrow(() -> ModerationCaseService.completeAttachment(() -> { }, null));
        assertDoesNotThrow(() -> ModerationCaseService.completeAttachment(null, null));
    }
}
