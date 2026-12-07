package com.sourceadmin.integrations.placeholderapi;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.modules.punishments.PunishmentService;
import com.sourceadmin.modules.staff.StaffService;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

import java.util.UUID;

/**
 * %sourceadmin_language%, %sourceadmin_muted%, %sourceadmin_vanished%, %sourceadmin_frozen% and
 * %sourceadmin_staffmode%. Values come from in-memory state only (no database access) so they are safe to
 * request from any thread. Modules that are disabled answer "false".
 */
public final class SourceAdminExpansion extends PlaceholderExpansion {

    private final SourceAdmin plugin;

    public SourceAdminExpansion(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "sourceadmin";
    }

    @Override
    public String getAuthor() {
        return "SourceAdmin";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null) {
            return "";
        }
        UUID id = player.getUniqueId();
        switch (params.toLowerCase(java.util.Locale.ROOT)) {
            case "language":
                return plugin.languages().codeOf(id);
            case "muted":
                return String.valueOf(plugin.service(PunishmentService.class).map(s -> s.isMuted(id)).orElse(false));
            case "vanished":
                return String.valueOf(plugin.service(StaffService.class).map(s -> s.isVanished(id)).orElse(false));
            case "frozen":
                return String.valueOf(plugin.service(StaffService.class).map(s -> s.isFrozen(id)).orElse(false));
            case "staffmode":
                return String.valueOf(plugin.service(StaffService.class).map(s -> s.inStaffMode(id)).orElse(false));
            default:
                return null;
        }
    }
}
