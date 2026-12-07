package com.sourceadmin.integrations;

import com.sourceadmin.SourceAdmin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Provides an immutable availability snapshot for optional plugins listed in integrations.yml.
 * Feature modules still bind to the official provider API and must check availability before use.
 */
public final class IntegrationManager {

    public enum Status { AVAILABLE, DISABLED, NOT_INSTALLED }

    public record Integration(String name, Status status, String version) {
    }

    private final SourceAdmin plugin;
    private volatile List<Integration> integrations = List.of();

    public IntegrationManager(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    public void refresh() {
        FileConfiguration cfg = plugin.configuration().get("integrations.yml");
        List<Integration> result = new ArrayList<>();
        for (String name : plugin.configuration().childKeys("integrations.yml", "integrations")) {
            boolean enabled = cfg.getBoolean("integrations." + name + ".enabled", true);
            Plugin target = Bukkit.getPluginManager().getPlugin(name);
            if (!enabled) {
                result.add(new Integration(name, Status.DISABLED, ""));
            } else if (target == null || !target.isEnabled()) {
                result.add(new Integration(name, Status.NOT_INSTALLED, ""));
            } else {
                result.add(new Integration(name, Status.AVAILABLE, target.getPluginMeta().getVersion()));
            }
        }
        this.integrations = List.copyOf(result);
    }

    public List<Integration> list() {
        return integrations;
    }

    public boolean isAvailable(String name) {
        for (Integration integration : integrations) {
            if (integration.name().equalsIgnoreCase(name)) {
                return integration.status() == Status.AVAILABLE;
            }
        }
        return false;
    }
}
