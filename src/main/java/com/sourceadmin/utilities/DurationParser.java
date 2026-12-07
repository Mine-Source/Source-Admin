package com.sourceadmin.utilities;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses durations such as "30m", "1d12h" or "2w" and formats remaining times. */
public final class DurationParser {

    private static final Pattern PART = Pattern.compile("(\\d+)([smhdw])", Pattern.CASE_INSENSITIVE);
    private static final Pattern FULL = Pattern.compile("(?:\\d+[smhdw])+", Pattern.CASE_INSENSITIVE);
    private static final long MAX_MILLIS = 3650L * 24 * 3600 * 1000;

    private DurationParser() {
    }

    /** @return the duration in milliseconds, or empty if the text is not a valid positive duration */
    public static Optional<Long> parse(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String text = input.trim();
        if (!FULL.matcher(text).matches()) {
            return Optional.empty();
        }
        long total = 0;
        Matcher matcher = PART.matcher(text);
        while (matcher.find()) {
            final long amount;
            try {
                amount = Long.parseLong(matcher.group(1));
            } catch (NumberFormatException ex) {
                return Optional.empty();
            }
            long unit = switch (Character.toLowerCase(matcher.group(2).charAt(0))) {
                case 's' -> 1000L;
                case 'm' -> 60_000L;
                case 'h' -> 3_600_000L;
                case 'd' -> 86_400_000L;
                default -> 604_800_000L;
            };
            if (amount > MAX_MILLIS / unit) {
                return Optional.empty();
            }
            total += amount * unit;
            if (total > MAX_MILLIS) {
                return Optional.empty();
            }
        }
        return total > 0 ? Optional.of(total) : Optional.empty();
    }

    /** Formats milliseconds as "1d 2h 3m 4s" (at most the three largest non-zero units). */
    public static String format(long millis) {
        long seconds = Math.max(0, millis / 1000);
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        StringBuilder out = new StringBuilder();
        int parts = 0;
        long[] values = {days, hours, minutes, secs};
        String[] names = {"d", "h", "m", "s"};
        for (int i = 0; i < values.length && parts < 3; i++) {
            if (values[i] > 0) {
                if (out.length() > 0) {
                    out.append(' ');
                }
                out.append(values[i]).append(names[i]);
                parts++;
            }
        }
        return out.length() == 0 ? "0s" : out.toString();
    }
}
