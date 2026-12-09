package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.TextAlignment;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import javafx.stage.Popup;
import javafx.util.Duration;
import ken.mizoguch.decotofu.I18n;

/**
 * Interactive Unity/Unreal-style Blueprint node graph view and editor backed
 * directly by DecoTofu {@link LadderPane}s and {@link LadderCommand}.
 */
final class LadderBlueprintPane extends BorderPane {

    interface BlueprintHost {
        Ladders getLadders();

        List<LadderPane> getAllLadderPanes();

        int getActiveTabIndex();

        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> getIoMap();

        CopyOnWriteArrayList<ConcurrentHashMap<String, String>> getCommentMap();

        boolean isCycling();

        int getDisplayRadix(int ladderIdx, String address);

        void onSelectTab(int tabIndex);

        void onCreateNewTab();

        void onSelectCell(int tabIndex, int col, int row);

        void onEditCell(int tabIndex, int col, int row, Node anchorNode, String initialTextOverride, boolean selectAll);

        void onInvertCell(int tabIndex, int col, int row);

        void onCycleEdgeCell(int tabIndex, int col, int row);

        void onToggleValue(int tabIndex, int col, int row);

        void onFindUsages(int tabIndex, int col, int row);

        void onJumpToLadderView(int tabIndex, int col, int row);

        void onMutated(LadderPane pane);

        void onStatusFeedback(String message, boolean error);

        void onZoomChanged(double zoom);
    }

    private enum PaletteAction {
        ADD_NEW_RUNG,
        INSERT_SERIES_CONTACT,
        ADD_PARALLEL_BRANCH,
        ADD_CONNECTED_OUTPUT,
        CONNECT_FROM_CONTACT_AUTO
    }

    private final BlueprintHost host_;

    // Top controls & synced tab strip
    private final ToggleButton btnScopeActiveTab_ = new ToggleButton();
    private final ToggleButton btnScopeAllTabs_ = new ToggleButton();
    private final Label lblWires_ = new Label();
    private final ToggleButton btnWiresFocus_ = new ToggleButton();
    private final ToggleButton btnWiresAll_ = new ToggleButton();
    private final ToggleButton btnWiresOff_ = new ToggleButton();
    private final Button btnAddNode_ = new Button();
    private final Button btnAutoLayout_ = new Button();
    private final Button btnFitView_ = new Button();
    private final TextField txtSearch_ = new TextField();
    private final Label lblStats_ = new Label();
    private final HBox tabStrip_ = new HBox(4.0);

    // Viewport & layered world
    private final StackPane viewportPane_ = new StackPane();
    private final Canvas gridCanvas_ = new Canvas();
    private final Pane canvasHost_ = new Pane();
    private final Pane worldPane_ = new Pane();
    private final Group frameLayer_ = new Group();
    private final Group wireLayer_ = new Group();
    private final Group nodeLayer_ = new Group();
    private final Group previewLayer_ = new Group();
    private final Canvas minimapCanvas_ = new Canvas(164.0, 108.0);
    private final Label lblEmptyHint_ = new Label();
    private final Label lblToast_ = new Label();
    private final PauseTransition toastTimer_ = new PauseTransition(Duration.seconds(3.0));

    private final Translate worldTranslate_ = new Translate(0.0, 0.0);
    private final Scale worldScale_ = new Scale(1.0, 1.0, 0.0, 0.0);

    // State
    private LadderTheme theme_ = LadderTheme.LIGHT;
    private LadderBlueprintModel.ScopeMode scopeMode_ = LadderBlueprintModel.ScopeMode.ACTIVE_TAB;
    private LadderBlueprintModel.DataWireDisplayMode dataWireMode_ = LadderBlueprintModel.DataWireDisplayMode.FOCUS;
    private double panX_ = 0.0;
    private double panY_ = 0.0;
    private double zoom_ = 1.0;

    private LadderBlueprintModel.BlueprintGraph currentGraph_;
    private LadderBlueprintModel.LiveSnapshot lastLive_;
    private String selectedNodeId_;
    private String hoveredNodeId_;
    private String selectedEdgeId_;
    private final Set<String> searchMatchedNodeIds_ = new HashSet<>();
    private final List<String> orderedSearchMatches_ = new ArrayList<>();
    private int searchCycleIndex_ = -1;
    private boolean fitPendingOnNextLayout_ = true;

    private final Map<String, NodeCardView> nodeCards_ = new LinkedHashMap<>();
    private final Map<String, PinHandle> pinHandles_ = new HashMap<>();
    private final List<WireView> wireViews_ = new ArrayList<>();

    // Camera pan state
    private boolean panning_ = false;
    private double panAnchorSceneX_ = 0.0;
    private double panAnchorSceneY_ = 0.0;
    private double panStartX_ = 0.0;
    private double panStartY_ = 0.0;

    // Wire drag state
    private boolean draggingWire_ = false;
    private LadderBlueprintModel.BlueprintNode wireDragSourceNode_;
    private LadderBlueprintModel.BlueprintPin wireDragSourcePin_;
    private PinHandle snappedTargetHandle_;
    private final CubicCurve previewCurve_ = new CubicCurve();
    private final Circle snapRing_ = new Circle(8.0);

    // Active popups / context menus
    private ContextMenu activeContextMenu_;
    private Popup palettePopup_;

    private final class PinHandle {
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

    private final class NodeCardView extends VBox {
        final LadderBlueprintModel.BlueprintNode node;
        final HBox header;
        final Label lblTitle;
        final Label lblCoord;
        final Label lblValue;
        final Label lblComment;
        final Label lblScript;
        final Label lblBadge;
        boolean draggingCard = false;
        double dragStartSceneX = 0.0;
        double dragStartSceneY = 0.0;
        double dragOrigX = 0.0;
        double dragOrigY = 0.0;

