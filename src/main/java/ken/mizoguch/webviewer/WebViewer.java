/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.webviewer;

import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.concurrent.Worker;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextInputDialog;
import javafx.scene.image.Image;
import javafx.scene.web.PopupFeatures;
import javafx.scene.web.PromptData;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebErrorEvent;
import javafx.scene.web.WebEvent;
import javafx.scene.web.WebHistory;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.WindowEvent;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import ken.mizoguch.ladders.LaddersPlugin;
import ken.mizoguch.soem.SoemPlugin;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;
import netscape.javascript.JSException;
import netscape.javascript.JSObject;

/**
 *
 * @author mizoguch-ken
 */
public final class WebViewer implements WebViewerPlugin {

    private static final String UNDEFINED = "undefined";

    /**
     * Restricted bridge exposed briefly during trusted page initialization to capture
     * uncaught JavaScript errors and unhandled promise rejections into the application Console.
     */
    public final class JsErrorBridge {

        private static final int MAX_MESSAGE_LENGTH = 2048;

        private JsErrorBridge() {
        }

        public void reportError(String message) {
            if ((message == null) || message.isBlank()) {
                return;
            }
            String trimmed = message.trim();
            if (isBenignJsError(trimmed)) {
                return;
            }
            if (trimmed.length() > MAX_MESSAGE_LENGTH) {
                trimmed = trimmed.substring(0, MAX_MESSAGE_LENGTH) + "...";
            }
            Console.write(WebViewer.class.getName() + ".JS", trimmed, true);
        }
    }

    static boolean isBenignJsError(String message) {
        if (message == null) {
            return false;
        }
        String lower = message.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("resizeobserver loop completed with undelivered notifications")
                || lower.startsWith("resizeobserver loop limit exceeded");
    }

    /**
     * Restricted bridge exposed only on the built-in load-error page to trigger safe host navigation.
     */
    public final class ErrorPageBridge {

        private ErrorPageBridge() {
        }

        public void retry() {
            runOnFx(() -> {
                if (!onErrorPage_.get()) {
                    return;
                }
                String url = lastFailedUrl_;
                if (isTrustedLocation(url, webPath_)) {
                    load(url);
                }
            });
        }

        public void goHome() {
            runOnFx(() -> {
                if (!onErrorPage_.get()) {
                    return;
                }
                String home = getHomeLocation();
                if (isTrustedLocation(home, webPath_)) {
                    WebViewer.this.goHome();
                }
            });
        }
    }

    private volatile Stage stage_;
    private volatile List<Image> icons_;
    private final WebEngine webEngine_;
    private volatile Worker.State workerState_;
    private volatile Path webPath_;
    private volatile LadderTheme theme_ = LadderTheme.LIGHT;
    private volatile String homeLocation_;

    private volatile StageSettingsPlugin stageSettingsPlugin_;
    private volatile SoemPlugin soemPlugin_;
    private volatile LaddersPlugin laddersPlugin_;
    private final WebPluginManager pluginManager_ = new WebPluginManager();
    private final List<Stage> popupStages_ = new ArrayList<>();
    private final List<WebViewer> popupViewers_ = new ArrayList<>();
    private final JsErrorBridge jsErrorBridge_ = new JsErrorBridge();
    private final ErrorPageBridge errorPageBridge_ = new ErrorPageBridge();
    private final Object listenerLock_ = new Object();
    private Consumer<Locale> languageListener_;
    private ChangeListener<Worker.State> loadWorkerListener_;
    private ChangeListener<Boolean> loadRunningListener_;
    private ChangeListener<String> locationListener_;
    private ChangeListener<Number> historyIndexListener_;
    private volatile Runnable navigationStateListener_;
    private volatile Consumer<String> statusTextListener_;

    private final AtomicBoolean started_ = new AtomicBoolean(false);
    private final AtomicBoolean cleanedUp_ = new AtomicBoolean(false);
    private final AtomicBoolean loadingErrorPage_ = new AtomicBoolean(false);
    private final AtomicBoolean onErrorPage_ = new AtomicBoolean(false);
    private volatile String lastAttemptedLocation_;
    private volatile String lastFailedUrl_;
    private volatile String lastFailedDetail_;

