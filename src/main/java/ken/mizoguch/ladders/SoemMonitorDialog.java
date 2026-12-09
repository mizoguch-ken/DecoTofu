package ken.mizoguch.ladders;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableCell;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableRow;
import javafx.scene.control.TreeTableView;
import javafx.scene.control.TreeView;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.decotofu.PathResolver;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemDiagnostics;
import ken.mizoguch.soem.SoemEtherCATType;
import ken.mizoguch.soem.SoemPluginListener;

/**
 * Non-modal EtherCAT (SOEM) master/slave live diagnostic console.
 */
final class SoemMonitorDialog {

    private static SoemMonitorDialog instance_;

    private static final int MAX_LOG_ENTRIES = 500;
    private static final int MAX_SDO_HISTORY = 100;
    private static final long AUTO_ESC_POLL_INTERVAL_NS = 2_000_000_000L;
    private static final long AUTO_ERROR_DRAIN_INTERVAL_NS = 1_000_000_000L;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    private static final DateTimeFormatter FILE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final DateTimeFormatter REPORT_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern SLAVE_HEADER_PATTERN = Pattern.compile("#(\\d+)");
    private static final Pattern COE_OBJ_PATTERN = Pattern.compile("0x([0-9A-Fa-f]{4})(?::([0-9A-Fa-f]{2}))?");

    private enum PdoDirection {
        INPUTS,
        OUTPUTS;

        @Override
        public String toString() {
            return (this == INPUTS)
                    ? I18n.get("soem.monitor.pdo.inputs")
                    : I18n.get("soem.monitor.pdo.outputs");
        }
    }

    private record SdoPreset(String label, String index, String subIndex,
            SoemMonitorFormatter.SdoDataType type, int bytes) {
        @Override
        public String toString() {
            return label;
        }
    }

    private static final List<SdoPreset> SDO_PRESETS = List.of(
            new SdoPreset("0x1000  Device Type", "0x1000", "0", SoemMonitorFormatter.SdoDataType.UINT32, 4),
            new SdoPreset("0x1001  Error Register", "0x1001", "0", SoemMonitorFormatter.SdoDataType.UINT8, 1),
            new SdoPreset("0x1008  Device Name", "0x1008", "0", SoemMonitorFormatter.SdoDataType.STRING, 64),
            new SdoPreset("0x1009  Hardware Version", "0x1009", "0", SoemMonitorFormatter.SdoDataType.STRING, 32),
            new SdoPreset("0x100A  Software Version", "0x100A", "0", SoemMonitorFormatter.SdoDataType.STRING, 32),
            new SdoPreset("0x1018:01  Vendor ID", "0x1018", "1", SoemMonitorFormatter.SdoDataType.UINT32, 4),
            new SdoPreset("0x1018:02  Product Code", "0x1018", "2", SoemMonitorFormatter.SdoDataType.UINT32, 4),
            new SdoPreset("0x1018:03  Revision", "0x1018", "3", SoemMonitorFormatter.SdoDataType.UINT32, 4),
            new SdoPreset("0x1018:04  Serial Number", "0x1018", "4", SoemMonitorFormatter.SdoDataType.UINT32, 4),
            new SdoPreset("0x1C12:00  SM2 RxPDO Assign Count", "0x1C12", "0", SoemMonitorFormatter.SdoDataType.UINT8, 1),
            new SdoPreset("0x1C13:00  SM3 TxPDO Assign Count", "0x1C13", "0", SoemMonitorFormatter.SdoDataType.UINT8, 1),
            new SdoPreset("0x603F  CiA-402 Error Code", "0x603F", "0", SoemMonitorFormatter.SdoDataType.UINT16, 2),
            new SdoPreset("0x6040  CiA-402 Controlword", "0x6040", "0", SoemMonitorFormatter.SdoDataType.UINT16, 2),
            new SdoPreset("0x6041  CiA-402 Statusword", "0x6041", "0", SoemMonitorFormatter.SdoDataType.UINT16, 2),
            new SdoPreset("0x6060  CiA-402 Modes of Operation", "0x6060", "0", SoemMonitorFormatter.SdoDataType.INT8, 1),
            new SdoPreset("0x6061  CiA-402 Mode Display", "0x6061", "0", SoemMonitorFormatter.SdoDataType.INT8, 1),
            new SdoPreset("0x6064  CiA-402 Position Actual", "0x6064", "0", SoemMonitorFormatter.SdoDataType.INT32, 4),
            new SdoPreset("0x606C  CiA-402 Velocity Actual", "0x606C", "0", SoemMonitorFormatter.SdoDataType.INT32, 4));

