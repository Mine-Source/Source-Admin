package com.sourceadmin.api.internal;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.api.AddonLifecycleException;
import com.sourceadmin.api.SourceAdminAddon;
import com.sourceadmin.api.SourceAdminApi;
import com.sourceadmin.core.ModuleManager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Bukkit-thread-confined implementation of the public addon API. */
public final class SourceAdminApiImpl implements SourceAdminApi, Listener, AutoCloseable {
    private record Registration(Plugin owner, SourceAdminAddon addon) {}
    private final SourceAdmin plugin;
    private final Map<String, Registration> addons = new LinkedHashMap<>();
    private boolean closed;

    public SourceAdminApiImpl(SourceAdmin plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override public int apiVersion() { return API_VERSION; }
    @Override public String pluginVersion() { return plugin.getPluginMeta().getVersion(); }
    @Override public boolean isModuleEnabled(String id) {
        requirePrimaryThread();
        return id != null && plugin.modules().isActive(id);
    }

    @Override
    public java.util.Optional<com.sourceadmin.api.PunishmentCapabilities> punishmentCapabilities() {
        requirePrimaryThread();
        return plugin.service(com.sourceadmin.modules.punishments.PunishmentService.class)
                .map(com.sourceadmin.modules.punishments.PunishmentService::capabilities);
    }

    @Override
    public Set<String> enabledModules() {
        requirePrimaryThread();
        Set<String> result = new LinkedHashSet<>();
        for (ModuleManager.ModuleInfo module : plugin.modules().list()) {
            if (module.active()) result.add(module.id());
        }
        return Set.copyOf(result);
    }

    @Override
    public void registerAddon(Plugin owner, SourceAdminAddon addon) {
        requirePrimaryThread();
        if (closed || !plugin.isEnabled()) throw new IllegalStateException("SourceAdmin API is shutting down");
        if (owner == null || addon == null || owner == plugin || !owner.isEnabled()) {
            throw new IllegalArgumentException("Addon owner must be another enabled plugin");
        }
        String id = addon.id();
        if (id == null || !id.matches("[a-z][a-z0-9._-]{0,47}")) {
            throw new IllegalArgumentException("Invalid addon ID: " + id);
        }
        if (plugin.modules().list().stream().anyMatch(module -> module.id().equals(id))) {
            throw new IllegalStateException("Addon ID is reserved by a built-in module: " + id);
        }
        if (addons.containsKey(id)) throw new IllegalStateException("Addon ID is already registered: " + id);
        Registration registration = new Registration(owner, addon);
        addons.put(id, registration);
        try {
            addon.onEnable(this);
        } catch (RuntimeException | LinkageError error) {
            addons.remove(id, registration);
            try { addon.onDisable(); } catch (RuntimeException | LinkageError cleanup) { error.addSuppressed(cleanup); }
            throw new AddonLifecycleException("Addon failed to enable: " + id, error);
        }
        plugin.getLogger().info("External addon enabled: " + id + " (" + owner.getName() + ")");
    }

    @Override
    public boolean unregisterAddon(Plugin owner, String id) {
        requirePrimaryThread();
        Registration registration = addons.get(id);
        if (registration == null || registration.owner() != owner) return false;
        disable(id, registration);
        return true;
    }

    @Override public Set<String> registeredAddons() {
        requirePrimaryThread();
        return Set.copyOf(addons.keySet());
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        requirePrimaryThread();
        Plugin owner = event.getPlugin();
        for (Map.Entry<String, Registration> entry : Map.copyOf(addons).entrySet()) {
            if (entry.getValue().owner() == owner) disable(entry.getKey(), entry.getValue());
        }
    }

    private void disable(String id, Registration registration) {
        if (!addons.remove(id, registration)) return;
        try {
            registration.addon().onDisable();
        } catch (RuntimeException | LinkageError error) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "External addon failed to disable: " + id, error);
        }
        plugin.getLogger().info("External addon disabled: " + id);
    }

    private void requirePrimaryThread() {
        if (!plugin.getServer().isPrimaryThread()) {
            throw new IllegalStateException("SourceAdmin addon lifecycle must run on the primary thread");
        }
    }

    @Override
    public void close() {
        if (closed) return;
        requirePrimaryThread();
        closed = true;
        for (Map.Entry<String, Registration> entry : Map.copyOf(addons).entrySet()) {
            disable(entry.getKey(), entry.getValue());
        }
        org.bukkit.event.HandlerList.unregisterAll(this);
    }
}
