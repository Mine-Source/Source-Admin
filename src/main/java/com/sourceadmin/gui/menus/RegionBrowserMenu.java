package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.integrations.worldguard.RegionBridge.RegionInfo;
import com.sourceadmin.modules.regions.RegionService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Regions of the viewer's current world: search, sort, create from the WorldEdit selection. */
public final class RegionBrowserMenu extends PaginatedMenu<RegionInfo> {

    public enum Sort { NAME, PRIORITY, FLAGS, SIZE }

    private final World world;
    private final Sort sort;
    private final String query;

    public RegionBrowserMenu(SourceAdmin plugin, Player viewer, Menu parent, World world, Sort sort, String query) {
        super(plugin, viewer, "regions", parent);
        this.world = world;
        this.sort = sort;
        this.query = query;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.regions.title", Placeholders.of("world", world.getName()));
    }

    @Override
    protected List<RegionInfo> entries() {
        List<RegionInfo> list = new ArrayList<>(plugin.service(RegionService.class)
                .map(s -> s.bridge().regions(world)).orElse(List.of()));
        if (query != null && !query.isBlank()) {
            String lower = query.toLowerCase(Locale.ROOT);
            list.removeIf(r -> !r.id().toLowerCase(Locale.ROOT).contains(lower));
        }
        switch (sort) {
            case NAME -> list.sort(Comparator.comparing(RegionInfo::id));
            case PRIORITY -> list.sort(Comparator.comparingInt(RegionInfo::priority).reversed().thenComparing(RegionInfo::id));
            case FLAGS -> list.sort(Comparator.comparingInt(RegionInfo::flags).reversed().thenComparing(RegionInfo::id));
            case SIZE -> list.sort(Comparator.comparingLong(RegionInfo::volume).reversed().thenComparing(RegionInfo::id));
        }
        return list;
    }

    @Override
    protected ItemStack icon(RegionInfo r) {
        Placeholders ph = Placeholders.of("region", r.id(), "type", r.type(), "priority", String.valueOf(r.priority()),
                "owners", String.valueOf(r.owners()), "members", String.valueOf(r.members()), "flags", String.valueOf(r.flags()),
                "min", r.minX() + ", " + r.minY() + ", " + r.minZ(), "max", r.maxX() + ", " + r.maxY() + ", " + r.maxZ());
        return plugin.icons().simple(Material.GRASS_BLOCK, plugin.languages().component(viewer, "gui.regions.name", ph),
                plugin.languages().components(viewer, "gui.regions.lore", ph));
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
    protected void onEntryClick(RegionInfo r, MenuClick click) {
        plugin.menus().open(viewer, new RegionEditorMenu(plugin, viewer, this, world, r.id()));
    }

    private void reopen(Sort newSort, String newQuery) {
        plugin.menus().open(viewer, new RegionBrowserMenu(plugin, viewer, parent, world, newSort, newQuery));
    }

    @Override
    protected void decorate() {
        putIcon(46, "regions-create", Placeholders.EMPTY, Permissions.REGIONS_MANAGE, "navigate", click ->
                plugin.prompts().ask(viewer, "prompts.region-name", Placeholders.EMPTY, text -> {
                    plugin.service(RegionService.class).ifPresent(s -> s.create(viewer, world, text.trim()));
                    reopen(sort, query);
                }));
        Sort next = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
        putIcon(47, "regions-sort", Placeholders.of("sort", sort.name()), Permissions.REGIONS_MANAGE, "navigate",
                click -> reopen(next, query));
        putIcon(51, "filter-player", Placeholders.of("player", query == null ? "-" : query), Permissions.REGIONS_MANAGE, "navigate",
                click -> {
                    if (click.type().isRightClick()) {
                        reopen(sort, null);
                    } else {
                        plugin.prompts().ask(viewer, "prompts.region-search", Placeholders.EMPTY, text -> reopen(sort, text));
                    }
                });
    }
}
