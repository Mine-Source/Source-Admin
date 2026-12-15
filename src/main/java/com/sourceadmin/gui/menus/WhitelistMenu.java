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

/** Whitelisted players: click to remove (with confirmation), button to add by name, toggle whitelist on/off. */
public final class WhitelistMenu extends PaginatedMenu<OfflinePlayer> {

    public WhitelistMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "whitelist", parent);
    }

    @Override
    protected List<OfflinePlayer> entries() {
        return plugin.service(ServerService.class).map(ServerService::whitelisted).orElse(List.of());
    }

    @Override
    protected ItemStack icon(OfflinePlayer player) {
        Placeholders ph = Placeholders.of("player", player.getName() == null ? player.getUniqueId().toString() : player.getName());
        return Heads.of(plugin, player, plugin.languages().component(viewer, "gui.whitelist.name", ph),
                plugin.languages().components(viewer, "gui.whitelist.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.SERVER_MANAGE;
    }

    @Override
    protected void onEntryClick(OfflinePlayer player, MenuClick click) {
        String name = player.getName() == null ? player.getUniqueId().toString() : player.getName();
        Target target = new Target(player.getUniqueId(), name, player.isOnline());
        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "whitelist-remove",
                Placeholders.of("player", name), Permissions.SERVER_MANAGE,
                p -> {
                    plugin.service(ServerService.class).ifPresent(s -> s.setWhitelisted(p, target, false));
                    plugin.menus().open(viewer, this);
                }));
    }

    @Override
    protected void decorate() {
        ServerService service = plugin.service(ServerService.class).orElse(null);
        if (service == null) {
            return;
        }
        putIcon(46, "whitelist-add", Placeholders.EMPTY, Permissions.SERVER_MANAGE, "navigate", click ->
                plugin.prompts().ask(viewer, "prompts.player-name", Placeholders.EMPTY, text ->
                        plugin.lookup().resolve(text).whenComplete((target, error) -> plugin.sync(() -> {
                            if (error != null || target.isEmpty()) {
                                plugin.languages().send(viewer, "punish.msg.unknown-player", Placeholders.of("player", text));
                                return;
                            }
                            service.setWhitelisted(viewer, target.get(), true);
                            plugin.menus().open(viewer, new WhitelistMenu(plugin, viewer, parent));
                        }))));
        putIcon(47, "whitelist-toggle", Placeholders.EMPTY.withRaw("state",
                        plugin.languages().template(viewer, service.whitelistEnabled() ? "gui.state.on" : "gui.state.off")),
                Permissions.SERVER_MANAGE, "toggle", click -> {
                    service.toggleWhitelist(viewer);
                    render();
                });
    }
}
