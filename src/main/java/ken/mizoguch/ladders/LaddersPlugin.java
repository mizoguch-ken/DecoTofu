/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.image.Image;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.decotofu.PathResolver;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;

/**
 *
 * @author mizoguch-ken
 */
public class LaddersPlugin implements WebViewerPlugin {

    private volatile WebViewerPlugin webViewer_;
    private static final String FUNCTION_NAME = "ladders";
    private static final int MAX_PENDING_TRACE_EVENTS = 64;

    private volatile WebEngine webEngine_;
    private volatile Worker.State state_;

    private final Soem soem_;
    private final Ladders ladders_;
    private final javafx.stage.Stage stage_;
    private final Object traceNotifyLock_ = new Object();
    private final Deque<String> pendingTraceEvents_ = new ArrayDeque<>();
    private String traceCallback_;
    private boolean traceFlushScheduled_;
    private final JsApi jsApi_ = new JsApi();

    public final class JsApi {

        private JsApi() {
        }

        public Boolean isShowing() {
            return LaddersPlugin.this.isShowing();
        }

        public void show() {
            LaddersPlugin.this.show();
        }

        public void hide() {
            LaddersPlugin.this.hide();
        }

        public Boolean isFocused() {
            return LaddersPlugin.this.isFocused();
        }

        public void requestFocus() {
            LaddersPlugin.this.requestFocus();
        }

        public String getTitle() {
            return LaddersPlugin.this.getTitle();
        }

        public void setTitle(String title) {
            LaddersPlugin.this.setTitle(title);
        }

        public Double getWidth() {
            return LaddersPlugin.this.getWidth();
        }

        public void setWidth(double value) {
            LaddersPlugin.this.setWidth(value);
        }

        public Double getMinWidth() {
            return LaddersPlugin.this.getMinWidth();
        }

        public void setMinWidth(double value) {
            LaddersPlugin.this.setMinWidth(value);
        }

        public Double getMaxWidth() {
            return LaddersPlugin.this.getMaxWidth();
        }

        public void setMaxWidth(double value) {
            LaddersPlugin.this.setMaxWidth(value);
        }

        public Double getHeight() {
            return LaddersPlugin.this.getHeight();
        }

        public void setHeight(double value) {
            LaddersPlugin.this.setHeight(value);
        }

        public Double getMinHeight() {
            return LaddersPlugin.this.getMinHeight();
        }

        public void setMinHeight(double value) {
            LaddersPlugin.this.setMinHeight(value);
        }

        public Double getMaxHeight() {
            return LaddersPlugin.this.getMaxHeight();
        }

        public void setMaxHeight(double value) {
            LaddersPlugin.this.setMaxHeight(value);
        }

        public Double getOpacity() {
            return LaddersPlugin.this.getOpacity();
        }

        public void setOpacity(double value) {
            LaddersPlugin.this.setOpacity(value);
        }

        public Boolean isAlwaysOnTop() {
            return LaddersPlugin.this.isAlwaysOnTop();
        }

        public void setAlwaysOnTop(boolean state) {
            LaddersPlugin.this.setAlwaysOnTop(state);
        }

        public Boolean isMaximized() {
            return LaddersPlugin.this.isMaximized();
        }

        public void setMaximized(boolean state) {
            LaddersPlugin.this.setMaximized(state);
        }

        public Double getX() {
            return LaddersPlugin.this.getX();
        }

        public void setX(double value) {
            LaddersPlugin.this.setX(value);
        }

        public Double getY() {
            return LaddersPlugin.this.getY();
        }

        public void setY(double value) {
            LaddersPlugin.this.setY(value);
        }

        public void toBack() {
            LaddersPlugin.this.toBack();
        }

        public void toFront() {
            LaddersPlugin.this.toFront();
        }

        public Integer getHistoryGeneration() {
            return LaddersPlugin.this.getHistoryGeneration();
        }

        public void setHistoryGeneration(int historyGeneration) {
            LaddersPlugin.this.setHistoryGeneration(historyGeneration);
        }

        public Long getIdealCycleTime() {
            return LaddersPlugin.this.getIdealCycleTime();
        }

        public void setIdealCycleTime(long idealCycleTime) {
            LaddersPlugin.this.setIdealCycleTime(idealCycleTime);
        }

        public Long getCycleTime() {
            return LaddersPlugin.this.getCycleTime();
        }

        public Long getMinCycleTime() {
            return LaddersPlugin.this.getMinCycleTime();
        }

        public Long getMaxCycleTime() {
            return LaddersPlugin.this.getMaxCycleTime();
        }

        public Boolean isRunning() {
            return LaddersPlugin.this.isRunning();
        }

