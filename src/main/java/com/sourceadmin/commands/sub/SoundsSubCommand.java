package com.sourceadmin.commands.sub;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.commands.SubCommand;
import com.sourceadmin.core.Permissions;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

public final class SoundsSubCommand implements SubCommand {

    private final SourceAdmin plugin;

    public SoundsSubCommand(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "sounds";
    }

    @Override
    public String permission() {
        return Permissions.SETTINGS_SOUNDS;
    }

    @Override
    public String usage() {
        return "/admin sounds [on|off|toggle]";
    }

    @Override
    public boolean playerOnly() {
        return true;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        String mode = args.length == 0 ? "toggle" : args[0].toLowerCase(Locale.ROOT);
        boolean enabled;
        switch (mode) {
            case "on" -> enabled = true;
            case "off" -> enabled = false;
            case "toggle" -> enabled = !plugin.preferences().get(player.getUniqueId()).soundsEnabled();
            default -> {
                plugin.languages().send(player, "messages.sounds.usage");
                return;
            }
        }
        plugin.settings().setSounds(player, enabled, true);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        return args.length == 1 ? List.of("on", "off", "toggle") : List.of();
    }
}
