package com.sourceadmin.modules.community;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Helpers for configurable labels ("plain text" or "lang:key"). */
public final class CommunityText {

    private CommunityText() {
    }

    /** Plain text in the server default language, used when a label must be stored in the database. */
    public static String plain(SourceAdmin plugin, String value) {
        if (value != null && value.startsWith("lang:")) {
            return PlainTextComponentSerializer.plainText().serialize(plugin.languages().componentFor(
                    plugin.languages().defaultLanguage(), value.substring(5), Placeholders.EMPTY));
        }
        return value == null ? "" : value;
    }

    public static List<String> ids(SourceAdmin plugin, String file, String section) {
        return new ArrayList<>(plugin.configuration().childKeys(file, section));
    }

    public static String label(SourceAdmin plugin, String file, String section, String id) {
        FileConfiguration cfg = plugin.configuration().get(file);
        return cfg.getString(section + "." + id, id);
    }

    public static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    public static String limit(String text, int max) {
        String trimmed = text == null ? "" : text.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }
}
