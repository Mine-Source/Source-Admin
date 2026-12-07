package com.sourceadmin.commands;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.modules.staff.StaffService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /freeze, /vanish and /staffchat. */
public final class StaffCommands {

    private StaffCommands() {
    }

    public static final class Freeze extends BaseCommand {
        public Freeze(SourceAdmin plugin) {
            super(plugin, Permissions.STAFF_FREEZE, false);
        }

        @Override
        protected void run(CommandSender sender, String[] args) {
            StaffService staff = plugin.staff().orElse(null);
            if (staff == null) {
                plugin.languages().send(sender, "messages.module-disabled");
                return;
            }
            if (args.length < 1) {
                plugin.languages().send(sender, "messages.usage", Placeholders.of("usage", "/freeze <player>"));
                return;
            }
            Player target = plugin.getServer().getPlayerExact(args[0]);
            if (target == null) {
                plugin.languages().send(sender, "messages.player-offline");
                return;
            }
            staff.toggleFreeze(sender, target);
        }
    }

    public static final class Vanish extends BaseCommand {
        public Vanish(SourceAdmin plugin) {
            super(plugin, Permissions.STAFF_VANISH, true);
        }

        @Override
        protected void run(CommandSender sender, String[] args) {
            StaffService staff = plugin.staff().orElse(null);
            if (staff == null) {
                plugin.languages().send(sender, "messages.module-disabled");
                return;
            }
            Player player = (Player) sender;
            staff.toggleVanish(player, player);
        }

        @Override
        protected java.util.List<String> complete(CommandSender sender, String[] args) {
            return java.util.List.of();
        }
    }

    public static final class Chat extends BaseCommand {
        public Chat(SourceAdmin plugin) {
            super(plugin, Permissions.STAFF_CHAT, true);
        }

        @Override
        protected void run(CommandSender sender, String[] args) {
            StaffService staff = plugin.staff().orElse(null);
            if (staff == null) {
                plugin.languages().send(sender, "messages.module-disabled");
                return;
            }
            Player player = (Player) sender;
            if (args.length == 0) {
                staff.toggleStaffChat(player);
            } else {
                staff.sendStaffChat(player, join(args, 0));
            }
        }

        @Override
        protected java.util.List<String> complete(CommandSender sender, String[] args) {
            return java.util.List.of();
        }
    }
}
