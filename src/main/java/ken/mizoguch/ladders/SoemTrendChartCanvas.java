package ken.mizoguch.ladders;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

/**
 * Dual-panel real-time sparkline chart for EtherCAT WKC stability and RX frame rate.
 */
final class SoemTrendChartCanvas extends Region {

    private static final int MAX_SAMPLES = 120;
    private static final double PANEL_HEIGHT = 132.0;
    private static final double GAP = 10.0;

    private record Sample(int wkc, int expectedWkc, double rxFps, boolean wkcDrop) {
    }

    private final Canvas canvas_ = new Canvas(600.0, PANEL_HEIGHT);
    private final Deque<Sample> samples_ = new ArrayDeque<>(MAX_SAMPLES);

    private LadderTheme theme_ = LadderTheme.LIGHT;
    private String wkcTitle_ = "WKC Stability";
    private String fpsTitle_ = "RX Frame Rate";
    private String waitingText_ = "Waiting for cyclic telemetry...";

    SoemTrendChartCanvas() {
        setMinHeight(PANEL_HEIGHT);
        setPrefHeight(PANEL_HEIGHT);
        setMaxHeight(PANEL_HEIGHT);
        getChildren().add(canvas_);
        widthProperty().addListener((obs, o, n) -> redraw());
        heightProperty().addListener((obs, o, n) -> redraw());
    }

    @Override
    protected void layoutChildren() {
        double w = Math.max(0.0, getWidth());
        double h = Math.max(PANEL_HEIGHT, getHeight());
        canvas_.setWidth(w);
        canvas_.setHeight(h);
        canvas_.relocate(0.0, 0.0);
        redraw();
    }

    void addSample(int wkc, int expectedWkc, double rxFps, boolean wkcDrop) {
        while (samples_.size() >= MAX_SAMPLES) {
            samples_.removeFirst();
        }
        samples_.addLast(new Sample(Math.max(0, wkc), Math.max(0, expectedWkc), Math.max(0.0, rxFps), wkcDrop));
        redraw();
    }

    void clear() {
        samples_.clear();
        redraw();
    }

    void setTheme(LadderTheme theme) {
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;
        redraw();
    }

    void setLabels(String wkcTitle, String fpsTitle, String waitingText) {
        if (wkcTitle != null) {
            wkcTitle_ = wkcTitle;
        }
        if (fpsTitle != null) {
            fpsTitle_ = fpsTitle;
        }
        if (waitingText != null) {
            waitingText_ = waitingText;
        }
        redraw();
    }

    private void redraw() {
        double totalW = canvas_.getWidth();
        double totalH = canvas_.getHeight();
        if ((totalW < 40.0) || (totalH < 40.0)) {
            return;
        }

        boolean dark = theme_ == LadderTheme.DARK;
        GraphicsContext gc = canvas_.getGraphicsContext2D();
        gc.clearRect(0.0, 0.0, totalW, totalH);

        double pad = 6.0;
        double panelW = (totalW - (pad * 2.0) - GAP) / 2.0;
        double panelH = totalH - (pad * 2.0);
        if (panelW < 60.0) {
            return;
        }

        drawWkcPanel(gc, pad, pad, panelW, panelH, dark);
        drawFpsPanel(gc, pad + panelW + GAP, pad, panelW, panelH, dark);
    }

