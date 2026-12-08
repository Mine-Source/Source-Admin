package com.sourceadmin.modules.punishments;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;

/** Optional administrative interface over a verified specialist provider. */
public final class PunishmentModule extends BaseModule {

    private PunishmentService service;

    public PunishmentModule(SourceAdmin plugin) {
        super(plugin);
    }

    @Override
    public String id() {
        return "punishments";
    }

    @Override
    protected void start() {
        if (!plugin.externalPunishmentProviders().equals(java.util.List.of("LiteBans"))) {
            throw new IllegalStateException("Punishment integration requires LiteBans as the sole supported provider");
        }
        service = provide(PunishmentService.class,
                new PunishmentService(plugin, new LiteBansPunishmentBackend(plugin)));
    }

    @Override
    protected void stop() {
        service = null;
    }
}
