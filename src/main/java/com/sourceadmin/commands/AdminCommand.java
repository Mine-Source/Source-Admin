package com.sourceadmin.commands;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.commands.sub.GuiSubCommand;
import com.sourceadmin.commands.sub.HelpSubCommand;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.database.repository.AuditRepository;
import com.sourceadmin.gui.menus.AuditLogMenu;
import com.sourceadmin.gui.menus.HelpopListMenu;
import com.sourceadmin.gui.menus.ModerationMenu;
import com.sourceadmin.gui.menus.PermissionsMenu;
import com.sourceadmin.gui.menus.PlayerMenu;
import com.sourceadmin.gui.menus.ProfileMenu;
import com.sourceadmin.gui.menus.PunishMenu;
import com.sourceadmin.gui.menus.RegionBrowserMenu;
import com.sourceadmin.gui.menus.ReportCenterMenu;
import com.sourceadmin.gui.menus.ServerMenu;
import com.sourceadmin.gui.menus.StaffMenu;
import com.sourceadmin.gui.menus.SuggestionListMenu;
import com.sourceadmin.gui.menus.ToolsMenu;
import com.sourceadmin.gui.menus.WorldMenu;
import com.sourceadmin.commands.sub.HelpSubCommand;
import com.sourceadmin.commands.sub.LanguageSubCommand;
import com.sourceadmin.commands.sub.MenuSubCommand;
import com.sourceadmin.commands.sub.ModulesSubCommand;
import com.sourceadmin.commands.sub.ReloadSubCommand;
import com.sourceadmin.commands.sub.SoundsSubCommand;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

/** Entry point of /admin. It only dispatches: logic lives in services. */
public final class AdminCommand implements TabExecutor {

    private final SourceAdmin plugin;
    private final Map<String, SubCommand> subCommands = new LinkedHashMap<>();

    public AdminCommand(SourceAdmin plugin) {
        this.plugin = plugin;
        register(new MenuSubCommand(plugin));
        register(new LanguageSubCommand(plugin));
        register(new SoundsSubCommand(plugin));
        register(new ModulesSubCommand(plugin));
        register(new ReloadSubCommand(plugin));
        registerGui();
        register(new HelpSubCommand(plugin, subCommands::values));
    }

