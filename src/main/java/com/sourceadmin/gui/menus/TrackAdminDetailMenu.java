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

/** Ordered group membership editor for one LuckPerms track. */
public final class TrackAdminDetailMenu extends PaginatedMenu<String> {
    private final String track;

    public TrackAdminDetailMenu(SourceAdmin plugin, Player viewer, Menu parent, String track) {
        super(plugin, viewer, "perms-track-detail", parent);
        this.track = track;
    }

    @Override protected List<String> entries() {
        return plugin.service(PermissionService.class)
                .map(service -> service.bridge().trackGroups(track)).orElse(List.of());
    }

    @Override protected ItemStack icon(String group) {
        Placeholders ph = Placeholders.of("group", group, "track", track);
        return plugin.icons().simple(Material.NAME_TAG,
                plugin.languages().component(viewer, "gui.perms-track-detail.group", ph),
                plugin.languages().components(viewer, "gui.perms-track-detail.group-lore", ph));
    }

    @Override protected boolean clickable() { return true; }
    @Override protected String entryPermission() { return Permissions.PERMISSIONS_TRACKS_MANAGE; }

    @Override protected void onEntryClick(String group, MenuClick click) {
        Placeholders ph = Placeholders.of("track", track, "group", group);
        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-track-group-remove", ph,
                Permissions.PERMISSIONS_TRACKS_MANAGE, actor -> plugin.service(PermissionService.class)
                        .ifPresent(service -> service.removeGroupFromTrack(actor, track, group,
                                () -> plugin.menus().open(viewer, new TrackAdminDetailMenu(plugin, viewer, parent, track))))));
    }

    @Override protected void decorate() {
        putIcon(46, "perms-track-add-group", Placeholders.of("track", track),
                Permissions.PERMISSIONS_TRACKS_MANAGE, "navigate", click ->
                        plugin.prompts().ask(viewer, "prompts.perms-track-add-group",
                                Placeholders.of("track", track), text -> {
                                    String[] parts = text.trim().split("\\|", 2);
                                    String group = parts[0].trim();
                                    int position = entries().size();
                                    if (parts.length == 2) {
                                        try { position = Integer.parseInt(parts[1].trim()) - 1; }
                                        catch (NumberFormatException ex) {
                                            plugin.languages().send(viewer, "perms.msg.invalid-group");
                                            return;
                                        }
                                    }
                                    final int index = position;
                                    plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this,
                                            "perms-track-group-add", Placeholders.of("track", track,
                                                    "group", group, "position", String.valueOf(index + 1)),
                                            Permissions.PERMISSIONS_TRACKS_MANAGE,
                                            actor -> plugin.service(PermissionService.class).ifPresent(service ->
                                                    service.addGroupToTrack(actor, track, group, index,
                                                            () -> plugin.menus().open(viewer,
                                                                    new TrackAdminDetailMenu(plugin, viewer, parent, track))))));
                                }));
        putIcon(52, "perms-track-delete", Placeholders.of("track", track),
                Permissions.PERMISSIONS_TRACKS_MANAGE, "navigate", click ->
                        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-track-delete",
                                Placeholders.of("track", track), Permissions.PERMISSIONS_TRACKS_MANAGE,
                                actor -> plugin.service(PermissionService.class).ifPresent(service ->
                                        service.deleteTrack(actor, track, () -> plugin.menus().open(viewer,
                                                new TrackAdminMenu(plugin, viewer, parent)))))));
    }
}
