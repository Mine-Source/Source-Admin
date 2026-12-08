package com.sourceadmin.modules.punishments;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PunishmentProviderGuardTest {

    @Test
    void missingLiteBansApiFailsClosedWithoutBreakingPluginStartup() {
        ClassLoader isolated = new ClassLoader(null) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                throw new ClassNotFoundException(name);
            }
        };
        assertTrue(!PunishmentProviderGuard.hasLiteBansApi(isolated));
    }

    @Test
    void liteBansVersionRequiresExactManualAcceptance() {
        assertTrue(PunishmentProviderGuard.isExactVersionAccepted("3.15.0", "3.15.0"));
        assertTrue(!PunishmentProviderGuard.isExactVersionAccepted("3.15.0", ""));
        assertTrue(!PunishmentProviderGuard.isExactVersionAccepted("3.15.0", "3.15"));
        assertTrue(!PunishmentProviderGuard.isExactVersionAccepted("3.15.0", "3.15.0-SNAPSHOT"));
        assertTrue(!PunishmentProviderGuard.isExactVersionAccepted("3.15.0", "3.15.1"));
        assertTrue(!PunishmentProviderGuard.isExactVersionAccepted(null, "3.15.0"));
    }

    @Test
    void detectsEnabledKnownProvidersCaseInsensitivelyAndInStableOrder() {
        assertEquals(List.of("LiteBans", "AdvancedBan", "LibertyBans"),
                PunishmentProviderGuard.detect(List.of(
                        new PunishmentProviderGuard.ProviderPlugin("LuckPerms", true),
                        new PunishmentProviderGuard.ProviderPlugin("libertybans", true),
                        new PunishmentProviderGuard.ProviderPlugin("LITEBANS", true),
                        new PunishmentProviderGuard.ProviderPlugin("AdvancedBan", true))));
    }

    @Test
    void disabledProviderIsNotAdvertisedAsAnActiveProvider() {
        assertTrue(PunishmentProviderGuard.detect(List.of(
                new PunishmentProviderGuard.ProviderPlugin("LiteBans", false),
                new PunishmentProviderGuard.ProviderPlugin("AdvancedBan", false),
                new PunishmentProviderGuard.ProviderPlugin("LibertyBans", false))).isEmpty());
    }

    @Test
    void ignoresUnrelatedPluginsAndNullOrBlankNames() {
        assertTrue(PunishmentProviderGuard.detect(Arrays.asList(
                new PunishmentProviderGuard.ProviderPlugin("SourceChat", true),
                new PunishmentProviderGuard.ProviderPlugin("PlaceholderAPI", true),
                new PunishmentProviderGuard.ProviderPlugin("", true),
                new PunishmentProviderGuard.ProviderPlugin("  ", true),
                new PunishmentProviderGuard.ProviderPlugin(null, true))).isEmpty());
    }

    @Test
    void doesNotInventAnAdapterForUnknownPunishmentPlugins() {
        assertTrue(PunishmentProviderGuard.detect(List.of(
                new PunishmentProviderGuard.ProviderPlugin("CustomBanSystem", true),
                new PunishmentProviderGuard.ProviderPlugin("StaffPlusPlus", true))).isEmpty());
    }
}
