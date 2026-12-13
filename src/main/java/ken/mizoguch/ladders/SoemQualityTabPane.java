package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToIntFunction;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemDiagnostics;

/**
 * Tab 6 of {@link SoemMonitorDialog}: live WKC/Rx trend chart, ESC error counters,
 * raw ESC FPRD/FPWR register inspector, and deduplicated event/error log.
 */
final class SoemQualityTabPane {

    private final SoemMonitorContext context_;
    private final Tab tab_ = new Tab();

    private final SoemTrendChartCanvas trendChart_ = new SoemTrendChartCanvas();
    private final TabPane escSubTabs_ = new TabPane();
    private final Tab tabEscCounters_ = new Tab();
    private final Tab tabEscRegisters_ = new Tab();

    private final Label lblEscTitle_ = new Label();
    private final CheckBox chkAutoPollEsc_ = new CheckBox();
    private final Button btnEscRead_ = new Button();
    private final Button btnEscResetAll_ = new Button();
    private final Button btnEscResetSel_ = new Button();
    private final Label lblEscSummary_ = new Label();
    private final TableView<SoemMonitorModels.EscCounterRow> tableEscErrors_ = new TableView<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscSlave_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscAddr_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscP0_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscP1_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscP2_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscP3_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscFwd_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscPue_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscPdi_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscLostLink_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EscCounterRow, String> colEscTotal_ = new TableColumn<>();

    private final Label lblEscRegSlave_ = new Label();
    private final ComboBox<Integer> cmbEscRegSlave_ = new ComboBox<>();
    private final Label lblEscRegPreset_ = new Label();
    private final ComboBox<SoemMonitorFormatter.EscRegisterPreset> cmbEscRegPreset_ = new ComboBox<>();
    private final Label lblEscRegAddr_ = new Label();
    private final TextField txtEscRegAddr_ = new TextField("0x0110");
    private final Label lblEscRegLen_ = new Label();
    private final TextField txtEscRegLen_ = new TextField("2");
    private final Button btnEscRegRead_ = new Button();
    private final CheckBox chkEscAllowWrite_ = new CheckBox();
    private final Label lblEscWriteHex_ = new Label();
    private final TextField txtEscWriteHex_ = new TextField();
    private final Button btnEscRegWrite_ = new Button();
    private final Label lblEscRegStatus_ = new Label();
    private final TextArea txtEscRegResult_ = new TextArea();

    private final Label lblLogTitle_ = new Label();
    private final ComboBox<String> cmbLogLevelFilter_ = new ComboBox<>();
    private final TextField txtLogFilter_ = new TextField();
    private final Button btnPopError_ = new Button();
    private final CheckBox chkAutoLogEvents_ = new CheckBox();
    private final Button btnClearLog_ = new Button();
    private final Button btnCopyLog_ = new Button();
    private final ObservableList<SoemMonitorModels.EventLogRow> eventLogRows_ = FXCollections.observableArrayList();
    private final FilteredList<SoemMonitorModels.EventLogRow> filteredEventLogRows_ =
            new FilteredList<>(eventLogRows_, r -> true);
    private final TableView<SoemMonitorModels.EventLogRow> tableLog_ = new TableView<>(filteredEventLogRows_);
    private final TableColumn<SoemMonitorModels.EventLogRow, String> colLogTime_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EventLogRow, String> colLogLevel_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EventLogRow, String> colLogSlave_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.EventLogRow, String> colLogMessage_ = new TableColumn<>();

    private final Map<Integer, SoemDiagnostics.SoemEscErrorCounters> prevEscCountersBySlave_ = new HashMap<>();

    SoemQualityTabPane(SoemMonitorContext context) {
        context_ = context;
        setupUi();
    }

    Tab tab() {
        return tab_;
    }

    void applyTheme(LadderTheme theme) {
        trendChart_.setTheme(theme);
    }

