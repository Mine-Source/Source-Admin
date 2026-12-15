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
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Administrative presentation layer over a specialist punishment provider.
 * The provider exclusively owns enforcement, persistence, expiration and player-facing sanction feedback.
 */
public final class PunishmentService {

    private final SourceAdmin plugin;
    private final PunishmentBackend backend;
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

    public PunishmentCapabilities capabilities() {
        return backend.capabilities();
    }

    public boolean setCommandAlias(CommandSender actor, String action, String command) {
        if (!plugin.permissions().require(actor, Permissions.PUNISHMENTS_CONFIGURE)) return false;
        String provider = backend.providerId().toLowerCase(java.util.Locale.ROOT);
        String key = action == null ? "" : action.trim().toLowerCase(java.util.Locale.ROOT);
        String value = command == null ? "" : command.trim();
        boolean resetToDefault = value.equalsIgnoreCase("default");
        if (!List.of("ban", "tempban", "unban", "mute", "tempmute", "unmute", "kick", "warn").contains(key)) {
            plugin.languages().send(actor, "punish.provider.command-invalid");
            return false;
        }
        String pattern = switch (provider) {
            case "litebans" -> "litebans:[A-Za-z0-9_-]{1,64}";
            case "advancedban" -> "[A-Za-z0-9_-]{1,64}";
            case "libertybans" -> "libertybans:[A-Za-z0-9_-]{1,64}(?:\\s+[A-Za-z0-9_-]{1,64})?";
            default -> "(?!)";
        };
        if (!resetToDefault && !value.matches(pattern)) {
            plugin.languages().send(actor, "punish.provider.command-invalid");
            return false;
        }
        boolean saved = plugin.configuration().setAndSave("punishments.yml",
                "provider-commands." + provider + "." + key, resetToDefault ? null : value);
        if (!saved) {
            plugin.languages().send(actor, "messages.internal-error");
            return false;
        }
        plugin.audit().ifPresent(audit -> audit.log(actor, "punishment.provider.command.configure", null,
                provider + "." + key + "=" + (resetToDefault ? "default" : value)));
        plugin.languages().send(actor, "punish.provider.command-saved");
        return true;
    }

    public String commandSummary() {
        String path = "provider-commands." + backend.providerId();
        List<String> values = new java.util.ArrayList<>();
        for (String action : List.of("ban", "tempban", "unban", "mute", "tempmute", "unmute", "kick", "warn")) {
            String command = cfg().getString(path + "." + action);
            if (command != null && !command.isBlank()) values.add(action + "=" + command);
        }
        return values.isEmpty() ? "provider defaults" : String.join(" · ", values);
    }

    private static String permissionFor(Type type) {
        return switch (type) {
            case BAN -> Permissions.PUNISH_BAN;
            case MUTE -> Permissions.PUNISH_MUTE;
            case KICK -> Permissions.PUNISH_KICK;
            case WARN -> Permissions.PUNISH_WARN;
        };
    }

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

    public String reasonText(String reasonId) {
        String label = cfg().getString("reasons." + reasonId + ".label", reasonId);
        if (label.startsWith("lang:")) {
            Component component = plugin.languages().componentFor(plugin.languages().defaultLanguage(),
                    label.substring(5), Placeholders.EMPTY);
            return PlainTextComponentSerializer.plainText().serialize(component);
        }
        return label;
    }

    public String presetDurationInput(String reasonId, Type type) {
        return cfg().getString("reasons." + reasonId + "." + type.name().toLowerCase(java.util.Locale.ROOT), "permanent");
    }

