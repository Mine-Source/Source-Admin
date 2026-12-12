package com.sourceadmin.modules.punishments;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.AsyncKeyedSerialExecutor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import space.arim.libertybans.api.LibertyBans;
import space.arim.libertybans.api.PlayerOperator;
import space.arim.libertybans.api.PlayerVictim;
import space.arim.libertybans.api.PunishmentType;
import space.arim.omnibus.OmnibusProvider;

import java.time.Instant;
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
 * LibertyBans 1.1.4 bridge.
 * Reads use its public API. Mutations go through the provider command so its permission,
 * duration and exemption checks remain authoritative.
 */
public final class LibertyBansPunishmentBackend implements PunishmentBackend {
    private final SourceAdmin owner;
    private final Plugin provider;
    private final LibertyBans api;
    private final AsyncKeyedSerialExecutor<UUID> serial = new AsyncKeyedSerialExecutor<>();

    public LibertyBansPunishmentBackend(SourceAdmin owner) {
        this.owner = owner;
        provider = Bukkit.getPluginManager().getPlugin("LibertyBans");
        if (provider == null || !provider.isEnabled() || !PunishmentProviderGuard.hasLibertyBansApi(provider)) {
            throw new IllegalStateException("LibertyBans 1.1.4 public API is unavailable");
        }
        api = OmnibusProvider.getOmnibus().getRegistry().getProvider(LibertyBans.class)
                .orElseThrow(() -> new IllegalStateException("LibertyBans did not register its API provider"));
    }

    @Override public PunishmentCapabilities capabilities() { return PunishmentCapabilities.libertyBans(); }
    @Override public String providerId() { return "libertybans"; }

    @Override
    public CompletableFuture<Optional<Punishment>> createExclusive(Punishment draft, long now) {
        if (draft.type() != Punishment.Type.BAN && draft.type() != Punishment.Type.MUTE) {
            return failed(new IllegalArgumentException("LibertyBans exclusive creation supports BAN and MUTE only"));
        }
        return serial.submit(draft.uuid(), () -> findEffective(draft.uuid(), draft.type(), now).thenCompose(existing -> {
            if (existing.isPresent()) return CompletableFuture.completedFuture(Optional.empty());
            return historyFingerprints(draft.uuid(), providerType(draft.type()))
                    .thenCompose(before -> dispatch(draft.actorUuid(), draft.actorName(), createCommand(draft))
                            .thenCompose(ignored -> awaitCreated(draft, before).thenApply(Optional::of)));
        }));
    }

    @Override
    public CompletableFuture<Punishment> record(Punishment draft) {
        if (draft.type() != Punishment.Type.KICK && draft.type() != Punishment.Type.WARN) {
            return failed(new IllegalArgumentException("LibertyBans record supports KICK and WARN only"));
        }
        return serial.submit(draft.uuid(), () -> historyFingerprints(draft.uuid(), providerType(draft.type()))
                .thenCompose(before -> dispatch(draft.actorUuid(), draft.actorName(), createCommand(draft))
                        .thenCompose(ignored -> awaitCreated(draft, before))));
    }

    @Override
    public CompletableFuture<Optional<Punishment>> findEffective(UUID uuid, Punishment.Type type, long now) {
        if (type != Punishment.Type.BAN && type != Punishment.Type.MUTE) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return api.getSelector().selectionBuilder().victim(PlayerVictim.of(uuid))
                .type(providerType(type)).selectActiveOnly().limitToRetrieve(1).build()
                .getFirstSpecificPunishment().toCompletableFuture()
                .thenApply(found -> found.filter(p -> !p.isExpired()).map(p -> convert(p, true)));
    }

    @Override
    public CompletableFuture<Boolean> revoke(UUID uuid, String targetName, Punishment.Type type,
                                             UUID revokedByUuid, String revokedBy, String reason, long now) {
        if (type != Punishment.Type.BAN && type != Punishment.Type.MUTE) {
            return failed(new IllegalArgumentException("Only BAN and MUTE can be revoked"));
        }
        return serial.submit(uuid, () -> findEffective(uuid, type, now).thenCompose(existing -> {
            if (existing.isEmpty()) return CompletableFuture.completedFuture(false);
            String action = type == Punishment.Type.BAN ? "unban" : "unmute";
            String command = configuredCommand(action, "libertybans:libertybans " + action) + " "
                    + safeTarget(targetName);
            return dispatch(revokedByUuid, revokedBy, command).thenCompose(ignored -> awaitRevoked(uuid, type));
        }));
    }

