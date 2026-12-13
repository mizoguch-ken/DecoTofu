package ken.mizoguch.soem;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link SoemPlugin#isScriptFunction}.
 */
class SoemPluginTest {

    @Test
    void jsFunctionNamesAreAccepted() {
        assertTrue(SoemPlugin.isScriptFunction("onError"));
        assertTrue(SoemPlugin.isScriptFunction("$onLost1"));
        assertTrue(SoemPlugin.isScriptFunction("_warning"));
        assertTrue(SoemPlugin.isScriptFunction("decoTofon.onError"));
    }

    @Test
    void namesWhichCarryAnOtherScriptAreRefused() {
        assertFalse(SoemPlugin.isScriptFunction(null));
        assertFalse(SoemPlugin.isScriptFunction(""));
        assertFalse(SoemPlugin.isScriptFunction("onError();exit();"));
        assertFalse(SoemPlugin.isScriptFunction("onError("));
        assertFalse(SoemPlugin.isScriptFunction("onError)();"));
        assertFalse(SoemPlugin.isScriptFunction("onError\nfoo"));
        assertFalse(SoemPlugin.isScriptFunction("1onError"));
        assertFalse(SoemPlugin.isScriptFunction("on Error"));
        assertFalse(SoemPlugin.isScriptFunction(".onError"));
        assertFalse(SoemPlugin.isScriptFunction("onError."));
        // the end of the pattern is the end of the name, not the end of a line
        assertFalse(SoemPlugin.isScriptFunction("onError\n"));
        assertFalse(SoemPlugin.isScriptFunction("onError\r\n"));
    }

    @Test
    void anUnusableLibraryPathIsRefused() {
        SoemPlugin plugin = new SoemPlugin(new Soem());

        // the plugin is not attached to a web page : the messages are answered by the
        // console of the application and no library is loaded
        assertFalse(plugin.load(null));
        assertFalse(plugin.load(""));
    }

    @Test
    void aLibraryWhichIsNotAFileIsRefused() {
        SoemPlugin plugin = new SoemPlugin(new Soem());

        // the given file exists in no directory : the loader of jnr-ffi is not left search
        // an other library of the java library path
        assertFalse(plugin.load("decoTofuNoSuchLibraryXyz"));
        assertFalse(plugin.load("decoTofuNoSuchLibraryXyz/decoTofuNoSuchLibraryXyz.dll"));
    }

    @Test
    void newPluginHelpersDelegateSafelyWhenUnloaded() {
        SoemPlugin plugin = new SoemPlugin(new Soem());

        assertFalse(plugin.isLoaded());
        assertFalse(plugin.isRunning());
        assertNull(plugin.version());
        assertNull(plugin.stop());
        assertNull(plugin.setOverlappedMode(true));
        assertNull(plugin.isOverlappedMode());
        assertNull(plugin.setPackedMode(true));
        assertNull(plugin.isPackedMode());
        assertNull(plugin.enableCyclicMailbox(1));
        assertNull(plugin.dcsync0(1, true, 1000L, 0));
        assertNull(plugin.dcsync01(1, true, 1000L, 2000L, 0));
        assertNull(plugin.wkc());
        assertNull(plugin.expectedWkc());
        assertNull(plugin.dcTime());
        assertNull(plugin.isError());
        assertNull(plugin.popError());
        assertNull(plugin.sdoReadCA(1, 0x1018, 1, 4));
        assertNull(plugin.sdoWriteCA(1, 0x1018, 1, 4, 42));
        assertNull(plugin.sdoWriteCA(1, 0x1018, 1, 0, new byte[] { 1, 2 }));
        assertDoesNotThrow(() -> plugin.setNotifyErrorLost("bad();call"));
    }

    @Test
    void toSdoBytesEncodesUnsigned32BitDoublesWithoutIntSaturation() {
        byte[] highBit = SoemPlugin.toSdoBytes(4, Double.valueOf(0x80000010L));
        assertArrayEquals(new byte[] { 0x10, 0x00, 0x00, (byte) 0x80 }, highBit);

        byte[] maxUint32 = SoemPlugin.toSdoBytes(4, Double.valueOf(0xFFFFFFFFL));
        assertArrayEquals(new byte[] { (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF }, maxUint32);
    }

    @Test
    void loadRefusesDirectoryAndPreStartNotifyRegistersOnSoem(@TempDir Path dir) {
        SoemPlugin plugin = new SoemPlugin(new Soem());
        assertFalse(plugin.load(dir.toString()));

        boolean[] notifyState = { false };
        Soem spySoem = new Soem() {
            @Override
            public Boolean setNotifyCheck(boolean state) {
                notifyState[0] = state;
                return super.setNotifyCheck(state);
            }
        };
        SoemPlugin notifyPlugin = new SoemPlugin(spySoem);
        notifyPlugin.setNotifyErrorLost("onLost");
        assertTrue(notifyState[0]);
        notifyPlugin.setNotifyErrorLost(null);
        assertFalse(notifyState[0]);

        notifyPlugin.setNotifyErrorLost("onLost");
        assertTrue(notifyState[0]);
        notifyPlugin.state(javafx.concurrent.Worker.State.RUNNING);
        assertFalse(notifyState[0]);
    }
}
