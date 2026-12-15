package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.gui.Heads;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.server.ServerService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Server operators. Adding or removing an operator always asks for confirmation. */
public final class OperatorsMenu extends PaginatedMenu<OfflinePlayer> {

    public OperatorsMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "operators", parent);
    }

    @Override
    protected List<OfflinePlayer> entries() {
        return plugin.service(ServerService.class).map(ServerService::operators).orElse(List.of());
    }

    @Override
    protected ItemStack icon(OfflinePlayer player) {
        Placeholders ph = Placeholders.of("player", player.getName() == null ? player.getUniqueId().toString() : player.getName());
        return Heads.of(plugin, player, plugin.languages().component(viewer, "gui.operators.name", ph),
                plugin.languages().components(viewer, "gui.operators.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.SERVER_OPERATORS;
    }

    @Override
    protected void onEntryClick(OfflinePlayer player, MenuClick click) {
        String name = player.getName() == null ? player.getUniqueId().toString() : player.getName();
        Target target = new Target(player.getUniqueId(), name, player.isOnline());
        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "op-remove", Placeholders.of("player", name),
                Permissions.SERVER_OPERATORS, p -> {
                    plugin.service(ServerService.class).ifPresent(s -> s.setOperator(p, target, false));
                    plugin.menus().open(viewer, this);
                }));
    }

    @Override
    protected void decorate() {
        putIcon(46, "op-add", Placeholders.EMPTY, Permissions.SERVER_OPERATORS, "navigate", click ->
                plugin.prompts().ask(viewer, "prompts.player-name", Placeholders.EMPTY, text ->
                        plugin.lookup().resolve(text).whenComplete((target, error) -> plugin.sync(() -> {
                            if (error != null || target.isEmpty()) {
                                plugin.languages().send(viewer, "punish.msg.unknown-player", Placeholders.of("player", text));
                                return;
                            }
                            Target found = target.get();
                            OperatorsMenu menu = new OperatorsMenu(plugin, viewer, parent);
                            plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, menu,
                                    "op-add", Placeholders.of("player", found.name()), Permissions.SERVER_OPERATORS,
                                    p -> {
                                        plugin.service(ServerService.class).ifPresent(s -> s.setOperator(p, found, true));
                                        plugin.menus().open(p, menu);
                                    }));
                        }))));
    }
}
