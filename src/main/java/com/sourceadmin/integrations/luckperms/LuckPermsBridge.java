package com.sourceadmin.integrations.luckperms;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.context.Context;
import net.luckperms.api.context.ImmutableContextSet;
import net.luckperms.api.model.PermissionHolder;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.luckperms.api.query.QueryOptions;
import net.luckperms.api.query.QueryMode;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.InheritanceNode;
import net.luckperms.api.node.types.PermissionNode;
import net.luckperms.api.node.types.WeightNode;
import net.luckperms.api.node.types.DisplayNameNode;
import net.luckperms.api.node.types.PrefixNode;
import net.luckperms.api.node.types.SuffixNode;
import net.luckperms.api.node.types.MetaNode;
import net.luckperms.api.track.Track;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/** The only class that talks to the official LuckPerms API. LuckPerms files are never touched directly. */
public final class LuckPermsBridge implements PermissionBridge {

    private final LuckPerms luckPerms = LuckPermsProvider.get();

    private CompletableFuture<PermissionHolder> load(Subject subject) {
        if (subject.group()) {
            return luckPerms.getGroupManager().loadGroup(subject.id()).thenApply(group -> (PermissionHolder) group.orElse(null));
        }
        return luckPerms.getUserManager().loadUser(subject.uuid()).thenApply(user -> (PermissionHolder) user);
    }

    /** Loads, applies the change and saves, using LuckPerms' own modify helpers. */
    private CompletableFuture<Boolean> mutate(Subject subject, Function<PermissionHolder, Boolean> change) {
        AtomicBoolean result = new AtomicBoolean(false);
        CompletableFuture<Void> done;
        if (subject.group()) {
            done = luckPerms.getGroupManager().modifyGroup(subject.id(), group -> result.set(change.apply(group)));
        } else {
            done = luckPerms.getUserManager().modifyUser(subject.uuid(), user -> result.set(change.apply(user)));
        }
        return done.thenApply(v -> result.get());
    }

