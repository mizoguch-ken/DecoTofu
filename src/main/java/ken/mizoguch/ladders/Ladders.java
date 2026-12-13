/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import javafx.concurrent.Worker;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableView;
import javafx.scene.image.Image;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyEvent;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.Soem;

/**
 *
 * @author mizoguch-ken
 */
public class Ladders extends Service<Void> {

    /**
     * margin added to the ideal cycle time when the end of a cycle is awaited
     */
    private static final long LADDER_CYCLE_STOP_WAIT_MILLIS = 1000;
    private static final long MAX_IDEAL_CYCLE_TIME_NANOS = TimeUnit.SECONDS.toNanos(3600L);

    private final DesignLaddersController ladderController_;
    private final TabPane tabLadder_;
    private final TreeTableView<LadderTreeTableIo> treeTableIo_;
    private final TableView<LadderTableIo> tableIo_;

    private Stage stage_;
    private List<Image> icons_;
    private LadderCommand ladderCommand_;
    private volatile int historyGeneration_;
    /**
     * the registrations of the ladders : the web page which runs the javascript of the scripts and
     * the addresses of the slaves of a soem bus
     */
    private final LadderRegister register_;
    /**
     * the tabs of the editor : the ladder of a tab, the name and the selection of the tabs
     */
    private final LadderTabs tabs_;
    /**
     * the keys of the editor : the keys which create, remove, rename a ladder or run a file of the
     * ladders
     */
    private final LadderKeyHandler keyHandler_;
    /**
     * the file of the ladders : the path of the ladder shown by the editor and the json of the
     * ladder read from and written to a file
     */
    private final LadderFileStore fileStore_;
    /**
     * the files of the editor : a new ladder, a ladder loaded from a file, the ladder saved to a
     * file and the ladders exported to a pdf file
     */
    private final LadderFileActions fileActions_;

    private final Object lock_ = new Object();
    private volatile Ladder[] ladders_;
    private volatile int laddersSize_;
    /**
     * the io of the ladders : the store owns the maps which the editor and the cycle of the ladder
     * use as their live io
     */
    private final LadderIoStore ioStore_;
    private final LadderTelemetry telemetry_ = new LadderTelemetry();
    private final LadderStatusTracker statusTracker_ = new LadderStatusTracker();
    private final ExecutorService cycleExecutor_;
    private final AtomicBoolean resetCycleStatsRequested_ = new AtomicBoolean(false);
    private volatile Soem hostSoem_;
    private volatile LadderCycleTask activeCycleTask_;
    private long runGeneration_ = 0L;
    private volatile long idealCycleTime_;
    private volatile long lastCycleTime_, minCycleTime_, maxCycleTime_;
    private volatile boolean isCycling_, isChanged_, hasStepped_;
    /**
     * run the javascript of the script blocks of a ladder loaded from a file
     */
    private volatile boolean isScriptEnable_;
    /**
     * finish flag of the last created cycle task : the flag is replaced by every task,
     * so the end of a task which is still stopping can not answer the wait of a cycle
     * which has just been started
     */
    private volatile AtomicBoolean cycleFinished_;

    /**
     *
     * @param ladderController
     */
    // the constructor calls members which a subclass could override : the class is never subclassed
    @SuppressWarnings("this-escape")
    public Ladders(DesignLaddersController ladderController) {
        ladderController_ = ladderController;
        tabLadder_ = ladderController_.getTabLadder();
        treeTableIo_ = ladderController_.getTreeTableIo();
        treeTableIo_.setRoot(new TreeItem<>());
        tableIo_ = ladderController.getTableIo();

        stage_ = null;
        icons_ = null;
        ladderCommand_ = null;
        historyGeneration_ = 0;
        fileStore_ = new LadderFileStore(this::reportError);

        ladders_ = null;
        laddersSize_ = 0;
        ioStore_ = new LadderIoStore(lock_);
        register_ = new LadderRegister(ioStore_,
                address -> addTreeTableIoRow(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, address, 0.0),
                this::reportError);
        tabs_ = new LadderTabs(this);
        keyHandler_ = new LadderKeyHandler(this);
        fileActions_ = new LadderFileActions(this);
        idealCycleTime_ = 0;
        isChanged_ = false;
        isCycling_ = false;
        isScriptEnable_ = true;
        cycleFinished_ = new AtomicBoolean(true);
        cycleExecutor_ = Executors.newSingleThreadExecutor((Runnable r) -> {
            Thread t = new Thread(r, "DecoTofu-LadderCycle");
            t.setDaemon(true);
            return t;
        });
        setExecutor(cycleExecutor_);
        setOnFailed((e) -> {
            Throwable ex = getException();
            Console.writeStackTrace(Ladders.class.getName(), ex);
            if (ex != null) {
                reportError(I18n.get("log.ladder.cycleError", LadderStatusTracker.formatThrowable(ex)));
            }
            notifyStatus(statusTracker_.onStopped(true));
        });
    }

    public LadderStatus getStatus() {
        return statusTracker_.snapshot().status();
    }

    public String getLastError() {
        return statusTracker_.snapshot().latestError();
    }

    public List<String> getErrors() {
        return statusTracker_.snapshot().errors();
    }

    public boolean needsReconnect() {
        return statusTracker_.snapshot().needsReconnect();
    }

    LadderStatusTracker.Snapshot getStatusSnapshot() {
        return statusTracker_.snapshot();
    }

    void markDirtySinceConnect() {
        notifyStatus(statusTracker_.onEdited());
    }

