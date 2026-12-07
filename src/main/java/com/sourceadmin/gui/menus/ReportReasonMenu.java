package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.community.CommunityText;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Step 2 of the report flow: choose a reason. */
public final class ReportReasonMenu extends PaginatedMenu<String> {

    private final Player target;

    public ReportReasonMenu(SourceAdmin plugin, Player viewer, Menu parent, Player target) {
        super(plugin, viewer, "report-reasons", parent);
        this.target = target;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.report-reasons.title", Placeholders.of("player", target.getName()));
    }

    @Override
    protected List<String> entries() {
        return CommunityText.ids(plugin, "reports.yml", "reasons");
    }

    @Override
    protected ItemStack icon(String id) {
        Component name = plugin.languages().text(viewer, CommunityText.label(plugin, "reports.yml", "reasons", id), Placeholders.EMPTY);
        return plugin.icons().simple(Material.PAPER, name,
                plugin.languages().components(viewer, "gui.report-reasons.lore", Placeholders.EMPTY));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected void onEntryClick(String id, MenuClick click) {
        plugin.menus().open(viewer, new ReportSummaryMenu(plugin, viewer, this, target, id, null));
    }
}
