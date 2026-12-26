package ken.mizoguch.webviewer;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WebPdfLoader}.
 */
class WebPdfLoaderTest {

    private static byte[] createSamplePdfBytes() throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.setNonStrokingColor(Color.BLUE);
                cs.addRect(50, 50, 100, 100);
                cs.fill();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void mimeAndUrlExtensionDetectionWork() {
        assertTrue(WebPdfLoader.isPdfMimeType("application/pdf"));
        assertTrue(WebPdfLoader.isPdfMimeType("application/pdf; charset=binary"));
        assertTrue(WebPdfLoader.isPdfMimeType("  APPLICATION/X-PDF ; qs=0.8 "));
        assertTrue(WebPdfLoader.isPdfMimeType("text/pdf"));
        assertFalse(WebPdfLoader.isPdfMimeType("text/html; charset=utf-8"));
        assertFalse(WebPdfLoader.isPdfMimeType("application/octet-stream"));
        assertFalse(WebPdfLoader.isPdfMimeType(null));
        assertFalse(WebPdfLoader.isPdfMimeType("   "));

        assertTrue(WebPdfLoader.hasPdfUrlExtension("https://example.com/docs/spec.pdf"));
        assertTrue(WebPdfLoader.hasPdfUrlExtension("https://example.com/docs/SPEC.PDF?download=1#page=3"));
        assertTrue(WebPdfLoader.hasPdfUrlExtension("file:///C:/Users/demo/manual.pdf"));
        assertFalse(WebPdfLoader.hasPdfUrlExtension("https://example.com/docs/spec.pdf.html"));
        assertFalse(WebPdfLoader.hasPdfUrlExtension("https://example.com/download?id=1"));
        assertFalse(WebPdfLoader.hasPdfUrlExtension(null));
        assertFalse(WebPdfLoader.hasPdfUrlExtension(""));
    }

    @Test
    void pdfMagicAndHtmlSniffingWork() {
        byte[] valid = "%PDF-1.7\n...".getBytes(StandardCharsets.US_ASCII);
        assertTrue(WebPdfLoader.containsPdfMagic(valid, valid.length));
        assertFalse(WebPdfLoader.looksLikeHtml(valid, valid.length));

        byte[] offsetMagic = new byte[1200];
        Arrays.fill(offsetMagic, (byte) ' ');
        System.arraycopy("%PDF-".getBytes(StandardCharsets.US_ASCII), 0, offsetMagic, 512, 5);
        assertTrue(WebPdfLoader.containsPdfMagic(offsetMagic, offsetMagic.length));

        byte[] pastLimitMagic = new byte[1200];
        Arrays.fill(pastLimitMagic, (byte) ' ');
        System.arraycopy("%PDF-".getBytes(StandardCharsets.US_ASCII), 0, pastLimitMagic, 1022, 5);
        assertFalse(WebPdfLoader.containsPdfMagic(pastLimitMagic, pastLimitMagic.length));

        byte[] htmlWithBom = new byte[] {
                (byte) 0xEF, (byte) 0xBB, (byte) 0xBF, '\n', ' ', '<', '!', 'D', 'O', 'C', 'T', 'Y', 'P', 'E', ' '
        };
        assertTrue(WebPdfLoader.looksLikeHtml(htmlWithBom, htmlWithBom.length));
        byte[] htmlTag = "  \t<html><body>Login</body></html>".getBytes(StandardCharsets.UTF_8);
        assertTrue(WebPdfLoader.looksLikeHtml(htmlTag, htmlTag.length));
        assertFalse(WebPdfLoader.containsPdfMagic(htmlTag, htmlTag.length));
    }

    @Test
    void readPdfResponseHandlesPdfSpoofedHtmlNon2xxTooLargeAndCancel() {
        byte[] sample = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);

        WebPdfLoader.FetchResult okMime = WebPdfLoader.readPdfResponse(
                200,
                "application/pdf",
                "inline; filename=\"quarterly report.pdf\"",
                "https://example.com/api/download#page=4",
                new ByteArrayInputStream(sample),
                1024 * 1024,
                () -> false);
        assertEquals(WebPdfLoader.FetchStatus.PDF, okMime.status());
        assertNotNull(okMime.document());
        assertArrayEquals(sample, okMime.document().bytes());
        assertEquals("quarterly report.pdf", okMime.document().suggestedFileName());
        assertEquals(4, okMime.document().initialPage());

