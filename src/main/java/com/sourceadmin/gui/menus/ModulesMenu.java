package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.integrations.IntegrationManager;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Read-only overview of modules and optional integrations. */
public final class ModulesMenu extends PaginatedMenu<ModulesMenu.Entry> {

    public record Entry(String iconId, Placeholders placeholders) {
    }

    public ModulesMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "modules", parent);
    }

    @Override
    protected List<Entry> entries() {
        List<Entry> result = new ArrayList<>();
        for (var module : plugin.modules().list()) {
            String description = plugin.languages().template(viewer, "modules." + module.id() + ".description");
            Placeholders placeholders = Placeholders.of("name", module.id()).withRaw("description", description);
            result.add(new Entry(!module.available() ? "module-unavailable" : module.active() ? "module-enabled" : "module-disabled", placeholders));
        }
        for (IntegrationManager.Integration integration : plugin.integrations().list()) {
            String iconId = switch (integration.status()) {
                case AVAILABLE -> "integration-available";
                case DISABLED -> "integration-disabled";
                case DETECTED -> "integration-detected";
                case NOT_INSTALLED -> "integration-missing";
                case INCOMPATIBLE -> "integration-incompatible";
            };
            result.add(new Entry(iconId,
                    Placeholders.of("name", integration.name(), "version", integration.version(),
                            "detail", integration.detail(), "adapter", integration.adapterId(),
                            "capabilities", String.join(", ", integration.capabilities()))));
        }
        return result;
    }

    @Override
    protected ItemStack icon(Entry entry) {
        return plugin.icons().build(viewer, entry.iconId(), entry.placeholders());
    }
}
