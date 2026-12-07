package com.sourceadmin.modules.regions;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.integrations.worldguard.RegionBridge;
import com.sourceadmin.integrations.worldguard.RegionBridge.CreateResult;
import com.sourceadmin.integrations.worldguard.RegionBridge.FlagChange;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Region changes with permission checks, a summary of what changed, and audit logging. Main thread only. */
public final class RegionService {

    /** Flag names per category; flags that do not exist in the installed WorldGuard are skipped. */
    public static final Map<String, List<String>> CATEGORIES = new LinkedHashMap<>();

    static {
        CATEGORIES.put("protection", List.of("build", "block-break", "block-place", "interact", "use", "chest-access",
                "damage-animals", "ride", "vehicle-place", "vehicle-destroy", "pvp"));
        CATEGORIES.put("mobs-fire", List.of("mob-spawning", "mob-damage", "creeper-explosion", "other-explosion", "tnt",
                "fire-spread", "lava-fire", "lighter", "ghast-fireball", "wither-damage", "enderman-grief", "ravager-grief"));
        CATEGORIES.put("natural", List.of("snow-fall", "snow-melt", "ice-form", "ice-melt", "leaf-decay", "grass-growth",
                "mycelium-spread", "vine-growth", "crop-growth", "soil-dry", "coral-fade", "water-flow", "lava-flow", "lightning"));
        CATEGORIES.put("movement", List.of("entry", "exit", "enderpearl", "chorus-fruit-teleport", "item-pickup",
                "item-drop", "send-chat", "receive-chat", "exp-drops", "invincible", "fall-damage", "health-regen"));
        CATEGORIES.put("mapmaking", List.of("sleep", "potion-splash", "firework-damage", "natural-health-regen",
                "block-trampling", "frosted-ice-form", "respawn-anywhere", "item-frame-rotation"));
    }

    private final SourceAdmin plugin;
    private final RegionBridge bridge;

    public RegionService(SourceAdmin plugin, RegionBridge bridge) {
        this.plugin = plugin;
        this.bridge = bridge;
    }

    public RegionBridge bridge() {
        return bridge;
    }

    private boolean allowed(CommandSender actor) {
        return plugin.permissions().require(actor, Permissions.REGIONS_MANAGE);
    }

    private void audit(CommandSender actor, String action, World world, String id, String detail) {
        plugin.audit().ifPresent(a -> a.log(actor, "regions." + action, null, world.getName() + "/" + id + " " + detail));
        if (actor instanceof Player player) {
            plugin.sounds().play(player, "success");
        }
    }

    public void create(Player actor, World world, String id) {
        if (!allowed(actor)) {
            return;
        }
        CreateResult result = bridge.create(world, actor, id);
        switch (result) {
            case OK -> {
                plugin.languages().send(actor, "regions.msg.created", Placeholders.of("region", id.toLowerCase(java.util.Locale.ROOT)));
                audit(actor, "create", world, id, "");
            }
            case NO_SELECTION -> plugin.languages().send(actor, "regions.msg.no-selection");
            case INVALID_ID -> plugin.languages().send(actor, "regions.msg.invalid-id");
            case EXISTS -> plugin.languages().send(actor, "regions.msg.exists", Placeholders.of("region", id));
            case ERROR -> plugin.languages().send(actor, "regions.msg.no-manager");
        }
    }

    public void delete(CommandSender actor, World world, String id) {
        if (!allowed(actor)) {
            return;
        }
        if (bridge.delete(world, id)) {
            plugin.languages().send(actor, "regions.msg.deleted", Placeholders.of("region", id));
            audit(actor, "delete", world, id, "");
        } else {
            plugin.languages().send(actor, "regions.msg.not-found", Placeholders.of("region", id));
        }
    }

    public void changeDomain(CommandSender actor, World world, String id, boolean owners, UUID uuid, String name, boolean add) {
        if (!allowed(actor)) {
            return;
        }
        if (bridge.changeDomain(world, id, owners, uuid, add)) {
            plugin.languages().send(actor, "regions.msg.domain", Placeholders.of("player", name, "region", id,
                    "action", add ? "+" : "-", "kind", owners ? "owner" : "member"));
            audit(actor, (owners ? "owner." : "member.") + (add ? "add" : "remove"), world, id, name);
        }
    }

    public void setFlag(CommandSender actor, World world, String id, String flag, String state) {
        if (!allowed(actor)) {
            return;
        }
        FlagChange change = bridge.setFlag(world, id, flag, state);
        if (!change.ok()) {
            plugin.languages().send(actor, "regions.msg.flag-failed", Placeholders.of("flag", flag));
            return;
        }
        plugin.languages().send(actor, "regions.msg.flag-changed", Placeholders.of("region", id, "flag", flag,
                "before", change.before(), "after", change.after()));
        audit(actor, "flag", world, id, flag + " " + change.before() + " -> " + change.after());
    }

    public void clearFlags(CommandSender actor, World world, String id) {
        if (!allowed(actor)) {
            return;
        }
        int count = bridge.clearFlags(world, id);
        plugin.languages().send(actor, "regions.msg.flags-cleared", Placeholders.of("region", id, "count", String.valueOf(count)));
        audit(actor, "flags.clear", world, id, count + " flags");
    }
}
