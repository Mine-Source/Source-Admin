package com.sourceadmin.modules.punishments;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Selects only known specialist providers for optional adapters. Detection never disables unrelated
 * SourceAdmin modules and does not claim that an adapter exists for every detected provider.
 */
public final class PunishmentProviderGuard {

    private static final List<String> KNOWN_PROVIDERS = List.of("LiteBans", "AdvancedBan", "LibertyBans");

    private PunishmentProviderGuard() {
    }

    /** Checks the optional API without linking it into SourceAdmin's own class signatures. */
    public static boolean hasLiteBansApi(ClassLoader loader) {
        try {
            Class.forName("litebans.api.Database", false, loader);
            return true;
        } catch (ClassNotFoundException | LinkageError ex) {
            return false;
        }
    }

    /**
     * Requires an explicit, exact version acknowledgement by the server owner.
     * Empty, wildcard, range, and approximate versions are intentionally rejected.
     */
    public static boolean isExactVersionAccepted(String installedVersion, String acceptedVersion) {
        return installedVersion != null && !installedVersion.isBlank()
                && acceptedVersion != null && !acceptedVersion.isBlank()
                && installedVersion.equals(acceptedVersion.trim());
    }

    /** Minimal immutable input keeps provider detection independent of Bukkit for unit testing. */
    public record ProviderPlugin(String name, boolean enabled) {
    }

    /**
     * Detects only providers that are actually enabled. A disabled plugin may still be present in
     * Bukkit's plugin array (for example, after a load failure) and must not disable native sanctions.
     */
    public static List<String> detect(Collection<ProviderPlugin> plugins) {
        Set<String> enabled = plugins.stream()
                .filter(ProviderPlugin::enabled)
                .map(ProviderPlugin::name)
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        return KNOWN_PROVIDERS.stream()
                .filter(name -> enabled.contains(name.toLowerCase(Locale.ROOT)))
                .toList();
    }
}
