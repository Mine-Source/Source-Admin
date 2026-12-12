package com.minesource.sourceadminprobe;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.modules.punishments.AdvancedBanPunishmentBackend;
import com.sourceadmin.modules.punishments.LibertyBansPunishmentBackend;
import com.sourceadmin.modules.punishments.LiteBansPunishmentBackend;
import com.sourceadmin.modules.punishments.Punishment;
import com.sourceadmin.modules.punishments.PunishmentBackend;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** CI-only test driver for real punishment provider releases on Paper. */
public final class ProviderBackendProbe extends JavaPlugin {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player actor)) {
            sender.sendMessage("Run this probe from the online StaffProbe player.");
            return true;
        }
        SourceAdmin sourceAdmin = (SourceAdmin) Bukkit.getPluginManager().getPlugin("SourceAdmin");
        if (sourceAdmin != null && "AdvancedBan".equals(sourceAdmin.activePunishmentProvider())) {
            // AdvancedBan 2.3.0 checks these nodes itself; explicitly model a configured staff role
            // instead of assuming Bukkit OP grants permission nodes that AdvancedBan does not register.
            for (String permission : new String[]{"ab.ban.perma", "ab.ban.temp", "ab.ban.undo",
                    "ab.mute.perma", "ab.mute.temp", "ab.mute.undo", "ab.warn.perma"}) {
                actor.addAttachment(this, permission, true);
                if (!actor.hasPermission(permission)) {
                    throw new IllegalStateException("Could not grant CI staff permission: " + permission);
                }
            }
            actor.sendMessage("ADVANCEDBAN_STAFF_PERMISSIONS_OK");
        }
        new Thread(() -> runProbe(actor.getUniqueId(), actor.getName()), "sourceadmin-provider-probe").start();
        sender.sendMessage("Starting SourceAdmin provider integration probe...");
        return true;
    }

    private void runProbe(UUID actorUuid, String actorName) {
        try {
            SourceAdmin owner = (SourceAdmin) Bukkit.getPluginManager().getPlugin("SourceAdmin");
            if (owner == null || !owner.isEnabled() || !owner.punishmentAdapterAvailable()) {
                throw new IllegalStateException("SourceAdmin did not activate a verified provider adapter");
            }
            String selected = owner.activePunishmentProvider();
            Plugin provider = Bukkit.getPluginManager().getPlugin(selected);
            if (provider == null || !provider.isEnabled()) throw new IllegalStateException("Provider is not enabled: " + selected);

            PunishmentBackend backend = switch (selected) {
                case "AdvancedBan" -> new AdvancedBanPunishmentBackend(owner, provider);
                case "LibertyBans" -> new LibertyBansPunishmentBackend(owner);
                case "LiteBans" -> new LiteBansPunishmentBackend(owner);
                default -> throw new IllegalStateException("Unexpected provider in matrix: " + selected);
            };

            UUID targetUuid = Bukkit.getOfflinePlayer("TargetProbe").getUniqueId();
            // Exercise mute/warn while TargetProbe is still connected; bans intentionally kick it.
            verifyMute(backend, targetUuid, actorUuid, actorName, "CI mute");
            verifyTemporaryMute(backend, targetUuid, actorUuid, actorName, "CI temporary mute");
            verifyWarn(backend, targetUuid, actorUuid, actorName, "CI warning");
            long now = System.currentTimeMillis();
            verifyBan(backend, targetUuid, actorUuid, actorName, now, null, "CI permanent ban");
            verifyBan(backend, targetUuid, actorUuid, actorName, System.currentTimeMillis(),
                    System.currentTimeMillis() + 120_000L, "CI temporary ban");

            getLogger().info("PROVIDER_BACKEND_PROBE_OK: " + selected
                    + " permanent/temp ban, unban, mute/unmute, warning, history and counts");
            Bukkit.getScheduler().runTask(this, () -> {
                Player actor = Bukkit.getPlayer(actorUuid);
                if (actor != null) actor.sendMessage("PROVIDER_BACKEND_PROBE_OK");
            });
        } catch (Throwable error) {
            getLogger().severe("PROVIDER_BACKEND_PROBE_FAILED: " + error);
            error.printStackTrace();
            Bukkit.getScheduler().runTask(this, () -> Bukkit.shutdown());
        }
    }

    private void verifyBan(PunishmentBackend backend, UUID target, UUID actor, String actorName,
                           long createdAt, Long expiresAt, String reason) throws Exception {
        Punishment draft = new Punishment(0L, target, "TargetProbe", Punishment.Type.BAN, reason,
                actor, actorName, createdAt, expiresAt, true, null, null, null);
        Optional<Punishment> created = backend.createExclusive(draft, createdAt).get(20, TimeUnit.SECONDS);
        check(created.isPresent(), reason + " was not accepted");
        check(backend.createExclusive(draft, createdAt + 1L).get(20, TimeUnit.SECONDS).isEmpty(),
                reason + " duplicate was not rejected");
        check(backend.findEffective(target, Punishment.Type.BAN, System.currentTimeMillis())
                .get(10, TimeUnit.SECONDS).isPresent(), reason + " not visible as active");
        check(backend.history(target, 100).get(10, TimeUnit.SECONDS).stream()
                .anyMatch(p -> p.type() == Punishment.Type.BAN && p.reason().equals(reason)),
                reason + " missing from provider history");
        check(backend.revoke(target, "TargetProbe", Punishment.Type.BAN, actorName,
                "CI revoke", System.currentTimeMillis()).get(20, TimeUnit.SECONDS),
                reason + " could not be revoked");
        check(backend.findEffective(target, Punishment.Type.BAN, System.currentTimeMillis())
                .get(10, TimeUnit.SECONDS).isEmpty(), reason + " remains active after unban");
    }

    private void verifyMute(PunishmentBackend backend, UUID target, UUID actor, String actorName,
                            String reason) throws Exception {
        long now = System.currentTimeMillis();
        Punishment draft = new Punishment(0L, target, "TargetProbe", Punishment.Type.MUTE, reason,
                actor, actorName, now, null, true, null, null, null);
        Optional<Punishment> created = backend.createExclusive(draft, now).get(20, TimeUnit.SECONDS);
        check(created.isPresent(), "mute was not accepted");
        check(backend.findEffective(target, Punishment.Type.MUTE, System.currentTimeMillis())
                .get(10, TimeUnit.SECONDS).isPresent(), "mute not visible as active");
        check(backend.revoke(target, "TargetProbe", Punishment.Type.MUTE, actorName,
                "CI unmute", System.currentTimeMillis()).get(20, TimeUnit.SECONDS), "mute could not be revoked");
        check(backend.findEffective(target, Punishment.Type.MUTE, System.currentTimeMillis())
                .get(10, TimeUnit.SECONDS).isEmpty(), "mute remains active after unmute");
    }

    private void verifyTemporaryMute(PunishmentBackend backend, UUID target, UUID actor, String actorName,
                                     String reason) throws Exception {
        long now = System.currentTimeMillis();
        Punishment draft = new Punishment(0L, target, "TargetProbe", Punishment.Type.MUTE, reason,
                actor, actorName, now, now + 120_000L, true, null, null, null);
        Optional<Punishment> created = backend.createExclusive(draft, now).get(20, TimeUnit.SECONDS);
        check(created.isPresent(), "temporary mute was not accepted");
        Punishment active = backend.findEffective(target, Punishment.Type.MUTE, System.currentTimeMillis())
                .get(10, TimeUnit.SECONDS).orElseThrow(() -> new IllegalStateException("temporary mute not active"));
        check(active.expiresAt() != null, "temporary mute lost its expiry");
        check(backend.revoke(target, "TargetProbe", Punishment.Type.MUTE, actorName,
                "CI temporary unmute", System.currentTimeMillis()).get(20, TimeUnit.SECONDS),
                "temporary mute could not be revoked");
        check(backend.findEffective(target, Punishment.Type.MUTE, System.currentTimeMillis())
                .get(10, TimeUnit.SECONDS).isEmpty(), "temporary mute remains active after unmute");
    }
    private void verifyWarn(PunishmentBackend backend, UUID target, UUID actor, String actorName,
                            String reason) throws Exception {
        long now = System.currentTimeMillis();
        Punishment draft = new Punishment(0L, target, "TargetProbe", Punishment.Type.WARN, reason,
                actor, actorName, now, null, true, null, null, null);
        Punishment created = backend.record(draft).get(20, TimeUnit.SECONDS);
        check(created != null && created.type() == Punishment.Type.WARN, "warning was not recorded");
        check(backend.count(target, Punishment.Type.WARN).get(10, TimeUnit.SECONDS) >= 1,
                "warning count was not updated");
        check(backend.history(target, 100).get(10, TimeUnit.SECONDS).stream()
                .anyMatch(p -> p.type() == Punishment.Type.WARN && p.reason().equals(reason)),
                "warning missing from history");
    }

    private void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