        public Boolean isChanged() {
            return LaddersPlugin.this.isChanged();
        }

        public Boolean isScriptEnable() {
            return LaddersPlugin.this.isScriptEnable();
        }

        public void setScriptEnable(boolean enable) {
            LaddersPlugin.this.setScriptEnable(enable);
        }

        public void registerWeb() {
            LaddersPlugin.this.registerWeb();
        }

        public void unregisterWeb() {
            LaddersPlugin.this.unregisterWeb();
        }

        public Boolean registerSoemIn(String address, int slave, long bitsOffset, long bitsMask) {
            return LaddersPlugin.this.registerSoemIn(address, slave, bitsOffset, bitsMask);
        }

        public Boolean registerSoemOut(String address, int slave, long bitsOffset, long bitsMask) {
            return LaddersPlugin.this.registerSoemOut(address, slave, bitsOffset, bitsMask);
        }

        public void unregisterSoem() {
            LaddersPlugin.this.unregisterSoem();
        }

        public Double getValue(String address) {
            return LaddersPlugin.this.getValue(address);
        }

        public void setValue(String address, double value) {
            LaddersPlugin.this.setValue(address, value);
        }

        public String getComment(String address) {
            return LaddersPlugin.this.getComment(address);
        }

        public Boolean connect() {
            return LaddersPlugin.this.connect();
        }

        public Boolean run() {
            return LaddersPlugin.this.run();
        }

        public void stop() {
            LaddersPlugin.this.stop();
        }

        public Boolean fileNew() {
            return LaddersPlugin.this.fileNew();
        }

        public Boolean fileOpen(String path) {
            return LaddersPlugin.this.fileOpen(path);
        }

        public Boolean fileSave() {
            return LaddersPlugin.this.fileSave();
        }

        public Boolean fileSaveAs() {
            return LaddersPlugin.this.fileSaveAs();
        }

        public Boolean exportPdf() {
            return LaddersPlugin.this.exportPdf();
        }

        public String getFileName() {
            return LaddersPlugin.this.getFileName();
        }

        public String getFilePath() {
            return LaddersPlugin.this.getFilePath();
        }

        public String snapshot() {
            return LaddersPlugin.this.snapshot();
        }

        public String snapshot(String filterJson) {
            return LaddersPlugin.this.snapshot(filterJson);
        }

        public String addresses() {
            return LaddersPlugin.this.addresses();
        }

        public String addresses(boolean includeLocal) {
            return LaddersPlugin.this.addresses(includeLocal);
        }

        public String structure() {
            return LaddersPlugin.this.structure();
        }

        public String structure(boolean includeScripts) {
            return LaddersPlugin.this.structure(includeScripts);
        }

        public String setValues(String valuesJson) {
            return LaddersPlugin.this.setValues(valuesJson);
        }

        public String setWritableBounds(String boundsJson) {
            return LaddersPlugin.this.setWritableBounds(boundsJson);
        }

        public String getWritableBounds() {
            return LaddersPlugin.this.getWritableBounds();
        }

        public String applySafeAction(String actionJson) {
            return LaddersPlugin.this.applySafeAction(actionJson);
        }

        public String startTrace() {
            return LaddersPlugin.this.startTrace();
        }

        public String startTrace(String optionsJson) {
            return LaddersPlugin.this.startTrace(optionsJson);
        }

        public void stopTrace() {
            LaddersPlugin.this.stopTrace();
        }

        public void clearTrace() {
            LaddersPlugin.this.clearTrace();
        }

        public String trace() {
            return LaddersPlugin.this.trace();
        }

        public String trace(int limit) {
            return LaddersPlugin.this.trace(limit);
        }

        public String drainTrace() {
            return LaddersPlugin.this.drainTrace();
        }

        public String drainTrace(int limit) {
            return LaddersPlugin.this.drainTrace(limit);
        }

        public String drainObservations() {
            return LaddersPlugin.this.drainObservations();
        }

        public String drainObservations(int limit) {
            return LaddersPlugin.this.drainObservations(limit);
        }

        public String recordFeedback(String feedbackJson) {
            return LaddersPlugin.this.recordFeedback(feedbackJson);
        }

        public Boolean setOnTraceEvent(String callbackName) {
            return LaddersPlugin.this.setOnTraceEvent(callbackName);
        }
    }

    /**
     *
     * @param soem
     * @param ladders
     */
    public LaddersPlugin(Soem soem, Ladders ladders) {
        webEngine_ = null;
        state_ = Worker.State.READY;
        soem_ = soem;
        ladders_ = ladders;
        stage_ = ((ladders != null) && (ladders.getDesignController() != null))
                ? ladders.getDesignController().getStage()
                : null;
    }

