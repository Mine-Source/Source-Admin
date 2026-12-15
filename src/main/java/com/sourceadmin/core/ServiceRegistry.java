package com.sourceadmin.core;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Registry for services provided by modules. Absent services mean the module is disabled. */
public final class ServiceRegistry {

    private final Map<Class<?>, Object> services = new ConcurrentHashMap<>();

    public <T> void register(Class<T> type, T service) {
        java.util.Objects.requireNonNull(type, "type");
        java.util.Objects.requireNonNull(service, "service");
        if (!type.isInstance(service)) {
            throw new IllegalArgumentException("Service does not implement " + type.getName());
        }
        if (services.putIfAbsent(type, service) != null) {
            throw new IllegalStateException("Service already registered: " + type.getName());
        }
    }

    public <T> Optional<T> get(Class<T> type) {
        java.util.Objects.requireNonNull(type, "type");
        return Optional.ofNullable(type.cast(services.get(type)));
    }

    public void unregister(Class<?> type) {
        services.remove(type);
    }
}