    private record RefreshIntervalOption(long millis, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    private static final List<RefreshIntervalOption> REFRESH_INTERVALS = List.of(
            new RefreshIntervalOption(250L, "250 ms"),
            new RefreshIntervalOption(500L, "500 ms"),
            new RefreshIntervalOption(1000L, "1 s"),
            new RefreshIntervalOption(2000L, "2 s"));

    private record SecondaryNicOption(String rawName, String description, int index, boolean isNone) {
        @Override
        public String toString() {
            if (isNone) {
                return I18n.get("soem.monitor.conn.secondaryNone");
            }
            return "[" + index + "] " + description;
        }
    }

    static final class SlaveRow {

        private final int slaveIndex_;
        private final StringProperty index_;
        private final StringProperty name_;
        private final StringProperty state_;
        private final StringProperty lost_;
        private final StringProperty addr_;
        private final StringProperty alStatus_;
        private final StringProperty ioBits_;
        private final StringProperty dcDelay_;
        private final StringProperty ports_;
        private final StringProperty parent_;
        private final int rawState_;
        private final boolean isLost_;
        private final int alStatusCode_;
        private final SoemDiagnostics.SoemSlaveSnapshot snapshot_;

        SlaveRow(int slaveIndex, String indexText, String name, int rawState, String stateText,
                boolean lost, String lostText, String addrText, int alStatusCode, String alStatusText,
                String ioBitsText, String dcDelayText, String portsText, String parentText,
                SoemDiagnostics.SoemSlaveSnapshot snapshot) {
            slaveIndex_ = slaveIndex;
            index_ = new SimpleStringProperty(indexText);
            name_ = new SimpleStringProperty(name);
            rawState_ = rawState;
            state_ = new SimpleStringProperty(stateText);
            isLost_ = lost;
            lost_ = new SimpleStringProperty(lostText);
            addr_ = new SimpleStringProperty(addrText);
            alStatusCode_ = alStatusCode;
            alStatus_ = new SimpleStringProperty(alStatusText);
            ioBits_ = new SimpleStringProperty(ioBitsText);
            dcDelay_ = new SimpleStringProperty(dcDelayText);
            ports_ = new SimpleStringProperty(portsText);
            parent_ = new SimpleStringProperty(parentText);
            snapshot_ = snapshot;
        }

        int slaveIndex() {
            return slaveIndex_;
        }

        int rawState() {
            return rawState_;
        }

        boolean isLost() {
            return isLost_;
        }

        int alStatusCode() {
            return alStatusCode_;
        }

        SoemDiagnostics.SoemSlaveSnapshot snapshot() {
            return snapshot_;
        }
    }

    static final class RegisteredIoRow {

        private final String directionRaw_;
        private final int slaveRaw_;
        private final long offsetRaw_;
        private final long maskRaw_;
        private final StringProperty direction_;
        private final StringProperty address_;
        private final StringProperty slave_;
        private final StringProperty bitOffset_;
        private final StringProperty bitMask_;
        private final StringProperty liveValue_;

        RegisteredIoRow(String direction, String address, int slave, long offset, long mask, String value) {
            directionRaw_ = direction;
            slaveRaw_ = slave;
            offsetRaw_ = offset;
            maskRaw_ = mask;
            direction_ = new SimpleStringProperty(direction);
            address_ = new SimpleStringProperty(address);
            slave_ = new SimpleStringProperty(String.valueOf(slave));
            bitOffset_ = new SimpleStringProperty(String.valueOf(offset));
            bitMask_ = new SimpleStringProperty("0x" + Long.toHexString(mask).toUpperCase(Locale.ROOT));
            liveValue_ = new SimpleStringProperty(value);
        }

        String directionRaw() {
            return directionRaw_;
        }

        int slaveRaw() {
            return slaveRaw_;
        }

        long offsetRaw() {
            return offsetRaw_;
        }

        long maskRaw() {
            return maskRaw_;
        }
    }

    static final class AdapterRow {

        static final int STATUS_NONE = -1;
        static final int STATUS_SCANNING = 0;
        static final int STATUS_FOUND = 1;
        static final int STATUS_NO_SLAVE = 2;
        static final int STATUS_OPEN_FAILED = 3;

        private final StringProperty index_;
        private final StringProperty description_;
        private final StringProperty name_;
        private final StringProperty scanStatus_;
        private final String rawName_;
        private int scanState_ = STATUS_NONE;

        AdapterRow(SoemMonitorFormatter.AdapterEntry entry) {
            index_ = new SimpleStringProperty(String.valueOf(entry.index()));
            description_ = new SimpleStringProperty(entry.description());
            name_ = new SimpleStringProperty(entry.name());
            scanStatus_ = new SimpleStringProperty("-");
            rawName_ = entry.name();
        }

        String rawName() {
            return rawName_;
        }

        int scanState() {
            return scanState_;
        }

        void setScanStatus(int state, String text) {
            scanState_ = state;
            scanStatus_.set((text != null) ? text : "-");
        }
    }

    static final class DiscoveredSlaveRow {

        private final StringProperty index_;
        private final StringProperty name_;
        private final StringProperty addr_;
        private final StringProperty vendorProduct_;
        private final StringProperty ioBits_;
        private final StringProperty dc_;
        private final StringProperty ports_;

        DiscoveredSlaveRow(SoemDiagnostics.SoemSlaveSnapshot s) {
            index_ = new SimpleStringProperty(String.valueOf(s.index()));
            name_ = new SimpleStringProperty((s.name() != null && !s.name().isBlank()) ? s.name() : "-");
            addr_ = new SimpleStringProperty(String.format(Locale.ROOT, "0x%04X", s.configAddress()));
            vendorProduct_ = new SimpleStringProperty(
                    String.format(Locale.ROOT, "0x%08X / 0x%08X", s.eepMan(), s.eepId()));
            ioBits_ = new SimpleStringProperty(s.outputBits() + " / " + s.inputBits());
            dc_ = new SimpleStringProperty(s.hasDc() ? "YES" : "NO");
            ports_ = new SimpleStringProperty(SoemMonitorFormatter.formatPortsVisual(s.activePorts()));
        }
    }

    static final class DetailRow {

        private final StringProperty item_;
        private final StringProperty value_;
        private final List<String> styleClasses_;
        private final boolean parentNode_;

        DetailRow(SoemMonitorFormatter.DetailNode node) {
            item_ = new SimpleStringProperty(node.item());
            value_ = new SimpleStringProperty((node.value() != null) ? node.value() : "");
            if ((node.styleClass() == null) || node.styleClass().isBlank()) {
                styleClasses_ = List.of();
            } else {
                styleClasses_ = Arrays.stream(node.styleClass().trim().split("\\s+"))
                        .filter(s -> !s.isEmpty())
                        .toList();
            }
            parentNode_ = !node.children().isEmpty();
        }

        String item() {
            return item_.get();
        }

        String value() {
            return value_.get();
        }

        List<String> styleClasses() {
            return styleClasses_;
        }

        boolean isParentNode() {
            return parentNode_;
        }
    }

    static final class PdoByteRowModel {

        private final int offsetInt_;
        private final StringProperty offset_;
        private final StringProperty bitRange_;
        private final StringProperty hex_;
        private final StringProperty unsignedVal_;
        private final StringProperty signedVal_;
        private final StringProperty binary_;
        private boolean changed_;

        PdoByteRowModel(SoemMonitorFormatter.ProcessByteRow row) {
            offsetInt_ = row.offset();
            offset_ = new SimpleStringProperty();
            bitRange_ = new SimpleStringProperty();
            hex_ = new SimpleStringProperty();
            unsignedVal_ = new SimpleStringProperty();
            signedVal_ = new SimpleStringProperty();
            binary_ = new SimpleStringProperty();
            update(row);
        }

        int offsetInt() {
            return offsetInt_;
        }

        void update(SoemMonitorFormatter.ProcessByteRow row) {
            offset_.set(String.valueOf(row.offset()));
            bitRange_.set(row.bitRange());
            hex_.set(row.hex());
            unsignedVal_.set(String.valueOf(row.unsignedVal()));
            signedVal_.set(String.valueOf(row.signedVal()));
            binary_.set(row.binary());
            changed_ = row.changed();
        }

        boolean isChanged() {
            return changed_;
        }
    }

    static final class NamedPdoRow {

        private final SoemMonitorFormatter.PdoSignalEntry entry_;
        private final StringProperty dir_;
        private final StringProperty pdo_;
        private final StringProperty object_;
        private final StringProperty name_;
        private final StringProperty type_;
        private final StringProperty bits_;
        private final StringProperty liveValue_;

        NamedPdoRow(SoemMonitorFormatter.PdoSignalEntry entry) {
            entry_ = entry;
            dir_ = new SimpleStringProperty("#" + entry.slaveIndex() + " " + entry.direction());
            String smPrefix = (entry.syncManager() >= 0) ? ("SM" + entry.syncManager() + " ") : "";
            String pdoTitle = String.format(Locale.ROOT, "%s0x%04X", smPrefix, entry.pdoIndex());
            if ((entry.pdoName() != null) && !entry.pdoName().isBlank()) {
                pdoTitle += " " + entry.pdoName();
            }
            pdo_ = new SimpleStringProperty(pdoTitle);
            object_ = new SimpleStringProperty(
                    String.format(Locale.ROOT, "0x%04X:%02X", entry.objectIndex(), entry.objectSubIndex()));
            name_ = new SimpleStringProperty((entry.name() != null && !entry.name().isBlank()) ? entry.name() : "-");
            type_ = new SimpleStringProperty(
                    (entry.dataType() != null && !entry.dataType().isBlank()) ? entry.dataType() : "-");
            int bitByte = entry.relBitOffset() / 8;
            int bitInByte = entry.relBitOffset() % 8;
            bits_ = new SimpleStringProperty(String.format(
                    Locale.ROOT, "%d.%d (%d b)", bitByte, bitInByte, entry.bitLength()));
            liveValue_ = new SimpleStringProperty("-");
        }

        SoemMonitorFormatter.PdoSignalEntry entry() {
            return entry_;
        }

        void setLiveValue(String value) {
            liveValue_.set((value != null) ? value : "-");
        }
    }

    static final class OdRow {

        private final SoemDiagnostics.SoemOdEntry entry_;
        private final StringProperty indexSub_;
        private final StringProperty name_;
        private final StringProperty type_;
        private final StringProperty bits_;
        private final StringProperty access_;

        OdRow(SoemDiagnostics.SoemOdEntry entry) {
            entry_ = entry;
            indexSub_ = new SimpleStringProperty(
                    String.format(Locale.ROOT, "0x%04X:%02X", entry.index(), entry.subIndex()));
            String display = ((entry.entryName() != null) && !entry.entryName().isBlank())
                    ? entry.entryName()
                    : ((entry.objectName() != null) ? entry.objectName() : "");
            if ((entry.objectName() != null) && !entry.objectName().isBlank()
                    && !entry.objectName().equals(display) && (entry.subIndex() > 0)) {
                display = entry.objectName() + " / " + display;
            }
            name_ = new SimpleStringProperty(display.isBlank() ? "-" : display);
            type_ = new SimpleStringProperty((entry.dataTypeName() != null) ? entry.dataTypeName() : "-");
            bits_ = new SimpleStringProperty((entry.bitLength() > 0) ? String.valueOf(entry.bitLength()) : "-");
            access_ = new SimpleStringProperty(
                    (entry.accessType() != null && !entry.accessType().isBlank()) ? entry.accessType() : "-");
        }

        SoemDiagnostics.SoemOdEntry entry() {
            return entry_;
        }
    }

    static final class SdoHistoryRow {

        private final int slave_;
        private final String indexHex_;
        private final String subHex_;
        private final SoemMonitorFormatter.SdoDataType sdoType_;
        private final StringProperty time_;
        private final StringProperty op_;
        private final StringProperty target_;
        private final StringProperty type_;
        private final StringProperty result_;
        private final boolean error_;

        SdoHistoryRow(int slave, String indexHex, String subHex, SoemMonitorFormatter.SdoDataType sdoType,
                String time, String op, String target, String result, boolean error) {
            slave_ = slave;
            indexHex_ = indexHex;
            subHex_ = subHex;
            sdoType_ = sdoType;
            time_ = new SimpleStringProperty(time);
            op_ = new SimpleStringProperty(op);
            target_ = new SimpleStringProperty(target);
            type_ = new SimpleStringProperty((sdoType != null) ? sdoType.name() : "-");
            result_ = new SimpleStringProperty(result);
            error_ = error;
        }

        boolean isError() {
            return error_;
        }
    }

    static final class EscCounterRow {

        private final int slaveIndex_;
        private final boolean readOk_;
        private final StringProperty slave_;
        private final StringProperty addr_;
        private final StringProperty p0_;
        private final StringProperty p1_;
        private final StringProperty p2_;
        private final StringProperty p3_;
        private final StringProperty fwd_;
        private final StringProperty pue_;
        private final StringProperty pdi_;
        private final StringProperty lostLink_;
        private final StringProperty total_;
        private final int p0Err_, p1Err_, p2Err_, p3Err_, fwdErr_, pueErr_, pdiErr_, lostLinkErr_, totalErr_;

        EscCounterRow(SoemDiagnostics.SoemEscErrorCounters c, SoemDiagnostics.SoemEscErrorCounters prev) {
            slaveIndex_ = c.slave();
            readOk_ = c.readOk();
            String label = "#" + c.slave() + ((c.name() != null && !c.name().isBlank()) ? (" " + c.name()) : "");
            slave_ = new SimpleStringProperty(label);
            addr_ = new SimpleStringProperty(String.format(Locale.ROOT, "0x%04X", c.configAddress()));
            p0Err_ = c.portErrors(0);
            p1Err_ = c.portErrors(1);
            p2Err_ = c.portErrors(2);
            p3Err_ = c.portErrors(3);
            fwdErr_ = c.totalForwardedErrors();
            pueErr_ = c.pueErr();
            pdiErr_ = c.pdiErr();
            lostLinkErr_ = c.totalLostLinks();
            totalErr_ = c.totalErrors();

            if (!c.readOk()) {
                p0_ = new SimpleStringProperty("-");
                p1_ = new SimpleStringProperty("-");
                p2_ = new SimpleStringProperty("-");
                p3_ = new SimpleStringProperty("-");
                fwd_ = new SimpleStringProperty("-");
                pue_ = new SimpleStringProperty("-");
                pdi_ = new SimpleStringProperty("-");
                lostLink_ = new SimpleStringProperty("-");
                total_ = new SimpleStringProperty("ERR");
                return;
            }
            p0_ = new SimpleStringProperty(formatPortWithDelta(
                    c.invalidP0(), c.rxErrP0(),
                    (prev != null && prev.readOk()) ? c.portErrors(0) - prev.portErrors(0) : 0));
            p1_ = new SimpleStringProperty(formatPortWithDelta(
                    c.invalidP1(), c.rxErrP1(),
                    (prev != null && prev.readOk()) ? c.portErrors(1) - prev.portErrors(1) : 0));
            p2_ = new SimpleStringProperty(formatPortWithDelta(
                    c.invalidP2(), c.rxErrP2(),
                    (prev != null && prev.readOk()) ? c.portErrors(2) - prev.portErrors(2) : 0));
            p3_ = new SimpleStringProperty(formatPortWithDelta(
                    c.invalidP3(), c.rxErrP3(),
                    (prev != null && prev.readOk()) ? c.portErrors(3) - prev.portErrors(3) : 0));
            fwd_ = new SimpleStringProperty(SoemMonitorFormatter.formatCounterWithDelta(
                    fwdErr_, (prev != null && prev.readOk()) ? fwdErr_ - prev.totalForwardedErrors() : 0));
            pue_ = new SimpleStringProperty(SoemMonitorFormatter.formatCounterWithDelta(
                    pueErr_, (prev != null && prev.readOk()) ? pueErr_ - prev.pueErr() : 0));
            pdi_ = new SimpleStringProperty(SoemMonitorFormatter.formatCounterWithDelta(
                    pdiErr_, (prev != null && prev.readOk()) ? pdiErr_ - prev.pdiErr() : 0));
            lostLink_ = new SimpleStringProperty(SoemMonitorFormatter.formatCounterWithDelta(
                    lostLinkErr_, (prev != null && prev.readOk()) ? lostLinkErr_ - prev.totalLostLinks() : 0));
            total_ = new SimpleStringProperty(SoemMonitorFormatter.formatCounterWithDelta(
                    totalErr_, (prev != null && prev.readOk()) ? totalErr_ - prev.totalErrors() : 0));
        }

        private static String formatPortWithDelta(int inv, int rx, int delta) {
            String base = inv + " / " + rx;
            return (delta > 0) ? (base + " (+" + delta + ")") : base;
        }

        int slaveIndex() {
            return slaveIndex_;
        }

        boolean isReadOk() {
            return readOk_;
        }
    }

    static final class EventLogRow {

        private SoemMonitorFormatter.DiagnosticEvent event_;
        private final String baseMessage_;
        private int repeatCount_ = 1;
        private final StringProperty time_;
        private final StringProperty level_;
        private final StringProperty slave_;
        private final StringProperty message_;

        EventLogRow(SoemMonitorFormatter.DiagnosticEvent event) {
            event_ = event;
            baseMessage_ = event.message();
            time_ = new SimpleStringProperty(event.timestamp());
            level_ = new SimpleStringProperty(event.level());
            slave_ = new SimpleStringProperty(event.slave());
            message_ = new SimpleStringProperty(event.message());
        }

        SoemMonitorFormatter.DiagnosticEvent event() {
            return event_;
        }

        boolean matchesBase(SoemMonitorFormatter.DiagnosticEvent ev) {
            return (ev != null)
                    && Objects.equals(level_.get(), ev.level())
                    && Objects.equals(slave_.get(), ev.slave())
                    && Objects.equals(baseMessage_, ev.message());
        }

        void incrementRepeat(String newTimestamp) {
            repeatCount_++;
            String msg = baseMessage_ + " (x" + repeatCount_ + ")";
            time_.set(newTimestamp);
            message_.set(msg);
            event_ = new SoemMonitorFormatter.DiagnosticEvent(newTimestamp, event_.level(), event_.slave(), msg);
        }

        String level() {
            return level_.get();
        }

        String slave() {
            return slave_.get();
        }

        String message() {
            return message_.get();
        }
    }

    private final Stage stage_;
    private Ladders ladders_;
    private Soem boundSoem_;
    private LadderTheme theme_ = LadderTheme.LIGHT;
    private Timeline timeline_;
    private long refreshIntervalMs_ = 1000L;
    private final Consumer<Locale> localeListener_;
    private final ExecutorService diagExecutor_ = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SoemMonitor-Worker");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean diagBusy_ = new AtomicBoolean(false);
    private final AtomicBoolean scanAllRunning_ = new AtomicBoolean(false);
    private final AtomicBoolean scanAllCancel_ = new AtomicBoolean(false);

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
    private final Tab tabConnect_ = new Tab();
    private final Tab tabSlaves_ = new Tab();
    private final Tab tabIo_ = new Tab();
    private final Tab tabDetails_ = new Tab();
    private final Tab tabSdo_ = new Tab();
    private final Tab tabQuality_ = new Tab();

    // Tab 1: Connection & Scan
    private final Label lblLibraryPath_ = new Label();
    private final TextField txtLibraryPath_ = new TextField("web/plugins/decotofusoem.dll");
    private final Button btnBrowseLib_ = new Button();
    private final Button btnLoadLib_ = new Button();
    private final Label lblSecondaryNic_ = new Label();
    private final ComboBox<SecondaryNicOption> cmbSecondaryNic_ = new ComboBox<>();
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

    private final TableView<AdapterRow> tableAdapters_ = new TableView<>();
    private final TableColumn<AdapterRow, String> colAdapterIndex_ = new TableColumn<>();
    private final TableColumn<AdapterRow, String> colAdapterDesc_ = new TableColumn<>();
    private final TableColumn<AdapterRow, String> colAdapterName_ = new TableColumn<>();
    private final TableColumn<AdapterRow, String> colAdapterStatus_ = new TableColumn<>();
    private final MenuItem menuCopyAdapterName_ = new MenuItem();
    private final MenuItem menuCopyAdapterJs_ = new MenuItem();
    private final MenuItem menuProbeAdapterItem_ = new MenuItem();
    private final MenuItem menuCopyAdaptersAll_ = new MenuItem();

    private final TableView<DiscoveredSlaveRow> tableDiscovered_ = new TableView<>();
    private final TableColumn<DiscoveredSlaveRow, String> colDiscIndex_ = new TableColumn<>();
    private final TableColumn<DiscoveredSlaveRow, String> colDiscName_ = new TableColumn<>();
    private final TableColumn<DiscoveredSlaveRow, String> colDiscAddr_ = new TableColumn<>();
    private final TableColumn<DiscoveredSlaveRow, String> colDiscIds_ = new TableColumn<>();
    private final TableColumn<DiscoveredSlaveRow, String> colDiscIo_ = new TableColumn<>();
    private final TableColumn<DiscoveredSlaveRow, String> colDiscDc_ = new TableColumn<>();
    private final TableColumn<DiscoveredSlaveRow, String> colDiscPorts_ = new TableColumn<>();

    // Tab 2: Slaves & Topology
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

    private final TableView<SlaveRow> tableSlaves_ = new TableView<>();
    private final TableColumn<SlaveRow, String> colSlaveIndex_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlaveName_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlaveState_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlaveLost_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlaveAddr_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlaveAl_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlaveIo_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlaveDc_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlavePorts_ = new TableColumn<>();
    private final TableColumn<SlaveRow, String> colSlaveParent_ = new TableColumn<>();
    private final TreeView<String> treeTopology_ = new TreeView<>();

    private final MenuItem menuSlaveOpenPdo_ = new MenuItem();
    private final MenuItem menuSlaveOpenSdo_ = new MenuItem();
    private final MenuItem menuSlaveOpenEsc_ = new MenuItem();
    private final MenuItem menuSlaveDcSync_ = new MenuItem();
    private final MenuItem menuSlaveReconfig_ = new MenuItem();
    private final MenuItem menuSlaveRecover_ = new MenuItem();
    private final MenuItem menuSlaveCopyIdentity_ = new MenuItem();

    // Tab 3: Process Data & I/O
    private final TabPane pdoSubTabs_ = new TabPane();
    private final Tab tabPdoRaw_ = new Tab();
    private final Tab tabPdoNamed_ = new Tab();

    private final Label lblPdoTitle_ = new Label();
    private final Label lblPdoSlave_ = new Label();
    private final ComboBox<Integer> cmbPdoSlave_ = new ComboBox<>();
    private final Label lblPdoDir_ = new Label();
    private final ComboBox<PdoDirection> cmbPdoDir_ = new ComboBox<>();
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

    private final TableView<PdoByteRowModel> tablePdoBytes_ = new TableView<>();
    private final TableColumn<PdoByteRowModel, String> colPdoOffset_ = new TableColumn<>();
    private final TableColumn<PdoByteRowModel, String> colPdoBits_ = new TableColumn<>();
    private final TableColumn<PdoByteRowModel, String> colPdoHex_ = new TableColumn<>();
    private final TableColumn<PdoByteRowModel, String> colPdoUint_ = new TableColumn<>();
    private final TableColumn<PdoByteRowModel, String> colPdoSint_ = new TableColumn<>();
    private final TableColumn<PdoByteRowModel, String> colPdoBin_ = new TableColumn<>();

    private final Button btnLoadPdoMap_ = new Button();
    private final TextField txtNamedPdoFilter_ = new TextField();
    private final Label lblNamedPdoHint_ = new Label();
    private final ObservableList<NamedPdoRow> namedPdoRows_ = FXCollections.observableArrayList();
    private final FilteredList<NamedPdoRow> filteredNamedPdoRows_ = new FilteredList<>(namedPdoRows_, r -> true);
    private final TableView<NamedPdoRow> tableNamedPdo_ = new TableView<>(filteredNamedPdoRows_);
    private final TableColumn<NamedPdoRow, String> colNamedDir_ = new TableColumn<>();
    private final TableColumn<NamedPdoRow, String> colNamedPdo_ = new TableColumn<>();
    private final TableColumn<NamedPdoRow, String> colNamedObj_ = new TableColumn<>();
    private final TableColumn<NamedPdoRow, String> colNamedName_ = new TableColumn<>();
    private final TableColumn<NamedPdoRow, String> colNamedType_ = new TableColumn<>();
    private final TableColumn<NamedPdoRow, String> colNamedBits_ = new TableColumn<>();
    private final TableColumn<NamedPdoRow, String> colNamedValue_ = new TableColumn<>();

    private final Label lblIoTitle_ = new Label();
    private final TextField txtIoFilter_ = new TextField();
    private final TableView<RegisteredIoRow> tableIo_ = new TableView<>();
    private final TableColumn<RegisteredIoRow, String> colIoDir_ = new TableColumn<>();
    private final TableColumn<RegisteredIoRow, String> colIoAddress_ = new TableColumn<>();
    private final TableColumn<RegisteredIoRow, String> colIoSlave_ = new TableColumn<>();
    private final TableColumn<RegisteredIoRow, String> colIoOffset_ = new TableColumn<>();
    private final TableColumn<RegisteredIoRow, String> colIoMask_ = new TableColumn<>();
    private final TableColumn<RegisteredIoRow, String> colIoValue_ = new TableColumn<>();
    private final MenuItem menuIoOpenPdo_ = new MenuItem();

    // Tab 4: Slave Details
    private final Button btnSlaveInfo_ = new Button();
    private final CheckBox chkIncludeSdo_ = new CheckBox();
    private final TextField txtDetailsFilter_ = new TextField();
    private final Button btnDetailsExpand_ = new Button();
    private final Button btnDetailsCollapse_ = new Button();
    private final Button btnDetailsCopy_ = new Button();
    private final Label lblDetailsStatus_ = new Label();
    private final TreeTableView<DetailRow> treeSlaveInfo_ = new TreeTableView<>();
    private final TreeTableColumn<DetailRow, String> colDetailItem_ = new TreeTableColumn<>();
    private final TreeTableColumn<DetailRow, String> colDetailValue_ = new TreeTableColumn<>();
    private final MenuItem menuCopyDetailValue_ = new MenuItem();
    private final MenuItem menuDetailsOpenSdo_ = new MenuItem();
    private final MenuItem menuExpandAll_ = new MenuItem();
    private final MenuItem menuCollapseAll_ = new MenuItem();

    // Tab 5: SDO Read/Write & Object Dictionary
    private final Label lblOdTitle_ = new Label();
    private final Button btnLoadOd_ = new Button();
    private final TextField txtOdFilter_ = new TextField();
    private final Label lblOdStatus_ = new Label();
    private final ObservableList<OdRow> odRows_ = FXCollections.observableArrayList();
    private final FilteredList<OdRow> filteredOdRows_ = new FilteredList<>(odRows_, r -> true);
    private final TableView<OdRow> tableOd_ = new TableView<>(filteredOdRows_);
    private final TableColumn<OdRow, String> colOdIndex_ = new TableColumn<>();
    private final TableColumn<OdRow, String> colOdName_ = new TableColumn<>();
    private final TableColumn<OdRow, String> colOdType_ = new TableColumn<>();
    private final TableColumn<OdRow, String> colOdBits_ = new TableColumn<>();
    private final TableColumn<OdRow, String> colOdAccess_ = new TableColumn<>();

    private final Label lblSdoSlave_ = new Label();
    private final ComboBox<Integer> cmbSdoSlave_ = new ComboBox<>();
    private final Label lblSdoPreset_ = new Label();
    private final ComboBox<SdoPreset> cmbSdoPreset_ = new ComboBox<>();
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
    private final TableView<SdoHistoryRow> tableSdoHistory_ = new TableView<>();
    private final TableColumn<SdoHistoryRow, String> colSdoTime_ = new TableColumn<>();
    private final TableColumn<SdoHistoryRow, String> colSdoOp_ = new TableColumn<>();
    private final TableColumn<SdoHistoryRow, String> colSdoTarget_ = new TableColumn<>();
    private final TableColumn<SdoHistoryRow, String> colSdoType_ = new TableColumn<>();
    private final TableColumn<SdoHistoryRow, String> colSdoResult_ = new TableColumn<>();

    // Tab 6: Quality, Trends, ESC Registers & Diagnostics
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
    private final TableView<EscCounterRow> tableEscErrors_ = new TableView<>();
    private final TableColumn<EscCounterRow, String> colEscSlave_ = new TableColumn<>();
    private final TableColumn<EscCounterRow, String> colEscAddr_ = new TableColumn<>();
    private final TableColumn<EscCounterRow, String> colEscP0_ = new TableColumn<>();
    private final TableColumn<EscCounterRow, String> colEscP1_ = new TableColumn<>();
    private final TableColumn<EscCounterRow, String> colEscP2_ = new TableColumn<>();
    private final TableColumn<EscCounterRow, String> colEscP3_ = new TableColumn<>();
    private final TableColumn<EscCounterRow, String> colEscFwd_ = new TableColumn<>();
    private final TableColumn<EscCounterRow, String> colEscPue_ = new TableColumn<>();
    private final TableColumn<EscCounterRow, String> colEscPdi_ = new TableColumn<>();
    private final TableColumn<EscCounterRow, String> colEscLostLink_ = new TableColumn<>();
    private final TableColumn<EscCounterRow, String> colEscTotal_ = new TableColumn<>();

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
    private final ObservableList<EventLogRow> eventLogRows_ = FXCollections.observableArrayList();
    private final FilteredList<EventLogRow> filteredEventLogRows_ = new FilteredList<>(eventLogRows_, r -> true);
    private final TableView<EventLogRow> tableLog_ = new TableView<>(filteredEventLogRows_);
    private final TableColumn<EventLogRow, String> colLogTime_ = new TableColumn<>();
    private final TableColumn<EventLogRow, String> colLogLevel_ = new TableColumn<>();
    private final TableColumn<EventLogRow, String> colLogSlave_ = new TableColumn<>();
    private final TableColumn<EventLogRow, String> colLogMessage_ = new TableColumn<>();

    // Bottom bar
    private final Button btnExportReport_ = new Button();
    private final Button btnResetStats_ = new Button();
    private final Label lblRefreshInterval_ = new Label();
    private final ComboBox<RefreshIntervalOption> cmbRefreshInterval_ = new ComboBox<>();
    private final CheckBox chkAutoRefresh_ = new CheckBox();
    private final Button btnRefresh_ = new Button();

    // Cached runtime/diagnostic state
    private SoemDiagnostics.SoemBusSnapshot lastBusSnapshot_;
    private SoemDiagnostics.SoemBusSnapshot lastRunningBusSnapshot_;
    private String lastRunningSnapshotTime_;
    private List<SoemMonitorFormatter.AdapterEntry> currentAdapters_ = List.of();
    private boolean adaptersAutoLoaded_;
    private String lastSlaveInfoJson_;
    private SoemMonitorFormatter.SlaveInfoSummary currentSlaveInfo_;
    private List<SoemDiagnostics.SoemEscErrorCounters> lastEscCounters_ = List.of();
    private final Map<Integer, SoemDiagnostics.SoemEscErrorCounters> prevEscCountersBySlave_ = new HashMap<>();
    private final Map<Integer, Integer> escErrorsBySlave_ = new HashMap<>();
    private byte[] prevPdoBytes_;
    private int prevPdoSlave_ = -1;
    private PdoDirection prevPdoDir_;
    private String lastTopologySignature_ = "";
    private long wkcDrops_;
    private boolean prevWkcDropped_;
    private long lastRxFrames_ = -1L;
    private long lastRxSampleNanos_;
    private double lastRxFps_;
    private long lastEscPollNanos_;
    private long lastErrorDrainNanos_;
    private String probeBannerKey_;
    private String probeBannerRaw_;
    private String probeBannerStyle_ = "soem-banner-warn";
    private Object[] probeBannerArgs_;
    private String detailsStatusKey_;
    private Object[] detailsStatusArgs_;
    private String slaveActionKey_;
    private Object[] slaveActionArgs_;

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

    private SoemMonitorDialog(Stage owner, List<Image> icons, LadderTheme theme, Ladders ladders) {
        ladders_ = ladders;
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;

        stage_ = new Stage(StageStyle.DECORATED);
        stage_.setMinWidth(960.0);
        stage_.setMinHeight(620.0);
        if (owner != null) {
            stage_.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty()) {
            stage_.getIcons().addAll(icons);
        }

        VBox dashboard = buildDashboard();
        setupConnectTab();
        setupSlavesTab();
        setupIoTab();
        setupDetailsTab();
        setupSdoTab();
        setupQualityTab();

        tabPane_.getTabs().setAll(tabConnect_, tabSlaves_, tabIo_, tabDetails_, tabSdo_, tabQuality_);
        VBox.setVgrow(tabPane_, Priority.ALWAYS);

        HBox bottomBar = buildBottomBar();

        VBox root = new VBox(dashboard, tabPane_, bottomBar);
        Scene scene = new Scene(root, 1180.0, 740.0);
        stage_.setScene(scene);
        LadderTheme.applyToScene(scene, theme_);
        topologyCanvas_.setTheme(theme_);
        trendChart_.setTheme(theme_);

        localeListener_ = locale -> Platform.runLater(() -> {
            applyLocalizedTexts();
            refreshData();
        });

        stage_.setOnShown(e -> updateTimelineState());
        stage_.setOnHidden(e -> {
            stopTimeline();
            I18n.removeListener(localeListener_);
            detachMonitorListener();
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

    private void setupConnectTab() {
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
        cmbSecondaryNic_.getItems().setAll(new SecondaryNicOption(null, "", -1, true));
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
        colAdapterIndex_.setCellFactory(c -> createMonoTableCell());
        colAdapterName_.setCellFactory(c -> createMonoTableCell());
        colAdapterStatus_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-op", "soem-state-warn", "soem-state-err", "soem-mono");
                TableRow<AdapterRow> row = getTableRow();
                AdapterRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                getStyleClass().add("soem-mono");
                switch (data.scanState()) {
                    case AdapterRow.STATUS_FOUND -> getStyleClass().add("soem-state-op");
                    case AdapterRow.STATUS_NO_SLAVE, AdapterRow.STATUS_SCANNING -> getStyleClass().add("soem-state-warn");
                    case AdapterRow.STATUS_OPEN_FAILED -> getStyleClass().add("soem-state-err");
                    default -> {
                    }
                }
            }
        });
        tableAdapters_.getColumns().setAll(
                List.of(colAdapterIndex_, colAdapterDesc_, colAdapterName_, colAdapterStatus_));

        tableAdapters_.setRowFactory(tv -> {
            TableRow<AdapterRow> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if ((event.getButton() == MouseButton.PRIMARY) && (event.getClickCount() == 2) && !row.isEmpty()) {
                    String name = row.getItem().rawName();
                    copyToClipboard(name);
                    setProbeBanner("soem.monitor.diag.copied", "soem-banner-ok", null, name);
                }
            });
            return row;
        });

