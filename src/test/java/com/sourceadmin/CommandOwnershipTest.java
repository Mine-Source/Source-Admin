package com.sourceadmin;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandOwnershipTest {

    private static Map<?, ?> loadYaml(String resource) throws Exception {
        try (InputStream input = CommandOwnershipTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(input, resource + " must be packaged");
            Object loaded = new Yaml().load(input);
            assertTrue(loaded instanceof Map<?, ?>, resource + " must be valid YAML");
            return (Map<?, ?>) loaded;
        }
    }

    @Test
    void SourceAdminOwnsOnlyItsAdministrativeCommands() throws Exception {
        Map<?, ?> descriptor = loadYaml("plugin.yml");
        Object section = descriptor.get("commands");
        assertTrue(section instanceof Map<?, ?>, "plugin.yml must declare commands");
        Map<?, ?> commands = (Map<?, ?>) section;

        for (String command : List.of("staffchat", "helpop", "report", "suggest", "freeze", "vanish")) {
            assertTrue(commands.containsKey(command), "SourceAdmin must register /" + command);
        }
        for (String providerCommand : List.of("ban", "tempban", "unban", "mute", "tempmute", "unmute", "kick", "warn")) {
            assertFalse(commands.containsKey(providerCommand), "SourceAdmin must not register provider-owned /" + providerCommand);
        }
        assertFalse(commands.containsKey("chatmute"));
        assertFalse(commands.containsKey("chatunmute"));
    }


}
