package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.community.ReportRepository.Comment;
import com.sourceadmin.modules.community.ReportRepository.Report;
import com.sourceadmin.modules.community.ReportRepository.Status;
import com.sourceadmin.modules.community.ReportService;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One report: review actions, comments and shortcuts to the reported player. */
public final class ReportDetailMenu extends Menu {

    private final Report report;
    private final List<Comment> comments;

    private ReportDetailMenu(SourceAdmin plugin, Player viewer, Menu parent, Report report, List<Comment> comments) {
        super(plugin, viewer, "report-detail", parent);
        this.report = report;
        this.comments = comments;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, long id) {
        ReportService service = plugin.service(ReportService.class).orElse(null);
        if (service == null) {
            return;
        }
        var future = service.repository().get(id).thenCompose(found -> found.isEmpty()
                ? java.util.concurrent.CompletableFuture.<Menu>completedFuture(null)
                : service.repository().comments(id, 10).<Menu>thenApply(c -> new ReportDetailMenu(plugin, viewer, parent, found.get(), c)));
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.report-detail.title", Placeholders.of("id", String.valueOf(report.id())));
    }

    private void reopen() {
        open(plugin, viewer, parent, report.id());
    }

    private void status(Status newStatus, boolean askNote) {
        ReportService service = plugin.service(ReportService.class).orElse(null);
        if (service == null) {
            return;
        }
        if (askNote) {
            plugin.prompts().ask(viewer, "prompts.report-resolution", Placeholders.EMPTY,
                    text -> service.setStatus(viewer, report.id(), newStatus, text, this::reopen));
        } else {
            service.setStatus(viewer, report.id(), newStatus, null, this::reopen);
        }
    }

    @Override
    protected void build() {
        Placeholders ph = Placeholders.of("id", String.valueOf(report.id()), "player", report.reporterName(),
                        "target", report.targetName(), "reason", report.reason(),
                        "description", report.description() == null ? "-" : report.description(),
                        "assigned", report.assignedName() == null ? "-" : report.assignedName(),
                        "date", DateUtil.format(report.createdAt()),
                        "world", report.world() == null ? "-" : report.world(),
                        "resolution", report.resolution() == null ? "-" : report.resolution())
                .withRaw("status", plugin.languages().template(viewer, "report.status." + report.status().name().toLowerCase(Locale.ROOT)));
        put(4, plugin.icons().build(viewer, "report-info", ph), null);

        item("claim", "report-claim", ph, 10, "navigate", Permissions.REPORT_MANAGE, click ->
                plugin.service(ReportService.class).ifPresent(s -> s.claim(viewer, report.id(), this::reopen)));
        item("resolve", "report-resolve", ph, 11, "success", Permissions.REPORT_MANAGE, click -> status(Status.RESOLVED, true));
        item("reject", "report-reject", ph, 12, "navigate", Permissions.REPORT_MANAGE, click -> status(Status.REJECTED, true));
        item("duplicate", "report-duplicate", ph, 13, "navigate", Permissions.REPORT_MANAGE, click -> status(Status.DUPLICATE, false));
        item("comment", "report-comment", ph, 14, "navigate", Permissions.REPORT_MANAGE, click ->
                plugin.prompts().ask(viewer, "prompts.report-comment", Placeholders.EMPTY, text ->
                        plugin.service(ReportService.class).ifPresent(s -> s.comment(viewer, report.id(), text, this::reopen))));
        item("case", "moderation-case-create", ph, 16, "navigate", Permissions.MODERATION_CASES_MANAGE, click ->
                plugin.prompts().ask(viewer, "prompts.moderation-case-title", ph, title ->
                        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "case-create",
                                Placeholders.of("id", String.valueOf(report.id()), "title", title.trim()),
                                Permissions.MODERATION_CASES_MANAGE, actor ->
                                        plugin.service(com.sourceadmin.modules.community.ModerationCaseService.class)
                                                .ifPresent(service -> service.createFromReport(actor, report.id(), title,
                                                        () -> ModerationCasesMenu.open(plugin, viewer, this)))))));

        List<Component> lines = new ArrayList<>();
        for (Comment c : comments) {
            lines.add(plugin.languages().component(viewer, "gui.report-detail.comment-line",
                    Placeholders.of("author", c.authorName(), "text", c.text(), "date", DateUtil.format(c.createdAt()))));
        }
        if (lines.isEmpty()) {
            lines.add(plugin.languages().component(viewer, "gui.report-detail.no-comments"));
        }
        put(15, plugin.icons().simple(Material.WRITABLE_BOOK,
                plugin.languages().component(viewer, "gui.report-detail.comments-name"), lines), null);

        item("teleport", "report-teleport", ph, 19, "navigate", Permissions.PLAYER_TELEPORT, click -> teleport());
        item("profile", "report-profile", ph, 20, "navigate", Permissions.PLAYER_VIEW, click -> profile());
        if (module("coreprotect") && plugin.permissions().has(viewer, Permissions.COREPROTECT_LOOKUP)) {
            item("coreprotect", "coreprotect-history", ph, 22, "navigate", Permissions.COREPROTECT_LOOKUP,
                    click -> CoreProtectHistoryMenu.open(plugin, viewer, this,
                            new Target(report.targetUuid(), report.targetName(),
                                    plugin.getServer().getPlayer(report.targetUuid()) != null)));
        }
        if (module("punishments")) {
            item("punish", "player-punish", ph, 21, "navigate", Permissions.PUNISH_WARN, click -> plugin.menus().open(viewer,
                    new PunishMenu(plugin, viewer, this, new Target(report.targetUuid(), report.targetName(),
                            plugin.getServer().getPlayer(report.targetUuid()) != null))));
        }
        back(31);
    }

    private void teleport() {
        PlayerToolsService tools = plugin.service(PlayerToolsService.class).orElse(null);
        if (tools == null) {
            plugin.languages().send(viewer, "messages.module-disabled");
            return;
        }
        Player online = plugin.getServer().getPlayer(report.targetUuid());
        if (online != null) {
            tools.teleportTo(viewer, online);
            return;
        }
        World world = report.world() == null ? null : plugin.getServer().getWorld(report.world());
        if (world == null || !report.hasLocation()) {
            plugin.languages().send(viewer, "report.msg.no-location");
            return;
        }
        // Falls back to the location saved when the report was filed (the player is no longer online).
        tools.teleportToLocation(viewer, new Location(world, report.x(), report.y(), report.z()), viewer);
    }

    private void profile() {
        Player online = plugin.getServer().getPlayer(report.targetUuid());
        if (online != null) {
            plugin.menus().open(viewer, new PlayerMenu(plugin, viewer, this, online));
        } else {
            plugin.menus().open(viewer, new ProfileMenu(plugin, viewer, this,
                    new Target(report.targetUuid(), report.targetName(), false)));
        }
    }
}
