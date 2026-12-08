package com.sourceadmin.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginDescriptorTest {

    @Test
    void adminPermissionDoesNotGrantEscalationAndExcludedDomainsStayAbsent() throws IOException {
        try (var input = Objects.requireNonNull(
                getClass().getClassLoader().getResourceAsStream("plugin.yml"))) {
            String descriptor = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            int adminStart = descriptor.indexOf("\n  sourceadmin.admin:") + 1;
            int adminEnd = descriptor.indexOf("\n  sourceadmin.player.*:", adminStart);
            assertTrue(adminStart > 0 && adminEnd > adminStart, "Admin permission block must exist");
            String adminBlock = descriptor.substring(adminStart, adminEnd);

            assertTrue(descriptor.contains("softdepend: [PlaceholderAPI, LuckPerms, LiteBans, AdvancedBan, LibertyBans]"),
                    "Known punishment providers must load before SourceAdmin to preserve command ownership");
            assertTrue(descriptor.contains("  sourceadmin.muted:\n    description: Internal marker set while a player has an active SourceAdmin global mute\n    default: false"));
            assertFalse(adminBlock.contains("sourceadmin.muted: true"),
                    "The internal mute marker must never be granted by the admin wildcard");
            assertTrue(adminBlock.contains("sourceadmin.permissions.manage: true"));
            assertFalse(adminBlock.contains("sourceadmin.permissions.*: true"));
            assertFalse(adminBlock.contains("sourceadmin.permissions.escalate: true"));
            assertFalse(descriptor.contains("sourceadmin.regions.manage"));
            assertFalse(descriptor.contains("sourceadmin.tools.spawn"));
            assertFalse(descriptor.contains("sourceadmin.tools.top"));
            assertFalse(descriptor.contains("sourceadmin.server.performance"));
            assertFalse(descriptor.contains("sourceadmin.moderation."));
        }
    }
}
