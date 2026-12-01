package ken.mizoguch.ladders;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link LadderPdfExporter} : the pages of the pdf are drawn from the json
 * representation of the ladders, so the nodes of the editor of the ladders are not needed.
 */
class LadderPdfExporterTest {

    private static final int GRID_COLUMN = 10;
    private static final int GRID_ROW = 10;

    /**
     * a json ladder with the given names, without any block : a page is drawn for each
     * ladder, so the drawing of the blocks is not used
     *
     * @param names
     * @return
     */
    private static LadderJson ladderJson(String... names) {
        LadderJson ladderJson = new LadderJson();

        for (int index = 0; index < names.length; index++) {
            ladderJson.addLadder(new LadderJsonLadder(index, names[index], GRID_COLUMN, GRID_ROW));
        }
        return ladderJson;
    }

    @Test
    void anExportWithoutFileAnswersNull(@TempDir Path directory) {
        LadderPdfExporter exporter = new LadderPdfExporter(ladderJson("ladder"), "ladder.json",
                new CopyOnWriteArrayList<>());

        assertNull(exporter.export(null));
    }

    @Test
    void laddersWithoutBlocksAreExported(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("ladders.pdf");
        LadderPdfExporter exporter = new LadderPdfExporter(ladderJson("ladder_1", "ladder_2"), "ladders.json",
                new CopyOnWriteArrayList<>());

        // the given file is answered when the pdf is written
        assertSame(file, exporter.export(file));
        assertTrue(Files.exists(file));
        assertEquals("%PDF-", new String(Files.readAllBytes(file), StandardCharsets.US_ASCII).substring(0, 5));
        // the font of the pages is embedded : a page without block is not a empty file
        assertTrue(Files.size(file) > 1024, "the pdf of the two ladders is too small");
    }

    @Test
    void anExportOfANotWritableFileAnswersNull(@TempDir Path directory) {
        Path file = directory.resolve("directory.pdf").resolve("ladder.pdf");
        LadderPdfExporter exporter = new LadderPdfExporter(ladderJson("ladder"), null,
                new CopyOnWriteArrayList<>());

        // the parent directory does not exist : the error of the writing is not thrown
        assertNull(exporter.export(file));
    }

    @Test
    void scriptBlockWithRemovedScriptIsExported(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("scriptless.pdf");
        LadderJson json = ladderJson("ladder");
        json.getLadders().get(0).addBlock(new LadderJsonBlock(1, 1, LadderBlock.SCRIPT.toString(),
                false, false, "IO_SCRIPT", null, null, null));
        LadderPdfExporter exporter = new LadderPdfExporter(json, "ladder.json", new CopyOnWriteArrayList<>());

        assertSame(file, exporter.export(file));
        assertTrue(Files.exists(file));
    }

    @Test
    void blockCommentAndScriptWithControlCharsExportSafely(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("sanitized.pdf");
        LadderJson json = ladderJson("line\nname");
        json.getLadders().get(0).addBlock(new LadderJsonBlock(1, 1, LadderBlock.BLOCK_COMMENT.toString(),
                false, false, null, "hello\r\nworld\t!", null, null));
        json.getLadders().get(0).addBlock(new LadderJsonBlock(2, 1, LadderBlock.SCRIPT.toString(),
                false, false, "IO_SCRIPT", null, null, "x();\ny();"));
        json.getLadders().get(0).addBlock(new LadderJsonBlock(3, 1, "UNKNOWN_BLOCK",
                false, false, "", null, null, null));
        LadderPdfExporter exporter = new LadderPdfExporter(json, "ladder\t.json", new CopyOnWriteArrayList<>());

        assertSame(file, exporter.export(file));
        assertTrue(Files.exists(file));
    }

