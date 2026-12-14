package com.sourceadmin.modules.staff;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.ItemStackCodec;
import com.sourceadmin.utilities.PlatformText;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.modules.player.SnapshotService;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.TextUtil;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Vanish, freeze, staff chat and staff mode. Staff mode keeps a copy of the staff member's state in memory
 * and in the database; the player's data is only cleared after the copy has been stored.
 */
public final class StaffService {

    /** Optional Bukkit metadata contract for visual plugins that must respect staff vanish. */
    /** Persistent-data key for other plugins that need to respect staff vanish. */
    public static final String VANISH_METADATA_KEY = "sourceadmin:vanished";

    public static final String[] TOOL_IDS = {"players", "freeze", "inspect", "vanish", "menu", "exit"};
    private static final int[] TOOL_SLOTS = {0, 1, 2, 4, 6, 8};

    private record ModeState(ItemStack[] contents, ItemStack[] armor, ItemStack[] extra,
                              GameMode gameMode, Location location, boolean allowFlight,
                              boolean flying, boolean vanishedBefore) {
    }

    private final SourceAdmin plugin;
    private final StaffModeRepository repository;
    private final NamespacedKey toolKey;
    private final NamespacedKey vanishKey;
    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();
    private final Set<UUID> frozen = ConcurrentHashMap.newKeySet();
    private final Set<UUID> staffChat = ConcurrentHashMap.newKeySet();
    private final Map<UUID, ModeState> inMode = new ConcurrentHashMap<>();
    private final Set<UUID> entering = ConcurrentHashMap.newKeySet();
    private final Map<UUID, CompletableFuture<Void>> pendingEntrySaves = new ConcurrentHashMap<>();
    private final Set<UUID> recovering = ConcurrentHashMap.newKeySet();
    private volatile boolean stopping;

    public StaffService(SourceAdmin plugin, StaffModeRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        this.toolKey = new NamespacedKey(plugin, "staff_tool");
        this.vanishKey = new NamespacedKey(plugin, "vanished");
    }

    private FileConfiguration cfg() {
        return plugin.configuration().get("staff.yml");
    }

    // ------------------------------------------------------------------ vanish

    public boolean isVanished(UUID uuid) {
        return vanished.contains(uuid);
    }

    public boolean canSee(Player viewer, Player other) {
        return !vanished.contains(other.getUniqueId()) || viewer.getUniqueId().equals(other.getUniqueId())
                || viewer.hasPermission(Permissions.STAFF_VANISH_SEE);
    }

    public boolean hideJoinQuitMessages() {
        return cfg().getBoolean("vanish.hide-join-quit-messages", true);
    }

    private void applyVanish(Player target, boolean on) {
        if (on) {
            vanished.add(target.getUniqueId());
            target.getPersistentDataContainer().set(vanishKey, PersistentDataType.BYTE, (byte) 1);
        } else {
            vanished.remove(target.getUniqueId());
            target.getPersistentDataContainer().remove(vanishKey);
        }
        for (Player other : plugin.getServer().getOnlinePlayers()) {
            if (other.getUniqueId().equals(target.getUniqueId())) {
                continue;
            }
            if (on && !other.hasPermission(Permissions.STAFF_VANISH_SEE)) {
                other.hidePlayer(plugin, target);
            } else {
                other.showPlayer(plugin, target);
            }
        }
        target.setSleepingIgnored(on);
    }

    public void toggleVanish(CommandSender actor, Player target) {
        if (!plugin.permissions().require(actor, Permissions.STAFF_VANISH)) {
            return;
        }
        boolean on = !vanished.contains(target.getUniqueId());
        applyVanish(target, on);
        Placeholders ph = Placeholders.of("player", target.getName());
        plugin.languages().send(actor, on ? "staff.msg.vanish-on" : "staff.msg.vanish-off", ph);
        if (!actor.equals(target)) {
            plugin.languages().send(target, on ? "staff.msg.vanish-on" : "staff.msg.vanish-off", ph);
        }
        plugin.audit().ifPresent(a -> a.log(actor, "staff.vanish", target.getUniqueId(), String.valueOf(on)));
    }

