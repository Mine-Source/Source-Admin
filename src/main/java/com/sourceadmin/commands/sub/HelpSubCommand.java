package com.sourceadmin.commands.sub;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.commands.SubCommand;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.PlatformText;
import org.bukkit.command.CommandSender;

import java.util.Collection;
import java.util.function.Supplier;

public final class HelpSubCommand implements SubCommand {

    private final SourceAdmin plugin;
    private final Supplier<Collection<SubCommand>> commands;

    public HelpSubCommand(SourceAdmin plugin, Supplier<Collection<SubCommand>> commands) {
        this.plugin = plugin;
        this.commands = commands;
    }

    @Override
    public String name() {
        return "help";
    }

    @Override
    public String permission() {
        return Permissions.MENU;
    }

    @Override
    public String usage() {
        return "/admin help";
    }

    @Override
    public boolean playerOnly() {
        return false;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        PlatformText.send(sender, plugin.languages().component(sender, "messages.help.header"));
        for (SubCommand sub : commands.get()) {
            if (!sender.hasPermission(sub.permission())) {
                continue;
            }
            Placeholders placeholders = Placeholders.of("usage", sub.usage())
                    .withRaw("description", plugin.languages().template(sender, "messages.help." + sub.name()));
            PlatformText.send(sender, plugin.languages().component(sender, "messages.help.line", placeholders));
        }
    }
}
