package com.sourceadmin;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EcosystemBoundaryTest {
    @Test
    void staffVanishPublishesStableOptionalMetadataContract() {
        assertEquals("sourceadmin:vanished", com.sourceadmin.modules.staff.StaffService.VANISH_METADATA_KEY);
    }

    @Test
    void adminHasNoPeerSourcePluginDependenciesOrDuplicateDomainCommands() throws Exception {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("plugin.yml")) {
            assertNotNull(input);
            YamlConfiguration descriptor = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(input, StandardCharsets.UTF_8));
            List<String> peers = List.of("SourceChat", "SourceCore", "SourceEconomy", "SourceWarp", "SourceGames", "SourceCosmetics");
            for (String peer : peers) {
                assertFalse(descriptor.getStringList("depend").stream().anyMatch(peer::equalsIgnoreCase), peer);
                assertFalse(descriptor.getStringList("softdepend").stream().anyMatch(peer::equalsIgnoreCase), peer);
            }
            ConfigurationSection commands = descriptor.getConfigurationSection("commands");
            assertNotNull(commands);
            for (String foreign : List.of("pay", "mailbox", "home", "warp", "spawn", "ping", "rules", "chatmute")) {
                assertFalse(commands.contains(foreign), "SourceAdmin must not own /" + foreign);
            }
            for (String providerCommand : List.of("ban", "tempban", "unban", "mute", "tempmute", "unmute")) {
                assertFalse(commands.contains(providerCommand), "Punishment providers own /" + providerCommand);
            }
        }
    }
}
