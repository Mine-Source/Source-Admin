package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.server.ServerService;
import com.sourceadmin.modules.server.ServerService.CommandEntry;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Commands defined in server.yml, with confirmation where configured, and the recent command history. */
public final class CommandCenterMenu extends PaginatedMenu<CommandEntry> {

    public CommandCenterMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "command-center", parent);
    }

    @Override
    protected List<CommandEntry> entries() {
        return plugin.service(ServerService.class).map(ServerService::commands).orElse(List.of());
    }

    @Override
    protected ItemStack icon(CommandEntry entry) {
        Material material = Material.matchMaterial(entry.material());
        Placeholders ph = Placeholders.of("command", entry.command(), "id", entry.id());
        return plugin.icons().simple(material == null ? Material.PAPER : material,
                plugin.languages().text(viewer, entry.name(), ph),
                plugin.languages().components(viewer, entry.confirm() ? "gui.command-center.lore-confirm" : "gui.command-center.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.SERVER_COMMANDS;
    }

    @Override
    protected void onEntryClick(CommandEntry entry, MenuClick click) {
        if (entry.confirm()) {
            plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "command",
                    Placeholders.of("command", entry.command()), Permissions.SERVER_COMMANDS,
                    p -> plugin.service(ServerService.class).ifPresent(s -> s.runCommand(p, entry.id()))));
        } else {
            plugin.service(ServerService.class).ifPresent(s -> s.runCommand(viewer, entry.id()));
        }
    }

    @Override
    protected void decorate() {
        List<Component> lines = new ArrayList<>();
        List<String> history = plugin.service(ServerService.class).map(ServerService::commandHistory).orElse(List.of());
        for (int i = 0; i < Math.min(10, history.size()); i++) {
            lines.add(plugin.languages().component(viewer, "gui.command-center.history-line", Placeholders.of("line", history.get(i))));
        }
        if (lines.isEmpty()) {
            lines.add(plugin.languages().component(viewer, "gui.command-center.history-empty"));
        }
        put(46, plugin.icons().simple(Material.BOOK,
                plugin.languages().component(viewer, "gui.command-center.history-name"), lines), null);
    }
}
