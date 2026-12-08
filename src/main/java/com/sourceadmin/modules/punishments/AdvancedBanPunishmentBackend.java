package com.sourceadmin.modules.punishments;

import com.sourceadmin.utilities.AsyncKeyedSerialExecutor;
import org.bukkit.plugin.Plugin;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** AdvancedBan 2.3.0 compatibility bridge; provider owns all persistence and enforcement. */
public final class AdvancedBanPunishmentBackend implements PunishmentBackend {
    private static final String MANAGER = "me.leoko.advancedban.manager.PunishmentManager";
    private static final String PUNISHMENT = "me.leoko.advancedban.utils.Punishment";
    private static final String TYPE = "me.leoko.advancedban.utils.PunishmentType";
    private final Plugin owner;
    private final Plugin provider;
    private final ClassLoader loader;
    private final AsyncKeyedSerialExecutor<UUID> serial = new AsyncKeyedSerialExecutor<>();

    public AdvancedBanPunishmentBackend(Plugin owner, Plugin provider) {
        this.owner = owner;
        this.provider = provider;
        if (provider == null || !provider.isEnabled() || !PunishmentProviderGuard.hasAdvancedBanApi(provider))
            throw new IllegalStateException("AdvancedBan 2.3.0 API surface is unavailable");
        loader = provider.getClass().getClassLoader();
    }

    @Override public PunishmentCapabilities capabilities() { return PunishmentCapabilities.advancedBan(); }
    @Override public String providerId() { return "advancedban"; }

    @Override
    public CompletableFuture<Optional<Punishment>> createExclusive(Punishment draft, long now) {
        if (draft.type() != Punishment.Type.BAN && draft.type() != Punishment.Type.MUTE)
            return failed(new IllegalArgumentException("AdvancedBan exclusive creation supports BAN and MUTE only"));
        return serial.submit(draft.uuid(), () -> findEffective(draft.uuid(), draft.type(), now).thenCompose(existing -> {
            if (existing.isPresent()) return CompletableFuture.completedFuture(Optional.empty());
            return async(() -> {
                createInProvider(draft);
                return newestHistoryEntry(draft.uuid(), draft.type(), draft.createdAt())
                        .orElseThrow(() -> new IllegalStateException("AdvancedBan did not expose the new punishment"));
            }).thenApply(Optional::of);
        }));
    }

    @Override
    public CompletableFuture<Punishment> record(Punishment draft) {
        if (draft.type() != Punishment.Type.KICK && draft.type() != Punishment.Type.WARN)
            return failed(new IllegalArgumentException("AdvancedBan record supports KICK and WARN only"));
        return serial.submit(draft.uuid(), () -> async(() -> {
            createInProvider(draft);
            return newestHistoryEntry(draft.uuid(), draft.type(), draft.createdAt())
                    .orElseThrow(() -> new IllegalStateException("AdvancedBan did not expose the recorded action"));
        }));
    }

    @Override
    public CompletableFuture<Optional<Punishment>> findEffective(UUID uuid, Punishment.Type type, long now) {
        if (type != Punishment.Type.BAN && type != Punishment.Type.MUTE)
            return CompletableFuture.completedFuture(Optional.empty());
        return async(() -> {
            List<?> current = query(manager(), uuid, enumValue(type == Punishment.Type.BAN ? "BAN" : "MUTE"), true);
            if (current.isEmpty()) return Optional.empty();
            Punishment found = convert(current.get(0), true);
            return found.effective(now) ? Optional.of(found) : Optional.empty();
        });
    }

    @Override
    public CompletableFuture<Boolean> revoke(UUID uuid, Punishment.Type type, String revokedBy, String reason, long now) {
        if (type != Punishment.Type.BAN && type != Punishment.Type.MUTE)
            return failed(new IllegalArgumentException("Only BAN and MUTE can be revoked"));
        return serial.submit(uuid, () -> async(() -> {
            Object manager = manager();
            Object providerType = enumValue(type == Punishment.Type.BAN ? "BAN" : "MUTE");
            List<?> current = query(manager, uuid, providerType, true);
            if (current.isEmpty()) return false;
            // AdvancedBan records the revoker name but has no revoke-reason field in this API.
            invoke(current.get(0), "delete", new Class<?>[]{String.class, boolean.class, boolean.class},
                    safeActor(revokedBy), false, true);
            return query(manager, uuid, providerType, true).isEmpty();
        }));
    }