    @Override
    public CompletableFuture<List<Punishment>> history(UUID uuid, int limit) {
        int bounded = Math.max(1, Math.min(limit, 200));
        var allStage = api.getSelector().selectionBuilder().victim(PlayerVictim.of(uuid))
                .selectAll().limitToRetrieve(bounded).build().getAllSpecificPunishments().toCompletableFuture();
        var activeStage = api.getSelector().selectionBuilder().victim(PlayerVictim.of(uuid))
                .selectActiveOnly().limitToRetrieve(bounded).build().getAllSpecificPunishments().toCompletableFuture();
        return allStage.thenCombine(activeStage, (entries, current) -> {
            Set<Long> activeIds = new HashSet<>();
            for (var entry : current) activeIds.add(entry.getIdentifier());
            List<Punishment> result = new ArrayList<>(entries.size());
            for (var entry : entries) result.add(convert(entry, activeIds.contains(entry.getIdentifier())));
            return List.copyOf(result);
        });
    }

    @Override
    public CompletableFuture<Integer> count(UUID uuid, Punishment.Type type) {
        return api.getSelector().selectionBuilder().victim(PlayerVictim.of(uuid))
                .type(providerType(type)).selectAll().build().countNumberOfPunishments().toCompletableFuture();
    }

    @Override public CompletableFuture<Integer> expireDue(long now) {
        return CompletableFuture.completedFuture(0); // LibertyBans owns expiration.
    }

    private CompletableFuture<Set<Long>> historyFingerprints(UUID uuid, PunishmentType type) {
        return api.getSelector().selectionBuilder().victim(PlayerVictim.of(uuid)).type(type)
                .selectAll().limitToRetrieve(200).build().getAllSpecificPunishments().toCompletableFuture()
                .thenApply(entries -> {
                    Set<Long> ids = new HashSet<>();
                    for (var entry : entries) ids.add(entry.getIdentifier());
                    return Set.copyOf(ids);
                });
    }

