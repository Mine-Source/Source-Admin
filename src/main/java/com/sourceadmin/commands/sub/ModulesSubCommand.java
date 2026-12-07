package com.sourceadmin.commands.sub;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.commands.SubCommand;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.menus.ModulesMenu;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class ModulesSubCommand implements SubCommand {

    private final SourceAdmin plugin;

    public ModulesSubCommand(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "modules";
    }

    @Override
    public String permission() {
        return Permissions.MODULES_VIEW;
    }

    @Override
    public String usage() {
        return "/admin modules";
    }

    @Override
    public boolean playerOnly() {
        return true;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        plugin.sounds().play(player, "open");
        plugin.menus().open(player, new ModulesMenu(plugin, player, null));
    }
}
