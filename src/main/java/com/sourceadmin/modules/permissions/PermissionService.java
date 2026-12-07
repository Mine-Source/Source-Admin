package com.sourceadmin.modules.permissions;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.integrations.luckperms.PermissionBridge;
import com.sourceadmin.integrations.luckperms.PermissionBridge.Subject;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Guards every LuckPerms change: permission check, no self-editing, no privilege escalation (you can only grant
 * nodes and groups you hold yourself) and a full audit trail. The GUI asks for confirmation before calling it.
 */
public final class PermissionService {

    private final SourceAdmin plugin;
    private final PermissionBridge bridge;

    public PermissionService(SourceAdmin plugin, PermissionBridge bridge) {
        this.plugin = plugin;
        this.bridge = bridge;
    }

    public PermissionBridge bridge() {
        return bridge;
    }

    private boolean canEdit(CommandSender actor, Subject subject) {
        if (!plugin.permissions().require(actor, Permissions.PERMISSIONS_MANAGE)) {
            return false;
        }
        if (!subject.group() && actor instanceof Player player && player.getUniqueId().equals(subject.uuid())
                && !player.hasPermission(Permissions.PERMISSIONS_SELF)) {
            plugin.languages().send(actor, "perms.msg.self");
            return false;
        }
        return true;
    }

    private boolean canGrant(CommandSender actor, String node) {
        if (actor.hasPermission(Permissions.PERMISSIONS_ESCALATE)) {
            return true;
        }
        String lower = node.toLowerCase(Locale.ROOT);
        if (lower.contains("*") || lower.startsWith("sourceadmin.") || !actor.hasPermission(lower)) {
            plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", node));
            return false;
        }
        return true;
    }

    private static boolean validNode(String node) {
        return node.matches("[A-Za-z0-9_.*:\\-]{1,200}");
    }

    private void report(CommandSender actor, Subject subject, String action, String detail, boolean ok, Runnable afterwards) {
        plugin.languages().send(actor, ok ? "perms.msg.done" : "perms.msg.failed",
                Placeholders.of("subject", subject.name(), "detail", detail));
        if (ok) {
            plugin.audit().ifPresent(a -> a.log(actor, "permissions." + action, subject.group() ? null : subject.uuid(),
                    (subject.group() ? "group " : "user ") + subject.name() + ": " + detail));
            if (actor instanceof Player player) {
                plugin.sounds().play(player, "success");
            }
        }
        afterwards.run();
    }

    private void run(CommandSender actor, Subject subject, String action, String detail,
                     CompletableFuture<Boolean> operation, Runnable afterwards) {
        operation.whenComplete((ok, error) -> plugin.sync(() -> report(actor, subject, action, detail,
                error == null && Boolean.TRUE.equals(ok), afterwards)));
    }

    public void setPermission(CommandSender actor, Subject subject, String node, boolean value, Runnable afterwards) {
        if (!canEdit(actor, subject)) {
            return;
        }
        String key = node.trim();
        if (!validNode(key)) {
            plugin.languages().send(actor, "perms.msg.invalid-node");
            return;
        }
        if (!canGrant(actor, key)) {
            return;
        }
        run(actor, subject, "set", key + "=" + value, bridge.setPermission(subject, key, value), afterwards);
    }

    public void removePermission(CommandSender actor, Subject subject, String node, Runnable afterwards) {
        if (!canEdit(actor, subject)) {
            return;
        }
        String key = node == null ? "" : node.trim();
        if (!validNode(key)) {
            plugin.languages().send(actor, "perms.msg.invalid-node");
            return;
        }
        if (!canGrant(actor, key)) {
            return;
        }
        run(actor, subject, "remove", key, bridge.removePermission(subject, key), afterwards);
    }

    public void addParent(CommandSender actor, Subject subject, String group, Runnable afterwards) {
        if (!canEdit(actor, subject)) {
            return;
        }
        if (!bridge.groupExists(group)) {
            plugin.languages().send(actor, "perms.msg.no-group", Placeholders.of("group", group));
            return;
        }
        if (!actor.hasPermission(Permissions.PERMISSIONS_ESCALATE) && !actor.hasPermission("group." + group.toLowerCase(Locale.ROOT))) {
            plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", "group." + group));
            return;
        }
        if (subject.group() && subject.id().equalsIgnoreCase(group)) {
            plugin.languages().send(actor, "perms.msg.invalid-node");
            return;
        }
        run(actor, subject, "parent.add", group, bridge.addParent(subject, group), afterwards);
    }

    public void removeParent(CommandSender actor, Subject subject, String group, Runnable afterwards) {
        if (!canEdit(actor, subject)) {
            return;
        }
        if (!bridge.groupExists(group)) {
            plugin.languages().send(actor, "perms.msg.no-group", Placeholders.of("group", group));
            return;
        }
        if (!actor.hasPermission(Permissions.PERMISSIONS_ESCALATE)
                && !actor.hasPermission("group." + group.toLowerCase(Locale.ROOT))) {
            plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", "group." + group));
            return;
        }
        run(actor, subject, "parent.remove", group, bridge.removeParent(subject, group), afterwards);
    }

    public void promote(CommandSender actor, Subject user, String track, boolean up, Runnable afterwards) {
        if (!canEdit(actor, user) || user.group()) {
            return;
        }
        if (!actor.hasPermission(Permissions.PERMISSIONS_ESCALATE)) {
            plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", "track." + track));
            return;
        }
        run(actor, user, up ? "track.promote" : "track.demote", track,
                up ? bridge.promote(user.uuid(), track) : bridge.demote(user.uuid(), track), afterwards);
    }
}