    private void setupUi() {
        trendChart_.setTheme(context_.theme());

        lblEscTitle_.getStyleClass().add("panel-header-label");
        lblEscSummary_.getStyleClass().add("command-input-hint");
        Region escSpacer = new Region();
        HBox.setHgrow(escSpacer, Priority.ALWAYS);
        HBox escBar = new HBox(
                8.0,
                lblEscTitle_, escSpacer,
                chkAutoPollEsc_, btnEscRead_, btnEscResetSel_, btnEscResetAll_);
        escBar.setAlignment(Pos.CENTER_LEFT);
        escBar.setPadding(new Insets(6.0, 8.0, 2.0, 8.0));

        lblEscSummary_.setPadding(new Insets(0.0, 8.0, 4.0, 8.0));

        tableEscErrors_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colEscSlave_.setCellValueFactory(p -> p.getValue().slave_);
        colEscAddr_.setCellValueFactory(p -> p.getValue().addr_);
        colEscP0_.setCellValueFactory(p -> p.getValue().p0_);
        colEscP1_.setCellValueFactory(p -> p.getValue().p1_);
        colEscP2_.setCellValueFactory(p -> p.getValue().p2_);
        colEscP3_.setCellValueFactory(p -> p.getValue().p3_);
        colEscFwd_.setCellValueFactory(p -> p.getValue().fwd_);
        colEscPue_.setCellValueFactory(p -> p.getValue().pue_);
        colEscPdi_.setCellValueFactory(p -> p.getValue().pdi_);
        colEscLostLink_.setCellValueFactory(p -> p.getValue().lostLink_);
        colEscTotal_.setCellValueFactory(p -> p.getValue().total_);

        colEscAddr_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colEscP0_.setCellFactory(c -> createEscMetricCell(r -> r.p0Err_));
        colEscP1_.setCellFactory(c -> createEscMetricCell(r -> r.p1Err_));
        colEscP2_.setCellFactory(c -> createEscMetricCell(r -> r.p2Err_));
        colEscP3_.setCellFactory(c -> createEscMetricCell(r -> r.p3Err_));
        colEscFwd_.setCellFactory(c -> createEscMetricCell(r -> r.fwdErr_));
        colEscPue_.setCellFactory(c -> createEscMetricCell(r -> r.pueErr_));
        colEscPdi_.setCellFactory(c -> createEscMetricCell(r -> r.pdiErr_));
        colEscLostLink_.setCellFactory(c -> createEscMetricCell(r -> r.lostLinkErr_));
        colEscTotal_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-op", "soem-state-err", "soem-mono");
                TableRow<SoemMonitorModels.EscCounterRow> row = getTableRow();
                SoemMonitorModels.EscCounterRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                getStyleClass().add("soem-mono");
                if (!data.isReadOk() || (data.totalErr_ > 0)) {
                    getStyleClass().add("soem-state-err");
                } else {
                    getStyleClass().add("soem-state-op");
                }
            }
        });
        tableEscErrors_.getColumns().setAll(List.of(
                colEscSlave_, colEscAddr_, colEscP0_, colEscP1_, colEscP2_, colEscP3_,
                colEscFwd_, colEscPue_, colEscPdi_, colEscLostLink_, colEscTotal_));
        tableEscErrors_.getSelectionModel().selectedItemProperty()
                .addListener((obs, o, n) -> context_.updateControlButtons());
        VBox.setVgrow(tableEscErrors_, Priority.ALWAYS);
        VBox escCounterBox = new VBox(escBar, lblEscSummary_, tableEscErrors_);
        tabEscCounters_.setClosable(false);
        tabEscCounters_.setContent(escCounterBox);

        cmbEscRegSlave_.setPrefWidth(76.0);
        cmbEscRegPreset_.getItems().setAll(SoemMonitorFormatter.EscRegisterPreset.values());
        cmbEscRegPreset_.setPrefWidth(265.0);
        cmbEscRegPreset_.getSelectionModel().select(SoemMonitorFormatter.EscRegisterPreset.DL_STATUS);
        cmbEscRegPreset_.valueProperty().addListener((obs, o, preset) -> {
            if (preset != null) {
                txtEscRegAddr_.setText(String.format(Locale.ROOT, "0x%04X", preset.address()));
                txtEscRegLen_.setText(String.valueOf(preset.length()));
            }
        });
        txtEscRegAddr_.setPrefWidth(78.0);
        txtEscRegLen_.setPrefWidth(54.0);
        txtEscWriteHex_.setPrefWidth(180.0);
        HBox.setHgrow(txtEscWriteHex_, Priority.ALWAYS);
        lblEscRegStatus_.getStyleClass().add("command-input-hint");

        FlowPane regReadBar = new FlowPane(
                8.0, 4.0,
                lblEscRegSlave_, cmbEscRegSlave_,
                lblEscRegPreset_, cmbEscRegPreset_,
                lblEscRegAddr_, txtEscRegAddr_,
                lblEscRegLen_, txtEscRegLen_,
                btnEscRegRead_,
                lblEscRegStatus_);
        regReadBar.setAlignment(Pos.CENTER_LEFT);
        regReadBar.setPadding(new Insets(6.0, 8.0, 4.0, 8.0));

        HBox regWriteBar = new HBox(8.0, chkEscAllowWrite_, lblEscWriteHex_, txtEscWriteHex_, btnEscRegWrite_);
        regWriteBar.setAlignment(Pos.CENTER_LEFT);
        regWriteBar.setPadding(new Insets(2.0, 8.0, 6.0, 8.0));
        chkEscAllowWrite_.selectedProperty().addListener((obs, o, n) -> updateEscWriteControls());

        txtEscRegResult_.setEditable(false);
        txtEscRegResult_.setFont(Font.font("Monospaced", 12.0));
        txtEscRegResult_.getStyleClass().add("soem-mono");
        VBox.setVgrow(txtEscRegResult_, Priority.ALWAYS);
        VBox.setMargin(txtEscRegResult_, new Insets(0.0, 8.0, 6.0, 8.0));

        btnEscRegRead_.setOnAction(e -> readEscRegisterAsync());
        btnEscRegWrite_.setOnAction(e -> writeEscRegisterAsync());

        VBox escRegBox = new VBox(regReadBar, regWriteBar, txtEscRegResult_);
        tabEscRegisters_.setClosable(false);
        tabEscRegisters_.setContent(escRegBox);

        escSubTabs_.getTabs().setAll(tabEscCounters_, tabEscRegisters_);

        lblLogTitle_.getStyleClass().add("panel-header-label");
        chkAutoLogEvents_.setSelected(true);
        cmbLogLevelFilter_.setPrefWidth(92.0);
        txtLogFilter_.setPrefWidth(180.0);
        cmbLogLevelFilter_.valueProperty().addListener((obs, o, n) -> applyLogFilter());
        txtLogFilter_.textProperty().addListener((obs, o, n) -> applyLogFilter());

        Region logSpacer = new Region();
        HBox.setHgrow(logSpacer, Priority.ALWAYS);
        FlowPane logBar = new FlowPane(
                6.0, 4.0,
                lblLogTitle_,
                cmbLogLevelFilter_,
                txtLogFilter_,
                btnPopError_,
                chkAutoLogEvents_,
                btnCopyLog_,
                btnClearLog_);
        logBar.setAlignment(Pos.CENTER_LEFT);
        logBar.setPadding(new Insets(6.0, 8.0, 4.0, 8.0));

        tableLog_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colLogTime_.setMinWidth(88.0);
        colLogTime_.setMaxWidth(106.0);
        colLogLevel_.setMinWidth(58.0);
        colLogLevel_.setMaxWidth(76.0);
        colLogSlave_.setMinWidth(70.0);
        colLogSlave_.setMaxWidth(98.0);
        colLogTime_.setCellValueFactory(p -> p.getValue().time_);
        colLogLevel_.setCellValueFactory(p -> p.getValue().level_);
        colLogSlave_.setCellValueFactory(p -> p.getValue().slave_);
        colLogMessage_.setCellValueFactory(p -> p.getValue().message_);
        colLogTime_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colLogSlave_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colLogMessage_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colLogLevel_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-op", "soem-state-warn", "soem-state-err");
                if (empty || (item == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                switch (item) {
                    case "ERROR" -> getStyleClass().add("soem-state-err");
                    case "WARN" -> getStyleClass().add("soem-state-warn");
                    case "OK" -> getStyleClass().add("soem-state-op");
                    default -> {
                    }
                }
            }
        });
        tableLog_.getColumns().setAll(List.of(colLogTime_, colLogLevel_, colLogSlave_, colLogMessage_));
        VBox.setVgrow(tableLog_, Priority.ALWAYS);
        VBox logBox = new VBox(logBar, tableLog_);

        btnEscRead_.setOnAction(e -> readEscCountersAsync(false));
        btnEscResetAll_.setOnAction(e -> resetEscCountersAsync(0));
        btnEscResetSel_.setOnAction(e -> {
            SoemMonitorModels.EscCounterRow sel = tableEscErrors_.getSelectionModel().getSelectedItem();
            if (sel != null) {
                resetEscCountersAsync(sel.slaveIndex());
            }
        });
        btnPopError_.setOnAction(e -> popSoemErrorsAsync(false));
        btnClearLog_.setOnAction(e -> eventLogRows_.clear());
        btnCopyLog_.setOnAction(e -> copyLogEntries());

        SplitPane split = new SplitPane(escSubTabs_, logBox);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.56);
        VBox.setVgrow(split, Priority.ALWAYS);

        VBox content = new VBox(4.0, trendChart_, split);
        tab_.setClosable(false);
        tab_.setContent(content);
    }

    private static TableCell<SoemMonitorModels.EscCounterRow, String> createEscMetricCell(
            ToIntFunction<SoemMonitorModels.EscCounterRow> valueFn) {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-mono", "soem-state-err");
                TableRow<SoemMonitorModels.EscCounterRow> row = getTableRow();
                SoemMonitorModels.EscCounterRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                getStyleClass().add("soem-mono");
                if (!data.isReadOk() || (valueFn.applyAsInt(data) > 0)) {
                    getStyleClass().add("soem-state-err");
                }
            }
        };
    }

    void applyLocalizedTexts() {
        tab_.setText(I18n.get("soem.monitor.tab.quality"));
        trendChart_.setLabels(
                I18n.get("soem.monitor.trend.wkcTitle"),
                I18n.get("soem.monitor.trend.fpsTitle"),
                I18n.get("soem.monitor.trend.waiting"));
        tabEscCounters_.setText(I18n.get("soem.monitor.esc.subtab.counters"));
        tabEscRegisters_.setText(I18n.get("soem.monitor.esc.subtab.registers"));

        lblEscTitle_.setText(I18n.get("soem.monitor.esc.title"));
        chkAutoPollEsc_.setText(I18n.get("soem.monitor.esc.autoPoll"));
        btnEscRead_.setText(I18n.get("soem.monitor.esc.refresh"));
        btnEscResetAll_.setText(I18n.get("soem.monitor.esc.resetAll"));
        btnEscResetSel_.setText(I18n.get("soem.monitor.esc.resetSelected"));
        colEscSlave_.setText(I18n.get("soem.monitor.col.slave"));
        colEscAddr_.setText(I18n.get("soem.monitor.col.addr"));
        colEscP0_.setText(I18n.get("soem.monitor.esc.col.p0"));
        colEscP1_.setText(I18n.get("soem.monitor.esc.col.p1"));
        colEscP2_.setText(I18n.get("soem.monitor.esc.col.p2"));
        colEscP3_.setText(I18n.get("soem.monitor.esc.col.p3"));
        colEscFwd_.setText(I18n.get("soem.monitor.esc.col.fwd"));
        colEscPue_.setText(I18n.get("soem.monitor.esc.col.pue"));
        colEscPdi_.setText(I18n.get("soem.monitor.esc.col.pdi"));
        colEscLostLink_.setText(I18n.get("soem.monitor.esc.col.lostLink"));
        colEscTotal_.setText(I18n.get("soem.monitor.esc.col.total"));
        tableEscErrors_.setPlaceholder(new Label(I18n.get("soem.monitor.esc.empty")));

        lblEscRegSlave_.setText(I18n.get("soem.monitor.esc.regSlave"));
        lblEscRegPreset_.setText(I18n.get("soem.monitor.esc.regPreset"));
        lblEscRegAddr_.setText(I18n.get("soem.monitor.esc.regAddr"));
        lblEscRegLen_.setText(I18n.get("soem.monitor.esc.regLen"));
        btnEscRegRead_.setText(I18n.get("soem.monitor.esc.regRead"));
        chkEscAllowWrite_.setText(I18n.get("soem.monitor.esc.regAllowWrite"));
        lblEscWriteHex_.setText(I18n.get("soem.monitor.esc.regWriteHex"));
        btnEscRegWrite_.setText(I18n.get("soem.monitor.esc.regWrite"));

        lblLogTitle_.setText(I18n.get("soem.monitor.log.title"));
        refreshLogLevelFilterItems();
        txtLogFilter_.setPromptText(I18n.get("soem.monitor.log.filterPrompt"));
        btnPopError_.setText(I18n.get("soem.monitor.diag.popError"));
        chkAutoLogEvents_.setText(I18n.get("soem.monitor.log.autoEvents"));
        btnCopyLog_.setText(I18n.get("soem.monitor.diag.copyAll"));
        btnClearLog_.setText(I18n.get("soem.monitor.log.clear"));
        colLogTime_.setText(I18n.get("soem.monitor.log.col.time"));
        colLogLevel_.setText(I18n.get("soem.monitor.log.col.level"));
        colLogSlave_.setText(I18n.get("soem.monitor.log.col.slave"));
        colLogMessage_.setText(I18n.get("soem.monitor.log.col.message"));
        tableLog_.setPlaceholder(new Label(I18n.get("soem.monitor.log.empty")));

        refreshEscSummary();
    }

    private void refreshLogLevelFilterItems() {
        int selIdx = Math.max(0, cmbLogLevelFilter_.getSelectionModel().getSelectedIndex());
        String allLabel = I18n.get("soem.monitor.log.levelAll");
        cmbLogLevelFilter_.getItems().setAll(allLabel, "ERROR", "WARN", "OK", "INFO");
        cmbLogLevelFilter_.getSelectionModel().select(Math.min(selIdx, cmbLogLevelFilter_.getItems().size() - 1));
    }

    void updateControlButtons(boolean running, boolean busy) {
        if (!running) {
            chkEscAllowWrite_.setSelected(false);
        }
        btnEscRead_.setDisable(!running || busy);
        btnEscResetAll_.setDisable(!running || busy);
        SoemMonitorModels.EscCounterRow selEsc = tableEscErrors_.getSelectionModel().getSelectedItem();
        btnEscResetSel_.setDisable(!running || busy || (selEsc == null));

        boolean hasEscSlave = running && !busy && (cmbEscRegSlave_.getSelectionModel().getSelectedItem() != null);
        btnEscRegRead_.setDisable(!hasEscSlave);
        chkEscAllowWrite_.setDisable(!running);
        updateEscWriteControls();

        btnPopError_.setDisable(!running || busy);
        btnCopyLog_.setDisable(eventLogRows_.isEmpty());
    }

    private void updateEscWriteControls() {
        Soem soem = context_.currentSoem();
        boolean running = (soem != null) && soem.isRunning();
        boolean busy = context_.diagBusy().get();
        Integer slave = cmbEscRegSlave_.getSelectionModel().getSelectedItem();
        boolean enabled = running && !busy && chkEscAllowWrite_.isSelected() && (slave != null) && (slave >= 1);
        txtEscWriteHex_.setDisable(!enabled);
        btnEscRegWrite_.setDisable(!enabled);
    }

    void updateSlaveCount(int slaveCount) {
        SoemPdoIoTabPane.updateSlaveCombo(cmbEscRegSlave_, slaveCount);
    }

    void addTrendSample(int wkc, int expectedWkc, double rxFps, boolean wkcDropped) {
        trendChart_.addSample(wkc, expectedWkc, rxFps, wkcDropped);
    }

    void clearTrendAndPrevEsc() {
        prevEscCountersBySlave_.clear();
        trendChart_.clear();
    }

    void resetSessionState() {
        prevEscCountersBySlave_.clear();
        tableEscErrors_.getItems().clear();
        refreshEscSummary();
        trendChart_.clear();
    }

    boolean shouldAutoPollEsc() {
        return chkAutoPollEsc_.isSelected();
    }

    boolean shouldAutoLogEvents() {
        return chkAutoLogEvents_.isSelected();
    }

    void jumpToEscRegister(int slave) {
        if (cmbEscRegSlave_.getItems().contains(Integer.valueOf(slave))) {
            cmbEscRegSlave_.getSelectionModel().select(Integer.valueOf(slave));
        }
        escSubTabs_.getSelectionModel().select(tabEscRegisters_);
    }

    void appendLogEvent(SoemMonitorFormatter.DiagnosticEvent ev) {
        if (!eventLogRows_.isEmpty() && eventLogRows_.get(0).matchesBase(ev)) {
            eventLogRows_.get(0).incrementRepeat(ev.timestamp());
            return;
        }
        eventLogRows_.add(0, new SoemMonitorModels.EventLogRow(ev));
        while (eventLogRows_.size() > SoemMonitorModels.MAX_LOG_ENTRIES) {
            eventLogRows_.remove(eventLogRows_.size() - 1);
        }
        btnCopyLog_.setDisable(eventLogRows_.isEmpty());
    }

    List<SoemMonitorFormatter.DiagnosticEvent> snapshotEvents() {
        List<SoemMonitorFormatter.DiagnosticEvent> events = new ArrayList<>(eventLogRows_.size());
        for (SoemMonitorModels.EventLogRow r : eventLogRows_) {
            events.add(r.event());
        }
        return events;
    }

    void readEscCountersAsync(boolean silentBackground) {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isRunning()) {
            return;
        }
        context_.runAsync(silentBackground, soem::readAllEscErrorCounters, counters -> {
            applyEscCounterUpdate(counters);
            context_.updateControlButtons();
        });
    }

    private void applyEscCounterUpdate(List<SoemDiagnostics.SoemEscErrorCounters> counters) {
        SoemMonitorModels.EscCounterRow prevSel = tableEscErrors_.getSelectionModel().getSelectedItem();
        Integer prevSlave = (prevSel != null) ? prevSel.slaveIndex() : null;
        context_.setLastEscCounters(counters);
        context_.escErrorsBySlave().clear();
        tableEscErrors_.getItems().clear();
        for (SoemDiagnostics.SoemEscErrorCounters c : counters) {
            SoemDiagnostics.SoemEscErrorCounters prev = prevEscCountersBySlave_.put(c.slave(), c);
            if (c.readOk()) {
                context_.escErrorsBySlave().put(c.slave(), c.totalErrors());
            }
            SoemMonitorModels.EscCounterRow row = new SoemMonitorModels.EscCounterRow(c, prev);
            tableEscErrors_.getItems().add(row);
            if ((prevSlave != null) && (prevSlave == c.slave())) {
                tableEscErrors_.getSelectionModel().select(row);
            }
        }
        refreshEscSummary();
        context_.onEscErrorsUpdated();
    }

    private void resetEscCountersAsync(int slave) {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isRunning() || !context_.diagBusy().compareAndSet(false, true)) {
            return;
        }
        context_.updateControlButtons();
        context_.diagExecutor().execute(() -> {
            boolean ok;
            List<SoemDiagnostics.SoemEscErrorCounters> counters = List.of();
            try {
                ok = soem.resetEscErrorCounters(slave);
                if (ok) {
                    counters = soem.readAllEscErrorCounters();
                }
            } finally {
                context_.diagBusy().set(false);
            }
            final boolean resetOk = ok;
            final List<SoemDiagnostics.SoemEscErrorCounters> freshCounters = counters;
            Platform.runLater(() -> {
                if (resetOk) {
                    if (slave == 0) {
                        prevEscCountersBySlave_.clear();
                    } else {
                        prevEscCountersBySlave_.remove(slave);
                    }
                    applyEscCounterUpdate(freshCounters);
                    lblEscSummary_.setText(I18n.get("soem.monitor.esc.resetOk"));
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            SoemMonitorModels.nowTimeText(), "INFO", (slave == 0) ? "All" : ("#" + slave),
                            I18n.get("soem.monitor.esc.resetOk")));
                } else {
                    lblEscSummary_.setText(I18n.get("soem.monitor.esc.resetFail"));
                }
                context_.updateControlButtons();
            });
        });
    }

    private void refreshEscSummary() {
        List<SoemDiagnostics.SoemEscErrorCounters> counters = context_.lastEscCounters();
        if (counters.isEmpty()) {
            lblEscSummary_.setText("");
            return;
        }
        long total = 0;
        for (SoemDiagnostics.SoemEscErrorCounters c : counters) {
            total += c.totalErrors();
        }
        if (total == 0) {
            lblEscSummary_.setText(I18n.get("soem.monitor.esc.summaryOk", counters.size()));
        } else {
            lblEscSummary_.setText(I18n.get("soem.monitor.esc.summaryErr", total, counters.size()));
        }
    }

    private void readEscRegisterAsync() {
        Soem soem = context_.currentSoem();
        Integer slave = cmbEscRegSlave_.getSelectionModel().getSelectedItem();
        Integer addr = SoemMonitorFormatter.parseHexOrDecInt(txtEscRegAddr_.getText());
        Integer len = SoemMonitorFormatter.parseHexOrDecInt(txtEscRegLen_.getText());
        if ((soem == null) || !soem.isRunning() || (slave == null) || (slave < 1)
                || (addr == null) || (addr < 0) || (addr > 0xFFFF)
                || (len == null) || (len < 1) || (len > 64)) {
            lblEscRegStatus_.setText(I18n.get("soem.monitor.esc.regInvalidInput"));
            return;
        }
        context_.runAsync(false, () -> soem.readEscRegister(slave, addr, len), snap -> {
            String addrHex = String.format(Locale.ROOT, "%04X", addr);
            if ((snap != null) && snap.readOk()) {
                lblEscRegStatus_.setText(I18n.get("soem.monitor.esc.regReadOk", addrHex, slave, snap.wkc()));
                txtEscRegResult_.setText(SoemMonitorFormatter.decodeEscRegisterSummary(addr, snap.data()));
            } else {
                lblEscRegStatus_.setText(I18n.get("soem.monitor.esc.regReadFail", addrHex, slave));
                txtEscRegResult_.setText("");
            }
            context_.updateControlButtons();
        });
    }

    private void writeEscRegisterAsync() {
        Soem soem = context_.currentSoem();
        Integer slave = cmbEscRegSlave_.getSelectionModel().getSelectedItem();
        Integer addr = SoemMonitorFormatter.parseHexOrDecInt(txtEscRegAddr_.getText());
        if ((soem == null) || !soem.isRunning() || !chkEscAllowWrite_.isSelected() || (slave == null) || (slave < 1)
                || (addr == null) || (addr < 0) || (addr > 0xFFFF)) {
            lblEscRegStatus_.setText(I18n.get("soem.monitor.esc.regInvalidInput"));
            return;
        }
        byte[] payload;
        try {
            payload = SoemMonitorFormatter.encodeSdoWriteValue(
                    SoemMonitorFormatter.SdoDataType.RAW_HEX, txtEscWriteHex_.getText());
        } catch (IllegalArgumentException ex) {
            lblEscRegStatus_.setText(I18n.get("soem.monitor.esc.regInvalidInput"));
            return;
        }
        if ((payload.length < 1) || (payload.length > 64)) {
            lblEscRegStatus_.setText(I18n.get("soem.monitor.esc.regInvalidInput"));
            return;
        }
        context_.runAsync(false, () -> soem.writeEscRegister(slave, addr, payload), wkc -> {
            String addrHex = String.format(Locale.ROOT, "%04X", addr);
            if ((wkc != null) && (wkc > 0)) {
                String msg = I18n.get("soem.monitor.esc.regWriteOk", addrHex, slave, wkc);
                lblEscRegStatus_.setText(msg);
                appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                        SoemMonitorModels.nowTimeText(), "INFO", "#" + slave, msg));
            } else {
                String msg = I18n.get("soem.monitor.esc.regWriteFail", addrHex, slave);
                lblEscRegStatus_.setText(msg);
                appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                        SoemMonitorModels.nowTimeText(), "ERROR", "#" + slave, msg));
            }
            context_.updateControlButtons();
        });
    }

    void popSoemErrorsAsync(boolean silentBackground) {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isRunning()) {
            return;
        }
        context_.runAsync(silentBackground, () -> soem.popAllErrors(32), popped -> {
            if (popped.isEmpty()) {
                if (!silentBackground) {
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            SoemMonitorModels.nowTimeText(), "INFO", "SOEM", I18n.get("soem.monitor.diag.noErrors")));
                }
            } else {
                for (String msg : popped) {
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            SoemMonitorModels.nowTimeText(), "ERROR", "SOEM", msg));
                }
            }
            if (!silentBackground) {
                context_.refreshData();
            }
        });
    }

    private void applyLogFilter() {
        int lvlIdx = cmbLogLevelFilter_.getSelectionModel().getSelectedIndex();
        String selectedLevel = (lvlIdx > 0) ? cmbLogLevelFilter_.getSelectionModel().getSelectedItem() : null;
        String q = (txtLogFilter_.getText() != null) ? txtLogFilter_.getText().trim().toLowerCase(Locale.ROOT) : "";
        filteredEventLogRows_.setPredicate(row -> {
            if ((selectedLevel != null) && !selectedLevel.equals(row.level())) {
                return false;
            }
            if (q.isEmpty()) {
                return true;
            }
            return row.slave().toLowerCase(Locale.ROOT).contains(q)
                    || row.message().toLowerCase(Locale.ROOT).contains(q)
                    || row.level().toLowerCase(Locale.ROOT).contains(q);
        });
    }

    private void copyLogEntries() {
        ObservableList<SoemMonitorModels.EventLogRow> rows = tableLog_.getItems();
        if (rows.isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            SoemMonitorFormatter.DiagnosticEvent ev = rows.get(i).event();
            sb.append('[').append(ev.timestamp()).append("] [").append(ev.level()).append("] [")
                    .append(ev.slave()).append("] ").append(ev.message());
        }
        SoemMonitorModels.copyToClipboard(sb.toString());
    }
}
