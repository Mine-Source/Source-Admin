package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/** Registers modules and enables/disables them according to modules.yml. Main thread only. */
public final class ModuleManager {

    public record ModuleInfo(String id, boolean active, boolean available) { }

    private static final class Entry {
        private final AdminModule module;
        private boolean active;
        private Entry(AdminModule module) { this.module = module; }
    }

    private final SourceAdmin plugin;
    private final Map<String, Entry> modules = new LinkedHashMap<>();

    public ModuleManager(SourceAdmin plugin) { this.plugin = plugin; }

    public void register(AdminModule module) {
        java.util.Objects.requireNonNull(module, "module");
        String id = module.id();
        if (id == null || !id.matches("[a-z][a-z0-9_-]{0,31}")) {
            throw new IllegalArgumentException("Invalid module id: " + id);
        }
        if (modules.containsKey(id)) throw new IllegalStateException("Duplicate module id: " + id);
        modules.put(id, new Entry(module));
    }

    /** Starts or stops each module so it matches modules.yml. */
    public void applyConfiguration() {
        FileConfiguration cfg = plugin.configuration().get("modules.yml");
        for (Entry entry : modules.values()) {
            boolean wanted = cfg.getBoolean("modules." + entry.module.id() + ".enabled", true);
            if (wanted && !entry.module.available()) {
                if (entry.active) stop(entry);
                continue;
            }
            if (wanted && !entry.active) start(entry);
            else if (!wanted && entry.active) stop(entry);
        }
    }

    /**
     * Changes a module live from the administration GUI. The configuration is written to a
     * sibling temporary file and atomically replaced before lifecycle callbacks run. If startup
     * fails, the old persisted setting is restored; unavailable modules cannot be enabled.
     */
    public boolean setEnabled(CommandSender actor, String id, boolean enabled) {
        if (!plugin.permissions().require(actor, Permissions.MODULES_MANAGE)) return false;
        Entry entry = modules.get(id);
        if (entry == null || (enabled && !entry.module.available())) return false;
        if (entry.active == enabled) return true;

        FileConfiguration cfg = plugin.configuration().get("modules.yml");
        String path = "modules." + id + ".enabled";
        boolean previous = cfg.getBoolean(path, true);
        cfg.set(path, enabled);
        try {
            persistModules(cfg);
        } catch (IOException ex) {
            cfg.set(path, previous);
            plugin.getLogger().log(Level.SEVERE, "Could not persist modules.yml; module '" + id + "' was not changed.", ex);
            plugin.languages().send(actor, "messages.internal-error");
            return false;
        }

        boolean lifecycleSucceeded = enabled ? start(entry) : stop(entry);
        boolean applied = lifecycleSucceeded && entry.active == enabled;
        if (!applied) {
            cfg.set(path, previous);
            try {
                persistModules(cfg);
                // Reconcile only when the lifecycle callback actually changed runtime state.
                if (previous && !entry.active) start(entry);
                else if (!previous && entry.active) stop(entry);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE,
                        "Could not roll back modules.yml after lifecycle failure for '" + id + "'.", ex);
            }
            plugin.languages().send(actor, "messages.internal-error");
            return false;
        }

        plugin.audit().ifPresent(a -> a.log(actor, "modules.toggle", null, id + "=" + enabled));
        plugin.languages().send(actor, "modules.msg.changed",
                com.sourceadmin.utilities.Placeholders.of("module", id,
                        "state", plugin.languages().template(actor instanceof org.bukkit.entity.Player p ? p : null,
                                enabled ? "gui.state.on" : "gui.state.off")));
        return true;
    }

    private void persistModules(FileConfiguration cfg) throws IOException {
        File targetFile = new File(plugin.getDataFolder(), "modules.yml");
        Path target = targetFile.toPath().toAbsolutePath();
        Path parent = target.getParent();
        if (parent != null) Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, "modules-", ".yml.tmp");
        boolean moved = false;
        try {
            cfg.save(temporary.toFile());
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } finally {
            if (!moved) Files.deleteIfExists(temporary);
        }
    }

    private boolean start(Entry entry) {
        if (entry.active) return true;
        try {
            entry.module.onEnable();
            entry.active = true;
            plugin.getLogger().info("Module enabled: " + entry.module.id());
            return true;
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Module '" + entry.module.id() + "' failed to enable", ex);
            // onEnable may have registered listeners, tasks or services before failing.
            // Give the module a chance to release partial resources before reporting failure.
            try {
                entry.module.onDisable();
            } catch (Exception cleanup) {
                ex.addSuppressed(cleanup);
                plugin.getLogger().log(Level.SEVERE,
                        "Module '" + entry.module.id() + "' also failed to clean up after startup failure.", cleanup);
            }
            entry.active = false;
            return false;
        }
    }

    private boolean stop(Entry entry) {
        if (!entry.active) return true;
        try {
            entry.module.onDisable();
            entry.active = false;
            plugin.getLogger().info("Module disabled: " + entry.module.id());
            return true;
        } catch (Exception ex) {
            // BaseModule guarantees listener/service cleanup in a finally block even when its
            // stop hook fails. Mark the runtime inactive so setEnabled can roll back the saved
            // configuration and attempt to restore the previous enabled state.
            entry.active = false;
            plugin.getLogger().log(Level.SEVERE, "Module '" + entry.module.id() + "' failed to disable cleanly", ex);
            return false;
        }
    }

    public void disableAll() {
        List<Entry> reversed = new ArrayList<>(modules.values());
        Collections.reverse(reversed);
        for (Entry entry : reversed) if (entry.active) stop(entry);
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
