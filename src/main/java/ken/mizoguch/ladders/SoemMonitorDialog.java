package ken.mizoguch.ladders;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.Soem;

/**
 * Non-modal EtherCAT (SOEM) master/slave live monitor and diagnostics window.
 */
final class SoemMonitorDialog {

    private static SoemMonitorDialog instance_;

    static final class SlaveRow {

        private final StringProperty index_;
        private final StringProperty state_;
        private final StringProperty lost_;
        private final int rawState_;
        private final boolean isLost_;

        SlaveRow(String index, int rawState, String stateText, boolean lost, String lostText) {
            index_ = new SimpleStringProperty(index);
            rawState_ = rawState;
            state_ = new SimpleStringProperty(stateText);
            isLost_ = lost;
            lost_ = new SimpleStringProperty(lostText);
        }

        int rawState() {
            return rawState_;
        }

        boolean isLost() {
            return isLost_;
        }
    }

    static final class RegisteredIoRow {

        private final StringProperty direction_;
        private final StringProperty address_;
        private final StringProperty slave_;
        private final StringProperty bitOffset_;
        private final StringProperty bitMask_;
        private final StringProperty liveValue_;

        RegisteredIoRow(String direction, String address, int slave, long offset, long mask, String value) {
            direction_ = new SimpleStringProperty(direction);
            address_ = new SimpleStringProperty(address);
            slave_ = new SimpleStringProperty(String.valueOf(slave));
            bitOffset_ = new SimpleStringProperty(String.valueOf(offset));
            bitMask_ = new SimpleStringProperty("0x" + Long.toHexString(mask).toUpperCase(Locale.ROOT));
            liveValue_ = new SimpleStringProperty(value);
        }
    }

    private final Stage stage_;
    private Ladders ladders_;
    private LadderTheme theme_ = LadderTheme.LIGHT;
    private Timeline timeline_;
    private final Consumer<Locale> localeListener_;

    private final Label lblLoadedTitle_ = new Label();
    private final Label lblLoadedVal_ = new Label();
    private final Label lblVersionTitle_ = new Label();
    private final Label lblVersionVal_ = new Label();
    private final Label lblRunningTitle_ = new Label();
    private final Label lblRunningVal_ = new Label();
    private final Label lblWkcTitle_ = new Label();
    private final Label lblWkcVal_ = new Label();
    private final Label lblDcTimeTitle_ = new Label();
    private final Label lblDcTimeVal_ = new Label();
    private final Label lblErrorTitle_ = new Label();
    private final Label lblErrorVal_ = new Label();

    private final TabPane tabPane_ = new TabPane();
    private final Tab tabSlaves_ = new Tab();
    private final Tab tabIo_ = new Tab();
    private final Tab tabDiag_ = new Tab();

    private final TableView<SlaveRow> tableSlaves_ = new TableView<>();
    private final TableColumn<SlaveRow, String> colSlaveIndex_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlaveState_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlaveLost_ = new TableColumn<>();

    private final TableView<RegisteredIoRow> tableIo_ = new TableView<>();
    private final TableColumn<RegisteredIoRow, String> colIoDir_ = new TableColumn<>();
    private final TableColumn<RegisteredIoRow, String> colIoAddress_ = new TableColumn<>();
    private final TableColumn<RegisteredIoRow, String> colIoSlave_ = new TableColumn<>();
    private final TableColumn<RegisteredIoRow, String> colIoOffset_ = new TableColumn<>();
    private final TableColumn<RegisteredIoRow, String> colIoMask_ = new TableColumn<>();
    private final TableColumn<RegisteredIoRow, String> colIoValue_ = new TableColumn<>();

    private final Button btnFindAdapters_ = new Button();
    private final Button btnSlaveInfo_ = new Button();
    private final Button btnPopError_ = new Button();
    private final TextArea txtDiagOutput_ = new TextArea();

    private final Button btnRefresh_ = new Button();
    private final CheckBox chkAutoRefresh_ = new CheckBox();

