package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.regions.RegionService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Map;

/** The five flag categories of the region editor. */
public final class FlagCategoryMenu extends Menu {

    private static final String[] ICONS = {"flags-protection", "flags-mobs-fire", "flags-natural", "flags-movement", "flags-mapmaking"};

    private final World world;
    private final String id;

    public FlagCategoryMenu(SourceAdmin plugin, Player viewer, Menu parent, World world, String id) {
        super(plugin, viewer, "flag-categories", parent);
        this.world = world;
        this.id = id;
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.flag-categories.title", Placeholders.of("region", id));
    }

    @Override
    protected void build() {
        int index = 0;
        for (Map.Entry<String, java.util.List<String>> entry : RegionService.CATEGORIES.entrySet()) {
            final String category = entry.getKey();
            putIcon(10 + index, ICONS[index], Placeholders.of("region", id),
                    Permissions.REGIONS_MANAGE, "navigate",
                    click -> plugin.menus().open(viewer, new FlagListMenu(plugin, viewer, this, world, id, category)));
            index++;
        }
        back(22);
    }
}
