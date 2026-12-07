package com.sourceadmin.commands.sub;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.commands.SubCommand;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.menus.MainMenu;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class MenuSubCommand implements SubCommand {

    private final SourceAdmin plugin;

    public MenuSubCommand(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "menu";
    }

    @Override
    public String permission() {
        return Permissions.MENU;
    }

    @Override
    public String usage() {
        return "/admin [menu]";
    }

    @Override
    public boolean playerOnly() {
        return true;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        plugin.sounds().play(player, "open");
        plugin.menus().open(player, new MainMenu(plugin, player));
    }
}