    void reportError(String message) {
        notifyStatus(statusTracker_.recordError(message));
    }

    void reportError(String message, LadderStatusTracker.ErrorLocation location) {
        notifyStatus(statusTracker_.recordError(message, location));
    }

    void clearStatusErrors() {
        notifyStatus(statusTracker_.clearErrors());
    }

    private void notifyStatus(LadderStatusTracker.Snapshot snapshot) {
        if (ladderController_ != null) {
            ladderController_.updateStatus(snapshot);
        }
    }

    /**
     *
     * @return
     */
    public DesignLaddersController getDesignController() {
        return ladderController_;
    }

    /**
     * the stage of the editor : the owner of the dialogs which ask a name or a file to the user
     *
     * @return the stage of the editor, null before the start up of the editor
     */
    Stage getStage() {
        return stage_;
    }

    /**
     * the icons of the editor : the icons given to the dialogs which ask a name or a file to the
     * user
     *
     * @return the icons of the editor, null before the start up of the editor
     */
    List<Image> getIcons() {
        return icons_;
    }

    /**
     * mark the ladders changed or not since the last save of the ladder file
     *
     * @param changed true when the ladders are changed
     */
    void setChanged(boolean changed) {
        isChanged_ = changed;
        if (changed) {
            markDirtySinceConnect();
        }
    }

    /**
     * the tabs of the editor : the ladder of a tab, the name and the selection of the tabs
     *
     * @return the tabs of the editor
     */
    LadderTabs getTabs() {
        return tabs_;
    }

    /**
     *
     * @return
     */
    public TabPane getTabLadder() {
        return tabLadder_;
    }

    /**
     *
     * @return
     */
    public TreeTableView<LadderTreeTableIo> getTreeTableIo() {
        return treeTableIo_;
    }

    /**
     *
     * @return
     */
    public TableView<LadderTableIo> getTableIo() {
        return tableIo_;
    }

    /**
     *
     * @return
     */
    public Object getLock() {
        return lock_;
    }

    /**
     *
     * @return
     */
    public Ladder[] getLadders() {
        return ladders_;
    }

    /**
     *
     * @return
     */
    public LadderCommand getLadderCommand() {
        return ladderCommand_;
    }

    /**
     *
     * @return the io of the ladders : the live map of the store
     */
    public CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> getIoMap() {
        return ioStore_.getIoMap();
    }

    /**
     *
     * @return the comments of the addresses of the ladders : the live map of the store
     */
    public CopyOnWriteArrayList<ConcurrentHashMap<String, String>> getCommentMap() {
        return ioStore_.getCommentMap();
    }

    /**
     *
     * @return the io written by the javascript of the script blocks : the live map of the store
     */
    public CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> getScriptIoMap() {
        return ioStore_.getScriptIoMap();
    }

    /**
     * the store of the io : the cycle of the ladder and the editor share the same io
     *
     * @return the store of the io
     */
    LadderIoStore getIoStore() {
        return ioStore_;
    }

    LadderTelemetry getTelemetry() {
        return telemetry_;
    }

    /**
     *
     * @return the store of the file of the ladders
     */
    LadderFileStore getFileStore() {
        return fileStore_;
    }

    /**
     *
     * @return the soem used by the cycle, null when no slave is registered
     */
    Soem getSoem() {
        return register_.getSoem();
    }

    void setHostSoem(Soem soem) {
        hostSoem_ = soem;
    }

    Soem getHostSoem() {
        Soem registered = register_.getSoem();
        return (registered != null) ? registered : hostSoem_;
    }

    void resetCycleStatistics() {
        if (isCycling_) {
            resetCycleStatsRequested_.set(true);
        } else {
            resetCycleStatsRequested_.set(false);
            updateCycleTimes(0L, 0L, 0L);
        }
        if (ladderController_ != null) {
            ladderController_.resetCycleTimeDisplay();
        }
    }

    boolean consumeCycleStatsResetRequested() {
        return resetCycleStatsRequested_.getAndSet(false);
    }

    int getDisplayRadix(int ladderIdx, String address) {
        if ((address == null) || (treeTableIo_ == null) || (treeTableIo_.getRoot() == null)) {
            return LadderNumber.RADIX_DECIMAL;
        }
        int targetIdx = address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                ? ladderIdx
                : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
        ObservableList<TreeItem<LadderTreeTableIo>> groups = treeTableIo_.getRoot().getChildren();
        if ((targetIdx < 0) || (targetIdx >= groups.size())) {
            return LadderNumber.RADIX_DECIMAL;
        }
        for (TreeItem<LadderTreeTableIo> child : groups.get(targetIdx).getChildren()) {
            LadderTreeTableIo row = child.getValue();
            if ((row != null) && address.equals(row.getAddress())) {
                return row.getDisplayRadix();
            }
        }
        return LadderNumber.RADIX_DECIMAL;
    }

    /**
     *
     * @return the inputs registered on the soem slaves
     */
    CopyOnWriteArrayList<LadderRegisterSoemIo> getRegisterSoemIn() {
        return register_.getRegisterSoemIn();
    }

    /**
     *
     * @return the outputs registered on the soem slaves
     */
    CopyOnWriteArrayList<LadderRegisterSoemIo> getRegisterSoemOut() {
        return register_.getRegisterSoemOut();
    }

    /**
     *
     * @return the number of the ladders run by the cycle
     */
    int getLaddersSize() {
        return laddersSize_;
    }

