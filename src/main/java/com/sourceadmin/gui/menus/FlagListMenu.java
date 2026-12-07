package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.integrations.worldguard.RegionBridge.FlagInfo;
import com.sourceadmin.modules.regions.RegionService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** State flags of one category. Left click = allow, right click = deny, shift click = unset. */
public final class FlagListMenu extends PaginatedMenu<FlagInfo> {

    private final World world;
    private final String id;
    private final String category;

    public FlagListMenu(SourceAdmin plugin, Player viewer, Menu parent, World world, String id, String category) {
        super(plugin, viewer, "flag-list", parent);
        this.world = world;
        this.id = id;
        this.category = category;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.flag-list.title", Placeholders.of("region", id, "category", category));
    }

    @Override
    protected List<FlagInfo> entries() {
        List<String> names = RegionService.CATEGORIES.getOrDefault(category, List.of());
        return plugin.service(RegionService.class).map(s -> s.bridge().flags(world, id, names)).orElse(List.of());
    }

    @Override
    protected ItemStack icon(FlagInfo flag) {
        Material material = switch (flag.state()) {
            case "ALLOW" -> Material.LIME_DYE;
            case "DENY" -> Material.RED_DYE;
            default -> Material.GRAY_DYE;
        };
        Placeholders ph = Placeholders.of("flag", flag.name(), "state", flag.state());
        return plugin.icons().simple(material, plugin.languages().component(viewer, "gui.flag-list.name", ph),
                plugin.languages().components(viewer, "gui.flag-list.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.REGIONS_MANAGE;
    }

    @Override
    protected void onEntryClick(FlagInfo flag, MenuClick click) {
        ClickType type = click.type();
        String state = type.isShiftClick() ? "UNSET" : type.isRightClick() ? "DENY" : "ALLOW";
        plugin.service(RegionService.class).ifPresent(s -> s.setFlag(viewer, world, id, flag.name(), state));
        render();
    }
}
