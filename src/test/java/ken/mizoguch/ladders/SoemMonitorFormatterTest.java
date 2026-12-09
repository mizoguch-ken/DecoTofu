package ken.mizoguch.ladders;

import java.util.List;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.SoemDiagnostics;
import ken.mizoguch.soem.SoemEtherCATType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SoemMonitorFormatterTest {

    @AfterEach
    void tearDown() {
        I18n.resetToSystemDefault();
    }

    @Test
    void parseAdaptersPreservesOrderAndHandlesInvalidInputs() {
        String json = "{\"Realtek PCIe GbE\":\"\\\\Device\\\\NPF_{94EBB6FE-7B0A-4E60-9E69-EC9E3FC53CDF}\","
                + "\"Loopback\":\"\\\\Device\\\\NPF_Loopback\"}";

        List<SoemMonitorFormatter.AdapterEntry> adapters = SoemMonitorFormatter.parseAdapters(json);
        assertNotNull(adapters);
        assertEquals(2, adapters.size());
        assertEquals(0, adapters.get(0).index());
        assertEquals("Realtek PCIe GbE", adapters.get(0).description());
        assertEquals("\\Device\\NPF_{94EBB6FE-7B0A-4E60-9E69-EC9E3FC53CDF}", adapters.get(0).name());
        assertEquals(1, adapters.get(1).index());
        assertEquals("Loopback", adapters.get(1).description());
        assertEquals("\\Device\\NPF_Loopback", adapters.get(1).name());

        List<SoemMonitorFormatter.AdapterEntry> empty = SoemMonitorFormatter.parseAdapters("{}");
        assertNotNull(empty);
        assertTrue(empty.isEmpty());

        assertNull(SoemMonitorFormatter.parseAdapters(null));
        assertNull(SoemMonitorFormatter.parseAdapters("   "));
        assertNull(SoemMonitorFormatter.parseAdapters("null"));
        assertNull(SoemMonitorFormatter.parseAdapters("[]"));
        assertNull(SoemMonitorFormatter.parseAdapters("{broken"));
    }

    @Test
    void formatJsStringLiteralEscapesBackslashesAndQuotes() {
        assertEquals(
                "\"\\\\Device\\\\NPF_{94EBB6FE-7B0A-4E60-9E69-EC9E3FC53CDF}\"",
                SoemMonitorFormatter.formatJsStringLiteral("\\Device\\NPF_{94EBB6FE-7B0A-4E60-9E69-EC9E3FC53CDF}"));
        assertEquals("\"a\\\"b\\nc\\td\\re\"", SoemMonitorFormatter.formatJsStringLiteral("a\"b\nc\td\re"));
        assertEquals("\"\"", SoemMonitorFormatter.formatJsStringLiteral(null));
    }

    @Test
    void parseSlaveInfoBuildsReadableHierarchyAcrossEnAndJa() {
        String json = """
                {
                  "InterfaceName": "eth0",
                  "SlaveCount": 2,
                  "ExpectedWKC": 3,
                  "EcatError": "Top level warning",
                  "Slavelist": [
                    {
                      "Index": 1,
                      "Name": "EL2008",
                      "OutputBits": 8,
                      "InputBits": 0,
                      "State": 8,
                      "ALStatusCode": 0,
                      "ALStatusCodeString": "No error",
                      "PropagationDelay": 120,
                      "HasDC": 1,
                      "ParentPort": 0,
                      "ActivePorts": 3,
                      "ConfigAddress": 4097,
                      "EEP_MAN": 2,
                      "EEP_ID": 131608658,
                      "EEP_REV": 1048576,
                      "MailboxWriteLength": 128,
                      "MailboxReadLength": 128,
                      "MailboxProtocols": 4,
                      "CoEDetails": 39,
                      "FoEDetails": 1,
                      "EoEDetails": 0,
                      "SoEDetails": 0,
                      "EbusCurrent": 120,
                      "BlockLRW": 0,
                      "SMlist": [
                        { "Index": 0, "StartAddress": 4096, "SMLength": 1, "SMFlags": 65536, "SMType": 3 }
                      ],
                      "FMMUlist": [
                        { "Index": 0, "LogStart": 0, "LogLength": 1, "LogStartbit": 0, "LogEndbit": 7, "PhysStart": 3840, "PhysStartBit": 0, "FMMUType": 2, "FMMUActive": 1 }
                      ],
                      "FMMU0Func": 1,
                      "FMMU1Func": 2,
                      "FMMU2Func": 0,
                      "FMMU3Func": 0,
                      "RxPDOlist": [
                        {
                          "SyncM": 2,
                          "Index": 5632,
                          "Name": "Channel 1",
                          "SIIlist": [
                            { "AbsOffset": 0, "AbsBit": 0, "ObjectIndex": 28672, "ObjectSubIndex": 1, "BitLength": 1, "ObjectDataType": "BOOLEAN", "Name": "Output" },
                            { "AbsOffset": 0, "AbsBit": 1, "ObjectIndex": 0, "ObjectSubIndex": 0, "BitLength": 7 }
                          ]
                        }
                      ],
                      "SDO": {
                        "ODlistEntries": 1,
                        "ODlist": [
                          {
                            "Index": 4096,
                            "DataType": 7,
                            "ObjectCode": 7,
                            "DataTypeName": "VAR",
                            "MaxSub": 0,
                            "Name": "Device type",
                            "OElist": [
                              { "Index": 0, "DataType": 7, "BitLength": 32, "DataTypeName": "UNSIGNED32", "ObjectAccess": 7, "AccessType": "R_R_R_", "Name": "Device type", "SDO": "0x00001389 / 5001" }
                            ]
                          }
                        ]
                      }
                    },
                    {
                      "Index": 2,
                      "Name": "DriveX",
                      "OutputBits": 16,
                      "InputBits": 32,
                      "State": 20,
                      "ALStatusCode": 30,
                      "ALStatusCodeString": "Invalid Input Configuration",
                      "HasDC": 0,
                      "TxPDOlist": [
                        {
                          "Index": 3,
                          "SIIlist": [
                            { "AbsOffset": 1, "AbsBit": 0, "ObjectIndex": 24676, "ObjectSubIndex": 0, "BitLength": 32, "ObjectDataType": "INTEGER32", "Name": "Actual Position" }
                          ]
                        }
                      ],
                      "EcatError": "Slave 2 error"
                    }
                  ]
                }
                """;

        I18n.setLanguage(I18n.LANG_EN);
        SoemMonitorFormatter.SlaveInfoSummary enSummary = SoemMonitorFormatter.parseSlaveInfo(json);
        assertNotNull(enSummary);
        assertEquals(2, enSummary.slaveCount());
        assertEquals(3, enSummary.expectedWkc());

        String enText = SoemMonitorFormatter.formatDetailTreeText(enSummary.root());
        assertTrue(enText.contains("Slave Count: 2"));
        assertTrue(enText.contains("Expected WKC: 3"));
        assertTrue(enText.contains("Slave #1: EL2008"));
        assertTrue(enText.contains("0x00000002 (2)"));
        assertTrue(enText.contains("CoE (0x0004)"));
        assertTrue(enText.contains("P0:ON P1:ON P2:OFF P3:OFF (0x03)"));
        assertTrue(enText.contains("Type=Outputs (3)"));
        assertTrue(enText.contains("0x7000:01  Output: Offset 0.0, 1 bit (BOOLEAN)"));
        assertTrue(enText.contains("(Padding)"));
        assertTrue(enText.contains("0x1000  Device type: VAR, MaxSub=0"));
        assertTrue(enText.contains("0x00001389 / 5001 [UNSIGNED32, 32 bit, R_R_R_]"));
        assertTrue(enText.contains("Slave #2: DriveX: SAFE-OP + ERROR (0x14)"));
        assertTrue(enText.contains("SM3: 1 entries"));
        assertTrue(enText.contains("0x6064:00  Actual Position: Offset 1.0, 32 bit (INTEGER32)"));
        assertFalse(enText.contains("{\""));

        I18n.setLanguage(I18n.LANG_JA);
        SoemMonitorFormatter.SlaveInfoSummary jaSummary = SoemMonitorFormatter.parseSlaveInfo(json);
        assertNotNull(jaSummary);
        String jaText = SoemMonitorFormatter.formatDetailTreeText(jaSummary.root());
        assertTrue(jaText.contains("検出スレーブ数: 2"));
        assertTrue(jaText.contains("期待 WKC: 3"));
        assertTrue(jaText.contains("スレーブ #1: EL2008"));
        assertTrue(jaText.contains("(パディング)"));

        SoemMonitorFormatter.SlaveInfoSummary sparse = SoemMonitorFormatter
                .parseSlaveInfo("{\"SlaveCount\":0,\"ExpectedWKC\":0}");
        assertNotNull(sparse);
        assertEquals(0, sparse.slaveCount());

        assertNull(SoemMonitorFormatter.parseSlaveInfo(null));
        assertNull(SoemMonitorFormatter.parseSlaveInfo("null"));
        assertNull(SoemMonitorFormatter.parseSlaveInfo("[]"));
        assertNull(SoemMonitorFormatter.parseSlaveInfo("{invalid"));
    }

    @Test
    void formatHelpersAndPlainTextRenderersWork() {
        assertEquals("NONE", SoemMonitorFormatter.formatEcState(0x00));
        assertEquals("INIT", SoemMonitorFormatter.formatEcState(0x01));
        assertEquals("PRE-OP", SoemMonitorFormatter.formatEcState(0x02));
        assertEquals("BOOT", SoemMonitorFormatter.formatEcState(0x03));
        assertEquals("SAFE-OP", SoemMonitorFormatter.formatEcState(0x04));
        assertEquals("OP", SoemMonitorFormatter.formatEcState(0x08));
        assertEquals("SAFE-OP + ERROR (0x14)", SoemMonitorFormatter.formatEcState(0x14));

        assertEquals("soem-state-op", SoemMonitorFormatter.stateStyleClass(0x08, false));
        assertEquals("soem-state-warn", SoemMonitorFormatter.stateStyleClass(0x04, false));
        assertEquals("soem-state-err", SoemMonitorFormatter.stateStyleClass(0x14, false));
        assertEquals("soem-state-err", SoemMonitorFormatter.stateStyleClass(0x08, true));

        assertEquals("AoE, CoE, FoE (0x000D)", SoemMonitorFormatter.formatMailboxProtocols(0x000D));
        assertEquals("- (0x0000)", SoemMonitorFormatter.formatMailboxProtocols(0));
        assertEquals("MbxWr (1)", SoemMonitorFormatter.formatSmType(1));
        assertEquals("Inputs (4)", SoemMonitorFormatter.formatSmType(4));

        String adaptersText = SoemMonitorFormatter.formatAdaptersText(List.of(
                new SoemMonitorFormatter.AdapterEntry(0, "NIC0", "\\Device\\NPF_0")));
        assertEquals("[0] NIC0 -> \\Device\\NPF_0", adaptersText);

        String errorsText = SoemMonitorFormatter.formatErrorsText(List.of("Err A", "Err B"));
        assertEquals("[1] Err A\n[2] Err B", errorsText);

        assertEquals("P0● P1○ P2● P3○", SoemMonitorFormatter.formatPortsVisual(0x05));
        assertEquals("-", SoemMonitorFormatter.formatCycleTime(0));
        assertEquals("500 ns", SoemMonitorFormatter.formatCycleTime(500));
        assertEquals("250.0 us", SoemMonitorFormatter.formatCycleTime(250_000));
        assertEquals("1.00 ms", SoemMonitorFormatter.formatCycleTime(1_000_000));
        assertEquals("1,234,567", SoemMonitorFormatter.formatGroupedNumber(1_234_567L));
    }

    @Test
    void processDataRowsAndHexParsersWork() {
        List<SoemMonitorFormatter.ProcessByteRow> rows = SoemMonitorFormatter.buildProcessDataRows(
                new byte[] { 0x05, (byte) 0xFF },
                new byte[] { 0x05, 0x01 });
        assertEquals(2, rows.size());

        assertEquals(0, rows.get(0).offset());
        assertEquals("0..7", rows.get(0).bitRange());
        assertEquals("0x05", rows.get(0).hex());
        assertEquals(5, rows.get(0).unsignedVal());
        assertEquals(5, rows.get(0).signedVal());
        assertEquals("0000 0101", rows.get(0).binary());
        assertFalse(rows.get(0).changed());

        assertEquals(1, rows.get(1).offset());
        assertEquals("8..15", rows.get(1).bitRange());
        assertEquals("0xFF", rows.get(1).hex());
        assertEquals(255, rows.get(1).unsignedVal());
        assertEquals(-1, rows.get(1).signedVal());
        assertEquals("1111 1111", rows.get(1).binary());
        assertTrue(rows.get(1).changed());

        assertTrue(SoemMonitorFormatter.buildProcessDataRows(null, null).isEmpty());
        assertTrue(SoemMonitorFormatter.buildProcessDataRows(new byte[0], null).isEmpty());

        assertEquals(0x1018, SoemMonitorFormatter.parseHexOrDecInt("0x1018"));
        assertEquals(0x1018, SoemMonitorFormatter.parseHexOrDecInt("1018h"));
        assertEquals(-42, SoemMonitorFormatter.parseHexOrDecInt("-42"));
        assertNull(SoemMonitorFormatter.parseHexOrDecInt("0x"));
        assertNull(SoemMonitorFormatter.parseHexOrDecInt("abc"));
        assertEquals(0xFFFFFFFFL, SoemMonitorFormatter.parseHexOrDecLong("0xFFFFFFFF"));
    }

    @Test
    void sdoEncodeDecodeHandlesAllTypesAndValidation() {
        assertArrayEquals(new byte[] { (byte) 0xFE },
                SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.UINT8, "254"));
        assertArrayEquals(new byte[] { (byte) 0xF6 },
                SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.INT8, "-10"));
        assertArrayEquals(new byte[] { 0x34, 0x12 },
                SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.UINT16, "0x1234"));
        assertArrayEquals(new byte[] { 0x00, (byte) 0x80 },
                SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.INT16, "-32768"));
        assertArrayEquals(new byte[] { 0x10, 0x00, 0x00, (byte) 0x80 },
                SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.UINT32, "0x80000010"));
        assertArrayEquals(new byte[] { (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF },
                SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.INT32, "-1"));
        assertArrayEquals(
                new byte[] { 1, 0, 0, 0, 0, 0, 0, (byte) 0x80 },
                SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.UINT64, "0x8000000000000001"));
        assertEquals(4, SoemMonitorFormatter.encodeSdoWriteValue(
                SoemMonitorFormatter.SdoDataType.FLOAT32, "12.5").length);
        assertArrayEquals(new byte[] { 'E', 'C', 'A', 'T' },
                SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.STRING, "ECAT"));
        assertArrayEquals(new byte[] { 0x01, 0x0A, (byte) 0xFF },
                SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.RAW_HEX, "0x01, 0A FF"));
        assertArrayEquals(new byte[] { (byte) 0xDE, (byte) 0xAD },
                SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.RAW_HEX, "0xDEAD"));

        assertThrows(IllegalArgumentException.class,
                () -> SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.UINT8, "256"));
        assertThrows(IllegalArgumentException.class,
                () -> SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.INT8, "-129"));
        assertThrows(IllegalArgumentException.class,
                () -> SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.STRING, ""));
        assertThrows(IllegalArgumentException.class,
                () -> SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.RAW_HEX, "123"));
        assertThrows(IllegalArgumentException.class,
                () -> SoemMonitorFormatter.encodeSdoWriteValue(SoemMonitorFormatter.SdoDataType.FLOAT32, "NaN"));

        assertEquals("254 (0xFE)  [FE]",
                SoemMonitorFormatter.decodeSdoReadValue(SoemMonitorFormatter.SdoDataType.UINT8, new Byte[] { (byte) 0xFE }));
        assertEquals("-10 (0xF6)  [F6]",
                SoemMonitorFormatter.decodeSdoReadValue(SoemMonitorFormatter.SdoDataType.INT8, new Byte[] { (byte) 0xF6 }));
        assertEquals("4660 (0x1234)  [34 12]",
                SoemMonitorFormatter.decodeSdoReadValue(SoemMonitorFormatter.SdoDataType.UINT16, new Byte[] { 0x34, 0x12 }));
        assertEquals("305419896 (0x12345678)  [78 56 34 12]",
                SoemMonitorFormatter.decodeSdoReadValue(SoemMonitorFormatter.SdoDataType.UINT32,
                        new Byte[] { 0x78, 0x56, 0x34, 0x12 }));
        assertEquals("\"EL1008\"  [45 4C 31 30 30 38 00 00]",
                SoemMonitorFormatter.decodeSdoReadValue(SoemMonitorFormatter.SdoDataType.STRING,
                        new Byte[] { 'E', 'L', '1', '0', '0', '8', 0, 0 }));
        assertTrue(SoemMonitorFormatter.decodeSdoReadValue(SoemMonitorFormatter.SdoDataType.FLOAT32,
                new Byte[] { 0x00, 0x00, 0x48, 0x41 }).startsWith("12.5"));
        assertEquals("RAW: 01 (1 B)",
                SoemMonitorFormatter.decodeSdoReadValue(SoemMonitorFormatter.SdoDataType.UINT32, new Byte[] { 0x01 }));
    }

    @Test
    void probeDiagnosisFilterTreeAndReportWork() {
        I18n.setLanguage(I18n.LANG_EN);
        assertTrue(SoemMonitorFormatter.diagnoseProbeResult(null).contains("Probe did not run"));
        assertTrue(SoemMonitorFormatter.diagnoseProbeResult(
                new SoemDiagnostics.SoemAdapterProbeResult("eth0", false, 0, List.of())).contains("ecx_init() failed"));
        assertTrue(SoemMonitorFormatter.diagnoseProbeResult(
                new SoemDiagnostics.SoemAdapterProbeResult("eth0", true, SoemEtherCATType.EC_NOFRAME, List.of()))
                .contains("EC_NOFRAME"));
        assertTrue(SoemMonitorFormatter.diagnoseProbeResult(
                new SoemDiagnostics.SoemAdapterProbeResult("eth0", true, 0, List.of()))
                .contains("WKC = 0"));

        SoemDiagnostics.SoemSlaveSnapshot slave = new SoemDiagnostics.SoemSlaveSnapshot(
                1, "EK1100", 8, 0, "No error", false, 0x1001, 0,
                0x00000002L, 0x044C2C52L, 0x00120000L,
                0, 0, true, 120, 0, 0, 0x03, 120, 0);
        assertTrue(SoemMonitorFormatter.diagnoseProbeResult(
                new SoemDiagnostics.SoemAdapterProbeResult("eth0", true, 1, List.of(slave)))
                .contains("Detected 1 EtherCAT slave(s)"));

        SoemMonitorFormatter.SlaveInfoSummary parsed = SoemMonitorFormatter.parseSlaveInfo(
                "{\"SlaveCount\":1,\"ExpectedWKC\":3,\"Slavelist\":[{\"Index\":1,\"Name\":\"EK1100\",\"OutputBits\":0,\"InputBits\":0,\"State\":8,\"HasDC\":1,\"ConfigAddress\":4097}]}");
        assertNotNull(parsed);
        SoemMonitorFormatter.DetailNode filtered = SoemMonitorFormatter.filterDetailTree(parsed.root(), "0x1001");
        String filteredText = SoemMonitorFormatter.formatDetailTreeText(filtered);
        assertTrue(filteredText.contains("Slave #1: EK1100"));
        assertTrue(filteredText.contains("0x1001 (4097)"));
        assertFalse(filteredText.contains("Expected WKC"));

        SoemMonitorFormatter.DetailNode none = SoemMonitorFormatter.filterDetailTree(parsed.root(), "NO_MATCH_XYZ");
        assertTrue(none.children().isEmpty());

        SoemDiagnostics.SoemBusSnapshot bus = new SoemDiagnostics.SoemBusSnapshot(
                true, true, "2.0.0", "eth0", null, 8, 1, 3, 3, 1_000_000L, 999L, 5000L,
                false, false, false, false, true, 1, 2, 120, List.of(slave));
        List<SoemDiagnostics.SoemEscErrorCounters> esc = List.of(
                new SoemDiagnostics.SoemEscErrorCounters(
                        1, "EK1100", 0x1001, true,
                        1, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
        List<SoemMonitorFormatter.DiagnosticEvent> events = List.of(
                new SoemMonitorFormatter.DiagnosticEvent("12:00:00.000", "INFO", "#1", "Test event"));

        String report = SoemMonitorFormatter.buildDiagnosticReport(
                bus,
                List.of(new SoemMonitorFormatter.AdapterEntry(0, "NIC0", "eth0")),
                esc,
                null,
                events);
        assertTrue(report.contains("=== SOEM EtherCAT Diagnostic Report ==="));
        assertTrue(report.contains("Primary NIC: eth0"));
        assertTrue(report.contains("#1 EK1100"));
        assertTrue(report.contains("Total=3 | P0=1/2"));
        assertTrue(report.contains("[12:00:00.000] [INFO] [#1] Test event"));
        assertFalse(report.contains("{\""));

        String jsonReport = SoemMonitorFormatter.buildDiagnosticReportJson(
                bus,
                List.of(new SoemMonitorFormatter.AdapterEntry(0, "NIC0", "eth0")),
                esc,
                "{\"SlaveCount\":1,\"ExpectedWKC\":3}",
                events,
                2L,
                998.4);
        assertTrue(jsonReport.contains("\"wkcDrops\": 2"));
        assertTrue(jsonReport.contains("\"rxFps\": 998.4"));
        assertTrue(jsonReport.contains("\"SlaveCount\": 1"));
    }

    @Test
    void namedPdoSignalsMultiTypeEscDecodersAndCoeMappingWork() {
        String infoJson = """
                {
                  "SlaveCount": 1,
                  "Slavelist": [
                    {
                      "Index": 1,
                      "Name": "Servo",
                      "RxPDOlist": [
                        {
                          "SyncM": 2,
                          "Index": 5632,
                          "Name": "Outputs",
                          "SIIlist": [
                            { "AbsOffset": 0, "AbsBit": 0, "ObjectIndex": 28672, "ObjectSubIndex": 1, "BitLength": 1, "ObjectDataType": "BOOLEAN", "Name": "Enable" },
                            { "AbsOffset": 0, "AbsBit": 1, "ObjectIndex": 0, "ObjectSubIndex": 0, "BitLength": 7 },
                            { "AbsOffset": 1, "AbsBit": 0, "ObjectIndex": 24698, "ObjectSubIndex": 0, "BitLength": 32, "ObjectDataType": "INTEGER32", "Name": "TargetPos" }
                          ]
                        }
                      ],
                      "TxPDOlist": [
                        {
                          "SyncM": 3,
                          "Index": 6656,
                          "Name": "Inputs",
                          "SIIlist": [
                            { "AbsOffset": 0, "AbsBit": 0, "ObjectIndex": 24676, "ObjectSubIndex": 0, "BitLength": 16, "ObjectDataType": "UNSIGNED16", "Name": "Status" }
                          ]
                        }
                      ]
                    }
                  ]
                }
                """;
        List<SoemMonitorFormatter.PdoSignalEntry> sigs = SoemMonitorFormatter.parsePdoSignals(infoJson);
        assertEquals(3, sigs.size());
        assertEquals("OUT", sigs.get(0).direction());
        assertEquals(0, sigs.get(0).relBitOffset());
        assertEquals(1, sigs.get(0).bitLength());
        // Padding (7 bits) must advance relBitOffset to 8 for TargetPos
        assertEquals("OUT", sigs.get(1).direction());
        assertEquals(8, sigs.get(1).relBitOffset());
        assertEquals(32, sigs.get(1).bitLength());
        // TxPDO starts its own IN relBitOffset at 0
        assertEquals("IN", sigs.get(2).direction());
        assertEquals(0, sigs.get(2).relBitOffset());

        assertEquals("ON (1)", SoemMonitorFormatter.formatPdoSignalValue(1L, 1, "BOOLEAN"));
        assertEquals("OFF (0)", SoemMonitorFormatter.formatPdoSignalValue(0L, 1, "BOOLEAN"));
        assertEquals("-1 (0xFFFFFFFF)", SoemMonitorFormatter.formatPdoSignalValue(0xFFFFFFFFL, 32, "INTEGER32"));
        assertEquals("4660 (0x1234)", SoemMonitorFormatter.formatPdoSignalValue(0x1234L, 16, "UNSIGNED16"));
        assertTrue(SoemMonitorFormatter.formatPdoSignalValue(Float.floatToRawIntBits(12.5f) & 0xFFFFFFFFL, 32, "REAL32")
                .startsWith("12.5"));

        // Multi-type decoder (0x41480000 = 12.5f LE -> 00 00 48 41)
        SoemMonitorFormatter.PdoMultiTypeView mv = SoemMonitorFormatter.decodeMultiTypeAt(
                new byte[] { 0x00, 0x00, 0x48, 0x41 }, 0);
        assertEquals("00 00 48 41", mv.hexBytes());
        assertTrue(mv.float32().startsWith("12.5"));
        assertEquals("0 (0x0000)", mv.uint16());
        assertEquals("1095237632", mv.int32());

        SoemMonitorFormatter.PdoMultiTypeView tail = SoemMonitorFormatter.decodeMultiTypeAt(
                new byte[] { (byte) 0xFE }, 0);
        assertEquals("254 (0xFE)", tail.uint8());
        assertEquals("-2", tail.int8());
        assertEquals("-", tail.uint16());
        assertEquals("-", tail.uint32());

        // DC System Time Diff ETG.1000 sign-magnitude
        assertEquals(250, SoemMonitorFormatter.decodeDcSystemTimeDiffNs(250));
        assertEquals(-250, SoemMonitorFormatter.decodeDcSystemTimeDiffNs(0x80000000 | 250));

        // ESC register summaries
        byte[] escInfo = new byte[10];
        escInfo[0] = 0x11;
        escInfo[4] = 8;
        escInfo[5] = 8;
        escInfo[6] = 64;
        escInfo[7] = (byte) 0b00_00_11_10; // P0=EBUS P1=MII
        escInfo[8] = 0x0C; // DC + DC64
        String infoSummary = SoemMonitorFormatter.decodeEscRegisterSummary(0x0000, escInfo);
        assertTrue(infoSummary.contains("FMMUs=8"));
        assertTrue(infoSummary.contains("P0=EBUS P1=MII"));
        assertTrue(infoSummary.contains("DC=Yes, DC64=Yes"));

        byte[] dl = new byte[] { 0x15, 0x03 }; // PDI_Op + EnhLink + P0 Link UP + P0 Loop CLOSED + P0 Comm ESTAB
        String dlSummary = SoemMonitorFormatter.decodeEscRegisterSummary(0x0110, dl);
        assertTrue(dlSummary.contains("PDI_Op=YES"));
        assertTrue(dlSummary.contains("Port 0: Link=UP"));
        assertTrue(dlSummary.contains("Loop=CLOSED"));
        assertTrue(dlSummary.contains("Comm=ESTAB"));
        assertFalse(dlSummary.contains("\r"));

        byte[] wd = new byte[] { 0x01, 0x00, 0x02, 0x03 };
        String wdSummary = SoemMonitorFormatter.decodeEscRegisterSummary(0x0440, wd);
        assertTrue(wdSummary.contains("ProcessDataWD=ACTIVE"));
        assertTrue(wdSummary.contains("PD Watchdog Counter (0x0442)=2"));
        assertFalse(wdSummary.contains("\r"));

        byte[] dcTiming = new byte[34];
        dcTiming[28] = 0x10; // -16 -> 0x80000010 LE
        dcTiming[31] = (byte) 0x80;
        String dcSummary = SoemMonitorFormatter.decodeEscRegisterSummary(0x0910, dcTiming);
        assertTrue(dcSummary.contains("System Time Diff (0x092C): -16 ns"));
        assertFalse(dcSummary.contains("\r"));

        byte[] dcSync = new byte[40];
        dcSync[1] = 0x03; // Cyclic + Sync0 ON
        dcSync[32] = 0x40;
        dcSync[33] = 0x42;
        dcSync[34] = 0x0F; // 1_000_000 ns
        String syncSummary = SoemMonitorFormatter.decodeEscRegisterSummary(0x0980, dcSync);
        assertTrue(syncSummary.contains("Cyclic=ON, Sync0=ON, Sync1=OFF"));
        assertTrue(syncSummary.contains("1.00 ms"));
        assertFalse(syncSummary.contains("\r"));

        // Delta counter, CoE type map, detailed probe hints
        assertEquals("0", SoemMonitorFormatter.formatCounterWithDelta(0, 0));
        assertEquals("5 (+2)", SoemMonitorFormatter.formatCounterWithDelta(5, 2));
        assertEquals(SoemMonitorFormatter.SdoDataType.UINT32,
                SoemMonitorFormatter.mapCoeDataType(SoemEtherCATType.ec_datatype.ECT_UNSIGNED32.intValue(), 32));
        assertEquals(SoemMonitorFormatter.SdoDataType.INT16,
                SoemMonitorFormatter.mapCoeDataType(SoemEtherCATType.ec_datatype.ECT_INTEGER16.intValue(), 16));
        assertEquals(SoemMonitorFormatter.SdoDataType.STRING,
                SoemMonitorFormatter.mapCoeDataType(SoemEtherCATType.ec_datatype.ECT_VISIBLE_STRING.intValue(), 64));

        I18n.setLanguage(I18n.LANG_EN);
        String detailed = SoemMonitorFormatter.diagnoseProbeResultDetailed(
                new SoemDiagnostics.SoemAdapterProbeResult("eth0", true, SoemEtherCATType.EC_NOFRAME, List.of()));
        assertTrue(detailed.contains("EC_NOFRAME"));
        assertTrue(detailed.contains("Port 0"));
    }

    @Test
    void stoppedDiagnosticReportIncludesLastRunningSummaryAndSlaves() {
        SoemDiagnostics.SoemSlaveSnapshot slave = new SoemDiagnostics.SoemSlaveSnapshot(
                1, "SSC_Device", 8, 0, "No error", false, 0x1001, 0,
                0x0000034EL, 0L, 0L, 8, 2, true, 0, 0, 0, 0x01, 0, 0);
        SoemDiagnostics.SoemBusSnapshot lastRunning = new SoemDiagnostics.SoemBusSnapshot(
                true, true, "2.0.0", "eth0", null, 8, 1, 3, 3, 1_000_000L, 12345L, 4321L,
                false, false, false, false, true, 1, 1, 0, List.of(slave));
        SoemDiagnostics.SoemBusSnapshot stopped = new SoemDiagnostics.SoemBusSnapshot(
                true, false, "2.0.0", null, null, 0, 0, 0, 0, 0L, 0L, 0L,
                false, false, false, false, false, 0, 0, 0, List.of());
        List<SoemMonitorFormatter.DiagnosticEvent> events = List.of(
                new SoemMonitorFormatter.DiagnosticEvent("20:26:57.290", "INFO", "Master", "Stopped"));

        String report = SoemMonitorFormatter.buildDiagnosticReport(
                stopped, lastRunning, "2026-12-09 20:26:56", List.of(), List.of(), null, events);
        assertTrue(report.contains("[Master Summary]"));
        assertTrue(report.contains("Running: false"));
        assertTrue(report.contains("[Last Running Master Summary]"));
        assertTrue(report.contains("Captured: 2026-12-09 20:26:56"));
        assertTrue(report.contains("WKC / Expected: 3 / 3"));
        assertTrue(report.contains("Cycle Time: 1.00 ms"));
        assertTrue(report.contains("[Last Active Slaves]"));
        assertTrue(report.contains("#1 SSC_Device"));
        assertFalse(report.contains("\r"));

        assertEquals("-1 (EC_NOFRAME)", SoemMonitorFormatter.formatWkc(SoemEtherCATType.EC_NOFRAME));
        assertEquals("-2 (EC_OTHERFRAME)", SoemMonitorFormatter.formatWkc(SoemEtherCATType.EC_OTHERFRAME));
        assertEquals("-3 (EC_ERROR)", SoemMonitorFormatter.formatWkc(SoemEtherCATType.EC_ERROR));
        assertEquals("-5 (EC_TIMEOUT)", SoemMonitorFormatter.formatWkc(SoemEtherCATType.EC_TIMEOUT));
        assertEquals("3", SoemMonitorFormatter.formatWkc(3));

        SoemDiagnostics.SoemBusSnapshot noFrameBus = new SoemDiagnostics.SoemBusSnapshot(
                true, true, "2.0.0", "eth0", null, 8, 1, SoemEtherCATType.EC_NOFRAME, 3, 1_000_000L, 12345L, 4321L,
                false, true, false, false, true, 1, 1, 0, List.of(slave));
        List<SoemDiagnostics.SoemEscErrorCounters> esc = List.of(
                new SoemDiagnostics.SoemEscErrorCounters(
                        1, "SSC_Device", 0x1001, true, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
        String noFrameReport = SoemMonitorFormatter.buildDiagnosticReport(
                noFrameBus, List.of(), esc, null, events);
        assertTrue(noFrameReport.contains("WKC / Expected: -1 (EC_NOFRAME) / 3"));
        assertFalse(noFrameReport.contains("\r"));

        String jsonReport = SoemMonitorFormatter.buildDiagnosticReportJson(
                stopped, lastRunning, "2026-12-09 20:26:56", List.of(), List.of(), null, events, 4L, 999.0);
        assertTrue(jsonReport.contains("\"lastRunningSummary\""));
        assertTrue(jsonReport.contains("\"captured\": \"2026-12-09 20:26:56\""));
        assertTrue(jsonReport.contains("\"lastRunningSlaves\""));
        assertTrue(jsonReport.contains("\"SSC_Device\""));
    }
}
