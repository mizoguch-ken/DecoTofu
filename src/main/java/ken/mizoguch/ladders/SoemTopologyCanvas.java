package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import javafx.geometry.Bounds;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import ken.mizoguch.soem.SoemDiagnostics;

/**
 * Interactive EtherCAT bus topology diagram rendered onto a scrollable JavaFX Canvas.
 */
final class SoemTopologyCanvas extends Region {

    private static final double PADDING = 24.0;
    private static final double MASTER_W = 160.0;
    private static final double SLAVE_W = 176.0;
    private static final double CARD_H = 78.0;
    private static final double STEP_X = 224.0;
    private static final double STEP_Y = 104.0;

    private record NodePlacement(int index, int depth, double row, SoemDiagnostics.SoemSlaveSnapshot slave) {
        double x() {
            return PADDING + (depth * STEP_X);
        }

        double y() {
            return PADDING + (row * STEP_Y);
        }

        double w() {
            return (index == 0) ? MASTER_W : SLAVE_W;
        }
    }

    private record NodeHitBox(int slaveIndex, double x, double y, double w, double h) {
        boolean contains(double px, double py) {
            return (px >= x) && (px <= (x + w)) && (py >= y) && (py <= (y + h));
        }
    }

    private final Canvas canvas_ = new Canvas(640.0, 220.0);
    private final ScrollPane scrollPane_ = new ScrollPane(canvas_);
    private final List<NodeHitBox> hitBoxes_ = new ArrayList<>();

    private LadderTheme theme_ = LadderTheme.LIGHT;
    private String emptyPlaceholder_ = "";
    private Consumer<Integer> onSelectSlave_;
    private Consumer<Integer> onDoubleClickSlave_;

    private SoemDiagnostics.SoemBusSnapshot lastBus_;
    private Map<Integer, Integer> lastEscErrors_ = Map.of();
    private Integer selectedSlave_;

