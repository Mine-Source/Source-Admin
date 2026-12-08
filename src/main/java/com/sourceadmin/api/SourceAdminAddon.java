package com.sourceadmin.api;

/** Lifecycle contract for an external SourceAdmin extension. */
public interface SourceAdminAddon {
    /** Stable lowercase ID matching [a-z][a-z0-9._-]{0,47}. */
    String id();
    void onEnable(SourceAdminApi api);
    void onDisable();
}
