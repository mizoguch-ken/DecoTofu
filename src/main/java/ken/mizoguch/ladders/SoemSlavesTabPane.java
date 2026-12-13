package ken.mizoguch.ladders;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemDiagnostics;
import ken.mizoguch.soem.SoemEtherCATType;

/**
 * Tab 2 of {@link SoemMonitorDialog}: live slave table, state control actions, DC sync dialog,
 * graphic topology canvas, and topology tree view.
 */
final class SoemSlavesTabPane {

    private final SoemMonitorContext context_;
    private final Tab tab_ = new Tab();

    private final Button btnReadStates_ = new Button();
    private final Button btnReqInit_ = new Button("INIT");
    private final Button btnReqPreOp_ = new Button("PRE-OP");
    private final Button btnReqSafeOp_ = new Button("SAFE-OP");
    private final Button btnReqOp_ = new Button("OP");
    private final Button btnAckError_ = new Button();
    private final Button btnReconfigSlave_ = new Button();
    private final Button btnRecoverSlave_ = new Button();
    private final Button btnDcSync_ = new Button();
    private final Button btnCyclicMbx_ = new Button();
    private final Label lblSlaveActionStatus_ = new Label();
    private final Label lblSelectedIdentity_ = new Label();
    private final Label lblTopologyTitle_ = new Label();
    private final ToggleGroup topoModeGroup_ = new ToggleGroup();
    private final ToggleButton btnTopoGraphic_ = new ToggleButton();
    private final ToggleButton btnTopoTree_ = new ToggleButton();
    private final SoemTopologyCanvas topologyCanvas_ = new SoemTopologyCanvas();
    private final StackPane topoContainer_ = new StackPane();

    private final TableView<SoemMonitorModels.SlaveRow> tableSlaves_ = new TableView<>();
    private final TableColumn<SoemMonitorModels.SlaveRow, String> colSlaveIndex_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SlaveRow, String> colSlaveName_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SlaveRow, String> colSlaveState_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SlaveRow, String> colSlaveLost_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SlaveRow, String> colSlaveAddr_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SlaveRow, String> colSlaveAl_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SlaveRow, String> colSlaveIo_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SlaveRow, String> colSlaveDc_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SlaveRow, String> colSlavePorts_ = new TableColumn<>();
    private final TableColumn<SoemMonitorModels.SlaveRow, String> colSlaveParent_ = new TableColumn<>();
    private final TreeView<String> treeTopology_ = new TreeView<>();

    private final MenuItem menuSlaveOpenPdo_ = new MenuItem();
    private final MenuItem menuSlaveOpenSdo_ = new MenuItem();
    private final MenuItem menuSlaveOpenEsc_ = new MenuItem();
    private final MenuItem menuSlaveDcSync_ = new MenuItem();
    private final MenuItem menuSlaveReconfig_ = new MenuItem();
    private final MenuItem menuSlaveRecover_ = new MenuItem();
    private final MenuItem menuSlaveCopyIdentity_ = new MenuItem();

    private String lastTopologySignature_ = "";
    private String slaveActionKey_;
    private Object[] slaveActionArgs_;

    SoemSlavesTabPane(SoemMonitorContext context) {
        context_ = context;
        setupUi();
    }

    Tab tab() {
        return tab_;
    }

    void applyTheme(LadderTheme theme) {
        topologyCanvas_.setTheme(theme);
    }

    private void setupUi() {
        topologyCanvas_.setTheme(context_.theme());

        tableSlaves_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colSlaveIndex_.setMinWidth(74.0);
        colSlaveIndex_.setMaxWidth(104.0);
        colSlaveIndex_.setCellValueFactory(p -> p.getValue().index_);
        colSlaveName_.setCellValueFactory(p -> p.getValue().name_);
        colSlaveState_.setCellValueFactory(p -> p.getValue().state_);
        colSlaveLost_.setMinWidth(56.0);
        colSlaveLost_.setMaxWidth(84.0);
        colSlaveLost_.setCellValueFactory(p -> p.getValue().lost_);
        colSlaveAddr_.setCellValueFactory(p -> p.getValue().addr_);
        colSlaveAl_.setCellValueFactory(p -> p.getValue().alStatus_);
        colSlaveIo_.setCellValueFactory(p -> p.getValue().ioBits_);
        colSlaveDc_.setCellValueFactory(p -> p.getValue().dcDelay_);
        colSlavePorts_.setCellValueFactory(p -> p.getValue().ports_);
        colSlaveParent_.setMinWidth(60.0);
        colSlaveParent_.setMaxWidth(86.0);
        colSlaveParent_.setCellValueFactory(p -> p.getValue().parent_);

        colSlaveAddr_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colSlavePorts_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());
        colSlaveParent_.setCellFactory(c -> SoemMonitorModels.createMonoTableCell());

