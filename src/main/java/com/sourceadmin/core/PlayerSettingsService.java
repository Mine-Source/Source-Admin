package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;

import java.util.Optional;

/** Language and sound settings. Used by both commands and menus so behaviour is identical. */
public final class PlayerSettingsService {

    private final SourceAdmin plugin;

    public PlayerSettingsService(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    public boolean changeLanguage(Player player, String input) {
        if (!plugin.permissions().require(player, Permissions.SETTINGS_LANGUAGE)) {
            return false;
        }
        Optional<String> resolved = plugin.languages().resolveCode(input);
        if (resolved.isEmpty()) {
            plugin.languages().send(player, "messages.language.unknown", Placeholders.of("language", input));
            plugin.sounds().play(player, "error");
            return false;
        }
        String code = resolved.get();
        plugin.preferences().setLanguage(player.getUniqueId(), code);
        plugin.audit().ifPresent(audit -> audit.log(player, "settings.language.change", player.getUniqueId(), code));
        plugin.languages().send(player, "messages.language.changed",
                Placeholders.of("language", plugin.languages().displayName(code)));
        plugin.sounds().play(player, "language-change");
        return true;
    }

    public boolean setSounds(Player player, boolean enabled, boolean announce) {
        if (!plugin.permissions().require(player, Permissions.SETTINGS_SOUNDS)) {
            return false;
        }
        plugin.preferences().setSoundsEnabled(player.getUniqueId(), enabled);
        if (enabled) {
            plugin.sounds().play(player, "toggle");
        }
        if (announce) {
            plugin.languages().send(player, enabled ? "messages.sounds.enabled" : "messages.sounds.disabled");
        }
        return true;
    }
}
