package com.sourceadmin.modules.punishments;

import com.sourceadmin.utilities.AsyncKeyedSerialExecutor;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import space.arim.libertybans.api.ConsoleOperator;
import space.arim.libertybans.api.LibertyBans;
import space.arim.libertybans.api.PlayerOperator;
import space.arim.libertybans.api.PlayerVictim;
import space.arim.libertybans.api.PunishmentType;
import space.arim.libertybans.api.punish.DraftPunishmentBuilder;
import space.arim.libertybans.api.select.SelectionOrderBuilder;
import space.arim.omnibus.OmnibusProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** LibertyBans 1.1.4 bridge using its documented public API. */
public final class LibertyBansPunishmentBackend implements PunishmentBackend {
    private final Plugin owner;
    private final Plugin provider;
    private final LibertyBans api;
    private final AsyncKeyedSerialExecutor<UUID> serial = new AsyncKeyedSerialExecutor<>();

    public LibertyBansPunishmentBackend(Plugin owner) {
        this.owner = owner;
        provider = Bukkit.getPluginManager().getPlugin("LibertyBans");
        if (provider == null || !provider.isEnabled() || !PunishmentProviderGuard.hasLibertyBansApi(provider))
            throw new IllegalStateException("LibertyBans 1.1.4 public API is unavailable");
        api = OmnibusProvider.getOmnibus().getRegistry().getProvider(LibertyBans.class)
                .orElseThrow(() -> new IllegalStateException("LibertyBans did not register its API provider"));
    }
    @Override public PunishmentCapabilities capabilities() { return PunishmentCapabilities.libertyBans(); }
    @Override public String providerId() { return "libertybans"; }

    @Override
    public CompletableFuture<Optional<Punishment>> createExclusive(Punishment draft, long now) {
        if (draft.type() != Punishment.Type.BAN && draft.type() != Punishment.Type.MUTE)
            return failed(new IllegalArgumentException("LibertyBans exclusive creation supports BAN and MUTE only"));
        return serial.submit(draft.uuid(), () -> {
            DraftPunishmentBuilder builder = api.getDrafter().draftBuilder().type(providerType(draft.type()))
                    .victim(PlayerVictim.of(draft.uuid()))
                    .operator(draft.actorUuid() == null ? ConsoleOperator.INSTANCE : PlayerOperator.of(draft.actorUuid()))
                    .reason(cleanReason(draft.reason()));
            applyDuration(builder, draft);
            return builder.build().enactPunishment().toCompletableFuture().thenApply(created -> created.map(p -> convert(p, true)));
        });
    }

    @Override
    public CompletableFuture<Punishment> record(Punishment draft) {
        if (draft.type() != Punishment.Type.KICK && draft.type() != Punishment.Type.WARN)
            return failed(new IllegalArgumentException("LibertyBans record supports KICK and WARN only"));
        DraftPunishmentBuilder builder = api.getDrafter().draftBuilder().type(providerType(draft.type()))
                .victim(PlayerVictim.of(draft.uuid()))
                .operator(draft.actorUuid() == null ? ConsoleOperator.INSTANCE : PlayerOperator.of(draft.actorUuid()))
                .reason(cleanReason(draft.reason())).duration(Duration.ZERO);
        return serial.submit(draft.uuid(), () -> builder.build().enactPunishment().toCompletableFuture()
                .thenApply(created -> created.map(p -> convert(p, false)).orElseThrow(() ->
                        new CompletionException(new IllegalStateException("LibertyBans did not record the action")))));
    }

    @Override
    public CompletableFuture<Optional<Punishment>> findEffective(UUID uuid, Punishment.Type type, long now) {
        if (type != Punishment.Type.BAN && type != Punishment.Type.MUTE) return CompletableFuture.completedFuture(Optional.empty());
        return api.getSelector().selectionBuilder().victim(PlayerVictim.of(uuid)).type(providerType(type))
                .selectActiveOnly().limitToRetrieve(1).build().getFirstSpecificPunishment().toCompletableFuture()
                .thenApply(found -> found.filter(p -> !p.isExpired()).map(p -> convert(p, true)));
    }

