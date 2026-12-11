package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.integrations.luckperms.PermissionBridge.Subject;
import com.sourceadmin.modules.permissions.PermissionService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.Locale;

/** A LuckPerms user or group: permissions, parents, search of registered nodes and tracks. */
public final class SubjectMenu extends Menu {

    private final Subject subject;

    public SubjectMenu(SourceAdmin plugin, Player viewer, Menu parent, Subject subject) {
        super(plugin, viewer, "perms-subject", parent);
        this.subject = subject;
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, subject.group() ? "gui.perms-subject.title-group" : "gui.perms-subject.title-user",
                Placeholders.of("name", subject.name()));
    }

    private static String[] parse(String input) {
        String[] parts = input.trim().split("\\s+");
        String node = parts[0];
        boolean value = parts.length < 2 || !parts[1].equalsIgnoreCase("false");
        return new String[]{node, String.valueOf(value)};
    }

    @Override
    protected void build() {
        PermissionService service = plugin.service(PermissionService.class).orElse(null);
        if (service == null) {
            back(31);
            return;
        }
        String perm = Permissions.PERMISSIONS_MANAGE;
        Placeholders ph = Placeholders.of("name", subject.name(), "id", subject.id());
        put(4, plugin.icons().build(viewer, subject.group() ? "perms-info-group" : "perms-info-user", ph), null);
        item("permissions", "perms-nodes", ph, 10, "navigate", perm, click -> NodeListMenu.open(plugin, viewer, this, subject));
        item("parents", "perms-parents", ph, 11, "navigate", perm, click -> ParentsMenu.open(plugin, viewer, this, subject));
        item("add", "perms-add", ph, 12, "navigate", perm, click ->
                plugin.prompts().ask(viewer, "prompts.perms-add", Placeholders.EMPTY, text -> {
                    String[] parts = parse(text);
                    plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-add",
                            Placeholders.of("node", parts[0], "value", parts[1], "subject", subject.name()), perm,
                            p -> service.setPermission(p, subject, parts[0], Boolean.parseBoolean(parts[1]), () -> { })));
                }));
        item("registered", "perms-registered", ph, 13, "navigate", perm, click ->
                plugin.prompts().ask(viewer, "prompts.perms-search", Placeholders.EMPTY, text ->
                        plugin.menus().open(viewer, new RegisteredNodesMenu(plugin, viewer, this, subject, text.toLowerCase(Locale.ROOT)))));
        item("temporary", "perms-temp-add", ph, 17, "navigate", perm, click ->
                plugin.prompts().ask(viewer, "prompts.perms-temp", ph, text -> {
                    String[] parts = text.trim().split("\\s+", 4);
                    if (parts.length < 3) {
                        plugin.languages().send(viewer, "perms.msg.invalid-node");
                        return;
                    }
                    String node = parts[0];
                    boolean value = !parts[1].equalsIgnoreCase("false");
                    String duration = parts[2];
                    String context = parts.length == 4 ? parts[3] : "";
                    plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-temp-add",
                            Placeholders.of("node", node, "value", String.valueOf(value), "duration", duration,
                                    "context", context.isBlank() ? "global" : context, "subject", subject.name()),
                            perm, actor -> service.setTemporaryPermission(actor, subject, node, value, duration, context, () -> { })));
                }));
        if (!subject.group()) {
            item("tracks", "perms-tracks", ph, 14, "navigate", Permissions.PERMISSIONS_TRACKS_MANAGE,
                    click -> plugin.menus().open(viewer, new TrackMenu(plugin, viewer, this, subject)));
        }
        if (subject.group()) {
            item("weight", "perms-group-weight", ph, 15, "navigate", Permissions.PERMISSIONS_ESCALATE, click ->
                    plugin.prompts().ask(viewer, "prompts.perms-group-weight", ph, text -> {
                        final int weight;
                        try { weight = Integer.parseInt(text.trim()); }
                        catch (NumberFormatException ex) {
                            plugin.languages().send(viewer, "perms.msg.invalid-group");
                            return;
                        }
                        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-group-weight",
                                Placeholders.of("name", subject.name(), "weight", String.valueOf(weight)),
                                Permissions.PERMISSIONS_ESCALATE, actor -> service.setGroupWeight(actor, subject.id(), weight, () -> { })));
                    }));
            item("display", "perms-group-display", ph, 16, "navigate", Permissions.PERMISSIONS_ESCALATE, click ->
                    plugin.prompts().ask(viewer, "prompts.perms-group-display", ph, text ->
                            plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-group-display",
                                    Placeholders.of("name", subject.name(), "display", text.trim()),
                                    Permissions.PERMISSIONS_ESCALATE,
                                    actor -> service.setGroupDisplayName(actor, subject.id(), text, () -> { })))));
            item("rename", "perms-group-rename", ph, 25, "navigate", Permissions.PERMISSIONS_ESCALATE, click ->
                    plugin.prompts().ask(viewer, "prompts.perms-group-rename", ph, newName ->
                            plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-group-rename",
                                    Placeholders.of("name", subject.name(), "new-name", newName.trim()),
                                    Permissions.PERMISSIONS_GROUP_DELETE,
                                    actor -> service.renameGroup(actor, subject.id(), newName, () ->
                                            plugin.menus().open(viewer, new GroupBrowserMenu(plugin, viewer, parent)))))));
            item("delete", "perms-group-delete", ph, 26, "navigate", Permissions.PERMISSIONS_ESCALATE, click ->
                    plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "perms-group-delete",
                            Placeholders.of("name", subject.name()), Permissions.PERMISSIONS_GROUP_DELETE,
                            actor -> service.deleteGroup(actor, subject.id(), () ->
                                    plugin.menus().open(viewer, new GroupBrowserMenu(plugin, viewer, parent))))));
        }
        back(31);
    }
}
