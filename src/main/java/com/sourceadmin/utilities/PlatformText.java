package com.sourceadmin.utilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps Adventure-rich presentation on Paper/Purpur while falling back to the
 * stable Bukkit string API on Spigot. Reflection is isolated here so the rest
 * of SourceAdmin never links to Paper-only overloads at runtime.
 */
public final class PlatformText {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private PlatformText() {
    }

    public static String legacy(Component component) {
        return LEGACY.serialize(component == null ? Component.empty() : component);
    }

    public static Component component(String legacyText) {
        return LEGACY.deserialize(legacyText == null ? "" : legacyText);
    }

    public static void send(CommandSender sender, Component message) {
        if (invoke(sender, "sendMessage", new Class<?>[]{Component.class}, message)) {
            return;
        }
        sender.sendMessage(legacy(message));
    }

    public static Inventory createInventory(InventoryHolder holder, int size, Component title) {
        try {
            Method method = Bukkit.class.getMethod("createInventory", InventoryHolder.class, int.class, Component.class);
            return (Inventory) method.invoke(null, holder, size, title);
        } catch (NoSuchMethodException ignored) {
            return Bukkit.createInventory(holder, size, legacy(title));
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw new IllegalStateException("Could not create the menu inventory", ex);
        }
    }

    public static void setDisplayName(ItemMeta meta, Component name) {
        if (!invoke(meta, "displayName", new Class<?>[]{Component.class}, name)) {
            meta.setDisplayName(legacy(name));
        }
    }

    public static List<Component> lore(ItemMeta meta) {
        try {
            Method method = publicApiMethod(meta, "lore");
            Object value = method.invoke(meta);
            if (value instanceof List<?> list) {
                List<Component> result = new ArrayList<>(list.size());
                for (Object line : list) {
                    if (line instanceof Component component) {
                        result.add(component);
                    }
                }
                return result;
            }
        } catch (NoSuchMethodException ignored) {
            // Spigot exposes legacy String lore.
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw new IllegalStateException("Could not read item lore", ex);
        }
        List<String> legacyLore = meta.getLore();
        if (legacyLore == null) {
            return new ArrayList<>();
        }
        return legacyLore.stream().map(PlatformText::component).toList();
    }

    public static void setLore(ItemMeta meta, List<Component> lore) {
        if (invoke(meta, "lore", new Class<?>[]{List.class}, lore)) {
            return;
        }
        meta.setLore(lore == null ? null : lore.stream().map(PlatformText::legacy).toList());
    }

    private static boolean invoke(Object target, String methodName, Class<?>[] parameterTypes, Object argument) {
        try {
            Method method = publicApiMethod(target, methodName, parameterTypes);
            method.invoke(target, argument);
            return true;
        } catch (NoSuchMethodException ignored) {
            return false;
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw new IllegalStateException("Could not invoke platform text method " + methodName, ex);
        }
    }

    /**
     * Resolve Paper's Adventure overloads from public Bukkit API interfaces,
     * not from CraftBukkit's package-private implementation classes. Public
     * methods declared by a non-public implementation are not reflectively
     * accessible on modern Java runtimes.
     */
    private static Method publicApiMethod(Object target, String methodName, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        // CraftBukkit's ItemMeta implementations are package-private classes.
        // Resolve Paper's Adventure methods from the public API interface first;
        // otherwise Method.invoke can fail with IllegalAccessException on Java 21.
        if (target instanceof ItemMeta) {
            try {
                return ItemMeta.class.getMethod(methodName, parameterTypes);
            } catch (NoSuchMethodException ignored) {
                // Spigot's ItemMeta does not expose Paper's Adventure overloads.
            }
        }
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            for (Class<?> api : type.getInterfaces()) {
                Method method = publicInterfaceMethod(api, methodName, parameterTypes);
                if (method != null) {
                    return method;
                }
            }
        }
        return target.getClass().getMethod(methodName, parameterTypes);
    }

    private static Method publicInterfaceMethod(Class<?> api, String methodName, Class<?>... parameterTypes) {
        try {
            return api.getMethod(methodName, parameterTypes);
        } catch (NoSuchMethodException ignored) {
            for (Class<?> parent : api.getInterfaces()) {
                Method method = publicInterfaceMethod(parent, methodName, parameterTypes);
                if (method != null) {
                    return method;
                }
            }
            return null;
        }
    }
}