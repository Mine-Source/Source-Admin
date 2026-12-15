package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.punishments.PunishmentCapabilities;
import com.sourceadmin.modules.punishments.PunishmentService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Provider-specific diagnostics: only capabilities explicitly guaranteed by the selected adapter are shown. */
public final class PunishmentProviderMenu extends Menu {

    private final PunishmentService service;

    public PunishmentProviderMenu(SourceAdmin plugin, Player viewer, Menu parent, PunishmentService service) {
        super(plugin, viewer, "punish-provider", parent);
        this.service = service;
    }

    @Override
    protected int rows() { return 3; }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.punish-provider.title",
                Placeholders.of("provider", service.backendId()));
    }

    private String state(boolean enabled) {
        return plugin.languages().template(viewer, enabled ? "gui.state.on" : "gui.state.off");
    }

    @Override
    protected void build() {
        PunishmentCapabilities c = service.capabilities();
        Placeholders ph = Placeholders.of(
                "provider", service.backendId(),
                "uuid", state(c.uuidPunishments()),
                "ip", state(c.ipPunishments()),
                "alts", state(c.altDetection()),
                "history", state(c.history()),
                "revocation", state(c.revocationMetadata()),
                "network", state(c.networkSynchronization()),
                "enforcement", state(c.providerOwnsEnforcement()),
                "commands", service.commandSummary());
        put(13, plugin.icons().simple(Material.BOOK,
                plugin.languages().component(viewer, "gui.punish-provider.name", ph),
                plugin.languages().components(viewer, "gui.punish-provider.lore", ph)), null);
        item("commands", "punish-provider-command", ph, 15, "navigate", Permissions.PUNISHMENTS_CONFIGURE,
                click -> plugin.prompts().ask(viewer, "prompts.punish-provider-command", ph, input -> {
                    String[] parts = input.trim().split("\\s+", 2);
                    if (parts.length != 2) {
                        plugin.languages().send(viewer, "punish.provider.command-invalid");
                        return;
                    }
                    String action = parts[0].trim();
                    String command = parts[1].trim();
                    Placeholders commandInfo = Placeholders.of("provider", service.backendId(),
                            "action", action, "command", command);
                    plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this,
                            "punish-command-config", commandInfo, Permissions.PUNISHMENTS_CONFIGURE,
                            actor -> {
                                if (service.setCommandAlias(actor, action, command)) {
                                    plugin.menus().open(viewer, this);
                                }
                            }));
                }));
        back(22);
    }
}
