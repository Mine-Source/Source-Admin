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
    void SourceAdminOwnsGlobalModerationAndStaffCommands() throws Exception {
        Map<?, ?> descriptor = loadYaml("plugin.yml");
        Object section = descriptor.get("commands");
        assertTrue(section instanceof Map<?, ?>, "plugin.yml must declare commands");
        Map<?, ?> commands = (Map<?, ?>) section;

        for (String command : List.of("mute", "unmute", "staffchat", "helpop", "report", "suggest")) {
            assertTrue(commands.containsKey(command), "SourceAdmin must register /" + command);
        }
        assertFalse(commands.containsKey("chatmute"));
        assertFalse(commands.containsKey("chatunmute"));
    }

    @Test
    void globalMuteCoversSourceChatPrivateCommunicationCommands() throws Exception {
        Map<?, ?> config = loadYaml("punishments.yml");
        Object section = config.get("muted-blocked-commands");
        assertTrue(section instanceof List<?>, "muted-blocked-commands must be a YAML list");
        List<?> blocked = (List<?>) section;
        for (String command : List.of("msg", "m", "r", "reply", "conv", "mail", "correo", "mailbox", "broadcast", "bc", "announce", "ann", "anuncio")) {
            assertTrue(blocked.contains(command), "Global mute must block /" + command);
        }
    }
}
