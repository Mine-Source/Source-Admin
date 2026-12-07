package com.sourceadmin.commands.sub;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.commands.SubCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.BiConsumer;

/** A /admin subcommand that opens a menu (or runs a player action) through a callback. */
public final class GuiSubCommand implements SubCommand {

    private final SourceAdmin plugin;
    private final String name;
    private final String permission;
    private final String usage;
    private final String moduleId;
    private final BiConsumer<Player, String[]> action;
    private final boolean takesPlayerName;

    public GuiSubCommand(SourceAdmin plugin, String name, String permission, String usage, String moduleId,
                         boolean takesPlayerName, BiConsumer<Player, String[]> action) {
        this.plugin = plugin;
        this.name = name;
        this.permission = permission;
        this.usage = usage;
        this.moduleId = moduleId;
        this.takesPlayerName = takesPlayerName;
        this.action = action;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public String permission() {
        return permission;
    }

    @Override
    public String usage() {
        return usage;
    }

    @Override
    public boolean playerOnly() {
        return true;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (moduleId != null && !plugin.modules().isActive(moduleId)) {
            plugin.languages().send(sender, "messages.module-disabled");
            return;
        }
        Player player = (Player) sender;
        if (takesPlayerName && args.length < 1) {
            plugin.languages().send(sender, "messages.usage",
                    com.sourceadmin.utilities.Placeholders.of("usage", usage));
            return;
        }
        plugin.sounds().play(player, "open");
        action.accept(player, args);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (!takesPlayerName || args.length != 1) {
            return List.of();
        }
        List<String> names = new java.util.ArrayList<>();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            names.add(p.getName());
        }
        return names;
    }
}
