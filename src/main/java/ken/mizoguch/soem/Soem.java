/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.soem;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import jnr.ffi.LibraryLoader;
import jnr.ffi.Memory;
import jnr.ffi.Pointer;
import jnr.ffi.Struct;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.decotofu.JavaLibrary;

/**
 *
 * @author mizoguch-ken
 */
public class Soem {

    private volatile SoemLibrary soem_;
    private volatile jnr.ffi.Runtime runtime_;

    private volatile SoemEtherCAT.ecx_parcelt parcel_;
    private volatile SoemEtherCATMain.ecx_contextt context_;
    private volatile SoemEcatThread ecatThread_;

    private volatile Pointer pIOmap_;
    private volatile long ioMapSize_;
    private volatile boolean notifyCheck_;
    private volatile String activeIfname_;
    private volatile String activeIfname2_;

    private final Gson gson_ = new Gson();
    private final Object lifecycleLock_ = new Object();
    private final ReentrantReadWriteLock ioLock_ = new ReentrantReadWriteLock();
    private final CopyOnWriteArrayList<SoemPluginListener> monitorListeners_ = new CopyOnWriteArrayList<>();

    private static final int ESC_ERR_REG_BYTES = 20;
    private static final int MAX_ESC_REG_BYTES = 64;
    private static final int MAX_PDO_SNAPSHOT_BYTES = 4096;
    private static final int STATE_REQUEST_TIMEOUT_US = 500_000;
    private static final int ECT_REG_SM1STAT = 0x080D;

    /**
     * time to wait the end of the java tasks of the ecat thread at the close
     */
    private static final long ECAT_TERMINATION_WAIT_MILLIS = 3000;

    /**
     * time to wait the end of the native ecat thread at the close
     */
    private static final int ECAT_THREAD_JOIN_WAIT_MILLIS = 2000;

    /**
     * margin added to one cycle when the platform can not join the native ecat
     * thread (old shared library without ec_wait_thread)
     */
    private static final long ECAT_CYCLE_WAIT_MARGIN_MILLIS = 50;

    /**
     * nanoseconds in one millisecond
     */
    private static final long EC_NSEC_PER_MILLIS = 1000000;

    /**
     * upper limit of the adapters walked by find_adapters() : a linked list
     * broken in a circle never comes back
     */
    private static final int ADAPTERS_MAX = 1024;

    /**
     * Coordination lock for native SOEM context calls. Supports re-entrant
     * PO2SO callback execution delegated to the FX thread while a monitor thread
     * holds the primary lock during slave reconfiguration/recovery.
     */
    static final class SoemContextLock {

        private final ReentrantLock ecatLock_ = new ReentrantLock();
        private final ReentrantLock po2soCallLock_ = new ReentrantLock();
        private final AtomicBoolean po2soActive_ = new AtomicBoolean(false);
        private volatile BooleanSupplier fxThreadCheck_ = Platform::isFxApplicationThread;

        void setFxThreadCheckForTest(BooleanSupplier check) {
            fxThreadCheck_ = (check != null) ? check : Platform::isFxApplicationThread;
        }

        boolean isHeldByCurrentThread() {
            return ecatLock_.isHeldByCurrentThread();
        }

        boolean isPo2soDelegatedOnCurrentThread() {
            return fxThreadCheck_.getAsBoolean() && po2soActive_.get();
        }

        void beginPo2soDelegation() {
            po2soActive_.set(true);
        }

        void endPo2soDelegation() {
            po2soCallLock_.lock();
            try {
                po2soActive_.set(false);
            } finally {
                po2soCallLock_.unlock();
            }
        }

        void lockRaw() {
            ecatLock_.lock();
        }

        void unlockRaw() {
            ecatLock_.unlock();
        }

        <T> T execute(Supplier<T> action) {
            if (isPo2soDelegatedOnCurrentThread()) {
                po2soCallLock_.lock();
                try {
                    if (po2soActive_.get()) {
                        return action.get();
                    }
                } finally {
                    po2soCallLock_.unlock();
                }
            }
            ecatLock_.lock();
            try {
                return action.get();
            } finally {
                ecatLock_.unlock();
            }
        }

        void run(Runnable action) {
            if (isPo2soDelegatedOnCurrentThread()) {
                po2soCallLock_.lock();
                try {
                    if (po2soActive_.get()) {
                        action.run();
                        return;
                    }
                } finally {
                    po2soCallLock_.unlock();
                }
            }
            ecatLock_.lock();
            try {
                action.run();
            } finally {
                ecatLock_.unlock();
            }
        }

        static void runWithLock(Object lock, Runnable action) {
            if (lock instanceof SoemContextLock contextLock) {
                contextLock.run(action);
            } else {
                synchronized (lock) {
                    action.run();
                }
            }
        }

        static <T> T callWithLock(Object lock, Supplier<T> action) {
            if (lock instanceof SoemContextLock contextLock) {
                return contextLock.execute(action);
            } else {
                synchronized (lock) {
                    return action.get();
                }
            }
        }
    }

    /**
     * lock of the native calls of the context of SOEM. The monitor task, the
     * leave of the ecat thread and the calls of the java side (sdo read, sdo
     * write and slaveinfo) never use the context at the same time. The cyclic
     * thread of the process data is a native thread that never takes this lock,
     * so the lock only serializes the java calls.
     */
    private final SoemContextLock ecatLock_ = new SoemContextLock();

    /**
     * Acquires {@code ioLock_.readLock()} unless running inside an active FX PO2SO delegation,
     * where the calling thread already holds the read or lifecycle lock and a queued writer in
     * {@link #close} would otherwise deadlock against the FX callback.
     *
     * @return {@code true} if the read lock was acquired and must be unlocked by the caller
     */
    private boolean acquireIoReadLock() {
        if (ecatLock_.isPo2soDelegatedOnCurrentThread()) {
            return false;
        }
        ioLock_.readLock().lock();
        return true;
    }

    private void releaseIoReadLock(boolean acquired) {
        if (acquired) {
            ioLock_.readLock().unlock();
        }
    }

    /**
     *
     */
    public Soem() {
        soem_ = null;
        runtime_ = null;
        parcel_ = null;
        context_ = null;
        ecatThread_ = null;
        pIOmap_ = null;
        ioMapSize_ = 0;
        notifyCheck_ = false;
    }

    Soem(SoemLibrary soem, jnr.ffi.Runtime runtime) {
        soem_ = soem;
        runtime_ = runtime;
        parcel_ = null;
        context_ = null;
        ecatThread_ = null;
        pIOmap_ = null;
        ioMapSize_ = 0;
        notifyCheck_ = false;
    }

    Soem(SoemLibrary soem, jnr.ffi.Runtime runtime, SoemEtherCATMain.ecx_contextt context,
            SoemEtherCAT.ecx_parcelt parcel, SoemEcatThread ecatThread) {
        soem_ = soem;
        runtime_ = runtime;
        context_ = context;
        parcel_ = parcel;
        ecatThread_ = ecatThread;
        pIOmap_ = null;
        ioMapSize_ = 0;
        notifyCheck_ = false;
    }

    SoemContextLock ecatLockForTest() {
        return ecatLock_;
    }

