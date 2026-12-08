package com.sourceadmin.modules.punishments;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.modules.punishments.Punishment.Type;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.DurationParser;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Bans, mutes, kicks and warnings. Commands and menus both call {@link #punish}. All database work is
 * asynchronous; Bukkit interaction (kicking, messages) always happens on the main thread.
 */
public final class PunishmentService {

    private final SourceAdmin plugin;
    private final PunishmentBackend backend;
    private final Map<UUID, Punishment> activeMutes = new ConcurrentHashMap<>();
    private final Map<UUID, PermissionAttachment> muteAttachments = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> muteExpiryTasks = new ConcurrentHashMap<>();
    private final java.util.Set<String> invalidPresetWarnings = ConcurrentHashMap.newKeySet();

    public PunishmentService(SourceAdmin plugin, PunishmentBackend backend) {
        this.plugin = plugin;
        this.backend = backend;
    }

    private FileConfiguration cfg() {
        return plugin.configuration().get("punishments.yml");
    }

    public CompletableFuture<List<Punishment>> history(UUID uuid, int limit) {
        return backend.history(uuid, Math.max(1, Math.min(limit, 200)));
    }

    public String backendId() {
        return backend.providerId();
    }

    public com.sourceadmin.api.PunishmentCapabilities capabilities() {
        return backend.capabilities();
    }

    // ------------------------------------------------------------------ permissions

    private static String permissionFor(Type type) {
        return switch (type) {
            case BAN -> Permissions.PUNISH_BAN;
            case MUTE -> Permissions.PUNISH_MUTE;
            case KICK -> Permissions.PUNISH_KICK;
            case WARN -> Permissions.PUNISH_WARN;
        };
    }

    // ------------------------------------------------------------------ reasons

    public String defaultReason() {
        return cfg().getString("default-reason", "No reason specified");
    }

    public String cleanReason(String reason) {
        String text = reason == null ? "" : reason.trim();
        if (text.isEmpty()) {
            text = defaultReason();
        }
        int max = Math.max(10, cfg().getInt("max-reason-length", 200));
        return text.length() > max ? text.substring(0, max) : text;
    }

    /** Plain text of a configured reason label (translated in the server default language). */
    public String reasonText(String reasonId) {
        String label = cfg().getString("reasons." + reasonId + ".label", reasonId);
        if (label.startsWith("lang:")) {
            Component component = plugin.languages().componentFor(plugin.languages().defaultLanguage(),
                    label.substring(5), Placeholders.EMPTY);
            return PlainTextComponentSerializer.plainText().serialize(component);
        }
        return label;
    }

    /** Duration configured for a reason and type ("ban"/"mute"), or empty when permanent or not configured. */
    public String presetDurationInput(String reasonId, Type type) {
        return cfg().getString("reasons." + reasonId + "." + type.name().toLowerCase(java.util.Locale.ROOT), "permanent");
    }

    public boolean presetDurationValid(String reasonId, Type type) {
        String value = presetDurationInput(reasonId, type);
        if ("permanent".equalsIgnoreCase(value)) {
            return true;
        }
        if (DurationParser.parse(value).isPresent()) {
            return true;
        }
        String key = reasonId + ":" + type.name();
        if (invalidPresetWarnings.add(key)) {
            plugin.getLogger().warning("Invalid punishment duration in punishments.yml at reasons."
                    + reasonId + "." + type.name().toLowerCase(java.util.Locale.ROOT) + ": " + value
                    + ". This preset will be disabled instead of becoming a permanent punishment.");
        }
        return false;
    }

    public Optional<Long> presetDuration(String reasonId, Type type) {
        if (!presetDurationValid(reasonId, type)) {
            return Optional.empty();
        }
        return DurationParser.parse(presetDurationInput(reasonId, type));
    }

    public List<String> reasonIds() {
        return List.copyOf(plugin.configuration().childKeys("punishments.yml", "reasons"));
    }

    // ------------------------------------------------------------------ punishing

    /**
     * @param durationMillis null for permanent (BAN/MUTE) and ignored for KICK/WARN
     */
    public void punish(CommandSender actor, Target target, Type type, String reason, Long durationMillis) {
        if (!plugin.permissions().require(actor, permissionFor(type))) {
            return;
        }
        if (actor instanceof Player self && self.getUniqueId().equals(target.uuid())) {
            plugin.languages().send(actor, "punish.msg.self");
            return;
        }
        Player online = plugin.getServer().getPlayer(target.uuid());
        if (online != null && online.hasPermission(Permissions.PUNISH_EXEMPT)) {
            plugin.languages().send(actor, "punish.msg.exempt", Placeholders.of("player", target.name()));
            return;
        }
        if (type == Type.KICK && online == null) {
            plugin.languages().send(actor, "messages.player-offline");
            return;
        }
        final String cleaned = cleanReason(reason);
        final long now = System.currentTimeMillis();
        final Long expires;
        try {
            expires = Punishment.expiryAt(type, now, durationMillis);
        } catch (IllegalArgumentException | ArithmeticException ex) {
            plugin.languages().send(actor, "punish.msg.bad-duration",
                    Placeholders.of("input", String.valueOf(durationMillis)));
            return;
        }
        final boolean active = type == Type.BAN || type == Type.MUTE || type == Type.WARN;
        UUID actorUuid = actor instanceof Player p ? p.getUniqueId() : null;
        Punishment draft = new Punishment(0L, target.uuid(), target.name(), type, cleaned, actorUuid,
                actor.getName(), now, expires, active, null, null, null);

        CompletableFuture<Optional<Punishment>> result = (type == Type.BAN || type == Type.MUTE)
                ? backend.createExclusive(draft, now)
                : backend.record(draft).thenApply(Optional::of);

        result.whenComplete((stored, error) -> plugin.sync(() -> {
            if (error != null) {
                plugin.languages().send(actor, "messages.internal-error");
                return;
            }
            if (stored.isEmpty()) {
                plugin.languages().send(actor, type == Type.BAN ? "punish.msg.already-banned" : "punish.msg.already-muted",
                        Placeholders.of("player", target.name()));
                return;
            }
            applied(actor, target, stored.get());
        }));
    }

    /** Applies the effect of a stored punishment and informs everyone. Main thread. */
    private void applied(CommandSender actor, Target target, Punishment p) {
        Player online = plugin.getServer().getPlayer(target.uuid());
        Placeholders ph = describe(p);
        boolean providerHandlesPlayerEffects = "litebans".equals(backend.providerId());
        switch (p.type()) {
            case BAN -> {
                if (!providerHandlesPlayerEffects && online != null) {
                    online.kick(screen(online.getUniqueId(), "punish.screen.ban", p));
                }
            }
            case MUTE -> {
                activeMutes.put(p.uuid(), p);
                scheduleMuteExpiry(p);
                if (online != null) {
                    // Publish the Source ecosystem marker even when LiteBans owns chat enforcement.
                    applyGlobalMuteMarker(online);
                    if (!providerHandlesPlayerEffects) {
                        plugin.languages().send(online, "punish.msg.you-muted", ph);
                    }
                }
            }
            case KICK -> {
                if (!providerHandlesPlayerEffects && online != null) {
                    online.kick(screen(online.getUniqueId(), "punish.screen.kick", p));
                }
            }
            case WARN -> {
                if (!providerHandlesPlayerEffects && online != null) {
                    plugin.languages().send(online, "punish.msg.you-warned", ph);
                    plugin.sounds().play(online, "error");
                }
            }
        }
        String key = "punish.msg." + p.type().name().toLowerCase(java.util.Locale.ROOT) + (p.temporary() ? "-temp" : "");
        plugin.languages().send(actor, key, ph);
        if (actor instanceof Player player) {
            plugin.sounds().play(player, "success");
        }
        plugin.notifications().notifyStaff(Permissions.PUNISH_NOTIFY,
                actor instanceof Player player ? player.getUniqueId() : null, "punish.notify." + p.type().name().toLowerCase(java.util.Locale.ROOT), ph);
        plugin.audit().ifPresent(audit -> audit.log(actor, "punishment." + p.type().name().toLowerCase(java.util.Locale.ROOT),
                p.uuid(), "#" + p.id() + " " + p.reason() + (p.temporary() ? " until " + DateUtil.format(p.expiresAt()) : "")));
        plugin.discord().send("punishments", "Punishment " + p.type().name() + " applied to **" + target.name()
                + "** by **" + actor.getName() + "**. Reason: " + p.reason()
                + (p.temporary() ? " | Expires: " + DateUtil.format(p.expiresAt()) : " | Permanent"));
        backend.count(p.uuid(), p.type()).thenAccept(count -> {
            if (count > 1) {
                plugin.sync(() -> plugin.notifications().notifyStaff(Permissions.PUNISH_NOTIFY, null,
                        "punish.notify.repeat", ph.with("count", String.valueOf(count))));
            }
        });
    }

    private Placeholders describe(Punishment p) {
        long now = System.currentTimeMillis();
        return Placeholders.of("player", p.name(), "reason", p.reason(), "by", p.actorName(),
                "id", String.valueOf(p.id()), "type", p.type().name(),
                "date", DateUtil.format(p.createdAt()),
                "expires", p.expiresAt() == null ? "-" : DateUtil.format(p.expiresAt()),
                "remaining", p.expiresAt() == null ? "-" : DurationParser.format(p.expiresAt() - now));
    }

    private Component screen(UUID uuid, String key, Punishment p) {
        return plugin.languages().componentFor(plugin.languages().codeOf(uuid), key, describe(p));
    }

    // ------------------------------------------------------------------ revoking

    public void revoke(CommandSender actor, Target target, Type type, String reason) {
        String permission = type == Type.BAN ? Permissions.PUNISH_UNBAN : Permissions.PUNISH_UNMUTE;
        if (!plugin.permissions().require(actor, permission)) {
            return;
        }
        final String cleaned = cleanReason(reason);
        backend.revoke(target.uuid(), type, actor.getName(), cleaned, System.currentTimeMillis())
                .whenComplete((changed, error) -> plugin.sync(() -> {
                    if (error != null) {
                        plugin.languages().send(actor, "messages.internal-error");
                        return;
                    }
                    if (!changed) {
                        plugin.languages().send(actor, type == Type.BAN ? "punish.msg.not-banned" : "punish.msg.not-muted",
                                Placeholders.of("player", target.name()));
                        return;
                    }
                    if (type == Type.MUTE) {
                        activeMutes.remove(target.uuid());
                        cancelMuteExpiry(target.uuid());
                        removeGlobalMuteMarker(target.uuid());
                    }
                    Placeholders ph = Placeholders.of("player", target.name(), "by", actor.getName(), "reason", cleaned);
                    String name = type == Type.BAN ? "unban" : "unmute";
                    plugin.languages().send(actor, "punish.msg." + name, ph);
                    Player online = plugin.getServer().getPlayer(target.uuid());
                    if (online != null && type == Type.MUTE && !"litebans".equals(backend.providerId())) {
                        plugin.languages().send(online, "punish.msg.you-unmuted", ph);
                    }
                    plugin.notifications().notifyStaff(Permissions.PUNISH_NOTIFY,
                            actor instanceof Player player ? player.getUniqueId() : null, "punish.notify." + name, ph);
                    plugin.audit().ifPresent(audit -> audit.log(actor, "punishment." + name, target.uuid(), cleaned));
                    plugin.discord().send("punishments", "Punishment " + name.toUpperCase(java.util.Locale.ROOT)
                            + " applied to **" + target.name() + "** by **" + actor.getName() + "**. Reason: " + cleaned);
                }));
    }

    // ------------------------------------------------------------------ login and chat checks

    record LoginPunishments(Optional<Punishment> ban, Optional<Punishment> mute) {
    }

    /** Starts both provider lookups together so login verification has one bounded wait. */
    static CompletableFuture<LoginPunishments> findLoginPunishments(
            PunishmentBackend backend, UUID uuid, long now) {
        CompletableFuture<Optional<Punishment>> ban = backend.findEffective(uuid, Type.BAN, now);
        CompletableFuture<Optional<Punishment>> mute = backend.findEffective(uuid, Type.MUTE, now);
        return ban.thenCombine(mute, LoginPunishments::new);
    }

    /** Called on the async pre-login thread: returns the ban screen message if the player is banned. */
    public Optional<Component> checkLogin(UUID uuid) {
        long now = System.currentTimeMillis();
        try {
            LoginPunishments punishments = findLoginPunishments(backend, uuid, now).get(5, TimeUnit.SECONDS);
            // A player denied for a ban never joins, so do not retain their mute in the online cache.
            if (punishments.ban().isEmpty()) {
                punishments.mute().ifPresent(m -> activeMutes.put(uuid, m));
            }
            return punishments.ban().map(b -> screen(uuid, "punish.screen.ban", b));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Login punishment verification was interrupted for " + uuid + "; denying login to fail closed.", ex);
            return Optional.of(plugin.languages().componentFor(plugin.languages().defaultLanguage(),
                    "messages.internal-error", Placeholders.EMPTY));
        } catch (Exception ex) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Could not verify login punishments for " + uuid + "; denying login to fail closed.", ex);
            // Never let a database timeout or I/O error silently bypass an active ban.
            return Optional.of(plugin.languages().componentFor(plugin.languages().defaultLanguage(),
                    "messages.internal-error", Placeholders.EMPTY));
        }
    }

    /** @return the effective mute of the player, clearing it if it has expired */
    public Optional<Punishment> activeMute(UUID uuid) {
        Punishment mute = activeMutes.get(uuid);
        if (mute == null) {
            return Optional.empty();
        }
        long now = System.currentTimeMillis();
        if (mute.expired(now)) {
            if (Bukkit.isPrimaryThread()) {
                expireCachedMute(uuid, mute);
            } else {
                plugin.sync(() -> expireCachedMute(uuid, mute));
            }
            return Optional.empty();
        }
        return Optional.of(mute);
    }

    public Placeholders placeholders(Punishment p) {
        return describe(p);
    }

    /** Clears expired in-memory mute markers after the asynchronous database housekeeping pass. Main thread. */
    public void expireCachedMutes(long now) {
        activeMutes.forEach((uuid, mute) -> {
            if (mute.expired(now)) {
                expireCachedMute(uuid, mute);
            }
        });
    }

    private void expireCachedMute(UUID uuid, Punishment expected) {
        if (activeMutes.remove(uuid, expected)) {
            cancelMuteExpiry(uuid);
            removeGlobalMuteMarker(uuid);
        }
    }

    private void scheduleMuteExpiry(Punishment mute) {
        cancelMuteExpiry(mute.uuid());
        if (mute.expiresAt() == null) {
            return;
        }
        long remainingMillis = mute.expiresAt() - System.currentTimeMillis();
        if (remainingMillis <= 0L) {
            expireCachedMute(mute.uuid(), mute);
            return;
        }
        long ticks = Math.max(1L, remainingMillis / 50L + (remainingMillis % 50L == 0L ? 0L : 1L));
        BukkitTask task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Punishment current = activeMutes.get(mute.uuid());
            if (current != null && current.id() == mute.id()) {
                long now = System.currentTimeMillis();
                if (current.expired(now)) {
                    expireCachedMute(mute.uuid(), current);
                } else {
                    scheduleMuteExpiry(current);
                }
            }
        }, ticks);
        muteExpiryTasks.put(mute.uuid(), task);
    }

    private void cancelMuteExpiry(UUID uuid) {
        BukkitTask task = muteExpiryTasks.remove(uuid);
        if (task != null) {
            task.cancel();
        }
    }

    public void loadMute(Punishment mute) {
        activeMutes.put(mute.uuid(), mute);
        scheduleMuteExpiry(mute);
        Player online = plugin.getServer().getPlayer(mute.uuid());
        if (online != null) {
            applyGlobalMuteMarker(online);
        }
    }

    /** Applies the cross-plugin marker after login; all Bukkit permission work stays on the main thread. */
    public void syncGlobalMuteMarker(Player player) {
        Punishment mute = activeMutes.get(player.getUniqueId());
        if (mute != null && mute.effective(System.currentTimeMillis())) {
            scheduleMuteExpiry(mute);
            applyGlobalMuteMarker(player);
        } else {
            removeGlobalMuteMarker(player.getUniqueId());
        }
    }

    private void applyGlobalMuteMarker(Player player) {
        UUID uuid = player.getUniqueId();
        PermissionAttachment attachment = muteAttachments.computeIfAbsent(uuid, ignored -> player.addAttachment(plugin));
        attachment.setPermission("sourceadmin.muted", true);
    }

    private void removeGlobalMuteMarker(UUID uuid) {
        removeGlobalMuteMarker(uuid, plugin.getServer().getPlayer(uuid));
    }

    private void removeGlobalMuteMarker(UUID uuid, Player knownPlayer) {
        PermissionAttachment attachment = muteAttachments.remove(uuid);
        Player online = knownPlayer != null ? knownPlayer : plugin.getServer().getPlayer(uuid);
        if (attachment != null && online != null) {
            try {
                online.removeAttachment(attachment);
            } catch (IllegalArgumentException ignored) {
                // The server may already have discarded attachments during player/plugin teardown.
            }
        }
    }

    public void clearGlobalMuteMarkers() {
        for (UUID uuid : List.copyOf(muteExpiryTasks.keySet())) {
            cancelMuteExpiry(uuid);
        }
        for (UUID uuid : List.copyOf(muteAttachments.keySet())) {
            removeGlobalMuteMarker(uuid);
        }
        muteAttachments.clear();
    }

    public void forget(UUID uuid) {
        activeMutes.remove(uuid);
        cancelMuteExpiry(uuid);
        removeGlobalMuteMarker(uuid);
    }

    public void forget(Player player) {
        UUID uuid = player.getUniqueId();
        activeMutes.remove(uuid);
        cancelMuteExpiry(uuid);
        removeGlobalMuteMarker(uuid, player);
    }

    public boolean isMuted(UUID uuid) {
        return activeMute(uuid).isPresent();
    }
}
