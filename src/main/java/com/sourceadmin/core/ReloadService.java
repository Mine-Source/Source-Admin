package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/** Reloads configuration, languages, sounds, integrations and modules safely. */
public final class ReloadService {

    private final SourceAdmin plugin;

    public ReloadService(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    public boolean reload(CommandSender actor) {
        if (!plugin.permissions().require(actor, Permissions.RELOAD)) {
            return false;
        }
        boolean ok = true;
        try {
            ok = plugin.configuration().reload();
            Map<String, Set<String>> missing = plugin.languages().reload();
            plugin.sounds().reload();
            plugin.menus().reloadSettings();
            plugin.integrations().refresh();
            plugin.modules().applyConfiguration();
            plugin.service(com.sourceadmin.modules.moderation.ModerationService.class)
                    .ifPresent(com.sourceadmin.modules.moderation.ModerationService::reload);
            plugin.service(com.sourceadmin.modules.community.ReportService.class)
                    .ifPresent(com.sourceadmin.modules.community.ReportService::reload);
            plugin.service(com.sourceadmin.modules.community.HelpopService.class)
                    .ifPresent(com.sourceadmin.modules.community.HelpopService::reload);
            plugin.service(com.sourceadmin.modules.community.SuggestionService.class)
                    .ifPresent(com.sourceadmin.modules.community.SuggestionService::reload);
            for (Map.Entry<String, Set<String>> entry : missing.entrySet()) {
                plugin.languages().send(actor, "messages.reload.missing-translations",
                        Placeholders.of("language", entry.getKey(), "count", String.valueOf(entry.getValue().size())));
            }
        } catch (RuntimeException ex) {
            ok = false;
            plugin.getLogger().log(Level.SEVERE, "Reload failed; previous settings are still active where possible", ex);
        }

        final boolean result = ok;
        plugin.languages().send(actor, result ? "messages.reload.success" : "messages.reload.failed");
        if (actor instanceof Player player) {
            plugin.sounds().play(player, result ? "success" : "error");
        }
        plugin.audit().ifPresent(audit -> audit.log(actor, "plugin.reload", null, result ? "ok" : "completed with errors"));

        UUID exclude = actor instanceof Player player ? player.getUniqueId() : null;
        plugin.notifications().notifyStaff(Permissions.RELOAD, exclude, "messages.reload.notify",
                Placeholders.of("player", actor.getName()));
        return result;
    }
}