    /**
     *
     * @return
     */
    public WebEngine getWebEngine() {
        return webEngine_;
    }

    /**
     *
     * @return
     */
    public Worker.State getWorkerState() {
        return workerState_;
    }

    static boolean isLoadingState(Worker.State state) {
        return (state == Worker.State.SCHEDULED) || (state == Worker.State.RUNNING);
    }

    public boolean isLoading() {
        Worker.State state = (webEngine_ != null)
                ? webEngine_.getLoadWorker().getState()
                : workerState_;
        return isLoadingState(state);
    }

    /**
     *
     * @param stageSettingsPlugin
     */
    public void setStageSettings(StageSettingsPlugin stageSettingsPlugin) {
        stageSettingsPlugin_ = stageSettingsPlugin;
    }

    /**
     *
     * @param soemPlugin
     */
    public void setSoem(SoemPlugin soemPlugin) {
        soemPlugin_ = soemPlugin;
    }

    /**
     *
     * @param laddersPlugin
     */
    public void setLadders(LaddersPlugin laddersPlugin) {
        laddersPlugin_ = laddersPlugin;
    }

    public void setTheme(LadderTheme theme) {
        LadderTheme resolved = (theme != null) ? theme : LadderTheme.LIGHT;
        boolean changed = (resolved != theme_);
        theme_ = resolved;
        if (!changed) {
            return;
        }
        notifyPluginThemeChanged(resolved.id());
        pluginManager_.applyPopupTheme(resolved);
        runOnFx(() -> {
            for (WebViewer popup : new ArrayList<>(popupViewers_)) {
                popup.setTheme(resolved);
            }
            for (Stage popupStage : new ArrayList<>(popupStages_)) {
                if ((popupStage != null) && (popupStage.getScene() != null)) {
                    LadderTheme.applyToScene(popupStage.getScene(), resolved);
                }
            }
            if (onErrorPage_.get() && (webEngine_ != null)) {
                loadingErrorPage_.set(true);
                webEngine_.loadContent(buildLoadErrorHtml(
                        lastFailedUrl_, lastFailedDetail_, webPath_, getHomeLocation(), resolved));
            }
        });
    }

    public LadderTheme getTheme() {
        return theme_;
    }

    public void setHomeLocation(String homeLocation) {
        homeLocation_ = homeLocation;
    }

    public String getHomeLocation() {
        String home = homeLocation_;
        if ((home != null) && !home.isEmpty()) {
            return home;
        }
        Path root = webPath_;
        return (root != null) ? root.resolve("index.html").toUri().toString() : null;
    }

    void setNavigationStateListener(Runnable listener) {
        navigationStateListener_ = listener;
    }

    void setStatusTextListener(Consumer<String> listener) {
        statusTextListener_ = listener;
    }

    /**
     *
     * @param index
     */
    public void load(String index) {
        if (webEngine_ != null) {
            loadingErrorPage_.set(false);
            onErrorPage_.set(false);
            lastAttemptedLocation_ = index;
            webEngine_.load(index);
        }
    }

    public void reload() {
        if (webEngine_ == null) {
            return;
        }
        if (onErrorPage_.get() && (lastAttemptedLocation_ != null) && !lastAttemptedLocation_.isEmpty()) {
            load(lastAttemptedLocation_);
        } else {
            loadingErrorPage_.set(false);
            onErrorPage_.set(false);
            webEngine_.reload();
        }
    }

    public void goHome() {
        String home = getHomeLocation();
        if ((home != null) && !home.isEmpty()) {
            load(home);
        }
    }

    public boolean canGoBack() {
        if (webEngine_ == null) {
            return false;
        }
        WebHistory history = webEngine_.getHistory();
        return (history != null) && (history.getCurrentIndex() > 0);
    }

    public boolean canGoForward() {
        if (webEngine_ == null) {
            return false;
        }
        WebHistory history = webEngine_.getHistory();
        return (history != null) && (history.getCurrentIndex() < (history.getEntries().size() - 1));
    }

