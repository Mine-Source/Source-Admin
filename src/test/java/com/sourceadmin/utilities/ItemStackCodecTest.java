package com.sourceadmin.utilities;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ItemStackCodecTest {

    @Test
    void roundTripsPortableItemData() {
        ItemStack[] original = {
                new ItemStack(Material.STONE, 12),
                new ItemStack(Material.DIAMOND, 3),
                new ItemStack(Material.AIR)
        };

        ItemStack[] restored = ItemStackCodec.deserialize(ItemStackCodec.serialize(original));

        assertEquals(original.length, restored.length);
        for (int i = 0; i < original.length; i++) {
            assertNotNull(restored[i]);
            assertEquals(original[i].getType(), restored[i].getType());
            assertEquals(original[i].getAmount(), restored[i].getAmount());
        }
    }
}
