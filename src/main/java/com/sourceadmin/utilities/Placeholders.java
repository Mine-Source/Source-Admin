package com.sourceadmin.utilities;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable set of {name} placeholders. Values passed to {@link #with} are escaped so
 * they can never inject MiniMessage tags; use {@link #withRaw} only for trusted text.
 */
public final class Placeholders {

    public static final Placeholders EMPTY = new Placeholders(Map.of());

    private final Map<String, String> values;

    private Placeholders(Map<String, String> values) {
        this.values = values;
    }

    public static Placeholders of(String... pairs) {
        if (pairs.length % 2 != 0) {
            throw new IllegalArgumentException("Placeholders require key/value pairs");
        }
        Placeholders result = EMPTY;
        for (int i = 0; i < pairs.length; i += 2) {
            result = result.with(pairs[i], pairs[i + 1]);
        }
        return result;
    }

    public Placeholders with(String key, String value) {
        return withRaw(key, TextUtil.escape(value));
    }

    public Placeholders withRaw(String key, String raw) {
        Map<String, String> copy = new LinkedHashMap<>(values);
        copy.put(key, raw == null ? "" : raw);
        return new Placeholders(copy);
    }

    public String apply(String template) {
        if (template == null) {
            return "";
        }
        if (values.isEmpty()) {
            return template;
        }
        String result = template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return result;
    }
}
