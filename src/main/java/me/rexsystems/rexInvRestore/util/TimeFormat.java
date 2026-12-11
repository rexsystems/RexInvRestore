package me.rexsystems.rexInvRestore.util;

/**
 * Formats durations like "3d 4h" or "12m 5s", keeping the two largest units.
 */
public final class TimeFormat {

    private TimeFormat() {
    }

    public static String ago(long millis, String days, String hours, String minutes, String seconds) {
        long total = Math.max(0L, millis / 1000L);
        long[] values = {total / 86_400L, (total % 86_400L) / 3_600L, (total % 3_600L) / 60L, total % 60L};
        String[] units = {days, hours, minutes, seconds};
        int first = 0;
        while (first < values.length - 1 && values[first] == 0L) {
            first++;
        }
        StringBuilder out = new StringBuilder().append(values[first]).append(units[first]);
        if (first + 1 < values.length && values[first + 1] > 0L) {
            out.append(' ').append(values[first + 1]).append(units[first + 1]);
        }
        return out.toString();
    }

    public static String number(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.05) {
            return Long.toString(Math.round(value));
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }
}
