package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.punishments.Punishment;
import com.sourceadmin.modules.punishments.PunishmentService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Punishment history (latest 200 entries). Clicking an effective ban or mute offers to revoke it. */
public final class PunishmentHistoryMenu extends PaginatedMenu<Punishment> {

    private final Target target;
    private final List<Punishment> history;

    private PunishmentHistoryMenu(SourceAdmin plugin, Player viewer, Menu parent, Target target, List<Punishment> history) {
        super(plugin, viewer, "history", parent);
        this.target = target;
        this.history = history;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, Target target) {
        PunishmentService service = plugin.service(PunishmentService.class).orElse(null);
        if (service == null) {
            plugin.languages().send(viewer, "messages.module-disabled");
            return;
        }
        if (!plugin.permissions().require(viewer, Permissions.PUNISH_HISTORY)) {
            return;
        }
        CompletableFuture<Menu> future = service.history(target.uuid(), 200)
                .<Menu>thenApply(list -> new PunishmentHistoryMenu(plugin, viewer, parent, target, list));
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.history.title", Placeholders.of("player", target.name()));
    }

    @Override
    protected List<Punishment> entries() {
        return history;
    }

    private static Material material(Punishment.Type type) {
        return switch (type) {
            case BAN -> Material.BARRIER;
            case MUTE -> Material.NOTE_BLOCK;
            case KICK -> Material.LEATHER_BOOTS;
            case WARN -> Material.YELLOW_BANNER;
        };
    }

    @Override
    protected ItemStack icon(Punishment p) {
        long now = System.currentTimeMillis();
        boolean revocable = p.type() == Punishment.Type.BAN || p.type() == Punishment.Type.MUTE;
        boolean revoked = revocable && (p.revokedAt() != null
                || (!p.active() && (p.expiresAt() == null || p.expiresAt() > now)));
        String statusKey = revoked ? "gui.history.status-revoked"
                : p.effective(now) && revocable ? "gui.history.status-active"
                : revocable ? "gui.history.status-expired" : "gui.history.status-none";
        Placeholders ph = Placeholders.of("type", p.type().name(), "reason", p.reason(), "by", p.actorName(),
                "id", String.valueOf(p.id()), "date", DateUtil.format(p.createdAt()),
                "expires", p.expiresAt() == null ? plugin.languages().raw(plugin.languages().languageOf(viewer),
                        "gui.punish-reasons.permanent") : DateUtil.format(p.expiresAt()),
                "revoked-by", p.revokedBy() == null ? "-" : p.revokedBy())
                .withRaw("status", plugin.languages().template(viewer, statusKey));
        return plugin.icons().simple(material(p.type()),
                plugin.languages().component(viewer, "gui.history.name", ph),
                plugin.languages().components(viewer, "gui.history.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected void onEntryClick(Punishment p, MenuClick click) {
        if (!p.effective(System.currentTimeMillis())
                || (p.type() != Punishment.Type.BAN && p.type() != Punishment.Type.MUTE)) {
            return;
        }
        boolean ban = p.type() == Punishment.Type.BAN;
        String permission = ban ? Permissions.PUNISH_UNBAN : Permissions.PUNISH_UNMUTE;
        if (!plugin.permissions().has(viewer, permission)) {
            return;
        }
        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, ban ? "unban" : "unmute",
                Placeholders.of("player", target.name()), permission,
                player -> plugin.service(PunishmentService.class).ifPresent(s -> s.revoke(player, target, p.type(), ""))));
    }
}
