package com.sourceadmin.commands.sub;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.commands.SubCommand;
import com.sourceadmin.core.Permissions;
import org.bukkit.command.CommandSender;

public final class ReloadSubCommand implements SubCommand {

    private final SourceAdmin plugin;

    public ReloadSubCommand(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "reload";
    }

    @Override
    public String permission() {
        return Permissions.RELOAD;
    }

    @Override
    public String usage() {
        return "/admin reload";
    }

    @Override
    public boolean playerOnly() {
        return false;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        plugin.reloader().reload(sender);
    }
}
