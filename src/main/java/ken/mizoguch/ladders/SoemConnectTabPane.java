package ken.mizoguch.ladders;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.decotofu.PathResolver;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemDiagnostics;

/**
 * Tab 1 of {@link SoemMonitorDialog}: SOEM shared-library loading, adapter scanning/probing,
 * master configuration, and slave discovery.
 */
final class SoemConnectTabPane {

    private final SoemMonitorContext context_;
    private final Tab tab_ = new Tab();

    private final Label lblLibraryPath_ = new Label();
    private final TextField txtLibraryPath_ = new TextField("web/plugins/decotofusoem.dll");
    private final Button btnBrowseLib_ = new Button();
    private final Button btnLoadLib_ = new Button();
    private final Label lblSecondaryNic_ = new Label();
    private final ComboBox<SoemMonitorModels.SecondaryNicOption> cmbSecondaryNic_ = new ComboBox<>();
    private final Label lblCycleUs_ = new Label();
    private final TextField txtCycleUs_ = new TextField("1000");
    private final Label lblCycleHint_ = new Label();
    private final Label lblIoSize_ = new Label();
    private final TextField txtIoSize_ = new TextField("4096");
    private final CheckBox chkOverlapped_ = new CheckBox();
    private final CheckBox chkPacked_ = new CheckBox();
    private final Button btnProbeAdapter_ = new Button();
    private final Button btnScanAllAdapters_ = new Button();
    private final Button btnStartMaster_ = new Button();
    private final Button btnStopMaster_ = new Button();
    private final Label lblAdaptersTitle_ = new Label();
    private final Button btnFindAdapters_ = new Button();
    private final Button btnCopyAdapters_ = new Button();
    private final Label lblProbeBanner_ = new Label();
    private final Label lblDiscoveredTitle_ = new Label();

    private final TableView<SoemMonitorModels.AdapterRow> tableAdapters_ = new TableView<>();
    private final TableColumn<SoemMonitorModels.AdapterRow, String> colAdapterIndex_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.AdapterRow, String> colAdapterDesc_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.AdapterRow, String> colAdapterName_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.AdapterRow, String> colAdapterStatus_ = new TableColumn<>();
    private final MenuItem menuCopyAdapterName_ = new MenuItem();
    private final MenuItem menuCopyAdapterJs_ = new MenuItem();
    private final MenuItem menuProbeAdapterItem_ = new MenuItem();
    private final MenuItem menuCopyAdaptersAll_ = new MenuItem();

    private final TableView<SoemMonitorModels.DiscoveredSlaveRow> tableDiscovered_ = new TableView<>();
    private final TableColumn<SoemMonitorModels.DiscoveredSlaveRow, String> colDiscIndex_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.DiscoveredSlaveRow, String> colDiscName_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.DiscoveredSlaveRow, String> colDiscAddr_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.DiscoveredSlaveRow, String> colDiscIds_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.DiscoveredSlaveRow, String> colDiscIo_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.DiscoveredSlaveRow, String> colDiscDc_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.DiscoveredSlaveRow, String> colDiscPorts_ = new TableColumn<>();

    private boolean adaptersAutoLoaded_;
    private String probeBannerKey_;
    private String probeBannerStyle_ = "soem-banner-warn";
    private Object[] probeBannerArgs_;

    SoemConnectTabPane(SoemMonitorContext context) {
        context_ = context;
        setupUi();
    }

    Tab tab() {
        return tab_;
    }

