package com.sourceadmin.modules.world;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Difficulty;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.entity.SpawnCategory;

import java.util.ArrayList;
import java.util.List;

/** World operations (difficulty, time, weather, PvP, spawn limits). Main thread only. */
public final class WorldService {

    public static final SpawnCategory[] LIMITED = {
            SpawnCategory.MONSTER, SpawnCategory.ANIMAL, SpawnCategory.WATER_ANIMAL,
            SpawnCategory.AMBIENT, SpawnCategory.AXOLOTL};

    public enum Weather { CLEAR, RAIN, THUNDER }

    private final SourceAdmin plugin;

    public WorldService(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    public List<World> worlds() {
        return new ArrayList<>(plugin.getServer().getWorlds());
    }

    private boolean allowed(CommandSender actor) {
        if (plugin.permissions().has(actor, Permissions.WORLD_MANAGE)
                || plugin.permissions().has(actor, Permissions.SERVER_MANAGE)) {
            return true;
        }
        return plugin.permissions().require(actor, Permissions.WORLD_MANAGE);
    }

    private void done(CommandSender actor, World world, String action, String details) {
        plugin.languages().send(actor, "world.msg." + action, Placeholders.of("world", world.getName(), "value", details));
        if (actor instanceof Player player) {
            plugin.sounds().play(player, "success");
        }
        plugin.audit().ifPresent(a -> a.log(actor, "world." + action, null, world.getName() + " " + details));
    }

    public void teleport(Player actor, World world) {
        if (!allowed(actor)) {
            return;
        }
        actor.teleportAsync(world.getSpawnLocation().add(0.5, 0.0, 0.5)).thenAccept(ok -> plugin.sync(() -> {
            if (ok) {
                done(actor, world, "teleport", "spawn");
            }
        }));
    }

    public void cycleDifficulty(CommandSender actor, World world) {
        if (!allowed(actor)) {
            return;
        }
        Difficulty[] values = {Difficulty.PEACEFUL, Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD};
        int next = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == world.getDifficulty()) {
                next = (i + 1) % values.length;
            }
        }
        world.setDifficulty(values[next]);
        done(actor, world, "difficulty", values[next].name());
    }

    public void setTime(CommandSender actor, World world, long ticks, String label) {
        if (!allowed(actor)) {
            return;
        }
        world.setTime(ticks);
        done(actor, world, "time", label);
    }

    public void setWeather(CommandSender actor, World world, Weather weather) {
        if (!allowed(actor)) {
            return;
        }
        switch (weather) {
            case CLEAR -> {
                world.setStorm(false);
                world.setThundering(false);
            }
            case RAIN -> {
                world.setStorm(true);
                world.setThundering(false);
            }
            case THUNDER -> {
                world.setStorm(true);
                world.setThundering(true);
            }
        }
        done(actor, world, "weather", weather.name());
    }

    public void togglePvp(CommandSender actor, World world) {
        if (!allowed(actor)) {
            return;
        }
        world.setPVP(!world.getPVP());
        done(actor, world, "pvp", String.valueOf(world.getPVP()));
    }

    /** Spawn limits are changed at runtime only; Bukkit does not persist them (set them in bukkit.yml for that). */
    public void adjustSpawnLimit(CommandSender actor, World world, SpawnCategory category, int delta) {
        if (!allowed(actor)) {
            return;
        }
        int value = Math.max(0, Math.min(500, world.getSpawnLimit(category) + delta));
        world.setSpawnLimit(category, value);
        done(actor, world, "spawn-limit", category.name() + "=" + value);
    }
}
