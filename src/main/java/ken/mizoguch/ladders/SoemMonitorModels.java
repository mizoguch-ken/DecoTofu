package ken.mizoguch.ladders;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.Node;
import javafx.scene.control.TableCell;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.SoemDiagnostics;

/**
 * Shared immutable constants, UI table row models, and cell helpers for {@link SoemMonitorDialog}.
 */
final class SoemMonitorModels {

    static final int MAX_LOG_ENTRIES = 500;
    static final int MAX_SDO_HISTORY = 100;
    static final long AUTO_ESC_POLL_INTERVAL_NS = 2_000_000_000L;
    static final long AUTO_ERROR_DRAIN_INTERVAL_NS = 1_000_000_000L;
    static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    static final DateTimeFormatter FILE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    static final DateTimeFormatter REPORT_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    static final Pattern SLAVE_HEADER_PATTERN = Pattern.compile("#(\\d+)");
    static final Pattern COE_OBJ_PATTERN = Pattern.compile("0x([0-9A-Fa-f]{4})(?::([0-9A-Fa-f]{2}))?");

    static final List<SdoPreset> SDO_PRESETS = List.of(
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

    static final List<RefreshIntervalOption> REFRESH_INTERVALS = List.of(
            new RefreshIntervalOption(250L, "250 ms"),
            new RefreshIntervalOption(500L, "500 ms"),
            new RefreshIntervalOption(1000L, "1 s"),
            new RefreshIntervalOption(2000L, "2 s"));

    private SoemMonitorModels() {
    }

    enum PdoDirection {
        INPUTS,
        OUTPUTS;

        @Override
        public String toString() {
            return (this == INPUTS)
                    ? I18n.get("soem.monitor.pdo.inputs")
                    : I18n.get("soem.monitor.pdo.outputs");
        }
    }

    record SdoPreset(String label, String index, String subIndex,
            SoemMonitorFormatter.SdoDataType type, int bytes) {
        @Override
        public String toString() {
            return label;
        }
    }

    record RefreshIntervalOption(long millis, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    record SecondaryNicOption(String rawName, String description, int index, boolean isNone) {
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
        final StringProperty index_;
        final StringProperty name_;
        final StringProperty state_;
        final StringProperty lost_;
        final StringProperty addr_;
        final StringProperty alStatus_;
        final StringProperty ioBits_;
        final StringProperty dcDelay_;
        final StringProperty ports_;
        final StringProperty parent_;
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
        final StringProperty direction_;
        final StringProperty address_;
        final StringProperty slave_;
        final StringProperty bitOffset_;
        final StringProperty bitMask_;
        final StringProperty liveValue_;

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

        final StringProperty index_;
        final StringProperty description_;
        final StringProperty name_;
        final StringProperty scanStatus_;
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

        final StringProperty index_;
        final StringProperty name_;
        final StringProperty addr_;
        final StringProperty vendorProduct_;
        final StringProperty ioBits_;
        final StringProperty dc_;
        final StringProperty ports_;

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

        final StringProperty item_;
        final StringProperty value_;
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
        final StringProperty offset_;
        final StringProperty bitRange_;
        final StringProperty hex_;
        final StringProperty unsignedVal_;
        final StringProperty signedVal_;
        final StringProperty binary_;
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
        final StringProperty dir_;
        final StringProperty pdo_;
        final StringProperty object_;
        final StringProperty name_;
        final StringProperty type_;
        final StringProperty bits_;
        final StringProperty liveValue_;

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
        final StringProperty indexSub_;
        final StringProperty name_;
        final StringProperty type_;
        final StringProperty bits_;
        final StringProperty access_;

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

        final int slave_;
        final String indexHex_;
        final String subHex_;
        final SoemMonitorFormatter.SdoDataType sdoType_;
        final StringProperty time_;
        final StringProperty op_;
        final StringProperty target_;
        final StringProperty type_;
        final StringProperty result_;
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
        final StringProperty slave_;
        final StringProperty addr_;
        final StringProperty p0_;
        final StringProperty p1_;
        final StringProperty p2_;
        final StringProperty p3_;
        final StringProperty fwd_;
        final StringProperty pue_;
        final StringProperty pdi_;
        final StringProperty lostLink_;
        final StringProperty total_;
        final int p0Err_, p1Err_, p2Err_, p3Err_, fwdErr_, pueErr_, pdiErr_, lostLinkErr_, totalErr_;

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
        final StringProperty time_;
        final StringProperty level_;
        final StringProperty slave_;
        final StringProperty message_;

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

    static <T> TableCell<T, String> createMonoTableCell() {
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

    static void setVisibleAndManaged(Node node, boolean active) {
        node.setVisible(active);
        node.setManaged(active);
    }

    static void copyToClipboard(String text) {
        if (text == null) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    static String nowTimeText() {
        return TIME_FORMAT.format(LocalTime.now());
    }

    static String safeString(String s) {
        return (s == null) ? "" : s;
    }
}
