package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.database.repository.PlayerPreferences;
import com.sourceadmin.database.repository.PreferenceRepository;
import org.bukkit.Bukkit;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;

/**
 * Player preferences (language, sounds) cached in memory while the player is online.
 * The cache only holds online players, so it cannot grow without bound.
 */
public final class PreferenceService {

    private final SourceAdmin plugin;
    private final PreferenceRepository repository;
    private final Map<UUID, PlayerPreferences> cache = new ConcurrentHashMap<>();

    public PreferenceService(SourceAdmin plugin, PreferenceRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    /** Called from the async pre-login thread so the first join message already uses the right language. */
    public void loadBlocking(UUID uuid) {
        try {
            cache.put(uuid, repository.load(uuid).get(5, TimeUnit.SECONDS));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException ex) {
            plugin.getLogger().log(Level.WARNING, "Could not load preferences for " + uuid, ex);
        }
    }

    /** Loads the preferences asynchronously if they are not cached yet. */
    public void ensureLoaded(UUID uuid) {
        if (cache.containsKey(uuid)) {
            return;
        }
        repository.load(uuid).thenAccept(preferences -> cache.putIfAbsent(uuid, preferences));
    }

    public PlayerPreferences get(UUID uuid) {
        return cache.getOrDefault(uuid, PlayerPreferences.DEFAULT);
    }

    public void setLanguage(UUID uuid, String language) {
        PlayerPreferences updated = get(uuid).withLanguage(language);
        cache.put(uuid, updated);
        repository.save(uuid, updated);
    }

    public void setSoundsEnabled(UUID uuid, boolean enabled) {
        PlayerPreferences updated = get(uuid).withSounds(enabled);
        cache.put(uuid, updated);
        repository.save(uuid, updated);
    }

    public void evict(UUID uuid) {
        cache.remove(uuid);
    }

    /** Drops entries of players that never finished joining. Main thread. */
    public void cleanup() {
        cache.keySet().removeIf(uuid -> Bukkit.getPlayer(uuid) == null);
    }
}
