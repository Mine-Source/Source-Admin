package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

import java.util.ArrayList;
import java.util.List;

/** Convenience base for modules: tracks registered listeners and services and cleans them up. */
public abstract class BaseModule implements AdminModule {

    protected final SourceAdmin plugin;
    private final List<Listener> listeners = new ArrayList<>();
    private final List<Class<?>> serviceTypes = new ArrayList<>();

    protected BaseModule(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    protected final <T> T provide(Class<T> type, T service) {
        plugin.services().register(type, service);
        serviceTypes.add(type);
        return service;
    }

    protected final void listen(Listener listener) {
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        listeners.add(listener);
    }

    protected abstract void start();

    protected void stop() {
    }

    @Override
    public final void onEnable() {
        try {
            start();
        } catch (RuntimeException | Error ex) {
            cleanup();
            throw ex;
        }
    }

    @Override
    public final void onDisable() {
        try {
            stop();
        } finally {
            cleanup();
        }
    }

    private void cleanup() {
        for (Listener listener : listeners) {
            HandlerList.unregisterAll(listener);
        }
        listeners.clear();
        for (Class<?> type : serviceTypes) {
            plugin.services().unregister(type);
        }
        serviceTypes.clear();
    }
}
