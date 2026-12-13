package ken.mizoguch.ladders;

import java.util.Map;
import java.util.Objects;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.CubicCurve;

/**
 * Stateless canvas/minimap drawing and coordinate/geometry helpers for {@link LadderBlueprintPane}.
 */
final class LadderBlueprintCanvasRenderer {

    private LadderBlueprintCanvasRenderer() {
    }

    static double[] computeWorldBounds(
            LadderBlueprintModel.BlueprintGraph graph,
            Map<String, LadderBlueprintNodeCard> nodeCards) {
        if ((graph == null) || graph.nodes().isEmpty()) {
            return new double[] { 0.0, 0.0, 640.0, 480.0 };
        }
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (LadderBlueprintModel.TabFrame tf : graph.tabFrames()) {
            minX = Math.min(minX, tf.x());
            minY = Math.min(minY, tf.y());
            maxX = Math.max(maxX, tf.x() + tf.width());
            maxY = Math.max(maxY, tf.y() + tf.height());
        }
        for (LadderBlueprintModel.BlueprintNode n : graph.nodes()) {
            LadderBlueprintNodeCard card = nodeCards.get(n.id());
            double x = (card != null) ? card.getLayoutX() : n.x();
            double y = (card != null) ? card.getLayoutY() : n.y();
            double w = LadderBlueprintModel.estimateNodeWidth(n);
            double h = (card != null && card.getHeight() > 10.0)
                    ? card.getHeight()
                    : LadderBlueprintModel.estimateNodeHeight(n);
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x + w);
            maxY = Math.max(maxY, y + h);
        }
        return new double[] { minX, minY, maxX, maxY };
    }

    static void drawBackgroundGrid(Canvas gridCanvas, LadderTheme theme, double panX, double panY, double zoom) {
        double w = gridCanvas.getWidth();
        double h = gridCanvas.getHeight();
        if ((w <= 0.0) || (h <= 0.0)) {
            return;
        }
        GraphicsContext gc = gridCanvas.getGraphicsContext2D();
        boolean dark = (theme == LadderTheme.DARK);
        gc.setFill(dark ? Color.web("#11161C") : Color.web("#F4F7FA"));
        gc.fillRect(0.0, 0.0, w, h);

        double minor = 24.0 * zoom;
        if (minor >= 10.0) {
            gc.setStroke(dark ? Color.rgb(148, 163, 184, 0.08) : Color.rgb(100, 116, 139, 0.10));
            gc.setLineWidth(1.0);
            drawGridLines(gc, w, h, panX, panY, minor);
        }

        double major = 120.0 * zoom;
        if (major >= 24.0) {
            gc.setStroke(dark ? Color.rgb(148, 163, 184, 0.16) : Color.rgb(100, 116, 139, 0.18));
            gc.setLineWidth(1.1);
            drawGridLines(gc, w, h, panX, panY, major);
        }
    }

    private static void drawGridLines(GraphicsContext gc, double w, double h, double panX, double panY, double step) {
        double startX = modPositive(panX, step);
        double startY = modPositive(panY, step);
        for (double x = startX; x < w; x += step) {
            gc.strokeLine(x, 0.0, x, h);
        }
        for (double y = startY; y < h; y += step) {
            gc.strokeLine(0.0, y, w, y);
        }
    }

    static void drawMinimap(
            Canvas minimapCanvas,
            LadderTheme theme,
            LadderBlueprintModel.BlueprintGraph graph,
            Map<String, LadderBlueprintNodeCard> nodeCards,
            LadderBlueprintModel.LiveSnapshot lastLive,
            String selectedNodeId,
            boolean cycling,
            double panX,
            double panY,
            double zoom,
            double viewportW,
            double viewportH) {
        double mw = minimapCanvas.getWidth();
        double mh = minimapCanvas.getHeight();
        if ((mw <= 0.0) || (mh <= 0.0)) {
            return;
        }
        GraphicsContext gc = minimapCanvas.getGraphicsContext2D();
        boolean dark = (theme == LadderTheme.DARK);
        gc.setFill(dark ? Color.rgb(20, 26, 33, 0.90) : Color.rgb(248, 250, 252, 0.92));
        gc.fillRect(0.0, 0.0, mw, mh);
        gc.setStroke(dark ? Color.web("#334155") : Color.web("#CBD5E1"));
        gc.setLineWidth(1.0);
        gc.strokeRect(0.5, 0.5, mw - 1.0, mh - 1.0);

        if ((graph == null) || graph.nodes().isEmpty()) {
            return;
        }
        double[] xf = computeMinimapTransform(mw, mh, graph, nodeCards);
        double scale = xf[0];
        double offX = xf[1];
        double offY = xf[2];

        for (LadderBlueprintModel.BlueprintNode n : graph.nodes()) {
            LadderBlueprintNodeCard card = nodeCards.get(n.id());
            double x = ((card != null) ? card.getLayoutX() : n.x()) * scale + offX;
            double y = ((card != null) ? card.getLayoutY() : n.y()) * scale + offY;
            double nw = Math.max(3.0, LadderBlueprintModel.estimateNodeWidth(n) * scale);
            double nh = Math.max(2.0, LadderBlueprintModel.estimateNodeHeight(n) * scale);
            boolean active = (lastLive != null)
                    && lastLive.nodeStates().containsKey(n.id())
                    && lastLive.nodeStates().get(n.id()).outEnergized()
                    && cycling;
            if (Objects.equals(selectedNodeId, n.id())) {
                gc.setFill(Color.web("#F97316"));
            } else if (active) {
                gc.setFill(Color.web("#22C55E"));
            } else if (n.kind() == LadderBlueprintModel.NodeKind.POWER_RAIL) {
                gc.setFill(Color.web("#EF4444"));
            } else {
                gc.setFill(dark ? Color.web("#64748B") : Color.web("#94A3B8"));
            }
            gc.fillRect(x, y, nw, nh);
        }

        if ((viewportW > 0.0) && (viewportH > 0.0)) {
            double vWorldMinX = -panX / zoom;
            double vWorldMinY = -panY / zoom;
            double vWorldW = viewportW / zoom;
            double vWorldH = viewportH / zoom;
            gc.setStroke(Color.web("#3B82F6"));
            gc.setLineWidth(1.3);
            gc.strokeRect(
                    vWorldMinX * scale + offX,
                    vWorldMinY * scale + offY,
                    vWorldW * scale,
                    vWorldH * scale);
        }
    }

    static double[] minimapToPan(
            double mx,
            double my,
            double minimapW,
            double minimapH,
            double viewportW,
            double viewportH,
            LadderBlueprintModel.BlueprintGraph graph,
            Map<String, LadderBlueprintNodeCard> nodeCards,
            double zoom) {
        if ((graph == null) || graph.nodes().isEmpty()
                || (minimapW <= 0.0) || (minimapH <= 0.0) || (viewportW <= 0.0) || (viewportH <= 0.0)) {
            return null;
        }
        double[] xf = computeMinimapTransform(minimapW, minimapH, graph, nodeCards);
        double worldX = (mx - xf[1]) / xf[0];
        double worldY = (my - xf[2]) / xf[0];
        return new double[] { (viewportW * 0.5) - (worldX * zoom), (viewportH * 0.5) - (worldY * zoom) };
    }

    private static double[] computeMinimapTransform(
            double mw,
            double mh,
            LadderBlueprintModel.BlueprintGraph graph,
            Map<String, LadderBlueprintNodeCard> nodeCards) {
        double[] bounds = computeWorldBounds(graph, nodeCards);
        double pad = 40.0;
        double minX = bounds[0] - pad;
        double minY = bounds[1] - pad;
        double spanW = Math.max(200.0, (bounds[2] - bounds[0]) + (2.0 * pad));
        double spanH = Math.max(150.0, (bounds[3] - bounds[1]) + (2.0 * pad));
        double scale = Math.min((mw - 8.0) / spanW, (mh - 8.0) / spanH);
        double offX = (mw - (spanW * scale)) * 0.5 - (minX * scale);
        double offY = (mh - (spanH * scale)) * 0.5 - (minY * scale);
        return new double[] { scale, offX, offY };
    }

    static void setCurvePoints(
            CubicCurve curve,
            double x1,
            double y1,
            double cx1,
            double cy1,
            double cx2,
            double cy2,
            double x2,
            double y2) {
        curve.setStartX(x1);
        curve.setStartY(y1);
        curve.setControlX1(cx1);
        curve.setControlY1(cy1);
        curve.setControlX2(cx2);
        curve.setControlY2(cy2);
        curve.setEndX(x2);
        curve.setEndY(y2);
    }

    static String headerKindClass(LadderBlueprintModel.NodeKind kind) {
        return switch (kind) {
            case POWER_RAIL -> "blueprint-hdr-rail";
            case CONTACT -> "blueprint-hdr-contact";
            case COMPARISON -> "blueprint-hdr-comparison";
            case OUTPUT -> "blueprint-hdr-output";
            case TIMER_COUNTER -> "blueprint-hdr-timer";
            case ARITHMETIC -> "blueprint-hdr-arith";
            case BITWISE -> "blueprint-hdr-bitwise";
            case CONTROL -> "blueprint-hdr-control";
            case SCRIPT -> "blueprint-hdr-script";
            case COMMENT -> "blueprint-hdr-comment";
        };
    }

    private static double modPositive(double value, double modulus) {
        double r = value % modulus;
        return (r < 0.0) ? (r + modulus) : r;
    }
}
