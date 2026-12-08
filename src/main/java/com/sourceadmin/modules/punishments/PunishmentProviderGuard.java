package com.sourceadmin.modules.punishments;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Prevents SourceAdmin's native sanctions from competing with an installed specialist provider.
 * This is a safety guard, not an API adapter: external provider data remains authoritative.
 */
public final class PunishmentProviderGuard {

    private static final List<String> KNOWN_PROVIDERS = List.of("LiteBans", "AdvancedBan", "LibertyBans");

    private PunishmentProviderGuard() {
    }

    public static List<String> detect(Collection<String> installedPluginNames) {
        Set<String> installed = installedPluginNames.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        return KNOWN_PROVIDERS.stream()
                .filter(name -> installed.contains(name.toLowerCase(Locale.ROOT)))
                .toList();
    }
}
