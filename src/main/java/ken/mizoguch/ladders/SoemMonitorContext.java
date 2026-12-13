package ken.mizoguch.ladders;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemDiagnostics;
import ken.mizoguch.soem.SoemPluginListener;

/**
 * Shared runtime state, SOEM diagnostic executor, listener lifecycle, and cross-tab navigation
 * coordinator for {@link SoemMonitorDialog} and its tab panes.
 */
final class SoemMonitorContext {

    private final Stage stage_;
    private final TabPane tabPane_;
    private Ladders ladders_;
    private Soem boundSoem_;
    private LadderTheme theme_ = LadderTheme.LIGHT;

    private final ExecutorService diagExecutor_ = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SoemMonitor-Worker");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean diagBusy_ = new AtomicBoolean(false);
    private final AtomicBoolean scanAllRunning_ = new AtomicBoolean(false);
    private final AtomicBoolean scanAllCancel_ = new AtomicBoolean(false);

    private SoemDiagnostics.SoemBusSnapshot lastBusSnapshot_;
    private SoemDiagnostics.SoemBusSnapshot lastRunningBusSnapshot_;
    private String lastRunningSnapshotTime_;
    private List<SoemMonitorFormatter.AdapterEntry> currentAdapters_ = List.of();
    private String lastSlaveInfoJson_;
    private SoemMonitorFormatter.SlaveInfoSummary currentSlaveInfo_;
    private List<SoemDiagnostics.SoemEscErrorCounters> lastEscCounters_ = List.of();
    private final Map<Integer, Integer> escErrorsBySlave_ = new HashMap<>();
    private long wkcDrops_;
    private boolean prevWkcDropped_;
    private long lastRxFrames_ = -1L;
    private long lastRxSampleNanos_;
    private double lastRxFps_;
    private long lastEscPollNanos_;
    private long lastErrorDrainNanos_;

    private Runnable refreshCallback_;
    private Runnable controlButtonsCallback_;
    private Runnable clearDiagnosticsCallback_;

    private SoemSlavesTabPane slavesTab_;
    private SoemPdoIoTabPane pdoIoTab_;
    private SoemDetailsTabPane detailsTab_;
    private SoemSdoTabPane sdoTab_;
    private SoemQualityTabPane qualityTab_;

    private final SoemPluginListener monitorListener_ = new SoemPluginListener() {
        @Override
        public void errorSafeOpErrorSoemEcatCheck(int slave) {
            recordAutoEvent("ERROR", "#" + slave, "soem.monitor.event.safeOpErr");
        }

        @Override
        public void errorSafeOpErrorSoemEcatCheck(int slave, int alStatusCode, String alStatusText) {
            if (alStatusCode != 0) {
                String codeHex = String.format(Locale.ROOT, "%04X", alStatusCode);
                String desc = ((alStatusText != null) && !alStatusText.isBlank()) ? alStatusText : "Unknown";
                recordAutoEventMessage("ERROR", "#" + slave,
                        I18n.get("soem.monitor.event.safeOpErrDetail", codeHex, desc));
            } else {
                errorSafeOpErrorSoemEcatCheck(slave);
            }
        }

        @Override
        public void errorLostSoemEcatCheck(int slave) {
            recordAutoEvent("ERROR", "#" + slave, "soem.monitor.event.lost");
        }

        @Override
        public void warningSafeOpSoemEcatCheck(int slave) {
            recordAutoEvent("WARN", "#" + slave, "soem.monitor.event.safeOp");
        }

        @Override
        public void messageReconfiguredSoemEcatCheck(int slave) {
            recordAutoEvent("INFO", "#" + slave, "soem.monitor.event.reconfigured");
        }

        @Override
        public void messageRecoveredSoemEcatCheck(int slave) {
            recordAutoEvent("OK", "#" + slave, "soem.monitor.event.recovered");
        }

        @Override
        public void messageFoundSoemEcatCheck(int slave) {
            recordAutoEvent("INFO", "#" + slave, "soem.monitor.event.found");
        }

        @Override
        public void messageAllSlavesResumedOperationalSoemEcatCheck() {
            recordAutoEvent("OK", "Group 0", "soem.monitor.event.allResumed");
        }
    };

    SoemMonitorContext(Stage stage, TabPane tabPane, Ladders ladders, LadderTheme theme) {
        stage_ = stage;
        tabPane_ = tabPane;
        ladders_ = ladders;
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;
    }

