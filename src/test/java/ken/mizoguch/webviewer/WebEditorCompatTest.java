package ken.mizoguch.webviewer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless unit tests for {@link WebEditorCompat}.
 */
class WebEditorCompatTest {

    private static final class FakeClipboard implements WebEditorCompat.SystemClipboard {

        String plainText = "INITIAL_OS_TEXT";
        String htmlText = "<p>initial</p>";
        int writeCount;
        boolean throwOnWrite;
        boolean throwOnRead;

        @Override
        public String getString() {
            if (throwOnRead) {
                throw new IllegalStateException("Clipboard read busy");
            }
            return plainText;
        }

        @Override
        public String getHtml() {
            if (throwOnRead) {
                throw new IllegalStateException("Clipboard read busy");
            }
            return htmlText;
        }

        @Override
        public void setContent(String plain, String html) {
            if (throwOnWrite) {
                throw new IllegalStateException("Clipboard busy");
            }
            plainText = plain;
            htmlText = html;
            writeCount++;
        }
    }

    @Test
    void clipboardCoordinatorDefersAndCoalescesWrites() {
        FakeClipboard clipboard = new FakeClipboard();
        Deque<Runnable> queue = new ArrayDeque<>();
        WebEditorCompat.ClipboardCoordinator coordinator =
                new WebEditorCompat.ClipboardCoordinator(clipboard, queue::add);

        assertTrue(coordinator.scheduleWrite("FIRST_COPY", null));
        assertEquals(0, clipboard.writeCount, "Write must be deferred until queued task executes");
        assertEquals("INITIAL_OS_TEXT", clipboard.plainText);
        assertEquals("FIRST_COPY", coordinator.readText(),
                "Immediate paste before flush should read pending plain text");

        assertTrue(coordinator.scheduleWrite("SECOND_COPY", "<b>SECOND_COPY</b>"));
        assertEquals(2, queue.size());
        assertEquals("SECOND_COPY", coordinator.readText());
        assertEquals("<b>SECOND_COPY</b>", coordinator.readHtml());

        // Stale first task must be a no-op; WebKit clearing clipboard before flush must be overwritten by second task.
        queue.removeFirst().run();
        assertEquals(0, clipboard.writeCount);
        clipboard.plainText = null;

        queue.removeFirst().run();
        assertEquals(1, clipboard.writeCount);
        assertEquals("SECOND_COPY", clipboard.plainText);
        assertEquals("<b>SECOND_COPY</b>", clipboard.htmlText);
        assertEquals("SECOND_COPY", coordinator.readText());
        assertEquals("<b>SECOND_COPY</b>", coordinator.readHtml());
    }

    @Test
    void clipboardCoordinatorCancelClearAndLimitsWork() {
        FakeClipboard clipboard = new FakeClipboard();
        Deque<Runnable> queue = new ArrayDeque<>();
        WebEditorCompat.ClipboardCoordinator coordinator =
                new WebEditorCompat.ClipboardCoordinator(clipboard, queue::add);

        assertFalse(coordinator.scheduleWrite(null, null));
        String oversized = "x".repeat(WebEditorCompat.MAX_CLIPBOARD_CHARS + 1);
        assertFalse(coordinator.scheduleWrite(oversized, null));
        assertFalse(coordinator.scheduleWrite(null, oversized));
        assertTrue(queue.isEmpty());

        assertTrue(coordinator.scheduleWrite("CANCEL_ME", null));
        coordinator.cancelPendingWrite();
        assertEquals("INITIAL_OS_TEXT", coordinator.readText());
        queue.removeFirst().run();
        assertEquals(0, clipboard.writeCount);

        assertTrue(coordinator.scheduleWrite("CLEAR_ME", "<p>clear</p>"));
        coordinator.clear();
        queue.removeFirst().run();
        assertEquals(0, clipboard.writeCount);
        assertEquals("<p>initial</p>", coordinator.readHtml());

        clipboard.throwOnWrite = true;
        assertTrue(coordinator.scheduleWrite("FAIL_WRITE", null));
        assertDoesNotThrow(() -> queue.removeFirst().run());
        assertEquals("INITIAL_OS_TEXT", coordinator.readText());

        clipboard.throwOnRead = true;
        assertNull(coordinator.readText());
        assertNull(coordinator.readHtml());
    }

