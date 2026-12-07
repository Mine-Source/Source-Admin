package com.sourceadmin.modules.punishments;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PunishmentCommandGuardTest {

    private static final List<String> BLOCKED = List.of("msg", "m", "r", "reply", "conv", "mail", "correo", "mailbox", "broadcast", "bc", "announce", "ann", "anuncio");

    @Test
    void blocksPlainNamespacedCaseInsensitiveAndWhitespaceSeparatedCommands() {
        assertTrue(PunishmentListener.isBlockedCommand("/msg Player hello", BLOCKED));
        assertTrue(PunishmentListener.isBlockedCommand("/m Player hello", BLOCKED));
        assertTrue(PunishmentListener.isBlockedCommand("/bc Maintenance", BLOCKED));
        assertTrue(PunishmentListener.isBlockedCommand("/anuncio Maintenance", BLOCKED));
        assertTrue(PunishmentListener.isBlockedCommand("/SOURCECHAT:MSG Player hello", BLOCKED));
        assertTrue(PunishmentListener.isBlockedCommand("/minecraft:mail\tbox", BLOCKED));
        assertTrue(PunishmentListener.isBlockedCommand("/  conv", BLOCKED));
    }

    @Test
    void doesNotBlockUnrelatedCommandsOrMalformedInput() {
        assertFalse(PunishmentListener.isBlockedCommand("/ignore Player", BLOCKED));
        assertFalse(PunishmentListener.isBlockedCommand("msg Player", BLOCKED));
        assertFalse(PunishmentListener.isBlockedCommand("/", BLOCKED));
        assertFalse(PunishmentListener.isBlockedCommand(null, BLOCKED));
    }
}
