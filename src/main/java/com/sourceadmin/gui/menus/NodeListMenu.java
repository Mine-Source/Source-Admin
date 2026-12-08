package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.integrations.luckperms.PermissionBridge.NodeInfo;
import com.sourceadmin.integrations.luckperms.PermissionBridge.Subject;
import com.sourceadmin.modules.permissions.PermissionService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;

/** Permission nodes of a subject with value and context. Left click toggles the value, right click removes. */
public final class NodeListMenu extends PaginatedMenu<NodeInfo> {

    private final Subject subject;
    private final List<NodeInfo> nodes;

    private NodeListMenu(SourceAdmin plugin, Player viewer, Menu parent, Subject subject, List<NodeInfo> nodes) {
        super(plugin, viewer, "perms-nodes", parent);
        this.subject = subject;
        this.nodes = nodes;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, Subject subject) {
        PermissionService service = plugin.service(PermissionService.class).orElse(null);
        if (service == null) {
            return;
        }
        CompletableFuture<Menu> future = service.bridge().permissions(subject)
                .<Menu>thenApply(list -> new NodeListMenu(plugin, viewer, parent, subject, list));
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.perms-nodes.title", Placeholders.of("name", subject.name()));
    }

    @Override
    protected List<NodeInfo> entries() {
        return nodes;
    }

    @Override
    protected ItemStack icon(NodeInfo node) {
        Placeholders ph = Placeholders.of("node", node.key(), "context", node.contexts(),
                "expires", node.expiryEpochSeconds() == null ? "-" : DateUtil.format(node.expiryEpochSeconds() * 1000L));
        List<Component> lore = new ArrayList<>(plugin.languages().components(viewer, "gui.perms-nodes.lore", ph));
        if (!isGlobalPermanent(node)) {
            lore.addAll(plugin.languages().components(viewer, "gui.perms-nodes.read-only", Placeholders.EMPTY));
        }
        return plugin.icons().simple(node.value() ? Material.LIME_DYE : Material.RED_DYE,
                plugin.languages().component(viewer, node.value() ? "gui.perms-nodes.name-true" : "gui.perms-nodes.name-false", ph),
                lore);
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.PERMISSIONS_MANAGE;
    }

    private static boolean isGlobalPermanent(NodeInfo node) {
        return node.expiryEpochSeconds() == null
                && (node.contexts() == null || node.contexts().isBlank()
                || node.contexts().equalsIgnoreCase("global"));
    }

    @Override
    protected void onEntryClick(NodeInfo node, MenuClick click) {
        if (!isGlobalPermanent(node)) {
            plugin.languages().send(viewer, "perms.msg.context-readonly");
            return;
        }
        PermissionService service = plugin.service(PermissionService.class).orElse(null);
        if (service == null) {
            return;
        }
        Runnable reopen = () -> open(plugin, viewer, parent, subject);
        Placeholders ph = Placeholders.of("node", node.key(), "subject", subject.name(), "value", String.valueOf(!node.value()));
        if (click.type().isRightClick()) {
            plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-remove", ph, Permissions.PERMISSIONS_MANAGE,
                    p -> service.removePermission(p, subject, node.key(), reopen)));
        } else {
            plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-toggle", ph, Permissions.PERMISSIONS_MANAGE,
                    p -> service.setPermission(p, subject, node.key(), !node.value(), reopen)));
        }
    }
}
