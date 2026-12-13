package ken.mizoguch.ladders;

import java.util.Map;
import java.util.Objects;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * Interactive Blueprint node card UI widget and its pin handle subcomponents.
 */
final class LadderBlueprintNodeCard extends VBox {

    static final class PinHandle {
        final LadderBlueprintModel.BlueprintNode node;
        final LadderBlueprintModel.BlueprintPin pin;
        final Circle dot;
        final StackPane hitTarget;

        PinHandle(
                LadderBlueprintModel.BlueprintNode node,
                LadderBlueprintModel.BlueprintPin pin,
                Circle dot,
                StackPane hitTarget) {
            this.node = node;
            this.pin = pin;
            this.dot = dot;
            this.hitTarget = hitTarget;
        }
    }

    interface CardHost {
        boolean isCycling();

        boolean isDraggingWire();

        double currentZoom();

        void onHoverEntered(String nodeId);

        void onHoverExited(String nodeId);

        void onSelectNode(String nodeId, boolean notifyHost);

        void onDoubleClickNode(LadderBlueprintModel.BlueprintNode node, LadderBlueprintNodeCard card,
                boolean shortcutDown);

        void onCardDragged(String nodeId);

        void onCardDragReleased(LadderBlueprintModel.BlueprintNode node, double x, double y);

        void onPinPressed(PinHandle handle, double sceneX, double sceneY);

        void onFocusCrossTabCell(int tabIndex, int col, int row);

        void onShowContextMenu(LadderBlueprintModel.BlueprintNode node, LadderBlueprintNodeCard card,
                double screenX, double screenY);
    }

    final LadderBlueprintModel.BlueprintNode node;
    final HBox header;
    final Label lblTitle;
    final Label lblCoord;
    final Label lblValue;
    final Label lblComment;
    final Label lblScript;
    final Label lblBadge;
    private final CardHost cardHost_;
    private boolean draggingCard_;
    private double dragStartSceneX_;
    private double dragStartSceneY_;
    private double dragOrigX_;
    private double dragOrigY_;

