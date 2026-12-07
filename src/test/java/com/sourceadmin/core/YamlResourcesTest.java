package com.sourceadmin.core;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class YamlResourcesTest {

    private static final List<String> RESOURCES = List.of(
            "plugin.yml", "config.yml", "database.yml", "modules.yml", "integrations.yml",
            "helpop.yml", "punishments.yml", "reports.yml", "server.yml", "staff.yml",
            "suggestions.yml", "tools.yml", "menus.yml", "menu-icons.yml", "sounds.yml",
            "lang/es_ES.yml", "lang/en_US.yml"
    );

    @Test
    void everyBundledYamlResourceParses() throws Exception {
        for (String resource : RESOURCES) {
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(input, "Missing bundled resource: " + resource);
                YamlConfiguration yaml = new YamlConfiguration();
                yaml.loadFromString(new String(input.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
    }
}
