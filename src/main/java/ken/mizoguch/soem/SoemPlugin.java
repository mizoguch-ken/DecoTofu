/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.soem;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.image.Image;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.decotofu.PathResolver;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;
import netscape.javascript.JSException;
import netscape.javascript.JSObject;

/**
 *
 * @author mizoguch-ken
 */
public class SoemPlugin implements WebViewerPlugin, SoemPluginListener {

    private volatile WebViewerPlugin webViewer_;
    private static final String FUNCTION_NAME = "soem";

    /**
     * name of a js function : a name and the properties of an object only, so the name
     * of a function can not carry an other javascript
     */
    private static final Pattern PATTERN_SCRIPT_FUNCTION = Pattern
            .compile("^[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*\\z");

    private volatile WebEngine webEngine_;
    private volatile Worker.State state_;

    private final Soem soem_;
    private final JsApi jsApi_ = new JsApi();

    public final class JsApi {

        private JsApi() {
        }

        public Boolean load(String libraryPath) {
            return SoemPlugin.this.load(libraryPath);
        }

        public Boolean init(int size) {
            return SoemPlugin.this.init(size);
        }

        public Boolean po2so(int slave, long eep_man, long eep_id, String func) {
            return SoemPlugin.this.po2so(slave, eep_man, eep_id, func);
        }

        public Boolean start(String ifname, long cycletime) {
            return SoemPlugin.this.start(ifname, cycletime);
        }

        public Boolean start_redundant(String ifname, String ifname2, long cycletime) {
            return SoemPlugin.this.start_redundant(ifname, ifname2, cycletime);
        }

        public void setNotifyErrorSafeOpError(String func) {
            SoemPlugin.this.setNotifyErrorSafeOpError(func);
        }

        public void setNotifyErrorLost(String func) {
            SoemPlugin.this.setNotifyErrorLost(func);
        }

        public void setNotifyWarningSafeOp(String func) {
            SoemPlugin.this.setNotifyWarningSafeOp(func);
        }

        public void setNotifyMessageReconfigured(String func) {
            SoemPlugin.this.setNotifyMessageReconfigured(func);
        }

        public void setNotifyMessageRecovered(String func) {
            SoemPlugin.this.setNotifyMessageRecovered(func);
        }

        public void setNotifyMessageFound(String func) {
            SoemPlugin.this.setNotifyMessageFound(func);
        }

        public void setNotifyMessageAllSlavesResumedOperational(String func) {
            SoemPlugin.this.setNotifyMessageAllSlavesResumedOperational(func);
        }

        public Boolean isLoaded() {
            return SoemPlugin.this.isLoaded();
        }

        public Boolean isRunning() {
            return SoemPlugin.this.isRunning();
        }

        public String version() {
            return SoemPlugin.this.version();
        }

        public Boolean stop() {
            return SoemPlugin.this.stop();
        }

        public Boolean setOverlappedMode(boolean enable) {
            return SoemPlugin.this.setOverlappedMode(enable);
        }

        public Boolean isOverlappedMode() {
            return SoemPlugin.this.isOverlappedMode();
        }

        public Boolean setPackedMode(boolean enable) {
            return SoemPlugin.this.setPackedMode(enable);
        }

        public Boolean isPackedMode() {
            return SoemPlugin.this.isPackedMode();
        }

        public Boolean enableCyclicMailbox(int slave) {
            return SoemPlugin.this.enableCyclicMailbox(slave);
        }

        public Boolean dcsync0(int slave, boolean act, long cyclTime, int cyclShift) {
            return SoemPlugin.this.dcsync0(slave, act, cyclTime, cyclShift);
        }

        public Boolean dcsync01(int slave, boolean act, long cyclTime0, long cyclTime1, int cyclShift) {
            return SoemPlugin.this.dcsync01(slave, act, cyclTime0, cyclTime1, cyclShift);
        }

        public Integer wkc() {
            return SoemPlugin.this.wkc();
        }

        public Integer expectedWkc() {
            return SoemPlugin.this.expectedWkc();
        }

        public Long dcTime() {
            return SoemPlugin.this.dcTime();
        }

        public Boolean isError() {
            return SoemPlugin.this.isError();
        }

        public String popError() {
            return SoemPlugin.this.popError();
        }

        public Integer slavecount() {
            return SoemPlugin.this.slavecount();
        }

        public Integer state(int slave) {
            return SoemPlugin.this.state(slave);
        }