        colSlaveState_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-op", "soem-state-warn", "soem-state-err");
                TableRow<SoemMonitorModels.SlaveRow> row = getTableRow();
                SoemMonitorModels.SlaveRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                getStyleClass().add(SoemMonitorFormatter.stateStyleClass(data.rawState(), data.isLost()));
            }
        });

        colSlaveLost_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-err");
                TableRow<SoemMonitorModels.SlaveRow> row = getTableRow();
                SoemMonitorModels.SlaveRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                if (data.isLost()) {
                    getStyleClass().add("soem-state-err");
                }
            }
        });

        colSlaveAl_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-err", "soem-mono");
                TableRow<SoemMonitorModels.SlaveRow> row = getTableRow();
                SoemMonitorModels.SlaveRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                getStyleClass().add("soem-mono");
                if (data.alStatusCode() != 0) {
                    getStyleClass().add("soem-state-err");
                }
            }
        });

        tableSlaves_.getColumns().setAll(List.of(
                colSlaveIndex_, colSlaveName_, colSlaveState_, colSlaveLost_,
                colSlaveAddr_, colSlaveAl_, colSlaveIo_, colSlaveDc_, colSlavePorts_, colSlaveParent_));

        tableSlaves_.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            updateSelectedSlaveIdentity();
            context_.updateControlButtons();
            if (context_.lastBusSnapshot() != null) {
                topologyCanvas_.update(
                        context_.lastBusSnapshot(), context_.escErrorsBySlave(), (n != null) ? n.slaveIndex() : null);
            }
        });

        ContextMenu slaveMenu = new ContextMenu(
                menuSlaveOpenPdo_,
                menuSlaveOpenSdo_,
                menuSlaveOpenEsc_,
                new SeparatorMenuItem(),
                menuSlaveDcSync_,
                menuSlaveReconfig_,
                menuSlaveRecover_,
                new SeparatorMenuItem(),
                menuSlaveCopyIdentity_);
        slaveMenu.setOnShowing(e -> {
            SoemMonitorModels.SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
            Soem soem = context_.currentSoem();
            boolean running = (soem != null) && soem.isRunning() && !context_.diagBusy().get();
            boolean ind = running && (sel != null) && (sel.slaveIndex() >= 1);
            menuSlaveOpenPdo_.setDisable(!ind);
            menuSlaveOpenSdo_.setDisable(!ind);
            menuSlaveOpenEsc_.setDisable(!ind);
            menuSlaveDcSync_.setDisable(!ind);
            menuSlaveReconfig_.setDisable(!ind);
            menuSlaveRecover_.setDisable(!ind);
            menuSlaveCopyIdentity_.setDisable((sel == null) || (sel.snapshot() == null));
        });
        tableSlaves_.setContextMenu(slaveMenu);

        menuSlaveOpenPdo_.setOnAction(e -> {
            SoemMonitorModels.SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
            if ((sel != null) && (sel.slaveIndex() >= 1)) {
                context_.jumpToPdoMonitor(sel.slaveIndex(), null, null, null);
            }
        });
        menuSlaveOpenSdo_.setOnAction(e -> {
            SoemMonitorModels.SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
            if ((sel != null) && (sel.slaveIndex() >= 1)) {
                context_.jumpToSdoTab(sel.slaveIndex(), null, null, null, null);
            }
        });
        menuSlaveOpenEsc_.setOnAction(e -> {
            SoemMonitorModels.SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
            if ((sel != null) && (sel.slaveIndex() >= 1)) {
                context_.jumpToEscRegisterTab(sel.slaveIndex());
            }
        });
        menuSlaveDcSync_.setOnAction(e -> {
            SoemMonitorModels.SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
            if ((sel != null) && (sel.slaveIndex() >= 1)) {
                showDcSyncDialog(sel.slaveIndex());
            }
        });
        menuSlaveReconfig_.setOnAction(e -> reconfigSelectedSlaveAsync());
        menuSlaveRecover_.setOnAction(e -> recoverSelectedSlaveAsync());
        menuSlaveCopyIdentity_.setOnAction(e -> {
            if (!lblSelectedIdentity_.getText().isBlank()) {
                SoemMonitorModels.copyToClipboard(lblSelectedIdentity_.getText());
            }
        });

        FlowPane actionBar = new FlowPane(5.0, 4.0);
        actionBar.setAlignment(Pos.CENTER_LEFT);
        actionBar.setPadding(new Insets(6.0, 8.0, 4.0, 8.0));
        actionBar.getChildren().addAll(
                btnReadStates_,
                new Separator(Orientation.VERTICAL),
                btnReqInit_, btnReqPreOp_, btnReqSafeOp_, btnReqOp_, btnAckError_,
                new Separator(Orientation.VERTICAL),
                btnReconfigSlave_, btnRecoverSlave_,
                new Separator(Orientation.VERTICAL),
                btnDcSync_, btnCyclicMbx_);

        lblSlaveActionStatus_.getStyleClass().add("command-input-hint");
        lblSlaveActionStatus_.setPadding(new Insets(0.0, 8.0, 4.0, 8.0));

        btnReadStates_.setOnAction(e -> refreshSlaveStatesAsync());
        btnReqInit_.setOnAction(e -> requestSelectedSlaveStateAsync(
                SoemEtherCATType.ec_state.EC_STATE_INIT.intValue()));
        btnReqPreOp_.setOnAction(e -> requestSelectedSlaveStateAsync(
                SoemEtherCATType.ec_state.EC_STATE_PRE_OP.intValue()));
        btnReqSafeOp_.setOnAction(e -> requestSelectedSlaveStateAsync(
                SoemEtherCATType.ec_state.EC_STATE_SAFE_OP.intValue()));
        btnReqOp_.setOnAction(e -> requestSelectedSlaveStateAsync(
                SoemEtherCATType.ec_state.EC_STATE_OPERATIONAL.intValue()));
        btnAckError_.setOnAction(e -> {
            SoemMonitorModels.SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
            int base = (row != null) ? (row.rawState() & 0x0F) : SoemEtherCATType.ec_state.EC_STATE_SAFE_OP.intValue();
            if (base == 0) {
                base = SoemEtherCATType.ec_state.EC_STATE_INIT.intValue();
            }
            requestSelectedSlaveStateAsync(base | SoemEtherCATType.ec_state.EC_STATE_ACK.intValue());
        });
        btnReconfigSlave_.setOnAction(e -> reconfigSelectedSlaveAsync());
        btnRecoverSlave_.setOnAction(e -> recoverSelectedSlaveAsync());
        btnDcSync_.setOnAction(e -> {
            SoemMonitorModels.SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
            if ((row != null) && (row.slaveIndex() >= 1)) {
                showDcSyncDialog(row.slaveIndex());
            }
        });
        btnCyclicMbx_.setOnAction(e -> enableCyclicMailboxAsync());

        lblSelectedIdentity_.getStyleClass().addAll("soem-mono", "soem-inspector-strip");
        lblSelectedIdentity_.setMaxWidth(Double.MAX_VALUE);
        lblSelectedIdentity_.setWrapText(true);
        VBox.setMargin(lblSelectedIdentity_, new Insets(4.0, 8.0, 2.0, 8.0));

        lblTopologyTitle_.getStyleClass().add("panel-header-label");
        btnTopoGraphic_.setToggleGroup(topoModeGroup_);
        btnTopoTree_.setToggleGroup(topoModeGroup_);
        btnTopoGraphic_.setSelected(true);
        topoModeGroup_.selectedToggleProperty().addListener((obs, o, n) -> {
            if (n == null) {
                btnTopoGraphic_.setSelected(true);
                return;
            }
            boolean showTree = n == btnTopoTree_;
            SoemMonitorModels.setVisibleAndManaged(treeTopology_, showTree);
            SoemMonitorModels.setVisibleAndManaged(topologyCanvas_, !showTree);
        });

        Region topoSpacer = new Region();
        HBox.setHgrow(topoSpacer, Priority.ALWAYS);
        HBox topoHeader = new HBox(8.0, lblTopologyTitle_, topoSpacer, btnTopoGraphic_, btnTopoTree_);
        topoHeader.setAlignment(Pos.CENTER_LEFT);
        topoHeader.setPadding(new Insets(4.0, 8.0, 4.0, 8.0));

        SoemMonitorModels.setVisibleAndManaged(treeTopology_, false);
        SoemMonitorModels.setVisibleAndManaged(topologyCanvas_, true);
        topoContainer_.getChildren().setAll(topologyCanvas_, treeTopology_);
        VBox.setVgrow(topoContainer_, Priority.ALWAYS);

        topologyCanvas_.setOnSelectSlave(this::selectSlaveRowByIndex);
        topologyCanvas_.setOnDoubleClickSlave(idx -> {
            if (idx >= 1) {
                context_.jumpToPdoMonitor(idx, null, null, null);
            }
        });

        VBox topoBox = new VBox(lblSelectedIdentity_, topoHeader, topoContainer_);

        VBox tableBox = new VBox(actionBar, lblSlaveActionStatus_, tableSlaves_);
        VBox.setVgrow(tableSlaves_, Priority.ALWAYS);

        SplitPane split = new SplitPane(tableBox, topoBox);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.56);
        VBox.setVgrow(split, Priority.ALWAYS);

        tab_.setClosable(false);
        tab_.setContent(split);
    }

    void applyLocalizedTexts() {
        tab_.setText(I18n.get("soem.monitor.tab.slaves"));
        btnReadStates_.setText(I18n.get("soem.monitor.action.readState"));
        btnAckError_.setText(I18n.get("soem.monitor.action.ack"));
        btnReconfigSlave_.setText(I18n.get("soem.monitor.action.reconfig"));
        btnRecoverSlave_.setText(I18n.get("soem.monitor.action.recover"));
        btnDcSync_.setText(I18n.get("soem.monitor.action.dcSync"));
        btnCyclicMbx_.setText(I18n.get("soem.monitor.action.cyclicMbx"));
        lblTopologyTitle_.setText(I18n.get("soem.monitor.topology.title"));
        btnTopoGraphic_.setText(I18n.get("soem.monitor.topology.modeGraphic"));
        btnTopoTree_.setText(I18n.get("soem.monitor.topology.modeTree"));
        topologyCanvas_.setEmptyPlaceholder(I18n.get("soem.monitor.slaves.empty"));

        menuSlaveOpenPdo_.setText(I18n.get("soem.monitor.ctx.openPdo"));
        menuSlaveOpenSdo_.setText(I18n.get("soem.monitor.ctx.openSdo"));
        menuSlaveOpenEsc_.setText(I18n.get("soem.monitor.ctx.openEsc"));
        menuSlaveDcSync_.setText(I18n.get("soem.monitor.action.dcSync"));
        menuSlaveReconfig_.setText(I18n.get("soem.monitor.action.reconfig"));
        menuSlaveRecover_.setText(I18n.get("soem.monitor.action.recover"));
        menuSlaveCopyIdentity_.setText(I18n.get("soem.monitor.ctx.copyIdentity"));

        colSlaveIndex_.setText(I18n.get("soem.monitor.col.slave"));
        colSlaveName_.setText(I18n.get("soem.monitor.col.name"));
        colSlaveState_.setText(I18n.get("soem.monitor.col.state"));
        colSlaveLost_.setText(I18n.get("soem.monitor.col.lost"));
        colSlaveAddr_.setText(I18n.get("soem.monitor.col.addr"));
        colSlaveAl_.setText(I18n.get("soem.monitor.col.alStatus"));
        colSlaveIo_.setText(I18n.get("soem.monitor.col.ioBits"));
        colSlaveDc_.setText(I18n.get("soem.monitor.col.dcDelay"));
        colSlavePorts_.setText(I18n.get("soem.monitor.col.ports"));
        colSlaveParent_.setText(I18n.get("soem.monitor.col.parent"));
        tableSlaves_.setPlaceholder(new Label(I18n.get("soem.monitor.slaves.empty")));

        if (slaveActionKey_ != null) {
            setSlaveActionStatus(slaveActionKey_, slaveActionArgs_);
        }
        lastTopologySignature_ = "";
    }

    void updateControlButtons(boolean running, boolean busy) {
        SoemMonitorModels.SlaveRow selSlave = tableSlaves_.getSelectionModel().getSelectedItem();
        boolean hasAnySlaveSel = running && !busy && (selSlave != null);
        boolean hasIndividualSlaveSel = hasAnySlaveSel && (selSlave.slaveIndex() >= 1);
        btnReadStates_.setDisable(!running || busy);
        btnReqInit_.setDisable(!hasAnySlaveSel);
        btnReqPreOp_.setDisable(!hasAnySlaveSel);
        btnReqSafeOp_.setDisable(!hasAnySlaveSel);
        btnReqOp_.setDisable(!hasAnySlaveSel);
        btnAckError_.setDisable(!hasAnySlaveSel);
        btnReconfigSlave_.setDisable(!hasIndividualSlaveSel);
        btnRecoverSlave_.setDisable(!hasIndividualSlaveSel);
        btnDcSync_.setDisable(!hasIndividualSlaveSel);
        btnCyclicMbx_.setDisable(!hasIndividualSlaveSel);
    }

    void refresh(SoemDiagnostics.SoemBusSnapshot bus, Map<Integer, Integer> escErrorsBySlave) {
        refreshSlaveTable(bus);
        refreshTopologyTree(bus);
        topologyCanvas_.update(bus, escErrorsBySlave, selectedSlaveIndex());
    }

    void updateTopologyEscOverlay(SoemDiagnostics.SoemBusSnapshot bus, Map<Integer, Integer> escErrorsBySlave) {
        topologyCanvas_.update(bus, escErrorsBySlave, selectedSlaveIndex());
    }

    Integer selectedSlaveIndex() {
        SoemMonitorModels.SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
        return (sel != null) ? sel.slaveIndex() : null;
    }

    void resetSessionState() {
        lastTopologySignature_ = "";
        setSlaveActionStatus(null);
    }

    private void refreshSlaveTable(SoemDiagnostics.SoemBusSnapshot bus) {
        Integer selectedIdx = selectedSlaveIndex();

        tableSlaves_.getItems().clear();
        if (!bus.running()) {
            updateSelectedSlaveIdentity();
            return;
        }
        int count = bus.slaveCount();
        if (count > 0) {
            tableSlaves_.getItems().add(new SoemMonitorModels.SlaveRow(
                    0,
                    I18n.get("soem.monitor.slave.masterRow"),
                    "-",
                    bus.masterState(),
                    SoemMonitorFormatter.formatEcState(bus.masterState()),
                    false,
                    I18n.get("soem.monitor.no"),
                    "-",
                    0,
                    "-",
                    bus.totalOutputBytes() + "B / " + bus.totalInputBytes() + "B",
                    bus.busHasDc() ? "DC" : "-",
                    "-",
                    "-",
                    null));
        }
        for (SoemDiagnostics.SoemSlaveSnapshot sl : bus.slaves()) {
            String alText = String.format(Locale.ROOT, "0x%04X", sl.alStatusCode());
            if ((sl.alStatusText() != null) && !sl.alStatusText().isBlank() && (sl.alStatusCode() != 0)) {
                alText += " " + sl.alStatusText();
            }
            String dcText = sl.hasDc() ? ("YES (" + sl.propagationDelay() + " ns)") : "NO";
            String parentText = "#" + sl.parent() + ":" + sl.parentPort();
            tableSlaves_.getItems().add(new SoemMonitorModels.SlaveRow(
                    sl.index(),
                    String.valueOf(sl.index()),
                    ((sl.name() != null) && !sl.name().isBlank()) ? sl.name() : "-",
                    sl.state(),
                    SoemMonitorFormatter.formatEcState(sl.state()),
                    sl.lost(),
                    sl.lost() ? I18n.get("soem.monitor.yes") : I18n.get("soem.monitor.no"),
                    String.format(Locale.ROOT, "0x%04X / %d", sl.configAddress(), sl.aliasAddress()),
                    sl.alStatusCode(),
                    alText,
                    sl.outputBits() + " / " + sl.inputBits(),
                    dcText,
                    SoemMonitorFormatter.formatPortsVisual(sl.activePorts()),
                    parentText,
                    sl));
        }

        if (selectedIdx != null) {
            selectSlaveRowByIndex(selectedIdx);
        }
        updateSelectedSlaveIdentity();
    }

    private void selectSlaveRowByIndex(int slaveIndex) {
        for (SoemMonitorModels.SlaveRow row : tableSlaves_.getItems()) {
            if (row.slaveIndex() == slaveIndex) {
                tableSlaves_.getSelectionModel().select(row);
                break;
            }
        }
    }

    private void updateSelectedSlaveIdentity() {
        SoemMonitorModels.SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
        if ((sel == null) || (sel.snapshot() == null)) {
            lblSelectedIdentity_.setText(I18n.get("soem.monitor.slave.noneSelected"));
            return;
        }
        SoemDiagnostics.SoemSlaveSnapshot s = sel.snapshot();
        lblSelectedIdentity_.setText(String.format(
                Locale.ROOT,
                "%s #%d (%s)  |  EEP_MAN=0x%08X  EEP_ID=0x%08X  EEP_REV=0x%08X  |  Mbx=%s  |  E-Bus=%d mA",
                I18n.get("soem.monitor.slave.selectedIdentity"),
                s.index(),
                (s.name() != null) ? s.name() : "-",
                s.eepMan(),
                s.eepId(),
                s.eepRev(),
                SoemMonitorFormatter.formatMailboxProtocols(s.mailboxProtocols()),
                s.ebusCurrent()));
    }

    private void refreshTopologyTree(SoemDiagnostics.SoemBusSnapshot bus) {
        if (!bus.running() || (bus.slaveCount() <= 0)) {
            if (!lastTopologySignature_.isEmpty() || (treeTopology_.getRoot() != null)) {
                lastTopologySignature_ = "";
                treeTopology_.setRoot(null);
            }
            return;
        }
        StringBuilder sig = new StringBuilder();
        sig.append(bus.primaryInterface()).append('|').append(bus.slaveCount());
        for (SoemDiagnostics.SoemSlaveSnapshot sl : bus.slaves()) {
            sig.append('|').append(sl.index()).append(',').append(sl.state()).append(',').append(sl.lost())
                    .append(',').append(sl.parent()).append(':').append(sl.parentPort())
                    .append(',').append(sl.propagationDelay());
        }
        String signature = sig.toString();
        if (signature.equals(lastTopologySignature_)) {
            return;
        }
        lastTopologySignature_ = signature;

        String nic = (bus.primaryInterface() != null) ? bus.primaryInterface() : "-";
        TreeItem<String> root = new TreeItem<>(I18n.get("soem.monitor.topology.master", nic));
        root.setExpanded(true);

        Map<Integer, TreeItem<String>> nodesByIndex = new HashMap<>();
        nodesByIndex.put(0, root);
        for (SoemDiagnostics.SoemSlaveSnapshot sl : bus.slaves()) {
            String label = String.format(
                    Locale.ROOT,
                    "#%d %s  [%s]  (%s, parent=#%d:%d, %d ns%s)",
                    sl.index(),
                    ((sl.name() != null) && !sl.name().isBlank()) ? sl.name() : "-",
                    SoemMonitorFormatter.formatEcState(sl.state()),
                    SoemMonitorFormatter.formatPortsVisual(sl.activePorts()),
                    sl.parent(),
                    sl.parentPort(),
                    sl.propagationDelay(),
                    sl.lost() ? ", LOST" : "");
            TreeItem<String> item = new TreeItem<>(label);
            item.setExpanded(true);
            nodesByIndex.put(sl.index(), item);
        }
        for (SoemDiagnostics.SoemSlaveSnapshot sl : bus.slaves()) {
            TreeItem<String> child = nodesByIndex.get(sl.index());
            int parentIdx = (sl.parent() < sl.index()) ? sl.parent() : 0;
            TreeItem<String> parent = nodesByIndex.getOrDefault(parentIdx, root);
            parent.getChildren().add(child);
        }
        treeTopology_.setRoot(root);
    }

    private void refreshSlaveStatesAsync() {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isRunning()) {
            return;
        }
        context_.runAsync(false, () -> {
            soem.refreshSlaveStates();
            return Boolean.TRUE;
        }, unused -> context_.refreshData());
    }

    private void requestSelectedSlaveStateAsync(int targetState) {
        Soem soem = context_.currentSoem();
        SoemMonitorModels.SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || (row == null)) {
            return;
        }
        int slave = row.slaveIndex();
        context_.runAsync(false, () -> soem.requestSlaveState(slave, targetState), resultingState -> {
            if (resultingState != null) {
                setSlaveActionStatus("soem.monitor.action.stateRequested",
                        slave, SoemMonitorFormatter.formatEcState(resultingState));
                context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                        SoemMonitorModels.nowTimeText(), "INFO", "#" + slave,
                        I18n.get("soem.monitor.action.stateRequested", slave,
                                SoemMonitorFormatter.formatEcState(resultingState))));
            } else {
                setSlaveActionStatus("soem.monitor.action.stateFailed", slave);
            }
            context_.refreshData();
        });
    }

    private void reconfigSelectedSlaveAsync() {
        Soem soem = context_.currentSoem();
        SoemMonitorModels.SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || (row == null) || (row.slaveIndex() < 1)) {
            return;
        }
        int slave = row.slaveIndex();
        context_.runAsync(false, () -> soem.reconfigSlave(slave), ok -> {
            boolean success = Boolean.TRUE.equals(ok);
            setSlaveActionStatus(success ? "soem.monitor.action.reconfigOk" : "soem.monitor.action.reconfigFail",
                    slave);
            context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                    SoemMonitorModels.nowTimeText(), success ? "OK" : "ERROR", "#" + slave,
                    I18n.get(success ? "soem.monitor.action.reconfigOk" : "soem.monitor.action.reconfigFail", slave)));
            context_.refreshData();
        });
    }

    private void recoverSelectedSlaveAsync() {
        Soem soem = context_.currentSoem();
        SoemMonitorModels.SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || (row == null) || (row.slaveIndex() < 1)) {
            return;
        }
        int slave = row.slaveIndex();
        context_.runAsync(false, () -> soem.recoverSlave(slave), ok -> {
            boolean success = Boolean.TRUE.equals(ok);
            setSlaveActionStatus(success ? "soem.monitor.action.recoverOk" : "soem.monitor.action.recoverFail",
                    slave);
            context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                    SoemMonitorModels.nowTimeText(), success ? "OK" : "ERROR", "#" + slave,
                    I18n.get(success ? "soem.monitor.action.recoverOk" : "soem.monitor.action.recoverFail", slave)));
            context_.refreshData();
        });
    }

    private void enableCyclicMailboxAsync() {
        Soem soem = context_.currentSoem();
        SoemMonitorModels.SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || (row == null) || (row.slaveIndex() < 1)) {
            return;
        }
        int slave = row.slaveIndex();
        context_.runAsync(false, () -> Boolean.TRUE.equals(soem.enableCyclicMailbox(slave)), ok -> {
            boolean success = Boolean.TRUE.equals(ok);
            setSlaveActionStatus(success ? "soem.monitor.action.cyclicMbxOk" : "soem.monitor.action.cyclicMbxFail",
                    slave);
            context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                    SoemMonitorModels.nowTimeText(), success ? "OK" : "WARN", "#" + slave,
                    I18n.get(success ? "soem.monitor.action.cyclicMbxOk" : "soem.monitor.action.cyclicMbxFail",
                            slave)));
            context_.refreshData();
        });
    }

    private void showDcSyncDialog(int slave) {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isRunning()) {
            return;
        }
        Stage dlg = new Stage(StageStyle.UTILITY);
        dlg.initOwner(context_.stage());
        dlg.initModality(Modality.WINDOW_MODAL);
        dlg.setResizable(false);
        dlg.setTitle(I18n.get("soem.monitor.dc.dialogTitle", slave));

        CheckBox chkEnable = new CheckBox(I18n.get("soem.monitor.dc.enable"));
        chkEnable.setSelected(true);
        TextField txtSync0 = new TextField("1000");
        TextField txtSync1 = new TextField("0");
        TextField txtShift = new TextField("0");
        Label lblErr = new Label();
        lblErr.getStyleClass().add("soem-state-err");
        lblErr.setWrapText(true);

        Button btnApply = new Button(I18n.get("soem.monitor.dc.apply"));
        Button btnCancel = new Button(I18n.get("dialog.button.cancel"));
        btnApply.setDefaultButton(true);
        btnCancel.setCancelButton(true);

        GridPane grid = new GridPane();
        grid.setHgap(10.0);
        grid.setVgap(8.0);
        grid.add(chkEnable, 0, 0, 2, 1);
        grid.add(new Label(I18n.get("soem.monitor.dc.sync0Us")), 0, 1);
        grid.add(txtSync0, 1, 1);
        grid.add(new Label(I18n.get("soem.monitor.dc.sync1Us")), 0, 2);
        grid.add(txtSync1, 1, 2);
        grid.add(new Label(I18n.get("soem.monitor.dc.shiftNs")), 0, 3);
        grid.add(txtShift, 1, 3);

        HBox btns = new HBox(8.0, btnCancel, btnApply);
        btns.setAlignment(Pos.CENTER_RIGHT);

        VBox box = new VBox(10.0, grid, lblErr, btns);
        box.setPadding(new Insets(14.0));
        Scene scene = new Scene(box, 360.0, 225.0);
        LadderTheme.applyToScene(scene, context_.theme());
        dlg.setScene(scene);

        btnCancel.setOnAction(e -> dlg.close());
        btnApply.setOnAction(e -> {
            Long sync0Us = SoemMonitorFormatter.parseHexOrDecLong(txtSync0.getText());
            Long sync1Us = SoemMonitorFormatter.parseHexOrDecLong(txtSync1.getText());
            Integer shiftNs = SoemMonitorFormatter.parseHexOrDecInt(txtShift.getText());
            if ((sync0Us == null) || (sync0Us < 0L) || (sync1Us == null) || (sync1Us < 0L) || (shiftNs == null)) {
                lblErr.setText(I18n.get("soem.monitor.dc.invalidInput"));
                return;
            }
            long cyc0Ns = sync0Us * 1000L;
            long cyc1Ns = sync1Us * 1000L;
            if ((cyc0Ns > 0xFFFFFFFFL) || (cyc1Ns > 0xFFFFFFFFL)) {
                lblErr.setText(I18n.get("soem.monitor.dc.invalidInput"));
                return;
            }
            boolean act = chkEnable.isSelected();
            dlg.close();
            context_.runAsync(false,
                    () -> (cyc1Ns > 0L)
                            ? soem.dcsync01(slave, act, cyc0Ns, cyc1Ns, shiftNs)
                            : soem.dcsync0(slave, act, cyc0Ns, shiftNs),
                    ok -> {
                        boolean success = Boolean.TRUE.equals(ok);
                        setSlaveActionStatus(success ? "soem.monitor.dc.applied" : "soem.monitor.dc.failed", slave);
                        context_.appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                                SoemMonitorModels.nowTimeText(), success ? "OK" : "ERROR", "#" + slave,
                                I18n.get(success ? "soem.monitor.dc.applied" : "soem.monitor.dc.failed", slave)));
                        context_.refreshData();
                    });
        });

        dlg.show();
    }

    private void setSlaveActionStatus(String key, Object... args) {
        slaveActionKey_ = key;
        slaveActionArgs_ = args;
        lblSlaveActionStatus_.setText((key != null) ? I18n.get(key, args) : "");
    }
}
