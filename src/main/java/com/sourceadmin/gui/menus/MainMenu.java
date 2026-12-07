package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.database.repository.AuditRepository;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

/** Main menu. Each entry appears only if its module is active and the viewer has its permission. */
public final class MainMenu extends Menu {

    public MainMenu(SourceAdmin plugin, Player viewer) {
        super(plugin, viewer, "main", null);
    }

    @Override
    protected int rows() {
        return plugin.layout().rows("main", 5);
    }

    private void open(Menu menu) {
        plugin.menus().open(viewer, menu);
    }

    @Override
    protected void build() {
        Placeholders none = Placeholders.EMPTY;
        if (module("player-tools")) {
            item("players", "main-players", none, 10, "navigate", Permissions.PLAYER_VIEW, click -> {
                final PlayerPickerMenu[] holder = new PlayerPickerMenu[1];
                holder[0] = new PlayerPickerMenu(plugin, viewer, this, "gui.picker.title", p -> true,
                        picked -> open(new PlayerMenu(plugin, viewer, holder[0], picked)));
                open(holder[0]);
            });
            item("tools", "main-tools", none, 11, "navigate", Permissions.MENU, click -> open(new ToolsMenu(plugin, viewer, this)));
        }
        if (module("staff")) {
            item("staff", "main-staff", none, 12, "navigate", Permissions.STAFF_LIST, click -> open(new StaffMenu(plugin, viewer, this)));
        }
        if (module("moderation")) {
            item("moderation", "main-moderation", none, 13, "navigate", Permissions.MODERATION_VIEW,
                    click -> open(new ModerationMenu(plugin, viewer, this)));
        }
        if (module("reports")) {
            item("reports", "main-reports", none, 14, "navigate", Permissions.REPORT_MANAGE,
                    click -> ReportCenterMenu.open(plugin, viewer, this, null, false, null));
        }
        if (module("helpop")) {
            item("helpop", "main-helpop", none, 15, "navigate", Permissions.HELPOP_MANAGE,
                    click -> HelpopListMenu.open(plugin, viewer, this, true, null, false));
        }
        if (module("suggestions")) {
            item("suggestions", "main-suggestions", none, 16, "navigate", Permissions.SUGGEST_MANAGE,
                    click -> SuggestionListMenu.open(plugin, viewer, this, SuggestionListMenu.Mode.STAFF, null));
        }
        if (module("world")) {
            item("worlds", "main-worlds", none, 19, "navigate", Permissions.WORLD_VIEW, click -> open(new WorldMenu(plugin, viewer, this)));
        }
        if (module("server")) {
            item("server", "main-server", none, 20, "navigate", Permissions.MENU, click -> open(new ServerMenu(plugin, viewer, this)));
        }
        if (module("regions")) {
            item("regions", "main-regions", none, 21, "navigate", Permissions.REGIONS_MANAGE,
                    click -> open(new RegionBrowserMenu(plugin, viewer, this, viewer.getWorld(), RegionBrowserMenu.Sort.NAME, null)));
        }
        if (module("permissions")) {
            item("permissions", "main-permissions", none, 22, "navigate", Permissions.PERMISSIONS_MANAGE,
                    click -> open(new PermissionsMenu(plugin, viewer, this)));
        }
        if (module("audit")) {
            item("logs", "main-logs", none, 23, "navigate", Permissions.LOGS_VIEW,
                    click -> AuditLogMenu.open(plugin, viewer, this, AuditRepository.Filter.ANY, 0));
        }
        item("settings", "main-settings", none, 38, "navigate", Permissions.MENU, click -> open(new SettingsMenu(plugin, viewer, this)));
        item("modules", "main-modules", none, 40, "navigate", Permissions.MODULES_VIEW, click -> open(new ModulesMenu(plugin, viewer, this)));
        item("close", "main-close", none, 42, "navigate", click -> viewer.closeInventory());
    }
}
