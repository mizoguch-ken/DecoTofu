/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.soem;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import jnr.ffi.Memory;
import jnr.ffi.Pointer;
import jnr.ffi.Runtime;
import jnr.ffi.Struct;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * the keys of the json of the slaveinfo : gson serializes the fields of the
 * data of SoemSlaveInfo with their name, so every name is a part of the answer
 * the web page reads.
 *
 * @author mizoguch-ken
 */
class SoemSlaveInfoTest {

    /**
     * the names gson answers as keys : the synthetic field of the inner classes
     * (this$0) is never serialized, the methods of the data are neither
     *
     * @param type the class of the data of the slaveinfo
     * @return the keys of that data
     */
    private Set<String> keys(Class<?> type) {
        Set<String> names = new TreeSet<>();

        for (Field field : type.getDeclaredFields()) {
            if (!field.isSynthetic()) {
                names.add(field.getName());
            }
        }
        return names;
    }

    /**
     *
     * @param names
     * @return
     */
    private Set<String> keys(String... names) {
        return new TreeSet<>(Arrays.asList(names));
    }

    @Test
    @DisplayName("the keys of the group of the slaveinfo")
    void keysOfTheGroup() {
        assertEquals(keys("EcatError", "ExpectedWKC", "InterfaceName", "Slavelist", "SlaveCount"),
                keys(SoemSlaveInfo.SlaveInfo.class));
    }

    @Test
    @DisplayName("the keys of a slave of the slaveinfo")
    void keysOfASlave() {
        assertEquals(keys("ActivePorts", "ALStatusCode", "ALStatusCodeString", "BlockLRW", "CoEDetails",
                "ConfigAddress", "EbusCurrent", "EcatError", "EEP_ID", "EEP_MAN", "EEP_REV", "EoEDetails",
                "FMMU0Func", "FMMU1Func", "FMMU2Func", "FMMU3Func", "FMMUlist", "FoEDetails", "HasDC", "Index",
                "InputBits", "MailboxProtocols", "MailboxReadLength", "MailboxWriteLength", "Name", "OutputBits",
                "ParentPort", "PropagationDelay", "RxPDOlist", "SDO", "SMlist", "SoEDetails", "State", "TxPDOlist"),
                keys(SoemSlaveInfo.SlaveInfo.Slave.class));
    }

    @Test
    @DisplayName("the keys of the sync managers and the fmmu of a slave")
    void keysOfTheSmAndFmmu() {
        assertEquals(keys("Index", "SMFlags", "SMLength", "SMType", "StartAddress"),
                keys(SoemSlaveInfo.SlaveInfo.SM.class));
        assertEquals(keys("FMMUActive", "FMMUType", "Index", "LogEndbit", "LogLength", "LogStart", "LogStartbit",
                "PhysStart", "PhysStartBit"),
                keys(SoemSlaveInfo.SlaveInfo.FMMU.class));
    }

    @Test
    @DisplayName("the keys of the pdo of a slave")
    void keysOfThePdo() {
        assertEquals(keys("Index", "Name", "SIIlist", "SyncM"),
                keys(SoemSlaveInfo.SlaveInfo.PDO.class));
        assertEquals(keys("AbsBit", "AbsOffset", "BitLength", "Name", "ObjectDataType", "ObjectIndex",
                "ObjectSubIndex"),
                keys(SoemSlaveInfo.SlaveInfo.PDO.SII.class));
    }

    @Test
    @DisplayName("the keys of the sdo dictionary of a slave")
    void keysOfTheSdo() {
        assertEquals(keys("EcatError", "ODlist", "ODlistEntries"),
                keys(SoemSlaveInfo.SlaveInfo.SDO.class));
        assertEquals(keys("DataType", "DataTypeName", "EcatError", "Entries", "Index", "MaxSub", "Name", "OElist",
                "ObjectCode"),
                keys(SoemSlaveInfo.SlaveInfo.SDO.OD.class));
        assertEquals(keys("AccessType", "BitLength", "DataType", "DataTypeName", "Index", "Name", "ObjectAccess",
                "SDO"),
                keys(SoemSlaveInfo.SlaveInfo.SDO.OD.OE.class));
    }

    @Test
    @DisplayName("24-bit integer SDO values sign-extend signed values and mask unsigned values")
    void sdo24BitFormatting() {
        Pointer ptr = Memory.allocate(Runtime.getSystemRuntime(), 4);

        ptr.putInt(0, 0x7F_FFFFFF);
        assertEquals("0xFFFFFF / -1",
                SoemSlaveInfo.formatSdoValue(SoemEtherCATType.ec_datatype.ECT_INTEGER24, ptr, null, 3));
        assertEquals("0xFFFFFF / 16777215",
                SoemSlaveInfo.formatSdoValue(SoemEtherCATType.ec_datatype.ECT_UNSIGNED24, ptr, null, 3));

        ptr.putInt(0, 0xFF_000005);
        assertEquals("0x000005 / 5",
                SoemSlaveInfo.formatSdoValue(SoemEtherCATType.ec_datatype.ECT_INTEGER24, ptr, null, 3));
        assertEquals("0x000005 / 5",
                SoemSlaveInfo.formatSdoValue(SoemEtherCATType.ec_datatype.ECT_UNSIGNED24, ptr, null, 3));
        assertEquals("Unknown type", SoemSlaveInfo.formatSdoValue(null, ptr, null, 0));
    }