        WebPdfLoader.FetchResult okOctetMagic = WebPdfLoader.readPdfResponse(
                200,
                "application/octet-stream",
                null,
                "https://example.com/files/doc.pdf",
                new ByteArrayInputStream(sample),
                1024 * 1024,
                () -> false);
        assertEquals(WebPdfLoader.FetchStatus.PDF, okOctetMagic.status());
        assertEquals("doc.pdf", okOctetMagic.document().suggestedFileName());

        byte[] spoofedHtml = "<!DOCTYPE html><html><body>Sign in</body></html>".getBytes(StandardCharsets.UTF_8);
        WebPdfLoader.FetchResult rejectedSpoof = WebPdfLoader.readPdfResponse(
                200,
                "application/pdf",
                null,
                "https://example.com/doc.pdf",
                new ByteArrayInputStream(spoofedHtml),
                1024 * 1024,
                () -> false);
        assertEquals(WebPdfLoader.FetchStatus.NOT_PDF, rejectedSpoof.status());

        WebPdfLoader.FetchResult non2xx = WebPdfLoader.readPdfResponse(
                404,
                "application/pdf",
                null,
                "https://example.com/missing.pdf",
                new ByteArrayInputStream(sample),
                1024 * 1024,
                () -> false);
        assertEquals(WebPdfLoader.FetchStatus.NOT_PDF, non2xx.status());
        assertEquals("HTTP 404", non2xx.errorDetail());

        byte[] oversized = new byte[2048];
        System.arraycopy(sample, 0, oversized, 0, sample.length);
        WebPdfLoader.FetchResult tooLarge = WebPdfLoader.readPdfResponse(
                200,
                "application/pdf",
                null,
                "https://example.com/big.pdf",
                new ByteArrayInputStream(oversized),
                1500,
                () -> false);
        assertEquals(WebPdfLoader.FetchStatus.TOO_LARGE, tooLarge.status());

