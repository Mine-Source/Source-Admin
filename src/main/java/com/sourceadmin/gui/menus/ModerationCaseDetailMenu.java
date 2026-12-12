package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.community.ModerationCaseRepository.Case;
import com.sourceadmin.modules.community.ModerationCaseRepository.Comment;
import com.sourceadmin.modules.community.ModerationCaseRepository.Status;
import com.sourceadmin.modules.community.ModerationCaseService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Investigation workspace: assignment, private timeline notes, resolution and linked evidence. */
public final class ModerationCaseDetailMenu extends Menu {
    private final Case moderationCase;
    private final List<Comment> comments;
    private final List<Long> reportIds;

    private ModerationCaseDetailMenu(SourceAdmin plugin, Player viewer, Menu parent, Case moderationCase,
                                     List<Comment> comments, List<Long> reportIds) {
        super(plugin, viewer, "moderation-case-detail", parent);
        this.moderationCase = moderationCase;
        this.comments = comments;
        this.reportIds = reportIds;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, long id) {
        if (!plugin.permissions().require(viewer, Permissions.MODERATION_CASES_VIEW)) return;
        ModerationCaseService service = plugin.service(ModerationCaseService.class).orElse(null);
        if (service == null) return;
        CompletableFuture<Menu> future = service.repository().get(id).thenCompose(found -> {
            if (found.isEmpty()) return CompletableFuture.completedFuture(null);
            Case item = found.get();
            return service.repository().comments(id, 12).thenCombine(service.repository().linkedReports(id),
                    (notes, reports) -> (Menu) new ModerationCaseDetailMenu(plugin, viewer, parent, item, notes, reports));
        });
        plugin.menus().openAsync(viewer, future);
    }

    @Override protected int rows() { return 4; }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "moderation.case.gui.detail-title",
                Placeholders.of("id", String.valueOf(moderationCase.id())));
    }

    private void reopen() { open(plugin, viewer, parent, moderationCase.id()); }

    @Override
    protected void build() {
        Placeholders ph = Placeholders.of("id", String.valueOf(moderationCase.id()),
                "target", moderationCase.targetName(), "title", moderationCase.title(),
                "status", moderationCase.status().name(),
                "assigned", moderationCase.assignedName() == null ? "-" : moderationCase.assignedName(),
                "created-by", moderationCase.createdByName(), "created", DateUtil.format(moderationCase.createdAt()),
                "updated", DateUtil.format(moderationCase.updatedAt()),
                "resolution", moderationCase.resolution() == null ? "-" : moderationCase.resolution(),
                "reports", String.valueOf(reportIds.size()));
        put(4, plugin.icons().build(viewer, "moderation-case-info", ph), null);

        item("assign", "moderation-case-assign", ph, 10, "navigate", Permissions.MODERATION_CASES_MANAGE,
                click -> plugin.service(ModerationCaseService.class)
                        .ifPresent(service -> service.assign(viewer, moderationCase.id(), this::reopen)));
        item("note", "moderation-case-note", ph, 11, "navigate", Permissions.MODERATION_CASES_MANAGE,
                click -> plugin.prompts().ask(viewer, "prompts.moderation-case-note", ph, text ->
                        plugin.service(ModerationCaseService.class)
                                .ifPresent(service -> service.comment(viewer, moderationCase.id(), text, this::reopen))));
        item("resolve", "moderation-case-resolve", ph, 12, "success", Permissions.MODERATION_CASES_MANAGE,
                click -> plugin.prompts().ask(viewer, "prompts.moderation-case-resolution", ph, text ->
                        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "case-resolve", ph,
                                Permissions.MODERATION_CASES_MANAGE, actor ->
                                        plugin.service(ModerationCaseService.class).ifPresent(service ->
                                                service.resolve(actor, moderationCase.id(), Status.RESOLVED, text, this::reopen))))));
        item("attach", "moderation-case-attach", ph, 14, "navigate", Permissions.MODERATION_CASES_MANAGE,
                click -> plugin.prompts().ask(viewer, "prompts.moderation-case-attachment", ph, input -> {
                    String[] parts = input.split("\\|", 2);
                    if (parts.length != 2) {
                        plugin.languages().send(viewer, "moderation.case.msg.attachment-invalid");
                        return;
                    }
                    String label = parts[0].trim();
                    String url = parts[1].trim();
                    plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "case-attachment",
                            Placeholders.of("id", String.valueOf(moderationCase.id()), "label", label, "url", url),
                            Permissions.MODERATION_CASES_MANAGE, actor ->
                                    plugin.service(ModerationCaseService.class).ifPresent(service ->
                                            service.attachEvidence(actor, moderationCase.id(), label, url, this::reopen))));
                }));
        item("close", "moderation-case-close", ph, 13, "navigate", Permissions.MODERATION_CASES_MANAGE,
                click -> plugin.prompts().ask(viewer, "prompts.moderation-case-resolution", ph, text ->
                        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "case-close", ph,
                                Permissions.MODERATION_CASES_MANAGE, actor ->
                                        plugin.service(ModerationCaseService.class).ifPresent(service ->
                                                service.resolve(actor, moderationCase.id(), Status.CLOSED, text, this::reopen))))));

        List<Component> noteLines = comments.stream().map(note ->
                plugin.languages().component(viewer, "moderation.case.gui.note-line",
                        Placeholders.of("author", note.authorName(), "text", note.text(),
                                "date", DateUtil.format(note.createdAt())))).toList();
        if (noteLines.isEmpty()) noteLines = List.of(plugin.languages().component(viewer, "moderation.case.gui.no-notes"));
        put(15, plugin.icons().simple(Material.WRITABLE_BOOK,
                plugin.languages().component(viewer, "moderation.case.gui.notes-title"), noteLines), null);

        item("attachments", "moderation-case-attachments", Placeholders.of("id", String.valueOf(moderationCase.id())),
                20, "navigate", Permissions.MODERATION_CASES_VIEW,
                click -> plugin.service(ModerationCaseService.class).ifPresent(service ->
                        service.showEvidence(viewer, moderationCase.id())));

        if (!reportIds.isEmpty()) {
            item("evidence", "moderation-case-evidence", Placeholders.of("count", String.valueOf(reportIds.size())),
                    19, "navigate", Permissions.MODERATION_CASES_VIEW,
                    click -> ReportDetailMenu.open(plugin, viewer, this, reportIds.getFirst()));
        }
        back(31);
    }
}
