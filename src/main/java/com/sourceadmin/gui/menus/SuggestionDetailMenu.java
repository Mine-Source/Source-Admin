package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.community.SuggestionRepository.Comment;
import com.sourceadmin.modules.community.SuggestionRepository.Status;
import com.sourceadmin.modules.community.SuggestionRepository.Suggestion;
import com.sourceadmin.modules.community.SuggestionService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Staff view of a suggestion: votes, status changes (with a public response) and internal comments. */
public final class SuggestionDetailMenu extends Menu {

    private final Suggestion suggestion;
    private final List<Comment> comments;

    private SuggestionDetailMenu(SourceAdmin plugin, Player viewer, Menu parent, Suggestion suggestion, List<Comment> comments) {
        super(plugin, viewer, "suggest-detail", parent);
        this.suggestion = suggestion;
        this.comments = comments;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, long id) {
        SuggestionService service = plugin.service(SuggestionService.class).orElse(null);
        if (service == null) {
            return;
        }
        var future = service.repository().get(id).thenCompose(found -> found.isEmpty()
                ? java.util.concurrent.CompletableFuture.<Menu>completedFuture(null)
                : service.repository().comments(id, 10)
                .<Menu>thenApply(c -> new SuggestionDetailMenu(plugin, viewer, parent, found.get(), c)));
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.suggest-detail.title", Placeholders.of("id", String.valueOf(suggestion.id())));
    }

    private void reopen() {
        open(plugin, viewer, parent, suggestion.id());
    }

    private void status(Status status, boolean askResponse) {
        SuggestionService service = plugin.service(SuggestionService.class).orElse(null);
        if (service == null) {
            return;
        }
        if (askResponse) {
            plugin.prompts().ask(viewer, "prompts.suggestion-response", Placeholders.EMPTY,
                    text -> service.setStatus(viewer, suggestion.id(), status, text, this::reopen));
        } else {
            service.setStatus(viewer, suggestion.id(), status, null, this::reopen);
        }
    }

    @Override
    protected void build() {
        Placeholders ph = Placeholders.of("id", String.valueOf(suggestion.id()), "player", suggestion.authorName(),
                        "text", suggestion.text(), "category", suggestion.category(), "votes", String.valueOf(suggestion.votes()),
                        "response", suggestion.response() == null ? "-" : suggestion.response(),
                        "date", DateUtil.format(suggestion.createdAt()))
                .withRaw("status", plugin.languages().template(viewer, "suggest.status." + suggestion.status().name().toLowerCase(Locale.ROOT)));
        put(4, plugin.icons().build(viewer, "suggest-info", ph), null);
        String perm = Permissions.SUGGEST_MANAGE;
        item("review", "suggest-review", ph, 10, "navigate", perm, click -> status(Status.UNDER_REVIEW, false));
        item("approve", "suggest-approve", ph, 11, "success", perm, click -> status(Status.APPROVED, true));
        item("reject", "suggest-reject", ph, 12, "navigate", perm, click -> status(Status.REJECTED, true));
        item("plan", "suggest-plan", ph, 13, "navigate", perm, click -> status(Status.PLANNED, true));
        item("implement", "suggest-implement", ph, 14, "success", perm, click -> status(Status.IMPLEMENTED, true));
        item("comment", "suggest-comment", ph, 16, "navigate", perm, click ->
                plugin.prompts().ask(viewer, "prompts.suggestion-comment", Placeholders.EMPTY, text ->
                        plugin.service(SuggestionService.class).ifPresent(s -> s.comment(viewer, suggestion.id(), text, this::reopen))));

        List<Component> lines = new ArrayList<>();
        for (Comment c : comments) {
            lines.add(plugin.languages().component(viewer, "gui.suggest-detail.comment-line",
                    Placeholders.of("author", c.authorName(), "text", c.text())));
        }
        if (lines.isEmpty()) {
            lines.add(plugin.languages().component(viewer, "gui.suggest-detail.no-comments"));
        }
        put(22, plugin.icons().simple(Material.WRITABLE_BOOK,
                plugin.languages().component(viewer, "gui.suggest-detail.comments-name"), lines), null);
        back(31);
    }
}
