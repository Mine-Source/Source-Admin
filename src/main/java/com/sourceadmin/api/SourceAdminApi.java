package com.sourceadmin.api;

import org.bukkit.plugin.Plugin;
import java.util.Set;

/**
 * Public, versioned integration contract for external SourceAdmin addons.
 * All methods except apiVersion() and pluginVersion() must be called on the server primary thread.
 */
public interface SourceAdminApi {
    int API_VERSION = 1;
    int apiVersion();
    String pluginVersion();
    boolean isModuleEnabled(String moduleId);
    Set<String> enabledModules();

    /** Active provider capabilities, or empty when the punishment module is unavailable. */
    java.util.Optional<PunishmentCapabilities> punishmentCapabilities();

    /**
     * Registers and enables an addon. Built-in module IDs are reserved. Lifecycle methods
     * must be called on the primary thread; owner disable automatically unregisters the addon.
     */
    void registerAddon(Plugin owner, SourceAdminAddon addon);
    boolean unregisterAddon(Plugin owner, String addonId);
    Set<String> registeredAddons();
}