    /** Hides vanished players from a player who just joined. */
    public void hideVanishedFrom(Player joiner) {
        // A forced server restart may bypass shutdown cleanup. Never carry a stale marker
        // into a new session when this player is not currently vanished.
        if (!vanished.contains(joiner.getUniqueId())) {
            joiner.getPersistentDataContainer().remove(vanishKey);
        }
        if (joiner.hasPermission(Permissions.STAFF_VANISH_SEE)) {
            return;
        }
        for (UUID id : vanished) {
            Player v = plugin.getServer().getPlayer(id);
            if (v != null) {
                joiner.hidePlayer(plugin, v);
            }
        }
    }

    // ------------------------------------------------------------------ freeze

    public boolean isFrozen(UUID uuid) {
        return frozen.contains(uuid);
    }

    public void toggleFreeze(CommandSender actor, Player target) {
        if (!plugin.permissions().require(actor, Permissions.STAFF_FREEZE)) {
            return;
        }
        if (target.hasPermission(Permissions.PUNISH_EXEMPT) && !frozen.contains(target.getUniqueId())) {
            plugin.languages().send(actor, "punish.msg.exempt", Placeholders.of("player", target.getName()));
            return;
        }
        boolean on = frozen.add(target.getUniqueId());
        if (!on) {
            frozen.remove(target.getUniqueId());
        }
        plugin.languages().send(actor, on ? "staff.msg.frozen" : "staff.msg.unfrozen",
                Placeholders.of("player", target.getName()));
        if (!actor.equals(target)) {
            plugin.languages().send(target, on ? "staff.msg.you-frozen" : "staff.msg.you-unfrozen");
        }
        plugin.audit().ifPresent(a -> a.log(actor, "staff.freeze", target.getUniqueId(), String.valueOf(on)));
    }

    // ------------------------------------------------------------------ staff chat

    public boolean inStaffChat(UUID uuid) {
        return staffChat.contains(uuid);
    }

    public void toggleStaffChat(Player player) {
        if (!plugin.permissions().require(player, Permissions.STAFF_CHAT)) {
            return;
        }
        boolean on = staffChat.add(player.getUniqueId());
        if (!on) {
            staffChat.remove(player.getUniqueId());
        }
        plugin.languages().send(player, on ? "staff.msg.chat-on" : "staff.msg.chat-off");
    }