    private void setupUi() {
        txtLibraryPath_.setPrefWidth(280.0);
        HBox.setHgrow(txtLibraryPath_, Priority.ALWAYS);
        HBox libBar = new HBox(8.0, lblLibraryPath_, txtLibraryPath_, btnBrowseLib_, btnLoadLib_);
        libBar.setAlignment(Pos.CENTER_LEFT);
        libBar.setPadding(new Insets(8.0, 8.0, 4.0, 8.0));

        txtCycleUs_.setPrefWidth(68.0);
        txtCycleUs_.textProperty().addListener((obs, o, n) -> updateCycleHint());
        lblCycleHint_.getStyleClass().add("soem-mono");
        txtIoSize_.setPrefWidth(68.0);
        cmbSecondaryNic_.setPrefWidth(210.0);
        cmbSecondaryNic_.getItems().setAll(new SoemMonitorModels.SecondaryNicOption(null, "", -1, true));
        cmbSecondaryNic_.getSelectionModel().selectFirst();

        Region ctrlSpacer = new Region();
        HBox.setHgrow(ctrlSpacer, Priority.ALWAYS);
        FlowPane masterBar = new FlowPane(6.0, 4.0);
        masterBar.getChildren().addAll(
                lblSecondaryNic_, cmbSecondaryNic_,
                lblCycleUs_, txtCycleUs_, lblCycleHint_,
                lblIoSize_, txtIoSize_,
                chkOverlapped_, chkPacked_,
                btnProbeAdapter_, btnScanAllAdapters_, btnStartMaster_, btnStopMaster_);
        masterBar.setAlignment(Pos.CENTER_LEFT);
        masterBar.setPadding(new Insets(4.0, 8.0, 6.0, 8.0));

        lblProbeBanner_.setWrapText(true);
        lblProbeBanner_.setMaxWidth(Double.MAX_VALUE);
        lblProbeBanner_.getStyleClass().add("soem-banner-warn");
        lblProbeBanner_.setVisible(false);
        lblProbeBanner_.setManaged(false);
        VBox.setMargin(lblProbeBanner_, new Insets(0.0, 8.0, 6.0, 8.0));

        tableAdapters_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colAdapterIndex_.setMinWidth(44.0);
        colAdapterIndex_.setMaxWidth(58.0);
        colAdapterIndex_.setCellValueFactory(p -> p.getValue().index_);
        colAdapterDesc_.setCellValueFactory(p -> p.getValue().description_);
        colAdapterName_.setCellValueFactory(p -> p.getValue().name_);
        colAdapterStatus_.setMinWidth(115.0);
        colAdapterStatus_.setMaxWidth(155.0);
        colAdapterStatus_.setCellValueFactory(p -> p.getValue().scanStatus_);
        colAdapterIndex_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colAdapterName_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colAdapterStatus_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-op", "soem-state-warn", "soem-state-err", "soem-mono");
                TableRow<SoemMonitorModels.AdapterRow> row = getTableRow();
                SoemMonitorModels.AdapterRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                getStyleClass().add("soem-mono");
                switch (data.scanState()) {
                    case SoemMonitorModels.AdapterRow.STATUS_FOUND -> getStyleClass().add("soem-state-op");
                    case SoemMonitorModels.AdapterRow.STATUS_NO_SLAVE, SoemMonitorModels.AdapterRow.STATUS_SCANNING ->
                        getStyleClass().add("soem-state-warn");
                    case SoemMonitorModels.AdapterRow.STATUS_OPEN_FAILED -> getStyleClass().add("soem-state-err");
                    default -> {
                    }
                }
            }
        });
        tableAdapters_.getColumns().setAll(
                List.of(colAdapterIndex_, colAdapterDesc_, colAdapterName_, colAdapterStatus_));

        tableAdapters_.setRowFactory(tv -> {
            TableRow<SoemMonitorModels.AdapterRow> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if ((event.getButton() == MouseButton.PRIMARY) && (event.getClickCount() == 2) && !row.isEmpty()) {
                    String name = row.getItem().rawName();
                    SoemMonitorModels.copyToClipboard(name);
                    setProbeBanner("soem.monitor.diag.copied", "soem-banner-ok", null, name);
                }
            });
            return row;
        });

        menuCopyAdapterName_.setOnAction(e -> {
            SoemMonitorModels.AdapterRow row = tableAdapters_.getSelectionModel().getSelectedItem();
            if (row != null) {
                SoemMonitorModels.copyToClipboard(row.rawName());
                setProbeBanner("soem.monitor.diag.copied", "soem-banner-ok", null, row.rawName());
            }
        });
        menuCopyAdapterJs_.setOnAction(e -> {
            SoemMonitorModels.AdapterRow row = tableAdapters_.getSelectionModel().getSelectedItem();
            if (row != null) {
                String lit = SoemMonitorFormatter.formatJsStringLiteral(row.rawName());
                SoemMonitorModels.copyToClipboard(lit);
                setProbeBanner("soem.monitor.diag.copied", "soem-banner-ok", null, lit);
            }
        });
        menuProbeAdapterItem_.setOnAction(e -> probeSelectedAdapter());
        menuCopyAdaptersAll_.setOnAction(e -> {
            String txt = SoemMonitorFormatter.formatAdaptersText(context_.currentAdapters());
            SoemMonitorModels.copyToClipboard(txt);
            setProbeBanner("soem.monitor.diag.copiedAll", "soem-banner-ok", null);
        });

        ContextMenu adapterMenu = new ContextMenu(
                menuProbeAdapterItem_,
                new SeparatorMenuItem(),
                menuCopyAdapterName_,
                menuCopyAdapterJs_,
                menuCopyAdaptersAll_);
        adapterMenu.setOnShowing(e -> {
            boolean hasSel = tableAdapters_.getSelectionModel().getSelectedItem() != null;
            Soem soem = context_.currentSoem();
            boolean canProbe = hasSel && (soem != null) && soem.isLoaded() && !soem.isRunning()
                    && !context_.diagBusy().get();
            menuProbeAdapterItem_.setDisable(!canProbe);
            menuCopyAdapterName_.setDisable(!hasSel);
            menuCopyAdapterJs_.setDisable(!hasSel);
            menuCopyAdaptersAll_.setDisable(context_.currentAdapters().isEmpty());
        });
        tableAdapters_.setContextMenu(adapterMenu);

        Region adapterSpacer = new Region();
        HBox.setHgrow(adapterSpacer, Priority.ALWAYS);
        lblAdaptersTitle_.getStyleClass().add("panel-header-label");
        HBox adaptersHeader = new HBox(8.0, lblAdaptersTitle_, adapterSpacer, btnFindAdapters_, btnCopyAdapters_);
        adaptersHeader.setAlignment(Pos.CENTER_LEFT);
        adaptersHeader.setPadding(new Insets(4.0, 8.0, 4.0, 8.0));
        VBox.setVgrow(tableAdapters_, Priority.ALWAYS);
        VBox adaptersBox = new VBox(adaptersHeader, tableAdapters_);

        tableDiscovered_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colDiscIndex_.setMinWidth(44.0);
        colDiscIndex_.setMaxWidth(60.0);
        colDiscIndex_.setCellValueFactory(p -> p.getValue().index_);
        colDiscName_.setCellValueFactory(p -> p.getValue().name_);
        colDiscAddr_.setCellValueFactory(p -> p.getValue().addr_);
        colDiscIds_.setCellValueFactory(p -> p.getValue().vendorProduct_);
        colDiscIo_.setCellValueFactory(p -> p.getValue().ioBits_);
        colDiscDc_.setCellValueFactory(p -> p.getValue().dc_);
        colDiscPorts_.setCellValueFactory(p -> p.getValue().ports_);
        colDiscIndex_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colDiscAddr_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colDiscIds_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colDiscPorts_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        tableDiscovered_.getColumns().setAll(
                List.of(colDiscIndex_, colDiscName_, colDiscAddr_, colDiscIds_, colDiscIo_, colDiscDc_, colDiscPorts_));

        lblDiscoveredTitle_.getStyleClass().add("panel-header-label");
        HBox discoveredHeader = new HBox(lblDiscoveredTitle_);
        discoveredHeader.setAlignment(Pos.CENTER_LEFT);
        discoveredHeader.setPadding(new Insets(4.0, 8.0, 4.0, 8.0));
        VBox.setVgrow(tableDiscovered_, Priority.ALWAYS);
        VBox discoveredBox = new VBox(discoveredHeader, tableDiscovered_);

        SplitPane split = new SplitPane(adaptersBox, discoveredBox);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.58);
        VBox.setVgrow(split, Priority.ALWAYS);

        VBox content = new VBox(libBar, masterBar, lblProbeBanner_, split);
        tab_.setClosable(false);
        tab_.setContent(content);

        btnBrowseLib_.setOnAction(e -> browseLibrary());
        btnLoadLib_.setOnAction(e -> loadLibrary());
        btnFindAdapters_.setOnAction(e -> reloadAdaptersAsync(true));
        btnCopyAdapters_.setOnAction(e -> {
            String txt = SoemMonitorFormatter.formatAdaptersText(context_.currentAdapters());
            SoemMonitorModels.copyToClipboard(txt);
            setProbeBanner("soem.monitor.diag.copiedAll", "soem-banner-ok", null);
        });
        btnProbeAdapter_.setOnAction(e -> probeSelectedAdapter());
        btnScanAllAdapters_.setOnAction(e -> {
            if (context_.scanAllRunning().get()) {
                context_.scanAllCancel().set(true);
            } else {
                scanAllAdaptersAsync();
            }
        });
        btnStartMaster_.setOnAction(e -> startMasterAsync());
        btnStopMaster_.setOnAction(e -> stopMasterAsync());
    }

    void applyLocalizedTexts() {
        tab_.setText(I18n.get("soem.monitor.tab.connect"));
        lblLibraryPath_.setText(I18n.get("soem.monitor.conn.libraryPath"));
        btnBrowseLib_.setText(I18n.get("soem.monitor.conn.browse"));
        btnLoadLib_.setText(I18n.get("soem.monitor.conn.load"));
        lblSecondaryNic_.setText(I18n.get("soem.monitor.conn.secondaryNic"));
        refreshSecondaryNicCombo();
        lblCycleUs_.setText(I18n.get("soem.monitor.conn.cycleUs"));
        updateCycleHint();
        lblIoSize_.setText(I18n.get("soem.monitor.conn.ioSize"));
        chkOverlapped_.setText(I18n.get("soem.monitor.conn.overlapped"));
        chkPacked_.setText(I18n.get("soem.monitor.conn.packed"));
        btnProbeAdapter_.setText(I18n.get("soem.monitor.conn.probe"));
        btnScanAllAdapters_.setText(I18n.get(context_.scanAllRunning().get()
                ? "soem.monitor.conn.stopScan"
                : "soem.monitor.conn.scanAll"));
        btnStartMaster_.setText(I18n.get("soem.monitor.conn.start"));
        btnStopMaster_.setText(I18n.get("soem.monitor.conn.stop"));
        lblAdaptersTitle_.setText(I18n.get("soem.monitor.conn.adaptersTitle"));
        btnFindAdapters_.setText(I18n.get("soem.monitor.diag.findAdapters"));
        btnCopyAdapters_.setText(I18n.get("soem.monitor.diag.copyAll"));
        lblDiscoveredTitle_.setText(I18n.get("soem.monitor.conn.discoveredTitle"));

        colAdapterIndex_.setText(I18n.get("soem.monitor.diag.col.index"));
        colAdapterDesc_.setText(I18n.get("soem.monitor.diag.col.description"));
        colAdapterName_.setText(I18n.get("soem.monitor.diag.col.adapterName"));
        colAdapterStatus_.setText(I18n.get("soem.monitor.conn.col.status"));
        tableAdapters_.setPlaceholder(new Label(I18n.get("soem.monitor.diag.adapters.empty")));
        menuProbeAdapterItem_.setText(I18n.get("soem.monitor.conn.probeMenu"));
        menuCopyAdapterName_.setText(I18n.get("soem.monitor.diag.copyAdapterName"));
        menuCopyAdapterJs_.setText(I18n.get("soem.monitor.diag.copyAdapterJs"));
        menuCopyAdaptersAll_.setText(I18n.get("soem.monitor.diag.copyAll"));

        colDiscIndex_.setText(I18n.get("soem.monitor.diag.col.index"));
        colDiscName_.setText(I18n.get("soem.monitor.col.name"));
        colDiscAddr_.setText(I18n.get("soem.monitor.col.addr"));
        colDiscIds_.setText(I18n.get("soem.monitor.col.vendorProduct"));
        colDiscIo_.setText(I18n.get("soem.monitor.col.ioBits"));
        colDiscDc_.setText(I18n.get("soem.monitor.mode.dc"));
        colDiscPorts_.setText(I18n.get("soem.monitor.col.ports"));
        tableDiscovered_.setPlaceholder(new Label(I18n.get("soem.monitor.slaves.empty")));

        if (probeBannerKey_ != null) {
            setProbeBanner(probeBannerKey_, probeBannerStyle_, null, probeBannerArgs_);
        }
    }

    void updateControlButtons(boolean loaded, boolean running, boolean busy, boolean scanning) {
        txtLibraryPath_.setDisable(loaded || busy);
        btnBrowseLib_.setDisable(loaded || busy);
        btnLoadLib_.setDisable(loaded || busy);

        btnFindAdapters_.setDisable(!loaded || busy);
        btnCopyAdapters_.setDisable(context_.currentAdapters().isEmpty());
        btnProbeAdapter_.setDisable(!loaded || running || busy);
        btnScanAllAdapters_.setDisable(
                !loaded || running || context_.currentAdapters().isEmpty() || (busy && !scanning));
        btnScanAllAdapters_.setText(I18n.get(scanning
                ? "soem.monitor.conn.stopScan"
                : "soem.monitor.conn.scanAll"));
        cmbSecondaryNic_.setDisable(running || busy);
        btnStartMaster_.setDisable(!loaded || running || busy);
        btnStopMaster_.setDisable(!loaded || !running || busy);
        txtCycleUs_.setDisable(running || busy);
        txtIoSize_.setDisable(running || busy);
        chkOverlapped_.setDisable(running || busy);
        chkPacked_.setDisable(running || busy);
    }

    void maybeAutoLoadAdapters(boolean loaded) {
        if (loaded && !adaptersAutoLoaded_ && !context_.diagBusy().get()) {
            adaptersAutoLoaded_ = true;
            reloadAdaptersAsync(false);
        }
    }

    private void refreshSecondaryNicCombo() {
        SoemMonitorModels.SecondaryNicOption prev = cmbSecondaryNic_.getSelectionModel().getSelectedItem();
        String prevRaw = ((prev != null) && !prev.isNone()) ? prev.rawName() : null;
        List<SoemMonitorModels.SecondaryNicOption> opts = new ArrayList<>();
        opts.add(new SoemMonitorModels.SecondaryNicOption(null, "", -1, true));
        for (SoemMonitorFormatter.AdapterEntry entry : context_.currentAdapters()) {
            opts.add(new SoemMonitorModels.SecondaryNicOption(entry.name(), entry.description(), entry.index(), false));
        }
        cmbSecondaryNic_.getItems().setAll(opts);
        SoemMonitorModels.SecondaryNicOption toSel = opts.get(0);
        if (prevRaw != null) {
            for (SoemMonitorModels.SecondaryNicOption opt : opts) {
                if (!opt.isNone() && prevRaw.equals(opt.rawName())) {
                    toSel = opt;
                    break;
                }
            }
        }
        cmbSecondaryNic_.getSelectionModel().select(toSel);
    }

    private void updateCycleHint() {
        Integer cycleUs = SoemMonitorFormatter.parseHexOrDecInt(txtCycleUs_.getText());
        lblCycleHint_.getStyleClass().remove("soem-state-err");
        if ((cycleUs == null) || (cycleUs <= 0)) {
            lblCycleHint_.setText("(!)");
            lblCycleHint_.getStyleClass().add("soem-state-err");
            return;
        }
        String formatted = SoemMonitorFormatter.formatCycleTime(cycleUs * 1000L);
        if (cycleUs >= 50_000) {
            lblCycleHint_.setText(I18n.get("soem.monitor.conn.cycleWarn", formatted));
            lblCycleHint_.getStyleClass().add("soem-state-err");
        } else {
            lblCycleHint_.setText(I18n.get("soem.monitor.conn.cycleHint", formatted));
        }
    }

    private void browseLibrary() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.get("soem.monitor.conn.browseLibTitle"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                I18n.get("soem.monitor.conn.libFilter"),
                "*.dll", "*.so", "*.dylib"));
        Path appDir = PathResolver.applicationDirectory(SoemMonitorDialog.class);
        Path pluginsDir = appDir.resolve("web").resolve("plugins");
        Path initialDir = Files.isDirectory(pluginsDir) ? pluginsDir : appDir;
        if (Files.isDirectory(initialDir)) {
            chooser.setInitialDirectory(initialDir.toFile());
        }
        File file = chooser.showOpenDialog(context_.stage());
        if (file != null) {
            txtLibraryPath_.setText(file.getAbsolutePath());
        }
    }

    private void loadLibrary() {
        Soem soem = context_.currentSoem();
        if ((soem == null) || soem.isLoaded()) {
            return;
        }
        String rawPath = txtLibraryPath_.getText();
        Path resolved = PathResolver.resolvePagePath(SoemMonitorDialog.class, rawPath);
        if ((resolved == null) || !Files.isRegularFile(resolved)) {
            setProbeBanner("soem.monitor.conn.loadFailed", "soem-banner-err", null, rawPath);
            return;
        }
        if (Boolean.TRUE.equals(soem.load(resolved))) {
            adaptersAutoLoaded_ = true;
            setProbeBanner("soem.monitor.conn.loadSuccess", "soem-banner-ok", null,
                    resolved.getFileName().toString(), SoemMonitorModels.safeString(soem.version()));
            reloadAdaptersAsync(false);
            context_.refreshData();
        } else {
            setProbeBanner("soem.monitor.conn.loadFailed", "soem-banner-err", null, rawPath);
        }
    }

    private void reloadAdaptersAsync(boolean updateBanner) {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isLoaded()) {
            if (updateBanner) {
                setProbeBanner("soem.monitor.notLoaded", "soem-banner-err", null);
            }
            return;
        }
        boolean started = context_.runAsync(false, soem::find_adapters, json -> {
            SoemMonitorModels.AdapterRow prevSel = tableAdapters_.getSelectionModel().getSelectedItem();
            String prevName = (prevSel != null) ? prevSel.rawName() : null;
            List<SoemMonitorFormatter.AdapterEntry> parsed = SoemMonitorFormatter.parseAdapters(json);
            if (parsed != null) {
                context_.setCurrentAdapters(parsed);
                tableAdapters_.getItems().clear();
                for (SoemMonitorFormatter.AdapterEntry entry : parsed) {
                    SoemMonitorModels.AdapterRow row = new SoemMonitorModels.AdapterRow(entry);
                    tableAdapters_.getItems().add(row);
                    if ((prevName != null) && prevName.equals(row.rawName())) {
                        tableAdapters_.getSelectionModel().select(row);
                    }
                }
                refreshSecondaryNicCombo();
                if (updateBanner) {
                    setProbeBanner("soem.monitor.diag.adapters.status", "soem-banner-ok", null, parsed.size());
                }
            } else if (updateBanner) {
                setProbeBanner(null, "soem-banner-warn",
                        ((json != null) && !json.isBlank()) ? json : I18n.get("soem.monitor.diag.noOutput"));
            }
            context_.updateControlButtons();
        });
        if (!started && updateBanner) {
            setProbeBanner("soem.monitor.conn.busy", "soem-banner-warn", null);
        }
    }

    private void probeSelectedAdapter() {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isLoaded()) {
            setProbeBanner("soem.monitor.notLoaded", "soem-banner-err", null);
            return;
        }
        if (soem.isRunning()) {
            setProbeBanner("soem.monitor.conn.running", "soem-banner-warn", null);
            return;
        }
        SoemMonitorModels.AdapterRow selected = tableAdapters_.getSelectionModel().getSelectedItem();
        if (selected == null) {
            setProbeBanner("soem.monitor.conn.noAdapterSelected", "soem-banner-warn", null);
            return;
        }
        String ifname = selected.rawName();
        selected.setScanStatus(SoemMonitorModels.AdapterRow.STATUS_SCANNING,
                I18n.get("soem.monitor.conn.status.scanning"));
        boolean started = context_.runAsync(false, () -> soem.probeAdapter(ifname), result -> {
            applyProbeStatusToAdapterRow(selected, result);
            showDiscoveredSlaves(result);
            String style = ((result != null) && result.initOk() && (result.configInitResult() > 0))
                    ? "soem-banner-ok"
                    : "soem-banner-err";
            String msg = SoemMonitorFormatter.diagnoseProbeResultDetailed(result);
            setProbeBanner(null, style, msg);
            context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                    SoemMonitorModels.nowTimeText(),
                    "soem-banner-ok".equals(style) ? "OK" : "WARN",
                    "Probe",
                    SoemMonitorFormatter.diagnoseProbeResult(result)));
            context_.updateControlButtons();
        });
        if (!started) {
            selected.setScanStatus(SoemMonitorModels.AdapterRow.STATUS_NONE, "-");
            setProbeBanner("soem.monitor.conn.busy", "soem-banner-warn", null);
        }
    }

    private void scanAllAdaptersAsync() {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isLoaded()) {
            setProbeBanner("soem.monitor.notLoaded", "soem-banner-err", null);
            return;
        }
        if (soem.isRunning()) {
            setProbeBanner("soem.monitor.conn.running", "soem-banner-warn", null);
            return;
        }
        List<SoemMonitorModels.AdapterRow> rows = new ArrayList<>(tableAdapters_.getItems());
        if (rows.isEmpty()) {
            return;
        }
        if (!context_.diagBusy().compareAndSet(false, true)) {
            setProbeBanner("soem.monitor.conn.busy", "soem-banner-warn", null);
            return;
        }
        context_.scanAllCancel().set(false);
        context_.scanAllRunning().set(true);
        for (SoemMonitorModels.AdapterRow r : rows) {
            r.setScanStatus(SoemMonitorModels.AdapterRow.STATUS_NONE, "-");
        }
        context_.updateControlButtons();

        context_.diagExecutor().execute(() -> {
            SoemMonitorModels.AdapterRow firstFoundRow = null;
            SoemDiagnostics.SoemAdapterProbeResult firstFoundResult = null;
            SoemDiagnostics.SoemAdapterProbeResult lastResult = null;
            int total = rows.size();
            int checked = 0;

            try {
                for (int i = 0; i < total; i++) {
                    if (context_.scanAllCancel().get()) {
                        break;
                    }
                    SoemMonitorModels.AdapterRow row = rows.get(i);
                    final int idx = i + 1;
                    Platform.runLater(() -> {
                        row.setScanStatus(SoemMonitorModels.AdapterRow.STATUS_SCANNING,
                                I18n.get("soem.monitor.conn.status.scanning"));
                        setProbeBanner("soem.monitor.conn.scanningProgress", "soem-banner-warn", null,
                                idx, total, row.rawName());
                    });

                    SoemDiagnostics.SoemAdapterProbeResult res = soem.probeAdapter(row.rawName());
                    checked++;
                    lastResult = res;
                    Platform.runLater(() -> applyProbeStatusToAdapterRow(row, res));
                    if ((firstFoundResult == null) && (res != null) && res.initOk() && (res.configInitResult() > 0)) {
                        firstFoundRow = row;
                        firstFoundResult = res;
                    }
                }
            } finally {
                context_.scanAllRunning().set(false);
                context_.diagBusy().set(false);
            }

            final SoemMonitorModels.AdapterRow bestRow = firstFoundRow;
            final SoemDiagnostics.SoemAdapterProbeResult bestRes = firstFoundResult;
            final SoemDiagnostics.SoemAdapterProbeResult finalLastRes = lastResult;
            final int checkedCount = checked;
            Platform.runLater(() -> {
                if (bestRow != null) {
                    tableAdapters_.getSelectionModel().select(bestRow);
                    tableAdapters_.scrollTo(bestRow);
                    showDiscoveredSlaves(bestRes);
                    String msg = I18n.get("soem.monitor.conn.scanAllFound",
                            bestRes.discoveredSlaves().size(), bestRow.rawName());
                    setProbeBanner(null, "soem-banner-ok", msg);
                    context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            SoemMonitorModels.nowTimeText(), "OK", "AutoScan", msg));
                } else {
                    showDiscoveredSlaves(finalLastRes);
                    String summary = I18n.get("soem.monitor.conn.scanAllNone", checkedCount);
                    if (finalLastRes != null) {
                        summary = summary + "\n" + SoemMonitorFormatter.diagnoseProbeResultDetailed(finalLastRes);
                    }
                    setProbeBanner(null, "soem-banner-warn", summary);
                    context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            SoemMonitorModels.nowTimeText(), "WARN", "AutoScan",
                            I18n.get("soem.monitor.conn.scanAllNone", checkedCount)));
                }
                context_.updateControlButtons();
            });
        });
    }

    private static void applyProbeStatusToAdapterRow(
            SoemMonitorModels.AdapterRow row, SoemDiagnostics.SoemAdapterProbeResult result) {
        if (result == null) {
            row.setScanStatus(SoemMonitorModels.AdapterRow.STATUS_NONE, "-");
        } else if (!result.initOk()) {
            row.setScanStatus(SoemMonitorModels.AdapterRow.STATUS_OPEN_FAILED,
                    I18n.get("soem.monitor.conn.status.openFailed"));
        } else if (result.configInitResult() > 0) {
            row.setScanStatus(SoemMonitorModels.AdapterRow.STATUS_FOUND,
                    I18n.get("soem.monitor.conn.status.found", result.discoveredSlaves().size()));
        } else {
            row.setScanStatus(SoemMonitorModels.AdapterRow.STATUS_NO_SLAVE,
                    I18n.get("soem.monitor.conn.status.noSlave"));
        }
    }

    private void showDiscoveredSlaves(SoemDiagnostics.SoemAdapterProbeResult result) {
        tableDiscovered_.getItems().clear();
        if ((result != null) && !result.discoveredSlaves().isEmpty()) {
            for (SoemDiagnostics.SoemSlaveSnapshot sl : result.discoveredSlaves()) {
                tableDiscovered_.getItems().add(new SoemMonitorModels.DiscoveredSlaveRow(sl));
            }
        }
    }

    private void startMasterAsync() {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isLoaded()) {
            setProbeBanner("soem.monitor.notLoaded", "soem-banner-err", null);
            return;
        }
        SoemMonitorModels.AdapterRow selected = tableAdapters_.getSelectionModel().getSelectedItem();
        if (selected == null) {
            setProbeBanner("soem.monitor.conn.noAdapterSelected", "soem-banner-warn", null);
            return;
        }
        Integer cycleUs = SoemMonitorFormatter.parseHexOrDecInt(txtCycleUs_.getText());
        if ((cycleUs == null) || (cycleUs <= 0)) {
            setProbeBanner("soem.monitor.conn.invalidCycle", "soem-banner-err", null);
            return;
        }
        Integer ioSize = SoemMonitorFormatter.parseHexOrDecInt(txtIoSize_.getText());
        if ((ioSize == null) || (ioSize <= 0)) {
            setProbeBanner("soem.monitor.conn.invalidIoSize", "soem-banner-err", null);
            return;
        }
        if (!context_.diagBusy().compareAndSet(false, true)) {
            setProbeBanner("soem.monitor.conn.busy", "soem-banner-warn", null);
            return;
        }
        context_.updateControlButtons();
        String ifname = selected.rawName();
        SoemMonitorModels.SecondaryNicOption secOpt = cmbSecondaryNic_.getSelectionModel().getSelectedItem();
        String ifname2 = ((secOpt != null) && !secOpt.isNone() && !secOpt.rawName().equals(ifname))
                ? secOpt.rawName()
                : null;
        boolean overlapped = chkOverlapped_.isSelected();
        boolean packed = chkPacked_.isSelected();

        context_.diagExecutor().execute(() -> {
            boolean ok = false;
            List<String> errs = List.of();
            try {
                soem.init(ioSize);
                soem.setOverlappedMode(overlapped);
                soem.setPackedMode(packed);
                ok = Boolean.TRUE.equals(soem.start(ifname, ifname2, cycleUs * 1000L, context_.monitorListener()));
                if (!ok) {
                    errs = soem.popAllErrors(8);
                }
            } finally {
                context_.diagBusy().set(false);
            }
            final boolean started = ok;
            final List<String> startErrs = errs;
            Platform.runLater(() -> {
                if (started) {
                    context_.clearSessionDiagnostics();
                    setProbeBanner("soem.monitor.conn.startSuccess", "soem-banner-ok", null, ifname, cycleUs);
                    context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            SoemMonitorModels.nowTimeText(), "OK", "Master",
                            I18n.get("soem.monitor.conn.startSuccess", ifname, cycleUs)));
                } else {
                    String msg = I18n.get("soem.monitor.conn.startFailed", ifname);
                    if (!startErrs.isEmpty()) {
                        msg = msg + "\n" + String.join("\n", startErrs);
                    }
                    setProbeBanner(null, "soem-banner-err", msg);
                    context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            SoemMonitorModels.nowTimeText(), "ERROR", "Master",
                            I18n.get("soem.monitor.conn.startFailed", ifname)));
                    for (String err : startErrs) {
                        context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                                SoemMonitorModels.nowTimeText(), "ERROR", "SOEM", err));
                    }
                }
                context_.refreshData();
            });
        });
    }

    private void stopMasterAsync() {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isLoaded()) {
            return;
        }
        boolean started = context_.runAsync(false, () -> {
            soem.close(context_.monitorListener());
            return Boolean.TRUE;
        }, unused -> {
            setProbeBanner("soem.monitor.conn.stopSuccess", "soem-banner-warn", null);
            context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                    SoemMonitorModels.nowTimeText(), "INFO", "Master",
                    I18n.get("soem.monitor.conn.stopSuccess")));
            context_.refreshData();
        });
        if (!started) {
            setProbeBanner("soem.monitor.conn.busy", "soem-banner-warn", null);
        }
    }

    private void setProbeBanner(String key, String styleClass, String rawText, Object... args) {
        probeBannerKey_ = key;
        probeBannerStyle_ = styleClass;
        probeBannerArgs_ = args;
        String text = (rawText != null) ? rawText : ((key != null) ? I18n.get(key, args) : "");
        lblProbeBanner_.getStyleClass().removeAll("soem-banner-ok", "soem-banner-warn", "soem-banner-err");
        if (styleClass != null) {
            lblProbeBanner_.getStyleClass().add(styleClass);
        }
        lblProbeBanner_.setText(text);
        boolean show = !text.isBlank();
        lblProbeBanner_.setVisible(show);
        lblProbeBanner_.setManaged(show);
    }
}
