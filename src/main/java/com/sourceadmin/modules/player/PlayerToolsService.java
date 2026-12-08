package com.sourceadmin.modules.player;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Player management and advanced tools. Every method must be called on the main thread and
 * validates the actor's permission at execution time. Commands and menus both use this service.
 */
public final class PlayerToolsService {

    private static final List<PotionEffectType> NEGATIVE_EFFECTS = List.of(
            PotionEffectType.POISON, PotionEffectType.WITHER, PotionEffectType.BLINDNESS,
            PotionEffectType.NAUSEA, PotionEffectType.SLOWNESS, PotionEffectType.WEAKNESS,
            PotionEffectType.HUNGER, PotionEffectType.MINING_FATIGUE, PotionEffectType.LEVITATION,
            PotionEffectType.DARKNESS);

    private final SourceAdmin plugin;
    private final SnapshotService snapshots;
    private final Set<UUID> god = ConcurrentHashMap.newKeySet();

    public PlayerToolsService(SourceAdmin plugin, SnapshotService snapshots) {
        this.plugin = plugin;
        this.snapshots = snapshots;
    }

    private FileConfiguration cfg() {
        return plugin.configuration().get("tools.yml");
    }

    private boolean allowed(CommandSender actor, String permission) {
        return plugin.permissions().require(actor, permission);
    }

    /** SourceGames owns a participant's snapshot until the match restores it. Avoid edits that would be overwritten. */
    private boolean targetAvailable(CommandSender actor, Player target) {
        if (target.hasMetadata("sourcegames:active-session")) {
            plugin.languages().send(actor, "messages.player-in-game");
            return false;
        }
        return true;
    }

    private boolean allowedTarget(CommandSender actor, String permission, Player target) {
        return allowed(actor, permission) && targetAvailable(actor, target);
    }

    private void done(CommandSender actor, String action, Player target, String details) {
        plugin.languages().send(actor, "player.msg." + action, Placeholders.of("player", target.getName()));
        if (actor instanceof Player player) {
            plugin.sounds().play(player, "success");
        }
        plugin.audit().ifPresent(audit -> audit.log(actor, "player." + action, target.getUniqueId(), details));
    }

    public void forget(UUID uuid) {
        god.remove(uuid);
    }

    // ------------------------------------------------------------------ vital stats

    public void heal(CommandSender actor, Player target) {
        if (!allowedTarget(actor, Permissions.PLAYER_HEAL, target)) {
            return;
        }
        AttributeInstance maxHealth = target.getAttribute(Attribute.MAX_HEALTH);
        target.setHealth(maxHealth == null ? 20.0 : maxHealth.getValue());
        target.setFoodLevel(20);
        target.setSaturation(20f);
        target.setFireTicks(0);
        for (PotionEffectType type : NEGATIVE_EFFECTS) {
            target.removePotionEffect(type);
        }
        target.setArrowsInBody(0);
        done(actor, "heal", target, null);
    }

    public void feed(CommandSender actor, Player target) {
        if (!allowedTarget(actor, Permissions.PLAYER_FEED, target)) {
            return;
        }
        target.setFoodLevel(20);
        target.setSaturation(20f);
        done(actor, "feed", target, null);
    }

    public void kill(CommandSender actor, Player target) {
        if (!allowedTarget(actor, Permissions.PLAYER_KILL, target)) {
            return;
        }
        target.setHealth(0.0);
        done(actor, "kill", target, null);
    }

