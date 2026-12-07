package com.sourceadmin.commands;

import org.bukkit.command.CommandSender;

import java.util.List;

/** A subcommand of /admin. Arguments exclude the subcommand name itself. */
public interface SubCommand {

    String name();

    String permission();

    /** Usage shown in /admin help, e.g. "/admin language [code]". */
    String usage();

    boolean playerOnly();

    void execute(CommandSender sender, String[] args);

    default List<String> tabComplete(CommandSender sender, String[] args) {
        return List.of();
    }
}
