package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.community.ReportRepository.Report;
import com.sourceadmin.modules.community.ReportRepository.Status;
import com.sourceadmin.modules.community.ReportRepository.Metrics;
import net.kyori.adventure.text.Component;
import com.sourceadmin.modules.community.ReportService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Staff Report Center: filter by status, assignment and reported player. Shows the latest 300 matches. */
public final class ReportCenterMenu extends PaginatedMenu<Report> {

    private final List<Report> reports;
    private final Status status;
    private final boolean mine;
    private final String targetName;
    private final Metrics metrics;

    private ReportCenterMenu(SourceAdmin plugin, Player viewer, Menu parent, List<Report> reports,
                             Status status, boolean mine, String targetName, Metrics metrics) {
        super(plugin, viewer, "reports", parent);
        this.reports = reports;
        this.status = status;
        this.mine = mine;
        this.targetName = targetName;
        this.metrics = metrics;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, Status status, boolean mine, String targetName) {
        ReportService service = plugin.service(ReportService.class).orElse(null);
        if (service == null) {
            plugin.languages().send(viewer, "messages.module-disabled");
            return;
        }
        if (!plugin.permissions().require(viewer, Permissions.REPORT_MANAGE)) {
            return;
        }
        UUID assigned = mine ? viewer.getUniqueId() : null;
        CompletableFuture<Menu> future = service.repository().search(status, assigned, targetName, 300)
                .thenCombine(service.repository().metrics(),
                        (list, metrics) -> (Menu) new ReportCenterMenu(plugin, viewer, parent, list,
                                status, mine, targetName, metrics));
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected List<Report> entries() {
        return reports;
    }

    static Material material(Status status) {
        return switch (status) {
            case PENDING -> Material.PAPER;
            case IN_REVIEW -> Material.BOOK;
            case RESOLVED -> Material.LIME_DYE;
            case REJECTED -> Material.RED_DYE;
            case DUPLICATE -> Material.GRAY_DYE;
        };
    }

    @Override
    protected ItemStack icon(Report r) {
        Placeholders ph = Placeholders.of("id", String.valueOf(r.id()), "player", r.reporterName(),
                        "target", r.targetName(), "reason", r.reason(),
                        "assigned", r.assignedName() == null ? "-" : r.assignedName(), "date", DateUtil.format(r.createdAt()))
                .withRaw("status", plugin.languages().template(viewer, "report.status." + r.status().name().toLowerCase(Locale.ROOT)));
        return plugin.icons().simple(material(r.status()),
                plugin.languages().component(viewer, "gui.reports.name", ph),
                plugin.languages().components(viewer, "gui.reports.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.REPORT_MANAGE;
    }

    @Override
    protected void onEntryClick(Report r, MenuClick click) {
        ReportDetailMenu.open(plugin, viewer, this, r.id());
    }

    @Override
    protected void decorate() {
        if (metrics != null) {
            Placeholders summary = Placeholders.of(
                    "pending", String.valueOf(metrics.pending()),
                    "review", String.valueOf(metrics.inReview()),
                    "open", String.valueOf(metrics.open()),
                    "unassigned", String.valueOf(metrics.unassignedOpen()),
                    "resolved", String.valueOf(metrics.resolved()),
                    "rejected", String.valueOf(metrics.rejected()),
                    "duplicate", String.valueOf(metrics.duplicate()),
                    "avg-minutes", String.valueOf(metrics.averageResolutionMinutes()));
            put(49, plugin.icons().simple(Material.BOOK,
                    plugin.languages().component(viewer, "gui.reports.metrics-title", summary),
                    plugin.languages().components(viewer, "gui.reports.metrics-lore", summary)), null);
        }
        String statusText = status == null ? plugin.languages().raw(plugin.languages().languageOf(viewer), "gui.filter.all")
                : plugin.languages().raw(plugin.languages().languageOf(viewer), "report.status." + status.name().toLowerCase(Locale.ROOT));
        putIcon(46, "filter-status", Placeholders.of("status", statusText), Permissions.REPORT_MANAGE, "navigate",
                click -> open(plugin, viewer, parent, Cycle.next(Status.class, status), mine, targetName));
        putIcon(47, "filter-mine", Placeholders.EMPTY.withRaw("state",
                plugin.languages().template(viewer, mine ? "gui.state.on" : "gui.state.off")), Permissions.REPORT_MANAGE, "toggle",
                click -> open(plugin, viewer, parent, status, !mine, targetName));
        putIcon(52, "moderation-cases", Placeholders.EMPTY, Permissions.MODERATION_CASES_VIEW, "navigate",
                click -> ModerationCasesMenu.open(plugin, viewer, this));
        putIcon(51, "filter-player", Placeholders.of("player", targetName == null ? "-" : targetName), Permissions.REPORT_MANAGE, "navigate",
                click -> {
                    if (click.type().isRightClick()) {
                        open(plugin, viewer, parent, status, mine, null);
                    } else {
                        plugin.prompts().ask(viewer, "prompts.filter-player", Placeholders.EMPTY,
                                text -> open(plugin, viewer, parent, status, mine, text));
                    }
                });
    }
}
