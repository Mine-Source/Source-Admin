package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.world.WorldService;
import com.sourceadmin.modules.world.WorldService.Weather;
import org.bukkit.GameRules;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.function.Consumer;

public final class WorldDetailMenu extends Menu {

    private final World world;

    public WorldDetailMenu(SourceAdmin plugin, Player viewer, Menu parent, World world) {
        super(plugin, viewer, "world-detail", parent);
        this.world = world;
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.world-detail.title", Placeholders.of("world", world.getName()));
    }

    private com.sourceadmin.gui.MenuAction act(Consumer<WorldService> action) {
        return click -> {
            plugin.service(WorldService.class).ifPresent(action);
            render();
        };
    }

    @Override
    protected void build() {
        Placeholders ph = WorldMenu.info(plugin, viewer, world);
        String perm = Permissions.WORLD_MANAGE;
        put(4, plugin.icons().build(viewer, "world-info", ph), null);
        item("difficulty", "world-difficulty", ph, 11, "navigate", perm, act(s -> s.cycleDifficulty(viewer, world)));
        item("pvp", "world-pvp", ph, 12, "toggle", perm, act(s -> s.togglePvp(viewer, world)));
        item("world-sleeping-percentage", "world-sleeping-percentage",
                Placeholders.of("value", String.valueOf(world.getGameRuleValue(GameRules.PLAYERS_SLEEPING_PERCENTAGE))), 13,
                "navigate", perm, click -> plugin.prompts().ask(viewer, "prompts.sleeping-percentage",
                        Placeholders.of("world", world.getName(),
                                "value", String.valueOf(world.getGameRuleValue(GameRules.PLAYERS_SLEEPING_PERCENTAGE))),
                        input -> {
                            final int percentage;
                            try {
                                percentage = Integer.parseInt(input);
                            } catch (NumberFormatException ex) {
                                plugin.languages().send(viewer, "world.msg.sleeping-percentage-invalid");
                                return;
                            }
                            plugin.service(WorldService.class)
                                    .ifPresent(service -> service.setPlayersSleepingPercentage(viewer, world, percentage));
                        }));
        item("time-day", "time-day", ph, 19, "navigate", perm, act(s -> s.setTime(viewer, world, 1000L, "day")));
        item("time-noon", "time-noon", ph, 20, "navigate", perm, act(s -> s.setTime(viewer, world, 6000L, "noon")));
        item("time-night", "time-night", ph, 21, "navigate", perm, act(s -> s.setTime(viewer, world, 13000L, "night")));
        item("time-midnight", "time-midnight", ph, 22, "navigate", perm, act(s -> s.setTime(viewer, world, 18000L, "midnight")));
        item("weather-clear", "weather-clear", ph, 24, "navigate", perm, act(s -> s.setWeather(viewer, world, Weather.CLEAR)));
        item("weather-rain", "weather-rain", ph, 25, "navigate", perm, act(s -> s.setWeather(viewer, world, Weather.RAIN)));
        item("weather-thunder", "weather-thunder", ph, 26, "navigate", perm, act(s -> s.setWeather(viewer, world, Weather.THUNDER)));
        back(31);
    }
}
