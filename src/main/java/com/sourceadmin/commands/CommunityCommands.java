package com.sourceadmin.commands;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.menus.HelpopListMenu;
import com.sourceadmin.gui.menus.HelpopMenu;
import com.sourceadmin.gui.menus.PlayerPickerMenu;
import com.sourceadmin.gui.menus.ReportReasonMenu;
import com.sourceadmin.gui.menus.SuggestMenu;
import com.sourceadmin.modules.community.HelpopRepository.Priority;
import com.sourceadmin.modules.community.HelpopService;
import com.sourceadmin.modules.community.ReportService;
import com.sourceadmin.modules.community.SuggestionService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /report, /helpop and /suggest. With arguments they act directly; without, they open the GUI. */
public final class CommunityCommands {

    private CommunityCommands() {
    }

    public static final class Report extends BaseCommand {
        public Report(SourceAdmin plugin) {
            super(plugin, Permissions.REPORT, true);
        }

        @Override
        protected void run(CommandSender sender, String[] args) {
            ReportService service = plugin.service(ReportService.class).orElse(null);
            if (service == null) {
                plugin.languages().send(sender, "messages.module-disabled");
                return;
            }
            Player player = (Player) sender;
            if (args.length == 0) {
                final PlayerPickerMenu[] holder = new PlayerPickerMenu[1];
                holder[0] = new PlayerPickerMenu(plugin, player, null, "gui.report-picker.title",
                        p -> !p.getUniqueId().equals(player.getUniqueId()),
                        picked -> plugin.menus().open(player, new ReportReasonMenu(plugin, player, holder[0], picked)));
                plugin.sounds().play(player, "open");
                plugin.menus().open(player, holder[0]);
                return;
            }
            Player target = plugin.getServer().getPlayerExact(args[0]);
            if (target == null) {
                plugin.languages().send(sender, "report.msg.offline");
                return;
            }
            if (args.length < 2) {
                plugin.languages().send(sender, "messages.usage", Placeholders.of("usage", "/report <player> <reason>"));
                return;
            }
            service.submit(player, target, join(args, 1), null);
        }
    }

    public static final class Helpop extends BaseCommand {
        public Helpop(SourceAdmin plugin) {
            super(plugin, Permissions.HELPOP, true);
        }

        @Override
        protected void run(CommandSender sender, String[] args) {
            HelpopService service = plugin.service(HelpopService.class).orElse(null);
            if (service == null) {
                plugin.languages().send(sender, "messages.module-disabled");
                return;
            }
            Player player = (Player) sender;
            if (args.length == 0) {
                plugin.sounds().play(player, "open");
                plugin.menus().open(player, new HelpopMenu(plugin, player, null));
                return;
            }
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "list" -> HelpopListMenu.open(plugin, player, null, false, null, false);
                case "cancel" -> {
                    Long id = parseId(args, 1);
                    if (id == null) {
                        plugin.languages().send(sender, "messages.usage", Placeholders.of("usage", "/helpop cancel <id>"));
                    } else {
                        service.cancel(player, id, () -> { });
                    }
                }
                case "reply" -> {
                    Long id = parseId(args, 1);
                    if (id == null || args.length < 3) {
                        plugin.languages().send(sender, "messages.usage", Placeholders.of("usage", "/helpop reply <id> <message>"));
                    } else {
                        service.reply(player, id, join(args, 2), () -> { });
                    }
                }
                default -> service.create(player, service.defaultCategory(), Priority.NORMAL, join(args, 0));
            }
        }

        @Override
        protected List<String> complete(CommandSender sender, String[] args) {
            return args.length == 1 ? List.of("list", "cancel", "reply") : List.of();
        }
    }

    public static final class Suggest extends BaseCommand {
        public Suggest(SourceAdmin plugin) {
            super(plugin, Permissions.SUGGEST, true);
        }

        @Override
        protected void run(CommandSender sender, String[] args) {
            SuggestionService service = plugin.service(SuggestionService.class).orElse(null);
            if (service == null) {
                plugin.languages().send(sender, "messages.module-disabled");
                return;
            }
            Player player = (Player) sender;
            if (args.length == 0) {
                plugin.sounds().play(player, "open");
                plugin.menus().open(player, new SuggestMenu(plugin, player, null));
                return;
            }
            String category = new ArrayList<>(plugin.configuration().childKeys("suggestions.yml", "categories")).stream()
                    .findFirst().map(id -> com.sourceadmin.modules.community.CommunityText.plain(plugin,
                            com.sourceadmin.modules.community.CommunityText.label(plugin, "suggestions.yml", "categories", id)))
                    .orElse("general");
            service.submit(player, category, join(args, 0));
        }

        @Override
        protected List<String> complete(CommandSender sender, String[] args) {
            return List.of();
        }
    }

    private static Long parseId(String[] args, int index) {
        if (args.length <= index) {
            return null;
        }
        try {
            return Long.parseLong(args[index].replace("#", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