        NodeCardView(LadderBlueprintModel.BlueprintNode node) {
            this.node = node;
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

            // Header bar (acts as drag handle)
            this.header = new HBox(6.0);
            this.header.setAlignment(Pos.CENTER_LEFT);
            this.header.getStyleClass().addAll("blueprint-card-header", headerKindClass(node.kind()));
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

            // Body: Pin columns
            VBox body = new VBox(3.0);
            body.getStyleClass().add("blueprint-card-body");

            if (node.kind() == LadderBlueprintModel.NodeKind.POWER_RAIL) {
                if (!node.outputPins().isEmpty()) {
                    HBox railRow = new HBox(6.0);
                    railRow.setAlignment(Pos.CENTER_RIGHT);
                    Label railDesc = new Label("EXEC ▶");
                    railDesc.getStyleClass().add("blueprint-pin-label");
                    PinHandle ph = createPinHandle(node, node.outputPins().get(0));
                    pinHandles_.put(node.outputPins().get(0).id(), ph);
                    railRow.getChildren().addAll(railDesc, ph.hitTarget);
                    body.getChildren().add(railRow);
                }
            } else if (node.kind() != LadderBlueprintModel.NodeKind.COMMENT) {
                int rowCount = Math.max(node.inputPins().size(), node.outputPins().size());
                for (int i = 0; i < rowCount; i++) {
                    HBox pinRow = new HBox(6.0);
                    pinRow.setAlignment(Pos.CENTER_LEFT);
                    Node leftNode = buildPinCell(node, (i < node.inputPins().size()) ? node.inputPins().get(i) : null, true);
                    Region spacer = new Region();
                    HBox.setHgrow(spacer, Priority.ALWAYS);
                    Node rightNode = buildPinCell(node, (i < node.outputPins().size()) ? node.outputPins().get(i) : null, false);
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

            this.lblScript = new Label(
                    (node.scriptSnippet() != null) ? ("JS: " + node.scriptSnippet()) : "");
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
                        focusCell(ref.targetTabIndex(), ref.targetCol(), ref.targetRow());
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

        private Node buildPinCell(
                LadderBlueprintModel.BlueprintNode owner,
                LadderBlueprintModel.BlueprintPin pin,
                boolean leftSide) {
            if (pin == null) {
                Region empty = new Region();
                empty.setMinWidth(10.0);
                return empty;
            }
            PinHandle handle = createPinHandle(owner, pin);
            pinHandles_.put(pin.id(), handle);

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

        private void installInteractions() {
            setOnMouseEntered(ev -> {
                hoveredNodeId_ = node.id();
                updateSelectionAndTraceStyles();
            });
            setOnMouseExited(ev -> {
                if (Objects.equals(hoveredNodeId_, node.id())) {
                    hoveredNodeId_ = null;
                    updateSelectionAndTraceStyles();
                }
            });

            // Header drag -> move node & save custom Blueprint position
            header.setOnMousePressed(ev -> {
                if (ev.getButton() != MouseButton.PRIMARY) {
                    return;
                }
                ev.consume();
                selectNode(node.id(), true);
                if (node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL) {
                    if (ev.getClickCount() == 2) {
                        draggingCard = false;
                        if (host_.isCycling() || ev.isShortcutDown()) {
                            host_.onToggleValue(node.tabIndex(), node.col(), node.row());
                        } else {
                            host_.onEditCell(node.tabIndex(), node.col(), node.row(), NodeCardView.this, null, true);
                        }
                    } else if (ev.getClickCount() == 1) {
                        draggingCard = true;
                        dragStartSceneX = ev.getSceneX();
                        dragStartSceneY = ev.getSceneY();
                        dragOrigX = getLayoutX();
                        dragOrigY = getLayoutY();
                        header.setCursor(Cursor.CLOSED_HAND);
                        toFront();
                    }
                }
            });
            header.setOnMouseDragged(ev -> {
                if (!draggingCard) {
                    return;
                }
                ev.consume();
                double dx = (ev.getSceneX() - dragStartSceneX) / zoom_;
                double dy = (ev.getSceneY() - dragStartSceneY) / zoom_;
                double snappedX = Math.round((dragOrigX + dx) / 8.0) * 8.0;
                double snappedY = Math.round((dragOrigY + dy) / 8.0) * 8.0;
                relocate(snappedX, snappedY);
                updateAttachedWireEndpoints(node.id());
                drawMinimap();
            });
            header.setOnMouseReleased(ev -> {
                if (!draggingCard) {
                    return;
                }
                ev.consume();
                draggingCard = false;
                header.setCursor(Cursor.OPEN_HAND);
                persistManualNodePosition(node, getLayoutX(), getLayoutY());
            });

            setOnMousePressed(ev -> {
                if (draggingWire_) {
                    return;
                }
                if (ev.getButton() == MouseButton.PRIMARY) {
                    ev.consume();
                    requestFocus();
                    selectNode(node.id(), true);
                    if ((ev.getClickCount() == 2) && (node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL)) {
                        if (host_.isCycling() || ev.isShortcutDown()) {
                            host_.onToggleValue(node.tabIndex(), node.col(), node.row());
                        } else {
                            host_.onEditCell(node.tabIndex(), node.col(), node.row(), this, null, true);
                        }
                    }
                }
            });

            setOnContextMenuRequested(ev -> {
                ev.consume();
                selectNode(node.id(), true);
                if (node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL) {
                    showNodeContextMenu(node, this, ev.getScreenX(), ev.getScreenY());
                }
            });
        }
    }

    private final class WireView {
        final LadderBlueprintModel.BlueprintEdge edge;
        final CubicCurve hitCurve = new CubicCurve();
        final CubicCurve visibleCurve = new CubicCurve();
        final Polygon arrowHead = new Polygon();
        boolean energized = false;

        WireView(LadderBlueprintModel.BlueprintEdge edge) {
            this.edge = edge;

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
                    selectedEdgeId_ = edge.id();
                    selectedNodeId_ = null;
                    updateSelectionAndTraceStyles();
                }
            });
            hitCurve.setOnContextMenuRequested(ev -> {
                if (edge.kind() == LadderBlueprintModel.WireKind.EXEC) {
                    ev.consume();
                    selectedEdgeId_ = edge.id();
                    updateSelectionAndTraceStyles();
                    showWireContextMenu(edge, hitCurve, ev.getScreenX(), ev.getScreenY());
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
            Point2D p1 = pinWorldCenter(edge.fromPinId());
            Point2D p2 = pinWorldCenter(edge.toPinId());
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
                setCurvePoints(hitCurve, x1, y1, x1 + dx, y1 + arch, x2 - dx, y2 + arch, x2, y2);
                setCurvePoints(visibleCurve, x1, y1, x1 + dx, y1 + arch, x2 - dx, y2 + arch, x2, y2);
            } else {
                double dx = Math.max(46.0, Math.abs(x2 - x1) * 0.45);
                setCurvePoints(hitCurve, x1, y1, x1 + dx, y1, x2 - dx, y2, x2, y2);
                setCurvePoints(visibleCurve, x1, y1, x1 + dx, y1, x2 - dx, y2, x2, y2);
            }

            if (edge.kind() == LadderBlueprintModel.WireKind.EXEC) {
                arrowHead.getPoints().setAll(
                        x2 - 2.0, y2,
                        x2 - 10.0, y2 - 4.5,
                        x2 - 10.0, y2 + 4.5);
            }
        }

        void applyVisualStyle(boolean hovered) {
            boolean dark = (theme_ == LadderTheme.DARK);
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

            if (Objects.equals(selectedEdgeId_, edge.id())) {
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

    LadderBlueprintPane(BlueprintHost host) {
        this.host_ = Objects.requireNonNull(host, "host");
        buildUi();
        installCanvasEvents();
        refreshLocalizedUi();
    }

    private void buildUi() {
        getStyleClass().add("blueprint-root");

        // Scope toggles
        ToggleGroup scopeGroup = new ToggleGroup();
        btnScopeActiveTab_.setToggleGroup(scopeGroup);
        btnScopeAllTabs_.setToggleGroup(scopeGroup);
        btnScopeActiveTab_.setSelected(true);
        btnScopeActiveTab_.setFocusTraversable(false);
        btnScopeAllTabs_.setFocusTraversable(false);
        btnScopeActiveTab_.getStyleClass().add("blueprint-bar-toggle");
        btnScopeAllTabs_.getStyleClass().add("blueprint-bar-toggle");
        btnScopeActiveTab_.setOnAction(e -> setScopeMode(LadderBlueprintModel.ScopeMode.ACTIVE_TAB));
        btnScopeAllTabs_.setOnAction(e -> setScopeMode(LadderBlueprintModel.ScopeMode.ALL_TABS));

        // Data wire mode toggles
        ToggleGroup wireGroup = new ToggleGroup();
        btnWiresFocus_.setToggleGroup(wireGroup);
        btnWiresAll_.setToggleGroup(wireGroup);
        btnWiresOff_.setToggleGroup(wireGroup);
        btnWiresFocus_.setSelected(true);
        btnWiresFocus_.setFocusTraversable(false);
        btnWiresAll_.setFocusTraversable(false);
        btnWiresOff_.setFocusTraversable(false);
        btnWiresFocus_.getStyleClass().add("blueprint-bar-toggle");
        btnWiresAll_.getStyleClass().add("blueprint-bar-toggle");
        btnWiresOff_.getStyleClass().add("blueprint-bar-toggle");
        btnWiresFocus_.setOnAction(e -> setDataWireMode(LadderBlueprintModel.DataWireDisplayMode.FOCUS));
        btnWiresAll_.setOnAction(e -> setDataWireMode(LadderBlueprintModel.DataWireDisplayMode.ALL));
        btnWiresOff_.setOnAction(e -> setDataWireMode(LadderBlueprintModel.DataWireDisplayMode.OFF));

        // Actions & Search
        btnAddNode_.setFocusTraversable(false);
        btnAutoLayout_.setFocusTraversable(false);
        btnFitView_.setFocusTraversable(false);
        btnAddNode_.getStyleClass().add("blueprint-bar-btn");
        btnAutoLayout_.getStyleClass().add("blueprint-bar-btn");
        btnFitView_.getStyleClass().add("blueprint-bar-btn");
        btnAddNode_.setOnAction(e -> showAddNodePalette(
                btnAddNode_,
                PaletteAction.ADD_NEW_RUNG,
                null,
                screenPointBelow(btnAddNode_)));
        btnAutoLayout_.setOnAction(e -> resetManualLayout());
        btnFitView_.setOnAction(e -> fitToView());

        txtSearch_.setPrefColumnCount(15);
        txtSearch_.setFocusTraversable(true);
        txtSearch_.getStyleClass().add("blueprint-search-field");
        txtSearch_.textProperty().addListener((obs, o, n) -> applySearchFilter(n, false));
        txtSearch_.setOnAction(e -> applySearchFilter(txtSearch_.getText(), true));
        txtSearch_.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() == KeyCode.ESCAPE) {
                txtSearch_.clear();
                requestFocus();
                ev.consume();
            }
        });

        lblStats_.getStyleClass().add("blueprint-stats-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox controlBar = new HBox(6.0,
                btnScopeActiveTab_, btnScopeAllTabs_,
                new Separator(javafx.geometry.Orientation.VERTICAL),
                lblWires_, btnWiresFocus_, btnWiresAll_, btnWiresOff_,
                new Separator(javafx.geometry.Orientation.VERTICAL),
                btnAddNode_, btnAutoLayout_, btnFitView_,
                new Separator(javafx.geometry.Orientation.VERTICAL),
                txtSearch_, spacer, lblStats_);
        controlBar.setAlignment(Pos.CENTER_LEFT);
        controlBar.setPadding(new Insets(4.0, 8.0, 4.0, 8.0));
        controlBar.getStyleClass().add("blueprint-toolbar");

        tabStrip_.setAlignment(Pos.CENTER_LEFT);
        tabStrip_.setPadding(new Insets(3.0, 8.0, 3.0, 8.0));
        tabStrip_.getStyleClass().add("blueprint-tab-strip");

        VBox topHeader = new VBox(controlBar, tabStrip_);
        setTop(topHeader);

        // Viewport layering
        viewportPane_.getStyleClass().add("blueprint-viewport");
        Rectangle clipRect = new Rectangle();
        clipRect.widthProperty().bind(viewportPane_.widthProperty());
        clipRect.heightProperty().bind(viewportPane_.heightProperty());
        viewportPane_.setClip(clipRect);

        gridCanvas_.setMouseTransparent(true);
        gridCanvas_.widthProperty().bind(viewportPane_.widthProperty());
        gridCanvas_.heightProperty().bind(viewportPane_.heightProperty());
        gridCanvas_.widthProperty().addListener(o -> drawBackgroundGrid());
        gridCanvas_.heightProperty().addListener(o -> drawBackgroundGrid());

        worldPane_.setManaged(false);
        worldPane_.getTransforms().setAll(worldTranslate_, worldScale_);
        worldPane_.getChildren().addAll(frameLayer_, wireLayer_, nodeLayer_, previewLayer_);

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
        previewLayer_.getChildren().addAll(previewCurve_, snapRing_);

        canvasHost_.setManaged(true);
        canvasHost_.setPickOnBounds(false);
        canvasHost_.getChildren().add(worldPane_);

        lblEmptyHint_.getStyleClass().add("blueprint-empty-hint");
        lblEmptyHint_.setTextAlignment(TextAlignment.CENTER);
        lblEmptyHint_.setMouseTransparent(true);

        minimapCanvas_.getStyleClass().add("blueprint-minimap");
        StackPane.setAlignment(minimapCanvas_, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(minimapCanvas_, new Insets(0.0, 12.0, 12.0, 0.0));

        lblToast_.getStyleClass().add("blueprint-toast");
        lblToast_.setVisible(false);
        lblToast_.setMouseTransparent(true);
        StackPane.setAlignment(lblToast_, Pos.BOTTOM_LEFT);
        StackPane.setMargin(lblToast_, new Insets(0.0, 0.0, 14.0, 14.0));
        toastTimer_.setOnFinished(e -> lblToast_.setVisible(false));

        viewportPane_.getChildren().addAll(gridCanvas_, canvasHost_, lblEmptyHint_, minimapCanvas_, lblToast_);
        setCenter(viewportPane_);
        setFocusTraversable(true);
    }

    private void installCanvasEvents() {
        // Pan background by middle-drag OR primary-drag on empty background
        viewportPane_.addEventHandler(MouseEvent.MOUSE_PRESSED, ev -> {
            if (ev.getTarget() == minimapCanvas_) {
                return;
            }
            if ((ev.getButton() == MouseButton.MIDDLE)
                    || ((ev.getButton() == MouseButton.PRIMARY) && isBackgroundTarget(ev.getTarget()))) {
                requestFocus();
                if (ev.getButton() == MouseButton.PRIMARY) {
                    selectedNodeId_ = null;
                    selectedEdgeId_ = null;
                    updateSelectionAndTraceStyles();
                }
                panning_ = true;
                panAnchorSceneX_ = ev.getSceneX();
                panAnchorSceneY_ = ev.getSceneY();
                panStartX_ = panX_;
                panStartY_ = panY_;
                viewportPane_.setCursor(Cursor.MOVE);
                ev.consume();
            }
        });
        viewportPane_.addEventHandler(MouseEvent.MOUSE_DRAGGED, ev -> {
            if (draggingWire_) {
                updateWireDrag(ev.getSceneX(), ev.getSceneY());
                ev.consume();
                return;
            }
            if (panning_) {
                panX_ = panStartX_ + (ev.getSceneX() - panAnchorSceneX_);
                panY_ = panStartY_ + (ev.getSceneY() - panAnchorSceneY_);
                applyWorldTransform();
                ev.consume();
            }
        });
        viewportPane_.addEventHandler(MouseEvent.MOUSE_RELEASED, ev -> {
            if (draggingWire_) {
                finishWireDrag(ev.getSceneX(), ev.getSceneY());
                ev.consume();
                return;
            }
            if (panning_) {
                panning_ = false;
                viewportPane_.setCursor(Cursor.DEFAULT);
                ev.consume();
            }
        });

        viewportPane_.setOnContextMenuRequested(ev -> {
            if (isBackgroundTarget(ev.getTarget())) {
                ev.consume();
                showCanvasContextMenu(ev.getScreenX(), ev.getScreenY());
            }
        });

        // Smooth cursor-anchored zoom (plain wheel or Ctrl+wheel)
        viewportPane_.addEventFilter(ScrollEvent.SCROLL, ev -> {
            if (Math.abs(ev.getDeltaY()) < 1e-3) {
                return;
            }
            ev.consume();
            double factor = (ev.getDeltaY() > 0) ? 1.1 : (1.0 / 1.1);
            Point2D vp = viewportPane_.sceneToLocal(ev.getSceneX(), ev.getSceneY());
            setZoomAroundPoint(zoom_ * factor, vp.getX(), vp.getY());
            host_.onZoomChanged(zoom_);
        });

        // Minimap click/drag pans camera smoothly
        minimapCanvas_.setOnMousePressed(ev -> {
            panToMinimapPoint(ev.getX(), ev.getY());
            ev.consume();
        });
        minimapCanvas_.setOnMouseDragged(ev -> {
            panToMinimapPoint(ev.getX(), ev.getY());
            ev.consume();
        });

        // Canvas keyboard shortcuts (Delete, Enter/F2, Space, Escape)
        addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
            if ((txtSearch_ != null) && txtSearch_.isFocused()) {
                return;
            }
            if ((ev.getCode() == KeyCode.DELETE) && !ev.isShiftDown() && !ev.isShortcutDown()) {
                if (selectedNodeId_ != null) {
                    LadderBlueprintModel.BlueprintNode node = findNode(selectedNodeId_);
                    if ((node != null) && (node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL)) {
                        ev.consume();
                        executeDeleteNode(node, false);
                        return;
                    }
                } else if (selectedEdgeId_ != null) {
                    LadderBlueprintModel.BlueprintEdge edge = findEdge(selectedEdgeId_);
                    if ((edge != null) && (edge.kind() == LadderBlueprintModel.WireKind.EXEC)) {
                        ev.consume();
                        executeDisconnectEdge(edge);
                        return;
                    }
                }
            }
            if (((ev.getCode() == KeyCode.ENTER) || (ev.getCode() == KeyCode.F2))
                    && !ev.isShortcutDown() && !ev.isShiftDown() && !ev.isAltDown()) {
                LadderBlueprintModel.BlueprintNode node = findNode(selectedNodeId_);
                if ((node != null) && (node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL)) {
                    ev.consume();
                    host_.onEditCell(node.tabIndex(), node.col(), node.row(), nodeCards_.get(node.id()), null, true);
                    return;
                }
            }
            if ((ev.getCode() == KeyCode.SPACE) && !ev.isShortcutDown() && !ev.isAltDown()) {
                ev.consume();
                Bounds vb = viewportPane_.localToScreen(viewportPane_.getBoundsInLocal());
                double sx = (vb != null) ? (vb.getMinX() + vb.getWidth() * 0.4) : 200.0;
                double sy = (vb != null) ? (vb.getMinY() + vb.getHeight() * 0.3) : 200.0;
                showAddNodePalette(viewportPane_, PaletteAction.ADD_NEW_RUNG, null, new Point2D(sx, sy));
                return;
            }
            if (ev.getCode() == KeyCode.ESCAPE) {
                if (draggingWire_) {
                    cancelWireDrag();
                    ev.consume();
                } else if ((selectedNodeId_ != null) || (selectedEdgeId_ != null)) {
                    selectedNodeId_ = null;
                    selectedEdgeId_ = null;
                    updateSelectionAndTraceStyles();
                    ev.consume();
                }
            }
        });
    }

    private boolean isBackgroundTarget(Object target) {
        return (target == viewportPane_) || (target == canvasHost_) || (target == worldPane_)
                || (target == gridCanvas_) || (target == lblEmptyHint_);
    }

    void setScopeMode(LadderBlueprintModel.ScopeMode mode) {
        LadderBlueprintModel.ScopeMode next = (mode != null) ? mode : LadderBlueprintModel.ScopeMode.ACTIVE_TAB;
        if (scopeMode_ != next) {
            scopeMode_ = next;
            btnScopeActiveTab_.setSelected(scopeMode_ == LadderBlueprintModel.ScopeMode.ACTIVE_TAB);
            btnScopeAllTabs_.setSelected(scopeMode_ == LadderBlueprintModel.ScopeMode.ALL_TABS);
            fitPendingOnNextLayout_ = true;
            rebuildGraph(true);
        }
    }

    void setDataWireMode(LadderBlueprintModel.DataWireDisplayMode mode) {
        LadderBlueprintModel.DataWireDisplayMode next = (mode != null)
                ? mode
                : LadderBlueprintModel.DataWireDisplayMode.FOCUS;
        if (dataWireMode_ != next) {
            dataWireMode_ = next;
            btnWiresFocus_.setSelected(dataWireMode_ == LadderBlueprintModel.DataWireDisplayMode.FOCUS);
            btnWiresAll_.setSelected(dataWireMode_ == LadderBlueprintModel.DataWireDisplayMode.ALL);
            btnWiresOff_.setSelected(dataWireMode_ == LadderBlueprintModel.DataWireDisplayMode.OFF);
            updateSelectionAndTraceStyles();
        }
    }

    LadderBlueprintModel.ScopeMode getScopeMode() {
        return scopeMode_;
    }

    LadderBlueprintModel.DataWireDisplayMode getDataWireMode() {
        return dataWireMode_;
    }

    LadderBlueprintModel.BlueprintGraph getCurrentGraph() {
        return currentGraph_;
    }

    double getZoom() {
        return zoom_;
    }

    void setZoom(double zoom) {
        double vw = viewportPane_.getWidth();
        double vh = viewportPane_.getHeight();
        double cx = (vw > 0.0) ? (vw * 0.5) : 320.0;
        double cy = (vh > 0.0) ? (vh * 0.5) : 240.0;
        setZoomAroundPoint(zoom, cx, cy);
    }

    private void setZoomAroundPoint(double targetZoom, double viewportX, double viewportY) {
        double clamped = Math.max(0.35, Math.min(2.2, targetZoom));
        double worldX = (viewportX - panX_) / zoom_;
        double worldY = (viewportY - panY_) / zoom_;
        zoom_ = clamped;
        panX_ = viewportX - (worldX * zoom_);
        panY_ = viewportY - (worldY * zoom_);
        applyWorldTransform();
    }

    void fitToView() {
        if ((currentGraph_ == null) || currentGraph_.nodes().isEmpty()) {
            panX_ = 0.0;
            panY_ = 0.0;
            zoom_ = 1.0;
            applyWorldTransform();
            return;
        }
        double vw = viewportPane_.getWidth();
        double vh = viewportPane_.getHeight();
        if ((vw <= 40.0) || (vh <= 40.0)) {
            fitPendingOnNextLayout_ = true;
            Platform.runLater(this::fitToView);
            return;
        }
        double[] bounds = computeWorldBounds();
        double contentW = Math.max(200.0, bounds[2] - bounds[0]);
        double contentH = Math.max(150.0, bounds[3] - bounds[1]);
        double scaleX = (vw - 64.0) / contentW;
        double scaleY = (vh - 64.0) / contentH;
        double fittedZoom = Math.max(0.4, Math.min(1.15, Math.min(scaleX, scaleY)));
        zoom_ = fittedZoom;
        double cx = (bounds[0] + bounds[2]) * 0.5;
        double cy = (bounds[1] + bounds[3]) * 0.5;
        panX_ = (vw * 0.5) - (cx * zoom_);
        panY_ = (vh * 0.5) - (cy * zoom_);
        applyWorldTransform();
        host_.onZoomChanged(zoom_);
    }

    void applyTheme(LadderTheme theme) {
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;
        drawBackgroundGrid();
        for (WireView wv : wireViews_) {
            wv.applyVisualStyle(false);
        }
        drawMinimap();
    }

    void refreshLocalizedUi() {
        btnScopeActiveTab_.setText(I18n.get("blueprint.scope.activeTab"));
        btnScopeAllTabs_.setText(I18n.get("blueprint.scope.allTabs"));
        lblWires_.setText(I18n.get("blueprint.wires.label"));
        btnWiresFocus_.setText(I18n.get("blueprint.wires.focus"));
        btnWiresAll_.setText(I18n.get("blueprint.wires.all"));
        btnWiresOff_.setText(I18n.get("blueprint.wires.off"));
        btnAddNode_.setText(I18n.get("blueprint.action.addNode"));
        btnAutoLayout_.setText(I18n.get("blueprint.action.autoLayout"));
        btnFitView_.setText(I18n.get("blueprint.action.fitView"));
        txtSearch_.setPromptText(I18n.get("blueprint.search.prompt"));
        lblEmptyHint_.setText(I18n.get("blueprint.emptyHint"));
        rebuildGraph(true);
    }

    void focusCell(int tabIndex, int col, int row) {
        fitPendingOnNextLayout_ = false;
        if ((tabIndex >= 0) && (scopeMode_ == LadderBlueprintModel.ScopeMode.ACTIVE_TAB)
                && (tabIndex != host_.getActiveTabIndex())) {
            host_.onSelectTab(tabIndex);
        }
        rebuildGraph(false);
        String candidateId = LadderBlueprintModel.cellNodeId(tabIndex, col, row);
        BlueprintNodeLookupResult found = lookupOrFallback(candidateId, tabIndex, row);
        if (found.node != null) {
            selectNode(found.node.id(), false);
            centerOnNode(found.node);
        }
    }

    void selectCellWithoutMove(int tabIndex, int col, int row) {
        if (currentGraph_ == null) {
            return;
        }
        BlueprintNodeLookupResult found = lookupOrFallback(
                LadderBlueprintModel.cellNodeId(tabIndex, col, row), tabIndex, row);
        if (found.node != null) {
            selectNode(found.node.id(), false);
        }
    }

    private record BlueprintNodeLookupResult(LadderBlueprintModel.BlueprintNode node) {
    }

    private BlueprintNodeLookupResult lookupOrFallback(String exactId, int tabIdx, int row) {
        if (currentGraph_ == null) {
            return new BlueprintNodeLookupResult(null);
        }
        LadderBlueprintModel.BlueprintNode direct = currentGraph_.nodesById().get(exactId);
        if (direct != null) {
            return new BlueprintNodeLookupResult(direct);
        }
        for (LadderBlueprintModel.BlueprintNode n : currentGraph_.nodes()) {
            if ((n.tabIndex() == tabIdx) && (n.row() == row)
                    && (n.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL)) {
                return new BlueprintNodeLookupResult(n);
            }
        }
        return new BlueprintNodeLookupResult(null);
    }

    void rebuildGraph(boolean preserveSelection) {
        List<LadderPane> panes = host_.getAllLadderPanes();
        List<Ladder> ladders = new ArrayList<>(panes.size());
        for (LadderPane p : panes) {
            ladders.add(p.getLadder());
        }
        int activeTab = host_.getActiveTabIndex();
        rebuildTabStrip(panes, activeTab);

        if (!preserveSelection) {
            selectedNodeId_ = null;
            selectedEdgeId_ = null;
        }
        currentGraph_ = LadderBlueprintModel.buildGraph(ladders, activeTab, scopeMode_, host_.getCommentMap());

        // Clear visual layers
        frameLayer_.getChildren().clear();
        wireLayer_.getChildren().clear();
        nodeLayer_.getChildren().clear();
        nodeCards_.clear();
        pinHandles_.clear();
        wireViews_.clear();

        // Layer 0: Tab frames (ALL_TABS mode)
        for (LadderBlueprintModel.TabFrame tf : currentGraph_.tabFrames()) {
            VBox frameBox = new VBox();
            frameBox.setLayoutX(tf.x());
            frameBox.setLayoutY(tf.y());
            frameBox.setPrefSize(tf.width(), tf.height());
            frameBox.setMinSize(tf.width(), tf.height());
            frameBox.getStyleClass().add("blueprint-tab-frame");
            Label title = new Label(tf.tabName());
            title.getStyleClass().add("blueprint-tab-frame-title");
            title.setOnMouseClicked(ev -> {
                if (ev.getClickCount() == 2) {
                    host_.onSelectTab(tf.tabIndex());
                    setScopeMode(LadderBlueprintModel.ScopeMode.ACTIVE_TAB);
                }
            });
            frameBox.getChildren().add(title);
            frameLayer_.getChildren().add(frameBox);
        }

        // Layer 2 first (creates pinHandles_ needed to compute wire endpoints)
        for (LadderBlueprintModel.BlueprintNode node : currentGraph_.nodes()) {
            NodeCardView card = new NodeCardView(node);
            nodeCards_.put(node.id(), card);
            nodeLayer_.getChildren().add(card);
        }

        // Layer 1: Wires
        for (LadderBlueprintModel.BlueprintEdge edge : currentGraph_.edges()) {
            WireView wv = new WireView(edge);
            wireViews_.add(wv);
            wv.addTo(wireLayer_);
        }

        // Force layout pass once so pin coordinates exist for Bezier endpoint calculation,
        // then refresh once more after CSS/font metrics settle on the FX pulse.
        worldPane_.applyCss();
        worldPane_.layout();
        for (WireView wv : wireViews_) {
            wv.updateEndpoints();
        }
        final LadderBlueprintModel.BlueprintGraph rebuiltGraph = currentGraph_;
        Platform.runLater(() -> {
            if (currentGraph_ == rebuiltGraph) {
                worldPane_.applyCss();
                worldPane_.layout();
                for (WireView wv : wireViews_) {
                    wv.updateEndpoints();
                }
                drawMinimap();
            }
        });

        if ((selectedNodeId_ != null) && !currentGraph_.nodesById().containsKey(selectedNodeId_)) {
            selectedNodeId_ = null;
        }
        if ((hoveredNodeId_ != null) && !currentGraph_.nodesById().containsKey(hoveredNodeId_)) {
            hoveredNodeId_ = null;
        }

        boolean empty = currentGraph_.nodes().isEmpty();
        lblEmptyHint_.setVisible(empty);
        updateStatsLabel();
        applySearchFilter(txtSearch_.getText(), false);
        refreshLiveValues(host_.getIoMap(), host_.isCycling());
        updateSelectionAndTraceStyles();

        if (fitPendingOnNextLayout_) {
            fitPendingOnNextLayout_ = false;
            Platform.runLater(this::fitToView);
        } else {
            drawBackgroundGrid();
            drawMinimap();
        }
    }

    /**
     * Fast in-place 20Hz live refresh: mutates only text & energized CSS classes/strokes
     * with zero scene-graph node recreation.
     */
    void refreshLiveValues(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, boolean running) {
        if (currentGraph_ == null) {
            return;
        }
        LadderBlueprintModel.LiveSnapshot snapshot = LadderBlueprintModel.evaluateLive(
                currentGraph_, ioMap, running, host_::getDisplayRadix);
        lastLive_ = snapshot;

        for (NodeCardView card : nodeCards_.values()) {
            LadderBlueprintModel.LiveNodeState state = snapshot.nodeStates().get(card.node.id());
            boolean active = running && (state != null) && (state.outEnergized()
                    || ((card.node.block() != null) && !card.node.block().isContact() && state.inEnergized()));
            if (active) {
                if (!card.getStyleClass().contains("blueprint-card-active")) {
                    card.getStyleClass().add("blueprint-card-active");
                }
            } else {
                card.getStyleClass().remove("blueprint-card-active");
            }

            if ((card.node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL)
                    && (card.node.kind() != LadderBlueprintModel.NodeKind.COMMENT)) {
                String valueText = "";
                if ((state != null) && state.hasValue()) {
                    valueText = state.formattedValue();
                    if ((state.cumulativeText() != null) && !state.cumulativeText().isEmpty()) {
                        valueText = valueText + " [" + state.cumulativeText() + "]";
                    }
                }
                if (!Objects.equals(card.lblValue.getText(), valueText)) {
                    card.lblValue.setText(valueText);
                }
                boolean showVal = !valueText.isEmpty();
                if (card.lblValue.isVisible() != showVal) {
                    card.lblValue.setVisible(showVal);
                    card.lblValue.setManaged(showVal);
                }
            }
        }

        for (WireView wv : wireViews_) {
            boolean on = snapshot.energizedEdgeIds().contains(wv.edge.id());
            if (wv.energized != on) {
                wv.energized = on;
                wv.applyVisualStyle(false);
            }
        }
        drawMinimap();
    }

    private void rebuildTabStrip(List<LadderPane> panes, int activeTab) {
        tabStrip_.getChildren().clear();
        boolean visible = (scopeMode_ == LadderBlueprintModel.ScopeMode.ACTIVE_TAB);
        tabStrip_.setVisible(visible);
        tabStrip_.setManaged(visible);
        if (!visible) {
            return;
        }
        for (int i = 0; i < panes.size(); i++) {
            final int tabIdx = i;
            LadderPane pane = panes.get(i);
            String title = pane.getLadder().getName() + (pane.isChanged() ? " *" : "");
            Button tabBtn = new Button(title);
            tabBtn.setFocusTraversable(false);
            tabBtn.getStyleClass().add("blueprint-tab-btn");
            if (i == activeTab) {
                tabBtn.getStyleClass().add("blueprint-tab-btn-active");
            }
            tabBtn.setOnAction(ev -> {
                if (tabIdx != host_.getActiveTabIndex()) {
                    host_.onSelectTab(tabIdx);
                }
            });
            tabStrip_.getChildren().add(tabBtn);
        }
        Button addTabBtn = new Button("+");
        addTabBtn.setFocusTraversable(false);
        addTabBtn.getStyleClass().add("blueprint-tab-btn");
        addTabBtn.setTooltip(new Tooltip(I18n.get("menu.tab.new")));
        addTabBtn.setOnAction(ev -> host_.onCreateNewTab());
        tabStrip_.getChildren().add(addTabBtn);
    }

    private void updateStatsLabel() {
        if (currentGraph_ == null) {
            lblStats_.setText("");
            return;
        }
        int blocks = 0;
        int errors = 0;
        for (LadderBlueprintModel.BlueprintNode n : currentGraph_.nodes()) {
            if (n.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL) {
                blocks++;
                if (n.disconnected() || n.cycleError()) {
                    errors++;
                }
            }
        }
        lblStats_.setText(I18n.get("blueprint.stats", blocks, currentGraph_.edges().size(), errors));
    }

    private void applySearchFilter(String query, boolean advanceCycle) {
        searchMatchedNodeIds_.clear();
        orderedSearchMatches_.clear();
        String trimmed = (query == null) ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (!trimmed.isEmpty() && (currentGraph_ != null)) {
            for (LadderBlueprintModel.BlueprintNode n : currentGraph_.nodes()) {
                if (n.kind() == LadderBlueprintModel.NodeKind.POWER_RAIL) {
                    continue;
                }
                if (matchesNodeQuery(n, trimmed)) {
                    searchMatchedNodeIds_.add(n.id());
                    orderedSearchMatches_.add(n.id());
                }
            }
        }
        if (advanceCycle && !orderedSearchMatches_.isEmpty()) {
            searchCycleIndex_ = (searchCycleIndex_ + 1) % orderedSearchMatches_.size();
            String matchId = orderedSearchMatches_.get(searchCycleIndex_);
            LadderBlueprintModel.BlueprintNode node = findNode(matchId);
            if (node != null) {
                selectNode(matchId, true);
                centerOnNode(node);
            }
        } else {
            searchCycleIndex_ = -1;
        }
        updateSelectionAndTraceStyles();
    }

    private static boolean matchesNodeQuery(LadderBlueprintModel.BlueprintNode n, String q) {
        if (n.title().toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        if (n.address().toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        if (n.comment().toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        for (LadderBlueprintModel.BlueprintPin pin : n.inputPins()) {
            if ((pin.address() != null) && pin.address().toLowerCase(Locale.ROOT).contains(q)) {
                return true;
            }
        }
        return false;
    }

    private void selectNode(String nodeId, boolean notifyHost) {
        selectedEdgeId_ = null;
        selectedNodeId_ = nodeId;
        updateSelectionAndTraceStyles();
        if (notifyHost && (nodeId != null)) {
            LadderBlueprintModel.BlueprintNode node = findNode(nodeId);
            if ((node != null) && (node.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL)) {
                host_.onSelectCell(node.tabIndex(), node.col(), node.row());
            }
        }
    }

    private void updateSelectionAndTraceStyles() {
        String focusNodeId = (selectedNodeId_ != null) ? selectedNodeId_ : hoveredNodeId_;
        LadderBlueprintModel.TraceResult trace = (focusNodeId != null)
                ? LadderBlueprintModel.collectTraceChain(currentGraph_, focusNodeId)
                : new LadderBlueprintModel.TraceResult(Set.of(), Set.of());
        boolean hasFocus = (focusNodeId != null) && !trace.nodeIds().isEmpty();

        for (NodeCardView card : nodeCards_.values()) {
            String id = card.node.id();
            boolean selected = Objects.equals(selectedNodeId_, id);
            boolean matched = searchMatchedNodeIds_.contains(id);

            if (selected) {
                if (!card.getStyleClass().contains("blueprint-card-selected")) {
                    card.getStyleClass().add("blueprint-card-selected");
                }
            } else {
                card.getStyleClass().remove("blueprint-card-selected");
            }
            if (matched) {
                if (!card.getStyleClass().contains("blueprint-card-matched")) {
                    card.getStyleClass().add("blueprint-card-matched");
                }
            } else {
                card.getStyleClass().remove("blueprint-card-matched");
            }

            if (hasFocus && (dataWireMode_ == LadderBlueprintModel.DataWireDisplayMode.FOCUS)
                    && !trace.nodeIds().contains(id) && !matched) {
                card.setOpacity(0.42);
            } else {
                card.setOpacity(1.0);
            }
        }

        for (WireView wv : wireViews_) {
            LadderBlueprintModel.WireKind kind = wv.edge.kind();
            boolean isExec = (kind == LadderBlueprintModel.WireKind.EXEC);
            boolean inTrace = trace.edgeIds().contains(wv.edge.id());
            boolean show;
            double opacity = 1.0;

            if (isExec) {
                show = true;
                if (hasFocus && (dataWireMode_ == LadderBlueprintModel.DataWireDisplayMode.FOCUS) && !inTrace) {
                    opacity = 0.28;
                }
            } else {
                show = switch (dataWireMode_) {
                    case OFF -> false;
                    case ALL -> true;
                    case FOCUS -> hasFocus && inTrace;
                };
                if ((dataWireMode_ == LadderBlueprintModel.DataWireDisplayMode.ALL) && hasFocus && !inTrace) {
                    opacity = 0.25;
                }
            }

            wv.visibleCurve.setVisible(show);
            wv.hitCurve.setVisible(show);
            wv.visibleCurve.setOpacity(opacity);
            if (isExec) {
                wv.arrowHead.setVisible(show);
                wv.arrowHead.setOpacity(opacity);
            }
            wv.applyVisualStyle(false);
        }
        drawMinimap();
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
            if (host_.isCycling()) {
                showToast(I18n.get("blueprint.error.cyclingReadOnly"), true);
                return;
            }
            startWireDrag(handle, ev.getSceneX(), ev.getSceneY());
        });
        return handle;
    }

    private static void applyPinDefaultStyle(Circle dot, LadderBlueprintModel.BlueprintPin pin) {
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

    private void startWireDrag(PinHandle source, double sceneX, double sceneY) {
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

        for (PinHandle candidate : pinHandles_.values()) {
            if (isCompatiblePinDrop(wireDragSourceNode_, wireDragSourcePin_, candidate.node, candidate.pin)) {
                candidate.dot.setRadius(6.8);
                candidate.dot.setStroke(Color.web("#FACC15"));
            } else if (candidate != source) {
                candidate.dot.setOpacity(0.35);
            }
        }
        updateWireDrag(sceneX, sceneY);
    }

    private void updateWireDrag(double sceneX, double sceneY) {
        Point2D startWorld = pinWorldCenter(wireDragSourcePin_.id());
        Point2D cursorWorld = worldPane_.sceneToLocal(sceneX, sceneY);
        if ((startWorld == null) || (cursorWorld == null)) {
            return;
        }
        PinHandle nearest = findNearestCompatiblePin(cursorWorld);
        snappedTargetHandle_ = nearest;
        Point2D endWorld = (nearest != null) ? pinWorldCenter(nearest.pin.id()) : cursorWorld;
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
        setCurvePoints(previewCurve_, x1, y1, c1x, y1, c2x, y2, x2, y2);
    }

    private PinHandle findNearestCompatiblePin(Point2D cursorWorld) {
        PinHandle best = null;
        double bestDistSq = 26.0 * 26.0;
        for (PinHandle candidate : pinHandles_.values()) {
            if (!isCompatiblePinDrop(wireDragSourceNode_, wireDragSourcePin_, candidate.node, candidate.pin)) {
                continue;
            }
            Point2D pos = pinWorldCenter(candidate.pin.id());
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

    private void finishWireDrag(double sceneX, double sceneY) {
        LadderBlueprintModel.BlueprintNode srcNode = wireDragSourceNode_;
        LadderBlueprintModel.BlueprintPin srcPin = wireDragSourcePin_;
        PinHandle target = snappedTargetHandle_;
        cancelWireDrag();

        if ((srcNode == null) || (srcPin == null)) {
            return;
        }
        if (target != null) {
            handlePinConnection(srcNode, srcPin, target.node, target.pin);
            return;
        }

        // Dropping an EXEC_OUT wire onto empty space opens a filtered Node Creation Palette
        if ((srcPin.kind() == LadderBlueprintModel.PinKind.EXEC_OUT)
                && (srcNode.block() != null) && srcNode.block().isContact()) {
            showAddNodePalette(
                    viewportPane_,
                    PaletteAction.CONNECT_FROM_CONTACT_AUTO,
                    srcNode,
                    new Point2D(sceneX + 6.0, sceneY + 6.0));
        }
    }

    private void cancelWireDrag() {
        draggingWire_ = false;
        wireDragSourceNode_ = null;
        wireDragSourcePin_ = null;
        snappedTargetHandle_ = null;
        previewCurve_.setVisible(false);
        snapRing_.setVisible(false);
        for (PinHandle ph : pinHandles_.values()) {
            ph.dot.setRadius(5.2);
            ph.dot.setOpacity(1.0);
            applyPinDefaultStyle(ph.dot, ph.pin);
        }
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
            return !LadderBlueprintEditor.wouldCreateExecCycle(currentGraph_, outNode.id(), inNode.id());
        }
        return LadderBlueprintEditor.isCompatibleDataConnection(aPin, bPin, aNode, bNode);
    }

    private void handlePinConnection(
            LadderBlueprintModel.BlueprintNode aNode,
            LadderBlueprintModel.BlueprintPin aPin,
            LadderBlueprintModel.BlueprintNode bNode,
            LadderBlueprintModel.BlueprintPin bPin) {
        Ladders ladders = host_.getLadders();
        List<LadderPane> panes = host_.getAllLadderPanes();
        if ((ladders == null) || panes.isEmpty()) {
            return;
        }

        if ((aPin.kind() == LadderBlueprintModel.PinKind.EXEC_OUT)
                || (aPin.kind() == LadderBlueprintModel.PinKind.EXEC_IN)) {
            LadderBlueprintModel.BlueprintNode outNode = (aPin.kind() == LadderBlueprintModel.PinKind.EXEC_OUT)
                    ? aNode : bNode;
            LadderBlueprintModel.BlueprintNode inNode = (aPin.kind() == LadderBlueprintModel.PinKind.EXEC_IN)
                    ? aNode : bNode;
            if ((outNode.tabIndex() < 0) || (outNode.tabIndex() >= panes.size())) {
                return;
            }
            LadderPane pane = panes.get(outNode.tabIndex());
            Ladder ladder = pane.getLadder();
            LadderGrid sourceGrid = (outNode.kind() == LadderBlueprintModel.NodeKind.POWER_RAIL)
                    ? null
                    : ladder.findGrid(outNode.col(), outNode.row());
            LadderGrid targetGrid = ladder.findGrid(inNode.col(), inNode.row());
            applyEditorResult(pane, inNode.tabIndex(), LadderBlueprintEditor.connectExecWire(
                    ladders, pane, currentGraph_, sourceGrid, targetGrid), false);
            return;
        }

        // Data pin connection (address propagation across same tab or cross-tab global address)
        boolean aOut = (aPin.kind() == LadderBlueprintModel.PinKind.DATA_OUT);
        LadderBlueprintModel.BlueprintNode srcNode = aOut ? aNode : bNode;
        LadderBlueprintModel.BlueprintPin srcPin = aOut ? aPin : bPin;
        LadderBlueprintModel.BlueprintNode dstNode = aOut ? bNode : aNode;
        LadderBlueprintModel.BlueprintPin dstPin = aOut ? bPin : aPin;
        if ((dstNode.tabIndex() < 0) || (dstNode.tabIndex() >= panes.size())) {
            return;
        }
        LadderPane targetPane = panes.get(dstNode.tabIndex());
        LadderGrid targetGrid = targetPane.getLadder().findGrid(dstNode.col(), dstNode.row());
        applyEditorResult(targetPane, dstNode.tabIndex(), LadderBlueprintEditor.connectDataPin(
                ladders, targetPane, srcPin.address(), srcNode.ladderIdx(), targetGrid, dstPin.operandSlot()), false);
    }

    private void executeDeleteNode(LadderBlueprintModel.BlueprintNode node, boolean preserveWire) {
        List<LadderPane> panes = host_.getAllLadderPanes();
        if ((node == null) || (node.tabIndex() < 0) || (node.tabIndex() >= panes.size())) {
            return;
        }
        LadderPane pane = panes.get(node.tabIndex());
        LadderGrid grid = pane.getLadder().findGrid(node.col(), node.row());
        LadderBlueprintEditor.ActionResult res = LadderBlueprintEditor.deleteNode(
                host_.getLadders(), pane, grid, preserveWire);
        if (res.changed()) {
            selectedNodeId_ = null;
            host_.onMutated(pane);
            rebuildGraph(false);
        } else if (res.messageKey() != null) {
            showToast(I18n.get(res.messageKey(), res.messageArgs()), true);
        }
    }

    private void executeDisconnectEdge(LadderBlueprintModel.BlueprintEdge edge) {
        if ((edge == null) || (edge.kind() != LadderBlueprintModel.WireKind.EXEC)) {
            return;
        }
        LadderBlueprintModel.BlueprintNode srcNode = findNode(edge.fromNodeId());
        LadderBlueprintModel.BlueprintNode dstNode = findNode(edge.toNodeId());
        List<LadderPane> panes = host_.getAllLadderPanes();
        if ((srcNode == null) || (dstNode == null)
                || (dstNode.tabIndex() < 0) || (dstNode.tabIndex() >= panes.size())) {
            return;
        }
        LadderPane pane = panes.get(dstNode.tabIndex());
        Ladder ladder = pane.getLadder();
        LadderGrid srcGrid = (srcNode.kind() == LadderBlueprintModel.NodeKind.POWER_RAIL)
                ? null
                : ladder.findGrid(srcNode.col(), srcNode.row());
        LadderGrid dstGrid = ladder.findGrid(dstNode.col(), dstNode.row());
        selectedEdgeId_ = null;
        applyEditorResult(pane, dstNode.tabIndex(),
                LadderBlueprintEditor.disconnectExecWire(host_.getLadders(), pane, srcGrid, dstGrid), false);
    }

    private void applyEditorResult(
            LadderPane pane,
            int tabIdx,
            LadderBlueprintEditor.ActionResult res,
            boolean openEditAfter) {
        if (res == null) {
            return;
        }
        if (res.messageKey() != null) {
            showToast(I18n.get(res.messageKey(), res.messageArgs()), true);
        }
        if (!res.changed()) {
            return;
        }
        host_.onMutated(pane);
        rebuildGraph(false);
        if ((res.targetCol() > 0) && (res.targetRow() > 0)) {
            String newId = LadderBlueprintModel.cellNodeId(tabIdx, res.targetCol(), res.targetRow());
            selectNode(newId, true);
            LadderBlueprintModel.BlueprintNode newNode = findNode(newId);
            if (newNode != null) {
                centerOnNode(newNode);
                if (openEditAfter) {
                    Node card = nodeCards_.get(newId);
                    Platform.runLater(() -> host_.onEditCell(tabIdx, res.targetCol(), res.targetRow(), card, null, true));
                }
            }
        }
    }

    private void showAddNodePalette(
            Node ownerNode,
            PaletteAction action,
            LadderBlueprintModel.BlueprintNode sourceNode,
            Point2D screenPos) {
        if (host_.isCycling()) {
            showToast(I18n.get("blueprint.error.cyclingReadOnly"), true);
            return;
        }
        if (palettePopup_ != null) {
            palettePopup_.hide();
        }
        Popup popup = new Popup();
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);

        boolean contactsOnly = (action == PaletteAction.INSERT_SERIES_CONTACT)
                || (action == PaletteAction.ADD_PARALLEL_BRANCH);
        boolean outputsOnly = (action == PaletteAction.ADD_CONNECTED_OUTPUT);
        boolean fromContact = (action == PaletteAction.CONNECT_FROM_CONTACT_AUTO);

        List<LadderCommandCatalog.CommandSpec> available = new ArrayList<>();
        for (LadderCommandCatalog.CommandSpec spec : LadderCommandCatalog.entries()) {
            if (contactsOnly && !spec.block().isContact()) {
                continue;
            }
            if (outputsOnly && (spec.block().isContact() || (spec.block() == LadderBlock.BLOCK_COMMENT))) {
                continue;
            }
            if (fromContact && (spec.block() == LadderBlock.BLOCK_COMMENT)) {
                continue;
            }
            available.add(spec);
        }

        VBox box = new VBox(6.0);
        box.setPadding(new Insets(8.0));
        box.setPrefWidth(290.0);
        box.getStyleClass().add("blueprint-palette");

        Label title = new Label(I18n.get("blueprint.palette.title"));
        title.getStyleClass().add("blueprint-palette-title");

        TextField filterField = new TextField();
        filterField.setPromptText(I18n.get("blueprint.palette.prompt"));
        filterField.getStyleClass().add("blueprint-search-field");

        ListView<LadderCommandCatalog.CommandSpec> listView = new ListView<>();
        listView.setPrefHeight(250.0);
        listView.setItems(FXCollections.observableArrayList(available));
        if (!available.isEmpty()) {
            listView.getSelectionModel().selectFirst();
        }
        listView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(LadderCommandCatalog.CommandSpec item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || (item == null)) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label badge = new Label(item.mnemonic());
                    badge.getStyleClass().addAll("blueprint-palette-mnemonic",
                            headerKindClass(LadderBlueprintModel.classifyBlock(item.block())));
                    badge.setMinWidth(46.0);
                    badge.setAlignment(Pos.CENTER);
                    Label desc = new Label(item.menuLabel());
                    desc.getStyleClass().add("blueprint-palette-item-text");
                    HBox row = new HBox(8.0, badge, desc);
                    row.setAlignment(Pos.CENTER_LEFT);
                    setText(null);
                    setGraphic(row);
                }
            }
        });

