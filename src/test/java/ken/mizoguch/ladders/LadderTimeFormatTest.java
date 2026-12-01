package ken.mizoguch.ladders;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link LadderTimeFormat}.
 */
class LadderTimeFormatTest {

    @Test
    void formatsNanosecondsMicrosecondsMillisecondsAndSeconds() {
        assertEquals("0 ns", LadderTimeFormat.formatDuration(-50L));
        assertEquals("0 ns", LadderTimeFormat.formatDuration(0L));
        assertEquals("999 ns", LadderTimeFormat.formatDuration(999L));
        assertEquals("1.00 µs", LadderTimeFormat.formatDuration(1_000L));
        assertEquals("250.50 µs", LadderTimeFormat.formatDuration(250_500L));
        assertEquals("1.00 ms", LadderTimeFormat.formatDuration(1_000_000L));
        assertEquals("12.35 ms", LadderTimeFormat.formatDuration(12_346_000L));
        assertEquals("1.000 s", LadderTimeFormat.formatDuration(1_000_000_000L));
        assertEquals("2.500 s", LadderTimeFormat.formatDuration(2_500_000_000L));
    }

    @Test
    void isOverrunChecksPositiveIdealThreshold() {
        assertFalse(LadderTimeFormat.isOverrun(500L, 0L));
        assertFalse(LadderTimeFormat.isOverrun(500L, -10L));
        assertFalse(LadderTimeFormat.isOverrun(500L, 500L));
        assertFalse(LadderTimeFormat.isOverrun(499L, 500L));
        assertTrue(LadderTimeFormat.isOverrun(501L, 500L));
    }
}
