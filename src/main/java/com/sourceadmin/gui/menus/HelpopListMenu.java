package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.community.HelpopRepository.Status;
import com.sourceadmin.modules.community.HelpopRepository.Ticket;
import com.sourceadmin.modules.community.HelpopService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Player: own requests only. Staff (center): every request, filtered by status and assignment. */
public final class HelpopListMenu extends PaginatedMenu<Ticket> {

    private final List<Ticket> tickets;
    private final boolean staffMode;
    private final Status status;
    private final boolean mine;

    private HelpopListMenu(SourceAdmin plugin, Player viewer, Menu parent, List<Ticket> tickets,
                           boolean staffMode, Status status, boolean mine) {
        super(plugin, viewer, staffMode ? "helpop-center" : "helpop-mine", parent);
        this.tickets = tickets;
        this.staffMode = staffMode;
        this.status = status;
        this.mine = mine;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, boolean staffMode, Status status, boolean mine) {
        HelpopService service = plugin.service(HelpopService.class).orElse(null);
        if (service == null) {
            plugin.languages().send(viewer, "messages.module-disabled");
            return;
        }
        if (staffMode && !plugin.permissions().require(viewer, Permissions.HELPOP_MANAGE)) {
            return;
        }
        if (!staffMode && !plugin.permissions().require(viewer, Permissions.HELPOP)) {
            return;
        }
        UUID player = staffMode ? null : viewer.getUniqueId();
        UUID assigned = staffMode && mine ? viewer.getUniqueId() : null;
        CompletableFuture<Menu> future = service.repository().search(status, player, assigned, 300)
                .<Menu>thenApply(list -> new HelpopListMenu(plugin, viewer, parent, list, staffMode, status, mine));
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected List<Ticket> entries() {
        return tickets;
    }

    @Override
    protected ItemStack icon(Ticket t) {
        Placeholders ph = Placeholders.of("id", String.valueOf(t.id()), "player", t.playerName(),
                        "subject", t.subject(), "priority", t.priority().name(),
                        "assigned", t.assignedName() == null ? "-" : t.assignedName(), "date", DateUtil.format(t.updatedAt()))
                .withRaw("status", plugin.languages().template(viewer, "helpop.status." + t.status().name().toLowerCase(Locale.ROOT)));
        Material material = switch (t.status()) {
            case PENDING -> Material.PAPER;
            case CLAIMED, IN_PROGRESS -> Material.BOOK;
            case RESOLVED -> Material.LIME_DYE;
            case CLOSED -> Material.GRAY_DYE;
        };
        return plugin.icons().simple(material, plugin.languages().component(viewer, "gui.helpop-list.name", ph),
                plugin.languages().components(viewer, "gui.helpop-list.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected void onEntryClick(Ticket t, MenuClick click) {
        HelpopConversationMenu.open(plugin, viewer, this, t.id());
    }

    @Override
    protected void decorate() {
        if (!staffMode) {
            return;
        }
        String statusText = status == null ? plugin.languages().raw(plugin.languages().languageOf(viewer), "gui.filter.all")
                : plugin.languages().raw(plugin.languages().languageOf(viewer), "helpop.status." + status.name().toLowerCase(Locale.ROOT));
        putIcon(46, "filter-status", Placeholders.of("status", statusText), Permissions.HELPOP_MANAGE, "navigate",
                click -> open(plugin, viewer, parent, true, Cycle.next(Status.class, status), mine));
        putIcon(47, "filter-mine", Placeholders.EMPTY.withRaw("state",
                plugin.languages().template(viewer, mine ? "gui.state.on" : "gui.state.off")), Permissions.HELPOP_MANAGE, "toggle",
                click -> open(plugin, viewer, parent, true, status, !mine));
    }
}
