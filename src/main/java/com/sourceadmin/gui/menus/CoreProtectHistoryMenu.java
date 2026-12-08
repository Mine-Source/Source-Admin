package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.coreprotect.CoreProtectService;
import com.sourceadmin.modules.coreprotect.CoreProtectService.Activity;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class CoreProtectHistoryMenu extends PaginatedMenu<Activity> {
    private final Target target;
    private volatile List<Activity> history = List.of();
    private volatile boolean loading = true;
    private volatile boolean failed;

    private CoreProtectHistoryMenu(SourceAdmin plugin, Player viewer, Menu parent, Target target) {
        super(plugin, viewer, "coreprotect-history", parent);
        this.target = target;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, Target target) {
        if (!plugin.permissions().require(viewer, Permissions.COREPROTECT_LOOKUP)) return;
        CoreProtectHistoryMenu menu = new CoreProtectHistoryMenu(plugin, viewer, parent, target);
        plugin.menus().open(viewer, menu);
        plugin.service(CoreProtectService.class).ifPresentOrElse(service ->
                service.playerHistory(target.uuid(), target.name()).whenComplete((rows, error) -> plugin.sync(() -> {
                    if (!viewer.isOnline()) return;
                    menu.history = rows == null ? List.of() : rows;
                    if (error != null) {
                        plugin.getLogger().log(java.util.logging.Level.WARNING,
                                "CoreProtect activity lookup failed for " + target.uuid(), error);
                    }
                    menu.failed = error != null;
                    menu.loading = false;
                    menu.render();
                })), () -> {
                    menu.failed = true;
                    menu.loading = false;
                    menu.render();
                });
    }

    @Override protected Component title() {
        return plugin.languages().component(viewer, "coreprotect.gui.title",
                Placeholders.of("player", target.name()));
    }
    @Override protected List<Activity> entries() { return history; }

    @Override protected ItemStack icon(Activity row) {
        Placeholders values = Placeholders.of("action", row.action(), "object", row.object(),
                "actor", row.actor(), "date", row.date(), "amount", String.valueOf(row.amount()), "world", row.world(),
                "x", String.valueOf(row.x()), "y", String.valueOf(row.y()), "z", String.valueOf(row.z()));
        List<Component> lore = new ArrayList<>(plugin.languages().components(viewer,
                "coreprotect.gui.entry.actor", values));
        lore.addAll(plugin.languages().components(viewer, "coreprotect.gui.entry.location", values));
        if (row.rolledBack()) lore.addAll(plugin.languages().components(viewer,
                "coreprotect.gui.entry.rolled-back", values));
        return plugin.icons().simple(Material.PAPER,
                plugin.languages().component(viewer, "coreprotect.gui.entry.action", values), lore);
    }

    @Override protected void decorate() {
        if (loading || failed || history.isEmpty()) {
            String key = loading ? "coreprotect.gui.loading" :
                    failed ? "coreprotect.gui.unavailable" : "coreprotect.gui.empty";
            put(22, plugin.icons().simple(Material.OBSERVER,
                    plugin.languages().component(viewer, key), List.of()), null);
        }
    }
}
