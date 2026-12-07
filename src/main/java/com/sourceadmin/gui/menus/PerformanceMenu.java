package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.server.ServerService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Locale;

/** TPS, MSPT, memory and counts, as reported by Paper. Click refresh to update. */
public final class PerformanceMenu extends Menu {

    public PerformanceMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "performance", parent);
    }

    @Override
    protected int rows() {
        return 3;
    }

    private static String tpsColor(double tps) {
        return tps >= 19.0 ? "<green>" : tps >= 15.0 ? "<yellow>" : "<red>";
    }

    @Override
    protected void build() {
        ServerService service = plugin.service(ServerService.class).orElse(null);
        if (service == null) {
            back(22);
            return;
        }
        ServerService.Performance p = service.performance();
        Placeholders ph = Placeholders.of(
                        "tps1", String.format(Locale.ROOT, "%.2f", Math.min(20.0, p.tps1())),
                        "tps5", String.format(Locale.ROOT, "%.2f", Math.min(20.0, p.tps5())),
                        "tps15", String.format(Locale.ROOT, "%.2f", Math.min(20.0, p.tps15())),
                        "mspt", String.format(Locale.ROOT, "%.2f", p.mspt()),
                        "used", String.valueOf(p.usedMb()), "max", String.valueOf(p.maxMb()),
                        "players", String.valueOf(p.players()), "entities", String.valueOf(p.entities()),
                        "chunks", String.valueOf(p.chunks()))
                .withRaw("color", tpsColor(p.tps1()));
        put(10, plugin.icons().build(viewer, "perf-tps", ph), null);
        put(12, plugin.icons().build(viewer, "perf-mspt", ph), null);
        put(14, plugin.icons().build(viewer, "perf-memory", ph), null);
        put(16, plugin.icons().build(viewer, "perf-counts", ph), null);
        item("refresh", "perf-refresh", ph, 21, "navigate", Permissions.SERVER_PERFORMANCE, click -> render());
        back(22);
    }
}