    @SuppressWarnings("this-escape")
    LadderBlueprintNodeCard(
            LadderBlueprintModel.BlueprintNode node,
            Map<String, PinHandle> pinHandles,
            CardHost cardHost) {
        this.node = node;
        this.cardHost_ = cardHost;

        double cardW = LadderBlueprintModel.estimateNodeWidth(node);
        setMinWidth(cardW);
        setPrefWidth(cardW);
        setMaxWidth(cardW);
        relocate(node.x(), node.y());
        getStyleClass().add("blueprint-card");
        if (node.kind() == LadderBlueprintModel.NodeKind.POWER_RAIL) {
            getStyleClass().add("blueprint-card-rail");
        } else if (node.kind() == LadderBlueprintModel.NodeKind.COMMENT) {
            getStyleClass().add("blueprint-card-comment");
        }
        if (node.cycleError() || node.disconnected()) {
            getStyleClass().add("blueprint-card-error");
        }

        this.header = new HBox(6.0);
        this.header.setAlignment(Pos.CENTER_LEFT);
        this.header.getStyleClass().addAll(
                "blueprint-card-header",
                LadderBlueprintCanvasRenderer.headerKindClass(node.kind()));
        this.header.setCursor(Cursor.OPEN_HAND);

        this.lblTitle = new Label(node.title());
        this.lblTitle.getStyleClass().add("blueprint-card-title");
        this.lblTitle.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(this.lblTitle, Priority.ALWAYS);

        String coordText = (node.kind() == LadderBlueprintModel.NodeKind.POWER_RAIL)
                ? ""
                : ("R" + node.row() + " C" + node.col());
        this.lblCoord = new Label(coordText);
        this.lblCoord.getStyleClass().add("blueprint-coord-badge");
        this.lblCoord.setVisible(!coordText.isEmpty());
        this.lblCoord.setManaged(!coordText.isEmpty());

        this.lblValue = new Label("");
        this.lblValue.getStyleClass().add("blueprint-value-badge");
        this.lblValue.setVisible(false);
        this.lblValue.setManaged(false);

        this.header.getChildren().addAll(this.lblTitle, this.lblValue, this.lblCoord);
        getChildren().add(this.header);

        VBox body = new VBox(3.0);
        body.getStyleClass().add("blueprint-card-body");

        if (node.kind() == LadderBlueprintModel.NodeKind.POWER_RAIL) {
            if (!node.outputPins().isEmpty()) {
                HBox railRow = new HBox(6.0);
                railRow.setAlignment(Pos.CENTER_RIGHT);
                Label railDesc = new Label("EXEC ▶");
                railDesc.getStyleClass().add("blueprint-pin-label");
                PinHandle ph = createPinHandle(node, node.outputPins().get(0));
                pinHandles.put(node.outputPins().get(0).id(), ph);
                railRow.getChildren().addAll(railDesc, ph.hitTarget);
                body.getChildren().add(railRow);
            }
        } else if (node.kind() != LadderBlueprintModel.NodeKind.COMMENT) {
            int rowCount = Math.max(node.inputPins().size(), node.outputPins().size());
            for (int i = 0; i < rowCount; i++) {
                HBox pinRow = new HBox(6.0);
                pinRow.setAlignment(Pos.CENTER_LEFT);
                Node leftNode = buildPinCell(
                        node, (i < node.inputPins().size()) ? node.inputPins().get(i) : null, true, pinHandles);
                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                Node rightNode = buildPinCell(
                        node, (i < node.outputPins().size()) ? node.outputPins().get(i) : null, false, pinHandles);
                pinRow.getChildren().addAll(leftNode, spacer, rightNode);
                body.getChildren().add(pinRow);
            }
        }

        this.lblComment = new Label(node.comment());
        this.lblComment.getStyleClass().add("blueprint-card-comment-text");
        this.lblComment.setWrapText(true);
        boolean showComment = (node.comment() != null) && !node.comment().isBlank();
        this.lblComment.setVisible(showComment);
        this.lblComment.setManaged(showComment);
        if (showComment) {
            body.getChildren().add(this.lblComment);
        }

        this.lblScript = new Label((node.scriptSnippet() != null) ? ("JS: " + node.scriptSnippet()) : "");
        this.lblScript.getStyleClass().add("blueprint-card-script-text");
        boolean showScript = (node.scriptSnippet() != null) && !node.scriptSnippet().isBlank();
        this.lblScript.setVisible(showScript);
        this.lblScript.setManaged(showScript);
        if (showScript) {
            body.getChildren().add(this.lblScript);
        }

        if (!node.crossTabRefs().isEmpty()) {
            FlowPane chips = new FlowPane(4.0, 3.0);
            for (LadderBlueprintModel.CrossTabRef ref : node.crossTabRefs()) {
                Button chip = new Button((ref.writer() ? "← " : "→ ") + ref.targetTabName());
                chip.setFocusTraversable(false);
                chip.getStyleClass().add("blueprint-crosstab-chip");
                chip.setTooltip(new Tooltip(ref.targetTabName() + " (R" + ref.targetRow()
                        + ", C" + ref.targetCol() + ") : " + ref.address()));
                chip.setOnAction(ev -> {
                    ev.consume();
                    cardHost_.onFocusCrossTabCell(ref.targetTabIndex(), ref.targetCol(), ref.targetRow());
                });
                chips.getChildren().add(chip);
            }
            body.getChildren().add(chips);
        }

        String badgeText = "";
        if (node.cycleError()) {
            badgeText = "CYCLE";
        } else if (node.disconnected()) {
            badgeText = "UNCONNECTED";
        }
        this.lblBadge = new Label(badgeText);
        this.lblBadge.getStyleClass().add("blueprint-error-badge");
        boolean showBadge = !badgeText.isEmpty();
        this.lblBadge.setVisible(showBadge);
        this.lblBadge.setManaged(showBadge);
        if (showBadge) {
            body.getChildren().add(this.lblBadge);
        }

        getChildren().add(body);
        installInteractions();
    }

    void updateLiveState(LadderBlueprintModel.LiveNodeState state, boolean running) {
        boolean active = running && (state != null) && (state.outEnergized()
                || ((node.block() != null) && !node.block().isContact() && state.inEnergized()));
        if (active) {
            if (!getStyleClass().contains("blueprint-card-active")) {
                getStyleClass().add("blueprint-card-active");
            }
        } else {
            getStyleClass().remove("blueprint-card-active");
        }

        if ((node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL)
                && (node.kind() != LadderBlueprintModel.NodeKind.COMMENT)) {
            String valueText = "";
            if ((state != null) && state.hasValue()) {
                valueText = state.formattedValue();
                if ((state.cumulativeText() != null) && !state.cumulativeText().isEmpty()) {
                    valueText = valueText + " [" + state.cumulativeText() + "]";
                }
            }
            if (!Objects.equals(lblValue.getText(), valueText)) {
                lblValue.setText(valueText);
            }
            boolean showVal = !valueText.isEmpty();
            if (lblValue.isVisible() != showVal) {
                lblValue.setVisible(showVal);
                lblValue.setManaged(showVal);
            }
        }
    }

