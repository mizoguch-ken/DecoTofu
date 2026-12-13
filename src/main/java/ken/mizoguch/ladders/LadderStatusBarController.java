package ken.mizoguch.ladders;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeTableView;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;

/**
 * Manages the status badge, error banner/dialog, cycle-time telemetry readout, and throttled
 * live PLC view refresh on {@link DesignLaddersController}.
 */
final class LadderStatusBarController {

    private final DesignLaddersController controller_;
    private final TabPane tabLadder_;
    private final TreeTableView<LadderTreeTableIo> treeTableIo_;
    private final Label lblStatus_;
    private final Label lblStatusError_;
    private final Button btnStatusErrorClear_;
    private final Label lblCycleTime_;
    private final Label lblMinCycleTime_;
    private final Label lblMaxCycleTime_;
    private final Label lblIdealCycleTime_;
    private final MenuItem menuTabClose_;
    private final MenuItem menuTabMoveLeft_;
    private final MenuItem menuTabMoveRight_;
    private final MenuItem menuToolsRun_;
    private final MenuItem menuToolsStop_;
    private final MenuItem menuToolsStep_;
    private final Button btnToolRun_;
    private final Button btnToolStop_;
    private final Button btnToolStep_;
    private final Button btnToolUndo_;
    private final Button btnToolRedo_;

    private final AtomicBoolean refreshPending_ = new AtomicBoolean(false);
    private CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap_;
    private long idealCycleTime_;
    private long lastCycleTimeAvg_;
    private long lastMinCycleTime_;
    private long lastMaxCycleTime_;
    private long lastIdealCycleTime_;
    private boolean hasCycleTime_;
    private boolean hasMinCycleTime_;
    private boolean hasMaxCycleTime_;
    private boolean hasIdealCycleTime_;
    private volatile LadderStatusTracker.Snapshot lastStatusSnapshot_ = new LadderStatusTracker.Snapshot(
            LadderStatus.STOPPED, null, List.of(), 0);
    private Tooltip statusErrorTooltip_;
    private Tooltip statusErrorClearTooltip_;
    private volatile Consumer<LadderStatus> statusChangeListener_;

    LadderStatusBarController(DesignLaddersController controller, TabPane tabLadder,
            TreeTableView<LadderTreeTableIo> treeTableIo, Label lblStatus, Label lblStatusError,
            Button btnStatusErrorClear, Label lblCycleTime, Label lblMinCycleTime,
            Label lblMaxCycleTime, Label lblIdealCycleTime, MenuItem menuTabClose,
            MenuItem menuTabMoveLeft, MenuItem menuTabMoveRight, MenuItem menuToolsRun,
            MenuItem menuToolsStop, MenuItem menuToolsStep, Button btnToolRun, Button btnToolStop,
            Button btnToolStep, Button btnToolUndo, Button btnToolRedo) {
        controller_ = controller;
        tabLadder_ = tabLadder;
        treeTableIo_ = treeTableIo;
        lblStatus_ = lblStatus;
        lblStatusError_ = lblStatusError;
        btnStatusErrorClear_ = btnStatusErrorClear;
        lblCycleTime_ = lblCycleTime;
        lblMinCycleTime_ = lblMinCycleTime;
        lblMaxCycleTime_ = lblMaxCycleTime;
        lblIdealCycleTime_ = lblIdealCycleTime;
        menuTabClose_ = menuTabClose;
        menuTabMoveLeft_ = menuTabMoveLeft;
        menuTabMoveRight_ = menuTabMoveRight;
        menuToolsRun_ = menuToolsRun;
        menuToolsStop_ = menuToolsStop;
        menuToolsStep_ = menuToolsStep;
        btnToolRun_ = btnToolRun;
        btnToolStop_ = btnToolStop;
        btnToolStep_ = btnToolStep;
        btnToolUndo_ = btnToolUndo;
        btnToolRedo_ = btnToolRedo;
    }

    void reset() {
        ioMap_ = null;
        idealCycleTime_ = 0L;
        refreshPending_.set(false);
        lastCycleTimeAvg_ = 0L;
        lastMinCycleTime_ = 0L;
        lastMaxCycleTime_ = 0L;
        lastIdealCycleTime_ = 0L;
        hasCycleTime_ = false;
        hasMinCycleTime_ = false;
        hasMaxCycleTime_ = false;
        hasIdealCycleTime_ = false;
    }