    private void registerGui() {
        register(new GuiSubCommand(plugin, "player", Permissions.PLAYER_VIEW, "/admin player <player>", "player-tools", true,
                (player, args) -> plugin.lookup().resolve(args[0]).whenComplete((target, error) -> plugin.sync(() -> {
                    if (error != null || target.isEmpty()) {
                        plugin.languages().send(player, "punish.msg.unknown-player", Placeholders.of("player", args[0]));
                        return;
                    }
                    Player online = plugin.getServer().getPlayer(target.get().uuid());
                    plugin.menus().open(player, online != null ? new PlayerMenu(plugin, player, null, online)
                            : new ProfileMenu(plugin, player, null, target.get()));
                }))));
        register(new GuiSubCommand(plugin, "punish", Permissions.MENU, "/admin punish <player>", "punishments", true,
                (player, args) -> plugin.lookup().resolve(args[0]).whenComplete((target, error) -> plugin.sync(() -> {
                    if (error != null || target.isEmpty()) {
                        plugin.languages().send(player, "punish.msg.unknown-player", Placeholders.of("player", args[0]));
                        return;
                    }
                    plugin.menus().open(player, new PunishMenu(plugin, player, null, target.get()));
                }))));
        register(new GuiSubCommand(plugin, "reports", Permissions.REPORT_MANAGE, "/admin reports", "reports", false,
                (player, args) -> ReportCenterMenu.open(plugin, player, null, null, false, null)));
        register(new GuiSubCommand(plugin, "helpop", Permissions.HELPOP_MANAGE, "/admin helpop", "helpop", false,
                (player, args) -> HelpopListMenu.open(plugin, player, null, true, null, false)));
        register(new GuiSubCommand(plugin, "suggestions", Permissions.SUGGEST_MANAGE, "/admin suggestions", "suggestions", false,
                (player, args) -> SuggestionListMenu.open(plugin, player, null, SuggestionListMenu.Mode.STAFF, null)));
        register(new GuiSubCommand(plugin, "staff", Permissions.STAFF_LIST, "/admin staff", "staff", false,
                (player, args) -> plugin.menus().open(player, new StaffMenu(plugin, player, null))));
        register(new GuiSubCommand(plugin, "staffmode", Permissions.STAFF_MODE, "/admin staffmode", "staff", false,
                (player, args) -> plugin.staff().ifPresent(s -> s.toggleStaffMode(player))));
        register(new GuiSubCommand(plugin, "tools", Permissions.MENU, "/admin tools", "player-tools", false,
                (player, args) -> plugin.menus().open(player, new ToolsMenu(plugin, player, null))));
        register(new GuiSubCommand(plugin, "moderation", Permissions.MODERATION_VIEW, "/admin moderation", "moderation", false,
                (player, args) -> plugin.menus().open(player, new ModerationMenu(plugin, player, null))));
        register(new GuiSubCommand(plugin, "worlds", Permissions.WORLD_VIEW, "/admin worlds", "world", false,
                (player, args) -> plugin.menus().open(player, new WorldMenu(plugin, player, null))));
        register(new GuiSubCommand(plugin, "server", Permissions.MENU, "/admin server", "server", false,
                (player, args) -> plugin.menus().open(player, new ServerMenu(plugin, player, null))));
        register(new GuiSubCommand(plugin, "regions", Permissions.REGIONS_MANAGE, "/admin regions", "regions", false,
                (player, args) -> plugin.menus().open(player, new RegionBrowserMenu(plugin, player, null, player.getWorld(),
                        RegionBrowserMenu.Sort.NAME, null))));
        register(new GuiSubCommand(plugin, "permissions", Permissions.PERMISSIONS_MANAGE, "/admin permissions", "permissions", false,
                (player, args) -> plugin.menus().open(player, new PermissionsMenu(plugin, player, null))));
        register(new GuiSubCommand(plugin, "logs", Permissions.LOGS_VIEW, "/admin logs", "audit", false,
                (player, args) -> AuditLogMenu.open(plugin, player, null, AuditRepository.Filter.ANY, 0)));
    }

    private void register(SubCommand subCommand) {
        subCommands.put(subCommand.name(), subCommand);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = args.length == 0 ? "menu" : args[0].toLowerCase(Locale.ROOT);
        SubCommand sub = subCommands.get(name);
        if (sub == null) {
            plugin.languages().send(sender, "messages.unknown-subcommand", Placeholders.of("command", args[0]));
            return true;
        }
        if (!sender.hasPermission(sub.permission())) {
            plugin.languages().send(sender, "messages.no-permission");
            return true;
        }
        if (sub.playerOnly() && !(sender instanceof Player)) {
            plugin.languages().send(sender, "messages.player-only");
            return true;
        }
        String[] rest = args.length <= 1 ? new String[0] : Arrays.copyOfRange(args, 1, args.length);
        try {
            sub.execute(sender, rest);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "Error executing /admin " + name, ex);
            plugin.languages().send(sender, "messages.internal-error");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (SubCommand sub : subCommands.values()) {
                if (sender.hasPermission(sub.permission()) && sub.name().startsWith(prefix)) {
                    result.add(sub.name());
                }
            }
            return result;
        }
        SubCommand sub = subCommands.get(args[0].toLowerCase(Locale.ROOT));
        if (sub == null || !sender.hasPermission(sub.permission())) {
            return result;
        }
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        String prefix = rest[rest.length - 1].toLowerCase(Locale.ROOT);
        for (String option : sub.tabComplete(sender, rest)) {
            if (option.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                result.add(option);
            }
        }
        return result;
    }
}