    private Node buildPinCell(
            LadderBlueprintModel.BlueprintNode owner,
            LadderBlueprintModel.BlueprintPin pin,
            boolean leftSide,
            Map<String, PinHandle> pinHandles) {
        if (pin == null) {
            Region empty = new Region();
            empty.setMinWidth(10.0);
            return empty;
        }
        PinHandle handle = createPinHandle(owner, pin);
        pinHandles.put(pin.id(), handle);

        String text;
        if (pin.kind() == LadderBlueprintModel.PinKind.EXEC_IN) {
            text = "IN";
        } else if (pin.kind() == LadderBlueprintModel.PinKind.EXEC_OUT) {
            text = pin.label();
        } else {
            String addr = (pin.address() == null) ? "" : pin.address();
            text = pin.label().isEmpty() ? addr : (pin.label() + ": " + addr);
        }
        Label lbl = new Label(text);
        lbl.getStyleClass().add(
                pin.numericLiteral() ? "blueprint-pin-literal" : "blueprint-pin-label");
        lbl.setTooltip(new Tooltip(text));

        HBox box = new HBox(4.0);
        box.setAlignment(leftSide ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
        if (leftSide) {
            box.getChildren().addAll(handle.hitTarget, lbl);
        } else {
            box.getChildren().addAll(lbl, handle.hitTarget);
        }
        return box;
    }

    private PinHandle createPinHandle(
            LadderBlueprintModel.BlueprintNode owner,
            LadderBlueprintModel.BlueprintPin pin) {
        Circle dot = new Circle(5.2);
        dot.setStrokeWidth(1.6);
        applyPinDefaultStyle(dot, pin);

        StackPane hitTarget = new StackPane(dot);
        hitTarget.setMinSize(16.0, 16.0);
        hitTarget.setPrefSize(16.0, 16.0);
        hitTarget.setCursor(Cursor.CROSSHAIR);

        PinHandle handle = new PinHandle(owner, pin, dot, hitTarget);
        hitTarget.setOnMousePressed(ev -> {
            if (ev.getButton() != MouseButton.PRIMARY) {
                return;
            }
            ev.consume();
            cardHost_.onPinPressed(handle, ev.getSceneX(), ev.getSceneY());
        });
        return handle;
    }

    static void applyPinDefaultStyle(Circle dot, LadderBlueprintModel.BlueprintPin pin) {
        switch (pin.kind()) {
            case EXEC_IN, EXEC_OUT -> {
                dot.setFill(Color.WHITE);
                dot.setStroke(Color.web("#475569"));
            }
            case DATA_OUT -> {
                dot.setFill(Color.web("#10B981"));
                dot.setStroke(Color.web("#047857"));
            }
            case DATA_IN -> {
                if (pin.numericLiteral()) {
                    dot.setFill(Color.web("#F59E0B"));
                    dot.setStroke(Color.web("#B45309"));
                } else {
                    dot.setFill(Color.web("#0EA5E9"));
                    dot.setStroke(Color.web("#0369A1"));
                }
            }
        }
    }

    private void installInteractions() {
        setOnMouseEntered(ev -> cardHost_.onHoverEntered(node.id()));
        setOnMouseExited(ev -> cardHost_.onHoverExited(node.id()));

        header.setOnMousePressed(ev -> {
            if (ev.getButton() != MouseButton.PRIMARY) {
                return;
            }
            ev.consume();
            cardHost_.onSelectNode(node.id(), true);
            if (node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL) {
                if (ev.getClickCount() == 2) {
                    draggingCard_ = false;
                    cardHost_.onDoubleClickNode(node, this, ev.isShortcutDown());
                } else if (ev.getClickCount() == 1) {
                    draggingCard_ = true;
                    dragStartSceneX_ = ev.getSceneX();
                    dragStartSceneY_ = ev.getSceneY();
                    dragOrigX_ = getLayoutX();
                    dragOrigY_ = getLayoutY();
                    header.setCursor(Cursor.CLOSED_HAND);
                    toFront();
                }
            }
        });
        header.setOnMouseDragged(ev -> {
            if (!draggingCard_) {
                return;
            }
            ev.consume();
            double zoom = cardHost_.currentZoom();
            double dx = (ev.getSceneX() - dragStartSceneX_) / zoom;
            double dy = (ev.getSceneY() - dragStartSceneY_) / zoom;
            double snappedX = Math.round((dragOrigX_ + dx) / 8.0) * 8.0;
            double snappedY = Math.round((dragOrigY_ + dy) / 8.0) * 8.0;
            relocate(snappedX, snappedY);
            cardHost_.onCardDragged(node.id());
        });
        header.setOnMouseReleased(ev -> {
            if (!draggingCard_) {
                return;
            }
            ev.consume();
            draggingCard_ = false;
            header.setCursor(Cursor.OPEN_HAND);
            cardHost_.onCardDragReleased(node, getLayoutX(), getLayoutY());
        });

        setOnMousePressed(ev -> {
            if (cardHost_.isDraggingWire()) {
                return;
            }
            if (ev.getButton() == MouseButton.PRIMARY) {
                ev.consume();
                requestFocus();
                cardHost_.onSelectNode(node.id(), true);
                if ((ev.getClickCount() == 2) && (node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL)) {
                    cardHost_.onDoubleClickNode(node, this, ev.isShortcutDown());
                }
            }
        });

        setOnContextMenuRequested(ev -> {
            ev.consume();
            cardHost_.onSelectNode(node.id(), true);
            if (node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL) {
                cardHost_.onShowContextMenu(node, this, ev.getScreenX(), ev.getScreenY());
            }
        });
    }
}
