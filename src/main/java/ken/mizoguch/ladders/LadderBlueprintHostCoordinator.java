package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Coordinates the embedded blueprint graph view, synchronizing selection, edits, theme,
 * zoom, and live values with the owning {@link DesignLaddersController}.
 */
final class LadderBlueprintHostCoordinator {

    private final DesignLaddersController controller_;
    private final StackPane paneLadderContainer_;
    private final TabPane tabLadder_;
    private final VBox boxCommandInput_;
    private final CheckMenuItem menuViewBlueprint_;
    private final ToggleButton btnToolBlueprint_;
    private final Label lblToolZoom_;

    private LadderBlueprintPane blueprintPane_;
    private boolean blueprintMode_;
    private final AtomicBoolean blueprintRebuildPending_ = new AtomicBoolean(false);

    LadderBlueprintHostCoordinator(DesignLaddersController controller, StackPane paneLadderContainer,
            TabPane tabLadder, VBox boxCommandInput, CheckMenuItem menuViewBlueprint,
            ToggleButton btnToolBlueprint, Label lblToolZoom) {
        controller_ = controller;
        paneLadderContainer_ = paneLadderContainer;
        tabLadder_ = tabLadder;
        boxCommandInput_ = boxCommandInput;
        menuViewBlueprint_ = menuViewBlueprint;
        btnToolBlueprint_ = btnToolBlueprint;
        lblToolZoom_ = lblToolZoom;
    }

    void reset() {
        blueprintMode_ = false;
        blueprintRebuildPending_.set(false);
    }

    void initBlueprintPane() {
        if ((blueprintPane_ != null) || (paneLadderContainer_ == null)) {
            return;
        }
        blueprintPane_ = new LadderBlueprintPane(createBlueprintHost());
        blueprintPane_.setVisible(false);
        blueprintPane_.setManaged(false);
        blueprintPane_.applyTheme(controller_.getCurrentTheme());
        int insertIdx = paneLadderContainer_.getChildren().indexOf(tabLadder_);
        if (insertIdx >= 0) {
            paneLadderContainer_.getChildren().add(insertIdx + 1, blueprintPane_);
        } else {
            paneLadderContainer_.getChildren().add(0, blueprintPane_);
        }
        if (boxCommandInput_ != null) {
            boxCommandInput_.toFront();
        }
    }

    private LadderBlueprintPane.BlueprintHost createBlueprintHost() {
        return new LadderBlueprintPane.BlueprintHost() {
            @Override
            public Ladders getLadders() {
                return controller_.getLadders();
            }

            @Override
            public List<LadderPane> getAllLadderPanes() {
                List<LadderPane> panes = new ArrayList<>();
                if (tabLadder_ != null) {
                    for (Tab tab : tabLadder_.getTabs()) {
                        if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane lp)) {
                            panes.add(lp);
                        }
                    }
                }
                return panes;
            }

            @Override
            public int getActiveTabIndex() {
                return (tabLadder_ != null) ? tabLadder_.getSelectionModel().getSelectedIndex() : -1;
            }

            @Override
            public CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> getIoMap() {
                Ladders ladders = controller_.getLadders();
                return (ladders != null) ? ladders.getIoMap() : new CopyOnWriteArrayList<>();
            }

            @Override
            public CopyOnWriteArrayList<ConcurrentHashMap<String, String>> getCommentMap() {
                Ladders ladders = controller_.getLadders();
                return (ladders != null) ? ladders.getCommentMap() : new CopyOnWriteArrayList<>();
            }

            @Override
            public boolean isCycling() {
                Ladders ladders = controller_.getLadders();
                return (ladders != null) && ladders.isCycling();
            }

            @Override
            public int getDisplayRadix(int ladderIdx, String address) {
                Ladders ladders = controller_.getLadders();
                return (ladders != null) ? ladders.getDisplayRadix(ladderIdx, address) : LadderNumber.RADIX_DECIMAL;
            }

            @Override
            public void onSelectTab(int tabIndex) {
                if ((tabLadder_ != null) && (tabIndex >= 0) && (tabIndex < tabLadder_.getTabs().size())) {
                    tabLadder_.getSelectionModel().select(tabIndex);
                }
            }

