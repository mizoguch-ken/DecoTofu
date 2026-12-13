package ken.mizoguch.ladders;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.image.Image;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.decotofu.PathResolver;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemDiagnostics;
import ken.mizoguch.soem.SoemEtherCATType;

/**
 * Non-modal EtherCAT (SOEM) master/slave live diagnostic console.
 */
final class SoemMonitorDialog {

    private static SoemMonitorDialog instance_;

    private final Stage stage_;
    private final SoemMonitorContext context_;
    private Timeline timeline_;
    private long refreshIntervalMs_ = 1000L;
    private final Consumer<Locale> localeListener_;

    // Top health dashboard widgets
    private final Label lblHealthBadge_ = new Label();
    private final Label lblVersionVal_ = new Label();
    private final Label lblNicChip_ = new Label();
    private final Label chipDc_ = new Label();
    private final Label chipOverlapped_ = new Label();
    private final Label chipPacked_ = new Label();
    private final Label chipRedundant_ = new Label();

    private VBox cardKpiWkc_;
    private VBox cardKpiSlaves_;
    private VBox cardKpiCycle_;
    private VBox cardKpiRx_;
    private VBox cardKpiIo_;
    private VBox cardKpiError_;
    private final Label lblKpiWkcTitle_ = new Label();
    private final Label lblKpiWkcVal_ = new Label();
    private final Label lblKpiDropsVal_ = new Label();
    private final Label lblKpiSlavesTitle_ = new Label();
    private final Label lblKpiSlavesVal_ = new Label();
    private final Label lblKpiMasterStateVal_ = new Label();
    private final Label lblKpiCycleTitle_ = new Label();
    private final Label lblKpiCycleVal_ = new Label();
    private final Label lblKpiDcVal_ = new Label();
    private final Label lblKpiRxTitle_ = new Label();
    private final Label lblKpiRxVal_ = new Label();
    private final Label lblKpiLoadedVal_ = new Label();
    private final Label lblKpiIoTitle_ = new Label();
    private final Label lblKpiIoVal_ = new Label();
    private final Label lblKpiEbusVal_ = new Label();
    private final Label lblKpiErrorTitle_ = new Label();
    private final Label lblKpiErrorVal_ = new Label();
    private final Label lblKpiCheckStateVal_ = new Label();

    // Main Tabs
    private final TabPane tabPane_ = new TabPane();
    private final SoemConnectTabPane connectTab_;
    private final SoemSlavesTabPane slavesTab_;
    private final SoemPdoIoTabPane pdoIoTab_;
    private final SoemDetailsTabPane detailsTab_;
    private final SoemSdoTabPane sdoTab_;
    private final SoemQualityTabPane qualityTab_;

    // Bottom bar
    private final Button btnExportReport_ = new Button();
    private final Button btnResetStats_ = new Button();
    private final Label lblRefreshInterval_ = new Label();
    private final ComboBox<SoemMonitorModels.RefreshIntervalOption> cmbRefreshInterval_ = new ComboBox<>();
    private final CheckBox chkAutoRefresh_ = new CheckBox();
    private final Button btnRefresh_ = new Button();

