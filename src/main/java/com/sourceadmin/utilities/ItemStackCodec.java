package com.sourceadmin.utilities;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cross-platform inventory serialization. Bukkit's ConfigurationSerializable format is used
 * for new writes so the same database blobs can be restored on Paper, Spigot and Purpur.
 * Legacy Paper NBT blobs remain readable on Paper during migration.
 */
public final class ItemStackCodec {

    private static final String HEADER = "SOURCEADMIN-ITEMS-V1\n";

    private ItemStackCodec() {
    }

    public static byte[] serialize(ItemStack[] contents) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("version", 1);
        List<Map<String, Object>> items = new ArrayList<>(contents.length);
        for (ItemStack item : contents) {
            ItemStack safe = item == null ? new ItemStack(Material.AIR) : item;
            items.add(new LinkedHashMap<>(safe.serialize()));
        }
        yaml.set("items", items);
        return (HEADER + yaml.saveToString()).getBytes(StandardCharsets.UTF_8);
    }

    public static boolean isPortable(byte[] data) {
        return data != null && new String(data, StandardCharsets.UTF_8).startsWith(HEADER);
    }

    public static ItemStack[] deserialize(byte[] data) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("Inventory data is empty");
        }
        String encoded = new String(data, StandardCharsets.UTF_8);
        if (!encoded.startsWith(HEADER)) {
            return deserializeLegacyPaperData(data);
        }

        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(encoded.substring(HEADER.length()));
        } catch (InvalidConfigurationException ex) {
            throw new IllegalArgumentException("Inventory data is not valid SourceAdmin YAML", ex);
        }
        if (yaml.getInt("version", -1) != 1) {
            throw new IllegalArgumentException("Unsupported SourceAdmin inventory data version");
        }
        List<Map<?, ?>> rawItems = yaml.getMapList("items");
        ItemStack[] result = new ItemStack[rawItems.size()];
        for (int i = 0; i < rawItems.size(); i++) {
            Map<String, Object> serialized = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : rawItems.get(i).entrySet()) {
                if (entry.getKey() != null) {
                    serialized.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            }
            result[i] = ItemStack.deserialize(serialized);
        }
        return result;
    }

    private static ItemStack[] deserializeLegacyPaperData(byte[] data) {
        try {
            Method method = ItemStack.class.getMethod("deserializeItemsFromBytes", byte[].class);
            return (ItemStack[]) method.invoke(null, (Object) data);
        } catch (NoSuchMethodException ex) {
            throw new IllegalArgumentException(
                    "Legacy Paper NBT inventory data is not portable. Open the database once on Paper to migrate it before using it on Spigot.",
                    ex);
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw new IllegalArgumentException("Could not migrate legacy Paper inventory data", ex);
        }
    }
}