        public Boolean islost(int slave) {
            return SoemPlugin.this.islost(slave);
        }

        public Boolean docheckstate() {
            return SoemPlugin.this.docheckstate();
        }

        public Byte[] sdoRead(int slave, int index, int subIndex, int byteSize) {
            return SoemPlugin.this.sdoRead(slave, index, subIndex, byteSize);
        }

        public Byte[] sdoReadCA(int slave, int index, int subIndex, int byteSize) {
            return SoemPlugin.this.sdoReadCA(slave, index, subIndex, byteSize);
        }

        public Integer sdoWrite(int slave, int index, int subIndex, int byteSize, Object value) {
            return SoemPlugin.this.sdoWrite(slave, index, subIndex, byteSize, value);
        }

        public Integer sdoWriteCA(int slave, int index, int subIndex, int byteSize, Object value) {
            return SoemPlugin.this.sdoWriteCA(slave, index, subIndex, byteSize, value);
        }

        public Long in(int slave, long bitsOffset, long bitsMask) {
            return SoemPlugin.this.in(slave, bitsOffset, bitsMask);
        }

        public Long outs(int slave, long bitsOffset, long bitsMask) {
            return SoemPlugin.this.outs(slave, bitsOffset, bitsMask);
        }

        public Long out(int slave, long bitsOffset, long bitsMask, long value) {
            return SoemPlugin.this.out(slave, bitsOffset, bitsMask, value);
        }

        public String find_adapters() {
            return SoemPlugin.this.find_adapters();
        }

        public String slaveinfo(boolean printSDO, boolean printMAP) {
            return SoemPlugin.this.slaveinfo(printSDO, printMAP);
        }
    }

    /**
     * the notification of the monitor task of the ecat that the web page may be
     * notified of : every event is answered by the js function set with the
     * matching setter
     */
    private enum CheckEvent {
        ERROR_SAFE_OP_ERROR,
        ERROR_LOST,
        WARNING_SAFE_OP,
        MESSAGE_RECONFIGURED,
        MESSAGE_RECOVERED,
        MESSAGE_FOUND,
        MESSAGE_ALL_SLAVES_RESUMED_OPERATIONAL
    }

    private final Map<CheckEvent, String> func_;

    /**
     *
     * @param soem
     */
    public SoemPlugin(Soem soem) {
        webEngine_ = null;
        state_ = Worker.State.READY;
        soem_ = soem;
        func_ = new ConcurrentHashMap<>();
    }

    /**
     *
     * @param state
     */
    public void setState(Worker.State state) {
        state_ = state;
    }

    /**
     *
     * @return
     */
    public Soem getSoem() {
        return soem_;
    }

    /**
     * load the shared library of SOEM : a relative path is used from the current
     * directory when the library is there, otherwise it is used from the directory of the
     * application because the launcher does not always set the current directory. The file
     * has to exist : a name which is not a file would let the loader of jnr-ffi take an
     * other library of the java library path
     *
     * @param libraryPath
     * @return true when the library of the given path is loaded
     */
    public Boolean load(String libraryPath) {
        Path path = PathResolver.resolvePagePath(SoemPlugin.class, libraryPath);

        if (path == null) {
            write(FUNCTION_NAME, I18n.get("log.soem.incorrectLibraryPath", libraryPath), true);
            return false;
        }
        if (!Files.isRegularFile(path)) {
            write(FUNCTION_NAME, I18n.get("log.soem.libraryNotFound", libraryPath, PathResolver.userPath(),
                    PathResolver.applicationDirectory(SoemPlugin.class)), true);
            return false;
        }
        // Soem.load() answers null when the library can not be loaded : the web page gets
        // only true or false
        return Boolean.TRUE.equals(soem_.load(path));
    }

    /**
     *
     * @param size
     * @return
     */
    public Boolean init(int size) {
        return soem_.init(size);
    }

    /**
     *
     * @param slave
     * @param eep_man
     * @param eep_id
     * @param func
     * @return
     */
    public Boolean po2so(int slave, long eep_man, long eep_id, String func) {
        if ((func != null) && !isScriptFunction(func)) {
            write(FUNCTION_NAME, I18n.get("log.soem.invalidScriptFunction", func), true);
            return false;
        }
        Callable<Integer> fnc = () -> {
            if (func != null) {
                if (state_ == Worker.State.SUCCEEDED) {
                    try {
                        Object result = webEngine_.executeScript(func + "(" + slave + ");");
                        if (result instanceof Number number) {
                            return number.intValue();
                        }
                    } catch (JSException | NullPointerException ex) {
                        Console.writeStackTrace(SoemPlugin.class.getName(), ex);
                    }
                }
            }
            return 0;
        };
        return soem_.po2so(slave, eep_man, eep_id, fnc);
    }

