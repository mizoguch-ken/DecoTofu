/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.web.WebEngine;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import netscape.javascript.JSException;

/**
 *
 * @author mizoguch-ken
 */
public class LadderIo {

    private record WebEngineBinding(WebEngine engine, Worker.State state) {
    }

    record Snapshot(double value, boolean ld, boolean rising, boolean falling) {
    }

    private volatile WebEngineBinding webBinding_ = new WebEngineBinding(null, Worker.State.READY);
    private volatile Consumer<String> errorListener_;

    private volatile String address_, comment_;
    private volatile double value_;

    /**
     * the count of a counter block : it is changed by the cycle of the ladder and answered
     * to the view of the io by the javafx application thread, so it is volatile
     */
    private volatile double cumulativeValue_;
    private volatile double pidIntegral_, pidPrevError_;
    private volatile boolean isDefaultLd_, isLd_, isLdRising_, isLdFalling_, isOldLd_, prevEdgeInput_,
            pidInitialized_, lpfInitialized_;

    private final StringBuilder script_;
    private final Object lockScript_;
    private volatile boolean isCycled_;

    /**
     * maximum length of the javascript of the script blocks of a ladder : the script of
     * a block is written by the ladder and executed in the web page, so an abnormal
     * length is refused instead of filling the memory
     */
    public static final int LADDER_IO_SCRIPT_MAX_LENGTH = 4096;

    private final String undefined_ = "undefined";

    /**
     *
     * @param address
     */
    public LadderIo(String address) {
        address_ = address;
        comment_ = "";
        errorListener_ = null;
        value_ = 0.0;
        cumulativeValue_ = 0.0;
        pidIntegral_ = 0.0;
        pidPrevError_ = 0.0;
        isDefaultLd_ = false;
        isLd_ = false;
        isLdRising_ = false;
        isLdFalling_ = false;
        isOldLd_ = false;
        prevEdgeInput_ = false;
        pidInitialized_ = false;
        lpfInitialized_ = false;
        script_ = new StringBuilder();
        lockScript_ = new Object();
        isCycled_ = false;
    }

    void setErrorListener(Consumer<String> errorListener) {
        errorListener_ = errorListener;
    }

    /**
     *
     * @param webEngine
     * @param state
     */
    public void setWebEngineState(WebEngine webEngine, Worker.State state) {
        webBinding_ = new WebEngineBinding(webEngine, state);
    }

    synchronized Snapshot readSnapshot() {
        return new Snapshot(value_, isLd_, isLdRising_, isLdFalling_);
    }

    /**
     *
     * @return
     */
    public String getAddress() {
        return address_;
    }

    /**
     *
     * @param address
     */
    public void setAddress(String address) {
        address_ = address;
    }

    /**
     *
     * @return
     */
    public String getComment() {
        return comment_;
    }

    /**
     *
     * @param comment
     */
    public void setComment(String comment) {
        comment_ = comment;
    }

    /**
     * check the rising and the falling edge of the io : it is done by the cycle of the
     * ladder which reads the io, so an edge is answered only to the cycle which makes it
     */
    public synchronized void checkEdge() {
        isLdRising_ = (isLd_ && !isOldLd_);
        isLdFalling_ = (!isLd_ && isOldLd_);
    }

    /**
     * @deprecated misspelling of {@link #checkEdge()} : kept for the compatibility of the
     * web pages and of the plugins which call it
     */
    @Deprecated
    public void chehckEdge() {
        checkEdge();
    }

    /**
     *
     * @return
     */
    public double getValue() {
        return value_;
    }