    @SuppressWarnings("this-escape")
    private SoemMonitorDialog(Stage owner, List<Image> icons, LadderTheme theme, Ladders ladders) {
        stage_ = new Stage(StageStyle.DECORATED);
        stage_.setMinWidth(960.0);
        stage_.setMinHeight(620.0);
        if (owner != null) {
            stage_.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty()) {
            stage_.getIcons().addAll(icons);
        }

        LadderTheme effectiveTheme = (theme != null) ? theme : LadderTheme.LIGHT;
        context_ = new SoemMonitorContext(stage_, tabPane_, ladders, effectiveTheme);

        VBox dashboard = buildDashboard();
        connectTab_ = new SoemConnectTabPane(context_);
        slavesTab_ = new SoemSlavesTabPane(context_);
        pdoIoTab_ = new SoemPdoIoTabPane(context_);
        detailsTab_ = new SoemDetailsTabPane(context_);
        sdoTab_ = new SoemSdoTabPane(context_);
        qualityTab_ = new SoemQualityTabPane(context_);

        context_.bindCoordinators(
                this::refreshData,
                this::updateControlButtons,
                this::clearSessionDiagnostics,
                slavesTab_,
                pdoIoTab_,
                detailsTab_,
                sdoTab_,
                qualityTab_);

        tabPane_.getTabs().setAll(
                connectTab_.tab(),
                slavesTab_.tab(),
                pdoIoTab_.tab(),
                detailsTab_.tab(),
                sdoTab_.tab(),
                qualityTab_.tab());
        VBox.setVgrow(tabPane_, Priority.ALWAYS);

        HBox bottomBar = buildBottomBar();

        VBox root = new VBox(dashboard, tabPane_, bottomBar);
        Scene scene = new Scene(root, 1180.0, 740.0);
        stage_.setScene(scene);
        LadderTheme.applyToScene(scene, effectiveTheme);

        localeListener_ = locale -> Platform.runLater(() -> {
            applyLocalizedTexts();
            refreshData();
        });

        stage_.setOnShown(e -> updateTimelineState());
        stage_.setOnHidden(e -> {
            stopTimeline();
            I18n.removeListener(localeListener_);
            context_.detachMonitorListener();
        });

        buildTimeline(refreshIntervalMs_);
        applyLocalizedTexts();
    }

    private VBox buildDashboard() {
        lblHealthBadge_.getStyleClass().addAll("status-badge", "status-stopped");
        lblVersionVal_.getStyleClass().add("soem-chip");
        lblNicChip_.getStyleClass().add("soem-mono");
        chipDc_.getStyleClass().add("soem-chip");
        chipOverlapped_.getStyleClass().add("soem-chip");
        chipPacked_.getStyleClass().add("soem-chip");
        chipRedundant_.getStyleClass().add("soem-chip");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox topRow = new HBox(
                8.0,
                lblHealthBadge_,
                lblVersionVal_,
                lblNicChip_,
                spacer,
                chipDc_,
                chipOverlapped_,
                chipPacked_,
                chipRedundant_);
        topRow.setAlignment(Pos.CENTER_LEFT);

        GridPane kpiGrid = new GridPane();
        kpiGrid.setHgap(8.0);
        kpiGrid.setVgap(2.0);
        for (int i = 0; i < 6; i++) {
            ColumnConstraints col = new ColumnConstraints();
            col.setPercentWidth(100.0 / 6.0);
            kpiGrid.getColumnConstraints().add(col);
        }

        cardKpiWkc_ = kpiCard(lblKpiWkcTitle_, lblKpiWkcVal_, lblKpiDropsVal_);
        cardKpiSlaves_ = kpiCard(lblKpiSlavesTitle_, lblKpiSlavesVal_, lblKpiMasterStateVal_);
        cardKpiCycle_ = kpiCard(lblKpiCycleTitle_, lblKpiCycleVal_, lblKpiDcVal_);
        cardKpiRx_ = kpiCard(lblKpiRxTitle_, lblKpiRxVal_, lblKpiLoadedVal_);
        cardKpiIo_ = kpiCard(lblKpiIoTitle_, lblKpiIoVal_, lblKpiEbusVal_);
        cardKpiError_ = kpiCard(lblKpiErrorTitle_, lblKpiErrorVal_, lblKpiCheckStateVal_);

        kpiGrid.add(cardKpiWkc_, 0, 0);
        kpiGrid.add(cardKpiSlaves_, 1, 0);
        kpiGrid.add(cardKpiCycle_, 2, 0);
        kpiGrid.add(cardKpiRx_, 3, 0);
        kpiGrid.add(cardKpiIo_, 4, 0);
        kpiGrid.add(cardKpiError_, 5, 0);

        VBox box = new VBox(6.0, topRow, kpiGrid);
        box.setPadding(new Insets(8.0, 10.0, 8.0, 10.0));
        box.getStyleClass().add("tool-bar");
        return box;
    }

    private static VBox kpiCard(Label title, Label value, Label sub) {
        title.getStyleClass().add("soem-metric-title");
        value.getStyleClass().add("soem-metric-value");
        sub.getStyleClass().add("command-input-hint");
        VBox card = new VBox(1.0, title, value, sub);
        card.getStyleClass().add("soem-kpi-card");
        return card;
    }