    @Test
    void prepareDroppedFilesReadsValidFilesAndSkipsInvalidEntries(@TempDir Path tempDir) throws Exception {
        Path jsFile = Files.writeString(tempDir.resolve("script.js"), "console.log('hi');", StandardCharsets.UTF_8);
        Path txtFile = Files.writeString(tempDir.resolve("notes.txt"), "hello world", StandardCharsets.UTF_8);
        Path subDir = Files.createDirectory(tempDir.resolve("folder"));
        Path missing = tempDir.resolve("missing.txt");

        List<File> input = new ArrayList<>();
        input.add(null);
        input.add(subDir.toFile());
        input.add(missing.toFile());
        input.add(jsFile.toFile());
        input.add(txtFile.toFile());

        WebEditorCompat.PreparedDrop drop = WebEditorCompat.prepareDroppedFiles(input);
        assertEquals(2, drop.files().size());
        assertEquals(3, drop.skippedReasons().size());

        WebEditorCompat.DroppedFilePayload first = drop.files().get(0);
        assertEquals("script.js", first.name());
        assertFalse(first.mimeType().isBlank());
        assertArrayEquals("console.log('hi');".getBytes(StandardCharsets.UTF_8),
                Base64.getDecoder().decode(first.base64()));

        String json = WebEditorCompat.toDroppedFilesJson(drop.files());
        JsonArray parsed = JsonParser.parseString(json).getAsJsonArray();
        assertEquals(2, parsed.size());
        JsonObject second = parsed.get(1).getAsJsonObject();
        assertEquals("notes.txt", second.get("name").getAsString());
        assertEquals("hello world",
                new String(Base64.getDecoder().decode(second.get("base64").getAsString()), StandardCharsets.UTF_8));
        assertEquals("[]", WebEditorCompat.toDroppedFilesJson(null));
    }

    @Test
    void prepareDroppedFilesEnforcesCountAndSizeLimits(@TempDir Path tempDir) throws Exception {
        Path small1 = Files.writeString(tempDir.resolve("a.txt"), "1234", StandardCharsets.UTF_8);
        Path tooLarge = Files.writeString(tempDir.resolve("big.txt"), "123456789", StandardCharsets.UTF_8);
        Path small2 = Files.writeString(tempDir.resolve("b.txt"), "5678", StandardCharsets.UTF_8);
        Path small3 = Files.writeString(tempDir.resolve("c.txt"), "90", StandardCharsets.UTF_8);

        WebEditorCompat.PreparedDrop drop = WebEditorCompat.prepareDroppedFiles(
                List.of(small1.toFile(), tooLarge.toFile(), small2.toFile(), small3.toFile()),
                3,
                5L,
                6L);
        assertEquals(1, drop.files().size());
        assertEquals("a.txt", drop.files().get(0).name());
        assertEquals(3, drop.skippedReasons().size());

        assertTrue(WebEditorCompat.prepareDroppedFiles(null).files().isEmpty());
        assertTrue(WebEditorCompat.prepareDroppedFiles(List.of()).files().isEmpty());
    }

    @Test
    void clientCoordsAndShimScriptsAreWellFormed() {
        assertEquals(100.0, WebEditorCompat.toClientCoord(125.0, 1.25), 1e-6);
        assertEquals(200.0, WebEditorCompat.toClientCoord(100.0, 0.5), 1e-6);
        assertEquals(42.0, WebEditorCompat.toClientCoord(42.0, 0.0), 1e-6);
        assertEquals(42.0, WebEditorCompat.toClientCoord(42.0, Double.NaN), 1e-6);
        assertEquals(0.0, WebEditorCompat.toClientCoord(Double.POSITIVE_INFINITY, 1.0), 1e-6);

        assertEquals("application/json", WebEditorCompat.detectMimeType(null, "data.json"));
        assertEquals("application/octet-stream", WebEditorCompat.detectMimeType(null, "binary.unknownext"));

        assertTrue(WebEditorCompat.COMPAT_SHIM_FACTORY_SCRIPT.contains("ClipboardEvent"));
        assertTrue(WebEditorCompat.COMPAT_SHIM_FACTORY_SCRIPT.contains("effectAllowed"));
        assertTrue(WebEditorCompat.COMPAT_SHIM_FACTORY_SCRIPT.contains("dispatchFileDrop"));
        assertTrue(WebEditorCompat.EDITOR_FOCUS_CHECK_SCRIPT.contains(".ace_editor"));
    }
}
