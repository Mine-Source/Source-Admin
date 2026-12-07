package com.sourceadmin.commands;

import com.sourceadmin.SourceAdmin;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;

/** Base for top-level commands: permission and player-only checks plus uniform error handling. */
public abstract class BaseCommand implements TabExecutor {

    protected final SourceAdmin plugin;
    private final String permission;
    private final boolean playerOnly;

    protected BaseCommand(SourceAdmin plugin, String permission, boolean playerOnly) {
        this.plugin = plugin;
        this.permission = permission;
        this.playerOnly = playerOnly;
    }

    protected abstract void run(CommandSender sender, String[] args);

    protected List<String> complete(CommandSender sender, String[] args) {
        return args.length == 1 ? onlineNames(args[0]) : List.of();
    }

    @Override
    public final boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (permission != null && !sender.hasPermission(permission)) {
            plugin.languages().send(sender, "messages.no-permission");
            return true;
        }
        if (playerOnly && !(sender instanceof Player)) {
            plugin.languages().send(sender, "messages.player-only");
            return true;
        }
        try {
            run(sender, args);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "Error executing /" + command.getName(), ex);
            plugin.languages().send(sender, "messages.internal-error");
        }
        return true;
    }

    @Override
    public final List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (permission != null && !sender.hasPermission(permission)) {
            return List.of();
        }
        return complete(sender, args);
    }

    protected static List<String> onlineNames(String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getName().toLowerCase(Locale.ROOT).startsWith(lower)) {
                names.add(player.getName());
            }
        }
        return names;
    }

    protected static String join(String[] args, int from) {
        if (args.length <= from) {
            return "";
        }
        return String.join(" ", java.util.Arrays.copyOfRange(args, from, args.length)).trim();
    }
}
