package com.sourceadmin.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PunishmentCapabilitiesTest {

    @Test
    @SuppressWarnings("deprecation")
    void legacyNativeFactoryIsNotAnActiveProviderContract() {
        PunishmentCapabilities capabilities = PunishmentCapabilities.nativeLocal();

        assertTrue(capabilities.uuidPunishments());
        assertTrue(capabilities.history());
        assertTrue(capabilities.revocationMetadata());
        assertFalse(capabilities.sourceChatGlobalMuteBridge());
        assertFalse(capabilities.ipPunishments());
        assertFalse(capabilities.altDetection());
        assertFalse(capabilities.networkSynchronization());
        assertFalse(capabilities.providerOwnsEnforcement());
    }

    @Test
    void liteBansProviderDeclaresOnlyItsCurrentAdapterSurface() {
        PunishmentCapabilities capabilities = PunishmentCapabilities.liteBans();

        assertTrue(capabilities.uuidPunishments());
        assertTrue(capabilities.history());
        assertTrue(capabilities.providerOwnsEnforcement());
        assertFalse(capabilities.sourceChatGlobalMuteBridge());
        assertFalse(capabilities.ipPunishments());
        assertFalse(capabilities.altDetection());
        assertFalse(capabilities.revocationMetadata());
        assertFalse(capabilities.networkSynchronization());
    }
}
