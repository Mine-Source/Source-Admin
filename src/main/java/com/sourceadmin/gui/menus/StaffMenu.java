package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Heads;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.staff.StaffService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Online staff (players with sourceadmin.staff.notify) plus staff mode, vanish and staff chat toggles. */
public final class StaffMenu extends PaginatedMenu<Player> {

    public StaffMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "staff", parent);
    }

    @Override
    protected List<Player> entries() {
        StaffService staff = plugin.staff().orElse(null);
        List<Player> list = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.hasPermission(Permissions.STAFF_NOTIFY) && (staff == null || staff.canSee(viewer, player))) {
                list.add(player);
            }
        }
        list.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    private String state(boolean on) {
        return plugin.languages().template(viewer, on ? "gui.state.on" : "gui.state.off");
    }

    @Override
    protected ItemStack icon(Player player) {
        StaffService staff = plugin.staff().orElse(null);
        Placeholders ph = Placeholders.of("player", player.getName(), "world", player.getWorld().getName())
                .withRaw("mode", state(staff != null && staff.inStaffMode(player.getUniqueId())))
                .withRaw("vanish", state(staff != null && staff.isVanished(player.getUniqueId())));
        return Heads.of(plugin, player, plugin.languages().component(viewer, "gui.staff.name", ph),
                plugin.languages().components(viewer, "gui.staff.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.PLAYER_VIEW;
    }

    @Override
    protected void onEntryClick(Player player, MenuClick click) {
        if (player.isOnline()) {
            plugin.menus().open(viewer, new PlayerMenu(plugin, viewer, this, player));
        }
    }

    @Override
    protected void decorate() {
        StaffService staff = plugin.staff().orElse(null);
        if (staff == null) {
            return;
        }
        putIcon(46, "staff-toggle-mode", Placeholders.EMPTY.withRaw("state", state(staff.inStaffMode(viewer.getUniqueId()))),
                Permissions.STAFF_MODE, "toggle", click -> {
                    staff.toggleStaffMode(viewer);
                    viewer.closeInventory();
                });
        putIcon(47, "staff-toggle-vanish", Placeholders.EMPTY.withRaw("state", state(staff.isVanished(viewer.getUniqueId()))),
                Permissions.STAFF_VANISH, "toggle", click -> {
                    staff.toggleVanish(viewer, viewer);
                    render();
                });
        putIcon(51, "staff-toggle-chat", Placeholders.EMPTY.withRaw("state", state(staff.inStaffChat(viewer.getUniqueId()))),
                Permissions.STAFF_CHAT, "toggle", click -> {
                    staff.toggleStaffChat(viewer);
                    render();
                });
    }
}
