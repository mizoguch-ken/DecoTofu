package ken.mizoguch.webviewer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WebDownloadSupport}.
 */
class WebDownloadSupportTest {

    @Test
    void downloadModeAndDispositionAndMimeHelpersWork() {
        assertEquals(WebDownloadSupport.DownloadMode.ASK, WebDownloadSupport.DownloadMode.parse(null));
        assertEquals(WebDownloadSupport.DownloadMode.ASK, WebDownloadSupport.DownloadMode.parse("ask"));
        assertEquals(WebDownloadSupport.DownloadMode.AUTO, WebDownloadSupport.DownloadMode.parse("auto"));
        assertEquals(WebDownloadSupport.DownloadMode.AUTO, WebDownloadSupport.DownloadMode.parse(" AUTO "));
        assertEquals(WebDownloadSupport.DownloadMode.ASK, WebDownloadSupport.DownloadMode.parse("other"));

        assertTrue(WebDownloadSupport.isAttachmentDisposition("attachment; filename=\"a.zip\""));
        assertTrue(WebDownloadSupport.isAttachmentDisposition(" ATTACHMENT "));
        assertFalse(WebDownloadSupport.isAttachmentDisposition("inline; filename=\"a.pdf\""));
        assertFalse(WebDownloadSupport.isAttachmentDisposition(null));

        assertTrue(WebDownloadSupport.isHtmlMimeType("text/html; charset=utf-8"));
        assertTrue(WebDownloadSupport.isHtmlMimeType("application/xhtml+xml"));
        assertFalse(WebDownloadSupport.isHtmlMimeType("application/json"));
        assertFalse(WebDownloadSupport.isHtmlMimeType("text/csv"));

        assertEquals(".pdf", WebDownloadSupport.extensionForMimeType("application/pdf; charset=binary"));
        assertEquals(".json", WebDownloadSupport.extensionForMimeType("application/json"));
        assertEquals(".csv", WebDownloadSupport.extensionForMimeType("text/csv"));
        assertEquals(".zip", WebDownloadSupport.extensionForMimeType("application/zip"));
        assertEquals(".xlsx", WebDownloadSupport.extensionForMimeType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        assertEquals("", WebDownloadSupport.extensionForMimeType("application/octet-stream"));
    }

    @Test
    void sanitizeFileNameProtectsTraversalReservedNamesAndInfersExtension() {
        assertEquals("evil_name_.csv",
                WebDownloadSupport.sanitizeFileName("../../evil:name?.csv", "text/csv"));
        assertEquals("_CON.txt",
                WebDownloadSupport.sanitizeFileName("CON.txt", "text/plain"));
        assertEquals("_nul",
                WebDownloadSupport.sanitizeFileName("nul", "application/octet-stream"));
        assertEquals("_COM1.json",
                WebDownloadSupport.sanitizeFileName("COM1", "application/json"));
        assertEquals("_LPT9.log",
                WebDownloadSupport.sanitizeFileName("LPT9.log", null));
        assertEquals("export.csv",
                WebDownloadSupport.sanitizeFileName("export", "text/csv; charset=utf-8"));
        assertEquals("download.json",
                WebDownloadSupport.sanitizeFileName("..", "application/json"));
        assertEquals("download",
                WebDownloadSupport.sanitizeFileName("", null));

        String longName = "a".repeat(200) + ".zip";
        String truncated = WebDownloadSupport.sanitizeFileName(longName, "application/zip");
        assertTrue(truncated.length() <= 150);
        assertTrue(truncated.endsWith(".zip"));
    }

    @Test
    void resolveUniqueTargetNumbersConflictsAndPreservesCompoundExtensions(@TempDir Path tempDir) throws Exception {
        Path first = WebDownloadSupport.resolveUniqueTarget(tempDir, "report.pdf");
        assertEquals(tempDir.resolve("report.pdf"), first);
        Files.writeString(first, "1");

        Path second = WebDownloadSupport.resolveUniqueTarget(tempDir, "report.pdf");
        assertEquals(tempDir.resolve("report (1).pdf"), second);
        Files.writeString(second, "2");

        Path third = WebDownloadSupport.resolveUniqueTarget(tempDir, "report.pdf");
        assertEquals(tempDir.resolve("report (2).pdf"), third);

        Path archive = tempDir.resolve("backup.tar.gz");
        Files.writeString(archive, "a");
        Path archiveNext = WebDownloadSupport.resolveUniqueTarget(tempDir, "backup.tar.gz");
        assertEquals(tempDir.resolve("backup (1).tar.gz"), archiveNext);
    }

    @Test
    void parseDataUriHandlesBase64PercentEncodedOversizeAndInvalid() throws Exception {
        String jsonText = "{\"ok\":true}";
        String b64Uri = "data:application/json;base64,"
                + Base64.getEncoder().encodeToString(jsonText.getBytes(StandardCharsets.UTF_8));
        WebDownloadSupport.DataPayload jsonPayload = WebDownloadSupport.parseDataUri(b64Uri, "result", 1024);
        assertEquals("application/json", jsonPayload.mimeType());
        assertEquals("result.json", jsonPayload.suggestedFileName());
        assertEquals(jsonText, new String(jsonPayload.bytes(), StandardCharsets.UTF_8));

        String csvUri = "data:text/csv,a%2Cb%0A1%2C2";
        WebDownloadSupport.DataPayload csvPayload = WebDownloadSupport.parseDataUri(csvUri, null, 1024);
        assertEquals("text/csv", csvPayload.mimeType());
        assertEquals("download.csv", csvPayload.suggestedFileName());
        assertEquals("a,b\n1,2", new String(csvPayload.bytes(), StandardCharsets.UTF_8));

        assertThrows(IOException.class, () -> WebDownloadSupport.parseDataUri(b64Uri, "x", 4));
        assertThrows(IOException.class, () -> WebDownloadSupport.parseDataUri("https://example.com/a", "x", 1024));
        assertThrows(IOException.class, () -> WebDownloadSupport.parseDataUri("data:text/plain", "x", 1024));
    }

    @Test
    void responseDetectionFailureHeuristicsFormattingAndMoveWork(@TempDir Path tempDir) throws Exception {
        byte[] zipBytes = new byte[] { 'P', 'K', 3, 4 };
        byte[] htmlBytes = "<!DOCTYPE html><html></html>".getBytes(StandardCharsets.UTF_8);

        assertTrue(WebDownloadSupport.isDownloadableResponse(
                200, "application/zip", null, zipBytes, zipBytes.length));
        assertTrue(WebDownloadSupport.isDownloadableResponse(
                200, "text/html", "attachment; filename=\"page.html\"", htmlBytes, htmlBytes.length));
        assertFalse(WebDownloadSupport.isDownloadableResponse(
                200, "text/html; charset=utf-8", "inline", htmlBytes, htmlBytes.length));
        assertFalse(WebDownloadSupport.isDownloadableResponse(
                200, "text/plain", null, htmlBytes, htmlBytes.length));
        assertFalse(WebDownloadSupport.isDownloadableResponse(
                404, "application/zip", null, zipBytes, zipBytes.length));
        assertFalse(WebDownloadSupport.isDownloadableResponse(
                204, "application/zip", null, new byte[0], 0));

        assertTrue(WebDownloadSupport.isPossibleDownloadOrPdfFailure(
                "https://example.com/archive.zip", new Throwable("Invalid response from server")));
        assertTrue(WebDownloadSupport.isPossibleDownloadOrPdfFailure(
                "https://example.com/export.csv", new Throwable("Unknown error")));
        assertFalse(WebDownloadSupport.isPossibleDownloadOrPdfFailure(
                "https://example.com/archive.zip", new Throwable("SSL handshake failed")));
        assertFalse(WebDownloadSupport.isPossibleDownloadOrPdfFailure(
                "https://example.com/archive.zip", new Throwable("File not found")));
        assertFalse(WebDownloadSupport.isPossibleDownloadOrPdfFailure(
                "https://example.com/archive.zip", new Throwable("Connection timed out")));

        assertEquals("0 B", WebDownloadSupport.formatByteSize(0L));
        assertEquals("512 B", WebDownloadSupport.formatByteSize(512L));
        assertEquals("2.0 KB", WebDownloadSupport.formatByteSize(2048L));
        assertEquals("1.5 MB", WebDownloadSupport.formatByteSize(1572864L));

        Path src = tempDir.resolve("dl.part");
        Path dst = tempDir.resolve("nested").resolve("final.txt");
        Files.writeString(src, "hello download");
        WebDownloadSupport.moveOrCopyReplace(src, dst);
        assertFalse(Files.exists(src));
        assertEquals("hello download", Files.readString(dst));

        assertEquals("_CON.txt",
                WebDownloadSupport.sanitizeFileName("CON .", "text/plain"));
        assertEquals("reportpdf.exe",
                WebDownloadSupport.sanitizeFileName("report\u202Epdf.exe", null));
        Path privTemp = WebDownloadSupport.getOrCreateTempDir();
        assertTrue(Files.isDirectory(privTemp));

        assertFalse(Set.of(WebDownloadSupport.defaultDownloadDirectory().toString()).isEmpty());
    }

    @Test
    void ssrfCheckBlocksUnresolvableHostCgnatAndUlaForUntrustedOrigins() {
        java.net.URI unresolvable = java.net.URI.create("https://nonexistent.invalid.example/file.pdf");
        assertTrue(WebDownloadSupport.isSsrfBlocked(unresolvable, "https://other.example/", true));
        assertFalse(WebDownloadSupport.isSsrfBlocked(unresolvable, "https://other.example/", false));

        java.net.URI loopback = java.net.URI.create("http://127.0.0.1:8080/secret.pdf");
        assertTrue(WebDownloadSupport.isSsrfBlocked(loopback, "https://evil.example/", true));
        assertFalse(WebDownloadSupport.isSsrfBlocked(loopback, "http://127.0.0.1:8080/app", true));

        java.net.URI cgnat = java.net.URI.create("http://100.64.0.1/internal");
        assertTrue(WebDownloadSupport.isSsrfBlocked(cgnat, "http://100.64.0.1/", true));

        java.net.URI ula = java.net.URI.create("http://[fd00::1]/internal");
        assertTrue(WebDownloadSupport.isSsrfBlocked(ula, "http://[fd00::1]/", true));
    }
}