    void setStatusChangeListener(Consumer<LadderStatus> listener) {
        statusChangeListener_ = listener;
        if (listener != null) {
            LadderStatusTracker.Snapshot snapshot = lastStatusSnapshot_;
            LadderStatus current = ((snapshot != null) && (snapshot.status() != null))
                    ? snapshot.status()
                    : LadderStatus.STOPPED;
            listener.accept(current);
        }
    }

    void clearStatusChangeListener() {
        statusChangeListener_ = null;
    }

    void initStatusControls() {
        statusErrorTooltip_ = new Tooltip();
        statusErrorTooltip_.setWrapText(true);
        statusErrorTooltip_.setMaxWidth(480.0);
        statusErrorClearTooltip_ = new Tooltip();
        if (btnStatusErrorClear_ != null) {
            btnStatusErrorClear_.setOnAction((ActionEvent event) -> {
                if (controller_.getLadders() != null) {
                    controller_.getLadders().clearStatusErrors();
                }
            });
        }
        if (lblStatusError_ != null) {
            lblStatusError_.setOnMouseClicked((MouseEvent event) -> showStatusErrorDialog());
        }
        if (controller_.getLadders() != null) {
            lastStatusSnapshot_ = controller_.getLadders().getStatusSnapshot();
        }
    }

