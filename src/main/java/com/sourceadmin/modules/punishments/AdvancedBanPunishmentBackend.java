package com.sourceadmin.modules.punishments;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.AsyncKeyedSerialExecutor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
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
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * AdvancedBan 2.3.0 compatibility bridge.
 *
 * Mutations go through AdvancedBan's own CommandManager so its permission checks, exemptions,
 * duplicate checks, duration limits, notifications and lifecycle remain authoritative.
 * SourceAdmin only reads provider history through its manager; it never writes provider SQL.
 */
public final class AdvancedBanPunishmentBackend implements PunishmentBackend {
    private static final String MANAGER = "me.leoko.advancedban.manager.PunishmentManager";
    private static final String COMMAND_MANAGER = "me.leoko.advancedban.manager.CommandManager";
    private static final String UUID_MANAGER = "me.leoko.advancedban.manager.UUIDManager";
    private static final String TYPE = "me.leoko.advancedban.utils.PunishmentType";

    private final SourceAdmin owner;
    private final Plugin provider;
    private final ClassLoader loader;
    private final AsyncKeyedSerialExecutor<UUID> serial = new AsyncKeyedSerialExecutor<>();

    public AdvancedBanPunishmentBackend(SourceAdmin owner, Plugin provider) {
        this.owner = owner;
        this.provider = provider;
        if (provider == null || !provider.isEnabled() || !PunishmentProviderGuard.hasAdvancedBanApi(provider)) {
            throw new IllegalStateException("AdvancedBan 2.3.0 API surface is unavailable");
        }
        loader = provider.getClass().getClassLoader();
    }

    @Override public PunishmentCapabilities capabilities() { return PunishmentCapabilities.advancedBan(); }
    @Override public String providerId() { return "advancedban"; }

    @Override
    public CompletableFuture<Optional<Punishment>> createExclusive(Punishment draft, long now) {
        if (draft.type() != Punishment.Type.BAN && draft.type() != Punishment.Type.MUTE) {
            return failed(new IllegalArgumentException("AdvancedBan exclusive creation supports BAN and MUTE only"));
        }
        return serial.submit(draft.uuid(), () -> findEffective(draft.uuid(), draft.type(), now).thenCompose(existing -> {
            if (existing.isPresent()) return CompletableFuture.completedFuture(Optional.empty());
            return async(() -> {
                Set<HistoryFingerprint> before = historyFingerprints(draft);
                executeCreate(draft);
                return awaitCreated(draft, before);
            }).thenApply(Optional::of);
        }));
    }

    @Override
    public CompletableFuture<Punishment> record(Punishment draft) {
        if (draft.type() != Punishment.Type.KICK && draft.type() != Punishment.Type.WARN) {
            return failed(new IllegalArgumentException("AdvancedBan record supports KICK and WARN only"));
        }
        return serial.submit(draft.uuid(), () -> async(() -> {
            Set<HistoryFingerprint> before = historyFingerprints(draft);
            executeCreate(draft);
            return awaitCreated(draft, before);
        }));
    }

    @Override
    public CompletableFuture<Optional<Punishment>> findEffective(UUID uuid, Punishment.Type type, long now) {
        if (type != Punishment.Type.BAN && type != Punishment.Type.MUTE) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return async(() -> {
            List<?> current = query(manager(), uuid, null, enumValue(type == Punishment.Type.BAN ? "BAN" : "MUTE"), true);
            for (Object entry : current) {
                Punishment found = convert(entry, true, uuid);
                if (found.effective(now)) return Optional.of(found);
            }
            return Optional.empty();
        });
    }

    @Override
    public CompletableFuture<Boolean> revoke(UUID uuid, String targetName, Punishment.Type type, UUID revokedByUuid, String revokedBy, String reason, long now) {
        if (type != Punishment.Type.BAN && type != Punishment.Type.MUTE) {
            return failed(new IllegalArgumentException("Only BAN and MUTE can be revoked"));
        }
        return serial.submit(uuid, () -> async(() -> {
            Object manager = manager();
            Object providerType = enumValue(type == Punishment.Type.BAN ? "BAN" : "MUTE");
            List<?> current = query(manager, uuid, targetName, providerType, true);
            if (current.isEmpty()) return false;
            String providerTargetName = string(current.get(0), "getName", targetName == null ? "" : targetName);
            if (providerTargetName.isBlank()) throw new IllegalStateException("AdvancedBan did not return a target name");
            CommandSender sender = resolveSender(revokedByUuid, revokedBy);
            executeProviderCommand(sender, configuredCommand(type == Punishment.Type.BAN ? "unban" : "unmute",
                    type == Punishment.Type.BAN ? "unban" : "unmute"),
                    new String[]{safeTarget(providerTargetName)});
            awaitCondition(() -> query(manager(), uuid, targetName, providerType, true).isEmpty(),
                    "AdvancedBan did not confirm the revocation; check its undo permission and provider state");
            return true;
        }));
    }