    void bindCoordinators(Runnable refreshCallback, Runnable controlButtonsCallback,
            Runnable clearDiagnosticsCallback, SoemSlavesTabPane slavesTab, SoemPdoIoTabPane pdoIoTab,
            SoemDetailsTabPane detailsTab, SoemSdoTabPane sdoTab, SoemQualityTabPane qualityTab) {
        refreshCallback_ = refreshCallback;
        controlButtonsCallback_ = controlButtonsCallback;
        clearDiagnosticsCallback_ = clearDiagnosticsCallback;
        slavesTab_ = slavesTab;
        pdoIoTab_ = pdoIoTab;
        detailsTab_ = detailsTab;
        sdoTab_ = sdoTab;
        qualityTab_ = qualityTab;
    }

    Stage stage() {
        return stage_;
    }

    Ladders ladders() {
        return ladders_;
    }

    void setLadders(Ladders ladders) {
        ladders_ = ladders;
    }

    LadderTheme theme() {
        return theme_;
    }

    void setTheme(LadderTheme theme) {
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;
    }

    Soem currentSoem() {
        return (ladders_ != null) ? ladders_.getHostSoem() : null;
    }

    SoemPluginListener monitorListener() {
        return monitorListener_;
    }

    void attachMonitorListener() {
        Soem soem = currentSoem();
        if (boundSoem_ != soem) {
            detachMonitorListener();
            if (soem != null) {
                soem.addMonitorListener(monitorListener_);
                boundSoem_ = soem;
            }
        } else if (soem != null) {
            soem.addMonitorListener(monitorListener_);
        }
    }

    void detachMonitorListener() {
        if (boundSoem_ != null) {
            boundSoem_.removeMonitorListener(monitorListener_);
            boundSoem_ = null;
        }
    }

    void shutdown() {
        scanAllCancel_.set(true);
        diagExecutor_.shutdownNow();
    }

    ExecutorService diagExecutor() {
        return diagExecutor_;
    }

    AtomicBoolean diagBusy() {
        return diagBusy_;
    }

    AtomicBoolean scanAllRunning() {
        return scanAllRunning_;
    }

    AtomicBoolean scanAllCancel() {
        return scanAllCancel_;
    }

    <T> boolean runAsync(boolean silentBackground, Supplier<T> work, Consumer<T> onFxDone) {
        if (!diagBusy_.compareAndSet(false, true)) {
            return false;
        }
        if (!silentBackground) {
            updateControlButtons();
        }
        diagExecutor_.execute(() -> {
            T result;
            try {
                result = work.get();
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> onFxDone.accept(result));
        });
        return true;
    }

    void refreshData() {
        if (refreshCallback_ != null) {
            refreshCallback_.run();
        }
    }

    void updateControlButtons() {
        if (controlButtonsCallback_ != null) {
            controlButtonsCallback_.run();
        }
    }

    void clearSessionDiagnostics() {
        if (clearDiagnosticsCallback_ != null) {
            clearDiagnosticsCallback_.run();
        }
    }

    SoemDiagnostics.SoemBusSnapshot lastBusSnapshot() {
        return lastBusSnapshot_;
    }

    void setLastBusSnapshot(SoemDiagnostics.SoemBusSnapshot snapshot) {
        lastBusSnapshot_ = snapshot;
    }

    SoemDiagnostics.SoemBusSnapshot lastRunningBusSnapshot() {
        return lastRunningBusSnapshot_;
    }

    void setLastRunningBusSnapshot(SoemDiagnostics.SoemBusSnapshot snapshot, String timestamp) {
        lastRunningBusSnapshot_ = snapshot;
        lastRunningSnapshotTime_ = timestamp;
    }

    String lastRunningSnapshotTime() {
        return lastRunningSnapshotTime_;
    }

    List<SoemMonitorFormatter.AdapterEntry> currentAdapters() {
        return currentAdapters_;
    }

    void setCurrentAdapters(List<SoemMonitorFormatter.AdapterEntry> adapters) {
        currentAdapters_ = (adapters != null) ? adapters : List.of();
    }

    String lastSlaveInfoJson() {
        return lastSlaveInfoJson_;
    }

    void setLastSlaveInfoJson(String json) {
        lastSlaveInfoJson_ = json;
    }

    SoemMonitorFormatter.SlaveInfoSummary currentSlaveInfo() {
        return currentSlaveInfo_;
    }

    void setCurrentSlaveInfo(SoemMonitorFormatter.SlaveInfoSummary summary) {
        currentSlaveInfo_ = summary;
    }

    List<SoemDiagnostics.SoemEscErrorCounters> lastEscCounters() {
        return lastEscCounters_;
    }

    void setLastEscCounters(List<SoemDiagnostics.SoemEscErrorCounters> counters) {
        lastEscCounters_ = (counters != null) ? counters : List.of();
    }

