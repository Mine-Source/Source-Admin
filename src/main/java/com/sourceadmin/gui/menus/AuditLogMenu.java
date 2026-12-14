package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.database.repository.AuditEntry;
import com.sourceadmin.database.repository.AuditRepository;
import com.sourceadmin.database.repository.AuditRepository.Filter;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.audit.AuditService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.PlatformText;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * Audit log viewer with real SQL pagination (36 entries per page). Filter by administrator, target
 * player, action prefix and UTC date range; click an entry for details in chat; export the filtered
 * rows to a CSV file.
 */
public final class AuditLogMenu extends Menu {

    private static final int PAGE_SIZE = 36;
    private static final int EXPORT_MAX = 5000;

    private final List<AuditEntry> entries;
    private final Filter filter;
    private final int page;
    private final long total;

    private AuditLogMenu(SourceAdmin plugin, Player viewer, Menu parent, List<AuditEntry> entries, Filter filter, int page, long total) {
        super(plugin, viewer, "logs", parent);
        this.entries = entries;
        this.filter = filter;
        this.page = page;
        this.total = total;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, Filter filter, int page) {
        AuditService service = plugin.audit().orElse(null);
        if (service == null) {
            plugin.languages().send(viewer, "messages.module-disabled");
            return;
        }
        if (!plugin.permissions().require(viewer, Permissions.LOGS_VIEW)) {
            return;
        }
        AuditRepository repository = service.repository();
        CompletableFuture<Menu> future = repository.count(filter).thenCompose(total -> {
            int pages = (int) Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
            int safePage = Math.max(0, Math.min(page, pages - 1));
            return repository.search(filter, safePage, PAGE_SIZE)
                    .<Menu>thenApply(list -> new AuditLogMenu(plugin, viewer, parent, list, filter, safePage, total));
        });
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected int rows() {
        return 6;
    }

    private int pages() {
        return (int) Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    private void reload(Filter newFilter, int newPage) {
        open(plugin, viewer, parent, newFilter, newPage);
    }

    @Override
    protected void build() {
        for (int i = 0; i < entries.size() && i < PAGE_SIZE; i++) {
            final AuditEntry entry = entries.get(i);
            Placeholders ph = Placeholders.of("id", String.valueOf(entry.id()), "action", entry.action(),
                    "actor", entry.actorName(), "date", DateUtil.format(entry.timestamp()),
                    "details", entry.details() == null ? "-" : entry.details());
            ItemStack icon = plugin.icons().simple(Material.PAPER, plugin.languages().component(viewer, "gui.logs.name", ph),
                    plugin.languages().components(viewer, "gui.logs.lore", ph));
            put(i, icon, new com.sourceadmin.gui.MenuButton(click -> details(entry), Permissions.LOGS_VIEW, "navigate"));
        }

        String l = Permissions.LOGS_VIEW;
        Placeholders nav = Placeholders.of("page", String.valueOf(page + 1), "pages", String.valueOf(pages()),
                "total", String.valueOf(total));
        if (page > 0) {
            putIcon(plugin.layout().paginatedSlot("previous", 45), "nav-previous",
                    Placeholders.of("page", String.valueOf(page), "pages", String.valueOf(pages())), l, "navigate",
                    click -> reload(filter, page - 1));
        }
        if (page < pages() - 1) {
            putIcon(plugin.layout().paginatedSlot("next", 53), "nav-next",
                    Placeholders.of("page", String.valueOf(page + 2), "pages", String.valueOf(pages())), l, "navigate",
                    click -> reload(filter, page + 1));
        }
        put(plugin.layout().paginatedSlot("indicator", 49), plugin.icons().build(viewer, "nav-indicator", nav), null);
        putIcon(plugin.layout().paginatedSlot("close", 50), "nav-close", Placeholders.EMPTY, null, "navigate",
                click -> viewer.closeInventory());
        if (parent != null) {
            putIcon(plugin.layout().paginatedSlot("back", 48), "nav-back", Placeholders.EMPTY, null, "navigate", click -> goBack());
        }

        putIcon(37, "logs-filter-actor", Placeholders.of("value", filter.console() ? "CONSOLE" : filter.actor() == null ? "-" : filter.actor().toString()),
                l, "navigate", click -> askPlayer("prompts.logs-actor", true));
        putIcon(38, "logs-filter-target", Placeholders.of("value", filter.target() == null ? "-" : filter.target().toString()),
                l, "navigate", click -> askPlayer("prompts.logs-target", false));
        putIcon(39, "logs-filter-action", Placeholders.of("value", filter.actionPrefix() == null ? "-" : filter.actionPrefix()),
                l, "navigate", click -> plugin.prompts().ask(viewer, "prompts.logs-action", Placeholders.EMPTY, text ->
                        reload(new Filter(filter.actor(), filter.console(), filter.target(), text.trim(), filter.from(), filter.to()), 0)));
        putIcon(40, "logs-filter-date", Placeholders.of("value", (filter.from() == null ? "-" : DateUtil.format(filter.from()))
                + " / " + (filter.to() == null ? "-" : DateUtil.format(filter.to()))), l, "navigate",
                click -> plugin.prompts().ask(viewer, "prompts.logs-date", Placeholders.EMPTY, this::applyDates));
        putIcon(42, "logs-clear", Placeholders.EMPTY, l, "navigate",
                click -> reload(Filter.ANY, 0));
        putIcon(43, "logs-export", Placeholders.of("max", String.valueOf(EXPORT_MAX)),
                Permissions.LOGS_EXPORT, "navigate", click -> export());
    }

    private void askPlayer(String promptKey, boolean actor) {
        plugin.prompts().ask(viewer, promptKey, Placeholders.EMPTY, text -> {
            if (actor && text.equalsIgnoreCase("console")) {
                reload(new Filter(null, true, filter.target(), filter.actionPrefix(), filter.from(), filter.to()), 0);
                return;
            }
            plugin.lookup().resolve(text).whenComplete((target, error) -> plugin.sync(() -> {
                if (error != null || target.isEmpty()) {
                    plugin.languages().send(viewer, "punish.msg.unknown-player", Placeholders.of("player", text));
                    return;
                }
                Filter next = actor
                        ? new Filter(target.get().uuid(), false, filter.target(), filter.actionPrefix(), filter.from(), filter.to())
                        : new Filter(filter.actor(), filter.console(), target.get().uuid(), filter.actionPrefix(), filter.from(), filter.to());
                reload(next, 0);
            }));
        });
    }

    /** Input: "yyyy-MM-dd" or "yyyy-MM-dd yyyy-MM-dd" (UTC, inclusive). */
    private void applyDates(String text) {
        String[] parts = text.trim().split("\\s+");
        try {
            Long from = LocalDate.parse(parts[0]).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
            Long to = parts.length > 1
                    ? LocalDate.parse(parts[1]).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() - 1
                    : null;
            reload(new Filter(filter.actor(), filter.console(), filter.target(), filter.actionPrefix(), from, to), 0);
        } catch (DateTimeParseException ex) {
            plugin.languages().send(viewer, "logs.msg.bad-date");
        }
    }

    private void details(AuditEntry e) {
        PlatformText.send(viewer, plugin.languages().component(viewer, "logs.msg.detail", Placeholders.of(
                "id", String.valueOf(e.id()), "date", DateUtil.format(e.timestamp()), "actor", e.actorName(),
                "actor-uuid", e.actorUuid() == null ? "-" : e.actorUuid().toString(), "action", e.action(),
                "target", e.targetUuid() == null ? "-" : e.targetUuid().toString(),
                "details", e.details() == null ? "-" : e.details())));
    }

    private void export() {
        AuditService service = plugin.audit().orElse(null);
        if (service == null || !plugin.permissions().require(viewer, Permissions.LOGS_EXPORT)) {
            return;
        }
        final Filter current = filter;
        service.repository().search(current, 0, EXPORT_MAX).whenComplete((rows, error) -> {
            if (error != null) {
                plugin.sync(() -> plugin.languages().send(viewer, "messages.internal-error"));
                return;
            }
            File folder = new File(plugin.getDataFolder(), "exports");
            File file = new File(folder, "audit-" + System.currentTimeMillis() + ".csv");
            try {
                Files.createDirectories(folder.toPath());
                List<String> lines = new ArrayList<>();
                lines.add("id,timestamp_utc,actor_uuid,actor_name,action,target_uuid,details");
                for (AuditEntry e : rows) {
                    lines.add(e.id() + "," + csv(DateUtil.format(e.timestamp())) + "," + csv(String.valueOf(e.actorUuid() == null ? "" : e.actorUuid()))
                            + "," + csv(e.actorName()) + "," + csv(e.action()) + ","
                            + csv(e.targetUuid() == null ? "" : e.targetUuid().toString()) + "," + csv(e.details() == null ? "" : e.details()));
                }
                Files.write(file.toPath(), lines, StandardCharsets.UTF_8);
                plugin.sync(() -> {
                    plugin.languages().send(viewer, "logs.msg.exported", Placeholders.of("file", "exports/" + file.getName(),
                            "count", String.valueOf(rows.size())));
                    plugin.audit().ifPresent(a -> a.log(viewer, "logs.export", null, file.getName() + " " + rows.size() + " rows"));
                });
            } catch (IOException ex) {
                plugin.getLogger().log(Level.WARNING, "Could not export the audit log", ex);
                plugin.sync(() -> plugin.languages().send(viewer, "messages.internal-error"));
            }
        });
    }

    /** CSV-safe field; leading = + - @ are neutralised to avoid spreadsheet formula injection. */
    private static String csv(String value) {
        String text = value == null ? "" : value;
        int first = 0;
        while (first < text.length() && Character.isWhitespace(text.charAt(first))) {
            first++;
        }
        if (first < text.length() && ("=+-@".indexOf(text.charAt(first)) >= 0
                || text.charAt(first) == '\t' || text.charAt(first) == '\r')) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.logs.title", Placeholders.of("total", String.valueOf(total)));
    }
}
