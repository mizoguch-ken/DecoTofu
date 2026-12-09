package ken.mizoguch.ladders;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.SoemDiagnostics;
import ken.mizoguch.soem.SoemEtherCATMain;
import ken.mizoguch.soem.SoemEtherCATType;

/**
 * Parses SOEM JSON diagnostic payloads ({@code find_adapters}, {@code slaveinfo})
 * and formats SOEM state/port/protocol values into structured UI models and readable text.
 */
final class SoemMonitorFormatter {

    enum SdoDataType {
        UINT8(1, true),
        INT8(1, true),
        UINT16(2, true),
        INT16(2, true),
        UINT32(4, true),
        INT32(4, true),
        UINT64(8, true),
        FLOAT32(4, true),
        STRING(64, false),
        RAW_HEX(16, false);

        private final int defaultByteSize_;
        private final boolean fixedSize_;

        SdoDataType(int defaultByteSize, boolean fixedSize) {
            defaultByteSize_ = defaultByteSize;
            fixedSize_ = fixedSize;
        }

        int defaultByteSize() {
            return defaultByteSize_;
        }

        boolean fixedSize() {
            return fixedSize_;
        }
    }

    record AdapterEntry(int index, String description, String name) {
    }

    /**
     * Hierarchical display row for slave details.
     * {@code styleClass} may hold space-separated CSS classes applied by the UI.
     */
    record DetailNode(String item, String value, String styleClass, boolean expanded, List<DetailNode> children) {
    }

    record SlaveInfoSummary(int slaveCount, int expectedWkc, DetailNode root) {
    }

    record ProcessByteRow(
            int offset,
            String bitRange,
            String hex,
            int unsignedVal,
            int signedVal,
            String binary,
            boolean changed) {
    }

    record DiagnosticEvent(String timestamp, String level, String slave, String message) {
    }

    record PdoSignalEntry(
            int slaveIndex,
            String direction,
            int syncManager,
            int pdoIndex,
            String pdoName,
            int absOffset,
            int absBit,
            int relBitOffset,
            int bitLength,
            int objectIndex,
            int objectSubIndex,
            String dataType,
            String name) {
    }

    record PdoMultiTypeView(
            int offset,
            String hexBytes,
            String uint8,
            String int8,
            String uint16,
            String int16,
            String uint32,
            String int32,
            String float32) {
    }

    enum EscRegisterPreset {
        ESC_INFO(SoemEtherCATType.ECT_REG_TYPE, 16, "0x0000  ESC Info (16 B)"),
        DL_STATUS(SoemEtherCATType.ECT_REG_DLSTAT, 2, "0x0110  ESC DL Status (2 B)"),
        AL_STATUS(SoemEtherCATType.ECT_REG_ALCTL, 22, "0x0120  AL Control / Status (22 B)"),
        ERROR_COUNTERS(SoemEtherCATType.ECT_REG_RXERR, 20, "0x0300  Error Counters (20 B)"),
        WD_STATUS(0x0440, 4, "0x0440  Watchdog Status & Counters (4 B)"),
        DC_TIMING(SoemEtherCATType.ECT_REG_DCSYSTIME, 36, "0x0910  DC System Time / Offset / Diff (36 B)"),
        DC_SYNC(SoemEtherCATType.ECT_REG_DCCUC, 40, "0x0980  DC Sync0 / Sync1 Activation (40 B)");

        private final int address_;
        private final int length_;
        private final String label_;

        EscRegisterPreset(int address, int length, String label) {
            address_ = address;
            length_ = length;
            label_ = label;
        }

        int address() {
            return address_;
        }

        int length() {
            return length_;
        }

        String label() {
            return label_;
        }

        @Override
        public String toString() {
            return label_;
        }
    }

    private static final String STYLE_SECTION = "soem-section";
    private static final String STYLE_MONO = "soem-mono";
    private static final String STYLE_OP = "soem-state-op";
    private static final String STYLE_WARN = "soem-state-warn";
    private static final String STYLE_ERR = "soem-state-err";

    private SoemMonitorFormatter() {
    }

