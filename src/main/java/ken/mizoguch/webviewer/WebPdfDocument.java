package ken.mizoguch.webviewer;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.Closeable;
import java.io.IOException;
import ken.mizoguch.decotofu.I18n;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/**
 * Wraps an open PDFBox {@link PDDocument} and {@link PDFRenderer} for bounded single-thread rendering.
 */
final class WebPdfDocument implements Closeable {

    record RenderedPage(BufferedImage image, double logicalWidth, double logicalHeight) {
    }

    static final float BASE_SCREEN_DPI = 96f;
    static final float PDF_USER_SPACE_DPI = 72f;
    static final float MIN_RENDER_DPI = 36f;
    static final float MAX_RENDER_DPI = 360f;
    static final int MAX_RENDER_SIDE_PX = 4096;
    static final long MAX_RENDER_PIXELS = 16_000_000L;
    static final int MAX_PDF_PAGES = 10_000;
    static final double MAX_PAGE_PT = 14_400.0;

    private final PDDocument document_;
    private final PDFRenderer renderer_;
    private boolean closed_;

    private WebPdfDocument(PDDocument document, PDFRenderer renderer) {
        document_ = document;
        renderer_ = renderer;
    }

    static WebPdfDocument open(byte[] bytes, String password) throws IOException {
        if ((bytes == null) || (bytes.length == 0)) {
            throw new IOException(I18n.get("web.pdf.loadFailed.invalid"));
        }
        String effectivePassword = (password != null) ? password : "";
        PDDocument doc = Loader.loadPDF(bytes, effectivePassword);
        try {
            int pageCount = doc.getNumberOfPages();
            if (pageCount <= 0) {
                throw new IOException(I18n.get("web.pdf.loadFailed.empty"));
            }
            if (pageCount > MAX_PDF_PAGES) {
                throw new IOException(I18n.get("web.pdf.loadFailed.tooLarge"));
            }
            PDFRenderer renderer = new PDFRenderer(doc);
            renderer.setSubsamplingAllowed(true);
            return new WebPdfDocument(doc, renderer);
        } catch (IOException | RuntimeException ex) {
            try {
                doc.close();
            } catch (IOException suppressed) {
                ex.addSuppressed(suppressed);
            }
            throw ex;
        }
    }

    int getPageCount() {
        return document_.getNumberOfPages();
    }

    String getDocumentTitle() {
        PDDocumentInformation info = document_.getDocumentInformation();
        if (info == null) {
            return null;
        }
        String title = info.getTitle();
        if ((title == null) || title.isBlank()) {
            return null;
        }
        return title.trim();
    }

    static int normalizeRotation(int degrees) {
        int mod = Math.floorMod(degrees, 360);
        return (mod / 90) * 90;
    }

    private static double sanitizePt(double raw, double fallback) {
        if (!Double.isFinite(raw) || (raw <= 0.0)) {
            return fallback;
        }
        return Math.min(raw, MAX_PAGE_PT);
    }

    private static double sanitizeRawPt(double raw, double fallback) {
        if (!Double.isFinite(raw) || (raw <= 0.0)) {
            return fallback;
        }
        return raw;
    }

    double getPageWidthPt(int pageIndex, int extraRotationDegrees) {
        PDPage page = document_.getPage(pageIndex);
        PDRectangle box = page.getCropBox();
        if (box == null) {
            box = page.getMediaBox();
        }
        double w = (box != null) ? sanitizePt(box.getWidth(), 595.0) : 595.0;
        double h = (box != null) ? sanitizePt(box.getHeight(), 842.0) : 842.0;
        int totalRotation = (normalizeRotation(page.getRotation()) + normalizeRotation(extraRotationDegrees)) % 360;
        return ((totalRotation == 90) || (totalRotation == 270)) ? h : w;
    }

    double getPageHeightPt(int pageIndex, int extraRotationDegrees) {
        PDPage page = document_.getPage(pageIndex);
        PDRectangle box = page.getCropBox();
        if (box == null) {
            box = page.getMediaBox();
        }
        double w = (box != null) ? sanitizePt(box.getWidth(), 595.0) : 595.0;
        double h = (box != null) ? sanitizePt(box.getHeight(), 842.0) : 842.0;
        int totalRotation = (normalizeRotation(page.getRotation()) + normalizeRotation(extraRotationDegrees)) % 360;
        return ((totalRotation == 90) || (totalRotation == 270)) ? w : h;
    }