    SoemTopologyCanvas() {
        scrollPane_.setPannable(true);
        scrollPane_.setFitToWidth(false);
        scrollPane_.setFitToHeight(false);
        scrollPane_.viewportBoundsProperty().addListener((obs, o, n) -> redraw());
        getChildren().add(scrollPane_);

        canvas_.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY) {
                return;
            }
            NodeHitBox hit = findHitBox(e.getX(), e.getY());
            if (hit == null) {
                return;
            }
            selectedSlave_ = hit.slaveIndex();
            redraw();
            if (onSelectSlave_ != null) {
                onSelectSlave_.accept(hit.slaveIndex());
            }
            if ((e.getClickCount() == 2) && (onDoubleClickSlave_ != null)) {
                onDoubleClickSlave_.accept(hit.slaveIndex());
            }
        });
    }

    @Override
    protected void layoutChildren() {
        scrollPane_.resizeRelocate(0.0, 0.0, getWidth(), getHeight());
    }

    void setTheme(LadderTheme theme) {
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;
        redraw();
    }

    void setEmptyPlaceholder(String text) {
        emptyPlaceholder_ = (text != null) ? text : "";
        if ((lastBus_ == null) || !lastBus_.running() || (lastBus_.slaveCount() <= 0)) {
            redraw();
        }
    }

    void setOnSelectSlave(Consumer<Integer> handler) {
        onSelectSlave_ = handler;
    }

    void setOnDoubleClickSlave(Consumer<Integer> handler) {
        onDoubleClickSlave_ = handler;
    }

    void update(SoemDiagnostics.SoemBusSnapshot bus, Map<Integer, Integer> escErrorsBySlave, Integer selectedSlaveIndex) {
        lastBus_ = bus;
        lastEscErrors_ = (escErrorsBySlave != null) ? Map.copyOf(escErrorsBySlave) : Map.of();
        selectedSlave_ = selectedSlaveIndex;
        redraw();
    }

    private NodeHitBox findHitBox(double x, double y) {
        for (int i = hitBoxes_.size() - 1; i >= 0; i--) {
            NodeHitBox box = hitBoxes_.get(i);
            if (box.contains(x, y)) {
                return box;
            }
        }
        return null;
    }

    private void redraw() {
        Bounds vp = scrollPane_.getViewportBounds();
        double minW = Math.max(400.0, (vp != null) ? vp.getWidth() : getWidth());
        double minH = Math.max(160.0, (vp != null) ? vp.getHeight() : getHeight());

        hitBoxes_.clear();
        if ((lastBus_ == null) || !lastBus_.running() || (lastBus_.slaveCount() <= 0)) {
            resizeCanvas(minW, minH);
            drawEmpty(minW, minH);
            return;
        }

        Map<Integer, List<SoemDiagnostics.SoemSlaveSnapshot>> childrenByParent = new LinkedHashMap<>();
        childrenByParent.put(0, new ArrayList<>());
        Map<Integer, SoemDiagnostics.SoemSlaveSnapshot> byIndex = new HashMap<>();
        for (SoemDiagnostics.SoemSlaveSnapshot sl : lastBus_.slaves()) {
            byIndex.put(sl.index(), sl);
            childrenByParent.putIfAbsent(sl.index(), new ArrayList<>());
        }
        for (SoemDiagnostics.SoemSlaveSnapshot sl : lastBus_.slaves()) {
            int parentIdx = (sl.parent() < sl.index()) && childrenByParent.containsKey(sl.parent()) ? sl.parent() : 0;
            childrenByParent.get(parentIdx).add(sl);
        }

        Map<Integer, Integer> leafCounts = new HashMap<>();
        computeLeafCount(0, childrenByParent, leafCounts);

        Map<Integer, NodePlacement> placements = new LinkedHashMap<>();
        placeNode(0, 0, 0, null, childrenByParent, leafCounts, placements);

        double maxX = PADDING * 2.0 + MASTER_W;
        double maxY = PADDING * 2.0 + CARD_H;
        for (NodePlacement np : placements.values()) {
            maxX = Math.max(maxX, np.x() + np.w() + PADDING);
            maxY = Math.max(maxY, np.y() + CARD_H + PADDING);
        }

        double canvasW = Math.max(minW, maxX);
        double canvasH = Math.max(minH, maxY);
        resizeCanvas(canvasW, canvasH);

        boolean dark = theme_ == LadderTheme.DARK;
        GraphicsContext gc = canvas_.getGraphicsContext2D();
        gc.setFill(dark ? Color.web("#0f172a") : Color.web("#f8fafc"));
        gc.fillRect(0.0, 0.0, canvasW, canvasH);

        drawBackgroundGrid(gc, canvasW, canvasH, dark);

        // Links first so cards render cleanly on top
        for (SoemDiagnostics.SoemSlaveSnapshot sl : lastBus_.slaves()) {
            NodePlacement child = placements.get(sl.index());
            int parentIdx = (sl.parent() < sl.index()) && placements.containsKey(sl.parent()) ? sl.parent() : 0;
            NodePlacement parent = placements.get(parentIdx);
            if ((child != null) && (parent != null)) {
                drawConnector(gc, parent, child, sl, dark);
            }
        }

        // Master card
        NodePlacement masterPl = placements.get(0);
        if (masterPl != null) {
            drawMasterCard(gc, masterPl, lastBus_, dark);
            hitBoxes_.add(new NodeHitBox(0, masterPl.x(), masterPl.y(), masterPl.w(), CARD_H));
        }

        // Slave cards
        for (SoemDiagnostics.SoemSlaveSnapshot sl : lastBus_.slaves()) {
            NodePlacement pl = placements.get(sl.index());
            if (pl != null) {
                int escErr = lastEscErrors_.getOrDefault(sl.index(), 0);
                drawSlaveCard(gc, pl, sl, escErr, dark);
                hitBoxes_.add(new NodeHitBox(sl.index(), pl.x(), pl.y(), pl.w(), CARD_H));
            }
        }
    }

    private void resizeCanvas(double w, double h) {
        if (Math.abs(canvas_.getWidth() - w) > 0.5) {
            canvas_.setWidth(w);
        }
        if (Math.abs(canvas_.getHeight() - h) > 0.5) {
            canvas_.setHeight(h);
        }
    }

    private void drawEmpty(double w, double h) {
        boolean dark = theme_ == LadderTheme.DARK;
        GraphicsContext gc = canvas_.getGraphicsContext2D();
        gc.setFill(dark ? Color.web("#0f172a") : Color.web("#f8fafc"));
        gc.fillRect(0.0, 0.0, w, h);
        gc.setFill(dark ? Color.web("#94a3b8") : Color.web("#64748b"));
        gc.setFont(Font.font("System", 12.0));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.fillText(emptyPlaceholder_, w / 2.0, h / 2.0);
        gc.setTextAlign(TextAlignment.LEFT);
    }

    private static int computeLeafCount(
            int nodeIdx,
            Map<Integer, List<SoemDiagnostics.SoemSlaveSnapshot>> childrenByParent,
            Map<Integer, Integer> outLeafCounts) {
        List<SoemDiagnostics.SoemSlaveSnapshot> children = childrenByParent.getOrDefault(nodeIdx, List.of());
        if (children.isEmpty()) {
            outLeafCounts.put(nodeIdx, 1);
            return 1;
        }
        int total = 0;
        for (SoemDiagnostics.SoemSlaveSnapshot child : children) {
            total += computeLeafCount(child.index(), childrenByParent, outLeafCounts);
        }
        outLeafCounts.put(nodeIdx, Math.max(1, total));
        return total;
    }

    private static void placeNode(
            int nodeIdx,
            int depth,
            int startRow,
            SoemDiagnostics.SoemSlaveSnapshot slave,
            Map<Integer, List<SoemDiagnostics.SoemSlaveSnapshot>> childrenByParent,
            Map<Integer, Integer> leafCounts,
            Map<Integer, NodePlacement> outPlacements) {
        outPlacements.put(nodeIdx, new NodePlacement(nodeIdx, depth, startRow, slave));
        List<SoemDiagnostics.SoemSlaveSnapshot> children = childrenByParent.getOrDefault(nodeIdx, List.of());
        int curRow = startRow;
        for (SoemDiagnostics.SoemSlaveSnapshot child : children) {
            placeNode(child.index(), depth + 1, curRow, child, childrenByParent, leafCounts, outPlacements);
            curRow += leafCounts.getOrDefault(child.index(), 1);
        }
    }

    private static void drawBackgroundGrid(GraphicsContext gc, double w, double h, boolean dark) {
        gc.setStroke(dark ? Color.web("#1e293b") : Color.web("#eef2f7"));
        gc.setLineWidth(1.0);
        for (double x = 24.0; x < w; x += 24.0) {
            gc.strokeLine(x, 0.0, x, h);
        }
        for (double y = 24.0; y < h; y += 24.0) {
            gc.strokeLine(0.0, y, w, y);
        }
    }

    private void drawConnector(
            GraphicsContext gc,
            NodePlacement parent,
            NodePlacement child,
            SoemDiagnostics.SoemSlaveSnapshot sl,
            boolean dark) {
        double x1 = parent.x() + parent.w();
        double y1 = parent.y() + (CARD_H / 2.0);
        double x2 = child.x();
        double y2 = child.y() + (CARD_H / 2.0);
        double midX = (x1 + x2) / 2.0;

        int escErr = lastEscErrors_.getOrDefault(sl.index(), 0);
        boolean isErr = sl.lost() || ((sl.state() & 0x10) != 0);
        boolean isOp = ((sl.state() & 0x0F) == 0x08) && !isErr;

        Color lineColor;
        if (isErr || (escErr > 0)) {
            lineColor = dark ? Color.web("#f87171") : Color.web("#dc2626");
        } else if (isOp) {
            lineColor = dark ? Color.web("#4ade80") : Color.web("#16a34a");
        } else {
            lineColor = dark ? Color.web("#fbbf24") : Color.web("#d97706");
        }

        gc.save();
        gc.setStroke(lineColor);
        gc.setLineWidth(2.0);
        if (escErr > 0) {
            gc.setLineDashes(6.0, 4.0);
        }
        if (Math.abs(y1 - y2) < 1.0) {
            gc.strokeLine(x1, y1, x2, y2);
        } else {
            double elbowX = x1 + 14.0;
            gc.strokeLine(x1, y1, elbowX, y1);
            gc.strokeLine(elbowX, y1, elbowX, y2);
            gc.strokeLine(elbowX, y2, x2, y2);
            midX = (elbowX + x2) / 2.0;
        }
        gc.restore();

        // Arrowhead
        gc.setFill(lineColor);
        gc.fillPolygon(new double[] { x2, x2 - 6.0, x2 - 6.0 }, new double[] { y2, y2 - 4.0, y2 + 4.0 }, 3);

        // Link label
        String label = (sl.parent() == 0)
                ? String.format(Locale.ROOT, "P%d", sl.parentPort())
                : String.format(Locale.ROOT, "P%d  %dns", sl.parentPort(), sl.propagationDelay());
        gc.setFont(Font.font("Consolas", 9.5));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(dark ? Color.web("#94a3b8") : Color.web("#475569"));
        gc.fillText(label, midX, y2 - 6.0);
        gc.setTextAlign(TextAlignment.LEFT);
    }

    private void drawMasterCard(
            GraphicsContext gc,
            NodePlacement pl,
            SoemDiagnostics.SoemBusSnapshot bus,
            boolean dark) {
        double x = pl.x();
        double y = pl.y();
        double w = pl.w();
        boolean selected = (selectedSlave_ != null) && (selectedSlave_ == 0);
        boolean wkcOk = (bus.expectedWkc() <= 0) || (bus.wkc() >= bus.expectedWkc());
        boolean alert = bus.hasError() || !wkcOk;

        Color bg = dark ? Color.web("#1e293b") : Color.WHITE;
        Color hdrBg = alert
                ? (dark ? Color.web("#7f1d1d") : Color.web("#fee2e2"))
                : (dark ? Color.web("#1e3a5f") : Color.web("#dbeafe"));
        Color hdrFg = alert
                ? (dark ? Color.web("#fca5a5") : Color.web("#991b1b"))
                : (dark ? Color.web("#93c5fd") : Color.web("#1e40af"));
        Color border = selected
                ? (dark ? Color.web("#38bdf8") : Color.web("#2563eb"))
                : (dark ? Color.web("#475569") : Color.web("#94a3b8"));

        gc.setFill(bg);
        gc.fillRoundRect(x, y, w, CARD_H, 8.0, 8.0);
        gc.setFill(hdrBg);
        gc.fillRoundRect(x, y, w, 24.0, 8.0, 8.0);
        gc.fillRect(x, y + 14.0, w, 10.0);

        gc.setStroke(border);
        gc.setLineWidth(selected ? 2.5 : 1.3);
        gc.strokeRoundRect(x, y, w, CARD_H, 8.0, 8.0);

        gc.setFill(hdrFg);
        gc.setFont(Font.font("System", FontWeight.BOLD, 11.0));
        gc.fillText("0  MASTER", x + 8.0, y + 16.0);

        String stateTag = SoemMonitorFormatter.formatEcState(bus.masterState());
        gc.setFont(Font.font("Consolas", FontWeight.BOLD, 10.0));
        gc.setTextAlign(TextAlignment.RIGHT);
        gc.fillText(stateTag, x + w - 8.0, y + 16.0);
        gc.setTextAlign(TextAlignment.LEFT);

        String nic = shortNicName(bus.primaryInterface());
        boolean red = (bus.secondaryInterface() != null) && !bus.secondaryInterface().isBlank();
        gc.setFill(dark ? Color.web("#cbd5e1") : Color.web("#334155"));
        gc.setFont(Font.font("Consolas", 10.5));
        gc.fillText(truncate(nic, 17) + (red ? " +R" : ""), x + 8.0, y + 44.0);

        gc.setFill(dark ? Color.web("#94a3b8") : Color.web("#64748b"));
        gc.setFont(Font.font("Consolas", 10.5));
        gc.fillText(String.format(Locale.ROOT, "WKC %d/%d  Slv %d",
                bus.wkc(), bus.expectedWkc(), bus.slaveCount()), x + 8.0, y + 64.0);
    }

    private void drawSlaveCard(
            GraphicsContext gc,
            NodePlacement pl,
            SoemDiagnostics.SoemSlaveSnapshot sl,
            int escErrors,
            boolean dark) {
        double x = pl.x();
        double y = pl.y();
        double w = pl.w();
        boolean selected = (selectedSlave_ != null) && (selectedSlave_ == sl.index());

        boolean isErr = sl.lost() || ((sl.state() & 0x10) != 0);
        boolean isOp = ((sl.state() & 0x0F) == 0x08) && !isErr;

        Color bg = dark ? Color.web("#1e293b") : Color.WHITE;
        Color hdrBg;
        Color hdrFg;
        if (isErr) {
            hdrBg = dark ? Color.web("#7f1d1d") : Color.web("#fee2e2");
            hdrFg = dark ? Color.web("#fca5a5") : Color.web("#991b1b");
        } else if (isOp) {
            hdrBg = dark ? Color.web("#14532d") : Color.web("#dcfce7");
            hdrFg = dark ? Color.web("#86efac") : Color.web("#166534");
        } else {
            hdrBg = dark ? Color.web("#78350f") : Color.web("#fef3c7");
            hdrFg = dark ? Color.web("#fde68a") : Color.web("#92400e");
        }

        Color border;
        if (selected) {
            border = dark ? Color.web("#38bdf8") : Color.web("#2563eb");
        } else if (isErr || (escErrors > 0)) {
            border = dark ? Color.web("#f87171") : Color.web("#dc2626");
        } else {
            border = dark ? Color.web("#475569") : Color.web("#cbd5e1");
        }

        gc.setFill(bg);
        gc.fillRoundRect(x, y, w, CARD_H, 8.0, 8.0);
        gc.setFill(hdrBg);
        gc.fillRoundRect(x, y, w, 24.0, 8.0, 8.0);
        gc.fillRect(x, y + 14.0, w, 10.0);

        gc.setStroke(border);
        gc.setLineWidth(selected ? 2.5 : 1.3);
        gc.strokeRoundRect(x, y, w, CARD_H, 8.0, 8.0);

        String title = "#" + sl.index() + " " + truncate(sl.name(), 12);
        gc.setFill(hdrFg);
        gc.setFont(Font.font("System", FontWeight.BOLD, 11.0));
        gc.fillText(title, x + 8.0, y + 16.0);

        String stateBadge = sl.lost() ? "LOST" : SoemMonitorFormatter.formatEcState(sl.state() & 0x0F);
        gc.setFont(Font.font("Consolas", FontWeight.BOLD, 10.0));
        gc.setTextAlign(TextAlignment.RIGHT);
        gc.fillText(truncate(stateBadge, 8), x + w - 8.0, y + 16.0);
        gc.setTextAlign(TextAlignment.LEFT);

        // 4 Port LEDs (P0..P3)
        double ledY = y + 40.0;
        for (int p = 0; p < 4; p++) {
            boolean active = (sl.activePorts() & (1 << p)) != 0;
            double lx = x + 10.0 + (p * 20.0);
            gc.setFill(active
                    ? (dark ? Color.web("#4ade80") : Color.web("#16a34a"))
                    : (dark ? Color.web("#334155") : Color.web("#cbd5e1")));
            gc.fillOval(lx, ledY - 6.0, 8.0, 8.0);
            gc.setFill(dark ? Color.web("#94a3b8") : Color.web("#64748b"));
            gc.setFont(Font.font("Consolas", 8.5));
            gc.fillText(String.valueOf(p), lx + 9.5, ledY + 1.5);
        }

        // Config address
        gc.setFill(dark ? Color.web("#cbd5e1") : Color.web("#334155"));
        gc.setFont(Font.font("Consolas", 10.0));
        gc.setTextAlign(TextAlignment.RIGHT);
        gc.fillText(String.format(Locale.ROOT, "0x%04X", sl.configAddress()), x + w - 8.0, y + 42.0);
        gc.setTextAlign(TextAlignment.LEFT);

        // Bottom info: DC / IO bits + ERR badge
        String bottomInfo = (sl.hasDc() ? "DC " : "")
                + String.format(Locale.ROOT, "O:%d I:%db", sl.outputBits(), sl.inputBits());
        gc.setFill(dark ? Color.web("#94a3b8") : Color.web("#64748b"));
        gc.setFont(Font.font("Consolas", 10.0));
        gc.fillText(bottomInfo, x + 8.0, y + 64.0);

        if (escErrors > 0) {
            String errTxt = "ERR " + escErrors;
            gc.setFill(dark ? Color.web("#7f1d1d") : Color.web("#fee2e2"));
            gc.fillRoundRect(x + w - 58.0, y + 52.0, 50.0, 16.0, 4.0, 4.0);
            gc.setFill(dark ? Color.web("#fca5a5") : Color.web("#b91c1c"));
            gc.setFont(Font.font("Consolas", FontWeight.BOLD, 9.5));
            gc.setTextAlign(TextAlignment.RIGHT);
            gc.fillText(errTxt, x + w - 12.0, y + 64.0);
            gc.setTextAlign(TextAlignment.LEFT);
        }
    }

    private static String shortNicName(String nic) {
        if ((nic == null) || nic.isBlank()) {
            return "-";
        }
        String trimmed = nic.trim();
        if (trimmed.startsWith("\\Device\\NPF_")) {
            return "NPF_" + trimmed.substring("\\Device\\NPF_".length());
        }
        return trimmed;
    }

    private static String truncate(String s, int maxLen) {
        if ((s == null) || s.isBlank()) {
            return "-";
        }
        if (s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, Math.max(1, maxLen - 1)) + "\u2026";
    }
}
