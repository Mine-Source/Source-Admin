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
import java.util.concurrent.CompletableFuture;

/** Groups the subject inherits from. Click removes (with confirmation); the add button asks for a group name. */
public final class ParentsMenu extends PaginatedMenu<String> {

    private final Subject subject;
    private final List<String> parents;

    private ParentsMenu(SourceAdmin plugin, Player viewer, Menu parent, Subject subject, List<String> parents) {
        super(plugin, viewer, "perms-parents", parent);
        this.subject = subject;
        this.parents = parents;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, Subject subject) {
        PermissionService service = plugin.service(PermissionService.class).orElse(null);
        if (service == null) {
            return;
        }
        CompletableFuture<Menu> future = service.bridge().parents(subject)
                .<Menu>thenApply(list -> new ParentsMenu(plugin, viewer, parent, subject, list));
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.perms-parents.title", Placeholders.of("name", subject.name()));
    }

    @Override
    protected List<String> entries() {
        return parents;
    }

    @Override
    protected ItemStack icon(String group) {
        Placeholders ph = Placeholders.of("group", group);
        return plugin.icons().simple(Material.CHEST, plugin.languages().component(viewer, "gui.perms-parents.name", ph),
                plugin.languages().components(viewer, "gui.perms-parents.lore", ph));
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
    protected void onEntryClick(String group, MenuClick click) {
        plugin.service(PermissionService.class).ifPresent(service ->
                plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-parent-remove",
                        Placeholders.of("group", group, "subject", subject.name()), Permissions.PERMISSIONS_MANAGE,
                        p -> service.removeParent(p, subject, group, () -> open(plugin, viewer, parent, subject)))));
    }

    @Override
    protected void decorate() {
        putIcon(46, "perms-parent-add", Placeholders.EMPTY, Permissions.PERMISSIONS_MANAGE, "navigate", click ->
                plugin.prompts().ask(viewer, "prompts.perms-group", Placeholders.EMPTY, text ->
                        plugin.service(PermissionService.class).ifPresent(service ->
                                plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-parent-add",
                                        Placeholders.of("group", text, "subject", subject.name()), Permissions.PERMISSIONS_MANAGE,
                                        p -> service.addParent(p, subject, text.trim(), () -> open(plugin, viewer, parent, subject)))))));
    }
}
