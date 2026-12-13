package ken.mizoguch.ladders;

import java.nio.file.InvalidPathException;
import java.nio.file.Paths;
import java.util.List;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.event.ActionEvent;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TreeItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import ken.mizoguch.console.Console;
import ken.mizoguch.console.ConsoleViewerWindow;

/**
 * Wires stage lifecycle listeners, menus, toolbar actions, IO panel events, ladder tab
 * enhancers/key-filters, and inline command overlay handlers on {@link DesignLaddersController}.
 */
final class LadderDesignEventBinder {

    private final DesignLaddersController c_;
    private ToggleGroup themeToggleGroup_;

    LadderDesignEventBinder(DesignLaddersController controller) {
        c_ = controller;
    }

    void bindEvents() {
        bindStageAndDividerEvents();
        bindFileMenu();
        bindEditMenu();
        bindCommandMenu();
        bindTabMenu();
        bindViewMenu();
        bindToolsMenu();
        bindHelpMenu();
        bindToolBar();
        c_.ioPanel_.bindEvents();
        bindTabLadderEvents();
        c_.commandInput_.bindEvents();
    }

    private void bindStageAndDividerEvents() {
        Stage stage = c_.getStage();
        DesignLaddersController.StageSettings stageSettings = c_.stageSettings_;
        stage.setOnShowing((WindowEvent event) -> {
            stageSettings.setStageMaximized(stageSettings.isStageMaximized(), true);
            if (LadderSettingsStore.isVisibleOnAnyScreen(
                    stageSettings.getStageX(), stageSettings.getStageY(),
                    stageSettings.getStageWidth(), stageSettings.getStageHeight())) {
                stageSettings.setStageX(stageSettings.getStageX(), true);
                stageSettings.setStageY(stageSettings.getStageY(), true);
            }
            stageSettings.setStageWidth(stageSettings.getStageWidth(), true);
            stageSettings.setStageHeight(stageSettings.getStageHeight(), true);
            stageSettings.setRootWidth(stageSettings.getRootWidth(), true);
            stageSettings.setRootHeight(stageSettings.getRootHeight(), true);
            c_.applyTheme(c_.getCurrentTheme());
            c_.isShowing_ = true;
        });
        stage.setOnShown((WindowEvent event) -> {
            stageSettings.setIoLadderDividerPositions(stageSettings.getIoLadderDividerPositions(), true);
            stageSettings.setIoIoDividerPositions(stageSettings.getIoIoDividerPositions(), true);
            c_.applyZoom(c_.getZoomLevel());
            c_.isShown_ = true;
        });
        stage.setOnHiding((WindowEvent event) -> c_.isShowing_ = false);
        stage.setOnHidden((WindowEvent event) -> c_.isShown_ = false);
        stage.maximizedProperty()
                .addListener((ObservableValue<? extends Boolean> observable, Boolean oldValue, Boolean newValue) -> {
                    if (newValue != null) {
                        stageSettings.setStageMaximized(newValue, false);
                        if (!newValue) {
                            stageSettings.setStageWidth(stageSettings.getStageWidth(), false);
                            stageSettings.setStageHeight(stageSettings.getStageHeight(), false);
                        }
                    }
                });
        stage.xProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings.isStageMaximized() && !stage.isMaximized()
                            && !stage.isIconified() && Double.isFinite(stage.getX())) {
                        stageSettings.setStageX(stage.getX(), false);
                    }
                });
        stage.yProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings.isStageMaximized() && !stage.isMaximized()
                            && !stage.isIconified() && Double.isFinite(stage.getY())) {
                        stageSettings.setStageY(stage.getY(), false);
                    }
                });
        stage.widthProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings.isStageMaximized()) {
                        stageSettings.setStageWidth(stage.getWidth(), false);
                        stageSettings.setRootWidth(c_.paneRoot.getWidth(), false);
                    }
                });
        stage.heightProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings.isStageMaximized()) {
                        stageSettings.setStageHeight(stage.getHeight(), false);
                        stageSettings.setRootHeight(c_.paneRoot.getHeight(), false);
                    }
                });
        c_.ioPanel_.attachIoLadderDividerListener();
        c_.splitIoIo.getDividers().get(0).positionProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (newValue != null) {
                        stageSettings.setIoIoDividerPositions(newValue.doubleValue(), false);
                    }
                });
    }

    private void bindFileMenu() {
        List<MenuItem> recentFileMenus = c_.dialogs_.getRecentFileMenus();
        c_.menuFile.setOnShowing(event -> {
            boolean hasRecent = recentFileMenus.stream()
                    .anyMatch(m -> (m.getText() != null) && !m.getText().isEmpty());
            c_.menuFileOpenRecent.setDisable(!hasRecent);
            c_.menuFileRecentClear.setDisable(!hasRecent);
        });
        c_.menuFileNew.setOnAction((ActionEvent event) -> {
            c_.closeCommandInput(false);
            c_.getLadders().fileNew();
        });
        c_.menuFileOpen.setOnAction((ActionEvent event) -> {
            c_.closeCommandInput(false);
            if (c_.getLadders().fileOpen(null)) {
                c_.addRecentFile(c_.getLadders().getFilePath().toString());
            }
        });
        c_.menuFileSave.setOnAction((ActionEvent event) -> {
            if (c_.getLadders().fileSave()) {
                c_.addRecentFile(c_.getLadders().getFilePath().toString());
            }
        });
        c_.menuFileSaveAs.setOnAction((ActionEvent event) -> {
            if (c_.getLadders().fileSaveAs()) {
                c_.addRecentFile(c_.getLadders().getFilePath().toString());
            }
        });
        c_.menuFileExportPdf.setOnAction((ActionEvent event) -> c_.dialogs_.exportPdf());
        c_.menuFileDifference.setOnAction((ActionEvent event) -> c_.dialogs_.openDifferenceDialog());
        for (MenuItem recentFileMenu : recentFileMenus) {
            recentFileMenu.setOnAction((ActionEvent event) -> {
                c_.closeCommandInput(false);
                String pathText = recentFileMenu.getText();
                if ((pathText != null) && !pathText.isEmpty()) {
                    try {
                        if (c_.getLadders().fileOpen(Paths.get(pathText))) {
                            c_.addRecentFile(c_.getLadders().getFilePath().toString());
                        }
                    } catch (InvalidPathException ex) {
                        Console.writeStackTrace(DesignLaddersController.class.getName(), ex);
                    }
                }
            });
        }
        c_.menuFileRecentClear.setOnAction((ActionEvent event) -> {
            for (MenuItem recentFileMenu : recentFileMenus) {
                recentFileMenu.setText("");
            }
            c_.dialogs_.runViewRecentFile();
        });
        c_.menuFileClose.setOnAction((ActionEvent event) -> {
            if (c_.getStage() != null) {
                c_.getStage().hide();
            }
        });
    }

    private void bindEditMenu() {
        c_.menuEdit.setOnShowing(event -> {
            LadderCommand cmd = c_.getLadders().getLadderCommand();
            c_.menuEditUndo.setDisable((cmd == null) || !cmd.canUndo());
            c_.menuEditRedo.setDisable((cmd == null) || !cmd.canRedo());

            LadderPane pane = c_.selectedLadderPane();
            List<LadderGrid> selected = (pane != null) ? pane.getPreviousGrids() : List.of();
            boolean hasSelection = !selected.isEmpty();
            boolean singleCell = (selected.size() == 1)
                    && (selected.get(0).getColumnIndex() > 0)
                    && (selected.get(0).getRowIndex() > 0);
            boolean singleEditableRow = !selected.isEmpty()
                    && (selected.get(selected.size() - 1).getRowIndex() > 0);
            boolean hasGridCell = hasSelection && selected.stream()
                    .anyMatch(g -> (g.getColumnIndex() > 0) && (g.getRowIndex() > 0));
            LadderBlock singleBlock = singleCell ? selected.get(0).getBlock() : null;

            c_.menuEditCut.setDisable(!hasSelection);
            c_.menuEditCopy.setDisable(!hasSelection);
            c_.menuEditPaste.setDisable(!singleCell || (cmd == null) || !cmd.hasCopyBuffer());
            c_.menuEditDelete.setDisable(!hasSelection);
            c_.menuEditBlock.setDisable(!singleCell);
            c_.menuEditInvertBlock.setDisable(!singleCell || !DesignLaddersController.isInvertibleBlock(singleBlock));
            c_.menuEditCycleEdge.setDisable(!singleCell || !DesignLaddersController.isEdgeCyclableBlock(singleBlock));

            boolean canWireLeft = singleCell && (selected.get(0).getColumnIndex() > 1);
            boolean canWireRight = singleCell && (selected.get(0).getColumnIndex() < (pane.getLadder().getColumn() - 1));
            boolean canWireUp = singleCell && (selected.get(0).getColumnIndex() > 1)
                    && (selected.get(0).getRowIndex() > 1);
            boolean canWireDown = singleCell && (selected.get(0).getColumnIndex() > 1)
                    && (selected.get(0).getRowIndex() < (pane.getLadder().getRow() - 1));
            c_.menuEditWireLeft.setDisable(!canWireLeft);
            c_.menuEditWireRight.setDisable(!canWireRight);
            c_.menuEditWireUp.setDisable(!canWireUp);
            c_.menuEditWireDown.setDisable(!canWireDown);
            c_.menuEditWire.setDisable(!canWireLeft && !canWireRight && !canWireUp && !canWireDown);

            c_.menuEditInsertRow.setDisable(!singleEditableRow);
            c_.menuEditDeleteRow.setDisable(!singleEditableRow || (pane.getLadder().getRow() <= 2));
            boolean cycling = c_.getLadders().isCycling();
            c_.menuEditInsertColumn.setDisable(cycling || (pane == null)
                    || (pane.getLadder().getColumn() >= LadderCommand.MAX_GRID_COLUMNS));
            c_.menuEditDeleteColumn.setDisable(cycling || !singleCell
                    || (pane.getLadder().getColumn() <= LadderCommand.MIN_GRID_COLUMNS));

            TreeItem<LadderTreeTableIo> treeSel = c_.treeTableIo.getSelectionModel().getSelectedItem();
            boolean canFindTreeIo = c_.treeTableIo.isFocused() && (treeSel != null)
                    && (treeSel.getParent() != null) && (treeSel.getParent().getParent() != null);
            c_.menuEditFindUsages.setDisable(!hasGridCell && !canFindTreeIo);
            c_.menuEditFindAddress.setDisable(c_.tabLadder.getTabs().isEmpty());
            c_.menuEditReplaceAddress.setDisable(cycling || c_.tabLadder.getTabs().isEmpty());
        });
        c_.menuEdit.setOnHidden(event -> {
            c_.menuEditUndo.setDisable(false);
            c_.menuEditRedo.setDisable(false);
            c_.menuEditCut.setDisable(false);
            c_.menuEditCopy.setDisable(false);
            c_.menuEditPaste.setDisable(false);
            c_.menuEditDelete.setDisable(false);
            c_.menuEditBlock.setDisable(false);
            c_.menuEditInvertBlock.setDisable(false);
            c_.menuEditCycleEdge.setDisable(false);
            c_.menuEditWire.setDisable(false);
            c_.menuEditWireLeft.setDisable(false);
            c_.menuEditWireRight.setDisable(false);
            c_.menuEditWireUp.setDisable(false);
            c_.menuEditWireDown.setDisable(false);
            c_.menuEditInsertRow.setDisable(false);
            c_.menuEditDeleteRow.setDisable(false);
            c_.menuEditInsertColumn.setDisable(false);
            c_.menuEditDeleteColumn.setDisable(false);
            c_.menuEditFindUsages.setDisable(false);
            c_.menuEditFindAddress.setDisable(false);
            c_.menuEditReplaceAddress.setDisable(false);
        });
        c_.menuEditUndo.setOnAction((ActionEvent event) -> {
            c_.closeCommandInput(false);
            Tab tab = c_.selectedTab();
            LadderPane pane = c_.selectedLadderPane();
            c_.getLadders().undo(tab, pane);
            c_.scheduleBlueprintRebuild();
        });
        c_.menuEditRedo.setOnAction((ActionEvent event) -> {
            c_.closeCommandInput(false);
            Tab tab = c_.selectedTab();
            LadderPane pane = c_.selectedLadderPane();
            c_.getLadders().redo(tab, pane);
            c_.scheduleBlueprintRebuild();
        });
        c_.menuEditCut.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.X, false, true, false));
        c_.menuEditCopy.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.C, false, true, false));
        c_.menuEditPaste.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.V, false, true, false));
        c_.menuEditDelete.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.DELETE, false, false, false));
        c_.menuEditBlock.setOnAction((ActionEvent event) -> {
            Tab tab = c_.selectedTab();
            LadderPane pane = c_.selectedLadderPane();
            if ((tab != null) && (tab.getContent() instanceof ScrollPane scrollPane) && (pane != null)
                    && (pane.getPreviousGrids().size() == 1)) {
                LadderGrid grid = pane.getPreviousGrids().get(0);
                if (grid.getBlock() == LadderBlock.SCRIPT) {
                    c_.openScriptEditorDialog(pane, scrollPane, grid);
                } else {
                    c_.showCommandInput(pane, scrollPane, LadderPane.formatGridCommand(grid), true, null);
                }
            }
        });
        c_.menuEditInvertBlock.setOnAction((ActionEvent event) -> c_.invertSelectedBlockInActivePane());
        c_.menuEditCycleEdge.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.SLASH, false, true, false));
        c_.menuEditWireLeft.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.LEFT, false, true, false));
        c_.menuEditWireRight.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.RIGHT, false, true, false));
        c_.menuEditWireUp.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.UP, false, true, false));
        c_.menuEditWireDown.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.DOWN, false, true, false));
        c_.menuEditInsertRow.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.INSERT, true, false, false));
        c_.menuEditDeleteRow.setOnAction((ActionEvent event) -> c_.dispatchPaneKey(KeyCode.DELETE, true, false, false));
        c_.menuEditInsertColumn.setOnAction((ActionEvent event) -> {
            Tab tab = c_.selectedTab();
            LadderPane pane = c_.selectedLadderPane();
            if ((tab != null) && (tab.getContent() instanceof ScrollPane scrollPane) && (pane != null)) {
                LadderGrid grid = pane.getPreviousGrids().isEmpty()
                        ? null
                        : pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1);
                c_.insertColumnInActivePane(pane, scrollPane, grid);
            }
        });
        c_.menuEditDeleteColumn.setOnAction((ActionEvent event) -> {
            Tab tab = c_.selectedTab();
            LadderPane pane = c_.selectedLadderPane();
            if ((tab != null) && (tab.getContent() instanceof ScrollPane scrollPane) && (pane != null)
                    && !pane.getPreviousGrids().isEmpty()) {
                LadderGrid grid = pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1);
                c_.deleteColumnInActivePane(pane, scrollPane, grid);
            }
        });
        c_.menuEditFindUsages.setOnAction((ActionEvent event) -> {
            if (!c_.treeTableIo.isFocused() || !c_.findSelectedTreeTableIo()) {
                c_.dispatchPaneKey(KeyCode.F, false, true, false);
            }
        });
        c_.menuEditFindAddress.setOnAction((ActionEvent event) -> c_.dialogs_.promptFindAddress());
        c_.menuEditReplaceAddress.setOnAction((ActionEvent event) -> c_.openReplaceAddressDialog(null));
    }

    private void bindCommandMenu() {
        c_.commandInput_.populateCommandMenu();
        c_.menuCommand.setOnShowing(event -> c_.commandInput_.updateCommandMenuEnablement());
    }

    private void bindTabMenu() {
        c_.menuTab.setOnShowing(event -> {
            int count = c_.tabLadder.getTabs().size();
            int selIdx = c_.tabLadder.getSelectionModel().getSelectedIndex();
            boolean cycling = c_.getLadders().isCycling();

            c_.menuTabDuplicate.setDisable(cycling || (selIdx < 0));
            c_.menuTabClose.setDisable(cycling || (count <= 0) || (selIdx < 0));
            c_.menuTabRename.setDisable(selIdx < 0);
            c_.menuTabGridSize.setDisable(cycling || (selIdx < 0));
            c_.menuTabMoveLeft.setDisable(cycling || (selIdx <= 0));
            c_.menuTabMoveRight.setDisable(cycling || (selIdx < 0) || (selIdx >= (count - 1)));
            c_.menuTabPrevious.setDisable(count <= 1);
            c_.menuTabNext.setDisable(count <= 1);
        });
        c_.menuTab.setOnHidden(event -> {
            boolean cycling = c_.getLadders().isCycling();
            c_.menuTabDuplicate.setDisable(cycling);
            c_.menuTabClose.setDisable(cycling);
            c_.menuTabRename.setDisable(false);
            c_.menuTabGridSize.setDisable(cycling);
            c_.menuTabMoveLeft.setDisable(cycling);
            c_.menuTabMoveRight.setDisable(cycling);
            c_.menuTabPrevious.setDisable(false);
            c_.menuTabNext.setDisable(false);
        });
        c_.menuTabNew.setOnAction((ActionEvent event) -> c_.getLadders().ladderNewTab());
        c_.menuTabDuplicate.setOnAction((ActionEvent event) -> {
            c_.closeCommandInput(false);
            LadderPane pane = c_.selectedLadderPane();
            if (!c_.getLadders().isCycling() && (pane != null)) {
                c_.getLadders().ladderDuplicateTab(pane);
            }
        });
        c_.menuTabClose.setOnAction((ActionEvent event) -> {
            c_.closeCommandInput(false);
            if (!c_.getLadders().isCycling() && (c_.selectedTab() != null)) {
                c_.getLadders().ladderRemoveTab(c_.tabLadder.getSelectionModel().getSelectedIndex());
            }
        });
        c_.menuTabRename.setOnAction((ActionEvent event) -> {
            LadderPane pane = c_.selectedLadderPane();
            if (pane != null) {
                c_.getLadders().ladderChangeTabName(pane);
            }
        });
        c_.menuTabGridSize.setOnAction((ActionEvent event) -> c_.promptTabGridSize(c_.selectedLadderPane()));
        c_.menuTabMoveLeft.setOnAction((ActionEvent event) -> {
            LadderPane pane = c_.selectedLadderPane();
            if (!c_.getLadders().isCycling() && (pane != null)) {
                c_.getLadders().ladderMoveLeft(pane.getLadder());
            }
        });
        c_.menuTabMoveRight.setOnAction((ActionEvent event) -> {
            LadderPane pane = c_.selectedLadderPane();
            if (!c_.getLadders().isCycling() && (pane != null)) {
                c_.getLadders().ladderMoveRight(pane.getLadder());
            }
        });
        c_.menuTabPrevious.setOnAction((ActionEvent event) -> {
            if (c_.tabLadder.getTabs().size() > 1) {
                c_.getLadders().ladderChangeSelectPrevious(c_.tabLadder);
            }
        });
        c_.menuTabNext.setOnAction((ActionEvent event) -> {
            if (c_.tabLadder.getTabs().size() > 1) {
                c_.getLadders().ladderChangeSelectNext(c_.tabLadder);
            }
        });
    }

    private void bindViewMenu() {
        c_.menuView.setOnShowing(event -> {
            boolean ioVisible = c_.splitIoLadder.getItems().contains(c_.splitIoIo);
            boolean hasIoRoots = (c_.treeTableIo.getRoot() != null)
                    && !c_.treeTableIo.getRoot().getChildren().isEmpty();
            c_.menuViewToolbar.setSelected(c_.isToolbarVisible());
            c_.menuViewIoPanel.setSelected(ioVisible);
            c_.menuViewStatusBar.setSelected(c_.statusBar.isVisible());
            if (c_.menuViewBlueprint != null) {
                c_.menuViewBlueprint.setSelected(c_.isBlueprintMode());
            }
            c_.menuViewZoomIn.setDisable(c_.getZoomLevel() >= LadderSettingsStore.MAX_ZOOM - 1e-6);
            c_.menuViewZoomOut.setDisable(c_.getZoomLevel() <= LadderSettingsStore.MIN_ZOOM + 1e-6);
            c_.menuViewZoomReset.setDisable(Math.abs(c_.getZoomLevel() - LadderSettingsStore.DEFAULT_ZOOM) < 1e-6);
            c_.menuViewExpandAllIo.setDisable(!ioVisible || !hasIoRoots);
            c_.menuViewCollapseAllIo.setDisable(!ioVisible || !hasIoRoots);
            c_.menuViewClearFindResults.setDisable(c_.tableIo.getItems().isEmpty());
            c_.localization_.updateLanguageMenuSelection();
        });
        c_.menuViewToolbar.setOnAction((ActionEvent event) -> c_.setToolbarVisible(c_.menuViewToolbar.isSelected()));
        c_.menuViewIoPanel.setOnAction((ActionEvent event) -> c_.setIoPanelVisible(c_.menuViewIoPanel.isSelected()));
        c_.menuViewStatusBar.setOnAction(
                (ActionEvent event) -> c_.setStatusBarVisible(c_.menuViewStatusBar.isSelected()));
        if (c_.menuViewBlueprint != null) {
            c_.menuViewBlueprint.setOnAction(
                    (ActionEvent event) -> c_.setBlueprintMode(c_.menuViewBlueprint.isSelected()));
        }
        c_.menuViewZoomIn.setOnAction((ActionEvent event) -> c_.applyZoom(c_.getZoomLevel() + 0.1));
        c_.menuViewZoomOut.setOnAction((ActionEvent event) -> c_.applyZoom(c_.getZoomLevel() - 0.1));
        c_.menuViewZoomReset.setOnAction((ActionEvent event) -> c_.applyZoom(LadderSettingsStore.DEFAULT_ZOOM));
        c_.menuViewExpandAllIo.setOnAction((ActionEvent event) -> c_.setAllIoExpanded(true));
        c_.menuViewCollapseAllIo.setOnAction((ActionEvent event) -> c_.setAllIoExpanded(false));
        c_.menuViewClearFindResults.setOnAction((ActionEvent event) -> c_.tableIo.getItems().clear());

        themeToggleGroup_ = new ToggleGroup();
        c_.menuViewThemeLight.setToggleGroup(themeToggleGroup_);
        c_.menuViewThemeDark.setToggleGroup(themeToggleGroup_);
        c_.menuViewThemeLight.setOnAction((ActionEvent event) -> c_.applyTheme(LadderTheme.LIGHT));
        c_.menuViewThemeDark.setOnAction((ActionEvent event) -> c_.applyTheme(LadderTheme.DARK));
        c_.menuViewConsole.setOnAction((ActionEvent event) -> ConsoleViewerWindow.show(
                c_.getStage(), c_.getIcons(), c_.getThemeStylesheetUrl()));
        c_.localization_.setupLanguageMenu();
    }

    private void bindToolsMenu() {
        c_.menuTools.setOnShowing(event -> {
            boolean cycling = c_.getLadders().isCycling();
            c_.menuToolsRun.setDisable(cycling);
            c_.menuToolsStop.setDisable(!cycling);
            c_.menuToolsStep.setDisable(cycling);
            c_.menuToolsToggleValue.setDisable(!c_.canToggleSelectedBlockValue());
            c_.menuToolsUnusedIo.setDisable(cycling);
            c_.menuToolsScriptEnable.setSelected(c_.getLadders().isScriptEnable());
        });
        c_.menuTools.setOnHidden(event -> {
            c_.menuToolsToggleValue.setDisable(false);
            c_.menuToolsUnusedIo.setDisable(false);
        });
        c_.menuToolsConnect.setOnAction((ActionEvent event) -> c_.getLadders().connectLadder());
        c_.menuToolsRun.setOnAction((ActionEvent event) -> {
            Ladders ladders = c_.getLadders();
            if (!ladders.isCycling() && ((ladders.getLadders() == null) || ladders.needsReconnect())
                    && !ladders.connectLadder()) {
                return;
            }
            ladders.runStartLadder();
        });
        c_.menuToolsStop.setOnAction((ActionEvent event) -> c_.getLadders().stopLadder());
        c_.menuToolsStep.setOnAction((ActionEvent event) -> c_.getLadders().stepLadder());
        c_.menuToolsToggleValue.setOnAction((ActionEvent event) -> c_.toggleSelectedBlockValue());
        c_.menuToolsResetAllIo.setOnAction((ActionEvent event) -> c_.getLadders().resetAllIo());
        c_.menuToolsResetCycleStats.setOnAction((ActionEvent event) -> c_.getLadders().resetCycleStatistics());
        c_.menuToolsDiagnostics.setOnAction((ActionEvent event) -> LadderIoToolsDialogs.showDiagnosticsDialog(
                c_.getStage(), c_.getIcons(), c_.getCurrentTheme(), c_.getLadders(), c_::jumpToCellInActiveView));
        c_.menuToolsUnusedIo.setOnAction((ActionEvent event) -> {
            LadderIoToolsDialogs.showUnusedIoDialog(
                    c_.getStage(), c_.getIcons(), c_.getCurrentTheme(), c_.getLadders());
            c_.refreshIoFilter();
        });
        c_.menuToolsSoemMonitor.setOnAction((ActionEvent event) -> SoemMonitorDialog.show(
                c_.getStage(), c_.getIcons(), c_.getCurrentTheme(), c_.getLadders()));
        c_.menuToolsIdealCycleTime.setOnAction((ActionEvent event) -> c_.dialogs_.promptIdealCycleTime());
        c_.menuToolsHistoryLimit.setOnAction((ActionEvent event) -> c_.dialogs_.promptHistoryLimit());
        c_.menuToolsScriptEnable.setOnAction(
                (ActionEvent event) -> c_.getLadders().setScriptEnable(c_.menuToolsScriptEnable.isSelected()));
    }

    private void bindHelpMenu() {
        c_.menuHelpShortcuts.setOnAction((ActionEvent event) -> LadderHelpDialogs.showShortcutsDialog(
                c_.getStage(), c_.getIcons(), c_.getCurrentTheme()));
        c_.menuHelpCommands.setOnAction((ActionEvent event) -> LadderHelpDialogs.showCommandReferenceDialog(
                c_.getStage(), c_.getIcons(), c_.getCurrentTheme()));
        c_.menuHelpLicenses.setOnAction((ActionEvent event) -> {
            if (c_.getStageSettingsPlugin() != null) {
                c_.getStageSettingsPlugin().showLicenses();
            } else {
                LadderHelpDialogs.showLicensesDialog(c_.getStage(), c_.getIcons(), c_.getCurrentTheme());
            }
        });
        c_.menuHelpAbout.setOnAction((ActionEvent event) -> LadderHelpDialogs.showAboutDialog(
                c_.getStage(), c_.getIcons(), c_.getCurrentTheme()));
    }

    private void bindToolBar() {
        c_.btnToolNew.setOnAction(e -> c_.menuFileNew.fire());
        c_.btnToolOpen.setOnAction(e -> c_.menuFileOpen.fire());
        c_.btnToolSave.setOnAction(e -> c_.menuFileSave.fire());
        c_.btnToolUndo.setOnAction(e -> c_.menuEditUndo.fire());
        c_.btnToolRedo.setOnAction(e -> c_.menuEditRedo.fire());
        c_.btnToolConnect.setOnAction(e -> c_.menuToolsConnect.fire());
        c_.btnToolRun.setOnAction(e -> c_.menuToolsRun.fire());
        c_.btnToolStop.setOnAction(e -> c_.menuToolsStop.fire());
        if (c_.btnToolStep != null) {
            c_.btnToolStep.setOnAction(e -> c_.menuToolsStep.fire());
        }
        if (c_.btnToolResetIo != null) {
            c_.btnToolResetIo.setOnAction(e -> c_.menuToolsResetAllIo.fire());
        }
        if (c_.btnToolBlueprint != null) {
            c_.btnToolBlueprint.setOnAction(e -> c_.setBlueprintMode(c_.btnToolBlueprint.isSelected()));
        }
        c_.btnToolZoomOut.setOnAction(e -> c_.applyZoom(c_.getZoomLevel() - 0.1));
        c_.btnToolZoomIn.setOnAction(e -> c_.applyZoom(c_.getZoomLevel() + 0.1));
        c_.btnToolZoomReset.setOnAction(e -> c_.applyZoom(LadderSettingsStore.DEFAULT_ZOOM));
        c_.btnToolTheme.setOnAction(e -> c_.applyTheme(
                (c_.getCurrentTheme() == LadderTheme.DARK) ? LadderTheme.LIGHT : LadderTheme.DARK));
        c_.btnToolConsole.setOnAction(e -> c_.menuViewConsole.fire());
    }

    private void bindTabLadderEvents() {
        c_.tabLadder.getTabs().addListener((ListChangeListener<Tab>) change -> {
            while (change.next()) {
                if (change.wasAdded()) {
                    for (Tab addedTab : change.getAddedSubList()) {
                        attachTabEnhancements(addedTab);
                    }
                }
            }
            c_.scheduleBlueprintRebuild();
        });
        for (Tab existingTab : c_.tabLadder.getTabs()) {
            attachTabEnhancements(existingTab);
        }
        c_.tabLadder.addEventFilter(ScrollEvent.SCROLL, (ScrollEvent event) -> {
            if (event.isControlDown() || event.isShortcutDown()) {
                double delta = (event.getDeltaY() > 0.0) ? 0.1 : ((event.getDeltaY() < 0.0) ? -0.1 : 0.0);
                if (delta != 0.0) {
                    c_.applyZoom(c_.getZoomLevel() + delta);
                    event.consume();
                }
            }
        });
        c_.tabLadder.addEventFilter(KeyEvent.KEY_PRESSED, (KeyEvent event) -> {
            if ((c_.tabLadder.getSelectionModel().getSelectedItem() != null) && c_.getLadders().isEditorKey(event)) {
                event.consume();
                ScrollPane scrollPane = (ScrollPane) c_.tabLadder.getSelectionModel().getSelectedItem().getContent();
                LadderPane pane = (LadderPane) scrollPane.getContent();
                c_.getLadders().onKeyPressed(pane, event, scrollPane);
            }
        });
        c_.tabLadder.addEventFilter(KeyEvent.KEY_TYPED, (KeyEvent event) -> {
            if (c_.tabLadder.getSelectionModel().getSelectedItem() != null) {
                ScrollPane scrollPane = (ScrollPane) c_.tabLadder.getSelectionModel().getSelectedItem().getContent();
                LadderPane pane = (LadderPane) scrollPane.getContent();
                if (c_.getLadders().onKeyTyped(pane, event, scrollPane)) {
                    event.consume();
                }
            }
        });
        c_.tabLadder.addEventFilter(MouseEvent.MOUSE_PRESSED, (MouseEvent event) -> {
            if (c_.isCommandInputActive()) {
                c_.closeCommandInput(false);
            }
        });
        c_.tabLadder.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (c_.isCommandInputActive()) {
                c_.closeCommandInput(false);
            }
            c_.scheduleBlueprintRebuild();
        });
    }

    private void attachTabEnhancements(Tab tab) {
        if (tab == null) {
            return;
        }
        ContextMenu placeholder = new ContextMenu();
        placeholder.setOnShowing(e -> {
            ContextMenu built = LadderContextMenuBuilder.buildTabContextMenu(
                    c_, c_.getLadders(), c_.tabLadder, tab);
            placeholder.getItems().setAll(built.getItems());
        });
        tab.setContextMenu(placeholder);
        if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane)) {
            if (Math.abs(c_.getZoomLevel() - LadderSettingsStore.DEFAULT_ZOOM) > 1e-6) {
                pane.applyZoom(c_.getZoomLevel(), sp);
            }
        }
    }
}