    @Override
    public CompletableFuture<List<Punishment>> history(UUID uuid, int limit) {
        int bounded = Math.max(1, Math.min(limit, 200));
        return async(() -> {
            Object manager = manager();
            List<?> active = query(manager, uuid, null, null, true);
            List<?> all = queryAll(manager, uuid, null, null);
            Set<Integer> activeIds = new HashSet<>();
            for (Object entry : active) activeIds.add(((Number) invoke(entry, "getId")).intValue());
            List<Punishment> result = new ArrayList<>();
            all.stream().filter(entry -> supported(enumName(invoke(entry, "getType"))))
                    .sorted((a, b) -> Long.compare(number(b, "getStart"), number(a, "getStart")))
                    .limit(bounded)
                    .forEach(entry -> result.add(convert(entry,
                            activeIds.contains(((Number) invoke(entry, "getId")).intValue()), uuid)));
            return List.copyOf(result);
        });
    }

    @Override
    public CompletableFuture<Integer> count(UUID uuid, Punishment.Type type) {
        return async(() -> queryAll(manager(), uuid, null, enumValue(basicType(type))).size());
    }

    @Override public CompletableFuture<Integer> expireDue(long now) {
        return CompletableFuture.completedFuture(0); // AdvancedBan owns expiration.
    }

    private String configuredCommand(String key, String fallback) {
        String command = owner.configuration().get("punishments.yml")
                .getString("provider-commands.advancedban." + key, fallback).trim();
        if (!command.matches("[A-Za-z0-9_-]{1,64}"))
            throw new IllegalArgumentException("Invalid AdvancedBan command mapping: " + key);
        return command;
    }

    private void executeCreate(Punishment draft) {
        String command = switch (draft.type()) {
            case BAN -> configuredCommand(draft.expiresAt() == null ? "ban" : "tempban", draft.expiresAt() == null ? "ban" : "tempban");
            case MUTE -> configuredCommand(draft.expiresAt() == null ? "mute" : "tempmute", draft.expiresAt() == null ? "mute" : "tempmute");
            case KICK -> configuredCommand("kick", "kick");
            case WARN -> configuredCommand("warn", "warn");
        };
        List<String> args = new ArrayList<>();
        args.add(safeTarget(draft.name()));
        if (draft.expiresAt() != null) {
            long millis = draft.expiresAt() - draft.createdAt();
            if (millis <= 0L) throw new IllegalArgumentException("AdvancedBan duration must be positive");
            long seconds = 1L + (millis - 1L) / 1000L;
            args.add(seconds + "s");
        }
        String reason = safeReason(draft.reason());
        for (String token : reason.split("\\s+")) {
            if (!token.isBlank()) args.add(token);
        }
        CommandSender sender = resolveSender(draft.actorUuid(), draft.actorName());
        executeProviderCommand(sender, command, args.toArray(String[]::new));
    }

