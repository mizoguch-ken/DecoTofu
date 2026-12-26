package ken.mizoguch.soem;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.event.EventListenerList;
import jnr.ffi.Memory;
import jnr.ffi.Pointer;
import jnr.ffi.Struct;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Soem} ABI introspection, mode toggles, DC sync, error/WKC queries,
 * Complete Access SDO overloads, and {@code ec_stop} / {@code ec_wait_thread} shutdown fallback.
 */
class SoemTest {

    private static jnr.ffi.Runtime systemRuntime() {
        return jnr.ffi.Runtime.getSystemRuntime();
    }

    private static SoemEtherCATMain.ecx_contextt allocateContext(jnr.ffi.Runtime runtime) {
        SoemEtherCATMain.ecx_contextt context = new SoemEtherCATMain.ecx_contextt(runtime);
        Pointer mem = Memory.allocateDirect(runtime, (int) context.expectedByteSize(), true);
        context.useMemory(mem);
        return context.register();
    }

    private static SoemEtherCAT.ecx_parcelt allocateParcel(jnr.ffi.Runtime runtime,
            SoemEtherCATMain.ecx_contextt context) {
        SoemEtherCAT.ecx_parcelt parcel = new SoemEtherCAT.ecx_parcelt(runtime);
        int ptrSize = runtime.addressSize();
        Pointer mem = Memory.allocateDirect(runtime, Struct.size(parcel), true);
        mem.putPointer(0L, Struct.getMemory(context));
        mem.putPointer(2L * ptrSize, Memory.allocateDirect(runtime, Integer.BYTES, true));
        mem.putPointer(3L * ptrSize, Memory.allocateDirect(runtime, Long.BYTES, true));
        mem.putPointer(4L * ptrSize, Memory.allocateDirect(runtime, Byte.BYTES, true));
        mem.putPointer(5L * ptrSize, Memory.allocateDirect(runtime, Byte.BYTES, true));
        parcel.useMemory(mem);
        return parcel.register();
    }

    private static Object defaultPrimitiveReturn(Class<?> returnType) {
        if (returnType == boolean.class) {
            return Boolean.FALSE;
        }
        if ((returnType == byte.class) || (returnType == short.class) || (returnType == int.class)) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        return null;
    }

