package com.sourceadmin.modules.punishments;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiteBansHistoryStateTest {

    @Test
    void providerInactiveEntryNeverAppearsActive() {
        assertFalse(LiteBansPunishmentBackend.historyActive(false, null, 1_000L));
        assertFalse(LiteBansPunishmentBackend.historyActive(false, 2_000L, 1_000L));
    }

    @Test
    void activePermanentEntryRemainsActive() {
        assertTrue(LiteBansPunishmentBackend.historyActive(true, null, 1_000L));
    }

    @Test
    void activeTemporaryEntryExpiresAtItsExactBoundary() {
        assertTrue(LiteBansPunishmentBackend.historyActive(true, 2_000L, 1_999L));
        assertFalse(LiteBansPunishmentBackend.historyActive(true, 2_000L, 2_000L));
    }
}