        menuCopyAdapterName_.setOnAction(e -> {
            AdapterRow row = tableAdapters_.getSelectionModel().getSelectedItem();
            if (row != null) {
                copyToClipboard(row.rawName());
                setProbeBanner("soem.monitor.diag.copied", "soem-banner-ok", null, row.rawName());
            }
        });
        menuCopyAdapterJs_.setOnAction(e -> {
            AdapterRow row = tableAdapters_.getSelectionModel().getSelectedItem();
            if (row != null) {
                String lit = SoemMonitorFormatter.formatJsStringLiteral(row.rawName());
                copyToClipboard(lit);
                setProbeBanner("soem.monitor.diag.copied", "soem-banner-ok", null, lit);
            }
        });
        menuProbeAdapterItem_.setOnAction(e -> probeSelectedAdapter());
        menuCopyAdaptersAll_.setOnAction(e -> {
            String txt = SoemMonitorFormatter.formatAdaptersText(currentAdapters_);
            copyToClipboard(txt);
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
            Soem soem = currentSoem();
            boolean canProbe = hasSel && (soem != null) && soem.isLoaded() && !soem.isRunning() && !diagBusy_.get();
            menuProbeAdapterItem_.setDisable(!canProbe);
            menuCopyAdapterName_.setDisable(!hasSel);
            menuCopyAdapterJs_.setDisable(!hasSel);
            menuCopyAdaptersAll_.setDisable(currentAdapters_.isEmpty());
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
        colDiscIndex_.setCellFactory(c -> createMonoTableCell());
        colDiscAddr_.setCellFactory(c -> createMonoTableCell());
        colDiscIds_.setCellFactory(c -> createMonoTableCell());
        colDiscPorts_.setCellFactory(c -> createMonoTableCell());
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
        tabConnect_.setClosable(false);
        tabConnect_.setContent(content);

        btnBrowseLib_.setOnAction(e -> browseLibrary());
        btnLoadLib_.setOnAction(e -> loadLibrary());
        btnFindAdapters_.setOnAction(e -> reloadAdaptersAsync(true));
        btnCopyAdapters_.setOnAction(e -> {
            String txt = SoemMonitorFormatter.formatAdaptersText(currentAdapters_);
            copyToClipboard(txt);
            setProbeBanner("soem.monitor.diag.copiedAll", "soem-banner-ok", null);
        });
        btnProbeAdapter_.setOnAction(e -> probeSelectedAdapter());
        btnScanAllAdapters_.setOnAction(e -> {
            if (scanAllRunning_.get()) {
                scanAllCancel_.set(true);
            } else {
                scanAllAdaptersAsync();
            }
        });
        btnStartMaster_.setOnAction(e -> startMasterAsync());
        btnStopMaster_.setOnAction(e -> stopMasterAsync());
    }

    private void setupSlavesTab() {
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

        colSlaveAddr_.setCellFactory(c -> createMonoTableCell());
        colSlavePorts_.setCellFactory(c -> createMonoTableCell());
        colSlaveParent_.setCellFactory(c -> createMonoTableCell());

        colSlaveState_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-op", "soem-state-warn", "soem-state-err");
                TableRow<SlaveRow> row = getTableRow();
                SlaveRow data = (row != null) ? row.getItem() : null;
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
                TableRow<SlaveRow> row = getTableRow();
                SlaveRow data = (row != null) ? row.getItem() : null;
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
                TableRow<SlaveRow> row = getTableRow();
                SlaveRow data = (row != null) ? row.getItem() : null;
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
            updateControlButtons();
            if (lastBusSnapshot_ != null) {
                topologyCanvas_.update(lastBusSnapshot_, escErrorsBySlave_, (n != null) ? n.slaveIndex() : null);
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
            SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
            Soem soem = currentSoem();
            boolean running = (soem != null) && soem.isRunning() && !diagBusy_.get();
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
            SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
            if ((sel != null) && (sel.slaveIndex() >= 1)) {
                jumpToPdoMonitor(sel.slaveIndex(), null, null, null);
            }
        });
        menuSlaveOpenSdo_.setOnAction(e -> {
            SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
            if ((sel != null) && (sel.slaveIndex() >= 1)) {
                jumpToSdoTab(sel.slaveIndex(), null, null, null, null);
            }
        });
        menuSlaveOpenEsc_.setOnAction(e -> {
            SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
            if ((sel != null) && (sel.slaveIndex() >= 1)) {
                jumpToEscRegisterTab(sel.slaveIndex());
            }
        });
        menuSlaveDcSync_.setOnAction(e -> {
            SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
            if ((sel != null) && (sel.slaveIndex() >= 1)) {
                showDcSyncDialog(sel.slaveIndex());
            }
        });
        menuSlaveReconfig_.setOnAction(e -> reconfigSelectedSlaveAsync());
        menuSlaveRecover_.setOnAction(e -> recoverSelectedSlaveAsync());
        menuSlaveCopyIdentity_.setOnAction(e -> {
            if (!lblSelectedIdentity_.getText().isBlank()) {
                copyToClipboard(lblSelectedIdentity_.getText());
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
            SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
            int base = (row != null) ? (row.rawState() & 0x0F) : SoemEtherCATType.ec_state.EC_STATE_SAFE_OP.intValue();
            if (base == 0) {
                base = SoemEtherCATType.ec_state.EC_STATE_INIT.intValue();
            }
            requestSelectedSlaveStateAsync(base | SoemEtherCATType.ec_state.EC_STATE_ACK.intValue());
        });
        btnReconfigSlave_.setOnAction(e -> reconfigSelectedSlaveAsync());
        btnRecoverSlave_.setOnAction(e -> recoverSelectedSlaveAsync());
        btnDcSync_.setOnAction(e -> {
            SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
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
            setVisibleAndManaged(treeTopology_, showTree);
            setVisibleAndManaged(topologyCanvas_, !showTree);
        });

        Region topoSpacer = new Region();
        HBox.setHgrow(topoSpacer, Priority.ALWAYS);
        HBox topoHeader = new HBox(8.0, lblTopologyTitle_, topoSpacer, btnTopoGraphic_, btnTopoTree_);
        topoHeader.setAlignment(Pos.CENTER_LEFT);
        topoHeader.setPadding(new Insets(4.0, 8.0, 4.0, 8.0));

        setVisibleAndManaged(treeTopology_, false);
        setVisibleAndManaged(topologyCanvas_, true);
        topoContainer_.getChildren().setAll(topologyCanvas_, treeTopology_);
        VBox.setVgrow(topoContainer_, Priority.ALWAYS);

        topologyCanvas_.setOnSelectSlave(this::selectSlaveRowByIndex);
        topologyCanvas_.setOnDoubleClickSlave(idx -> {
            if (idx >= 1) {
                jumpToPdoMonitor(idx, null, null, null);
            }
        });

        VBox topoBox = new VBox(lblSelectedIdentity_, topoHeader, topoContainer_);

        VBox tableBox = new VBox(actionBar, lblSlaveActionStatus_, tableSlaves_);
        VBox.setVgrow(tableSlaves_, Priority.ALWAYS);

        SplitPane split = new SplitPane(tableBox, topoBox);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.56);
        VBox.setVgrow(split, Priority.ALWAYS);

        tabSlaves_.setClosable(false);
        tabSlaves_.setContent(split);
    }