    @Override
    public CompletableFuture<List<Punishment>> history(UUID uuid, int limit) {
        int bounded = Math.max(1, Math.min(limit, 200));
        return async(() -> {
            Object manager = manager();
            List<?> all = query(manager, uuid, null, false);
            List<?> active = query(manager, uuid, null, true);
            Set<Integer> activeIds = new HashSet<>();
            for (Object entry : active) activeIds.add(((Number) invoke(entry, "getId")).intValue());
            List<Punishment> result = new ArrayList<>();
            all.stream().filter(entry -> supported(enumName(invoke(entry, "getType"))))
                    .sorted((a, b) -> Long.compare(number(b, "getStart"), number(a, "getStart")))
                    .limit(bounded)
                    .forEach(entry -> result.add(convert(entry, activeIds.contains(
                            ((Number) invoke(entry, "getId")).intValue()))));
            return List.copyOf(result);
        });
    }

    @Override
    public CompletableFuture<Integer> count(UUID uuid, Punishment.Type type) {
        return async(() -> query(manager(), uuid, enumValue(basicType(type)), false).size());
    }

    @Override public CompletableFuture<Integer> expireDue(long now) {
        return CompletableFuture.completedFuture(0); // AdvancedBan owns expiration.
    }

    private void createInProvider(Punishment draft) {
        Object providerType = enumValue(switch (draft.type()) {
            case BAN -> draft.expiresAt() == null ? "BAN" : "TEMP_BAN";
            case MUTE -> draft.expiresAt() == null ? "MUTE" : "TEMP_MUTE";
            case KICK -> "KICK";
            case WARN -> "WARNING";
        });
        Long end = draft.expiresAt() == null ? -1L : draft.expiresAt();
        invokeStatic(PUNISHMENT, "create",
                new Class<?>[]{String.class, String.class, String.class, String.class,
                        load(TYPE), Long.class, String.class, boolean.class},
                draft.name(), draft.uuid().toString(), safeReason(draft.reason()),
                safeActor(draft.actorName()), providerType, end, null, false);
    }

    private Optional<Punishment> newestHistoryEntry(UUID uuid, Punishment.Type type, long requestedAt) {
        List<?> history = query(manager(), uuid, enumValue(basicType(type)), false);
        return history.stream().filter(entry -> mapType(enumName(invoke(entry, "getType"))) == type)
                .map(entry -> convert(entry, false))
                .filter(entry -> entry.createdAt() >= requestedAt - 10_000L)
                .max((a, b) -> Long.compare(a.createdAt(), b.createdAt()));
    }

    private List<?> query(Object manager, UUID uuid, Object type, boolean current) {
        Object result = invoke(manager, "getPunishments",
                new Class<?>[]{String.class, load(TYPE), boolean.class}, uuid.toString(), type, current);
        if (!(result instanceof List<?> list)) throw new IllegalStateException("AdvancedBan returned an unexpected collection");
        return list;
    }

    private Object manager() { return invokeStatic(MANAGER, "get", new Class<?>[0]); }

    private Object enumValue(String name) {
        @SuppressWarnings({"rawtypes", "unchecked"})
        Object value = Enum.valueOf((Class<? extends Enum>) load(TYPE).asSubclass(Enum.class), name);
        return value;
    }

    private Punishment convert(Object entry, boolean active) {
        UUID uuid = UUID.fromString(String.valueOf(invoke(entry, "getUuid")));
        Punishment.Type type = mapType(enumName(invoke(entry, "getType")));
        long end = number(entry, "getEnd");
        Long expires = end <= 0L ? null : end;
        return new Punishment(((Number) invoke(entry, "getId")).longValue(), uuid,
                string(entry, "getName", uuid.toString()), type, string(entry, "getReason", "No reason specified"),
                null, string(entry, "getOperator", "Console"), number(entry, "getStart"), expires,
                active && (expires == null || expires > System.currentTimeMillis()), null, null, null);
    }

