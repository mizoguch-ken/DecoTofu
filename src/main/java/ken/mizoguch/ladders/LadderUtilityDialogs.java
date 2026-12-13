package ken.mizoguch.ladders;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;

/**
 * Handles modal utility dialogs (script editor, replace address, grid size, find,
 * cycle-time/history prompts, diff comparison, PDF export), recent file list, and
 * settings persistence for {@link DesignLaddersController}.
 */
final class LadderUtilityDialogs {

    private final DesignLaddersController c_;
    private List<MenuItem> recentFileMenus_ = List.of();
    private DesignLaddersDifferenceController activeDiffController_;
    private LadderPdfOptions lastPdfOptions_ = LadderPdfOptions.DEFAULT;

    LadderUtilityDialogs(DesignLaddersController controller) {
        c_ = controller;
    }

    void setRecentFileMenus(List<MenuItem> recentFileMenus) {
        recentFileMenus_ = (recentFileMenus != null) ? recentFileMenus : List.of();
    }

    List<MenuItem> getRecentFileMenus() {
        return recentFileMenus_;
    }

    void applyThemeToActiveDiff(LadderTheme theme) {
        if (activeDiffController_ != null) {
            activeDiffController_.applyTheme(theme);
        }
    }

    boolean openScriptEditorDialog(LadderPane pane, ScrollPane scrollPane, LadderGrid grid) {
        Ladders ladders = c_.getLadders();
        if ((pane == null) || (grid == null) || (ladders == null) || ladders.isCycling()) {
            return false;
        }
        c_.closeCommandInput(false);
        String initialAddr = (grid.getAddress() != null) ? grid.getAddress() : "";
        String initialScript = (grid.getBlockScript() != null) ? grid.getBlockScript() : "";
        String initialComment = "";
        if (!initialAddr.isEmpty()) {
            int idx = initialAddr.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                    ? pane.getLadder().getIdx()
                    : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
            if (ladders.isComment(idx, initialAddr)) {
                initialComment = ladders.getComment(idx, initialAddr);
            }
        }
        Optional<LadderScriptEditorDialog.Result> res = LadderScriptEditorDialog.show(
                c_.getStage(), c_.getIcons(), c_.getCurrentTheme(), initialAddr, initialScript, initialComment);
        if (c_.getStage() != null) {
            c_.getStage().requestFocus();
        }
        if (res.isPresent()) {
            LadderScriptEditorDialog.Result r = res.get();
            if (pane.applyScriptBlock(grid, scrollPane, r.address(), r.script(), r.comment())) {
                c_.markPaneEdited(pane);
                c_.refreshIoFilter();
                c_.scheduleBlueprintRebuild();
                return true;
            }
        }
        return false;
    }

    void openReplaceAddressDialog(String initialFind) {
        Ladders ladders = c_.getLadders();
        if (ladders.isCycling()) {
            return;
        }
        c_.closeCommandInput(false);
        LadderIoToolsDialogs.showReplaceAddressDialog(
                c_.getStage(), c_.getIcons(), c_.getCurrentTheme(), ladders, c_.selectedTab(), initialFind);
        c_.refreshIoFilter();
        c_.scheduleBlueprintRebuild();
    }

    void promptTabGridSize(LadderPane pane) {
        Ladders ladders = c_.getLadders();
        if ((pane == null) || ladders.isCycling()) {
            return;
        }
        Ladder ladder = pane.getLadder();
        int curCols = ladder.getColumn();
        int curRows = ladder.getRow();

        Dialog<int[]> dialog = new Dialog<>();
        if (c_.getStage() != null) {
            dialog.initOwner(c_.getStage());
        }
        if ((c_.getIcons() != null) && !c_.getIcons().isEmpty() && (dialog.getDialogPane().getScene() != null)
                && (dialog.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(c_.getIcons());
        }
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), c_.getCurrentTheme());
        dialog.setTitle(I18n.get("ladder.dialog.gridSize.title"));

