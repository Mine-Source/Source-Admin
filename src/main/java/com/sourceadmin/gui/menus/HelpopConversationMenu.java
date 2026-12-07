package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.community.HelpopRepository.Message;
import com.sourceadmin.modules.community.HelpopRepository.Status;
import com.sourceadmin.modules.community.HelpopRepository.Ticket;
import com.sourceadmin.modules.community.HelpopService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Private conversation of one request, with reply and staff actions. Shows the latest 12 messages. */
public final class HelpopConversationMenu extends Menu {

    private final Ticket ticket;
    private final List<Message> messages;

    private HelpopConversationMenu(SourceAdmin plugin, Player viewer, Menu parent, Ticket ticket, List<Message> messages) {
        super(plugin, viewer, "helpop-conversation", parent);
        this.ticket = ticket;
        this.messages = messages;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, long id) {
        HelpopService service = plugin.service(HelpopService.class).orElse(null);
        if (service == null) {
            return;
        }
        var future = service.repository().get(id).thenCompose(found -> {
            if (found.isEmpty()) {
                return java.util.concurrent.CompletableFuture.<Menu>completedFuture(null);
            }
            Ticket ticket = found.get();
            boolean staff = viewer.hasPermission(Permissions.HELPOP_MANAGE);
            if (!staff && !ticket.playerUuid().equals(viewer.getUniqueId())) {
                return java.util.concurrent.CompletableFuture.<Menu>completedFuture(null);
            }
            if (ticket.playerUuid().equals(viewer.getUniqueId())) {
                service.repository().markSeen(id);
            }
            return service.repository().messages(id, 12).<Menu>thenApply(list -> new HelpopConversationMenu(plugin, viewer, parent, ticket, list));
        });
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.helpop-conversation.title", Placeholders.of("id", String.valueOf(ticket.id())));
    }

    private void reopen() {
        open(plugin, viewer, parent, ticket.id());
    }

    private void setStatus(Status status) {
        plugin.service(HelpopService.class).ifPresent(s -> s.setStatus(viewer, ticket.id(), status, this::reopen));
    }

    @Override
    protected void build() {
        Placeholders ph = Placeholders.of("id", String.valueOf(ticket.id()), "player", ticket.playerName(),
                        "priority", ticket.priority().name(), "assigned", ticket.assignedName() == null ? "-" : ticket.assignedName(),
                        "date", DateUtil.format(ticket.createdAt()))
                .withRaw("status", plugin.languages().template(viewer, "helpop.status." + ticket.status().name().toLowerCase(Locale.ROOT)));
        put(4, plugin.icons().build(viewer, "helpop-info", ph), null);

        List<Component> lines = new ArrayList<>();
        for (Message m : messages) {
            lines.add(plugin.languages().component(viewer, m.staff() ? "gui.helpop-conversation.line-staff" : "gui.helpop-conversation.line-player",
                    Placeholders.of("author", m.authorName(), "text", m.text())));
        }
        put(13, plugin.icons().simple(Material.WRITTEN_BOOK,
                plugin.languages().component(viewer, "gui.helpop-conversation.messages-name"), lines), null);

        boolean staff = viewer.hasPermission(Permissions.HELPOP_MANAGE);
        boolean owner = ticket.playerUuid().equals(viewer.getUniqueId());
        if ((owner && ticket.open()) || staff) {
            putIcon(11, "helpop-reply", ph, null, "navigate", click ->
                    plugin.prompts().ask(viewer, "prompts.helpop-reply", Placeholders.EMPTY, text ->
                            plugin.service(HelpopService.class).ifPresent(s -> s.reply(viewer, ticket.id(), text, this::reopen))));
        }
        if (owner && ticket.status() == Status.PENDING) {
            putIcon(15, "helpop-cancel", ph, Permissions.HELPOP, "navigate", click ->
                    plugin.service(HelpopService.class).ifPresent(s -> s.cancel(viewer, ticket.id(), this::goBack)));
        }
        if (staff) {
            item("claim", "helpop-claim", ph, 19, "navigate", Permissions.HELPOP_MANAGE, click ->
                    plugin.service(HelpopService.class).ifPresent(s -> s.claim(viewer, ticket.id(), this::reopen)));
            item("progress", "helpop-progress", ph, 20, "navigate", Permissions.HELPOP_MANAGE, click -> setStatus(Status.IN_PROGRESS));
            item("resolve", "helpop-resolve", ph, 21, "success", Permissions.HELPOP_MANAGE, click -> setStatus(Status.RESOLVED));
            item("close", "helpop-close", ph, 22, "navigate", Permissions.HELPOP_MANAGE, click -> setStatus(Status.CLOSED));
        }
        back(31);
    }
}
