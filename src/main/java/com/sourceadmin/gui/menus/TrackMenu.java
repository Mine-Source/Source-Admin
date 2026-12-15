package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.integrations.luckperms.PermissionBridge.Subject;
import com.sourceadmin.modules.permissions.PermissionService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** LuckPerms tracks: left click promotes the user, right click demotes (with confirmation). */
public final class TrackMenu extends PaginatedMenu<String> {

    private final Subject subject;

    public TrackMenu(SourceAdmin plugin, Player viewer, Menu parent, Subject subject) {
        super(plugin, viewer, "perms-tracks", parent);
        this.subject = subject;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.perms-tracks.title", Placeholders.of("name", subject.name()));
    }

    @Override
    protected List<String> entries() {
        return plugin.service(PermissionService.class).map(s -> s.bridge().tracks()).orElse(List.of());
    }

    @Override
    protected ItemStack icon(String track) {
        Placeholders ph = Placeholders.of("track", track);
        return plugin.icons().simple(Material.RAIL, plugin.languages().component(viewer, "gui.perms-tracks.name", ph),
                plugin.languages().components(viewer, "gui.perms-tracks.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.PERMISSIONS_TRACKS_MANAGE;
    }

    @Override
    protected void onEntryClick(String track, MenuClick click) {
        boolean up = !click.type().isRightClick();
        plugin.service(PermissionService.class).ifPresent(service ->
                plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, up ? "perms-promote" : "perms-demote",
                        Placeholders.of("track", track, "subject", subject.name()), Permissions.PERMISSIONS_TRACKS_MANAGE,
                        p -> service.promote(p, subject, track, up, () -> { }))));
    }
}