        ButtonType okType = new ButtonType(I18n.get("ladder.input.ok"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelType = new ButtonType(I18n.get("ladder.input.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(okType, cancelType);

        Spinner<Integer> spCols = new Spinner<>(LadderCommand.MIN_GRID_COLUMNS, LadderCommand.MAX_GRID_COLUMNS,
                Math.max(LadderCommand.MIN_GRID_COLUMNS, Math.min(LadderCommand.MAX_GRID_COLUMNS, curCols)));
        spCols.setEditable(true);
        Spinner<Integer> spRows = new Spinner<>(2, 500, Math.max(2, curRows));
        spRows.setEditable(true);

        GridPane gridPane = new GridPane();
        gridPane.setHgap(10.0);
        gridPane.setVgap(10.0);
        gridPane.setPadding(new Insets(12.0));
        gridPane.add(new Label(I18n.get("ladder.dialog.gridSize.columns")), 0, 0);
        gridPane.add(spCols, 1, 0);
        gridPane.add(new Label(I18n.get("ladder.dialog.gridSize.rows")), 0, 1);
        gridPane.add(spRows, 1, 1);

        dialog.getDialogPane().setContent(gridPane);
        dialog.setResultConverter(btn -> (btn == okType)
                ? new int[] { spCols.getValue(), spRows.getValue() }
                : null);

        Optional<int[]> res = dialog.showAndWait();
        if (c_.getStage() != null) {
            c_.getStage().requestFocus();
        }
        res.ifPresent(dims -> {
            int targetCols = dims[0];
            int targetRows = dims[1];
            boolean edited = false;
            LadderCommand cmd = ladders.getLadderCommand();
            while (ladder.getColumn() < targetCols) {
                if (!cmd.ladderInsertColumn(pane, null)) {
                    break;
                }
                edited = true;
            }
            while ((ladder.getColumn() > targetCols) && (ladder.getColumn() > LadderCommand.MIN_GRID_COLUMNS)) {
                LadderGrid lastCol = ladder.findGrid(ladder.getColumn() - 1, Math.max(1, ladder.getRow() - 1));
                if (!cmd.ladderRemoveColumn(pane, lastCol)) {
                    break;
                }
                edited = true;
            }
            while (ladder.getRow() < targetRows) {
                if (!cmd.ladderInsertRow(pane, null)) {
                    break;
                }
                edited = true;
            }
            while ((ladder.getRow() > targetRows) && (ladder.getRow() > 2)) {
                LadderGrid lastRow = ladder.findGrid(0, ladder.getRow() - 1);
                if (!cmd.ladderRemoveRow(pane, lastRow)) {
                    break;
                }
                edited = true;
            }
            if (edited) {
                pane.applyZoom(c_.getZoomLevel(), pane.findOwningScrollPane());
                c_.markPaneEdited(pane);
            }
        });
    }

    private TextInputDialog createUtilityInputDialog(String title, String contentText, String initialValue) {
        TextInputDialog dialog = new TextInputDialog(initialValue);
        dialog.initOwner(c_.getStage());
        dialog.initStyle(StageStyle.UTILITY);
        if ((c_.getIcons() != null) && !c_.getIcons().isEmpty()) {
            ((Stage) dialog.getDialogPane().getScene().getWindow()).getIcons().addAll(c_.getIcons());
        }
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setContentText(contentText);
        dialog.setGraphic(null);
        return dialog;
    }

    void promptFindAddress() {
        Optional<String> result = createUtilityInputDialog(
                I18n.get("ladder.dialog.findAddress.title"),
                I18n.get("ladder.dialog.findAddress.prompt"),
                "").showAndWait();
        if (c_.getStage() != null) {
            c_.getStage().requestFocus();
        }
        result.ifPresent(c_.ioPanel_::findBlocksByQuery);
    }

    void promptIdealCycleTime() {
        Ladders ladders = c_.getLadders();
        Optional<String> result = createUtilityInputDialog(
                I18n.get("ladder.dialog.idealCycleTime.title"),
                I18n.get("ladder.dialog.idealCycleTime.prompt"),
                Long.toString(ladders.getIdealCycleTime())).showAndWait();
        if (c_.getStage() != null) {
            c_.getStage().requestFocus();
        }
        result.ifPresent(text -> {
            Long parsed = DesignLaddersController.parseIdealCycleTime(text);
            if (parsed != null) {
                ladders.setIdealCycleTime(parsed);
            } else {
                String msg = I18n.get("log.ladder.invalidIdealCycleTime", text);
                Console.write(DesignLaddersController.class.getName(), msg, true);
                ladders.reportError(msg);
            }
        });
    }

    void promptHistoryLimit() {
        Ladders ladders = c_.getLadders();
        Optional<String> result = createUtilityInputDialog(
                I18n.get("ladder.dialog.historyLimit.title"),
                I18n.get("ladder.dialog.historyLimit.prompt"),
                Integer.toString(ladders.getHistoryGeneration())).showAndWait();
        if (c_.getStage() != null) {
            c_.getStage().requestFocus();
        }
        result.ifPresent(text -> {
            Integer parsed = DesignLaddersController.parseHistoryLimit(text);
            if (parsed != null) {
                ladders.setHistoryGeneration(parsed);
            } else {
                String msg = I18n.get("log.ladder.invalidHistoryLimit", text);
                Console.write(DesignLaddersController.class.getName(), msg, true);
                ladders.reportError(msg);
            }
        });
    }

    void exportPdf() {
        Optional<LadderPdfOptions> opts = PdfExportOptionsDialog.show(
                c_.getStage(), c_.getIcons(), c_.getCurrentTheme(), lastPdfOptions_);
        if (opts.isPresent()) {
            lastPdfOptions_ = opts.get();
            c_.getLadders().exportPdf(lastPdfOptions_);
        }
    }

    void openDifferenceDialog() {
        Ladders ladders = c_.getLadders();
        try {
            File fcfile = ladders.getFileStore()
                    .getFileChooser(I18n.get("ladder.fileFilter.json"), "*.json", null)
                    .showOpenDialog(c_.getStage());
            if (fcfile != null) {
                Path file = fcfile.toPath();
                LadderJson originalJson = ladders.ladderJsonOpen(file);
                if (originalJson != null) {
                    Stage stage = new Stage(StageStyle.DECORATED);
                    FXMLLoader loader = new FXMLLoader(
                            DesignLaddersController.class.getClassLoader()
                                    .getResource("fxml/DesignLaddersDifference.fxml"));
                    Parent root = (Parent) loader.load();
                    DesignLaddersDifferenceController ladderDifferenceController = (DesignLaddersDifferenceController) loader
                            .getController();
                    stage.setScene(new Scene(root));
                    if ((c_.getIcons() != null) && !c_.getIcons().isEmpty()) {
                        stage.getIcons().addAll(c_.getIcons());
                    }
                    activeDiffController_ = ladderDifferenceController;
                    ladderDifferenceController.startUp(stage, ladders);
                    try {
                        ladderDifferenceController.diffarence(originalJson, file,
                                ladders.ladderJsonSave(c_.tabLadder), ladders.getFilePath());
                        stage.setTitle(I18n.get("ladder.diff.title"));
                        stage.showAndWait();
                    } finally {
                        activeDiffController_ = null;
                        ladderDifferenceController.cleanUp();
                    }
                }
            }
        } catch (IOException ex) {
            Console.writeStackTrace(DesignLaddersController.class.getName(), ex);
        }
    }

    void addRecentFile(String filename) {
        if ((filename != null) && !filename.isEmpty()) {
            List<String> recent = new ArrayList<>();
            recent.add(filename);
            for (MenuItem recentFileMenu : recentFileMenus_) {
                String existing = recentFileMenu.getText();
                if ((existing != null) && !existing.isEmpty() && !existing.equals(filename)) {
                    recent.add(existing);
                    if (recent.size() >= recentFileMenus_.size()) {
                        break;
                    }
                }
            }
            for (int i = 0; i < recentFileMenus_.size(); i++) {
                recentFileMenus_.get(i).setText((i < recent.size()) ? recent.get(i) : "");
            }
            runViewRecentFile();
        }
    }

    void runViewRecentFile() {
        if (Platform.isFxApplicationThread()) {
            viewRecentFile();
        } else {
            Platform.runLater(this::viewRecentFile);
        }
    }

    private void viewRecentFile() {
        boolean hasRecent = false;
        for (MenuItem recentFileMenu : recentFileMenus_) {
            String text = recentFileMenu.getText();
            boolean visible = (text != null) && !text.isEmpty();
            recentFileMenu.setVisible(visible);
            if (visible) {
                hasRecent = true;
            }
        }
        if (c_.menuFileOpenRecent != null) {
            c_.menuFileOpenRecent.setDisable(!hasRecent);
        }
        if (c_.menuFileRecentSeparator != null) {
            c_.menuFileRecentSeparator.setVisible(hasRecent);
        }
        if (c_.menuFileRecentClear != null) {
            c_.menuFileRecentClear.setDisable(!hasRecent);
        }
    }

    void initProperties() {
        DesignLaddersController.StageSettings stageSettings = c_.stageSettings_;
        stageSettings.setStageMaximized(false, true);
        stageSettings.setStageX(Double.NaN, false);
        stageSettings.setStageY(Double.NaN, false);
        stageSettings.setStageWidth(640.0, true);
        stageSettings.setStageHeight(480.0, true);
        stageSettings.setRootWidth(640.0, true);
        stageSettings.setRootHeight(480.0, true);
        stageSettings.setIoLadderDividerPositions(0.382, true);
        stageSettings.setIoIoDividerPositions(0.618, true);

        c_.setHistoryGeneration(-1);
        c_.statusBar_.resetIdealCycleTimeRaw();

        c_.setCurrentThemeRaw(LadderTheme.LIGHT);
        c_.setZoomLevelRaw(LadderSettingsStore.DEFAULT_ZOOM);
        c_.setToolbarVisibleRaw(true);
        c_.blueprint_.setBlueprintModeFlag(false);

        c_.getLadders().setScriptEnable(true);
        if (c_.menuToolsScriptEnable != null) {
            c_.menuToolsScriptEnable.setSelected(true);
        }
        if (c_.menuViewToolbar != null) {
            c_.menuViewToolbar.setSelected(true);
        }
        if (c_.menuViewIoPanel != null) {
            c_.menuViewIoPanel.setSelected(true);
        }
        if (c_.menuViewStatusBar != null) {
            c_.menuViewStatusBar.setSelected(true);
        }
        if (c_.menuViewBlueprint != null) {
            c_.menuViewBlueprint.setSelected(false);
        }
        if (c_.btnToolBlueprint != null) {
            c_.btnToolBlueprint.setSelected(false);
        }

        for (MenuItem recentFileMenu : recentFileMenus_) {
            recentFileMenu.setText("");
        }
    }

    boolean loadProperties(Path propertyFile) {
        DesignLaddersController.StageSettings stageSettings = c_.stageSettings_;
        LadderSettingsStore.LoadResult loaded = LadderSettingsStore.load(propertyFile, recentFileMenus_.size());
        if (loaded.loaded()) {
            LadderSettingsStore.Settings s = loaded.settings();
            stageSettings.setStageMaximized(s.stageMaximized, true);
            stageSettings.setStageX(s.stageX, false);
            stageSettings.setStageY(s.stageY, false);
            stageSettings.setStageWidth(s.stageWidth, true);
            stageSettings.setStageHeight(s.stageHeight, true);
            stageSettings.setRootWidth(s.rootWidth, true);
            stageSettings.setRootHeight(s.rootHeight, true);
            stageSettings.setIoLadderDividerPositions(s.dividerIoLadder, true);
            stageSettings.setIoIoDividerPositions(s.dividerIoIo, true);
            c_.getLadders().setWorkFilePath(s.workFilePath);

            c_.getLadders().setHistoryGeneration(s.historyGeneration);
            c_.getLadders().setIdealCycleTime(s.idealCycleTime);
            c_.getLadders().setScriptEnable(s.scriptEnable);

            c_.setCurrentThemeRaw((s.theme != null) ? s.theme : LadderTheme.LIGHT);
            c_.setZoomLevelRaw(LadderSettingsStore.clampZoom(s.zoomLevel));
            c_.setToolbarVisibleRaw(s.viewToolbar);
            c_.setIoPanelVisible(s.viewIoPanel);
            c_.setStatusBarVisible(s.viewStatusBar);
            c_.blueprint_.setBlueprintModeFlag(s.viewBlueprint);

            for (int i = 0; i < recentFileMenus_.size(); i++) {
                recentFileMenus_.get(i).setText(s.recentFiles.get(i));
            }
            return true;
        }
        stageSettings.setStageMaximized(stageSettings.isStageMaximized(), true);
        stageSettings.setStageWidth(stageSettings.getStageWidth(), true);
        stageSettings.setStageHeight(stageSettings.getStageHeight(), true);
        stageSettings.setRootWidth(stageSettings.getRootWidth(), true);
        stageSettings.setRootHeight(stageSettings.getRootHeight(), true);
        stageSettings.setIoLadderDividerPositions(stageSettings.getIoLadderDividerPositions(), true);
        stageSettings.setIoIoDividerPositions(stageSettings.getIoIoDividerPositions(), true);
        return false;
    }

    boolean saveProperties(Path propertyFile) {
        DesignLaddersController.StageSettings stageSettings = c_.stageSettings_;
        LadderSettingsStore.Settings s = new LadderSettingsStore.Settings();
        s.stageMaximized = stageSettings.isStageMaximized();
        s.stageX = stageSettings.getStageX();
        s.stageY = stageSettings.getStageY();
        s.stageWidth = stageSettings.getStageWidth();
        s.stageHeight = stageSettings.getStageHeight();
        s.rootWidth = stageSettings.getRootWidth();
        s.rootHeight = stageSettings.getRootHeight();
        s.dividerIoLadder = stageSettings.getIoLadderDividerPositions();
        s.dividerIoIo = stageSettings.getIoIoDividerPositions();
        s.workFilePath = c_.getLadders().getWorkFilePath();
        s.historyGeneration = c_.getLadders().getHistoryGeneration();
        s.idealCycleTime = c_.getLadders().getIdealCycleTime();
        s.scriptEnable = c_.getLadders().isScriptEnable();
        s.theme = c_.getCurrentTheme();
        s.zoomLevel = c_.getZoomLevel();
        s.viewToolbar = c_.isToolbarVisible();
        s.viewIoPanel = (c_.splitIoLadder != null) && c_.splitIoLadder.getItems().contains(c_.splitIoIo);
        s.viewStatusBar = (c_.statusBar != null) && c_.statusBar.isVisible();
        s.viewBlueprint = c_.isBlueprintMode();
        for (MenuItem recentFileMenu : recentFileMenus_) {
            String text = recentFileMenu.getText();
            s.recentFiles.add((text != null) ? text : "");
        }
        return LadderSettingsStore.save(propertyFile, s);
    }
}