            @Override
            public void onCreateNewTab() {
                Ladders ladders = controller_.getLadders();
                if (ladders != null) {
                    ladders.ladderNewTab();
                }
            }

            @Override
            public void onSelectCell(int tabIndex, int col, int row) {
                selectGridInTab(tabIndex, col, row, false);
            }

            @Override
            public void onEditCell(int tabIndex, int col, int row, Node anchorNode,
                    String initialTextOverride, boolean selectAll) {
                if ((tabLadder_ == null) || (tabIndex < 0) || (tabIndex >= tabLadder_.getTabs().size())) {
                    return;
                }
                Tab tab = tabLadder_.getTabs().get(tabIndex);
                if (!((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane))) {
                    return;
                }
                LadderGrid grid = pane.getLadder().findGrid(col, row);
                if (grid == null) {
                    return;
                }
                tabLadder_.getSelectionModel().select(tabIndex);
                controller_.getLadders().getLadderCommand().blockChangeSelect(sp, pane, grid, false);
                if (grid.getBlock() == LadderBlock.SCRIPT) {
                    controller_.openScriptEditorDialog(pane, sp, grid);
                    scheduleRebuild();
                } else {
                    String initial = (initialTextOverride != null)
                            ? initialTextOverride
                            : LadderPane.formatGridCommand(grid);
                    controller_.showCommandInput(pane, sp, initial, selectAll, null, anchorNode);
                }
            }

            @Override
            public void onInvertCell(int tabIndex, int col, int row) {
                if (selectGridInTab(tabIndex, col, row, true)) {
                    controller_.invertSelectedBlockInActivePane();
                    scheduleRebuild();
                }
            }

            @Override
            public void onCycleEdgeCell(int tabIndex, int col, int row) {
                if (selectGridInTab(tabIndex, col, row, true)) {
                    controller_.dispatchPaneKey(KeyCode.SLASH, false, true, false);
                    scheduleRebuild();
                }
            }

            @Override
            public void onToggleValue(int tabIndex, int col, int row) {
                if (selectGridInTab(tabIndex, col, row, true)) {
                    controller_.toggleSelectedBlockValue();
                    controller_.refreshLadder();
                }
            }

            @Override
            public void onFindUsages(int tabIndex, int col, int row) {
                if (selectGridInTab(tabIndex, col, row, true)) {
                    controller_.dispatchPaneKey(KeyCode.F, false, true, false);
                }
            }

            @Override
            public void onJumpToLadderView(int tabIndex, int col, int row) {
                setBlueprintMode(false);
                selectGridInTab(tabIndex, col, row, true);
            }

            @Override
            public void onMutated(LadderPane pane) {
                controller_.markPaneEdited(pane);
                controller_.refreshIoFilter();
            }

            @Override
            public void onStatusFeedback(String message, boolean error) {
                Ladders ladders = controller_.getLadders();
                if (error && (message != null) && !message.isEmpty() && (ladders != null)) {
                    ladders.reportError(message);
                }
            }

