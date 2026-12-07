package com.sourceadmin.core;

/** A feature module that can be enabled or disabled independently through modules.yml. */
public interface AdminModule {

    /** Unique id, used as key in modules.yml. */
    String id();

    /** False when a required optional plugin is missing; the module is then shown as unavailable and not started. */
    default boolean available() {
        return true;
    }

    void onEnable();

    void onDisable();
}
