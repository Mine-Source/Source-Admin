package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

public final class SettingsMenu extends Menu {

    public SettingsMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "settings", parent);
    }

    @Override
    protected void build() {
        String languageName = plugin.languages().displayName(plugin.languages().languageOf(viewer));
        item("language", "settings-language", Placeholders.of("language", languageName), 10, "navigate",
                click -> plugin.menus().open(viewer, new LanguageMenu(plugin, viewer, this)));

        boolean soundsEnabled = plugin.preferences().get(viewer.getUniqueId()).soundsEnabled();
        String state = plugin.languages().template(viewer, soundsEnabled ? "gui.state.on" : "gui.state.off");
        item("sounds", "settings-sounds", Placeholders.EMPTY.withRaw("state", state), 12, null, click -> {
            boolean current = plugin.preferences().get(viewer.getUniqueId()).soundsEnabled();
            plugin.settings().setSounds(viewer, !current, false);
            render();
        });

        item("reload", "settings-reload", Placeholders.EMPTY, 14, "navigate",
                click -> plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "reload",
                        Placeholders.EMPTY, Permissions.RELOAD, player -> plugin.reloader().reload(player))));

        back(22);
    }
}
