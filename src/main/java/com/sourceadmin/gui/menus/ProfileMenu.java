package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.gui.Heads;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import com.sourceadmin.gui.MenuButton;

/**
 * Profile of a player who is not online. It is read-only for inventories (offline inventories are
 * never modified: there is no safe, compatible way to do it) and offers punishments, history and notes.
 */
public final class ProfileMenu extends Menu {

    private final Target target;

    public ProfileMenu(SourceAdmin plugin, Player viewer, Menu parent, Target target) {
        super(plugin, viewer, "profile", parent);
        this.target = target;
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.profile.title", Placeholders.of("player", target.name()));
    }

    @Override
    protected void build() {
        OfflinePlayer offline = plugin.getServer().getOfflinePlayer(target.uuid());
        ItemStack info = plugin.icons().build(viewer, "profile-info", Placeholders.of(
                "player", target.name(), "uuid", target.uuid().toString(),
                "first", DateUtil.format(offline.getFirstPlayed()),
                "last", DateUtil.format(offline.getLastPlayed())));
        put(4, Heads.withOwner(info, offline), null);
        Placeholders who = Placeholders.of("player", target.name());
        if (module("punishments")) {
            item("punish", "player-punish", who, 11, "navigate", Permissions.PUNISH_WARN,
                    click -> plugin.menus().open(viewer, new PunishMenu(plugin, viewer, this, target)));
            item("history", "player-history", who, 13, "navigate", Permissions.PUNISH_HISTORY,
                    click -> PunishmentHistoryMenu.open(plugin, viewer, this, target));
        }
        if (module("player-tools")) {
            item("notes", "player-notes", who, 15, "navigate", Permissions.PLAYER_NOTES,
                    click -> NotesMenu.open(plugin, viewer, this, target));
        }
        if (module("reports") && plugin.permissions().has(viewer, Permissions.REPORT_MANAGE)) {
            ItemStack reports = plugin.icons().simple(Material.WRITABLE_BOOK,
                    plugin.languages().component(viewer, "profile.gui.reports"),
                    plugin.languages().components(viewer, "profile.gui.reports-lore", Placeholders.EMPTY));
            put(20, reports, new MenuButton(click ->
                    ReportCenterMenu.open(plugin, viewer, this, null, false, target.name()),
                    Permissions.REPORT_MANAGE, "navigate"));
        }
        if (module("coreprotect") && plugin.permissions().has(viewer, Permissions.COREPROTECT_LOOKUP)) {
            ItemStack history = plugin.icons().simple(Material.OBSERVER,
                    plugin.languages().component(viewer, "coreprotect.gui.button"),
                    plugin.languages().components(viewer, "coreprotect.gui.button-lore", Placeholders.EMPTY));
            put(22, history, new MenuButton(click -> CoreProtectHistoryMenu.open(plugin, viewer, this, target), Permissions.COREPROTECT_LOOKUP, "navigate"));
        }
        if (plugin.permissions().has(viewer, Permissions.MODERATION_CASES_VIEW)) {
            put(24, plugin.icons().simple(Material.WRITABLE_BOOK,
                    plugin.languages().component(viewer, "moderation.case.gui.queue-button"),
                    plugin.languages().components(viewer, "moderation.case.gui.queue-lore", Placeholders.EMPTY)),
                    new MenuButton(click -> ModerationCasesMenu.open(plugin, viewer, this),
                            Permissions.MODERATION_CASES_VIEW, "navigate"));
        }
        back(31);
    }
}
