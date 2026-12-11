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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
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
            "reports.yml", "helpop.yml", "suggestions.yml", "server.yml", "discord.yml");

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

    /** Persists one GUI-edited value atomically and publishes it to readers only after the file is saved. */
    public synchronized boolean setAndSave(String name, String path, Object value) {
        YamlConfiguration current = configs.get(name);
        if (current == null || path == null || path.isBlank()) return false;
        YamlConfiguration updated = new YamlConfiguration();
        try {
            updated.loadFromString(current.saveToString());
            updated.setDefaults(current.getDefaults());
            updated.set(path, value);
            File target = new File(plugin.getDataFolder(), name);
            Path temporary = target.toPath().resolveSibling(target.getName() + ".tmp");
            Files.writeString(temporary, updated.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            attachDefaults(name, updated);
            Map<String, YamlConfiguration> next = new HashMap<>(configs);
            next.put(name, updated);
            configs = Map.copyOf(next);
            return true;
        } catch (IOException | InvalidConfigurationException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not persist GUI configuration change in " + name, ex);
            try { Files.deleteIfExists(targetTemp(name)); } catch (IOException ignored) { }
            return false;
        }
    }

    private Path targetTemp(String name) {
        return new File(plugin.getDataFolder(), name).toPath().resolveSibling(name + ".tmp");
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