    private void drawWkcPanel(GraphicsContext gc, double x, double y, double w, double h, boolean dark) {
        drawPanelFrame(gc, x, y, w, h, dark);

        double plotX = x + 36.0;
        double plotY = y + 26.0;
        double plotW = Math.max(20.0, w - 46.0);
        double plotH = Math.max(20.0, h - 36.0);
        drawPlotGrid(gc, plotX, plotY, plotW, plotH, dark);

        Sample[] list = samples_.toArray(new Sample[0]);
        int maxVal = 4;
        int dropsInWindow = 0;
        for (Sample s : list) {
            maxVal = Math.max(maxVal, Math.max(s.wkc(), s.expectedWkc()));
            if (s.wkcDrop()) {
                dropsInWindow++;
            }
        }
        double yScaleMax = Math.max(4.0, Math.ceil(maxVal * 1.25));

        Sample last = (list.length > 0) ? list[list.length - 1] : null;
        String stats = (last != null)
                ? String.format(Locale.ROOT, "%d / %d  (Drops: %d)", last.wkc(), last.expectedWkc(), dropsInWindow)
                : "- / -";
        drawPanelHeader(gc, x, y, w, wkcTitle_, stats,
                (last != null) && last.wkcDrop()
                        ? (dark ? Color.web("#f87171") : Color.web("#b91c1c"))
                        : (dark ? Color.web("#4ade80") : Color.web("#15803d")),
                dark);

        if (list.length == 0) {
            drawWaitingText(gc, plotX, plotY, plotW, plotH, dark);
            return;
        }

        drawYAxisLabels(gc, x + 32.0, plotY, plotH, String.format(Locale.ROOT, "%.0f", yScaleMax), "0", dark);

        // Expected WKC dashed reference line
        if (last.expectedWkc() > 0) {
            double refY = plotY + plotH - ((last.expectedWkc() / yScaleMax) * plotH);
            gc.save();
            gc.setStroke(dark ? Color.web("#94a3b8") : Color.web("#64748b"));
            gc.setLineWidth(1.0);
            gc.setLineDashes(4.0, 4.0);
            gc.strokeLine(plotX, refY, plotX + plotW, refY);
            gc.restore();
        }

        // Translucent red drop markers
        double stepX = plotW / Math.max(1, MAX_SAMPLES - 1);
        double barW = Math.max(2.5, stepX * 0.75);
        int startSlot = MAX_SAMPLES - list.length;
        gc.setFill(Color.web("#ef4444", dark ? 0.35 : 0.25));
        for (int i = 0; i < list.length; i++) {
            if (list[i].wkcDrop()) {
                double sx = plotX + ((startSlot + i) * stepX);
                gc.fillRect(sx - (barW / 2.0), plotY, barW, plotH);
            }
        }

        // Live WKC line
        Color lineCol = dark ? Color.web("#4ade80") : Color.web("#16a34a");
        gc.setStroke(lineCol);
        gc.setLineWidth(2.0);
        if (list.length == 1) {
            double sy = plotY + plotH - ((list[0].wkc() / yScaleMax) * plotH);
            gc.setFill(lineCol);
            gc.fillOval(plotX + plotW - 3.0, sy - 3.0, 6.0, 6.0);
        } else {
            double[] xs = new double[list.length];
            double[] ys = new double[list.length];
            for (int i = 0; i < list.length; i++) {
                xs[i] = plotX + ((startSlot + i) * stepX);
                ys[i] = plotY + plotH - ((list[i].wkc() / yScaleMax) * plotH);
            }
            gc.strokePolyline(xs, ys, list.length);
        }
    }

    private void drawFpsPanel(GraphicsContext gc, double x, double y, double w, double h, boolean dark) {
        drawPanelFrame(gc, x, y, w, h, dark);

        double plotX = x + 44.0;
        double plotY = y + 26.0;
        double plotW = Math.max(20.0, w - 54.0);
        double plotH = Math.max(20.0, h - 36.0);
        drawPlotGrid(gc, plotX, plotY, plotW, plotH, dark);

        Sample[] list = samples_.toArray(new Sample[0]);
        double maxFps = 0.0;
        double sumFps = 0.0;
        for (Sample s : list) {
            maxFps = Math.max(maxFps, s.rxFps());
            sumFps += s.rxFps();
        }
        double yScaleMax = Math.max(10.0, maxFps * 1.15);

        Sample last = (list.length > 0) ? list[list.length - 1] : null;
        double avgFps = (list.length > 0) ? (sumFps / list.length) : 0.0;
        String stats = (last != null)
                ? String.format(Locale.ROOT, "%.0f / avg %.0f / max %.0f /s", last.rxFps(), avgFps, maxFps)
                : "- /s";
        Color accent = dark ? Color.web("#38bdf8") : Color.web("#2563eb");
        drawPanelHeader(gc, x, y, w, fpsTitle_, stats, accent, dark);

        if (list.length == 0) {
            drawWaitingText(gc, plotX, plotY, plotW, plotH, dark);
            return;
        }

        drawYAxisLabels(gc, x + 40.0, plotY, plotH, String.format(Locale.ROOT, "%.0f", yScaleMax), "0", dark);

        double stepX = plotW / Math.max(1, MAX_SAMPLES - 1);
        int startSlot = MAX_SAMPLES - list.length;

        if (list.length == 1) {
            double sy = plotY + plotH - ((list[0].rxFps() / yScaleMax) * plotH);
            gc.setFill(accent);
            gc.fillOval(plotX + plotW - 3.0, sy - 3.0, 6.0, 6.0);
            return;
        }

        double[] polyX = new double[list.length + 2];
        double[] polyY = new double[list.length + 2];
        double[] lineX = new double[list.length];
        double[] lineY = new double[list.length];
        for (int i = 0; i < list.length; i++) {
            double px = plotX + ((startSlot + i) * stepX);
            double py = plotY + plotH - ((list[i].rxFps() / yScaleMax) * plotH);
            lineX[i] = px;
            lineY[i] = py;
            polyX[i + 1] = px;
            polyY[i + 1] = py;
        }
        polyX[0] = lineX[0];
        polyY[0] = plotY + plotH;
        polyX[list.length + 1] = lineX[list.length - 1];
        polyY[list.length + 1] = plotY + plotH;

        gc.setFill(Color.web(dark ? "#38bdf8" : "#2563eb", dark ? 0.22 : 0.14));
        gc.fillPolygon(polyX, polyY, list.length + 2);

        gc.setStroke(accent);
        gc.setLineWidth(2.0);
        gc.strokePolyline(lineX, lineY, list.length);
    }