    @Override
    public CompletableFuture<Boolean> revoke(UUID uuid, Punishment.Type type, String revokedBy, String reason, long now) {
        if (type != Punishment.Type.BAN && type != Punishment.Type.MUTE)
            return failed(new IllegalArgumentException("Only BAN and MUTE can be revoked"));
        return serial.submit(uuid, () -> api.getRevoker()
                .revokeByTypeAndVictim(providerType(type), PlayerVictim.of(uuid)).undoPunishment().toCompletableFuture());
    }

    @Override
    public CompletableFuture<List<Punishment>> history(UUID uuid, int limit) {
        int bounded = Math.max(1, Math.min(limit, 200));
        SelectionOrderBuilder allBuilder = api.getSelector().selectionBuilder().victim(PlayerVictim.of(uuid))
                .selectAll().limitToRetrieve(bounded);
        SelectionOrderBuilder activeBuilder = api.getSelector().selectionBuilder().victim(PlayerVictim.of(uuid))
                .selectActiveOnly().limitToRetrieve(bounded);
        CompletableFuture<List<space.arim.libertybans.api.punish.Punishment>> all =
                allBuilder.build().getAllSpecificPunishments().toCompletableFuture();
        CompletableFuture<List<space.arim.libertybans.api.punish.Punishment>> active =
                activeBuilder.build().getAllSpecificPunishments().toCompletableFuture();
        return all.thenCombine(active, (entries, current) -> {
            Set<Long> activeIds = new HashSet<>();
            for (var entry : current) activeIds.add(entry.getIdentifier());
            List<Punishment> result = new ArrayList<>(entries.size());
            for (var entry : entries) result.add(convert(entry, activeIds.contains(entry.getIdentifier())));
            return List.copyOf(result);
        });
    }

    @Override
    public CompletableFuture<Integer> count(UUID uuid, Punishment.Type type) {
        return api.getSelector().selectionBuilder().victim(PlayerVictim.of(uuid)).type(providerType(type))
                .selectAll().build().countNumberOfPunishments().toCompletableFuture();
    }
    @Override public CompletableFuture<Integer> expireDue(long now) { return CompletableFuture.completedFuture(0); }

    private static void applyDuration(DraftPunishmentBuilder builder, Punishment draft) {
        if (draft.expiresAt() == null) { builder.duration(Duration.ZERO); return; }
        long millis = draft.expiresAt() - draft.createdAt();
        if (millis <= 0L) throw new IllegalArgumentException("Punishment duration must be positive");
        builder.duration(Duration.ofMillis(millis));
    }
    private static PunishmentType providerType(Punishment.Type type) {
        return switch (type) {
            case BAN -> PunishmentType.BAN; case MUTE -> PunishmentType.MUTE;
            case KICK -> PunishmentType.KICK; case WARN -> PunishmentType.WARN;
        };
    }
    private Punishment convert(space.arim.libertybans.api.punish.Punishment entry, boolean active) {
        if (!(entry.getVictim() instanceof PlayerVictim victim))
            throw new IllegalStateException("LibertyBans returned a non-player victim for a player query");
        UUID uuid = victim.getUUID();
        UUID actorUuid = entry.getOperator() instanceof PlayerOperator operator ? operator.getUUID() : null;
        String actorName = actorUuid == null ? "Console"
                : Optional.ofNullable(Bukkit.getOfflinePlayer(actorUuid).getName()).orElse(actorUuid.toString());
        Instant end = entry.getEndDate();
        Long expires = space.arim.libertybans.api.punish.Punishment.PERMANENT_END_DATE.equals(end) ? null : end.toEpochMilli();
        return new Punishment(entry.getIdentifier(), uuid,
                Optional.ofNullable(Bukkit.getOfflinePlayer(uuid).getName()).orElse(uuid.toString()),
                Punishment.Type.valueOf(entry.getType().name()), entry.getReason(), actorUuid, actorName,
                entry.getStartDate().toEpochMilli(), expires, active && !entry.isExpired(), null, null, null);
    }
    private static String cleanReason(String reason) {
        String cleaned = reason == null ? "" : reason.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        return cleaned.length() > 200 ? cleaned.substring(0, 200) : cleaned;
    }
    private static <T> CompletableFuture<T> failed(Throwable error) { return CompletableFuture.failedFuture(error); }
}
