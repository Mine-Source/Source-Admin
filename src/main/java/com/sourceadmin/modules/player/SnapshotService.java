package com.sourceadmin.modules.player;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.ItemStackCodec;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Inventory snapshots (inventory, armor and off hand). Restores are atomic and single-use,
 * and the current inventory is snapshotted again before being replaced, so nothing is lost
 * and nothing can be duplicated.
 */
public final class SnapshotService {

    private final SourceAdmin plugin;
    private final SnapshotRepository repository;

    public SnapshotService(SourceAdmin plugin, SnapshotRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    public static byte[] serialize(ItemStack[] contents) {
        ItemStack[] safe = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            safe[i] = contents[i] == null ? new ItemStack(Material.AIR) : contents[i];
        }
        return ItemStackCodec.serialize(safe);
    }

    /** Captures the player's complete inventory. Call on the main thread. */
    public CompletableFuture<Long> capture(Player target, String kind, String createdBy) {
        return capture(target, kind, createdBy, 0);
    }

    private CompletableFuture<Long> capture(Player target, String kind, String createdBy, int retentionBuffer) {
        byte[] data = serialize(target.getInventory().getContents());
        int keep = Math.max(1, Math.min(100,
                plugin.configuration().get("tools.yml").getInt("snapshots.keep", 20)));
        keep += Math.max(0, retentionBuffer);
        return repository.insert(target.getUniqueId(), kind, createdBy, data, keep).thenApply(id -> {
            if (id == null || id <= 0L) {
                throw new IllegalStateException("Inventory snapshot was not assigned a valid id");
            }
            return id;
        });
    }

    private void releaseClaim(long snapshotId) {
        repository.releaseClaim(snapshotId).exceptionally(error -> {
            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Could not release snapshot restore claim #" + snapshotId, error);
            return null;
        });
    }

    public CompletableFuture<List<SnapshotRepository.Snapshot>> list(UUID uuid) {
        return repository.list(uuid, 100);
    }

    /** Restores a snapshot into an online player. */
    private boolean targetAvailable(CommandSender actor, Player target) {
        if (target.hasMetadata("sourcegames:active-session")) {
            plugin.languages().send(actor, "messages.player-in-game");
            return false;
        }
        return true;
    }

    public void restore(CommandSender actor, long snapshotId, Player target) {
        if (!plugin.permissions().require(actor, Permissions.PLAYER_SNAPSHOTS)
                || !targetAvailable(actor, target)) {
            return;
        }
        if (!target.isOnline()) {
            plugin.languages().send(actor, "messages.player-offline");
            return;
        }
        repository.existsUnrestored(snapshotId).whenComplete((exists, existsError) -> plugin.sync(() -> {
            if (existsError != null) {
                plugin.languages().send(actor, "messages.internal-error");
                return;
            }
            if (!Boolean.TRUE.equals(exists)) {
                plugin.languages().send(actor, "player.snapshots.already-restored");
                return;
            }
            if (!target.isOnline()) {
                plugin.languages().send(actor, "messages.player-offline");
                return;
            }
            if (!targetAvailable(actor, target)
                    || !plugin.permissions().require(actor, Permissions.PLAYER_SNAPSHOTS)) {
                return;
            }
            // Never consume the one-shot snapshot until the current inventory has been
            // durably captured as a rollback point.
            capture(target, "PRE_RESTORE", actor.getName(), 1).whenComplete((backupId, backupError) ->
                    plugin.sync(() -> {
                        if (backupError != null || backupId == null || backupId <= 0L) {
                            plugin.languages().send(actor, "messages.internal-error");
                            return;
                        }
                        if (!target.isOnline()) {
                            plugin.languages().send(actor, "messages.player-offline");
                            return;
                        }
                        if (!targetAvailable(actor, target)
                                || !plugin.permissions().require(actor, Permissions.PLAYER_SNAPSHOTS)) {
                            return;
                        }
                        repository.claim(snapshotId).whenComplete((claimed, claimError) -> plugin.sync(() -> {
                            if (claimError != null) {
                                plugin.languages().send(actor, "messages.internal-error");
                                return;
                            }
                            if (claimed.isEmpty()) {
                                plugin.languages().send(actor, "player.snapshots.already-restored");
                                return;
                            }
                            SnapshotRepository.Claimed data = claimed.get();
                            if (!target.isOnline() || !target.getUniqueId().equals(data.uuid())) {
                                releaseClaim(snapshotId);
                                plugin.languages().send(actor, "messages.player-offline");
                                return;
                            }
                            if (!targetAvailable(actor, target)
                                    || !plugin.permissions().require(actor, Permissions.PLAYER_SNAPSHOTS)) {
                                releaseClaim(snapshotId);
                                return;
                            }
                            final ItemStack[] restored;
                            try {
                                restored = ItemStackCodec.deserialize(data.data());
                            } catch (RuntimeException ex) {
                                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                                        "Snapshot #" + snapshotId + " contains invalid inventory data.", ex);
                                releaseClaim(snapshotId);
                                plugin.languages().send(actor, "messages.internal-error");
                                return;
                            }
                            try {
                                target.getInventory().setContents(restored);
                            } catch (RuntimeException ex) {
                                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                                        "Could not apply snapshot #" + snapshotId + " to " + target.getUniqueId()
                                                + "; a pre-restore backup #" + backupId + " was saved.", ex);
                                releaseClaim(snapshotId);
                                plugin.languages().send(actor, "messages.internal-error");
                                return;
                            }
                            plugin.languages().send(actor, "player.snapshots.restored",
                                    Placeholders.of("player", target.getName()));
                            plugin.audit().ifPresent(a -> a.log(actor, "player.snapshot.restore", target.getUniqueId(),
                                    "snapshot " + snapshotId + "; rollback #" + backupId));
                        }));
                    }));
        }));
    }
}