    private static void drawPanelFrame(GraphicsContext gc, double x, double y, double w, double h, boolean dark) {
        gc.setFill(dark ? Color.web("#1e293b") : Color.WHITE);
        gc.fillRoundRect(x, y, w, h, 6.0, 6.0);
        gc.setStroke(dark ? Color.web("#334155") : Color.web("#cbd5e1"));
        gc.setLineWidth(1.0);
        gc.strokeRoundRect(x, y, w, h, 6.0, 6.0);
    }

    private static void drawPlotGrid(GraphicsContext gc, double px, double py, double pw, double ph, boolean dark) {
        gc.setFill(dark ? Color.web("#0f172a") : Color.web("#f8fafc"));
        gc.fillRect(px, py, pw, ph);
        gc.setStroke(dark ? Color.web("#1e293b") : Color.web("#e2e8f0"));
        gc.setLineWidth(1.0);
        for (int i = 0; i <= 2; i++) {
            double gy = py + (ph * i / 2.0);
            gc.strokeLine(px, gy, px + pw, gy);
        }
        gc.strokeRect(px, py, pw, ph);
    }

    private static void drawPanelHeader(
            GraphicsContext gc,
            double x,
            double y,
            double w,
            String title,
            String stats,
            Color statsColor,
            boolean dark) {
        gc.setFill(dark ? Color.web("#cbd5e1") : Color.web("#334155"));
        gc.setFont(Font.font("System", FontWeight.BOLD, 11.0));
        gc.fillText(title, x + 10.0, y + 17.0);

        gc.setFill(statsColor);
        gc.setFont(Font.font("Consolas", FontWeight.BOLD, 11.0));
        gc.setTextAlign(TextAlignment.RIGHT);
        gc.fillText(stats, x + w - 10.0, y + 17.0);
        gc.setTextAlign(TextAlignment.LEFT);
    }

    private static void drawYAxisLabels(
            GraphicsContext gc, double rightX, double plotY, double plotH, String maxLabel, String minLabel, boolean dark) {
        gc.setFill(dark ? Color.web("#94a3b8") : Color.web("#64748b"));
        gc.setFont(Font.font("Consolas", 9.5));
        gc.setTextAlign(TextAlignment.RIGHT);
        gc.fillText(maxLabel, rightX, plotY + 8.0);
        gc.fillText(minLabel, rightX, plotY + plotH);
        gc.setTextAlign(TextAlignment.LEFT);
    }

    private void drawWaitingText(GraphicsContext gc, double px, double py, double pw, double ph, boolean dark) {
        gc.setFill(dark ? Color.web("#64748b") : Color.web("#94a3b8"));
        gc.setFont(Font.font("System", 11.0));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.fillText(waitingText_, px + (pw / 2.0), py + (ph / 2.0) + 4.0);
        gc.setTextAlign(TextAlignment.LEFT);
    }
}
