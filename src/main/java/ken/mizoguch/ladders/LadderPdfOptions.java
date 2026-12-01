package ken.mizoguch.ladders;

import org.apache.pdfbox.pdmodel.common.PDRectangle;

/**
 * Configuration options for ladder PDF export.
 */
public record LadderPdfOptions(
        PaperSize paperSize,
        Orientation orientation,
        boolean includeIoTable,
        boolean drawGridLines) {

    public enum PaperSize {
        A4,
        A3
    }

    public enum Orientation {
        PORTRAIT,
        LANDSCAPE
    }

    public static final LadderPdfOptions DEFAULT = new LadderPdfOptions(
            PaperSize.A4, Orientation.PORTRAIT, false, false);

    public LadderPdfOptions {
        if (paperSize == null) {
            paperSize = PaperSize.A4;
        }
        if (orientation == null) {
            orientation = Orientation.PORTRAIT;
        }
    }

    PDRectangle toRectangle() {
        PDRectangle base = (paperSize == PaperSize.A3) ? PDRectangle.A3 : PDRectangle.A4;
        if (orientation == Orientation.LANDSCAPE) {
            return new PDRectangle(base.getHeight(), base.getWidth());
        }
        return base;
    }
}
