package ken.mizoguch.webviewer;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WebPdfDocument}.
 */
class WebPdfDocumentTest {

    private static byte[] createPdf(int pageCount, String title, String userPassword) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (title != null) {
                PDDocumentInformation info = new PDDocumentInformation();
                info.setTitle(title);
                doc.setDocumentInformation(info);
            }
            for (int i = 0; i < pageCount; i++) {
                PDRectangle size = (i % 2 == 0) ? PDRectangle.A4 : new PDRectangle(842f, 595f);
                PDPage page = new PDPage(size);
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.setNonStrokingColor((i % 2 == 0) ? Color.DARK_GRAY : Color.BLUE);
                    cs.addRect(36f, 36f, 120f, 80f);
                    cs.fill();
                }
            }
            if (userPassword != null) {
                StandardProtectionPolicy policy = new StandardProtectionPolicy(
                        "owner-" + userPassword, userPassword, new AccessPermission());
                policy.setEncryptionKeyLength(128);
                doc.protect(policy);
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void openAndRenderMultiPageAndRotationWork() throws Exception {
        byte[] bytes = createPdf(2, "PLC Reference Manual", null);
        WebPdfDocument pdf = WebPdfDocument.open(bytes, null);
        try {
            assertEquals(2, pdf.getPageCount());
            assertEquals("PLC Reference Manual", pdf.getDocumentTitle());

            WebPdfDocument.RenderedPage normal = pdf.renderPage(0, 1.0, 1.0, 0);
            assertNotNull(normal.image());
            assertTrue(normal.image().getHeight() > normal.image().getWidth());
            assertEquals(pdf.getPageWidthPt(0, 0) * (96.0 / 72.0), normal.logicalWidth(), 0.5);
            assertEquals(pdf.getPageHeightPt(0, 0) * (96.0 / 72.0), normal.logicalHeight(), 0.5);

            WebPdfDocument.RenderedPage rotated = pdf.renderPage(0, 1.0, 1.0, 90);
            assertNotNull(rotated.image());
            assertTrue(rotated.image().getWidth() > rotated.image().getHeight());
            assertEquals(normal.logicalHeight(), rotated.logicalWidth(), 0.5);
            assertEquals(normal.logicalWidth(), rotated.logicalHeight(), 0.5);
            assertEquals(normal.image().getHeight(), rotated.image().getWidth());
            assertEquals(normal.image().getWidth(), rotated.image().getHeight());

            WebPdfDocument.RenderedPage secondPage = pdf.renderPage(1, 0.75, 1.0, 180);
            assertNotNull(secondPage.image());
            assertTrue(secondPage.image().getWidth() > secondPage.image().getHeight());

            pdf.close();
            assertDoesNotThrow(pdf::close);
            assertThrows(IOException.class, () -> pdf.renderPage(0, 1.0, 1.0, 0));
        } finally {
            pdf.close();
        }
    }

    @Test
    void computeRenderDpiCapsGiantPagesWithinPixelBounds() {
        double giantW = 5000.0;
        double giantH = 5000.0;
        float cappedDpi = WebPdfDocument.computeRenderDpi(giantW, giantH, 4.0, 2.0);
        long pxW = Math.round((giantW / WebPdfDocument.PDF_USER_SPACE_DPI) * cappedDpi);
        long pxH = Math.round((giantH / WebPdfDocument.PDF_USER_SPACE_DPI) * cappedDpi);
        assertTrue(pxW <= WebPdfDocument.MAX_RENDER_SIDE_PX, "width px=" + pxW);
        assertTrue(pxH <= WebPdfDocument.MAX_RENDER_SIDE_PX, "height px=" + pxH);
        assertTrue((pxW * pxH) <= WebPdfDocument.MAX_RENDER_PIXELS, "pixels=" + (pxW * pxH));

        assertEquals(WebPdfDocument.MIN_RENDER_DPI,
                WebPdfDocument.computeRenderDpi(595.0, 842.0, 0.1, 1.0), 0.01f);
        assertEquals(WebPdfDocument.MAX_RENDER_DPI,
                WebPdfDocument.computeRenderDpi(100.0, 100.0, 4.0, 2.0), 0.01f);
    }

    @Test
    void passwordProtectedPdfRequiresCorrectPassword() throws Exception {
        byte[] encrypted = createPdf(1, "Secret PDF", "open-sesame");
        assertThrows(InvalidPasswordException.class, () -> WebPdfDocument.open(encrypted, null));
        assertThrows(InvalidPasswordException.class, () -> WebPdfDocument.open(encrypted, "wrong"));

        try (WebPdfDocument unlocked = WebPdfDocument.open(encrypted, "open-sesame")) {
            assertEquals(1, unlocked.getPageCount());
            assertNotNull(unlocked.renderPage(0, 1.0, 1.0, 0).image());
        }
    }

    @Test
    void zeroPageAndInvalidPdfThrowIOException() throws Exception {
        byte[] empty = createPdf(0, "Empty", null);
        assertThrows(IOException.class, () -> WebPdfDocument.open(empty, null));
        assertThrows(IOException.class, () -> WebPdfDocument.open(null, null));
        assertThrows(IOException.class, () -> WebPdfDocument.open(new byte[0], null));
    }

    @Test
    void giantMediaBoxIsClampedAndRenderedWithinPixelBudget() throws Exception {
        byte[] giantBytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage(new PDRectangle(100_000f, 80_000f)));
            doc.save(out);
            giantBytes = out.toByteArray();
        }
        try (WebPdfDocument pdf = WebPdfDocument.open(giantBytes, null)) {
            assertEquals(WebPdfDocument.MAX_PAGE_PT, pdf.getPageWidthPt(0, 0), 0.1);
            assertEquals(WebPdfDocument.MAX_PAGE_PT, pdf.getPageHeightPt(0, 0), 0.1);
            WebPdfDocument.RenderedPage rendered = pdf.renderPage(0, 4.0, 2.0, 0);
            assertNotNull(rendered.image());
            long w = rendered.image().getWidth();
            long h = rendered.image().getHeight();
            assertTrue(w <= WebPdfDocument.MAX_RENDER_SIDE_PX, "width=" + w);
            assertTrue(h <= WebPdfDocument.MAX_RENDER_SIDE_PX, "height=" + h);
            assertTrue((w * h) <= WebPdfDocument.MAX_RENDER_PIXELS, "pixels=" + (w * h));
        }
    }
}