    /**
     *
     * @param ifname
     * @param cycletime
     * @return
     */
    public Boolean start(String ifname, long cycletime) {
        Boolean result = soem_.start(ifname, null, cycletime, this);
        if (Boolean.TRUE.equals(result)) {
            soem_.setNotifyCheck(!func_.isEmpty());
        }
        return result;
    }

    /**
     *
     * @param ifname
     * @param ifname2
     * @param cycletime
     * @return
     */
    public Boolean start_redundant(String ifname, String ifname2, long cycletime) {
        Boolean result = soem_.start(ifname, ifname2, cycletime, this);
        if (Boolean.TRUE.equals(result)) {
            soem_.setNotifyCheck(!func_.isEmpty());
        }
        return result;
    }

    /**
     *
     * @param func
     */
    public void setNotifyErrorSafeOpError(String func) {
        setNotify(CheckEvent.ERROR_SAFE_OP_ERROR, func);
    }

    /**
     *
     * @param func
     */
    public void setNotifyErrorLost(String func) {
        setNotify(CheckEvent.ERROR_LOST, func);
    }

    /**
     *
     * @param func
     */
    public void setNotifyWarningSafeOp(String func) {
        setNotify(CheckEvent.WARNING_SAFE_OP, func);
    }

    /**
     *
     * @param func
     */
    public void setNotifyMessageReconfigured(String func) {
        setNotify(CheckEvent.MESSAGE_RECONFIGURED, func);
    }

    /**
     *
     * @param func
     */
    public void setNotifyMessageRecovered(String func) {
        setNotify(CheckEvent.MESSAGE_RECOVERED, func);
    }

    /**
     *
     * @param func
     */
    public void setNotifyMessageFound(String func) {
        setNotify(CheckEvent.MESSAGE_FOUND, func);
    }

    /**
     *
     * @param func
     */
    public void setNotifyMessageAllSlavesResumedOperational(String func) {
        setNotify(CheckEvent.MESSAGE_ALL_SLAVES_RESUMED_OPERATIONAL, func);
    }

    /**
     * set the js function of one notification of the monitor task of the ecat :
     * the task answers the plugin only when the web page has at least one
     * function to call
     *
     * @param event notification of the monitor task
     * @param func js function name, null when the web page does not want it
     */
    private void setNotify(CheckEvent event, String func) {
        if (func == null) {
            func_.remove(event);
        } else if (!isScriptFunction(func)) {
            write(FUNCTION_NAME, I18n.get("log.soem.invalidScriptFunction", func), true);
            return;
        } else {
            func_.put(event, func);
        }
        soem_.setNotifyCheck(!func_.isEmpty());
    }

    public Boolean isLoaded() {
        return soem_.isLoaded();
    }

    public Boolean isRunning() {
        return soem_.isRunning();
    }

    public String version() {
        return soem_.version();
    }

    public Boolean stop() {
        return soem_.close(this);
    }

    public Boolean setOverlappedMode(boolean enable) {
        return soem_.setOverlappedMode(enable);
    }

    public Boolean isOverlappedMode() {
        return soem_.isOverlappedMode();
    }

    public Boolean setPackedMode(boolean enable) {
        return soem_.setPackedMode(enable);
    }

    public Boolean isPackedMode() {
        return soem_.isPackedMode();
    }

    public Boolean enableCyclicMailbox(int slave) {
        return soem_.enableCyclicMailbox(slave);
    }

    public Boolean dcsync0(int slave, boolean act, long cyclTime, int cyclShift) {
        return soem_.dcsync0(slave, act, cyclTime, cyclShift);
    }

    public Boolean dcsync01(int slave, boolean act, long cyclTime0, long cyclTime1, int cyclShift) {
        return soem_.dcsync01(slave, act, cyclTime0, cyclTime1, cyclShift);
    }

    public Integer wkc() {
        return soem_.wkc();
    }

    public Integer expectedWkc() {
        return soem_.expectedWkc();
    }

    public Long dcTime() {
        return soem_.dcTime();
    }

    public Boolean isError() {
        return soem_.isError();
    }

    public String popError() {
        return soem_.popError();
    }