    void updateStatus(LadderStatusTracker.Snapshot snapshot) {
        LadderStatusTracker.Snapshot resolved = (snapshot != null)
                ? snapshot
                : new LadderStatusTracker.Snapshot(LadderStatus.STOPPED, null, List.of(), 0);
        lastStatusSnapshot_ = resolved;
        Runnable apply = () -> applyStatusDisplay(resolved);
        if (Platform.isFxApplicationThread()) {
            apply.run();
        } else {
            try {
                Platform.runLater(apply);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    void refreshLocalizedStatus() {
        applyStatusDisplay(lastStatusSnapshot_);
        lblCycleTime_.setText(hasCycleTime_
                ? I18n.get("ladder.status.cycleTimeValue", LadderTimeFormat.formatDuration(lastCycleTimeAvg_))
                : I18n.get("ladder.status.cycleTime"));
        lblMinCycleTime_.setText(hasMinCycleTime_
                ? I18n.get("ladder.status.minCycleTimeValue", LadderTimeFormat.formatDuration(lastMinCycleTime_))
                : I18n.get("ladder.status.minCycleTime"));
        lblMaxCycleTime_.setText(hasMaxCycleTime_
                ? I18n.get("ladder.status.maxCycleTimeValue", LadderTimeFormat.formatDuration(lastMaxCycleTime_))
                : I18n.get("ladder.status.maxCycleTime"));
        lblIdealCycleTime_.setText(hasIdealCycleTime_
                ? I18n.get("ladder.status.idealCycleTimeValue", LadderTimeFormat.formatDuration(lastIdealCycleTime_))
                : I18n.get("ladder.status.idealCycleTime"));
        updateOverrunStyle();
    }

    private void applyStatusDisplay(LadderStatusTracker.Snapshot snapshot) {
        LadderStatusTracker.Snapshot effective = (snapshot != null)
                ? snapshot
                : new LadderStatusTracker.Snapshot(LadderStatus.STOPPED, null, List.of(), 0);
        LadderStatus status = (effective.status() != null) ? effective.status() : LadderStatus.STOPPED;
        boolean hasError = effective.hasError();
        boolean modified = effective.needsReconnect()
                && ((status == LadderStatus.CONNECTED) || (status == LadderStatus.RUNNING));

        if (lblStatus_ != null) {
            String statusText = I18n.get(LadderStatusTracker.statusI18nKey(status));
            if (modified) {
                statusText = statusText + " " + I18n.get("ladder.status.modified");
            }
            lblStatus_.setText(statusText);
            lblStatus_.getStyleClass().removeAll("status-stopped", "status-connected",
                    "status-running", "status-error", "status-modified");
            String stateClass = switch (status) {
                case CONNECTED -> "status-connected";
                case RUNNING -> hasError ? "status-modified" : "status-running";
                case ERROR -> "status-error";
                case STOPPED -> "status-stopped";
            };
            lblStatus_.getStyleClass().add(stateClass);
            if (modified && !lblStatus_.getStyleClass().contains("status-modified")) {
                lblStatus_.getStyleClass().add("status-modified");
            }
        }

        if (lblStatusError_ != null) {
            if (hasError) {
                lblStatusError_.setText(LadderStatusTracker.formatSingleLineError(effective));
                if (statusErrorTooltip_ != null) {
                    statusErrorTooltip_.setText(
                            I18n.get("ladder.status.errorTooltip", LadderStatusTracker.formatErrorDetails(effective)));
                    lblStatusError_.setTooltip(statusErrorTooltip_);
                }
            } else {
                lblStatusError_.setText("");
                lblStatusError_.setTooltip(null);
            }
        }

        if (btnStatusErrorClear_ != null) {
            btnStatusErrorClear_.setVisible(hasError);
            btnStatusErrorClear_.setManaged(hasError);
            if (hasError && (statusErrorClearTooltip_ != null)) {
                statusErrorClearTooltip_.setText(I18n.get("ladder.status.clearErrorTooltip"));
                btnStatusErrorClear_.setTooltip(statusErrorClearTooltip_);
            } else {
                btnStatusErrorClear_.setTooltip(null);
            }
        }
        Consumer<LadderStatus> statusListener = statusChangeListener_;
        if (statusListener != null) {
            statusListener.accept(status);
        }
        controller_.scheduleBlueprintRebuild();
    }

    private void showStatusErrorDialog() {
        LadderStatusTracker.Snapshot snapshot = lastStatusSnapshot_;
        if ((snapshot == null) || !snapshot.hasError()) {
            return;
        }
        Stage stage = controller_.getStage();
        List<Image> icons = controller_.getIcons();
        Dialog<Void> dialog = new Dialog<>();
        if (stage != null) {
            dialog.initOwner(stage);
        }
        if ((icons != null) && !icons.isEmpty() && (dialog.getDialogPane().getScene() != null)
                && (dialog.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(icons);
        }
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), controller_.getCurrentTheme());
        dialog.setResizable(true);
        dialog.setTitle(I18n.get("ladder.dialog.error.title"));
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);

        VBox content = new VBox(8.0);
        content.setPadding(new Insets(8.0));
        Label hdr = new Label(I18n.get(LadderStatusTracker.statusI18nKey(snapshot.status())));
        hdr.setStyle("-fx-font-weight: bold;");
        content.getChildren().add(hdr);

        List<LadderStatusTracker.ErrorLocation> locs = snapshot.errorLocations();
        if ((locs != null) && !locs.isEmpty()) {
            Label jumpHint = new Label(I18n.get("ladder.dialog.error.jumpHint"));
            ListView<LadderStatusTracker.ErrorLocation> listLoc = new ListView<>();
            listLoc.getItems().setAll(locs);
            listLoc.setPrefHeight(130.0);
            listLoc.setCellFactory(lv -> new ListCell<>() {
                @Override
                protected void updateItem(LadderStatusTracker.ErrorLocation item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || (item == null)) {
                        setText(null);
                    } else if (item.hasCoordinates()) {
                        setText(item.ladderName() + " [" + item.column() + ", " + item.row() + "] " + item.message());
                    } else {
                        setText(item.message());
                    }
                }
            });
            listLoc.setOnMouseClicked(ev -> {
                LadderStatusTracker.ErrorLocation sel = listLoc.getSelectionModel().getSelectedItem();
                if ((sel != null) && sel.hasCoordinates()) {
                    jumpToErrorLocation(sel);
                }
            });
            content.getChildren().addAll(jumpHint, listLoc);
        }

        String details = LadderStatusTracker.formatErrorDetails(snapshot);
        TextArea area = new TextArea(details);
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefRowCount(8);
        area.setPrefColumnCount(58);
        VBox.setVgrow(area, Priority.ALWAYS);

        Button btnCopy = new Button(I18n.get("ladder.dialog.error.copy"));
        btnCopy.setOnAction(e -> {
            ClipboardContent cc = new ClipboardContent();
            cc.putString(details);
            Clipboard.getSystemClipboard().setContent(cc);
        });
        Button btnClear = new Button(I18n.get("ladder.dialog.error.clear"));
        btnClear.setOnAction(e -> {
            if (controller_.getLadders() != null) {
                controller_.getLadders().clearStatusErrors();
            }
            dialog.close();
        });
        HBox actionRow = new HBox(8.0, btnCopy, btnClear);
        content.getChildren().addAll(area, actionRow);

        dialog.getDialogPane().setContent(content);
        dialog.showAndWait();
        if (stage != null) {
            stage.requestFocus();
        }
    }

