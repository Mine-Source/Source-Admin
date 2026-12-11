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

    /** Applies any registered Paper game rule to one world, using its declared value type. */
    public void setGameRule(CommandSender actor, World world, org.bukkit.GameRule<?> rule, String input) {
        if (!allowed(actor)) {
            return;
        }
        if (rule == null || input == null) {
            plugin.languages().send(actor, "world.msg.gamerule-invalid");
            return;
        }
        String value = input.trim();
        boolean reset = value.equalsIgnoreCase("default");
        boolean applied;
        Object effectiveValue;
        try {
            if (rule.getType() == Boolean.class) {
                @SuppressWarnings("unchecked")
                org.bukkit.GameRule<Boolean> typed = (org.bukkit.GameRule<Boolean>) rule;
                Boolean parsed = reset ? world.getGameRuleDefault(typed) : parseBoolean(value);
                if (parsed == null) {
                    plugin.languages().send(actor, "world.msg.gamerule-invalid");
                    return;
                }
                applied = world.setGameRule(typed, parsed);
                effectiveValue = parsed;
            } else if (rule.getType() == Integer.class) {
                @SuppressWarnings("unchecked")
                org.bukkit.GameRule<Integer> typed = (org.bukkit.GameRule<Integer>) rule;
                Integer parsed = reset ? world.getGameRuleDefault(typed) : Integer.valueOf(value);
                if (parsed == null) {
                    plugin.languages().send(actor, "world.msg.gamerule-invalid");
                    return;
                }
                applied = world.setGameRule(typed, parsed);
                effectiveValue = parsed;
            } else {
                plugin.languages().send(actor, "world.msg.gamerule-invalid");
                return;
            }
        } catch (NumberFormatException ex) {
            plugin.languages().send(actor, "world.msg.gamerule-invalid");
            return;
        }
        if (!applied) {
            plugin.languages().send(actor, "world.msg.gamerule-unavailable");
            return;
        }
        String key = rule.getKey().asString();
        String details = key + "=" + effectiveValue;
        plugin.languages().send(actor, "world.msg.gamerule-set",
                Placeholders.of("world", world.getName(), "rule", key, "value", String.valueOf(effectiveValue)));
        if (actor instanceof Player player) {
            plugin.sounds().play(player, "success");
        }
        plugin.audit().ifPresent(a -> a.log(actor, "world.gamerule", null, details + " @ " + world.getName()));
    }

    private Boolean parseBoolean(String value) {
        if (value.equalsIgnoreCase("true")) {
            return true;
        }
        if (value.equalsIgnoreCase("false")) {
            return false;
        }
        return null;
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
