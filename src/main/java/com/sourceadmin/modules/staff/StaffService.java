package com.sourceadmin.modules.staff;

import com.sourceadmin.SourceAdmin;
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
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vanish, freeze, staff chat and staff mode. Staff mode keeps a copy of the staff member's state in memory
 * and in the database; the player's data is only cleared after the copy has been stored.
 */
public final class StaffService {

    public static final String[] TOOL_IDS = {"players", "freeze", "inspect", "vanish", "menu", "exit"};
    private static final int[] TOOL_SLOTS = {0, 1, 2, 4, 6, 8};

    private record ModeState(ItemStack[] contents, GameMode gameMode, Location location, boolean allowFlight) {
    }

    private final SourceAdmin plugin;
    private final StaffModeRepository repository;
    private final NamespacedKey toolKey;
    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();
    private final Set<UUID> frozen = ConcurrentHashMap.newKeySet();
    private final Set<UUID> staffChat = ConcurrentHashMap.newKeySet();
    private final Map<UUID, ModeState> inMode = new ConcurrentHashMap<>();
    private final Set<UUID> entering = ConcurrentHashMap.newKeySet();

    public StaffService(SourceAdmin plugin, StaffModeRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        this.toolKey = new NamespacedKey(plugin, "staff_tool");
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
        } else {
            vanished.remove(target.getUniqueId());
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
        plugin.languages().send(target, on ? "staff.msg.you-frozen" : "staff.msg.you-unfrozen");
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
                player.sendMessage(line);
            }
        }
        plugin.getServer().getConsoleSender().sendMessage(line);
    }

    // ------------------------------------------------------------------ staff mode

    public boolean inStaffMode(UUID uuid) {
        return inMode.containsKey(uuid);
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
        if (!plugin.permissions().require(player, Permissions.STAFF_MODE)) {
            return;
        }
        UUID id = player.getUniqueId();
        if (inMode.containsKey(id) || !entering.add(id)) {
            return;
        }
        ItemStack[] contents = new ItemStack[player.getInventory().getContents().length];
        ItemStack[] source = player.getInventory().getContents();
        for (int i = 0; i < source.length; i++) {
            contents[i] = source[i] == null ? null : source[i].clone();
        }
        Location location = player.getLocation().clone();
        ModeState state = new ModeState(contents, player.getGameMode(), location, player.getAllowFlight());
        StaffModeRepository.Saved saved = new StaffModeRepository.Saved(SnapshotService.serialize(contents),
                state.gameMode().name(), location.getWorld().getName(), location.getX(), location.getY(),
                location.getZ(), location.getYaw(), location.getPitch(), state.allowFlight());

        repository.save(id, saved).whenComplete((v, error) -> plugin.sync(() -> {
            entering.remove(id);
            if (error != null || !player.isOnline()) {
                plugin.languages().send(player, "messages.internal-error");
                return;
            }
            inMode.put(id, state);
            player.getInventory().clear();
            player.getInventory().setArmorContents(new ItemStack[4]);
            player.getInventory().setItemInOffHand(new ItemStack(org.bukkit.Material.AIR));
            for (int i = 0; i < TOOL_IDS.length; i++) {
                player.getInventory().setItem(TOOL_SLOTS[i], tool(player, TOOL_IDS[i]));
            }
            GameMode mode;
            try {
                mode = GameMode.valueOf(cfg().getString("staff-mode.gamemode", "CREATIVE").toUpperCase(java.util.Locale.ROOT));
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
        }));
    }

    /** Restores the saved state. Works on the main thread; used on exit, quit and shutdown. */
    public void exitStaffMode(Player player, boolean announce) {
        UUID id = player.getUniqueId();
        ModeState state = inMode.get(id);
        if (state == null) {
            return;
        }
        // Delete the recovery snapshot before restoring the inventory. If persistence fails,
        // keep staff mode active rather than risk restoring twice after a restart.
        try {
            repository.deleteBlocking(id);
        } catch (java.sql.SQLException ex) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Could not safely exit staff mode for " + id + "; recovery data was retained.", ex);
            plugin.languages().send(player, "messages.internal-error");
            return;
        }
        if (!inMode.remove(id, state)) {
            return;
        }
        restore(player, state.contents(), state.gameMode(), state.location(), state.allowFlight());
        if (vanished.contains(id)) {
            applyVanish(player, false);
        }
        if (announce) {
            plugin.languages().send(player, "staff.msg.mode-off");
            plugin.sounds().play(player, "success");
        }
        plugin.audit().ifPresent(a -> a.log(player, "staff.mode.exit", id, null));
    }

    private void restore(Player player, ItemStack[] contents, GameMode mode, Location location, boolean allowFlight) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setContents(contents);
        player.setGameMode(mode);
        player.setAllowFlight(allowFlight || mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR);
        if (!allowFlight && mode != GameMode.CREATIVE && mode != GameMode.SPECTATOR) {
            player.setFlying(false);
        }
        if (location != null && location.getWorld() != null) {
            player.teleport(location);
        }
    }

    /** After a crash or a failed quit handling: restores the persisted state of a joining player. */
    public void restoreFromDatabase(Player player) {
        UUID id = player.getUniqueId();
        if (inMode.containsKey(id)) {
            return;
        }
        repository.load(id).whenComplete((saved, error) -> plugin.sync(() -> {
            if (error != null || saved.isEmpty() || !player.isOnline() || inMode.containsKey(id)) {
                return;
            }
            StaffModeRepository.Saved data = saved.get();
            ItemStack[] contents = ItemStack.deserializeItemsFromBytes(data.data());
            World world = plugin.getServer().getWorld(data.world());
            Location location = world == null ? null
                    : new Location(world, data.x(), data.y(), data.z(), data.yaw(), data.pitch());
            GameMode mode;
            try {
                mode = GameMode.valueOf(data.gamemode());
            } catch (IllegalArgumentException ex) {
                mode = GameMode.SURVIVAL;
            }
            restore(player, contents, mode, location, data.allowFlight());
            repository.delete(id);
            plugin.languages().send(player, "staff.msg.mode-recovered");
            plugin.audit().ifPresent(a -> a.log(player, "staff.mode.recover", id, null));
        }));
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
        frozen.remove(uuid);
        staffChat.remove(uuid);
        vanished.remove(uuid);
        entering.remove(uuid);
    }

    public Set<UUID> vanishedPlayers() {
        return Set.copyOf(vanished);
    }
}
