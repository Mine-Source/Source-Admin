package com.sourceadmin.modules.punishments;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;

/** Optional administrative interface over exactly one verified specialist provider. */
public final class PunishmentModule extends BaseModule {
    private PunishmentService service;
    public PunishmentModule(SourceAdmin plugin) { super(plugin); }
    @Override public String id() { return "punishments"; }

    @Override
    protected void start() {
        if (!plugin.punishmentAdapterAvailable() || plugin.externalPunishmentProviders().size() != 1
                || !plugin.externalPunishmentProviders().contains(plugin.activePunishmentProvider())) {
            throw new IllegalStateException("Punishment integration requires one explicitly accepted provider version");
        }
        PunishmentBackend backend = switch (plugin.activePunishmentProvider()) {
            case "LiteBans" -> new LiteBansPunishmentBackend(plugin);
            case "AdvancedBan" -> new AdvancedBanPunishmentBackend(plugin,
                    plugin.getServer().getPluginManager().getPlugin("AdvancedBan"));
            case "LibertyBans" -> new LibertyBansPunishmentBackend(plugin);
            default -> throw new IllegalStateException("No adapter for selected punishment provider");
        };
        service = provide(PunishmentService.class, new PunishmentService(plugin, backend));
    }
    @Override protected void stop() { service = null; }
}
