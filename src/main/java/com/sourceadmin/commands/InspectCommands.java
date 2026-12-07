package com.sourceadmin.commands;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /invsee and /endersee: online players only (offline inventories are never modified). */
public final class InspectCommands {

    private InspectCommands() {
    }

    public static final class InvSee extends BaseCommand {
        public InvSee(SourceAdmin plugin) {
            super(plugin, Permissions.PLAYER_INVENTORY, true);
        }

        @Override
        protected void run(CommandSender sender, String[] args) {
            inspect(plugin, (Player) sender, args, false);
        }
    }

    public static final class EnderSee extends BaseCommand {
        public EnderSee(SourceAdmin plugin) {
            super(plugin, Permissions.PLAYER_ENDERCHEST, true);
        }

        @Override
        protected void run(CommandSender sender, String[] args) {
            inspect(plugin, (Player) sender, args, true);
        }
    }

    private static void inspect(SourceAdmin plugin, Player sender, String[] args, boolean ender) {
        PlayerToolsService tools = plugin.service(PlayerToolsService.class).orElse(null);
        if (tools == null) {
            plugin.languages().send(sender, "messages.module-disabled");
            return;
        }
        if (args.length < 1) {
            plugin.languages().send(sender, "messages.usage", Placeholders.of("usage", ender ? "/endersee <player>" : "/invsee <player>"));
            return;
        }
        Player target = plugin.getServer().getPlayerExact(args[0]);
        if (target == null) {
            plugin.languages().send(sender, "messages.player-offline");
            return;
        }
        if (ender) {
            tools.endersee(sender, target);
        } else {
            tools.invsee(sender, target);
        }
    }
}
