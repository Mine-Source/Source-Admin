package com.sourceadmin.utilities;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Timestamps are stored as UTC epoch milliseconds and displayed in UTC. */
public final class DateUtil {

    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private DateUtil() {
    }

    public static String format(long epochMillis) {
        return epochMillis <= 0 ? "-" : FORMAT.format(Instant.ofEpochMilli(epochMillis));
    }
}
