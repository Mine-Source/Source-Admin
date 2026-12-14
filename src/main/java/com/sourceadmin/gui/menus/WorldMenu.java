package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.world.WorldService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.GameRule;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;

public final class WorldMenu extends PaginatedMenu<World> {

    public WorldMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "worlds", parent);
    }

    @Override
    protected List<World> entries() {
        return plugin.service(WorldService.class).map(WorldService::worlds).orElse(List.of());
    }

    static Placeholders info(SourceAdmin plugin, Player viewer, World world) {
        String weather = world.isThundering() ? "THUNDER" : world.hasStorm() ? "RAIN" : "CLEAR";
        return Placeholders.of("world", world.getName(), "env", world.getEnvironment().name(),
                "players", String.valueOf(world.getPlayers().size()), "entities", String.valueOf(world.getEntities().size()),
                "chunks", String.valueOf(world.getLoadedChunks().length), "difficulty", world.getDifficulty().name(),
                "time", String.valueOf(world.getTime()), "weather", weather, "pvp", String.valueOf(Boolean.TRUE.equals(world.getGameRuleValue(GameRule.PVP))),
                "sleeping-percentage", String.valueOf(world.getGameRuleValue(GameRule.PLAYERS_SLEEPING_PERCENTAGE)),
                "seed", plugin.permissions().has(viewer, Permissions.WORLD_MANAGE) ? String.valueOf(world.getSeed()) : "-");
    }

    @Override
    protected ItemStack icon(World world) {
        Material material = switch (world.getEnvironment()) {
            case NORMAL -> Material.GRASS_BLOCK;
            case NETHER -> Material.NETHERRACK;
            case THE_END -> Material.END_STONE;
            default -> Material.STONE;
        };
        Placeholders ph = info(plugin, viewer, world);
        return plugin.icons().simple(material, plugin.languages().component(viewer, "gui.worlds.name", ph),
                plugin.languages().components(viewer, "gui.worlds.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.WORLD_VIEW;
    }

    @Override
    protected void onEntryClick(World world, MenuClick click) {
        plugin.menus().open(viewer, new WorldDetailMenu(plugin, viewer, this, world));
    }
}
