package com.sourceadmin.modules.staff;

import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class StaffInventoryLayoutTest {

    @Test
    void legacyCombinedInventoryIsSplitIntoStorageArmorAndExtraSlots() {
        ItemStack[] legacy = new ItemStack[41];

        assertEquals(36, StaffService.copySection(legacy, 0, 36).length);
        assertEquals(4, StaffService.copySection(legacy, 36, 4).length);
        assertEquals(1, StaffService.copySection(legacy, 40, 1).length);
    }

    @Test
    void legacyStorageOnlySnapshotDoesNotInventArmorOrOffhandItems() {
        ItemStack[] legacy = new ItemStack[36];

        assertArrayEquals(new ItemStack[36], StaffService.copySection(legacy, 0, 36));
        assertArrayEquals(new ItemStack[4], StaffService.copySection(legacy, 36, 4));
        assertArrayEquals(new ItemStack[1], StaffService.copySection(legacy, 40, 1));
    }

    @Test
    void shortLegacyEquipmentSectionIsSafelyPaddedToCurrentSlotCount() {
        ItemStack[] legacy = new ItemStack[38];

        assertArrayEquals(new ItemStack[4], StaffService.copySection(legacy, 36, 4));
        assertArrayEquals(new ItemStack[1], StaffService.copySection(legacy, 40, 1));
    }
}