    private SoemMonitorDialog(Stage owner, List<Image> icons, LadderTheme theme, Ladders ladders) {
        ladders_ = ladders;
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;

        stage_ = new Stage(StageStyle.DECORATED);
        if (owner != null) {
            stage_.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty()) {
            stage_.getIcons().addAll(icons);
        }

        GridPane summaryGrid = new GridPane();
        summaryGrid.setHgap(14.0);
        summaryGrid.setVgap(6.0);
        summaryGrid.setPadding(new Insets(10.0));
        summaryGrid.getStyleClass().add("tool-bar");

        summaryGrid.add(lblLoadedTitle_, 0, 0);
        summaryGrid.add(lblLoadedVal_, 1, 0);
        summaryGrid.add(lblVersionTitle_, 2, 0);
        summaryGrid.add(lblVersionVal_, 3, 0);
        summaryGrid.add(lblRunningTitle_, 4, 0);
        summaryGrid.add(lblRunningVal_, 5, 0);

        summaryGrid.add(lblWkcTitle_, 0, 1);
        summaryGrid.add(lblWkcVal_, 1, 1);
        summaryGrid.add(lblDcTimeTitle_, 2, 1);
        summaryGrid.add(lblDcTimeVal_, 3, 1);
        summaryGrid.add(lblErrorTitle_, 4, 1);
        summaryGrid.add(lblErrorVal_, 5, 1);

        setupSlaveTable();
        setupIoTable();

        HBox diagButtons = new HBox(8.0, btnFindAdapters_, btnSlaveInfo_, btnPopError_);
        diagButtons.setAlignment(Pos.CENTER_LEFT);
        diagButtons.setPadding(new Insets(8.0));
        txtDiagOutput_.setEditable(false);
        txtDiagOutput_.setFont(Font.font("Monospaced", 12.0));
        VBox.setVgrow(txtDiagOutput_, Priority.ALWAYS);
        VBox diagPane = new VBox(diagButtons, txtDiagOutput_);

        tabSlaves_.setClosable(false);
        tabSlaves_.setContent(tableSlaves_);
        tabIo_.setClosable(false);
        tabIo_.setContent(tableIo_);
        tabDiag_.setClosable(false);
        tabDiag_.setContent(diagPane);
        tabPane_.getTabs().setAll(tabSlaves_, tabIo_, tabDiag_);
        VBox.setVgrow(tabPane_, Priority.ALWAYS);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        chkAutoRefresh_.setSelected(true);
        HBox bottomBar = new HBox(8.0, spacer, chkAutoRefresh_, btnRefresh_);
        bottomBar.setAlignment(Pos.CENTER_RIGHT);
        bottomBar.setPadding(new Insets(8.0));
        bottomBar.getStyleClass().add("status-bar");

        VBox root = new VBox(summaryGrid, tabPane_, bottomBar);
        Scene scene = new Scene(root, 780.0, 520.0);
        stage_.setScene(scene);
        LadderTheme.applyToScene(scene, theme_);

        btnRefresh_.setOnAction(e -> refreshData());
        btnFindAdapters_.setOnAction(e -> runDiagnosticsFindAdapters());
        btnSlaveInfo_.setOnAction(e -> runDiagnosticsSlaveInfo());
        btnPopError_.setOnAction(e -> runDiagnosticsPopError());

        timeline_ = new Timeline(new KeyFrame(Duration.seconds(1.0), e -> {
            if (stage_.isShowing() && chkAutoRefresh_.isSelected()) {
                refreshData();
            }
        }));
        timeline_.setCycleCount(Timeline.INDEFINITE);

        chkAutoRefresh_.selectedProperty().addListener((obs, o, n) -> updateTimelineState());

        localeListener_ = locale -> Platform.runLater(() -> {
            applyLocalizedTexts();
            refreshData();
        });

        stage_.setOnHidden(e -> {
            stopTimeline();
            I18n.removeListener(localeListener_);
        });

        applyLocalizedTexts();
    }

