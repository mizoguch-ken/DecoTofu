/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.soem;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import javax.swing.event.EventListenerList;
import jnr.ffi.Pointer;
import ken.mizoguch.console.Console;

/**
 *
 * @author mizoguch-ken
 */
public class SoemEcatCheck extends Service<Void> {

    private final EventListenerList eventListenerList_;
    private final CopyOnWriteArrayList<SoemPluginListener> listeners_;

    private final SoemLibrary soem_;

    private final Object ecatLock_;
    private final SoemEtherCAT.ecx_parcelt parcel_;
    private final SoemEtherCATMain.ecx_contextt context_;
    private final Map<Integer, Long> lastSafeOpWriteNanos_ = new ConcurrentHashMap<>();
    private final Map<Integer, Long> lastSafeOpWarnNanos_ = new ConcurrentHashMap<>();
    private volatile LongSupplier nanoClock_ = System::nanoTime;
    private volatile int expectedWKC_;
    private volatile boolean isNotifyCheck_;
    private volatile boolean exit_;
    private final AtomicInteger runningTasks_;

    /**
     * the period of the monitor of the state of the slaves
     */
    private static final long MONITOR_PERIOD_MILLIS = 10;

    static final long SAFE_OP_RETRY_INTERVAL_NS = TimeUnit.MILLISECONDS.toNanos(100);
    static final long SAFE_OP_WARN_INTERVAL_NS = TimeUnit.MILLISECONDS.toNanos(1000);

    /**
     * the states of a slave of the SOEM enums : the structs of the context hold
     * them as int, so the enums are answered once here instead of at every
     * comparison of the monitor
     */
    private static final int STATE_NONE = SoemEtherCATType.ec_state.EC_STATE_NONE.intValue();
    private static final int STATE_INIT = SoemEtherCATType.ec_state.EC_STATE_INIT.intValue();
    private static final int STATE_PRE_OP = SoemEtherCATType.ec_state.EC_STATE_PRE_OP.intValue();
    private static final int STATE_ACK = SoemEtherCATType.ec_state.EC_STATE_ACK.intValue();
    private static final int STATE_SAFE_OP = SoemEtherCATType.ec_state.EC_STATE_SAFE_OP.intValue();
    private static final int STATE_OPERATIONAL = SoemEtherCATType.ec_state.EC_STATE_OPERATIONAL.intValue();
    private static final int STATE_ERROR = SoemEtherCATType.ec_state.EC_STATE_ERROR.intValue();

    /**
     * the state of a slave in safe op that answers an error : SOEM adds the
     * error bit to the state of the slave
     */
    private static final int STATE_SAFE_OP_ERROR = STATE_SAFE_OP + STATE_ERROR;

    /**
     * the state to answer to a slave in safe op with an error to make it
     * answer again
     */
    private static final int STATE_SAFE_OP_ACK = STATE_SAFE_OP + STATE_ACK;

    /**
     *
     * @param eventListenerList
     * @param soem
     * @param parcel
     * @param context
     * @param ecatLock the lock of the native calls of the context of SOEM
     */
    public SoemEcatCheck(EventListenerList eventListenerList, SoemLibrary soem, SoemEtherCAT.ecx_parcelt parcel,
            SoemEtherCATMain.ecx_contextt context, Object ecatLock) {
        eventListenerList_ = eventListenerList;
        listeners_ = null;
        soem_ = soem;
        parcel_ = parcel;
        context_ = context;
        ecatLock_ = ecatLock;
        expectedWKC_ = 0;
        isNotifyCheck_ = false;
        exit_ = true;
        runningTasks_ = new AtomicInteger();
    }

    SoemEcatCheck(CopyOnWriteArrayList<SoemPluginListener> listeners, SoemLibrary soem,
            SoemEtherCAT.ecx_parcelt parcel, SoemEtherCATMain.ecx_contextt context, Object ecatLock) {
        eventListenerList_ = null;
        listeners_ = listeners;
        soem_ = soem;
        parcel_ = parcel;
        context_ = context;
        ecatLock_ = ecatLock;
        expectedWKC_ = 0;
        isNotifyCheck_ = false;
        exit_ = true;
        runningTasks_ = new AtomicInteger();
    }