    private CompletableFuture<Punishment> awaitCreated(Punishment draft, Set<Long> before) {
        return CompletableFuture.supplyAsync(() -> {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < deadline) {
                try {
                    List<Punishment> entries = history(draft.uuid(), 200).join();
                    Optional<Punishment> created = entries.stream()
                            .filter(entry -> !before.contains(entry.id()))
                            .filter(entry -> entry.uuid().equals(draft.uuid()))
                            .filter(entry -> entry.type() == draft.type())
                            .filter(entry -> entry.createdAt() >= draft.createdAt() - 10_000L)
                            .filter(entry -> java.util.Objects.equals(entry.actorUuid(), draft.actorUuid()))
                            .max((a, b) -> Long.compare(a.createdAt(), b.createdAt()));
                    if (created.isPresent()) return created.get();
                    Thread.sleep(50L);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new CompletionException(ex);
                }
            }
            throw new CompletionException(new IllegalStateException(
                    "LibertyBans rejected or did not persist the action; check libertybans.commands, type permissions, duration permissions, exemptions and provider logs"));
        });
    }

    private CompletableFuture<Boolean> awaitRevoked(UUID uuid, Punishment.Type type) {
        return CompletableFuture.supplyAsync(() -> {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < deadline) {
                try {
                    if (findEffective(uuid, type, System.currentTimeMillis()).join().isEmpty()) return true;
                    Thread.sleep(50L);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new CompletionException(ex);
                }
            }
            throw new CompletionException(new IllegalStateException(
                    "LibertyBans did not confirm the revocation; check its undo permission and provider logs"));
        });
    }

    private String configuredCommand(String key, String fallback) {
        String command = owner.configuration().get("punishments.yml")
                .getString("provider-commands.libertybans." + key, fallback).trim();
        if (!command.matches("libertybans:[A-Za-z0-9_-]{1,64}(?:\\s+[A-Za-z0-9_-]{1,64})?"))
            throw new IllegalArgumentException("Invalid LibertyBans command mapping: " + key);
        return command;
    }

    private String createCommand(Punishment draft) {
        String action = draft.type().name().toLowerCase(java.util.Locale.ROOT);
        String commandKey = draft.expiresAt() == null ? action : "temp" + action;
        String command = configuredCommand(commandKey, "libertybans:libertybans " + action)
                + " " + safeTarget(draft.name());
        if (draft.expiresAt() != null) {
            long millis = draft.expiresAt() - draft.createdAt();
            if (millis <= 0L) throw new IllegalArgumentException("Punishment duration must be positive");
            long minutes = 1L + (millis - 1L) / 60_000L;
            command += " " + minutes + "m";
        }
        return command + " " + cleanReason(draft.reason());
    }

    private CompletableFuture<Void> dispatch(UUID actorUuid, String actorName, String command) {
        return CompletableFuture.runAsync(() -> {
            if (!owner.isEnabled() || !provider.isEnabled()) {
                throw new CompletionException(new IllegalStateException("LibertyBans provider is disabling"));
            }
            try {
                Future<Boolean> scheduled = owner.getServer().getScheduler().callSyncMethod(owner, () -> {
                    CommandSender sender;
                    if (actorUuid != null) {
                        Player player = Bukkit.getPlayer(actorUuid);
                        if (player == null) throw new IllegalStateException("Staff member went offline before LibertyBans processed the action");
                        sender = player;
                    } else if (actorName != null && (actorName.equalsIgnoreCase("console")
                            || actorName.equalsIgnoreCase("server"))) {
                        sender = Bukkit.getConsoleSender();
                    } else {
                        Player player = actorName == null ? null : Bukkit.getPlayerExact(actorName);
                        if (player == null) throw new IllegalStateException("Cannot safely resolve the original LibertyBans command sender");
                        sender = player;
                    }
                    return Bukkit.dispatchCommand(sender, command);
                });
                if (!scheduled.get(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("LibertyBans root command is unavailable: " + command.split(" ")[0]);
                }
            } catch (Exception ex) {
                throw ex instanceof CompletionException completion ? completion : new CompletionException(ex);
            }
        });
    }

    private Punishment convert(space.arim.libertybans.api.punish.Punishment entry, boolean active) {
        if (!(entry.getVictim() instanceof PlayerVictim victim)) {
            throw new IllegalStateException("LibertyBans returned a non-player victim for a player query");
        }
        UUID uuid = victim.getUUID();
        UUID actorUuid = entry.getOperator() instanceof PlayerOperator operator ? operator.getUUID() : null;
        String actorName = actorUuid == null ? "Console"
                : Optional.ofNullable(Bukkit.getOfflinePlayer(actorUuid).getName()).orElse(actorUuid.toString());
        Instant end = entry.getEndDate();
        Long expires = space.arim.libertybans.api.punish.Punishment.PERMANENT_END_DATE.equals(end)
                ? null : end.toEpochMilli();
        return new Punishment(entry.getIdentifier(), uuid,
                Optional.ofNullable(Bukkit.getOfflinePlayer(uuid).getName()).orElse(uuid.toString()),
                Punishment.Type.valueOf(entry.getType().name()), entry.getReason(), actorUuid, actorName,
                entry.getStartDate().toEpochMilli(), expires, active && !entry.isExpired(), null, null, null);
    }

    private static PunishmentType providerType(Punishment.Type type) {
        return switch (type) {
            case BAN -> PunishmentType.BAN;
            case MUTE -> PunishmentType.MUTE;
            case KICK -> PunishmentType.KICK;
            case WARN -> PunishmentType.WARN;
        };
    }

    private static String cleanReason(String reason) {
        String cleaned = reason == null ? "" : reason.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        if (cleaned.isBlank()) return "No reason specified";
        return cleaned.length() > 200 ? cleaned.substring(0, 200) : cleaned;
    }

    private static String safeTarget(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_.-]{1,32}")) {
            throw new IllegalArgumentException("LibertyBans requires a valid player name");
        }
        return name;
    }

    private static <T> CompletableFuture<T> failed(Throwable error) {
        return CompletableFuture.failedFuture(error);
    }
}
