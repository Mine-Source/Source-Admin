package com.sourceadmin.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;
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

            assertTrue(descriptor.contains("softdepend: [PlaceholderAPI, LuckPerms, CoreProtect, LiteBans, AdvancedBan, LibertyBans,"),
                    "Known punishment providers must load before SourceAdmin to preserve command ownership");
            assertFalse(adminBlock.contains("sourceadmin.muted: true"),
                    "The internal mute marker must never be granted by the admin wildcard");
            assertTrue(adminBlock.contains("sourceadmin.permissions.manage: true"));
            assertFalse(adminBlock.contains("sourceadmin.permissions.*: true"));
            assertFalse(adminBlock.contains("sourceadmin.permissions.escalate: true"));

            Set<String> declaredPermissions = new HashSet<>();
            java.util.regex.Matcher permissionMatcher = java.util.regex.Pattern
                    .compile("(?m)^  (sourceadmin\\.[a-zA-Z0-9.*_-]+):$")
                    .matcher(descriptor);
            while (permissionMatcher.find()) {
                declaredPermissions.add(permissionMatcher.group(1));
            }
            for (Field field : Permissions.class.getDeclaredFields()) {
                if (field.getType() == String.class) {
                    try {
                        assertTrue(declaredPermissions.contains((String) field.get(null)),
                                "Permission constant is missing from plugin.yml: " + field.getName());
                    } catch (IllegalAccessException ex) {
                        throw new AssertionError("Could not inspect permission constant " + field.getName(), ex);
                    }
                }
            }
            assertFalse(descriptor.contains("sourceadmin.regions.manage"));
            assertFalse(descriptor.contains("sourceadmin.tools.spawn"));
            assertFalse(descriptor.contains("sourceadmin.tools.top"));
            assertFalse(descriptor.contains("sourceadmin.server.performance"));
            assertTrue(descriptor.contains("sourceadmin.moderation.cases.view:"));
            assertTrue(descriptor.contains("sourceadmin.moderation.cases.manage:"));
            assertFalse(descriptor.contains("sourceadmin.moderation.bypass"));
        }
    }
}
