package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.integrations.IntegrationManager;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.ArrayList;
import java.util.List;

public final class DiagnosticsMenu extends PaginatedMenu<DiagnosticsMenu.Entry> {
    public record Entry(Material material, Component name, List<Component> lore) {}
    private volatile Boolean databaseHealthy;
    private DiagnosticsMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "diagnostics", parent);
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent) {
        if (!plugin.permissions().require(viewer, Permissions.DIAGNOSTICS_VIEW)) return;
        DiagnosticsMenu menu = new DiagnosticsMenu(plugin, viewer, parent);
        plugin.menus().open(viewer, menu);
        plugin.database().healthCheck().whenComplete((healthy, error) -> plugin.sync(() -> {
            if (!viewer.isOnline()) return;
            menu.databaseHealthy = error == null && Boolean.TRUE.equals(healthy);
            menu.render();
        }));
    }

    @Override protected List<Entry> entries() {
        List<Entry> rows = new ArrayList<>();
        rows.add(new Entry(Material.PAPER,
                plugin.languages().component(viewer, "diagnostics.gui.platform",
                        Placeholders.of("value", Bukkit.getName() + " " + Bukkit.getVersion())),
                List.of()));
        rows.add(new Entry(Material.CLOCK,
                plugin.languages().component(viewer, "diagnostics.gui.java",
                        Placeholders.of("value", System.getProperty("java.version", "unknown"))), List.of()));
        Runtime runtime = Runtime.getRuntime();
        long used = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
        long max = runtime.maxMemory() / (1024L * 1024L);
        rows.add(new Entry(Material.REDSTONE,
                plugin.languages().component(viewer, "diagnostics.gui.memory",
                        Placeholders.of("used", String.valueOf(used), "max", String.valueOf(max))), List.of()));
        rows.add(new Entry(Material.REPEATER,
                plugin.languages().component(viewer, "diagnostics.gui.threads",
                        Placeholders.of("value", String.valueOf(java.lang.management.ManagementFactory.getThreadMXBean().getThreadCount()))), List.of()));
        String dbKey = databaseHealthy == null ? "diagnostics.gui.pending"
                : databaseHealthy ? "diagnostics.gui.database-ok" : "diagnostics.gui.database-failed";
        rows.add(new Entry(Material.BARREL, plugin.languages().component(viewer, dbKey), List.of()));
        for (var module : plugin.modules().list()) {
            String state = module.active() ? "active" : module.available() ? "disabled" : "unavailable";
            rows.add(new Entry(module.active() ? Material.LIME_DYE : Material.GRAY_DYE,
                    plugin.languages().component(viewer, "diagnostics.gui.module",
                            Placeholders.of("name", module.id(), "state", state)), List.of()));
        }
        for (IntegrationManager.Integration integration : plugin.integrations().list()) {
            Placeholders values = Placeholders.of("name", integration.name(),
                    "version", integration.version().isBlank() ? "—" : integration.version(),
                    "detail", integration.detail(),
                    "adapter", integration.adapterId().isBlank() ? "—" : integration.adapterId(),
                    "checked", integration.checkedAt().toString(),
                    "capabilities", integration.capabilities().isEmpty() ? "—" : String.join(", ", integration.capabilities()));
            List<Component> lore = new ArrayList<>(plugin.languages().components(viewer, "diagnostics.gui.detail", values));
            lore.addAll(plugin.languages().components(viewer, "diagnostics.gui.adapter", values));
            lore.addAll(plugin.languages().components(viewer, "diagnostics.gui.checked", values));
            lore.addAll(plugin.languages().components(viewer, "diagnostics.gui.capabilities", values));
            Material material = switch (integration.status()) {
                case AVAILABLE -> Material.EMERALD;
                case DISABLED, DETECTED -> Material.YELLOW_DYE;
                case NOT_INSTALLED, INCOMPATIBLE -> Material.RED_DYE;
            };
            rows.add(new Entry(material, plugin.languages().component(viewer,
                    "diagnostics.gui.integration", values), lore));
        }
        return rows;
    }

    @Override protected ItemStack icon(Entry entry) {
        return plugin.icons().simple(entry.material(), entry.name(), entry.lore());
    }
}