            @Override
            public void onZoomChanged(double zoom) {
                if (lblToolZoom_ != null) {
                    lblToolZoom_.setText(Math.round(zoom * 100.0) + "%");
                }
            }
        };
    }

    boolean selectGridInTab(int tabIndex, int col, int row, boolean switchTab) {
        Ladders ladders = controller_.getLadders();
        if ((tabLadder_ == null) || (ladders == null)
                || (tabIndex < 0) || (tabIndex >= tabLadder_.getTabs().size())) {
            return false;
        }
        Tab tab = tabLadder_.getTabs().get(tabIndex);
        if (!((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane))) {
            return false;
        }
        LadderGrid grid = pane.getLadder().findGrid(col, row);
        if (grid == null) {
            return false;
        }
        if (switchTab && (tabLadder_.getSelectionModel().getSelectedIndex() != tabIndex)) {
            tabLadder_.getSelectionModel().select(tabIndex);
        }
        ladders.getLadderCommand().blockChangeSelect(sp, pane, grid, false);
        return true;
    }

    void jumpToCellInActiveView(int tabIndex, int col, int row) {
        if (!selectGridInTab(tabIndex, col, row, true)) {
            return;
        }
        if (blueprintMode_ && (blueprintPane_ != null)) {
            blueprintPane_.focusCell(tabIndex, col, row);
        } else if (controller_.getStage() != null) {
            controller_.getStage().requestFocus();
        }
    }

    boolean isBlueprintMode() {
        return blueprintMode_;
    }

    void setBlueprintModeFlag(boolean enabled) {
        blueprintMode_ = enabled;
    }

    LadderBlueprintPane getBlueprintPane() {
        return blueprintPane_;
    }

    void setBlueprintMode(boolean enabled) {
        initBlueprintPane();
        controller_.closeCommandInput(false);
        blueprintMode_ = enabled;
        if (menuViewBlueprint_ != null) {
            menuViewBlueprint_.setSelected(enabled);
        }
        if (btnToolBlueprint_ != null) {
            btnToolBlueprint_.setSelected(enabled);
        }
        if (tabLadder_ != null) {
            tabLadder_.setVisible(!enabled);
            tabLadder_.setManaged(!enabled);
        }
        if (blueprintPane_ != null) {
            blueprintPane_.setVisible(enabled);
            blueprintPane_.setManaged(enabled);
        }
        if (boxCommandInput_ != null) {
            boxCommandInput_.toFront();
        }
        if (enabled && (blueprintPane_ != null)) {
            blueprintPane_.applyTheme(controller_.getCurrentTheme());
            blueprintPane_.rebuildGraph(true);
            LadderPane pane = controller_.selectedLadderPane();
            if ((pane != null) && !pane.getPreviousGrids().isEmpty()) {
                LadderGrid sel = pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1);
                blueprintPane_.selectCellWithoutMove(
                        tabLadder_.getSelectionModel().getSelectedIndex(),
                        sel.getColumnIndex(),
                        sel.getRowIndex());
            }
            if (lblToolZoom_ != null) {
                lblToolZoom_.setText(Math.round(blueprintPane_.getZoom() * 100.0) + "%");
            }
            blueprintPane_.requestFocus();
        } else if (!enabled) {
            if (lblToolZoom_ != null) {
                lblToolZoom_.setText(Math.round(controller_.getZoomLevel() * 100.0) + "%");
            }
            if (tabLadder_ != null) {
                tabLadder_.requestFocus();
            }
        }
    }

    void scheduleRebuild() {
        if (!blueprintMode_ || (blueprintPane_ == null)) {
            return;
        }
        if (blueprintRebuildPending_.compareAndSet(false, true)) {
            Platform.runLater(() -> {
                blueprintRebuildPending_.set(false);
                if (blueprintMode_ && (blueprintPane_ != null)) {
                    blueprintPane_.rebuildGraph(true);
                }
            });
        }
    }

    void applyTheme(LadderTheme theme) {
        if (blueprintPane_ != null) {
            blueprintPane_.applyTheme(theme);
        }
    }

    void applyZoom(double zoomLevel) {
        if (blueprintMode_ && (blueprintPane_ != null)) {
            blueprintPane_.setZoom(zoomLevel);
            if (lblToolZoom_ != null) {
                lblToolZoom_.setText(Math.round(blueprintPane_.getZoom() * 100.0) + "%");
            }
        } else if (lblToolZoom_ != null) {
            lblToolZoom_.setText(Math.round(zoomLevel * 100.0) + "%");
        }
    }

    void focusCellIfBlueprint(int tabIndex, int col, int row) {
        if (blueprintMode_ && (blueprintPane_ != null)) {
            blueprintPane_.focusCell(tabIndex, col, row);
        }
    }

    void refreshLiveValues(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, boolean active) {
        if (blueprintMode_ && (blueprintPane_ != null)) {
            blueprintPane_.refreshLiveValues(ioMap, active);
        }
    }

    void refreshLocalizedUi() {
        if (blueprintPane_ != null) {
            blueprintPane_.refreshLocalizedUi();
        }
    }
}