    @Test
    void nonBmpEmojiAndRareUnicodeExportSafely(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("unicode.pdf");
        LadderJson json = ladderJson("ladder\uD83D\uDE00");
        json.getLadders().get(0).addBlock(new LadderJsonBlock(1, 1, LadderBlock.BLOCK_COMMENT.toString(),
                false, false, null, "\uD83D\uDE00\uD83D\uDE80 \u65E5\u672C\u8A9E \uD842\uDFB7", null, null));
        LadderPdfExporter exporter = new LadderPdfExporter(json, "emoji\uD83D\uDE00.json",
                new CopyOnWriteArrayList<>());

        assertSame(file, exporter.export(file));
        assertTrue(Files.exists(file));
        try (PDDocument doc = Loader.loadPDF(file.toFile())) {
            assertEquals(1, doc.getNumberOfPages());
        }
    }

    @Test
    void multiPageAndOutOfOrderBlocksExportWithConsistentMargin(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("multipage.pdf");
        LadderJson json = new LadderJson();
        LadderJsonLadder ladder = new LadderJsonLadder(1, "multipage", 10, 40);
        ladder.addBlock(new LadderJsonBlock(9, 35, LadderBlock.OUT.toString(),
                false, false, "Y35", "last", null, null));
        ladder.addBlock(new LadderJsonBlock(5, 2, LadderBlock.TIMER_NOT.toString(),
                false, false, "TN2", "tnot", null, null));
        ladder.addBlock(new LadderJsonBlock(5, 18, LadderBlock.COUNTER_NOT.toString(),
                false, false, "CN18", "cnot", null, null));
        ladder.addBlock(new LadderJsonBlock(1, 18, LadderBlock.BLOCK_COMMENT.toString(),
                false, false, null, "comment row 18", null, null));
        json.addLadder(ladder);

        LadderPdfExporter exporter = new LadderPdfExporter(json, "multipage.json", new CopyOnWriteArrayList<>());
        assertSame(file, exporter.export(file));
        assertTrue(Files.exists(file));

        try (PDDocument doc = Loader.loadPDF(file.toFile())) {
            assertTrue(doc.getNumberOfPages() >= 2);
            try (InputStream is = doc.getPage(0).getContents()) {
                String content = new String(is.readAllBytes(), StandardCharsets.ISO_8859_1);
                assertTrue(content.contains("56.69"), "Expected 20mm margin (56.69pt) in content stream");
            }
        }
    }

    @Test
    void pdfOptionsSupportA3LandscapeGridLinesAndIoAppendix(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("a3-landscape-appendix.pdf");
        LadderJson json = ladderJson("main");
        json.getLadders().get(0).addBlock(new LadderJsonBlock(1, 1, LadderBlock.LOAD.toString(),
                false, false, "X0", null, null, null));
        json.getLadders().get(0).addBlock(new LadderJsonBlock(9, 1, LadderBlock.TIMER_NOT.toString(),
                false, false, "T0", null, null, null));
        json.addComment(new LadderJsonComment(0, "X0", "Start Input", 1.0));
        json.addComment(new LadderJsonComment(0, "T0", "Off Delay Timer", 500.0));

        LadderPdfOptions opts = new LadderPdfOptions(
                LadderPdfOptions.PaperSize.A3,
                LadderPdfOptions.Orientation.LANDSCAPE,
                true,
                true);
        LadderPdfExporter exporter = new LadderPdfExporter(json, "opts.json", new CopyOnWriteArrayList<>(), opts);
        assertSame(file, exporter.export(file));
        assertTrue(Files.exists(file));

        try (PDDocument doc = Loader.loadPDF(file.toFile())) {
            assertEquals(2, doc.getNumberOfPages(), "Expected 1 ladder page + 1 I/O appendix page");
            var mediaBox = doc.getPage(0).getMediaBox();
            assertTrue(mediaBox.getWidth() > mediaBox.getHeight(), "Expected landscape orientation");
            assertTrue(mediaBox.getWidth() > 1100f, "Expected A3 landscape width > 1100pt");
        }
    }
}
