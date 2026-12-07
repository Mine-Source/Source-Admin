package com.sourceadmin.commands.sub;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.commands.SubCommand;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.menus.LanguageMenu;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public final class LanguageSubCommand implements SubCommand {

    private final SourceAdmin plugin;

    public LanguageSubCommand(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "language";
    }

    @Override
    public String permission() {
        return Permissions.SETTINGS_LANGUAGE;
    }

    @Override
    public String usage() {
        return "/admin language [code]";
    }

    @Override
    public boolean playerOnly() {
        return true;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        if (args.length == 0) {
            plugin.sounds().play(player, "open");
            plugin.menus().open(player, new LanguageMenu(plugin, player, null));
            return;
        }
        plugin.settings().changeLanguage(player, args[0]);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        return args.length == 1 ? plugin.languages().availableLanguages() : List.of();
    }
}