    /**
     * the cycling flag is cleared by the task of the cycle when it ends
     *
     * @param isCycling
     */
    void setCycling(boolean isCycling) {
        isCycling_ = isCycling;
    }

    /**
     *
     * @param oldIdx
     * @param oldAddress
     * @param newAddress
     * @param newIdx
     */
    public void changeAddress(int oldIdx, String oldAddress, int newIdx, String newAddress) {
        ladderCommand_.changeAddress(oldIdx, oldAddress, newIdx, newAddress);
        isChanged_ = true;
        setTitle();
    }

    /**
     *
     * @param idx
     * @param address
     * @return
     */
    public boolean isComment(int idx, String address) {
        return ioStore_.hasComment(idx, address);
    }

    /**
     *
     * @param idx
     * @param address
     * @return
     */
    public String getComment(int idx, String address) {
        return ioStore_.comment(idx, address);
    }

    /**
     *
     * @param idx
     * @param address
     * @param comment
     * @return
     */
    public boolean changeComment(int idx, String address, String comment) {
        if (ladderCommand_.changeComment(idx, address, comment)) {
            isChanged_ = true;
            setTitle();
            return true;
        }
        return false;
    }

    /**
     *
     * @param address
     * @param value
     */
    public void setValueDirect(String address, double value) {
        if ((address != null) && !address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
            setValueDirect(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, address, value);
        }
    }

    /**
     *
     * @param idx
     * @param address
     * @param value
     */
    public void setValueDirect(int idx, String address, double value) {
        if ((address == null) || (idx < 0) || (idx >= ioStore_.getIoMap().size())) {
            return;
        }
        if (ioStore_.createIo(idx, address)) {
            LadderIo io = ioStore_.io(idx, address);
            WebEngine webEngine = register_.getWebEngine();
            if ((io != null) && (webEngine != null)) {
                io.setWebEngineState(webEngine, register_.getState());
            }
            addTreeTableIoRow(idx, address, value);
        }

        changeTreeTableIoValue(idx, address, value);
        ioStore_.setDirect(idx, address, value);
    }

    private void addTreeTableIoRow(int idx, String address, double value) {
        if (Platform.isFxApplicationThread()) {
            addTreeTableIoRowDirect(idx, address, value);
        } else {
            try {
                Platform.runLater(() -> addTreeTableIoRowDirect(idx, address, value));
            } catch (IllegalStateException ignored) {
            }
        }
    }

    private void addTreeTableIoRowDirect(int idx, String address, double value) {
        if (treeTableIo_ == null) {
            return;
        }
        TreeItem<LadderTreeTableIo> root = treeTableIo_.getRoot();
        if ((root != null) && (idx >= 0) && (idx < root.getChildren().size())) {
            root.getChildren().get(idx).getChildren()
                    .add(new TreeItem<>(new LadderTreeTableIo(address, value)));
        }
    }

    /**
     * value of the view of the io of an address of a ladder
     *
     * @param idx
     * @param address
     * @param value
     */
    private void changeTreeTableIoValue(int idx, String address, double value) {
        if (Platform.isFxApplicationThread()) {
            changeTreeTableIoValueDirect(idx, address, value);
        } else {
            try {
                Platform.runLater(() -> changeTreeTableIoValueDirect(idx, address, value));
            } catch (IllegalStateException ignored) {
            }
        }
    }

    private void changeTreeTableIoValueDirect(int idx, String address, double value) {
        if (treeTableIo_ == null) {
            return;
        }
        TreeItem<LadderTreeTableIo> root = treeTableIo_.getRoot();
        if ((root == null) || (idx < 0) || (idx >= root.getChildren().size())) {
            return;
        }
        ObservableList<TreeItem<LadderTreeTableIo>> rows = root.getChildren().get(idx).getChildren();
        for (int index = 0, size = rows.size(); index < size; index++) {
            if (address.equals(rows.get(index).getValue().getAddress())) {
                rows.get(index).getValue().setValue(value);
                break;
            }
        }
    }

    private synchronized void invalidateActiveCycleTask() {
        activeCycleTask_ = null;
        isCycling_ = false;
        runGeneration_++;
    }

    /**
     * clear the io, the tabs and the history of the editor : the cycle of the ladder is stopped
     * before the maps which the cycle reads are cleared
     */
    void allClear() {
        stopLadder();
        invalidateActiveCycleTask();

        // wait the end of the current cycle and clear the io of the cycle
        synchronized (lock_) {
            register_.clearSoem();
            ioStore_.clear();
            telemetry_.clearWritableBounds();
            ladders_ = null;
            laddersSize_ = 0;
        }
        hasStepped_ = false;
        telemetry_.resetCycleStats();
        updateCycleTimes(0L, 0L, 0L);

        tabLadder_.getTabs().clear();
        treeTableIo_.getRoot().getChildren().clear();
        if (tableIo_ != null) {
            tableIo_.getItems().clear();
        }
        if (ladderController_ != null) {
            ladderController_.resetCycleTimeDisplay();
        }
        notifyStatus(statusTracker_.onReset());
        ladderCommand_.clearHistoryManager();
    }

    /**
     *
     * @param workFilePath
     */
    public void setWorkFilePath(String workFilePath) {
        fileStore_.setWorkFilePath(workFilePath);
    }

    /**
     *
     * @return
     */
    public String getWorkFilePath() {
        return fileStore_.getWorkFilePath();
    }

    /**
     * a new ladder of the editor : the io of the editor and the tabs of the ladders are cleared
     */
    public void ladderNew() {
        fileActions_.ladderNew();
    }

