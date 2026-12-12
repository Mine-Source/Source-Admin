package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.permissions.PermissionService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Administrative track browser: create tracks and open their ordered group membership. */
public final class TrackAdminMenu extends PaginatedMenu<String> {
    public TrackAdminMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "perms-track-admin", parent);
    }

    @Override protected List<String> entries() {
        return plugin.service(PermissionService.class).map(service -> service.bridge().tracks()).orElse(List.of());
    }

    @Override protected ItemStack icon(String track) {
        Placeholders ph = Placeholders.of("track", track);
        return plugin.icons().simple(Material.RAIL,
                plugin.languages().component(viewer, "gui.perms-track-admin.entry", ph),
                plugin.languages().components(viewer, "gui.perms-track-admin.entry-lore", ph));
    }

    @Override protected boolean clickable() { return true; }
    @Override protected String entryPermission() { return Permissions.PERMISSIONS_TRACKS_MANAGE; }

    @Override protected void onEntryClick(String track, MenuClick click) {
        plugin.menus().open(viewer, new TrackAdminDetailMenu(plugin, viewer, this, track));
    }

    @Override protected void decorate() {
        putIcon(46, "perms-track-create", Placeholders.EMPTY, Permissions.PERMISSIONS_TRACKS_MANAGE, "navigate",
                click -> plugin.prompts().ask(viewer, "prompts.perms-track-name", Placeholders.EMPTY, name ->
                        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-track-create",
                                Placeholders.of("track", name.trim()), Permissions.PERMISSIONS_TRACKS_MANAGE,
                                actor -> plugin.service(PermissionService.class).ifPresent(service ->
                                        service.createTrack(actor, name, () -> plugin.menus().open(viewer,
                                                new TrackAdminMenu(plugin, viewer, parent))))))));
    }
}