    private static String basicType(Punishment.Type type) {
        return switch (type) { case BAN -> "BAN"; case MUTE -> "MUTE"; case KICK -> "KICK"; case WARN -> "WARNING"; };
    }
    private static boolean supported(String name) {
        return switch (name) {
            case "BAN", "TEMP_BAN", "IP_BAN", "TEMP_IP_BAN", "MUTE", "TEMP_MUTE", "KICK", "WARNING", "TEMP_WARNING" -> true;
            default -> false;
        };
    }
    private static Punishment.Type mapType(String name) {
        return switch (name) {
            case "BAN", "TEMP_BAN", "IP_BAN", "TEMP_IP_BAN" -> Punishment.Type.BAN;
            case "MUTE", "TEMP_MUTE" -> Punishment.Type.MUTE;
            case "KICK" -> Punishment.Type.KICK;
            case "WARNING", "TEMP_WARNING" -> Punishment.Type.WARN;
            default -> throw new IllegalStateException("Unsupported AdvancedBan type: " + name);
        };
    }
    private static String enumName(Object value) { return value instanceof Enum<?> type ? type.name() : String.valueOf(value); }

    private Class<?> load(String name) {
        try { return Class.forName(name, true, loader); }
        catch (ClassNotFoundException | LinkageError ex) { throw new CompletionException(ex); }
    }
    private Object invokeStatic(String className, String method, Class<?>[] signature, Object... args) {
        try { return load(className).getMethod(method, signature).invoke(null, args); }
        catch (ReflectiveOperationException | LinkageError ex) { throw reflectionFailure(ex); }
    }
    private Object invoke(Object target, String method, Class<?>[] signature, Object... args) {
        try {
            Method found;
            try { found = target.getClass().getMethod(method, signature); }
            catch (NoSuchMethodException missing) {
                found = java.util.Arrays.stream(target.getClass().getMethods())
                        .filter(m -> m.getName().equals(method) && m.getParameterCount() == args.length)
                        .findFirst().orElseThrow(() -> missing);
            }
            return found.invoke(target, args);
        } catch (ReflectiveOperationException | LinkageError ex) { throw reflectionFailure(ex); }
    }
    private Object invoke(Object target, String method, Object... args) {
        Class<?>[] signature = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            signature[i] = args[i] instanceof Boolean ? boolean.class
                    : args[i] instanceof Integer ? int.class
                    : args[i] instanceof Long ? long.class
                    : args[i] == null ? Object.class : args[i].getClass();
        }
        return invoke(target, method, signature, args);
    }
    private long number(Object target, String method) { return ((Number) invoke(target, method)).longValue(); }
    private String string(Object target, String method, String fallback) {
        Object value = invoke(target, method);
        return value == null || String.valueOf(value).isBlank() ? fallback : String.valueOf(value);
    }
    private static RuntimeException reflectionFailure(Throwable error) {
        Throwable cause = error instanceof InvocationTargetException invocation && invocation.getCause() != null
                ? invocation.getCause() : error;
        return new CompletionException("AdvancedBan provider API call failed", cause);
    }
    private static String safeReason(String reason) {
        String cleaned = reason == null ? "" : reason.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        return cleaned.length() > 200 ? cleaned.substring(0, 200) : cleaned;
    }
    private static String safeActor(String actor) {
        String cleaned = actor == null ? "Console" : actor.replaceAll("[^A-Za-z0-9_\\-]", "_");
        return cleaned.isBlank() ? "Console" : cleaned;
    }
    private <T> CompletableFuture<T> async(java.util.concurrent.Callable<T> action) {
        return CompletableFuture.supplyAsync(() -> {
            if (!owner.isEnabled() || !provider.isEnabled())
                throw new CompletionException(new IllegalStateException("Punishment provider is disabling"));
            try { return action.call(); }
            catch (Exception ex) { throw ex instanceof CompletionException completion ? completion : new CompletionException(ex); }
        });
    }
    private static <T> CompletableFuture<T> failed(Throwable error) { return CompletableFuture.failedFuture(error); }
}
