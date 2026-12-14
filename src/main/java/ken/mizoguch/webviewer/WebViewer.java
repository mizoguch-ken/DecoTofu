/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.webviewer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.concurrent.Worker;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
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
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import ken.mizoguch.ladders.LaddersPlugin;
import ken.mizoguch.soem.SoemPlugin;
import ken.mizoguch.webviewer.dbg.Dbg;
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
        return WebErrorPageFormatter.isBenignJsError(message);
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
                if (isLocationTrusted(url)) {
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
                if (isLocationTrusted(home)) {
                    WebViewer.this.goHome();
                }
            });
        }
    }

    interface PdfHost {

        void onPdfNavigationStarted();

        void onPdfLoading(String url, String suggestedTitle);

        void onPdfLoaded(WebPdfLoader.PdfDocument document, boolean replacedWebDocument);

        void onPdfLoadFailed(String url, String detail);
    }

    interface DownloadHost {

        void probeOrDownloadNavigation(
                String url,
                String referer,
                String userAgent,
                int maxPdfBytes,
                boolean untrustedOrigin,
                BooleanSupplier cancelled,
                Consumer<WebDownloadSupport.ProbeResult> onComplete);

        void downloadUrl(String url, String referer, String userAgent, String suggestedFileName,
                boolean untrustedOrigin);

        void downloadData(String dataUri, String suggestedFileName, boolean forceDownload,
                boolean untrustedOrigin, PdfHost pdfHost);

        String beginBlobDownload(
                Object owner,
                String suggestedFileName,
                String mimeType,
                double declaredSize,
                boolean forceDownload,
                boolean untrustedOrigin,
                PdfHost pdfHost);

        boolean appendBlobChunk(String token, String base64Chunk);

        void finishBlobDownload(String token);

        void failBlobDownload(String token, String detail);

        void cancelForOwner(Object owner);
    }

    /**
     * Restricted bridge exposed only via closure during page initialization to handle web downloads
     * ({@code <a download>}, {@code blob:}, and {@code data:} transfers).
     */
    public final class DownloadBridge {

        private DownloadBridge() {
        }

        public void downloadUrl(String url, String suggestedFileName) {
            DownloadHost host = pdfCoordinator_.downloadHost();
            if ((host == null) || cleanedUp_.get() || !WebPdfLoader.isHttpOrHttpsUrl(url)) {
                return;
            }
            String referer = (webEngine_ != null) ? webEngine_.getLocation() : pdfCoordinator_.lastCommittedLocation();
            String userAgent = (webEngine_ != null) ? webEngine_.getUserAgent() : null;
            boolean untrusted = !isLocationTrusted(referer);
            host.downloadUrl(url, referer, userAgent, suggestedFileName, untrusted);
        }

        public void downloadData(String dataUri, String suggestedFileName, boolean forceDownload) {
            DownloadHost host = pdfCoordinator_.downloadHost();
            if ((host == null) || cleanedUp_.get()) {
                return;
            }
            boolean untrusted = !isCurrentLocationTrusted();
            host.downloadData(dataUri, suggestedFileName, forceDownload, untrusted, pdfCoordinator_.pdfHost());
        }

        public String beginBlobDownload(
                String suggestedFileName,
                String mimeType,
                double declaredSize,
                boolean forceDownload) {
            DownloadHost host = pdfCoordinator_.downloadHost();
            if ((host == null) || cleanedUp_.get()) {
                return null;
            }
            boolean untrusted = !isCurrentLocationTrusted();
            return host.beginBlobDownload(
                    WebViewer.this, suggestedFileName, mimeType, declaredSize, forceDownload, untrusted,
                    pdfCoordinator_.pdfHost());
        }

        public boolean appendBlobChunk(String token, String base64Chunk) {
            DownloadHost host = pdfCoordinator_.downloadHost();
            if ((host == null) || cleanedUp_.get()) {
                return false;
            }
            return host.appendBlobChunk(token, base64Chunk);
        }

        public void finishBlobDownload(String token) {
            DownloadHost host = pdfCoordinator_.downloadHost();
            if ((host == null) || cleanedUp_.get()) {
                return;
            }
            host.finishBlobDownload(token);
        }

        public void failBlobDownload(String token, String detail) {
            DownloadHost host = pdfCoordinator_.downloadHost();
            if ((host == null) || cleanedUp_.get()) {
                return;
            }
            host.failBlobDownload(token, detail);
        }
    }

    /**
     * Restricted bridge exposed only via closure during trusted page initialization to preserve
     * standard clipboard copy/cut/paste semantics in JavaFX {@code WebView}.
     */
    public final class ClipboardBridge {

        private ClipboardBridge() {
        }

        public boolean writeClipboard(String plainText, String htmlText) {
            if (cleanedUp_.get() || !isCurrentLocationTrusted()) {
                return false;
            }
            return clipboardCoordinator_.scheduleWrite(plainText, htmlText);
        }

        public void cancelPendingWrite() {
            clipboardCoordinator_.cancelPendingWrite();
        }

        public String readText() {
            if (cleanedUp_.get() || !isCurrentLocationTrusted()) {
                return null;
            }
            return clipboardCoordinator_.readText();
        }

        public String readHtml() {
            if (cleanedUp_.get() || !isCurrentLocationTrusted()) {
                return null;
            }
            return clipboardCoordinator_.readHtml();
        }
    }

    private volatile Stage stage_;
    private volatile List<Image> icons_;
    private final WebView webView_;
    private final WebEngine webEngine_;
    private volatile Worker.State workerState_;
    private volatile Path webPath_;
    private volatile LadderTheme theme_ = LadderTheme.LIGHT;
    private volatile String homeLocation_;
    private volatile Set<String> trustedOrigins_ = Collections.unmodifiableSet(WebOriginPolicy.systemTrustedOrigins());

    private volatile StageSettingsPlugin stageSettingsPlugin_;
    private volatile SoemPlugin soemPlugin_;
    private volatile LaddersPlugin laddersPlugin_;
    private volatile Dbg dbgPlugin_;
    private final WebPluginManager pluginManager_ = new WebPluginManager();
    private final WebPopupManager popupManager_ = new WebPopupManager();
    private final JsErrorBridge jsErrorBridge_ = new JsErrorBridge();
    private final ErrorPageBridge errorPageBridge_ = new ErrorPageBridge();
    private final DownloadBridge downloadBridge_ = new DownloadBridge();
    private final WebEditorCompat.ClipboardCoordinator clipboardCoordinator_ =
            new WebEditorCompat.ClipboardCoordinator(WebEditorCompat.fxSystemClipboard(), WebViewer::deferOnFx);
    private final ClipboardBridge clipboardBridge_ = new ClipboardBridge();
    private final WebFileDropBridge fileDropBridge_;
    private final WebPdfNavigationCoordinator pdfCoordinator_;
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
    private volatile String lastFailedUrl_;
    private volatile String lastFailedDetail_;

    private WebPdfNavigationCoordinator.Host createPdfCoordinatorHost() {
        return new WebPdfNavigationCoordinator.Host() {
            @Override
            public WebEngine webEngine() {
                return webEngine_;
            }

            @Override
            public Stage stage() {
                return stage_;
            }

            @Override
            public Path webPath() {
                return webPath_;
            }

            @Override
            public Collection<String> trustedOrigins() {
                return trustedOrigins_;
            }

            @Override
            public AtomicBoolean cleanedUp() {
                return cleanedUp_;
            }

            @Override
            public boolean isLocationTrusted(String location) {
                return WebViewer.this.isLocationTrusted(location);
            }

            @Override
            public void runOnFx(Runnable task) {
                WebViewer.runOnFx(task);
            }

            @Override
            public void notifyNavigationState() {
                WebViewer.this.notifyNavigationState();
            }

            @Override
            public void clearErrorPageFlags() {
                loadingErrorPage_.set(false);
                onErrorPage_.set(false);
            }

            @Override
            public boolean isOnErrorPage() {
                return onErrorPage_.get();
            }

            @Override
            public void finishLoadFailed(String failedUrl, Throwable loadEx) {
                WebViewer.this.finishLoadFailed(failedUrl, loadEx);
            }
        };
    }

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
        return isLoadingState(state) || pdfCoordinator_.isPdfProbeInFlight();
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

    /**
     *
     * @param dbgPlugin
     */
    public void setDbg(Dbg dbgPlugin) {
        dbgPlugin_ = dbgPlugin;
    }

    public void setTheme(LadderTheme theme) {
        LadderTheme resolved = (theme != null) ? theme : LadderTheme.LIGHT;
        System.setProperty("decotofu.theme", resolved.id());
        boolean changed = (resolved != theme_);
        theme_ = resolved;
        if (!changed) {
            return;
        }
        notifyPluginThemeChanged(resolved.id());
        pluginManager_.applyPopupTheme(resolved);
        runOnFx(() -> {
            popupManager_.applyThemeToPopups(resolved);
            if (onErrorPage_.get() && (webEngine_ != null)) {
                loadingErrorPage_.set(true);
                webEngine_.loadContent(buildLoadErrorHtml(
                        lastFailedUrl_, lastFailedDetail_, webPath_, getHomeLocation(), resolved, trustedOrigins_));
            }
        });
    }

    public void setTrustedOrigins(Collection<String> origins) {
        setTrustedOrigins(origins, false);
    }

    void setTrustedOrigins(Collection<String> origins, boolean reloadPopupsIfChanged) {
        Set<String> merged = new LinkedHashSet<>();
        if (origins != null) {
            for (String origin : origins) {
                String normalized = WebOriginPolicy.normalizeOrigin(origin);
                if (normalized != null) {
                    merged.add(normalized);
                }
            }
        }
        merged.addAll(WebOriginPolicy.systemTrustedOrigins());
        Set<String> snapshot = Collections.unmodifiableSet(merged);
        trustedOrigins_ = snapshot;
        runOnFx(() -> {
            popupManager_.propagateTrustedOrigins(snapshot, reloadPopupsIfChanged);
            notifyNavigationState();
        });
    }

    public Set<String> getTrustedOrigins() {
        return trustedOrigins_;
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

    void setPdfHost(PdfHost host) {
        pdfCoordinator_.setPdfHost(host);
    }

    PdfHost pdfHost() {
        return pdfCoordinator_.pdfHost();
    }

    void setDownloadHost(DownloadHost host) {
        pdfCoordinator_.setDownloadHost(host);
    }

    boolean hasCommittedDocument() {
        return pdfCoordinator_.hasCommittedDocument();
    }

    void configureAsPopupChild(
            AtomicInteger sharedPopupCounter,
            Path webPath,
            String openerLocation,
            LadderTheme theme,
            Collection<String> trustedOrigins,
            DownloadHost downloadHost,
            PdfHost popupPdfHost) {
        popupManager_.setSharedPopupCounter(sharedPopupCounter);
        webPath_ = webPath;
        pdfCoordinator_.configurePopupNavigationState(openerLocation);
        setTheme(theme);
        setTrustedOrigins(trustedOrigins);
        pdfCoordinator_.setDownloadHost(downloadHost);
        pdfCoordinator_.setPdfHost(popupPdfHost);
    }

    static boolean isLocalPdfNavigationAllowed(String previousLocation) {
        return WebPdfNavigationCoordinator.isLocalPdfNavigationAllowed(previousLocation);
    }

    public String getDisplayLocation() {
        return pdfCoordinator_.getDisplayLocation();
    }

    void setNonUiInterceptedPdfStateForTest(String committedLocation, boolean interceptedPdf) {
        pdfCoordinator_.setNonUiInterceptedPdfStateForTest(committedLocation, interceptedPdf);
    }

    /**
     *
     * @param index
     */
    public void load(String index) {
        pdfCoordinator_.load(index);
    }

    public void reload() {
        pdfCoordinator_.reload();
    }

    void loadLocalPdf(Path filePath) {
        pdfCoordinator_.loadLocalPdf(filePath);
    }

    void reloadPdf(String url) {
        pdfCoordinator_.reloadPdf(url);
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
            pdfCoordinator_.goBack(webEngine_);
        }
    }

    public void goForward() {
        if (canGoForward()) {
            pdfCoordinator_.goForward(webEngine_);
        }
    }

    public void stopLoading() {
        loadingErrorPage_.set(false);
        pdfCoordinator_.stopLoading(webEngine_);
        notifyNavigationState();
    }

    public boolean isCurrentLocationTrusted() {
        return !onErrorPage_.get()
                && (webEngine_ != null)
                && isLocationTrusted(getDisplayLocation());
    }

    public boolean isOnErrorPage() {
        return onErrorPage_.get();
    }

    public boolean findInPage(String query, boolean backwards) {
        return WebPageScripts.findInPage(webEngine_, query, backwards);
    }

    public void clearFindSelection() {
        WebPageScripts.clearFindSelection(webEngine_);
    }

    public boolean isEditorFocused() {
        if ((webEngine_ == null) || cleanedUp_.get() || onErrorPage_.get()) {
            return false;
        }
        return WebPageScripts.isEditorFocused(webEngine_);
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

        List<WebViewerPlugin> builtIns = new ArrayList<>(4);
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
        Dbg dbg = dbgPlugin_;
        if (dbg != null) {
            builtIns.add(dbg);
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
                        lastFailedUrl_, lastFailedDetail_, webPath_, getHomeLocation(), theme_, trustedOrigins_));
            }
            popupManager_.propagateLanguageChanged(locale);
            notifyNavigationState();
        };
        runOnFx(task);
    }

    void notifyPopupLanguageChanged(Locale locale) {
        pluginManager_.notifyPopupLanguageChanged(this, locale);
        if (onErrorPage_.get() && (webEngine_ != null)) {
            loadingErrorPage_.set(true);
            webEngine_.loadContent(buildLoadErrorHtml(
                    lastFailedUrl_, lastFailedDetail_, webPath_, getHomeLocation(), theme_, trustedOrigins_));
        }
        popupManager_.propagateLanguageChanged(locale);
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

    static boolean isTrustedLocation(String location, Path webPath, Collection<String> trustedOrigins) {
        return WebOriginPolicy.isTrustedLocation(location, webPath, trustedOrigins);
    }

    boolean isLocationTrusted(String location) {
        return WebOriginPolicy.isTrustedLocation(location, webPath_, trustedOrigins_);
    }

    static Worker.State effectivePluginState(Worker.State workerState, String location, Path webPath) {
        return effectivePluginState(workerState, location, webPath, Set.of());
    }

    static Worker.State effectivePluginState(Worker.State workerState, String location, Path webPath,
            Collection<String> trustedOrigins) {
        if ((workerState == Worker.State.SUCCEEDED) && !isTrustedLocation(location, webPath, trustedOrigins)) {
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
            deferOnFx(task);
        }
    }

    private static void deferOnFx(Runnable task) {
        try {
            Platform.runLater(task);
        } catch (IllegalStateException ignored) {
        }
    }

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
        boolean activeEngineWithPdf = (webEngine_ != null) && (pdfCoordinator_.pdfHost() != null);
        if ((newValue == Worker.State.SCHEDULED) && !loadingErrorPage_.get()) {
            fileDropBridge_.clearHandle();
            onErrorPage_.set(false);
            if (pdfCoordinator_.onWorkerScheduled(location, activeEngineWithPdf)) {
                workerState_ = newValue;
                notifyPluginState(newValue);
                notifyNavigationState();
                return;
            }
        }
        if ((newValue == Worker.State.RUNNING) && !loadingErrorPage_.get()) {
            fileDropBridge_.clearHandle();
            onErrorPage_.set(false);
            pdfCoordinator_.onWorkerRunning(location, activeEngineWithPdf);
        }
        if (newValue != Worker.State.SUCCEEDED) {
            if ((newValue == Worker.State.FAILED) || (newValue == Worker.State.CANCELLED)) {
                pdfCoordinator_.setCurrentLocationLocal(false);
            }
            workerState_ = newValue;
            notifyPluginState(newValue);
            if (newValue == Worker.State.CANCELLED) {
                loadingErrorPage_.set(false);
                if (pdfCoordinator_.handleCancelled(location, activeEngineWithPdf)) {
                    notifyNavigationState();
                    return;
                }
            } else if ((newValue == Worker.State.FAILED) && (webEngine_ != null)) {
                boolean wasErrorPageLoad = loadingErrorPage_.getAndSet(false);
                Throwable loadEx = webEngine_.getLoadWorker().getException();
                if (pdfCoordinator_.tryHandleFailedAsPdf(location, loadEx, wasErrorPageLoad)) {
                    notifyNavigationState();
                    return;
                }
                finishLoadFailed(
                        WebPdfNavigationCoordinator.nonEmptyLocation(location, pdfCoordinator_.lastAttemptedLocation()),
                        loadEx);
            }
            notifyNavigationState();
            return;
        }
        boolean isBlankErrorDoc = (location == null) || location.isEmpty() || "about:blank".equals(location);
        if (loadingErrorPage_.compareAndSet(true, false) && isBlankErrorDoc && !isLocationTrusted(location)) {
            pdfCoordinator_.setCurrentLocationLocal(false);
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
        loadingErrorPage_.set(false);
        onErrorPage_.set(false);
        if (activeEngineWithPdf && pdfCoordinator_.tryInterceptSucceededPdf(location)) {
            workerState_ = Worker.State.CANCELLED;
            notifyPluginState(Worker.State.CANCELLED);
            notifyNavigationState();
            return;
        }
        pdfCoordinator_.setCommittedLocation(location);
        Worker.State effectiveState = effectivePluginState(newValue, location, webPath_, trustedOrigins_);
        if (effectiveState != Worker.State.SUCCEEDED) {
            pdfCoordinator_.setCurrentLocationLocal(false);
            if (webEngine_ != null) {
                Stage currentStage = stage_;
                if (currentStage != null) {
                    currentStage.setTitle(WebOriginPolicy.formatUntrustedTitle(webEngine_.getTitle()));
                }
                if (pdfCoordinator_.downloadHost() != null) {
                    WebPageScripts.installDownloadInterceptor(webEngine_, downloadBridge_, false);
                }
                fileDropBridge_.setEditorCompatHandle(
                        WebPageScripts.installEditorCompat(webEngine_, clipboardBridge_, false));
            }
            workerState_ = effectiveState;
            notifyPluginState(effectiveState);
            if ((webEngine_ != null) && (findPlugin("dbg") instanceof Dbg dbg) && dbg.isDevtools()) {
                dbg.onUntrustedPageLoaded();
            }
            write(WebViewer.class.getName(), I18n.get("log.web.untrustedOrigin", location), false);
            notifyNavigationState();
            return;
        }
        pdfCoordinator_.setCurrentLocationLocal(WebOriginPolicy.isTrustedLocalFile(location, webPath_));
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
            WebPageScripts.installJsErrorListener(webEngine_, window, jsErrorBridge_);
            if (pdfCoordinator_.downloadHost() != null) {
                WebPageScripts.installDownloadInterceptor(webEngine_, downloadBridge_, true);
            }
            fileDropBridge_.setEditorCompatHandle(
                    WebPageScripts.installEditorCompat(webEngine_, clipboardBridge_, true));
            if (Boolean.TRUE.equals(webEngine_.executeScript("typeof window.setup === 'function'"))) {
                try {
                    webEngine_.executeScript("setup();");
                } catch (JSException ex) {
                    writeStackTrace(WebViewer.class.getName(), ex);
                }
            }
            notifyNavigationState();
        } catch (JSException | ClassCastException | SecurityException ex) {
            workerState_ = Worker.State.FAILED;
            notifyPluginState(Worker.State.FAILED);
            writeStackTrace(WebViewer.class.getName(), ex);
            notifyNavigationState();
        }
    }

    private void finishLoadFailed(String failedUrl, Throwable loadEx) {
        if (webEngine_ == null) {
            return;
        }
        write(WebViewer.class.getName(), formatLoadErrorLog(failedUrl, loadEx), true);
        if (loadingErrorPage_.compareAndSet(false, true)) {
            String detail = summarizeThrowable(loadEx);
            lastFailedUrl_ = failedUrl;
            lastFailedDetail_ = detail;
            onErrorPage_.set(true);
            webEngine_.loadContent(
                    buildLoadErrorHtml(failedUrl, detail, webPath_, getHomeLocation(), theme_, trustedOrigins_));
        } else {
            loadingErrorPage_.set(false);
        }
    }

    static String buildLoadErrorHtml(String failedUrl, String detail, Path webPath,
            String homeLocation, LadderTheme theme) {
        return buildLoadErrorHtml(failedUrl, detail, webPath, homeLocation, theme, Set.of());
    }

    static String buildLoadErrorHtml(String failedUrl, String detail, Path webPath,
            String homeLocation, LadderTheme theme, Collection<String> trustedOrigins) {
        return WebErrorPageFormatter.buildLoadErrorHtml(
                failedUrl, detail, webPath, homeLocation, theme, trustedOrigins);
    }

    static String summarizeThrowable(Throwable throwable) {
        return WebErrorPageFormatter.summarizeThrowable(throwable);
    }

    static boolean isSslHandshakeFailure(Throwable throwable, String detail) {
        return WebErrorPageFormatter.isSslHandshakeFailure(throwable, detail);
    }

    static String formatLoadErrorLog(String failedUrl, Throwable loadEx) {
        return WebErrorPageFormatter.formatLoadErrorLog(failedUrl, loadEx);
    }

    static String formatWebErrorEvent(String location, String message, Throwable exception) {
        return WebErrorPageFormatter.formatWebErrorEvent(location, message, exception);
    }

    /**
     *
     */
    public void cleanUp() {
        if (!cleanedUp_.compareAndSet(false, true)) {
            return;
        }
        pdfCoordinator_.cleanup();
        popupManager_.cleanUp();
        navigationStateListener_ = null;
        statusTextListener_ = null;
        fileDropBridge_.detach();
        clipboardCoordinator_.clear();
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
        pdfCoordinator_.cleanup();
        popupManager_.cleanUpNonUi();
        navigationStateListener_ = null;
        statusTextListener_ = null;
        fileDropBridge_.clearHandle();
        clipboardCoordinator_.clear();
        cleanUpPluginsAndLoaders();
    }

    private void cleanUpPluginsAndLoaders() {
        pdfCoordinator_.shutDownExecutor();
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
        webView_ = null;
        webEngine_ = null;
        fileDropBridge_ = new WebFileDropBridge(null, () -> false);
        pdfCoordinator_ = new WebPdfNavigationCoordinator(createPdfCoordinatorHost(), this);
        workerState_ = Worker.State.READY;
    }

    /**
     *
     * @param webView
     */
    public WebViewer(WebView webView) {
        Objects.requireNonNull(webView, "webView");
        webView_ = webView;
        webEngine_ = webView.getEngine();
        webEngine_.setJavaScriptEnabled(true);

        pdfCoordinator_ = new WebPdfNavigationCoordinator(createPdfCoordinatorHost(), this);
        fileDropBridge_ = new WebFileDropBridge(
                webView_, () -> !cleanedUp_.get() && !onErrorPage_.get() && isCurrentLocationTrusted());
        fileDropBridge_.attach();

        webEngine_.setCreatePopupHandler((PopupFeatures param) -> popupManager_.createPopup(
                param,
                webEngine_,
                this,
                icons_,
                webPath_,
                theme_,
                trustedOrigins_,
                pdfCoordinator_.downloadHost(),
                pluginManager_));

        webEngine_.setOnAlert((WebEvent<String> event) -> {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            WebPopupManager.configureDialog(stage_, icons_, theme_, alert, "web.alert.title");
            alert.getDialogPane().setContentText(event.getData());
            alert.showAndWait();
        });

        webEngine_.setConfirmHandler((String param) -> {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            WebPopupManager.configureDialog(stage_, icons_, theme_, alert, "web.confirm.title");
            alert.getDialogPane().setContentText(param);
            Optional<ButtonType> result = alert.showAndWait();
            return result.isPresent() && (result.get() == ButtonType.OK);
        });

        webEngine_.setPromptHandler((PromptData param) -> {
            TextInputDialog dialog = new TextInputDialog(param.getDefaultValue());
            WebPopupManager.configureDialog(stage_, icons_, theme_, dialog, "web.prompt.title");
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
            String location = (webEngine_ != null) ? webEngine_.getLocation() : null;
            write(WebViewer.class.getName(),
                    formatWebErrorEvent(location, event.getMessage(), event.getException()), true);
        });

        workerState_ = Worker.State.READY;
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
    public boolean isLocalOrigin() {
        return pdfCoordinator_.isCurrentLocationLocal();
    }

    @Override
    public WebViewerPlugin findPlugin(String functionName) {
        return pluginManager_.findPlugin(functionName);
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
