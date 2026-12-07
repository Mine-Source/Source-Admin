package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.moderation.ModerationService;
import com.sourceadmin.modules.moderation.ModerationService.Violation;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Filter status and the most recent chat violations (read only; filters are configured in moderation.yml). */
public final class ModerationMenu extends PaginatedMenu<Violation> {

    public ModerationMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "moderation", parent);
    }

    @Override
    protected List<Violation> entries() {
        return plugin.service(ModerationService.class).map(ModerationService::recentViolations).orElse(List.of());
    }

    @Override
    protected ItemStack icon(Violation v) {
        Placeholders ph = Placeholders.of("player", v.player(), "message", v.message(), "date", DateUtil.format(v.time()))
                .withRaw("type", plugin.languages().template(viewer, "moderation.kind." + v.kind().name().toLowerCase(Locale.ROOT)));
        return plugin.icons().simple(Material.PAPER, plugin.languages().component(viewer, "gui.moderation.name", ph),
                plugin.languages().components(viewer, "gui.moderation.lore", ph));
    }

    @Override
    protected void decorate() {
        Map<String, Boolean> status = plugin.service(ModerationService.class)
                .map(ModerationService::filterStatus).orElse(Map.of());
        List<Component> lines = new java.util.ArrayList<>();
        for (Map.Entry<String, Boolean> entry : status.entrySet()) {
            Placeholders ph = Placeholders.of("filter", entry.getKey()).withRaw("state",
                    plugin.languages().template(viewer, entry.getValue() ? "gui.state.on" : "gui.state.off"));
            lines.add(plugin.languages().component(viewer, "gui.moderation.filter-line", ph));
        }
        put(46, plugin.icons().simple(Material.COMPARATOR,
                plugin.languages().component(viewer, "gui.moderation.status-name", Placeholders.EMPTY), lines), null);
    }
}
