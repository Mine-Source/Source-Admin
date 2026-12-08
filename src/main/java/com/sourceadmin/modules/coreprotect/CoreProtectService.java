package com.sourceadmin.modules.coreprotect;

import com.sourceadmin.SourceAdmin;
import net.coreprotect.CoreProtectAPI;
import net.coreprotect.api.LookupOptions;
import net.coreprotect.api.result.BlockResult;
import net.coreprotect.api.result.ContainerResult;
import net.coreprotect.api.result.EntityResult;
import net.coreprotect.api.result.ItemResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class CoreProtectService {
    public static final int WINDOW_SECONDS = 30 * 24 * 60 * 60;
    private static final int PER_CATEGORY_LIMIT = 100;

    public record Activity(long timestamp, String actor, String action, String object, int amount,
                           String world, int x, int y, int z, boolean rolledBack) {
        public String date() {
            return Instant.ofEpochMilli(timestamp).toString().replace('T', ' ').replace("Z", " UTC");
        }
    }

    private final SourceAdmin plugin;
    private final CoreProtectAPI api;

    public CoreProtectService(SourceAdmin plugin, CoreProtectAPI api) {
        this.plugin = plugin;
        this.api = api;
    }

    public CompletableFuture<List<Activity>> playerHistory(String playerName) {
        CompletableFuture<List<Activity>> future = new CompletableFuture<>();
        String name = playerName == null ? "" : playerName.trim();
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            future.completeExceptionally(new IllegalArgumentException("Invalid player name"));
            return future;
        }
        if (!api.isEnabled() || api.APIVersion() < 13) {
            future.completeExceptionally(new IllegalStateException("CoreProtect API unavailable"));
            return future;
        }
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                LookupOptions options = LookupOptions.builder().user(name).time(WINDOW_SECONDS)
                        .limit(0, PER_CATEGORY_LIMIT).build();
                List<BlockResult> blocks = api.blockLookup(options);
                List<EntityResult> entities = api.entityLookup(options);
                List<ContainerResult> containers = api.containerLookup(options);
                List<ItemResult> items = api.itemLookup(options);
                if (blocks == null || entities == null || containers == null || items == null)
                    throw new IllegalStateException("CoreProtect returned an incomplete lookup");
                List<Activity> rows = new ArrayList<>();
                for (BlockResult r : blocks) rows.add(new Activity(r.getTimestamp(), r.getPlayer(),
                        r.getActionString(), r.getType() == null ? "unknown block" : r.getType().name(),
                        1, r.worldName(), r.getX(), r.getY(), r.getZ(), r.isRolledBack()));
                for (EntityResult r : entities) rows.add(new Activity(r.getTimestamp(), r.getPlayer(),
                        r.getActionString(), r.getEntityType() == null ? "unknown entity" : r.getEntityType().name(),
                        1, r.worldName(), r.getX(), r.getY(), r.getZ(), r.isRolledBack()));
                for (ContainerResult r : containers) rows.add(new Activity(r.getTimestamp(), r.getPlayer(),
                        r.getActionString(), r.getType() == null ? "unknown item" : r.getType().name(),
                        r.getAmount(), r.worldName(), r.getX(), r.getY(), r.getZ(), r.isRolledBack()));
                for (ItemResult r : items) rows.add(new Activity(r.getTimestamp(), r.getPlayer(),
                        r.getActionString(), r.getType() == null ? "unknown item" : r.getType().name(),
                        r.getAmount(), r.worldName(), r.getX(), r.getY(), r.getZ(), r.isRolledBack()));
                rows.sort(Comparator.comparingLong(Activity::timestamp).reversed());
                future.complete(List.copyOf(rows.subList(0, Math.min(rows.size(), 100))));
            } catch (Throwable error) {
                future.completeExceptionally(error);
            }
        });
        return future;
    }
}