    /**
     *
     * @return
     */
    public Integer slavecount() {
        return soem_.slavecount();
    }

    /**
     *
     * @param slave
     * @return
     */
    public Integer state(int slave) {
        return soem_.state(slave);
    }

    /**
     *
     * @param slave
     * @return
     */
    public Boolean islost(int slave) {
        return soem_.islost(slave);
    }

    /**
     *
     * @return
     */
    public Boolean docheckstate() {
        return soem_.docheckstate();
    }

    /**
     *
     * @param slave
     * @param index
     * @param subIndex
     * @param byteSize
     * @return
     */
    public Byte[] sdoRead(int slave, int index, int subIndex, int byteSize) {
        return soem_.sdoRead(slave, index, subIndex, byteSize);
    }

    public Byte[] sdoReadCA(int slave, int index, int subIndex, int byteSize) {
        return soem_.sdoRead(slave, index, subIndex, true, byteSize);
    }

    /**
     *
     * @param slave
     * @param index
     * @param subIndex
     * @param byteSize
     * @param value
     * @return
     */
    public Integer sdoWrite(int slave, int index, int subIndex, int byteSize, Object value) {
        byte[] bytes = toSdoBytes(byteSize, value);

        if (bytes != null) {
            return soem_.sdoWrite(slave, index, subIndex, bytes);
        }
        return null;
    }

    public Integer sdoWriteCA(int slave, int index, int subIndex, int byteSize, Object value) {
        byte[] bytes = toSdoBytes(byteSize, value);

        if (bytes != null) {
            return soem_.sdoWrite(slave, index, subIndex, true, bytes);
        }
        return null;
    }

    static final int MAX_SDO_BYTES = 65536;

    static byte[] toSdoBytes(int byteSize, Object value) {
        if (value instanceof Number number) {
            long raw = number.longValue();
            return switch (byteSize) {
                case 1 -> ByteBuffer.allocate(byteSize).order(ByteOrder.LITTLE_ENDIAN)
                        .put((byte) raw).array();
                case 2 -> ByteBuffer.allocate(byteSize).order(ByteOrder.LITTLE_ENDIAN)
                        .putShort((short) raw).array();
                case 4 -> ByteBuffer.allocate(byteSize).order(ByteOrder.LITTLE_ENDIAN)
                        .putInt((int) raw).array();
                case 8 -> ByteBuffer.allocate(byteSize).order(ByteOrder.LITTLE_ENDIAN)
                        .putLong(raw).array();
                default -> null;
            };
        }
        if (value instanceof byte[] rawBytes) {
            return ((rawBytes.length > 0) && (rawBytes.length <= MAX_SDO_BYTES)) ? rawBytes : null;
        }
        if (value instanceof JSObject object) {
            Object length = object.getMember("length");

            if (length instanceof Number lengthNumber) {
                long rawLen = lengthNumber.longValue();
                if ((rawLen > 0) && (rawLen <= MAX_SDO_BYTES)) {
                    int len = (byteSize > 0) ? Math.min((int) rawLen, byteSize) : (int) rawLen;
                    byte[] bytes = new byte[len];
                    for (int i = 0; i < bytes.length; i++) {
                        if (object.getSlot(i) instanceof Number slot) {
                            bytes[i] = (byte) slot.longValue();
                        }
                    }
                    return bytes;
                }
            }
        }
        return null;
    }

    /**
     *
     * @param slave
     * @param bitsOffset
     * @param bitsMask
     * @return
     */
    public Long in(int slave, long bitsOffset, long bitsMask) {
        return soem_.in(slave, bitsOffset, bitsMask);
    }

    /**
     *
     * @param slave
     * @param bitsOffset
     * @param bitsMask
     * @return
     */
    public Long outs(int slave, long bitsOffset, long bitsMask) {
        return soem_.out(slave, bitsOffset, bitsMask);
    }

    /**
     *
     * @param slave
     * @param bitsOffset
     * @param bitsMask
     * @param value
     * @return
     */
    public Long out(int slave, long bitsOffset, long bitsMask, long value) {
        return soem_.out(slave, bitsOffset, bitsMask, value);
    }

    /**
     *
     * @return
     */
    public String find_adapters() {
        return soem_.find_adapters();
    }

    /**
     *
     * @param printSDO
     * @param printMAP
     * @return
     */
    public String slaveinfo(boolean printSDO, boolean printMAP) {
        return soem_.slaveinfo(printSDO, printMAP);
    }