    private void jumpToErrorLocation(LadderStatusTracker.ErrorLocation loc) {
        if ((loc == null) || !loc.hasCoordinates() || (tabLadder_ == null)) {
            return;
        }
        for (int i = 0; i < tabLadder_.getTabs().size(); i++) {
            Tab tab = tabLadder_.getTabs().get(i);
            if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane)) {
                if (pane.getLadder().getName().equals(loc.ladderName())) {
                    LadderGrid grid = pane.getLadder().findGrid(loc.column(), loc.row());
                    if (grid != null) {
                        tabLadder_.getSelectionModel().select(i);
                        controller_.getLadders().getLadderCommand().blockChangeSelect(sp, pane, grid, false);
                        controller_.focusCellIfBlueprint(i, loc.column(), loc.row());
                    }
                    break;
                }
            }
        }
    }

    long getIdealCycleTime() {
        return idealCycleTime_;
    }

    void resetIdealCycleTimeRaw() {
        idealCycleTime_ = 0L;
    }

    void setIdealCycleTime(long idealCycleTime) {
        idealCycleTime_ = idealCycleTime;
        lastIdealCycleTime_ = idealCycleTime;
        hasIdealCycleTime_ = true;
        final long value = idealCycleTime;
        Platform.runLater(() -> {
            lblIdealCycleTime_.setText(I18n.get("ladder.status.idealCycleTimeValue",
                    LadderTimeFormat.formatDuration(value)));
            updateOverrunStyle();
        });
    }

    void runViewRunning(boolean bln) {
        if (Platform.isFxApplicationThread()) {
            viewRunning(bln);
        } else {
            Platform.runLater(() -> viewRunning(bln));
        }
    }

    private void viewRunning(boolean bln) {
        menuTabClose_.setDisable(bln);
        menuTabMoveLeft_.setDisable(bln);
        menuTabMoveRight_.setDisable(bln);
        menuToolsRun_.setDisable(bln);
        menuToolsStop_.setDisable(!bln);
        menuToolsStep_.setDisable(bln);
        if (btnToolRun_ != null) {
            btnToolRun_.setDisable(bln);
        }
        if (btnToolStop_ != null) {
            btnToolStop_.setDisable(!bln);
        }
        if (btnToolStep_ != null) {
            btnToolStep_.setDisable(bln);
        }
        if (btnToolUndo_ != null) {
            btnToolUndo_.setDisable(bln);
        }
        if (btnToolRedo_ != null) {
            btnToolRedo_.setDisable(bln);
        }
    }

    void setMinCycleTime(long minCycleTime) {
        Runnable apply = () -> {
            lastMinCycleTime_ = minCycleTime;
            hasMinCycleTime_ = true;
            if (lblMinCycleTime_ != null) {
                lblMinCycleTime_.setText(I18n.get("ladder.status.minCycleTimeValue",
                        LadderTimeFormat.formatDuration(minCycleTime)));
            }
        };
        if (Platform.isFxApplicationThread()) {
            apply.run();
        } else {
            try {
                Platform.runLater(apply);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    void setMaxCycleTime(long maxCycleTime) {
        Runnable apply = () -> {
            lastMaxCycleTime_ = maxCycleTime;
            hasMaxCycleTime_ = true;
            if (lblMaxCycleTime_ != null) {
                lblMaxCycleTime_.setText(I18n.get("ladder.status.maxCycleTimeValue",
                        LadderTimeFormat.formatDuration(maxCycleTime)));
                updateOverrunStyle();
            }
        };
        if (Platform.isFxApplicationThread()) {
            apply.run();
        } else {
            try {
                Platform.runLater(apply);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    void resetCycleTimeDisplay() {
        Runnable reset = () -> {
            hasCycleTime_ = false;
            hasMinCycleTime_ = false;
            hasMaxCycleTime_ = false;
            lastCycleTimeAvg_ = 0L;
            lastMinCycleTime_ = 0L;
            lastMaxCycleTime_ = 0L;
            if (lblCycleTime_ != null) {
                lblCycleTime_.setText(I18n.get("ladder.status.cycleTime"));
            }
            if (lblMinCycleTime_ != null) {
                lblMinCycleTime_.setText(I18n.get("ladder.status.minCycleTime"));
            }
            if (lblMaxCycleTime_ != null) {
                lblMaxCycleTime_.setText(I18n.get("ladder.status.maxCycleTime"));
            }
            updateOverrunStyle();
        };
        if (Platform.isFxApplicationThread()) {
            reset.run();
        } else {
            try {
                Platform.runLater(reset);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    private void updateOverrunStyle() {
        if (lblCycleTime_ != null) {
            boolean avgOver = hasCycleTime_ && LadderTimeFormat.isOverrun(lastCycleTimeAvg_, idealCycleTime_);
            lblCycleTime_.getStyleClass().remove("cycle-overrun");
            if (avgOver) {
                lblCycleTime_.getStyleClass().add("cycle-overrun");
            }
        }
        if (lblMaxCycleTime_ != null) {
            boolean maxOver = hasMaxCycleTime_ && LadderTimeFormat.isOverrun(lastMaxCycleTime_, idealCycleTime_);
            lblMaxCycleTime_.getStyleClass().remove("cycle-overrun");
            if (maxOver) {
                lblMaxCycleTime_.getStyleClass().add("cycle-overrun");
            }
        }
    }

    void refreshLadder() {
        if (!Platform.isFxApplicationThread()) {
            try {
                Platform.runLater(this::refreshLadder);
            } catch (IllegalStateException ignored) {
            }
            return;
        }
        Ladders ladders = controller_.getLadders();
        if (ladders == null) {
            return;
        }
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap = ladders.getIoMap();
        Tab selectedTab = controller_.selectedTab();
        if ((selectedTab != null) && (selectedTab.getContent() instanceof ScrollPane sp)
                && (sp.getContent() instanceof LadderPane pane)) {
            pane.refreshView(ioMap, sp);
        }
        controller_.refreshBlueprintLiveValues(ioMap, ladders.isCycling() || ladders.hasStepped());
        controller_.syncTreeTableIoValues(ioMap, false);
        if (treeTableIo_ != null) {
            treeTableIo_.refresh();
        }
        controller_.refreshIoFilter();
    }

    void refreshLadder(long cumulativeCycleTime, long cumulativeCycleTimeCount) {
        if (controller_.isShown() && refreshPending_.compareAndSet(false, true)) {
            try {
                Platform.runLater(() -> {
                    try {
                        Ladders ladders = controller_.getLadders();
                        long avg = cumulativeCycleTime / Math.max(1, cumulativeCycleTimeCount);
                        lastCycleTimeAvg_ = avg;
                        hasCycleTime_ = true;
                        lblCycleTime_.setText(I18n.get("ladder.status.cycleTimeValue",
                                LadderTimeFormat.formatDuration(avg)));
                        updateOverrunStyle();

                        ioMap_ = ladders.getIoMap();

                        Tab selectedTab = tabLadder_.getSelectionModel().getSelectedItem();
                        if (selectedTab != null) {
                            ScrollPane selectedScrollPane = (ScrollPane) selectedTab.getContent();
                            ((LadderPane) selectedScrollPane.getContent()).refreshView(ioMap_, selectedScrollPane);
                        }
                        controller_.refreshBlueprintLiveValues(ioMap_, ladders.isCycling() || ladders.hasStepped());

                        controller_.syncTreeTableIoValues(ioMap_, true);
                        controller_.refreshFilteredIoIfNonBlank();
                    } finally {
                        refreshPending_.set(false);
                    }
                });
            } catch (IllegalStateException ex) {
                refreshPending_.set(false);
            }
        }
    }
}
