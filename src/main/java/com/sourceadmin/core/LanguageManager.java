package com.sourceadmin.core;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.TextUtil;
import net.kyori.adventure.text.Component;
import com.sourceadmin.utilities.PlatformText;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Multi-language support. Language files live in plugins/SourceAdmin/lang. Bundled languages
 * are merged over the jar's version so new keys are never missing. Lookup order for a key:
 * player language, server default, en_US, then a visible "[key]" marker.
 */
public final class LanguageManager {

    private static final List<String> BUNDLED = List.of("es_ES", "en_US");
    private static final String FALLBACK = "en_US";

    private record LanguageData(Map<String, String> strings, Map<String, List<String>> lists) {
    }

    private final SourceAdmin plugin;
    private volatile Map<String, LanguageData> languages = Map.of();
    private volatile String defaultLanguage = FALLBACK;
    private final Set<String> reportedMissing = ConcurrentHashMap.newKeySet();

    public LanguageManager(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    /**
     * Loads all language files. Nothing is swapped in if loading fails, so a reload is safe.
     *
     * @return language code to the set of keys it lacks compared with the bundled en_US
     */
    public synchronized Map<String, Set<String>> reload() {
        File dir = new File(plugin.getDataFolder(), "lang");
        if (!dir.exists() && !dir.mkdirs()) {
            plugin.getLogger().warning("Could not create the lang folder.");
        }
        for (String code : BUNDLED) {
            if (!new File(dir, code + ".yml").exists()) {
                plugin.saveResource("lang/" + code + ".yml", false);
            }
        }

        Map<String, LanguageData> loaded = new TreeMap<>();
        File[] files = dir.listFiles((d, name) -> name.endsWith(".yml"));
        if (files != null) {
            for (File file : files) {
                String code = file.getName().substring(0, file.getName().length() - 4);
                LanguageData data = merge(loadBundled(code), YamlConfiguration.loadConfiguration(file));
                if (data.strings().isEmpty()) {
                    plugin.getLogger().warning("Language file " + file.getName() + " is empty or invalid; skipped.");
                    continue;
                }
                loaded.put(code, data);
            }
        }
        if (loaded.isEmpty()) {
            for (String code : BUNDLED) {
                LanguageData data = loadBundled(code);
                if (data != null) {
                    loaded.put(code, data);
                }
            }
        }
        if (loaded.isEmpty()) {
            throw new IllegalStateException("No language files are available");
        }

        String configured = plugin.configuration().get("config.yml").getString("default-language", FALLBACK);
        String resolved = findCode(loaded.keySet(), configured);
        if (resolved == null) {
            resolved = loaded.containsKey(FALLBACK) ? FALLBACK : loaded.keySet().iterator().next();
            plugin.getLogger().warning("default-language '" + configured + "' not found; using " + resolved + ".");
        }

        Map<String, Set<String>> missing = new TreeMap<>();
        LanguageData reference = loadBundled(FALLBACK);
        if (reference != null) {
            for (Map.Entry<String, LanguageData> entry : loaded.entrySet()) {
                Set<String> lacking = new TreeSet<>(reference.strings().keySet());
                lacking.removeAll(entry.getValue().strings().keySet());
                if (!lacking.isEmpty()) {
                    missing.put(entry.getKey(), lacking);
                    plugin.getLogger().warning("Language " + entry.getKey() + " is missing " + lacking.size()
                            + " key(s): " + String.join(", ", lacking));
                }
            }
        }

        this.languages = Collections.unmodifiableMap(loaded);
        this.defaultLanguage = resolved;
        this.reportedMissing.clear();
        plugin.getLogger().info("Loaded languages: " + String.join(", ", loaded.keySet())
                + " (default: " + resolved + ")");
        return missing;
    }

    private LanguageData loadBundled(String code) {
        try (InputStream in = plugin.getResource("lang/" + code + ".yml")) {
            if (in == null) {
                return null;
            }
            return merge(null, YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (IOException ex) {
            return null;
        }
    }

    private LanguageData merge(LanguageData base, ConfigurationSection overlay) {
        Map<String, String> strings = new HashMap<>();
        Map<String, List<String>> lists = new HashMap<>();
        if (base != null) {
            strings.putAll(base.strings());
            lists.putAll(base.lists());
        }
        for (String key : overlay.getKeys(true)) {
            Object value = overlay.get(key);
            if (value == null || value instanceof ConfigurationSection) {
                continue;
            }
            if (value instanceof List<?> list) {
                List<String> lines = new ArrayList<>();
                for (Object element : list) {
                    lines.add(String.valueOf(element));
                }
                lists.put(key, List.copyOf(lines));
                strings.put(key, String.join("<newline>", lines));
            } else {
                strings.put(key, String.valueOf(value));
            }
        }
        return new LanguageData(Map.copyOf(strings), Map.copyOf(lists));
    }

    // ------------------------------------------------------------------ language codes

    public List<String> availableLanguages() {
        return new ArrayList<>(languages.keySet());
    }

    public String defaultLanguage() {
        return defaultLanguage;
    }

    /** Matches user input such as "es", "es-es" or "ES_es" to a loaded language code. */
    public Optional<String> resolveCode(String input) {
        return Optional.ofNullable(findCode(languages.keySet(), input));
    }

    private static String findCode(Set<String> codes, String input) {
        if (input == null) {
            return null;
        }
        String normalized = input.trim().replace('-', '_').toLowerCase(Locale.ROOT);
        for (String code : codes) {
            if (code.toLowerCase(Locale.ROOT).equals(normalized)) {
                return code;
            }
        }
        for (String code : codes) {
            String lower = code.toLowerCase(Locale.ROOT);
            int underscore = lower.indexOf('_');
            if (underscore > 0 && lower.substring(0, underscore).equals(normalized)) {
                return code;
            }
        }
        return null;
    }

    public String displayName(String code) {
        LanguageData data = languages.get(code);
        String name = data == null ? null : data.strings().get("language.name");
        return name == null ? code : name;
    }

    /** Language that applies to this sender: the player's choice, otherwise the server default. */
    public String languageOf(CommandSender sender) {
        if (sender instanceof Player player) {
            String chosen = plugin.preferences().get(player.getUniqueId()).language();
            if (chosen != null && languages.containsKey(chosen)) {
                return chosen;
            }
        }
        return defaultLanguage;
    }

    /** Language code that applies to a player UUID (online or loading), falling back to the default. */
    public String codeOf(java.util.UUID uuid) {
        String chosen = plugin.preferences().get(uuid).language();
        return chosen != null && languages.containsKey(chosen) ? chosen : defaultLanguage;
    }

    /** Component in an explicit language, used where no Player object exists (e.g. login screens). */
    public Component componentFor(String code, String key, Placeholders placeholders) {
        return parse(raw(code, key), placeholders);
    }

    // ------------------------------------------------------------------ lookup

    public String raw(String code, String key) {
        String value = lookup(languages.get(code), key);
        if (value == null) {
            value = lookup(languages.get(defaultLanguage), key);
        }
        if (value == null) {
            value = lookup(languages.get(FALLBACK), key);
        }
        if (value == null) {
            if (reportedMissing.add(key)) {
                plugin.getLogger().warning("Missing translation key: " + key);
            }
            return "<red>[" + key + "]</red>";
        }
        return value;
    }

    private static String lookup(LanguageData data, String key) {
        return data == null ? null : data.strings().get(key);
    }

    private List<String> rawList(String code, String key) {
        List<String> list = listLookup(languages.get(code), key);
        if (list == null) {
            list = listLookup(languages.get(defaultLanguage), key);
        }
        if (list == null) {
            list = listLookup(languages.get(FALLBACK), key);
        }
        return list != null ? list : List.of(raw(code, key));
    }

    private static List<String> listLookup(LanguageData data, String key) {
        return data == null ? null : data.lists().get(key);
    }

    /** Raw template (legacy codes converted) for use as a trusted placeholder value. */
    public String template(CommandSender sender, String key) {
        return TextUtil.legacyToMiniMessage(raw(languageOf(sender), key));
    }

    // ------------------------------------------------------------------ components

    public Component component(CommandSender sender, String key, Placeholders placeholders) {
        return parse(raw(languageOf(sender), key), placeholders);
    }

    public Component component(CommandSender sender, String key) {
        return component(sender, key, Placeholders.EMPTY);
    }

    public List<Component> components(CommandSender sender, String key, Placeholders placeholders) {
        List<Component> result = new ArrayList<>();
        for (String line : rawList(languageOf(sender), key)) {
            result.add(parse(line, placeholders));
        }
        return result;
    }

    /** Resolves configured text: "lang:key" is translated, anything else is parsed as given. */
    public Component text(CommandSender sender, String textOrReference, Placeholders placeholders) {
        if (textOrReference == null) {
            return Component.empty();
        }
        if (textOrReference.startsWith("lang:")) {
            return component(sender, textOrReference.substring(5), placeholders);
        }
        return parse(textOrReference, placeholders);
    }

    /** Sends a prefixed message in the receiver's language. */
    public void send(CommandSender sender, String key, Placeholders placeholders) {
        String code = languageOf(sender);
        PlatformText.send(sender, parse(raw(code, "prefix") + raw(code, key), placeholders));
    }

    public void send(CommandSender sender, String key) {
        send(sender, key, Placeholders.EMPTY);
    }

    private Component parse(String template, Placeholders placeholders) {
        boolean legacy = plugin.configuration().get("config.yml").getBoolean("formatting.legacy-colors", true);
        String converted = legacy ? TextUtil.legacyToMiniMessage(template) : template;
        return TextUtil.deserialize(placeholders.apply(converted));
    }
}