    static float computeRenderDpi(double pageWidthPt, double pageHeightPt, double zoom, double outputScale) {
        double safeScale = (Double.isFinite(outputScale) && (outputScale > 1.0)) ? outputScale : 1.0;
        double safeZoom = (Double.isFinite(zoom) && (zoom > 0.0)) ? zoom : 1.0;
        double dpi = BASE_SCREEN_DPI * safeZoom * safeScale;
        if (dpi < MIN_RENDER_DPI) {
            dpi = MIN_RENDER_DPI;
        }
        if (dpi > MAX_RENDER_DPI) {
            dpi = MAX_RENDER_DPI;
        }
        if ((pageWidthPt > 0.0) && (pageHeightPt > 0.0)) {
            double widthInches = pageWidthPt / PDF_USER_SPACE_DPI;
            double heightInches = pageHeightPt / PDF_USER_SPACE_DPI;
            double maxDpiW = MAX_RENDER_SIDE_PX / widthInches;
            double maxDpiH = MAX_RENDER_SIDE_PX / heightInches;
            double maxDpiArea = Math.sqrt(MAX_RENDER_PIXELS / (widthInches * heightInches));
            double cap = Math.min(maxDpiW, Math.min(maxDpiH, maxDpiArea));
            if ((cap > 0.0) && (dpi > cap)) {
                dpi = (cap >= 0.01) ? (Math.floor(cap * 100.0) / 100.0) : Math.max(1e-4, cap);
            }
        }
        return (float) dpi;
    }

    static BufferedImage rotateImage(BufferedImage src, int extraRotationDegrees) {
        int norm = normalizeRotation(extraRotationDegrees);
        if ((src == null) || (norm == 0)) {
            return src;
        }
        int w = src.getWidth();
        int h = src.getHeight();
        int dstW = ((norm == 90) || (norm == 270)) ? h : w;
        int dstH = ((norm == 90) || (norm == 270)) ? w : h;
        int imageType = (src.getType() != BufferedImage.TYPE_CUSTOM) ? src.getType() : BufferedImage.TYPE_INT_RGB;
        BufferedImage dst = new BufferedImage(dstW, dstH, imageType);
        Graphics2D g = dst.createGraphics();
        try {
            AffineTransform at = new AffineTransform();
            if (norm == 90) {
                at.translate(dstW, 0.0);
                at.rotate(Math.PI / 2.0);
            } else if (norm == 180) {
                at.translate(dstW, dstH);
                at.rotate(Math.PI);
            } else if (norm == 270) {
                at.translate(0.0, dstH);
                at.rotate(-Math.PI / 2.0);
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(src, at, null);
        } finally {
            g.dispose();
        }
        return dst;
    }

    RenderedPage renderPage(int pageIndex, double zoom, double outputScale, int extraRotationDegrees)
            throws IOException {
        if (closed_) {
            throw new IOException("PDF document is closed");
        }
        if ((pageIndex < 0) || (pageIndex >= getPageCount())) {
            throw new IllegalArgumentException("Invalid PDF page index: " + pageIndex);
        }
        double unrotatedW = getPageWidthPt(pageIndex, 0);
        double unrotatedH = getPageHeightPt(pageIndex, 0);
        PDPage page = document_.getPage(pageIndex);
        PDRectangle box = page.getCropBox();
        if (box == null) {
            box = page.getMediaBox();
        }
        double rawW = (box != null) ? sanitizeRawPt(box.getWidth(), unrotatedW) : unrotatedW;
        double rawH = (box != null) ? sanitizeRawPt(box.getHeight(), unrotatedH) : unrotatedH;
        float dpi = computeRenderDpi(
                Math.max(unrotatedW, rawW), Math.max(unrotatedH, rawH), zoom, outputScale);
        BufferedImage rendered = renderer_.renderImageWithDPI(pageIndex, dpi, ImageType.RGB);
        BufferedImage rotated = rotateImage(rendered, extraRotationDegrees);
        double ptToPx = (double) BASE_SCREEN_DPI / (double) PDF_USER_SPACE_DPI;
        double safeZoom = (Double.isFinite(zoom) && (zoom > 0.0)) ? Math.min(zoom, 8.0) : 1.0;
        double logicalW = Math.min(MAX_RENDER_SIDE_PX * 4.0,
                getPageWidthPt(pageIndex, extraRotationDegrees) * ptToPx * safeZoom);
        double logicalH = Math.min(MAX_RENDER_SIDE_PX * 4.0,
                getPageHeightPt(pageIndex, extraRotationDegrees) * ptToPx * safeZoom);
        return new RenderedPage(rotated, logicalW, logicalH);
    }

    @Override
    public void close() throws IOException {
        if (!closed_) {
            closed_ = true;
            document_.close();
        }
    }
}