        AtomicBoolean cancelled = new AtomicBoolean(true);
        WebPdfLoader.FetchResult cancelledRes = WebPdfLoader.readPdfResponse(
                200,
                "application/pdf",
                null,
                "https://example.com/doc.pdf",
                new ByteArrayInputStream(sample),
                1024 * 1024,
                cancelled::get);
        assertEquals(WebPdfLoader.FetchStatus.CANCELLED, cancelledRes.status());
    }

    @Test
    void contentDispositionFileNameSanitizationAndInitialPageWork() {
        assertEquals(
                "\u4ed5\u69d8\u66f8.pdf",
                WebPdfLoader.extractSuggestedFileName(
                        "attachment; filename=\"fallback.pdf\"; filename*=UTF-8''%E4%BB%95%E6%A7%98%E6%9B%B8.pdf",
                        "https://example.com/api/file"));

        assertEquals(
                "evil_name_.pdf",
                WebPdfLoader.extractSuggestedFileName(
                        "inline; filename=\"../../evil:name?.pdf\"",
                        "https://example.com/api/file"));

        assertEquals(
                "report-data.pdf",
                WebPdfLoader.extractSuggestedFileName(
                        "attachment; filename=\"report-data\"",
                        "https://example.com/download"));

        assertEquals(
                "document.pdf",
                WebPdfLoader.extractSuggestedFileName(
                        "attachment; filename=\"..\"",
                        "https://example.com/"));

        assertEquals(12, WebPdfLoader.extractInitialPage("https://example.com/manual.pdf#view=FitH&page=12"));
        assertEquals(3, WebPdfLoader.extractInitialPage("https://example.com/manual.pdf#PAGE=3"));
        assertEquals(1, WebPdfLoader.extractInitialPage("https://example.com/manual.pdf#page=0"));
        assertEquals(1, WebPdfLoader.extractInitialPage("https://example.com/manual.pdf#page=abc"));
        assertEquals(1, WebPdfLoader.extractInitialPage("https://example.com/manual.pdf"));
    }

    @Test
    void dataUriAndLocalPdfReadingWork(@TempDir Path tempDir) throws Exception {
        byte[] pdfBytes = createSamplePdfBytes();
        String dataUri = "data:application/pdf;base64," + Base64.getEncoder().encodeToString(pdfBytes);

        WebPdfLoader.FetchResult dataResult = WebPdfLoader.parseDataUriPdf(dataUri, 1024 * 1024);
        assertEquals(WebPdfLoader.FetchStatus.PDF, dataResult.status());
        assertArrayEquals(pdfBytes, dataResult.document().bytes());

        WebPdfLoader.FetchResult dataTooLarge = WebPdfLoader.parseDataUriPdf(dataUri, 16);
        assertEquals(WebPdfLoader.FetchStatus.TOO_LARGE, dataTooLarge.status());

        String badDataUri = "data:application/pdf;base64,"
                + Base64.getEncoder().encodeToString("not-a-pdf".getBytes(StandardCharsets.UTF_8));
        assertEquals(WebPdfLoader.FetchStatus.NOT_PDF,
                WebPdfLoader.parseDataUriPdf(badDataUri, 1024 * 1024).status());

        Path pdfFile = tempDir.resolve("sample.pdf");
        Files.write(pdfFile, pdfBytes);
        WebPdfLoader.FetchResult localResult = WebPdfLoader.readLocalPdf(
                pdfFile, pdfFile.toUri() + "#page=2", 1024 * 1024);
        assertEquals(WebPdfLoader.FetchStatus.PDF, localResult.status());
        assertEquals(pdfFile, localResult.document().sourceFile());
        assertEquals("sample.pdf", localResult.document().suggestedFileName());
        assertEquals(2, localResult.document().initialPage());
        assertArrayEquals(pdfBytes, localResult.document().bytes());

        Path textFile = tempDir.resolve("fake.pdf");
        Files.writeString(textFile, "plain text");
        assertEquals(WebPdfLoader.FetchStatus.NOT_PDF,
                WebPdfLoader.readLocalPdf(textFile, null, 1024 * 1024).status());

        Path missing = tempDir.resolve("missing.pdf");
        assertEquals(WebPdfLoader.FetchStatus.ERROR,
                WebPdfLoader.readLocalPdf(missing, null, 1024 * 1024).status());
    }

    @Test
    void uriSafetyRefererAndFailureHeuristicsWork() {
        assertTrue(WebPdfLoader.isAllowedHttpUri(URI.create("https://llama.mizog.net/files/a.pdf")));
        assertTrue(WebPdfLoader.isAllowedHttpUri(URI.create("http://localhost:8080/a.pdf")));
        assertFalse(WebPdfLoader.isAllowedHttpUri(URI.create("file:///C:/a.pdf")));
        assertFalse(WebPdfLoader.isAllowedHttpUri(URI.create("javascript:alert(1)")));
        assertFalse(WebPdfLoader.isAllowedHttpUri(URI.create("data:application/pdf,abc")));

        URI httpsTarget = URI.create("https://llama.mizog.net/doc.pdf");
        URI httpTarget = URI.create("http://example.com/doc.pdf");
        assertTrue(WebPdfLoader.isSafeReferer("https://llama.mizog.net/", httpsTarget));
        assertFalse(WebPdfLoader.isSafeReferer("https://llama.mizog.net/", httpTarget));
        assertFalse(WebPdfLoader.isSafeReferer("file:///C:/web/index.html", httpsTarget));

        assertTrue(WebPdfLoader.isPossiblePdfFailure("https://llama.mizog.net/a.pdf", null));
        assertTrue(WebPdfLoader.isPossiblePdfFailure("https://llama.mizog.net/a.pdf",
                new Throwable("Unknown error")));
        assertTrue(WebPdfLoader.isPossiblePdfFailure("https://llama.mizog.net/download?id=9",
                new Throwable("Invalid response from server")));
        assertFalse(WebPdfLoader.isPossiblePdfFailure("https://llama.mizog.net/a.pdf",
                new Throwable("SSL handshake failed")));
        assertFalse(WebPdfLoader.isPossiblePdfFailure("https://llama.mizog.net/a.pdf",
                new Throwable("File not found")));
        assertFalse(WebPdfLoader.isPossiblePdfFailure("https://llama.mizog.net/a.pdf",
                new Throwable("Connection timed out")));
        assertFalse(WebPdfLoader.isPossiblePdfFailure("https://llama.mizog.net/a.pdf",
                new Throwable("Unknown host")));
    }

    @Test
    void fetchHttpPdfBlocksLoopbackForUntrustedOrigin() {
        WebPdfLoader.FetchResult blocked = WebPdfLoader.fetchHttpPdf(
                "http://127.0.0.1:8080/secret.pdf",
                "https://untrusted.example/",
                null,
                1024 * 1024,
                true,
                () -> false);
        assertEquals(WebPdfLoader.FetchStatus.ERROR, blocked.status());
    }
}