        Runnable commitSpec = () -> {
            LadderCommandCatalog.CommandSpec chosen = listView.getSelectionModel().getSelectedItem();
            if ((chosen == null) && !listView.getItems().isEmpty()) {
                chosen = listView.getItems().get(0);
            }
            popup.hide();
            if (chosen != null) {
                executePaletteChoice(action, sourceNode, chosen.block());
            }
        };

        filterField.textProperty().addListener((obs, o, n) -> {
            String q = (n == null) ? "" : n.trim().toLowerCase(Locale.ROOT);
            List<LadderCommandCatalog.CommandSpec> filtered = new ArrayList<>();
            for (LadderCommandCatalog.CommandSpec spec : available) {
                if (q.isEmpty()
                        || spec.mnemonic().toLowerCase(Locale.ROOT).contains(q)
                        || spec.menuLabel().toLowerCase(Locale.ROOT).contains(q)
                        || spec.category().title().toLowerCase(Locale.ROOT).contains(q)) {
                    filtered.add(spec);
                }
            }
            listView.setItems(FXCollections.observableArrayList(filtered));
            if (!filtered.isEmpty()) {
                listView.getSelectionModel().selectFirst();
            }
        });

        filterField.setOnAction(e -> commitSpec.run());
        filterField.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() == KeyCode.DOWN) {
                int idx = Math.min(listView.getItems().size() - 1,
                        Math.max(0, listView.getSelectionModel().getSelectedIndex() + 1));
                listView.getSelectionModel().select(idx);
                listView.scrollTo(idx);
                ev.consume();
            } else if (ev.getCode() == KeyCode.UP) {
                int idx = Math.max(0, listView.getSelectionModel().getSelectedIndex() - 1);
                listView.getSelectionModel().select(idx);
                listView.scrollTo(idx);
                ev.consume();
            }
        });
        listView.setOnMouseClicked(ev -> {
            if ((ev.getButton() == MouseButton.PRIMARY) && (ev.getClickCount() >= 1)
                    && (listView.getSelectionModel().getSelectedItem() != null)) {
                commitSpec.run();
            }
        });
        listView.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ENTER) {
                commitSpec.run();
                ev.consume();
            }
        });

        box.getChildren().addAll(title, filterField, listView);
        popup.getContent().add(box);
        palettePopup_ = popup;
        popup.show(ownerNode, screenPos.getX(), screenPos.getY());
        filterField.requestFocus();
    }

    private void executePaletteChoice(
            PaletteAction action,
            LadderBlueprintModel.BlueprintNode sourceNode,
            LadderBlock block) {
        Ladders ladders = host_.getLadders();
        List<LadderPane> panes = host_.getAllLadderPanes();
        if ((ladders == null) || panes.isEmpty()) {
            return;
        }
        int targetTabIdx = (sourceNode != null)
                ? sourceNode.tabIndex()
                : Math.max(0, Math.min(host_.getActiveTabIndex(), panes.size() - 1));
        LadderPane pane = panes.get(targetTabIdx);
        Ladder ladder = pane.getLadder();
        LadderGrid srcGrid = (sourceNode != null) ? ladder.findGrid(sourceNode.col(), sourceNode.row()) : null;

        LadderBlueprintEditor.ActionResult res = switch (action) {
            case ADD_NEW_RUNG -> LadderBlueprintEditor.addNodeNewRung(ladders, pane, block, null);
            case INSERT_SERIES_CONTACT -> LadderBlueprintEditor.insertContactAfter(ladders, pane, srcGrid, block);
            case ADD_PARALLEL_BRANCH -> LadderBlueprintEditor.addParallelBranch(ladders, pane, srcGrid, block);
            case ADD_CONNECTED_OUTPUT -> LadderBlueprintEditor.addConnectedOutput(ladders, pane, srcGrid, block);
            case CONNECT_FROM_CONTACT_AUTO -> block.isContact()
                    ? LadderBlueprintEditor.insertContactAfter(ladders, pane, srcGrid, block)
                    : LadderBlueprintEditor.addConnectedOutput(ladders, pane, srcGrid, block);
        };
        applyEditorResult(pane, targetTabIdx, res, true);
    }

    private void showNodeContextMenu(
            LadderBlueprintModel.BlueprintNode node,
            NodeCardView card,
            double screenX,
            double screenY) {
        if (activeContextMenu_ != null) {
            activeContextMenu_.hide();
        }
        ContextMenu menu = new ContextMenu();
        boolean cycling = host_.isCycling();

        MenuItem miEdit = new MenuItem(I18n.get("blueprint.ctx.edit"));
        miEdit.setDisable(cycling);
        miEdit.setOnAction(e -> host_.onEditCell(node.tabIndex(), node.col(), node.row(), card, null, true));
        menu.getItems().add(miEdit);

        if ((node.block() != null) && node.block().isContact()) {
            MenuItem miSeries = new MenuItem(I18n.get("blueprint.ctx.insertAfter"));
            miSeries.setDisable(cycling);
            miSeries.setOnAction(e -> showAddNodePalette(
                    card, PaletteAction.INSERT_SERIES_CONTACT, node, new Point2D(screenX, screenY)));

            MenuItem miBranch = new MenuItem(I18n.get("blueprint.ctx.addParallel"));
            miBranch.setDisable(cycling);
            miBranch.setOnAction(e -> showAddNodePalette(
                    card, PaletteAction.ADD_PARALLEL_BRANCH, node, new Point2D(screenX, screenY)));

            MenuItem miOut = new MenuItem(I18n.get("blueprint.ctx.addOutput"));
            miOut.setDisable(cycling);
            miOut.setOnAction(e -> showAddNodePalette(
                    card, PaletteAction.ADD_CONNECTED_OUTPUT, node, new Point2D(screenX, screenY)));

            menu.getItems().addAll(new SeparatorMenuItem(), miSeries, miBranch, miOut);
        }

        MenuItem miInvert = new MenuItem(I18n.get("blueprint.ctx.invert"));
        miInvert.setDisable(cycling || !DesignLaddersController.isInvertibleBlock(node.block()));
        miInvert.setOnAction(e -> host_.onInvertCell(node.tabIndex(), node.col(), node.row()));

        MenuItem miEdge = new MenuItem(I18n.get("blueprint.ctx.cycleEdge"));
        miEdge.setDisable(cycling || !DesignLaddersController.isEdgeCyclableBlock(node.block()));
        miEdge.setOnAction(e -> host_.onCycleEdgeCell(node.tabIndex(), node.col(), node.row()));

        MenuItem miToggle = new MenuItem(I18n.get("blueprint.ctx.toggleValue"));
        miToggle.setDisable(node.address().isEmpty() || LadderNumber.isNumber(node.address()));
        miToggle.setOnAction(e -> host_.onToggleValue(node.tabIndex(), node.col(), node.row()));

        MenuItem miFind = new MenuItem(I18n.get("blueprint.ctx.findUsages"));
        miFind.setDisable(node.address().isEmpty());
        miFind.setOnAction(e -> host_.onFindUsages(node.tabIndex(), node.col(), node.row()));

        MenuItem miJump = new MenuItem(I18n.get("blueprint.ctx.showInLadder"));
        miJump.setOnAction(e -> host_.onJumpToLadderView(node.tabIndex(), node.col(), node.row()));

        menu.getItems().addAll(new SeparatorMenuItem(), miInvert, miEdge, miToggle, miFind, miJump);

        MenuItem miDelete = new MenuItem(I18n.get("blueprint.ctx.delete"));
        miDelete.setDisable(cycling);
        miDelete.setOnAction(e -> executeDeleteNode(node, false));
        menu.getItems().addAll(new SeparatorMenuItem(), miDelete);

        if ((node.block() != null) && node.block().isContact()) {
            MenuItem miDelKeep = new MenuItem(I18n.get("blueprint.ctx.deleteKeepWire"));
            miDelKeep.setDisable(cycling);
            miDelKeep.setOnAction(e -> executeDeleteNode(node, true));
            menu.getItems().add(miDelKeep);
        }

        activeContextMenu_ = menu;
        menu.show(card, screenX, screenY);
    }

    private void showWireContextMenu(
            LadderBlueprintModel.BlueprintEdge edge,
            Node anchor,
            double screenX,
            double screenY) {
        if (activeContextMenu_ != null) {
            activeContextMenu_.hide();
        }
        ContextMenu menu = new ContextMenu();
        MenuItem miDisc = new MenuItem(I18n.get("blueprint.ctx.disconnect"));
        miDisc.setDisable(host_.isCycling());
        miDisc.setOnAction(e -> executeDisconnectEdge(edge));
        menu.getItems().add(miDisc);
        activeContextMenu_ = menu;
        menu.show(anchor, screenX, screenY);
    }

    private void showCanvasContextMenu(double screenX, double screenY) {
        if (activeContextMenu_ != null) {
            activeContextMenu_.hide();
        }
        ContextMenu menu = new ContextMenu();
        MenuItem miAdd = new MenuItem(I18n.get("blueprint.action.addNode"));
        miAdd.setDisable(host_.isCycling());
        miAdd.setOnAction(e -> showAddNodePalette(
                viewportPane_, PaletteAction.ADD_NEW_RUNG, null, new Point2D(screenX, screenY)));
        MenuItem miAuto = new MenuItem(I18n.get("blueprint.action.autoLayout"));
        miAuto.setOnAction(e -> resetManualLayout());
        MenuItem miFit = new MenuItem(I18n.get("blueprint.action.fitView"));
        miFit.setOnAction(e -> fitToView());
        menu.getItems().addAll(miAdd, new SeparatorMenuItem(), miAuto, miFit);
        activeContextMenu_ = menu;
        menu.show(viewportPane_, screenX, screenY);
    }

    private void persistManualNodePosition(LadderBlueprintModel.BlueprintNode node, double sceneWorldX, double sceneWorldY) {
        if (node == null) {
            return;
        }
        List<LadderPane> panes = host_.getAllLadderPanes();
        if ((node.tabIndex() < 0) || (node.tabIndex() >= panes.size())) {
            return;
        }
        LadderPane pane = panes.get(node.tabIndex());
        double saveX = sceneWorldX;
        double saveY = sceneWorldY;
        if ((scopeMode_ == LadderBlueprintModel.ScopeMode.ALL_TABS) && (currentGraph_ != null)) {
            for (LadderBlueprintModel.TabFrame tf : currentGraph_.tabFrames()) {
                if (tf.tabIndex() == node.tabIndex()) {
                    saveX = sceneWorldX - tf.x();
                    saveY = sceneWorldY - tf.y();
                    break;
                }
            }
        }
        pane.getLadder().getBlueprintLayout().put(node.col(), node.row(), saveX, saveY);
        pane.setChanged(true);
        host_.onMutated(pane);
    }

    private void resetManualLayout() {
        List<LadderPane> panes = host_.getAllLadderPanes();
        if (scopeMode_ == LadderBlueprintModel.ScopeMode.ALL_TABS) {
            for (LadderPane pane : panes) {
                if (!pane.getLadder().getBlueprintLayout().isEmpty()) {
                    pane.getLadder().getBlueprintLayout().clear();
                    pane.setChanged(true);
                    host_.onMutated(pane);
                }
            }
        } else {
            int active = host_.getActiveTabIndex();
            if ((active >= 0) && (active < panes.size())) {
                LadderPane pane = panes.get(active);
                if (!pane.getLadder().getBlueprintLayout().isEmpty()) {
                    pane.getLadder().getBlueprintLayout().clear();
                    pane.setChanged(true);
                    host_.onMutated(pane);
                }
            }
        }
        fitPendingOnNextLayout_ = true;
        rebuildGraph(true);
    }

    private void updateAttachedWireEndpoints(String nodeId) {
        for (WireView wv : wireViews_) {
            if (nodeId.equals(wv.edge.fromNodeId()) || nodeId.equals(wv.edge.toNodeId())) {
                wv.updateEndpoints();
            }
        }
    }

    private Point2D pinWorldCenter(String pinId) {
        PinHandle handle = pinHandles_.get(pinId);
        if (handle == null) {
            return null;
        }
        Bounds b = handle.dot.localToScene(handle.dot.getBoundsInLocal());
        if (b == null) {
            return null;
        }
        double cx = (b.getMinX() + b.getMaxX()) * 0.5;
        double cy = (b.getMinY() + b.getMaxY()) * 0.5;
        Point2D p = worldPane_.sceneToLocal(cx, cy);
        if (p == null) {
            // Fallback using layout math before first Scene pulse
            NodeCardView card = nodeCards_.get(handle.node.id());
            if (card != null) {
                boolean left = (handle.pin.kind() == LadderBlueprintModel.PinKind.EXEC_IN)
                        || (handle.pin.kind() == LadderBlueprintModel.PinKind.DATA_IN);
                double px = card.getLayoutX() + (left ? 10.0 : LadderBlueprintModel.estimateNodeWidth(card.node) - 10.0);
                double py = card.getLayoutY() + 36.0 + Math.max(0, handle.pin.operandSlot()) * 20.0;
                return new Point2D(px, py);
            }
        }
        return p;
    }

    private void applyWorldTransform() {
        worldTranslate_.setX(panX_);
        worldTranslate_.setY(panY_);
        worldScale_.setX(zoom_);
        worldScale_.setY(zoom_);
        drawBackgroundGrid();
        drawMinimap();
    }

    private void centerOnNode(LadderBlueprintModel.BlueprintNode node) {
        if (node == null) {
            return;
        }
        double vw = viewportPane_.getWidth();
        double vh = viewportPane_.getHeight();
        if ((vw <= 40.0) || (vh <= 40.0)) {
            Platform.runLater(() -> centerOnNode(node));
            return;
        }
        double cx = node.x() + (LadderBlueprintModel.estimateNodeWidth(node) * 0.5);
        double cy = node.y() + (LadderBlueprintModel.estimateNodeHeight(node) * 0.5);
        panX_ = (vw * 0.5) - (cx * zoom_);
        panY_ = (vh * 0.5) - (cy * zoom_);
        applyWorldTransform();
    }

    private double[] computeWorldBounds() {
        if ((currentGraph_ == null) || currentGraph_.nodes().isEmpty()) {
            return new double[] { 0.0, 0.0, 640.0, 480.0 };
        }
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (LadderBlueprintModel.TabFrame tf : currentGraph_.tabFrames()) {
            minX = Math.min(minX, tf.x());
            minY = Math.min(minY, tf.y());
            maxX = Math.max(maxX, tf.x() + tf.width());
            maxY = Math.max(maxY, tf.y() + tf.height());
        }
        for (LadderBlueprintModel.BlueprintNode n : currentGraph_.nodes()) {
            NodeCardView card = nodeCards_.get(n.id());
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

    private void drawBackgroundGrid() {
        double w = gridCanvas_.getWidth();
        double h = gridCanvas_.getHeight();
        if ((w <= 0.0) || (h <= 0.0)) {
            return;
        }
        GraphicsContext gc = gridCanvas_.getGraphicsContext2D();
        boolean dark = (theme_ == LadderTheme.DARK);
        gc.setFill(dark ? Color.web("#11161C") : Color.web("#F4F7FA"));
        gc.fillRect(0.0, 0.0, w, h);

        double minor = 24.0 * zoom_;
        if (minor >= 10.0) {
            gc.setStroke(dark ? Color.rgb(148, 163, 184, 0.08) : Color.rgb(100, 116, 139, 0.10));
            gc.setLineWidth(1.0);
            double startX = modPositive(panX_, minor);
            double startY = modPositive(panY_, minor);
            for (double x = startX; x < w; x += minor) {
                gc.strokeLine(x, 0.0, x, h);
            }
            for (double y = startY; y < h; y += minor) {
                gc.strokeLine(0.0, y, w, y);
            }
        }

        double major = 120.0 * zoom_;
        if (major >= 24.0) {
            gc.setStroke(dark ? Color.rgb(148, 163, 184, 0.16) : Color.rgb(100, 116, 139, 0.18));
            gc.setLineWidth(1.1);
            double startX = modPositive(panX_, major);
            double startY = modPositive(panY_, major);
            for (double x = startX; x < w; x += major) {
                gc.strokeLine(x, 0.0, x, h);
            }
            for (double y = startY; y < h; y += major) {
                gc.strokeLine(0.0, y, w, y);
            }
        }
    }

    private void drawMinimap() {
        double mw = minimapCanvas_.getWidth();
        double mh = minimapCanvas_.getHeight();
        if ((mw <= 0.0) || (mh <= 0.0)) {
            return;
        }
        GraphicsContext gc = minimapCanvas_.getGraphicsContext2D();
        boolean dark = (theme_ == LadderTheme.DARK);
        gc.setFill(dark ? Color.rgb(20, 26, 33, 0.90) : Color.rgb(248, 250, 252, 0.92));
        gc.fillRect(0.0, 0.0, mw, mh);
        gc.setStroke(dark ? Color.web("#334155") : Color.web("#CBD5E1"));
        gc.setLineWidth(1.0);
        gc.strokeRect(0.5, 0.5, mw - 1.0, mh - 1.0);

        if ((currentGraph_ == null) || currentGraph_.nodes().isEmpty()) {
            return;
        }
        double[] bounds = computeWorldBounds();
        double pad = 40.0;
        double minX = bounds[0] - pad;
        double minY = bounds[1] - pad;
        double spanW = Math.max(200.0, (bounds[2] - bounds[0]) + (2.0 * pad));
        double spanH = Math.max(150.0, (bounds[3] - bounds[1]) + (2.0 * pad));
        double scale = Math.min((mw - 8.0) / spanW, (mh - 8.0) / spanH);
        double offX = (mw - (spanW * scale)) * 0.5 - (minX * scale);
        double offY = (mh - (spanH * scale)) * 0.5 - (minY * scale);

        for (LadderBlueprintModel.BlueprintNode n : currentGraph_.nodes()) {
            NodeCardView card = nodeCards_.get(n.id());
            double x = ((card != null) ? card.getLayoutX() : n.x()) * scale + offX;
            double y = ((card != null) ? card.getLayoutY() : n.y()) * scale + offY;
            double nw = Math.max(3.0, LadderBlueprintModel.estimateNodeWidth(n) * scale);
            double nh = Math.max(2.0, LadderBlueprintModel.estimateNodeHeight(n) * scale);
            boolean active = (lastLive_ != null)
                    && lastLive_.nodeStates().containsKey(n.id())
                    && lastLive_.nodeStates().get(n.id()).outEnergized()
                    && host_.isCycling();
            if (Objects.equals(selectedNodeId_, n.id())) {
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

        // Viewport indicator
        double vw = viewportPane_.getWidth();
        double vh = viewportPane_.getHeight();
        if ((vw > 0.0) && (vh > 0.0)) {
            double vWorldMinX = -panX_ / zoom_;
            double vWorldMinY = -panY_ / zoom_;
            double vWorldW = vw / zoom_;
            double vWorldH = vh / zoom_;
            gc.setStroke(Color.web("#3B82F6"));
            gc.setLineWidth(1.3);
            gc.strokeRect(
                    vWorldMinX * scale + offX,
                    vWorldMinY * scale + offY,
                    vWorldW * scale,
                    vWorldH * scale);
        }
    }

    private void panToMinimapPoint(double mx, double my) {
        if ((currentGraph_ == null) || currentGraph_.nodes().isEmpty()) {
            return;
        }
        double mw = minimapCanvas_.getWidth();
        double mh = minimapCanvas_.getHeight();
        double vw = viewportPane_.getWidth();
        double vh = viewportPane_.getHeight();
        if ((mw <= 0.0) || (mh <= 0.0) || (vw <= 0.0) || (vh <= 0.0)) {
            return;
        }
        double[] bounds = computeWorldBounds();
        double pad = 40.0;
        double minX = bounds[0] - pad;
        double spanW = Math.max(200.0, (bounds[2] - bounds[0]) + (2.0 * pad));
        double spanH = Math.max(150.0, (bounds[3] - bounds[1]) + (2.0 * pad));
        double minY = bounds[1] - pad;
        double scale = Math.min((mw - 8.0) / spanW, (mh - 8.0) / spanH);
        double offX = (mw - (spanW * scale)) * 0.5 - (minX * scale);
        double offY = (mh - (spanH * scale)) * 0.5 - (minY * scale);

        double worldX = (mx - offX) / scale;
        double worldY = (my - offY) / scale;
        panX_ = (vw * 0.5) - (worldX * zoom_);
        panY_ = (vh * 0.5) - (worldY * zoom_);
        applyWorldTransform();
    }

    private void showToast(String message, boolean error) {
        if ((message == null) || message.isEmpty()) {
            return;
        }
        lblToast_.setText(message);
        lblToast_.setVisible(true);
        lblToast_.getStyleClass().remove("blueprint-toast-error");
        if (error) {
            lblToast_.getStyleClass().add("blueprint-toast-error");
        }
        toastTimer_.playFromStart();
        host_.onStatusFeedback(message, error);
    }

    private LadderBlueprintModel.BlueprintNode findNode(String id) {
        if ((currentGraph_ == null) || (id == null)) {
            return null;
        }
        return currentGraph_.nodesById().get(id);
    }

    private LadderBlueprintModel.BlueprintEdge findEdge(String id) {
        if ((currentGraph_ == null) || (id == null)) {
            return null;
        }
        for (LadderBlueprintModel.BlueprintEdge e : currentGraph_.edges()) {
            if (e.id().equals(id)) {
                return e;
            }
        }
        return null;
    }

    private static Point2D screenPointBelow(Node node) {
        Bounds b = node.localToScreen(node.getBoundsInLocal());
        return (b != null) ? new Point2D(b.getMinX(), b.getMaxY() + 4.0) : new Point2D(200.0, 120.0);
    }

    private static void setCurvePoints(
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

    private static double modPositive(double value, double modulus) {
        double r = value % modulus;
        return (r < 0.0) ? (r + modulus) : r;
    }

    private static String headerKindClass(LadderBlueprintModel.NodeKind kind) {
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
}
