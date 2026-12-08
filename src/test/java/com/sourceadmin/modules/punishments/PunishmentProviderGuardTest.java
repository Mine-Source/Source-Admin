package com.sourceadmin.modules.punishments;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PunishmentProviderGuardTest {

    @Test
    void detectsKnownProvidersCaseInsensitivelyAndInStableOrder() {
        assertEquals(List.of("LiteBans", "AdvancedBan", "LibertyBans"),
                PunishmentProviderGuard.detect(List.of("LuckPerms", "libertybans", "LITEBANS", "AdvancedBan")));
    }

    @Test
    void ignoresUnrelatedPluginsAndNullOrBlankNames() {
        assertTrue(PunishmentProviderGuard.detect(Arrays.asList("SourceChat", "PlaceholderAPI", "", "  ", null)).isEmpty());
    }

    @Test
    void doesNotInventAnAdapterForUnknownPunishmentPlugins() {
        assertTrue(PunishmentProviderGuard.detect(List.of("CustomBanSystem", "StaffPlusPlus")).isEmpty());
    }
}