    private void setupIoTab() {
        lblPdoTitle_.getStyleClass().add("panel-header-label");
        cmbPdoSlave_.setPrefWidth(80.0);
        cmbPdoDir_.getItems().setAll(PdoDirection.values());
        cmbPdoDir_.getSelectionModel().select(PdoDirection.INPUTS);
        cmbPdoDir_.setPrefWidth(155.0);

        cmbPdoSlave_.valueProperty().addListener((obs, o, n) -> {
            prevPdoBytes_ = null;
            selectedPdoByteOffset_ = 0;
            refreshPdoBytesTable(lastBusSnapshot_);
            updatePdoWriteControls();
        });
        cmbPdoDir_.valueProperty().addListener((obs, o, n) -> {
            prevPdoBytes_ = null;
            selectedPdoByteOffset_ = 0;
            refreshPdoBytesTable(lastBusSnapshot_);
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

        // Interactive 8-bit LED strip (b7..b0)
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

        // Live multi-type decoder strip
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

        colPdoOffset_.setCellFactory(c -> createMonoTableCell());
        colPdoBits_.setCellFactory(c -> createMonoTableCell());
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

        // Named PDO signals sub-tab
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
        colNamedDir_.setCellFactory(c -> createMonoTableCell());
        colNamedObj_.setCellFactory(c -> createMonoTableCell());
        colNamedBits_.setCellFactory(c -> createMonoTableCell());
        colNamedValue_.setCellFactory(c -> createMonoTableCell());
        tableNamedPdo_.getColumns().setAll(List.of(
                colNamedDir_, colNamedPdo_, colNamedObj_, colNamedName_, colNamedType_, colNamedBits_, colNamedValue_));

        tableNamedPdo_.setRowFactory(tv -> {
            TableRow<NamedPdoRow> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if ((e.getButton() == MouseButton.PRIMARY) && (e.getClickCount() == 2) && !row.isEmpty()) {
                    toggleNamedPdoRowBit(row.getItem().entry());
                }
            });
            return row;
        });

        btnLoadPdoMap_.setOnAction(e -> inspectSlaveInfoAsync(false));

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
        colIoMask_.setCellFactory(c -> createMonoTableCell());
        colIoValue_.setCellFactory(c -> createMonoTableCell());
        tableIo_.getColumns().setAll(List.of(colIoDir_, colIoAddress_, colIoSlave_, colIoOffset_, colIoMask_, colIoValue_));

        ContextMenu ioMenu = new ContextMenu(menuIoOpenPdo_);
        ioMenu.setOnShowing(e -> {
            RegisteredIoRow sel = tableIo_.getSelectionModel().getSelectedItem();
            menuIoOpenPdo_.setDisable((sel == null) || (sel.slaveRaw() < 1));
        });
        tableIo_.setContextMenu(ioMenu);
        menuIoOpenPdo_.setOnAction(e -> {
            RegisteredIoRow sel = tableIo_.getSelectionModel().getSelectedItem();
            if ((sel != null) && (sel.slaveRaw() >= 1)) {
                PdoDirection dir = "OUT".equalsIgnoreCase(sel.directionRaw())
                        ? PdoDirection.OUTPUTS
                        : PdoDirection.INPUTS;
                jumpToPdoMonitor(sel.slaveRaw(), dir, sel.offsetRaw(), sel.maskRaw());
            }
        });

        VBox.setVgrow(tableIo_, Priority.ALWAYS);
        VBox bottomIoPane = new VBox(ioHeader, tableIo_);

        SplitPane split = new SplitPane(topPdoPane, bottomIoPane);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.62);
        VBox.setVgrow(split, Priority.ALWAYS);