    @Override
    public void errorSafeOpErrorSoemEcatCheck(final int slave) {
        runScript(func_.get(CheckEvent.ERROR_SAFE_OP_ERROR), "(" + slave + ")");
    }

    @Override
    public void errorLostSoemEcatCheck(final int slave) {
        runScript(func_.get(CheckEvent.ERROR_LOST), "(" + slave + ")");
    }

    @Override
    public void warningSafeOpSoemEcatCheck(final int slave) {
        runScript(func_.get(CheckEvent.WARNING_SAFE_OP), "(" + slave + ")");
    }

    @Override
    public void messageReconfiguredSoemEcatCheck(final int slave) {
        runScript(func_.get(CheckEvent.MESSAGE_RECONFIGURED), "(" + slave + ")");
    }

    @Override
    public void messageRecoveredSoemEcatCheck(final int slave) {
        runScript(func_.get(CheckEvent.MESSAGE_RECOVERED), "(" + slave + ")");
    }

    @Override
    public void messageFoundSoemEcatCheck(final int slave) {
        runScript(func_.get(CheckEvent.MESSAGE_FOUND), "(" + slave + ")");
    }

    @Override
    public void messageAllSlavesResumedOperationalSoemEcatCheck() {
        runScript(func_.get(CheckEvent.MESSAGE_ALL_SLAVES_RESUMED_OPERATIONAL), "()");
    }

    /**
     * call the js function of the web page on the fx thread : the notification
     * of the monitor task of the ecat comes from an other thread
     *
     * @param func js function name, nothing is done when the web page does not
     * set it
     * @param args call of the js function
     */
    private void runScript(String func, String args) {
        if (!isScriptFunction(func)) {
            if (func != null) {
                Console.write(SoemPlugin.class.getName(), I18n.get("log.soem.invalidScriptFunction", func), true);
            }
            return;
        }
        try {
            Platform.runLater(() -> {
                if (state_ == Worker.State.SUCCEEDED) {
                    try {
                        webEngine_.executeScript(func + args);
                    } catch (JSException | NullPointerException ex) {
                        Console.writeStackTrace(SoemPlugin.class.getName(), ex);
                    }
                }
            });
        } catch (IllegalStateException ignored) {
        }
    }

    @Override
    public Object jsApi() {
        return jsApi_;
    }

    @Override
    public PopupPolicy popupPolicy() {
        return PopupPolicy.SHARED;
    }

    /**
     * check the name of a js function : the name and the arguments build the script of a
     * notification, so a name which comes from a web page can not carry an other
     * javascript
     *
     * @param func js function name
     * @return true when the name can be used to build a script
     */
    static boolean isScriptFunction(String func) {
        return (func != null) && PATTERN_SCRIPT_FUNCTION.matcher(func).matches();
    }


    @Override
    public void initialize(WebViewerPlugin webViewer) {
        webViewer_ = webViewer;
        webEngine_ = (webViewer != null) ? webViewer.webEngine() : null;
    }

    @Override
    public String functionName() {
        return FUNCTION_NAME;
    }

    @Override
    public void state(Worker.State state) {
        state_ = state;
        if ((state == Worker.State.SCHEDULED) || (state == Worker.State.RUNNING)) {
            func_.clear();
            soem_.setNotifyCheck(false);
        }
    }

    @Override
    public void close() {
        if (Boolean.FALSE.equals(soem_.close(this))) {
            // a native call of SOEM is still running : the native memory of the
            // ecat was not freed, Soem.close() writes the reason in the console
            Console.write(SoemPlugin.class.getName(), I18n.get("log.soem.ecatNotClosed"), true);
        }
    }

    @Override
    public Stage stage() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.stage() : null;
    }

    @Override
    public List<Image> icons() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.icons() : List.of();
    }

    @Override
    public WebEngine webEngine() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.webEngine() : null;
    }

    @Override
    public Path webPath() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.webPath() : null;
    }

    @Override
    public void writeStackTrace(String name, Throwable throwable) {
        if (webViewer_ != null) {
            webViewer_.writeStackTrace(name, throwable);
        } else {
            // the plugin is not attached to a web page : the console of the application
            // answers the message
            Console.writeStackTrace(name, throwable);
        }
    }

    @Override
    public void write(String name, String msg, boolean err) {
        if (webViewer_ != null) {
            webViewer_.write(name, msg, err);
        } else {
            Console.write(name, msg, err);
        }
    }
}
