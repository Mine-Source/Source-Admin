package com.sourceadmin.modules.player;

import com.sourceadmin.SourceAdmin;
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
        return ItemStack.serializeItemsAsBytes(safe);
    }

    /** Captures the player's complete inventory. Call on the main thread. */
    public CompletableFuture<Long> capture(Player target, String kind, String createdBy) {
        byte[] data = serialize(target.getInventory().getContents());
        int keep = plugin.configuration().get("tools.yml").getInt("snapshots.keep", 20);
        return repository.insert(target.getUniqueId(), kind, createdBy, data, keep);
    }

    public CompletableFuture<List<SnapshotRepository.Snapshot>> list(UUID uuid) {
        return repository.list(uuid, 100);
    }

    /** Restores a snapshot into an online player. */
    public void restore(CommandSender actor, long snapshotId, Player target) {
        if (!plugin.permissions().require(actor, Permissions.PLAYER_SNAPSHOTS)) {
            return;
        }
        repository.claim(snapshotId).whenComplete((claimed, error) -> plugin.sync(() -> {
            if (error != null) {
                plugin.languages().send(actor, "messages.internal-error");
                return;
            }
            Optional<SnapshotRepository.Claimed> data = claimed;
            if (data.isEmpty()) {
                plugin.languages().send(actor, "player.snapshots.already-restored");
                return;
            }
            if (!target.isOnline() || !target.getUniqueId().equals(data.get().uuid())) {
                plugin.languages().send(actor, "messages.player-offline");
                return;
            }
            ItemStack[] restored = ItemStack.deserializeItemsFromBytes(data.get().data());
            capture(target, "PRE_RESTORE", actor.getName());
            target.getInventory().setContents(restored);
            plugin.languages().send(actor, "player.snapshots.restored", Placeholders.of("player", target.getName()));
            plugin.audit().ifPresent(a -> a.log(actor, "player.snapshot.restore", target.getUniqueId(),
                    "snapshot " + snapshotId));
        }));
    }
}
