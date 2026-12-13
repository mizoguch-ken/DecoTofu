package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemDiagnostics;

/**
 * Tab 3 of {@link SoemMonitorDialog}: raw slave process data bytes, bit-LED test outputs,
 * multi-type decoder strip, named CoE PDO signals, and ladder-registered SOEM I/O table.
 */
final class SoemPdoIoTabPane {

    private final SoemMonitorContext context_;
    private final Tab tab_ = new Tab();

    private final TabPane pdoSubTabs_ = new TabPane();
    private final Tab tabPdoRaw_ = new Tab();
    private final Tab tabPdoNamed_ = new Tab();

    private final Label lblPdoTitle_ = new Label();
    private final Label lblPdoSlave_ = new Label();
    private final ComboBox<Integer> cmbPdoSlave_ = new ComboBox<>();
    private final Label lblPdoDir_ = new Label();
    private final ComboBox<SoemMonitorModels.PdoDirection> cmbPdoDir_ = new ComboBox<>();
    private final CheckBox chkPdoAllowWrite_ = new CheckBox();
    private final Label lblPdoBitOffset_ = new Label();
    private final TextField txtPdoBitOffset_ = new TextField("0");
    private final Label lblPdoBitMask_ = new Label();
    private final TextField txtPdoBitMask_ = new TextField("0x01");
    private final Label lblPdoValue_ = new Label();
    private final TextField txtPdoValue_ = new TextField("1");
    private final Button btnPdoWrite_ = new Button();
    private final Button btnPdoClearOutputs_ = new Button();
    private final Label lblPdoWriteStatus_ = new Label();

    private final Label lblBitStripTitle_ = new Label();
    private final Button[] btnBitLeds_ = new Button[8];
    private final Label lblMultiTypeTitle_ = new Label();
    private final Label lblMultiTypeValues_ = new Label("-");
    private int selectedPdoByteOffset_;

    private final TableView<SoemMonitorModels.PdoByteRowModel> tablePdoBytes_ = new TableView<>();
    private final TableColumn<SoemMonitorModels.PdoByteRowModel, String> colPdoOffset_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.PdoByteRowModel, String> colPdoBits_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.PdoByteRowModel, String> colPdoHex_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.PdoByteRowModel, String> colPdoUint_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.PdoByteRowModel, String> colPdoSint_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.PdoByteRowModel, String> colPdoBin_ = new TableColumn<>();

    private final Button btnLoadPdoMap_ = new Button();
    private final TextField txtNamedPdoFilter_ = new TextField();
    private final Label lblNamedPdoHint_ = new Label();
    private final ObservableList<SoemMonitorModels.NamedPdoRow> namedPdoRows_ = FXCollections.observableArrayList();
    private final FilteredList<SoemMonitorModels.NamedPdoRow> filteredNamedPdoRows_ =
            new FilteredList<>(namedPdoRows_, r -> true);
    private final TableView<SoemMonitorModels.NamedPdoRow> tableNamedPdo_ = new TableView<>(filteredNamedPdoRows_);
    private final TableColumn<SoemMonitorModels.NamedPdoRow, String> colNamedDir_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.NamedPdoRow, String> colNamedPdo_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.NamedPdoRow, String> colNamedObj_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.NamedPdoRow, String> colNamedName_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.NamedPdoRow, String> colNamedType_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.NamedPdoRow, String> colNamedBits_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.NamedPdoRow, String> colNamedValue_ = new TableColumn<>();

    private final Label lblIoTitle_ = new Label();
    private final TextField txtIoFilter_ = new TextField();
    private final TableView<SoemMonitorModels.RegisteredIoRow> tableIo_ = new TableView<>();
    private final TableColumn<SoemMonitorModels.RegisteredIoRow, String> colIoDir_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.RegisteredIoRow, String> colIoAddress_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.RegisteredIoRow, String> colIoSlave_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.RegisteredIoRow, String> colIoOffset_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.RegisteredIoRow, String> colIoMask_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.RegisteredIoRow, String> colIoValue_ = new TableColumn<>();
    private final MenuItem menuIoOpenPdo_ = new MenuItem();

    private byte[] prevPdoBytes_;
    private int prevPdoSlave_ = -1;
    private SoemMonitorModels.PdoDirection prevPdoDir_;

    SoemPdoIoTabPane(SoemMonitorContext context) {
        context_ = context;
        setupUi();
    }

    Tab tab() {
        return tab_;
    }

