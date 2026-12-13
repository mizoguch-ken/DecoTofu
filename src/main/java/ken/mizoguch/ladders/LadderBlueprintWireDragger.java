package ken.mizoguch.ladders;

import java.util.Map;
import javafx.geometry.Point2D;
import javafx.scene.Group;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurve;

/**
 * Handles interactive wire dragging, compatible-pin highlighting, snapping,
 * and drop resolution for {@link LadderBlueprintPane}.
 */
final class LadderBlueprintWireDragger {

    interface DragHost {
        LadderBlueprintModel.BlueprintGraph currentGraph();

        Point2D pinWorldCenter(String pinId);

        Pane worldPane();

        Map<String, LadderBlueprintNodeCard.PinHandle> pinHandles();

        void onConnectPins(
                LadderBlueprintModel.BlueprintNode srcNode,
                LadderBlueprintModel.BlueprintPin srcPin,
                LadderBlueprintModel.BlueprintNode dstNode,
                LadderBlueprintModel.BlueprintPin dstPin);

        void onDropExecOutEmptySpace(LadderBlueprintModel.BlueprintNode srcNode, double screenX, double screenY);
    }

    private final DragHost host_;
    private boolean draggingWire_;
    private LadderBlueprintModel.BlueprintNode wireDragSourceNode_;
    private LadderBlueprintModel.BlueprintPin wireDragSourcePin_;
    private LadderBlueprintNodeCard.PinHandle snappedTargetHandle_;
    private final CubicCurve previewCurve_ = new CubicCurve();
    private final Circle snapRing_ = new Circle(8.0);

    LadderBlueprintWireDragger(DragHost host, Group previewLayer) {
        host_ = host;
        previewCurve_.setFill(null);
        previewCurve_.setStrokeWidth(2.6);
        previewCurve_.getStrokeDashArray().setAll(6.0, 4.0);
        previewCurve_.setMouseTransparent(true);
        previewCurve_.setVisible(false);

        snapRing_.setFill(Color.TRANSPARENT);
        snapRing_.setStroke(Color.web("#FACC15"));
        snapRing_.setStrokeWidth(2.4);
        snapRing_.setMouseTransparent(true);
        snapRing_.setVisible(false);
        previewLayer.getChildren().addAll(previewCurve_, snapRing_);
    }

    boolean isDragging() {
        return draggingWire_;
    }

    void start(LadderBlueprintNodeCard.PinHandle source, double sceneX, double sceneY) {
        draggingWire_ = true;
        wireDragSourceNode_ = source.node;
        wireDragSourcePin_ = source.pin;
        snappedTargetHandle_ = null;

        previewCurve_.setStroke((source.pin.kind() == LadderBlueprintModel.PinKind.EXEC_IN
                || source.pin.kind() == LadderBlueprintModel.PinKind.EXEC_OUT)
                ? Color.web("#22C55E")
                : Color.web("#38BDF8"));
        previewCurve_.setVisible(true);
        snapRing_.setVisible(false);

        for (LadderBlueprintNodeCard.PinHandle candidate : host_.pinHandles().values()) {
            if (isCompatiblePinDrop(wireDragSourceNode_, wireDragSourcePin_, candidate.node, candidate.pin)) {
                candidate.dot.setRadius(6.8);
                candidate.dot.setStroke(Color.web("#FACC15"));
            } else if (candidate != source) {
                candidate.dot.setOpacity(0.35);
            }
        }
        update(sceneX, sceneY);
    }

    void update(double sceneX, double sceneY) {
        if (!draggingWire_) {
            return;
        }
        Point2D startWorld = host_.pinWorldCenter(wireDragSourcePin_.id());
        Point2D cursorWorld = host_.worldPane().sceneToLocal(sceneX, sceneY);
        if ((startWorld == null) || (cursorWorld == null)) {
            return;
        }
        LadderBlueprintNodeCard.PinHandle nearest = findNearestCompatiblePin(cursorWorld);
        snappedTargetHandle_ = nearest;
        Point2D endWorld = (nearest != null) ? host_.pinWorldCenter(nearest.pin.id()) : cursorWorld;
        if (endWorld == null) {
            endWorld = cursorWorld;
        }
        if (nearest != null) {
            snapRing_.setCenterX(endWorld.getX());
            snapRing_.setCenterY(endWorld.getY());
            snapRing_.setVisible(true);
        } else {
            snapRing_.setVisible(false);
        }

        double x1 = startWorld.getX();
        double y1 = startWorld.getY();
        double x2 = endWorld.getX();
        double y2 = endWorld.getY();
        boolean backwardDrag = (wireDragSourcePin_.kind() == LadderBlueprintModel.PinKind.EXEC_IN)
                || (wireDragSourcePin_.kind() == LadderBlueprintModel.PinKind.DATA_IN);
        double dx = Math.max(44.0, Math.abs(x2 - x1) * 0.45);
        double c1x = backwardDrag ? (x1 - dx) : (x1 + dx);
        double c2x = backwardDrag ? (x2 + dx) : (x2 - dx);
        LadderBlueprintCanvasRenderer.setCurvePoints(previewCurve_, x1, y1, c1x, y1, c2x, y2, x2, y2);
    }

