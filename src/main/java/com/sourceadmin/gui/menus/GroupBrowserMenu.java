package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.integrations.luckperms.PermissionBridge.GroupInfo;
import com.sourceadmin.integrations.luckperms.PermissionBridge.Subject;
import com.sourceadmin.modules.permissions.PermissionService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class GroupBrowserMenu extends PaginatedMenu<GroupInfo> {

    public GroupBrowserMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "perms-groups", parent);
    }

    @Override
    protected List<GroupInfo> entries() {
        return plugin.service(PermissionService.class).map(s -> s.bridge().groups()).orElse(List.of());
    }

    @Override
    protected ItemStack icon(GroupInfo group) {
        Placeholders ph = Placeholders.of("group", group.name(), "display", group.displayName(),
                "weight", String.valueOf(group.weight()), "parents", String.valueOf(group.parents()));
        return plugin.icons().simple(Material.CHEST, plugin.languages().component(viewer, "gui.perms-groups.name", ph),
                plugin.languages().components(viewer, "gui.perms-groups.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.PERMISSIONS_MANAGE;
    }

    @Override
    protected void onEntryClick(GroupInfo group, MenuClick click) {
        plugin.menus().open(viewer, new SubjectMenu(plugin, viewer, this, new Subject(true, group.name(), group.name())));
    }

    @Override
    protected void decorate() {
        putIcon(46, "perms-group-create", Placeholders.EMPTY, Permissions.PERMISSIONS_GROUP_CREATE, "navigate", click ->
                plugin.prompts().ask(viewer, "prompts.perms-group", Placeholders.EMPTY, name ->
                        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-group-create",
                                Placeholders.of("group", name.trim()), Permissions.PERMISSIONS_GROUP_CREATE,
                                actor -> plugin.service(PermissionService.class).ifPresent(service ->
                                        service.createGroup(actor, name, () -> plugin.menus().open(viewer,
                                                new GroupBrowserMenu(plugin, viewer, parent))))))));
    }
}
