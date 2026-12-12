package com.sourceadmin.modules.permissions;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.integrations.luckperms.PermissionBridge;
import com.sourceadmin.integrations.luckperms.PermissionBridge.Subject;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.DurationParser;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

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

    private boolean hasGlobal(CommandSender actor, String node) {
        if (actor instanceof Player player) {
            // Bukkit's default-op grants are not necessarily represented in LuckPerms cached data.
            if (player.isOp() && player.hasPermission(node)) return true;
            return bridge.hasGlobalPermission(player.getUniqueId(), node);
        }
        return actor.hasPermission(node);
    }

    private boolean canEdit(CommandSender actor, Subject subject) {
        if (!plugin.permissions().require(actor, Permissions.PERMISSIONS_MANAGE)
                || !hasGlobal(actor, Permissions.PERMISSIONS_MANAGE)) {
            plugin.languages().send(actor, "perms.msg.escalation",
                    Placeholders.of("node", Permissions.PERMISSIONS_MANAGE));
            return false;
        }
        if (!subject.group() && actor instanceof Player player && player.getUniqueId().equals(subject.uuid())
                && !hasGlobal(actor, Permissions.PERMISSIONS_SELF)) {
            plugin.languages().send(actor, "perms.msg.self");
            return false;
        }
        if (subject.group() && actor instanceof Player player
                && !hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)
                && !Boolean.FALSE.equals(bridge.isUserInGroup(player.getUniqueId(), subject.id()))) {
            plugin.languages().send(actor, "perms.msg.self-group");
            return false;
        }
        return true;
    }

    private boolean canGrant(CommandSender actor, String node) {
        if (hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)) {
            return true;
        }
        String lower = node.toLowerCase(Locale.ROOT);
        boolean heldGlobally = hasGlobal(actor, lower);
        if (!heldGlobally && actor instanceof Player player && player.isOp()) {
            heldGlobally = player.hasPermission(lower);
        }
        if (lower.contains("*") || lower.startsWith("sourceadmin.") || !heldGlobally) {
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
        if (afterwards != null) afterwards.run();
    }

    private void run(CommandSender actor, Subject subject, String action, String detail,
                     CompletableFuture<Boolean> operation, Runnable afterwards) {
        try {
            operation.whenComplete((ok, error) -> plugin.sync(() -> report(actor, subject, action, detail,
                    error == null && Boolean.TRUE.equals(ok), afterwards)));
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "Permission operation could not be scheduled: " + action, ex);
            plugin.sync(() -> report(actor, subject, action, detail, false, afterwards));
        }
    }

    public void setPermission(CommandSender actor, Subject subject, String node, boolean value, Runnable afterwards) {
        if (!canEdit(actor, subject)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String key = node == null ? "" : node.trim();
        if (!validNode(key)) {
            plugin.languages().send(actor, "perms.msg.invalid-node");
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!canGrant(actor, key)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, subject, "set", key + "=" + value, bridge.setPermission(subject, key, value), afterwards);
    }

    public void removePermission(CommandSender actor, Subject subject, String node, Runnable afterwards) {
        if (!canEdit(actor, subject)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String key = node == null ? "" : node.trim();
        if (!validNode(key)) {
            plugin.languages().send(actor, "perms.msg.invalid-node");
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!canGrant(actor, key)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, subject, "remove", key, bridge.removePermission(subject, key), afterwards);
    }

    public void addParent(CommandSender actor, Subject subject, String group, Runnable afterwards) {
        if (!canEdit(actor, subject)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String key = group == null ? "" : group.trim();
        if (!key.matches("[A-Za-z0-9_.-]{1,64}")) {
            plugin.languages().send(actor, "perms.msg.invalid-node");
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!bridge.groupExists(key)) {
            plugin.languages().send(actor, "perms.msg.no-group", Placeholders.of("group", key));
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)
                && !hasGlobal(actor, "group." + key.toLowerCase(Locale.ROOT))) {
            plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", "group." + key));
            if (afterwards != null) afterwards.run();
            return;
        }
        if (subject.group() && bridge.wouldCreateGroupCycle(subject.id(), key)) {
            plugin.languages().send(actor, "perms.msg.invalid-node");
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, subject, "parent.add", key, bridge.addParent(subject, key), afterwards);
    }

    public void removeParent(CommandSender actor, Subject subject, String group, Runnable afterwards) {
        if (!canEdit(actor, subject)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String key = group == null ? "" : group.trim();
        if (!key.matches("[A-Za-z0-9_.-]{1,64}")) {
            plugin.languages().send(actor, "perms.msg.invalid-node");
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!bridge.groupExists(key)) {
            plugin.languages().send(actor, "perms.msg.no-group", Placeholders.of("group", key));
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)
                && !hasGlobal(actor, "group." + key.toLowerCase(Locale.ROOT))) {
            plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", "group." + key));
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, subject, "parent.remove", key, bridge.removeParent(subject, key), afterwards);
    }

    public void promote(CommandSender actor, Subject user, String track, boolean up, Runnable afterwards) {
        if (!canEdit(actor, user)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String key = track == null ? "" : track.trim();
        if (user.group() || !bridge.tracks().stream().anyMatch(value -> value.equalsIgnoreCase(key))) {
            plugin.languages().send(actor, "perms.msg.invalid-node");
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!plugin.permissions().require(actor, Permissions.PERMISSIONS_TRACKS_MANAGE)
                || !hasGlobal(actor, Permissions.PERMISSIONS_TRACKS_MANAGE)
                || !hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)) {
            plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", "track." + key));
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, user, up ? "track.promote" : "track.demote", key,
                up ? bridge.promote(user.uuid(), key) : bridge.demote(user.uuid(), key), afterwards);
    }

    private boolean canManageGroups(CommandSender actor, String capability) {
        return plugin.permissions().require(actor, Permissions.PERMISSIONS_MANAGE)
                && plugin.permissions().require(actor, capability)
                && plugin.permissions().require(actor, Permissions.PERMISSIONS_ESCALATE)
                && hasGlobal(actor, capability)
                && hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE);
    }

    public void createGroup(CommandSender actor, String name, Runnable afterwards) {
        String key = name == null ? "" : name.trim();
        if (!canManageGroups(actor, Permissions.PERMISSIONS_GROUP_CREATE)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!key.matches("[A-Za-z0-9_.-]{1,64}") || bridge.groupExists(key)) {
            plugin.languages().send(actor, "perms.msg.invalid-group");
            if (afterwards != null) afterwards.run();
            return;
        }
        Subject subject = new Subject(true, key, key);
        run(actor, subject, "group.create", key, bridge.createGroup(key), afterwards);
    }

    public void deleteGroup(CommandSender actor, String name, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_GROUP_DELETE)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        if (name == null || !name.matches("[A-Za-z0-9_.-]{1,64}") || name.equalsIgnoreCase("default")
                || !bridge.groupExists(name)) {
            plugin.languages().send(actor, "perms.msg.invalid-group");
            if (afterwards != null) afterwards.run();
            return;
        }
        bridge.groupHasReferences(name).whenComplete((used, error) -> plugin.sync(() -> {
            if (error != null || !Boolean.FALSE.equals(used)) {
                plugin.languages().send(actor, "perms.msg.group-in-use");
                if (afterwards != null) afterwards.run();
                return;
            }
            run(actor, new Subject(true, name, name), "group.delete", "delete " + name,
                    bridge.deleteGroup(name), afterwards);
        }));
    }

    public void renameGroup(CommandSender actor, String oldName, String newName, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_GROUP_DELETE)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String replacement = newName == null ? "" : newName.trim();
        if (oldName == null || !oldName.matches("[A-Za-z0-9_.-]{1,64}")
                || oldName.equalsIgnoreCase("default")
                || !replacement.matches("[A-Za-z0-9_.-]{1,64}")
                || oldName.equalsIgnoreCase(replacement) || !bridge.groupExists(oldName)
                || bridge.groupExists(replacement)) {
            plugin.languages().send(actor, "perms.msg.invalid-group");
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, new Subject(true, oldName, oldName), "group.rename", oldName + " -> " + replacement,
                bridge.renameGroup(oldName, replacement), afterwards);
    }

    public void setGroupWeight(CommandSender actor, String name, int weight, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_ESCALATE)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!bridge.groupExists(name) || weight < -1_000_000 || weight > 1_000_000) {
            plugin.languages().send(actor, "perms.msg.invalid-group");
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, new Subject(true, name, name), "group.weight", String.valueOf(weight),
                bridge.setGroupWeight(name, weight), afterwards);
    }

    public void setGroupDisplayName(CommandSender actor, String name, String displayName, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_ESCALATE)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String value = displayName == null ? "" : displayName.trim();
        if (!bridge.groupExists(name) || value.length() > 64) {
            plugin.languages().send(actor, "perms.msg.invalid-group");
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, new Subject(true, name, name), "group.display-name",
                value.isEmpty() ? "(reset)" : value, bridge.setGroupDisplayName(name, value), afterwards);
    }

    public void setGroupPrefix(CommandSender actor, String group, String prefix, int priority, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_ESCALATE)) { if (afterwards != null) afterwards.run(); return; }
        String value = prefix == null ? "" : prefix.trim();
        if (!bridge.groupExists(group) || value.length() > 128 || priority < -1_000_000 || priority > 1_000_000) {
            plugin.languages().send(actor, "perms.msg.invalid-group"); if (afterwards != null) afterwards.run(); return;
        }
        run(actor, new Subject(true, group, group), "group.prefix", value + " (priority " + priority + ")",
                bridge.setGroupPrefix(group, value, priority), afterwards);
    }

    public void setGroupSuffix(CommandSender actor, String group, String suffix, int priority, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_ESCALATE)) { if (afterwards != null) afterwards.run(); return; }
        String value = suffix == null ? "" : suffix.trim();
        if (!bridge.groupExists(group) || value.length() > 128 || priority < -1_000_000 || priority > 1_000_000) {
            plugin.languages().send(actor, "perms.msg.invalid-group"); if (afterwards != null) afterwards.run(); return;
        }
        run(actor, new Subject(true, group, group), "group.suffix", value + " (priority " + priority + ")",
                bridge.setGroupSuffix(group, value, priority), afterwards);
    }

    public void setGroupMeta(CommandSender actor, String group, String key, String value, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_ESCALATE)) { if (afterwards != null) afterwards.run(); return; }
        String cleanKey = key == null ? "" : key.trim();
        String cleanValue = value == null ? "" : value.trim();
        if (!bridge.groupExists(group) || !cleanKey.matches("[A-Za-z0-9_.-]{1,64}") || cleanValue.length() > 128) {
            plugin.languages().send(actor, "perms.msg.invalid-group"); if (afterwards != null) afterwards.run(); return;
        }
        run(actor, new Subject(true, group, group), "group.meta", cleanKey + "=" + cleanValue,
                bridge.setGroupMeta(group, cleanKey, cleanValue), afterwards);
    }

    public void setSubjectPrefix(CommandSender actor, Subject subject, String prefix, int priority, Runnable afterwards) {
        if (!canEdit(actor, subject) || !plugin.permissions().require(actor, Permissions.PERMISSIONS_ESCALATE)
                || !hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String value = prefix == null ? "" : prefix.trim();
        if (value.length() > 128 || priority < -1_000_000 || priority > 1_000_000) {
            plugin.languages().send(actor, "perms.msg.invalid-group");
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, subject, "subject.prefix", value + " (priority " + priority + ")",
                bridge.setSubjectPrefix(subject, value, priority), afterwards);
    }

    public void setSubjectSuffix(CommandSender actor, Subject subject, String suffix, int priority, Runnable afterwards) {
        if (!canEdit(actor, subject) || !plugin.permissions().require(actor, Permissions.PERMISSIONS_ESCALATE)
                || !hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String value = suffix == null ? "" : suffix.trim();
        if (value.length() > 128 || priority < -1_000_000 || priority > 1_000_000) {
            plugin.languages().send(actor, "perms.msg.invalid-group");
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, subject, "subject.suffix", value + " (priority " + priority + ")",
                bridge.setSubjectSuffix(subject, value, priority), afterwards);
    }

    public void setSubjectMeta(CommandSender actor, Subject subject, String key, String value, Runnable afterwards) {
        if (!canEdit(actor, subject) || !plugin.permissions().require(actor, Permissions.PERMISSIONS_ESCALATE)
                || !hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String cleanKey = key == null ? "" : key.trim();
        String cleanValue = value == null ? "" : value.trim();
        if (!cleanKey.matches("[A-Za-z0-9_.-]{1,64}") || cleanValue.length() > 128) {
            plugin.languages().send(actor, "perms.msg.invalid-group");
            if (afterwards != null) afterwards.run();
            return;
        }
        run(actor, subject, "subject.meta", cleanKey + "=" + cleanValue,
                bridge.setSubjectMeta(subject, cleanKey, cleanValue), afterwards);
    }

    public void createTrack(CommandSender actor, String name, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_TRACKS_MANAGE)) { if (afterwards != null) afterwards.run(); return; }
        String key = name == null ? "" : name.trim();
        if (!key.matches("[A-Za-z0-9_.-]{1,64}") || bridge.tracks().stream().anyMatch(t -> t.equalsIgnoreCase(key))) {
            plugin.languages().send(actor, "perms.msg.invalid-group"); if (afterwards != null) afterwards.run(); return;
        }
        run(actor, new Subject(true, key, key), "track.create", key, bridge.createTrack(key), afterwards);
    }

    public void deleteTrack(CommandSender actor, String name, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_TRACKS_MANAGE)) { if (afterwards != null) afterwards.run(); return; }
        String key = name == null ? "" : name.trim();
        if (!bridge.tracks().stream().anyMatch(t -> t.equalsIgnoreCase(key))) {
            plugin.languages().send(actor, "perms.msg.invalid-group"); if (afterwards != null) afterwards.run(); return;
        }
        run(actor, new Subject(true, key, key), "track.delete", key, bridge.deleteTrack(key), afterwards);
    }

    public void addGroupToTrack(CommandSender actor, String track, String group, int position, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_TRACKS_MANAGE)) { if (afterwards != null) afterwards.run(); return; }
        if (!bridge.groupExists(group) || !bridge.tracks().stream().anyMatch(t -> t.equalsIgnoreCase(track)) || position < 0) {
            plugin.languages().send(actor, "perms.msg.invalid-group"); if (afterwards != null) afterwards.run(); return;
        }
        run(actor, new Subject(true, track, track), "track.group.add", group + " at " + position,
                bridge.addGroupToTrack(track, group, position), afterwards);
    }

    public void removeGroupFromTrack(CommandSender actor, String track, String group, Runnable afterwards) {
        if (!canManageGroups(actor, Permissions.PERMISSIONS_TRACKS_MANAGE)) { if (afterwards != null) afterwards.run(); return; }
        run(actor, new Subject(true, track, track), "track.group.remove", group,
                bridge.removeGroupFromTrack(track, group), afterwards);
    }

    public void addTemporaryParent(CommandSender actor, Subject subject, String group, String duration,
            String context, Runnable afterwards) {
        if (!canEdit(actor, subject)) { if (afterwards != null) afterwards.run(); return; }
        String key = group == null ? "" : group.trim();
        var millis = DurationParser.parse(duration);
        if (subject.group() || !key.matches("[A-Za-z0-9_.-]{1,64}") || !bridge.groupExists(key) || millis.isEmpty()) {
            plugin.languages().send(actor, "perms.msg.invalid-group");
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)
                && !hasGlobal(actor, "group." + key.toLowerCase(Locale.ROOT))) {
            plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", "group." + key));
            if (afterwards != null) afterwards.run();
            return;
        }
        String contextKey = null;
        String contextValue = null;
        if (context != null && !context.isBlank()) {
            if (!plugin.permissions().require(actor, Permissions.PERMISSIONS_CONTEXTS_MANAGE)
                    || !hasGlobal(actor, Permissions.PERMISSIONS_CONTEXTS_MANAGE)
                    || !hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)) {
                plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", "context." + context));
                if (afterwards != null) afterwards.run();
                return;
            }
            String[] pair = context.trim().split("=", 2);
            if (pair.length != 2 || !pair[0].matches("[A-Za-z0-9_.-]{1,64}")
                    || !pair[1].matches("[A-Za-z0-9_.:-]{1,128}")) {
                plugin.languages().send(actor, "perms.msg.invalid-context");
                if (afterwards != null) afterwards.run();
                return;
            }
            contextKey = pair[0];
            contextValue = pair[1];
        }
        long expiry = java.time.Instant.now().plusMillis(millis.get()).getEpochSecond();
        run(actor, subject, "parent.temporary", "group=" + key + " until " + expiry
                        + (contextKey == null ? "" : " context " + contextKey + "=" + contextValue),
                bridge.addTemporaryParent(subject, key, expiry, contextKey, contextValue), afterwards);
    }

    public void setContextualPermission(CommandSender actor, Subject subject, String node, boolean value,
            String context, Runnable afterwards) {
        if (!canEdit(actor, subject)) { if (afterwards != null) afterwards.run(); return; }
        String key = node == null ? "" : node.trim();
        String[] pair = context == null ? new String[0] : context.trim().split("=", 2);
        if (!validNode(key) || pair.length != 2 || !pair[0].matches("[A-Za-z0-9_.-]{1,64}")
                || !pair[1].matches("[A-Za-z0-9_.:-]{1,128}")) {
            plugin.languages().send(actor, "perms.msg.invalid-context");
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!plugin.permissions().require(actor, Permissions.PERMISSIONS_CONTEXTS_MANAGE)
                || !hasGlobal(actor, Permissions.PERMISSIONS_CONTEXTS_MANAGE)
                || !hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)) {
            plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", "context." + context));
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!canGrant(actor, key)) { if (afterwards != null) afterwards.run(); return; }
        run(actor, subject, "set.contextual", key + "=" + value + " context " + pair[0] + "=" + pair[1],
                bridge.setContextualPermission(subject, key, value, pair[0], pair[1]), afterwards);
    }

    public void setTemporaryPermission(CommandSender actor, Subject subject, String node, boolean value,
            String duration, String context, Runnable afterwards) {
        if (!canEdit(actor, subject)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        String key = node == null ? "" : node.trim();
        var millis = DurationParser.parse(duration);
        String contextKey = null;
        String contextValue = null;
        if (context != null && !context.isBlank()) {
            if (!plugin.permissions().require(actor, Permissions.PERMISSIONS_CONTEXTS_MANAGE)
                    || !hasGlobal(actor, Permissions.PERMISSIONS_CONTEXTS_MANAGE)
                    || !hasGlobal(actor, Permissions.PERMISSIONS_ESCALATE)) {
                plugin.languages().send(actor, "perms.msg.escalation", Placeholders.of("node", "context." + context));
                if (afterwards != null) afterwards.run();
                return;
            }
            String[] pair = context.trim().split("=", 2);
            if (pair.length != 2 || !pair[0].matches("[A-Za-z0-9_.-]{1,64}")
                    || !pair[1].matches("[A-Za-z0-9_.:-]{1,128}")) {
                plugin.languages().send(actor, "perms.msg.invalid-context");
                if (afterwards != null) afterwards.run();
                return;
            }
            contextKey = pair[0];
            contextValue = pair[1];
        }
        if (!validNode(key) || millis.isEmpty()) {
            plugin.languages().send(actor, "perms.msg.invalid-node");
            if (afterwards != null) afterwards.run();
            return;
        }
        if (!canGrant(actor, key)) {
            if (afterwards != null) afterwards.run();
            return;
        }
        long expiry = java.time.Instant.now().plusMillis(millis.get()).getEpochSecond();
        String detail = key + "=" + value + " until " + expiry
                + (contextKey == null ? "" : " context " + contextKey + "=" + contextValue);
        run(actor, subject, "set.temporary", detail,
                bridge.setTemporaryPermission(subject, key, value, expiry, contextKey, contextValue), afterwards);
    }
}
