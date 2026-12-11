package me.rexsystems.rexInvRestore.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeFormatTest {

    private static String ago(long seconds) {
        return TimeFormat.ago(seconds * 1000L, "d", "h", "m", "s");
    }

    @Test
    void keepsTheTwoLargestUnits() {
        assertEquals("0s", ago(0));
        assertEquals("45s", ago(45));
        assertEquals("2m 5s", ago(125));
        assertEquals("1h 1m", ago(3_661));
        assertEquals("3d 4h", ago(3 * 86_400 + 4 * 3_600 + 59));
    }

    @Test
    void skipsAZeroSecondUnit() {
        assertEquals("2d", ago(2 * 86_400 + 30));
        assertEquals("1h", ago(3_600));
    }

    @Test
    void clampsNegativeDurations() {
        assertEquals("0s", TimeFormat.ago(-5_000L, "d", "h", "m", "s"));
    }

    @Test
    void formatsNumbers() {
        assertEquals("20", TimeFormat.number(20.0));
        assertEquals("7.5", TimeFormat.number(7.5));
    }
}