    /**
     *
     * @return
     */
    public boolean ladderNewTab() {
        return tabs_.create();
    }

    public boolean ladderDuplicateTab(LadderPane pane) {
        return tabs_.duplicateTab(pane);
    }

    /**
     *
     * @param index
     * @return
     */
    public boolean ladderRemoveTab(int index) {
        return tabs_.remove(index);
    }

    /**
     *
     * @param pane
     * @return
     */
    public boolean ladderChangeTabName(LadderPane pane) {
        return tabs_.rename(pane);
    }

    /**
     *
     * @param idx
     * @param name
     * @return
     */
    public boolean ladderChangeTabName(int idx, String name) {
        return tabs_.rename(idx, name);
    }

    /**
     * the json representation of a file of the ladders, read without changing the editor
     *
     * @param file
     * @return the json representation, null when the file can not be read
     */
    public LadderJson ladderJsonOpen(Path file) {
        return fileActions_.ladderJsonOpen(file);
    }

    /**
     * the ladders of a json representation : the ladders are restored without the history of the
     * user, so that a file which the difference of two ladders shows is never mixed with the undo
     * history of the editor
     *
     * @param ladders the editor which shows the ladders, null when the ladders are only shown for the
     *                difference of two files
     * @param tabPane
     * @param treeTableView
     * @param ioMap
     * @param commentMap
     * @param scriptIoMap null when the maps do not belong to a cycle
     * @param ladderJson
     * @return true when the ladders of the json representation are shown
     */
    public boolean ladderJsonLoad(Ladders ladders, TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> scriptIoMap, LadderJson ladderJson) {
        return fileActions_.ladderJsonLoad(ladders, tabPane, treeTableView, ioMap, commentMap, scriptIoMap, ladderJson);
    }

    /**
     * the json representation of the ladders which the editor shows, with the history of the user
     *
     * @param tabPane
     * @return the json representation
     */
    public LadderJson ladderJsonSave(TabPane tabPane) {
        return fileActions_.ladderJsonSave(tabPane);
    }

    /**
     *
     * @param ladder
     * @return
     */
    public boolean ladderMoveLeft(Ladder ladder) {
        int idx = ladder.getIdx();

        if (idx > 1) {
            ladderCommand_.ladderMoveLeft(ladder);
            setChanged(true);

            setTitle();
            return true;
        }
        return false;
    }

    /**
     *
     * @param ladder
     * @return
     */
    public boolean ladderMoveRight(Ladder ladder) {
        int idx = ladder.getIdx();

        if (idx < getTabLadder().getTabs().size()) {
            ladderCommand_.ladderMoveRight(ladder);
            setChanged(true);

            setTitle();
            return true;
        }
        return false;
    }

    /**
     *
     * @param index
     */
    public void ladderChangeSelect(int index) {
        ladderCommand_.ladderChangeSelect(index);
    }

    /**
     *
     * @param tabPane
     */
    public void ladderChangeSelectNext(TabPane tabPane) {
        tabs_.selectNext();
    }

    /**
     *
     * @param tabPane
     */
    public void ladderChangeSelectPrevious(TabPane tabPane) {
        tabs_.selectPrevious();
    }

    /**
     *
     * @param tab
     * @param pane
     * @return
     */
    public boolean undo(Tab tab, LadderPane pane) {
        if (ladderCommand_.undo()) {
            setChanged(true);

            Tab activeTab = tabLadder_.getSelectionModel().getSelectedItem();
            LadderPane activePane = (activeTab != null)
                    ? (LadderPane) ((ScrollPane) activeTab.getContent()).getContent()
                    : null;

            if ((activeTab != null) && (activePane != null)) {
                activePane.setChanged(true);
                activeTab.setText(activePane.getLadder().getName() + " *");
            }

            setTitle();
            return true;
        }
        return false;
    }

    /**
     *
     * @param tab
     * @param pane
     * @return
     */
    public boolean redo(Tab tab, LadderPane pane) {
        if (ladderCommand_.redo()) {
            setChanged(true);

            Tab activeTab = tabLadder_.getSelectionModel().getSelectedItem();
            LadderPane activePane = (activeTab != null)
                    ? (LadderPane) ((ScrollPane) activeTab.getContent()).getContent()
                    : null;

            if ((activeTab != null) && (activePane != null)) {
                activePane.setChanged(true);
                activeTab.setText(activePane.getLadder().getName() + " *");
            }

            setTitle();
            return true;
        }
        return false;
    }

    /**
     *
     * @return
     */
    public boolean isChanged() {
        return isChanged_;
    }

    /**
     *
     * @return
     */
    public boolean isCycling() {
        return isCycling_;
    }

    /**
     *
     * @param pane
     * @param event
     * @param scrollPane
     * @return
     */
    public boolean onKeyPressed(LadderPane pane, KeyEvent event, ScrollPane scrollPane) {
        return keyHandler_.handle(pane, event, scrollPane);
    }

    boolean isEditorKey(KeyEvent event) {
        return LadderKeyHandler.isEditorKey(event);
    }

    boolean onKeyTyped(LadderPane pane, KeyEvent event, ScrollPane scrollPane) {
        return keyHandler_.handleKeyTyped(pane, event, scrollPane);
    }

    boolean isCommandInputActive() {
        return (ladderController_ != null) && ladderController_.isCommandInputActive();
    }

