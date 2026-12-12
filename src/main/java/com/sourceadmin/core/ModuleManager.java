package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/** Registers modules and enables/disables them according to modules.yml. Main thread only. */
public final class ModuleManager {

    public record ModuleInfo(String id, boolean active, boolean available) {
    }

    private static final class Entry {
        private final AdminModule module;
        private boolean active;

        private Entry(AdminModule module) {
            this.module = module;
        }
    }

    private final SourceAdmin plugin;
    private final Map<String, Entry> modules = new LinkedHashMap<>();

    public ModuleManager(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    public void register(AdminModule module) {
        java.util.Objects.requireNonNull(module, "module");
        String id = module.id();
        if (id == null || !id.matches("[a-z][a-z0-9_-]{0,31}")) {
            throw new IllegalArgumentException("Invalid module id: " + id);
        }
        if (modules.containsKey(id)) {
            throw new IllegalStateException("Duplicate module id: " + id);
        }
        modules.put(id, new Entry(module));
    }

    /** Starts or stops each module so it matches modules.yml. */
    public void applyConfiguration() {
        FileConfiguration cfg = plugin.configuration().get("modules.yml");
        for (Entry entry : modules.values()) {
            boolean wanted = cfg.getBoolean("modules." + entry.module.id() + ".enabled", true);
            if (wanted && !entry.module.available()) {
                if (entry.active) {
                    stop(entry);
                }
                continue;
            }
            if (wanted && !entry.active) {
                start(entry);
            } else if (!wanted && entry.active) {
                stop(entry);
            }
        }
    }

    private void start(Entry entry) {
        try {
            entry.module.onEnable();
            entry.active = true;
            plugin.getLogger().info("Module enabled: " + entry.module.id());
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Module '" + entry.module.id() + "' failed to enable", ex);
        }
    }

    private void stop(Entry entry) {
        try {
            entry.module.onDisable();
            plugin.getLogger().info("Module disabled: " + entry.module.id());
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Module '" + entry.module.id() + "' failed to disable cleanly", ex);
        } finally {
            entry.active = false;
        }
    }

    public void disableAll() {
        List<Entry> reversed = new ArrayList<>(modules.values());
        Collections.reverse(reversed);
        for (Entry entry : reversed) {
            if (entry.active) {
                stop(entry);
            }
        }
    }

    public boolean isActive(String id) {
        Entry entry = modules.get(id);
        return entry != null && entry.active;
    }

    public List<ModuleInfo> list() {
        List<ModuleInfo> result = new ArrayList<>();
        for (Entry entry : modules.values()) {
            result.add(new ModuleInfo(entry.module.id(), entry.active, entry.module.available()));
        }
        return result;
    }
}
