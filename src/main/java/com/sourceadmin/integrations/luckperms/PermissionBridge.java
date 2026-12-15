package com.sourceadmin.integrations.luckperms;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Permission backend used by the GUI. Plain Java types only, so menus never touch LuckPerms classes. */
public interface PermissionBridge {

    /** A user (id = UUID) or a group (id = group name). */
    record Subject(boolean group, String id, String name) {
        public UUID uuid() {
            return group ? null : UUID.fromString(id);
        }
    }

    record NodeInfo(String key, boolean value, String contexts, Long expiryEpochSeconds) {
    }

    record GroupInfo(String name, String displayName, int weight, int parents) {
    }

    CompletableFuture<List<NodeInfo>> permissions(Subject subject);

    CompletableFuture<List<String>> parents(Subject subject);

    CompletableFuture<String> primaryGroup(UUID user);

    CompletableFuture<Boolean> setPermission(Subject subject, String key, boolean value);

    CompletableFuture<Boolean> setTemporaryPermission(Subject subject, String key, boolean value,
            long expiryEpochSeconds, String contextKey, String contextValue);

    CompletableFuture<Boolean> setContextualPermission(Subject subject, String key, boolean value,
            String contextKey, String contextValue);

    CompletableFuture<Boolean> removePermission(Subject subject, String key);

    CompletableFuture<Boolean> addParent(Subject subject, String group);

    CompletableFuture<Boolean> addTemporaryParent(Subject subject, String group, long expiryEpochSeconds,
            String contextKey, String contextValue);

    CompletableFuture<Boolean> removeParent(Subject subject, String group);

    boolean hasGlobalPermission(UUID user, String node);

    /** Returns null when LuckPerms has not loaded the user; callers must treat unknown as denied. */
    Boolean isUserInGroup(UUID user, String group);

    boolean groupExists(String name);

    /** True when adding child -> parent would create a cycle in the group inheritance graph. */
    default boolean wouldCreateGroupCycle(String child, String parent) {
        return child != null && child.equalsIgnoreCase(parent);
    }

    List<GroupInfo> groups();

    List<String> tracks();

    List<String> trackGroups(String track);

    CompletableFuture<Boolean> promote(UUID user, String track);

    CompletableFuture<Boolean> demote(UUID user, String track);

    CompletableFuture<Boolean> createGroup(String name);

    CompletableFuture<Boolean> setGroupWeight(String name, int weight);

    CompletableFuture<Boolean> setGroupDisplayName(String name, String displayName);

    CompletableFuture<Boolean> setGroupPrefix(String name, String prefix, int priority);

    CompletableFuture<Boolean> setGroupSuffix(String name, String suffix, int priority);

    CompletableFuture<Boolean> setGroupMeta(String name, String key, String value);

    CompletableFuture<Boolean> setSubjectPrefix(Subject subject, String prefix, int priority);

    CompletableFuture<Boolean> setSubjectSuffix(Subject subject, String suffix, int priority);

    CompletableFuture<Boolean> setSubjectMeta(Subject subject, String key, String value);

    CompletableFuture<Boolean> createTrack(String name);

    CompletableFuture<Boolean> deleteTrack(String name);

    CompletableFuture<Boolean> addGroupToTrack(String track, String group, int position);

    CompletableFuture<Boolean> removeGroupFromTrack(String track, String group);

    CompletableFuture<Boolean> groupHasReferences(String name);

    CompletableFuture<Boolean> deleteGroup(String name);

    CompletableFuture<Boolean> renameGroup(String oldName, String newName);
}
