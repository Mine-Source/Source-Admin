package com.sourceadmin.modules.staff;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;

public final class StaffModule extends BaseModule {

    private StaffService service;

    public StaffModule(SourceAdmin plugin) {
        super(plugin);
    }

    @Override
    public String id() {
        return "staff";
    }

    @Override
    protected void start() {
        service = provide(StaffService.class, new StaffService(plugin, new StaffModeRepository(plugin.database())));
        listen(new StaffListener(plugin, service));
        for (org.bukkit.entity.Player player : plugin.getServer().getOnlinePlayers()) {
            service.restoreFromDatabase(player);
        }
        for (org.bukkit.entity.Player player : plugin.getServer().getOnlinePlayers()) {
            service.restoreFromDatabase(player);
        }
    }

    @Override
    protected void stop() {
        if (service != null) {
            service.exitAll();
        }
    }
}
