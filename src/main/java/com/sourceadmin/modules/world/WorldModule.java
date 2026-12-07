package com.sourceadmin.modules.world;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;

public final class WorldModule extends BaseModule {

    public WorldModule(SourceAdmin plugin) {
        super(plugin);
    }

    @Override
    public String id() {
        return "world";
    }

    @Override
    protected void start() {
        provide(WorldService.class, new WorldService(plugin));
    }
}
