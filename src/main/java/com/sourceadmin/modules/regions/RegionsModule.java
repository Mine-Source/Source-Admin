package com.sourceadmin.modules.regions;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;
import com.sourceadmin.integrations.worldguard.WorldGuardBridge;

/** WorldGuard region manager. Available only when WorldGuard and WorldEdit are both installed and enabled. */
public final class RegionsModule extends BaseModule {

    public RegionsModule(SourceAdmin plugin) {
        super(plugin);
    }

    @Override
    public String id() {
        return "regions";
    }

    @Override
    public boolean available() {
        return plugin.integrations().isAvailable("WorldGuard") && plugin.integrations().isAvailable("WorldEdit");
    }

    @Override
    protected void start() {
        provide(RegionService.class, new RegionService(plugin, new WorldGuardBridge(plugin.getLogger())));
    }
}