    private void executeProviderCommand(CommandSender sender, String command, String[] args) {
        try {
            Future<Void> scheduled = owner.getServer().getScheduler().callSyncMethod(owner, () -> {
                Object manager = invokeStatic(COMMAND_MANAGER, "get", new Class<?>[0]);
                invoke(manager, "onCommand", new Class<?>[]{Object.class, String.class, String[].class},
                        sender, command, args);
                return null;
            });
            scheduled.get(5, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new CompletionException("Could not dispatch through AdvancedBan's native command manager", ex);
        }
    }

    private Punishment awaitCreated(Punishment draft, Set<HistoryFingerprint> before) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Optional<Punishment> created = newestHistoryEntry(draft, before);
            if (created.isPresent()) return created.get();
            Thread.sleep(50L);
        }
        throw new IllegalStateException("AdvancedBan rejected or did not persist the action; check its command permission, target exemptions, duration limits and logs");
    }

    private Set<HistoryFingerprint> historyFingerprints(Punishment draft) {
        List<?> history = queryAll(manager(), draft.uuid(), draft.name(), enumValue(basicType(draft.type())));
        Set<HistoryFingerprint> fingerprints = new HashSet<>();
        for (Object entry : history) fingerprints.add(fingerprint(entry));
        return fingerprints;
    }

    private HistoryFingerprint fingerprint(Object entry) {
        return new HistoryFingerprint(((Number) invoke(entry, "getId")).intValue(),
                number(entry, "getStart"), enumName(invoke(entry, "getType")),
                string(entry, "getName", ""), string(entry, "getOperator", ""),
                string(entry, "getReason", ""));
    }

    private void awaitCondition(java.util.concurrent.Callable<Boolean> condition, String failure)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (condition.call()) return;
            Thread.sleep(50L);
        }
        throw new IllegalStateException(failure);
    }

    private CommandSender resolveSender(UUID actorUuid, String actorName) {
        try {
            Future<CommandSender> result = owner.getServer().getScheduler().callSyncMethod(owner, () -> {
                if (actorUuid != null) {
                    Player player = Bukkit.getPlayer(actorUuid);
                    if (player == null) throw new IllegalStateException("The staff member went offline before AdvancedBan could process the action");
                    return player;
                }
                if (actorName != null && (actorName.equalsIgnoreCase("console")
                        || actorName.equalsIgnoreCase("server"))) {
                    return Bukkit.getConsoleSender();
                }
                Player player = actorName == null ? null : Bukkit.getPlayerExact(actorName);
                if (player != null) return player;
                throw new IllegalStateException("Cannot safely resolve the original AdvancedBan command sender");
            });
            return result.get(5, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new CompletionException("Could not resolve the original staff sender for AdvancedBan", ex);
        }
    }

    private Optional<Punishment> newestHistoryEntry(Punishment draft, Set<HistoryFingerprint> before) {
        List<?> history = queryAll(manager(), draft.uuid(), draft.name(), enumValue(basicType(draft.type())));
        String expectedReason = safeReason(draft.reason()).replace("'", "");
        return history.stream()
                .filter(entry -> !before.contains(fingerprint(entry)))
                .filter(entry -> mapType(enumName(invoke(entry, "getType"))) == draft.type())
                .map(entry -> convert(entry, false, draft.uuid()))
                .filter(entry -> entry.createdAt() >= draft.createdAt() - 10_000L)
                .filter(entry -> entry.name().equalsIgnoreCase(draft.name()))
                .filter(entry -> entry.reason().equals(expectedReason))
                .filter(entry -> entry.actorName().equalsIgnoreCase(draft.actorName()))
                .max((a, b) -> Long.compare(a.createdAt(), b.createdAt()));
    }

    private List<?> query(Object manager, UUID uuid, String fallbackName, Object type, boolean current) {
        // AdvancedBan stores names rather than UUIDs when its UUID fetcher is disabled
        // (the documented offline-mode configuration). Resolve the provider's own identity
        // before using load(name, uuid, ip), otherwise offline-mode records are invisible.
        ProviderIdentity identity = providerIdentity(uuid, fallbackName);
        // Use load() for a fresh DB-backed snapshot; getPunishments() may read a stale cache
        // after a ban disconnects its target.
        Object data = invoke(manager, "load",
                new Class<?>[]{String.class, String.class, String.class},
                identity.name(), identity.providerUuid(), null);
        if (data == null) return List.of();
        Object result = invoke(data, current ? "getPunishments" : "getHistory");
        if (!(result instanceof java.util.Collection<?> entries)) {
            throw new IllegalStateException("AdvancedBan returned an unexpected InterimData collection");
        }
        List<Object> filtered = new ArrayList<>();
        for (Object entry : entries) {
            if (type != null) {
                Object basicType = invoke(invoke(entry, "getType"), "getBasic");
                if (!type.equals(basicType)) continue;
            }
            filtered.add(entry);
        }
        return List.copyOf(filtered);
    }

    private List<?> queryAll(Object manager, UUID uuid, String fallbackName, Object type) {
        List<Object> combined = new ArrayList<>(query(manager, uuid, fallbackName, type, true));
        combined.addAll(query(manager, uuid, fallbackName, type, false));
        return List.copyOf(combined);
    }

    private ProviderIdentity providerIdentity(UUID uuid, String fallbackName) {
        String name;
        try {
            Future<String> result = owner.getServer().getScheduler().callSyncMethod(owner, () -> {
                Player online = Bukkit.getPlayer(uuid);
                if (online != null) return online.getName();
                String offlineName = Bukkit.getOfflinePlayer(uuid).getName();
                return offlineName == null || offlineName.isBlank() ? fallbackName : offlineName;
            });
            name = result.get(5, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new CompletionException("Could not resolve the target name for AdvancedBan", ex);
        }
        if (name == null || name.isBlank()) name = fallbackName;
        if (name == null || name.isBlank()) {
            // In online mode the canonical UUID is sufficient even when Bukkit has no cached name.
            // Offline-mode AdvancedBan needs a name key; without one there is no safe lookup.
            return new ProviderIdentity(uuid.toString(), uuid.toString().replace("-", ""));
        }

        Object uuidManager = invokeStatic(UUID_MANAGER, "get", new Class<?>[0]);
        Object resolved = invoke(uuidManager, "getUUID", new Class<?>[]{String.class}, name);
        String providerUuid = resolved == null ? "" : String.valueOf(resolved).trim();
        if (providerUuid.isBlank()) providerUuid = uuid.toString().replace("-", "");
        return new ProviderIdentity(name, providerUuid);
    }

    private Object manager() { return invokeStatic(MANAGER, "get", new Class<?>[0]); }

    private Object enumValue(String name) {
        @SuppressWarnings({"rawtypes", "unchecked"})
        Object value = Enum.valueOf((Class<? extends Enum>) load(TYPE).asSubclass(Enum.class), name);
        return value;
    }

    private Punishment convert(Object entry, boolean active, UUID fallbackUuid) {
        String providerUuid = String.valueOf(invoke(entry, "getUuid"));
        UUID uuid = parseProviderUuid(providerUuid, fallbackUuid);
        Punishment.Type type = mapType(enumName(invoke(entry, "getType")));
        long end = number(entry, "getEnd");
        Long expires = end <= 0L ? null : end;
        return new Punishment(((Number) invoke(entry, "getId")).longValue(), uuid,
                string(entry, "getName", uuid.toString()), type,
                string(entry, "getReason", "No reason specified"), null,
                string(entry, "getOperator", "Console"), number(entry, "getStart"),
                expires, active && (expires == null || expires > System.currentTimeMillis()),
                null, null, null);
    }

    private static UUID parseProviderUuid(String value, UUID fallback) {
        if (value != null) {
            String normalized = value.replace("-", "");
            if (normalized.matches("(?i)[0-9a-f]{32}")) {
                normalized = normalized.replaceFirst(
                        "(?i)([0-9a-f]{8})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{12})",
                        "$1-$2-$3-$4-$5");
                try {
                    return UUID.fromString(normalized);
                } catch (IllegalArgumentException ignored) {
                    // Fall through to the caller's known UUID.
                }
            }
        }
        // Offline-mode AdvancedBan stores the lower-case player name in this field.
        return fallback;
    }

    private static String basicType(Punishment.Type type) {
        return switch (type) {
            case BAN -> "BAN";
            case MUTE -> "MUTE";
            case KICK -> "KICK";
            case WARN -> "WARNING";
        };
    }

    private static boolean supported(String name) {
        return switch (name) {
            case "BAN", "TEMP_BAN", "IP_BAN", "TEMP_IP_BAN", "MUTE", "TEMP_MUTE",
                    "KICK", "WARNING", "TEMP_WARNING" -> true;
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

    private static String enumName(Object value) {
        return value instanceof Enum<?> type ? type.name() : String.valueOf(value);
    }

    private Class<?> load(String name) {
        try {
            return Class.forName(name, true, loader);
        } catch (ClassNotFoundException | LinkageError ex) {
            throw new CompletionException(ex);
        }
    }

    private Object invokeStatic(String className, String method, Class<?>[] signature, Object... args) {
        try {
            return load(className).getMethod(method, signature).invoke(null, args);
        } catch (ReflectiveOperationException | LinkageError ex) {
            throw reflectionFailure(ex);
        }
    }

    private Object invoke(Object target, String method, Class<?>[] signature, Object... args) {
        try {
            Method found;
            try {
                found = target.getClass().getMethod(method, signature);
            } catch (NoSuchMethodException missing) {
                found = java.util.Arrays.stream(target.getClass().getMethods())
                        .filter(candidate -> candidate.getName().equals(method)
                                && candidate.getParameterCount() == args.length)
                        .findFirst().orElseThrow(() -> missing);
            }
            return found.invoke(target, args);
        } catch (ReflectiveOperationException | LinkageError ex) {
            throw reflectionFailure(ex);
        }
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

    private long number(Object target, String method) {
        return ((Number) invoke(target, method)).longValue();
    }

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
        if (cleaned.isBlank()) return "No reason specified";
        return cleaned.length() > 200 ? cleaned.substring(0, 200) : cleaned;
    }

    private static String safeTarget(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_.-]{1,32}")) {
            throw new IllegalArgumentException("AdvancedBan requires a valid player name");
        }
        return name;
    }

    private <T> CompletableFuture<T> async(java.util.concurrent.Callable<T> action) {
        return CompletableFuture.supplyAsync(() -> {
            if (!owner.isEnabled() || !provider.isEnabled()) {
                throw new CompletionException(new IllegalStateException("Punishment provider is disabling"));
            }
            try {
                return action.call();
            } catch (Exception ex) {
                throw ex instanceof CompletionException completion ? completion : new CompletionException(ex);
            }
        });
    }

    private record ProviderIdentity(String name, String providerUuid) {}
    private record HistoryFingerprint(int id, long start, String type, String name, String operator, String reason) {}

    private static <T> CompletableFuture<T> failed(Throwable error) {
        return CompletableFuture.failedFuture(error);
    }
}
