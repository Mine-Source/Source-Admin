package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Heads;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.community.ReportService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

/** Steps 3-5 of the report flow: optional description, summary and confirmation. */
public final class ReportSummaryMenu extends Menu {

    private final Player target;
    private final String reasonId;
    private final String description;

    public ReportSummaryMenu(SourceAdmin plugin, Player viewer, Menu parent, Player target, String reasonId, String description) {
        super(plugin, viewer, "report-summary", parent);
        this.target = target;
        this.reasonId = reasonId;
        this.description = description;
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected void build() {
        ReportService service = plugin.service(ReportService.class).orElse(null);
        if (service == null) {
            back(22);
            return;
        }
        Placeholders ph = Placeholders.of("player", target.getName(), "reason", service.reasonText(reasonId),
                "description", description == null ? plugin.languages().raw(plugin.languages().languageOf(viewer), "gui.report-summary.none") : description);
        put(4, Heads.withOwner(plugin.icons().build(viewer, "report-summary", ph), target), null);
        item("description", "report-description", ph, 11, "navigate", Permissions.REPORT,
                click -> plugin.prompts().ask(viewer, "prompts.report-description", Placeholders.EMPTY, text ->
                        plugin.menus().open(viewer, new ReportSummaryMenu(plugin, viewer, parent, target, reasonId, text))));
        item("send", "report-send", ph, 13, "success", Permissions.REPORT, click -> {
            viewer.closeInventory();
            service.submit(viewer, target, reasonId, description);
        });
        item("cancel", "report-cancel", ph, 15, "navigate", null, click -> viewer.closeInventory());
        back(22);
    }
}