    private void setupUi() {
        lblPdoTitle_.getStyleClass().add("panel-header-label");
        cmbPdoSlave_.setPrefWidth(80.0);
        cmbPdoDir_.getItems().setAll(SoemMonitorModels.PdoDirection.values());
        cmbPdoDir_.getSelectionModel().select(SoemMonitorModels.PdoDirection.INPUTS);
        cmbPdoDir_.setPrefWidth(155.0);

        cmbPdoSlave_.valueProperty().addListener((obs, o, n) -> {
            prevPdoBytes_ = null;
            selectedPdoByteOffset_ = 0;
            refreshPdoBytesTable(context_.lastBusSnapshot());
            updatePdoWriteControls();
        });
        cmbPdoDir_.valueProperty().addListener((obs, o, n) -> {
            prevPdoBytes_ = null;
            selectedPdoByteOffset_ = 0;
            refreshPdoBytesTable(context_.lastBusSnapshot());
            updatePdoWriteControls();
        });

        HBox pdoSelectBar = new HBox(8.0, lblPdoTitle_, lblPdoSlave_, cmbPdoSlave_, lblPdoDir_, cmbPdoDir_);
        pdoSelectBar.setAlignment(Pos.CENTER_LEFT);
        pdoSelectBar.setPadding(new Insets(6.0, 8.0, 4.0, 8.0));

        txtPdoBitOffset_.setPrefWidth(64.0);
        txtPdoBitMask_.setPrefWidth(80.0);
        txtPdoValue_.setPrefWidth(80.0);
        lblPdoWriteStatus_.getStyleClass().add("command-input-hint");
        FlowPane pdoWriteBar = new FlowPane(6.0, 4.0);
        pdoWriteBar.setAlignment(Pos.CENTER_LEFT);
        pdoWriteBar.setPadding(new Insets(2.0, 8.0, 6.0, 8.0));
        pdoWriteBar.getChildren().addAll(
                chkPdoAllowWrite_,
                lblPdoBitOffset_, txtPdoBitOffset_,
                lblPdoBitMask_, txtPdoBitMask_,
                lblPdoValue_, txtPdoValue_,
                btnPdoWrite_,
                btnPdoClearOutputs_,
                lblPdoWriteStatus_);

        chkPdoAllowWrite_.selectedProperty().addListener((obs, o, n) -> {
            updatePdoWriteControls();
            updateBitLedStrip(prevPdoBytes_);
        });
        btnPdoWrite_.setOnAction(e -> writePdoTestOutput());
        btnPdoClearOutputs_.setOnAction(e -> zeroAllOutputsOnSelectedSlave());

        lblBitStripTitle_.getStyleClass().add("soem-mono");
        HBox bitLedBar = new HBox(4.0, lblBitStripTitle_);
        bitLedBar.setAlignment(Pos.CENTER_LEFT);
        bitLedBar.getStyleClass().add("soem-inspector-strip");
        for (int b = 7; b >= 0; b--) {
            final int bit = b;
            Button led = new Button("b" + bit + ":0");
            led.getStyleClass().addAll("soem-bit-led", "soem-bit-led-off");
            led.setOnAction(e -> toggleOutputBitLed(bit));
            btnBitLeds_[bit] = led;
            bitLedBar.getChildren().add(led);
        }
        VBox.setMargin(bitLedBar, new Insets(0.0, 8.0, 4.0, 8.0));

        lblMultiTypeTitle_.getStyleClass().add("soem-mono");
        lblMultiTypeValues_.getStyleClass().add("soem-mono");
        lblMultiTypeValues_.setWrapText(true);
        HBox multiTypeBar = new HBox(8.0, lblMultiTypeTitle_, lblMultiTypeValues_);
        multiTypeBar.setAlignment(Pos.CENTER_LEFT);
        multiTypeBar.getStyleClass().add("soem-inspector-strip");
        VBox.setMargin(multiTypeBar, new Insets(0.0, 8.0, 6.0, 8.0));

        tablePdoBytes_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colPdoOffset_.setMinWidth(60.0);
        colPdoOffset_.setMaxWidth(80.0);
        colPdoBits_.setMinWidth(80.0);
        colPdoBits_.setMaxWidth(110.0);
        colPdoOffset_.setCellValueFactory(p -> p.getValue().offset_);
        colPdoBits_.setCellValueFactory(p -> p.getValue().bitRange_);
        colPdoHex_.setCellValueFactory(p -> p.getValue().hex_);
        colPdoUint_.setCellValueFactory(p -> p.getValue().unsignedVal_);
        colPdoSint_.setCellValueFactory(p -> p.getValue().signedVal_);
        colPdoBin_.setCellValueFactory(p -> p.getValue().binary_);

        colPdoOffset_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colPdoBits_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colPdoHex_.setCellFactory(c -> createPdoByteCell());
        colPdoUint_.setCellFactory(c -> createPdoByteCell());
        colPdoSint_.setCellFactory(c -> createPdoByteCell());
        colPdoBin_.setCellFactory(c -> createPdoByteCell());
        tablePdoBytes_.getColumns().setAll(
                List.of(colPdoOffset_, colPdoBits_, colPdoHex_, colPdoUint_, colPdoSint_, colPdoBin_));

        tablePdoBytes_.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (n != null) {
                selectedPdoByteOffset_ = n.offsetInt();
                updateBitLedStrip(prevPdoBytes_);
                updateMultiTypeStrip(prevPdoBytes_);
            }
        });

        VBox.setVgrow(tablePdoBytes_, Priority.ALWAYS);
        VBox rawPdoBox = new VBox(bitLedBar, multiTypeBar, tablePdoBytes_);
        tabPdoRaw_.setClosable(false);
        tabPdoRaw_.setContent(rawPdoBox);

        txtNamedPdoFilter_.setPrefWidth(240.0);
        txtNamedPdoFilter_.textProperty().addListener((obs, o, n) -> applyNamedPdoFilter());
        lblNamedPdoHint_.getStyleClass().add("command-input-hint");
        Region namedSpacer = new Region();
        HBox.setHgrow(namedSpacer, Priority.ALWAYS);
        HBox namedBar = new HBox(8.0, btnLoadPdoMap_, txtNamedPdoFilter_, namedSpacer, lblNamedPdoHint_);
        namedBar.setAlignment(Pos.CENTER_LEFT);
        namedBar.setPadding(new Insets(6.0, 8.0, 6.0, 8.0));

        tableNamedPdo_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colNamedDir_.setMinWidth(74.0);
        colNamedDir_.setMaxWidth(96.0);
        colNamedObj_.setMinWidth(88.0);
        colNamedObj_.setMaxWidth(110.0);
        colNamedDir_.setCellValueFactory(p -> p.getValue().dir_);
        colNamedPdo_.setCellValueFactory(p -> p.getValue().pdo_);
        colNamedObj_.setCellValueFactory(p -> p.getValue().object_);
        colNamedName_.setCellValueFactory(p -> p.getValue().name_);
        colNamedType_.setCellValueFactory(p -> p.getValue().type_);
        colNamedBits_.setCellValueFactory(p -> p.getValue().bits_);
        colNamedValue_.setCellValueFactory(p -> p.getValue().liveValue_);
        colNamedDir_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colNamedObj_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colNamedBits_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colNamedValue_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        tableNamedPdo_.getColumns().setAll(List.of(
                colNamedDir_, colNamedPdo_, colNamedObj_, colNamedName_, colNamedType_, colNamedBits_, colNamedValue_));

        tableNamedPdo_.setRowFactory(tv -> {
            TableRow<SoemMonitorModels.NamedPdoRow> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if ((e.getButton() == MouseButton.PRIMARY) && (e.getClickCount() == 2) && !row.isEmpty()) {
                    toggleNamedPdoRowBit(row.getItem().entry());
                }
            });
            return row;
        });

        btnLoadPdoMap_.setOnAction(e -> context_.inspectSlaveInfoAsync(false));

        VBox.setVgrow(tableNamedPdo_, Priority.ALWAYS);
        VBox namedPdoBox = new VBox(namedBar, tableNamedPdo_);
        tabPdoNamed_.setClosable(false);
        tabPdoNamed_.setContent(namedPdoBox);

        pdoSubTabs_.getTabs().setAll(tabPdoRaw_, tabPdoNamed_);
        VBox.setVgrow(pdoSubTabs_, Priority.ALWAYS);
        VBox topPdoPane = new VBox(pdoSelectBar, pdoWriteBar, pdoSubTabs_);

        lblIoTitle_.getStyleClass().add("panel-header-label");
        txtIoFilter_.setPrefWidth(240.0);
        txtIoFilter_.textProperty().addListener((obs, o, n) -> refreshRegisteredIoTable());
        Region ioSpacer = new Region();
        HBox.setHgrow(ioSpacer, Priority.ALWAYS);
        HBox ioHeader = new HBox(8.0, lblIoTitle_, ioSpacer, txtIoFilter_);
        ioHeader.setAlignment(Pos.CENTER_LEFT);
        ioHeader.setPadding(new Insets(6.0, 8.0, 4.0, 8.0));

        tableIo_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colIoDir_.setCellValueFactory(p -> p.getValue().direction_);
        colIoAddress_.setCellValueFactory(p -> p.getValue().address_);
        colIoSlave_.setCellValueFactory(p -> p.getValue().slave_);
        colIoOffset_.setCellValueFactory(p -> p.getValue().bitOffset_);
        colIoMask_.setCellValueFactory(p -> p.getValue().bitMask_);
        colIoValue_.setCellValueFactory(p -> p.getValue().liveValue_);
        colIoMask_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colIoValue_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        tableIo_.getColumns().setAll(List.of(colIoDir_, colIoAddress_, colIoSlave_, colIoOffset_, colIoMask_, colIoValue_));

        ContextMenu ioMenu = new ContextMenu(menuIoOpenPdo_);
        ioMenu.setOnShowing(e -> {
            SoemMonitorModels.RegisteredIoRow sel = tableIo_.getSelectionModel().getSelectedItem();
            menuIoOpenPdo_.setDisable((sel == null) || (sel.slaveRaw() < 1));
        });
        tableIo_.setContextMenu(ioMenu);
        menuIoOpenPdo_.setOnAction(e -> {
            SoemMonitorModels.RegisteredIoRow sel = tableIo_.getSelectionModel().getSelectedItem();
            if ((sel != null) && (sel.slaveRaw() >= 1)) {
                SoemMonitorModels.PdoDirection dir = "OUT".equalsIgnoreCase(sel.directionRaw())
                        ? SoemMonitorModels.PdoDirection.OUTPUTS
                        : SoemMonitorModels.PdoDirection.INPUTS;
                context_.jumpToPdoMonitor(sel.slaveRaw(), dir, sel.offsetRaw(), sel.maskRaw());
            }
        });

        VBox.setVgrow(tableIo_, Priority.ALWAYS);
        VBox bottomIoPane = new VBox(ioHeader, tableIo_);

        SplitPane split = new SplitPane(topPdoPane, bottomIoPane);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.62);
        VBox.setVgrow(split, Priority.ALWAYS);

        tab_.setClosable(false);
        tab_.setContent(split);
    }

    private static TableCell<SoemMonitorModels.PdoByteRowModel, String> createPdoByteCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-mono", "soem-changed");
                TableRow<SoemMonitorModels.PdoByteRowModel> row = getTableRow();
                SoemMonitorModels.PdoByteRowModel data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                getStyleClass().add("soem-mono");
                if (data.isChanged()) {
                    getStyleClass().add("soem-changed");
                }
            }
        };
    }

    void applyLocalizedTexts() {
        tab_.setText(I18n.get("soem.monitor.tab.io"));
        tabPdoRaw_.setText(I18n.get("soem.monitor.pdo.subtab.raw"));
        tabPdoNamed_.setText(I18n.get("soem.monitor.pdo.subtab.named"));
        lblPdoTitle_.setText(I18n.get("soem.monitor.pdo.title"));
        lblPdoSlave_.setText(I18n.get("soem.monitor.pdo.slave"));
        lblPdoDir_.setText(I18n.get("soem.monitor.pdo.direction"));
        chkPdoAllowWrite_.setText(I18n.get("soem.monitor.pdo.allowWrite"));
        lblPdoBitOffset_.setText(I18n.get("soem.monitor.pdo.bitOffset"));
        lblPdoBitMask_.setText(I18n.get("soem.monitor.pdo.bitMask"));
        lblPdoValue_.setText(I18n.get("soem.monitor.pdo.value"));
        btnPdoWrite_.setText(I18n.get("soem.monitor.pdo.write"));
        btnPdoClearOutputs_.setText(I18n.get("soem.monitor.pdo.clearOutputs"));
        lblBitStripTitle_.setText(I18n.get("soem.monitor.pdo.bitStripLabel", selectedPdoByteOffset_));
        lblMultiTypeTitle_.setText(I18n.get("soem.monitor.pdo.multiTypeLabel", selectedPdoByteOffset_));
        colPdoOffset_.setText(I18n.get("soem.monitor.pdo.col.offset"));
        colPdoBits_.setText(I18n.get("soem.monitor.pdo.col.bits"));
        colPdoHex_.setText(I18n.get("soem.monitor.pdo.col.hex"));
        colPdoUint_.setText(I18n.get("soem.monitor.pdo.col.uint"));
        colPdoSint_.setText(I18n.get("soem.monitor.pdo.col.sint"));
        colPdoBin_.setText(I18n.get("soem.monitor.pdo.col.bin"));
        tablePdoBytes_.setPlaceholder(new Label(I18n.get("soem.monitor.pdo.empty")));
        refreshPdoDirectionComboTexts();

        btnLoadPdoMap_.setText(I18n.get("soem.monitor.pdo.loadMap"));
        txtNamedPdoFilter_.setPromptText(I18n.get("soem.monitor.pdo.namedFilterPrompt"));
        lblNamedPdoHint_.setText(I18n.get("soem.monitor.pdo.toggleBitHint"));
        colNamedDir_.setText(I18n.get("soem.monitor.col.direction"));
        colNamedPdo_.setText(I18n.get("soem.monitor.pdo.col.pdo"));
        colNamedObj_.setText(I18n.get("soem.monitor.pdo.col.object"));
        colNamedName_.setText(I18n.get("soem.monitor.pdo.col.signalName"));
        colNamedType_.setText(I18n.get("soem.monitor.pdo.col.signalType"));
        colNamedBits_.setText(I18n.get("soem.monitor.pdo.col.signalBits"));
        colNamedValue_.setText(I18n.get("soem.monitor.pdo.col.liveValue"));
        tableNamedPdo_.setPlaceholder(new Label(I18n.get("soem.monitor.pdo.namedEmpty")));

        lblIoTitle_.setText(I18n.get("soem.monitor.io.title"));
        txtIoFilter_.setPromptText(I18n.get("soem.monitor.io.filterPrompt"));
        colIoDir_.setText(I18n.get("soem.monitor.col.direction"));
        colIoAddress_.setText(I18n.get("ladder.col.address"));
        colIoSlave_.setText(I18n.get("soem.monitor.col.slave"));
        colIoOffset_.setText(I18n.get("soem.monitor.col.bitOffset"));
        colIoMask_.setText(I18n.get("soem.monitor.col.bitMask"));
        colIoValue_.setText(I18n.get("ladder.col.value"));
        tableIo_.setPlaceholder(new Label(I18n.get("soem.monitor.io.empty")));
        menuIoOpenPdo_.setText(I18n.get("soem.monitor.ctx.openPdo"));
    }

    private void refreshPdoDirectionComboTexts() {
        int idx = cmbPdoDir_.getSelectionModel().getSelectedIndex();
        cmbPdoDir_.getItems().setAll(SoemMonitorModels.PdoDirection.values());
        cmbPdoDir_.getSelectionModel().select(Math.max(0, idx));
    }

    void updateControlButtons(boolean running, boolean busy) {
        if (!running) {
            chkPdoAllowWrite_.setSelected(false);
        }
        chkPdoAllowWrite_.setDisable(!running);
        btnLoadPdoMap_.setDisable(!running || busy);
        updatePdoWriteControls();
    }

    void updateSlaveCount(int slaveCount) {
        updateSlaveCombo(cmbPdoSlave_, slaveCount);
    }

    static void updateSlaveCombo(ComboBox<Integer> combo, int slaveCount) {
        Integer prev = combo.getSelectionModel().getSelectedItem();
        if (combo.getItems().size() != slaveCount) {
            List<Integer> items = new ArrayList<>(slaveCount);
            for (int i = 1; i <= slaveCount; i++) {
                items.add(i);
            }
            combo.getItems().setAll(items);
        }
        if (slaveCount <= 0) {
            combo.getSelectionModel().clearSelection();
        } else if ((prev != null) && (prev >= 1) && (prev <= slaveCount)) {
            combo.getSelectionModel().select(prev);
        } else {
            combo.getSelectionModel().select(Integer.valueOf(1));
        }
    }

    void refreshData(Soem soem, SoemDiagnostics.SoemBusSnapshot bus) {
        refreshPdoBytesTable(bus);
        refreshNamedPdoValues(soem, bus);
        refreshRegisteredIoTable();
    }

    void rebuildNamedPdoTable(String slaveInfoJson, Soem soem, SoemDiagnostics.SoemBusSnapshot bus) {
        List<SoemMonitorFormatter.PdoSignalEntry> parsed = SoemMonitorFormatter.parsePdoSignals(slaveInfoJson);
        List<SoemMonitorModels.NamedPdoRow> rows = new ArrayList<>(parsed.size());
        for (SoemMonitorFormatter.PdoSignalEntry sig : parsed) {
            rows.add(new SoemMonitorModels.NamedPdoRow(sig));
        }
        namedPdoRows_.setAll(rows);
        refreshNamedPdoValues(soem, bus);
    }

    void jumpTo(int slave, SoemMonitorModels.PdoDirection dir, Long bitOffset, Long bitMask) {
        if (cmbPdoSlave_.getItems().contains(Integer.valueOf(slave))) {
            cmbPdoSlave_.getSelectionModel().select(Integer.valueOf(slave));
        }
        if (dir != null) {
            cmbPdoDir_.getSelectionModel().select(dir);
        }
        if (bitOffset != null) {
            txtPdoBitOffset_.setText(String.valueOf(bitOffset));
        }
        if (bitMask != null) {
            txtPdoBitMask_.setText("0x" + Long.toHexString(bitMask).toUpperCase(Locale.ROOT));
        }
    }

    void resetSessionState() {
        namedPdoRows_.clear();
        prevPdoBytes_ = null;
        prevPdoSlave_ = -1;
        prevPdoDir_ = null;
    }

    private void updatePdoWriteControls() {
        Soem soem = context_.currentSoem();
        boolean running = (soem != null) && soem.isRunning();
        Integer slave = cmbPdoSlave_.getSelectionModel().getSelectedItem();
        boolean enabled = running && chkPdoAllowWrite_.isSelected() && (slave != null) && (slave >= 1);
        txtPdoBitOffset_.setDisable(!enabled);
        txtPdoBitMask_.setDisable(!enabled);
        txtPdoValue_.setDisable(!enabled);
        btnPdoWrite_.setDisable(!enabled);
        btnPdoClearOutputs_.setDisable(!enabled);
    }

    private void refreshPdoBytesTable(SoemDiagnostics.SoemBusSnapshot bus) {
        Soem soem = context_.currentSoem();
        Integer slave = cmbPdoSlave_.getSelectionModel().getSelectedItem();
        SoemMonitorModels.PdoDirection dir = cmbPdoDir_.getSelectionModel().getSelectedItem();
        if ((soem == null) || (bus == null) || !bus.running() || (slave == null) || (dir == null)) {
            tablePdoBytes_.getItems().clear();
            prevPdoBytes_ = null;
            prevPdoSlave_ = -1;
            prevPdoDir_ = null;
            updateBitLedStrip(null);
            updateMultiTypeStrip(null);
            return;
        }
        byte[] bytes = (dir == SoemMonitorModels.PdoDirection.INPUTS)
                ? soem.readSlaveInputsBytes(slave)
                : soem.readSlaveOutputsBytes(slave);
        if ((bytes == null) || (bytes.length == 0)) {
            tablePdoBytes_.getItems().clear();
            prevPdoBytes_ = null;
            updateBitLedStrip(null);
            updateMultiTypeStrip(null);
            return;
        }
        byte[] comparePrev = ((prevPdoSlave_ == slave) && (prevPdoDir_ == dir)) ? prevPdoBytes_ : null;
        List<SoemMonitorFormatter.ProcessByteRow> rows = SoemMonitorFormatter.buildProcessDataRows(bytes, comparePrev);
        prevPdoBytes_ = bytes;
        prevPdoSlave_ = slave;
        prevPdoDir_ = dir;

        if ((selectedPdoByteOffset_ < 0) || (selectedPdoByteOffset_ >= bytes.length)) {
            selectedPdoByteOffset_ = 0;
        }

        ObservableList<SoemMonitorModels.PdoByteRowModel> items = tablePdoBytes_.getItems();
        if (items.size() == rows.size()) {
            for (int i = 0; i < rows.size(); i++) {
                items.get(i).update(rows.get(i));
            }
            tablePdoBytes_.refresh();
        } else {
            List<SoemMonitorModels.PdoByteRowModel> models = new ArrayList<>(rows.size());
            for (SoemMonitorFormatter.ProcessByteRow r : rows) {
                models.add(new SoemMonitorModels.PdoByteRowModel(r));
            }
            items.setAll(models);
        }

        updateBitLedStrip(bytes);
        updateMultiTypeStrip(bytes);
    }

    private void updateBitLedStrip(byte[] bytes) {
        int off = Math.max(0, selectedPdoByteOffset_);
        lblBitStripTitle_.setText(I18n.get("soem.monitor.pdo.bitStripLabel", off));
        boolean hasByte = (bytes != null) && (off < bytes.length);
        int byteVal = hasByte ? Byte.toUnsignedInt(bytes[off]) : 0;
        SoemMonitorModels.PdoDirection dir = cmbPdoDir_.getSelectionModel().getSelectedItem();
        Soem soem = context_.currentSoem();
        boolean armed = (soem != null) && soem.isRunning()
                && (dir == SoemMonitorModels.PdoDirection.OUTPUTS) && chkPdoAllowWrite_.isSelected() && hasByte;

        for (int b = 0; b < 8; b++) {
            Button led = btnBitLeds_[b];
            boolean on = hasByte && ((byteVal & (1 << b)) != 0);
            led.setText("b" + b + ":" + (hasByte ? (on ? "1" : "0") : "-"));
            led.getStyleClass().removeAll("soem-bit-led-on", "soem-bit-led-off", "soem-bit-led-armed");
            led.getStyleClass().add(on ? "soem-bit-led-on" : "soem-bit-led-off");
            if (armed) {
                led.getStyleClass().add("soem-bit-led-armed");
            }
            led.setDisable(!armed);
        }
    }

    private void updateMultiTypeStrip(byte[] bytes) {
        int off = Math.max(0, selectedPdoByteOffset_);
        lblMultiTypeTitle_.setText(I18n.get("soem.monitor.pdo.multiTypeLabel", off));
        if ((bytes == null) || (off >= bytes.length)) {
            lblMultiTypeValues_.setText("-");
            return;
        }
        SoemMonitorFormatter.PdoMultiTypeView v = SoemMonitorFormatter.decodeMultiTypeAt(bytes, off);
        lblMultiTypeValues_.setText(String.format(
                Locale.ROOT,
                "HEX:[%s]   U8:%s   S8:%s   U16:%s   S16:%s   U32:%s   S32:%s   F32:%s",
                v.hexBytes(), v.uint8(), v.int8(), v.uint16(), v.int16(), v.uint32(), v.int32(), v.float32()));
    }

    private void toggleOutputBitLed(int bit) {
        Soem soem = context_.currentSoem();
        Integer slave = cmbPdoSlave_.getSelectionModel().getSelectedItem();
        SoemMonitorModels.PdoDirection dir = cmbPdoDir_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || !chkPdoAllowWrite_.isSelected()
                || (dir != SoemMonitorModels.PdoDirection.OUTPUTS) || (slave == null) || (slave < 1)) {
            return;
        }
        long bitOffset = (selectedPdoByteOffset_ * 8L) + bit;
        Long current = soem.out(slave, bitOffset, 1L);
        long next = ((current == null) || (current == 0L)) ? 1L : 0L;
        Long res = soem.out(slave, bitOffset, 1L, next);
        if (res != null) {
            lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.writeOk", slave, bitOffset, "0x1", next));
            refreshPdoBytesTable(context_.lastBusSnapshot());
        } else {
            lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.writeFail"));
        }
    }

    private void zeroAllOutputsOnSelectedSlave() {
        Soem soem = context_.currentSoem();
        Integer slave = cmbPdoSlave_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || !chkPdoAllowWrite_.isSelected() || (slave == null) || (slave < 1)) {
            return;
        }
        byte[] outBytes = soem.readSlaveOutputsBytes(slave);
        if ((outBytes == null) || (outBytes.length == 0)) {
            lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.writeFail"));
            return;
        }
        for (int i = 0; i < outBytes.length; i++) {
            soem.out(slave, i * 8L, 0xFFL, 0L);
        }
        lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.clearOutputsOk", outBytes.length, slave));
        refreshPdoBytesTable(context_.lastBusSnapshot());
    }

    private void writePdoTestOutput() {
        Soem soem = context_.currentSoem();
        Integer slave = cmbPdoSlave_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || !chkPdoAllowWrite_.isSelected() || (slave == null) || (slave < 1)) {
            return;
        }
        Long bitOffset = SoemMonitorFormatter.parseHexOrDecLong(txtPdoBitOffset_.getText());
        Long bitMask = SoemMonitorFormatter.parseHexOrDecLong(txtPdoBitMask_.getText());
        Long value = SoemMonitorFormatter.parseHexOrDecLong(txtPdoValue_.getText());
        if ((bitOffset == null) || (bitOffset < 0L) || (bitMask == null) || (bitMask == 0L) || (value == null)) {
            lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.writeFail"));
            return;
        }
        Long res = soem.out(slave, bitOffset, bitMask, value);
        if (res != null) {
            lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.writeOk",
                    slave, bitOffset, "0x" + Long.toHexString(bitMask), value));
            refreshPdoBytesTable(context_.lastBusSnapshot());
            refreshNamedPdoValues(soem, context_.lastBusSnapshot());
        } else {
            lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.writeFail"));
        }
    }

    private void refreshNamedPdoValues(Soem soem, SoemDiagnostics.SoemBusSnapshot bus) {
        if ((soem == null) || (bus == null) || !bus.running() || namedPdoRows_.isEmpty()) {
            return;
        }
        for (SoemMonitorModels.NamedPdoRow row : namedPdoRows_) {
            SoemMonitorFormatter.PdoSignalEntry e = row.entry();
            if (e.bitLength() > 64) {
                row.setLiveValue("(" + e.bitLength() + " bits)");
                continue;
            }
            long mask = (e.bitLength() == 64) ? -1L : ((1L << e.bitLength()) - 1L);
            Long raw = "OUT".equalsIgnoreCase(e.direction())
                    ? soem.out(e.slaveIndex(), e.relBitOffset(), mask)
                    : soem.in(e.slaveIndex(), e.relBitOffset(), mask);
            if (raw == null) {
                row.setLiveValue("-");
            } else {
                row.setLiveValue(SoemMonitorFormatter.formatPdoSignalValue(raw, e.bitLength(), e.dataType()));
            }
        }
    }

    private void toggleNamedPdoRowBit(SoemMonitorFormatter.PdoSignalEntry entry) {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isRunning() || !chkPdoAllowWrite_.isSelected()) {
            return;
        }
        if (!"OUT".equalsIgnoreCase(entry.direction()) || (entry.bitLength() != 1)) {
            return;
        }
        Long cur = soem.out(entry.slaveIndex(), entry.relBitOffset(), 1L);
        long next = ((cur == null) || (cur == 0L)) ? 1L : 0L;
        Long res = soem.out(entry.slaveIndex(), entry.relBitOffset(), 1L, next);
        if (res != null) {
            lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.writeOk",
                    entry.slaveIndex(), entry.relBitOffset(), "0x1", next));
            refreshNamedPdoValues(soem, context_.lastBusSnapshot());
            refreshPdoBytesTable(context_.lastBusSnapshot());
        }
    }

    private void applyNamedPdoFilter() {
        String q = (txtNamedPdoFilter_.getText() != null)
                ? txtNamedPdoFilter_.getText().trim().toLowerCase(Locale.ROOT)
                : "";
        filteredNamedPdoRows_.setPredicate(row -> {
            if (q.isEmpty()) {
                return true;
            }
            return row.dir_.get().toLowerCase(Locale.ROOT).contains(q)
                    || row.pdo_.get().toLowerCase(Locale.ROOT).contains(q)
                    || row.object_.get().toLowerCase(Locale.ROOT).contains(q)
                    || row.name_.get().toLowerCase(Locale.ROOT).contains(q)
                    || row.type_.get().toLowerCase(Locale.ROOT).contains(q);
        });
    }

    private void refreshRegisteredIoTable() {
        tableIo_.getItems().clear();
        Ladders ladders = context_.ladders();
        if (ladders == null) {
            return;
        }
        String filter = (txtIoFilter_.getText() != null)
                ? txtIoFilter_.getText().trim().toLowerCase(Locale.ROOT)
                : "";
        for (LadderRegisterSoemIo reg : ladders.getRegisterSoemIn()) {
            if (matchesIoFilter("IN", reg, filter)) {
                tableIo_.getItems().add(new SoemMonitorModels.RegisteredIoRow(
                        "IN", reg.address(), reg.slave(), reg.bitsOffset(), reg.bitsMask(),
                        formatLiveValue(ladders, reg.address())));
            }
        }
        for (LadderRegisterSoemIo reg : ladders.getRegisterSoemOut()) {
            if (matchesIoFilter("OUT", reg, filter)) {
                tableIo_.getItems().add(new SoemMonitorModels.RegisteredIoRow(
                        "OUT", reg.address(), reg.slave(), reg.bitsOffset(), reg.bitsMask(),
                        formatLiveValue(ladders, reg.address())));
            }
        }
    }

    private static boolean matchesIoFilter(String dir, LadderRegisterSoemIo reg, String filter) {
        if (filter.isEmpty()) {
            return true;
        }
        return dir.toLowerCase(Locale.ROOT).contains(filter)
                || ((reg.address() != null) && reg.address().toLowerCase(Locale.ROOT).contains(filter))
                || String.valueOf(reg.slave()).contains(filter);
    }

    private static String formatLiveValue(Ladders ladders, String address) {
        if ((ladders == null) || (address == null)) {
            return "-";
        }
        Double v = ladders.getValue(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, address);
        if (v == null) {
            return "-";
        }
        int radix = ladders.getDisplayRadix(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, address);
        return LadderNumber.formatDisplay(v, radix);
    }
}