    private static String contextsText(Node node) {
        StringBuilder text = new StringBuilder();
        for (Context context : node.getContexts()) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(context.getKey()).append('=').append(context.getValue());
        }
        return text.length() == 0 ? "global" : text.toString();
    }

    @Override
    public CompletableFuture<List<NodeInfo>> permissions(Subject subject) {
        return load(subject).thenApply(holder -> {
            List<NodeInfo> list = new ArrayList<>();
            if (holder == null) {
                return list;
            }
            for (PermissionNode node : holder.getNodes(NodeType.PERMISSION)) {
                list.add(new NodeInfo(node.getKey(), node.getValue(), contextsText(node),
                        node.hasExpiry() ? node.getExpiry().getEpochSecond() : null));
            }
            list.sort(Comparator.comparing(NodeInfo::key));
            return list;
        });
    }

    @Override
    public CompletableFuture<List<String>> parents(Subject subject) {
        return load(subject).thenApply(holder -> {
            List<String> list = new ArrayList<>();
            if (holder != null) {
                for (InheritanceNode node : holder.getNodes(NodeType.INHERITANCE)) {
                    if (!node.hasExpiry() && node.getContexts().isEmpty()) {
                        list.add(node.getGroupName());
                    }
                }
            }
            list.sort(String.CASE_INSENSITIVE_ORDER);
            return list;
        });
    }

    @Override
    public CompletableFuture<String> primaryGroup(UUID user) {
        return luckPerms.getUserManager().loadUser(user).thenApply(u -> u.getPrimaryGroup());
    }

    @Override
    public CompletableFuture<Boolean> setPermission(Subject subject, String key, boolean value) {
        return mutate(subject, holder -> {
            if (holder == null) {
                return false;
            }
            for (PermissionNode existing : new ArrayList<>(holder.getNodes(NodeType.PERMISSION))) {
                if (existing.getKey().equalsIgnoreCase(key) && !existing.hasExpiry() && existing.getContexts().isEmpty()) {
                    holder.data().remove(existing);
                }
            }
            return holder.data().add(Node.builder(key).value(value).build()).wasSuccessful();
        });
    }

    @Override
    public CompletableFuture<Boolean> setTemporaryPermission(Subject subject, String key, boolean value,
            long expiryEpochSeconds, String contextKey, String contextValue) {
        return mutate(subject, holder -> {
            if (holder == null || expiryEpochSeconds <= java.time.Instant.now().getEpochSecond()) return false;
            var builder = PermissionNode.builder(key).value(value).expiry(expiryEpochSeconds);
            if (contextKey != null && !contextKey.isBlank()) builder.withContext(contextKey, contextValue);
            return holder.data().add(builder.build()).wasSuccessful();
        });
    }

    @Override
    public CompletableFuture<Boolean> setContextualPermission(Subject subject, String key, boolean value,
            String contextKey, String contextValue) {
        if (contextKey == null || contextKey.isBlank() || contextValue == null || contextValue.isBlank())
            return CompletableFuture.completedFuture(false);
        return mutate(subject, holder -> {
            if (holder == null) return false;
            for (PermissionNode existing : new ArrayList<>(holder.getNodes(NodeType.PERMISSION))) {
                if (existing.getKey().equalsIgnoreCase(key) && !existing.hasExpiry()
                        && existing.getContexts().contains(contextKey, contextValue)) {
                    holder.data().remove(existing);
                }
            }
            var node = PermissionNode.builder(key).value(value).withContext(contextKey, contextValue).build();
            return holder.data().add(node).wasSuccessful();
        });
    }

    @Override
    public CompletableFuture<Boolean> removePermission(Subject subject, String key) {
        return mutate(subject, holder -> {
            if (holder == null) {
                return false;
            }
            boolean removed = false;
            for (PermissionNode existing : new ArrayList<>(holder.getNodes(NodeType.PERMISSION))) {
                if (existing.getKey().equalsIgnoreCase(key) && existing.getContexts().isEmpty()
                        && !existing.hasExpiry()) {
                    removed |= holder.data().remove(existing).wasSuccessful();
                }
            }
            return removed;
        });
    }

    @Override
    public CompletableFuture<Boolean> addParent(Subject subject, String group) {
        return mutate(subject, holder -> holder != null
                && holder.data().add(InheritanceNode.builder(group).build()).wasSuccessful());
    }

    @Override
    public CompletableFuture<Boolean> addTemporaryParent(Subject subject, String group, long expiryEpochSeconds,
            String contextKey, String contextValue) {
        if (expiryEpochSeconds <= java.time.Instant.now().getEpochSecond())
            return CompletableFuture.completedFuture(false);
        return mutate(subject, holder -> {
            if (holder == null) return false;
            var builder = InheritanceNode.builder(group).expiry(expiryEpochSeconds);
            if (contextKey != null && !contextKey.isBlank()) builder.withContext(contextKey, contextValue);
            return holder.data().add(builder.build()).wasSuccessful();
        });
    }

    @Override
    public CompletableFuture<Boolean> removeParent(Subject subject, String group) {
        return mutate(subject, holder -> {
            if (holder == null) {
                return false;
            }
            boolean removed = false;
            for (InheritanceNode existing : new ArrayList<>(holder.getNodes(NodeType.INHERITANCE))) {
                if (existing.getGroupName().equalsIgnoreCase(group) && existing.getContexts().isEmpty()
                        && !existing.hasExpiry()) {
                    removed |= holder.data().remove(existing).wasSuccessful();
                }
            }
            return removed;
        });
    }

    @Override
    public Boolean isUserInGroup(UUID uuid, String groupName) {
        if (uuid == null || groupName == null || groupName.isBlank()) {
            return Boolean.FALSE;
        }
        User user = luckPerms.getUserManager().getUser(uuid);
        // Unknown is distinct from non-membership. PermissionService must deny protected
        // group edits until LuckPerms has loaded enough data to establish membership.
        if (user == null) return null;
        return user.getInheritedGroups(QueryOptions.nonContextual()).stream()
                .anyMatch(group -> group.getName().equalsIgnoreCase(groupName));
    }

    @Override
    public boolean hasGlobalPermission(UUID uuid, String node) {
        User user = luckPerms.getUserManager().getUser(uuid);
        // LuckPerms treats an empty contextual query as having no context restrictions.
        // Add a private, synthetic context so only global nodes (and globally inherited
        // permissions) match. World/server-scoped grants must never satisfy this guard.
        QueryOptions globalOnly = QueryOptions.builder(QueryMode.CONTEXTUAL)
                .context(ImmutableContextSet.builder()
                        // Contextual nodes are subset-matched by LuckPerms. A synthetic
                        // marker alone does not exclude world/server-scoped grants, so
                        // deliberately conflict with those context keys as well.
                        .add("world", "__sourceadmin_global__")
                        .add("server", "__sourceadmin_global__")
                        .add("sourceadmin-global-guard", "true")
                        .build())
                .build();
        return user != null && user.getCachedData()
                .getPermissionData(globalOnly).checkPermission(node).asBoolean();
    }

    @Override
    public boolean groupExists(String name) {
        return luckPerms.getGroupManager().getGroup(name) != null;
    }

    @Override
    public boolean wouldCreateGroupCycle(String child, String parent) {
        if (child == null || parent == null || child.equalsIgnoreCase(parent)) {
            return true;
        }
        return reachesGroup(parent, child, new HashSet<>());
    }

    private boolean reachesGroup(String current, String target, Set<String> visited) {
        String targetKey = target.toLowerCase(Locale.ROOT);
        Deque<String> pending = new ArrayDeque<>();
        pending.add(current);
        while (!pending.isEmpty()) {
            String name = pending.removeFirst();
            String key = name.toLowerCase(Locale.ROOT);
            if (key.equals(targetKey)) {
                return true;
            }
            if (!visited.add(key)) {
                continue;
            }
            // Fail closed on an unexpectedly large graph instead of risking unbounded work.
            if (visited.size() > 10_000) {
                return true;
            }
            Group group = luckPerms.getGroupManager().getGroup(name);
            if (group == null) {
                continue;
            }
            for (InheritanceNode parent : group.getNodes(NodeType.INHERITANCE)) {
                pending.addLast(parent.getGroupName());
            }
        }
        return false;
    }

    @Override
    public List<GroupInfo> groups() {
        List<GroupInfo> list = new ArrayList<>();
        for (Group group : luckPerms.getGroupManager().getLoadedGroups()) {
            list.add(new GroupInfo(group.getName(), group.getDisplayName() == null ? group.getName() : group.getDisplayName(),
                    group.getWeight().orElse(0), group.getNodes(NodeType.INHERITANCE).size()));
        }
        list.sort(Comparator.comparingInt(GroupInfo::weight).reversed().thenComparing(GroupInfo::name));
        return list;
    }

    @Override
    public List<String> tracks() {
        List<String> list = new ArrayList<>();
        for (Track track : luckPerms.getTrackManager().getLoadedTracks()) {
            list.add(track.getName());
        }
        list.sort(String.CASE_INSENSITIVE_ORDER);
        return list;
    }

    @Override
    public List<String> trackGroups(String trackName) {
        Track track = luckPerms.getTrackManager().getTrack(trackName);
        return track == null ? List.of() : List.copyOf(track.getGroups());
    }

    @Override
    public CompletableFuture<Boolean> promote(UUID user, String trackName) {
        Track track = luckPerms.getTrackManager().getTrack(trackName);
        if (track == null) {
            return CompletableFuture.completedFuture(false);
        }
        AtomicBoolean ok = new AtomicBoolean(false);
        return luckPerms.getUserManager().modifyUser(user, u -> ok.set(track.promote(u, ImmutableContextSet.empty()).wasSuccessful()))
                .thenApply(v -> ok.get());
    }

    @Override
    public CompletableFuture<Boolean> demote(UUID user, String trackName) {
        Track track = luckPerms.getTrackManager().getTrack(trackName);
        if (track == null) {
            return CompletableFuture.completedFuture(false);
        }
        AtomicBoolean ok = new AtomicBoolean(false);
        return luckPerms.getUserManager().modifyUser(user, u -> ok.set(track.demote(u, ImmutableContextSet.empty()).wasSuccessful()))
                .thenApply(v -> ok.get());
    }

    @Override
    public CompletableFuture<Boolean> createGroup(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_.-]{1,64}") || groupExists(name)) {
            return CompletableFuture.completedFuture(false);
        }
        return luckPerms.getGroupManager().createAndLoadGroup(name).thenApply(group -> group != null);
    }

    @Override
    public CompletableFuture<Boolean> setGroupWeight(String name, int weight) {
        if (weight < -1_000_000 || weight > 1_000_000) {
            return CompletableFuture.completedFuture(false);
        }
        return luckPerms.getGroupManager().modifyGroup(name, group -> {
            for (WeightNode existing : new ArrayList<>(group.getNodes(NodeType.WEIGHT))) {
                if (existing.getContexts().isEmpty() && !existing.hasExpiry()) group.data().remove(existing);
            }
            if (weight >= 0) group.data().add(WeightNode.builder(weight).build());
        }).thenApply(ignored -> true);
    }

    @Override
    public CompletableFuture<Boolean> setGroupDisplayName(String name, String displayName) {
        String clean = displayName == null ? "" : displayName.trim();
        if (clean.length() > 64) return CompletableFuture.completedFuture(false);
        return luckPerms.getGroupManager().modifyGroup(name, group -> {
            for (DisplayNameNode existing : new ArrayList<>(group.getNodes(NodeType.DISPLAY_NAME))) {
                if (existing.getContexts().isEmpty() && !existing.hasExpiry()) group.data().remove(existing);
            }
            if (!clean.isEmpty() && !clean.equalsIgnoreCase(name)) {
                group.data().add(DisplayNameNode.builder(clean).build());
            }
        }).thenApply(ignored -> true);
    }

    @Override
    public CompletableFuture<Boolean> setGroupPrefix(String name, String prefix, int priority) {
        String clean = prefix == null ? "" : prefix.trim();
        if (clean.length() > 128 || priority < -1_000_000 || priority > 1_000_000)
            return CompletableFuture.completedFuture(false);
        return luckPerms.getGroupManager().modifyGroup(name, group -> {
            for (PrefixNode node : new ArrayList<>(group.getNodes(NodeType.PREFIX))) {
                if (node.getContexts().isEmpty() && !node.hasExpiry()) group.data().remove(node);
            }
            if (!clean.isEmpty()) group.data().add(PrefixNode.builder(clean, priority).build());
        }).thenApply(ignored -> true);
    }

    @Override
    public CompletableFuture<Boolean> setGroupSuffix(String name, String suffix, int priority) {
        String clean = suffix == null ? "" : suffix.trim();
        if (clean.length() > 128 || priority < -1_000_000 || priority > 1_000_000)
            return CompletableFuture.completedFuture(false);
        return luckPerms.getGroupManager().modifyGroup(name, group -> {
            for (SuffixNode node : new ArrayList<>(group.getNodes(NodeType.SUFFIX))) {
                if (node.getContexts().isEmpty() && !node.hasExpiry()) group.data().remove(node);
            }
            if (!clean.isEmpty()) group.data().add(SuffixNode.builder(clean, priority).build());
        }).thenApply(ignored -> true);
    }

    @Override
    public CompletableFuture<Boolean> setGroupMeta(String name, String key, String value) {
        String cleanKey = key == null ? "" : key.trim();
        String cleanValue = value == null ? "" : value.trim();
        if (!cleanKey.matches("[A-Za-z0-9_.-]{1,64}") || cleanValue.length() > 128)
            return CompletableFuture.completedFuture(false);
        return luckPerms.getGroupManager().modifyGroup(name, group -> {
            for (MetaNode node : new ArrayList<>(group.getNodes(NodeType.META))) {
                if (node.getMetaKey().equalsIgnoreCase(cleanKey) && node.getContexts().isEmpty() && !node.hasExpiry())
                    group.data().remove(node);
            }
            if (!cleanValue.isEmpty()) group.data().add(MetaNode.builder(cleanKey, cleanValue).build());
        }).thenApply(ignored -> true);
    }

    @Override
    public CompletableFuture<Boolean> setSubjectPrefix(Subject subject, String prefix, int priority) {
        String clean = prefix == null ? "" : prefix.trim();
        if (clean.length() > 128 || priority < -1_000_000 || priority > 1_000_000)
            return CompletableFuture.completedFuture(false);
        return mutate(subject, holder -> {
            if (holder == null) return false;
            for (PrefixNode node : new ArrayList<>(holder.getNodes(NodeType.PREFIX))) {
                if (node.getContexts().isEmpty() && !node.hasExpiry()) holder.data().remove(node);
            }
            return clean.isEmpty() || holder.data().add(PrefixNode.builder(clean, priority).build()).wasSuccessful();
        });
    }

    @Override
    public CompletableFuture<Boolean> setSubjectSuffix(Subject subject, String suffix, int priority) {
        String clean = suffix == null ? "" : suffix.trim();
        if (clean.length() > 128 || priority < -1_000_000 || priority > 1_000_000)
            return CompletableFuture.completedFuture(false);
        return mutate(subject, holder -> {
            if (holder == null) return false;
            for (SuffixNode node : new ArrayList<>(holder.getNodes(NodeType.SUFFIX))) {
                if (node.getContexts().isEmpty() && !node.hasExpiry()) holder.data().remove(node);
            }
            return clean.isEmpty() || holder.data().add(SuffixNode.builder(clean, priority).build()).wasSuccessful();
        });
    }

    @Override
    public CompletableFuture<Boolean> setSubjectMeta(Subject subject, String key, String value) {
        String cleanKey = key == null ? "" : key.trim();
        String cleanValue = value == null ? "" : value.trim();
        if (!cleanKey.matches("[A-Za-z0-9_.-]{1,64}") || cleanValue.length() > 128)
            return CompletableFuture.completedFuture(false);
        return mutate(subject, holder -> {
            if (holder == null) return false;
            for (MetaNode node : new ArrayList<>(holder.getNodes(NodeType.META))) {
                if (node.getMetaKey().equalsIgnoreCase(cleanKey) && node.getContexts().isEmpty() && !node.hasExpiry())
                    holder.data().remove(node);
            }
            return cleanValue.isEmpty() || holder.data().add(MetaNode.builder(cleanKey, cleanValue).build()).wasSuccessful();
        });
    }

    @Override
    public CompletableFuture<Boolean> createTrack(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_.-]{1,64}"))
            return CompletableFuture.completedFuture(false);
        return luckPerms.getTrackManager().loadTrack(name).thenCompose(existing -> existing.isPresent()
                ? CompletableFuture.completedFuture(false)
                : luckPerms.getTrackManager().createAndLoadTrack(name).thenApply(track -> track != null));
    }

    @Override
    public CompletableFuture<Boolean> deleteTrack(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_.-]{1,64}"))
            return CompletableFuture.completedFuture(false);
        return luckPerms.getTrackManager().loadTrack(name).thenCompose(found -> found.isEmpty()
                ? CompletableFuture.completedFuture(false)
                : luckPerms.getTrackManager().deleteTrack(found.get()).thenApply(ignored -> true));
    }

    @Override
    public CompletableFuture<Boolean> addGroupToTrack(String trackName, String groupName, int position) {
        if (trackName == null || groupName == null || position < 0)
            return CompletableFuture.completedFuture(false);
        return luckPerms.getGroupManager().loadGroup(groupName).thenCompose(group -> {
            if (group.isEmpty()) return CompletableFuture.completedFuture(false);
            return luckPerms.getTrackManager().loadTrack(trackName).thenCompose(track -> {
                if (track.isEmpty()) return CompletableFuture.completedFuture(false);
                var current = track.get().getGroups();
                int bounded = Math.min(position, current.size());
                if (track.get().containsGroup(groupName)) track.get().removeGroup(groupName);
                var result = track.get().insertGroup(group.get(), Math.min(bounded, track.get().getGroups().size()));
                if (!result.wasSuccessful()) return CompletableFuture.completedFuture(false);
                return luckPerms.getTrackManager().saveTrack(track.get()).thenApply(ignored -> true);
            });
        });
    }

    @Override
    public CompletableFuture<Boolean> removeGroupFromTrack(String trackName, String groupName) {
        if (trackName == null || groupName == null)
            return CompletableFuture.completedFuture(false);
        return luckPerms.getTrackManager().loadTrack(trackName).thenCompose(found -> {
            if (found.isEmpty() || !found.get().containsGroup(groupName))
                return CompletableFuture.completedFuture(false);
            var track = found.get();
            if (!track.removeGroup(groupName).wasSuccessful()) return CompletableFuture.completedFuture(false);
            return luckPerms.getTrackManager().saveTrack(track).thenApply(ignored -> true);
        });
    }

    /**
     * Checks every reference source exposed by LuckPerms before a group can be renamed or deleted.
     * Searches persisted user/group node maps and loads all tracks before checking track membership.
     */
    @Override
    public CompletableFuture<Boolean> groupHasReferences(String name) {
        if (name == null || name.isBlank()) return CompletableFuture.completedFuture(true);
        return luckPerms.getGroupManager().loadAllGroups().thenCompose(groupsLoaded ->
                luckPerms.getTrackManager().loadAllTracks()).thenCompose(ignored -> {
            boolean usedByTrack = luckPerms.getTrackManager().getLoadedTracks().stream()
                    .anyMatch(track -> track.containsGroup(name));
            if (usedByTrack) return CompletableFuture.completedFuture(true);
            var matcher = luckPerms.getNodeMatcherFactory().key(InheritanceNode.builder(name).build());
            return luckPerms.getUserManager().searchAll(matcher)
                    .thenCombine(luckPerms.getGroupManager().searchAll(matcher),
                            (users, groups) -> !users.isEmpty() || !groups.isEmpty());
        });
    }

    @Override
    public CompletableFuture<Boolean> deleteGroup(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_.-]{1,64}")
                || name.equalsIgnoreCase("default")) {
            return CompletableFuture.completedFuture(false);
        }
        return luckPerms.getGroupManager().loadGroup(name).thenCompose(optional -> {
            if (optional.isEmpty()) return CompletableFuture.completedFuture(false);
            Group group = optional.get();
            return groupHasReferences(name).thenCompose(used -> used
                    ? CompletableFuture.completedFuture(false)
                    : luckPerms.getGroupManager().deleteGroup(group).thenApply(ignored -> true));
        });
    }

    /**
     * Migrates a group through LuckPerms' public API. The old group remains in storage until
     * every user, child-group and track reference has been rewritten successfully.
     * If a migration step fails, the old group is retained so no reference points to a deleted group.
     */
    @Override
    public CompletableFuture<Boolean> renameGroup(String oldName, String newName) {
        if (oldName == null || newName == null
                || !oldName.matches("[A-Za-z0-9_.-]{1,64}")
                || !newName.matches("[A-Za-z0-9_.-]{1,64}")
                || oldName.equalsIgnoreCase("default")
                || oldName.equalsIgnoreCase(newName)) {
            return CompletableFuture.completedFuture(false);
        }

        return luckPerms.getGroupManager().loadAllGroups()
                .thenCompose(ignored -> luckPerms.getTrackManager().loadAllTracks())
                .thenCompose(ignored -> luckPerms.getGroupManager().loadGroup(oldName))
                .thenCompose(originalOptional -> {
                    if (originalOptional.isEmpty()) return CompletableFuture.completedFuture(false);
                    Group original = originalOptional.get();
                    return luckPerms.getGroupManager().loadGroup(newName).thenCompose(existing -> {
                        if (existing.isPresent()) return CompletableFuture.completedFuture(false);
                        var matcher = luckPerms.getNodeMatcherFactory().key(InheritanceNode.builder(oldName).build());
                        return luckPerms.getUserManager().searchAll(matcher)
                                .thenCombine(luckPerms.getGroupManager().searchAll(matcher),
                                        (users, groups) -> Map.entry(users, groups))
                                .thenCompose(references -> luckPerms.getGroupManager()
                                        .createAndLoadGroup(newName).thenCompose(replacement -> {
                                    for (Node node : original.getNodes()) {
                                        if (node instanceof InheritanceNode inheritance
                                                && inheritance.getGroupName().equalsIgnoreCase(oldName)) {
                                            replacement.data().add(inheritance.toBuilder().group(newName).build());
                                        } else {
                                            replacement.data().add(node);
                                        }
                                    }

                                    CompletableFuture<Void> migration = luckPerms.getGroupManager().saveGroup(replacement);

                                    // Update every known user that directly references the old group.
                                    for (UUID uuid : references.getKey().keySet()) {
                                        migration = migration.thenCompose(ignored ->
                                                luckPerms.getUserManager().modifyUser(uuid, user -> {
                                                    String primaryBefore = user.getPrimaryGroup();
                                                    List<InheritanceNode> memberships =
                                                            new ArrayList<>(user.getNodes(NodeType.INHERITANCE));
                                                    for (InheritanceNode node : memberships) {
                                                        if (node.getGroupName().equalsIgnoreCase(oldName)) {
                                                            InheritanceNode migrated =
                                                                    node.toBuilder().group(newName).build();
                                                            user.data().add(migrated);
                                                            user.data().remove(node);
                                                        }
                                                    }
                                                    if (primaryBefore.equalsIgnoreCase(oldName)) {
                                                        user.setPrimaryGroup(newName);
                                                    }
                                                }));
                                    }

                                    // Update child groups; the replacement's own nodes were copied above.
                                    for (String groupName : references.getValue().keySet()) {
                                        if (groupName.equalsIgnoreCase(oldName)) continue;
                                        migration = migration.thenCompose(ignored ->
                                                luckPerms.getGroupManager().modifyGroup(groupName, group -> {
                                                    List<InheritanceNode> parents =
                                                            new ArrayList<>(group.getNodes(NodeType.INHERITANCE));
                                                    for (InheritanceNode node : parents) {
                                                        if (node.getGroupName().equalsIgnoreCase(oldName)) {
                                                            group.data().add(node.toBuilder().group(newName).build());
                                                            group.data().remove(node);
                                                        }
                                                    }
                                                }));
                                    }

                                    // Preserve the old group's position on each track.
                                    for (Track track : luckPerms.getTrackManager().getLoadedTracks()) {
                                        List<String> names = new ArrayList<>(track.getGroups());
                                        int oldIndex = -1;
                                        for (int i = 0; i < names.size(); i++) {
                                            if (names.get(i).equalsIgnoreCase(oldName)) {
                                                oldIndex = i;
                                                break;
                                            }
                                        }
                                        if (oldIndex < 0) continue;
                                        int position = oldIndex;
                                        boolean alreadyPresent = names.stream().anyMatch(n -> n.equalsIgnoreCase(newName));
                                        migration = migration.thenCompose(ignored -> {
                                            track.removeGroup(oldName);
                                            if (!alreadyPresent) track.insertGroup(replacement, Math.min(position, track.getGroups().size()));
                                            return luckPerms.getTrackManager().saveTrack(track);
                                        });
                                    }

                                    // Delete only after every reference update and save completed.
                                    return migration.thenCompose(ignored ->
                                            luckPerms.getGroupManager().deleteGroup(original).thenApply(deleted -> true));
                                }));
                    });
                });
    }

}