    public Boolean load(Path libraryPath) {
        synchronized (lifecycleLock_) {
            if ((soem_ == null) && (runtime_ == null)) {
                if ((libraryPath == null) || !Files.isRegularFile(libraryPath)) {
                    Console.write(Soem.class.getName(), I18n.get("log.soem.libraryLoadFailed", libraryPath), true);
                    return null;
                }
                try {
                    Path canonical = libraryPath.toRealPath();
                    String libraryName = JavaLibrary.removeFileExtension(canonical.getFileName());

                    if (JavaLibrary.isLinux() || JavaLibrary.isMac()) {
                        // the loader of jnr-ffi adds the "lib" prefix of the file by
                        // himself : only the name of the library is needed
                        libraryName = JavaLibrary.stripLibraryPrefix(libraryName);
                    }

                    Path parent = canonical.getParent();
                    if (parent != null) {
                        JavaLibrary.addLibraryPath(parent, libraryName, false);
                    }
                    SoemLibrary soem = LibraryLoader.create(SoemLibrary.class).load(canonical.toString());
                    jnr.ffi.Runtime runtime = jnr.ffi.Runtime.getRuntime(soem);
                    if (!verifyNativeAbi(soem, runtime)) {
                        return null;
                    }
                    soem_ = soem;
                    runtime_ = runtime;
                    return true;
                } catch (UnsatisfiedLinkError ex) {
                    Console.write(Soem.class.getName(), I18n.get("log.soem.libraryLoadFailed", libraryPath), true);
                    soem_ = null;
                    runtime_ = null;
                    return null;
                } catch (IOException | RuntimeException ex) {
                    Console.writeStackTrace(Soem.class.getName(), ex);
                    soem_ = null;
                    runtime_ = null;
                    return null;
                }
            }
            return false;
        }
    }

    /**
     * verify that the native library constants and struct byte sizes match the
     * JNR-FFI definitions before any context or parcel is allocated. Older
     * DecoTofu-SOEM builds that do not export introspection symbols are tolerated.
     */
    static boolean verifyNativeAbi(SoemLibrary soem, jnr.ffi.Runtime runtime) {
        if ((soem == null) || (runtime == null)) {
            return false;
        }
        try {
            int maxSlave = soem.ec_max_slave();
            if (maxSlave != SoemEtherCATMain.EC_MAXSLAVE) {
                Console.write(Soem.class.getName(),
                        I18n.get("log.soem.abiMaxSlave", SoemEtherCATMain.EC_MAXSLAVE, maxSlave), true);
                return false;
            }
            int maxGroup = soem.ec_max_group();
            if (maxGroup != SoemEtherCATMain.EC_MAXGROUP) {
                Console.write(Soem.class.getName(),
                        I18n.get("log.soem.abiMaxGroup", SoemEtherCATMain.EC_MAXGROUP, maxGroup), true);
                return false;
            }
            long expectedParcel = SoemEtherCATMain.ecx_contextt.alignedSize(new SoemEtherCAT.ecx_parcelt(runtime));
            long actualParcel = soem.ec_sizeof_parcel();
            if (actualParcel != expectedParcel) {
                Console.write(Soem.class.getName(),
                        I18n.get("log.soem.abiParcelSize", expectedParcel, actualParcel), true);
                return false;
            }
            long expectedSlave = SoemEtherCATMain.ecx_contextt.alignedSize(new SoemEtherCATMain.ec_slavet(runtime));
            long actualSlave = soem.ec_sizeof_slave();
            if (actualSlave != expectedSlave) {
                Console.write(Soem.class.getName(),
                        I18n.get("log.soem.abiSlaveSize", expectedSlave, actualSlave), true);
                return false;
            }
            long expectedGroup = SoemEtherCATMain.ecx_contextt.alignedSize(new SoemEtherCATMain.ec_groupt(runtime));
            long actualGroup = soem.ec_sizeof_group();
            if (actualGroup != expectedGroup) {
                Console.write(Soem.class.getName(),
                        I18n.get("log.soem.abiGroupSize", expectedGroup, actualGroup), true);
                return false;
            }
            long expectedContext = SoemEtherCATMain.ecx_contextt.expectedByteSize(runtime);
            long actualContext = soem.ec_sizeof_context();
            if (actualContext != expectedContext) {
                Console.write(Soem.class.getName(),
                        I18n.get("log.soem.abiContextSize", expectedContext, actualContext), true);
                return false;
            }
        } catch (UnsatisfiedLinkError ex) {
            try {
                soem.ec_nextmbxcnt(0);
                return true;
            } catch (UnsatisfiedLinkError ex2) {
                return false;
            }
        }
        return true;
    }

    public boolean isLoaded() {
        return (soem_ != null) && (runtime_ != null);
    }

    public boolean isRunning() {
        SoemEcatThread ecatThread = ecatThread_;
        return (ecatThread != null) && ecatThread.isInitialized();
    }

    public String version() {
        SoemLibrary soem = soem_;
        if (soem != null) {
            try {
                return soem.ec_version();
            } catch (UnsatisfiedLinkError ex) {
                return null;
            }
        }
        return null;
    }

    public Boolean init(int ioSize) {
        synchronized (lifecycleLock_) {
            if (soem_ != null) {
                if (ioSize <= 0) {
                    return false;
                }
                if ((parcel_ == null) && (context_ == null) && (pIOmap_ == null) && (ecatThread_ == null)) {
                    SoemEtherCATMain.ecx_contextt ctx = soem_.ec_malloc_context();
                    if (ctx == null) {
                        return false;
                    }
                    ctx = ctx.register();
                    SoemEtherCAT.ecx_parcelt parcel = soem_.ec_malloc_parcel(ctx);
                    if (parcel == null) {
                        soem_.ec_free_context(ctx);
                        return false;
                    }
                    parcel = parcel.register();
                    Pointer pIOmap;
                    try {
                        pIOmap = Memory.allocateDirect(runtime_, ioSize, true);
                    } catch (Throwable t) {
                        soem_.ec_free_parcel(parcel);
                        soem_.ec_free_context(ctx);
                        if (t instanceof OutOfMemoryError) {
                            Console.writeStackTrace(Soem.class.getName(), t);
                            return false;
                        }
                        if (t instanceof Error err) {
                            throw err;
                        }
                        Console.writeStackTrace(Soem.class.getName(), t);
                        return false;
                    }
                    pIOmap_ = pIOmap;
                    ioMapSize_ = ioSize;
                    context_ = ctx;
                    parcel_ = parcel;
                    SoemEcatThread ecatThread = new SoemEcatThread(soem_, parcel_, context_, ecatLock_);
                    for (SoemPluginListener monitorListener : monitorListeners_) {
                        ecatThread.addSoemEcatListener(monitorListener);
                    }
                    ecatThread.setNotifyCheck(notifyCheck_ || !monitorListeners_.isEmpty());
                    ecatThread_ = ecatThread;
                    return true;
                }
                return false;
            }
            return null;
        }
    }

