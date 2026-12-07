package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Plays the sounds defined in sounds.yml, honouring global, category and per-player settings. */
public final class SoundManager {

    private record SoundDef(String key, float volume, float pitch, String category) {
    }

    private final SourceAdmin plugin;
    private volatile Map<String, SoundDef> sounds = Map.of();
    private volatile Map<String, Boolean> categories = Map.of();
    private volatile boolean enabled = true;

    public SoundManager(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        FileConfiguration cfg = plugin.configuration().get("sounds.yml");
        boolean globalEnabled = cfg.getBoolean("enabled", true);

        Map<String, Boolean> categoryMap = new HashMap<>();
        for (String category : plugin.configuration().childKeys("sounds.yml", "categories")) {
            categoryMap.put(category, cfg.getBoolean("categories." + category, true));
        }

        Map<String, SoundDef> soundMap = new HashMap<>();
        for (String id : plugin.configuration().childKeys("sounds.yml", "sounds")) {
            String base = "sounds." + id + ".";
            String key = cfg.getString(base + "sound", "").trim().toLowerCase(Locale.ROOT);
            if (key.isEmpty() || NamespacedKey.fromString(key) == null) {
                plugin.getLogger().warning("Invalid sound key for '" + id + "' in sounds.yml; it will be silent.");
                continue;
            }
            soundMap.put(id, new SoundDef(key,
                    (float) cfg.getDouble(base + "volume", 1.0),
                    (float) cfg.getDouble(base + "pitch", 1.0),
                    cfg.getString(base + "category", "general")));
        }

        this.enabled = globalEnabled;
        this.categories = categoryMap;
        this.sounds = soundMap;
    }

    public void play(Player player, String id) {
        if (!enabled || id == null) {
            return;
        }
        SoundDef def = sounds.get(id);
        if (def == null || !categories.getOrDefault(def.category(), true)) {
            return;
        }
        if (!plugin.preferences().get(player.getUniqueId()).soundsEnabled()) {
            return;
        }
        player.playSound(player.getLocation(), def.key(), SoundCategory.MASTER, def.volume(), def.pitch());
    }
}
