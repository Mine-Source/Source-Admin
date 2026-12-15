package com.sourceadmin.modules.punishments;

import org.junit.jupiter.api.Test;

import java.sql.Timestamp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    @Test
    void kickEventsAreNeverMarkedAsActivePunishments() {
        assertFalse(LiteBansPunishmentBackend.historyActive(
                Punishment.Type.KICK, true, null, 1_000L));
    }

    @Test
    void defaultTimestampWithoutRevokerIsNotReportedAsARevocation() {
        assertNull(LiteBansPunishmentBackend.revocationTimestamp(
                null, null, Timestamp.valueOf("2026-01-01 00:00:00")));
        assertNull(LiteBansPunishmentBackend.revocationTimestamp(
                " ", null, Timestamp.valueOf("2026-01-01 00:00:00")));
    }

    @Test
    void explicitRevokerTimestampIsConvertedToEpochMilliseconds() {
        Timestamp timestamp = Timestamp.valueOf("2026-01-01 00:00:00");
        assertEquals(timestamp.getTime(), LiteBansPunishmentBackend.revocationTimestamp(
                "Moderator", null, timestamp));
        assertEquals(timestamp.getTime(), LiteBansPunishmentBackend.revocationTimestamp(
                null, "moderator-uuid", timestamp));
    }

}