    private static void runOnFx(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            try {
                Platform.runLater(action);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    /**
     *
     * @return
     */
    public Boolean isShowing() {
        return (stage_ != null) ? stage_.isShowing() : null;
    }

    /**
     *
     */
    public void show() {
        if (stage_ != null) {
            runOnFx(stage_::show);
        }
    }

    /**
     *
     */
    public void hide() {
        if (stage_ != null) {
            runOnFx(stage_::hide);
        }
    }

    /**
     *
     * @return
     */
    public Boolean isFocused() {
        return (stage_ != null) ? stage_.isFocused() : null;
    }

    /**
     *
     */
    public void requestFocus() {
        if (stage_ != null) {
            runOnFx(stage_::requestFocus);
        }
    }

    /**
     *
     * @return
     */
    public String getTitle() {
        return (stage_ != null) ? stage_.getTitle() : null;
    }

    public void setTitle(String title) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setTitle(title));
        }
    }

    /**
     *
     * @return
     */
    public Double getWidth() {
        return (stage_ != null) ? stage_.getWidth() : null;
    }

    /**
     *
     * @param value
     */
    public void setWidth(double value) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setWidth(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getMinWidth() {
        return (stage_ != null) ? stage_.getMinWidth() : null;
    }

    /**
     *
     * @param value
     */
    public void setMinWidth(double value) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setMinWidth(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getMaxWidth() {
        return (stage_ != null) ? stage_.getMaxWidth() : null;
    }

    /**
     *
     * @param value
     */
    public void setMaxWidth(double value) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setMaxWidth(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getHeight() {
        return (stage_ != null) ? stage_.getHeight() : null;
    }

    /**
     *
     * @param value
     */
    public void setHeight(double value) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setHeight(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getMinHeight() {
        return (stage_ != null) ? stage_.getMinHeight() : null;
    }

    /**
     *
     * @param value
     */
    public void setMinHeight(double value) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setMinHeight(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getMaxHeight() {
        return (stage_ != null) ? stage_.getMaxHeight() : null;
    }

    /**
     *
     * @param value
     */
    public void setMaxHeight(double value) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setMaxHeight(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getOpacity() {
        return (stage_ != null) ? stage_.getOpacity() : null;
    }

    /**
     *
     * @param value
     */
    public void setOpacity(double value) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setOpacity(value));
        }
    }

    /**
     *
     * @return
     */
    public Boolean isAlwaysOnTop() {
        return (stage_ != null) ? stage_.isAlwaysOnTop() : null;
    }

    /**
     *
     * @param state
     */
    public void setAlwaysOnTop(boolean state) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setAlwaysOnTop(state));
        }
    }

    /**
     *
     * @return
     */
    public Boolean isMaximized() {
        return (stage_ != null) ? stage_.isMaximized() : null;
    }

    /**
     *
     * @param state
     */
    public void setMaximized(boolean state) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setMaximized(state));
        }
    }

    /**
     *
     * @return
     */
    public Double getX() {
        return (stage_ != null) ? stage_.getX() : null;
    }

    /**
     *
     * @param value
     */
    public void setX(double value) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setX(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getY() {
        return (stage_ != null) ? stage_.getY() : null;
    }

    /**
     *
     * @param value
     */
    public void setY(double value) {
        if (stage_ != null) {
            runOnFx(() -> stage_.setY(value));
        }
    }

    public void toBack() {
        if (stage_ != null) {
            runOnFx(stage_::toBack);
        }
    }

    public void toFront() {
        if (stage_ != null) {
            runOnFx(stage_::toFront);
        }
    }

    /**
     *
     * @return
     */
    public Integer getHistoryGeneration() {
        return ladders_.getHistoryGeneration();
    }

    /**
     *
     * @param historyGeneration
     */
    public void setHistoryGeneration(int historyGeneration) {
        ladders_.setHistoryGeneration(historyGeneration);
    }

    /**
     *
     * @return
     */
    public Long getIdealCycleTime() {
        return ladders_.getIdealCycleTime();
    }

    /**
     *
     * @param idealCycleTime
     */
    public void setIdealCycleTime(long idealCycleTime) {
        ladders_.setIdealCycleTime(idealCycleTime);
    }

    public Long getCycleTime() {
        return ladders_.getCycleTime();
    }

    public Long getMinCycleTime() {
        return ladders_.getMinCycleTime();
    }

    public Long getMaxCycleTime() {
        return ladders_.getMaxCycleTime();
    }

    public Boolean isRunning() {
        return ladders_.isCycling();
    }

    public Boolean isChanged() {
        return ladders_.isChanged();
    }

    public Boolean isScriptEnable() {
        return ladders_.isScriptEnable();
    }

    public void setScriptEnable(boolean enable) {
        ladders_.setScriptEnable(enable);
    }

    /**
     *
     */
    public void registerWeb() {
        ladders_.register(webEngine_, state_);
    }

    /**
     *
     */
    public void unregisterWeb() {
        ladders_.unregister(webEngine_);
    }

    /**
     *
     * @param address
     * @param slave
     * @param bitsOffset
     * @param bitsMask
     * @return
     */
    public Boolean registerSoemIn(String address, int slave, long bitsOffset, long bitsMask) {
        return ladders_.registerIn(soem_, address, slave, bitsOffset, bitsMask);
    }

    /**
     *
     * @param address
     * @param slave
     * @param bitsOffset
     * @param bitsMask
     * @return
     */
    public Boolean registerSoemOut(String address, int slave, long bitsOffset, long bitsMask) {
        return ladders_.registerOut(soem_, address, slave, bitsOffset, bitsMask);
    }

    /**
     *
     */
    public void unregisterSoem() {
        ladders_.unregister(soem_);
    }

    /**
     *
     * @param address
     * @return
     */
    public Double getValue(String address) {
        return ladders_.getValue(address);
    }

    /**
     *
     * @param address
     * @param value
     */
    public void setValue(String address, double value) {
        ladders_.setValue(address, value);
    }

    public String getComment(String address) {
        return ladders_.getComment(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, address);
    }

    /**
     *
     * @return
     */
    public Boolean connect() {
        return ladders_.connectLadder();
    }

    /**
     *
     * @return
     */
    public Boolean run() {
        return ladders_.runStartLadder();
    }

    /**
     *
     */
    public void stop() {
        ladders_.stopLadder();
    }

    /**
     *
     * @return
     */
    public Boolean fileNew() {
        return ladders_.fileNew();
    }

    /**
     * open a ladder file : a relative path is used from the current directory when the
     * file is there, otherwise it is used from the directory of the application because
     * the launcher does not always set the current directory
     *
     * @param path
     * @return
     */
    public Boolean fileOpen(String path) {
        Path filePath = PathResolver.resolvePagePath(LaddersPlugin.class, path);

        if (filePath == null) {
            String msg = I18n.get("log.ladder.incorrectFilePath", path);
            write(FUNCTION_NAME, msg, true);
            if (ladders_ != null) {
                ladders_.reportError(msg);
            }
            return false;
        }
        return ladders_.fileOpen(filePath);
    }

    /**
     *
     * @return
     */
    public Boolean fileSave() {
        return ladders_.fileSave();
    }

    public Boolean fileSaveAs() {
        return ladders_.fileSaveAs();
    }

    public Boolean exportPdf() {
        return ladders_.exportPdf();
    }

    /**
     *
     * @return
     */
    public String getFileName() {
        return ladders_.getFileName();
    }

    public String getFilePath() {
        Path filePath = ladders_.getFilePath();
        return (filePath != null) ? filePath.toString() : null;
    }

    public String snapshot() {
        return snapshot(null);
    }

    public String snapshot(String filterJson) {
        try {
            return ladders_.snapshot(filterJson);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            write(FUNCTION_NAME, ex.getMessage(), true);
            return null;
        }
    }

    public String addresses() {
        return addresses(false);
    }

    public String addresses(boolean includeLocal) {
        try {
            return ladders_.addresses(includeLocal);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            write(FUNCTION_NAME, ex.getMessage(), true);
            return null;
        }
    }

    public String structure() {
        return structure(false);
    }

    public String structure(boolean includeScripts) {
        try {
            return ladders_.structure(includeScripts);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            write(FUNCTION_NAME, ex.getMessage(), true);
            return null;
        }
    }

    public String setValues(String valuesJson) {
        try {
            return ladders_.setValues(valuesJson);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            write(FUNCTION_NAME, ex.getMessage(), true);
            return null;
        }
    }

    public String setWritableBounds(String boundsJson) {
        try {
            return ladders_.setWritableBounds(boundsJson);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            write(FUNCTION_NAME, ex.getMessage(), true);
            return null;
        }
    }

    public String getWritableBounds() {
        return ladders_.getWritableBounds();
    }

    public String applySafeAction(String actionJson) {
        try {
            return ladders_.applySafeAction(actionJson);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            write(FUNCTION_NAME, ex.getMessage(), true);
            return null;
        }
    }

    public String startTrace() {
        return startTrace(null);
    }

    public String startTrace(String optionsJson) {
        try {
            return ladders_.startTrace(optionsJson);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            write(FUNCTION_NAME, ex.getMessage(), true);
            return null;
        }
    }

    public void stopTrace() {
        ladders_.stopTrace();
    }

    public void clearTrace() {
        ladders_.clearTrace();
    }

    public String trace() {
        return trace(0);
    }

    public String trace(int limit) {
        return ladders_.trace(limit);
    }

    public String drainTrace() {
        return drainTrace(0);
    }

    public String drainTrace(int limit) {
        return ladders_.drainTrace(limit);
    }

    public String drainObservations() {
        return drainObservations(0);
    }

    public String drainObservations(int limit) {
        return ladders_.drainObservations(limit);
    }

    public String recordFeedback(String feedbackJson) {
        try {
            return ladders_.recordFeedback(feedbackJson);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            write(FUNCTION_NAME, ex.getMessage(), true);
            return null;
        }
    }

    public Boolean setOnTraceEvent(String callbackName) {
        if ((callbackName == null) || callbackName.trim().isEmpty()) {
            synchronized (traceNotifyLock_) {
                traceCallback_ = null;
                pendingTraceEvents_.clear();
                if (ladders_ != null) {
                    ladders_.getTelemetry().setEventListener(null);
                }
            }
            return true;
        }
        String trimmed = callbackName.trim();
        if (!LadderTelemetry.isValidCallbackName(trimmed)) {
            String msg = I18n.get("log.ladder.invalidTraceCallback", callbackName);
            write(FUNCTION_NAME, msg, true);
            if (ladders_ != null) {
                ladders_.reportError(msg);
            }
            return false;
        }
        synchronized (traceNotifyLock_) {
            traceCallback_ = trimmed;
            if (ladders_ != null) {
                ladders_.getTelemetry().setEventListener(this::enqueueTraceEvent);
            }
        }
        return true;
    }

    private void enqueueTraceEvent(String eventJson) {
        if ((eventJson == null) || eventJson.isEmpty()) {
            return;
        }
        boolean schedule = false;
        synchronized (traceNotifyLock_) {
            if (traceCallback_ == null) {
                return;
            }
            while (pendingTraceEvents_.size() >= MAX_PENDING_TRACE_EVENTS) {
                pendingTraceEvents_.removeFirst();
            }
            pendingTraceEvents_.addLast(eventJson);
            if (!traceFlushScheduled_) {
                traceFlushScheduled_ = true;
                schedule = true;
            }
        }
        if (schedule) {
            try {
                Platform.runLater(this::flushTraceEvents);
            } catch (IllegalStateException ex) {
                synchronized (traceNotifyLock_) {
                    traceFlushScheduled_ = false;
                    pendingTraceEvents_.clear();
                }
            }
        }
    }

    private void flushTraceEvents() {
        List<String> batch;
        String callback;
        synchronized (traceNotifyLock_) {
            traceFlushScheduled_ = false;
            callback = traceCallback_;
            if ((callback == null) || pendingTraceEvents_.isEmpty()) {
                pendingTraceEvents_.clear();
                return;
            }
            batch = new ArrayList<>(pendingTraceEvents_);
            pendingTraceEvents_.clear();
        }
        WebEngine engine = webEngine_;
        if ((engine != null) && (state_ == Worker.State.SUCCEEDED)) {
            for (String evJson : batch) {
                String activeCallback;
                synchronized (traceNotifyLock_) {
                    activeCallback = traceCallback_;
                }
                if (!callback.equals(activeCallback) || (state_ != Worker.State.SUCCEEDED)) {
                    break;
                }
                try {
                    engine.executeScript(callback + "(" + LadderTelemetry.GSON.toJson(evJson) + ");");
                } catch (RuntimeException ex) {
                    writeStackTrace(LaddersPlugin.class.getName(), ex);
                }
            }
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
            synchronized (traceNotifyLock_) {
                traceCallback_ = null;
                pendingTraceEvents_.clear();
                if (ladders_ != null) {
                    ladders_.getTelemetry().setEventListener(null);
                }
            }
        }
        if (ladders_ != null) {
            if (Boolean.TRUE.equals(ladders_.isRegistered(webEngine_))) {
                ladders_.register(webEngine_, state_);
            }
        }
    }

    @Override
    public void close() {
        synchronized (traceNotifyLock_) {
            traceCallback_ = null;
            pendingTraceEvents_.clear();
            if (ladders_ != null) {
                ladders_.getTelemetry().setEventListener(null);
            }
        }
        if (ladders_ != null) {
            ladders_.unregister(webEngine_);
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
