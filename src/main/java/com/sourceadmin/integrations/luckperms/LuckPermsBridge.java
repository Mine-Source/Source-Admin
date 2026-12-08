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
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.InheritanceNode;
import net.luckperms.api.node.types.PermissionNode;
import net.luckperms.api.track.Track;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.List;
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
                    list.add(node.getGroupName());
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
    public CompletableFuture<Boolean> removePermission(Subject subject, String key) {
        return mutate(subject, holder -> {
            if (holder == null) {
                return false;
            }
            boolean removed = false;
            for (PermissionNode existing : new ArrayList<>(holder.getNodes(NodeType.PERMISSION))) {
                if (existing.getKey().equalsIgnoreCase(key) && existing.getContexts().isEmpty()) {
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
    public CompletableFuture<Boolean> removeParent(Subject subject, String group) {
        return mutate(subject, holder -> {
            if (holder == null) {
                return false;
            }
            boolean removed = false;
            for (InheritanceNode existing : new ArrayList<>(holder.getNodes(NodeType.INHERITANCE))) {
                if (existing.getGroupName().equalsIgnoreCase(group) && existing.getContexts().isEmpty()) {
                    removed |= holder.data().remove(existing).wasSuccessful();
                }
            }
            return removed;
        });
    }

    @Override
    public boolean isUserInGroup(UUID uuid, String groupName) {
        User user = luckPerms.getUserManager().getUser(uuid);
        return user != null && user.getInheritedGroups(QueryOptions.nonContextual()).stream()
                .anyMatch(group -> group.getName().equalsIgnoreCase(groupName));
    }

    @Override
    public boolean hasGlobalPermission(UUID uuid, String node) {
        User user = luckPerms.getUserManager().getUser(uuid);
        return user != null && user.getCachedData()
                .getPermissionData(QueryOptions.nonContextual()).checkPermission(node).asBoolean();
    }

    @Override
    public boolean isUserInGroup(UUID uuid, String groupName) {
        User user = luckPerms.getUserManager().getUser(uuid);
        return user == null || user.getInheritedGroups(ImmutableContextSet.empty()).stream()
                .anyMatch(group -> group.getName().equalsIgnoreCase(groupName));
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
}
