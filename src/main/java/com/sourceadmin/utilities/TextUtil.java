package com.sourceadmin.utilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Text helpers: MiniMessage parsing and legacy colour conversion. */
public final class TextUtil {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Pattern HEX = Pattern.compile("[&§]#([A-Fa-f0-9]{6})");
    private static final Pattern LEGACY = Pattern.compile("[&§]([0-9a-fA-Fk-oK-OrR])");

    private TextUtil() {
    }

    /** Converts legacy codes (&a, §a, &#RRGGBB) into MiniMessage tags. */
    public static String legacyToMiniMessage(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        if (input.indexOf('&') < 0 && input.indexOf('§') < 0) {
            return input;
        }
        String converted = HEX.matcher(input).replaceAll("<#$1>");
        Matcher matcher = LEGACY.matcher(converted);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            char code = Character.toLowerCase(matcher.group(1).charAt(0));
            matcher.appendReplacement(result, Matcher.quoteReplacement("<" + tagFor(code) + ">"));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String tagFor(char code) {
        return switch (code) {
            case '0' -> "black";
            case '1' -> "dark_blue";
            case '2' -> "dark_green";
            case '3' -> "dark_aqua";
            case '4' -> "dark_red";
            case '5' -> "dark_purple";
            case '6' -> "gold";
            case '7' -> "gray";
            case '8' -> "dark_gray";
            case '9' -> "blue";
            case 'a' -> "green";
            case 'b' -> "aqua";
            case 'c' -> "red";
            case 'd' -> "light_purple";
            case 'e' -> "yellow";
            case 'f' -> "white";
            case 'k' -> "obfuscated";
            case 'l' -> "bold";
            case 'm' -> "strikethrough";
            case 'n' -> "underlined";
            case 'o' -> "italic";
            default -> "reset";
        };
    }

    /** Escapes MiniMessage tags so untrusted text is shown literally. */
    public static String escape(String input) {
        return input == null ? "" : MINI.escapeTags(input);
    }

    /** "ender_dragon" or "ENDER_DRAGON" becomes "Ender Dragon". */
    public static String pretty(String key) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (String part : key.toLowerCase(java.util.Locale.ROOT).split("[_\\-.]")) {
            if (part.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.toString();
    }

    public static Component deserialize(String miniMessage) {
        return MINI.deserialize(miniMessage == null ? "" : miniMessage);
    }
}
