package ken.mizoguch.console;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Console}.
 */
class ConsoleTest {

    @TempDir
    Path tempDir;

    @AfterEach
    void tearDown() {
        Console.close();
    }

    @Test
    void setPrintStreamCreatesFileAndWritesLines() throws Exception {
        Path file = tempDir.resolve("console.log");

        assertTrue(Console.setPrintStream(file));
        Console.write("ConsoleTest", "hello", false);
        Console.write("ConsoleTest", "bad", true);

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).matches(
                "\\d{4}/\\d{2}/\\d{2} \\d{2}:\\d{2}:\\d{2} :: ConsoleTest :: hello"));
        assertTrue(lines.get(1).matches(
                "\\d{4}/\\d{2}/\\d{2} \\d{2}:\\d{2}:\\d{2} :: ConsoleTest Error :: bad"));
    }

    @Test
    void setPrintStreamRequiresExistingParent() {
        assertFalse(Console.setPrintStream(tempDir.resolve("missing").resolve("console.log")));
        assertFalse(Console.setPrintStream(Paths.get("console.log")));
    }

    @Test
    void setPrintStreamNullClosesStreamAndReturnsFalse() throws Exception {
        Path file = tempDir.resolve("console.log");

        assertTrue(Console.setPrintStream(file));
        Console.write("ConsoleTest", "open", false);
        assertFalse(Console.setPrintStream(null));
        assertFalse(Console.setPrintStream(null));

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        assertEquals(1, lines.size());
    }

    @Test
    void writeStackTraceWritesToActiveStream() throws Exception {
        Path file = tempDir.resolve("trace.log");
        assertTrue(Console.setPrintStream(file));

        RuntimeException throwable = new RuntimeException("trace-message");
        Console.writeStackTrace(ConsoleTest.class.getName(), throwable);

        String content = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(content.contains("java.lang.RuntimeException: trace-message"));
        assertTrue(content.contains(ConsoleTest.class.getName() + " writeStackTraceWritesToActiveStream"));
    }

    @Test
    void writeStackTraceEmitsTimestampAndLoggerNameEvenWhenNameIsNotOnStack() throws Exception {
        Path file = tempDir.resolve("trace-custom-name.log");
        assertTrue(Console.setPrintStream(file));

        Console.writeStackTrace("UnrelatedComponentLogger", new RuntimeException("boom"));

        String content = Files.readString(file, StandardCharsets.UTF_8);
        String firstLine = content.lines().findFirst().orElse("");
        assertTrue(firstLine.matches("\\d{4}/\\d{2}/\\d{2} \\d{2}:\\d{2}:\\d{2} UnrelatedComponentLogger"),
                "Unexpected header line: " + firstLine);
        assertTrue(content.contains("java.lang.RuntimeException: boom"));
    }

    @Test
    void writeFallsBackToLoggerWhenStreamClosed() {
        assertDoesNotThrow(() -> {
            Console.write("ConsoleTest", "logged", true);
            Console.write("ConsoleTest", "logged", false);
            Console.write(null, "null logger", false);
            Console.writeStackTrace(ConsoleTest.class.getName(), new RuntimeException("logged"));
            Console.writeStackTrace(null, new RuntimeException("null logger"));
            Console.writeStackTrace(ConsoleTest.class.getName(), null);
        });
    }

    @Test
    void ringBufferAndListenersCaptureAndClearEntries() {
        Console.clearEntries();
        java.util.List<Console.LogEntry> received = new java.util.ArrayList<>();
        java.util.function.Consumer<Console.LogEntry> listener = received::add;
        Console.addListener(listener);
        try {
            Console.write("RingTest", "info msg", false);
            Console.write("RingTest", "err msg", true);
            assertEquals(2, received.size());
            assertFalse(received.get(0).error());
            assertTrue(received.get(1).error());
            assertTrue(received.get(0).formatLine().endsWith(" :: RingTest :: info msg"));
            assertTrue(received.get(1).formatLine().endsWith(" :: RingTest Error :: err msg"));

            List<Console.LogEntry> recent = Console.getRecentEntries();
            assertEquals(2, recent.size());

            for (int i = 0; i < 1050; i++) {
                Console.write("Burst", "m-" + i, false);
            }
            List<Console.LogEntry> bounded = Console.getRecentEntries();
            assertEquals(1000, bounded.size());
            assertEquals("m-50", bounded.get(0).message());
            assertEquals("m-1049", bounded.get(999).message());
        } finally {
            Console.removeListener(listener);
            Console.clearEntries();
        }
        assertTrue(Console.getRecentEntries().isEmpty());
    }

    @Test
    void setPrintStreamAppendsInsteadOfTruncatingExistingLog() throws Exception {
        Path file = tempDir.resolve("append.log");
        assertTrue(Console.setPrintStream(file));
        Console.write("ConsoleTest", "first-line", false);
        Console.close();

        assertTrue(Console.setPrintStream(file));
        Console.write("ConsoleTest", "second-line", false);
        Console.close();

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).endsWith("first-line"));
        assertTrue(lines.get(1).endsWith("second-line"));
    }
}
