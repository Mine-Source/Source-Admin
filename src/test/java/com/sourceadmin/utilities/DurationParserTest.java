package com.sourceadmin.utilities;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DurationParserTest {

    @Test
    void parsesCombinedDurations() {
        assertEquals(Optional.of(131_400_000L), DurationParser.parse("1d12h30m"));
        assertEquals(Optional.of(604_800_000L), DurationParser.parse("1w"));
        assertEquals(Optional.of(30_000L), DurationParser.parse("30S"));
    }

    @Test
    void rejectsMalformedZeroAndOverLimitDurations() {
        assertTrue(DurationParser.parse(null).isEmpty());
        assertTrue(DurationParser.parse("").isEmpty());
        assertTrue(DurationParser.parse("0s").isEmpty());
        assertTrue(DurationParser.parse("2hours").isEmpty());
        assertTrue(DurationParser.parse("1h-5m").isEmpty());
        assertTrue(DurationParser.parse("999999999999999999999999999999s").isEmpty());
        assertTrue(DurationParser.parse("3651d").isEmpty());
    }

    @Test
    void formatsOnlyTheThreeLargestUnits() {
        assertEquals("1d 1h 1m", DurationParser.format(90_061_000L));
        assertEquals("0s", DurationParser.format(-1L));
    }
}
