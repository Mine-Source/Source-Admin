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
import org.bukkit.permissions.Permission;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Permission nodes registered by any installed plugin (search result, max 300). Click grants the node to the subject. */
public final class RegisteredNodesMenu extends PaginatedMenu<Permission> {

    private final Subject subject;
    private final String query;

    public RegisteredNodesMenu(SourceAdmin plugin, Player viewer, Menu parent, Subject subject, String query) {
        super(plugin, viewer, "perms-registered", parent);
        this.subject = subject;
        this.query = query;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.perms-registered.title", Placeholders.of("query", query));
    }

    @Override
    protected List<Permission> entries() {
        List<Permission> result = new ArrayList<>();
        for (Permission permission : plugin.getServer().getPluginManager().getPermissions()) {
            if (permission.getName().toLowerCase(Locale.ROOT).contains(query)) {
                result.add(permission);
            }
        }
        result.sort(Comparator.comparing(Permission::getName));
        return result.size() > 300 ? new ArrayList<>(result.subList(0, 300)) : result;
    }

    @Override
    protected ItemStack icon(Permission permission) {
        String description = permission.getDescription();
        Placeholders ph = Placeholders.of("node", permission.getName(),
                "description", description == null || description.isBlank() ? "-" : description,
                "has", String.valueOf(viewer.hasPermission(permission.getName())));
        return plugin.icons().simple(Material.PAPER, plugin.languages().component(viewer, "gui.perms-registered.name", ph),
                plugin.languages().components(viewer, "gui.perms-registered.lore", ph));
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
    protected void onEntryClick(Permission permission, MenuClick click) {
        plugin.service(PermissionService.class).ifPresent(service ->
                plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-add",
                        Placeholders.of("node", permission.getName(), "value", "true", "subject", subject.name()),
                        Permissions.PERMISSIONS_MANAGE,
                        p -> service.setPermission(p, subject, permission.getName(), true, () -> { }))));
    }
}
