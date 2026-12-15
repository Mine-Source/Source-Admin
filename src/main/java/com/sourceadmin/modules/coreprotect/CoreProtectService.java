package com.sourceadmin.modules.coreprotect;

import com.sourceadmin.SourceAdmin;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Read-only CoreProtect API v13 adapter. Reflection is intentional: CoreProtect 25.0's
 * API is not yet published to the public Maven repository. No CoreProtect classes are
 * bundled or linked into SourceAdmin; the public API is resolved from the installed plugin.
 */
public final class CoreProtectService {
    public static final int WINDOW_SECONDS = 30 * 24 * 60 * 60;
    private static final int PER_CATEGORY_LIMIT = 100;
    private static final int MAX_HISTORICAL_NAMES = 16;

    public record Activity(long timestamp, String actor, String action, String object, int amount,
                           String world, int x, int y, int z, boolean rolledBack) {
        public String date() {
            return Instant.ofEpochMilli(timestamp).toString().replace('T', ' ').replace("Z", " UTC");
        }
    }

    private final SourceAdmin plugin;
    private final Object api;
    private final Class<?> apiType;
    private final ClassLoader apiLoader;

    public CoreProtectService(SourceAdmin plugin, Object api, Class<?> apiType, ClassLoader apiLoader) {
        this.plugin = plugin;
        this.api = api;
        this.apiType = apiType;
        this.apiLoader = apiLoader;
    }

    public CompletableFuture<List<Activity>> playerHistory(UUID playerUuid, String currentName) {
        CompletableFuture<List<Activity>> future = new CompletableFuture<>();
        String name = currentName == null ? "" : currentName.trim();
        if (playerUuid == null || !name.matches("[A-Za-z0-9_]{1,16}")) {
            future.completeExceptionally(new IllegalArgumentException("Invalid player identity"));
            return future;
        }
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (!(boolean) callApi("isEnabled", new Class<?>[0])
                        || (int) callApi("APIVersion", new Class<?>[0]) < 13) {
                    throw new IllegalStateException("CoreProtect API v13 is unavailable");
                }

                List<?> usernameRows = list(callApi("usernameLookup",
                        new Class<?>[]{String.class, int.class}, playerUuid.toString(), WINDOW_SECONDS));
                LinkedHashSet<String> names = new LinkedHashSet<>();
                names.add(name);
                for (Object row : usernameRows) {
                    Object uuid = call(row, "getUuid");
                    Object historicalName = call(row, "getUsername");
                    if (uuid != null && playerUuid.toString().equalsIgnoreCase(uuid.toString())
                            && historicalName != null
                            && historicalName.toString().matches("[A-Za-z0-9_]{1,16}")) {
                        names.add(historicalName.toString());
                        if (names.size() >= MAX_HISTORICAL_NAMES) break;
                    }
                }

                Class<?> optionsType = Class.forName("net.coreprotect.api.LookupOptions", true, apiLoader);
                Object options = lookupOptions(List.copyOf(names), optionsType);
                Class<?>[] lookupSignature = new Class<?>[]{optionsType};
                List<Activity> rows = new ArrayList<>();
                append(rows, list(callApi("blockLookup", lookupSignature, options)), "block");
                append(rows, list(callApi("entityLookup", lookupSignature, options)), "entity");
                append(rows, list(callApi("containerLookup", lookupSignature, options)), "container");
                append(rows, list(callApi("itemLookup", lookupSignature, options)), "item");
                rows.sort(Comparator.comparingLong(Activity::timestamp).reversed());
                future.complete(List.copyOf(rows.subList(0, Math.min(rows.size(), 100))));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                future.completeExceptionally(error);
            }
        });
        return future;
    }

    private Object lookupOptions(List<String> names, Class<?> optionsType) throws ReflectiveOperationException {
        Method builderFactory = optionsType.getMethod("builder");
        Object builder = builderFactory.invoke(null);
        Class<?> builderType = builderFactory.getReturnType();
        builderType.getMethod("users", List.class).invoke(builder, names);
        builderType.getMethod("time", int.class).invoke(builder, WINDOW_SECONDS);
        builderType.getMethod("limit", int.class, int.class).invoke(builder, 0, PER_CATEGORY_LIMIT);
        return builderType.getMethod("build").invoke(builder);
    }

    private void append(List<Activity> target, List<?> results, String category) throws ReflectiveOperationException {
        for (Object row : results) {
            Object material = category.equals("entity") ? call(row, "getEntityType") : call(row, "getType");
            Object amount = category.equals("block") || category.equals("entity") ? 1 : call(row, "getAmount");
            target.add(new Activity(
                    ((Number) call(row, "getTimestamp")).longValue(),
                    string(call(row, "getPlayer"), "unknown"),
                    string(call(row, "getActionString"), category),
                    string(material, "unknown " + category),
                    ((Number) amount).intValue(),
                    string(call(row, "worldName"), "unknown world"),
                    ((Number) call(row, "getX")).intValue(),
                    ((Number) call(row, "getY")).intValue(),
                    ((Number) call(row, "getZ")).intValue(),
                    Boolean.TRUE.equals(call(row, "isRolledBack"))
            ));
        }
    }

    private Object callApi(String name, Class<?>[] parameterTypes, Object... args) throws ReflectiveOperationException {
        return apiType.getMethod(name, parameterTypes).invoke(api, args);
    }

    private static Object call(Object target, String name) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(name);
        method.trySetAccessible();
        return method.invoke(target);
    }

    private static List<?> list(Object value) {
        if (value instanceof List<?> rows) return rows;
        throw new IllegalStateException("CoreProtect returned no usable lookup result");
    }

    private static String string(Object value, String fallback) {
        return value == null ? fallback : value.toString();
    }
}