    public void goBack() {
        if (canGoBack()) {
            loadingErrorPage_.set(false);
            onErrorPage_.set(false);
            webEngine_.getHistory().go(-1);
        }
    }

    public void goForward() {
        if (canGoForward()) {
            loadingErrorPage_.set(false);
            onErrorPage_.set(false);
            webEngine_.getHistory().go(1);
        }
    }

    public void stopLoading() {
        if (webEngine_ != null) {
            webEngine_.getLoadWorker().cancel();
        }
    }

    public boolean isCurrentLocationTrusted() {
        return !onErrorPage_.get()
                && (webEngine_ != null)
                && isTrustedLocation(webEngine_.getLocation(), webPath_);
    }

    public boolean isOnErrorPage() {
        return onErrorPage_.get();
    }

    public boolean findInPage(String query, boolean backwards) {
        if ((webEngine_ == null) || (query == null) || query.isEmpty()) {
            return false;
        }
        try {
            String literal = new JsonPrimitive(query).toString();
            Object result = webEngine_.executeScript(
                    "typeof window.find === 'function' ? Boolean(window.find(" + literal + ", false, "
                            + backwards + ", true, false, false, false)) : false");
            return Boolean.TRUE.equals(result);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public void clearFindSelection() {
        if (webEngine_ == null) {
            return;
        }
        try {
            webEngine_.executeScript(
                    "if (window.getSelection) { window.getSelection().removeAllRanges(); }");
        } catch (RuntimeException ignored) {
        }
    }

    List<WebPluginManager.PluginRecord> getPluginRecords() {
        return pluginManager_.snapshotRecords();
    }

    String getPluginRecordsJson() {
        return pluginManager_.recordsToJson();
    }

    /**
     *
     * @param stage
     * @param icons
     * @param webPath
     */
    public void startUp(Stage stage, List<Image> icons, Path webPath) {
        if (!started_.compareAndSet(false, true)) {
            return;
        }
        stage_ = stage;
        icons_ = icons;
        webPath_ = webPath;
        if ((homeLocation_ == null) && (webPath != null)) {
            homeLocation_ = webPath.resolve("index.html").toUri().toString();
        }

        List<WebViewerPlugin> builtIns = new ArrayList<>(3);
        StageSettingsPlugin stageSettings = stageSettingsPlugin_;
        if (stageSettings != null) {
            builtIns.add(stageSettings);
        }
        SoemPlugin soem = soemPlugin_;
        if (soem != null) {
            builtIns.add(soem);
        }
        LaddersPlugin ladders = laddersPlugin_;
        if (ladders != null) {
            builtIns.add(ladders);
        }

        if (!pluginManager_.registerBuiltIns(this, builtIns, cleanedUp_)) {
            return;
        }

        Consumer<Locale> listener = this::notifyPluginLanguageChanged;
        synchronized (listenerLock_) {
            if (!cleanedUp_.get()) {
                languageListener_ = listener;
            }
        }
        if (cleanedUp_.get()) {
            return;
        }
        I18n.addListener(listener);
        if (cleanedUp_.get()) {
            I18n.removeListener(listener);
            synchronized (listenerLock_) {
                if (languageListener_ == listener) {
                    languageListener_ = null;
                }
            }
            return;
        }

        // web plugins
        try {
            pluginManager_.loadExternalPlugins(this, webPath_, cleanedUp_);
        } catch (IOException ex) {
            writeStackTrace(WebViewer.class.getName(), ex);
        }

        addLoadWorkerListener();
    }

    private void notifyPluginLanguageChanged(Locale locale) {
        Runnable task = () -> {
            List<WebViewerPlugin> owned = pluginManager_.snapshotOwnedPlugins();
            for (int index = 0, size = owned.size(); index < size; index++) {
                try {
                    owned.get(index).onLanguageChanged(locale);
                } catch (Exception ex) {
                    writeStackTrace(WebViewer.class.getName(), ex);
                }
            }
            if (onErrorPage_.get() && (webEngine_ != null)) {
                loadingErrorPage_.set(true);
                webEngine_.loadContent(buildLoadErrorHtml(
                        lastFailedUrl_, lastFailedDetail_, webPath_, getHomeLocation(), theme_));
            }
            for (WebViewer popup : new ArrayList<>(popupViewers_)) {
                popup.notifyPopupLanguageChanged(locale);
            }
            notifyNavigationState();
        };
        runOnFx(task);
    }

    void notifyPopupLanguageChanged(Locale locale) {
        pluginManager_.notifyPopupLanguageChanged(locale);
        if (onErrorPage_.get() && (webEngine_ != null)) {
            loadingErrorPage_.set(true);
            webEngine_.loadContent(buildLoadErrorHtml(
                    lastFailedUrl_, lastFailedDetail_, webPath_, getHomeLocation(), theme_));
        }
        for (WebViewer popup : new ArrayList<>(popupViewers_)) {
            popup.notifyPopupLanguageChanged(locale);
        }
        notifyNavigationState();
    }

    private void notifyPluginThemeChanged(String themeId) {
        runOnFx(() -> dispatchPluginThemeChanged(themeId));
    }

    void dispatchPluginThemeChanged(String themeId) {
        List<WebViewerPlugin> owned = pluginManager_.snapshotOwnedPlugins();
        for (int index = 0, size = owned.size(); index < size; index++) {
            try {
                owned.get(index).onThemeChanged(themeId);
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
    }

    /**
     *
     * @param stage
     * @param icons
     * @param webPath
     * @param parentPlugins
     */
    public void startUpPopup(Stage stage, List<Image> icons, Path webPath, List<WebViewerPlugin> parentPlugins) {
        if (!started_.compareAndSet(false, true)) {
            return;
        }
        stage_ = stage;
        icons_ = icons;
        webPath_ = webPath;
        if ((homeLocation_ == null) && (webPath != null)) {
            homeLocation_ = webPath.resolve("index.html").toUri().toString();
        }

        pluginManager_.registerPopupPlugins(this, parentPlugins, theme_, cleanedUp_);
        addLoadWorkerListener();
    }

    void addWebPlugin(Path pluginFile, Set<String> registeredNames) {
        pluginManager_.loadExternalPluginJar(this, pluginFile, registeredNames, cleanedUp_);
    }

    static boolean isTrustedLocation(String location, Path webPath) {
        return WebOriginPolicy.isTrustedLocation(location, webPath);
    }

    static Worker.State effectivePluginState(Worker.State workerState, String location, Path webPath) {
        if ((workerState == Worker.State.SUCCEEDED) && !isTrustedLocation(location, webPath)) {
            return Worker.State.CANCELLED;
        }
        return workerState;
    }

    void notifyPluginState(Worker.State state) {
        List<WebViewerPlugin> owned = pluginManager_.snapshotOwnedPlugins();
        for (int index = 0, size = owned.size(); index < size; index++) {
            try {
                owned.get(index).state(state);
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
    }

    private void notifyNavigationState() {
        Runnable listener = navigationStateListener_;
        if (listener != null) {
            listener.run();
        }
    }

    private static void runOnFx(Runnable task) {
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            try {
                Platform.runLater(task);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    /**
     *
     */
    private void addLoadWorkerListener() {
        if (webEngine_ == null) {
            return;
        }
        loadWorkerListener_ = (ObservableValue<? extends Worker.State> observable, Worker.State oldValue,
                Worker.State newValue) -> handleLoadState(newValue, webEngine_.getLocation());
        webEngine_.getLoadWorker().stateProperty().addListener(loadWorkerListener_);

        loadRunningListener_ = (obs, oldVal, newVal) -> notifyNavigationState();
        webEngine_.getLoadWorker().runningProperty().addListener(loadRunningListener_);

        locationListener_ = (obs, oldVal, newVal) -> notifyNavigationState();
        webEngine_.locationProperty().addListener(locationListener_);

        WebHistory history = webEngine_.getHistory();
        if (history != null) {
            historyIndexListener_ = (obs, oldVal, newVal) -> notifyNavigationState();
            history.currentIndexProperty().addListener(historyIndexListener_);
        }
    }

    void handleNonUiStateForTest(Worker.State newValue, String location) {
        handleLoadState(newValue, location);
    }

    private void handleLoadState(Worker.State newValue, String location) {
        if ((newValue == Worker.State.RUNNING) && !loadingErrorPage_.get()) {
            onErrorPage_.set(false);
            if ((location != null) && !location.isEmpty()) {
                lastAttemptedLocation_ = location;
            }
        }
        if (newValue != Worker.State.SUCCEEDED) {
            workerState_ = newValue;
            notifyPluginState(newValue);
            if ((newValue == Worker.State.FAILED) && (webEngine_ != null)) {
                Throwable loadEx = webEngine_.getLoadWorker().getException();
                if (loadEx != null) {
                    write(WebViewer.class.getName(), loadEx.toString(), true);
                }
                if (loadingErrorPage_.compareAndSet(false, true)) {
                    String failedUrl = ((location != null) && !location.isEmpty()) ? location : lastAttemptedLocation_;
                    String detail = (loadEx != null) ? loadEx.toString() : "";
                    lastFailedUrl_ = failedUrl;
                    lastFailedDetail_ = detail;
                    onErrorPage_.set(true);
                    webEngine_.loadContent(
                            buildLoadErrorHtml(failedUrl, detail, webPath_, getHomeLocation(), theme_));
                } else {
                    loadingErrorPage_.set(false);
                }
            }
            notifyNavigationState();
            return;
        }
        if (loadingErrorPage_.compareAndSet(true, false) && !isTrustedLocation(location, webPath_)) {
            onErrorPage_.set(true);
            workerState_ = Worker.State.FAILED;
            Stage currentStage = stage_;
            if (currentStage != null) {
                currentStage.setTitle(I18n.get("web.loadFailed.title"));
            }
            if (webEngine_ != null) {
                try {
                    JSObject window = (JSObject) webEngine_.executeScript("window");
                    if (window != null) {
                        window.setMember("__decotofuErrorPage", errorPageBridge_);
                    }
                } catch (JSException | ClassCastException | SecurityException ignored) {
                }
            }
            notifyNavigationState();
            return;
        }
        onErrorPage_.set(false);
        Worker.State effectiveState = effectivePluginState(newValue, location, webPath_);
        if (effectiveState != Worker.State.SUCCEEDED) {
            if (webEngine_ != null) {
                Stage currentStage = stage_;
                if (currentStage != null) {
                    currentStage.setTitle(WebOriginPolicy.formatUntrustedTitle(webEngine_.getTitle()));
                }
            }
            workerState_ = effectiveState;
            notifyPluginState(effectiveState);
            write(WebViewer.class.getName(), I18n.get("log.web.untrustedOrigin", location), true);
            notifyNavigationState();
            return;
        }
        if (webEngine_ == null) {
            workerState_ = Worker.State.SUCCEEDED;
            notifyPluginState(Worker.State.SUCCEEDED);
            notifyNavigationState();
            return;
        }
        try {
            String title = webEngine_.getTitle();
            if (title == null) {
                Object docTitle = webEngine_.executeScript("document.title");
                title = ((docTitle instanceof String s) && !UNDEFINED.equals(s)) ? s : "";
            }
            Stage currentStage = stage_;
            if (currentStage != null) {
                currentStage.setTitle(title);
            }
            JSObject window = (JSObject) webEngine_.executeScript("window");
            List<WebViewerPlugin> snapshot = pluginManager_.snapshotPlugins();
            for (int index = 0, size = snapshot.size(); index < size; index++) {
                try {
                    WebViewerPlugin plugin = snapshot.get(index);
                    String fn = plugin.functionName();
                    if ((fn != null) && !fn.isEmpty() && UNDEFINED.equals(window.getMember(fn))) {
                        window.setMember(fn, plugin.jsApi());
                    }
                } catch (RuntimeException ex) {
                    writeStackTrace(WebViewer.class.getName(), ex);
                }
            }
            workerState_ = Worker.State.SUCCEEDED;
            notifyPluginState(Worker.State.SUCCEEDED);
            installJsErrorListener(window);
            if (Boolean.TRUE.equals(webEngine_.executeScript("typeof window.setup === 'function'"))) {
                webEngine_.executeScript("setup();");
            }
            notifyNavigationState();
        } catch (JSException | ClassCastException | SecurityException ex) {
            workerState_ = Worker.State.FAILED;
            notifyPluginState(Worker.State.FAILED);
            writeStackTrace(WebViewer.class.getName(), ex);
            notifyNavigationState();
        }
    }

    private void installJsErrorListener(JSObject window) {
        if ((webEngine_ == null) || (window == null)) {
            return;
        }
        window.setMember("__decotofuJsErrorBridge", jsErrorBridge_);
        webEngine_.executeScript("""
                (function () {
                    var bridge = window.__decotofuJsErrorBridge;
                    try { delete window.__decotofuJsErrorBridge; } catch (e) { window.__decotofuJsErrorBridge = undefined; }
                    if (!bridge || window.__decotofuJsErrorInstalled) { return; }
                    window.__decotofuJsErrorInstalled = true;
                    window.addEventListener('error', function (ev) {
                        try {
                            var rawMsg = (ev && ev.message) ? String(ev.message) : '';
                            var lowerMsg = rawMsg.trim().toLowerCase();
                            if (lowerMsg.indexOf('resizeobserver loop completed with undelivered notifications') === 0
                                    || lowerMsg.indexOf('resizeobserver loop limit exceeded') === 0) {
                                return;
                            }
                            var msg = rawMsg ? rawMsg : 'Uncaught JavaScript error';
                            if (ev && ev.filename) {
                                msg += ' (' + ev.filename + ':' + (ev.lineno || 0) + ':' + (ev.colno || 0) + ')';
                            }
                            bridge.reportError(msg);
                        } catch (ignored) {}
                    });
                    window.addEventListener('unhandledrejection', function (ev) {
                        try {
                            var reason = ev ? ev.reason : null;
                            var text = (reason && reason.message) ? reason.message : String(reason || 'Unhandled promise rejection');
                            bridge.reportError('Unhandled rejection: ' + text);
                        } catch (ignored) {}
                    });
                })();
                """);
    }

    static String buildLoadErrorHtml(String failedUrl, String detail, Path webPath,
            String homeLocation, LadderTheme theme) {
        boolean dark = (theme == LadderTheme.DARK);
        String bg = dark ? "#151a20" : "#f8fafc";
        String fg = dark ? "#e2e8f0" : "#1e293b";
        String cardBg = dark ? "#1e242b" : "#ffffff";
        String cardBorder = dark ? "#7f1d1d" : "#fecaca";
        String headingFg = dark ? "#fca5a5" : "#b91c1c";
        String subFg = dark ? "#cbd5e1" : "#475569";
        String primaryBg = dark ? "#3b82f6" : "#2563eb";
        String secBg = dark ? "#242c35" : "#ffffff";
        String secBorder = dark ? "#334155" : "#cbd5e1";

        String title = escapeHtml(I18n.get("web.loadFailed.title"));
        String safeUrl = (failedUrl != null) ? failedUrl : "";
        String safeDetail = (detail != null) ? detail : "";
        String message = escapeHtml(I18n.get("web.loadFailed.message", safeUrl, safeDetail).trim());

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><meta charset='utf-8'><title>")
                .append(title)
                .append("</title><style>")
                .append("body{font-family:system-ui,-apple-system,sans-serif;background:").append(bg)
                .append(";color:").append(fg).append(";margin:0;padding:32px;}")
                .append(".card{max-width:640px;margin:24px auto;background:").append(cardBg)
                .append(";border:1px solid ").append(cardBorder)
                .append(";border-radius:8px;padding:24px;box-shadow:0 2px 10px rgba(0,0,0,0.12);}")
                .append("h1{margin:0 0 12px;font-size:18px;color:").append(headingFg).append(";}")
                .append("p{margin:0 0 18px;font-size:13px;line-height:1.5;white-space:pre-wrap;word-break:break-word;color:")
                .append(subFg).append(";}")
                .append(".actions{display:flex;flex-wrap:wrap;gap:8px;}")
                .append("button.btn{display:inline-block;padding:8px 14px;background:").append(secBg)
                .append(";color:").append(fg).append(";border:1px solid ").append(secBorder)
                .append(";border-radius:5px;font-size:13px;font-family:inherit;cursor:pointer;}")
                .append("button.btn.primary{background:").append(primaryBg).append(";border-color:").append(primaryBg)
                .append(";color:#ffffff;}")
                .append("button.btn:hover{opacity:0.9;}")
                .append("</style></head><body><div class='card'><h1>")
                .append(title)
                .append("</h1><p>")
                .append(message)
                .append("</p><div class='actions'>");
        if (isTrustedLocation(failedUrl, webPath)) {
            html.append("<button type='button' class='btn primary' onclick='if(window.__decotofuErrorPage)window.__decotofuErrorPage.retry();'>")
                    .append(escapeHtml(I18n.get("web.loadFailed.retry")))
                    .append("</button>");
        }
        String resolvedHome = ((homeLocation != null) && !homeLocation.isEmpty())
                ? homeLocation
                : ((webPath != null) ? webPath.resolve("index.html").toUri().toString() : null);
        if (isTrustedLocation(resolvedHome, webPath) && !resolvedHome.equals(failedUrl)) {
            html.append("<button type='button' class='btn' onclick='if(window.__decotofuErrorPage)window.__decotofuErrorPage.goHome();'>")
                    .append(escapeHtml(I18n.get("web.loadFailed.home")))
                    .append("</button>");
        }
        html.append("</div></div></body></html>");
        return html.toString();
    }

    private static String escapeHtml(String text) {
        if ((text == null) || text.isEmpty()) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    /**
     *
     */
    public void cleanUp() {
        if (!cleanedUp_.compareAndSet(false, true)) {
            return;
        }
        for (Stage popupStage : new ArrayList<>(popupStages_)) {
            try {
                popupStage.close();
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
        popupStages_.clear();
        popupViewers_.clear();
        navigationStateListener_ = null;
        statusTextListener_ = null;
        if (webEngine_ != null) {
            if (loadWorkerListener_ != null) {
                webEngine_.getLoadWorker().stateProperty().removeListener(loadWorkerListener_);
                loadWorkerListener_ = null;
            }
            if (loadRunningListener_ != null) {
                webEngine_.getLoadWorker().runningProperty().removeListener(loadRunningListener_);
                loadRunningListener_ = null;
            }
            if (locationListener_ != null) {
                webEngine_.locationProperty().removeListener(locationListener_);
                locationListener_ = null;
            }
            if (historyIndexListener_ != null) {
                WebHistory history = webEngine_.getHistory();
                if (history != null) {
                    history.currentIndexProperty().removeListener(historyIndexListener_);
                }
                historyIndexListener_ = null;
            }
            try {
                webEngine_.getLoadWorker().cancel();
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
            webEngine_.setCreatePopupHandler(null);
            webEngine_.setOnAlert(null);
            webEngine_.setConfirmHandler(null);
            webEngine_.setPromptHandler(null);
            webEngine_.setOnStatusChanged(null);
            webEngine_.setOnError(null);
            try {
                webEngine_.load(null);
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
        cleanUpPluginsAndLoaders();
    }

    public void cleanUpNonUi() {
        if (!cleanedUp_.compareAndSet(false, true)) {
            return;
        }
        navigationStateListener_ = null;
        statusTextListener_ = null;
        cleanUpPluginsAndLoaders();
    }

    private void cleanUpPluginsAndLoaders() {
        Consumer<Locale> listener;
        synchronized (listenerLock_) {
            listener = languageListener_;
            languageListener_ = null;
        }
        if (listener != null) {
            I18n.removeListener(listener);
        }
        pluginManager_.closeAll(this);
    }

    WebViewer() {
        webEngine_ = null;
        workerState_ = Worker.State.READY;
    }

    /**
     *
     * @param webView
     */
    public WebViewer(WebView webView) {
        Objects.requireNonNull(webView, "webView");
        webEngine_ = webView.getEngine();
        webEngine_.setJavaScriptEnabled(true);

        webEngine_.setCreatePopupHandler((PopupFeatures param) -> {
            String openerLocation = webEngine_.getLocation();
            if (!isTrustedLocation(openerLocation, webPath_)) {
                write(WebViewer.class.getName(), I18n.get("log.web.untrustedOrigin", openerLocation), true);
                return null;
            }
            Stage stage = new Stage(StageStyle.DECORATED);
            WebView view = new WebView();
            WebViewer viewer = new WebViewer(view);
            viewer.setTheme(theme_);

            Scene popupScene = new Scene(view);
            LadderTheme.applyToScene(popupScene, theme_);
            stage.setScene(popupScene);
            List<Image> icons = icons_;
            if ((icons != null) && !icons.isEmpty()) {
                stage.getIcons().addAll(icons);
            }
            stage.setResizable(param.isResizable());
            popupStages_.add(stage);
            popupViewers_.add(viewer);
            stage.setOnHidden((WindowEvent event) -> {
                popupStages_.remove(stage);
                popupViewers_.remove(viewer);
                viewer.cleanUp();
            });
            viewer.startUpPopup(stage, icons, webPath_, pluginManager_.snapshotPlugins());

            stage.show();
            return view.getEngine();
        });

        webEngine_.setOnAlert((WebEvent<String> event) -> {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            configureDialog(alert, "web.alert.title");
            alert.getDialogPane().setContentText(event.getData());
            alert.showAndWait();
        });

        webEngine_.setConfirmHandler((String param) -> {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            configureDialog(alert, "web.confirm.title");
            alert.getDialogPane().setContentText(param);
            Optional<ButtonType> result = alert.showAndWait();
            return result.isPresent() && (result.get() == ButtonType.OK);
        });

        webEngine_.setPromptHandler((PromptData param) -> {
            TextInputDialog dialog = new TextInputDialog(param.getDefaultValue());
            configureDialog(dialog, "web.prompt.title");
            dialog.getDialogPane().setContentText(param.getMessage());
            Optional<String> result = dialog.showAndWait();
            return result.orElse(null);
        });

        webEngine_.setOnStatusChanged((WebEvent<String> event) -> {
            Consumer<String> listener = statusTextListener_;
            if (listener != null) {
                listener.accept(event.getData());
            }
        });

        webEngine_.setOnError((WebErrorEvent event) -> {
            write(WebViewer.class.getName(), event.getMessage(), true);
        });

        workerState_ = Worker.State.READY;
    }

    private void configureDialog(Dialog<?> dialog, String titleKey) {
        Stage owner = stage_;
        if (owner != null) {
            dialog.initOwner(owner);
        }
        List<Image> icons = icons_;
        if ((icons != null) && !icons.isEmpty()) {
            ((Stage) dialog.getDialogPane().getScene().getWindow()).getIcons().addAll(icons);
        }
        dialog.setResizable(true);
        dialog.setTitle(I18n.get(titleKey));
        dialog.getDialogPane().setHeaderText(null);
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), theme_);
    }

    @Override
    public void initialize(WebViewerPlugin webViewer) {
    }

    @Override
    public String functionName() {
        return null;
    }

    @Override
    public void state(Worker.State state) {
    }

    @Override
    public void close() {
    }

    @Override
    public Stage stage() {
        return stage_;
    }

    @Override
    public List<Image> icons() {
        return icons_;
    }

    @Override
    public WebEngine webEngine() {
        return webEngine_;
    }

    @Override
    public Path webPath() {
        return webPath_;
    }

    @Override
    public Locale locale() {
        return I18n.getLocale();
    }

    @Override
    public String theme() {
        return theme_.id();
    }

    @Override
    public String themeStylesheetUrl() {
        return LadderTheme.resolveStylesheetUrl(theme_);
    }

    @Override
    public void writeStackTrace(String name, Throwable throwable) {
        Console.writeStackTrace(name, throwable);
    }

    @Override
    public void write(String name, String msg, boolean err) {
        Console.write(name, msg, err);
    }
}
