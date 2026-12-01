package ken.mizoguch.ladders;

import java.util.Locale;

/**
 * Duration formatting and overrun helpers for Ladders status-bar cycle metrics.
 */
final class LadderTimeFormat {

    private LadderTimeFormat() {
    }

    static String formatDuration(long nanos) {
        if (nanos <= 0L) {
            return "0 ns";
        }
        if (nanos < 1_000L) {
            return nanos + " ns";
        }
        if (nanos < 1_000_000L) {
            return String.format(Locale.ROOT, "%.2f µs", nanos / 1_000.0);
        }
        if (nanos < 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.2f ms", nanos / 1_000_000.0);
        }
        return String.format(Locale.ROOT, "%.3f s", nanos / 1_000_000_000.0);
    }

    static boolean isOverrun(long actualNanos, long idealNanos) {
        return (idealNanos > 0L) && (actualNanos > idealNanos);
    }
}