    public void sendStaffChat(Player sender, String message) {
        if (!plugin.permissions().require(sender, Permissions.STAFF_CHAT)) {
            return;
        }
        String format = cfg().getString("staff-chat.format", "{player}: {message}");
        net.kyori.adventure.text.Component line = TextUtil.deserialize(Placeholders.of(
                "player", sender.getName(), "message", message).apply(TextUtil.legacyToMiniMessage(format)));
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.hasPermission(Permissions.STAFF_CHAT)) {
                PlatformText.send(player, line);
            }
        }
        // Staff chat is restricted to staff-permission holders and the trusted server console.
        // Never forward private staff conversations to an external webhook.
        PlatformText.send(plugin.getServer().getConsoleSender(), line);
    }

    // ------------------------------------------------------------------ staff mode

    public boolean inStaffMode(UUID uuid) {
        return inMode.containsKey(uuid);
    }

    public boolean isRecovering(UUID uuid) {
        return recovering.contains(uuid);
    }

    /** Locks gameplay while a staff-mode snapshot is being saved or restored. */
    public boolean isTransitioning(UUID uuid) {
        return entering.contains(uuid) || recovering.contains(uuid);
    }

    public boolean isTool(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(toolKey, PersistentDataType.STRING);
    }

    public Optional<String> toolId(ItemStack item) {
        if (!isTool(item)) {
            return Optional.empty();
        }
        return Optional.ofNullable(item.getItemMeta().getPersistentDataContainer().get(toolKey, PersistentDataType.STRING));
    }

    private ItemStack tool(Player player, String id) {
        ItemStack item = plugin.icons().build(player, "staff-tool-" + id, Placeholders.EMPTY);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(toolKey, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    public void toggleStaffMode(Player player) {
        if (inMode.containsKey(player.getUniqueId())) {
            exitStaffMode(player, true);
        } else {
            enterStaffMode(player);
        }
    }

    public void enterStaffMode(Player player) {
        if (stopping || !plugin.permissions().require(player, Permissions.STAFF_MODE)) {
            return;
        }
        UUID id = player.getUniqueId();
        if (recovering.contains(id)) {
            plugin.languages().send(player, "messages.internal-error");
            return;
        }
        if (inMode.containsKey(id) || !entering.add(id)) {
            return;
        }
        ItemStack[] contents = cloneItems(player.getInventory().getStorageContents());
        ItemStack[] armor = cloneItems(player.getInventory().getArmorContents());
        ItemStack[] extra = cloneItems(player.getInventory().getExtraContents());
        Location location = player.getLocation().clone();
        ModeState state = new ModeState(contents, armor, extra, player.getGameMode(), location,
                player.getAllowFlight(), player.isFlying(), vanished.contains(id));
        StaffModeRepository.Saved saved = new StaffModeRepository.Saved(
                SnapshotService.serialize(contents), SnapshotService.serialize(armor), SnapshotService.serialize(extra),
                state.gameMode().name(), location.getWorld().getName(), location.getX(), location.getY(),
                location.getZ(), location.getYaw(), location.getPitch(), state.allowFlight(),
                state.flying(), state.vanishedBefore());

        CompletableFuture<Void> pendingSave = repository.save(id, saved);
        pendingEntrySaves.put(id, pendingSave);
        pendingSave.whenComplete((v, error) -> plugin.sync(() -> {
            // A quit or plugin shutdown takes ownership of the pending save and chains its
            // cleanup after the write. Do not enter staff mode or leave a stale recovery row.
            if (!pendingEntrySaves.remove(id, pendingSave)) {
                return;
            }
            if (stopping || !entering.remove(id)) {
                if (error == null) {
                    deleteRecoverySnapshot(id);
                }
                return;
            }
            if (error != null) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Could not persist staff-mode recovery state for " + id, error);
                if (player.isOnline()) {
                    plugin.languages().send(player, "messages.internal-error");
                }
                return;
            }
            if (!player.isOnline()) {
                deleteRecoverySnapshot(id);
                return;
            }
            inMode.put(id, state);
            try {
                player.getInventory().clear();
                player.getInventory().setArmorContents(new ItemStack[player.getInventory().getArmorContents().length]);
                player.getInventory().setExtraContents(new ItemStack[player.getInventory().getExtraContents().length]);
                for (int i = 0; i < TOOL_IDS.length; i++) {
                    player.getInventory().setItem(TOOL_SLOTS[i], tool(player, TOOL_IDS[i]));
                }
                GameMode mode;
                try {
                    mode = GameMode.valueOf(cfg().getString("staff-mode.gamemode", "CREATIVE")
                            .toUpperCase(java.util.Locale.ROOT));
                } catch (IllegalArgumentException ex) {
                    mode = GameMode.CREATIVE;
                }
                player.setGameMode(mode);
                if (cfg().getBoolean("staff-mode.fly", true)) {
                    player.setAllowFlight(true);
                }
                if (cfg().getBoolean("staff-mode.vanish", true) && !vanished.contains(id)) {
                    applyVanish(player, true);
                }
                plugin.languages().send(player, "staff.msg.mode-on");
                plugin.sounds().play(player, "success");
                plugin.audit().ifPresent(a -> a.log(player, "staff.mode.enter", id, null));
            } catch (RuntimeException ex) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Could not complete staff-mode setup for " + id + "; restoring the original state.", ex);
                exitStaffMode(player, false);
                if (player.isOnline()) {
                    plugin.languages().send(player, "messages.internal-error");
                }
            }
        }));
    }

    /**
     * Restores the saved state, then deletes its durable snapshot asynchronously.
     * The player remains locked until deletion succeeds, so no gameplay can be lost if the
     * database is slow or the delete fails.
     */
    public void exitStaffMode(Player player, boolean announce) {
        UUID id = player.getUniqueId();
        ModeState state = inMode.remove(id);
        if (state == null) {
            return;
        }
        if (!recovering.add(id)) {
            inMode.putIfAbsent(id, state);
            return;
        }
        try {
            restore(player, state.contents(), state.armor(), state.extra(), state.gameMode(), state.location(),
                    state.allowFlight(), state.flying());
        } catch (RuntimeException ex) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Staff-mode state restore failed for " + id + "; disconnecting while preserving recovery data.", ex);
            if (player.isOnline()) {
                player.kickPlayer(PlatformText.legacy(plugin.languages().component(player, "messages.internal-error")));
            }
            return;
        }

        repository.delete(id).whenComplete((deleted, error) -> plugin.sync(() -> {
            if (error != null || !Boolean.TRUE.equals(deleted)) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Could not clear staff-mode recovery data for " + id + "; disconnecting for safe retry.",
                        error == null ? new IllegalStateException("Recovery row was not deleted") : error);
                if (player.isOnline()) {
                    player.kickPlayer(PlatformText.legacy(plugin.languages().component(player, "messages.internal-error")));
                }
                return;
            }
            recovering.remove(id);
            if (player.isOnline()) {
                if (state.vanishedBefore() && !vanished.contains(id)) {
                    applyVanish(player, true);
                } else if (!state.vanishedBefore() && vanished.contains(id)) {
                    applyVanish(player, false);
                }
                if (announce) {
                    plugin.languages().send(player, "staff.msg.mode-off");
                    plugin.sounds().play(player, "success");
                }
            }
            plugin.audit().ifPresent(a -> a.log(player, "staff.mode.exit", id, null));
        }));
    }

    private static ItemStack[] cloneItems(ItemStack[] source) {
        ItemStack[] copy = new ItemStack[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = source[i] == null ? null : source[i].clone();
        }
        return copy;
    }

    static ItemStack[] copySection(ItemStack[] source, int offset, int length) {
        ItemStack[] section = new ItemStack[length];
        if (source == null || offset >= source.length || length <= 0) {
            return section;
        }
        int available = Math.min(length, source.length - Math.max(0, offset));
        for (int i = 0; i < available; i++) {
            ItemStack item = source[Math.max(0, offset) + i];
            section[i] = item == null ? null : item.clone();
        }
        return section;
    }

    private static ItemStack[] normalizeItems(ItemStack[] source, int expectedLength) {
        return copySection(source, 0, expectedLength);
    }

    private void restore(Player player, ItemStack[] contents, ItemStack[] armor, ItemStack[] extra,
                         GameMode mode, Location location, boolean allowFlight, boolean flying) {
        player.getInventory().clear();
        player.getInventory().setStorageContents(contents);
        player.getInventory().setArmorContents(armor);
        player.getInventory().setExtraContents(extra);
        player.setGameMode(mode);
        player.setAllowFlight(allowFlight || mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR);
        player.setFlying(flying && player.getAllowFlight());
        if (location != null && location.getWorld() != null) {
            player.teleport(location);
        }
    }

    /** Recovers an interrupted staff session before the player can move or interact. */
    public void restoreFromDatabase(Player player) {
        UUID id = player.getUniqueId();
        if (stopping || inMode.containsKey(id) || !recovering.add(id)) {
            return;
        }
        repository.load(id).whenComplete((saved, error) -> plugin.sync(() -> {
            if (stopping) {
                recovering.remove(id);
                return;
            }
            if (error != null) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Could not load staff-mode recovery data for " + id, error);
                if (player.isOnline()) {
                    player.kickPlayer(PlatformText.legacy(plugin.languages().component(player, "messages.internal-error")));
                }
                return;
            }
            if (saved == null || saved.isEmpty() || !player.isOnline() || inMode.containsKey(id)) {
                recovering.remove(id);
                return;
            }

            StaffModeRepository.Saved data = saved.get();
            final ItemStack[] contents;
            final ItemStack[] armor;
            final ItemStack[] extra;
            try {
                ItemStack[] legacy = ItemStackCodec.deserialize(data.data());
                int storageSize = player.getInventory().getStorageContents().length;
                int armorSize = player.getInventory().getArmorContents().length;
                int extraSize = player.getInventory().getExtraContents().length;
                contents = copySection(legacy, 0, storageSize);

                // Before schema v5, getContents() was serialized as one array. Depending on
                // the Bukkit implementation that array can include armor and extra slots.
                // Extract those trailing slots when the new dedicated blobs are absent.
                ItemStack[] legacyArmor = copySection(legacy, storageSize, armorSize);
                ItemStack[] legacyExtra = copySection(legacy, storageSize + armorSize, extraSize);
                armor = data.armorData() == null
                        ? legacyArmor
                        : normalizeItems(ItemStackCodec.deserialize(data.armorData()), armorSize);
                extra = data.extraData() == null
                        ? legacyExtra
                        : normalizeItems(ItemStackCodec.deserialize(data.extraData()), extraSize);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Staff-mode recovery data is invalid for " + id, ex);
                player.kickPlayer(PlatformText.legacy(plugin.languages().component(player, "messages.internal-error")));
                return;
            }
            String worldName = data.world();
            World world = worldName == null || worldName.isBlank() ? null : plugin.getServer().getWorld(worldName);
            boolean validLocation = world != null
                    && Double.isFinite(data.x()) && Double.isFinite(data.y()) && Double.isFinite(data.z())
                    && Float.isFinite(data.yaw()) && Float.isFinite(data.pitch());
            Location location = validLocation
                    ? new Location(world, data.x(), data.y(), data.z(), data.yaw(), data.pitch())
                    : null;
            if (worldName != null && !worldName.isBlank() && !validLocation) {
                plugin.getLogger().warning("Staff-mode recovery for " + id
                        + " has an unavailable or invalid location; inventory and player state will still be restored.");
            }
            GameMode mode;
            try {
                mode = GameMode.valueOf(data.gamemode());
            } catch (RuntimeException ex) {
                mode = GameMode.SURVIVAL;
            }
            try {
                restore(player, contents, armor, extra, mode, location, data.allowFlight(), data.flying());
            } catch (RuntimeException ex) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Could not restore staff-mode state for " + id, ex);
                player.kickPlayer(PlatformText.legacy(plugin.languages().component(player, "messages.internal-error")));
                return;
            }

            repository.delete(id).whenComplete((deleted, deleteError) -> plugin.sync(() -> {
                if (deleteError != null || !Boolean.TRUE.equals(deleted)) {
                    plugin.getLogger().log(java.util.logging.Level.SEVERE,
                            "Could not finish staff-mode recovery for " + id + "; disconnecting for safe retry.",
                            deleteError == null ? new IllegalStateException("Recovery row was not deleted") : deleteError);
                    if (player.isOnline()) {
                        player.kickPlayer(PlatformText.legacy(plugin.languages().component(player, "messages.internal-error")));
                    }
                    return;
                }
                recovering.remove(id);
                if (!player.isOnline()) {
                    return;
                }
                if (data.vanishedBefore()) {
                    applyVanish(player, true);
                }
                plugin.languages().send(player, "staff.msg.mode-recovered");
                plugin.audit().ifPresent(a -> a.log(player, "staff.mode.recover", id, null));
            }));
        }));
    }

    private void deleteRecoverySnapshot(UUID uuid) {
        repository.delete(uuid).whenComplete((deleted, error) -> {
            if (error != null || !Boolean.TRUE.equals(deleted)) {
                plugin.getLogger().log(java.util.logging.Level.WARNING,
                        "Could not remove an unused staff-mode recovery snapshot for " + uuid,
                        error == null ? new IllegalStateException("Recovery row was not deleted") : error);
            }
        });
    }

    /**
     * Cancels an entry that never reached staff mode. The database executor serializes the
     * save and delete, so cleanup runs only after a successful save and never deletes an older
     * recovery row when the attempted save failed.
     */
    private void cancelPendingEntry(UUID uuid) {
        entering.remove(uuid);
        CompletableFuture<Void> pendingSave = pendingEntrySaves.remove(uuid);
        if (pendingSave != null) {
            deleteAfterSuccessfulSave(pendingSave, () -> repository.delete(uuid))
                    .whenComplete((deleted, error) -> {
                        if (error != null || !Boolean.TRUE.equals(deleted)) {
                            plugin.getLogger().log(java.util.logging.Level.WARNING,
                                    "Could not clean up cancelled staff-mode entry for " + uuid,
                                    error == null ? new IllegalStateException("Recovery row was not deleted") : error);
                        }
                    });
        }
    }

    static CompletableFuture<Boolean> deleteAfterSuccessfulSave(
            CompletableFuture<Void> save, Supplier<CompletableFuture<Boolean>> delete) {
        return save.thenCompose(ignored -> delete.get());
    }

    public void shutdown() {
        stopping = true;
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            player.getPersistentDataContainer().remove(vanishKey);
        }
        for (UUID uuid : Set.copyOf(pendingEntrySaves.keySet())) {
            cancelPendingEntry(uuid);
        }
        entering.clear();
        recovering.clear();
        exitAll();
    }

    public void exitAll() {
        for (UUID id : java.util.List.copyOf(inMode.keySet())) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) {
                exitStaffMode(player, false);
            }
        }
    }

    public void forget(UUID uuid) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (player != null) {
            player.getPersistentDataContainer().remove(vanishKey);
        }
        frozen.remove(uuid);
        staffChat.remove(uuid);
        vanished.remove(uuid);
        cancelPendingEntry(uuid);
        recovering.remove(uuid);
    }

    public Set<UUID> vanishedPlayers() {
        return Set.copyOf(vanished);
    }
}