    /**
     *
     * @param value
     * @return
     */
    public synchronized boolean setValue(double value) {
        isDefaultLd_ = false;
        value_ = value;
        cumulativeValue_ = 0.0;
        prevEdgeInput_ = false;
        pidIntegral_ = 0.0;
        pidPrevError_ = 0.0;
        pidInitialized_ = false;
        lpfInitialized_ = false;
        isLd_ = Double.isFinite(value) && (value != 0.0);
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     *
     * @param value
     * @return
     */
    public synchronized boolean setValueNot(double value) {
        isDefaultLd_ = true;
        value_ = value;
        cumulativeValue_ = 0.0;
        prevEdgeInput_ = false;
        pidIntegral_ = 0.0;
        pidPrevError_ = 0.0;
        pidInitialized_ = false;
        lpfInitialized_ = false;
        isLd_ = Double.isFinite(value) && (value != 0.0);
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     *
     * @return
     */
    public synchronized boolean resetValue() {
        isLd_ = isDefaultLd_;
        value_ = 0.0;
        cumulativeValue_ = 0.0;
        prevEdgeInput_ = false;
        pidIntegral_ = 0.0;
        pidPrevError_ = 0.0;
        pidInitialized_ = false;
        lpfInitialized_ = false;
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     *
     * @param value
     * @return
     */
    public synchronized boolean setValueRising(double value) {
        boolean cur = Double.isFinite(value) && (value != 0.0);
        isDefaultLd_ = false;
        isLd_ = cur && !prevEdgeInput_;
        prevEdgeInput_ = cur;
        value_ = isLd_ ? 1.0 : 0.0;
        checkEdge();
        isOldLd_ = isLd_;
        return isLdRising_;
    }

    /**
     *
     * @param value
     * @return
     */
    public synchronized boolean setValueRisingNot(double value) {
        boolean rungOn = !(Double.isFinite(value) && (value != 0.0));
        isDefaultLd_ = true;
        isLd_ = !(rungOn && !prevEdgeInput_);
        prevEdgeInput_ = rungOn;
        value_ = isLd_ ? 1.0 : 0.0;
        checkEdge();
        isOldLd_ = isLd_;
        return isLdRising_;
    }

    /**
     *
     * @param value
     * @return
     */
    public synchronized boolean setValueFalling(double value) {
        boolean cur = Double.isFinite(value) && (value != 0.0);
        isDefaultLd_ = false;
        isLd_ = !cur && prevEdgeInput_;
        prevEdgeInput_ = cur;
        value_ = isLd_ ? 1.0 : 0.0;
        checkEdge();
        isOldLd_ = isLd_;
        return isLdFalling_;
    }

    /**
     *
     * @param value
     * @return
     */
    public synchronized boolean setValueFallingNot(double value) {
        boolean rungOn = !(Double.isFinite(value) && (value != 0.0));
        isDefaultLd_ = true;
        isLd_ = !(!rungOn && prevEdgeInput_);
        prevEdgeInput_ = rungOn;
        value_ = isLd_ ? 1.0 : 0.0;
        checkEdge();
        isOldLd_ = isLd_;
        return isLdFalling_;
    }

    /**
     *
     * @param value
     * @param time
     * @param cycleTime
     * @return
     */
    public synchronized boolean setValueTimer(double value, double time, long cycleTime) {
        isDefaultLd_ = false;
        if (value != 0.0) {
            long dt = Math.max(0L, cycleTime);
            cumulativeValue_ += (dt / 1000000.0);
            if ((time <= cumulativeValue_)) {
                if (Double.isFinite(time)) {
                    cumulativeValue_ = Math.max(0.0, time);
                }
                value_ = value;
                isLd_ = true;
            } else {
                isLd_ = false;
                value_ = 0.0;
            }
        } else {
            cumulativeValue_ = 0.0;
            value_ = 0.0;
            isLd_ = false;
        }
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     *
     * @param value
     * @param time
     * @param cycleTime
     * @return
     */
    public synchronized boolean setValueTimerNot(double value, double time, long cycleTime) {
        isDefaultLd_ = true;
        if (value != 0.0) {
            long dt = Math.max(0L, cycleTime);
            cumulativeValue_ += (dt / 1000000.0);
            if (time > cumulativeValue_) {
                value_ = value;
                isLd_ = true;
            } else {
                if (Double.isFinite(time)) {
                    cumulativeValue_ = Math.max(0.0, time);
                }
                value_ = 0.0;
                isLd_ = false;
            }
        } else {
            cumulativeValue_ = 0.0;
            value_ = 0.0;
            isLd_ = false;
        }
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     * Off-delay timer (TOF): turns ON immediately when rung is TRUE (resetting elapsed time),
     * and counts down when rung turns FALSE before turning OFF.
     *
     * @param value
     * @param time
     * @param cycleTime
     * @return
     */
    public synchronized boolean setValueTimerOff(double value, double time, long cycleTime) {
        isDefaultLd_ = false;
        if (value != 0.0) {
            cumulativeValue_ = 0.0;
            value_ = value;
            isLd_ = true;
        } else if (isLd_) {
            long dt = Math.max(0L, cycleTime);
            cumulativeValue_ += (dt / 1000000.0);
            if (!Double.isFinite(time) || (time <= cumulativeValue_)) {
                cumulativeValue_ = Double.isFinite(time) ? Math.max(0.0, time) : 0.0;
                value_ = 0.0;
                isLd_ = false;
            } else {
                value_ = 1.0;
                isLd_ = true;
            }
        } else {
            value_ = 0.0;
            isLd_ = false;
        }
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     * Retentive on-delay timer (RTO): accumulates elapsed time while rung is TRUE and retains
     * its progress and output state when rung turns FALSE until reset via RES or setValue.
     *
     * @param value
     * @param time
     * @param cycleTime
     * @return
     */
    public synchronized boolean setValueTimerRetentive(double value, double time, long cycleTime) {
        isDefaultLd_ = false;
        if (value != 0.0) {
            long dt = Math.max(0L, cycleTime);
            cumulativeValue_ += (dt / 1000000.0);
            if (time <= cumulativeValue_) {
                if (Double.isFinite(time)) {
                    cumulativeValue_ = Math.max(0.0, time);
                }
                value_ = value;
                isLd_ = true;
            } else {
                value_ = 0.0;
                isLd_ = false;
            }
        }
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     *
     * @param value
     * @param count
     * @return
     */
    public synchronized boolean setValueCounter(double value, double count) {
        isDefaultLd_ = false;
        if (value != 0.0) {
            cumulativeValue_++;
            if (count <= cumulativeValue_) {
                if (Double.isFinite(count)) {
                    cumulativeValue_ = Math.max(0.0, count);
                }
                value_ = value;
                isLd_ = true;
            } else {
                value_ = 0.0;
                isLd_ = false;
            }
        } else {
            cumulativeValue_ = 0.0;
            value_ = 0.0;
            isLd_ = false;
        }
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     *
     * @param value
     * @param count
     * @return
     */
    public synchronized boolean setValueCounterNot(double value, double count) {
        isDefaultLd_ = true;
        if (value != 0.0) {
            cumulativeValue_++;
            if (count > cumulativeValue_) {
                value_ = value;
                isLd_ = true;
            } else {
                if (Double.isFinite(count)) {
                    cumulativeValue_ = Math.max(0.0, count);
                }
                value_ = 0.0;
                isLd_ = false;
            }
        } else {
            cumulativeValue_ = 0.0;
            value_ = 0.0;
            isLd_ = false;
        }
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     * Pulse timer (TP): rising edge of rung starts a fixed-duration pulse of {@code time} ms
     * that is non-retriggerable while active and continues timing even if rung drops FALSE.
     *
     * @param value rung state (non-zero triggers rising edge)
     * @param time pulse duration in ms
     * @param cycleTime scan delta in nanoseconds
     * @return true while pulse is active
     */
    public synchronized boolean setValueTimerPulse(double value, double time, long cycleTime) {
        boolean in = Double.isFinite(value) && (value != 0.0);
        isDefaultLd_ = false;
        if (!isLd_) {
            if (in && !prevEdgeInput_) {
                cumulativeValue_ = 0.0;
                isLd_ = true;
            } else {
                if (!in) {
                    cumulativeValue_ = 0.0;
                }
                value_ = 0.0;
            }
        }
        if (isLd_) {
            long dt = Math.max(0L, cycleTime);
            cumulativeValue_ += (dt / 1000000.0);
            if (!Double.isFinite(time) || (time <= 0.0) || (time <= cumulativeValue_)) {
                cumulativeValue_ = (!in || !Double.isFinite(time) || (time <= 0.0))
                        ? 0.0
                        : Math.max(0.0, time);
                value_ = 0.0;
                isLd_ = false;
            } else {
                value_ = 1.0;
                isLd_ = true;
            }
        }
        prevEdgeInput_ = in;
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     * Flicker/blink timer (BLINK): while rung is TRUE, cycles ON for {@code onTime} ms then
     * OFF for {@code offTime} ms; resets to OFF when rung turns FALSE.
     *
     * @param value rung state
     * @param onTime ON duration in ms
     * @param offTime OFF duration in ms
     * @param cycleTime scan delta in nanoseconds
     * @return true during the ON phase
     */
    public synchronized boolean setValueTimerBlink(double value, double onTime, double offTime, long cycleTime) {
        isDefaultLd_ = false;
        if (!Double.isFinite(value) || (value == 0.0)) {
            cumulativeValue_ = 0.0;
            value_ = 0.0;
            isLd_ = false;
            prevEdgeInput_ = false;
        } else {
            double onMs = (Double.isFinite(onTime) && (onTime > 0.0)) ? onTime : 0.0;
            double offMs = (Double.isFinite(offTime) && (offTime > 0.0)) ? offTime : 0.0;
            if (onMs <= 0.0) {
                cumulativeValue_ = 0.0;
                value_ = 0.0;
                isLd_ = false;
                prevEdgeInput_ = true;
            } else if (offMs <= 0.0) {
                cumulativeValue_ = onMs;
                value_ = 1.0;
                isLd_ = true;
                prevEdgeInput_ = true;
            } else {
                double period = onMs + offMs;
                if (!prevEdgeInput_) {
                    cumulativeValue_ = 0.0;
                    prevEdgeInput_ = true;
                } else {
                    long dt = Math.max(0L, cycleTime);
                    cumulativeValue_ += (dt / 1000000.0);
                    if (cumulativeValue_ >= period) {
                        cumulativeValue_ %= period;
                    }
                }
                isLd_ = (cumulativeValue_ < onMs);
                value_ = isLd_ ? 1.0 : 0.0;
            }
        }
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     * Down counter (CTD): {@code load != 0} presets CV to {@code preset}; otherwise
     * {@code countDown != 0} decrements CV by 1 (clamped at 0). Q is ON when {@code CV <= 0}.
     *
     * @param countDown rung state (decrements when non-zero)
     * @param load load signal (reloads preset when non-zero)
     * @param preset preset value loaded into CV
     * @return true when CV <= 0
     */
    public synchronized boolean setValueCounterDown(double countDown, double load, double preset) {
        isDefaultLd_ = false;
        boolean ld = Double.isFinite(load) && (load != 0.0);
        boolean cd = Double.isFinite(countDown) && (countDown != 0.0);
        if (ld) {
            cumulativeValue_ = Double.isFinite(preset) ? Math.max(0.0, preset) : 0.0;
        } else if (cd && (cumulativeValue_ > 0.0)) {
            cumulativeValue_ = Math.max(0.0, cumulativeValue_ - 1.0);
        }
        isLd_ = (cumulativeValue_ <= 0.0);
        value_ = isLd_ ? 1.0 : 0.0;
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     * Up/down counter (CTUD): increments CV when {@code countUp != 0} and decrements when
     * {@code countDown != 0} (clamped at 0). Q is ON when {@code CV >= preset}.
     *
     * @param countUp count-up input
     * @param countDown count-down input
     * @param preset threshold preset value
     * @return true when CV >= preset
     */
    public synchronized boolean setValueCounterUpDown(double countUp, double countDown, double preset) {
        isDefaultLd_ = false;
        boolean cu = Double.isFinite(countUp) && (countUp != 0.0);
        boolean cd = Double.isFinite(countDown) && (countDown != 0.0);
        double delta = (cu ? 1.0 : 0.0) - (cd ? 1.0 : 0.0);
        cumulativeValue_ = Math.max(0.0, cumulativeValue_ + delta);
        double pv = Double.isFinite(preset) ? Math.max(0.0, preset) : 0.0;
        isLd_ = (cumulativeValue_ >= pv);
        value_ = isLd_ ? 1.0 : 0.0;
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     * PID controller loop: computes P+I+D with optional output clamping and anti-windup.
     *
     * @param active true while rung is TRUE
     * @param pv process variable
     * @param sv setpoint value
     * @param kp proportional gain
     * @param ki integral gain (per second)
     * @param kd derivative gain (seconds)
     * @param outMin lower clamp bound
     * @param outMax upper clamp bound
     * @param clamped true when clamping is enabled
     * @param cycleTime scan delta in nanoseconds
     * @return true when resulting MV is non-zero
     */
    public synchronized boolean setValuePid(boolean active, double pv, double sv, double kp, double ki, double kd,
            double outMin, double outMax, boolean clamped, long cycleTime) {
        isDefaultLd_ = false;
        if (!active) {
            pidIntegral_ = 0.0;
            pidPrevError_ = 0.0;
            pidInitialized_ = false;
            checkEdge();
            isOldLd_ = isLd_;
            return isLd_;
        }
        double safePv = Double.isFinite(pv) ? pv : 0.0;
        double safeSv = Double.isFinite(sv) ? sv : 0.0;
        double safeKp = Double.isFinite(kp) ? kp : 0.0;
        double safeKi = Double.isFinite(ki) ? ki : 0.0;
        double safeKd = Double.isFinite(kd) ? kd : 0.0;
        double err = safeSv - safePv;
        double dtSec = Math.max(0L, cycleTime) / 1_000_000_000.0;
        double pTerm = safeKp * err;
        double candidateIntegral = pidIntegral_ + (safeKi * err * dtSec);
        if (!Double.isFinite(candidateIntegral)) {
            candidateIntegral = pidIntegral_;
        }
        double dTerm = (pidInitialized_ && (dtSec > 0.0))
                ? (safeKd * ((err - pidPrevError_) / dtSec))
                : 0.0;
        if (!Double.isFinite(dTerm)) {
            dTerm = 0.0;
        }
        double out = pTerm + candidateIntegral + dTerm;
        if (clamped && Double.isFinite(outMin) && Double.isFinite(outMax)) {
            double lo = Math.min(outMin, outMax);
            double hi = Math.max(outMin, outMax);
            if (out > hi) {
                out = hi;
                if (err > 0.0) {
                    candidateIntegral = pidIntegral_;
                }
            } else if (out < lo) {
                out = lo;
                if (err < 0.0) {
                    candidateIntegral = pidIntegral_;
                }
            }
        }
        pidIntegral_ = candidateIntegral;
        pidPrevError_ = err;
        pidInitialized_ = true;
        value_ = Double.isFinite(out) ? out : 0.0;
        isLd_ = (value_ != 0.0);
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     * Linear ramp generator (RAMP): interpolates from {@code start} to {@code end} over {@code timeMs}.
     *
     * @param active true while rung is TRUE
     * @param start initial output value
     * @param end target output value
     * @param timeMs ramp duration in ms
     * @param cycleTime scan delta in nanoseconds
     * @return true when resulting output is non-zero
     */
    public synchronized boolean setValueRamp(boolean active, double start, double end, double timeMs,
            long cycleTime) {
        isDefaultLd_ = false;
        if (!active) {
            cumulativeValue_ = 0.0;
            checkEdge();
            isOldLd_ = isLd_;
            return isLd_;
        }
        double s = Double.isFinite(start) ? start : 0.0;
        double e = Double.isFinite(end) ? end : 0.0;
        double dtMs = Math.max(0L, cycleTime) / 1_000_000.0;
        cumulativeValue_ += dtMs;
        if (!Double.isFinite(timeMs) || (timeMs <= 0.0)) {
            value_ = e;
            cumulativeValue_ = 0.0;
        } else {
            double ratio = Math.min(1.0, cumulativeValue_ / timeMs);
            cumulativeValue_ = Math.min(cumulativeValue_, timeMs);
            double interpolated = s + ((e - s) * ratio);
            value_ = Double.isFinite(interpolated) ? interpolated : e;
        }
        isLd_ = (value_ != 0.0);
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    /**
     * First-order low-pass filter (LPF / EMA): {@code y += (dt / (tau + dt)) * (in - y)}.
     *
     * @param active true while rung is TRUE
     * @param input raw input value
     * @param tauMs filter time constant in ms
     * @param cycleTime scan delta in nanoseconds
     * @return true when resulting output is non-zero
     */
    public synchronized boolean setValueLowPassFilter(boolean active, double input, double tauMs, long cycleTime) {
        isDefaultLd_ = false;
        if (!active) {
            lpfInitialized_ = false;
            checkEdge();
            isOldLd_ = isLd_;
            return isLd_;
        }
        double safeIn = Double.isFinite(input) ? input : 0.0;
        if (!lpfInitialized_ || !Double.isFinite(tauMs) || (tauMs <= 0.0)) {
            value_ = safeIn;
            lpfInitialized_ = true;
        } else {
            double dtMs = Math.max(0L, cycleTime) / 1_000_000.0;
            double alpha = dtMs / (tauMs + dtMs);
            double filtered = value_ + (alpha * (safeIn - value_));
            value_ = Double.isFinite(filtered) ? filtered : safeIn;
        }
        isLd_ = (value_ != 0.0);
        checkEdge();
        isOldLd_ = isLd_;
        return isLd_;
    }

    private synchronized void clearDefaultLd() {
        isDefaultLd_ = false;
    }

    /**
     *
     * @param script
     * @return
     */
    public boolean setScript(String script) {
        WebEngineBinding binding = webBinding_;
        if ((binding.engine() == null) || (script == null) || script.isEmpty()) {
            return false;
        }
        clearDefaultLd();
        boolean scheduleExecution;
        synchronized (lockScript_) {
            if (!isScriptLengthAcceptable(script_.length(), script.length())) {
                // an abnormal length of script is refused : the javascript of a script
                // block is executed in the web page with the apis of the application
                String msg = I18n.get("log.ladder.scriptTooLong", address_);
                Console.write(LadderIo.class.getName(), msg, true);
                Consumer<String> listener = errorListener_;
                if (listener != null) {
                    listener.accept(msg);
                }
                script_.setLength(0);
                return false;
            }
            scheduleExecution = (script_.length() == 0);
            script_.append(script).append("\n");
        }
        if (scheduleExecution) {
            try {
                Platform.runLater(() -> {
                    String executeScript;

                    synchronized (lockScript_) {
                        executeScript = script_.toString();
                        script_.setLength(0);
                    }
                    if (executeScript.length() > 0) {
                        WebEngineBinding activeBinding = webBinding_;
                        WebEngine webEngine = activeBinding.engine();
                        if ((webEngine != null) && (activeBinding.state() == Worker.State.SUCCEEDED)) {
                            try {
                                Object scriptResult = webEngine.executeScript(executeScript);
                                setScriptValue(scriptResult);
                            } catch (JSException | ClassCastException ex) {
                                Console.writeStackTrace(LadderIo.class.getName(), ex);
                                Consumer<String> listener = errorListener_;
                                if (listener != null) {
                                    listener.accept(I18n.get("log.ladder.scriptError", address_,
                                            LadderStatusTracker.formatThrowable(ex)));
                                }
                            }
                        }
                    }
                });
            } catch (IllegalStateException ex) {
                synchronized (lockScript_) {
                    script_.setLength(0);
                }
                Console.writeStackTrace(LadderIo.class.getName(), ex);
                return false;
            }
        }
        return true;
    }

    /**
     * use the result of the javascript of a script block : the result comes from the
     * javafx application thread while the value of the io is read by the cycle of the
     * ladder, so the value and the edge flags are changed together
     *
     * @param scriptResult
     */
    private synchronized void setScriptValue(Object scriptResult) {
        if (!undefined_.equals(scriptResult)) {
            if (scriptResult instanceof Number number) {
                value_ = number.doubleValue();
            }
        }
        isLd_ = Double.isFinite(value_) && (value_ != 0.0);
        checkEdge();
        isOldLd_ = isLd_;
    }

    /**
     *
     * @return
     */
    public boolean isLd() {
        return isLd_;
    }

    /**
     *
     * @return
     */
    public boolean isLdRising() {
        return isLdRising_;
    }

    /**
     *
     * @return
     */
    public boolean isLdFalling() {
        return isLdFalling_;
    }

    /**
     *
     * @return
     */
    public double getCumulativeValue() {
        return cumulativeValue_;
    }

    /**
     *
     * @return
     */
    public boolean isCycled() {
        return isCycled_;
    }

    /**
     * check the length of the javascript which is waited by an io : the script of the
     * script blocks of a ladder is executed in the web page, so an abnormal length is
     * refused
     *
     * @param scriptLength length of the scripts already waited
     * @param newScriptLength length of the new script
     * @return true when the new script can be added
     */
    static boolean isScriptLengthAcceptable(int scriptLength, int newScriptLength) {
        return (scriptLength + newScriptLength + 1) <= LADDER_IO_SCRIPT_MAX_LENGTH;
    }

    /**
     *
     * @param isCycled
     */
    public void setCycled(boolean isCycled) {
        isCycled_ = isCycled;
    }
}
