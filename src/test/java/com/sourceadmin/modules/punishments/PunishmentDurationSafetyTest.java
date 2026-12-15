package com.sourceadmin.modules.punishments;

import com.sourceadmin.modules.punishments.Punishment.Type;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PunishmentDurationSafetyTest {

    @Test
    void nullDurationMeansPermanent() {
        assertNull(Punishment.expiryAt(Type.BAN, 1_000L, null));
        assertNull(Punishment.expiryAt(Type.MUTE, 1_000L, null));
    }

    @Test
    void positiveBanAndMuteDurationsAreAddedExactly() {
        assertEquals(61_000L, Punishment.expiryAt(Type.BAN, 1_000L, 60_000L));
        assertEquals(61_000L, Punishment.expiryAt(Type.MUTE, 1_000L, 60_000L));
    }

    @Test
    void zeroAndNegativeDurationsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> Punishment.expiryAt(Type.BAN, 1L, 0L));
        assertThrows(IllegalArgumentException.class, () -> Punishment.expiryAt(Type.MUTE, 1L, -1L));
    }

    @Test
    void durationsCannotBeAssignedToKickOrWarning() {
        assertThrows(IllegalArgumentException.class, () -> Punishment.expiryAt(Type.KICK, 1L, 1L));
        assertThrows(IllegalArgumentException.class, () -> Punishment.expiryAt(Type.WARN, 1L, 1L));
    }

    @Test
    void timestampOverflowIsRejectedInsteadOfCreatingAnExpiredOrPermanentPunishment() {
        assertThrows(ArithmeticException.class,
                () -> Punishment.expiryAt(Type.BAN, Long.MAX_VALUE - 5, 10L));
    }
}
