package ken.mizoguch.ladders;

import java.util.Objects;
import javafx.geometry.Point2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.paint.Color;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.StrokeLineCap;

/**
 * Interactive cubic-Bezier wire view (execution or data/feedback edge) on {@link LadderBlueprintPane}.
 */
final class LadderBlueprintWireView {

    interface WireHost {
        Point2D pinWorldCenter(String pinId);

        LadderTheme currentTheme();

        String selectedEdgeId();

        void onSelectEdge(String edgeId);

        void onShowWireContextMenu(LadderBlueprintModel.BlueprintEdge edge, Node anchor,
                double screenX, double screenY);
    }

    final LadderBlueprintModel.BlueprintEdge edge;
    final CubicCurve hitCurve = new CubicCurve();
    final CubicCurve visibleCurve = new CubicCurve();
    final Polygon arrowHead = new Polygon();
    boolean energized;
    private final WireHost host_;

    LadderBlueprintWireView(LadderBlueprintModel.BlueprintEdge edge, WireHost host) {
        this.edge = edge;
        this.host_ = host;

        hitCurve.setFill(null);
        hitCurve.setStroke(Color.TRANSPARENT);
        hitCurve.setStrokeWidth(11.0);
        hitCurve.setPickOnBounds(false);

        visibleCurve.setFill(null);
        visibleCurve.setMouseTransparent(true);
        visibleCurve.setStrokeLineCap(StrokeLineCap.ROUND);
        arrowHead.setMouseTransparent(true);

        String tip = switch (edge.kind()) {
            case EXEC -> "EXEC Flow";
            case DATA -> "Data: " + edge.address();
            case DATA_FEEDBACK -> "Feedback Loop: " + edge.address();
            case DATA_CROSS_TAB -> "Cross-Tab Data: " + edge.address();
        };
        Tooltip.install(hitCurve, new Tooltip(tip));

        hitCurve.setOnMouseEntered(ev -> applyVisualStyle(true));
        hitCurve.setOnMouseExited(ev -> applyVisualStyle(false));
        hitCurve.setOnMousePressed(ev -> {
            if (ev.getButton() == MouseButton.PRIMARY) {
                ev.consume();
                host_.onSelectEdge(edge.id());
            }
        });
        hitCurve.setOnContextMenuRequested(ev -> {
            if (edge.kind() == LadderBlueprintModel.WireKind.EXEC) {
                ev.consume();
                host_.onShowWireContextMenu(edge, hitCurve, ev.getScreenX(), ev.getScreenY());
            }
        });
        updateEndpoints();
    }

    void addTo(Group group) {
        group.getChildren().addAll(hitCurve, visibleCurve);
        if (edge.kind() == LadderBlueprintModel.WireKind.EXEC) {
            group.getChildren().add(arrowHead);
        }
    }

    void updateEndpoints() {
        Point2D p1 = host_.pinWorldCenter(edge.fromPinId());
        Point2D p2 = host_.pinWorldCenter(edge.toPinId());
        if ((p1 == null) || (p2 == null)) {
            visibleCurve.setVisible(false);
            hitCurve.setVisible(false);
            arrowHead.setVisible(false);
            return;
        }
        double x1 = p1.getX();
        double y1 = p1.getY();
        double x2 = p2.getX();
        double y2 = p2.getY();

        if ((edge.kind() == LadderBlueprintModel.WireKind.DATA_FEEDBACK) || (x2 < (x1 + 16.0))) {
            double span = Math.abs(x1 - x2);
            double dx = Math.max(76.0, span * 0.35 + 48.0);
            double arch = (y2 >= y1) ? 72.0 : -72.0;
            LadderBlueprintCanvasRenderer.setCurvePoints(hitCurve, x1, y1, x1 + dx, y1 + arch, x2 - dx, y2 + arch, x2, y2);
            LadderBlueprintCanvasRenderer.setCurvePoints(visibleCurve, x1, y1, x1 + dx, y1 + arch, x2 - dx, y2 + arch, x2, y2);
        } else {
            double dx = Math.max(46.0, Math.abs(x2 - x1) * 0.45);
            LadderBlueprintCanvasRenderer.setCurvePoints(hitCurve, x1, y1, x1 + dx, y1, x2 - dx, y2, x2, y2);
            LadderBlueprintCanvasRenderer.setCurvePoints(visibleCurve, x1, y1, x1 + dx, y1, x2 - dx, y2, x2, y2);
        }

        if (edge.kind() == LadderBlueprintModel.WireKind.EXEC) {
            arrowHead.getPoints().setAll(
                    x2 - 2.0, y2,
                    x2 - 10.0, y2 - 4.5,
                    x2 - 10.0, y2 + 4.5);
        }
    }

    void applyVisualStyle(boolean hovered) {
        boolean dark = (host_.currentTheme() == LadderTheme.DARK);
        Color base;
        double width = 2.0;
        visibleCurve.getStrokeDashArray().clear();

        if (edge.cycleError()) {
            base = Color.web("#EF4444");
            width = 2.6;
        } else if (edge.kind() == LadderBlueprintModel.WireKind.EXEC) {
            if (energized) {
                base = Color.web("#22C55E");
                width = 3.2;
            } else {
                base = dark ? Color.web("#E2E8F0") : Color.web("#334155");
                width = 2.2;
            }
        } else if (edge.kind() == LadderBlueprintModel.WireKind.DATA_FEEDBACK) {
            base = energized ? Color.web("#FBBF24") : Color.web("#D97706");
            visibleCurve.getStrokeDashArray().setAll(7.0, 5.0);
            width = energized ? 2.6 : 1.8;
        } else if (edge.kind() == LadderBlueprintModel.WireKind.DATA_CROSS_TAB) {
            base = energized ? Color.web("#C084FC") : Color.web("#9333EA");
            visibleCurve.getStrokeDashArray().setAll(5.0, 4.0);
            width = energized ? 2.5 : 1.8;
        } else {
            base = energized ? Color.web("#38BDF8") : (dark ? Color.web("#0284C7") : Color.web("#0EA5E9"));
            width = energized ? 2.5 : 1.8;
        }

        if (Objects.equals(host_.selectedEdgeId(), edge.id())) {
            base = Color.web("#F97316");
            width = 3.4;
        } else if (hovered) {
            width += 0.9;
        }

        visibleCurve.setStroke(base);
        visibleCurve.setStrokeWidth(width);
        arrowHead.setFill(base);
    }
}
