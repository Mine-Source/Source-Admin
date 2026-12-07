package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.punishments.Punishment.Type;
import com.sourceadmin.modules.punishments.PunishmentService;
import com.sourceadmin.utilities.DurationParser;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Optional;

/** Preset reasons from punishments.yml (with their durations) plus a custom reason entered in chat. */
public final class PunishReasonMenu extends PaginatedMenu<String> {

    private final Target target;
    private final Type type;

    public PunishReasonMenu(SourceAdmin plugin, Player viewer, Menu parent, Target target, Type type) {
        super(plugin, viewer, "punish-reasons", parent);
        this.target = target;
        this.type = type;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.punish-reasons.title",
                Placeholders.of("player", target.name(), "type", type.name()));
    }

    @Override
    protected List<String> entries() {
        return plugin.service(PunishmentService.class).map(PunishmentService::reasonIds).orElse(List.of());
    }

    private String durationText(PunishmentService service, String id) {
        if (type != Type.BAN && type != Type.MUTE) {
            return "-";
        }
        if (!service.presetDurationValid(id, type)) {
            return plugin.languages().raw(plugin.languages().languageOf(viewer),
                    "gui.punish-reasons.invalid-duration");
        }
        Optional<Long> duration = service.presetDuration(id, type);
        return duration.map(DurationParser::format).orElseGet(() -> plugin.languages().raw(
                plugin.languages().languageOf(viewer), "gui.punish-reasons.permanent"));
    }

    @Override
    protected ItemStack icon(String id) {
        PunishmentService service = plugin.service(PunishmentService.class).orElse(null);
        if (service == null) {
            return plugin.icons().simple(Material.BARRIER, Component.text(id), List.of());
        }
        Placeholders ph = Placeholders.of("reason", service.reasonText(id), "duration", durationText(service, id),
                "type", type.name());
        return plugin.icons().simple(Material.PAPER,
                plugin.languages().component(viewer, "gui.punish-reasons.name", ph),
                plugin.languages().components(viewer, "gui.punish-reasons.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected void onEntryClick(String id, MenuClick click) {
        PunishmentService service = plugin.service(PunishmentService.class).orElse(null);
        if (service == null) {
            return;
        }
        if ((type == Type.BAN || type == Type.MUTE) && !service.presetDurationValid(id, type)) {
            plugin.languages().send(viewer, "punish.bad-duration",
                    Placeholders.of("input", service.presetDurationInput(id, type)));
            return;
        }
        String reason = service.reasonText(id);
        Long duration = (type == Type.BAN || type == Type.MUTE) ? service.presetDuration(id, type).orElse(null) : null;
        confirm(reason, duration);
    }

    private void confirm(String reason, Long duration) {
        Placeholders ph = Placeholders.of("player", target.name(), "type", type.name(), "reason", reason,
                "duration", duration == null ? plugin.languages().raw(plugin.languages().languageOf(viewer),
                        "gui.punish-reasons.permanent") : DurationParser.format(duration));
        String permission = switch (type) {
            case BAN -> Permissions.PUNISH_BAN;
            case MUTE -> Permissions.PUNISH_MUTE;
            case KICK -> Permissions.PUNISH_KICK;
            case WARN -> Permissions.PUNISH_WARN;
        };
        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, parent, "punish", ph, permission,
                p -> plugin.service(PunishmentService.class).ifPresent(s -> s.punish(p, target, type, reason, duration))));
    }

    private record Custom(Long duration, String reason) {
    }

    /** Custom input: "[duration|perm] reason" for bans/mutes, just the reason otherwise. */
    private Custom parseCustom(String text) {
        if (type != Type.BAN && type != Type.MUTE) {
            return new Custom(null, text);
        }
        String[] parts = text.split("\\s+", 2);
        Optional<Long> parsed = DurationParser.parse(parts[0]);
        if (parsed.isPresent()) {
            return new Custom(parsed.get(), parts.length > 1 ? parts[1] : "");
        }
        if (parts[0].equalsIgnoreCase("perm") || parts[0].equalsIgnoreCase("permanent")) {
            return new Custom(null, parts.length > 1 ? parts[1] : "");
        }
        return new Custom(null, text);
    }

    @Override
    protected void decorate() {
        String promptKey = type == Type.BAN || type == Type.MUTE ? "prompts.punish-custom-timed" : "prompts.punish-custom";
        putIcon(46, "punish-custom", Placeholders.of("type", type.name()), null, "navigate",
                click -> plugin.prompts().ask(viewer, promptKey, Placeholders.EMPTY, text -> {
                    if ((type == Type.BAN || type == Type.MUTE) && !text.isBlank()) {
                        String first = text.trim().split("\\s+", 2)[0];
                        if (Character.isDigit(first.charAt(0)) && DurationParser.parse(first).isEmpty()) {
                            plugin.languages().send(viewer, "punish.bad-duration", Placeholders.of("input", first));
                            return;
                        }
                    }
                    Custom custom = parseCustom(text);
                    String reason = plugin.service(PunishmentService.class)
                            .map(s -> s.cleanReason(custom.reason())).orElse(custom.reason());
                    PunishReasonMenu reopened = new PunishReasonMenu(plugin, viewer, parent, target, type);
                    reopened.confirm(reason, custom.duration());
                }));
    }
}