    private static void setCardSeverity(VBox card, String severityClass) {
        if (card == null) {
            return;
        }
        card.getStyleClass().removeAll("soem-kpi-card-ok", "soem-kpi-card-warn", "soem-kpi-card-err");
        if (severityClass != null) {
            card.getStyleClass().add(severityClass);
        }
    }

    private HBox buildBottomBar() {
        cmbRefreshInterval_.getItems().setAll(SoemMonitorModels.REFRESH_INTERVALS);
        cmbRefreshInterval_.getSelectionModel().select(2); // 1 s default
        cmbRefreshInterval_.valueProperty().addListener((obs, o, opt) -> {
            if (opt != null) {
                refreshIntervalMs_ = opt.millis();
                buildTimeline(refreshIntervalMs_);
                updateTimelineState();
            }
        });

        chkAutoRefresh_.setSelected(true);
        chkAutoRefresh_.selectedProperty().addListener((obs, o, n) -> updateTimelineState());

        btnExportReport_.setOnAction(e -> exportDiagnosticReport());
        btnResetStats_.setOnAction(e -> resetLiveStats());
        btnRefresh_.setOnAction(e -> refreshData());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(
                8.0,
                btnExportReport_,
                btnResetStats_,
                spacer,
                lblRefreshInterval_,
                cmbRefreshInterval_,
                chkAutoRefresh_,
                btnRefresh_);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8.0));
        bar.getStyleClass().add("status-bar");
        return bar;
    }

    private void buildTimeline(long intervalMs) {
        if (timeline_ != null) {
            timeline_.stop();
        }
        timeline_ = new Timeline(new KeyFrame(Duration.millis(intervalMs), e -> {
            if (stage_.isShowing() && chkAutoRefresh_.isSelected()) {
                refreshData();
            }
        }));
        timeline_.setCycleCount(Timeline.INDEFINITE);
    }

    static void show(Stage owner, List<Image> icons, LadderTheme theme, Ladders ladders) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> show(owner, icons, theme, ladders));
            return;
        }
        if (instance_ == null) {
            instance_ = new SoemMonitorDialog(owner, icons, theme, ladders);
        } else {
            instance_.context_.setLadders(ladders);
            instance_.applySceneTheme(theme);
            instance_.applyLocalizedTexts();
        }
        I18n.addListener(instance_.localeListener_);
        instance_.context_.attachMonitorListener();
        instance_.refreshData();
        if (!instance_.stage_.isShowing()) {
            instance_.stage_.show();
        }
        instance_.updateTimelineState();
        instance_.stage_.toFront();
        instance_.stage_.requestFocus();
    }

    static void applyTheme(LadderTheme theme) {
        if (instance_ == null) {
            return;
        }
        Runnable task = () -> instance_.applySceneTheme(theme);
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            try {
                Platform.runLater(task);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    static void refreshLocalizedUi() {
        if (instance_ == null) {
            return;
        }
        Runnable task = () -> {
            instance_.applyLocalizedTexts();
            instance_.refreshData();
        };
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            try {
                Platform.runLater(task);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    static void closeIfShowing() {
        if (instance_ == null) {
            return;
        }
        Runnable task = () -> {
            instance_.stopTimeline();
            I18n.removeListener(instance_.localeListener_);
            instance_.context_.detachMonitorListener();
            instance_.context_.shutdown();
            if (instance_.stage_.isShowing()) {
                instance_.stage_.close();
            }
            instance_ = null;
        };
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            try {
                Platform.runLater(task);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    private void applySceneTheme(LadderTheme theme) {
        LadderTheme effective = (theme != null) ? theme : LadderTheme.LIGHT;
        context_.setTheme(effective);
        if (stage_.getScene() != null) {
            LadderTheme.applyToScene(stage_.getScene(), effective);
        }
        slavesTab_.applyTheme(effective);
        qualityTab_.applyTheme(effective);
    }

    private void applyLocalizedTexts() {
        stage_.setTitle(I18n.get("soem.monitor.title"));

        lblKpiWkcTitle_.setText(I18n.get("soem.monitor.wkc"));
        lblKpiSlavesTitle_.setText(I18n.get("soem.monitor.kpi.slavesOp"));
        lblKpiCycleTitle_.setText(I18n.get("soem.monitor.kpi.cycle"));
        lblKpiRxTitle_.setText(I18n.get("soem.monitor.kpi.rxFrames"));
        lblKpiIoTitle_.setText(I18n.get("soem.monitor.kpi.ioEbus"));
        lblKpiErrorTitle_.setText(I18n.get("soem.monitor.error"));
        chipDc_.setText(I18n.get("soem.monitor.mode.dc"));
        chipOverlapped_.setText(I18n.get("soem.monitor.mode.overlapped"));
        chipPacked_.setText(I18n.get("soem.monitor.mode.packed"));
        chipRedundant_.setText(I18n.get("soem.monitor.mode.redundant"));

        connectTab_.applyLocalizedTexts();
        slavesTab_.applyLocalizedTexts();
        pdoIoTab_.applyLocalizedTexts();
        detailsTab_.applyLocalizedTexts();
        sdoTab_.applyLocalizedTexts();
        qualityTab_.applyLocalizedTexts();

        btnExportReport_.setText(I18n.get("soem.monitor.exportReport"));
        btnResetStats_.setText(I18n.get("soem.monitor.resetStats"));
        lblRefreshInterval_.setText(I18n.get("soem.monitor.refreshInterval"));
        chkAutoRefresh_.setText(I18n.get("soem.monitor.autoRefresh"));
        btnRefresh_.setText(I18n.get("soem.monitor.refresh"));
    }

    private void updateTimelineState() {
        if (timeline_ == null) {
            return;
        }
        if (chkAutoRefresh_.isSelected() && stage_.isShowing()) {
            timeline_.play();
        } else {
            timeline_.stop();
        }
    }

    private void stopTimeline() {
        if (timeline_ != null) {
            timeline_.stop();
        }
    }

    private void refreshData() {
        Soem soem = context_.currentSoem();
        context_.attachMonitorListener();
        SoemDiagnostics.SoemBusSnapshot prev = context_.lastBusSnapshot();
        SoemDiagnostics.SoemBusSnapshot bus = (soem != null) ? soem.busSnapshot() : unloadedSnapshot();
        boolean wasRunning = (prev != null) && prev.running();
        if (bus.running() && !wasRunning && (context_.lastRunningBusSnapshot() != null)) {
            clearSessionDiagnostics();
        }
        context_.setLastBusSnapshot(bus);
        if (bus.running()) {
            context_.setLastRunningBusSnapshot(bus, SoemMonitorModels.REPORT_TIME_FORMAT.format(LocalDateTime.now()));
        } else if (!bus.loaded()) {
            context_.setLastRunningBusSnapshot(null, null);
        }

        connectTab_.maybeAutoLoadAdapters(bus.loaded());

        updateDashboard(bus);
        slavesTab_.refresh(bus, context_.escErrorsBySlave());
        int slaveCount = bus.running() ? bus.slaveCount() : 0;
        pdoIoTab_.updateSlaveCount(slaveCount);
        sdoTab_.updateSlaveCount(slaveCount);
        qualityTab_.updateSlaveCount(slaveCount);
        pdoIoTab_.refreshData(soem, bus);
        updateControlButtons();

        long now = System.nanoTime();
        if (bus.running() && qualityTab_.shouldAutoPollEsc()
                && ((now - context_.lastEscPollNanos()) >= SoemMonitorModels.AUTO_ESC_POLL_INTERVAL_NS)) {
            if (!context_.diagBusy().get()) {
                context_.setLastEscPollNanos(now);
                qualityTab_.readEscCountersAsync(true);
            }
        }
        if (bus.running() && bus.hasError() && qualityTab_.shouldAutoLogEvents()
                && ((now - context_.lastErrorDrainNanos()) >= SoemMonitorModels.AUTO_ERROR_DRAIN_INTERVAL_NS)) {
            if (!context_.diagBusy().get()) {
                context_.setLastErrorDrainNanos(now);
                qualityTab_.popSoemErrorsAsync(true);
            }
        }
    }

    private static SoemDiagnostics.SoemBusSnapshot unloadedSnapshot() {
        return new SoemDiagnostics.SoemBusSnapshot(
                false, false, null, null, null,
                0, 0, 0, 0, 0L, 0L, 0L,
                false, false, false, false, false,
                0, 0, 0, List.of());
    }

    private void updateDashboard(SoemDiagnostics.SoemBusSnapshot bus) {
        boolean loaded = bus.loaded();
        boolean running = bus.running();

        String ver = (loaded && (bus.version() != null) && !bus.version().isBlank())
                ? ("v" + bus.version())
                : "v-";
        lblVersionVal_.setText(ver);
        lblKpiLoadedVal_.setText(
                I18n.get("soem.monitor.loaded") + " "
                        + (loaded ? I18n.get("soem.monitor.yes") : I18n.get("soem.monitor.no")));

        String nic = ((bus.primaryInterface() != null) && !bus.primaryInterface().isBlank())
                ? bus.primaryInterface()
                : "-";
        if ((bus.secondaryInterface() != null) && !bus.secondaryInterface().isBlank()) {
            nic = nic + " / " + bus.secondaryInterface();
        }
        lblNicChip_.setText(I18n.get("soem.monitor.kpi.nic") + " " + nic);

        SoemMonitorModels.setVisibleAndManaged(chipDc_, running && bus.busHasDc());
        SoemMonitorModels.setVisibleAndManaged(chipOverlapped_, loaded && bus.overlappedMode());
        SoemMonitorModels.setVisibleAndManaged(chipPacked_, loaded && bus.packedMode());
        SoemMonitorModels.setVisibleAndManaged(chipRedundant_,
                running && (bus.secondaryInterface() != null) && !bus.secondaryInterface().isBlank());

        if (!running) {
            context_.setPrevWkcDropped(false);
            context_.setLastRxFrames(-1L);
            context_.setLastRxSampleNanos(0L);
            context_.setLastRxFps(0.0);

            setCardSeverity(cardKpiWkc_, null);
            setCardSeverity(cardKpiSlaves_, null);
            setCardSeverity(cardKpiError_, null);

            lblHealthBadge_.getStyleClass().removeAll("status-running", "status-error", "status-stopped");
            lblHealthBadge_.getStyleClass().add(loaded ? "status-stopped" : "status-error");
            lblHealthBadge_.setText(I18n.get(loaded ? "soem.monitor.badge.stopped" : "soem.monitor.badge.unloaded"));

            lblKpiWkcVal_.setText("- / -");
            lblKpiDropsVal_.setText(I18n.get("soem.monitor.kpi.wkcDrops") + " " + context_.wkcDrops());
            lblKpiSlavesVal_.setText("0 / 0");
            lblKpiMasterStateVal_.setText(I18n.get("soem.monitor.runningNo"));
            lblKpiCycleVal_.setText("-");
            lblKpiDcVal_.setText(I18n.get("soem.monitor.dcTime") + " -");
            lblKpiRxVal_.setText("-");
            lblKpiIoVal_.setText(I18n.get("soem.monitor.kpi.ioSummary", "-", "-"));
            lblKpiEbusVal_.setText("E-Bus: -");
            lblKpiErrorVal_.getStyleClass().remove("soem-state-err");
            lblKpiErrorVal_.setText("-");
            lblKpiCheckStateVal_.setText("");
            return;
        }

        int opCount = 0;
        boolean anyAlert = bus.hasError();
        for (SoemDiagnostics.SoemSlaveSnapshot sl : bus.slaves()) {
            boolean isOp = ((sl.state() & 0x0F) == SoemEtherCATType.ec_state.EC_STATE_OPERATIONAL.intValue())
                    && !sl.lost() && ((sl.state() & 0x10) == 0);
            if (isOp) {
                opCount++;
            } else {
                anyAlert = true;
            }
        }
        boolean wkcDropped = (bus.expectedWkc() > 0) && (bus.wkc() < bus.expectedWkc());
        if (wkcDropped) {
            context_.incrementWkcDrops();
            anyAlert = true;
            if (!context_.prevWkcDropped() && qualityTab_.shouldAutoLogEvents()) {
                qualityTab_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                        SoemMonitorModels.nowTimeText(), "WARN", "Master",
                        I18n.get("soem.monitor.event.wkcDrop",
                                SoemMonitorFormatter.formatWkc(bus.wkc()), bus.expectedWkc())));
            }
        }
        context_.setPrevWkcDropped(wkcDropped);

        setCardSeverity(cardKpiWkc_, wkcDropped ? "soem-kpi-card-err" : "soem-kpi-card-ok");
        setCardSeverity(cardKpiSlaves_,
                ((opCount == bus.slaveCount()) && (bus.slaveCount() > 0))
                        ? "soem-kpi-card-ok"
                        : ((opCount > 0) ? "soem-kpi-card-warn" : "soem-kpi-card-err"));
        setCardSeverity(cardKpiError_,
                bus.hasError()
                        ? "soem-kpi-card-err"
                        : (bus.doCheckState() ? "soem-kpi-card-warn" : "soem-kpi-card-ok"));

        lblHealthBadge_.getStyleClass().removeAll("status-running", "status-error", "status-stopped");
        lblHealthBadge_.getStyleClass().add(anyAlert ? "status-error" : "status-running");
        lblHealthBadge_.setText(I18n.get(anyAlert ? "soem.monitor.badge.degraded" : "soem.monitor.badge.op"));

        lblKpiWkcVal_.setText(SoemMonitorFormatter.formatWkc(bus.wkc()) + " / " + bus.expectedWkc());
        lblKpiDropsVal_.setText(I18n.get("soem.monitor.kpi.wkcDrops") + " " + context_.wkcDrops());
        lblKpiSlavesVal_.setText(opCount + " / " + bus.slaveCount());
        lblKpiMasterStateVal_.setText(SoemMonitorFormatter.formatEcState(bus.masterState()));
        lblKpiCycleVal_.setText(SoemMonitorFormatter.formatCycleTime(bus.cycleTimeNs()));
        lblKpiDcVal_.setText(I18n.get("soem.monitor.dcTime") + " " + bus.dcTimeNs() + " ns");

        long nowNs = System.nanoTime();
        long rx = bus.rxFrameCount();
        long prevRx = context_.lastRxFrames();
        if ((prevRx >= 0L) && (nowNs > context_.lastRxSampleNanos()) && (rx >= prevRx)) {
            double dtSec = (nowNs - context_.lastRxSampleNanos()) / 1_000_000_000.0;
            if (dtSec >= 0.1) {
                context_.setLastRxFps((rx - prevRx) / dtSec);
            }
        }
        context_.setLastRxFrames(rx);
        context_.setLastRxSampleNanos(nowNs);
        double fps = context_.lastRxFps();
        lblKpiRxVal_.setText(SoemMonitorFormatter.formatGroupedNumber(rx)
                + ((fps > 0.0) ? String.format(Locale.ROOT, " (%.0f/s)", fps) : ""));

        lblKpiIoVal_.setText(I18n.get("soem.monitor.kpi.ioSummary", bus.totalOutputBytes(), bus.totalInputBytes()));
        lblKpiEbusVal_.setText("E-Bus: " + bus.totalEbusCurrent() + " mA");
        lblKpiErrorVal_.getStyleClass().remove("soem-state-err");
        if (bus.hasError()) {
            lblKpiErrorVal_.getStyleClass().add("soem-state-err");
        }
        lblKpiErrorVal_.setText(bus.hasError() ? I18n.get("soem.monitor.yes") : I18n.get("soem.monitor.no"));
        lblKpiCheckStateVal_.setText(I18n.get(bus.doCheckState()
                ? "soem.monitor.kpi.checkStateActive"
                : "soem.monitor.kpi.checkStateIdle"));

        qualityTab_.addTrendSample(bus.wkc(), bus.expectedWkc(), fps, wkcDropped);
    }

    private void updateControlButtons() {
        Soem soem = context_.currentSoem();
        boolean loaded = (soem != null) && soem.isLoaded();
        boolean running = loaded && soem.isRunning();
        boolean busy = context_.diagBusy().get();
        boolean scanning = context_.scanAllRunning().get();

        connectTab_.updateControlButtons(loaded, running, busy, scanning);
        slavesTab_.updateControlButtons(running, busy);
        pdoIoTab_.updateControlButtons(running, busy);
        detailsTab_.updateControlButtons(running, busy);
        sdoTab_.updateControlButtons(running, busy);
        qualityTab_.updateControlButtons(running, busy);
    }

    private void exportDiagnosticReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.get("soem.monitor.exportTitle"));
        FileChooser.ExtensionFilter txtFilter = new FileChooser.ExtensionFilter(
                I18n.get("soem.monitor.exportFilterTxt"), "*.txt");
        FileChooser.ExtensionFilter jsonFilter = new FileChooser.ExtensionFilter(
                I18n.get("soem.monitor.exportFilterJson"), "*.json");
        chooser.getExtensionFilters().addAll(txtFilter, jsonFilter);
        chooser.setInitialFileName("soem_diagnostic_report_"
                + SoemMonitorModels.FILE_TIME_FORMAT.format(LocalDateTime.now()) + ".txt");
        Path appDir = PathResolver.applicationDirectory(SoemMonitorDialog.class);
        if (Files.isDirectory(appDir)) {
            chooser.setInitialDirectory(appDir.toFile());
        }
        File target = chooser.showSaveDialog(stage_);
        if (target == null) {
            return;
        }
        Soem soem = context_.currentSoem();
        SoemDiagnostics.SoemBusSnapshot bus = (soem != null) ? soem.busSnapshot() : context_.lastBusSnapshot();
        List<SoemMonitorFormatter.DiagnosticEvent> events = qualityTab_.snapshotEvents();
        boolean writeJson = target.getName().toLowerCase(Locale.ROOT).endsWith(".json")
                || (chooser.getSelectedExtensionFilter() == jsonFilter
                        && !target.getName().toLowerCase(Locale.ROOT).endsWith(".txt"));
        String report = writeJson
                ? SoemMonitorFormatter.buildDiagnosticReportJson(
                        bus, context_.lastRunningBusSnapshot(), context_.lastRunningSnapshotTime(),
                        context_.currentAdapters(), context_.lastEscCounters(), context_.lastSlaveInfoJson(),
                        events, context_.wkcDrops(), context_.lastRxFps())
                : SoemMonitorFormatter.buildDiagnosticReport(
                        bus, context_.lastRunningBusSnapshot(), context_.lastRunningSnapshotTime(),
                        context_.currentAdapters(), context_.lastEscCounters(), context_.lastSlaveInfoJson(),
                        events);
        try {
            Files.writeString(target.toPath(), report, StandardCharsets.UTF_8);
            qualityTab_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                    SoemMonitorModels.nowTimeText(), "OK", "Report",
                    I18n.get("soem.monitor.exportSuccess", target.getAbsolutePath())));
        } catch (IOException ex) {
            Console.writeStackTrace(SoemMonitorDialog.class.getName(), ex);
            qualityTab_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                    SoemMonitorModels.nowTimeText(), "ERROR", "Report",
                    I18n.get("soem.monitor.exportFailed", ex.getMessage())));
        }
    }

    private void resetLiveStats() {
        SoemDiagnostics.SoemBusSnapshot bus = context_.lastBusSnapshot();
        context_.resetStatsCounters((bus != null) ? bus.rxFrameCount() : -1L, System.nanoTime());
        qualityTab_.clearTrendAndPrevEsc();
        refreshData();
    }

    private void clearSessionDiagnostics() {
        context_.setLastRunningBusSnapshot(null, null);
        context_.setLastSlaveInfoJson(null);
        context_.setCurrentSlaveInfo(null);
        context_.setLastEscCounters(List.of());
        context_.escErrorsBySlave().clear();
        context_.resetAllTimingAndCounters();

        slavesTab_.resetSessionState();
        pdoIoTab_.resetSessionState();
        detailsTab_.resetSessionState();
        sdoTab_.resetSessionState();
        qualityTab_.resetSessionState();
    }

    static String formatEcState(int state) {
        return SoemMonitorFormatter.formatEcState(state);
    }
}
