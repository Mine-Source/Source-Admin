package com.sourceadmin.integrations;

import com.sourceadmin.modules.punishments.PunishmentProviderGuard;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IntegrationContractTest {
    @Test
    void availableAdapterMustDeclareAdapterAndCapabilities() {
        IntegrationManager.Integration ready = new IntegrationManager.Integration(
                "LuckPerms", IntegrationManager.Status.AVAILABLE, "5.4", "Official API",
                List.of("user-nodes", "group-nodes"), "sourceadmin:luckperms-api", Instant.EPOCH);
        assertEquals("sourceadmin:luckperms-api", ready.adapterId());
        assertEquals(List.of("user-nodes", "group-nodes"), ready.capabilities());
        assertEquals(Instant.EPOCH, ready.checkedAt());
    }

    @Test
    void unavailablePluginCannotAdvertisePhantomCapabilities() {
        assertThrows(IllegalArgumentException.class, () -> new IntegrationManager.Integration(
                "CoreProtect", IntegrationManager.Status.INCOMPATIBLE, "24.0", "API too old",
                List.of("rollback"), "", Instant.now()));
    }

    @Test
    void availableIntegrationCannotHaveEmptyAdapterOrCapabilities() {
        assertThrows(IllegalArgumentException.class, () -> new IntegrationManager.Integration(
                "LuckPerms", IntegrationManager.Status.AVAILABLE, "5.4", "Ready",
                List.of(), "sourceadmin:luckperms-api", Instant.now()));
        assertThrows(IllegalArgumentException.class, () -> new IntegrationManager.Integration(
                "LuckPerms", IntegrationManager.Status.AVAILABLE, "5.4", "Ready",
                List.of("user-nodes"), "", Instant.now()));
    }

    @Test
    void duplicateOrBlankCapabilitiesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new IntegrationManager.Integration(
                "LuckPerms", IntegrationManager.Status.AVAILABLE, "5.4", "Ready",
                List.of("user-nodes", "user-nodes"), "sourceadmin:luckperms-api", Instant.now()));
        assertThrows(IllegalArgumentException.class, () -> new IntegrationManager.Integration(
                "LuckPerms", IntegrationManager.Status.AVAILABLE, "5.4", "Ready",
                List.of(" "), "sourceadmin:luckperms-api", Instant.now()));
    }

    @Test
    void compatibilityConstructorKeepsDetectedPluginsAdapterFree() {
        IntegrationManager.Integration detected = new IntegrationManager.Integration(
                "WorldEdit", IntegrationManager.Status.DETECTED, "7.3", "No adapter", List.of());
        assertEquals("", detected.adapterId());
        assertTrue(detected.capabilities().isEmpty());
    }

    @Test
    void providerSelectionScenariosFailClosedForZeroMultipleAndUnacceptedVersions() {
        assertTrue(PunishmentProviderGuard.detect(List.of()).isEmpty());
        List<PunishmentProviderGuard.ProviderPlugin> multiple = List.of(
                new PunishmentProviderGuard.ProviderPlugin("LiteBans", true),
                new PunishmentProviderGuard.ProviderPlugin("LibertyBans", true));
        assertEquals(2, PunishmentProviderGuard.detect(multiple).size());
        assertFalse(PunishmentProviderGuard.isExactVersionAccepted("2.3.0", ""));
        assertFalse(PunishmentProviderGuard.isExactVersionAccepted("2.3.0", "2.3"));
        assertFalse(PunishmentProviderGuard.isExactVersionAccepted("2.3.0", "2.3.1"));
        assertTrue(PunishmentProviderGuard.isExactVersionAccepted("2.3.0", "2.3.0"));
    }
}
