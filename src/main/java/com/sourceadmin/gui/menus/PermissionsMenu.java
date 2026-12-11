package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.integrations.luckperms.PermissionBridge.Subject;
import com.sourceadmin.modules.permissions.PermissionService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

/** LuckPerms hub: browse users and groups. */
public final class PermissionsMenu extends Menu {

    public PermissionsMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "perms", parent);
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected void build() {
        if (plugin.getServer().getPluginManager().isPluginEnabled("UltraPermissions")) {
            item("ultra-permissions", "perms-ultra", Placeholders.EMPTY, 16, "navigate",
                    Permissions.PERMISSIONS_MANAGE, click -> {
                        boolean dispatched = viewer.performCommand("uperms");
                        if (!dispatched) {
                            plugin.languages().send(viewer, "perms.ultra.command-unavailable");
                        }
                    });
        }
        if (!module("permissions")) {
            item("track-admin", "perms-tracks-admin", Placeholders.EMPTY, 16, "navigate",
                Permissions.PERMISSIONS_TRACKS_MANAGE,
                click -> plugin.menus().open(viewer, new TrackAdminMenu(plugin, viewer, this)));
        back(22);
            return;
        }
        String perm = Permissions.PERMISSIONS_MANAGE;
        item("online", "perms-online", Placeholders.EMPTY, 10, "navigate", perm, click -> {
            final PlayerPickerMenu[] holder = new PlayerPickerMenu[1];
            holder[0] = new PlayerPickerMenu(plugin, viewer, this, "gui.picker.title", p -> true, picked ->
                    plugin.menus().open(viewer, new SubjectMenu(plugin, viewer, holder[0],
                            new Subject(false, picked.getUniqueId().toString(), picked.getName()))));
            plugin.menus().open(viewer, holder[0]);
        });
        item("search", "perms-search", Placeholders.EMPTY, 12, "navigate", perm, click ->
                plugin.prompts().ask(viewer, "prompts.player-name", Placeholders.EMPTY, text ->
                        plugin.lookup().resolve(text).whenComplete((target, error) -> plugin.sync(() -> {
                            if (error != null || target.isEmpty()) {
                                plugin.languages().send(viewer, "punish.msg.unknown-player", Placeholders.of("player", text));
                                return;
                            }
                            plugin.menus().open(viewer, new SubjectMenu(plugin, viewer, new PermissionsMenu(plugin, viewer, parent),
                                    new Subject(false, target.get().uuid().toString(), target.get().name())));
                        }))));
        item("groups", "perms-groups", Placeholders.EMPTY, 14, "navigate", perm,
                click -> plugin.menus().open(viewer, new GroupBrowserMenu(plugin, viewer, this)));
        back(22);
    }
}