    boolean openCommandInput(LadderPane pane, ScrollPane scrollPane, String initialText,
            boolean selectAll, String customHint) {
        if (ladderController_ != null) {
            return ladderController_.showCommandInput(pane, scrollPane, initialText, selectAll, customHint);
        }
        return false;
    }

    boolean openScriptEditor(LadderPane pane, ScrollPane scrollPane, LadderGrid grid) {
        if (ladderController_ != null) {
            return ladderController_.openScriptEditorDialog(pane, scrollPane, grid);
        }
        return false;
    }

    void showGridContextMenu(LadderPane pane, LadderGridPane gridPane, ScrollPane scrollPane,
            ContextMenuEvent event) {
        if (ladderController_ != null) {
            ladderController_.showGridContextMenu(pane, gridPane, scrollPane, event);
        }
    }

    void setTitle() {
        if (stage_ == null) {
            return;
        }
        String fileName = getFileName();

        if (fileName == null) {
            fileName = "";
        }

        if (isChanged()) {
            stage_.setTitle(fileName + " *");
        } else {
            stage_.setTitle(fileName);
        }
    }

    /**
     *
     * @param stage
     * @param icons
     * @param ladderPath
     * @return
     */
    public boolean startUp(Stage stage, List<Image> icons, Path ladderPath) {
        stage_ = stage;
        icons_ = icons;

        // command
        ladderCommand_ = new LadderCommand(stage_, icons_, this);
        ladderCommand_.setHistoryGeneration(historyGeneration_);

        if (fileStore_.getFilePath() == null) {
            fileStore_.setFilePath(ladderPath);
        }
        ladderNew();
        return true;
    }

    /**
     *
     */
    public void cleanUp() {
        // clear
        allClear();
        if (Platform.isFxApplicationThread()) {
            cancel();
        } else {
            try {
                Platform.runLater(this::cancel);
            } catch (IllegalStateException ex) {
            }
        }
        shutdown();
    }

    void shutdown() {
        cycleExecutor_.shutdownNow();
    }

    synchronized void onCycleTaskFinished(LadderCycleTask task) {
        onCycleTaskFinished(task, false);
    }

    synchronized void onCycleTaskFinished(LadderCycleTask task, boolean stoppedByError) {
        if (activeCycleTask_ == task) {
            isCycling_ = false;
            notifyStatus(statusTracker_.onStopped(stoppedByError));
            if (ladderController_ != null) {
                ladderController_.runViewRunning(false);
            }
        }
    }

    @Override
    protected Task<Void> createTask() {
        LadderCycleTask task;

        task = new LadderCycleTask(this);
        activeCycleTask_ = task;
        cycleFinished_ = task.getFinished();
        return task;
    }

    public int getHistoryGeneration() {
        return historyGeneration_;
    }

    public void setHistoryGeneration(int historyGeneration) {
        historyGeneration_ = historyGeneration;
        ladderController_.setHistoryGeneration(historyGeneration_);
        if (ladderCommand_ != null) {
            ladderCommand_.setHistoryGeneration(historyGeneration_);
        }
    }

    public long getIdealCycleTime() {
        return idealCycleTime_;
    }

    public void setIdealCycleTime(long idealCycleTime) {
        long clamped = Math.max(0L, Math.min(idealCycleTime, MAX_IDEAL_CYCLE_TIME_NANOS));
        idealCycleTime_ = clamped;
        ladderController_.setIdealCycleTime(clamped);
    }

    void updateCycleTimes(long lastCycleTime, long minCycleTime, long maxCycleTime) {
        lastCycleTime_ = lastCycleTime;
        minCycleTime_ = minCycleTime;
        maxCycleTime_ = maxCycleTime;
    }

    public long getCycleTime() {
        return lastCycleTime_;
    }

    public long getMinCycleTime() {
        return minCycleTime_;
    }

    public long getMaxCycleTime() {
        return maxCycleTime_;
    }

    /**
     *
     * @return true when the scripts of a ladder loaded from a file are run
     */
    public boolean isScriptEnable() {
        return isScriptEnable_;
    }

    /**
     *
     * @param isScriptEnable run the scripts of a ladder loaded from a file
     */
    public void setScriptEnable(boolean isScriptEnable) {
        isScriptEnable_ = isScriptEnable;
    }

    public Boolean isRegistered(Object object) {
        return register_.isRegistered(object);
    }

    public void register(WebEngine webEngine, Worker.State state) {
        register_.register(webEngine, state);
    }

    public Boolean registerIn(Object... objects) {
        return register_.registerIn(objects);
    }

    public Boolean registerOut(Object... objects) {
        return register_.registerOut(objects);
    }

    public void unregister(Object object) {
        register_.unregister(object);
    }

    public Double getValue(String address) {
        return ioStore_.value(address);
    }

    /**
     *
     * @param idx
     * @param address
     * @return
     */
    public Double getValue(int idx, String address) {
        return ioStore_.value(idx, address);
    }

    public void setValue(String address, double value) {
        if ((address != null) && !address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
            setValue(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, address, value);
        }
    }

    /**
     *
     * @param idx
     * @param address
     * @param value
     */
    public void setValue(int idx, String address, double value) {
        if ((address == null) || (idx < 0) || (idx >= ioStore_.getIoMap().size())) {
            return;
        }
        if (ioStore_.createIo(idx, address)) {
            LadderIo io = ioStore_.io(idx, address);
            if (io != null) {
                io.setErrorListener(this::reportError);
                WebEngine webEngine = register_.getWebEngine();
                if (webEngine != null) {
                    io.setWebEngineState(webEngine, register_.getState());
                }
            }
            addTreeTableIoRow(idx, address, value);
        }

        changeTreeTableIoValue(idx, address, value);
        if (!isCycling_) {
            ioStore_.setInitialValue(idx, address, value);
        }
        ioStore_.setScript(idx, address, value);
    }

