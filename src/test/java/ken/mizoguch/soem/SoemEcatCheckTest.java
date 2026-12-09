package ken.mizoguch.soem;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import javax.swing.event.EventListenerList;
import jnr.ffi.Memory;
import jnr.ffi.Pointer;
import jnr.ffi.Struct;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for slave lost/recovery mailbox and input handling in {@link SoemEcatCheck}.
 */
class SoemEcatCheckTest {

    @Test
    void handleSlaveLostMarksLostZerosByteAlignedInputsAndParksCyclicMailbox() {
        jnr.ffi.Runtime runtime = jnr.ffi.Runtime.getSystemRuntime();
        SoemEtherCATMain.ec_slavet slave = new SoemEtherCATMain.ec_slavet(runtime);
        slave.useMemory(Memory.allocateDirect(runtime, jnr.ffi.Struct.size(slave), true));

        Pointer io = Memory.allocateDirect(runtime, 8, true);
        io.putByte(0, (byte) 0xAA);
        io.putByte(1, (byte) 0x55);
        io.putByte(2, (byte) 0xFF);
        io.putByte(3, (byte) 0x77);
        io.putByte(4, (byte) 0x99);

        slave.inputs.set(io.slice(1, 3));
        slave.Ibytes.set(3L);
        slave.Istartbit.set((short) 0);
        slave.mbxhandlerstate.set(SoemEtherCATMain.ECT_MBXH_CYCLIC);
        slave.islost.set((short) SoemOsal.FALSE);

        SoemEcatCheck.handleSlaveLost(slave);

        assertEquals(SoemOsal.TRUE, slave.islost.get());
        assertEquals(SoemEtherCATMain.ECT_MBXH_LOST, slave.mbxhandlerstate.get());
        // Slave's 3 bytes are zeroed, neighbouring bytes stay untouched
        assertEquals((byte) 0xAA, io.getByte(0));
        assertEquals((byte) 0x00, io.getByte(1));
        assertEquals((byte) 0x00, io.getByte(2));
        assertEquals((byte) 0x00, io.getByte(3));
        assertEquals((byte) 0x99, io.getByte(4));
    }

    @Test
    void handleSlaveLostLeavesBitPackedInputsAndNonCyclicMailboxUntouched() {
        jnr.ffi.Runtime runtime = jnr.ffi.Runtime.getSystemRuntime();
        SoemEtherCATMain.ec_slavet slave = new SoemEtherCATMain.ec_slavet(runtime);
        slave.useMemory(Memory.allocateDirect(runtime, jnr.ffi.Struct.size(slave), true));

        Pointer io = Memory.allocateDirect(runtime, 4, true);
        io.putByte(0, (byte) 0xF5);
        slave.inputs.set(io);
        slave.Ibytes.set(1L);
        slave.Istartbit.set((short) 2);
        slave.mbxhandlerstate.set(SoemEtherCATMain.ECT_MBXH_NONE);

        SoemEcatCheck.handleSlaveLost(slave);

        assertEquals(SoemOsal.TRUE, slave.islost.get());
        assertEquals(SoemEtherCATMain.ECT_MBXH_NONE, slave.mbxhandlerstate.get());
        assertEquals((byte) 0xF5, io.getByte(0));
    }

    @Test
    void handleSlaveLostZerosSubByteInputsWithoutDisturbingUpperBits() {
        jnr.ffi.Runtime runtime = jnr.ffi.Runtime.getSystemRuntime();
        SoemEtherCATMain.ec_slavet slave = new SoemEtherCATMain.ec_slavet(runtime);
        slave.useMemory(Memory.allocateDirect(runtime, jnr.ffi.Struct.size(slave), true));

        Pointer io = Memory.allocateDirect(runtime, 4, true);
        io.putByte(0, (byte) 0xFF);
        io.putByte(1, (byte) 0xAA);
        slave.inputs.set(io);
        slave.Ibytes.set(0L);
        slave.Ibits.set(2);
        slave.Istartbit.set((short) 0);
        slave.mbxhandlerstate.set(SoemEtherCATMain.ECT_MBXH_CYCLIC);
        slave.islost.set((short) SoemOsal.FALSE);

        SoemEcatCheck.handleSlaveLost(slave);

        assertEquals(SoemOsal.TRUE, slave.islost.get());
        assertEquals(SoemEtherCATMain.ECT_MBXH_LOST, slave.mbxhandlerstate.get());
        assertEquals((byte) 0xFC, io.getByte(0));
        assertEquals((byte) 0xAA, io.getByte(1));
    }

