package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.community.ModerationCaseRepository.Case;
import com.sourceadmin.modules.community.ModerationCaseService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Staff queue for persistent moderation cases. */
public final class ModerationCasesMenu extends PaginatedMenu<Case> {
    private final List<Case> cases;

    private ModerationCasesMenu(SourceAdmin plugin, Player viewer, Menu parent, List<Case> cases) {
        super(plugin, viewer, "moderation-cases", parent);
        this.cases = cases;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent) {
        if (!plugin.permissions().require(viewer, Permissions.MODERATION_CASES_VIEW)) return;
        ModerationCaseService service = plugin.service(ModerationCaseService.class).orElse(null);
        if (service == null) {
            plugin.languages().send(viewer, "messages.module-disabled");
            return;
        }
        plugin.menus().openAsync(viewer, service.repository().search(null, 200)
                .thenApply(rows -> (Menu) new ModerationCasesMenu(plugin, viewer, parent, rows)));
    }

    @Override protected List<Case> entries() { return cases; }

    @Override
    protected ItemStack icon(Case item) {
        Placeholders ph = Placeholders.of("id", String.valueOf(item.id()), "target", item.targetName(),
                "title", item.title(), "assigned", item.assignedName() == null ? "-" : item.assignedName(),
                "reports", String.valueOf(item.reportCount()), "date", DateUtil.format(item.updatedAt()),
                "status", item.status().name());
        return plugin.icons().simple(item.status() == com.sourceadmin.modules.community.ModerationCaseRepository.Status.RESOLVED
                        ? Material.LIME_DYE : item.status() == com.sourceadmin.modules.community.ModerationCaseRepository.Status.CLOSED
                        ? Material.GRAY_DYE : Material.BOOK,
                plugin.languages().component(viewer, "moderation.case.gui.entry", ph),
                plugin.languages().components(viewer, "moderation.case.gui.entry-lore", ph));
    }

    @Override protected boolean clickable() { return true; }
    @Override protected String entryPermission() { return Permissions.MODERATION_CASES_VIEW; }
    @Override protected void onEntryClick(Case item, MenuClick click) {
        ModerationCaseDetailMenu.open(plugin, viewer, this, item.id());
    }
}
