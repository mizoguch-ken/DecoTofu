package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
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
 * Tab 5 of {@link SoemMonitorDialog}: CoE Object Dictionary browser and SDO read/write console
 * with operation history.
 */
final class SoemSdoTabPane {

    private final SoemMonitorContext context_;
    private final Tab tab_ = new Tab();

    private final Label lblOdTitle_ = new Label();
    private final Button btnLoadOd_ = new Button();
    private final TextField txtOdFilter_ = new TextField();
    private final Label lblOdStatus_ = new Label();
    private final ObservableList<SoemMonitorModels.OdRow> odRows_ = FXCollections.observableArrayList();
    private final FilteredList<SoemMonitorModels.OdRow> filteredOdRows_ = new FilteredList<>(odRows_, r -> true);
    private final TableView<SoemMonitorModels.OdRow> tableOd_ = new TableView<>(filteredOdRows_);
    private final TableColumn<SoemMonitorModels.OdRow, String> colOdIndex_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.OdRow, String> colOdName_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.OdRow, String> colOdType_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.OdRow, String> colOdBits_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.OdRow, String> colOdAccess_ = new TableColumn<>();

    private final Label lblSdoSlave_ = new Label();
    private final ComboBox<Integer> cmbSdoSlave_ = new ComboBox<>();
    private final Label lblSdoPreset_ = new Label();
    private final ComboBox<SoemMonitorModels.SdoPreset> cmbSdoPreset_ = new ComboBox<>();
    private final Label lblSdoIndex_ = new Label();
    private final TextField txtSdoIndex_ = new TextField("0x1008");
    private final Label lblSdoSub_ = new Label();
    private final TextField txtSdoSub_ = new TextField("0");
    private final Label lblSdoType_ = new Label();
    private final ComboBox<SoemMonitorFormatter.SdoDataType> cmbSdoType_ = new ComboBox<>();
    private final Label lblSdoBytes_ = new Label();
    private final TextField txtSdoBytes_ = new TextField("64");
    private final CheckBox chkSdoCa_ = new CheckBox();
    private final Button btnSdoRead_ = new Button();
    private final CheckBox chkSdoAllowWrite_ = new CheckBox();
    private final Label lblSdoWriteVal_ = new Label();
    private final TextField txtSdoWriteVal_ = new TextField();
    private final Button btnSdoWrite_ = new Button();
    private final Label lblSdoResultTitle_ = new Label();
    private final TextArea txtSdoResult_ = new TextArea();
    private final Label lblSdoHistoryTitle_ = new Label();
    private final TableView<SoemMonitorModels.SdoHistoryRow> tableSdoHistory_ = new TableView<>();
    private final TableColumn<SoemMonitorModels.SdoHistoryRow, String> colSdoTime_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SdoHistoryRow, String> colSdoOp_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SdoHistoryRow, String> colSdoTarget_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SdoHistoryRow, String> colSdoType_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SdoHistoryRow, String> colSdoResult_ = new TableColumn<>();

    SoemSdoTabPane(SoemMonitorContext context) {
        context_ = context;
        setupUi();
    }

    Tab tab() {
        return tab_;
    }