    @Test
    void handleSlaveSafeOpRecoveryRestoresOperationalAndCyclicMailbox() {
        jnr.ffi.Runtime runtime = jnr.ffi.Runtime.getSystemRuntime();
        SoemEtherCATMain.ec_slavet slave = new SoemEtherCATMain.ec_slavet(runtime);
        slave.useMemory(Memory.allocateDirect(runtime, jnr.ffi.Struct.size(slave), true));

        slave.state.set(SoemEtherCATType.ec_state.EC_STATE_SAFE_OP.intValue());
        slave.mbxhandlerstate.set(SoemEtherCATMain.ECT_MBXH_LOST);

        SoemEcatCheck.handleSlaveSafeOpRecovery(slave);

        assertEquals(SoemEtherCATType.ec_state.EC_STATE_OPERATIONAL.intValue(), slave.state.get());
        assertEquals(SoemEtherCATMain.ECT_MBXH_CYCLIC, slave.mbxhandlerstate.get());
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

    @Test
    void checkSlavesHandlesSafeOpAndInitReconfigAndClearsLostOnDirectOperational() {
        jnr.ffi.Runtime runtime = jnr.ffi.Runtime.getSystemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        SoemEtherCAT.ecx_parcelt parcel = allocateParcel(runtime, context);
        context.slavecount.set(1);

        int[] reconfigResult = { 4 }; // EC_STATE_SAFE_OP
        SoemLibrary lib = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ecx_reconfig_slave" -> {
                        int slave = ((Number) args[1]).intValue();
                        context.slavelist[slave].state.set(reconfigResult[0]);
                        yield reconfigResult[0];
                    }
                    case "ecx_recover_slave" -> 0;
                    case "ec_ALstatuscode2string" -> "Sync manager watchdog";
                    default -> (method.getReturnType() == String.class) ? "" : 0;
                });

        List<String> events = new ArrayList<>();
        EventListenerList listeners = new EventListenerList();
        listeners.add(SoemPluginListener.class, new SoemPluginListener() {
            @Override
            public void errorSafeOpErrorSoemEcatCheck(int slave) {
                events.add("safeOpError:" + slave);
            }

            @Override
            public void errorLostSoemEcatCheck(int slave) {
                events.add("lost:" + slave);
            }

            @Override
            public void warningSafeOpSoemEcatCheck(int slave) {
                events.add("warningSafeOp:" + slave);
            }

            @Override
            public void messageReconfiguredSoemEcatCheck(int slave) {
                events.add("reconfigured:" + slave);
            }

            @Override
            public void messageRecoveredSoemEcatCheck(int slave) {
                events.add("recovered:" + slave);
            }

            @Override
            public void messageFoundSoemEcatCheck(int slave) {
                events.add("found:" + slave);
            }

            @Override
            public void messageAllSlavesResumedOperationalSoemEcatCheck() {
                events.add("allResumed");
            }
        });

        SoemEcatCheck check = new SoemEcatCheck(listeners, lib, parcel, context, new Object());
        check.setExpectedWKC(4);
        check.setNotifyCheck(true);
        check.init();

        // 1. Reconfig returning SAFE_OP (4 >= PRE_OP) clears lost & notifies reconfigured
        context.slavelist[1].group.set((short) 0);
        context.slavelist[1].state.set(SoemEtherCATType.ec_state.EC_STATE_PRE_OP.intValue());
        context.slavelist[1].islost.set((short) SoemOsal.TRUE);
        parcel.wkc.set(0);
        check.checkSlaves();
        assertEquals(SoemOsal.FALSE, context.slavelist[1].islost.get());
        assertTrue(events.contains("reconfigured:1"));

        // 2. Reconfig returning INIT (1 < PRE_OP) fails without reconfigured notification
        events.clear();
        reconfigResult[0] = SoemEtherCATType.ec_state.EC_STATE_INIT.intValue();
        context.slavelist[1].state.set(SoemEtherCATType.ec_state.EC_STATE_PRE_OP.intValue());
        context.slavelist[1].islost.set((short) SoemOsal.TRUE);
        check.checkSlaves();
        assertFalse(events.contains("reconfigured:1"));
        assertEquals(SoemOsal.TRUE, context.slavelist[1].islost.get());

        // 3. Lost slave returning directly to OPERATIONAL clears islost even when state == OPERATIONAL
        events.clear();
        context.slavelist[1].state.set(SoemEtherCATType.ec_state.EC_STATE_OPERATIONAL.intValue());
        context.slavelist[1].islost.set((short) SoemOsal.TRUE);
        check.checkSlaves();
        assertEquals(SoemOsal.FALSE, context.slavelist[1].islost.get());
        assertTrue(events.contains("found:1"));

        // 4. Lost slave returning in SAFE-OP + ERROR logs found before safeOpError
        events.clear();
        int safeOpError = SoemEtherCATType.ec_state.EC_STATE_SAFE_OP.intValue()
                + SoemEtherCATType.ec_state.EC_STATE_ERROR.intValue();
        context.slavelist[1].state.set(safeOpError);
        context.slavelist[1].islost.set((short) SoemOsal.TRUE);
        parcel.wkc.set(0);
        check.checkSlaves();
        assertEquals(SoemOsal.FALSE, context.slavelist[1].islost.get());
        assertTrue(events.indexOf("found:1") >= 0);
        assertTrue(events.indexOf("safeOpError:1") > events.indexOf("found:1"));
    }
}