        tabIo_.setClosable(false);
        tabIo_.setContent(split);
    }

    private void setupDetailsTab() {
        txtDetailsFilter_.setPrefWidth(220.0);
        txtDetailsFilter_.textProperty().addListener((obs, o, n) -> rebuildDetailTreeView());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox toolbar = new HBox(
                8.0,
                btnSlaveInfo_,
                chkIncludeSdo_,
                txtDetailsFilter_,
                spacer,
                btnDetailsExpand_,
                btnDetailsCollapse_,
                btnDetailsCopy_);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(8.0));

        lblDetailsStatus_.getStyleClass().add("command-input-hint");
        lblDetailsStatus_.setWrapText(true);
        lblDetailsStatus_.setPadding(new Insets(0.0, 8.0, 6.0, 8.0));
        lblDetailsStatus_.setManaged(false);
        lblDetailsStatus_.setVisible(false);

        treeSlaveInfo_.setShowRoot(false);
        treeSlaveInfo_.setColumnResizePolicy(TreeTableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colDetailItem_.setCellValueFactory(p -> ((p.getValue() != null) && (p.getValue().getValue() != null))
                ? p.getValue().getValue().item_
                : null);
        colDetailValue_.setCellValueFactory(p -> ((p.getValue() != null) && (p.getValue().getValue() != null))
                ? p.getValue().getValue().value_
                : null);

        colDetailItem_.setCellFactory(col -> new TreeTableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-section", "soem-mono");
                TreeTableRow<DetailRow> row = getTableRow();
                DetailRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                if (data.styleClasses().contains("soem-section") || data.isParentNode()) {
                    getStyleClass().add("soem-section");
                } else if (data.styleClasses().contains("soem-mono")) {
                    getStyleClass().add("soem-mono");
                }
            }
        });

        colDetailValue_.setCellFactory(col -> new TreeTableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-op", "soem-state-warn", "soem-state-err", "soem-mono",
                        "soem-section");
                TreeTableRow<DetailRow> row = getTableRow();
                DetailRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                for (String cls : data.styleClasses()) {
                    if (!"soem-section".equals(cls)) {
                        getStyleClass().add(cls);
                    }
                }
            }
        });

        menuCopyDetailValue_.setOnAction(e -> {
            TreeItem<DetailRow> selected = treeSlaveInfo_.getSelectionModel().getSelectedItem();
            if ((selected != null) && (selected.getValue() != null)) {
                DetailRow row = selected.getValue();
                String text = !row.value().isEmpty() ? row.value() : row.item();
                copyToClipboard(text);
                setDetailsStatus("soem.monitor.diag.copied", text);
            }
        });
        menuDetailsOpenSdo_.setOnAction(e -> {
            TreeItem<DetailRow> selected = treeSlaveInfo_.getSelectionModel().getSelectedItem();
            if (selected != null) {
                openDetailNodeInSdo(selected);
            }
        });
        menuExpandAll_.setOnAction(e -> setTreeExpanded(treeSlaveInfo_.getRoot(), true, true));
        menuCollapseAll_.setOnAction(e -> setTreeExpanded(treeSlaveInfo_.getRoot(), false, true));

        ContextMenu treeMenu = new ContextMenu(
                menuDetailsOpenSdo_,
                new SeparatorMenuItem(),
                menuCopyDetailValue_,
                menuExpandAll_,
                menuCollapseAll_);
        treeMenu.setOnShowing(e -> {
            TreeItem<DetailRow> sel = treeSlaveInfo_.getSelectionModel().getSelectedItem();
            boolean hasSel = (sel != null) && (sel.getValue() != null);
            boolean hasTree = (treeSlaveInfo_.getRoot() != null) && !treeSlaveInfo_.getRoot().getChildren().isEmpty();
            boolean hasCoe = hasSel && COE_OBJ_PATTERN.matcher(sel.getValue().item()).find();
            menuDetailsOpenSdo_.setDisable(!hasCoe);
            menuCopyDetailValue_.setDisable(!hasSel);
            menuExpandAll_.setDisable(!hasTree);
            menuCollapseAll_.setDisable(!hasTree);
        });
        treeSlaveInfo_.setContextMenu(treeMenu);
        treeSlaveInfo_.getColumns().setAll(List.of(colDetailItem_, colDetailValue_));

        VBox.setVgrow(treeSlaveInfo_, Priority.ALWAYS);
        VBox box = new VBox(toolbar, lblDetailsStatus_, treeSlaveInfo_);
        tabDetails_.setClosable(false);
        tabDetails_.setContent(box);

        btnSlaveInfo_.setOnAction(e -> inspectSlaveInfoAsync(chkIncludeSdo_.isSelected()));
        btnDetailsExpand_.setOnAction(e -> setTreeExpanded(treeSlaveInfo_.getRoot(), true, true));
        btnDetailsCollapse_.setOnAction(e -> setTreeExpanded(treeSlaveInfo_.getRoot(), false, true));
        btnDetailsCopy_.setOnAction(e -> {
            if (currentSlaveInfo_ != null) {
                SoemMonitorFormatter.DetailNode filtered = SoemMonitorFormatter.filterDetailTree(
                        currentSlaveInfo_.root(), txtDetailsFilter_.getText());
                String txt = SoemMonitorFormatter.formatDetailTreeText(filtered);
                copyToClipboard(txt);
                setDetailsStatus("soem.monitor.diag.copiedAll");
            }
        });
    }

    private void setupSdoTab() {
        // Left: CoE Object Dictionary Browser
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
        colOdIndex_.setCellFactory(c -> createMonoTableCell());
        colOdBits_.setCellFactory(c -> createMonoTableCell());
        colOdAccess_.setCellFactory(c -> createMonoTableCell());
        tableOd_.getColumns().setAll(List.of(colOdIndex_, colOdName_, colOdType_, colOdBits_, colOdAccess_));

        tableOd_.getSelectionModel().selectedItemProperty().addListener((obs, o, row) -> {
            if (row != null) {
                populateSdoFormFromOd(row.entry());
            }
        });
        tableOd_.setRowFactory(tv -> {
            TableRow<OdRow> row = new TableRow<>();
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

        // Right: SDO Read / Write form, output, history
        cmbSdoSlave_.setPrefWidth(76.0);
        cmbSdoPreset_.getItems().setAll(SDO_PRESETS);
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
        colSdoTime_.setCellFactory(c -> createMonoTableCell());
        colSdoTarget_.setCellFactory(c -> createMonoTableCell());
        colSdoResult_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-err", "soem-mono");
                TableRow<SdoHistoryRow> row = getTableRow();
                SdoHistoryRow data = (row != null) ? row.getItem() : null;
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
            TableRow<SdoHistoryRow> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if ((e.getButton() == MouseButton.PRIMARY) && (e.getClickCount() == 2) && !row.isEmpty()) {
                    SdoHistoryRow item = row.getItem();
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
        tabSdo_.setClosable(false);
        tabSdo_.setContent(split);
    }

    private void setupQualityTab() {
        // ESC Error Counters sub-tab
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

        colEscAddr_.setCellFactory(c -> createMonoTableCell());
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
                TableRow<EscCounterRow> row = getTableRow();
                EscCounterRow data = (row != null) ? row.getItem() : null;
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
        tableEscErrors_.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> updateControlButtons());
        VBox.setVgrow(tableEscErrors_, Priority.ALWAYS);
        VBox escCounterBox = new VBox(escBar, lblEscSummary_, tableEscErrors_);
        tabEscCounters_.setClosable(false);
        tabEscCounters_.setContent(escCounterBox);

        // ESC Register Inspector sub-tab (FPRD / FPWR)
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

        // Bottom: Event & SOEM Error Log with filters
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
        colLogTime_.setCellFactory(c -> createMonoTableCell());
        colLogSlave_.setCellFactory(c -> createMonoTableCell());
        colLogMessage_.setCellFactory(c -> createMonoTableCell());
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
            EscCounterRow sel = tableEscErrors_.getSelectionModel().getSelectedItem();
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
        tabQuality_.setClosable(false);
        tabQuality_.setContent(content);
    }

    private HBox buildBottomBar() {
        cmbRefreshInterval_.getItems().setAll(REFRESH_INTERVALS);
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

    private static <T> TableCell<T, String> createMonoTableCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("soem-mono");
                if (empty || (item == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                getStyleClass().add("soem-mono");
            }
        };
    }

    private static TableCell<PdoByteRowModel, String> createPdoByteCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-mono", "soem-changed");
                TableRow<PdoByteRowModel> row = getTableRow();
                PdoByteRowModel data = (row != null) ? row.getItem() : null;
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

    private static TableCell<EscCounterRow, String> createEscMetricCell(
            java.util.function.ToIntFunction<EscCounterRow> valueFn) {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-mono", "soem-state-err");
                TableRow<EscCounterRow> row = getTableRow();
                EscCounterRow data = (row != null) ? row.getItem() : null;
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
        instance_.attachMonitorListener();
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
            instance_.detachMonitorListener();
            instance_.scanAllCancel_.set(true);
            instance_.diagExecutor_.shutdownNow();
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
        topologyCanvas_.setTheme(theme_);
        trendChart_.setTheme(theme_);
    }

    private Soem currentSoem() {
        return (ladders_ != null) ? ladders_.getHostSoem() : null;
    }

    private void attachMonitorListener() {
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

    private void detachMonitorListener() {
        if (boundSoem_ != null) {
            boundSoem_.removeMonitorListener(monitorListener_);
            boundSoem_ = null;
        }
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

        tabConnect_.setText(I18n.get("soem.monitor.tab.connect"));
        tabSlaves_.setText(I18n.get("soem.monitor.tab.slaves"));
        tabIo_.setText(I18n.get("soem.monitor.tab.io"));
        tabDetails_.setText(I18n.get("soem.monitor.tab.details"));
        tabSdo_.setText(I18n.get("soem.monitor.tab.sdo"));
        tabQuality_.setText(I18n.get("soem.monitor.tab.quality"));

        // Connect tab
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
        btnScanAllAdapters_.setText(I18n.get(scanAllRunning_.get()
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

        // Slaves & Topology tab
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

        // Process Data & I/O tab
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

        // Details tab
        btnSlaveInfo_.setText(I18n.get("soem.monitor.diag.slaveInfo"));
        chkIncludeSdo_.setText(I18n.get("soem.monitor.diag.includeSdo"));
        txtDetailsFilter_.setPromptText(I18n.get("soem.monitor.details.filterPrompt"));
        btnDetailsExpand_.setText(I18n.get("soem.monitor.diag.expandAll"));
        btnDetailsCollapse_.setText(I18n.get("soem.monitor.diag.collapseAll"));
        btnDetailsCopy_.setText(I18n.get("soem.monitor.diag.copyAll"));
        colDetailItem_.setText(I18n.get("soem.monitor.diag.col.item"));
        colDetailValue_.setText(I18n.get("soem.monitor.diag.col.value"));
        treeSlaveInfo_.setPlaceholder(new Label(I18n.get("soem.monitor.diag.slaveInfo.empty")));
        menuDetailsOpenSdo_.setText(I18n.get("soem.monitor.details.openInSdo"));
        menuCopyDetailValue_.setText(I18n.get("soem.monitor.diag.copyValue"));
        menuExpandAll_.setText(I18n.get("soem.monitor.diag.expandAll"));
        menuCollapseAll_.setText(I18n.get("soem.monitor.diag.collapseAll"));

        // SDO tab & OD Browser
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

        // Quality & Diagnostics tab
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

        // Bottom bar
        btnExportReport_.setText(I18n.get("soem.monitor.exportReport"));
        btnResetStats_.setText(I18n.get("soem.monitor.resetStats"));
        lblRefreshInterval_.setText(I18n.get("soem.monitor.refreshInterval"));
        chkAutoRefresh_.setText(I18n.get("soem.monitor.autoRefresh"));
        btnRefresh_.setText(I18n.get("soem.monitor.refresh"));

        reapplyLocalizedDynamicTexts();
    }

    private void refreshSecondaryNicCombo() {
        SecondaryNicOption prev = cmbSecondaryNic_.getSelectionModel().getSelectedItem();
        String prevRaw = ((prev != null) && !prev.isNone()) ? prev.rawName() : null;
        List<SecondaryNicOption> opts = new ArrayList<>();
        opts.add(new SecondaryNicOption(null, "", -1, true));
        for (SoemMonitorFormatter.AdapterEntry entry : currentAdapters_) {
            opts.add(new SecondaryNicOption(entry.name(), entry.description(), entry.index(), false));
        }
        cmbSecondaryNic_.getItems().setAll(opts);
        SecondaryNicOption toSel = opts.get(0);
        if (prevRaw != null) {
            for (SecondaryNicOption opt : opts) {
                if (!opt.isNone() && prevRaw.equals(opt.rawName())) {
                    toSel = opt;
                    break;
                }
            }
        }
        cmbSecondaryNic_.getSelectionModel().select(toSel);
    }

    private void refreshLogLevelFilterItems() {
        int selIdx = Math.max(0, cmbLogLevelFilter_.getSelectionModel().getSelectedIndex());
        String allLabel = I18n.get("soem.monitor.log.levelAll");
        cmbLogLevelFilter_.getItems().setAll(allLabel, "ERROR", "WARN", "OK", "INFO");
        cmbLogLevelFilter_.getSelectionModel().select(Math.min(selIdx, cmbLogLevelFilter_.getItems().size() - 1));
    }

    private void refreshPdoDirectionComboTexts() {
        int idx = cmbPdoDir_.getSelectionModel().getSelectedIndex();
        cmbPdoDir_.getItems().setAll(PdoDirection.values());
        cmbPdoDir_.getSelectionModel().select(Math.max(0, idx));
    }

    private void reapplyLocalizedDynamicTexts() {
        if (probeBannerKey_ != null) {
            setProbeBanner(probeBannerKey_, probeBannerStyle_, null, probeBannerArgs_);
        }
        if (detailsStatusKey_ != null) {
            setDetailsStatus(detailsStatusKey_, detailsStatusArgs_);
        }
        if (slaveActionKey_ != null) {
            setSlaveActionStatus(slaveActionKey_, slaveActionArgs_);
        }
        if (lastSlaveInfoJson_ != null) {
            SoemMonitorFormatter.SlaveInfoSummary summary = SoemMonitorFormatter.parseSlaveInfo(lastSlaveInfoJson_);
            if (summary != null) {
                currentSlaveInfo_ = summary;
                rebuildDetailTreeView();
            }
        }
        lastTopologySignature_ = "";
        refreshEscSummary();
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

    private void refreshData() {
        Soem soem = currentSoem();
        if (boundSoem_ != soem) {
            attachMonitorListener();
        }
        SoemDiagnostics.SoemBusSnapshot bus = (soem != null) ? soem.busSnapshot() : unloadedSnapshot();
        boolean wasRunning = (lastBusSnapshot_ != null) && lastBusSnapshot_.running();
        if (bus.running() && !wasRunning && (lastRunningBusSnapshot_ != null)) {
            clearSessionDiagnostics();
        }
        lastBusSnapshot_ = bus;
        if (bus.running()) {
            lastRunningBusSnapshot_ = bus;
            lastRunningSnapshotTime_ = REPORT_TIME_FORMAT.format(LocalDateTime.now());
        } else if (!bus.loaded()) {
            lastRunningBusSnapshot_ = null;
            lastRunningSnapshotTime_ = null;
        }

        if (bus.loaded() && !adaptersAutoLoaded_ && !diagBusy_.get()) {
            adaptersAutoLoaded_ = true;
            reloadAdaptersAsync(false);
        }

        updateDashboard(bus);
        refreshSlaveTable(bus);
        refreshTopologyTree(bus);
        topologyCanvas_.update(bus, escErrorsBySlave_, selectedSlaveIndexInTable());
        refreshSlaveSelectors(bus);
        refreshPdoBytesTable(bus);
        refreshNamedPdoValues(soem, bus);
        refreshRegisteredIoTable();
        updateControlButtons();

        long now = System.nanoTime();
        if (bus.running() && chkAutoPollEsc_.isSelected() && ((now - lastEscPollNanos_) >= AUTO_ESC_POLL_INTERVAL_NS)) {
            if (!diagBusy_.get()) {
                lastEscPollNanos_ = now;
                readEscCountersAsync(true);
            }
        }
        if (bus.running() && bus.hasError() && chkAutoLogEvents_.isSelected()
                && ((now - lastErrorDrainNanos_) >= AUTO_ERROR_DRAIN_INTERVAL_NS)) {
            if (!diagBusy_.get()) {
                lastErrorDrainNanos_ = now;
                popSoemErrorsAsync(true);
            }
        }
    }

    private Integer selectedSlaveIndexInTable() {
        SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
        return (sel != null) ? sel.slaveIndex() : null;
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

        setVisibleAndManaged(chipDc_, running && bus.busHasDc());
        setVisibleAndManaged(chipOverlapped_, loaded && bus.overlappedMode());
        setVisibleAndManaged(chipPacked_, loaded && bus.packedMode());
        setVisibleAndManaged(chipRedundant_, running && (bus.secondaryInterface() != null) && !bus.secondaryInterface().isBlank());

        if (!running) {
            prevWkcDropped_ = false;
            lastRxFrames_ = -1L;
            lastRxSampleNanos_ = 0L;
            lastRxFps_ = 0.0;

            setCardSeverity(cardKpiWkc_, null);
            setCardSeverity(cardKpiSlaves_, null);
            setCardSeverity(cardKpiError_, null);

            lblHealthBadge_.getStyleClass().removeAll("status-running", "status-error", "status-stopped");
            lblHealthBadge_.getStyleClass().add(loaded ? "status-stopped" : "status-error");
            lblHealthBadge_.setText(I18n.get(loaded ? "soem.monitor.badge.stopped" : "soem.monitor.badge.unloaded"));

            lblKpiWkcVal_.setText("- / -");
            lblKpiDropsVal_.setText(I18n.get("soem.monitor.kpi.wkcDrops") + " " + wkcDrops_);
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
            wkcDrops_++;
            anyAlert = true;
            if (!prevWkcDropped_ && chkAutoLogEvents_.isSelected()) {
                appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                        nowTimeText(), "WARN", "Master",
                        I18n.get("soem.monitor.event.wkcDrop",
                                SoemMonitorFormatter.formatWkc(bus.wkc()), bus.expectedWkc())));
            }
        }
        prevWkcDropped_ = wkcDropped;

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
        lblKpiDropsVal_.setText(I18n.get("soem.monitor.kpi.wkcDrops") + " " + wkcDrops_);
        lblKpiSlavesVal_.setText(opCount + " / " + bus.slaveCount());
        lblKpiMasterStateVal_.setText(SoemMonitorFormatter.formatEcState(bus.masterState()));
        lblKpiCycleVal_.setText(SoemMonitorFormatter.formatCycleTime(bus.cycleTimeNs()));
        lblKpiDcVal_.setText(I18n.get("soem.monitor.dcTime") + " " + bus.dcTimeNs() + " ns");

        long nowNs = System.nanoTime();
        long rx = bus.rxFrameCount();
        if ((lastRxFrames_ >= 0L) && (nowNs > lastRxSampleNanos_) && (rx >= lastRxFrames_)) {
            double dtSec = (nowNs - lastRxSampleNanos_) / 1_000_000_000.0;
            if (dtSec >= 0.1) {
                lastRxFps_ = (rx - lastRxFrames_) / dtSec;
            }
        }
        lastRxFrames_ = rx;
        lastRxSampleNanos_ = nowNs;
        lblKpiRxVal_.setText(SoemMonitorFormatter.formatGroupedNumber(rx)
                + ((lastRxFps_ > 0.0) ? String.format(Locale.ROOT, " (%.0f/s)", lastRxFps_) : ""));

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

        trendChart_.addSample(bus.wkc(), bus.expectedWkc(), lastRxFps_, wkcDropped);
    }

    private void refreshSlaveTable(SoemDiagnostics.SoemBusSnapshot bus) {
        Integer selectedIdx = selectedSlaveIndexInTable();

        tableSlaves_.getItems().clear();
        if (!bus.running()) {
            updateSelectedSlaveIdentity();
            return;
        }
        int count = bus.slaveCount();
        if (count > 0) {
            tableSlaves_.getItems().add(new SlaveRow(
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
            tableSlaves_.getItems().add(new SlaveRow(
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
        for (SlaveRow row : tableSlaves_.getItems()) {
            if (row.slaveIndex() == slaveIndex) {
                tableSlaves_.getSelectionModel().select(row);
                break;
            }
        }
    }

    private void updateSelectedSlaveIdentity() {
        SlaveRow sel = tableSlaves_.getSelectionModel().getSelectedItem();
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

    private void refreshSlaveSelectors(SoemDiagnostics.SoemBusSnapshot bus) {
        int count = bus.running() ? bus.slaveCount() : 0;
        updateSlaveCombo(cmbPdoSlave_, count);
        updateSlaveCombo(cmbSdoSlave_, count);
        updateSlaveCombo(cmbEscRegSlave_, count);
    }

    private static void updateSlaveCombo(ComboBox<Integer> combo, int slaveCount) {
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

    private void refreshPdoBytesTable(SoemDiagnostics.SoemBusSnapshot bus) {
        Soem soem = currentSoem();
        Integer slave = cmbPdoSlave_.getSelectionModel().getSelectedItem();
        PdoDirection dir = cmbPdoDir_.getSelectionModel().getSelectedItem();
        if ((soem == null) || (bus == null) || !bus.running() || (slave == null) || (dir == null)) {
            tablePdoBytes_.getItems().clear();
            prevPdoBytes_ = null;
            prevPdoSlave_ = -1;
            prevPdoDir_ = null;
            updateBitLedStrip(null);
            updateMultiTypeStrip(null);
            return;
        }
        byte[] bytes = (dir == PdoDirection.INPUTS)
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

        ObservableList<PdoByteRowModel> items = tablePdoBytes_.getItems();
        if (items.size() == rows.size()) {
            for (int i = 0; i < rows.size(); i++) {
                items.get(i).update(rows.get(i));
            }
            tablePdoBytes_.refresh();
        } else {
            List<PdoByteRowModel> models = new ArrayList<>(rows.size());
            for (SoemMonitorFormatter.ProcessByteRow r : rows) {
                models.add(new PdoByteRowModel(r));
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
        PdoDirection dir = cmbPdoDir_.getSelectionModel().getSelectedItem();
        Soem soem = currentSoem();
        boolean armed = (soem != null) && soem.isRunning()
                && (dir == PdoDirection.OUTPUTS) && chkPdoAllowWrite_.isSelected() && hasByte;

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
        Soem soem = currentSoem();
        Integer slave = cmbPdoSlave_.getSelectionModel().getSelectedItem();
        PdoDirection dir = cmbPdoDir_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || !chkPdoAllowWrite_.isSelected()
                || (dir != PdoDirection.OUTPUTS) || (slave == null) || (slave < 1)) {
            return;
        }
        long bitOffset = (selectedPdoByteOffset_ * 8L) + bit;
        Long current = soem.out(slave, bitOffset, 1L);
        long next = ((current == null) || (current == 0L)) ? 1L : 0L;
        Long res = soem.out(slave, bitOffset, 1L, next);
        if (res != null) {
            lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.writeOk", slave, bitOffset, "0x1", next));
            refreshPdoBytesTable(lastBusSnapshot_);
        } else {
            lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.writeFail"));
        }
    }

    private void zeroAllOutputsOnSelectedSlave() {
        Soem soem = currentSoem();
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
        refreshPdoBytesTable(lastBusSnapshot_);
    }

    private void rebuildNamedPdoTable(String slaveInfoJson) {
        List<SoemMonitorFormatter.PdoSignalEntry> parsed = SoemMonitorFormatter.parsePdoSignals(slaveInfoJson);
        List<NamedPdoRow> rows = new ArrayList<>(parsed.size());
        for (SoemMonitorFormatter.PdoSignalEntry sig : parsed) {
            rows.add(new NamedPdoRow(sig));
        }
        namedPdoRows_.setAll(rows);
        refreshNamedPdoValues(currentSoem(), lastBusSnapshot_);
    }

    private void refreshNamedPdoValues(Soem soem, SoemDiagnostics.SoemBusSnapshot bus) {
        if ((soem == null) || (bus == null) || !bus.running() || namedPdoRows_.isEmpty()) {
            return;
        }
        for (NamedPdoRow row : namedPdoRows_) {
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
        Soem soem = currentSoem();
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
            refreshNamedPdoValues(soem, lastBusSnapshot_);
            refreshPdoBytesTable(lastBusSnapshot_);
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
        if (ladders_ == null) {
            return;
        }
        String filter = (txtIoFilter_.getText() != null)
                ? txtIoFilter_.getText().trim().toLowerCase(Locale.ROOT)
                : "";
        for (LadderRegisterSoemIo reg : ladders_.getRegisterSoemIn()) {
            if (matchesIoFilter("IN", reg, filter)) {
                tableIo_.getItems().add(new RegisteredIoRow(
                        "IN", reg.address(), reg.slave(), reg.bitsOffset(), reg.bitsMask(),
                        formatLiveValue(reg.address())));
            }
        }
        for (LadderRegisterSoemIo reg : ladders_.getRegisterSoemOut()) {
            if (matchesIoFilter("OUT", reg, filter)) {
                tableIo_.getItems().add(new RegisteredIoRow(
                        "OUT", reg.address(), reg.slave(), reg.bitsOffset(), reg.bitsMask(),
                        formatLiveValue(reg.address())));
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

    private void updateControlButtons() {
        Soem soem = currentSoem();
        boolean loaded = (soem != null) && soem.isLoaded();
        boolean running = loaded && soem.isRunning();
        boolean busy = diagBusy_.get();
        boolean scanning = scanAllRunning_.get();

        txtLibraryPath_.setDisable(loaded || busy);
        btnBrowseLib_.setDisable(loaded || busy);
        btnLoadLib_.setDisable(loaded || busy);

        btnFindAdapters_.setDisable(!loaded || busy);
        btnCopyAdapters_.setDisable(currentAdapters_.isEmpty());
        btnProbeAdapter_.setDisable(!loaded || running || busy);
        btnScanAllAdapters_.setDisable(!loaded || running || currentAdapters_.isEmpty() || (busy && !scanning));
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

        SlaveRow selSlave = tableSlaves_.getSelectionModel().getSelectedItem();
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

        if (!running) {
            chkPdoAllowWrite_.setSelected(false);
            chkSdoAllowWrite_.setSelected(false);
            chkEscAllowWrite_.setSelected(false);
        }
        chkPdoAllowWrite_.setDisable(!running);
        btnLoadPdoMap_.setDisable(!running || busy);
        updatePdoWriteControls();

        btnSlaveInfo_.setDisable(!running || busy);
        chkIncludeSdo_.setDisable(!running || busy);
        btnDetailsCopy_.setDisable(currentSlaveInfo_ == null);

        boolean hasSdoSlave = running && !busy && (cmbSdoSlave_.getSelectionModel().getSelectedItem() != null);
        btnLoadOd_.setDisable(!hasSdoSlave);
        btnSdoRead_.setDisable(!hasSdoSlave);
        chkSdoAllowWrite_.setDisable(!running);
        updateSdoWriteControls();

        btnEscRead_.setDisable(!running || busy);
        btnEscResetAll_.setDisable(!running || busy);
        EscCounterRow selEsc = tableEscErrors_.getSelectionModel().getSelectedItem();
        btnEscResetSel_.setDisable(!running || busy || (selEsc == null));

        boolean hasEscSlave = running && !busy && (cmbEscRegSlave_.getSelectionModel().getSelectedItem() != null);
        btnEscRegRead_.setDisable(!hasEscSlave);
        chkEscAllowWrite_.setDisable(!running);
        updateEscWriteControls();

        btnPopError_.setDisable(!running || busy);
        btnCopyLog_.setDisable(eventLogRows_.isEmpty());
    }

    private void updatePdoWriteControls() {
        Soem soem = currentSoem();
        boolean running = (soem != null) && soem.isRunning();
        Integer slave = cmbPdoSlave_.getSelectionModel().getSelectedItem();
        boolean enabled = running && chkPdoAllowWrite_.isSelected() && (slave != null) && (slave >= 1);
        txtPdoBitOffset_.setDisable(!enabled);
        txtPdoBitMask_.setDisable(!enabled);
        txtPdoValue_.setDisable(!enabled);
        btnPdoWrite_.setDisable(!enabled);
        btnPdoClearOutputs_.setDisable(!enabled);
    }

    private void updateSdoWriteControls() {
        Soem soem = currentSoem();
        boolean running = (soem != null) && soem.isRunning();
        boolean busy = diagBusy_.get();
        Integer slave = cmbSdoSlave_.getSelectionModel().getSelectedItem();
        boolean enabled = running && !busy && chkSdoAllowWrite_.isSelected() && (slave != null) && (slave >= 1);
        txtSdoWriteVal_.setDisable(!enabled);
        btnSdoWrite_.setDisable(!enabled);
    }

    private void updateEscWriteControls() {
        Soem soem = currentSoem();
        boolean running = (soem != null) && soem.isRunning();
        boolean busy = diagBusy_.get();
        Integer slave = cmbEscRegSlave_.getSelectionModel().getSelectedItem();
        boolean enabled = running && !busy && chkEscAllowWrite_.isSelected() && (slave != null) && (slave >= 1);
        txtEscWriteHex_.setDisable(!enabled);
        btnEscRegWrite_.setDisable(!enabled);
    }

    // --- Cross-tab Navigation ---

    private void jumpToPdoMonitor(int slave, PdoDirection dir, Long bitOffset, Long bitMask) {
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
        tabPane_.getSelectionModel().select(tabIo_);
    }

    private void jumpToSdoTab(int slave, String indexHex, String subHex,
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
        tabPane_.getSelectionModel().select(tabSdo_);
    }

    private void jumpToEscRegisterTab(int slave) {
        if (cmbEscRegSlave_.getItems().contains(Integer.valueOf(slave))) {
            cmbEscRegSlave_.getSelectionModel().select(Integer.valueOf(slave));
        }
        tabPane_.getSelectionModel().select(tabQuality_);
        escSubTabs_.getSelectionModel().select(tabEscRegisters_);
    }

    private void openDetailNodeInSdo(TreeItem<DetailRow> selected) {
        if ((selected == null) || (selected.getValue() == null)) {
            return;
        }
        Matcher m = COE_OBJ_PATTERN.matcher(selected.getValue().item());
        if (!m.find()) {
            return;
        }
        String indexHex = "0x" + m.group(1).toUpperCase(Locale.ROOT);
        String subHex = (m.group(2) != null) ? String.valueOf(Integer.parseInt(m.group(2), 16)) : "0";

        int slaveIdx = 1;
        TreeItem<DetailRow> cur = selected;
        while (cur != null) {
            DetailRow dr = cur.getValue();
            if (dr != null) {
                Matcher sm = SLAVE_HEADER_PATTERN.matcher(dr.item());
                if (sm.find() && cur.getParent() == treeSlaveInfo_.getRoot()) {
                    slaveIdx = Integer.parseInt(sm.group(1));
                    break;
                }
            }
            cur = cur.getParent();
        }
        SoemMonitorFormatter.SdoDataType inferred = inferTypeFromText(selected.getValue().value());
        jumpToSdoTab(slaveIdx, indexHex, subHex, inferred,
                (inferred != null) ? inferred.defaultByteSize() : null);
    }

    private static SoemMonitorFormatter.SdoDataType inferTypeFromText(String valText) {
        if ((valText == null) || valText.isBlank()) {
            return null;
        }
        String upper = valText.toUpperCase(Locale.ROOT);
        if (upper.contains("UNSIGNED8") || upper.contains("BOOLEAN") || upper.contains("BIT")) {
            return SoemMonitorFormatter.SdoDataType.UINT8;
        }
        if (upper.contains("INTEGER8")) {
            return SoemMonitorFormatter.SdoDataType.INT8;
        }
        if (upper.contains("UNSIGNED16")) {
            return SoemMonitorFormatter.SdoDataType.UINT16;
        }
        if (upper.contains("INTEGER16")) {
            return SoemMonitorFormatter.SdoDataType.INT16;
        }
        if (upper.contains("UNSIGNED32")) {
            return SoemMonitorFormatter.SdoDataType.UINT32;
        }
        if (upper.contains("INTEGER32")) {
            return SoemMonitorFormatter.SdoDataType.INT32;
        }
        if (upper.contains("UNSIGNED64") || upper.contains("INTEGER64")) {
            return SoemMonitorFormatter.SdoDataType.UINT64;
        }
        if (upper.contains("REAL32")) {
            return SoemMonitorFormatter.SdoDataType.FLOAT32;
        }
        if (upper.contains("VISIBLE_STR")) {
            return SoemMonitorFormatter.SdoDataType.STRING;
        }
        return null;
    }

    // --- Actions ---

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
        File file = chooser.showOpenDialog(stage_);
        if (file != null) {
            txtLibraryPath_.setText(file.getAbsolutePath());
        }
    }

    private void loadLibrary() {
        Soem soem = currentSoem();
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
                    resolved.getFileName().toString(), safeString(soem.version()));
            reloadAdaptersAsync(false);
            refreshData();
        } else {
            setProbeBanner("soem.monitor.conn.loadFailed", "soem-banner-err", null, rawPath);
        }
    }

    private void reloadAdaptersAsync(boolean updateBanner) {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isLoaded()) {
            if (updateBanner) {
                setProbeBanner("soem.monitor.notLoaded", "soem-banner-err", null);
            }
            return;
        }
        if (!diagBusy_.compareAndSet(false, true)) {
            if (updateBanner) {
                setProbeBanner("soem.monitor.conn.busy", "soem-banner-warn", null);
            }
            return;
        }
        updateControlButtons();
        diagExecutor_.execute(() -> {
            String json;
            try {
                json = soem.find_adapters();
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                AdapterRow prevSel = tableAdapters_.getSelectionModel().getSelectedItem();
                String prevName = (prevSel != null) ? prevSel.rawName() : null;
                List<SoemMonitorFormatter.AdapterEntry> parsed = SoemMonitorFormatter.parseAdapters(json);
                if (parsed != null) {
                    currentAdapters_ = parsed;
                    tableAdapters_.getItems().clear();
                    for (SoemMonitorFormatter.AdapterEntry entry : parsed) {
                        AdapterRow row = new AdapterRow(entry);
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
                updateControlButtons();
            });
        });
    }

    private void probeSelectedAdapter() {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isLoaded()) {
            setProbeBanner("soem.monitor.notLoaded", "soem-banner-err", null);
            return;
        }
        if (soem.isRunning()) {
            setProbeBanner("soem.monitor.conn.running", "soem-banner-warn", null);
            return;
        }
        AdapterRow selected = tableAdapters_.getSelectionModel().getSelectedItem();
        if (selected == null) {
            setProbeBanner("soem.monitor.conn.noAdapterSelected", "soem-banner-warn", null);
            return;
        }
        if (!diagBusy_.compareAndSet(false, true)) {
            setProbeBanner("soem.monitor.conn.busy", "soem-banner-warn", null);
            return;
        }
        selected.setScanStatus(AdapterRow.STATUS_SCANNING, I18n.get("soem.monitor.conn.status.scanning"));
        updateControlButtons();
        String ifname = selected.rawName();
        diagExecutor_.execute(() -> {
            SoemDiagnostics.SoemAdapterProbeResult result;
            try {
                result = soem.probeAdapter(ifname);
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                applyProbeStatusToAdapterRow(selected, result);
                showDiscoveredSlaves(result);
                String style = ((result != null) && result.initOk() && (result.configInitResult() > 0))
                        ? "soem-banner-ok"
                        : "soem-banner-err";
                String msg = SoemMonitorFormatter.diagnoseProbeResultDetailed(result);
                setProbeBanner(null, style, msg);
                appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                        nowTimeText(),
                        "soem-banner-ok".equals(style) ? "OK" : "WARN",
                        "Probe",
                        SoemMonitorFormatter.diagnoseProbeResult(result)));
                updateControlButtons();
            });
        });
    }

    private void scanAllAdaptersAsync() {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isLoaded()) {
            setProbeBanner("soem.monitor.notLoaded", "soem-banner-err", null);
            return;
        }
        if (soem.isRunning()) {
            setProbeBanner("soem.monitor.conn.running", "soem-banner-warn", null);
            return;
        }
        List<AdapterRow> rows = new ArrayList<>(tableAdapters_.getItems());
        if (rows.isEmpty()) {
            return;
        }
        if (!diagBusy_.compareAndSet(false, true)) {
            setProbeBanner("soem.monitor.conn.busy", "soem-banner-warn", null);
            return;
        }
        scanAllCancel_.set(false);
        scanAllRunning_.set(true);
        for (AdapterRow r : rows) {
            r.setScanStatus(AdapterRow.STATUS_NONE, "-");
        }
        updateControlButtons();

        diagExecutor_.execute(() -> {
            AdapterRow firstFoundRow = null;
            SoemDiagnostics.SoemAdapterProbeResult firstFoundResult = null;
            SoemDiagnostics.SoemAdapterProbeResult lastResult = null;
            int total = rows.size();
            int checked = 0;

            try {
                for (int i = 0; i < total; i++) {
                    if (scanAllCancel_.get()) {
                        break;
                    }
                    AdapterRow row = rows.get(i);
                    final int idx = i + 1;
                    Platform.runLater(() -> {
                        row.setScanStatus(AdapterRow.STATUS_SCANNING, I18n.get("soem.monitor.conn.status.scanning"));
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
                scanAllRunning_.set(false);
                diagBusy_.set(false);
            }

            final AdapterRow bestRow = firstFoundRow;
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
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(nowTimeText(), "OK", "AutoScan", msg));
                } else {
                    showDiscoveredSlaves(finalLastRes);
                    String summary = I18n.get("soem.monitor.conn.scanAllNone", checkedCount);
                    if (finalLastRes != null) {
                        summary = summary + "\n" + SoemMonitorFormatter.diagnoseProbeResultDetailed(finalLastRes);
                    }
                    setProbeBanner(null, "soem-banner-warn", summary);
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            nowTimeText(), "WARN", "AutoScan", I18n.get("soem.monitor.conn.scanAllNone", checkedCount)));
                }
                updateControlButtons();
            });
        });
    }

    private static void applyProbeStatusToAdapterRow(
            AdapterRow row, SoemDiagnostics.SoemAdapterProbeResult result) {
        if (result == null) {
            row.setScanStatus(AdapterRow.STATUS_NONE, "-");
        } else if (!result.initOk()) {
            row.setScanStatus(AdapterRow.STATUS_OPEN_FAILED, I18n.get("soem.monitor.conn.status.openFailed"));
        } else if (result.configInitResult() > 0) {
            row.setScanStatus(AdapterRow.STATUS_FOUND,
                    I18n.get("soem.monitor.conn.status.found", result.discoveredSlaves().size()));
        } else {
            row.setScanStatus(AdapterRow.STATUS_NO_SLAVE, I18n.get("soem.monitor.conn.status.noSlave"));
        }
    }

    private void showDiscoveredSlaves(SoemDiagnostics.SoemAdapterProbeResult result) {
        tableDiscovered_.getItems().clear();
        if ((result != null) && !result.discoveredSlaves().isEmpty()) {
            for (SoemDiagnostics.SoemSlaveSnapshot sl : result.discoveredSlaves()) {
                tableDiscovered_.getItems().add(new DiscoveredSlaveRow(sl));
            }
        }
    }

    private void startMasterAsync() {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isLoaded()) {
            setProbeBanner("soem.monitor.notLoaded", "soem-banner-err", null);
            return;
        }
        AdapterRow selected = tableAdapters_.getSelectionModel().getSelectedItem();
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
        if (!diagBusy_.compareAndSet(false, true)) {
            setProbeBanner("soem.monitor.conn.busy", "soem-banner-warn", null);
            return;
        }
        updateControlButtons();
        String ifname = selected.rawName();
        SecondaryNicOption secOpt = cmbSecondaryNic_.getSelectionModel().getSelectedItem();
        String ifname2 = ((secOpt != null) && !secOpt.isNone() && !secOpt.rawName().equals(ifname))
                ? secOpt.rawName()
                : null;
        boolean overlapped = chkOverlapped_.isSelected();
        boolean packed = chkPacked_.isSelected();

        diagExecutor_.execute(() -> {
            boolean ok = false;
            List<String> errs = List.of();
            try {
                soem.init(ioSize);
                soem.setOverlappedMode(overlapped);
                soem.setPackedMode(packed);
                ok = Boolean.TRUE.equals(soem.start(ifname, ifname2, cycleUs * 1000L, monitorListener_));
                if (!ok) {
                    errs = soem.popAllErrors(8);
                }
            } finally {
                diagBusy_.set(false);
            }
            final boolean started = ok;
            final List<String> startErrs = errs;
            Platform.runLater(() -> {
                if (started) {
                    clearSessionDiagnostics();
                    setProbeBanner("soem.monitor.conn.startSuccess", "soem-banner-ok", null, ifname, cycleUs);
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            nowTimeText(), "OK", "Master",
                            I18n.get("soem.monitor.conn.startSuccess", ifname, cycleUs)));
                } else {
                    String msg = I18n.get("soem.monitor.conn.startFailed", ifname);
                    if (!startErrs.isEmpty()) {
                        msg = msg + "\n" + String.join("\n", startErrs);
                    }
                    setProbeBanner(null, "soem-banner-err", msg);
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            nowTimeText(), "ERROR", "Master",
                            I18n.get("soem.monitor.conn.startFailed", ifname)));
                    for (String err : startErrs) {
                        appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(nowTimeText(), "ERROR", "SOEM", err));
                    }
                }
                refreshData();
            });
        });
    }

    private void stopMasterAsync() {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isLoaded()) {
            return;
        }
        if (!diagBusy_.compareAndSet(false, true)) {
            setProbeBanner("soem.monitor.conn.busy", "soem-banner-warn", null);
            return;
        }
        updateControlButtons();
        diagExecutor_.execute(() -> {
            try {
                soem.close(monitorListener_);
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                setProbeBanner("soem.monitor.conn.stopSuccess", "soem-banner-warn", null);
                appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                        nowTimeText(), "INFO", "Master",
                        I18n.get("soem.monitor.conn.stopSuccess")));
                refreshData();
            });
        });
    }

    private void refreshSlaveStatesAsync() {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isRunning() || !diagBusy_.compareAndSet(false, true)) {
            return;
        }
        updateControlButtons();
        diagExecutor_.execute(() -> {
            try {
                soem.refreshSlaveStates();
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(this::refreshData);
        });
    }

    private void requestSelectedSlaveStateAsync(int targetState) {
        Soem soem = currentSoem();
        SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || (row == null) || !diagBusy_.compareAndSet(false, true)) {
            return;
        }
        int slave = row.slaveIndex();
        updateControlButtons();
        diagExecutor_.execute(() -> {
            Integer resultingState;
            try {
                resultingState = soem.requestSlaveState(slave, targetState);
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                if (resultingState != null) {
                    setSlaveActionStatus("soem.monitor.action.stateRequested",
                            slave, SoemMonitorFormatter.formatEcState(resultingState));
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            nowTimeText(), "INFO", "#" + slave,
                            I18n.get("soem.monitor.action.stateRequested", slave,
                                    SoemMonitorFormatter.formatEcState(resultingState))));
                } else {
                    setSlaveActionStatus("soem.monitor.action.stateFailed", slave);
                }
                refreshData();
            });
        });
    }

    private void reconfigSelectedSlaveAsync() {
        Soem soem = currentSoem();
        SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || (row == null) || (row.slaveIndex() < 1)
                || !diagBusy_.compareAndSet(false, true)) {
            return;
        }
        int slave = row.slaveIndex();
        updateControlButtons();
        diagExecutor_.execute(() -> {
            boolean ok;
            try {
                ok = soem.reconfigSlave(slave);
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                setSlaveActionStatus(ok ? "soem.monitor.action.reconfigOk" : "soem.monitor.action.reconfigFail", slave);
                appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                        nowTimeText(), ok ? "OK" : "ERROR", "#" + slave,
                        I18n.get(ok ? "soem.monitor.action.reconfigOk" : "soem.monitor.action.reconfigFail", slave)));
                refreshData();
            });
        });
    }

    private void recoverSelectedSlaveAsync() {
        Soem soem = currentSoem();
        SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || (row == null) || (row.slaveIndex() < 1)
                || !diagBusy_.compareAndSet(false, true)) {
            return;
        }
        int slave = row.slaveIndex();
        updateControlButtons();
        diagExecutor_.execute(() -> {
            boolean ok;
            try {
                ok = soem.recoverSlave(slave);
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                setSlaveActionStatus(ok ? "soem.monitor.action.recoverOk" : "soem.monitor.action.recoverFail", slave);
                appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                        nowTimeText(), ok ? "OK" : "ERROR", "#" + slave,
                        I18n.get(ok ? "soem.monitor.action.recoverOk" : "soem.monitor.action.recoverFail", slave)));
                refreshData();
            });
        });
    }

    private void enableCyclicMailboxAsync() {
        Soem soem = currentSoem();
        SlaveRow row = tableSlaves_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || (row == null) || (row.slaveIndex() < 1)
                || !diagBusy_.compareAndSet(false, true)) {
            return;
        }
        int slave = row.slaveIndex();
        updateControlButtons();
        diagExecutor_.execute(() -> {
            boolean ok;
            try {
                ok = Boolean.TRUE.equals(soem.enableCyclicMailbox(slave));
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                setSlaveActionStatus(ok ? "soem.monitor.action.cyclicMbxOk" : "soem.monitor.action.cyclicMbxFail", slave);
                appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                        nowTimeText(), ok ? "OK" : "WARN", "#" + slave,
                        I18n.get(ok ? "soem.monitor.action.cyclicMbxOk" : "soem.monitor.action.cyclicMbxFail", slave)));
                refreshData();
            });
        });
    }

    private void showDcSyncDialog(int slave) {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isRunning()) {
            return;
        }
        Stage dlg = new Stage(StageStyle.UTILITY);
        dlg.initOwner(stage_);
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
        LadderTheme.applyToScene(scene, theme_);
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
            if (!diagBusy_.compareAndSet(false, true)) {
                return;
            }
            updateControlButtons();
            diagExecutor_.execute(() -> {
                Boolean ok;
                try {
                    ok = (cyc1Ns > 0L)
                            ? soem.dcsync01(slave, act, cyc0Ns, cyc1Ns, shiftNs)
                            : soem.dcsync0(slave, act, cyc0Ns, shiftNs);
                } finally {
                    diagBusy_.set(false);
                }
                Platform.runLater(() -> {
                    boolean success = Boolean.TRUE.equals(ok);
                    setSlaveActionStatus(success ? "soem.monitor.dc.applied" : "soem.monitor.dc.failed", slave);
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                            nowTimeText(), success ? "OK" : "ERROR", "#" + slave,
                            I18n.get(success ? "soem.monitor.dc.applied" : "soem.monitor.dc.failed", slave)));
                    refreshData();
                });
            });
        });

        dlg.show();
    }

    private void writePdoTestOutput() {
        Soem soem = currentSoem();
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
            refreshPdoBytesTable(lastBusSnapshot_);
            refreshNamedPdoValues(soem, lastBusSnapshot_);
        } else {
            lblPdoWriteStatus_.setText(I18n.get("soem.monitor.pdo.writeFail"));
        }
    }

    private void inspectSlaveInfoAsync(boolean includeSdo) {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isRunning() || !diagBusy_.compareAndSet(false, true)) {
            return;
        }
        updateControlButtons();
        diagExecutor_.execute(() -> {
            String json;
            try {
                json = soem.slaveinfo(includeSdo, true);
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                SoemMonitorFormatter.SlaveInfoSummary summary = SoemMonitorFormatter.parseSlaveInfo(json);
                if (summary != null) {
                    lastSlaveInfoJson_ = json;
                    currentSlaveInfo_ = summary;
                    rebuildDetailTreeView();
                    rebuildNamedPdoTable(json);
                    setDetailsStatus("soem.monitor.diag.slaveInfo.status",
                            summary.slaveCount(), summary.expectedWkc());
                } else {
                    setDetailsStatus("soem.monitor.diag.noOutput");
                }
                updateControlButtons();
            });
        });
    }

    private void rebuildDetailTreeView() {
        if (currentSlaveInfo_ == null) {
            treeSlaveInfo_.setRoot(null);
            return;
        }
        SoemMonitorFormatter.DetailNode displayRoot = SoemMonitorFormatter.filterDetailTree(
                currentSlaveInfo_.root(), txtDetailsFilter_.getText());
        TreeItem<DetailRow> rootItem = buildTreeItem(displayRoot);
        rootItem.setExpanded(true);
        treeSlaveInfo_.setRoot(rootItem);
    }

    private void loadObjectDictionaryAsync() {
        Soem soem = currentSoem();
        Integer slave = cmbSdoSlave_.getSelectionModel().getSelectedItem();
        if ((soem == null) || !soem.isRunning() || (slave == null) || (slave < 1)
                || !diagBusy_.compareAndSet(false, true)) {
            return;
        }
        updateControlButtons();
        diagExecutor_.execute(() -> {
            List<SoemDiagnostics.SoemOdEntry> entries;
            try {
                entries = soem.readSlaveObjectDictionary(slave);
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                List<OdRow> rows = new ArrayList<>(entries.size());
                for (SoemDiagnostics.SoemOdEntry e : entries) {
                    rows.add(new OdRow(e));
                }
                odRows_.setAll(rows);
                lblOdStatus_.setText(I18n.get("soem.monitor.od.loaded", rows.size(), slave));
                updateControlButtons();
            });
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
        Soem soem = currentSoem();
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
        if (!diagBusy_.compareAndSet(false, true)) {
            return;
        }
        boolean ca = chkSdoCa_.isSelected();
        updateControlButtons();
        diagExecutor_.execute(() -> {
            Byte[] raw;
            List<String> errs = List.of();
            try {
                raw = soem.sdoRead(slave, index, sub, ca, byteSize);
                if (raw == null) {
                    errs = soem.popAllErrors(4);
                }
            } finally {
                diagBusy_.set(false);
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
                    addSdoHistory(new SdoHistoryRow(
                            slave, idxHex, subHex, type, nowTimeText(), "READ", target, decoded, false));
                } else {
                    String fail = I18n.get("soem.monitor.sdo.readFail");
                    if (!sdoErrs.isEmpty()) {
                        fail = fail + "\n" + String.join("\n", sdoErrs);
                        for (String err : sdoErrs) {
                            appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                                    nowTimeText(), "ERROR", "#" + slave, err));
                        }
                    }
                    txtSdoResult_.setText(fail);
                    addSdoHistory(new SdoHistoryRow(
                            slave, idxHex, subHex, type, nowTimeText(), "READ", target, fail.replace('\n', ' '), true));
                }
                updateControlButtons();
            });
        });
    }

    private void writeSdoAsync() {
        Soem soem = currentSoem();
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
        if (!diagBusy_.compareAndSet(false, true)) {
            return;
        }
        boolean ca = chkSdoCa_.isSelected();
        String rawInputText = txtSdoWriteVal_.getText();
        updateControlButtons();
        diagExecutor_.execute(() -> {
            Integer wkc;
            List<String> errs = List.of();
            try {
                wkc = soem.sdoWrite(slave, index, sub, ca, payload);
                if ((wkc == null) || (wkc <= 0)) {
                    errs = soem.popAllErrors(4);
                }
            } finally {
                diagBusy_.set(false);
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
                    addSdoHistory(new SdoHistoryRow(
                            slave, idxHex, subHex, type, nowTimeText(), "WRITE", target, msg, false));
                } else {
                    String msg = I18n.get("soem.monitor.sdo.writeFail", (wkc != null) ? wkc : 0);
                    if (!sdoErrs.isEmpty()) {
                        msg = msg + "\n" + String.join("\n", sdoErrs);
                        for (String err : sdoErrs) {
                            appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                                    nowTimeText(), "ERROR", "#" + slave, err));
                        }
                    }
                    txtSdoResult_.setText(msg);
                    addSdoHistory(new SdoHistoryRow(
                            slave, idxHex, subHex, type, nowTimeText(), "WRITE", target, msg.replace('\n', ' '), true));
                }
                updateControlButtons();
            });
        });
    }

    private void addSdoHistory(SdoHistoryRow row) {
        ObservableList<SdoHistoryRow> items = tableSdoHistory_.getItems();
        items.add(0, row);
        while (items.size() > MAX_SDO_HISTORY) {
            items.remove(items.size() - 1);
        }
    }

    private void readEscCountersAsync(boolean silentBackground) {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isRunning() || !diagBusy_.compareAndSet(false, true)) {
            return;
        }
        if (!silentBackground) {
            updateControlButtons();
        }
        diagExecutor_.execute(() -> {
            List<SoemDiagnostics.SoemEscErrorCounters> counters;
            try {
                counters = soem.readAllEscErrorCounters();
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                applyEscCounterUpdate(counters);
                updateControlButtons();
            });
        });
    }

    private void applyEscCounterUpdate(List<SoemDiagnostics.SoemEscErrorCounters> counters) {
        EscCounterRow prevSel = tableEscErrors_.getSelectionModel().getSelectedItem();
        Integer prevSlave = (prevSel != null) ? prevSel.slaveIndex() : null;
        lastEscCounters_ = counters;
        escErrorsBySlave_.clear();
        tableEscErrors_.getItems().clear();
        for (SoemDiagnostics.SoemEscErrorCounters c : counters) {
            SoemDiagnostics.SoemEscErrorCounters prev = prevEscCountersBySlave_.put(c.slave(), c);
            if (c.readOk()) {
                escErrorsBySlave_.put(c.slave(), c.totalErrors());
            }
            EscCounterRow row = new EscCounterRow(c, prev);
            tableEscErrors_.getItems().add(row);
            if ((prevSlave != null) && (prevSlave == c.slave())) {
                tableEscErrors_.getSelectionModel().select(row);
            }
        }
        refreshEscSummary();
        topologyCanvas_.update(lastBusSnapshot_, escErrorsBySlave_, selectedSlaveIndexInTable());
    }

    private void resetEscCountersAsync(int slave) {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isRunning() || !diagBusy_.compareAndSet(false, true)) {
            return;
        }
        updateControlButtons();
        diagExecutor_.execute(() -> {
            boolean ok;
            List<SoemDiagnostics.SoemEscErrorCounters> counters = List.of();
            try {
                ok = soem.resetEscErrorCounters(slave);
                if (ok) {
                    counters = soem.readAllEscErrorCounters();
                }
            } finally {
                diagBusy_.set(false);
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
                            nowTimeText(), "INFO", (slave == 0) ? "All" : ("#" + slave),
                            I18n.get("soem.monitor.esc.resetOk")));
                } else {
                    lblEscSummary_.setText(I18n.get("soem.monitor.esc.resetFail"));
                }
                updateControlButtons();
            });
        });
    }

    private void refreshEscSummary() {
        if (lastEscCounters_.isEmpty()) {
            lblEscSummary_.setText("");
            return;
        }
        long total = 0;
        for (SoemDiagnostics.SoemEscErrorCounters c : lastEscCounters_) {
            total += c.totalErrors();
        }
        if (total == 0) {
            lblEscSummary_.setText(I18n.get("soem.monitor.esc.summaryOk", lastEscCounters_.size()));
        } else {
            lblEscSummary_.setText(I18n.get("soem.monitor.esc.summaryErr", total, lastEscCounters_.size()));
        }
    }

    private void readEscRegisterAsync() {
        Soem soem = currentSoem();
        Integer slave = cmbEscRegSlave_.getSelectionModel().getSelectedItem();
        Integer addr = SoemMonitorFormatter.parseHexOrDecInt(txtEscRegAddr_.getText());
        Integer len = SoemMonitorFormatter.parseHexOrDecInt(txtEscRegLen_.getText());
        if ((soem == null) || !soem.isRunning() || (slave == null) || (slave < 1)
                || (addr == null) || (addr < 0) || (addr > 0xFFFF)
                || (len == null) || (len < 1) || (len > 64)) {
            lblEscRegStatus_.setText(I18n.get("soem.monitor.esc.regInvalidInput"));
            return;
        }
        if (!diagBusy_.compareAndSet(false, true)) {
            return;
        }
        updateControlButtons();
        diagExecutor_.execute(() -> {
            SoemDiagnostics.SoemEscRegisterSnapshot snap;
            try {
                snap = soem.readEscRegister(slave, addr, len);
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                String addrHex = String.format(Locale.ROOT, "%04X", addr);
                if ((snap != null) && snap.readOk()) {
                    lblEscRegStatus_.setText(I18n.get("soem.monitor.esc.regReadOk", addrHex, slave, snap.wkc()));
                    txtEscRegResult_.setText(SoemMonitorFormatter.decodeEscRegisterSummary(addr, snap.data()));
                } else {
                    lblEscRegStatus_.setText(I18n.get("soem.monitor.esc.regReadFail", addrHex, slave));
                    txtEscRegResult_.setText("");
                }
                updateControlButtons();
            });
        });
    }

    private void writeEscRegisterAsync() {
        Soem soem = currentSoem();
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
        if (!diagBusy_.compareAndSet(false, true)) {
            return;
        }
        updateControlButtons();
        diagExecutor_.execute(() -> {
            Integer wkc;
            try {
                wkc = soem.writeEscRegister(slave, addr, payload);
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                String addrHex = String.format(Locale.ROOT, "%04X", addr);
                if ((wkc != null) && (wkc > 0)) {
                    String msg = I18n.get("soem.monitor.esc.regWriteOk", addrHex, slave, wkc);
                    lblEscRegStatus_.setText(msg);
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(nowTimeText(), "INFO", "#" + slave, msg));
                } else {
                    String msg = I18n.get("soem.monitor.esc.regWriteFail", addrHex, slave);
                    lblEscRegStatus_.setText(msg);
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(nowTimeText(), "ERROR", "#" + slave, msg));
                }
                updateControlButtons();
            });
        });
    }

    private void popSoemErrorsAsync(boolean silentBackground) {
        Soem soem = currentSoem();
        if ((soem == null) || !soem.isRunning() || !diagBusy_.compareAndSet(false, true)) {
            return;
        }
        if (!silentBackground) {
            updateControlButtons();
        }
        diagExecutor_.execute(() -> {
            List<String> popped;
            try {
                popped = soem.popAllErrors(32);
            } finally {
                diagBusy_.set(false);
            }
            Platform.runLater(() -> {
                if (popped.isEmpty()) {
                    if (!silentBackground) {
                        appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                                nowTimeText(), "INFO", "SOEM", I18n.get("soem.monitor.diag.noErrors")));
                    }
                } else {
                    for (String msg : popped) {
                        appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                                nowTimeText(), "ERROR", "SOEM", msg));
                    }
                }
                if (!silentBackground) {
                    refreshData();
                }
            });
        });
    }

    private void recordAutoEvent(String level, String slave, String messageKey) {
        recordAutoEventMessage(level, slave, I18n.get(messageKey));
    }

    private void recordAutoEventMessage(String level, String slave, String message) {
        final String ts = nowTimeText();
        try {
            Platform.runLater(() -> {
                if (chkAutoLogEvents_.isSelected()) {
                    appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(ts, level, slave, message));
                }
            });
        } catch (IllegalStateException ignored) {
        }
    }

    private void appendLogEvent(SoemMonitorFormatter.DiagnosticEvent ev) {
        if (!eventLogRows_.isEmpty() && eventLogRows_.get(0).matchesBase(ev)) {
            eventLogRows_.get(0).incrementRepeat(ev.timestamp());
            return;
        }
        eventLogRows_.add(0, new EventLogRow(ev));
        while (eventLogRows_.size() > MAX_LOG_ENTRIES) {
            eventLogRows_.remove(eventLogRows_.size() - 1);
        }
        btnCopyLog_.setDisable(eventLogRows_.isEmpty());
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
        ObservableList<EventLogRow> rows = tableLog_.getItems();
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
        copyToClipboard(sb.toString());
    }

    private void exportDiagnosticReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.get("soem.monitor.exportTitle"));
        FileChooser.ExtensionFilter txtFilter = new FileChooser.ExtensionFilter(
                I18n.get("soem.monitor.exportFilterTxt"), "*.txt");
        FileChooser.ExtensionFilter jsonFilter = new FileChooser.ExtensionFilter(
                I18n.get("soem.monitor.exportFilterJson"), "*.json");
        chooser.getExtensionFilters().addAll(txtFilter, jsonFilter);
        chooser.setInitialFileName("soem_diagnostic_report_" + FILE_TIME_FORMAT.format(LocalDateTime.now()) + ".txt");
        Path appDir = PathResolver.applicationDirectory(SoemMonitorDialog.class);
        if (Files.isDirectory(appDir)) {
            chooser.setInitialDirectory(appDir.toFile());
        }
        File target = chooser.showSaveDialog(stage_);
        if (target == null) {
            return;
        }
        Soem soem = currentSoem();
        SoemDiagnostics.SoemBusSnapshot bus = (soem != null) ? soem.busSnapshot() : lastBusSnapshot_;
        List<SoemMonitorFormatter.DiagnosticEvent> events = new ArrayList<>(eventLogRows_.size());
        for (EventLogRow r : eventLogRows_) {
            events.add(r.event());
        }
        boolean writeJson = target.getName().toLowerCase(Locale.ROOT).endsWith(".json")
                || (chooser.getSelectedExtensionFilter() == jsonFilter
                        && !target.getName().toLowerCase(Locale.ROOT).endsWith(".txt"));
        String report = writeJson
                ? SoemMonitorFormatter.buildDiagnosticReportJson(
                        bus, lastRunningBusSnapshot_, lastRunningSnapshotTime_,
                        currentAdapters_, lastEscCounters_, lastSlaveInfoJson_, events, wkcDrops_, lastRxFps_)
                : SoemMonitorFormatter.buildDiagnosticReport(
                        bus, lastRunningBusSnapshot_, lastRunningSnapshotTime_,
                        currentAdapters_, lastEscCounters_, lastSlaveInfoJson_, events);
        try {
            Files.writeString(target.toPath(), report, StandardCharsets.UTF_8);
            appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                    nowTimeText(), "OK", "Report",
                    I18n.get("soem.monitor.exportSuccess", target.getAbsolutePath())));
        } catch (IOException ex) {
            Console.writeStackTrace(SoemMonitorDialog.class.getName(), ex);
            appendLogEvent(new SoemMonitorFormatter.DiagnosticEvent(
                    nowTimeText(), "ERROR", "Report",
                    I18n.get("soem.monitor.exportFailed", ex.getMessage())));
        }
    }

    private void resetLiveStats() {
        wkcDrops_ = 0L;
        prevWkcDropped_ = false;
        lastRxFrames_ = (lastBusSnapshot_ != null) ? lastBusSnapshot_.rxFrameCount() : -1L;
        lastRxSampleNanos_ = System.nanoTime();
        lastRxFps_ = 0.0;
        prevEscCountersBySlave_.clear();
        trendChart_.clear();
        refreshData();
    }

    private void clearSessionDiagnostics() {
        lastRunningBusSnapshot_ = null;
        lastRunningSnapshotTime_ = null;
        lastSlaveInfoJson_ = null;
        currentSlaveInfo_ = null;
        treeSlaveInfo_.setRoot(null);
        setDetailsStatus(null);
        namedPdoRows_.clear();
        odRows_.clear();
        lblOdStatus_.setText("");
        lastEscCounters_ = List.of();
        prevEscCountersBySlave_.clear();
        escErrorsBySlave_.clear();
        tableEscErrors_.getItems().clear();
        refreshEscSummary();
        prevPdoBytes_ = null;
        prevPdoSlave_ = -1;
        prevPdoDir_ = null;
        lastTopologySignature_ = "";
        wkcDrops_ = 0L;
        prevWkcDropped_ = false;
        lastRxFrames_ = -1L;
        lastRxSampleNanos_ = 0L;
        lastRxFps_ = 0.0;
        lastEscPollNanos_ = 0L;
        lastErrorDrainNanos_ = 0L;
        setSlaveActionStatus(null);
        trendChart_.clear();
    }

    private static TreeItem<DetailRow> buildTreeItem(SoemMonitorFormatter.DetailNode node) {
        TreeItem<DetailRow> item = new TreeItem<>(new DetailRow(node));
        item.setExpanded(node.expanded());
        for (SoemMonitorFormatter.DetailNode child : node.children()) {
            item.getChildren().add(buildTreeItem(child));
        }
        return item;
    }

    private static void setTreeExpanded(TreeItem<DetailRow> root, boolean expanded, boolean isRoot) {
        if (root == null) {
            return;
        }
        if (!isRoot) {
            root.setExpanded(expanded);
        }
        for (TreeItem<DetailRow> child : root.getChildren()) {
            setTreeExpanded(child, expanded, false);
        }
    }

    private void setProbeBanner(String key, String styleClass, String rawText, Object... args) {
        probeBannerKey_ = key;
        probeBannerRaw_ = rawText;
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

    private void setDetailsStatus(String key, Object... args) {
        detailsStatusKey_ = key;
        detailsStatusArgs_ = args;
        if ((key == null) || key.isBlank()) {
            lblDetailsStatus_.setText("");
            lblDetailsStatus_.setVisible(false);
            lblDetailsStatus_.setManaged(false);
            return;
        }
        lblDetailsStatus_.setText(I18n.get(key, args));
        lblDetailsStatus_.setVisible(true);
        lblDetailsStatus_.setManaged(true);
    }

    private void setSlaveActionStatus(String key, Object... args) {
        slaveActionKey_ = key;
        slaveActionArgs_ = args;
        lblSlaveActionStatus_.setText((key != null) ? I18n.get(key, args) : "");
    }

    private static void setVisibleAndManaged(Node node, boolean active) {
        node.setVisible(active);
        node.setManaged(active);
    }

    private static void copyToClipboard(String text) {
        if (text == null) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    private static String nowTimeText() {
        return TIME_FORMAT.format(LocalTime.now());
    }

    static String formatEcState(int state) {
        return SoemMonitorFormatter.formatEcState(state);
    }

    private static String safeString(String s) {
        return (s == null) ? "" : s;
    }
}
