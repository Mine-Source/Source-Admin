package com.sourceadmin.modules.server;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;
import com.sourceadmin.modules.world.WorldService;

/** Server control, maintenance, restart and performance. Depends on the world module's service. */
public final class ServerModule extends BaseModule {

    private ShutdownService shutdown;
    private MaintenanceService maintenance;

    public ServerModule(SourceAdmin plugin) {
        super(plugin);
    }

    @Override
    public String id() {
        return "server";
    }

    @Override
    protected void start() {
        WorldService worlds = plugin.service(WorldService.class).orElseGet(() -> new WorldService(plugin));
        provide(ServerService.class, new ServerService(plugin, worlds));
        maintenance = provide(MaintenanceService.class, new MaintenanceService(plugin));
        shutdown = provide(ShutdownService.class, new ShutdownService(plugin));
        listen(new MaintenanceListener(plugin, maintenance));
    }

    @Override
    protected void stop() {
        if (shutdown != null) shutdown.stop();
        if (maintenance != null) maintenance.stop();
    }
}
