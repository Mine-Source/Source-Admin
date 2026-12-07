package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuButton;
import com.sourceadmin.modules.world.WorldService;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.SpawnCategory;

/** Left click +5, right click -5 on each spawn limit. Limits apply until restart (Bukkit does not persist them). */
public final class WorldLimitsMenu extends Menu {

    private final World world;

    public WorldLimitsMenu(SourceAdmin plugin, Player viewer, Menu parent, World world) {
        super(plugin, viewer, "world-limits", parent);
        this.world = world;
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.world-limits.title", Placeholders.of("world", world.getName()));
    }

    @Override
    protected void build() {
        SpawnCategory[] categories = WorldService.LIMITED;
        for (int i = 0; i < categories.length; i++) {
            final SpawnCategory category = categories[i];
            Placeholders ph = Placeholders.of("category", TextUtil.pretty(category.name()),
                    "limit", String.valueOf(world.getSpawnLimit(category)));
            put(10 + i, plugin.icons().simple(Material.SPAWNER,
                    plugin.languages().component(viewer, "gui.world-limits.name", ph),
                    plugin.languages().components(viewer, "gui.world-limits.lore", ph)),
                    new MenuButton(click -> {
                        plugin.service(WorldService.class).ifPresent(s -> s.adjustSpawnLimit(viewer, world, category,
                                click.type().isRightClick() ? -5 : 5));
                        render();
                    }, Permissions.WORLD_MANAGE, "navigate"));
        }
        back(22);
    }
}
