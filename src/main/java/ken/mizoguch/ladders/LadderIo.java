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

    private volatile WebEngine webEngine_;
    private volatile Worker.State state_;
    private volatile Consumer<String> errorListener_;

    private volatile String address_, comment_;
    private volatile double value_;

    /**
     * the count of a counter block : it is changed by the cycle of the ladder and answered
     * to the view of the io by the javafx application thread, so it is volatile
     */
    private volatile double cumulativeValue_;
    private volatile boolean isDefaultLd_, isLd_, isLdRising_, isLdFalling_, isOldLd_, prevEdgeInput_;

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
        webEngine_ = null;
        state_ = null;
        address_ = address;
        comment_ = "";
        errorListener_ = null;
        value_ = 0.0;
        cumulativeValue_ = 0.0;
        isDefaultLd_ = false;
        isLd_ = false;
        isLdRising_ = false;
        isLdFalling_ = false;
        isOldLd_ = false;
        prevEdgeInput_ = false;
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
        webEngine_ = webEngine;
        state_ = state;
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

    private synchronized void clearDefaultLd() {
        isDefaultLd_ = false;
    }

    /**
     *
     * @param script
     * @return
     */
    public boolean setScript(String script) {
        if ((webEngine_ == null) || (script == null) || script.isEmpty()) {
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
                        WebEngine webEngine = webEngine_;
                        if ((webEngine != null) && (state_ == Worker.State.SUCCEEDED)) {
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
