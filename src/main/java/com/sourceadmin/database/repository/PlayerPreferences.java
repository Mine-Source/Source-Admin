package com.sourceadmin.database.repository;

/** Per-player preferences. A null language means "use the server default". */
public record PlayerPreferences(String language, boolean soundsEnabled) {

    public static final PlayerPreferences DEFAULT = new PlayerPreferences(null, true);

    public PlayerPreferences withLanguage(String newLanguage) {
        return new PlayerPreferences(newLanguage, soundsEnabled);
    }

    public PlayerPreferences withSounds(boolean enabled) {
        return new PlayerPreferences(language, enabled);
    }
}