    boolean isExiting() {
        return exit_;
    }

    /**
     *
     */
    public void init() {
        exit_ = false;
        lastSafeOpWriteNanos_.clear();
        lastSafeOpWarnNanos_.clear();
    }

    void setNanoClockForTest(LongSupplier nanoClock) {
        nanoClock_ = (nanoClock != null) ? nanoClock : System::nanoTime;
    }

    /**
     *
     */
    public void exit() {
        exit_ = true;
    }

    /**
     * wait the end of the check task : the native context and parcel are freed only when this task
     * is out of the native calls
     *
     * @param timeoutMillis
     * @return true when the task is no longer in the native calls
     */
    public boolean awaitTermination(long timeoutMillis) {
        return SoemAwait.awaitZero(runningTasks_, timeoutMillis);
    }

    /**
     *
     * @param expectedWKC
     */
    public void setExpectedWKC(int expectedWKC) {
        expectedWKC_ = expectedWKC;
    }

    /**
     *
     * @param bln
     * @return
     */
    public boolean setNotifyCheck(boolean bln) {
        isNotifyCheck_ = bln;
        return isNotifyCheck_;
    }

    @Override
    protected Task<Void> createTask() {
        return new Task<Void>() {
            @Override
            protected Void call() {
                runningTasks_.incrementAndGet();
                try {
                    while (!exit_) {
                        checkSlaves();
                        try {
                            TimeUnit.MILLISECONDS.sleep(MONITOR_PERIOD_MILLIS);
                        } catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                            exit_ = true;
                        }
                    }
                } catch (Exception ex) {
                    if (ex instanceof InterruptedException) {
                        Thread.currentThread().interrupt();
                    }
                    Console.writeStackTrace(SoemEcatCheck.class.getName(), ex);
                } finally {
                    runningTasks_.decrementAndGet();
                }
                return null;
            }
        };
    }

    /**
     * one period of the monitor : the state of the slaves of the group is read
     * when the work counter of the cycle is not the expected one or when a
     * slave was not operational at the last period, then every slave that is
     * not operational is put back in the operational state
     */
    void checkSlaves() {
        int docheckstate = Soem.SoemContextLock.callWithLock(ecatLock_,
                () -> context_.grouplist[0].docheckstate.get());

        if ((parcel_.wkc.get() < expectedWKC_) || (docheckstate == SoemOsal.TRUE)) {
            // the state of the slaves is read : the sdo calls of the java
            // side and the leave of the ecat thread use the same context
            int slaveCount = Soem.SoemContextLock.callWithLock(ecatLock_, () -> {
                context_.grouplist[0].docheckstate.set(SoemOsal.FALSE);
                soem_.ecx_readstate(context_);
                return Math.min(context_.slavecount.get(), context_.slavelist.length - 1);
            });
            for (int slave = 1; slave <= slaveCount; slave++) {
                if (exit_) {
                    break;
                }
                final int currentSlave = slave;
                SoemEtherCATMain.ec_slavet sl = context_.slavelist[slave];
                int[] snap = Soem.SoemContextLock.callWithLock(ecatLock_, () -> {
                    if (sl.group.get() != 0) {
                        return null;
                    }
                    int st = sl.state.get();
                    boolean found = false;
                    if ((sl.islost.get() == SoemOsal.TRUE)
                            && ((st == STATE_SAFE_OP_ERROR) || (st == STATE_SAFE_OP) || (st == STATE_OPERATIONAL))) {
                        sl.islost.set(SoemOsal.FALSE);
                        found = true;
                    }
                    if (st != STATE_OPERATIONAL) {
                        context_.grouplist[0].docheckstate.set(SoemOsal.TRUE);
                    }
                    return new int[] { st, found ? 1 : 0 };
                });
                if (snap == null) {
                    continue;
                }
                if (snap[1] != 0) {
                    notifyListeners(listener -> listener.messageFoundSoemEcatCheck(currentSlave));
                }
                if (snap[0] != STATE_OPERATIONAL) {
                    checkSlaveState(currentSlave, sl);
                } else {
                    clearSafeOpThrottle(currentSlave);
                }
                checkLostSlave(currentSlave, sl);
            }
            // no slave of the group is missing any more : the group resumed
            boolean allResumed = (docheckstate == SoemOsal.TRUE) && Boolean.TRUE.equals(
                    Soem.SoemContextLock.callWithLock(ecatLock_,
                            () -> context_.grouplist[0].docheckstate.get() == SoemOsal.FALSE));
            if (allResumed) {
                notifyListeners(listener -> listener.messageAllSlavesResumedOperationalSoemEcatCheck());
            }
        }
    }

    /**
     * a slave of the group that does not answer in the operational state : ask
     * it the operational state, reconfigure it when it is in a state that can
     * not answer, and flag it lost when it disappeared from the network
     *
     * @param slave number of the slave in the context of SOEM
     * @param sl that slave of the context of SOEM
     */
    private void checkSlaveState(int slave, SoemEtherCATMain.ec_slavet sl) {
        int[] stateSnap = Soem.SoemContextLock.callWithLock(ecatLock_,
                () -> new int[] { sl.state.get(), sl.islost.get() });
        int currentState = stateSnap[0];
        boolean isLost = (stateSnap[1] != SoemOsal.FALSE);
        if (currentState == STATE_SAFE_OP_ERROR) {
            clearSafeOpThrottle(slave);
            int alCode = (sl.ALstatuscode != null) ? sl.ALstatuscode.get() : 0;
            String alText = (soem_ != null) ? soem_.ec_ALstatuscode2string(alCode) : null;
            notifyListeners(listener -> listener.errorSafeOpErrorSoemEcatCheck(slave, alCode, alText));
            Soem.SoemContextLock.runWithLock(ecatLock_, () -> {
                sl.state.set(STATE_SAFE_OP_ACK);
                soem_.ecx_writestate(context_, slave);
            });
        } else if (currentState == STATE_SAFE_OP) {
            long now = nanoClock_.getAsLong();
            Long prevWarn = lastSafeOpWarnNanos_.get(slave);
            if ((prevWarn == null) || ((now - prevWarn) >= SAFE_OP_WARN_INTERVAL_NS)) {
                lastSafeOpWarnNanos_.put(slave, now);
                notifyListeners(listener -> listener.warningSafeOpSoemEcatCheck(slave));
            }
            Long prevWrite = lastSafeOpWriteNanos_.get(slave);
            if ((prevWrite == null) || ((now - prevWrite) >= SAFE_OP_RETRY_INTERVAL_NS)) {
                lastSafeOpWriteNanos_.put(slave, now);
                Soem.SoemContextLock.runWithLock(ecatLock_, () -> {
                    handleSlaveSafeOpRecovery(sl);
                    soem_.ecx_writestate(context_, slave);
                });
            }
        } else if (currentState > STATE_NONE) {
            clearSafeOpThrottle(slave);
            boolean reconfigured = Boolean.TRUE.equals(Soem.SoemContextLock.callWithLock(ecatLock_, () -> {
                if (soem_.ecx_reconfig_slave(context_, slave, SoemEtherCAT.EC_TIMEOUTMON) >= STATE_PRE_OP) {
                    sl.islost.set(SoemOsal.FALSE);
                    return true;
                }
                return false;
            }));
            if (reconfigured) {
                notifyListeners(listener -> listener.messageReconfiguredSoemEcatCheck(slave));
            }
        } else if (!isLost) {
            clearSafeOpThrottle(slave);
            boolean lost = Boolean.TRUE.equals(Soem.SoemContextLock.callWithLock(ecatLock_, () -> {
                soem_.ecx_statecheck(context_, slave, STATE_OPERATIONAL, SoemEtherCATType.EC_TIMEOUTRET);
                if (sl.state.get() == STATE_NONE) {
                    handleSlaveLost(sl);
                    return true;
                }
                return false;
            }));
            if (lost) {
                notifyListeners(listener -> listener.errorLostSoemEcatCheck(slave));
            }
        }
    }

    private void clearSafeOpThrottle(int slave) {
        lastSafeOpWriteNanos_.remove(slave);
        lastSafeOpWarnNanos_.remove(slave);
    }

    /**
     * Recover cyclic mailbox handler state alongside OPERATIONAL transition
     * (matches SOEM 2.0 ec_sample).
     */
    static void handleSlaveSafeOpRecovery(SoemEtherCATMain.ec_slavet sl) {
        sl.state.set(STATE_OPERATIONAL);
        if (sl.mbxhandlerstate.get() == SoemEtherCATMain.ECT_MBXH_LOST) {
            sl.mbxhandlerstate.set(SoemEtherCATMain.ECT_MBXH_CYCLIC);
        }
    }

    /**
     * Mark a non-responsive slave lost, park its cyclic mailbox state, and
     * zero byte-aligned or sub-byte ({@code Istartbit == 0}) process input data
     * so PLC logic does not read stale inputs.
     */
    static void handleSlaveLost(SoemEtherCATMain.ec_slavet sl) {
        sl.islost.set(SoemOsal.TRUE);
        if (sl.mbxhandlerstate.get() == SoemEtherCATMain.ECT_MBXH_CYCLIC) {
            sl.mbxhandlerstate.set(SoemEtherCATMain.ECT_MBXH_LOST);
        }
        long ibytes = sl.Ibytes.get();
        int ibits = sl.Ibits.get();
        Pointer inputs = sl.inputs.get();
        if ((sl.Istartbit.get() == 0) && (inputs != null)) {
            if (ibytes > 0) {
                inputs.setMemory(0, ibytes, (byte) 0);
            } else if ((ibits > 0) && (ibits < 8)) {
                int mask = (1 << ibits) - 1;
                inputs.putByte(0, (byte) (inputs.getByte(0) & ~mask));
            }
        }
    }

    /**
     * a slave flagged lost is found again when it answers on the network
     *
     * @param slave number of the slave in the context of SOEM
     * @param sl that slave of the context of SOEM
     */
    private void checkLostSlave(int slave, SoemEtherCATMain.ec_slavet sl) {
        int outcome = Soem.SoemContextLock.callWithLock(ecatLock_, () -> {
            if (sl.islost.get() != SoemOsal.TRUE) {
                return 0;
            }
            if (sl.state.get() > STATE_INIT) {
                sl.islost.set(SoemOsal.FALSE);
                return 1;
            }
            if (soem_.ecx_recover_slave(context_, slave, SoemEtherCAT.EC_TIMEOUTMON) > 0) {
                sl.islost.set(SoemOsal.FALSE);
                return 2;
            }
            return 0;
        });
        if (outcome == 1) {
            notifyListeners(listener -> listener.messageFoundSoemEcatCheck(slave));
        } else if (outcome == 2) {
            notifyListeners(listener -> listener.messageRecoveredSoemEcatCheck(slave));
        }
    }

    /**
     * answer one event of the monitor to the listeners of the plugin : the
     * plugin asks to be notified or not with setNotifyCheck()
     *
     * @param event the call to do on every listener
     */
    private void notifyListeners(Consumer<SoemPluginListener> event) {
        if (!isNotifyCheck_) {
            return;
        }
        if (listeners_ != null) {
            for (SoemPluginListener listener : listeners_) {
                try {
                    event.accept(listener);
                } catch (RuntimeException ex) {
                    Console.writeStackTrace(SoemEcatCheck.class.getName(), ex);
                }
            }
        } else if (eventListenerList_ != null) {
            for (SoemPluginListener listener : eventListenerList_.getListeners(SoemPluginListener.class)) {
                try {
                    event.accept(listener);
                } catch (RuntimeException ex) {
                    Console.writeStackTrace(SoemEcatCheck.class.getName(), ex);
                }
            }
        }
    }
}