    @Test
    void verifyNativeAbiValidatesAllConstantsAndSizes() {
        jnr.ffi.Runtime runtime = systemRuntime();
        long expectedParcel = SoemEtherCATMain.ecx_contextt.alignedSize(new SoemEtherCAT.ecx_parcelt(runtime));
        long expectedSlave = SoemEtherCATMain.ecx_contextt.alignedSize(new SoemEtherCATMain.ec_slavet(runtime));
        long expectedGroup = SoemEtherCATMain.ecx_contextt.alignedSize(new SoemEtherCATMain.ec_groupt(runtime));
        long expectedContext = SoemEtherCATMain.ecx_contextt.expectedByteSize(runtime);

        SoemLibrary matching = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ec_max_slave" -> SoemEtherCATMain.EC_MAXSLAVE;
                    case "ec_max_group" -> SoemEtherCATMain.EC_MAXGROUP;
                    case "ec_sizeof_parcel" -> expectedParcel;
                    case "ec_sizeof_slave" -> expectedSlave;
                    case "ec_sizeof_group" -> expectedGroup;
                    case "ec_sizeof_context" -> expectedContext;
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });
        assertTrue(Soem.verifyNativeAbi(matching, runtime));

        SoemLibrary legacy = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> {
                    if ("ec_max_slave".equals(method.getName())) {
                        throw new UnsatisfiedLinkError("ec_max_slave");
                    }
                    return defaultPrimitiveReturn(method.getReturnType());
                });
        assertTrue(Soem.verifyNativeAbi(legacy, runtime));

        for (String field : new String[] {
                "ec_max_slave", "ec_max_group", "ec_sizeof_parcel",
                "ec_sizeof_slave", "ec_sizeof_group", "ec_sizeof_context"
        }) {
            SoemLibrary mismatch = (SoemLibrary) Proxy.newProxyInstance(
                    SoemLibrary.class.getClassLoader(),
                    new Class<?>[] { SoemLibrary.class },
                    (proxy, method, args) -> {
                        if (field.equals(method.getName())) {
                            return switch (method.getName()) {
                                case "ec_max_slave" -> SoemEtherCATMain.EC_MAXSLAVE + 1;
                                case "ec_max_group" -> SoemEtherCATMain.EC_MAXGROUP + 1;
                                case "ec_sizeof_parcel" -> expectedParcel + 8L;
                                case "ec_sizeof_slave" -> expectedSlave + 8L;
                                case "ec_sizeof_group" -> expectedGroup + 8L;
                                default -> expectedContext + 8L;
                            };
                        }
                        return switch (method.getName()) {
                            case "ec_max_slave" -> SoemEtherCATMain.EC_MAXSLAVE;
                            case "ec_max_group" -> SoemEtherCATMain.EC_MAXGROUP;
                            case "ec_sizeof_parcel" -> expectedParcel;
                            case "ec_sizeof_slave" -> expectedSlave;
                            case "ec_sizeof_group" -> expectedGroup;
                            case "ec_sizeof_context" -> expectedContext;
                            default -> defaultPrimitiveReturn(method.getReturnType());
                        };
                    });
            assertFalse(Soem.verifyNativeAbi(mismatch, runtime), "expected mismatch for " + field);
        }

        assertFalse(Soem.verifyNativeAbi(null, runtime));
        assertFalse(Soem.verifyNativeAbi(matching, null));
    }

    @Test
    void unloadedSoemAnswersNullOrFalseSafely() {
        Soem soem = new Soem();

        assertFalse(soem.isLoaded());
        assertFalse(soem.isRunning());
        assertNull(soem.version());
        assertNull(soem.setOverlappedMode(true));
        assertNull(soem.isOverlappedMode());
        assertNull(soem.setPackedMode(true));
        assertNull(soem.isPackedMode());
        assertNull(soem.enableCyclicMailbox(1));
        assertNull(soem.dcsync0(1, true, 1000L, 0));
        assertNull(soem.dcsync01(1, true, 1000L, 2000L, 0));
        assertNull(soem.wkc());
        assertNull(soem.expectedWkc());
        assertNull(soem.dcTime());
        assertNull(soem.isError());
        assertNull(soem.popError());
        assertNull(soem.sdoRead(1, 0x1018, 1, true, 4));
        assertNull(soem.sdoWrite(1, 0x1018, 1, true, new byte[] { 1 }));
    }

    @Test
    void contextConfigurationDcSyncDiagnosticsAndCompleteAccessSdoWork() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        context.slavecount.set(2);
        context.grouplist[0].outputsWKC.set(1);
        context.grouplist[0].inputsWKC.set(2);
        context.DCtime.set(987654321L);
        parcel.wkc.set(4);

        List<String> calls = new ArrayList<>();
        int[] lastSdoReadCA = { -1 };
        int[] lastSdoWriteCA = { -1 };

        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> {
                    calls.add(method.getName());
                    return switch (method.getName()) {
                        case "ec_version" -> "2.0.0";
                        case "ecx_slavembxcyclic" -> 1;
                        case "ecx_dcsync0", "ecx_dcsync01" -> null;
                        case "ecx_iserror" -> SoemOsal.TRUE;
                        case "ecx_elist2string" -> "E_TEST";
                        case "ecx_SDOread" -> {
                            lastSdoReadCA[0] = ((Number) args[4]).intValue();
                            Pointer psize = (Pointer) args[5];
                            Pointer p = (Pointer) args[6];
                            psize.putInt(0, 2);
                            p.putByte(0, (byte) 0x12);
                            p.putByte(1, (byte) 0x34);
                            yield 1;
                        }
                        case "ecx_SDOwrite" -> {
                            lastSdoWriteCA[0] = ((Number) args[4]).intValue();
                            yield 1;
                        }
                        default -> defaultPrimitiveReturn(method.getReturnType());
                    };
                });

        SoemEcatThread ecatThread = new SoemEcatThread(lib, parcel, context, new Object());
        Soem soem = new Soem(lib, runtime, context, parcel, ecatThread);

        assertTrue(soem.isLoaded());
        assertFalse(soem.isRunning());
        assertEquals("2.0.0", soem.version());
        assertEquals(4, soem.wkc());
        assertEquals(4, soem.expectedWkc());
        assertEquals(987654321L, soem.dcTime());

        assertFalse(soem.isOverlappedMode());
        assertTrue(soem.setOverlappedMode(true));
        assertTrue(soem.isOverlappedMode());

        assertFalse(soem.isPackedMode());
        assertTrue(soem.setPackedMode(true));
        assertTrue(soem.isPackedMode());

        ecatThread.setPortOpenForTest(true);
        assertFalse(soem.enableCyclicMailbox(0));
        assertFalse(soem.enableCyclicMailbox(3));
        assertTrue(soem.enableCyclicMailbox(1));

        assertFalse(soem.dcsync0(0, true, 1000L, 0));
        assertFalse(soem.dcsync0(1, true, -1L, 0));
        assertTrue(soem.dcsync0(1, true, 1000000L, 250));
        assertFalse(soem.dcsync01(1, true, 1000L, -1L, 0));
        assertTrue(soem.dcsync01(2, true, 1000000L, 2000000L, -100));

        assertTrue(soem.isError());
        assertEquals("E_TEST", soem.popError());

        Byte[] readData = soem.sdoRead(1, 0x1600, 0, true, 8);
        assertArrayEquals(new Byte[] { (byte) 0x12, (byte) 0x34 }, readData);
        assertEquals(SoemOsal.TRUE, lastSdoReadCA[0]);

        assertEquals(1, soem.sdoWrite(1, 0x1600, 0, true, new byte[] { 1, 2, 3 }));
        assertEquals(SoemOsal.TRUE, lastSdoWriteCA[0]);

        assertTrue(calls.contains("ecx_dcsync0"));
        assertTrue(calls.contains("ecx_dcsync01"));
    }

    @Test
    void closePrefersEcStopAndFallsBackToEcWaitThread() {
        jnr.ffi.Runtime runtime = systemRuntime();

        SoemEtherCATMain.ecx_contextt ctx1 = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel1 = allocateParcel(runtime, ctx1);
        List<String> calls1 = new ArrayList<>();
        SoemLibrary libWithStop = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> {
                    calls1.add(method.getName());
                    if ("ec_stop".equals(method.getName())) {
                        return 1;
                    }
                    return defaultPrimitiveReturn(method.getReturnType());
                });
        Soem soem1 = new Soem(libWithStop, runtime, ctx1, parcel1,
                new SoemEcatThread(libWithStop, parcel1, ctx1, new Object()));
        assertTrue(soem1.close(null));
        assertTrue(calls1.contains("ec_stop"));
        assertFalse(calls1.contains("ec_wait_thread"));

        SoemEtherCATMain.ecx_contextt ctx2 = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel2 = allocateParcel(runtime, ctx2);
        List<String> calls2 = new ArrayList<>();
        SoemLibrary libLegacy = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> {
                    calls2.add(method.getName());
                    if ("ec_stop".equals(method.getName())) {
                        throw new UnsatisfiedLinkError("ec_stop");
                    }
                    if ("ec_wait_thread".equals(method.getName())) {
                        return 1;
                    }
                    return defaultPrimitiveReturn(method.getReturnType());
                });
        Soem soem2 = new Soem(libLegacy, runtime, ctx2, parcel2,
                new SoemEcatThread(libLegacy, parcel2, ctx2, new Object()));
        assertTrue(soem2.close(null));
        assertTrue(calls2.contains("ec_stop"));
        assertTrue(calls2.contains("ec_wait_thread"));
    }

    @Test
    void verifyNativeAbiRejectsNonSoemLibrariesWithoutLegacyFallbackSymbols() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemLibrary missingBoth = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> {
                    if ("ec_max_slave".equals(method.getName()) || "ec_nextmbxcnt".equals(method.getName())) {
                        throw new UnsatisfiedLinkError(method.getName());
                    }
                    return defaultPrimitiveReturn(method.getReturnType());
                });
        assertFalse(Soem.verifyNativeAbi(missingBoth, runtime));
    }

    @Test
    void closedPortAndBoundaryGuardsRejectInvalidCallsAndDuplicateClose() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        context.slavecount.set(1);

        int[] freeContextCalls = { 0 };
        int[] freeParcelCalls = { 0 };
        int[] closePortCalls = { 0 };
        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ec_stop" -> 1;
                    case "ecx_close" -> {
                        closePortCalls[0]++;
                        yield null;
                    }
                    case "ec_free_context" -> {
                        freeContextCalls[0]++;
                        yield null;
                    }
                    case "ec_free_parcel" -> {
                        freeParcelCalls[0]++;
                        yield null;
                    }
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        SoemEcatThread ecatThread = new SoemEcatThread(lib, parcel, context, new Object());
        Soem soem = new Soem(lib, runtime, context, parcel, ecatThread);

        // Port closed: all operational calls must be rejected without touching native SDO/DC calls
        assertNull(soem.sdoRead(1, 0x1018, 1, false, 4));
        assertNull(soem.sdoWrite(1, 0x1018, 1, false, new byte[] { 1 }));
        assertNull(soem.slaveinfo(false, false));
        assertFalse(soem.dcsync0(1, true, 1000L, 0));
        assertFalse(soem.dcsync01(1, true, 1000L, 2000L, 0));
        assertFalse(soem.enableCyclicMailbox(1));
        assertFalse(soem.start("if0", null, 0L, null));

        // Open port still guards slave==0, cyclTime0==0, and negative cyclTime1
        ecatThread.setPortOpenForTest(true);
        assertNull(soem.sdoRead(0, 0x1018, 1, false, 4));
        assertNull(soem.sdoWrite(0, 0x1018, 1, false, new byte[] { 1 }));
        assertFalse(soem.dcsync01(1, true, 0L, 1000L, 0));
        assertFalse(soem.dcsync01(1, true, 1000L, -1L, 0));

        assertTrue(soem.close(null));
        assertTrue(soem.close(null));
        assertEquals(1, closePortCalls[0]);
        assertEquals(1, freeContextCalls[0]);
        assertEquals(1, freeParcelCalls[0]);
    }

    @Test
    void ecatThreadInitRejectsIoMapOverflowAndInitFailResetsSlaveCount() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        Pointer ioMap = Memory.allocateDirect(runtime, 64, true);

        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ecx_init", "ecx_config_init" -> {
                        context.slavecount.set(2);
                        yield 1;
                    }
                    case "ecx_config_map_group" -> 128; // exceeds 64-byte buffer
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        SoemEcatThread ecatThread = new SoemEcatThread(lib, parcel, context, new Object());
        assertFalse(ecatThread.init("if0", null, ioMap, 64L));
        assertEquals(0, context.slavecount.get());
        assertFalse(ecatThread.isPortOpen());
    }

    @Test
    void busSnapshotAndReadSlavePdoBytesReturnTelemetrySafely() {
        SoemDiagnostics.SoemBusSnapshot unloaded = new Soem().busSnapshot();
        assertFalse(unloaded.loaded());
        assertFalse(unloaded.running());
        assertTrue(unloaded.slaves().isEmpty());

        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        Pointer ioMap = Memory.allocateDirect(runtime, 64, true);

        context.slavecount.set(2);
        context.slavelist[0].state.set(SoemEtherCATType.ec_state.EC_STATE_OPERATIONAL.intValue());
        context.slavelist[0].Ebuscurrent.set((short) 350);
        context.grouplist[0].outputsWKC.set(1);
        context.grouplist[0].inputsWKC.set(1);
        context.grouplist[0].Obytes.set(2L);
        context.grouplist[0].Ibytes.set(3L);
        context.grouplist[0].hasdc.set((short) SoemOsal.TRUE);
        context.grouplist[0].docheckstate.set((short) SoemOsal.FALSE);
        context.DCtime.set(123456789L);
        context.port.stack.rxcnt.set(4242L);
        context.ecaterror.set((short) SoemOsal.FALSE);
        parcel.wkc.set(3);
        parcel.cycletime.set(1_000_000L);

        Pointer outBuf = Memory.allocateDirect(runtime, 4, true);
        outBuf.putByte(0, (byte) 0xA5);
        outBuf.putByte(1, (byte) 0x5A);
        Pointer inBuf = Memory.allocateDirect(runtime, 4, true);
        inBuf.putByte(0, (byte) 0x12);
        inBuf.putByte(1, (byte) 0x34);
        inBuf.putByte(2, (byte) 0x56);

        context.slavelist[1].name.set("EL2008");
        context.slavelist[1].state.set(SoemEtherCATType.ec_state.EC_STATE_OPERATIONAL.intValue());
        context.slavelist[1].configadr.set(0x1001);
        context.slavelist[1].aliasadr.set(7);
        context.slavelist[1].eep_man.set(0x00000002L);
        context.slavelist[1].eep_id.set(0x07D83052L);
        context.slavelist[1].eep_rev.set(0x00100000L);
        context.slavelist[1].Obits.set(16);
        context.slavelist[1].Ostartbit.set((short) 0);
        context.slavelist[1].outputs.set(outBuf);
        context.slavelist[1].Ibits.set(24);
        context.slavelist[1].Istartbit.set((short) 0);
        context.slavelist[1].inputs.set(inBuf);
        context.slavelist[1].hasdc.set((short) 1);
        context.slavelist[1].pdelay.set(250);
        context.slavelist[1].parent.set(0);
        context.slavelist[1].parentport.set((short) 0);
        context.slavelist[1].activeports.set((short) 0x03);
        context.slavelist[1].Ebuscurrent.set((short) 120);
        context.slavelist[1].mbx_proto.set(SoemEtherCATMain.ECT_MBXPROT_COE);

        context.slavelist[2].name.set("EL1008");
        context.slavelist[2].state.set(SoemEtherCATType.ec_state.EC_STATE_SAFE_OP.intValue());
        context.slavelist[2].ALstatuscode.set(0x001E);
        context.slavelist[2].configadr.set(0x1002);

        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ec_version" -> "2.0.0";
                    case "ec_ALstatuscode2string" -> (((Number) args[0]).intValue() == 0x001E)
                            ? "Invalid Input Configuration"
                            : "No error";
                    case "ecx_init", "ecx_config_init" -> 2;
                    case "ecx_config_map_group" -> 5;
                    case "ecx_statecheck" -> ((Number) args[2]).intValue();
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        SoemEcatThread ecatThread = new SoemEcatThread(lib, parcel, context, new Object());
        assertTrue(ecatThread.init("eth0", null, ioMap, 64L));
        Soem soem = new Soem(lib, runtime, context, parcel, ecatThread);

        SoemDiagnostics.SoemBusSnapshot snap = soem.busSnapshot();
        assertTrue(snap.loaded());
        assertTrue(snap.running());
        assertEquals("2.0.0", snap.version());
        assertEquals(2, snap.slaveCount());
        assertEquals(3, snap.wkc());
        assertEquals(3, snap.expectedWkc());
        assertEquals(1_000_000L, snap.cycleTimeNs());
        assertEquals(123456789L, snap.dcTimeNs());
        assertEquals(4242L, snap.rxFrameCount());
        assertEquals(2, snap.totalOutputBytes());
        assertEquals(3, snap.totalInputBytes());
        assertEquals(350, snap.totalEbusCurrent());
        assertTrue(snap.busHasDc());
        assertEquals(2, snap.slaves().size());

        SoemDiagnostics.SoemSlaveSnapshot s1 = snap.slaves().get(0);
        assertEquals("EL2008", s1.name());
        assertEquals(0x1001, s1.configAddress());
        assertEquals(7, s1.aliasAddress());
        assertEquals(250, s1.propagationDelay());
        assertEquals("No error", s1.alStatusText());

        SoemDiagnostics.SoemSlaveSnapshot s2 = snap.slaves().get(1);
        assertEquals(0x001E, s2.alStatusCode());
        assertEquals("Invalid Input Configuration", s2.alStatusText());

        assertArrayEquals(new byte[] { (byte) 0xA5, (byte) 0x5A }, soem.readSlaveOutputsBytes(1));
        assertArrayEquals(new byte[] { 0x12, 0x34, 0x56 }, soem.readSlaveInputsBytes(1));
        assertArrayEquals(new byte[0], soem.readSlaveInputsBytes(2));
        assertNull(soem.readSlaveInputsBytes(0));
        assertNull(soem.readSlaveInputsBytes(3));
    }

    @Test
    void escErrorCountersReadResetAndStateRecoveryOperateSafely() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        context.slavecount.set(2);
        context.slavelist[1].name.set("Slave1");
        context.slavelist[1].configadr.set(0x1001);
        context.slavelist[1].state.set(SoemEtherCATType.ec_state.EC_STATE_SAFE_OP.intValue());
        context.slavelist[2].name.set("Slave2");
        context.slavelist[2].configadr.set(0x1002);

        List<String> calls = new ArrayList<>();
        int[] lastBwrLen = { -1 };
        int[] lastFpwrAdp = { -1 };

        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> {
                    calls.add(method.getName());
                    return switch (method.getName()) {
                        case "ecx_FPRD" -> {
                            int adp = ((Number) args[1]).intValue();
                            int ado = ((Number) args[2]).intValue();
                            Pointer buf = (Pointer) args[4];
                            assertEquals(SoemEtherCATType.ECT_REG_RXERR, ado);
                            if (adp == 0x1001) {
                                buf.putByte(0, (byte) 2);  // invalid P0
                                buf.putByte(1, (byte) 3);  // rxErr P0
                                buf.putByte(2, (byte) 1);  // invalid P1
                                buf.putByte(8, (byte) 4);  // fwdErr P0
                                buf.putByte(12, (byte) 5); // EPU
                                buf.putByte(13, (byte) 6); // PDI
                                buf.putByte(16, (byte) 7); // lostLink P0
                                yield 1;
                            }
                            yield 0; // simulate slave 2 no answer
                        }
                        case "ecx_BWR" -> {
                            lastBwrLen[0] = ((Number) args[3]).intValue();
                            yield 2;
                        }
                        case "ecx_FPWR" -> {
                            lastFpwrAdp[0] = ((Number) args[1]).intValue();
                            yield 1;
                        }
                        case "ecx_readstate" -> {
                            yield 1;
                        }
                        case "ecx_statecheck" -> {
                            int slave = ((Number) args[1]).intValue();
                            int req = ((Number) args[2]).intValue();
                            context.slavelist[slave].state.set(req);
                            yield req;
                        }
                        case "ecx_reconfig_slave" -> SoemEtherCATType.ec_state.EC_STATE_OPERATIONAL.intValue();
                        case "ecx_recover_slave" -> 1;
                        default -> defaultPrimitiveReturn(method.getReturnType());
                    };
                });

        SoemEcatThread ecatThread = new SoemEcatThread(lib, parcel, context, new Object());
        ecatThread.setPortOpenForTest(true);
        Soem soem = new Soem(lib, runtime, context, parcel, ecatThread);

        List<SoemDiagnostics.SoemEscErrorCounters> counters = soem.readAllEscErrorCounters();
        assertEquals(2, counters.size());
        SoemDiagnostics.SoemEscErrorCounters c1 = counters.get(0);
        assertTrue(c1.readOk());
        assertEquals(5, c1.portErrors(0));
        assertEquals(1, c1.portErrors(1));
        assertEquals(3, c1.totalInvalidFrames());
        assertEquals(3, c1.totalRxErrors());
        assertEquals(4, c1.totalForwardedErrors());
        assertEquals(5, c1.pueErr());
        assertEquals(6, c1.pdiErr());
        assertEquals(7, c1.totalLostLinks());
        assertEquals(28, c1.totalErrors());

        SoemDiagnostics.SoemEscErrorCounters c2 = counters.get(1);
        assertFalse(c2.readOk());
        assertEquals(0, c2.totalErrors());

        assertTrue(soem.resetEscErrorCounters(0));
        assertEquals(20, lastBwrLen[0]);
        assertTrue(soem.resetEscErrorCounters(1));
        assertEquals(0x1001, lastFpwrAdp[0]);
        assertFalse(soem.resetEscErrorCounters(99));

        assertTrue(soem.refreshSlaveStates());
        assertEquals(8, soem.requestSlaveState(1, 8));
        assertTrue(soem.reconfigSlave(1));
        assertTrue(soem.recoverSlave(1));
        assertFalse(soem.reconfigSlave(0));
        assertFalse(soem.recoverSlave(0));
        assertTrue(calls.contains("ecx_writestate"));
    }

    @Test
    void probeAdapterLifecycleAndMonitorListenersWork() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt tempCtx = allocateContext(runtime);
        SoemEtherCATMain.ecx_contextt mainCtx = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, mainCtx);

        int[] closeCalls = { 0 };
        int[] freeCalls = { 0 };
        int[] initResult = { 1 };
        int[] cfgResult = { 1 };

        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ec_malloc_context" -> tempCtx;
                    case "ecx_init" -> initResult[0];
                    case "ecx_config_init" -> {
                        SoemEtherCATMain.ecx_contextt ctx = (SoemEtherCATMain.ecx_contextt) args[0];
                        if (cfgResult[0] > 0) {
                            ctx.slavecount.set(1);
                            ctx.slavelist[1].name.set("FoundSlave");
                            ctx.slavelist[1].configadr.set(0x1001);
                            ctx.slavelist[1].state.set(2);
                        } else {
                            ctx.slavecount.set(0);
                        }
                        yield cfgResult[0];
                    }
                    case "ecx_config_map_group" -> 4;
                    case "ecx_statecheck" -> ((Number) args[2]).intValue();
                    case "ecx_close" -> {
                        closeCalls[0]++;
                        yield null;
                    }
                    case "ec_free_context" -> {
                        freeCalls[0]++;
                        yield null;
                    }
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        SoemEcatThread ecatThread = new SoemEcatThread(lib, parcel, mainCtx, new Object());
        Soem soem = new Soem(lib, runtime, mainCtx, parcel, ecatThread);

        SoemDiagnostics.SoemAdapterProbeResult okProbe = soem.probeAdapter("\\Device\\NPF_TEST");
        assertNotNull(okProbe);
        assertTrue(okProbe.initOk());
        assertEquals(1, okProbe.configInitResult());
        assertEquals(1, okProbe.discoveredSlaves().size());
        assertEquals("FoundSlave", okProbe.discoveredSlaves().get(0).name());
        assertEquals(1, closeCalls[0]);
        assertEquals(1, freeCalls[0]);

        initResult[0] = 0;
        SoemDiagnostics.SoemAdapterProbeResult failedInit = soem.probeAdapter("\\Device\\NPF_BAD");
        assertNotNull(failedInit);
        assertFalse(failedInit.initOk());
        assertEquals(1, closeCalls[0]); // not closed if ecx_init failed
        assertEquals(2, freeCalls[0]);

        SoemPluginListener listener = (SoemPluginListener) Proxy.newProxyInstance(
                SoemPluginListener.class.getClassLoader(),
                new Class<?>[] { SoemPluginListener.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "MockSoemPluginListener";
                    default -> null;
                });
        soem.addMonitorListener(listener);
        initResult[0] = 1;
        assertTrue(ecatThread.init("\\Device\\NPF_TEST", null, Memory.allocateDirect(runtime, 64, true), 64L));
        assertTrue(soem.setNotifyCheck(false));
        soem.removeMonitorListener(listener);
        assertFalse(soem.setNotifyCheck(false));

        assertNull(soem.probeAdapter("\\Device\\NPF_TEST"));
    }

    @Test
    void escRegisterReadWriteAndPopAllErrorsOperateSafely() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        context.slavecount.set(1);
        context.slavelist[1].configadr.set(0x1001);

        byte[][] written = { null };
        int[] errCount = { 2 };

        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ecx_FPRD" -> {
                        int adp = ((Number) args[1]).intValue();
                        int ado = ((Number) args[2]).intValue();
                        Pointer buf = (Pointer) args[4];
                        if ((adp == 0x1001) && (ado == 0x0110)) {
                            buf.putByte(0, (byte) 0x15);
                            buf.putByte(1, (byte) 0x33);
                            yield 1;
                        }
                        yield 0;
                    }
                    case "ecx_FPWR" -> {
                        int len = ((Number) args[3]).intValue();
                        Pointer buf = (Pointer) args[4];
                        byte[] copy = new byte[len];
                        buf.get(0, copy, 0, len);
                        written[0] = copy;
                        yield 1;
                    }
                    case "ecx_iserror" -> (errCount[0] > 0) ? SoemOsal.TRUE : SoemOsal.FALSE;
                    case "ecx_elist2string" -> {
                        errCount[0]--;
                        yield "  SOEM Err " + (2 - errCount[0]) + "  ";
                    }
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        SoemEcatThread ecatThread = new SoemEcatThread(lib, parcel, context, new Object());
        ecatThread.setPortOpenForTest(true);
        Soem soem = new Soem(lib, runtime, context, parcel, ecatThread);

        SoemDiagnostics.SoemEscRegisterSnapshot snap = soem.readEscRegister(1, 0x0110, 2);
        assertNotNull(snap);
        assertTrue(snap.readOk());
        assertEquals(1, snap.wkc());
        assertEquals(0x1001, snap.configAddress());
        assertArrayEquals(new byte[] { 0x15, 0x33 }, snap.data());
        byte[] mutated = snap.data();
        mutated[0] = 0;
        assertEquals((byte) 0x15, snap.data()[0]);

        SoemDiagnostics.SoemEscRegisterSnapshot miss = soem.readEscRegister(1, 0x0999, 2);
        assertNotNull(miss);
        assertFalse(miss.readOk());
        assertEquals(0, miss.data().length);

        assertNull(soem.readEscRegister(0, 0x0110, 2));
        assertNull(soem.readEscRegister(1, -1, 2));
        assertNull(soem.readEscRegister(1, 0x10000, 2));
        assertNull(soem.readEscRegister(1, 0x0110, 0));
        assertNull(soem.readEscRegister(1, 0x0110, 65));

        assertEquals(1, soem.writeEscRegister(1, 0x0420, new byte[] { 0x10, 0x20 }));
        assertArrayEquals(new byte[] { 0x10, 0x20 }, written[0]);
        assertNull(soem.writeEscRegister(1, 0x0420, null));
        assertNull(soem.writeEscRegister(1, 0x0420, new byte[0]));
        assertNull(soem.writeEscRegister(1, 0x0420, new byte[65]));

        assertEquals(List.of("SOEM Err 1", "SOEM Err 2"), soem.popAllErrors(10));
        assertTrue(soem.popAllErrors(10).isEmpty());
    }

    @Test
    void readSlaveObjectDictionaryDecodesCoeAndGuardsNonCoe() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        context.slavecount.set(2);
        context.slavelist[1].mbx_proto.set(SoemEtherCATMain.ECT_MBXPROT_COE);
        context.slavelist[2].mbx_proto.set(0);

        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ecx_readODlist" -> {
                        SoemEtherCATCoE.ec_ODlistt od = (SoemEtherCATCoE.ec_ODlistt) args[2];
                        od.Entries.set(2);
                        od.Index[0].set(0x1008);
                        od.ObjectCode[0].set(0x0007); // VAR
                        od.MaxSub[0].set(0);
                        od.Name[0].set("Device Name");
                        od.Index[1].set(0x1018);
                        od.ObjectCode[1].set(0x0009); // RECORD
                        od.MaxSub[1].set(1);
                        od.Name[1].set("Identity");
                        yield 1;
                    }
                    case "ecx_readODdescription" -> 1;
                    case "ecx_readOE" -> {
                        int item = ((Number) args[1]).intValue();
                        SoemEtherCATCoE.ec_OElistt oe = (SoemEtherCATCoE.ec_OElistt) args[3];
                        if (item == 0) {
                            oe.DataType[0].set(SoemEtherCATType.ec_datatype.ECT_VISIBLE_STRING.intValue());
                            oe.BitLength[0].set(64);
                            oe.ObjAccess[0].set(0x0007);
                            oe.Name[0].set("Device Name");
                        } else if (item == 1) {
                            oe.DataType[0].set(SoemEtherCATType.ec_datatype.ECT_UNSIGNED8.intValue());
                            oe.BitLength[0].set(8);
                            oe.ObjAccess[0].set(0x0007);
                            oe.Name[0].set("SubIndex 000");
                            oe.DataType[1].set(SoemEtherCATType.ec_datatype.ECT_UNSIGNED32.intValue());
                            oe.BitLength[1].set(32);
                            oe.ObjAccess[1].set(0x0007);
                            oe.Name[1].set("Vendor ID");
                        }
                        yield 1;
                    }
                    case "ecx_SDOread" -> {
                        int index = ((Number) args[2]).intValue();
                        int sub = ((Number) args[3]).intValue();
                        Pointer psize = (Pointer) args[5];
                        Pointer p = (Pointer) args[6];
                        if ((index == 0x1018) && (sub == 0)) {
                            psize.putInt(0, 1);
                            p.putByte(0, (byte) 1);
                            yield 1;
                        }
                        yield 0;
                    }
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        SoemEcatThread ecatThread = new SoemEcatThread(lib, parcel, context, new Object());
        ecatThread.setPortOpenForTest(true);
        Soem soem = new Soem(lib, runtime, context, parcel, ecatThread);

        List<SoemDiagnostics.SoemOdEntry> od = soem.readSlaveObjectDictionary(1);
        assertEquals(3, od.size());
        assertEquals(0x1008, od.get(0).index());
        assertEquals("VISIBLE_STR(64)", od.get(0).dataTypeName());
        assertEquals("R_R_R_", od.get(0).accessType());

        assertEquals(0x1018, od.get(2).index());
        assertEquals(1, od.get(2).subIndex());
        assertEquals("UNSIGNED32", od.get(2).dataTypeName());
        assertEquals("Vendor ID", od.get(2).entryName());

        assertTrue(soem.readSlaveObjectDictionary(2).isEmpty());
        assertTrue(soem.readSlaveObjectDictionary(0).isEmpty());
    }

    @Test
    void computeExpectedWkcCompensatesForBitOnlyInputWithMailbox() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        context.slavecount.set(1);
        context.grouplist[0].nsegments.set(1);
        context.grouplist[0].blockLRW.set(0);
        context.grouplist[0].outputsWKC.set(1);
        context.grouplist[0].inputsWKC.set(2); // SOEM double-count when Ibits < 8 & mbx_l > 0

        SoemEtherCATMain.ec_slavet sl = context.slavelist[1];
        sl.Obits.set(8);
        sl.Obytes.set(1);
        sl.Ibits.set(2);
        sl.Ibytes.set(0);
        sl.mbx_l.set(128);
        sl.FMMU[2].FMMUactive.set(1);
        sl.FMMU[2].PhysStart.set(0x080D);

        assertEquals(3, Soem.computeExpectedWkc(context, 0));

        // Already-fixed SOEM inputsWKC == 1 still yields 3
        context.grouplist[0].inputsWKC.set(1);
        assertEquals(3, Soem.computeExpectedWkc(context, 0));

        // blockLRW separates reads and writes -> raw sum preserved
        context.grouplist[0].inputsWKC.set(2);
        context.grouplist[0].blockLRW.set(1);
        assertEquals(4, Soem.computeExpectedWkc(context, 0));

        // Normal byte-aligned slave (Ibits=16, Ibytes=2) left untouched
        context.grouplist[0].blockLRW.set(0);
        sl.Ibits.set(16);
        sl.Ibytes.set(2);
        context.grouplist[0].inputsWKC.set(1);
        assertEquals(3, Soem.computeExpectedWkc(context, 0));
    }

    @Test
    void ecatCheckCapturesAlStatusBeforeAckAndThrottlesSafeOpRetries() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        context.slavecount.set(1);
        context.slavelist[1].group.set(0);

        AtomicInteger writeCount = new AtomicInteger();
        AtomicInteger warnCount = new AtomicInteger();
        AtomicInteger capturedAlCode = new AtomicInteger();
        String[] capturedAlText = new String[1];
        List<Integer> statesWritten = new ArrayList<>();

        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ec_ALstatuscode2string" -> (((Number) args[0]).intValue() == 0x001B)
                            ? "Sync manager watchdog"
                            : "No error";
                    case "ecx_writestate" -> {
                        writeCount.incrementAndGet();
                        statesWritten.add(context.slavelist[1].state.get());
                        yield 1;
                    }
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        EventListenerList listeners = new EventListenerList();
        listeners.add(SoemPluginListener.class, new SoemPluginListener() {
            @Override
            public void errorSafeOpErrorSoemEcatCheck(int slave) {
                fail("3-arg errorSafeOpErrorSoemEcatCheck should be invoked");
            }

            @Override
            public void errorSafeOpErrorSoemEcatCheck(int slave, int alStatusCode, String alStatusText) {
                capturedAlCode.set(alStatusCode);
                capturedAlText[0] = alStatusText;
            }

            @Override
            public void errorLostSoemEcatCheck(int slave) {
            }

            @Override
            public void warningSafeOpSoemEcatCheck(int slave) {
                warnCount.incrementAndGet();
            }

            @Override
            public void messageReconfiguredSoemEcatCheck(int slave) {
            }

            @Override
            public void messageRecoveredSoemEcatCheck(int slave) {
            }

            @Override
            public void messageFoundSoemEcatCheck(int slave) {
            }

            @Override
            public void messageAllSlavesResumedOperationalSoemEcatCheck() {
            }
        });

        AtomicLong clockNs = new AtomicLong(1_000_000_000L);
        SoemEcatCheck check = new SoemEcatCheck(listeners, lib, parcel, context, new Object());
        check.setNanoClockForTest(clockNs::get);
        check.setNotifyCheck(true);
        check.setExpectedWKC(3);
        check.init();

        int safeOp = SoemEtherCATType.ec_state.EC_STATE_SAFE_OP.intValue();
        int safeOpError = safeOp + SoemEtherCATType.ec_state.EC_STATE_ERROR.intValue();
        int safeOpAck = safeOp + SoemEtherCATType.ec_state.EC_STATE_ACK.intValue();
        int operational = SoemEtherCATType.ec_state.EC_STATE_OPERATIONAL.intValue();

        // 1. SAFE-OP + ERROR captures ALstatuscode before ACK is written
        parcel.wkc.set(1);
        context.slavelist[1].state.set(safeOpError);
        context.slavelist[1].ALstatuscode.set(0x001B);
        check.checkSlaves();
        assertEquals(0x001B, capturedAlCode.get());
        assertEquals("Sync manager watchdog", capturedAlText[0]);
        assertEquals(1, writeCount.get());
        assertEquals(safeOpAck, statesWritten.get(0));

        // 2. First SAFE-OP emits warning + write immediately
        context.slavelist[1].state.set(safeOp);
        check.checkSlaves();
        assertEquals(1, warnCount.get());
        assertEquals(2, writeCount.get());

        // 3. After 20 ms: both warning and write are throttled
        clockNs.addAndGet(20_000_000L);
        context.slavelist[1].state.set(safeOp);
        check.checkSlaves();
        assertEquals(1, warnCount.get());
        assertEquals(2, writeCount.get());

        // 4. After 120 ms total (>= 100 ms): write retries, warning stays throttled (< 1000 ms)
        clockNs.addAndGet(100_000_000L);
        context.slavelist[1].state.set(safeOp);
        check.checkSlaves();
        assertEquals(1, warnCount.get());
        assertEquals(3, writeCount.get());

        // 5. After 1050 ms total (>= 1000 ms): both warning and write fire again
        clockNs.addAndGet(930_000_000L);
        context.slavelist[1].state.set(safeOp);
        check.checkSlaves();
        assertEquals(2, warnCount.get());
        assertEquals(4, writeCount.get());

        // 6. Returning to OPERATIONAL resets SAFE-OP throttle immediately
        context.slavelist[1].state.set(operational);
        parcel.wkc.set(3);
        check.checkSlaves();

        clockNs.addAndGet(5_000_000L);
        parcel.wkc.set(1);
        context.slavelist[1].state.set(safeOp);
        check.checkSlaves();
        assertEquals(3, warnCount.get());
        assertEquals(5, writeCount.get());
    }

    @Test
    void shutdownRequestsInitWithErrorAckBit() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        Pointer ioMap = Memory.allocateDirect(runtime, 64, true);

        List<Integer> statesWritten = new ArrayList<>();
        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ecx_init", "ecx_config_init" -> 1;
                    case "ecx_config_map_group" -> 4;
                    case "ecx_writestate" -> {
                        statesWritten.add(context.slavelist[0].state.get());
                        yield 1;
                    }
                    case "ecx_statecheck" -> ((Number) args[2]).intValue();
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        SoemEcatThread thread = new SoemEcatThread(lib, parcel, context, new Object());
        assertTrue(thread.init("eth0", null, ioMap, 64L));
        statesWritten.clear();

        thread.shutdown();
        int expectedInitAck = SoemEtherCATType.ec_state.EC_STATE_INIT.intValue()
                + SoemEtherCATType.ec_state.EC_STATE_ACK.intValue();
        assertEquals(List.of(expectedInitAck), statesWritten);
    }

    @Test
    void po2soDelegationBypassesIoReadLockAgainstQueuedWriterAndEcatCheckIsolatesListenerErrors() throws Exception {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        context.slavecount.set(1);

        AtomicInteger dcCalls = new AtomicInteger();
        AtomicInteger reconfigEntry = new AtomicInteger();
        CountDownLatch inPo2so = new CountDownLatch(1);
        CountDownLatch fxDone = new CountDownLatch(1);

        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ec_stop" -> 1;
                    case "ecx_dcsync0" -> {
                        dcCalls.incrementAndGet();
                        yield null;
                    }
                    case "ecx_reconfig_slave" -> {
                        reconfigEntry.incrementAndGet();
                        inPo2so.countDown();
                        assertTrue(fxDone.await(5, TimeUnit.SECONDS));
                        yield SoemEtherCATType.ec_state.EC_STATE_OPERATIONAL.intValue();
                    }
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        Soem soem = new Soem(lib, runtime, context, parcel, null);
        Soem.SoemContextLock lock = soem.ecatLockForTest();
        SoemEcatThread thread = new SoemEcatThread(lib, parcel, context, lock);
        thread.setPortOpenForTest(true);
        Soem wiredSoem = new Soem(lib, runtime, context, parcel, thread);
        Soem.SoemContextLock wiredLock = wiredSoem.ecatLockForTest();

        final Thread fxSimThread = Thread.currentThread();
        wiredLock.setFxThreadCheckForTest(() -> Thread.currentThread() == fxSimThread);
        wiredLock.beginPo2soDelegation();

        CountDownLatch closeStarted = new CountDownLatch(1);
        CountDownLatch closeFinished = new CountDownLatch(1);
        AtomicReference<Throwable> workerErr = new AtomicReference<>();

        Thread reconfigThread = new Thread(() -> {
            try {
                assertTrue(wiredSoem.reconfigSlave(1));
            } catch (Throwable t) {
                workerErr.compareAndSet(null, t);
            }
        });
        reconfigThread.start();
        assertTrue(inPo2so.await(5, TimeUnit.SECONDS));

        Thread closeThread = new Thread(() -> {
            closeStarted.countDown();
            try {
                assertTrue(wiredSoem.close(null));
            } catch (Throwable t) {
                workerErr.compareAndSet(null, t);
            } finally {
                closeFinished.countDown();
            }
        });
        closeThread.start();
        assertTrue(closeStarted.await(5, TimeUnit.SECONDS));
        Thread.sleep(40);

        // Simulated FX callback executes dcsync0 while closeThread waits on ioLock_.writeLock()
        assertTrue(wiredSoem.dcsync0(1, true, 1_000_000L, 0));
        assertEquals(1, dcCalls.get());

        wiredLock.endPo2soDelegation();
        fxDone.countDown();
        reconfigThread.join(5000);
        assertTrue(closeFinished.await(5, TimeUnit.SECONDS));
        assertNull(workerErr.get());
        assertEquals(1, reconfigEntry.get());

        // Listener deduplication and runtime exception isolation
        AtomicInteger goodListenerCalls = new AtomicInteger();
        SoemPluginListener bad = safeOpListenerProxy(() -> {
            throw new IllegalStateException("listener boom");
        });
        SoemPluginListener good = safeOpListenerProxy(goodListenerCalls::incrementAndGet);
        SoemEcatThread listenerThread = new SoemEcatThread(lib, parcel, context, lock);
        listenerThread.addSoemEcatListener(bad);
        listenerThread.addSoemEcatListener(good);
        listenerThread.addSoemEcatListener(good);
        SoemEtherCATMain.ecx_contextt ctx2 = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel2 = allocateParcel(runtime, ctx2);
        ctx2.slavecount.set(1);
        ctx2.slavelist[1].group.set((short) 0);
        ctx2.slavelist[1].state.set(SoemEtherCATType.ec_state.EC_STATE_SAFE_OP.intValue());
        parcel2.wkc.set(0);
        java.util.concurrent.CopyOnWriteArrayList<SoemPluginListener> list = new java.util.concurrent.CopyOnWriteArrayList<>();
        list.addIfAbsent(bad);
        list.addIfAbsent(good);
        list.addIfAbsent(good);
        assertEquals(2, list.size());
        SoemEcatCheck isolatedCheck = new SoemEcatCheck(list, lib, parcel2, ctx2, new Object());
        isolatedCheck.setExpectedWKC(2);
        isolatedCheck.setNotifyCheck(true);
        isolatedCheck.init();
        assertDoesNotThrow(isolatedCheck::checkSlaves);
        assertEquals(1, goodListenerCalls.get());
    }

    private static SoemPluginListener safeOpListenerProxy(Runnable onWarningSafeOp) {
        return (SoemPluginListener) Proxy.newProxyInstance(
                SoemPluginListener.class.getClassLoader(),
                new Class<?>[] { SoemPluginListener.class },
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "equals" -> args != null && args.length == 1 && proxy == args[0];
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "toString" -> "SoemPluginListenerProxy@"
                                    + Integer.toHexString(System.identityHashCode(proxy));
                            default -> null;
                        };
                    }
                    if ("warningSafeOpSoemEcatCheck".equals(method.getName())) {
                        onWarningSafeOp.run();
                    }
                    return defaultPrimitiveReturn(method.getReturnType());
                });
    }

    @Test
    void closeFailsClosedAndPreservesNativeMemoryWhenEcStopCannotJoin() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt ctx = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, ctx);
        parcel.cycletime.set(1_000_000L);
        AtomicInteger freeParcelCalls = new AtomicInteger();
        AtomicInteger freeContextCalls = new AtomicInteger();
        SoemLibrary unjoinable = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ec_stop" -> -1;
                    case "ec_free_parcel" -> {
                        freeParcelCalls.incrementAndGet();
                        yield null;
                    }
                    case "ec_free_context" -> {
                        freeContextCalls.incrementAndGet();
                        yield null;
                    }
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });
        Soem soem = new Soem(unjoinable, runtime, ctx, parcel,
                new SoemEcatThread(unjoinable, parcel, ctx, new Object()));
        assertFalse(soem.close(null));
        assertEquals(0, freeParcelCalls.get());
        assertEquals(0, freeContextCalls.get());
    }

    @Test
    void ecatThreadOutRejectsOutOfBoundsSlavesAndInitFailsOnPreOpOrSafeOpFailure() {
        jnr.ffi.Runtime runtime = systemRuntime();
        SoemEtherCATMain.ecx_contextt ctx = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, ctx);
        ctx.slavecount.set(1);

        int[] stateToReturn = { SoemEtherCATType.ec_state.EC_STATE_INIT.intValue() };
        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ecx_init", "ecx_config_init", "ecx_config_map_group" -> 1;
                    case "ecx_statecheck" -> stateToReturn[0];
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        SoemEcatThread thread = new SoemEcatThread(lib, parcel, ctx, new Object());
        assertNull(thread.out(-1, 0, 1, 1));
        assertNull(thread.out(2, 0, 1, 1));
        assertNull(thread.out(ctx.slavelist.length, 0, 1, 1));

        Pointer ioMap = Memory.allocateDirect(runtime, 64, true);
        // PRE_OP failure aborts init
        assertFalse(thread.init("eth0", null, ioMap, 64));
        assertFalse(thread.isPortOpen());

        // SAFE_OP failure aborts init
        int preOp = SoemEtherCATType.ec_state.EC_STATE_PRE_OP.intValue();
        SoemLibrary safeOpFailLib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ecx_init", "ecx_config_init", "ecx_config_map_group" -> 1;
                    case "ecx_statecheck" -> ((Number) args[2]).intValue() == preOp
                            ? preOp
                            : SoemEtherCATType.ec_state.EC_STATE_INIT.intValue();
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });
        SoemEcatThread thread2 = new SoemEcatThread(safeOpFailLib, parcel, ctx, new Object());
        assertFalse(thread2.init("eth0", null, ioMap, 64));
        assertFalse(thread2.isPortOpen());
    }
}