    public Boolean po2so(int slave, long eep_man, long eep_id, Callable<Integer> func) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            if (soem_ != null) {
                SoemEcatThread ecatThread = ecatThread_;
                if (ecatThread != null) {
                    ecatThread.po2so(slave, eep_man, eep_id, func);
                    return true;
                }
                return false;
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Boolean start(String ifname, String ifname2, long cycletime, SoemPluginListener listener) {
        synchronized (lifecycleLock_) {
            if (soem_ != null) {
                if (cycletime <= 0) {
                    Console.write(Soem.class.getName(), I18n.get("log.soem.invalidCycleTime", cycletime), true);
                    return false;
                }
                SoemEcatThread ecatThread = ecatThread_;
                SoemEtherCAT.ecx_parcelt parcel = parcel_;
                Pointer pIOmap = pIOmap_;
                long ioSize = ioMapSize_;
                if ((ecatThread != null) && (parcel != null) && (pIOmap != null)) {
                    if (listener != null) {
                        ecatThread.addSoemEcatListener(listener);
                    }
                    for (SoemPluginListener monitorListener : monitorListeners_) {
                        ecatThread.addSoemEcatListener(monitorListener);
                    }
                    ecatThread.setNotifyCheck(notifyCheck_ || !monitorListeners_.isEmpty());
                    if (ecatThread.init(ifname, ifname2, pIOmap, ioSize)) {
                        activeIfname_ = ifname;
                        activeIfname2_ = ifname2;
                        parcel.wkc.set(0);
                        parcel.cycletime.set(cycletime);
                        parcel.dorun.set(SoemOsal.TRUE);
                        if (!ecatThread.startMonitor()) {
                            parcel.dorun.set(SoemOsal.FALSE);
                            ecatThread.initFail();
                            activeIfname_ = null;
                            activeIfname2_ = null;
                            return false;
                        }
                        if (Platform.isFxApplicationThread()) {
                            runEcatThread(ecatThread);
                        } else {
                            try {
                                Platform.runLater(() -> runEcatThread(ecatThread));
                            } catch (IllegalStateException ex) {
                                parcel.dorun.set(SoemOsal.FALSE);
                                ecatThread.initFail();
                                activeIfname_ = null;
                                activeIfname2_ = null;
                                Console.writeStackTrace(Soem.class.getName(), ex);
                                return false;
                            }
                        }
                        return true;
                    }
                }
                return false;
            }
            return null;
        }
    }

    private void runEcatThread(SoemEcatThread expected) {
        if ((expected == null) || (ecatThread_ != expected) || !expected.isInitialized() || expected.isExiting()) {
            return;
        }
        if (expected.getState() == Worker.State.READY) {
            expected.start();
        } else {
            expected.restart();
        }
    }

    public Boolean setNotifyCheck(boolean state) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            notifyCheck_ = state;
            SoemEcatThread ecatThread = ecatThread_;
            if (ecatThread != null) {
                return ecatThread.setNotifyCheck(notifyCheck_ || !monitorListeners_.isEmpty());
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public void addMonitorListener(SoemPluginListener listener) {
        if (listener == null) {
            return;
        }
        monitorListeners_.addIfAbsent(listener);
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEcatThread ecatThread = ecatThread_;
            if (ecatThread != null) {
                ecatThread.addSoemEcatListener(listener);
                ecatThread.setNotifyCheck(true);
            }
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public void removeMonitorListener(SoemPluginListener listener) {
        if (listener == null) {
            return;
        }
        monitorListeners_.remove(listener);
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEcatThread ecatThread = ecatThread_;
            if (ecatThread != null) {
                ecatThread.removeSoemEcatListener(listener);
                ecatThread.setNotifyCheck(notifyCheck_ || !monitorListeners_.isEmpty());
            }
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Boolean close(SoemPluginListener listener) {
        synchronized (lifecycleLock_) {
            if (soem_ != null) {
                SoemEcatThread ecatThread = ecatThread_;
                SoemEtherCAT.ecx_parcelt parcel = parcel_;
                SoemEtherCATMain.ecx_contextt context = context_;
                // the port of SOEM is closed only when ecx_init() opened it
                boolean closePort = (ecatThread != null) && ecatThread.isPortOpen();

                if ((ecatThread != null) && (parcel != null)) {
                    // stop the cyclic process before to wait the end of the native calls
                    parcel.dorun.set(SoemOsal.FALSE);
                }
                if (ecatThread != null) {
                    ecatThread.exit();
                    if (Platform.isFxApplicationThread()) {
                        ecatThread.cancel();
                    } else {
                        try {
                            Platform.runLater(ecatThread::cancel);
                        } catch (IllegalStateException ex) {
                        }
                    }
                    ecatThread.removeSoemEcatListener(listener);
                    if (!ecatThread.awaitTermination(ECAT_TERMINATION_WAIT_MILLIS)) {
                        // the native calls of the java tasks are still running : keep the native
                        // memory to avoid a crash
                        Console.write(Soem.class.getName(), I18n.get("log.soem.ecatTasksRunning"), true);
                        return false;
                    }
                    // the thread of the process data is a thread of the shared library and not a
                    // java task : it has to be out of ecatthread() before the parcel is freed
                    if (!waitEcatThread(soem_, parcel)) {
                        Console.write(Soem.class.getName(), I18n.get("log.soem.ecatThreadRunning"), true);
                        return false;
                    }
                    // every native call is over : the slaves can be left in INIT state
                    ecatThread.shutdown();
                }
                ioLock_.writeLock().lock();
                try {
                    ecatLock_.lockRaw();
                    try {
                        ecatThread_ = null;
                        parcel_ = null;
                        context_ = null;
                        pIOmap_ = null;
                        ioMapSize_ = 0;
                        activeIfname_ = null;
                        activeIfname2_ = null;

                        if (parcel != null) {
                            parcel.dorun.set(SoemOsal.FALSE);
                            soem_.ec_free_parcel(parcel);
                        }
                        if (context != null) {
                            if (closePort) {
                                soem_.ecx_close(context);
                            }
                            soem_.ec_free_context(context);
                        }
                    } finally {
                        ecatLock_.unlockRaw();
                    }
                } finally {
                    ioLock_.writeLock().unlock();
                }
                return true;
            }
            return null;
        }
    }

    /**
     * wait the end of the native thread of the process data started by ec_run().
     * dorun = FALSE only asks that thread to leave its loop : the parcel of the
     * thread and the context it uses have to live until the thread is really out
     * of ecatthread().
     *
     * @return true when the thread is known to be out of ecatthread(); false on
     * timeout, interrupt, or when the native library cannot join the thread so
     * {@link #close} preserves native memory instead of risking use-after-free
     */
    private boolean waitEcatThread(SoemLibrary soem, SoemEtherCAT.ecx_parcelt parcel) {
        if ((soem == null) || (parcel == null)) {
            return true;
        }
        try {
            int ret;
            try {
                ret = soem.ec_stop(parcel, ECAT_THREAD_JOIN_WAIT_MILLIS);
            } catch (UnsatisfiedLinkError ex) {
                ret = soem.ec_wait_thread(parcel, ECAT_THREAD_JOIN_WAIT_MILLIS);
            }

            if (ret > 0) {
                return true;
            }
            if (ret == 0) {
                return false;
            }
            // the shared library can not wait the native thread on this platform
            Console.write(Soem.class.getName(), I18n.get("log.soem.ecatThreadNotJoinable"), true);
        } catch (UnsatisfiedLinkError ex) {
            // the shared library has no ec_wait_thread() : the worst time of one
            // cycle is waited, then we fail closed rather than risking use-after-free
            Console.write(Soem.class.getName(), I18n.get("log.soem.waitThreadNotExported"), true);
        }
        try {
            TimeUnit.MILLISECONDS.sleep((parcel.cycletime.get() / EC_NSEC_PER_MILLIS)
                    + (SoemEtherCATType.EC_TIMEOUTRET / 1000) + ECAT_CYCLE_WAIT_MARGIN_MILLIS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        return false;
    }

    private static boolean isPortOpen(SoemEcatThread ecatThread) {
        return (ecatThread != null) && ecatThread.isPortOpen();
    }

    public Integer slavecount() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (context != null) {
                return context.slavecount.get();
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    /**
     * check the slave index against the slave list of the context
     *
     * @param context
     * @param slave
     * @return
     */
    private static boolean checkSlave(SoemEtherCATMain.ecx_contextt context, int slave) {
        return (context != null) && (slave >= 0) && (slave <= context.slavecount.get())
                && (slave < context.slavelist.length);
    }

    public Integer state(int slave) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (checkSlave(context, slave)) {
                return context.slavelist[slave].state.get();
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Boolean islost(int slave) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (checkSlave(context, slave)) {
                return (context.slavelist[slave].islost.get() == SoemOsal.TRUE);
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Boolean docheckstate() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (context != null) {
                return (context.grouplist[0].docheckstate.get() == SoemOsal.TRUE);
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Boolean setOverlappedMode(boolean enable) {
        synchronized (lifecycleLock_) {
            if (soem_ == null) {
                return null;
            }
            SoemEtherCATMain.ecx_contextt context = context_;
            SoemEcatThread ecatThread = ecatThread_;
            if ((context != null) && ((ecatThread == null) || (!ecatThread.isPortOpen() && !ecatThread.isInitialized()))) {
                context.overlappedMode.set((short) (enable ? SoemOsal.TRUE : SoemOsal.FALSE));
                return true;
            }
            return false;
        }
    }

    public Boolean isOverlappedMode() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (context != null) {
                return (context.overlappedMode.get() == SoemOsal.TRUE);
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Boolean setPackedMode(boolean enable) {
        synchronized (lifecycleLock_) {
            if (soem_ == null) {
                return null;
            }
            SoemEtherCATMain.ecx_contextt context = context_;
            SoemEcatThread ecatThread = ecatThread_;
            if ((context != null) && ((ecatThread == null) || (!ecatThread.isPortOpen() && !ecatThread.isInitialized()))) {
                context.packedMode.set((short) (enable ? SoemOsal.TRUE : SoemOsal.FALSE));
                return true;
            }
            return false;
        }
    }

    public Boolean isPackedMode() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (context != null) {
                return (context.packedMode.get() == SoemOsal.TRUE);
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Boolean enableCyclicMailbox(int slave) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            if (soem == null) {
                return null;
            }
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((slave >= 1) && checkSlave(context, slave) && isPortOpen(ecatThread_)) {
                return ecatLock_.execute(() -> {
                    if ((context_ == context) && isPortOpen(ecatThread_)) {
                        return soem.ecx_slavembxcyclic(context, slave) > 0;
                    }
                    return false;
                });
            }
            return false;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Boolean dcsync0(int slave, boolean act, long cyclTime, int cyclShift) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            if (soem == null) {
                return null;
            }
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((slave >= 1) && checkSlave(context, slave) && isPortOpen(ecatThread_)
                    && (cyclTime >= 0) && (cyclTime <= 0xFFFFFFFFL)) {
                return ecatLock_.execute(() -> {
                    if ((context_ == context) && isPortOpen(ecatThread_)) {
                        soem.ecx_dcsync0(context, slave, act ? SoemOsal.TRUE : SoemOsal.FALSE, cyclTime, cyclShift);
                        return true;
                    }
                    return false;
                });
            }
            return false;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Boolean dcsync01(int slave, boolean act, long cyclTime0, long cyclTime1, int cyclShift) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            if (soem == null) {
                return null;
            }
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((slave >= 1) && checkSlave(context, slave) && isPortOpen(ecatThread_)
                    && (cyclTime0 > 0) && (cyclTime0 <= 0xFFFFFFFFL)
                    && (cyclTime1 >= 0) && (cyclTime1 <= 0xFFFFFFFFL)) {
                return ecatLock_.execute(() -> {
                    if ((context_ == context) && isPortOpen(ecatThread_)) {
                        soem.ecx_dcsync01(context, slave, act ? SoemOsal.TRUE : SoemOsal.FALSE, cyclTime0, cyclTime1,
                                cyclShift);
                        return true;
                    }
                    return false;
                });
            }
            return false;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Integer wkc() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCAT.ecx_parcelt parcel = parcel_;
            if (parcel != null) {
                return parcel.wkc.get();
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Integer expectedWkc() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (context != null) {
                return computeExpectedWkc(context, 0);
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    /**
     * Compute expected working counter for an EtherCAT group while compensating
     * for upstream SOEM {@code ecx_config_create_mbxstatus_mappings()} checking
     * {@code !Ibytes} instead of {@code !Ibits}. Slaves with 1..7 input bits have
     * {@code Ibytes == 0} in SOEM, causing {@code inputsWKC} to be incremented twice
     * for one LRW datagram whose hardware read WKC is at most 1 per slave.
     */
    static int computeExpectedWkc(SoemEtherCATMain.ecx_contextt context, int group) {
        if ((context == null) || (context.grouplist == null)
                || (group < 0) || (group >= context.grouplist.length)) {
            return 0;
        }
        SoemEtherCATMain.ec_groupt grp = context.grouplist[group];
        if (grp == null) {
            return 0;
        }
        int outputsWkc = grp.outputsWKC.get();
        int inputsWkc = grp.inputsWKC.get();
        int slaveCount = (context.slavecount != null) ? context.slavecount.get() : 0;
        if ((slaveCount > 0) && (grp.blockLRW.get() == 0) && (grp.nsegments.get() <= 1)
                && (context.slavelist != null)) {
            int maxSingleSegmentReadWkc = 0;
            int bitOnlyMbxSlaves = 0;
            for (int i = 1; (i < context.slavelist.length) && (i <= slaveCount); i++) {
                SoemEtherCATMain.ec_slavet sl = context.slavelist[i];
                if ((sl == null) || ((group != 0) && (sl.group.get() != group))) {
                    continue;
                }
                boolean hasInput = (sl.Ibits.get() > 0) || (sl.Ibytes.get() > 0);
                boolean hasMbxStatus = (sl.mbx_l.get() > 0)
                        && ((sl.mbxstatus.get() != null) || hasMbxStatusFmmu(sl));
                if (hasInput || hasMbxStatus) {
                    maxSingleSegmentReadWkc++;
                }
                if ((sl.Ibits.get() > 0) && (sl.Ibytes.get() == 0) && hasMbxStatus) {
                    bitOnlyMbxSlaves++;
                }
            }
            if ((bitOnlyMbxSlaves > 0) && (inputsWkc > maxSingleSegmentReadWkc)) {
                inputsWkc = maxSingleSegmentReadWkc;
            }
        }
        return (outputsWkc * 2) + inputsWkc;
    }

    private static boolean hasMbxStatusFmmu(SoemEtherCATMain.ec_slavet slave) {
        if ((slave == null) || (slave.FMMU == null)) {
            return false;
        }
        for (SoemEtherCATMain.ec_fmmut fmmu : slave.FMMU) {
            if ((fmmu != null) && (fmmu.FMMUactive.get() != 0) && (fmmu.PhysStart.get() == ECT_REG_SM1STAT)) {
                return true;
            }
        }
        return false;
    }

    public Long dcTime() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (context != null) {
                return context.DCtime.get();
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Boolean isError() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem != null) && (context != null)) {
                return ecatLock_.execute(() -> {
                    if (context_ == context) {
                        return soem.ecx_iserror(context) == SoemOsal.TRUE;
                    }
                    return null;
                });
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public String popError() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem != null) && (context != null)) {
                return ecatLock_.execute(() -> {
                    if ((context_ == context) && (soem.ecx_iserror(context) == SoemOsal.TRUE)) {
                        return soem.ecx_elist2string(context);
                    }
                    return null;
                });
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Byte[] sdoRead(int slave, int index, int subIndex, int byteSize) {
        return sdoRead(slave, index, subIndex, false, byteSize);
    }

    public Byte[] sdoRead(int slave, int index, int subIndex, boolean completeAccess, int byteSize) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            jnr.ffi.Runtime runtime = runtime_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem != null) && (runtime != null) && (slave >= 1) && checkSlave(context, slave)
                    && isPortOpen(ecatThread_) && (byteSize > 0)) {
                Pointer psize = Memory.allocate(runtime, Integer.BYTES);
                Pointer p = Memory.allocate(runtime, byteSize);

                psize.putInt(0, byteSize);
                // the mailbox of the slave is shared with the monitor task
                int wkc = ecatLock_.execute(() -> {
                    if ((context_ == context) && isPortOpen(ecatThread_)) {
                        return soem.ecx_SDOread(context, slave, index, subIndex,
                                completeAccess ? SoemOsal.TRUE : SoemOsal.FALSE, psize, p,
                                SoemEtherCATType.EC_TIMEOUTRXM);
                    }
                    return 0;
                });
                if (wkc > 0) {
                    int size = psize.getInt(0);
                    if ((size < 0) || (size > byteSize)) {
                        Console.write(Soem.class.getName(),
                                I18n.get("log.soem.sdoReadSizeMismatch", slave, Integer.toHexString(index), size,
                                        byteSize),
                                true);
                        return null;
                    }
                    Byte[] result = new Byte[size];
                    for (int i = 0; i < result.length; i++) {
                        result[i] = p.getByte(i);
                    }
                    return result;
                }
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Integer sdoWrite(int slave, int index, int subIndex, byte[] value) {
        return sdoWrite(slave, index, subIndex, false, value);
    }

    public Integer sdoWrite(int slave, int index, int subIndex, boolean completeAccess, byte[] value) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            jnr.ffi.Runtime runtime = runtime_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem != null) && (runtime != null) && (slave >= 1) && checkSlave(context, slave)
                    && isPortOpen(ecatThread_) && (value != null) && (value.length > 0)) {
                Pointer p = Memory.allocate(runtime, value.length);

                p.put(0, value, 0, value.length);
                // the mailbox of the slave is shared with the monitor task
                return ecatLock_.execute(() -> {
                    if ((context_ == context) && isPortOpen(ecatThread_)) {
                        return soem.ecx_SDOwrite(context, slave, index, subIndex,
                                completeAccess ? SoemOsal.TRUE : SoemOsal.FALSE, value.length, p,
                                SoemEtherCATType.EC_TIMEOUTRXM);
                    }
                    return null;
                });
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Long in(int slave, long bitsOffset, long bitsMask) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (isRunning() && checkSlave(context, slave)) {
                SoemEtherCATMain.ec_slavet sl = context.slavelist[slave];

                return readBits(bitsOffset, bitsMask, sl.inputs.get(), sl.Istartbit.get(), sl.Ibits.get());
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Long out(int slave, long bitsOffset, long bitsMask) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (isRunning() && checkSlave(context, slave)) {
                SoemEtherCATMain.ec_slavet sl = context.slavelist[slave];

                return readBits(bitsOffset, bitsMask, sl.outputs.get(), sl.Ostartbit.get(), sl.Obits.get());
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    /**
     * read the variable of a slave in the map of the inputs or of the outputs :
     * the bits of the neighbours of the slave are never read
     *
     * @param bitsOffset offset of the variable in the bits of the slave
     * @param bitsMask bit mask of the variable (non-zero, all 64 bits supported)
     * @param map map of the slave, null when the slave has none
     * @param mapStartbit bit offset of the map of the slave in the first byte of
     * the map of the group
     * @param mapBits number of the bits of the map of the slave
     * @return the value of the variable, null when it is not in the map
     */
    static Long readBits(long bitsOffset, long bitsMask, Pointer map, int mapStartbit, long mapBits) {
        if ((map == null) || (bitsMask == 0) || (bitsOffset < 0) || (bitsOffset >= mapBits)) {
            return null;
        }
        long bits = mapBits - bitsOffset;

        if (bits < SoemBits.MAX_BITS) {
            bitsMask &= (1L << bits) - 1;
        }
        if (bitsMask == 0) {
            return 0L;
        }
        return SoemBits.read(map, bitsOffset / 8, mapStartbit + ((int) (bitsOffset % 8)), bitsMask,
                SoemBits.mapBytes(mapStartbit, mapBits));
    }

    public Long out(int slave, long bitsOffset, long bitsMask, long value) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            SoemEcatThread ecatThread = ecatThread_;
            if (isRunning() && checkSlave(context, slave) && (ecatThread != null)) {
                if ((bitsOffset >= 0) && (bitsOffset < context.slavelist[slave].Obits.get())) {
                    return ecatThread.out(slave, bitsOffset, bitsMask, value);
                }
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    /**
     * the network adapters of the machine that SOEM can open
     *
     * @return a JSON object {"description" : "adapter name", ...} in the order
     * the machine reports them, "{}" when the machine has no adapter for SOEM,
     * null when the shared library of SOEM is not loaded or the call failed
     */
    public String find_adapters() {
        SoemLibrary soem = soem_;
        jnr.ffi.Runtime runtime = runtime_;
        if ((soem != null) && (runtime != null)) {
            // the order of the machine is kept : the description is only a label
            // for the user, the name behind it is what SOEM opens
            Map<String, String> adapters = new LinkedHashMap<>();
            Pointer list = null;

            try {
                list = soem.ec_adapters();
                if (list != null) {
                    SoemEtherCATMain.ec_adaptert adapter = new SoemEtherCATMain.ec_adaptert(runtime);

                    adapter.useMemory(list);
                    for (int i = 0; (adapter != null) && (i < ADAPTERS_MAX); i++) {
                        String name = adapter.name.get();

                        if ((name != null) && !name.isEmpty()) {
                            String desc = adapter.desc.get();
                            String label = ((desc == null) || desc.trim().isEmpty()) ? name : desc;
                            if (adapters.containsKey(label)) {
                                String base = label + " (" + name + ")";
                                label = base;
                                int suffix = 2;
                                while (adapters.containsKey(label)) {
                                    label = base + " #" + suffix++;
                                }
                            }
                            adapters.put(label, name);
                        }
                        adapter = adapter.getNext(runtime);
                    }
                }
                if (adapters.isEmpty()) {
                    // an empty answer is a machine without adapter or a shared
                    // library of an other build : the user has to know which one
                    Console.write(Soem.class.getName(), I18n.get("log.soem.noAdapterFound"), true);
                }
                return gson_.toJson(adapters);
            } catch (IllegalArgumentException | ClassCastException | StackOverflowError | UnsatisfiedLinkError ex) {
                // UnsatisfiedLinkError : the shared library is from a build that
                // does not export ec_adapters() yet
                Console.writeStackTrace(Soem.class.getName(), ex);
            } finally {
                if (list != null) {
                    soem.ec_free_adapters_list(list);
                }
            }
        }
        return null;
    }

    public String slaveinfo(boolean printSDO, boolean printMAP) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            jnr.ffi.Runtime runtime = runtime_;
            SoemEtherCATMain.ecx_contextt context = context_;
            Pointer pIOmap = pIOmap_;
            if ((soem != null) && (runtime != null) && (context != null) && isPortOpen(ecatThread_)) {
                // the mailboxes and the state of the slaves are read : the monitor
                // task and the sdo calls of the java side use them at the same time
                return ecatLock_.execute(() -> {
                    if ((context_ == context) && isPortOpen(ecatThread_)) {
                        SoemSlaveInfo soemSlaveInfo = new SoemSlaveInfo(soem, runtime, context, pIOmap);
                        return gson_.toJson(soemSlaveInfo.info(printSDO, printMAP));
                    }
                    return null;
                });
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public SoemDiagnostics.SoemBusSnapshot busSnapshot() {
        SoemLibrary soem = soem_;
        if (soem == null) {
            return new SoemDiagnostics.SoemBusSnapshot(
                    false, false, null, null, null,
                    0, 0, 0, 0, 0L, 0L, 0L,
                    false, false, false, false, false,
                    0, 0, 0, List.of());
        }
        String version = version();
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            SoemEtherCAT.ecx_parcelt parcel = parcel_;
            SoemEcatThread ecatThread = ecatThread_;
            boolean running = (ecatThread != null) && ecatThread.isInitialized();
            String primaryIf = activeIfname_;
            String secondaryIf = activeIfname2_;
            if ((context == null) || ((ecatThread != null) && ecatThread.isInitializing())) {
                return new SoemDiagnostics.SoemBusSnapshot(
                        true, running, version, primaryIf, secondaryIf,
                        0, 0, 0, 0, 0L, 0L, 0L,
                        false, false, false, false, false,
                        0, 0, 0, List.of());
            }
            int masterState = context.slavelist[0].state.get();
            int count = context.slavecount.get();
            int wkc = (parcel != null) ? parcel.wkc.get() : 0;
            int expectedWkc = computeExpectedWkc(context, 0);
            long cycleTimeNs = (parcel != null) ? parcel.cycletime.get() : 0L;
            long dcTimeNs = context.DCtime.get();
            long rxFrames = context.port.stack.rxcnt.get();
            boolean hasError = context.ecaterror.get() == SoemOsal.TRUE;
            boolean doCheckState = context.grouplist[0].docheckstate.get() == SoemOsal.TRUE;
            boolean overlapped = context.overlappedMode.get() == SoemOsal.TRUE;
            boolean packed = context.packedMode.get() == SoemOsal.TRUE;
            boolean busHasDc = context.grouplist[0].hasdc.get() == SoemOsal.TRUE;
            int totalOutBytes = (int) context.grouplist[0].Obytes.get();
            int totalInBytes = (int) context.grouplist[0].Ibytes.get();
            int totalEbus = context.slavelist[0].Ebuscurrent.get();
            List<SoemDiagnostics.SoemSlaveSnapshot> slaves = extractSlaveSnapshots(soem, context);
            return new SoemDiagnostics.SoemBusSnapshot(
                    true, running, version, primaryIf, secondaryIf,
                    masterState, count, wkc, expectedWkc, cycleTimeNs, dcTimeNs, rxFrames,
                    hasError, doCheckState, overlapped, packed, busHasDc,
                    totalOutBytes, totalInBytes, totalEbus, slaves);
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public byte[] readSlaveInputsBytes(int slave) {
        return readSlavePdoBytes(slave, true);
    }

    public byte[] readSlaveOutputsBytes(int slave) {
        return readSlavePdoBytes(slave, false);
    }

    private byte[] readSlavePdoBytes(int slave, boolean inputs) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemEtherCATMain.ecx_contextt context = context_;
            if (!isRunning() || (slave < 1) || !checkSlave(context, slave)) {
                return null;
            }
            SoemEtherCATMain.ec_slavet sl = context.slavelist[slave];
            int bits = inputs ? sl.Ibits.get() : sl.Obits.get();
            int startbit = inputs ? sl.Istartbit.get() : sl.Ostartbit.get();
            Pointer ptr = inputs ? sl.inputs.get() : sl.outputs.get();
            if ((bits <= 0) || (ptr == null)) {
                return new byte[0];
            }
            int bytes = (int) Math.min((long) MAX_PDO_SNAPSHOT_BYTES, SoemBits.mapBytes(startbit, bits));
            if (bytes <= 0) {
                return new byte[0];
            }
            byte[] result = new byte[bytes];
            ptr.get(0, result, 0, bytes);
            return result;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public boolean refreshSlaveStates() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem != null) && (context != null) && isPortOpen(ecatThread_)) {
                Boolean ok = ecatLock_.execute(() -> {
                    if ((context_ == context) && isPortOpen(ecatThread_)) {
                        soem.ecx_readstate(context);
                        return true;
                    }
                    return false;
                });
                return Boolean.TRUE.equals(ok);
            }
            return false;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Integer requestSlaveState(int slave, int targetState) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem != null) && checkSlave(context, slave) && isPortOpen(ecatThread_)) {
                return ecatLock_.execute(() -> {
                    if ((context_ == context) && isPortOpen(ecatThread_)) {
                        context.slavelist[slave].state.set(targetState);
                        soem.ecx_writestate(context, slave);
                        soem.ecx_statecheck(context, slave, targetState & 0x0F, STATE_REQUEST_TIMEOUT_US);
                        soem.ecx_readstate(context);
                        return context.slavelist[slave].state.get();
                    }
                    return null;
                });
            }
            return null;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public boolean reconfigSlave(int slave) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem != null) && (slave >= 1) && checkSlave(context, slave) && isPortOpen(ecatThread_)) {
                Boolean ok = ecatLock_.execute(() -> {
                    if ((context_ == context) && isPortOpen(ecatThread_)) {
                        int st = soem.ecx_reconfig_slave(context, slave, SoemEtherCAT.EC_TIMEOUTMON);
                        soem.ecx_readstate(context);
                        return st >= SoemEtherCATType.ec_state.EC_STATE_PRE_OP.intValue();
                    }
                    return false;
                });
                return Boolean.TRUE.equals(ok);
            }
            return false;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public boolean recoverSlave(int slave) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem != null) && (slave >= 1) && checkSlave(context, slave) && isPortOpen(ecatThread_)) {
                Boolean ok = ecatLock_.execute(() -> {
                    if ((context_ == context) && isPortOpen(ecatThread_)) {
                        int res = soem.ecx_recover_slave(context, slave, SoemEtherCAT.EC_TIMEOUTMON);
                        soem.ecx_readstate(context);
                        return res > 0;
                    }
                    return false;
                });
                return Boolean.TRUE.equals(ok);
            }
            return false;
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public List<SoemDiagnostics.SoemEscErrorCounters> readAllEscErrorCounters() {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            jnr.ffi.Runtime runtime = runtime_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem == null) || (runtime == null) || (context == null) || !isPortOpen(ecatThread_)) {
                return List.of();
            }
            List<SoemDiagnostics.SoemEscErrorCounters> result = ecatLock_.execute(() -> {
                if ((context_ != context) || !isPortOpen(ecatThread_)) {
                    return List.of();
                }
                Pointer portPtr = resolvePortPointer(context);
                if (portPtr == null) {
                    return List.of();
                }
                Pointer buf = Memory.allocate(runtime, ESC_ERR_REG_BYTES);
                int count = context.slavecount.get();
                List<SoemDiagnostics.SoemEscErrorCounters> list = new ArrayList<>(Math.max(0, count));
                for (int i = 1; (i < context.slavelist.length) && (i <= count); i++) {
                    SoemEtherCATMain.ec_slavet sl = context.slavelist[i];
                    int configadr = sl.configadr.get();
                    String name = sl.name.get();
                    buf.setMemory(0, ESC_ERR_REG_BYTES, (byte) 0);
                    int wkc = soem.ecx_FPRD(portPtr, configadr, SoemEtherCATType.ECT_REG_RXERR,
                            ESC_ERR_REG_BYTES, buf, SoemEtherCATType.EC_TIMEOUTRET3);
                    boolean readOk = wkc > 0;
                    if (readOk) {
                        list.add(new SoemDiagnostics.SoemEscErrorCounters(
                                i, name, configadr, true,
                                ubyte(buf, 0), ubyte(buf, 1),
                                ubyte(buf, 2), ubyte(buf, 3),
                                ubyte(buf, 4), ubyte(buf, 5),
                                ubyte(buf, 6), ubyte(buf, 7),
                                ubyte(buf, 8), ubyte(buf, 9), ubyte(buf, 10), ubyte(buf, 11),
                                ubyte(buf, 12), ubyte(buf, 13),
                                ubyte(buf, 16), ubyte(buf, 17), ubyte(buf, 18), ubyte(buf, 19)));
                    } else {
                        list.add(new SoemDiagnostics.SoemEscErrorCounters(
                                i, name, configadr, false,
                                0, 0, 0, 0, 0, 0, 0, 0,
                                0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
                    }
                }
                return List.copyOf(list);
            });
            return (result != null) ? result : List.of();
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public boolean resetEscErrorCounters(int slave) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            jnr.ffi.Runtime runtime = runtime_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem == null) || (runtime == null) || (context == null) || !isPortOpen(ecatThread_)) {
                return false;
            }
            if ((slave != 0) && ((slave < 1) || !checkSlave(context, slave))) {
                return false;
            }
            Boolean ok = ecatLock_.execute(() -> {
                if ((context_ != context) || !isPortOpen(ecatThread_)) {
                    return false;
                }
                Pointer portPtr = resolvePortPointer(context);
                if (portPtr == null) {
                    return false;
                }
                Pointer buf = Memory.allocate(runtime, ESC_ERR_REG_BYTES);
                buf.setMemory(0, ESC_ERR_REG_BYTES, (byte) 0);
                if (slave == 0) {
                    return soem.ecx_BWR(portPtr, 0x0000, SoemEtherCATType.ECT_REG_RXERR,
                            ESC_ERR_REG_BYTES, buf, SoemEtherCATType.EC_TIMEOUTRET3) > 0;
                }
                int configadr = context.slavelist[slave].configadr.get();
                return soem.ecx_FPWR(portPtr, configadr, SoemEtherCATType.ECT_REG_RXERR,
                        ESC_ERR_REG_BYTES, buf, SoemEtherCATType.EC_TIMEOUTRET3) > 0;
            });
            return Boolean.TRUE.equals(ok);
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public SoemDiagnostics.SoemEscRegisterSnapshot readEscRegister(int slave, int regAddress, int byteLength) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            jnr.ffi.Runtime runtime = runtime_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem == null) || (runtime == null) || (context == null) || !isPortOpen(ecatThread_)
                    || (slave < 1) || !checkSlave(context, slave)
                    || (regAddress < 0) || (regAddress > 0xFFFF)
                    || (byteLength < 1) || (byteLength > MAX_ESC_REG_BYTES)) {
                return null;
            }
            return ecatLock_.execute(() -> {
                if ((context_ != context) || !isPortOpen(ecatThread_)) {
                    return null;
                }
                Pointer portPtr = resolvePortPointer(context);
                if (portPtr == null) {
                    return null;
                }
                Pointer buf = Memory.allocate(runtime, byteLength);
                buf.setMemory(0, byteLength, (byte) 0);
                int configadr = context.slavelist[slave].configadr.get();
                int wkc = soem.ecx_FPRD(portPtr, configadr, regAddress, byteLength, buf,
                        SoemEtherCATType.EC_TIMEOUTRET3);
                if (wkc > 0) {
                    byte[] bytes = new byte[byteLength];
                    buf.get(0, bytes, 0, byteLength);
                    return new SoemDiagnostics.SoemEscRegisterSnapshot(
                            slave, configadr, regAddress, true, wkc, bytes);
                }
                return new SoemDiagnostics.SoemEscRegisterSnapshot(
                        slave, configadr, regAddress, false, wkc, new byte[0]);
            });
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public Integer writeEscRegister(int slave, int regAddress, byte[] data) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            jnr.ffi.Runtime runtime = runtime_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem == null) || (runtime == null) || (context == null) || !isPortOpen(ecatThread_)
                    || (slave < 1) || !checkSlave(context, slave)
                    || (regAddress < 0) || (regAddress > 0xFFFF)
                    || (data == null) || (data.length < 1) || (data.length > MAX_ESC_REG_BYTES)) {
                return null;
            }
            return ecatLock_.execute(() -> {
                if ((context_ != context) || !isPortOpen(ecatThread_)) {
                    return null;
                }
                Pointer portPtr = resolvePortPointer(context);
                if (portPtr == null) {
                    return null;
                }
                Pointer buf = Memory.allocate(runtime, data.length);
                buf.put(0, data, 0, data.length);
                int configadr = context.slavelist[slave].configadr.get();
                return soem.ecx_FPWR(portPtr, configadr, regAddress, data.length, buf,
                        SoemEtherCATType.EC_TIMEOUTRET3);
            });
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public List<SoemDiagnostics.SoemOdEntry> readSlaveObjectDictionary(int slave) {
        SoemLibrary soem;
        jnr.ffi.Runtime runtime;
        SoemEtherCATMain.ecx_contextt context;
        SoemEtherCATCoE.ec_ODlistt odList;
        Pointer pODlist;
        int odEntries;

        boolean readLockAcquired = acquireIoReadLock();
        try {
            soem = soem_;
            runtime = runtime_;
            context = context_;
            if ((soem == null) || (runtime == null) || (context == null) || !isPortOpen(ecatThread_)
                    || (slave < 1) || !checkSlave(context, slave)) {
                return List.of();
            }
            if ((context.slavelist[slave].mbx_proto.get() & SoemEtherCATMain.ECT_MBXPROT_COE) == 0) {
                return List.of();
            }
            final SoemLibrary lockedSoem = soem;
            final jnr.ffi.Runtime lockedRuntime = runtime;
            final SoemEtherCATMain.ecx_contextt lockedContext = context;
            odList = new SoemEtherCATCoE.ec_ODlistt(lockedRuntime);
            pODlist = Memory.allocate(lockedRuntime, Struct.size(odList));
            pODlist.setMemory(0, Struct.size(odList), (byte) 0);
            odList.useMemory(pODlist);
            odList.Entries.set(0);

            Boolean listOk = ecatLock_.execute(() -> {
                if ((context_ != lockedContext) || !isPortOpen(ecatThread_)) {
                    return false;
                }
                return lockedSoem.ecx_readODlist(lockedContext, slave, odList) > 0;
            });
            if (!Boolean.TRUE.equals(listOk)) {
                return List.of();
            }
            odEntries = Math.clamp(odList.Entries.get(), 0, SoemEtherCATCoE.EC_MAXODLIST);
        } finally {
            releaseIoReadLock(readLockAcquired);
        }

        SoemEtherCATCoE.ec_OElistt oeList = new SoemEtherCATCoE.ec_OElistt(runtime);
        SoemLibrary.Uint8 maxSub = new SoemLibrary.Uint8(runtime);
        SoemLibrary.Int32 len = new SoemLibrary.Int32(runtime);
        Pointer pOElist = Memory.allocate(runtime, Struct.size(oeList));
        Pointer pMaxSub = Memory.allocate(runtime, Struct.size(maxSub));
        Pointer pLen = Memory.allocate(runtime, Struct.size(len));
        oeList.useMemory(pOElist);
        maxSub.useMemory(pMaxSub);
        len.useMemory(pLen);

        List<SoemDiagnostics.SoemOdEntry> entries = new ArrayList<>();
        for (int i = 0; i < odEntries; i++) {
            if (Thread.currentThread().isInterrupted()) {
                break;
            }
            final int itemIdx = i;
            final SoemLibrary lockedSoem = soem;
            final SoemEtherCATMain.ecx_contextt lockedContext = context;
            boolean itemLockAcquired = acquireIoReadLock();
            Boolean keepGoing;
            try {
                if ((soem_ != lockedSoem) || (context_ != lockedContext) || !isPortOpen(ecatThread_)) {
                    break;
                }
                keepGoing = ecatLock_.execute(() -> {
                    if ((context_ != lockedContext) || !isPortOpen(ecatThread_)) {
                        return false;
                    }
                    pOElist.setMemory(0, Struct.size(oeList), (byte) 0);
                    lockedSoem.ecx_readODdescription(lockedContext, itemIdx, odList);
                    lockedSoem.ecx_readOE(lockedContext, itemIdx, odList, oeList);
                    int idx = odList.Index[itemIdx].get();
                    short objCode = odList.ObjectCode[itemIdx].get();
                    String objName = (odList.Name[itemIdx] != null) ? odList.Name[itemIdx].toString() : "";
                    int maxSubVal;
                    if (objCode != SoemNames.ec_objecttype.OTYPE_VAR.intValue()) {
                        len.set(Struct.size(maxSub));
                        maxSub.set(0);
                        int subWkc = lockedSoem.ecx_SDOread(lockedContext, slave, idx, 0, SoemOsal.FALSE,
                                pLen, pMaxSub, SoemEtherCATType.EC_TIMEOUTRXM);
                        maxSubVal = (subWkc > 0) ? maxSub.get() : odList.MaxSub[itemIdx].get();
                    } else {
                        maxSubVal = odList.MaxSub[itemIdx].get();
                    }
                    int oeCount = Math.clamp(maxSubVal + 1, 0, SoemEtherCATCoE.EC_MAXOELIST);
                    int addedForObj = 0;
                    for (int j = 0; j < oeCount; j++) {
                        int dtype = oeList.DataType[j].get();
                        int bitLen = oeList.BitLength[j].get();
                        if ((dtype > 0) && (bitLen > 0)) {
                            int access = oeList.ObjAccess[j].get();
                            String entryName = (oeList.Name[j] != null) ? oeList.Name[j].toString() : "";
                            entries.add(new SoemDiagnostics.SoemOdEntry(
                                    idx, j, dtype, bitLen, access,
                                    SoemNames.dtype2string(dtype, bitLen),
                                    SoemNames.access2string(access),
                                    objName, entryName));
                            addedForObj++;
                        }
                    }
                    if (addedForObj == 0) {
                        entries.add(new SoemDiagnostics.SoemOdEntry(
                                idx, 0, odList.DataType[itemIdx].get(), 0, 0,
                                SoemNames.otype2string(objCode), "",
                                objName, objName));
                    }
                    return true;
                });
            } finally {
                releaseIoReadLock(itemLockAcquired);
            }
            if (!Boolean.TRUE.equals(keepGoing)) {
                break;
            }
        }
        return List.copyOf(entries);
    }

    public List<String> popAllErrors(int maxCount) {
        boolean readLockAcquired = acquireIoReadLock();
        try {
            SoemLibrary soem = soem_;
            SoemEtherCATMain.ecx_contextt context = context_;
            if ((soem == null) || (context == null) || (maxCount <= 0)) {
                return List.of();
            }
            List<String> result = ecatLock_.execute(() -> {
                if (context_ != context) {
                    return List.of();
                }
                int limit = Math.min(maxCount, 128);
                List<String> list = new ArrayList<>();
                for (int i = 0; i < limit; i++) {
                    if (soem.ecx_iserror(context) != SoemOsal.TRUE) {
                        break;
                    }
                    String err = soem.ecx_elist2string(context);
                    if ((err == null) || err.isBlank()) {
                        break;
                    }
                    list.add(err.trim());
                }
                return List.copyOf(list);
            });
            return (result != null) ? result : List.of();
        } finally {
            releaseIoReadLock(readLockAcquired);
        }
    }

    public SoemDiagnostics.SoemAdapterProbeResult probeAdapter(String ifname) {
        synchronized (lifecycleLock_) {
            SoemLibrary soem = soem_;
            if ((soem == null) || (ifname == null) || ifname.isBlank() || isRunning() || isPortOpen(ecatThread_)) {
                return null;
            }
            SoemEtherCATMain.ecx_contextt ctx = soem.ec_malloc_context();
            if (ctx == null) {
                return null;
            }
            ctx = ctx.register();
            try {
                if (soem.ecx_init(ctx, ifname) <= 0) {
                    return new SoemDiagnostics.SoemAdapterProbeResult(ifname, false, 0, List.of());
                }
                try {
                    int cfgRes = soem.ecx_config_init(ctx);
                    List<SoemDiagnostics.SoemSlaveSnapshot> slaves = (cfgRes > 0)
                            ? extractSlaveSnapshots(soem, ctx)
                            : List.of();
                    return new SoemDiagnostics.SoemAdapterProbeResult(ifname, true, cfgRes, slaves);
                } finally {
                    soem.ecx_close(ctx);
                }
            } finally {
                soem.ec_free_context(ctx);
            }
        }
    }

    private static List<SoemDiagnostics.SoemSlaveSnapshot> extractSlaveSnapshots(
            SoemLibrary soem, SoemEtherCATMain.ecx_contextt context) {
        int count = context.slavecount.get();
        List<SoemDiagnostics.SoemSlaveSnapshot> list = new ArrayList<>(Math.max(0, count));
        for (int i = 1; (i < context.slavelist.length) && (i <= count); i++) {
            SoemEtherCATMain.ec_slavet sl = context.slavelist[i];
            int alCode = sl.ALstatuscode.get();
            list.add(new SoemDiagnostics.SoemSlaveSnapshot(
                    i,
                    sl.name.get(),
                    sl.state.get(),
                    alCode,
                    safeAlStatusText(soem, alCode),
                    sl.islost.get() == SoemOsal.TRUE,
                    sl.configadr.get(),
                    sl.aliasadr.get(),
                    sl.eep_man.get(),
                    sl.eep_id.get(),
                    sl.eep_rev.get(),
                    sl.Obits.get(),
                    sl.Ibits.get(),
                    sl.hasdc.get() > 0,
                    sl.pdelay.get(),
                    sl.parent.get(),
                    sl.parentport.get(),
                    sl.activeports.get(),
                    sl.Ebuscurrent.get(),
                    sl.mbx_proto.get()));
        }
        return List.copyOf(list);
    }

    private static String safeAlStatusText(SoemLibrary soem, int alCode) {
        if (soem == null) {
            return "";
        }
        try {
            String text = soem.ec_ALstatuscode2string(alCode);
            return (text != null) ? text : "";
        } catch (UnsatisfiedLinkError | RuntimeException ex) {
            return "";
        }
    }

    private static Pointer resolvePortPointer(SoemEtherCATMain.ecx_contextt context) {
        if (context == null) {
            return null;
        }
        Pointer portPtr = Struct.getMemory(context.port);
        return (portPtr != null) ? portPtr : Struct.getMemory(context);
    }

    private static int ubyte(Pointer buf, long offset) {
        return Byte.toUnsignedInt(buf.getByte(offset));
    }
}