    private void setupUi() {
        lblOdTitle_.getStyleClass().add("panel-header-label");
        Region odSpacer = new Region();
        HBox.setHgrow(odSpacer, Priority.ALWAYS);
        HBox odHeader = new HBox(8.0, lblOdTitle_, odSpacer, btnLoadOd_);
        odHeader.setAlignment(Pos.CENTER_LEFT);
        odHeader.setPadding(new Insets(8.0, 8.0, 4.0, 8.0));

        txtOdFilter_.textProperty().addListener((obs, o, n) -> applyOdFilter());
        lblOdStatus_.getStyleClass().add("command-input-hint");
        VBox odTop = new VBox(4.0, odHeader, txtOdFilter_, lblOdStatus_);
        odTop.setPadding(new Insets(0.0, 8.0, 4.0, 8.0));

        tableOd_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colOdIndex_.setMinWidth(74.0);
        colOdIndex_.setMaxWidth(90.0);
        colOdBits_.setMinWidth(44.0);
        colOdBits_.setMaxWidth(56.0);
        colOdAccess_.setMinWidth(60.0);
        colOdAccess_.setMaxWidth(76.0);
        colOdIndex_.setCellValueFactory(p -> p.getValue().indexSub_);
        colOdName_.setCellValueFactory(p -> p.getValue().name_);
        colOdType_.setCellValueFactory(p -> p.getValue().type_);
        colOdBits_.setCellValueFactory(p -> p.getValue().bits_);
        colOdAccess_.setCellValueFactory(p -> p.getValue().access_);
        colOdIndex_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colOdBits_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colOdAccess_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        tableOd_.getColumns().setAll(List.of(colOdIndex_, colOdName_, colOdType_, colOdBits_, colOdAccess_));

        tableOd_.getSelectionModel().selectedItemProperty().addListener((obs, o, row) -> {
            if (row != null) {
                populateSdoFormFromOd(row.entry());
            }
        });
        tableOd_.setRowFactory(tv -> {
            TableRow<SoemMonitorModels.OdRow> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if ((e.getButton() == MouseButton.PRIMARY) && (e.getClickCount() == 2) && !row.isEmpty()) {
                    populateSdoFormFromOd(row.getItem().entry());
                    readSdoAsync();
                }
            });
            return row;
        });
        btnLoadOd_.setOnAction(e -> loadObjectDictionaryAsync());

        VBox.setVgrow(tableOd_, Priority.ALWAYS);
        VBox leftOdPane = new VBox(odTop, tableOd_);

        cmbSdoSlave_.setPrefWidth(76.0);
        cmbSdoPreset_.getItems().setAll(SoemMonitorModels.SDO_PRESETS);
        cmbSdoPreset_.setPrefWidth(220.0);
        cmbSdoType_.getItems().setAll(SoemMonitorFormatter.SdoDataType.values());
        cmbSdoType_.getSelectionModel().select(SoemMonitorFormatter.SdoDataType.STRING);
        cmbSdoType_.setPrefWidth(104.0);

        txtSdoIndex_.setPrefWidth(82.0);
        txtSdoSub_.setPrefWidth(56.0);
        txtSdoBytes_.setPrefWidth(62.0);
        txtSdoWriteVal_.setPrefWidth(160.0);
        HBox.setHgrow(txtSdoWriteVal_, Priority.ALWAYS);

        cmbSdoPreset_.valueProperty().addListener((obs, o, preset) -> {
            if (preset != null) {
                txtSdoIndex_.setText(preset.index());
                txtSdoSub_.setText(preset.subIndex());
                cmbSdoType_.getSelectionModel().select(preset.type());
                txtSdoBytes_.setText(String.valueOf(preset.bytes()));
            }
        });
        cmbSdoType_.valueProperty().addListener((obs, o, type) -> {
            if ((type != null) && type.fixedSize()) {
                txtSdoBytes_.setText(String.valueOf(type.defaultByteSize()));
            }
        });
        chkSdoAllowWrite_.selectedProperty().addListener((obs, o, n) -> updateSdoWriteControls());

        FlowPane row1 = new FlowPane(8.0, 4.0, lblSdoSlave_, cmbSdoSlave_, lblSdoPreset_, cmbSdoPreset_, chkSdoCa_);
        row1.setAlignment(Pos.CENTER_LEFT);

        FlowPane row2 = new FlowPane(
                8.0, 4.0,
                lblSdoIndex_, txtSdoIndex_,
                lblSdoSub_, txtSdoSub_,
                lblSdoType_, cmbSdoType_,
                lblSdoBytes_, txtSdoBytes_,
                btnSdoRead_);
        row2.setAlignment(Pos.CENTER_LEFT);

        HBox row3 = new HBox(8.0, chkSdoAllowWrite_, lblSdoWriteVal_, txtSdoWriteVal_, btnSdoWrite_);
        row3.setAlignment(Pos.CENTER_LEFT);

        VBox formBox = new VBox(6.0, row1, row2, row3);
        formBox.setPadding(new Insets(8.0));

        lblSdoResultTitle_.getStyleClass().add("panel-header-label");
        lblSdoResultTitle_.setPadding(new Insets(2.0, 8.0, 2.0, 8.0));

        txtSdoResult_.setEditable(false);
        txtSdoResult_.setWrapText(true);
        txtSdoResult_.setPrefRowCount(3);
        txtSdoResult_.setMaxHeight(92.0);
        txtSdoResult_.setFont(Font.font("Monospaced", 12.0));
        txtSdoResult_.getStyleClass().add("soem-mono");
        VBox.setMargin(txtSdoResult_, new Insets(0.0, 8.0, 6.0, 8.0));

        lblSdoHistoryTitle_.getStyleClass().add("panel-header-label");
        lblSdoHistoryTitle_.setPadding(new Insets(4.0, 8.0, 4.0, 8.0));

        tableSdoHistory_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colSdoTime_.setMinWidth(84.0);
        colSdoTime_.setMaxWidth(104.0);
        colSdoOp_.setMinWidth(56.0);
        colSdoOp_.setMaxWidth(72.0);
        colSdoTarget_.setMinWidth(120.0);
        colSdoTarget_.setMaxWidth(165.0);
        colSdoType_.setMinWidth(74.0);
        colSdoType_.setMaxWidth(96.0);
        colSdoTime_.setCellValueFactory(p -> p.getValue().time_);
        colSdoOp_.setCellValueFactory(p -> p.getValue().op_);
        colSdoTarget_.setCellValueFactory(p -> p.getValue().target_);
        colSdoType_.setCellValueFactory(p -> p.getValue().type_);
        colSdoResult_.setCellValueFactory(p -> p.getValue().result_);
        colSdoTime_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colSdoTarget_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colSdoResult_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-err", "soem-mono");
                TableRow<SoemMonitorModels.SdoHistoryRow> row = getTableRow();
                SoemMonitorModels.SdoHistoryRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                getStyleClass().add("soem-mono");
                if (data.isError()) {
                    getStyleClass().add("soem-state-err");
                }
            }
        });
        tableSdoHistory_.getColumns().setAll(
                List.of(colSdoTime_, colSdoOp_, colSdoTarget_, colSdoType_, colSdoResult_));
        tableSdoHistory_.setRowFactory(tv -> {
            TableRow<SoemMonitorModels.SdoHistoryRow> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if ((e.getButton() == MouseButton.PRIMARY) && (e.getClickCount() == 2) && !row.isEmpty()) {
                    SoemMonitorModels.SdoHistoryRow item = row.getItem();
                    cmbSdoSlave_.getSelectionModel().select(Integer.valueOf(item.slave_));
                    txtSdoIndex_.setText(item.indexHex_);
                    txtSdoSub_.setText(item.subHex_);
                    if (item.sdoType_ != null) {
                        cmbSdoType_.getSelectionModel().select(item.sdoType_);
                    }
                }
            });
            return row;
        });
        VBox.setVgrow(tableSdoHistory_, Priority.ALWAYS);

        btnSdoRead_.setOnAction(e -> readSdoAsync());
        btnSdoWrite_.setOnAction(e -> writeSdoAsync());

        VBox rightSdoPane = new VBox(formBox, lblSdoResultTitle_, txtSdoResult_, lblSdoHistoryTitle_, tableSdoHistory_);
        SplitPane split = new SplitPane(leftOdPane, rightSdoPane);
        split.setOrientation(Orientation.HORIZONTAL);
        split.setDividerPositions(0.42);
        tab_.setClosable(false);
        tab_.setContent(split);
    }

    void applyLocalizedTexts() {
        tab_.setText(I18n.get("soem.monitor.tab.sdo"));
        lblOdTitle_.setText(I18n.get("soem.monitor.od.title"));
        btnLoadOd_.setText(I18n.get("soem.monitor.od.load"));
        txtOdFilter_.setPromptText(I18n.get("soem.monitor.od.filterPrompt"));
        colOdIndex_.setText(I18n.get("soem.monitor.od.col.index"));
        colOdName_.setText(I18n.get("soem.monitor.od.col.name"));
        colOdType_.setText(I18n.get("soem.monitor.od.col.type"));
        colOdBits_.setText(I18n.get("soem.monitor.od.col.bits"));
        colOdAccess_.setText(I18n.get("soem.monitor.od.col.access"));
        tableOd_.setPlaceholder(new Label(I18n.get("soem.monitor.od.empty")));

        lblSdoSlave_.setText(I18n.get("soem.monitor.sdo.slave"));
        lblSdoPreset_.setText(I18n.get("soem.monitor.sdo.preset"));
        cmbSdoPreset_.setPromptText(I18n.get("soem.monitor.sdo.preset"));
        lblSdoIndex_.setText(I18n.get("soem.monitor.sdo.index"));
        lblSdoSub_.setText(I18n.get("soem.monitor.sdo.subIndex"));
        lblSdoType_.setText(I18n.get("soem.monitor.sdo.type"));
        lblSdoBytes_.setText(I18n.get("soem.monitor.sdo.byteSize"));
        chkSdoCa_.setText(I18n.get("soem.monitor.sdo.ca"));
        btnSdoRead_.setText(I18n.get("soem.monitor.sdo.read"));
        chkSdoAllowWrite_.setText(I18n.get("soem.monitor.sdo.allowWrite"));
        lblSdoWriteVal_.setText(I18n.get("soem.monitor.sdo.writeValue"));
        btnSdoWrite_.setText(I18n.get("soem.monitor.sdo.write"));
        lblSdoResultTitle_.setText(I18n.get("soem.monitor.sdo.result"));
        lblSdoHistoryTitle_.setText(I18n.get("soem.monitor.sdo.historyTitle"));
        colSdoTime_.setText(I18n.get("soem.monitor.sdo.col.time"));
        colSdoOp_.setText(I18n.get("soem.monitor.sdo.col.op"));
        colSdoTarget_.setText(I18n.get("soem.monitor.sdo.col.target"));
        colSdoType_.setText(I18n.get("soem.monitor.sdo.col.type"));
        colSdoResult_.setText(I18n.get("soem.monitor.sdo.col.result"));
        tableSdoHistory_.setPlaceholder(new Label(I18n.get("soem.monitor.sdo.empty")));
    }

    void updateControlButtons(boolean running, boolean busy) {
        if (!running) {
            chkSdoAllowWrite_.setSelected(false);
        }
        boolean hasSdoSlave = running && !busy && (cmbSdoSlave_.getSelectionModel().getSelectedItem() != null);
        btnLoadOd_.setDisable(!hasSdoSlave);
        btnSdoRead_.setDisable(!hasSdoSlave);
        chkSdoAllowWrite_.setDisable(!running);
        updateSdoWriteControls();
    }

    void updateSlaveCount(int slaveCount) {
        SoemPdoIoTabPane.updateSlaveCombo(cmbSdoSlave_, slaveCount);
    }

    void jumpTo(int slave, String indexHex, String subHex,
            SoemMonitorFormatter.SdoDataType type, Integer byteSize) {
        if (cmbSdoSlave_.getItems().contains(Integer.valueOf(slave))) {
            cmbSdoSlave_.getSelectionModel().select(Integer.valueOf(slave));
        }
        if ((indexHex != null) && !indexHex.isBlank()) {
            txtSdoIndex_.setText(indexHex);
        }
        if ((subHex != null) && !subHex.isBlank()) {
            txtSdoSub_.setText(subHex);
        }
        if (type != null) {
            cmbSdoType_.getSelectionModel().select(type);
        }
        if ((byteSize != null) && (byteSize > 0)) {
            txtSdoBytes_.setText(String.valueOf(byteSize));
        }
    }

    void resetSessionState() {
        odRows_.clear();
        lblOdStatus_.setText("");
    }

    private void updateSdoWriteControls() {
        Soem soem = context_.currentSoem();
        boolean running = (soem != null) && soem.isRunning();
        boolean busy = context_.diagBusy().get();
        Integer slave = cmbSdoSlave_.getSelectionModel().getSelectedItem();
        boolean enabled = running && !busy && chkSdoAllowWrite_.isSelected() && (slave != null) && (slave >= 1);
        txtSdoWriteVal_.setDisable(!enabled);
        btnSdoWrite_.setDisable(!enabled);
    }

    private void loadObjectDictionaryAsync() {
        Soem soem = context_.currentSoem();
        Integer slave = cmbSdoSlave_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || (slave == null) || (slave < 1)) {
            return;
        }
        context_.runAsync(false, () -> soem.readSlaveObjectDictionary(slave), entries -> {
            List<SoemMonitorModels.OdRow> rows = new ArrayList<>(entries.size());
            for (SoemDiagnostics.SoemOdEntry e : entries) {
                rows.add(new SoemMonitorModels.OdRow(e));
            }
            odRows_.setAll(rows);
            lblOdStatus_.setText(I18n.get("soem.monitor.od.loaded", rows.size(), slave));
            context_.updateControlButtons();
        });
    }

    private void applyOdFilter() {
        String q = (txtOdFilter_.getText() != null) ? txtOdFilter_.getText().trim().toLowerCase(Locale.ROOT) : "";
        filteredOdRows_.setPredicate(row -> {
            if (q.isEmpty()) {
                return true;
            }
            return row.indexSub_.get().toLowerCase(Locale.ROOT).contains(q)
                    || row.name_.get().toLowerCase(Locale.ROOT).contains(q)
                    || row.type_.get().toLowerCase(Locale.ROOT).contains(q);
        });
    }

    private void populateSdoFormFromOd(SoemDiagnostics.SoemOdEntry od) {
        txtSdoIndex_.setText(String.format(Locale.ROOT, "0x%04X", od.index()));
        txtSdoSub_.setText(String.valueOf(od.subIndex()));
        SoemMonitorFormatter.SdoDataType type = SoemMonitorFormatter.mapCoeDataType(od.dataType(), od.bitLength());
        cmbSdoType_.getSelectionModel().select(type);
        int byteLen = (od.bitLength() > 0) ? Math.max(1, (od.bitLength() + 7) / 8) : type.defaultByteSize();
        txtSdoBytes_.setText(String.valueOf(byteLen));
    }

    private void readSdoAsync() {
        Soem soem = context_.currentSoem();
        Integer slave = cmbSdoSlave_.getSelectionModel().getSelectedItem();
        SoemMonitorFormatter.SdoDataType type = cmbSdoType_.getSelectionModel().getSelectedItem();
        Integer index = SoemMonitorFormatter.parseHexOrDecInt(txtSdoIndex_.getText());
        Integer sub = SoemMonitorFormatter.parseHexOrDecInt(txtSdoSub_.getText());
        Integer byteSize = SoemMonitorFormatter.parseHexOrDecInt(txtSdoBytes_.getText());
        if ((soem == null) || !soem.isRunning() || (slave == null) || (slave < 1)
                || (type == null) || (index == null) || (index < 0) || (index > 0xFFFF)
                || (sub == null) || (sub < 0) || (sub > 0xFF) || (byteSize == null) || (byteSize <= 0)) {
            txtSdoResult_.setText(I18n.get("soem.monitor.sdo.invalidInput"));
            return;
        }
        if (!context_.diagBusy().compareAndSet(false, true)) {
            return;
        }
        boolean ca = chkSdoCa_.isSelected();
        context_.updateControlButtons();
        context_.diagExecutor().execute(() -> {
            Byte[] raw;
            List<String> errs = List.of();
            try {
                raw = soem.sdoRead(slave, index, sub, ca, byteSize);
                if (raw == null) {
                    errs = soem.popAllErrors(4);
                }
            } finally {
                context_.diagBusy().set(false);
            }
            final List<String> sdoErrs = errs;
            Platform.runLater(() -> {
                String idxHex = String.format(Locale.ROOT, "0x%04X", index);
                String subHex = String.valueOf(sub);
                String target = String.format(Locale.ROOT, "#%d  0x%04X:%02X%s",
                        slave, index, sub, ca ? " (CA)" : "");
                if (raw != null) {
                    String decoded = SoemMonitorFormatter.decodeSdoReadValue(type, raw);
                    txtSdoResult_.setText(I18n.get("soem.monitor.sdo.readOk") + "\n" + decoded);
                    addSdoHistory(new SoemMonitorModels.SdoHistoryRow(
                            slave, idxHex, subHex, type, SoemMonitorModels.nowTimeText(), "READ", target, decoded,
                            false));
                } else {
                    String fail = I18n.get("soem.monitor.sdo.readFail");
                    if (!sdoErrs.isEmpty()) {
                        fail = fail + "\n" + String.join("\n", sdoErrs);
                        for (String err : sdoErrs) {
                            context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                                    SoemMonitorModels.nowTimeText(), "ERROR", "#" + slave, err));
                        }
                    }
                    txtSdoResult_.setText(fail);
                    addSdoHistory(new SoemMonitorModels.SdoHistoryRow(
                            slave, idxHex, subHex, type, SoemMonitorModels.nowTimeText(), "READ", target,
                            fail.replace('\n', ' '), true));
                }
                context_.updateControlButtons();
            });
        });
    }

    private void writeSdoAsync() {
        Soem soem = context_.currentSoem();
        Integer slave = cmbSdoSlave_.getSelectionModel().getSelectedItem();
        SoemMonitorFormatter.SdoDataType type = cmbSdoType_.getSelectionModel().getSelectedItem();
        Integer index = SoemMonitorFormatter.parseHexOrDecInt(txtSdoIndex_.getText());
        Integer sub = SoemMonitorFormatter.parseHexOrDecInt(txtSdoSub_.getText());
        if ((soem == null) || !soem.isRunning() || !chkSdoAllowWrite_.isSelected() || (slave == null) || (slave < 1)
                || (type == null) || (index == null) || (index < 0) || (index > 0xFFFF)
                || (sub == null) || (sub < 0) || (sub > 0xFF)) {
            txtSdoResult_.setText(I18n.get("soem.monitor.sdo.invalidInput"));
            return;
        }
        byte[] payload;
        try {
            payload = SoemMonitorFormatter.encodeSdoWriteValue(type, txtSdoWriteVal_.getText());
        } catch (IllegalArgumentException ex) {
            txtSdoResult_.setText(I18n.get("soem.monitor.sdo.invalidInput") + " (" + ex.getMessage() + ")");
            return;
        }
        if (!context_.diagBusy().compareAndSet(false, true)) {
            return;
        }
        boolean ca = chkSdoCa_.isSelected();
        String rawInputText = txtSdoWriteVal_.getText();
        context_.updateControlButtons();
        context_.diagExecutor().execute(() -> {
            Integer wkc;
            List<String> errs = List.of();
            try {
                wkc = soem.sdoWrite(slave, index, sub, ca, payload);
                if ((wkc == null) || (wkc <= 0)) {
                    errs = soem.popAllErrors(4);
                }
            } finally {
                context_.diagBusy().set(false);
            }
            final List<String> sdoErrs = errs;
            Platform.runLater(() -> {
                String idxHex = String.format(Locale.ROOT, "0x%04X", index);
                String subHex = String.valueOf(sub);
                String target = String.format(Locale.ROOT, "#%d  0x%04X:%02X%s",
                        slave, index, sub, ca ? " (CA)" : "");
                if ((wkc != null) && (wkc > 0)) {
                    String msg = I18n.get("soem.monitor.sdo.writeOk", wkc) + " [" + rawInputText + "]";
                    txtSdoResult_.setText(msg);
                    addSdoHistory(new SoemMonitorModels.SdoHistoryRow(
                            slave, idxHex, subHex, type, SoemMonitorModels.nowTimeText(), "WRITE", target, msg,
                            false));
                } else {
                    String msg = I18n.get("soem.monitor.sdo.writeFail", (wkc != null) ? wkc : 0);
                    if (!sdoErrs.isEmpty()) {
                        msg = msg + "\n" + String.join("\n", sdoErrs);
                        for (String err : sdoErrs) {
                            context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                                    SoemMonitorModels.nowTimeText(), "ERROR", "#" + slave, err));
                        }
                    }
                    txtSdoResult_.setText(msg);
                    addSdoHistory(new SoemMonitorModels.SdoHistoryRow(
                            slave, idxHex, subHex, type, SoemMonitorModels.nowTimeText(), "WRITE", target,
                            msg.replace('\n', ' '), true));
                }
                context_.updateControlButtons();
            });
        });
    }

    private void addSdoHistory(SoemMonitorModels.SdoHistoryRow row) {
        ObservableList<SoemMonitorModels.SdoHistoryRow> items = tableSdoHistory_.getItems();
        items.add(0, row);
        while (items.size() > SoemMonitorModels.MAX_SDO_HISTORY) {
            items.remove(items.size() - 1);
        }
    }
}
