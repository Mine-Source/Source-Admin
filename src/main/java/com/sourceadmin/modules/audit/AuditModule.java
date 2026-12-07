package com.sourceadmin.modules.audit;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.AdminModule;
import com.sourceadmin.database.repository.AuditRepository;

public final class AuditModule implements AdminModule {

    private final SourceAdmin plugin;
    private final AuditRepository repository;

    public AuditModule(SourceAdmin plugin, AuditRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    @Override
    public String id() {
        return "audit";
    }

    @Override
    public void onEnable() {
        plugin.services().register(AuditService.class, new AuditService(repository, plugin.getLogger()));
    }

    @Override
    public void onDisable() {
        plugin.services().unregister(AuditService.class);
    }
}
