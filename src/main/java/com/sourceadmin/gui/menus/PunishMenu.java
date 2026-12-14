package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.punishments.Punishment.Type;
import com.sourceadmin.modules.punishments.PunishmentService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** Choose the punishment type for a player (online or not); reasons and confirmation follow. */
public final class PunishMenu extends Menu {

    private final Target target;

    public PunishMenu(SourceAdmin plugin, Player viewer, Menu parent, Target target) {
        super(plugin, viewer, "punish", parent);
        this.target = target;
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.punish.title", Placeholders.of("player", target.name()));
    }

    private void open(Type type) {
        plugin.menus().open(viewer, new PunishReasonMenu(plugin, viewer, this, target, type));
    }

    @Override
    protected void build() {
        if (!module("punishments")) {
            back(31);
            return;
        }
        Placeholders who = Placeholders.of("player", target.name());
        item("ban", "punish-ban", who, 10, "navigate", Permissions.PUNISH_BAN, click -> open(Type.BAN));
        item("mute", "punish-mute", who, 11, "navigate", Permissions.PUNISH_MUTE, click -> open(Type.MUTE));
        item("kick", "punish-kick", who, 12, "navigate", Permissions.PUNISH_KICK, click -> {
            if (plugin.getServer().getPlayer(target.uuid()) == null) {
                plugin.languages().send(viewer, "messages.player-offline");
                return;
            }
            open(Type.KICK);
        });
        item("warn", "punish-warn", who, 13, "navigate", Permissions.PUNISH_WARN, click -> open(Type.WARN));
        item("unban", "punish-unban", who, 15, "navigate", Permissions.PUNISH_UNBAN,
                click -> plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "unban", who,
                        Permissions.PUNISH_UNBAN, p -> {
                            plugin.service(PunishmentService.class)
                                    .ifPresent(s -> s.revoke(p, target, Type.BAN, ""));
                            plugin.menus().open(viewer, this);
                        })));
        item("unmute", "punish-unmute", who, 16, "navigate", Permissions.PUNISH_UNMUTE,
                click -> plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "unmute", who,
                        Permissions.PUNISH_UNMUTE, p -> {
                            plugin.service(PunishmentService.class)
                                    .ifPresent(s -> s.revoke(p, target, Type.MUTE, ""));
                            plugin.menus().open(viewer, this);
                        })));
        item("history", "player-history", who, 22, "navigate", Permissions.PUNISH_HISTORY,
                click -> PunishmentHistoryMenu.open(plugin, viewer, this, target));
        plugin.service(PunishmentService.class).ifPresent(service ->
                item("provider", "punish-provider", Placeholders.of("provider", service.backendId()), 30,
                        "navigate", Permissions.PUNISH_HISTORY,
                        click -> plugin.menus().open(viewer, new PunishmentProviderMenu(plugin, viewer, this, service))));
        back(31);
    }
}
