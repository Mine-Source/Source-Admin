package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.community.SuggestionRepository.Status;
import com.sourceadmin.modules.community.SuggestionRepository.Suggestion;
import com.sourceadmin.modules.community.SuggestionService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** PUBLIC: vote by clicking. MINE: your suggestions. STAFF: all suggestions, filter by status, click for details. */
public final class SuggestionListMenu extends PaginatedMenu<Suggestion> {

    public enum Mode { PUBLIC, MINE, STAFF }

    private final List<Suggestion> suggestions;
    private final Mode mode;
    private final Status status;

    private SuggestionListMenu(SourceAdmin plugin, Player viewer, Menu parent, List<Suggestion> suggestions, Mode mode, Status status) {
        super(plugin, viewer, "suggest-" + mode.name().toLowerCase(Locale.ROOT), parent);
        this.suggestions = suggestions;
        this.mode = mode;
        this.status = status;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, Mode mode, Status status) {
        SuggestionService service = plugin.service(SuggestionService.class).orElse(null);
        if (service == null) {
            plugin.languages().send(viewer, "messages.module-disabled");
            return;
        }
        if (mode == Mode.STAFF && !plugin.permissions().require(viewer, Permissions.SUGGEST_MANAGE)) {
            return;
        }
        if (mode != Mode.STAFF && !plugin.permissions().require(viewer, Permissions.SUGGEST)) {
            return;
        }
        CompletableFuture<List<Suggestion>> data = switch (mode) {
            case PUBLIC -> service.repository().search(service.publicStatuses(), null, 300);
            case MINE -> service.repository().search(null, viewer.getUniqueId(), 300);
            case STAFF -> service.repository().search(status == null ? null : List.of(status), null, 300);
        };
        CompletableFuture<Menu> future = data.<Menu>thenApply(list -> new SuggestionListMenu(plugin, viewer, parent, list, mode, status));
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected List<Suggestion> entries() {
        return suggestions;
    }

    static Material material(Status status) {
        return switch (status) {
            case PENDING -> Material.PAPER;
            case UNDER_REVIEW -> Material.BOOK;
            case APPROVED -> Material.LIME_DYE;
            case REJECTED -> Material.RED_DYE;
            case PLANNED -> Material.CLOCK;
            case IMPLEMENTED -> Material.EMERALD;
        };
    }

    @Override
    protected ItemStack icon(Suggestion s) {
        Placeholders ph = Placeholders.of("id", String.valueOf(s.id()), "player", s.authorName(), "text", s.text(),
                        "category", s.category(), "votes", String.valueOf(s.votes()),
                        "response", s.response() == null ? "-" : s.response(), "date", DateUtil.format(s.createdAt()))
                .withRaw("status", plugin.languages().template(viewer, "suggest.status." + s.status().name().toLowerCase(Locale.ROOT)));
        boolean voting = mode == Mode.PUBLIC && plugin.service(SuggestionService.class).map(SuggestionService::votingEnabled).orElse(false);
        return plugin.icons().simple(material(s.status()), plugin.languages().component(viewer, "gui.suggest-list.name", ph),
                plugin.languages().components(viewer, voting ? "gui.suggest-list.lore-vote" : "gui.suggest-list.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return mode != Mode.MINE;
    }

    @Override
    protected void onEntryClick(Suggestion s, MenuClick click) {
        if (mode == Mode.STAFF) {
            SuggestionDetailMenu.open(plugin, viewer, this, s.id());
            return;
        }
        plugin.service(SuggestionService.class).ifPresent(service -> service.vote(viewer, s.id(),
                () -> open(plugin, viewer, parent, mode, status)));
    }

    @Override
    protected void decorate() {
        if (mode != Mode.STAFF) {
            return;
        }
        String statusText = status == null ? plugin.languages().raw(plugin.languages().languageOf(viewer), "gui.filter.all")
                : plugin.languages().raw(plugin.languages().languageOf(viewer), "suggest.status." + status.name().toLowerCase(Locale.ROOT));
        putIcon(46, "filter-status", Placeholders.of("status", statusText), Permissions.SUGGEST_MANAGE, "navigate",
                click -> open(plugin, viewer, parent, mode, Cycle.next(Status.class, status)));
    }
}