    public void clearInventory(CommandSender actor, Player target) {
        if (!allowedTarget(actor, Permissions.PLAYER_CLEAR, target)) {
            return;
        }
        snapshots.capture(target, "CLEAR", actor.getName()).whenComplete((snapshotId, error) -> plugin.sync(() -> {
            if (error != null || snapshotId == null || snapshotId <= 0L) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Inventory clear aborted because its recovery snapshot could not be stored for "
                                + target.getUniqueId(), error);
                plugin.languages().send(actor, "messages.internal-error");
                return;
            }
            if (!target.isOnline()) {
                plugin.languages().send(actor, "messages.player-offline");
                return;
            }
            if (!allowedTarget(actor, Permissions.PLAYER_CLEAR, target)) {
                return;
            }
            target.getInventory().clear();
            target.getInventory().setArmorContents(new ItemStack[4]);
            target.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
            done(actor, "clear", target, "snapshot #" + snapshotId);
        }));
    }

    public void setGameMode(CommandSender actor, Player target, GameMode mode) {
        if (!allowedTarget(actor, Permissions.PLAYER_GAMEMODE, target)) {
            return;
        }
        target.setGameMode(mode);
        plugin.languages().send(actor, "player.msg.gamemode", Placeholders.of("player", target.getName(),
                "mode", mode.name()));
        plugin.audit().ifPresent(audit -> audit.log(actor, "player.gamemode", target.getUniqueId(), mode.name()));
    }

    public void cycleGameMode(CommandSender actor, Player target) {
        GameMode[] modes = {GameMode.SURVIVAL, GameMode.CREATIVE, GameMode.ADVENTURE, GameMode.SPECTATOR};
        int next = 0;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == target.getGameMode()) {
                next = (i + 1) % modes.length;
            }
        }
        setGameMode(actor, target, modes[next]);
    }

    public void toggleFly(CommandSender actor, Player target) {
        if (!allowedTarget(actor, Permissions.PLAYER_FLY, target)) {
            return;
        }
        boolean enable = !target.getAllowFlight();
        target.setAllowFlight(enable);
        if (!enable) {
            target.setFlying(false);
        }
        plugin.languages().send(actor, enable ? "player.msg.fly-on" : "player.msg.fly-off",
                Placeholders.of("player", target.getName()));
        plugin.audit().ifPresent(audit -> audit.log(actor, "player.fly", target.getUniqueId(), String.valueOf(enable)));
    }

    public void toggleGod(CommandSender actor, Player target) {
        if (!allowedTarget(actor, Permissions.PLAYER_GOD, target)) {
            return;
        }
        boolean enable = god.add(target.getUniqueId());
        if (!enable) {
            god.remove(target.getUniqueId());
        }
        plugin.languages().send(actor, enable ? "player.msg.god-on" : "player.msg.god-off",
                Placeholders.of("player", target.getName()));
        plugin.audit().ifPresent(audit -> audit.log(actor, "player.god", target.getUniqueId(), String.valueOf(enable)));
    }

    public boolean isGod(UUID uuid) {
        return god.contains(uuid);
    }

    // ------------------------------------------------------------------ speed, health, attributes

    public int walkLevel(Player target) {
        return Math.round(target.getWalkSpeed() * 10f);
    }

    public int flyLevel(Player target) {
        return Math.round(target.getFlySpeed() * 10f);
    }

    public void adjustWalkSpeed(CommandSender actor, Player target, int delta) {
        if (!allowedTarget(actor, Permissions.PLAYER_SPEED, target)) {
            return;
        }
        int max = Math.max(1, Math.min(10, cfg().getInt("limits.walk-speed-max-level", 5)));
        int level = Math.max(1, Math.min(max, walkLevel(target) + delta));
        target.setWalkSpeed(level / 10f);
        done(actor, "speed", target, "walk " + level);
    }

    public void adjustFlySpeed(CommandSender actor, Player target, int delta) {
        if (!allowedTarget(actor, Permissions.PLAYER_SPEED, target)) {
            return;
        }
        int max = Math.max(1, Math.min(10, cfg().getInt("limits.fly-speed-max-level", 5)));
        int level = Math.max(1, Math.min(max, flyLevel(target) + delta));
        target.setFlySpeed(level / 10f);
        done(actor, "speed", target, "fly " + level);
    }

    public void resetSpeeds(CommandSender actor, Player target) {
        if (!allowedTarget(actor, Permissions.PLAYER_SPEED, target)) {
            return;
        }
        target.setWalkSpeed(0.2f);
        target.setFlySpeed(0.1f);
        done(actor, "speed-reset", target, null);
    }

    public double attributeValue(Player target, Attribute attribute) {
        AttributeInstance instance = target.getAttribute(attribute);
        return instance == null ? 0.0 : instance.getBaseValue();
    }

    private void adjustAttribute(CommandSender actor, Player target, Attribute attribute, double delta,
                                 double min, double max, String action) {
        AttributeInstance instance = target.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        double value = Math.max(min, Math.min(max, instance.getBaseValue() + delta));
        instance.setBaseValue(value);
        if (attribute == Attribute.MAX_HEALTH && target.getHealth() > value) {
            target.setHealth(value);
        }
        done(actor, action, target, String.format(Locale.ROOT, "%.2f", value));
    }

    private void resetAttribute(CommandSender actor, Player target, Attribute attribute, String action) {
        AttributeInstance instance = target.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        instance.setBaseValue(instance.getDefaultValue());
        if (attribute == Attribute.MAX_HEALTH && target.getHealth() > instance.getValue()) {
            target.setHealth(instance.getValue());
        }
        done(actor, action + "-reset", target, null);
    }

    public void adjustMaxHealth(CommandSender actor, Player target, int direction) {
        if (!allowedTarget(actor, Permissions.PLAYER_HEALTH, target)) {
            return;
        }
        double step = cfg().getDouble("limits.max-health.step", 2.0);
        adjustAttribute(actor, target, Attribute.MAX_HEALTH, direction * step,
                cfg().getDouble("limits.max-health.min", 2.0), cfg().getDouble("limits.max-health.max", 40.0),
                "maxhealth");
    }

    public void resetMaxHealth(CommandSender actor, Player target) {
        if (allowedTarget(actor, Permissions.PLAYER_HEALTH, target)) {
            resetAttribute(actor, target, Attribute.MAX_HEALTH, "maxhealth");
        }
    }

    public boolean attackDamageEnabled() {
        return cfg().getBoolean("limits.attack-damage.enabled", false);
    }

    public void adjustAttackDamage(CommandSender actor, Player target, int direction) {
        if (!allowedTarget(actor, Permissions.PLAYER_ATTACK, target)) {
            return;
        }
        if (!attackDamageEnabled()) {
            plugin.languages().send(actor, "player.msg.attack-disabled");
            return;
        }
        adjustAttribute(actor, target, Attribute.ATTACK_DAMAGE,
                direction * cfg().getDouble("limits.attack-damage.step", 1.0),
                cfg().getDouble("limits.attack-damage.min", 1.0), cfg().getDouble("limits.attack-damage.max", 20.0),
                "attack");
    }

    public void resetAttackDamage(CommandSender actor, Player target) {
        if (allowedTarget(actor, Permissions.PLAYER_ATTACK, target)) {
            resetAttribute(actor, target, Attribute.ATTACK_DAMAGE, "attack");
        }
    }

    public void adjustJump(CommandSender actor, Player target, int direction) {
        if (!allowedTarget(actor, Permissions.PLAYER_SPEED, target)) {
            return;
        }
        adjustAttribute(actor, target, Attribute.JUMP_STRENGTH,
                direction * cfg().getDouble("limits.jump-strength.step", 0.1),
                cfg().getDouble("limits.jump-strength.min", 0.2), cfg().getDouble("limits.jump-strength.max", 2.0),
                "jump");
    }

    public void resetJump(CommandSender actor, Player target) {
        if (allowedTarget(actor, Permissions.PLAYER_SPEED, target)) {
            resetAttribute(actor, target, Attribute.JUMP_STRENGTH, "jump");
        }
    }

    // ------------------------------------------------------------------ experience and effects

    public void addLevels(CommandSender actor, Player target, int levels) {
        if (!allowedTarget(actor, Permissions.PLAYER_XP, target)) {
            return;
        }
        target.setLevel(Math.max(0, target.getLevel() + levels));
        done(actor, "xp", target, "levels " + levels);
    }

    public void addPoints(CommandSender actor, Player target, int points) {
        if (!allowedTarget(actor, Permissions.PLAYER_XP, target)) {
            return;
        }
        target.giveExp(points);
        done(actor, "xp", target, "points " + points);
    }

    public void resetXp(CommandSender actor, Player target) {
        if (!allowedTarget(actor, Permissions.PLAYER_XP, target)) {
            return;
        }
        target.setTotalExperience(0);
        target.setLevel(0);
        target.setExp(0f);
        done(actor, "xp-reset", target, null);
    }

    public List<PotionEffectType> effectTypes() {
        List<PotionEffectType> types = new ArrayList<>(
                RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT).stream().toList());
        types.sort((a, b) -> a.getKey().getKey().compareTo(b.getKey().getKey()));
        return types;
    }

    /** Adds the effect with the configured default duration, or removes it if present. */
    public void toggleEffect(CommandSender actor, Player target, PotionEffectType type, int amplifier) {
        if (!allowedTarget(actor, Permissions.PLAYER_EFFECTS, target)) {
            return;
        }
        if (target.hasPotionEffect(type)) {
            target.removePotionEffect(type);
            done(actor, "effect-removed", target, type.getKey().getKey());
            return;
        }
        int maxAmp = Math.max(0, cfg().getInt("effects.max-amplifier", 4));
        int seconds = Math.min(cfg().getInt("effects.default-duration-seconds", 60),
                cfg().getInt("effects.max-duration-seconds", 3600));
        target.addPotionEffect(new PotionEffect(type, Math.max(1, seconds) * 20, Math.max(0, Math.min(maxAmp, amplifier))));
        done(actor, "effect-added", target, type.getKey().getKey());
    }

    public void clearEffects(CommandSender actor, Player target) {
        if (!allowedTarget(actor, Permissions.PLAYER_EFFECTS, target)) {
            return;
        }
        for (PotionEffect effect : new ArrayList<>(target.getActivePotionEffects())) {
            target.removePotionEffect(effect.getType());
        }
        done(actor, "effects-cleared", target, null);
    }

    // ------------------------------------------------------------------ teleports and locations

    private void teleport(CommandSender actor, Player who, Location destination, String action, Player involved) {
        Location safeDestination = destination.clone();
        who.teleportAsync(safeDestination).whenComplete((success, error) -> plugin.sync(() -> {
            if (error != null) {
                plugin.getLogger().log(java.util.logging.Level.WARNING,
                        "Administrative teleport failed for " + who.getUniqueId(), error);
            }
            if (error != null || !Boolean.TRUE.equals(success)) {
                plugin.languages().send(actor, "messages.internal-error");
                return;
            }
            plugin.languages().send(actor, "player.msg." + action,
                    Placeholders.of("player", involved.getName()));
            plugin.audit().ifPresent(audit -> audit.log(actor, "player." + action, involved.getUniqueId(), null));
        }));
    }

    public void teleportTo(Player actor, Player target) {
        if (allowed(actor, Permissions.PLAYER_TELEPORT)) {
            teleport(actor, actor, target.getLocation(), "teleport", target);
        }
    }

    public void teleportToLocation(Player actor, Location location, Player involvedLabel) {
        if (allowed(actor, Permissions.PLAYER_TELEPORT)) {
            teleport(actor, actor, location, "teleport", involvedLabel);
        }
    }

    public void bring(Player actor, Player target) {
        if (allowed(actor, Permissions.PLAYER_BRING)) {
            teleport(actor, target, actor.getLocation(), "bring", target);
        }
    }

    // ------------------------------------------------------------------ items

    public void giveSkull(Player actor, OfflinePlayer owner) {
        if (!allowed(actor, Permissions.PLAYER_SKULL)) {
            return;
        }
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        meta.setOwningPlayer(owner);
        skull.setItemMeta(meta);
        actor.getInventory().addItem(skull).values().forEach(
                leftover -> actor.getWorld().dropItemNaturally(actor.getLocation(), leftover));
        plugin.languages().send(actor, "player.msg.skull",
                Placeholders.of("player", owner.getName() == null ? owner.getUniqueId().toString() : owner.getName()));
        plugin.audit().ifPresent(audit -> audit.log(actor, "player.skull", owner.getUniqueId(), null));
    }

    private static boolean repairItem(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof Damageable damageable && damageable.getDamage() > 0) {
            damageable.setDamage(0);
            item.setItemMeta(meta);
            return true;
        }
        return false;
    }

    public void repairHand(Player player) {
        if (!allowed(player, Permissions.ITEMS_REPAIR)) {
            return;
        }
        boolean repaired = repairItem(player.getInventory().getItemInMainHand());
        plugin.languages().send(player, repaired ? "player.msg.repaired" : "player.msg.nothing-to-repair");
        if (repaired) {
            plugin.audit().ifPresent(audit -> audit.log(player, "items.repair", null, "hand"));
        }
    }

    public void repairInventory(Player player, boolean armorOnly) {
        if (!allowed(player, Permissions.ITEMS_REPAIR)) {
            return;
        }
        int count = 0;
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            if (repairItem(armor)) {
                count++;
            }
        }
        if (!armorOnly) {
            for (ItemStack item : player.getInventory().getStorageContents()) {
                if (repairItem(item)) {
                    count++;
                }
            }
            if (repairItem(player.getInventory().getItemInOffHand())) {
                count++;
            }
        }
        plugin.languages().send(player, "player.msg.repaired-many", Placeholders.of("count", String.valueOf(count)));
        final int total = count;
        plugin.audit().ifPresent(audit -> audit.log(player, "items.repair", null,
                (armorOnly ? "armor " : "all ") + total));
    }

    private ItemStack heldOrNull(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().isAir()) {
            plugin.languages().send(player, "player.msg.no-item");
            plugin.sounds().play(player, "error");
            return null;
        }
        return item;
    }

    public void renameItem(Player player, String name) {
        if (!allowed(player, Permissions.ITEMS_EDIT)) {
            return;
        }
        ItemStack item = heldOrNull(player);
        if (item == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        meta.displayName(com.sourceadmin.utilities.TextUtil.deserialize(
                com.sourceadmin.utilities.TextUtil.legacyToMiniMessage(name)));
        item.setItemMeta(meta);
        plugin.languages().send(player, "player.msg.item-edited");
        plugin.audit().ifPresent(audit -> audit.log(player, "items.rename", null, item.getType().name()));
    }

    public void addLore(Player player, String line) {
        if (!allowed(player, Permissions.ITEMS_EDIT)) {
            return;
        }
        ItemStack item = heldOrNull(player);
        if (item == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        lore.add(com.sourceadmin.utilities.TextUtil.deserialize(com.sourceadmin.utilities.TextUtil.legacyToMiniMessage(line)));
        meta.lore(lore);
        item.setItemMeta(meta);
        plugin.languages().send(player, "player.msg.item-edited");
        plugin.audit().ifPresent(audit -> audit.log(player, "items.lore", null, item.getType().name()));
    }

    public void removeLastLore(Player player) {
        if (!allowed(player, Permissions.ITEMS_EDIT)) {
            return;
        }
        ItemStack item = heldOrNull(player);
        if (item == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta.lore() != null && !meta.lore().isEmpty()) {
            List<Component> lore = new ArrayList<>(meta.lore());
            lore.remove(lore.size() - 1);
            meta.lore(lore.isEmpty() ? null : lore);
            item.setItemMeta(meta);
        }
        plugin.languages().send(player, "player.msg.item-edited");
    }

    public void clearLore(Player player) {
        if (!allowed(player, Permissions.ITEMS_EDIT)) {
            return;
        }
        ItemStack item = heldOrNull(player);
        if (item == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        meta.lore(null);
        item.setItemMeta(meta);
        plugin.languages().send(player, "player.msg.item-edited");
    }

    public boolean isUnbreakable(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        return !item.getType().isAir() && item.getItemMeta().isUnbreakable();
    }

    public void toggleUnbreakable(Player player) {
        if (!allowed(player, Permissions.ITEMS_EDIT)) {
            return;
        }
        ItemStack item = heldOrNull(player);
        if (item == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        meta.setUnbreakable(!meta.isUnbreakable());
        item.setItemMeta(meta);
        plugin.languages().send(player, "player.msg.item-edited");
        plugin.audit().ifPresent(audit -> audit.log(player, "items.unbreakable", null, item.getType().name()));
    }

    public boolean hasFlag(Player player, ItemFlag flag) {
        ItemStack item = player.getInventory().getItemInMainHand();
        return !item.getType().isAir() && item.getItemMeta().hasItemFlag(flag);
    }

    public void toggleFlag(Player player, ItemFlag flag) {
        if (!allowed(player, Permissions.ITEMS_EDIT)) {
            return;
        }
        ItemStack item = heldOrNull(player);
        if (item == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta.hasItemFlag(flag)) {
            meta.removeItemFlags(flag);
        } else {
            meta.addItemFlags(flag);
        }
        item.setItemMeta(meta);
        plugin.languages().send(player, "player.msg.item-edited");
    }

    /** Spec format: "<enchantment> <level>" (level 0 removes). Levels are capped by tools.yml. */
    public void setEnchantment(Player player, String input) {
        if (!allowed(player, Permissions.ITEMS_EDIT)) {
            return;
        }
        ItemStack item = heldOrNull(player);
        if (item == null) {
            return;
        }
        String[] parts = input.trim().split("\\s+");
        Enchantment enchantment = null;
        if (parts.length >= 1) {
            NamespacedKey key = NamespacedKey.fromString(parts[0].toLowerCase(Locale.ROOT));
            if (key != null) {
                enchantment = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(key);
            }
        }
        int level;
        try {
            level = parts.length >= 2 ? Integer.parseInt(parts[1]) : 1;
        } catch (NumberFormatException ex) {
            level = -1;
        }
        int max = Math.max(1, cfg().getInt("enchanting.max-level", 10));
        if (enchantment == null || level < 0 || level > max) {
            plugin.languages().send(player, "player.msg.enchant-invalid", Placeholders.of("max", String.valueOf(max)));
            plugin.sounds().play(player, "error");
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (level == 0) {
            meta.removeEnchant(enchantment);
        } else {
            meta.addEnchant(enchantment, level, true);
        }
        item.setItemMeta(meta);
        plugin.languages().send(player, "player.msg.item-edited");
        final int applied = level;
        final String enchantName = enchantment.getKey().getKey();
        plugin.audit().ifPresent(audit -> audit.log(player, "items.enchant", null, enchantName + " " + applied));
    }

    // ------------------------------------------------------------------ virtual containers

    public void openAnvil(Player player) {
        if (allowed(player, Permissions.TOOLS_ANVIL)) {
            InventoryView view = MenuType.ANVIL.builder().location(player.getLocation()).checkReachable(false).build(player);
            if (view != null) {
                player.openInventory(view);
                plugin.audit().ifPresent(a -> a.log(player, "tools.anvil", null, null));
            }
        }
    }

    public void openEnchanting(Player player) {
        if (allowed(player, Permissions.TOOLS_ENCHANTING)) {
            InventoryView view = MenuType.ENCHANTMENT.builder().location(player.getLocation()).checkReachable(false).build(player);
            if (view != null) {
                player.openInventory(view);
                plugin.audit().ifPresent(a -> a.log(player, "tools.enchanting", null, null));
            }
        }
    }

    public void openWorkbench(Player player) {
        if (allowed(player, Permissions.TOOLS_WORKBENCH)) {
            InventoryView view = MenuType.CRAFTING.builder().location(player.getLocation()).checkReachable(false).build(player);
            if (view != null) {
                player.openInventory(view);
                plugin.audit().ifPresent(a -> a.log(player, "tools.workbench", null, null));
            }
        }
    }

    public void openOwnEnderChest(Player player) {
        if (allowed(player, Permissions.TOOLS_ENDERCHEST)) {
            player.openInventory(player.getEnderChest());
        }
    }

    public void invsee(Player actor, Player target) {
        if (!allowedTarget(actor, Permissions.PLAYER_INVENTORY, target)) {
            return;
        }
        actor.openInventory(target.getInventory());
        plugin.audit().ifPresent(a -> a.log(actor, "player.invsee", target.getUniqueId(), null));
    }

    public void endersee(Player actor, Player target) {
        if (!allowed(actor, Permissions.PLAYER_ENDERCHEST)) {
            return;
        }
        actor.openInventory(target.getEnderChest());
        plugin.audit().ifPresent(a -> a.log(actor, "player.endersee", target.getUniqueId(), null));
    }

    // ------------------------------------------------------------------ mobs and entities

    public List<EntityType> spawnableTypes() {
        Set<String> blocked = new HashSet<>();
        for (String name : cfg().getStringList("mob-spawn.blocked")) {
            blocked.add(name.toUpperCase(Locale.ROOT));
        }
        List<EntityType> types = new ArrayList<>();
        for (EntityType type : EntityType.values()) {
            if (type != EntityType.PLAYER && type != EntityType.UNKNOWN && type.isSpawnable() && type.isAlive()
                    && !blocked.contains(type.name())) {
                types.add(type);
            }
        }
        types.sort((a, b) -> a.name().compareTo(b.name()));
        return types;
    }

    public int maxSpawnAmount() {
        return Math.max(1, Math.min(100, cfg().getInt("mob-spawn.max-amount", 20)));
    }

    public void spawnMobs(Player actor, EntityType type, int amount) {
        if (!allowed(actor, Permissions.TOOLS_MOBSPAWN)) {
            return;
        }
        if (!spawnableTypes().contains(type)) {
            plugin.languages().send(actor, "player.msg.mob-blocked");
            return;
        }
        int count = Math.max(1, Math.min(maxSpawnAmount(), amount));
        Block targetBlock = actor.getTargetBlockExact(30);
        Location location = targetBlock != null
                ? targetBlock.getLocation().add(0.5, 1.0, 0.5)
                : actor.getLocation();
        for (int i = 0; i < count; i++) {
            location.getWorld().spawnEntity(location, type);
        }
        plugin.languages().send(actor, "player.msg.mob-spawned", Placeholders.of(
                "count", String.valueOf(count), "type", com.sourceadmin.utilities.TextUtil.pretty(type.name())));
        plugin.audit().ifPresent(a -> a.log(actor, "tools.mobspawn", null, type.name() + " x" + count));
    }

    public int entityRadius() {
        return Math.max(1, Math.min(64, cfg().getInt("entities.radius", 32)));
    }

    private static boolean isSafeToRemove(Entity entity) {
        if (!(entity instanceof Mob) || entity instanceof Villager || entity.customName() != null
                || !entity.getPassengers().isEmpty()) {
            return false;
        }
        return !(entity instanceof Tameable tameable) || !tameable.isTamed();
    }

    public Map<EntityType, Integer> nearbyEntities(Location center) {
        Map<EntityType, Integer> counts = new EnumMap<>(EntityType.class);
        int r = entityRadius();
        for (Entity entity : center.getWorld().getNearbyEntities(center, r, r, r)) {
            if (isSafeToRemove(entity)) {
                counts.merge(entity.getType(), 1, Integer::sum);
            }
        }
        return counts;
    }

    public void removeEntities(Player actor, EntityType type) {
        if (!allowed(actor, Permissions.TOOLS_ENTITIES)) {
            return;
        }
        int r = entityRadius();
        int removed = 0;
        for (Entity entity : actor.getNearbyEntities(r, r, r)) {
            if (entity.getType() == type && isSafeToRemove(entity)) {
                entity.remove();
                removed++;
            }
        }
        plugin.languages().send(actor, "player.msg.entities-removed", Placeholders.of(
                "count", String.valueOf(removed), "type", com.sourceadmin.utilities.TextUtil.pretty(type.name())));
        final int total = removed;
        plugin.audit().ifPresent(a -> a.log(actor, "tools.entities.remove", null, type.name() + " x" + total));
    }

    // ------------------------------------------------------------------ armor creator

    public void giveArmorSet(Player actor, String tier) {
        if (!allowed(actor, Permissions.TOOLS_ARMOR)) {
            return;
        }
        int level = Math.max(0, Math.min(cfg().getInt("enchanting.max-level", 10), cfg().getInt("armor-creator.protection-level", 4)));
        Enchantment protection = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(NamespacedKey.minecraft("protection"));
        for (String piece : new String[]{"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"}) {
            Material material = Material.matchMaterial(tier + "_" + piece);
            if (material == null) {
                continue;
            }
            ItemStack item = new ItemStack(material);
            if (level > 0 && protection != null) {
                ItemMeta meta = item.getItemMeta();
                meta.addEnchant(protection, level, true);
                item.setItemMeta(meta);
            }
            actor.getInventory().addItem(item).values().forEach(
                    leftover -> actor.getWorld().dropItemNaturally(actor.getLocation(), leftover));
        }
        plugin.languages().send(actor, "player.msg.armor-given", Placeholders.of("tier", com.sourceadmin.utilities.TextUtil.pretty(tier)));
        plugin.audit().ifPresent(a -> a.log(actor, "tools.armor", null, tier));
    }

    public SnapshotService snapshots() {
        return snapshots;
    }
}
