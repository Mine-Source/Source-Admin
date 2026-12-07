package com.sourceadmin.commands;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.modules.punishments.Punishment.Type;
import com.sourceadmin.modules.punishments.PunishmentService;
import com.sourceadmin.utilities.DurationParser;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Optional;

/** /ban /tempban /mute /tempmute /kick /warn /unban /unmute. GUI and commands share PunishmentService. */
public final class PunishCommand extends BaseCommand {

    private final Type type;
    private final boolean temporary;
    private final boolean revoke;
    private final String usage;

    private PunishCommand(SourceAdmin plugin, String permission, Type type, boolean temporary, boolean revoke,
                          String usage) {
        super(plugin, permission, false);
        this.type = type;
        this.temporary = temporary;
        this.revoke = revoke;
        this.usage = usage;
    }

    public static PunishCommand ban(SourceAdmin p) {
        return new PunishCommand(p, Permissions.PUNISH_BAN, Type.BAN, false, false, "/ban <player> [reason]");
    }

    public static PunishCommand tempban(SourceAdmin p) {
        return new PunishCommand(p, Permissions.PUNISH_BAN, Type.BAN, true, false, "/tempban <player> <duration> [reason]");
    }

    public static PunishCommand unban(SourceAdmin p) {
        return new PunishCommand(p, Permissions.PUNISH_UNBAN, Type.BAN, false, true, "/unban <player> [reason]");
    }

    public static PunishCommand mute(SourceAdmin p) {
        return new PunishCommand(p, Permissions.PUNISH_MUTE, Type.MUTE, false, false, "/mute <player> [reason]");
    }

    public static PunishCommand tempmute(SourceAdmin p) {
        return new PunishCommand(p, Permissions.PUNISH_MUTE, Type.MUTE, true, false, "/tempmute <player> <duration> [reason]");
    }

    public static PunishCommand unmute(SourceAdmin p) {
        return new PunishCommand(p, Permissions.PUNISH_UNMUTE, Type.MUTE, false, true, "/unmute <player> [reason]");
    }

    public static PunishCommand kick(SourceAdmin p) {
        return new PunishCommand(p, Permissions.PUNISH_KICK, Type.KICK, false, false, "/kick <player> [reason]");
    }

    public static PunishCommand warn(SourceAdmin p) {
        return new PunishCommand(p, Permissions.PUNISH_WARN, Type.WARN, false, false, "/warn <player> [reason]");
    }

    @Override
    protected void run(CommandSender sender, String[] args) {
        PunishmentService service = plugin.service(PunishmentService.class).orElse(null);
        if (service == null) {
            plugin.languages().send(sender, "messages.module-disabled");
            return;
        }
        int minArgs = temporary ? 2 : 1;
        if (args.length < minArgs) {
            plugin.languages().send(sender, "messages.usage", Placeholders.of("usage", usage));
            return;
        }
        Long duration = null;
        int reasonFrom = 1;
        if (temporary) {
            Optional<Long> parsed = DurationParser.parse(args[1]);
            if (parsed.isEmpty()) {
                plugin.languages().send(sender, "punish.msg.bad-duration", Placeholders.of("input", args[1]));
                return;
            }
            duration = parsed.get();
            reasonFrom = 2;
        }
        final Long finalDuration = duration;
        final String reason = join(args, reasonFrom);
        plugin.lookup().resolve(args[0]).whenComplete((target, error) -> plugin.sync(() -> {
            if (error != null) {
                plugin.languages().send(sender, "messages.internal-error");
                return;
            }
            if (target.isEmpty()) {
                plugin.languages().send(sender, "punish.msg.unknown-player", Placeholders.of("player", args[0]));
                return;
            }
            if (revoke) {
                service.revoke(sender, target.get(), type, reason);
            } else {
                service.punish(sender, target.get(), type, reason, finalDuration);
            }
        }));
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return onlineNames(args[0]);
        }
        if (temporary && args.length == 2) {
            return List.of("1h", "1d", "7d", "30d");
        }
        return List.of();
    }
}
