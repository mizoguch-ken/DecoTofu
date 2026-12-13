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
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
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
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.TextAlignment;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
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
    private double panX_;
    private double panY_;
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

    private final Map<String, LadderBlueprintNodeCard> nodeCards_ = new LinkedHashMap<>();
    private final Map<String, LadderBlueprintNodeCard.PinHandle> pinHandles_ = new HashMap<>();
    private final List<LadderBlueprintWireView> wireViews_ = new ArrayList<>();

    // Camera pan state
    private boolean panning_;
    private double panAnchorSceneX_;
    private double panAnchorSceneY_;
    private double panStartX_;
    private double panStartY_;

    private final LadderBlueprintWireDragger wireDragger_;
    private final LadderBlueprintMenus menus_;
    private final LadderBlueprintNodeCard.CardHost cardHost_;
    private final LadderBlueprintWireView.WireHost wireHost_;

    LadderBlueprintPane(BlueprintHost host) {
        this.host_ = Objects.requireNonNull(host, "host");
        this.menus_ = new LadderBlueprintMenus(createMenuHost());
        this.wireDragger_ = new LadderBlueprintWireDragger(createDragHost(), previewLayer_);
        this.cardHost_ = createCardHost();
        this.wireHost_ = createWireHost();
        buildUi();
        installCanvasEvents();
        refreshLocalizedUi();
    }

    private LadderBlueprintWireDragger.DragHost createDragHost() {
        return new LadderBlueprintWireDragger.DragHost() {
            @Override
            public LadderBlueprintModel.BlueprintGraph currentGraph() {
                return currentGraph_;
            }

            @Override
            public Point2D pinWorldCenter(String pinId) {
                return LadderBlueprintPane.this.pinWorldCenter(pinId);
            }

            @Override
            public Pane worldPane() {
                return worldPane_;
            }

            @Override
            public Map<String, LadderBlueprintNodeCard.PinHandle> pinHandles() {
                return pinHandles_;
            }

            @Override
            public void onConnectPins(
                    LadderBlueprintModel.BlueprintNode srcNode,
                    LadderBlueprintModel.BlueprintPin srcPin,
                    LadderBlueprintModel.BlueprintNode dstNode,
                    LadderBlueprintModel.BlueprintPin dstPin) {
                handlePinConnection(srcNode, srcPin, dstNode, dstPin);
            }

            @Override
            public void onDropExecOutEmptySpace(
                    LadderBlueprintModel.BlueprintNode srcNode, double screenX, double screenY) {
                menus_.showAddNodePalette(
                        viewportPane_,
                        LadderBlueprintMenus.PaletteAction.CONNECT_FROM_CONTACT_AUTO,
                        srcNode,
                        new Point2D(screenX, screenY));
            }
        };
    }

    private LadderBlueprintMenus.MenuHost createMenuHost() {
        return new LadderBlueprintMenus.MenuHost() {
            @Override
            public boolean isCycling() {
                return host_.isCycling();
            }

            @Override
            public void showToast(String message, boolean error) {
                LadderBlueprintPane.this.showToast(message, error);
            }

            @Override
            public void onPaletteChoice(
                    LadderBlueprintMenus.PaletteAction action,
                    LadderBlueprintModel.BlueprintNode sourceNode,
                    LadderBlock block) {
                executePaletteChoice(action, sourceNode, block);
            }

            @Override
            public void onEditNode(LadderBlueprintModel.BlueprintNode node, LadderBlueprintNodeCard card) {
                host_.onEditCell(node.tabIndex(), node.col(), node.row(), card, null, true);
            }

            @Override
            public void onInvertNode(LadderBlueprintModel.BlueprintNode node) {
                host_.onInvertCell(node.tabIndex(), node.col(), node.row());
            }

            @Override
            public void onCycleEdgeNode(LadderBlueprintModel.BlueprintNode node) {
                host_.onCycleEdgeCell(node.tabIndex(), node.col(), node.row());
            }

            @Override
            public void onToggleNodeValue(LadderBlueprintModel.BlueprintNode node) {
                host_.onToggleValue(node.tabIndex(), node.col(), node.row());
            }

            @Override
            public void onFindNodeUsages(LadderBlueprintModel.BlueprintNode node) {
                host_.onFindUsages(node.tabIndex(), node.col(), node.row());
            }

            @Override
            public void onJumpToLadderView(LadderBlueprintModel.BlueprintNode node) {
                host_.onJumpToLadderView(node.tabIndex(), node.col(), node.row());
            }

            @Override
            public void onDeleteNode(LadderBlueprintModel.BlueprintNode node, boolean preserveWire) {
                executeDeleteNode(node, preserveWire);
            }

            @Override
            public void onDisconnectEdge(LadderBlueprintModel.BlueprintEdge edge) {
                executeDisconnectEdge(edge);
            }

            @Override
            public void onAutoLayout() {
                resetManualLayout();
            }

            @Override
            public void onFitView() {
                fitToView();
            }
        };
    }

    private LadderBlueprintNodeCard.CardHost createCardHost() {
        return new LadderBlueprintNodeCard.CardHost() {
            @Override
            public boolean isCycling() {
                return host_.isCycling();
            }

            @Override
            public boolean isDraggingWire() {
                return wireDragger_.isDragging();
            }

            @Override
            public double currentZoom() {
                return zoom_;
            }

            @Override
            public void onHoverEntered(String nodeId) {
                hoveredNodeId_ = nodeId;
                updateSelectionAndTraceStyles();
            }

            @Override
            public void onHoverExited(String nodeId) {
                if (Objects.equals(hoveredNodeId_, nodeId)) {
                    hoveredNodeId_ = null;
                    updateSelectionAndTraceStyles();
                }
            }

            @Override
            public void onSelectNode(String nodeId, boolean notifyHost) {
                selectNode(nodeId, notifyHost);
            }

            @Override
            public void onDoubleClickNode(
                    LadderBlueprintModel.BlueprintNode node,
                    LadderBlueprintNodeCard card,
                    boolean shortcutDown) {
                if (host_.isCycling() || shortcutDown) {
                    host_.onToggleValue(node.tabIndex(), node.col(), node.row());
                } else {
                    host_.onEditCell(node.tabIndex(), node.col(), node.row(), card, null, true);
                }
            }

            @Override
            public void onCardDragged(String nodeId) {
                updateAttachedWireEndpoints(nodeId);
                drawMinimap();
            }

            @Override
            public void onCardDragReleased(LadderBlueprintModel.BlueprintNode node, double x, double y) {
                persistManualNodePosition(node, x, y);
            }

            @Override
            public void onPinPressed(LadderBlueprintNodeCard.PinHandle handle, double sceneX, double sceneY) {
                if (host_.isCycling()) {
                    showToast(I18n.get("blueprint.error.cyclingReadOnly"), true);
                    return;
                }
                wireDragger_.start(handle, sceneX, sceneY);
            }

            @Override
            public void onFocusCrossTabCell(int tabIndex, int col, int row) {
                focusCell(tabIndex, col, row);
            }

            @Override
            public void onShowContextMenu(
                    LadderBlueprintModel.BlueprintNode node,
                    LadderBlueprintNodeCard card,
                    double screenX,
                    double screenY) {
                menus_.showNodeContextMenu(node, card, screenX, screenY);
            }
        };
    }

    private LadderBlueprintWireView.WireHost createWireHost() {
        return new LadderBlueprintWireView.WireHost() {
            @Override
            public Point2D pinWorldCenter(String pinId) {
                return LadderBlueprintPane.this.pinWorldCenter(pinId);
            }

            @Override
            public LadderTheme currentTheme() {
                return theme_;
            }

            @Override
            public String selectedEdgeId() {
                return selectedEdgeId_;
            }

            @Override
            public void onSelectEdge(String edgeId) {
                selectedEdgeId_ = edgeId;
                selectedNodeId_ = null;
                updateSelectionAndTraceStyles();
            }

            @Override
            public void onShowWireContextMenu(
                    LadderBlueprintModel.BlueprintEdge edge, Node anchor, double screenX, double screenY) {
                selectedEdgeId_ = edge.id();
                updateSelectionAndTraceStyles();
                menus_.showWireContextMenu(edge, anchor, screenX, screenY);
            }
        };
    }

    private void buildUi() {
        getStyleClass().add("blueprint-root");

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

        btnAddNode_.setFocusTraversable(false);
        btnAutoLayout_.setFocusTraversable(false);
        btnFitView_.setFocusTraversable(false);
        btnAddNode_.getStyleClass().add("blueprint-bar-btn");
        btnAutoLayout_.getStyleClass().add("blueprint-bar-btn");
        btnFitView_.getStyleClass().add("blueprint-bar-btn");
        btnAddNode_.setOnAction(e -> menus_.showAddNodePalette(
                btnAddNode_,
                LadderBlueprintMenus.PaletteAction.ADD_NEW_RUNG,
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
                new Separator(Orientation.VERTICAL),
                lblWires_, btnWiresFocus_, btnWiresAll_, btnWiresOff_,
                new Separator(Orientation.VERTICAL),
                btnAddNode_, btnAutoLayout_, btnFitView_,
                new Separator(Orientation.VERTICAL),
                txtSearch_, spacer, lblStats_);
        controlBar.setAlignment(Pos.CENTER_LEFT);
        controlBar.setPadding(new Insets(4.0, 8.0, 4.0, 8.0));
        controlBar.getStyleClass().add("blueprint-toolbar");

        tabStrip_.setAlignment(Pos.CENTER_LEFT);
        tabStrip_.setPadding(new Insets(3.0, 8.0, 3.0, 8.0));
        tabStrip_.getStyleClass().add("blueprint-tab-strip");

        VBox topHeader = new VBox(controlBar, tabStrip_);
        setTop(topHeader);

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
            if (wireDragger_.isDragging()) {
                wireDragger_.update(ev.getSceneX(), ev.getSceneY());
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
            if (wireDragger_.isDragging()) {
                wireDragger_.finish(ev.getSceneX(), ev.getSceneY());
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
                menus_.showCanvasContextMenu(viewportPane_, ev.getScreenX(), ev.getScreenY());
            }
        });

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

        minimapCanvas_.setOnMousePressed(ev -> {
            panToMinimapPoint(ev.getX(), ev.getY());
            ev.consume();
        });
        minimapCanvas_.setOnMouseDragged(ev -> {
            panToMinimapPoint(ev.getX(), ev.getY());
            ev.consume();
        });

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
                menus_.showAddNodePalette(
                        viewportPane_, LadderBlueprintMenus.PaletteAction.ADD_NEW_RUNG, null, new Point2D(sx, sy));
                return;
            }
            if (ev.getCode() == KeyCode.ESCAPE) {
                if (wireDragger_.isDragging()) {
                    wireDragger_.cancel();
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
        double[] bounds = LadderBlueprintCanvasRenderer.computeWorldBounds(currentGraph_, nodeCards_);
        double contentW = Math.max(200.0, bounds[2] - bounds[0]);
        double contentH = Math.max(150.0, bounds[3] - bounds[1]);
        double scaleX = (vw - 64.0) / contentW;
        double scaleY = (vh - 64.0) / contentH;
        zoom_ = Math.max(0.4, Math.min(1.15, Math.min(scaleX, scaleY)));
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
        for (LadderBlueprintWireView wv : wireViews_) {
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
        LadderBlueprintModel.BlueprintNode found = lookupOrFallback(candidateId, tabIndex, row);
        if (found != null) {
            selectNode(found.id(), false);
            centerOnNode(found);
        }
    }

    void selectCellWithoutMove(int tabIndex, int col, int row) {
        if (currentGraph_ == null) {
            return;
        }
        LadderBlueprintModel.BlueprintNode found = lookupOrFallback(
                LadderBlueprintModel.cellNodeId(tabIndex, col, row), tabIndex, row);
        if (found != null) {
            selectNode(found.id(), false);
        }
    }

    private LadderBlueprintModel.BlueprintNode lookupOrFallback(String exactId, int tabIdx, int row) {
        if (currentGraph_ == null) {
            return null;
        }
        LadderBlueprintModel.BlueprintNode direct = currentGraph_.nodesById().get(exactId);
        if (direct != null) {
            return direct;
        }
        for (LadderBlueprintModel.BlueprintNode n : currentGraph_.nodes()) {
            if ((n.tabIndex() == tabIdx) && (n.row() == row)
                    && (n.kind() != LadderBlueprintModel.NodeKind.POWER_RAIL)) {
                return n;
            }
        }
        return null;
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

        frameLayer_.getChildren().clear();
        wireLayer_.getChildren().clear();
        nodeLayer_.getChildren().clear();
        nodeCards_.clear();
        pinHandles_.clear();
        wireViews_.clear();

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

        for (LadderBlueprintModel.BlueprintNode node : currentGraph_.nodes()) {
            LadderBlueprintNodeCard card = new LadderBlueprintNodeCard(node, pinHandles_, cardHost_);
            nodeCards_.put(node.id(), card);
            nodeLayer_.getChildren().add(card);
        }

        for (LadderBlueprintModel.BlueprintEdge edge : currentGraph_.edges()) {
            LadderBlueprintWireView wv = new LadderBlueprintWireView(edge, wireHost_);
            wireViews_.add(wv);
            wv.addTo(wireLayer_);
        }

        worldPane_.applyCss();
        worldPane_.layout();
        for (LadderBlueprintWireView wv : wireViews_) {
            wv.updateEndpoints();
        }
        final LadderBlueprintModel.BlueprintGraph rebuiltGraph = currentGraph_;
        Platform.runLater(() -> {
            if (currentGraph_ == rebuiltGraph) {
                worldPane_.applyCss();
                worldPane_.layout();
                for (LadderBlueprintWireView wv : wireViews_) {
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

        for (LadderBlueprintNodeCard card : nodeCards_.values()) {
            card.updateLiveState(snapshot.nodeStates().get(card.node.id()), running);
        }

        for (LadderBlueprintWireView wv : wireViews_) {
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
        if (n.title().toLowerCase(Locale.ROOT).contains(q)
                || n.address().toLowerCase(Locale.ROOT).contains(q)
                || n.comment().toLowerCase(Locale.ROOT).contains(q)) {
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

        for (LadderBlueprintNodeCard card : nodeCards_.values()) {
            String id = card.node.id();
            boolean selected = Objects.equals(selectedNodeId_, id);
            boolean matched = searchMatchedNodeIds_.contains(id);
            toggleStyleClass(card, "blueprint-card-selected", selected);
            toggleStyleClass(card, "blueprint-card-matched", matched);
            card.setOpacity((hasFocus && (dataWireMode_ == LadderBlueprintModel.DataWireDisplayMode.FOCUS)
                    && !trace.nodeIds().contains(id) && !matched) ? 0.42 : 1.0);
        }

        for (LadderBlueprintWireView wv : wireViews_) {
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

    private static void toggleStyleClass(Node node, String styleClass, boolean present) {
        if (present) {
            if (!node.getStyleClass().contains(styleClass)) {
                node.getStyleClass().add(styleClass);
            }
        } else {
            node.getStyleClass().remove(styleClass);
        }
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

    private void executePaletteChoice(
            LadderBlueprintMenus.PaletteAction action,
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

    private void persistManualNodePosition(
            LadderBlueprintModel.BlueprintNode node, double sceneWorldX, double sceneWorldY) {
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
                clearLayoutIfPresent(pane);
            }
        } else {
            int active = host_.getActiveTabIndex();
            if ((active >= 0) && (active < panes.size())) {
                clearLayoutIfPresent(panes.get(active));
            }
        }
        fitPendingOnNextLayout_ = true;
        rebuildGraph(true);
    }

    private void clearLayoutIfPresent(LadderPane pane) {
        if (!pane.getLadder().getBlueprintLayout().isEmpty()) {
            pane.getLadder().getBlueprintLayout().clear();
            pane.setChanged(true);
            host_.onMutated(pane);
        }
    }

    private void updateAttachedWireEndpoints(String nodeId) {
        for (LadderBlueprintWireView wv : wireViews_) {
            if (nodeId.equals(wv.edge.fromNodeId()) || nodeId.equals(wv.edge.toNodeId())) {
                wv.updateEndpoints();
            }
        }
    }

    private Point2D pinWorldCenter(String pinId) {
        LadderBlueprintNodeCard.PinHandle handle = pinHandles_.get(pinId);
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
            LadderBlueprintNodeCard card = nodeCards_.get(handle.node.id());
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

    private void drawBackgroundGrid() {
        LadderBlueprintCanvasRenderer.drawBackgroundGrid(gridCanvas_, theme_, panX_, panY_, zoom_);
    }

    private void drawMinimap() {
        LadderBlueprintCanvasRenderer.drawMinimap(
                minimapCanvas_, theme_, currentGraph_, nodeCards_, lastLive_, selectedNodeId_,
                host_.isCycling(), panX_, panY_, zoom_, viewportPane_.getWidth(), viewportPane_.getHeight());
    }

    private void panToMinimapPoint(double mx, double my) {
        double[] pan = LadderBlueprintCanvasRenderer.minimapToPan(
                mx, my, minimapCanvas_.getWidth(), minimapCanvas_.getHeight(),
                viewportPane_.getWidth(), viewportPane_.getHeight(), currentGraph_, nodeCards_, zoom_);
        if (pan != null) {
            panX_ = pan[0];
            panY_ = pan[1];
            applyWorldTransform();
        }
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
}