    static List<AdapterEntry> parseAdapters(String json) {
        JsonObject root = parseJsonObject(json);
        if (root == null) {
            return null;
        }
        List<AdapterEntry> result = new ArrayList<>(root.size());
        int index = 0;
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            String desc = (entry.getKey() != null) ? entry.getKey() : "";
            String name = asString(entry.getValue(), "");
            result.add(new AdapterEntry(index++, desc, name));
        }
        return List.copyOf(result);
    }

    static SlaveInfoSummary parseSlaveInfo(String json) {
        JsonObject root = parseJsonObject(json);
        if (root == null) {
            return null;
        }
        int slaveCount = asInt(root.get("SlaveCount"), 0);
        int expectedWkc = asInt(root.get("ExpectedWKC"), 0);
        String interfaceName = asString(root.get("InterfaceName"), null);
        String rootError = asString(root.get("EcatError"), null);

        List<DetailNode> rootChildren = new ArrayList<>();
        if ((interfaceName != null) && !interfaceName.isBlank()) {
            rootChildren.add(leaf(I18n.get("soem.monitor.detail.interface"), interfaceName, STYLE_MONO));
        }
        rootChildren.add(leaf(I18n.get("soem.monitor.detail.slaveCount"), String.valueOf(slaveCount), null));
        rootChildren.add(leaf(I18n.get("soem.monitor.detail.expectedWkc"), String.valueOf(expectedWkc), null));
        if ((rootError != null) && !rootError.isBlank()) {
            rootChildren.add(leaf(I18n.get("soem.monitor.detail.ecatError"), rootError, STYLE_ERR));
        }

        JsonArray slaves = asArray(root.get("Slavelist"));
        if (slaves != null) {
            for (int i = 0; i < slaves.size(); i++) {
                JsonObject slaveObj = asObject(slaves.get(i));
                if (slaveObj != null) {
                    rootChildren.add(buildSlaveNode(slaveObj, i + 1));
                }
            }
        }

        DetailNode rootNode = new DetailNode("Root", "", null, true, List.copyOf(rootChildren));
        return new SlaveInfoSummary(slaveCount, expectedWkc, rootNode);
    }

    private static DetailNode buildSlaveNode(JsonObject slaveObj, int fallbackIndex) {
        int index = asInt(slaveObj.get("Index"), fallbackIndex);
        String name = asString(slaveObj.get("Name"), "-");
        if (name.isBlank()) {
            name = "-";
        }
        int outBits = asInt(slaveObj.get("OutputBits"), 0);
        int inBits = asInt(slaveObj.get("InputBits"), 0);
        int state = asInt(slaveObj.get("State"), 0);

        List<DetailNode> slaveChildren = new ArrayList<>();
        slaveChildren.add(buildGeneralSection(slaveObj, state, outBits, inBits));

        DetailNode mailboxSection = buildMailboxSection(slaveObj);
        if (mailboxSection != null) {
            slaveChildren.add(mailboxSection);
        }

        DetailNode smSection = buildSmSection(asArray(slaveObj.get("SMlist")));
        if (smSection != null) {
            slaveChildren.add(smSection);
        }

        DetailNode fmmuSection = buildFmmuSection(slaveObj, asArray(slaveObj.get("FMMUlist")));
        if (fmmuSection != null) {
            slaveChildren.add(fmmuSection);
        }

        DetailNode rxPdoSection = buildPdoSection(
                "soem.monitor.detail.section.rxPdo",
                asArray(slaveObj.get("RxPDOlist")));
        if (rxPdoSection != null) {
            slaveChildren.add(rxPdoSection);
        }

        DetailNode txPdoSection = buildPdoSection(
                "soem.monitor.detail.section.txPdo",
                asArray(slaveObj.get("TxPDOlist")));
        if (txPdoSection != null) {
            slaveChildren.add(txPdoSection);
        }

        DetailNode sdoSection = buildSdoSection(asObject(slaveObj.get("SDO")));
        if (sdoSection != null) {
            slaveChildren.add(sdoSection);
        }

        String slaveError = asString(slaveObj.get("EcatError"), null);
        if ((slaveError != null) && !slaveError.isBlank()) {
            slaveChildren.add(leaf(I18n.get("soem.monitor.detail.ecatError"), slaveError, STYLE_ERR));
        }

        String headerTitle = I18n.get("soem.monitor.detail.slaveNode", index, name);
        String headerValue = formatEcState(state)
                + String.format(Locale.ROOT, " | OUT: %d bit / IN: %d bit", outBits, inBits);
        String stateStyle = stateStyleClass(state, false);
        return new DetailNode(headerTitle, headerValue, stateStyle, true, List.copyOf(slaveChildren));
    }

    private static DetailNode buildGeneralSection(JsonObject slaveObj, int state, int outBits, int inBits) {
        List<DetailNode> rows = new ArrayList<>();
        rows.add(leaf(
                I18n.get("soem.monitor.detail.state"),
                formatEcState(state) + String.format(Locale.ROOT, " (0x%02X)", state & 0xFF),
                stateStyleClass(state, false)));

        int alStatus = asInt(slaveObj.get("ALStatusCode"), 0);
        String alStr = asString(slaveObj.get("ALStatusCodeString"), "");
        String alDisplay = String.format(Locale.ROOT, "0x%04X", alStatus);
        if (!alStr.isBlank()) {
            alDisplay += " (" + alStr + ")";
        }
        rows.add(leaf(
                I18n.get("soem.monitor.detail.alStatus"),
                alDisplay,
                (alStatus != 0) ? (STYLE_ERR + " " + STYLE_MONO) : STYLE_MONO));

        if (slaveObj.has("ConfigAddress")) {
            int cfg = asInt(slaveObj.get("ConfigAddress"), 0);
            rows.add(leaf(
                    I18n.get("soem.monitor.detail.configAddr"),
                    String.format(Locale.ROOT, "0x%04X (%d)", cfg, cfg),
                    STYLE_MONO));
        }
        if (slaveObj.has("EEP_MAN")) {
            long man = asLong(slaveObj.get("EEP_MAN"), 0L);
            rows.add(leaf(
                    I18n.get("soem.monitor.detail.vendorId"),
                    String.format(Locale.ROOT, "0x%08X (%d)", man, man),
                    STYLE_MONO));
        }
        if (slaveObj.has("EEP_ID")) {
            long id = asLong(slaveObj.get("EEP_ID"), 0L);
            rows.add(leaf(
                    I18n.get("soem.monitor.detail.productId"),
                    String.format(Locale.ROOT, "0x%08X (%d)", id, id),
                    STYLE_MONO));
        }
        if (slaveObj.has("EEP_REV")) {
            long rev = asLong(slaveObj.get("EEP_REV"), 0L);
            rows.add(leaf(
                    I18n.get("soem.monitor.detail.revision"),
                    String.format(Locale.ROOT, "0x%08X (%d)", rev, rev),
                    STYLE_MONO));
        }

        rows.add(leaf(
                I18n.get("soem.monitor.detail.outputSize"),
                I18n.get("soem.monitor.detail.bitsBytes", outBits, bitsToBytes(outBits)),
                null));
        rows.add(leaf(
                I18n.get("soem.monitor.detail.inputSize"),
                I18n.get("soem.monitor.detail.bitsBytes", inBits, bitsToBytes(inBits)),
                null));

        int hasDc = asInt(slaveObj.get("HasDC"), 0);
        rows.add(leaf(
                I18n.get("soem.monitor.detail.dc"),
                (hasDc > 0) ? I18n.get("soem.monitor.yes") : I18n.get("soem.monitor.no"),
                null));

        if (slaveObj.has("PropagationDelay")) {
            int pdelay = asInt(slaveObj.get("PropagationDelay"), 0);
            rows.add(leaf(I18n.get("soem.monitor.detail.pdelay"), pdelay + " ns", STYLE_MONO));
        }
        if (slaveObj.has("ParentPort")) {
            int parentPort = asInt(slaveObj.get("ParentPort"), 0);
            rows.add(leaf(I18n.get("soem.monitor.detail.parentPort"), String.valueOf(parentPort), null));
        }
        if (slaveObj.has("ActivePorts")) {
            int activePorts = asInt(slaveObj.get("ActivePorts"), 0);
            rows.add(leaf(I18n.get("soem.monitor.detail.activePorts"), formatActivePorts(activePorts), STYLE_MONO));
        }
        if (slaveObj.has("EbusCurrent")) {
            int ebus = asInt(slaveObj.get("EbusCurrent"), 0);
            rows.add(leaf(I18n.get("soem.monitor.detail.ebusCurrent"), ebus + " mA", null));
        }
        if (slaveObj.has("BlockLRW")) {
            int blockLrw = asInt(slaveObj.get("BlockLRW"), 0);
            rows.add(leaf(
                    I18n.get("soem.monitor.detail.blockLrw"),
                    (blockLrw > 0) ? I18n.get("soem.monitor.yes") : I18n.get("soem.monitor.no"),
                    null));
        }

        return new DetailNode(
                I18n.get("soem.monitor.detail.section.general"),
                "",
                STYLE_SECTION,
                true,
                List.copyOf(rows));
    }

    private static DetailNode buildMailboxSection(JsonObject slaveObj) {
        int wrLen = asInt(slaveObj.get("MailboxWriteLength"), 0);
        int rdLen = asInt(slaveObj.get("MailboxReadLength"), 0);
        int proto = asInt(slaveObj.get("MailboxProtocols"), 0);
        boolean hasDetails = slaveObj.has("CoEDetails") || slaveObj.has("FoEDetails")
                || slaveObj.has("EoEDetails") || slaveObj.has("SoEDetails");
        if ((wrLen <= 0) && (rdLen <= 0) && (proto <= 0) && !hasDetails) {
            return null;
        }
        List<DetailNode> rows = new ArrayList<>();
        rows.add(leaf(I18n.get("soem.monitor.detail.mbxProtocols"), formatMailboxProtocols(proto), STYLE_MONO));
        rows.add(leaf(
                I18n.get("soem.monitor.detail.mbxSize"),
                wrLen + " B / " + rdLen + " B",
                STYLE_MONO));
        if (hasDetails) {
            int coe = asInt(slaveObj.get("CoEDetails"), 0);
            int foe = asInt(slaveObj.get("FoEDetails"), 0);
            int eoe = asInt(slaveObj.get("EoEDetails"), 0);
            int soe = asInt(slaveObj.get("SoEDetails"), 0);
            rows.add(leaf(
                    I18n.get("soem.monitor.detail.mbxDetails"),
                    String.format(Locale.ROOT, "CoE=0x%02X  FoE=0x%02X  EoE=0x%02X  SoE=0x%02X", coe, foe, eoe, soe),
                    STYLE_MONO));
        }
        return new DetailNode(
                I18n.get("soem.monitor.detail.section.mailbox"),
                formatMailboxProtocols(proto),
                STYLE_SECTION,
                false,
                List.copyOf(rows));
    }

    private static DetailNode buildSmSection(JsonArray smArray) {
        if ((smArray == null) || smArray.isEmpty()) {
            return null;
        }
        List<DetailNode> rows = new ArrayList<>();
        for (int i = 0; i < smArray.size(); i++) {
            JsonObject sm = asObject(smArray.get(i));
            if (sm == null) {
                continue;
            }
            int idx = asInt(sm.get("Index"), i);
            int addr = asInt(sm.get("StartAddress"), 0);
            int len = asInt(sm.get("SMLength"), 0);
            long flags = asLong(sm.get("SMFlags"), 0L);
            int type = asInt(sm.get("SMType"), 0);
            String val = String.format(
                    Locale.ROOT,
                    "Addr=0x%04X, Len=%d B, Flags=0x%08X, Type=%s",
                    addr, len, flags, formatSmType(type));
            rows.add(leaf("SM" + idx, val, STYLE_MONO));
        }
        if (rows.isEmpty()) {
            return null;
        }
        return new DetailNode(
                I18n.get("soem.monitor.detail.section.sm", rows.size()),
                "",
                STYLE_SECTION,
                false,
                List.copyOf(rows));
    }

    private static DetailNode buildFmmuSection(JsonObject slaveObj, JsonArray fmmuArray) {
        List<DetailNode> rows = new ArrayList<>();
        if (fmmuArray != null) {
            for (int i = 0; i < fmmuArray.size(); i++) {
                JsonObject fmmu = asObject(fmmuArray.get(i));
                if (fmmu == null) {
                    continue;
                }
                int idx = asInt(fmmu.get("Index"), i);
                long logStart = asLong(fmmu.get("LogStart"), 0L);
                int logLen = asInt(fmmu.get("LogLength"), 0);
                int logSb = asInt(fmmu.get("LogStartbit"), 0);
                int logEb = asInt(fmmu.get("LogEndbit"), 0);
                int physStart = asInt(fmmu.get("PhysStart"), 0);
                int physSb = asInt(fmmu.get("PhysStartBit"), 0);
                int type = asInt(fmmu.get("FMMUType"), 0);
                int active = asInt(fmmu.get("FMMUActive"), 0);
                String val = String.format(
                        Locale.ROOT,
                        "Log=0x%08X (%d B, bit %d..%d) -> Phys=0x%04X:%d, Type=%d, Active=%d",
                        logStart, logLen, logSb, logEb, physStart, physSb, type, active);
                rows.add(leaf("FMMU" + idx, val, STYLE_MONO));
            }
        }
        int f0 = asInt(slaveObj.get("FMMU0Func"), 0);
        int f1 = asInt(slaveObj.get("FMMU1Func"), 0);
        int f2 = asInt(slaveObj.get("FMMU2Func"), 0);
        int f3 = asInt(slaveObj.get("FMMU3Func"), 0);
        if (!rows.isEmpty() || (f0 != 0) || (f1 != 0) || (f2 != 0) || (f3 != 0)) {
            rows.add(leaf(
                    I18n.get("soem.monitor.detail.fmmuFunc"),
                    String.format(Locale.ROOT, "0:%d  1:%d  2:%d  3:%d", f0, f1, f2, f3),
                    STYLE_MONO));
        }
        if (rows.isEmpty()) {
            return null;
        }
        int count = (fmmuArray != null) ? fmmuArray.size() : 0;
        return new DetailNode(
                I18n.get("soem.monitor.detail.section.fmmu", count),
                "",
                STYLE_SECTION,
                false,
                List.copyOf(rows));
    }

    private static DetailNode buildPdoSection(String sectionKey, JsonArray pdoArray) {
        if ((pdoArray == null) || pdoArray.isEmpty()) {
            return null;
        }
        List<DetailNode> pdoNodes = new ArrayList<>();
        for (int i = 0; i < pdoArray.size(); i++) {
            JsonObject pdo = asObject(pdoArray.get(i));
            if (pdo == null) {
                continue;
            }
            boolean hasSyncM = pdo.has("SyncM");
            int idx = asInt(pdo.get("Index"), i);
            String pdoName = asString(pdo.get("Name"), null);

            String label;
            if (hasSyncM) {
                int syncM = asInt(pdo.get("SyncM"), 0);
                label = String.format(Locale.ROOT, "SM%d  0x%04X", syncM, idx);
                if ((pdoName != null) && !pdoName.isBlank()) {
                    label += "  " + pdoName;
                }
            } else {
                label = "SM" + idx;
                if ((pdoName != null) && !pdoName.isBlank()) {
                    label += "  " + pdoName;
                }
            }

            List<DetailNode> entryNodes = new ArrayList<>();
            JsonArray siiList = asArray(pdo.get("SIIlist"));
            if (siiList != null) {
                for (int j = 0; j < siiList.size(); j++) {
                    JsonObject entry = asObject(siiList.get(j));
                    if (entry != null) {
                        entryNodes.add(buildPdoEntryNode(entry));
                    }
                }
            }
            String countText = I18n.get("soem.monitor.detail.pdoEntries", entryNodes.size());
            pdoNodes.add(new DetailNode(label, countText, STYLE_MONO, true, List.copyOf(entryNodes)));
        }
        if (pdoNodes.isEmpty()) {
            return null;
        }
        return new DetailNode(
                I18n.get(sectionKey, pdoNodes.size()),
                "",
                STYLE_SECTION,
                true,
                List.copyOf(pdoNodes));
    }

    private static DetailNode buildPdoEntryNode(JsonObject entry) {
        int absOffset = asInt(entry.get("AbsOffset"), 0);
        int absBit = asInt(entry.get("AbsBit"), 0);
        int objIndex = asInt(entry.get("ObjectIndex"), 0);
        int objSub = asInt(entry.get("ObjectSubIndex"), 0);
        int bitLen = asInt(entry.get("BitLength"), 0);
        String dtype = asString(entry.get("ObjectDataType"), null);
        String name = asString(entry.get("Name"), null);

        String itemLabel = String.format(Locale.ROOT, "0x%04X:%02X", objIndex, objSub);
        if ((name != null) && !name.isBlank()) {
            itemLabel += "  " + name;
        } else if ((objIndex == 0) && (objSub == 0)) {
            itemLabel += "  (" + I18n.get("soem.monitor.detail.padding") + ")";
        }

        StringBuilder value = new StringBuilder();
        value.append(String.format(Locale.ROOT, "Offset %d.%d, %d bit", absOffset, absBit, bitLen));
        if ((dtype != null) && !dtype.isBlank()) {
            value.append(" (").append(dtype).append(')');
        }
        return leaf(itemLabel, value.toString(), STYLE_MONO);
    }

    private static DetailNode buildSdoSection(JsonObject sdoObj) {
        if (sdoObj == null) {
            return null;
        }
        List<DetailNode> odNodes = new ArrayList<>();
        String sdoError = asString(sdoObj.get("EcatError"), null);
        if ((sdoError != null) && !sdoError.isBlank()) {
            odNodes.add(leaf(I18n.get("soem.monitor.detail.ecatError"), sdoError, STYLE_ERR));
        }

        JsonArray odList = asArray(sdoObj.get("ODlist"));
        if (odList != null) {
            for (int i = 0; i < odList.size(); i++) {
                JsonObject od = asObject(odList.get(i));
                if (od == null) {
                    continue;
                }
                int idx = asInt(od.get("Index"), 0);
                String name = asString(od.get("Name"), "");
                String dtypeName = asString(od.get("DataTypeName"), "");
                int maxSub = asInt(od.get("MaxSub"), 0);

                String odItem = String.format(Locale.ROOT, "0x%04X", idx);
                if (!name.isBlank()) {
                    odItem += "  " + name;
                }
                String odValue = dtypeName.isBlank()
                        ? ("MaxSub=" + maxSub)
                        : (dtypeName + ", MaxSub=" + maxSub);

                List<DetailNode> oeNodes = new ArrayList<>();
                String odErr = asString(od.get("EcatError"), null);
                if ((odErr != null) && !odErr.isBlank()) {
                    oeNodes.add(leaf(I18n.get("soem.monitor.detail.ecatError"), odErr, STYLE_ERR));
                }
                JsonArray oeList = asArray(od.get("OElist"));
                if (oeList != null) {
                    for (int j = 0; j < oeList.size(); j++) {
                        JsonObject oe = asObject(oeList.get(j));
                        if (oe != null) {
                            oeNodes.add(buildSdoEntryNode(oe));
                        }
                    }
                }
                odNodes.add(new DetailNode(odItem, odValue, STYLE_MONO, false, List.copyOf(oeNodes)));
            }
        }

        int entries = asInt(sdoObj.get("ODlistEntries"), odNodes.size());
        return new DetailNode(
                I18n.get("soem.monitor.detail.section.sdo", entries),
                "",
                STYLE_SECTION,
                false,
                List.copyOf(odNodes));
    }

    private static DetailNode buildSdoEntryNode(JsonObject oe) {
        int sub = asInt(oe.get("Index"), 0);
        String name = asString(oe.get("Name"), "");
        String sdoVal = asString(oe.get("SDO"), "");
        String dtypeName = asString(oe.get("DataTypeName"), "");
        int bitLen = asInt(oe.get("BitLength"), 0);
        String accessType = asString(oe.get("AccessType"), "");

        String itemLabel = String.format(Locale.ROOT, "0x%02X", sub);
        if (!name.isBlank()) {
            itemLabel += "  " + name;
        }

        StringBuilder val = new StringBuilder();
        if (!sdoVal.isBlank()) {
            val.append(sdoVal);
        }
        StringBuilder meta = new StringBuilder();
        if (!dtypeName.isBlank()) {
            meta.append(dtypeName);
        }
        if (bitLen > 0) {
            if (meta.length() > 0) {
                meta.append(", ");
            }
            meta.append(bitLen).append(" bit");
        }
        if (!accessType.isBlank()) {
            if (meta.length() > 0) {
                meta.append(", ");
            }
            meta.append(accessType);
        }
        if (meta.length() > 0) {
            if (val.length() > 0) {
                val.append(' ');
            }
            val.append('[').append(meta).append(']');
        }
        return leaf(itemLabel, val.toString(), STYLE_MONO);
    }

    private static DetailNode leaf(String item, String value, String styleClass) {
        return new DetailNode(item, value, styleClass, false, List.of());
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

    static String stateStyleClass(int state, boolean isLost) {
        if (isLost || ((state & 0x10) != 0)) {
            return STYLE_ERR;
        }
        if ((state & 0x0F) == 0x08) {
            return STYLE_OP;
        }
        return STYLE_WARN;
    }

    static String formatActivePorts(int activePorts) {
        StringBuilder sb = new StringBuilder();
        for (int p = 0; p < 4; p++) {
            if (p > 0) {
                sb.append(' ');
            }
            sb.append('P').append(p).append(':').append(((activePorts & (1 << p)) != 0) ? "ON" : "OFF");
        }
        sb.append(String.format(Locale.ROOT, " (0x%02X)", activePorts & 0xFF));
        return sb.toString();
    }

    static String formatMailboxProtocols(int proto) {
        if (proto == 0) {
            return "- (0x0000)";
        }
        List<String> names = new ArrayList<>();
        if ((proto & SoemEtherCATMain.ECT_MBXPROT_AOE) != 0) {
            names.add("AoE");
        }
        if ((proto & SoemEtherCATMain.ECT_MBXPROT_EOE) != 0) {
            names.add("EoE");
        }
        if ((proto & SoemEtherCATMain.ECT_MBXPROT_COE) != 0) {
            names.add("CoE");
        }
        if ((proto & SoemEtherCATMain.ECT_MBXPROT_FOE) != 0) {
            names.add("FoE");
        }
        if ((proto & SoemEtherCATMain.ECT_MBXPROT_SOE) != 0) {
            names.add("SoE");
        }
        if ((proto & SoemEtherCATMain.ECT_MBXPROT_VOE) != 0) {
            names.add("VoE");
        }
        if (names.isEmpty()) {
            return String.format(Locale.ROOT, "0x%04X", proto);
        }
        return String.join(", ", names) + String.format(Locale.ROOT, " (0x%04X)", proto);
    }

    static String formatSmType(int smType) {
        return switch (smType) {
            case 0 -> "Unused (0)";
            case 1 -> "MbxWr (1)";
            case 2 -> "MbxRd (2)";
            case 3 -> "Outputs (3)";
            case 4 -> "Inputs (4)";
            default -> "Unknown (" + smType + ")";
        };
    }

    static String formatJsStringLiteral(String value) {
        if (value == null) {
            return "\"\"";
        }
        StringBuilder sb = new StringBuilder(value.length() + 8);
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\r' -> sb.append("\\r");
                case '\n' -> sb.append("\\n");
                case '\t' -> sb.append("\\t");
                default -> sb.append(ch);
            }
        }
        sb.append('"');
        return sb.toString();
    }

    static String formatAdaptersText(List<AdapterEntry> adapters) {
        if ((adapters == null) || adapters.isEmpty()) {
            return I18n.get("soem.monitor.diag.adapters.empty");
        }
        StringBuilder sb = new StringBuilder();
        for (AdapterEntry entry : adapters) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append('[').append(entry.index()).append("] ")
                    .append(entry.description())
                    .append(" -> ")
                    .append(entry.name());
        }
        return sb.toString();
    }

    static String formatDetailTreeText(DetailNode root) {
        if ((root == null) || root.children().isEmpty()) {
            return I18n.get("soem.monitor.diag.slaveInfo.empty");
        }
        StringBuilder sb = new StringBuilder();
        for (DetailNode child : root.children()) {
            appendDetailNodeText(sb, child, 0);
        }
        return sb.toString();
    }

    private static void appendDetailNodeText(StringBuilder sb, DetailNode node, int depth) {
        if (sb.length() > 0) {
            sb.append('\n');
        }
        for (int i = 0; i < depth; i++) {
            sb.append("  ");
        }
        sb.append(node.item());
        if ((node.value() != null) && !node.value().isEmpty()) {
            sb.append(": ").append(node.value());
        }
        for (DetailNode child : node.children()) {
            appendDetailNodeText(sb, child, depth + 1);
        }
    }

    static String formatErrorsText(List<String> errors) {
        if ((errors == null) || errors.isEmpty()) {
            return I18n.get("soem.monitor.diag.noErrors");
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < errors.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append('[').append(i + 1).append("] ").append(errors.get(i));
        }
        return sb.toString();
    }

    static String formatPortsVisual(int activePorts) {
        StringBuilder sb = new StringBuilder(20);
        for (int p = 0; p < 4; p++) {
            if (p > 0) {
                sb.append(' ');
            }
            sb.append('P').append(p).append(((activePorts & (1 << p)) != 0) ? '\u25CF' : '\u25CB');
        }
        return sb.toString();
    }

    static String formatCycleTime(long cycleTimeNs) {
        if (cycleTimeNs <= 0L) {
            return "-";
        }
        if (cycleTimeNs < 1_000L) {
            return cycleTimeNs + " ns";
        }
        if (cycleTimeNs < 1_000_000L) {
            return String.format(Locale.ROOT, "%.1f us", cycleTimeNs / 1_000.0);
        }
        return String.format(Locale.ROOT, "%.2f ms", cycleTimeNs / 1_000_000.0);
    }

    static String formatWkc(int wkc) {
        return switch (wkc) {
            case SoemEtherCATType.EC_NOFRAME -> "-1 (EC_NOFRAME)";
            case SoemEtherCATType.EC_OTHERFRAME -> "-2 (EC_OTHERFRAME)";
            case SoemEtherCATType.EC_ERROR -> "-3 (EC_ERROR)";
            case SoemEtherCATType.EC_TIMEOUT -> "-5 (EC_TIMEOUT)";
            default -> Integer.toString(wkc);
        };
    }

    static String formatGroupedNumber(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    static List<ProcessByteRow> buildProcessDataRows(byte[] current, byte[] previous) {
        if ((current == null) || (current.length == 0)) {
            return List.of();
        }
        List<ProcessByteRow> rows = new ArrayList<>(current.length);
        for (int i = 0; i < current.length; i++) {
            int u = Byte.toUnsignedInt(current[i]);
            int s = current[i];
            boolean changed = (previous != null) && (i < previous.length) && (previous[i] != current[i]);
            int startBit = i * 8;
            String bits = startBit + ".." + (startBit + 7);
            String hex = String.format(Locale.ROOT, "0x%02X", u);
            String rawBin = String.format(Locale.ROOT, "%8s", Integer.toBinaryString(u)).replace(' ', '0');
            String bin = rawBin.substring(0, 4) + " " + rawBin.substring(4);
            rows.add(new ProcessByteRow(i, bits, hex, u, s, bin, changed));
        }
        return List.copyOf(rows);
    }

    static Integer parseHexOrDecInt(String text) {
        Long value = parseHexOrDecLong(text);
        if ((value == null) || (value < Integer.MIN_VALUE) || (value > Integer.MAX_VALUE)) {
            return null;
        }
        return value.intValue();
    }

    static Long parseHexOrDecLong(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            if (trimmed.startsWith("0x") || trimmed.startsWith("0X")) {
                String hex = trimmed.substring(2);
                return hex.isEmpty() ? null : Long.parseUnsignedLong(hex, 16);
            }
            if ((trimmed.length() > 1) && (trimmed.endsWith("h") || trimmed.endsWith("H"))) {
                String hex = trimmed.substring(0, trimmed.length() - 1);
                return Long.parseUnsignedLong(hex, 16);
            }
            return Long.parseLong(trimmed);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    static byte[] encodeSdoWriteValue(SdoDataType type, String input) {
        if ((type == null) || (input == null)) {
            throw new IllegalArgumentException("Missing SDO type or input");
        }
        if (type == SdoDataType.STRING) {
            byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
            if (bytes.length == 0) {
                throw new IllegalArgumentException("Empty SDO string");
            }
            return bytes;
        }
        String trimmed = input.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Empty SDO value");
        }
        return switch (type) {
            case UINT8 -> toLittleEndianRange(trimmed, 0L, 0xFFL, 1);
            case INT8 -> toLittleEndianRange(trimmed, Byte.MIN_VALUE, Byte.MAX_VALUE, 1);
            case UINT16 -> toLittleEndianRange(trimmed, 0L, 0xFFFFL, 2);
            case INT16 -> toLittleEndianRange(trimmed, Short.MIN_VALUE, Short.MAX_VALUE, 2);
            case UINT32 -> toLittleEndianRange(trimmed, 0L, 0xFFFFFFFFL, 4);
            case INT32 -> toLittleEndianRange(trimmed, Integer.MIN_VALUE, Integer.MAX_VALUE, 4);
            case UINT64 -> {
                long v = parseUnsigned64(trimmed);
                yield toLittleEndianBytes(v, 8);
            }
            case FLOAT32 -> {
                float f;
                try {
                    f = Float.parseFloat(trimmed);
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Invalid FLOAT32: " + trimmed, ex);
                }
                if (!Float.isFinite(f)) {
                    throw new IllegalArgumentException("Non-finite FLOAT32: " + trimmed);
                }
                yield ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(f).array();
            }
            case RAW_HEX -> parseHexBytes(trimmed);
            case STRING -> throw new AssertionError("unreachable");
        };
    }

    private static byte[] toLittleEndianRange(String text, long min, long max, int byteCount) {
        Long parsed = parseHexOrDecLong(text);
        if ((parsed == null) || (parsed < min) || (parsed > max)) {
            throw new IllegalArgumentException("Value out of range [" + min + ", " + max + "]: " + text);
        }
        return toLittleEndianBytes(parsed, byteCount);
    }

    private static byte[] toLittleEndianBytes(long value, int byteCount) {
        byte[] bytes = new byte[byteCount];
        for (int i = 0; i < byteCount; i++) {
            bytes[i] = (byte) ((value >>> (i * 8)) & 0xFFL);
        }
        return bytes;
    }

    private static long parseUnsigned64(String trimmed) {
        try {
            if (trimmed.startsWith("0x") || trimmed.startsWith("0X")) {
                String hex = trimmed.substring(2);
                if (hex.isEmpty()) {
                    throw new IllegalArgumentException("Empty hex literal");
                }
                return Long.parseUnsignedLong(hex, 16);
            }
            if ((trimmed.length() > 1) && (trimmed.endsWith("h") || trimmed.endsWith("H"))) {
                return Long.parseUnsignedLong(trimmed.substring(0, trimmed.length() - 1), 16);
            }
            return Long.parseUnsignedLong(trimmed);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid UINT64: " + trimmed, ex);
        }
    }

    private static byte[] parseHexBytes(String trimmed) {
        String[] tokens = trimmed.split("[,;\\s:_-]+");
        if (tokens.length > 1) {
            byte[] bytes = new byte[tokens.length];
            for (int i = 0; i < tokens.length; i++) {
                String tok = stripHexPrefix(tokens[i]);
                if (tok.isEmpty() || (tok.length() > 2)) {
                    throw new IllegalArgumentException("Invalid hex byte token: " + tokens[i]);
                }
                bytes[i] = parseSingleHexByte(tok);
            }
            return bytes;
        }
        String single = stripHexPrefix(trimmed);
        if (single.isEmpty() || ((single.length() % 2) != 0)) {
            throw new IllegalArgumentException("Invalid hex string length: " + trimmed);
        }
        byte[] bytes = new byte[single.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = parseSingleHexByte(single.substring(i * 2, (i * 2) + 2));
        }
        return bytes;
    }

    private static String stripHexPrefix(String tok) {
        if (tok.startsWith("0x") || tok.startsWith("0X")) {
            return tok.substring(2);
        }
        return tok;
    }

    private static byte parseSingleHexByte(String hex) {
        try {
            int val = Integer.parseInt(hex, 16);
            if ((val < 0) || (val > 0xFF)) {
                throw new IllegalArgumentException("Hex byte out of range: " + hex);
            }
            return (byte) val;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid hex byte: " + hex, ex);
        }
    }

    static String decodeSdoReadValue(SdoDataType type, Byte[] rawBytes) {
        if ((rawBytes == null) || (rawBytes.length == 0)) {
            return "";
        }
        byte[] bytes = new byte[rawBytes.length];
        StringBuilder hex = new StringBuilder(rawBytes.length * 3);
        for (int i = 0; i < rawBytes.length; i++) {
            byte b = (rawBytes[i] != null) ? rawBytes[i] : 0;
            bytes[i] = b;
            if (i > 0) {
                hex.append(' ');
            }
            hex.append(String.format(Locale.ROOT, "%02X", Byte.toUnsignedInt(b)));
        }
        SdoDataType effectiveType = (type != null) ? type : SdoDataType.RAW_HEX;
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        return switch (effectiveType) {
            case UINT8 -> {
                int u8 = Byte.toUnsignedInt(bytes[0]);
                yield String.format(Locale.ROOT, "%d (0x%02X)  [%s]", u8, u8, hex);
            }
            case INT8 -> {
                int s8 = bytes[0];
                yield String.format(Locale.ROOT, "%d (0x%02X)  [%s]", s8, s8 & 0xFF, hex);
            }
            case UINT16 -> {
                if (bytes.length < 2) {
                    yield formatRawSdoFallback(hex, bytes.length);
                }
                int u16 = Short.toUnsignedInt(buf.getShort());
                yield String.format(Locale.ROOT, "%d (0x%04X)  [%s]", u16, u16, hex);
            }
            case INT16 -> {
                if (bytes.length < 2) {
                    yield formatRawSdoFallback(hex, bytes.length);
                }
                short s16 = buf.getShort();
                yield String.format(Locale.ROOT, "%d (0x%04X)  [%s]", s16, s16 & 0xFFFF, hex);
            }
            case UINT32 -> {
                if (bytes.length < 4) {
                    yield formatRawSdoFallback(hex, bytes.length);
                }
                long u32 = Integer.toUnsignedLong(buf.getInt());
                yield String.format(Locale.ROOT, "%d (0x%08X)  [%s]", u32, u32, hex);
            }
            case INT32 -> {
                if (bytes.length < 4) {
                    yield formatRawSdoFallback(hex, bytes.length);
                }
                int s32 = buf.getInt();
                yield String.format(Locale.ROOT, "%d (0x%08X)  [%s]", s32, s32, hex);
            }
            case UINT64 -> {
                if (bytes.length < 8) {
                    yield formatRawSdoFallback(hex, bytes.length);
                }
                long u64 = buf.getLong();
                yield String.format(Locale.ROOT, "%s (0x%016X)  [%s]", Long.toUnsignedString(u64), u64, hex);
            }
            case FLOAT32 -> {
                if (bytes.length < 4) {
                    yield formatRawSdoFallback(hex, bytes.length);
                }
                float f = buf.getFloat();
                yield String.format(Locale.ROOT, "%.6g  [%s]", f, hex);
            }
            case STRING -> {
                int len = bytes.length;
                for (int i = 0; i < bytes.length; i++) {
                    if (bytes[i] == 0) {
                        len = i;
                        break;
                    }
                }
                String str = new String(bytes, 0, len, StandardCharsets.UTF_8);
                yield "\"" + str + "\"  [" + hex + "]";
            }
            case RAW_HEX -> hex + " (" + bytes.length + " B)";
        };
    }

    private static String formatRawSdoFallback(CharSequence hex, int byteLength) {
        return "RAW: " + hex + " (" + byteLength + " B)";
    }

    static String diagnoseProbeResult(SoemDiagnostics.SoemAdapterProbeResult result) {
        if (result == null) {
            return I18n.get("soem.monitor.probe.null");
        }
        if (!result.initOk()) {
            return I18n.get("soem.monitor.probe.initFailed", result.ifname());
        }
        int r = result.configInitResult();
        if (r == SoemEtherCATType.EC_NOFRAME) {
            return I18n.get("soem.monitor.probe.noFrame", result.ifname());
        }
        if (r == SoemEtherCATType.EC_SLAVECOUNTEXCEEDED) {
            return I18n.get("soem.monitor.probe.slaveCountExceeded", result.ifname());
        }
        if (r == 0) {
            return I18n.get("soem.monitor.probe.wkcZero", result.ifname());
        }
        if (r > 0) {
            return I18n.get("soem.monitor.probe.found", result.discoveredSlaves().size(), result.ifname());
        }
        return I18n.get("soem.monitor.probe.otherFail", result.ifname(), r);
    }

    static DetailNode filterDetailTree(DetailNode root, String query) {
        if ((root == null) || (query == null) || query.isBlank()) {
            return root;
        }
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        List<DetailNode> filteredRootChildren = filterChildren(root.children(), normalized);
        return new DetailNode(root.item(), root.value(), root.styleClass(), true, filteredRootChildren);
    }

    private static List<DetailNode> filterChildren(List<DetailNode> children, String normalizedQuery) {
        List<DetailNode> result = new ArrayList<>();
        for (DetailNode child : children) {
            DetailNode filtered = filterSingleNode(child, normalizedQuery);
            if (filtered != null) {
                result.add(filtered);
            }
        }
        return List.copyOf(result);
    }

    private static DetailNode filterSingleNode(DetailNode node, String normalizedQuery) {
        boolean selfMatches = containsIgnoreCase(node.item(), normalizedQuery)
                || containsIgnoreCase(node.value(), normalizedQuery);
        if (selfMatches) {
            return expandSubtree(node);
        }
        if (node.children().isEmpty()) {
            return null;
        }
        List<DetailNode> matchingChildren = filterChildren(node.children(), normalizedQuery);
        if (matchingChildren.isEmpty()) {
            return null;
        }
        return new DetailNode(node.item(), node.value(), node.styleClass(), true, matchingChildren);
    }

    private static DetailNode expandSubtree(DetailNode node) {
        if (node.children().isEmpty()) {
            return node;
        }
        List<DetailNode> expandedChildren = new ArrayList<>(node.children().size());
        for (DetailNode child : node.children()) {
            expandedChildren.add(expandSubtree(child));
        }
        return new DetailNode(node.item(), node.value(), node.styleClass(), true, List.copyOf(expandedChildren));
    }

    private static boolean containsIgnoreCase(String text, String normalizedQuery) {
        return (text != null) && text.toLowerCase(Locale.ROOT).contains(normalizedQuery);
    }

    static String buildDiagnosticReport(
            SoemDiagnostics.SoemBusSnapshot bus,
            List<AdapterEntry> adapters,
            List<SoemDiagnostics.SoemEscErrorCounters> escCounters,
            String slaveInfoJson,
            List<DiagnosticEvent> events) {
        return buildDiagnosticReport(bus, null, null, adapters, escCounters, slaveInfoJson, events);
    }

    static String buildDiagnosticReport(
            SoemDiagnostics.SoemBusSnapshot bus,
            SoemDiagnostics.SoemBusSnapshot lastRunningBus,
            String lastRunningTime,
            List<AdapterEntry> adapters,
            List<SoemDiagnostics.SoemEscErrorCounters> escCounters,
            String slaveInfoJson,
            List<DiagnosticEvent> events) {
        StringBuilder sb = new StringBuilder(2048);
        sb.append("=== SOEM EtherCAT Diagnostic Report ===\n");
        sb.append("Generated: ").append(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").format(LocalDateTime.now()))
                .append('\n');

        sb.append("\n[Master Summary]\n");
        if (bus == null) {
            sb.append("Unavailable\n");
        } else {
            appendMasterSummary(sb, bus);
        }

        if ((bus != null) && !bus.running() && (lastRunningBus != null)) {
            sb.append("\n[Last Running Master Summary]\n");
            if ((lastRunningTime != null) && !lastRunningTime.isBlank()) {
                sb.append("Captured: ").append(lastRunningTime).append('\n');
            }
            appendMasterSummary(sb, lastRunningBus);
        }

        sb.append("\n[Network Adapters]\n");
        sb.append(formatAdaptersText(adapters)).append('\n');

        if ((bus != null) && !bus.slaves().isEmpty()) {
            sb.append("\n[Active Slaves]\n");
            appendActiveSlaves(sb, bus);
        } else if ((bus != null) && !bus.running() && (lastRunningBus != null) && !lastRunningBus.slaves().isEmpty()) {
            sb.append("\n[Last Active Slaves]\n");
            appendActiveSlaves(sb, lastRunningBus);
        }

        if ((escCounters != null) && !escCounters.isEmpty()) {
            sb.append("\n[ESC Error Counters (0x0300-0x0313)]\n");
            for (SoemDiagnostics.SoemEscErrorCounters c : escCounters) {
                if (!c.readOk()) {
                    sb.append(String.format(Locale.ROOT, "#%d %s (0x%04X): READ FAILED\n",
                            c.slave(), c.name(), c.configAddress()));
                } else {
                    sb.append(String.format(
                            Locale.ROOT,
                            "#%d %s (0x%04X): Total=%d | P0=%d/%d P1=%d/%d P2=%d/%d P3=%d/%d | Fwd=%d | EPU=%d PDI=%d | LostLink=%d\n",
                            c.slave(), c.name(), c.configAddress(), c.totalErrors(),
                            c.invalidP0(), c.rxErrP0(), c.invalidP1(), c.rxErrP1(),
                            c.invalidP2(), c.rxErrP2(), c.invalidP3(), c.rxErrP3(),
                            c.totalForwardedErrors(), c.pueErr(), c.pdiErr(), c.totalLostLinks()));
                }
            }
        }

        if ((slaveInfoJson != null) && !slaveInfoJson.isBlank()) {
            SlaveInfoSummary summary = parseSlaveInfo(slaveInfoJson);
            if (summary != null) {
                sb.append("\n[Slave Details]\n");
                sb.append(formatDetailTreeText(summary.root())).append('\n');
            }
        }

        if ((events != null) && !events.isEmpty()) {
            sb.append("\n[Bus Event & SOEM Error Log]\n");
            for (DiagnosticEvent ev : events) {
                sb.append('[').append(ev.timestamp()).append("] [").append(ev.level()).append("] [")
                        .append(ev.slave()).append("] ").append(ev.message()).append('\n');
            }
        }

        return sb.toString();
    }

    private static void appendMasterSummary(StringBuilder sb, SoemDiagnostics.SoemBusSnapshot bus) {
        sb.append("Library Loaded: ").append(bus.loaded()).append('\n');
        sb.append("Version: ").append((bus.version() != null) ? bus.version() : "-").append('\n');
        sb.append("Running: ").append(bus.running()).append('\n');
        sb.append("Master State: ").append(formatEcState(bus.masterState())).append('\n');
        sb.append("Primary NIC: ").append((bus.primaryInterface() != null) ? bus.primaryInterface() : "-")
                .append('\n');
        if ((bus.secondaryInterface() != null) && !bus.secondaryInterface().isBlank()) {
            sb.append("Secondary NIC: ").append(bus.secondaryInterface()).append('\n');
        }
        sb.append("WKC / Expected: ").append(formatWkc(bus.wkc())).append(" / ").append(bus.expectedWkc()).append('\n');
        sb.append("Cycle Time: ").append(formatCycleTime(bus.cycleTimeNs())).append('\n');
        sb.append("DC Time: ").append(bus.dcTimeNs()).append(" ns (busHasDC=").append(bus.busHasDc()).append(")\n");
        sb.append("RX Frames: ").append(bus.rxFrameCount()).append('\n');
        sb.append("Total IO (Out/In): ").append(bus.totalOutputBytes()).append(" B / ")
                .append(bus.totalInputBytes()).append(" B\n");
        sb.append("Total E-Bus Current: ").append(bus.totalEbusCurrent()).append(" mA\n");
        sb.append("Modes: overlapped=").append(bus.overlappedMode())
                .append(", packed=").append(bus.packedMode())
                .append(", doCheckState=").append(bus.doCheckState())
                .append(", ecaterror=").append(bus.hasError()).append('\n');
    }

    private static void appendActiveSlaves(StringBuilder sb, SoemDiagnostics.SoemBusSnapshot bus) {
        for (SoemDiagnostics.SoemSlaveSnapshot sl : bus.slaves()) {
            sb.append(String.format(
                    Locale.ROOT,
                    "#%d %s | State=%s | AL=0x%04X (%s) | Lost=%s | Addr=0x%04X (Alias=%d) | Out=%d b / In=%d b | DC=%s (%d ns) | Ports=%s | Parent=#%d:%d | EBus=%d mA\n",
                    sl.index(), sl.name(), formatEcState(sl.state()), sl.alStatusCode(), sl.alStatusText(),
                    sl.lost(), sl.configAddress(), sl.aliasAddress(), sl.outputBits(), sl.inputBits(),
                    sl.hasDc(), sl.propagationDelay(), formatPortsVisual(sl.activePorts()),
                    sl.parent(), sl.parentPort(), sl.ebusCurrent()));
        }
    }

    static List<PdoSignalEntry> parsePdoSignals(String slaveInfoJson) {
        JsonObject root = parseJsonObject(slaveInfoJson);
        if (root == null) {
            return List.of();
        }
        JsonArray slaves = asArray(root.get("Slavelist"));
        if ((slaves == null) || slaves.isEmpty()) {
            return List.of();
        }
        List<PdoSignalEntry> result = new ArrayList<>();
        for (JsonElement el : slaves) {
            JsonObject slObj = asObject(el);
            if (slObj == null) {
                continue;
            }
            int slaveIdx = asInt(slObj.get("Index"), 0);
            if (slaveIdx < 1) {
                continue;
            }
            collectPdoSignals(asArray(slObj.get("RxPDOlist")), slaveIdx, "OUT", result);
            collectPdoSignals(asArray(slObj.get("TxPDOlist")), slaveIdx, "IN", result);
        }
        return List.copyOf(result);
    }

    private static void collectPdoSignals(
            JsonArray pdoList, int slaveIdx, String direction, List<PdoSignalEntry> out) {
        if ((pdoList == null) || pdoList.isEmpty()) {
            return;
        }
        int relBit = 0;
        for (JsonElement pdoEl : pdoList) {
            JsonObject pdoObj = asObject(pdoEl);
            if (pdoObj == null) {
                continue;
            }
            int syncManager = asInt(pdoObj.get("SyncM"), -1);
            int pdoIndex = asInt(pdoObj.get("Index"), 0);
            String pdoName = asString(pdoObj.get("Name"), "");
            JsonArray siiList = asArray(pdoObj.get("SIIlist"));
            if (siiList == null) {
                continue;
            }
            for (JsonElement siiEl : siiList) {
                JsonObject sii = asObject(siiEl);
                if (sii == null) {
                    continue;
                }
                int bitLen = asInt(sii.get("BitLength"), 0);
                int objIdx = asInt(sii.get("ObjectIndex"), 0);
                int objSub = asInt(sii.get("ObjectSubIndex"), 0);
                int absOff = asInt(sii.get("AbsOffset"), 0);
                int absBit = asInt(sii.get("AbsBit"), 0);
                String dtype = asString(sii.get("ObjectDataType"), "");
                String sigName = asString(sii.get("Name"), "");
                if ((objIdx != 0) && (bitLen > 0)) {
                    out.add(new PdoSignalEntry(
                            slaveIdx, direction, syncManager, pdoIndex, pdoName,
                            absOff, absBit, relBit, bitLen, objIdx, objSub, dtype, sigName));
                }
                relBit += Math.max(0, bitLen);
            }
        }
    }

    static String formatPdoSignalValue(long rawBits, int bitLength, String dataType) {
        int width = Math.clamp(bitLength, 1, 64);
        long masked = (width == 64) ? rawBits : (rawBits & ((1L << width) - 1L));
        String dt = (dataType != null) ? dataType.toUpperCase(Locale.ROOT) : "";
        if (dt.contains("BOOLEAN") || "BIT1".equals(dt) || ((width == 1) && dt.isEmpty())) {
            return ((masked & 1L) != 0L) ? "ON (1)" : "OFF (0)";
        }
        if (dt.contains("REAL32") || dt.contains("FLOAT")) {
            float f = Float.intBitsToFloat((int) masked);
            return Float.isFinite(f) ? String.format(Locale.ROOT, "%.6g", f) : String.valueOf(f);
        }
        if (dt.contains("REAL64")) {
            double d = Double.longBitsToDouble(masked);
            return Double.isFinite(d) ? String.format(Locale.ROOT, "%.8g", d) : String.valueOf(d);
        }
        int digits = Math.max(2, (width + 3) / 4);
        if (dt.startsWith("INTEGER") || (dt.startsWith("INT") && !dt.startsWith("UNSIGNED"))) {
            int shift = 64 - width;
            long signed = (masked << shift) >> shift;
            return String.format(Locale.ROOT, "%d (0x%0" + digits + "X)", signed, masked);
        }
        if (width == 64) {
            return Long.toUnsignedString(masked) + String.format(Locale.ROOT, " (0x%016X)", masked);
        }
        return String.format(Locale.ROOT, "%d (0x%0" + digits + "X)", masked, masked);
    }

    static PdoMultiTypeView decodeMultiTypeAt(byte[] bytes, int offset) {
        if ((bytes == null) || (offset < 0) || (offset >= bytes.length)) {
            return new PdoMultiTypeView(Math.max(0, offset), "-", "-", "-", "-", "-", "-", "-", "-");
        }
        int avail = bytes.length - offset;
        StringBuilder hex = new StringBuilder();
        int hexLen = Math.min(4, avail);
        for (int i = 0; i < hexLen; i++) {
            if (i > 0) {
                hex.append(' ');
            }
            hex.append(String.format(Locale.ROOT, "%02X", Byte.toUnsignedInt(bytes[offset + i])));
        }
        int u8 = Byte.toUnsignedInt(bytes[offset]);
        String uint8 = u8 + String.format(Locale.ROOT, " (0x%02X)", u8);
        String int8 = String.valueOf((int) bytes[offset]);

        String uint16 = "-";
        String int16 = "-";
        if (avail >= 2) {
            int u16 = u16Le(bytes, offset);
            short s16 = (short) u16;
            uint16 = u16 + String.format(Locale.ROOT, " (0x%04X)", u16);
            int16 = String.valueOf(s16);
        }

        String uint32 = "-";
        String int32 = "-";
        String float32 = "-";
        if (avail >= 4) {
            int s32 = i32Le(bytes, offset);
            long u32 = Integer.toUnsignedLong(s32);
            float f32 = Float.intBitsToFloat(s32);
            uint32 = u32 + String.format(Locale.ROOT, " (0x%08X)", s32);
            int32 = String.valueOf(s32);
            float32 = Float.isFinite(f32) ? String.format(Locale.ROOT, "%.6g", f32) : String.valueOf(f32);
        }
        return new PdoMultiTypeView(offset, hex.toString(), uint8, int8, uint16, int16, uint32, int32, float32);
    }

    static int decodeDcSystemTimeDiffNs(int raw32) {
        int magnitude = raw32 & 0x7FFFFFFF;
        return ((raw32 & 0x80000000) != 0) ? -magnitude : magnitude;
    }

    static String formatEscRegisterHexDump(int baseAddr, byte[] data) {
        if ((data == null) || (data.length == 0)) {
            return "(empty)";
        }
        StringBuilder sb = new StringBuilder(data.length * 4);
        for (int off = 0; off < data.length; off += 8) {
            if (off > 0) {
                sb.append('\n');
            }
            sb.append(String.format(Locale.ROOT, "0x%04X:", (baseAddr + off) & 0xFFFF));
            StringBuilder ascii = new StringBuilder(8);
            for (int col = 0; col < 8; col++) {
                int idx = off + col;
                if (idx < data.length) {
                    int b = Byte.toUnsignedInt(data[idx]);
                    sb.append(String.format(Locale.ROOT, " %02X", b));
                    ascii.append(((b >= 0x20) && (b <= 0x7E)) ? (char) b : '.');
                } else {
                    sb.append("   ");
                    ascii.append(' ');
                }
            }
            sb.append("  |").append(ascii).append('|');
        }
        return sb.toString();
    }

    static String decodeEscRegisterSummary(int regAddress, byte[] data) {
        int addr = regAddress & 0xFFFF;
        if ((data == null) || (data.length == 0)) {
            return String.format(Locale.ROOT, "ESC 0x%04X: (empty)", addr);
        }
        StringBuilder sb = new StringBuilder(256);
        switch (addr) {
            case SoemEtherCATType.ECT_REG_TYPE -> decodeEscInfoSummary(data, sb);
            case SoemEtherCATType.ECT_REG_DLSTAT -> decodeDlStatusSummary(data, sb);
            case SoemEtherCATType.ECT_REG_ALCTL -> decodeAlControlStatusSummary(data, sb);
            case SoemEtherCATType.ECT_REG_ALSTAT -> decodeAlStatusOnlySummary(data, sb);
            case SoemEtherCATType.ECT_REG_RXERR -> decodeErrorCountersSummary(data, sb);
            case 0x0440 -> decodeWatchdogSummary(data, sb);
            case SoemEtherCATType.ECT_REG_DCSYSTIME -> decodeDcTimingSummary(data, sb);
            case SoemEtherCATType.ECT_REG_DCSYSDIFF -> {
                if (data.length >= 4) {
                    int raw = i32Le(data, 0);
                    sb.append(String.format(Locale.ROOT,
                            "DC System Time Diff (0x092C): %+d ns (raw 0x%08X)\n",
                            decodeDcSystemTimeDiffNs(raw), raw));
                }
            }
            case SoemEtherCATType.ECT_REG_DCCUC -> decodeDcSyncSummary(data, sb);
            default -> sb.append(String.format(Locale.ROOT, "ESC Register 0x%04X (%d B)\n", addr, data.length));
        }
        if (sb.length() > 0) {
            sb.append('\n');
        }
        sb.append(formatEscRegisterHexDump(addr, data));
        return sb.toString();
    }

    private static void decodeEscInfoSummary(byte[] data, StringBuilder sb) {
        int type = u8(data, 0);
        int rev = (data.length >= 2) ? u8(data, 1) : 0;
        int build = (data.length >= 4) ? u16Le(data, 2) : 0;
        int fmmus = (data.length >= 5) ? u8(data, 4) : 0;
        int sms = (data.length >= 6) ? u8(data, 5) : 0;
        int ramKb = (data.length >= 7) ? u8(data, 6) : 0;
        int portDesc = (data.length >= 8) ? u8(data, 7) : 0;
        int features = (data.length >= 10) ? u16Le(data, 8) : 0;
        sb.append(String.format(Locale.ROOT,
                "ESC Info (0x0000): Type=0x%02X Rev=0x%02X Build=0x%04X (%d)\n", type, rev, build, build));
        sb.append(String.format(Locale.ROOT,
                "Resources: FMMUs=%d  SMs=%d  RAM=%d KB  PortDesc=0x%02X [%s]\n",
                fmmus, sms, ramKb, portDesc, formatPortDescriptors(portDesc)));
        sb.append(String.format(Locale.ROOT,
                "Features (0x0008): 0x%04X [FMMU-Bit=%s, DC=%s, DC64=%s, EnhLink=%s]\n",
                features,
                ((features & 0x0001) == 0) ? "Yes" : "No",
                ((features & 0x0004) != 0) ? "Yes" : "No",
                ((features & 0x0008) != 0) ? "Yes" : "No",
                ((features & 0x0200) != 0) ? "Yes" : "No"));
    }

    private static String formatPortDescriptors(int portDesc) {
        StringBuilder sb = new StringBuilder();
        for (int p = 0; p < 4; p++) {
            if (p > 0) {
                sb.append(' ');
            }
            int code = (portDesc >>> (p * 2)) & 0x03;
            String kind = switch (code) {
                case 0 -> "None";
                case 1 -> "NotCfg";
                case 2 -> "EBUS";
                case 3 -> "MII";
                default -> "?";
            };
            sb.append('P').append(p).append('=').append(kind);
        }
        return sb.toString();
    }

    private static void decodeDlStatusSummary(byte[] data, StringBuilder sb) {
        if (data.length < 2) {
            sb.append("ESC DL Status (0x0110): insufficient bytes\n");
            return;
        }
        int dl = u16Le(data, 0);
        sb.append(String.format(Locale.ROOT,
                "ESC DL Status (0x0110): 0x%04X  PDI_Op=%s  PDI_WD=%s  EnhLink=%s\n",
                dl,
                ((dl & 0x0001) != 0) ? "YES" : "NO",
                ((dl & 0x0002) != 0) ? "OK" : "EXPIRED",
                ((dl & 0x0004) != 0) ? "ON" : "OFF"));
        for (int p = 0; p < 4; p++) {
            boolean link = (dl & (1 << (4 + p))) != 0;
            boolean loopClosed = (dl & (1 << (8 + (p * 2)))) != 0;
            boolean comm = (dl & (1 << (9 + (p * 2)))) != 0;
            sb.append(String.format(Locale.ROOT,
                    "  Port %d: Link=%-4s  Loop=%-6s  Comm=%s\n",
                    p, link ? "UP" : "DOWN", loopClosed ? "CLOSED" : "OPEN", comm ? "ESTAB" : "NONE"));
        }
    }

    private static void decodeAlControlStatusSummary(byte[] data, StringBuilder sb) {
        if (data.length >= 2) {
            int alCtl = u16Le(data, 0);
            sb.append(String.format(Locale.ROOT, "AL Control (0x0120): 0x%04X (%s)\n",
                    alCtl, formatEcState(alCtl)));
        }
        if (data.length >= 18) {
            int alStat = u16Le(data, 16);
            sb.append(String.format(Locale.ROOT, "AL Status (0x0130): 0x%04X (%s)\n",
                    alStat, formatEcState(alStat)));
        }
        if (data.length >= 22) {
            int alCode = u16Le(data, 20);
            sb.append(String.format(Locale.ROOT, "AL Status Code (0x0134): 0x%04X\n", alCode));
        }
    }

    private static void decodeAlStatusOnlySummary(byte[] data, StringBuilder sb) {
        if (data.length >= 2) {
            int alStat = u16Le(data, 0);
            sb.append(String.format(Locale.ROOT, "AL Status (0x0130): 0x%04X (%s)\n",
                    alStat, formatEcState(alStat)));
        }
        if (data.length >= 6) {
            int alCode = u16Le(data, 4);
            sb.append(String.format(Locale.ROOT, "AL Status Code (0x0134): 0x%04X\n", alCode));
        }
    }

    private static void decodeErrorCountersSummary(byte[] data, StringBuilder sb) {
        sb.append("ESC Error Counters (0x0300-0x0313):\n");
        for (int p = 0; p < 4; p++) {
            int inv = ((p * 2) < data.length) ? u8(data, p * 2) : 0;
            int rx = (((p * 2) + 1) < data.length) ? u8(data, (p * 2) + 1) : 0;
            int fwd = ((8 + p) < data.length) ? u8(data, 8 + p) : 0;
            int lost = ((16 + p) < data.length) ? u8(data, 16 + p) : 0;
            sb.append(String.format(Locale.ROOT,
                    "  P%d: Invalid=%3d  RX=%3d  Fwd=%3d  LostLink=%3d\n",
                    p, inv, rx, fwd, lost));
        }
        if (data.length >= 14) {
            sb.append(String.format(Locale.ROOT, "  EPU Error (0x030C)=%d   PDI Error (0x030D)=%d\n",
                    u8(data, 12), u8(data, 13)));
        }
    }

    private static void decodeWatchdogSummary(byte[] data, StringBuilder sb) {
        if (data.length < 2) {
            sb.append("Watchdog Status (0x0440): insufficient bytes\n");
            return;
        }
        int wdStat = u16Le(data, 0);
        boolean pdActive = (wdStat & 0x0001) != 0;
        sb.append(String.format(Locale.ROOT, "Watchdog Status (0x0440): 0x%04X  ProcessDataWD=%s\n",
                wdStat, pdActive ? "ACTIVE" : "EXPIRED/DISABLED"));
        if (data.length >= 4) {
            sb.append(String.format(Locale.ROOT,
                    "  PD Watchdog Counter (0x0442)=%d   PDI Watchdog Counter (0x0443)=%d\n",
                    u8(data, 2), u8(data, 3)));
        }
    }

    private static void decodeDcTimingSummary(byte[] data, StringBuilder sb) {
        sb.append("DC Timing Registers (0x0910-0x0933):\n");
        if (data.length >= 8) {
            long sysTime = u64Le(data, 0);
            sb.append(String.format(Locale.ROOT, "  System Time (0x0910): %s ns\n", Long.toUnsignedString(sysTime)));
        }
        if (data.length >= 24) {
            long offset = u64Le(data, 16);
            sb.append(String.format(Locale.ROOT, "  Time Offset (0x0920): %s ns\n", Long.toUnsignedString(offset)));
        }
        if (data.length >= 28) {
            long delay = Integer.toUnsignedLong(i32Le(data, 24));
            sb.append(String.format(Locale.ROOT, "  System Delay (0x0928): %d ns\n", delay));
        }
        if (data.length >= 32) {
            int rawDiff = i32Le(data, 28);
            sb.append(String.format(Locale.ROOT, "  System Time Diff (0x092C): %+d ns (raw 0x%08X)\n",
                    decodeDcSystemTimeDiffNs(rawDiff), rawDiff));
        }
        if (data.length >= 34) {
            short speed = (short) u16Le(data, 32);
            sb.append(String.format(Locale.ROOT, "  Speed Counter Diff (0x0930): %d\n", speed));
        }
    }

    private static void decodeDcSyncSummary(byte[] data, StringBuilder sb) {
        sb.append("DC Sync Activation (0x0980-0x09A7):\n");
        if (data.length >= 2) {
            int cuc = u8(data, 0);
            int act = u8(data, 1);
            sb.append(String.format(Locale.ROOT,
                    "  Ctrl(0x0980)=0x%02X  Activation(0x0981)=0x%02X [Cyclic=%s, Sync0=%s, Sync1=%s]\n",
                    cuc, act,
                    ((act & 0x01) != 0) ? "ON" : "OFF",
                    ((act & 0x02) != 0) ? "ON" : "OFF",
                    ((act & 0x04) != 0) ? "ON" : "OFF"));
        }
        if (data.length >= 24) {
            long start0 = u64Le(data, 16);
            sb.append(String.format(Locale.ROOT, "  Start Time0 (0x0990): %s ns\n", Long.toUnsignedString(start0)));
        }
        if (data.length >= 36) {
            long cyc0 = Integer.toUnsignedLong(i32Le(data, 32));
            sb.append(String.format(Locale.ROOT, "  Sync0 Cycle (0x09A0): %s (%d ns)\n",
                    formatCycleTime(cyc0), cyc0));
        }
        if (data.length >= 40) {
            long cyc1 = Integer.toUnsignedLong(i32Le(data, 36));
            sb.append(String.format(Locale.ROOT, "  Sync1 Cycle (0x09A4): %s (%d ns)\n",
                    formatCycleTime(cyc1), cyc1));
        }
    }

    private static int u8(byte[] data, int offset) {
        return Byte.toUnsignedInt(data[offset]);
    }

    private static int u16Le(byte[] data, int offset) {
        return Byte.toUnsignedInt(data[offset]) | (Byte.toUnsignedInt(data[offset + 1]) << 8);
    }

    private static int i32Le(byte[] data, int offset) {
        return Byte.toUnsignedInt(data[offset])
                | (Byte.toUnsignedInt(data[offset + 1]) << 8)
                | (Byte.toUnsignedInt(data[offset + 2]) << 16)
                | (Byte.toUnsignedInt(data[offset + 3]) << 24);
    }

    private static long u64Le(byte[] data, int offset) {
        long val = 0L;
        for (int i = 0; i < 8; i++) {
            val |= ((long) Byte.toUnsignedInt(data[offset + i])) << (i * 8);
        }
        return val;
    }

    static String formatCounterWithDelta(int current, int delta) {
        if (delta > 0) {
            return current + " (+" + delta + ")";
        }
        return String.valueOf(current);
    }

    static SdoDataType mapCoeDataType(int ecDataType, int bitLength) {
        if ((ecDataType == SoemEtherCATType.ec_datatype.ECT_BOOLEAN.intValue())
                || (ecDataType == SoemEtherCATType.ec_datatype.ECT_UNSIGNED8.intValue())
                || ((ecDataType >= SoemEtherCATType.ec_datatype.ECT_BIT1.intValue())
                        && (ecDataType <= SoemEtherCATType.ec_datatype.ECT_BIT8.intValue()))) {
            return SdoDataType.UINT8;
        }
        if (ecDataType == SoemEtherCATType.ec_datatype.ECT_INTEGER8.intValue()) {
            return SdoDataType.INT8;
        }
        if (ecDataType == SoemEtherCATType.ec_datatype.ECT_UNSIGNED16.intValue()) {
            return SdoDataType.UINT16;
        }
        if (ecDataType == SoemEtherCATType.ec_datatype.ECT_INTEGER16.intValue()) {
            return SdoDataType.INT16;
        }
        if ((ecDataType == SoemEtherCATType.ec_datatype.ECT_UNSIGNED32.intValue())
                || (ecDataType == SoemEtherCATType.ec_datatype.ECT_UNSIGNED24.intValue())) {
            return SdoDataType.UINT32;
        }
        if ((ecDataType == SoemEtherCATType.ec_datatype.ECT_INTEGER32.intValue())
                || (ecDataType == SoemEtherCATType.ec_datatype.ECT_INTEGER24.intValue())) {
            return SdoDataType.INT32;
        }
        if ((ecDataType == SoemEtherCATType.ec_datatype.ECT_UNSIGNED64.intValue())
                || (ecDataType == SoemEtherCATType.ec_datatype.ECT_INTEGER64.intValue())
                || (ecDataType == SoemEtherCATType.ec_datatype.ECT_TIME_OF_DAY.intValue())
                || (ecDataType == SoemEtherCATType.ec_datatype.ECT_TIME_DIFFERENCE.intValue())) {
            return SdoDataType.UINT64;
        }
        if (ecDataType == SoemEtherCATType.ec_datatype.ECT_REAL32.intValue()) {
            return SdoDataType.FLOAT32;
        }
        if ((ecDataType == SoemEtherCATType.ec_datatype.ECT_VISIBLE_STRING.intValue())
                || (ecDataType == SoemEtherCATType.ec_datatype.ECT_UNICODE_STRING.intValue())) {
            return SdoDataType.STRING;
        }
        return switch (bitLength) {
            case 8 -> SdoDataType.UINT8;
            case 16 -> SdoDataType.UINT16;
            case 32 -> SdoDataType.UINT32;
            case 64 -> SdoDataType.UINT64;
            default -> SdoDataType.RAW_HEX;
        };
    }

    static String diagnoseProbeResultDetailed(SoemDiagnostics.SoemAdapterProbeResult result) {
        String base = diagnoseProbeResult(result);
        if ((result == null) || (result.initOk() && (result.configInitResult() > 0))) {
            return base;
        }
        if (!result.initOk()) {
            return base + "\n" + I18n.get("soem.monitor.probe.hints.initFailed");
        }
        int r = result.configInitResult();
        if (r == SoemEtherCATType.EC_NOFRAME) {
            return base + "\n" + I18n.get("soem.monitor.probe.hints.noFrame");
        }
        if (r == 0) {
            return base + "\n" + I18n.get("soem.monitor.probe.hints.wkcZero");
        }
        return base;
    }

    static String buildDiagnosticReportJson(
            SoemDiagnostics.SoemBusSnapshot bus,
            List<AdapterEntry> adapters,
            List<SoemDiagnostics.SoemEscErrorCounters> escCounters,
            String slaveInfoJson,
            List<DiagnosticEvent> events,
            long wkcDrops,
            double rxFps) {
        return buildDiagnosticReportJson(
                bus, null, null, adapters, escCounters, slaveInfoJson, events, wkcDrops, rxFps);
    }

    static String buildDiagnosticReportJson(
            SoemDiagnostics.SoemBusSnapshot bus,
            SoemDiagnostics.SoemBusSnapshot lastRunningBus,
            String lastRunningTime,
            List<AdapterEntry> adapters,
            List<SoemDiagnostics.SoemEscErrorCounters> escCounters,
            String slaveInfoJson,
            List<DiagnosticEvent> events,
            long wkcDrops,
            double rxFps) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("generated", DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss").format(LocalDateTime.now()));
        root.put("summary", buildSummaryMap(bus, wkcDrops, rxFps, true));
        if ((bus != null) && !bus.running() && (lastRunningBus != null)) {
            Map<String, Object> lastSummary = buildSummaryMap(lastRunningBus, wkcDrops, rxFps, false);
            if ((lastRunningTime != null) && !lastRunningTime.isBlank()) {
                lastSummary.put("captured", lastRunningTime);
            }
            root.put("lastRunningSummary", lastSummary);
            root.put("lastRunningSlaves", lastRunningBus.slaves());
        }
        root.put("adapters", (adapters != null) ? adapters : List.of());
        root.put("slaves", (bus != null) ? bus.slaves() : List.of());
        root.put("escErrorCounters", (escCounters != null) ? escCounters : List.of());
        JsonObject parsedDetails = parseJsonObject(slaveInfoJson);
        if (parsedDetails != null) {
            root.put("slaveDetails", parsedDetails);
        }
        root.put("events", (events != null) ? events : List.of());

        Gson prettyGson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
        return prettyGson.toJson(root);
    }

    private static Map<String, Object> buildSummaryMap(
            SoemDiagnostics.SoemBusSnapshot bus,
            long wkcDrops,
            double rxFps,
            boolean includeLiveCounters) {
        Map<String, Object> summary = new LinkedHashMap<>();
        if (bus != null) {
            summary.put("loaded", bus.loaded());
            summary.put("running", bus.running());
            summary.put("version", bus.version());
            summary.put("masterState", formatEcState(bus.masterState()));
            summary.put("primaryInterface", bus.primaryInterface());
            summary.put("secondaryInterface", bus.secondaryInterface());
            summary.put("slaveCount", bus.slaveCount());
            summary.put("wkc", bus.wkc());
            summary.put("expectedWkc", bus.expectedWkc());
            if (includeLiveCounters) {
                summary.put("wkcDrops", wkcDrops);
            }
            summary.put("cycleTimeNs", bus.cycleTimeNs());
            summary.put("dcTimeNs", bus.dcTimeNs());
            summary.put("rxFrameCount", bus.rxFrameCount());
            if (includeLiveCounters) {
                summary.put("rxFps", Math.round(rxFps * 10.0) / 10.0);
            }
            summary.put("hasError", bus.hasError());
            summary.put("doCheckState", bus.doCheckState());
            summary.put("overlappedMode", bus.overlappedMode());
            summary.put("packedMode", bus.packedMode());
            summary.put("busHasDc", bus.busHasDc());
            summary.put("totalOutputBytes", bus.totalOutputBytes());
            summary.put("totalInputBytes", bus.totalInputBytes());
            summary.put("totalEbusCurrent", bus.totalEbusCurrent());
        }
        return summary;
    }

    private static int bitsToBytes(int bits) {
        return (bits <= 0) ? 0 : ((bits + 7) / 8);
    }

    private static JsonObject parseJsonObject(String json) {
        if (json == null) {
            return null;
        }
        String trimmed = json.trim();
        if (trimmed.isEmpty() || "null".equals(trimmed)) {
            return null;
        }
        try {
            JsonElement element = JsonParser.parseString(trimmed);
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (JsonSyntaxException ex) {
            return null;
        }
    }

    private static JsonObject asObject(JsonElement el) {
        return ((el != null) && el.isJsonObject()) ? el.getAsJsonObject() : null;
    }

    private static JsonArray asArray(JsonElement el) {
        return ((el != null) && el.isJsonArray()) ? el.getAsJsonArray() : null;
    }

    private static String asString(JsonElement el, String fallback) {
        if ((el == null) || el.isJsonNull() || !el.isJsonPrimitive()) {
            return fallback;
        }
        return el.getAsString();
    }

    private static int asInt(JsonElement el, int fallback) {
        if ((el == null) || el.isJsonNull() || !el.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return el.getAsInt();
        } catch (NumberFormatException | UnsupportedOperationException ex) {
            return fallback;
        }
    }

    private static long asLong(JsonElement el, long fallback) {
        if ((el == null) || el.isJsonNull() || !el.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return el.getAsLong();
        } catch (NumberFormatException | UnsupportedOperationException ex) {
            return fallback;
        }
    }
}
