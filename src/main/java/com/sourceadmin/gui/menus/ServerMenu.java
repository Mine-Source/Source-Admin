package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.server.MaintenanceService;
import com.sourceadmin.modules.server.ServerService;
import com.sourceadmin.modules.server.ShutdownService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

import java.util.function.Consumer;

/** Server control hub. Settings apply to every overworld-type world. */
public final class ServerMenu extends Menu {

    public ServerMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "server", parent);
    }

    @Override
    protected int rows() {
        return 5;
    }

    private com.sourceadmin.gui.MenuAction act(Consumer<ServerService> action) {
        return click -> {
            plugin.service(ServerService.class).ifPresent(action);
            render();
        };
    }

    @Override
    protected void build() {
        if (!module("server")) {
            back(40);
            return;
        }
        Placeholders none = Placeholders.EMPTY;
        String manage = Permissions.SERVER_MANAGE;
        item("worlds", "main-worlds", none, 10, "navigate", Permissions.WORLD_VIEW,
                click -> plugin.menus().open(viewer, new WorldMenu(plugin, viewer, this)));

        item("whitelist", "server-whitelist", none, 20, "navigate", manage,
                click -> plugin.menus().open(viewer, new WhitelistMenu(plugin, viewer, this)));
        item("operators", "server-operators", none, 21, "navigate", Permissions.SERVER_OPERATORS,
                click -> plugin.menus().open(viewer, new OperatorsMenu(plugin, viewer, this)));
        item("announce", "server-announce", none, 22, "navigate", manage, click ->
                plugin.prompts().ask(viewer, "prompts.announcement", Placeholders.EMPTY, text ->
                        plugin.service(ServerService.class).ifPresent(s -> s.announce(viewer, text))));

        MaintenanceService maintenance = plugin.service(MaintenanceService.class).orElse(null);
        if (maintenance != null) {
            if (maintenance.countdownRunning()) {
                item("cancel-countdown", "server-cancel", Placeholders.of("seconds",
                                String.valueOf(maintenance.countdownRemaining())),
                        23, "toggle", Permissions.SERVER_MAINTENANCE, click ->
                        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "maintenance-cancel",
                                Placeholders.of("seconds", String.valueOf(maintenance.countdownRemaining())),
                                Permissions.SERVER_MAINTENANCE, p -> {
                                    maintenance.cancelCountdown(p);
                                    render();
                                })));
            } else {
                item("maintenance", "server-maintenance", Placeholders.EMPTY.withRaw("state",
                                plugin.languages().template(viewer, maintenance.enabled() ? "gui.state.on" : "gui.state.off")),
                        23, "toggle", Permissions.SERVER_MAINTENANCE, click ->
                        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "maintenance",
                                Placeholders.EMPTY, Permissions.SERVER_MAINTENANCE, p -> {
                                    maintenance.startCountdown(p);
                                    render();
                                })));
            }
        }
        item("commands", "server-commands", none, 24, "navigate", Permissions.SERVER_COMMANDS,
                click -> plugin.menus().open(viewer, new CommandCenterMenu(plugin, viewer, this)));

        ShutdownService shutdown = plugin.service(ShutdownService.class).orElse(null);
        if (shutdown != null) {
            if (shutdown.running()) {
                item("cancel-countdown", "server-cancel", Placeholders.of("seconds", String.valueOf(shutdown.remaining())),
                        30, "navigate", Permissions.SERVER_RESTART, click -> {
                            shutdown.cancel(viewer);
                            render();
                        });
            } else {
                item("restart", "server-restart", none, 29, "navigate", Permissions.SERVER_RESTART,
                        click -> plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "restart", none,
                                Permissions.SERVER_RESTART, p -> shutdown.start(p, true))));
                item("shutdown", "server-shutdown", none, 31, "navigate", Permissions.SERVER_RESTART,
                        click -> plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "shutdown", none,
                                Permissions.SERVER_RESTART, p -> shutdown.start(p, false))));
            }
        }
        back(40);
    }
}