    void setInitialValue(int idx, String address, double value) {
        if ((address == null) || (idx < 0) || (idx >= ioStore_.getIoMap().size())) {
            return;
        }
        ioStore_.setInitialValue(idx, address, value);
        changeTreeTableIoValue(idx, address, value);
    }

    void setGlobalValuesAtomic(Map<String, Double> values) {
        int idx = LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
        if ((values == null) || values.isEmpty() || (idx >= ioStore_.getIoMap().size())) {
            return;
        }
        List<String> created = ioStore_.setScripts(idx, values, !isCycling_);
        WebEngine webEngine = register_.getWebEngine();
        Worker.State state = register_.getState();
        for (String address : created) {
            LadderIo io = ioStore_.io(idx, address);
            if (io != null) {
                io.setErrorListener(this::reportError);
                if (webEngine != null) {
                    io.setWebEngineState(webEngine, state);
                }
            }
        }
        Runnable uiUpdate = () -> {
            for (String address : created) {
                Double val = values.get(address);
                addTreeTableIoRowDirect(idx, address, (val != null) ? val : 0.0);
            }
            for (Map.Entry<String, Double> entry : values.entrySet()) {
                if ((entry.getKey() != null) && (entry.getValue() != null)) {
                    changeTreeTableIoValueDirect(idx, entry.getKey(), entry.getValue());
                }
            }
        };
        if (Platform.isFxApplicationThread()) {
            uiUpdate.run();
        } else {
            try {
                Platform.runLater(uiUpdate);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    public boolean connectLadder() {
        LadderPane pane;
        int index;

        notifyStatus(statusTracker_.onConnectStart());
        // check connect
        if (checkConnectLadder(tabLadder_, treeTableIo_, ioStore_.getIoMap())) {
            synchronized (lock_) {
                // connect
                laddersSize_ = tabLadder_.getTabs().size();
                ladders_ = new Ladder[laddersSize_];
                for (index = 0; index < laddersSize_; index++) {
                    pane = (LadderPane) ((ScrollPane) tabLadder_.getTabs().get(index).getContent()).getContent();
                    ladders_[index] = pane.getLadder().copy();
                    ladders_[index].connectLadder(ioStore_.getIoMap(), treeTableIo_);
                }
            }
            register_.registerWeb();
            notifyStatus(statusTracker_.onConnectSuccess());
            return true;
        }
        notifyStatus(statusTracker_.onConnectFailed(I18n.get("log.ladder.connectCheckFailed")));
        return false;
    }

    /**
     *
     * @param tabPane
     * @param ioTreeTable
     * @param ioMap
     * @return
     */
    public boolean checkConnectLadder(TabPane tabPane, TreeTableView<LadderTreeTableIo> ioTreeTable,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap) {
        LadderPane pane;
        int index, size;
        boolean liveCheck = (ioMap == ioStore_.getIoMap());
        boolean allOk = true;

        for (index = 0, size = tabPane.getTabs().size(); index < size; index++) {
            pane = (LadderPane) ((ScrollPane) tabPane.getTabs().get(index).getContent()).getContent();
            if (liveCheck) {
                pane.clearErrorHighlights();
                pane.getLadder().setErrorListener(this::reportError);
                pane.getLadder().setStructuredErrorListener(this::reportError);
            }
            if (pane.getLadder().connectLadder(ioMap, ioTreeTable)) {
                pane.clearEditing();
            } else {
                allOk = false;
                if (liveCheck) {
                    for (LadderStatusTracker.ErrorLocation loc : pane.getLadder().getConnectErrorLocations()) {
                        pane.highlightErrorCell(loc.column(), loc.row());
                    }
                }
            }
        }
        return allOk;
    }

    boolean hasStepped() {
        return hasStepped_;
    }

    static double nextToggleValue(LadderBlock block, LadderIo io) {
        if (io == null) {
            return 0.0;
        }
        if ((block != null) && block.isTimerOrCounter()
                && (block != LadderBlock.TIMER_NOT)
                && (block != LadderBlock.COUNTER_NOT)
                && (block != LadderBlock.TIMER_OFF)) {
            if ((io.getValue() != 0.0) || (io.getCumulativeValue() > 0.0)) {
                return 0.0;
            }
            return 1.0;
        }
        return (io.getValue() == 0.0) ? 1.0 : 0.0;
    }

    public synchronized boolean stepLadder() {
        if (isCycling_) {
            return false;
        }
        if ((ladders_ == null) || statusTracker_.snapshot().needsReconnect()) {
            if (!connectLadder()) {
                return false;
            }
        }
        if (ioStore_.isEmpty() || (ladders_ == null)) {
            String msg = I18n.get("log.ladder.ioEmpty");
            Console.write(Ladders.class.getName(), msg, true);
            notifyStatus(statusTracker_.onRunStartFailed(msg));
            return false;
        }

        long stepCycleTime = (idealCycleTime_ > 0L)
                ? idealCycleTime_
                : TimeUnit.MILLISECONDS.toNanos(1L);
        String traceEvent = null;
        try {
            synchronized (lock_) {
                Soem soem = register_.getSoem();
                if (soem != null) {
                    for (LadderRegisterSoemIo registerIo : register_.getRegisterSoemOut()) {
                        LadderIo cycleIo = ioStore_.globalIo(registerIo.address());
                        if (cycleIo != null) {
                            double rawOut = cycleIo.getValue();
                            long outBits = Double.isFinite(rawOut) ? (long) rawOut : 0L;
                            soem.out(registerIo.slave(), registerIo.bitsOffset(),
                                    registerIo.bitsMask(), outBits);
                        }
                    }
                    for (LadderRegisterSoemIo registerIo : register_.getRegisterSoemIn()) {
                        Long registerSoemValue = soem.in(registerIo.slave(),
                                registerIo.bitsOffset(), registerIo.bitsMask());
                        LadderIo cycleIo = ioStore_.globalIo(registerIo.address());
                        if ((registerSoemValue != null) && (cycleIo != null)) {
                            cycleIo.setValue(registerSoemValue);
                        }
                    }
                }
                ioStore_.applyScriptIo();
                CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap = ioStore_.getIoMap();
                boolean scriptEnable = isScriptEnable_;
                for (int index = 0; index < ladders_.length; index++) {
                    ladders_[index].run(ioMap, stepCycleTime, scriptEnable);
                }
                traceEvent = telemetry_.onCycleComplete(ioStore_, stepCycleTime);
            }
            hasStepped_ = true;
            updateCycleTimes(stepCycleTime,
                    (minCycleTime_ == 0L) ? stepCycleTime : Math.min(minCycleTime_, stepCycleTime),
                    Math.max(maxCycleTime_, stepCycleTime));
            telemetry_.notifyListener(traceEvent);
            if (ladderController_ != null) {
                ladderController_.refreshLadder();
            }
            return true;
        } catch (Exception ex) {
            String err = I18n.get("log.ladder.cycleError", LadderStatusTracker.formatThrowable(ex));
            Console.writeStackTrace(Ladders.class.getName(), ex);
            reportError(err);
            return false;
        }
    }

    public void resetAllIo() {
        ioStore_.resetAllValues();
        hasStepped_ = false;
        if (ladderController_ != null) {
            ladderController_.refreshLadder();
        }
    }

    public synchronized boolean runStartLadder() {
        if (isCycling_) {
            return false;
        }
        if (ladders_ == null) {
            String msg = I18n.get("log.ladder.notConnected");
            Console.write(Ladders.class.getName(), msg, true);
            notifyStatus(statusTracker_.onRunStartFailed(msg));
            return false;
        }
        if (ioStore_.isEmpty()) {
            String msg = I18n.get("log.ladder.ioEmpty");
            Console.write(Ladders.class.getName(), msg, true);
            notifyStatus(statusTracker_.onRunStartFailed(msg));
            return false;
        }
        // the synchronized start refuses a second start asked while the first one is
        // not done yet : the cycle of the ladder would be started twice
        hasStepped_ = false;
        isCycling_ = true;
        final long startGeneration = ++runGeneration_;
        notifyStatus(statusTracker_.onRunStarted());
        if (Platform.isFxApplicationThread()) {
            if (!startLadder()) {
                isCycling_ = false;
                notifyStatus(statusTracker_.onRunStartFailed(I18n.get("log.ladder.cycleStillRunning")));
                return false;
            }
        } else {
            try {
                Platform.runLater(() -> {
                    synchronized (this) {
                        if (!isCycling_ || (runGeneration_ != startGeneration)) {
                            return;
                        }
                        if (!startLadder()) {
                            isCycling_ = false;
                            notifyStatus(statusTracker_.onRunStartFailed(I18n.get("log.ladder.cycleStillRunning")));
                        }
                    }
                });
            } catch (IllegalStateException ex) {
                isCycling_ = false;
                Console.writeStackTrace(Ladders.class.getName(), ex);
                notifyStatus(statusTracker_.onRunStartFailed(
                        I18n.get("log.ladder.cycleError", LadderStatusTracker.formatThrowable(ex))));
                return false;
            }
        }
        return true;
    }

    /**
     * start the task of the cycle of the ladder : the service refuses a start which is not
     * allowed by its state, so the caller has to clear the cycling flag when nothing started
     *
     * @return true when the cycle task was started
     */
    private boolean startLadder() {
        try {
            if (getState() == State.READY) {
                start();
            } else {
                restart();
            }
            return true;
        } catch (IllegalStateException ex) {
            Console.writeStackTrace(Ladders.class.getName(), ex);
        }
        return false;
    }

    public void stopLadder() {
        final boolean wasCycling;
        final long stopGeneration;
        synchronized (this) {
            wasCycling = isCycling_;
            if (!wasCycling) {
                return;
            }
            isCycling_ = false;
            stopGeneration = ++runGeneration_;
        }
        // wait the end of the current cycle : never block the javafx application thread
        if (Platform.isFxApplicationThread()) {
            cancel();
        } else {
            try {
                Platform.runLater(() -> {
                    synchronized (this) {
                        if (runGeneration_ == stopGeneration) {
                            cancel();
                        }
                    }
                });
            } catch (IllegalStateException ignored) {
            }
            if (!awaitCycleStop(cycleStopTimeoutMillis())) {
                writeLog(I18n.get("log.ladder.cycleStillRunning"), true);
            }
        }
    }

    /**
     * time to wait for the end of the current cycle, in milliseconds
     *
     * @return
     */
    private long cycleStopTimeoutMillis() {
        long clampedIdeal = Math.max(0L, Math.min(idealCycleTime_, MAX_IDEAL_CYCLE_TIME_NANOS));
        return TimeUnit.NANOSECONDS.toMillis(clampedIdeal + LadderDefaults.LADDER_VIEW_REFRESH_CYCLE_TIME)
                + LADDER_CYCLE_STOP_WAIT_MILLIS;
    }

    /**
     * wait the end of the ladder cycle task : the io and the native memory used by the cycle are
     * released only when this method returns true
     *
     * @param timeoutMillis
     * @return true when the cycle task is no longer running
     */
    public boolean awaitCycleStop(long timeoutMillis) {
        final AtomicBoolean finished = cycleFinished_;
        if (finished == null) {
            return !isCycling_;
        }
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(0L, timeoutMillis));

        while (!finished.get() || isCycling_) {
            if (System.nanoTime() >= deadline) {
                break;
            }
            try {
                TimeUnit.MILLISECONDS.sleep(5);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return finished.get() && !isCycling_;
    }

    /**
     * ask the user what has to be done with the changes of the ladders which the editor shows
     *
     * @return the answer of the user, null when the ladders hold no change
     */
    public ButtonType fileSavedCheck() {
        return fileActions_.fileSavedCheck();
    }

    /**
     * a new ladder of the editor : the changes of the current ladder are saved or discarded before
     * the editor is cleared
     *
     * @return true when the new ladder is created
     */
    public boolean fileNew() {
        return fileActions_.fileNew();
    }

    /**
     * an other ladder loaded from a file : the changes of the current ladder are saved or discarded
     * before the editor is cleared
     *
     * @param filePath the file of a ladder, null when the user chooses the file
     * @return true when an other ladder is loaded
     */
    public boolean fileOpen(Path filePath) {
        return fileActions_.fileOpen(filePath);
    }

    /**
     *
     * @return true when the ladders are saved
     */
    public boolean fileSave() {
        return fileActions_.fileSave();
    }

    /**
     *
     * @return true when the ladders are saved to a file chosen by the user
     */
    public boolean fileSaveAs() {
        return fileActions_.fileSaveAs();
    }

    /**
     *
     * @return true when the ladders are exported to a pdf file
     */
    public boolean exportPdf() {
        return fileActions_.exportPdf();
    }

    public boolean exportPdf(LadderPdfOptions options) {
        return fileActions_.exportPdf(options);
    }

    public String getFileName() {
        return fileStore_.getFileName();
    }

    /**
     *
     * @return
     */
    public Path getFilePath() {
        return fileStore_.getFilePath();
    }

    public String snapshot(String filterJson) {
        return telemetry_.snapshotJson(ioStore_, isCycling_, lastCycleTime_,
                minCycleTime_, maxCycleTime_, filterJson);
    }

    public String addresses(boolean includeLocal) {
        return telemetry_.addressesJson(ioStore_, includeLocal);
    }

    public String structure(boolean includeScripts) {
        synchronized (lock_) {
            if (ladders_ != null) {
                return telemetry_.structureJson(ladders_, includeScripts);
            }
        }
        if (Platform.isFxApplicationThread() && (tabLadder_ != null)) {
            int size = tabLadder_.getTabs().size();
            Ladder[] editorLadders = new Ladder[size];
            for (int i = 0; i < size; i++) {
                LadderPane pane = (LadderPane) ((ScrollPane) tabLadder_.getTabs().get(i).getContent())
                        .getContent();
                if (pane != null) {
                    editorLadders[i] = pane.getLadder();
                }
            }
            return telemetry_.structureJson(editorLadders, includeScripts);
        }
        return telemetry_.structureJson(null, includeScripts);
    }

    public String setValues(String valuesJson) {
        if (ioStore_.isEmpty()) {
            throw new IllegalStateException(I18n.get("log.ladder.ioEmpty"));
        }
        synchronized (lock_) {
            return telemetry_.setValues(valuesJson, this::setGlobalValuesAtomic);
        }
    }

    public String setWritableBounds(String boundsJson) {
        synchronized (lock_) {
            return telemetry_.setWritableBounds(boundsJson);
        }
    }

    public String getWritableBounds() {
        return telemetry_.getWritableBoundsJson();
    }

    public String applySafeAction(String actionJson) {
        if (ioStore_.isEmpty()) {
            throw new IllegalStateException(I18n.get("log.ladder.ioEmpty"));
        }
        LadderTelemetry.ActionResult result;
        synchronized (lock_) {
            result = telemetry_.applySafeActionDeferredNotify(actionJson, this::setGlobalValuesAtomic);
        }
        telemetry_.notifyListener(result.eventJson());
        return result.responseJson();
    }

    public String startTrace(String optionsJson) {
        return telemetry_.startTrace(optionsJson);
    }

    public void stopTrace() {
        telemetry_.stopTrace();
    }

    public void clearTrace() {
        telemetry_.clearTrace();
    }

    public String trace(int limit) {
        return telemetry_.traceJson(limit);
    }

    public String drainTrace(int limit) {
        return telemetry_.drainTraceJson(limit);
    }

    public String drainObservations(int limit) {
        return telemetry_.drainObservationsJson(limit);
    }

    public String recordFeedback(String feedbackJson) {
        return telemetry_.recordFeedback(feedbackJson);
    }

    void writeLog(final String msg, final boolean err) {
        Console.write(Ladders.class.getName(), msg, err);
        if (err) {
            reportError(msg);
        }
    }
}
