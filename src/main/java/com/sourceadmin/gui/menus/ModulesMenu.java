package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.integrations.IntegrationManager;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Module status and live controls for independently managed modules. */
public final class ModulesMenu extends PaginatedMenu<ModulesMenu.Entry> {

    public record Entry(String iconId, Placeholders placeholders, String moduleId) { }

    public ModulesMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "modules", parent);
    }

    @Override
    protected List<Entry> entries() {
        List<Entry> result = new ArrayList<>();
        for (var module : plugin.modules().list()) {
            String description = plugin.languages().template(viewer, "modules." + module.id() + ".description");
            String state = plugin.languages().template(viewer, module.active() ? "gui.state.on" : "gui.state.off");
            Placeholders placeholders = Placeholders.of("name", module.id(), "state", state)
                    .withRaw("description", description);
            String icon = !module.available() ? "module-unavailable"
                    : module.active() ? "module-enabled" : "module-disabled";
            result.add(new Entry(icon, placeholders, module.id()));
        }
        for (IntegrationManager.Integration integration : plugin.integrations().list()) {
            String iconId = switch (integration.status()) {
                case AVAILABLE -> "integration-available";
                case DISABLED -> "integration-disabled";
                case DETECTED -> "integration-detected";
                case NOT_INSTALLED -> "integration-missing";
                case INCOMPATIBLE -> "integration-incompatible";
            };
            result.add(new Entry(iconId, Placeholders.of("name", integration.name(), "version", integration.version(),
                    "detail", integration.detail(), "adapter", integration.adapterId(),
                    "capabilities", String.join(", ", integration.capabilities())), null));
        }
        return result;
    }

    @Override
    protected ItemStack icon(Entry entry) {
        return plugin.icons().build(viewer, entry.iconId(), entry.placeholders());
    }

    @Override
    protected boolean clickable() { return true; }

    @Override
    protected String entryPermission() { return Permissions.MODULES_VIEW; }

    @Override
    protected void onEntryClick(Entry entry, MenuClick click) {
        if (entry.moduleId() == null) return; // Integrations are informational, not module lifecycle switches.
        if (!plugin.permissions().require(viewer, Permissions.MODULES_MANAGE)) return;
        var info = plugin.modules().list().stream()
                .filter(module -> module.id().equals(entry.moduleId())).findFirst().orElse(null);
        if (info == null || !info.available()) return;
        boolean next = !info.active();
        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "module-toggle",
                Placeholders.of("module", info.id(), "state", plugin.languages().template(viewer,
                        next ? "gui.state.on" : "gui.state.off")),
                Permissions.MODULES_MANAGE, actor -> {
                    plugin.modules().setEnabled(actor, info.id(), next);
                    // ConfirmationMenu closes its inventory before invoking this callback.
                    // Reopen this parent menu so the operator sees the resulting module state.
                    plugin.menus().open(viewer, this);
                }));
    }
}