    Map<Integer, Integer> escErrorsBySlave() {
        return escErrorsBySlave_;
    }

    long wkcDrops() {
        return wkcDrops_;
    }

    void incrementWkcDrops() {
        wkcDrops_++;
    }

    boolean prevWkcDropped() {
        return prevWkcDropped_;
    }

    void setPrevWkcDropped(boolean dropped) {
        prevWkcDropped_ = dropped;
    }

    long lastRxFrames() {
        return lastRxFrames_;
    }

    void setLastRxFrames(long frames) {
        lastRxFrames_ = frames;
    }

    long lastRxSampleNanos() {
        return lastRxSampleNanos_;
    }

    void setLastRxSampleNanos(long nanos) {
        lastRxSampleNanos_ = nanos;
    }

    double lastRxFps() {
        return lastRxFps_;
    }

    void setLastRxFps(double fps) {
        lastRxFps_ = fps;
    }

    long lastEscPollNanos() {
        return lastEscPollNanos_;
    }

    void setLastEscPollNanos(long nanos) {
        lastEscPollNanos_ = nanos;
    }

    long lastErrorDrainNanos() {
        return lastErrorDrainNanos_;
    }

    void setLastErrorDrainNanos(long nanos) {
        lastErrorDrainNanos_ = nanos;
    }

    void resetStatsCounters(long rxFrames, long nowNanos) {
        wkcDrops_ = 0L;
        prevWkcDropped_ = false;
        lastRxFrames_ = rxFrames;
        lastRxSampleNanos_ = nowNanos;
        lastRxFps_ = 0.0;
    }

    void resetAllTimingAndCounters() {
        resetStatsCounters(-1L, 0L);
        lastEscPollNanos_ = 0L;
        lastErrorDrainNanos_ = 0L;
    }

    void selectTab(Tab tab) {
        if ((tabPane_ != null) && (tab != null)) {
            tabPane_.getSelectionModel().select(tab);
        }
    }

    void jumpToPdoMonitor(int slave, SoemMonitorModels.PdoDirection dir, Long bitOffset, Long bitMask) {
        if (pdoIoTab_ != null) {
            pdoIoTab_.jumpTo(slave, dir, bitOffset, bitMask);
            selectTab(pdoIoTab_.tab());
        }
    }

    void jumpToSdoTab(int slave, String indexHex, String subHex,
            SoemMonitorFormatter.SdoDataType type, Integer byteSize) {
        if (sdoTab_ != null) {
            sdoTab_.jumpTo(slave, indexHex, subHex, type, byteSize);
            selectTab(sdoTab_.tab());
        }
    }

    void jumpToEscRegisterTab(int slave) {
        if (qualityTab_ != null) {
            qualityTab_.jumpToEscRegister(slave);
            selectTab(qualityTab_.tab());
        }
    }

    void inspectSlaveInfoAsync(boolean includeSdo) {
        if (detailsTab_ != null) {
            detailsTab_.inspectSlaveInfoAsync(includeSdo);
        }
    }

    void onSlaveInfoUpdated(String json, SoemMonitorFormatter.SlaveInfoSummary summary) {
        lastSlaveInfoJson_ = json;
        currentSlaveInfo_ = summary;
        if (detailsTab_ != null) {
            detailsTab_.rebuildTreeFromSummary();
        }
        if (pdoIoTab_ != null) {
            pdoIoTab_.rebuildNamedPdoTable(json, currentSoem(), lastBusSnapshot_);
        }
    }

    void onEscErrorsUpdated() {
        if (slavesTab_ != null) {
            slavesTab_.updateTopologyEscOverlay(lastBusSnapshot_, escErrorsBySlave_);
        }
    }

    Integer selectedSlaveIndex() {
        return (slavesTab_ != null) ? slavesTab_.selectedSlaveIndex() : null;
    }

    void recordAutoEvent(String level, String slave, String messageKey) {
        recordAutoEventMessage(level, slave, I18n.get(messageKey));
    }

    void recordAutoEventMessage(String level, String slave, String message) {
        final String ts = SoemMonitorModels.nowTimeText();
        try {
            Platform.runLater(() -> {
                if ((qualityTab_ != null) && qualityTab_.shouldAutoLogEvents()) {
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(ts, level, slave, message));
                }
            });
        } catch (IllegalStateException ignored) {
        }
    }

    void appendLogEvent(SoemMonitorFormatter.DiagnosticEvent ev) {
        if (qualityTab_ != null) {
            qualityTab_.appendLogEvent(ev);
        }
    }
}