    private void setupSlaveTable() {
        tableSlaves_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colSlaveIndex_.setCellValueFactory(p -> p.getValue().index_);
        colSlaveState_.setCellValueFactory(p -> p.getValue().state_);
        colSlaveLost_.setCellValueFactory(p -> p.getValue().lost_);

        colSlaveState_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-op", "soem-state-warn", "soem-state-err");
                if (empty || (item == null) || (getTableRow() == null) || (getTableRow().getItem() == null)) {
                    setText(null);
                    return;
                }
                SlaveRow row = getTableRow().getItem();
                setText(item);
                int raw = row.rawState();
                if (row.isLost() || ((raw & 0x10) != 0)) {
                    getStyleClass().add("soem-state-err");
                } else if ((raw & 0x0F) == 0x08) {
                    getStyleClass().add("soem-state-op");
                } else {
                    getStyleClass().add("soem-state-warn");
                }
            }
        });

        tableSlaves_.getColumns().setAll(List.of(colSlaveIndex_, colSlaveState_, colSlaveLost_));
    }

    private void setupIoTable() {
        tableIo_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colIoDir_.setCellValueFactory(p -> p.getValue().direction_);
        colIoAddress_.setCellValueFactory(p -> p.getValue().address_);
        colIoSlave_.setCellValueFactory(p -> p.getValue().slave_);
        colIoOffset_.setCellValueFactory(p -> p.getValue().bitOffset_);
        colIoMask_.setCellValueFactory(p -> p.getValue().bitMask_);
        colIoValue_.setCellValueFactory(p -> p.getValue().liveValue_);
        tableIo_.getColumns().setAll(List.of(colIoDir_, colIoAddress_, colIoSlave_, colIoOffset_, colIoMask_, colIoValue_));
    }

    static void show(Stage owner, List<Image> icons, LadderTheme theme, Ladders ladders) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> show(owner, icons, theme, ladders));
            return;
        }
        if (instance_ == null) {
            instance_ = new SoemMonitorDialog(owner, icons, theme, ladders);
        } else {
            instance_.ladders_ = ladders;
            instance_.applySceneTheme(theme);
            instance_.applyLocalizedTexts();
        }
        I18n.addListener(instance_.localeListener_);
        instance_.refreshData();
        instance_.updateTimelineState();
        if (!instance_.stage_.isShowing()) {
            instance_.stage_.show();
        }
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
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;
        if (stage_.getScene() != null) {
            LadderTheme.applyToScene(stage_.getScene(), theme_);
        }
    }

    private void applyLocalizedTexts() {
        stage_.setTitle(I18n.get("soem.monitor.title"));
        lblLoadedTitle_.setText(I18n.get("soem.monitor.loaded"));
        lblVersionTitle_.setText(I18n.get("soem.monitor.version"));
        lblRunningTitle_.setText(I18n.get("soem.monitor.running"));
        lblWkcTitle_.setText(I18n.get("soem.monitor.wkc"));
        lblDcTimeTitle_.setText(I18n.get("soem.monitor.dcTime"));
        lblErrorTitle_.setText(I18n.get("soem.monitor.error"));

        tabSlaves_.setText(I18n.get("soem.monitor.tab.slaves"));
        tabIo_.setText(I18n.get("soem.monitor.tab.io"));
        tabDiag_.setText(I18n.get("soem.monitor.tab.diag"));

        colSlaveIndex_.setText(I18n.get("soem.monitor.col.slave"));
        colSlaveState_.setText(I18n.get("soem.monitor.col.state"));
        colSlaveLost_.setText(I18n.get("soem.monitor.col.lost"));
        tableSlaves_.setPlaceholder(new Label(I18n.get("soem.monitor.slaves.empty")));

        colIoDir_.setText(I18n.get("soem.monitor.col.direction"));
        colIoAddress_.setText(I18n.get("ladder.col.address"));
        colIoSlave_.setText(I18n.get("soem.monitor.col.slave"));
        colIoOffset_.setText(I18n.get("soem.monitor.col.bitOffset"));
        colIoMask_.setText(I18n.get("soem.monitor.col.bitMask"));
        colIoValue_.setText(I18n.get("ladder.col.value"));
        tableIo_.setPlaceholder(new Label(I18n.get("soem.monitor.io.empty")));

        btnFindAdapters_.setText(I18n.get("soem.monitor.diag.findAdapters"));
        btnSlaveInfo_.setText(I18n.get("soem.monitor.diag.slaveInfo"));
        btnPopError_.setText(I18n.get("soem.monitor.diag.popError"));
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
        Soem soem = (ladders_ != null) ? ladders_.getHostSoem() : null;
        boolean loaded = (soem != null) && soem.isLoaded();
        boolean running = loaded && soem.isRunning();

        lblLoadedVal_.setText(loaded ? I18n.get("soem.monitor.yes") : I18n.get("soem.monitor.no"));
        String ver = loaded ? safeString(soem.version()) : "-";
        lblVersionVal_.setText(ver.isEmpty() ? "-" : ver);
        lblRunningVal_.setText(running ? I18n.get("soem.monitor.runningYes") : I18n.get("soem.monitor.runningNo"));

        if (running) {
            Integer wkc = soem.wkc();
            Integer expected = soem.expectedWkc();
            Long dcTime = soem.dcTime();
            Boolean err = soem.isError();
            lblWkcVal_.setText(((wkc != null) ? wkc : "-") + " / " + ((expected != null) ? expected : "-"));
            lblDcTimeVal_.setText((dcTime != null) ? (dcTime + " ns") : "-");
            lblErrorVal_.setText(Boolean.TRUE.equals(err) ? I18n.get("soem.monitor.yes") : I18n.get("soem.monitor.no"));
        } else {
            lblWkcVal_.setText("- / -");
            lblDcTimeVal_.setText("-");
            lblErrorVal_.setText("-");
        }

        btnFindAdapters_.setDisable(!loaded);
        btnSlaveInfo_.setDisable(!running);
        btnPopError_.setDisable(!running);

        tableSlaves_.getItems().clear();
        if (running) {
            Integer countObj = soem.slavecount();
            int count = (countObj != null) ? countObj : 0;
            for (int slave = 0; slave <= count; slave++) {
                if ((slave == 0) && (count == 0)) {
                    continue;
                }
                Integer stateObj = soem.state(slave);
                int rawState = (stateObj != null) ? stateObj : 0;
                boolean lost = Boolean.TRUE.equals(soem.islost(slave));
                String indexLabel = (slave == 0) ? "0 (Master)" : String.valueOf(slave);
                tableSlaves_.getItems().add(new SlaveRow(
                        indexLabel,
                        rawState,
                        formatEcState(rawState),
                        lost,
                        lost ? I18n.get("soem.monitor.yes") : I18n.get("soem.monitor.no")));
            }
        }

        tableIo_.getItems().clear();
        if (ladders_ != null) {
            for (LadderRegisterSoemIo reg : ladders_.getRegisterSoemIn()) {
                tableIo_.getItems().add(new RegisteredIoRow(
                        "IN", reg.address(), reg.slave(), reg.bitsOffset(), reg.bitsMask(),
                        formatLiveValue(reg.address())));
            }
            for (LadderRegisterSoemIo reg : ladders_.getRegisterSoemOut()) {
                tableIo_.getItems().add(new RegisteredIoRow(
                        "OUT", reg.address(), reg.slave(), reg.bitsOffset(), reg.bitsMask(),
                        formatLiveValue(reg.address())));
            }
        }
    }

    private String formatLiveValue(String address) {
        if ((ladders_ == null) || (address == null)) {
            return "-";
        }
        Double v = ladders_.getValue(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, address);
        if (v == null) {
            return "-";
        }
        int radix = ladders_.getDisplayRadix(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, address);
        return LadderNumber.formatDisplay(v, radix);
    }

    private void runDiagnosticsFindAdapters() {
        Soem soem = (ladders_ != null) ? ladders_.getHostSoem() : null;
        if ((soem == null) || !soem.isLoaded()) {
            txtDiagOutput_.setText(I18n.get("soem.monitor.notLoaded"));
            return;
        }
        String result = soem.find_adapters();
        txtDiagOutput_.setText((result == null || result.isBlank()) ? I18n.get("soem.monitor.diag.noOutput") : result);
    }

    private void runDiagnosticsSlaveInfo() {
        Soem soem = (ladders_ != null) ? ladders_.getHostSoem() : null;
        if ((soem == null) || !soem.isLoaded() || !soem.isRunning()) {
            txtDiagOutput_.setText(I18n.get("soem.monitor.notRunning"));
            return;
        }
        String result = soem.slaveinfo(false, true);
        txtDiagOutput_.setText((result == null || result.isBlank()) ? I18n.get("soem.monitor.diag.noOutput") : result);
    }

    private void runDiagnosticsPopError() {
        Soem soem = (ladders_ != null) ? ladders_.getHostSoem() : null;
        if ((soem == null) || !soem.isLoaded() || !soem.isRunning()) {
            txtDiagOutput_.setText(I18n.get("soem.monitor.notRunning"));
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 32; i++) {
            if (!Boolean.TRUE.equals(soem.isError())) {
                break;
            }
            String err = soem.popError();
            if ((err == null) || err.isBlank()) {
                break;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(err);
        }
        txtDiagOutput_.setText(sb.isEmpty() ? I18n.get("soem.monitor.diag.noErrors") : sb.toString());
    }

    static String formatEcState(int state) {
        int base = state & 0x0F;
        String baseName = switch (base) {
            case 0x00 -> "NONE";
            case 0x01 -> "INIT";
            case 0x02 -> "PRE-OP";
            case 0x03 -> "BOOT";
            case 0x04 -> "SAFE-OP";
            case 0x08 -> "OP";
            default -> "0x" + Integer.toHexString(base).toUpperCase(Locale.ROOT);
        };
        if ((state & 0x10) != 0) {
            return baseName + " + ERROR (0x" + Integer.toHexString(state).toUpperCase(Locale.ROOT) + ")";
        }
        return baseName;
    }

    private static String safeString(String s) {
        return (s == null) ? "" : s;
    }
}
