package com.sourceadmin.modules.punishments;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;
import org.bukkit.scheduler.BukkitTask;

public final class PunishmentModule extends BaseModule {

    private BukkitTask housekeeping;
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
        PunishmentBackend backend = new LiteBansPunishmentBackend(plugin);
        service = provide(PunishmentService.class, new PunishmentService(plugin, backend));
        PunishmentService startedService = service;
        listen(new PunishmentListener(plugin, startedService));
        expireSafely(backend, "startup");
        housekeeping = plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin,
                () -> expireSafely(backend, "scheduled cleanup"), 6000L, 6000L);
        // Players already online (module enabled after startup or via reload) need their mute loaded.
        for (org.bukkit.entity.Player player : plugin.getServer().getOnlinePlayers()) {
            final java.util.UUID uuid = player.getUniqueId();
            backend.findEffective(uuid, Punishment.Type.MUTE, System.currentTimeMillis())
                    .whenComplete((mute, error) -> plugin.sync(() -> {
                        if (error != null) {
                            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                                    "Could not load the active mute for online player " + uuid, error);
                            return;
                        }
                        if (service == startedService && plugin.getServer().getPlayer(uuid) != null) {
                            mute.ifPresent(startedService::loadMute);
                        }
                    }));
        }
    }

    private void expireSafely(PunishmentBackend backend, String source) {
        long now = System.currentTimeMillis();
        try {
            backend.expireDue(now).whenComplete((expired, error) -> {
                if (error != null) {
                    plugin.getLogger().log(java.util.logging.Level.SEVERE,
                            "Punishment expiry failed during " + source + ".", error);
                    return;
                }
                PunishmentService current = service;
                if (current != null) {
                    plugin.sync(() -> current.expireCachedMutes(now));
                }
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Could not schedule punishment expiry during " + source + ".", ex);
        }
    }

    @Override
    protected void stop() {
        if (housekeeping != null) {
            housekeeping.cancel();
            housekeeping = null;
        }
        if (service != null) {
            service.clearGlobalMuteMarkers();
            service = null;
        }
    }
}
