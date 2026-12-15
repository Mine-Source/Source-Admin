package com.sourceadmin.modules.punishments;

import org.bukkit.plugin.Plugin;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Detects specialist providers; adapter availability additionally requires exact owner acceptance. */
public final class PunishmentProviderGuard {
    private static final List<String> KNOWN_PROVIDERS = List.of("LiteBans", "AdvancedBan", "LibertyBans");
    private PunishmentProviderGuard() {}

    public static boolean hasLiteBansApi(ClassLoader loader) {
        return hasClass("litebans.api.Database", loader);
    }
    public static boolean hasAdvancedBanApi(Plugin provider) {
        if (provider == null) return false;
        ClassLoader loader = provider.getClass().getClassLoader();
        return hasClass("me.leoko.advancedban.manager.PunishmentManager", loader)
                && hasClass("me.leoko.advancedban.manager.CommandManager", loader)
                && hasClass("me.leoko.advancedban.utils.Punishment", loader)
                && hasClass("me.leoko.advancedban.utils.PunishmentType", loader);
    }
    public static boolean hasLibertyBansApi(Plugin provider) {
        if (provider == null) return false;
        ClassLoader loader = provider.getClass().getClassLoader();
        return hasClass("space.arim.libertybans.api.LibertyBans", loader)
                && hasClass("space.arim.omnibus.OmnibusProvider", loader);
    }
    private static boolean hasClass(String name, ClassLoader loader) {
        try {
            Class.forName(name, false, loader);
            return true;
        } catch (ClassNotFoundException | LinkageError | SecurityException ex) {
            return false;
        }
    }
    /** Empty, wildcard, range and approximate versions are intentionally rejected. */
    public static boolean isExactVersionAccepted(String installedVersion, String acceptedVersion) {
        return installedVersion != null && !installedVersion.isBlank()
                && acceptedVersion != null && !acceptedVersion.isBlank()
                && installedVersion.equals(acceptedVersion.trim());
    }
    public record ProviderPlugin(String name, boolean enabled) {}
    public static List<String> detect(Collection<ProviderPlugin> plugins) {
        Set<String> enabled = plugins.stream().filter(ProviderPlugin::enabled).map(ProviderPlugin::name)
                .filter(name -> name != null && !name.isBlank()).map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        return KNOWN_PROVIDERS.stream().filter(name -> enabled.contains(name.toLowerCase(Locale.ROOT))).toList();
    }
}
