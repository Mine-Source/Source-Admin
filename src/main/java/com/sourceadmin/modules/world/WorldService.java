package com.sourceadmin.modules.world;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Difficulty;
import org.bukkit.World;
import org.bukkit.GameRules;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** World operations (difficulty, time, weather and PvP). Main thread only. */
public final class WorldService {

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

    /** Sets the per-world sleep threshold using the typed Bukkit API. Valid values are 0..100. */
    public void setPlayersSleepingPercentage(CommandSender actor, World world, int percentage) {
        if (!allowed(actor)) {
            return;
        }
        if (percentage < 0 || percentage > 100) {
            plugin.languages().send(actor, "world.msg.sleeping-percentage-invalid");
            return;
        }
        if (!world.setGameRule(GameRules.PLAYERS_SLEEPING_PERCENTAGE, percentage)) {
            plugin.languages().send(actor, "world.msg.sleeping-percentage-invalid");
            return;
        }
        done(actor, world, "sleeping-percentage", String.valueOf(percentage));
    }

    public void togglePvp(CommandSender actor, World world) {
        if (!allowed(actor)) {
            return;
        }
        boolean enabled = !Boolean.TRUE.equals(world.getGameRuleValue(GameRules.PVP));
        world.setGameRule(GameRules.PVP, enabled);
        done(actor, world, "pvp", String.valueOf(Boolean.TRUE.equals(world.getGameRuleValue(GameRules.PVP))));
    }

}
