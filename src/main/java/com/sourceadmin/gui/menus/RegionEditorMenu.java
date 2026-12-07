package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.integrations.worldguard.RegionBridge.RegionInfo;
import com.sourceadmin.modules.regions.RegionService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Optional;

public final class RegionEditorMenu extends Menu {

    private final World world;
    private final String id;

    public RegionEditorMenu(SourceAdmin plugin, Player viewer, Menu parent, World world, String id) {
        super(plugin, viewer, "region-editor", parent);
        this.world = world;
        this.id = id;
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.region-editor.title", Placeholders.of("region", id));
    }

    @Override
    protected void build() {
        RegionService service = plugin.service(RegionService.class).orElse(null);
        Optional<RegionInfo> found = service == null ? Optional.empty() : service.bridge().region(world, id);
        if (found.isEmpty()) {
            back(31);
            return;
        }
        RegionInfo r = found.get();
        String perm = Permissions.REGIONS_MANAGE;
        Placeholders ph = Placeholders.of("region", r.id(), "type", r.type(), "priority", String.valueOf(r.priority()),
                "owners", String.valueOf(r.owners()), "members", String.valueOf(r.members()), "flags", String.valueOf(r.flags()),
                "min", r.minX() + ", " + r.minY() + ", " + r.minZ(), "max", r.maxX() + ", " + r.maxY() + ", " + r.maxZ());
        put(4, plugin.icons().build(viewer, "region-info", ph), null);
        item("owners", "region-owners", ph, 10, "navigate", perm,
                click -> plugin.menus().open(viewer, new RegionDomainMenu(plugin, viewer, this, world, id, true)));
        item("members", "region-members", ph, 11, "navigate", perm,
                click -> plugin.menus().open(viewer, new RegionDomainMenu(plugin, viewer, this, world, id, false)));
        item("flags", "region-flags", ph, 12, "navigate", perm,
                click -> plugin.menus().open(viewer, new FlagCategoryMenu(plugin, viewer, this, world, id)));
        item("teleport", "region-teleport", ph, 14, "navigate", perm, click -> {
            int cx = (r.minX() + r.maxX()) / 2;
            int cz = (r.minZ() + r.maxZ()) / 2;
            Location target = new Location(world, cx + 0.5, world.getHighestBlockYAt(cx, cz) + 1.0, cz + 0.5);
            viewer.closeInventory();
            viewer.teleportAsync(target);
        });
        item("clear-flags", "region-clear-flags", ph, 15, "navigate", perm,
                click -> plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "region-clear-flags", ph, perm,
                        p -> service.clearFlags(p, world, id))));
        item("delete", "region-delete", ph, 16, "navigate", perm,
                click -> plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, parent, "region-delete", ph, perm,
                        p -> service.delete(p, world, id))));
        back(31);
    }
}