    void finish(double sceneX, double sceneY) {
        LadderBlueprintModel.BlueprintNode srcNode = wireDragSourceNode_;
        LadderBlueprintModel.BlueprintPin srcPin = wireDragSourcePin_;
        LadderBlueprintNodeCard.PinHandle target = snappedTargetHandle_;
        cancel();

        if ((srcNode == null) || (srcPin == null)) {
            return;
        }
        if (target != null) {
            host_.onConnectPins(srcNode, srcPin, target.node, target.pin);
            return;
        }

        if ((srcPin.kind() == LadderBlueprintModel.PinKind.EXEC_OUT)
                && (srcNode.block() != null) && srcNode.block().isContact()) {
            host_.onDropExecOutEmptySpace(srcNode, sceneX + 6.0, sceneY + 6.0);
        }
    }

    void cancel() {
        draggingWire_ = false;
        wireDragSourceNode_ = null;
        wireDragSourcePin_ = null;
        snappedTargetHandle_ = null;
        previewCurve_.setVisible(false);
        snapRing_.setVisible(false);
        for (LadderBlueprintNodeCard.PinHandle ph : host_.pinHandles().values()) {
            ph.dot.setRadius(5.2);
            ph.dot.setOpacity(1.0);
            LadderBlueprintNodeCard.applyPinDefaultStyle(ph.dot, ph.pin);
        }
    }

    private LadderBlueprintNodeCard.PinHandle findNearestCompatiblePin(Point2D cursorWorld) {
        LadderBlueprintNodeCard.PinHandle best = null;
        double bestDistSq = 26.0 * 26.0;
        for (LadderBlueprintNodeCard.PinHandle candidate : host_.pinHandles().values()) {
            if (!isCompatiblePinDrop(wireDragSourceNode_, wireDragSourcePin_, candidate.node, candidate.pin)) {
                continue;
            }
            Point2D pos = host_.pinWorldCenter(candidate.pin.id());
            if (pos == null) {
                continue;
            }
            double dx = pos.getX() - cursorWorld.getX();
            double dy = pos.getY() - cursorWorld.getY();
            double distSq = (dx * dx) + (dy * dy);
            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                best = candidate;
            }
        }
        return best;
    }

    private boolean isCompatiblePinDrop(
            LadderBlueprintModel.BlueprintNode aNode,
            LadderBlueprintModel.BlueprintPin aPin,
            LadderBlueprintModel.BlueprintNode bNode,
            LadderBlueprintModel.BlueprintPin bPin) {
        if ((aNode == null) || (aPin == null) || (bNode == null) || (bPin == null) || (aPin == bPin)) {
            return false;
        }
        boolean aExec = (aPin.kind() == LadderBlueprintModel.PinKind.EXEC_IN)
                || (aPin.kind() == LadderBlueprintModel.PinKind.EXEC_OUT);
        boolean bExec = (bPin.kind() == LadderBlueprintModel.PinKind.EXEC_IN)
                || (bPin.kind() == LadderBlueprintModel.PinKind.EXEC_OUT);
        if (aExec != bExec) {
            return false;
        }
        if (aExec) {
            if (aNode.tabIndex() != bNode.tabIndex()) {
                return false;
            }
            LadderBlueprintModel.BlueprintNode outNode = (aPin.kind() == LadderBlueprintModel.PinKind.EXEC_OUT)
                    ? aNode : (bPin.kind() == LadderBlueprintModel.PinKind.EXEC_OUT ? bNode : null);
            LadderBlueprintModel.BlueprintNode inNode = (aPin.kind() == LadderBlueprintModel.PinKind.EXEC_IN)
                    ? aNode : (bPin.kind() == LadderBlueprintModel.PinKind.EXEC_IN ? bNode : null);
            if ((outNode == null) || (inNode == null) || outNode.id().equals(inNode.id())) {
                return false;
            }
            return !LadderBlueprintEditor.wouldCreateExecCycle(host_.currentGraph(), outNode.id(), inNode.id());
        }
        return LadderBlueprintEditor.isCompatibleDataConnection(aPin, bPin, aNode, bNode);
    }
}