    public boolean presetDurationValid(String reasonId, Type type) {
        String value = presetDurationInput(reasonId, type);
        if ("permanent".equalsIgnoreCase(value) || DurationParser.parse(value).isPresent()) {
            return true;
        }
        String key = reasonId + ":" + type.name();
        if (invalidPresetWarnings.add(key)) {
            plugin.getLogger().warning("Invalid provider duration preset at punishments.yml reasons."
                    + reasonId + "." + type.name().toLowerCase(java.util.Locale.ROOT) + ": " + value
                    + ". The preset is disabled instead of silently becoming permanent.");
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

    /** Requests an action from the provider; SourceAdmin never performs the sanction itself. */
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

        String cleaned = cleanReason(reason);
        long now = System.currentTimeMillis();
        final Long expires;
        try {
            expires = Punishment.expiryAt(type, now, durationMillis);
        } catch (IllegalArgumentException | ArithmeticException ex) {
            plugin.languages().send(actor, "punish.msg.bad-duration",
                    Placeholders.of("input", String.valueOf(durationMillis)));
            return;
        }

        UUID actorUuid = actor instanceof Player player ? player.getUniqueId() : null;
        Punishment draft = new Punishment(0L, target.uuid(), target.name(), type, cleaned, actorUuid,
                actor.getName(), now, expires, true, null, null, null);
        CompletableFuture<Optional<Punishment>> result = (type == Type.BAN || type == Type.MUTE)
                ? backend.createExclusive(draft, now)
                : backend.record(draft).thenApply(Optional::of);

        result.whenComplete((stored, error) -> plugin.sync(() -> {
            if (error != null) {
                plugin.getLogger().log(java.util.logging.Level.WARNING,
                        "Specialist provider operation failed (" + backend.providerId() + ")", error);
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

    /** Records staff-facing feedback only; the specialist provider handles the target player. */
    private void applied(CommandSender actor, Target target, Punishment punishment) {
        Placeholders placeholders = describe(punishment);
        String type = punishment.type().name().toLowerCase(java.util.Locale.ROOT);
        String message = "punish.msg." + type + (punishment.temporary() ? "-temp" : "");
        plugin.languages().send(actor, message, placeholders);
        if (actor instanceof Player player) {
            plugin.sounds().play(player, "success");
        }
        plugin.notifications().notifyStaff(Permissions.PUNISH_NOTIFY,
                actor instanceof Player player ? player.getUniqueId() : null,
                "punish.notify." + type, placeholders);
        plugin.audit().ifPresent(audit -> audit.log(actor, "punishment." + type, punishment.uuid(),
                "#" + punishment.id() + " " + punishment.reason()
                        + (punishment.temporary() ? " until " + DateUtil.format(punishment.expiresAt()) : "")));
        plugin.discord().send("punishments", "Punishment event #" + punishment.id() + " recorded (" + punishment.type()
                + "). Player identity and reason are available only in the permission-gated in-game history.");
        backend.count(punishment.uuid(), punishment.type()).thenAccept(count -> {
            if (count > 1) {
                plugin.sync(() -> plugin.notifications().notifyStaff(Permissions.PUNISH_NOTIFY, null,
                        "punish.notify.repeat", placeholders.with("count", String.valueOf(count))));
            }
        });
    }

    private Placeholders describe(Punishment punishment) {
        long now = System.currentTimeMillis();
        return Placeholders.of("player", punishment.name(), "reason", punishment.reason(),
                "by", punishment.actorName(), "id", String.valueOf(punishment.id()),
                "type", punishment.type().name(), "date", DateUtil.format(punishment.createdAt()),
                "expires", punishment.expiresAt() == null ? "-" : DateUtil.format(punishment.expiresAt()),
                "remaining", punishment.expiresAt() == null ? "-"
                        : DurationParser.format(punishment.expiresAt() - now));
    }

    public void revoke(CommandSender actor, Target target, Type type, String reason) {
        String permission = type == Type.BAN ? Permissions.PUNISH_UNBAN : Permissions.PUNISH_UNMUTE;
        if (!plugin.permissions().require(actor, permission)) {
            return;
        }
        String cleaned = cleanReason(reason);
        backend.revoke(target.uuid(), target.name(), type,
                actor instanceof org.bukkit.entity.Player player ? player.getUniqueId() : null,
                actor.getName(), cleaned, System.currentTimeMillis())
                .whenComplete((changed, error) -> plugin.sync(() -> {
                    if (error != null) {
                        plugin.getLogger().log(java.util.logging.Level.WARNING,
                                "Specialist provider revocation failed (" + backend.providerId() + ")", error);
                        plugin.languages().send(actor, "messages.internal-error");
                        return;
                    }
                    if (!changed) {
                        plugin.languages().send(actor,
                                type == Type.BAN ? "punish.msg.not-banned" : "punish.msg.not-muted",
                                Placeholders.of("player", target.name()));
                        return;
                    }
                    Placeholders placeholders = Placeholders.of("player", target.name(),
                            "by", actor.getName(), "reason", cleaned);
                    String action = type == Type.BAN ? "unban" : "unmute";
                    plugin.languages().send(actor, "punish.msg." + action, placeholders);
                    plugin.notifications().notifyStaff(Permissions.PUNISH_NOTIFY,
                            actor instanceof Player player ? player.getUniqueId() : null,
                            "punish.notify." + action, placeholders);
                    plugin.audit().ifPresent(audit -> audit.log(actor, "punishment." + action, target.uuid(), cleaned));
                    plugin.discord().send("punishments", "Punishment event recorded: " + action.toUpperCase(java.util.Locale.ROOT)
                            + ". Player identity and reason are available only in the permission-gated in-game history.");
                }));
    }
}
