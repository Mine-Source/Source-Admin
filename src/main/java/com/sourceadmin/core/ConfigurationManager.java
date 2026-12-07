package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

/**
 * Loads the YAML configuration files. Bundled files act as defaults, so keys missing from
 * a server's file fall back to the bundled value. A file with syntax errors keeps its
 * previous version on reload.
 */
public final class ConfigurationManager {

    public static final List<String> FILES = List.of(
            "config.yml", "modules.yml", "integrations.yml", "database.yml",
            "menus.yml", "menu-icons.yml", "sounds.yml", "tools.yml", "punishments.yml", "staff.yml",
            "moderation.yml", "reports.yml", "helpop.yml", "suggestions.yml", "server.yml");

    private final SourceAdmin plugin;
    private volatile Map<String, YamlConfiguration> configs = Map.of();

    public ConfigurationManager(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    /** @return true if every file loaded without errors */
    public synchronized boolean reload() {
        boolean ok = true;
        Map<String, YamlConfiguration> previous = this.configs;
        Map<String, YamlConfiguration> next = new HashMap<>();

        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            plugin.getLogger().warning("Could not create the plugin data folder.");
        }

        for (String name : FILES) {
            File file = new File(plugin.getDataFolder(), name);
            if (!file.exists()) {
                plugin.saveResource(name, false);
            }
            YamlConfiguration cfg = new YamlConfiguration();
            try {
                cfg.load(file);
                attachDefaults(name, cfg);
                next.put(name, cfg);
            } catch (IOException | InvalidConfigurationException ex) {
                ok = false;
                plugin.getLogger().log(Level.SEVERE, "Could not load " + name
                        + (previous.containsKey(name) ? "; keeping the previous version." : "; using bundled defaults."), ex);
                YamlConfiguration fallback = previous.get(name);
                if (fallback == null) {
                    fallback = new YamlConfiguration();
                    attachDefaults(name, fallback);
                }
                next.put(name, fallback);
            }
        }
        this.configs = next;
        return ok;
    }

    private void attachDefaults(String name, YamlConfiguration cfg) {
        try (InputStream in = plugin.getResource(name)) {
            if (in != null) {
                cfg.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Could not read bundled defaults for " + name, ex);
        }
    }

    public FileConfiguration get(String name) {
        YamlConfiguration cfg = configs.get(name);
        if (cfg == null) {
            throw new IllegalArgumentException("Unknown configuration file: " + name);
        }
        return cfg;
    }

    /** Child keys of a section, including keys that only exist in the bundled defaults. */
    public Set<String> childKeys(String name, String path) {
        FileConfiguration cfg = get(name);
        Set<String> keys = new LinkedHashSet<>();
        ConfigurationSection section = cfg.getConfigurationSection(path);
        if (section != null) {
            keys.addAll(section.getKeys(false));
        }
        Configuration defaults = cfg.getDefaults();
        if (defaults != null) {
            ConfigurationSection defaultSection = defaults.getConfigurationSection(path);
            if (defaultSection != null) {
                keys.addAll(defaultSection.getKeys(false));
            }
        }
        return keys;
    }
}
