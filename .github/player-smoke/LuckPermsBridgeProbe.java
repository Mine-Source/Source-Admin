package com.minesource.sourceadminprobe;

import com.sourceadmin.integrations.luckperms.LuckPermsBridge;
import com.sourceadmin.integrations.luckperms.PermissionBridge;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.InheritanceNode;
import net.luckperms.api.node.types.PermissionNode;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * CI-only black-box probe. Runs against the real LuckPerms plugin on a real Paper server.
 * It deliberately exercises SourceAdmin's public bridge rather than a mocked LuckPerms API.
 */
public final class LuckPermsBridgeProbe extends JavaPlugin {
    @Override
    public void onEnable() {
        getLogger().info("LP_BRIDGE_PROBE_STARTED");
        Thread probe = new Thread(this::runProbe, "sourceadmin-luckperms-probe");
        probe.setDaemon(true);
        probe.start();
    }

    private void runProbe() {
        LuckPerms lp = LuckPermsProvider.get();
        LuckPermsBridge bridge = new LuckPermsBridge();
        UUID userId = UUID.randomUUID();
        PermissionBridge.Subject user = new PermissionBridge.Subject(false, userId.toString(), "SourceAdminProbe");
        long expiry = Instant.now().plusSeconds(600).getEpochSecond();

        try {
            check(bridge.createGroup("sa_ci_parent").get(10, TimeUnit.SECONDS), "create parent group");
            check(bridge.createGroup("sa_ci_child").get(10, TimeUnit.SECONDS), "create child group");
            check(bridge.addParent(new PermissionBridge.Subject(true, "sa_ci_child", "sa_ci_child"),
                    "sa_ci_parent").get(10, TimeUnit.SECONDS), "create group inheritance");
            check(bridge.isUserInGroup(UUID.randomUUID(), "sa_ci_parent") == null,
                    "unknown LuckPerms user membership must remain distinguishable from non-membership");
            check(bridge.wouldCreateGroupCycle("sa_ci_parent", "sa_ci_child"), "detect inheritance cycle");
            check(!bridge.wouldCreateGroupCycle("sa_ci_child", "sa_ci_parent"), "allow safe inheritance edge");

            check(bridge.setPermission(user, "sourceadmin.ci.probe", true).get(10, TimeUnit.SECONDS),
                    "write permanent permission");
            check(bridge.setTemporaryPermission(user, "sourceadmin.ci.probe", false, expiry,
                    null, null).get(10, TimeUnit.SECONDS), "write temporary global permission");
            check(bridge.setContextualPermission(user, "sourceadmin.ci.world", true,
                    "world", "world").get(10, TimeUnit.SECONDS), "write contextual permission");
            check(bridge.removePermission(user, "sourceadmin.ci.probe").get(10, TimeUnit.SECONDS),
                    "remove permanent global permission");

            User loaded = lp.getUserManager().loadUser(userId).get(10, TimeUnit.SECONDS);
            boolean temporaryPreserved = loaded.getNodes(NodeType.PERMISSION).stream()
                    .filter(node -> node.getKey().equalsIgnoreCase("sourceadmin.ci.probe"))
                    .anyMatch(node -> node.hasExpiry() && !node.getValue());
            boolean contextualPreserved = loaded.getNodes(NodeType.PERMISSION).stream()
                    .filter(node -> node.getKey().equalsIgnoreCase("sourceadmin.ci.world"))
                    .anyMatch(node -> node.getContexts().contains("world", "world"));
            boolean permanentRemoved = loaded.getNodes(NodeType.PERMISSION).stream()
                    .filter(node -> node.getKey().equalsIgnoreCase("sourceadmin.ci.probe"))
                    .noneMatch(node -> !node.hasExpiry() && node.getContexts().isEmpty());
            check(temporaryPreserved, "temporary global permission must survive permanent-node removal");
            check(contextualPreserved, "contextual permission must survive global-node removal");
            check(permanentRemoved, "permanent global permission must be removed");

            check(bridge.setPermission(user, "sourceadmin.admin", true).get(10, TimeUnit.SECONDS),
                    "grant base admin permission");
            check(bridge.hasGlobalPermission(userId, "sourceadmin.admin"),
                    "global admin permission should be visible");
            check(!bridge.hasGlobalPermission(userId, "sourceadmin.permissions.escalate"),
                    "base admin must not imply privilege escalation");
            check(!bridge.hasGlobalPermission(userId, "sourceadmin.permissions.self"),
                    "base admin must not imply self permission editing");
            check(bridge.setContextualPermission(user, "sourceadmin.permissions.escalate", true,
                    "world", "world").get(10, TimeUnit.SECONDS), "write contextual escalation permission");
            check(!bridge.hasGlobalPermission(userId, "sourceadmin.permissions.escalate"),
                    "world-context escalation must not satisfy the global escalation guard");

            check(bridge.addParent(user, "sa_ci_parent").get(10, TimeUnit.SECONDS),
                    "add permanent user inheritance");
            check(bridge.addTemporaryParent(user, "sa_ci_parent", expiry, null, null)
                    .get(10, TimeUnit.SECONDS), "add temporary user inheritance");
            check(bridge.removeParent(user, "sa_ci_parent").get(10, TimeUnit.SECONDS),
                    "remove permanent user inheritance");
            loaded = lp.getUserManager().loadUser(userId).get(10, TimeUnit.SECONDS);
            check(loaded.getNodes(NodeType.INHERITANCE).stream()
                    .anyMatch(node -> node.getGroupName().equalsIgnoreCase("sa_ci_parent") && node.hasExpiry()),
                    "temporary inheritance must survive permanent-parent removal");
            check(loaded.getNodes(NodeType.INHERITANCE).stream()
                    .noneMatch(node -> node.getGroupName().equalsIgnoreCase("sa_ci_parent")
                            && !node.hasExpiry() && node.getContexts().isEmpty()),
                    "permanent inheritance must be removed");
            lp.getUserManager().modifyUser(userId, u -> u.getNodes(NodeType.INHERITANCE).stream()
                    .filter(node -> node.getGroupName().equalsIgnoreCase("sa_ci_parent") && node.hasExpiry())
                    .toList().forEach(u.data()::remove)).get(10, TimeUnit.SECONDS);

            check(bridge.createTrack("sa_ci_track").get(10, TimeUnit.SECONDS), "create track");
            check(bridge.addGroupToTrack("sa_ci_track", "sa_ci_parent", 0).get(10, TimeUnit.SECONDS),
                    "add parent group to track");
            check(bridge.addGroupToTrack("sa_ci_track", "sa_ci_child", 1).get(10, TimeUnit.SECONDS),
                    "add child group to track");
            check(bridge.trackGroups("sa_ci_track").equals(java.util.List.of("sa_ci_parent", "sa_ci_child")),
                    "track order");
            check(bridge.addParent(user, "sa_ci_parent").get(10, TimeUnit.SECONDS),
                    "assign starting track group");
            check(bridge.promote(userId, "sa_ci_track").get(10, TimeUnit.SECONDS), "promote on track");
            loaded = lp.getUserManager().loadUser(userId).get(10, TimeUnit.SECONDS);
            check(loaded.getNodes(NodeType.INHERITANCE).stream()
                    .anyMatch(node -> node.getGroupName().equalsIgnoreCase("sa_ci_child") && !node.hasExpiry()),
                    "promotion must move user to next group");
            check(bridge.demote(userId, "sa_ci_track").get(10, TimeUnit.SECONDS), "demote on track");

            check(bridge.setGroupWeight("sa_ci_parent", 50).get(10, TimeUnit.SECONDS), "set group weight");
            check(bridge.setGroupDisplayName("sa_ci_parent", "CI Parent").get(10, TimeUnit.SECONDS),
                    "set group display name");
            check(bridge.setGroupPrefix("sa_ci_parent", "[CI]", 10).get(10, TimeUnit.SECONDS),
                    "set group prefix");
            check(bridge.setGroupSuffix("sa_ci_parent", "[Probe]", 10).get(10, TimeUnit.SECONDS),
                    "set group suffix");
            check(bridge.setGroupMeta("sa_ci_parent", "sourceadmin_ci", "true").get(10, TimeUnit.SECONDS),
                    "set group metadata");

            check(bridge.groupHasReferences("sa_ci_parent").get(10, TimeUnit.SECONDS),
                    "detect group references before delete");
            check(!bridge.deleteGroup("sa_ci_parent").get(10, TimeUnit.SECONDS),
                    "refuse deleting referenced group");

            check(bridge.createGroup("sa_ci_rename_old").get(10, TimeUnit.SECONDS),
                    "create group for rename migration");
            check(bridge.addParent(user, "sa_ci_rename_old").get(10, TimeUnit.SECONDS),
                    "reference old group from a user");
            check(bridge.createTrack("sa_ci_rename_track").get(10, TimeUnit.SECONDS),
                    "create rename migration track");
            check(bridge.addGroupToTrack("sa_ci_rename_track", "sa_ci_rename_old", 0)
                    .get(10, TimeUnit.SECONDS), "reference old group from a track");
            check(bridge.renameGroup("sa_ci_rename_old", "sa_ci_rename_new").get(20, TimeUnit.SECONDS),
                    "rename group through public API");
            check(!bridge.groupExists("sa_ci_rename_old") && bridge.groupExists("sa_ci_rename_new"),
                    "renamed group identity");
            check(bridge.parents(user).get(10, TimeUnit.SECONDS).contains("sa_ci_rename_new"),
                    "rename migration must update user inheritance");
            check(bridge.trackGroups("sa_ci_rename_track").contains("sa_ci_rename_new"),
                    "rename migration must preserve track membership");

            // Cleanup temporary test data through LuckPerms' own API.
            lp.getUserManager().modifyUser(userId, u -> {
                u.data().clear();
                u.setPrimaryGroup("default");
            }).get(10, TimeUnit.SECONDS);
            check(bridge.removeParent(new PermissionBridge.Subject(true, "sa_ci_child", "sa_ci_child"),
                    "sa_ci_parent").get(10, TimeUnit.SECONDS), "remove child-group reference");
            check(bridge.removeGroupFromTrack("sa_ci_track", "sa_ci_child").get(10, TimeUnit.SECONDS),
                    "remove child group from track");
            check(bridge.removeGroupFromTrack("sa_ci_track", "sa_ci_parent").get(10, TimeUnit.SECONDS),
                    "remove parent group from track");
            check(bridge.deleteGroup("sa_ci_child").get(10, TimeUnit.SECONDS), "delete unreferenced child group");
            check(bridge.deleteGroup("sa_ci_parent").get(10, TimeUnit.SECONDS), "delete unreferenced parent group");
            check(bridge.deleteTrack("sa_ci_track").get(10, TimeUnit.SECONDS), "delete track");
            check(bridge.removeGroupFromTrack("sa_ci_rename_track", "sa_ci_rename_new").get(10, TimeUnit.SECONDS),
                    "remove renamed group from track");
            check(bridge.deleteGroup("sa_ci_rename_new").get(10, TimeUnit.SECONDS),
                    "delete renamed group after references are removed");
            check(bridge.deleteTrack("sa_ci_rename_track").get(10, TimeUnit.SECONDS),
                    "delete rename migration track");

            getLogger().info("LP_BRIDGE_PROBE_OK: groups, inheritance, cycle guard, global/contextual/temporary nodes, tracks, promotion/demotion, metadata, reference protection, group rename migration and cleanup");
        } catch (Throwable error) {
            getLogger().severe("LP_BRIDGE_PROBE_FAILED: " + error);
            error.printStackTrace();
            getServer().getScheduler().runTask(this, () -> getServer().shutdown());
        }
    }

    private void check(boolean condition, String operation) {
        if (!condition) throw new IllegalStateException("LuckPerms bridge failed: " + operation);
    }
}