    @Test
    @DisplayName("mapOffset returns zero when either pointer is null")
    void mapOffsetNullSafety() {
        Pointer ptr = Memory.allocate(Runtime.getSystemRuntime(), 8);

        assertEquals(0, SoemSlaveInfo.mapOffset(null, ptr));
        assertEquals(0, SoemSlaveInfo.mapOffset(ptr, null));
        assertEquals(0, SoemSlaveInfo.mapOffset(null, null));
        assertEquals(0, SoemSlaveInfo.mapOffset(ptr, ptr));
    }

    private static SoemEtherCATMain.ecx_contextt allocateContext(Runtime runtime) {
        SoemEtherCATMain.ecx_contextt context = new SoemEtherCATMain.ecx_contextt(runtime);
        Pointer mem = Memory.allocateDirect(runtime, (int) context.expectedByteSize(), true);
        context.useMemory(mem);
        return context.register();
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
        if (returnType == String.class) {
            return "";
        }
        return null;
    }

    @Test
    @DisplayName("info runs SDO and PDO mapping when ssigen is 0, zeros OElist, clamps counts, and guards SDO2string on wkc=0")
    void infoHandlesMissingSiiGeneralZeroedOeClampedSmAndPdoAndZeroWkcSdo() {
        Runtime runtime = Runtime.getSystemRuntime();
        SoemEtherCATMain.ecx_contextt context = allocateContext(runtime);
        Pointer pIOmap = Memory.allocateDirect(runtime, 64, true);

        context.slavecount.set(1);
        context.slavelist[1].mbx_proto.set(SoemEtherCATMain.ECT_MBXPROT_COE);
        context.slavelist[1].outputs.set(pIOmap);

        boolean[] oeZeroedBetweenEntries = { false };
        boolean[] sdoReadAttempted = { false };
        AtomicInteger maxSmSubindex = new AtomicInteger(0);
        AtomicInteger maxRxPdoSubindex = new AtomicInteger(0);

        SoemLibrary soemProxy = (SoemLibrary) Proxy.newProxyInstance(
                SoemLibrary.class.getClassLoader(),
                new Class<?>[] { SoemLibrary.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "ecx_siifind" -> 0;
                    case "ecx_readODlist" -> {
                        SoemEtherCATCoE.ec_ODlistt odList = (SoemEtherCATCoE.ec_ODlistt) args[2];
                        odList.Entries.set(2);
                        odList.Index[0].set(0x2000);
                        odList.ObjectCode[0].set(SoemNames.ec_objecttype.OTYPE_VAR.intValue());
                        odList.MaxSub[0].set(0);
                        odList.Index[1].set(0x2001);
                        odList.ObjectCode[1].set(SoemNames.ec_objecttype.OTYPE_VAR.intValue());
                        odList.MaxSub[1].set(0);
                        yield 1;
                    }
                    case "ecx_readOE" -> {
                        int item = ((Number) args[1]).intValue();
                        SoemEtherCATCoE.ec_OElistt oeList = (SoemEtherCATCoE.ec_OElistt) args[3];
                        if (item == 0) {
                            oeList.Entries.set(1);
                            oeList.DataType[0].set(SoemEtherCATType.ec_datatype.ECT_UNSIGNED16.intValue());
                            oeList.BitLength[0].set(16);
                            oeList.ObjAccess[0].set(0x0007);
                            yield 1;
                        }
                        oeZeroedBetweenEntries[0] = (oeList.Entries.get() == 0)
                                && (oeList.DataType[0].get() == 0)
                                && (oeList.BitLength[0].get() == 0)
                                && (oeList.ObjAccess[0].get() == 0);
                        yield 0;
                    }
                    case "ecx_SDOread" -> {
                        int index = ((Number) args[2]).intValue();
                        int subindex = ((Number) args[3]).intValue();
                        Pointer psize = (Pointer) args[5];
                        Pointer p = (Pointer) args[6];
                        if (index == SoemEtherCATType.ECT_SDO_SMCOMMTYPE) {
                            if (subindex == 0) {
                                p.putByte(0, (byte) 20);
                                psize.putInt(0, 1);
                                yield 1;
                            }
                            maxSmSubindex.accumulateAndGet(subindex, Math::max);
                            if (subindex == 3) {
                                p.putByte(0, (byte) 3);
                                psize.putInt(0, 1);
                                yield 1;
                            }
                            yield 0;
                        }
                        if (index == SoemEtherCATType.ECT_SDO_PDOASSIGN + 2) {
                            if (subindex == 0) {
                                p.putShort(0, (short) 255);
                                psize.putInt(0, 2);
                                yield 1;
                            }
                            maxRxPdoSubindex.accumulateAndGet(subindex, Math::max);
                            yield 0;
                        }
                        if (index == 0x2000) {
                            sdoReadAttempted[0] = true;
                            yield 0;
                        }
                        yield 0;
                    }
                    default -> defaultPrimitiveReturn(method.getReturnType());
                });

        SoemSlaveInfo slaveInfo = new SoemSlaveInfo(soemProxy, runtime, context, pIOmap);
        SoemSlaveInfo.SlaveInfo info = slaveInfo.info(true, true);

        assertNotNull(info);
        assertEquals(1, info.Slavelist.size());
        SoemSlaveInfo.SlaveInfo.Slave slave = info.Slavelist.get(0);
        assertNotNull(slave.SDO);
        assertEquals(2, slave.SDO.ODlistEntries);
        assertEquals("", slave.SDO.ODlist.get(0).OElist.get(0).SDO);
        assertNull(slave.SDO.ODlist.get(1).OElist);
        assertTrue(oeZeroedBetweenEntries[0]);
        assertTrue(sdoReadAttempted[0]);
        assertNotNull(slave.RxPDOlist);
        assertEquals(SoemEtherCATMain.EC_MAXSM, maxSmSubindex.get());
        assertEquals(254, maxRxPdoSubindex.get());
    }
}
