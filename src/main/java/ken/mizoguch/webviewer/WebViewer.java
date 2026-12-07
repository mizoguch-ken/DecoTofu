/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.webviewer;

import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.CertificateException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.concurrent.Worker;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextInputDialog;
import javafx.scene.image.Image;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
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
import javax.net.ssl.SSLException;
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
            DownloadHost host = downloadHost_;
            if ((host == null) || cleanedUp_.get() || !WebPdfLoader.isHttpOrHttpsUrl(url)) {
                return;
            }
            String referer = (webEngine_ != null) ? webEngine_.getLocation() : lastCommittedLocation_;
            String userAgent = (webEngine_ != null) ? webEngine_.getUserAgent() : null;
            boolean untrusted = !isLocationTrusted(referer);
            host.downloadUrl(url, referer, userAgent, suggestedFileName, untrusted);
        }

        public void downloadData(String dataUri, String suggestedFileName, boolean forceDownload) {
            DownloadHost host = downloadHost_;
            if ((host == null) || cleanedUp_.get()) {
                return;
            }
            boolean untrusted = !isCurrentLocationTrusted();
            host.downloadData(dataUri, suggestedFileName, forceDownload, untrusted, pdfHost_);
        }

        public String beginBlobDownload(
                String suggestedFileName,
                String mimeType,
                double declaredSize,
                boolean forceDownload) {
            DownloadHost host = downloadHost_;
            if ((host == null) || cleanedUp_.get()) {
                return null;
            }
            boolean untrusted = !isCurrentLocationTrusted();
            return host.beginBlobDownload(
                    WebViewer.this, suggestedFileName, mimeType, declaredSize, forceDownload, untrusted, pdfHost_);
        }

        public boolean appendBlobChunk(String token, String base64Chunk) {
            DownloadHost host = downloadHost_;
            if ((host == null) || cleanedUp_.get()) {
                return false;
            }
            return host.appendBlobChunk(token, base64Chunk);
        }

        public void finishBlobDownload(String token) {
            DownloadHost host = downloadHost_;
            if ((host == null) || cleanedUp_.get()) {
                return;
            }
            host.finishBlobDownload(token);
        }

        public void failBlobDownload(String token, String detail) {
            DownloadHost host = downloadHost_;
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

    private static final int MAX_POPUP_STAGES = 8;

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
    private final WebPluginManager pluginManager_ = new WebPluginManager();
    private final List<Stage> popupStages_ = new ArrayList<>();
    private final List<WebViewer> popupViewers_ = new ArrayList<>();
    private volatile AtomicInteger activePopupCount_ = new AtomicInteger(0);
    private final JsErrorBridge jsErrorBridge_ = new JsErrorBridge();
    private final ErrorPageBridge errorPageBridge_ = new ErrorPageBridge();
    private final DownloadBridge downloadBridge_ = new DownloadBridge();
    private final WebEditorCompat.ClipboardCoordinator clipboardCoordinator_ =
            new WebEditorCompat.ClipboardCoordinator(WebEditorCompat.fxSystemClipboard(), WebViewer::deferOnFx);
    private final ClipboardBridge clipboardBridge_ = new ClipboardBridge();
    private volatile JSObject editorCompatHandle_;
    private boolean fileDragActive_;
    private final EventHandler<DragEvent> fileDragEnteredFilter_ = this::handleFileDragEntered;
    private final EventHandler<DragEvent> fileDragOverFilter_ = this::handleFileDragOver;
    private final EventHandler<DragEvent> fileDragExitedFilter_ = this::handleFileDragExited;
    private final EventHandler<DragEvent> fileDragDroppedFilter_ = this::handleFileDragDropped;
    private final Object listenerLock_ = new Object();
    private Consumer<Locale> languageListener_;
    private ChangeListener<Worker.State> loadWorkerListener_;
    private ChangeListener<Boolean> loadRunningListener_;
    private ChangeListener<String> locationListener_;
    private ChangeListener<Number> historyIndexListener_;
    private volatile Runnable navigationStateListener_;
    private volatile Consumer<String> statusTextListener_;
    private volatile PdfHost pdfHost_;
    private volatile DownloadHost downloadHost_;

    private final AtomicBoolean started_ = new AtomicBoolean(false);
    private final AtomicBoolean cleanedUp_ = new AtomicBoolean(false);
    private final AtomicBoolean loadingErrorPage_ = new AtomicBoolean(false);
    private final AtomicBoolean onErrorPage_ = new AtomicBoolean(false);
    private final AtomicLong navigationGeneration_ = new AtomicLong(0);
    private final AtomicLong pdfRequestGeneration_ = new AtomicLong(0);
    private final ExecutorService pdfFetchExecutor_ = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "decotofu-pdf-fetcher");
        t.setDaemon(true);
        return t;
    });
    private volatile long interceptedNavGeneration_ = -1L;
    private volatile boolean userCancelled_;
    private volatile boolean internalCancel_;
    private volatile boolean pdfProbeInFlight_;
    private volatile Future<?> pdfProbeFuture_;
    private volatile Future<?> windowPdfFuture_;
    private volatile String lastAttemptedLocation_;
    private volatile String lastCommittedLocation_;
    private volatile boolean lastLoadWasInterceptedPdf_;
    private volatile Path lastUserSelectedLocalPdf_;
    private volatile boolean popupAutoCloseOnFirstDownload_;
    private volatile boolean hasCommittedDocument_;
    private volatile boolean currentLocationLocal_;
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
        return isLoadingState(state) || pdfProbeInFlight_;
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
        System.setProperty("decotofu.theme", resolved.id());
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
            for (WebViewer popup : new ArrayList<>(popupViewers_)) {
                boolean wasTrusted = popup.isCurrentLocationTrusted();
                popup.setTrustedOrigins(snapshot, reloadPopupsIfChanged);
                boolean nowTrusted = popup.isCurrentLocationTrusted();
                if (reloadPopupsIfChanged && (wasTrusted != nowTrusted)
                        && !popup.isLoading() && !popup.isOnErrorPage()) {
                    popup.reload();
                }
            }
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
        pdfHost_ = host;
    }

    void setDownloadHost(DownloadHost host) {
        downloadHost_ = host;
    }

    static boolean isLocalPdfNavigationAllowed(String previousLocation) {
        return (previousLocation == null)
                || previousLocation.isBlank()
                || WebPdfLoader.isFileUri(previousLocation);
    }

    private boolean isLocalPdfLoadAllowed(String targetLocation, String previousLocation) {
        return isLocalPdfNavigationAllowed(previousLocation)
                && WebOriginPolicy.isTrustedLocation(targetLocation, webPath_, trustedOrigins_);
    }

    private void cancelOwnerDownloads() {
        DownloadHost dlHost = downloadHost_;
        if (dlHost != null) {
            dlHost.cancelForOwner(this);
        }
    }

    public String getDisplayLocation() {
        if (lastLoadWasInterceptedPdf_ && (lastCommittedLocation_ != null) && !lastCommittedLocation_.isEmpty()) {
            return lastCommittedLocation_;
        }
        return (webEngine_ != null) ? webEngine_.getLocation() : lastCommittedLocation_;
    }

    void setNonUiInterceptedPdfStateForTest(String committedLocation, boolean interceptedPdf) {
        lastCommittedLocation_ = committedLocation;
        lastLoadWasInterceptedPdf_ = interceptedPdf;
    }

    /**
     *
     * @param index
     */
    public void load(String index) {
        long navGen = navigationGeneration_.incrementAndGet();
        long pdfGen = pdfRequestGeneration_.get();
        cancelPendingPdfProbe();
        cancelOwnerDownloads();
        userCancelled_ = false;
        internalCancel_ = false;
        interceptedNavGeneration_ = -1L;
        lastLoadWasInterceptedPdf_ = false;
        loadingErrorPage_.set(false);
        onErrorPage_.set(false);
        lastAttemptedLocation_ = index;

        PdfHost host = pdfHost_;
        if (host != null) {
            host.onPdfNavigationStarted();
        }
        if ((host != null) && (webEngine_ != null) && WebPdfLoader.isDataPdfUri(index)) {
            interceptedNavGeneration_ = navGen;
            startDataPdfLoad(navGen, pdfGen, index, false, true);
            return;
        }
        if ((host != null) && (webEngine_ != null)
                && WebPdfLoader.isFileUri(index)
                && WebPdfLoader.hasPdfUrlExtension(index)
                && isLocalPdfLoadAllowed(index, lastCommittedLocation_)) {
            Path localPath = WebPdfLoader.resolveLocalFilePath(index);
            if ((localPath != null) && Files.isRegularFile(localPath)) {
                interceptedNavGeneration_ = navGen;
                startLocalPdfLoad(navGen, pdfGen, localPath, index, false, true);
                return;
            }
        }
        if (webEngine_ != null) {
            webEngine_.load(index);
        }
    }

    public void reload() {
        if (webEngine_ == null) {
            return;
        }
        if (lastLoadWasInterceptedPdf_ && (lastCommittedLocation_ != null) && !lastCommittedLocation_.isEmpty()) {
            load(lastCommittedLocation_);
        } else if (onErrorPage_.get() && (lastAttemptedLocation_ != null) && !lastAttemptedLocation_.isEmpty()) {
            load(lastAttemptedLocation_);
        } else {
            cancelPendingPdfProbe();
            cancelOwnerDownloads();
            userCancelled_ = false;
            internalCancel_ = false;
            interceptedNavGeneration_ = -1L;
            loadingErrorPage_.set(false);
            onErrorPage_.set(false);
            webEngine_.reload();
        }
    }

    void loadLocalPdf(Path filePath) {
        if ((filePath == null) || (pdfHost_ == null)) {
            return;
        }
        Path normalized = filePath.toAbsolutePath().normalize();
        lastUserSelectedLocalPdf_ = normalized;
        long navGen = navigationGeneration_.get();
        long pdfGen = pdfRequestGeneration_.incrementAndGet();
        cancelPendingWindowPdfLoad();
        startLocalPdfLoad(navGen, pdfGen, normalized, normalized.toUri().toString(), false, false);
    }

    void reloadPdf(String url) {
        if ((url == null) || url.isBlank() || (pdfHost_ == null)) {
            return;
        }
        long navGen = navigationGeneration_.get();
        long pdfGen = pdfRequestGeneration_.incrementAndGet();
        cancelPendingWindowPdfLoad();
        if (WebPdfLoader.isDataPdfUri(url)) {
            startDataPdfLoad(navGen, pdfGen, url, false, false);
        } else if (WebPdfLoader.isFileUri(url)) {
            Path localPath = WebPdfLoader.resolveLocalFilePath(url);
            if (localPath == null) {
                pdfHost_.onPdfLoadFailed(url, I18n.get("web.pdf.loadFailed.invalid"));
                return;
            }
            Path normalized = localPath.toAbsolutePath().normalize();
            boolean isUserSelected = normalized.equals(lastUserSelectedLocalPdf_);
            if (!isUserSelected && !isLocalPdfLoadAllowed(url, lastCommittedLocation_)) {
                pdfHost_.onPdfLoadFailed(url, I18n.get("web.pdf.loadFailed.unreadable"));
                return;
            }
            startLocalPdfLoad(navGen, pdfGen, normalized, url, false, false);
        } else if (WebPdfLoader.isHttpOrHttpsUrl(url)) {
            startHttpPdfProbe(navGen, pdfGen, url, null, false, null, false, true, false);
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
            navigationGeneration_.incrementAndGet();
            cancelPendingPdfProbe();
            cancelOwnerDownloads();
            lastLoadWasInterceptedPdf_ = false;
            loadingErrorPage_.set(false);
            onErrorPage_.set(false);
            webEngine_.getHistory().go(-1);
        }
    }

    public void goForward() {
        if (canGoForward()) {
            navigationGeneration_.incrementAndGet();
            cancelPendingPdfProbe();
            cancelOwnerDownloads();
            lastLoadWasInterceptedPdf_ = false;
            loadingErrorPage_.set(false);
            onErrorPage_.set(false);
            webEngine_.getHistory().go(1);
        }
    }

    public void stopLoading() {
        userCancelled_ = true;
        loadingErrorPage_.set(false);
        navigationGeneration_.incrementAndGet();
        boolean hadPdfProbe = pdfProbeInFlight_;
        cancelPendingPdfProbe();
        if (webEngine_ != null) {
            webEngine_.getLoadWorker().cancel();
        }
        PdfHost host = pdfHost_;
        if (hadPdfProbe && (host != null)) {
            host.onPdfNavigationStarted();
        }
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

    public boolean isEditorFocused() {
        if ((webEngine_ == null) || cleanedUp_.get() || onErrorPage_.get()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(webEngine_.executeScript(WebEditorCompat.EDITOR_FOCUS_CHECK_SCRIPT));
        } catch (RuntimeException ignored) {
            return false;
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
                        lastFailedUrl_, lastFailedDetail_, webPath_, getHomeLocation(), theme_, trustedOrigins_));
            }
            for (WebViewer popup : new ArrayList<>(popupViewers_)) {
                popup.notifyPopupLanguageChanged(locale);
            }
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
        PdfHost pdfHost = pdfHost_;
        boolean activeEngineWithPdf = (webEngine_ != null) && (pdfHost != null);
        if ((newValue == Worker.State.SCHEDULED) && !loadingErrorPage_.get()) {
            editorCompatHandle_ = null;
            fileDragActive_ = false;
            currentLocationLocal_ = WebOriginPolicy.isTrustedLocalFile(location, webPath_);
            onErrorPage_.set(false);
            cancelOwnerDownloads();
            if ((location != null) && !location.isEmpty()) {
                lastAttemptedLocation_ = location;
            }
            if (activeEngineWithPdf) {
                long navGen = navigationGeneration_.incrementAndGet();
                long pdfGen = pdfRequestGeneration_.get();
                cancelPendingPdfProbe();
                userCancelled_ = false;
                lastLoadWasInterceptedPdf_ = false;
                pdfHost.onPdfNavigationStarted();
                if (tryInterceptImmediatePdf(navGen, pdfGen, location, false)) {
                    currentLocationLocal_ = false;
                    workerState_ = newValue;
                    notifyPluginState(newValue);
                    notifyNavigationState();
                    return;
                }
            }
        }
        if ((newValue == Worker.State.RUNNING) && !loadingErrorPage_.get()) {
            editorCompatHandle_ = null;
            fileDragActive_ = false;
            currentLocationLocal_ = WebOriginPolicy.isTrustedLocalFile(location, webPath_);
            onErrorPage_.set(false);
            if ((location != null) && !location.isEmpty()) {
                lastAttemptedLocation_ = location;
            }
            if (activeEngineWithPdf && (interceptedNavGeneration_ != navigationGeneration_.get())) {
                tryInterceptImmediatePdf(
                        navigationGeneration_.get(), pdfRequestGeneration_.get(), location, false);
            }
        }
        if (newValue != Worker.State.SUCCEEDED) {
            if ((newValue == Worker.State.FAILED) || (newValue == Worker.State.CANCELLED)) {
                currentLocationLocal_ = false;
            }
            workerState_ = newValue;
            notifyPluginState(newValue);
            if (newValue == Worker.State.CANCELLED) {
                loadingErrorPage_.set(false);
                if (internalCancel_) {
                    internalCancel_ = false;
                    notifyNavigationState();
                    return;
                }
                if (activeEngineWithPdf && !userCancelled_) {
                    String candidateUrl = nonEmptyLocation(location, lastAttemptedLocation_);
                    if (WebPdfLoader.isHttpOrHttpsUrl(candidateUrl)) {
                        long navGen = navigationGeneration_.get();
                        long pdfGen = pdfRequestGeneration_.get();
                        String referer = lastCommittedLocation_;
                        try {
                            Platform.runLater(() -> {
                                if ((navGen == navigationGeneration_.get())
                                        && (pdfGen == pdfRequestGeneration_.get())
                                        && !cleanedUp_.get()
                                        && !userCancelled_) {
                                    startHttpPdfProbe(
                                            navGen, pdfGen, candidateUrl, referer, false, null, false, false, true);
                                }
                            });
                        } catch (IllegalStateException ignored) {
                        }
                    }
                }
            } else if ((newValue == Worker.State.FAILED) && (webEngine_ != null)) {
                boolean wasErrorPageLoad = loadingErrorPage_.getAndSet(false);
                Throwable loadEx = webEngine_.getLoadWorker().getException();
                String failedUrl = nonEmptyLocation(location, lastAttemptedLocation_);
                boolean possiblePdfOrDownload = (downloadHost_ != null)
                        ? WebDownloadSupport.isPossibleDownloadOrPdfFailure(failedUrl, loadEx)
                        : WebPdfLoader.isPossiblePdfFailure(failedUrl, loadEx);
                if ((pdfHost != null)
                        && !wasErrorPageLoad
                        && WebPdfLoader.isHttpOrHttpsUrl(failedUrl)
                        && possiblePdfOrDownload) {
                    long navGen = navigationGeneration_.get();
                    long pdfGen = pdfRequestGeneration_.get();
                    startHttpPdfProbe(
                            navGen, pdfGen, failedUrl, lastCommittedLocation_, true, loadEx, false, false, true);
                    notifyNavigationState();
                    return;
                }
                finishLoadFailed(failedUrl, loadEx);
            }
            notifyNavigationState();
            return;
        }
        boolean isBlankErrorDoc = (location == null) || location.isEmpty() || "about:blank".equals(location);
        if (loadingErrorPage_.compareAndSet(true, false) && isBlankErrorDoc && !isLocationTrusted(location)) {
            currentLocationLocal_ = false;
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
        if (activeEngineWithPdf && isRenderedDocumentPdf(location)) {
            long navGen = navigationGeneration_.get();
            long pdfGen = pdfRequestGeneration_.get();
            if (WebPdfLoader.isDataPdfUri(location)) {
                startDataPdfLoad(navGen, pdfGen, location, true, true);
            } else if (WebPdfLoader.isFileUri(location)) {
                if (isLocalPdfLoadAllowed(location, lastCommittedLocation_)) {
                    Path localPath = WebPdfLoader.resolveLocalFilePath(location);
                    if (localPath != null) {
                        startLocalPdfLoad(navGen, pdfGen, localPath, location, true, true);
                    }
                }
            } else if (WebPdfLoader.isHttpOrHttpsUrl(location)) {
                startHttpPdfProbe(
                        navGen, pdfGen, location, lastCommittedLocation_, false, null, true, false, true);
            }
            currentLocationLocal_ = false;
            workerState_ = Worker.State.CANCELLED;
            notifyPluginState(Worker.State.CANCELLED);
            notifyNavigationState();
            return;
        }
        if (location != null) {
            lastCommittedLocation_ = location;
        }
        hasCommittedDocument_ = true;
        lastLoadWasInterceptedPdf_ = false;
        Worker.State effectiveState = effectivePluginState(newValue, location, webPath_, trustedOrigins_);
        if (effectiveState != Worker.State.SUCCEEDED) {
            currentLocationLocal_ = false;
            if (webEngine_ != null) {
                Stage currentStage = stage_;
                if (currentStage != null) {
                    currentStage.setTitle(WebOriginPolicy.formatUntrustedTitle(webEngine_.getTitle()));
                }
                if (downloadHost_ != null) {
                    installDownloadInterceptor(false);
                }
                installEditorCompat(false);
            }
            workerState_ = effectiveState;
            notifyPluginState(effectiveState);
            write(WebViewer.class.getName(), I18n.get("log.web.untrustedOrigin", location), false);
            notifyNavigationState();
            return;
        }
        currentLocationLocal_ = WebOriginPolicy.isTrustedLocalFile(location, webPath_);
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
            if (downloadHost_ != null) {
                installDownloadInterceptor(true);
            }
            installEditorCompat(true);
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
                    buildLoadErrorHtml(failedUrl, detail, webPath_, getHomeLocation(), theme_,
                            trustedOrigins_));
        } else {
            loadingErrorPage_.set(false);
        }
    }

    private boolean tryInterceptImmediatePdf(long navGen, long pdfGen, String location, boolean replacedWebDocument) {
        if ((location == null) || location.isBlank()) {
            return false;
        }
        if (WebPdfLoader.isDataPdfUri(location)) {
            interceptedNavGeneration_ = navGen;
            cancelEngineWorkerQuietly();
            startDataPdfLoad(navGen, pdfGen, location, replacedWebDocument, true);
            return true;
        }
        if (WebPdfLoader.isFileUri(location)
                && WebPdfLoader.hasPdfUrlExtension(location)
                && isLocalPdfLoadAllowed(location, lastCommittedLocation_)) {
            Path localPath = WebPdfLoader.resolveLocalFilePath(location);
            if ((localPath != null) && Files.isRegularFile(localPath)) {
                interceptedNavGeneration_ = navGen;
                cancelEngineWorkerQuietly();
                startLocalPdfLoad(navGen, pdfGen, localPath, location, replacedWebDocument, true);
                return true;
            }
        }
        return false;
    }

    private void cancelEngineWorkerQuietly() {
        if (webEngine_ == null) {
            return;
        }
        internalCancel_ = true;
        if (!webEngine_.getLoadWorker().cancel()) {
            internalCancel_ = false;
        }
    }

    private boolean isRenderedDocumentPdf(String location) {
        if (webEngine_ == null) {
            return false;
        }
        try {
            Object contentType = webEngine_.executeScript(
                    "document && document.contentType ? String(document.contentType) : ''");
            if ((contentType instanceof String s) && WebPdfLoader.isPdfMimeType(s)) {
                return true;
            }
            if (WebPdfLoader.hasPdfUrlExtension(location)) {
                Object pdfInDom = webEngine_.executeScript(
                        "Boolean(document && ((document.querySelector && document.querySelector(\"embed[type='application/pdf'], object[type='application/pdf']\")) || (document.body && typeof document.body.innerText === 'string' && document.body.innerText.trim().indexOf('%PDF-') === 0)))");
                return Boolean.TRUE.equals(pdfInDom);
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    private void startDataPdfLoad(
            long navGen,
            long pdfGen,
            String dataUri,
            boolean replacedWebDocument,
            boolean fromWebNavigation) {
        PdfHost host = pdfHost_;
        if ((host == null) || cleanedUp_.get()) {
            return;
        }
        if (fromWebNavigation) {
            pdfProbeInFlight_ = true;
        }
        host.onPdfLoading(dataUri, "document.pdf");
        notifyNavigationState();
        int maxBytes = WebPdfLoader.configuredMaxPdfBytes();
        try {
            Future<?> future = pdfFetchExecutor_.submit(() -> {
                WebPdfLoader.FetchResult result = WebPdfLoader.parseDataUriPdf(dataUri, maxBytes);
                runOnFx(() -> handlePdfFetchResult(
                        navGen, pdfGen, dataUri, result, false, null, replacedWebDocument, true, fromWebNavigation));
            });
            recordPdfFuture(future, fromWebNavigation);
        } catch (RejectedExecutionException ignored) {
            if (fromWebNavigation) {
                pdfProbeInFlight_ = false;
            }
        }
    }

    private void startLocalPdfLoad(
            long navGen,
            long pdfGen,
            Path localPath,
            String sourceUrl,
            boolean replacedWebDocument,
            boolean fromWebNavigation) {
        PdfHost host = pdfHost_;
        if ((host == null) || cleanedUp_.get()) {
            return;
        }
        if (fromWebNavigation) {
            pdfProbeInFlight_ = true;
        }
        String fileName = (localPath.getFileName() != null) ? localPath.getFileName().toString() : "document.pdf";
        host.onPdfLoading(sourceUrl, fileName);
        notifyNavigationState();
        int maxBytes = WebPdfLoader.configuredMaxPdfBytes();
        try {
            Future<?> future = pdfFetchExecutor_.submit(() -> {
                WebPdfLoader.FetchResult result = WebPdfLoader.readLocalPdf(localPath, sourceUrl, maxBytes);
                runOnFx(() -> handlePdfFetchResult(
                        navGen, pdfGen, sourceUrl, result, false, null, replacedWebDocument, true, fromWebNavigation));
            });
            recordPdfFuture(future, fromWebNavigation);
        } catch (RejectedExecutionException ignored) {
            if (fromWebNavigation) {
                pdfProbeInFlight_ = false;
            }
        }
    }

    private void startHttpPdfProbe(
            long navGen,
            long pdfGen,
            String url,
            String referer,
            boolean showErrorOnMiss,
            Throwable originalLoadEx,
            boolean replacedWebDocument,
            boolean alwaysShowPdfErrorOnNonPdf,
            boolean fromWebNavigation) {
        PdfHost host = pdfHost_;
        if ((host == null) || cleanedUp_.get()) {
            return;
        }
        if (fromWebNavigation) {
            pdfProbeInFlight_ = true;
        }
        if (alwaysShowPdfErrorOnNonPdf || replacedWebDocument || WebPdfLoader.hasPdfUrlExtension(url)) {
            host.onPdfLoading(url, WebPdfLoader.extractSuggestedFileName(null, url));
        }
        notifyNavigationState();
        String userAgent = (webEngine_ != null) ? webEngine_.getUserAgent() : null;
        int maxBytes = WebPdfLoader.configuredMaxPdfBytes();
        BooleanSupplier cancelled = () -> isPdfTaskCancelled(navGen, pdfGen, fromWebNavigation);
        DownloadHost dlHost = downloadHost_;
        if ((dlHost != null) && !alwaysShowPdfErrorOnNonPdf) {
            boolean untrustedOrigin = !isLocationTrusted(referer);
            dlHost.probeOrDownloadNavigation(
                    url,
                    referer,
                    userAgent,
                    maxBytes,
                    untrustedOrigin,
                    cancelled,
                    probeResult -> handleHttpProbeResult(
                            navGen, pdfGen, url, probeResult, showErrorOnMiss, originalLoadEx,
                            replacedWebDocument, false, fromWebNavigation));
            return;
        }
        try {
            Future<?> future = pdfFetchExecutor_.submit(() -> {
                WebPdfLoader.FetchResult result = WebPdfLoader.fetchHttpPdf(
                        url,
                        referer,
                        userAgent,
                        maxBytes,
                        cancelled);
                runOnFx(() -> handlePdfFetchResult(
                        navGen, pdfGen, url, result, showErrorOnMiss, originalLoadEx,
                        replacedWebDocument, alwaysShowPdfErrorOnNonPdf, fromWebNavigation));
            });
            recordPdfFuture(future, fromWebNavigation);
        } catch (RejectedExecutionException ignored) {
            if (fromWebNavigation) {
                pdfProbeInFlight_ = false;
            }
        }
    }

    private boolean isPdfTaskCancelled(long navGen, long pdfGen, boolean fromWebNavigation) {
        if (cleanedUp_.get() || (pdfGen != pdfRequestGeneration_.get())) {
            return true;
        }
        return fromWebNavigation && (userCancelled_ || (navGen != navigationGeneration_.get()));
    }

    private void recordPdfFuture(Future<?> future, boolean fromWebNavigation) {
        if (fromWebNavigation) {
            pdfProbeFuture_ = future;
        } else {
            windowPdfFuture_ = future;
        }
    }

    private void handleHttpProbeResult(
            long navGen,
            long pdfGen,
            String url,
            WebDownloadSupport.ProbeResult result,
            boolean showErrorOnMiss,
            Throwable originalLoadEx,
            boolean replacedWebDocument,
            boolean alwaysShowPdfErrorOnNonPdf,
            boolean fromWebNavigation) {
        if (isPdfTaskCancelled(navGen, pdfGen, fromWebNavigation)) {
            return;
        }
        if (fromWebNavigation) {
            pdfProbeInFlight_ = false;
        }
        PdfHost host = pdfHost_;
        if (host == null) {
            notifyNavigationState();
            return;
        }
        if (result == null) {
            host.onPdfNavigationStarted();
            notifyNavigationState();
            return;
        }
        switch (result.kind()) {
            case INLINE_PDF -> {
                if (fromWebNavigation) {
                    lastLoadWasInterceptedPdf_ = true;
                }
                host.onPdfLoaded(result.pdfDocument(), replacedWebDocument);
            }
            case DOWNLOAD -> {
                if (fromWebNavigation) {
                    lastLoadWasInterceptedPdf_ = true;
                }
                host.onPdfNavigationStarted();
                if (popupAutoCloseOnFirstDownload_ && !hasCommittedDocument_ && (stage_ != null)
                        && stage_.isShowing()) {
                    stage_.close();
                    return;
                }
            }
            case TOO_LARGE -> {
                if (fromWebNavigation) {
                    lastLoadWasInterceptedPdf_ = true;
                }
                host.onPdfLoadFailed(url, result.errorDetail());
            }
            case CANCELLED -> host.onPdfNavigationStarted();
            case NOT_HANDLED, ERROR -> {
                if (alwaysShowPdfErrorOnNonPdf) {
                    String detail = ((result.errorDetail() != null) && !result.errorDetail().isBlank())
                            ? result.errorDetail()
                            : I18n.get("web.pdf.loadFailed.invalid");
                    host.onPdfLoadFailed(url, detail);
                } else if (showErrorOnMiss
                        && ((result.kind() == WebDownloadSupport.ProbeKind.NOT_HANDLED)
                                || (result.kind() == WebDownloadSupport.ProbeKind.ERROR))) {
                    host.onPdfNavigationStarted();
                    Throwable effectiveEx = (originalLoadEx != null)
                            ? originalLoadEx
                            : (((result.errorDetail() != null) && !result.errorDetail().isBlank())
                                    ? new IOException(result.errorDetail())
                                    : null);
                    finishLoadFailed(url, effectiveEx);
                } else {
                    host.onPdfNavigationStarted();
                }
            }
        }
        notifyNavigationState();
    }

    private void handlePdfFetchResult(
            long navGen,
            long pdfGen,
            String url,
            WebPdfLoader.FetchResult result,
            boolean showErrorOnMiss,
            Throwable originalLoadEx,
            boolean replacedWebDocument,
            boolean alwaysShowPdfErrorOnNonPdf,
            boolean fromWebNavigation) {
        if (isPdfTaskCancelled(navGen, pdfGen, fromWebNavigation)) {
            return;
        }
        if (fromWebNavigation) {
            pdfProbeInFlight_ = false;
        }
        PdfHost host = pdfHost_;
        if (host == null) {
            notifyNavigationState();
            return;
        }
        switch (result.status()) {
            case PDF -> {
                if (fromWebNavigation) {
                    lastLoadWasInterceptedPdf_ = true;
                }
                host.onPdfLoaded(result.document(), replacedWebDocument);
            }
            case TOO_LARGE -> {
                if (fromWebNavigation) {
                    lastLoadWasInterceptedPdf_ = true;
                }
                host.onPdfLoadFailed(url, result.errorDetail());
            }
            case CANCELLED -> host.onPdfNavigationStarted();
            case NOT_PDF, ERROR -> {
                if (alwaysShowPdfErrorOnNonPdf) {
                    String detail = ((result.errorDetail() != null) && !result.errorDetail().isBlank())
                            ? result.errorDetail()
                            : I18n.get("web.pdf.loadFailed.invalid");
                    host.onPdfLoadFailed(url, detail);
                } else if (showErrorOnMiss) {
                    host.onPdfNavigationStarted();
                    Throwable effectiveEx = (originalLoadEx != null)
                            ? originalLoadEx
                            : (((result.errorDetail() != null) && !result.errorDetail().isBlank())
                                    ? new IOException(result.errorDetail())
                                    : null);
                    finishLoadFailed(url, effectiveEx);
                } else {
                    host.onPdfNavigationStarted();
                }
            }
        }
        notifyNavigationState();
    }

    private void cancelPendingPdfProbe() {
        Future<?> future = pdfProbeFuture_;
        pdfProbeFuture_ = null;
        if (future != null) {
            future.cancel(true);
        }
        pdfProbeInFlight_ = false;
    }

    private void cancelPendingWindowPdfLoad() {
        Future<?> future = windowPdfFuture_;
        windowPdfFuture_ = null;
        if (future != null) {
            future.cancel(true);
        }
    }

    private static String nonEmptyLocation(String primary, String fallback) {
        return ((primary != null) && !primary.isEmpty()) ? primary : fallback;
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

    private void installDownloadInterceptor(boolean trustedPage) {
        if ((webEngine_ == null) || (downloadHost_ == null)) {
            return;
        }
        try {
            Object fnObj = webEngine_.executeScript("""
                    (function (bridge, trustedPage) {
                        if (!bridge || window.__decotofuDownloadInstalled) { return; }
                        window.__decotofuDownloadInstalled = true;

                        var blobRegistry = Object.create(null);
                        var blobOrder = [];
                        var MAX_BLOBS = 64;
                        var CHUNK_SIZE = 524288;

                        function startsWithIgnoreCase(str, prefix) {
                            return typeof str === 'string' && str.trim().toLowerCase().indexOf(prefix) === 0;
                        }
                        function isBlobUrl(u) { return startsWithIgnoreCase(u, 'blob:'); }
                        function isDataUrl(u) { return startsWithIgnoreCase(u, 'data:'); }
                        function isHttpUrl(u) { return startsWithIgnoreCase(u, 'http://') || startsWithIgnoreCase(u, 'https://'); }

                        try {
                            if (window.URL && typeof window.URL.createObjectURL === 'function') {
                                var origCreate = window.URL.createObjectURL;
                                window.URL.createObjectURL = function (obj) {
                                    var url = origCreate.call(window.URL, obj);
                                    try {
                                        if (url && obj && typeof obj.slice === 'function') {
                                            blobRegistry[url] = obj;
                                            blobOrder.push(url);
                                            while (blobOrder.length > MAX_BLOBS) {
                                                var evicted = blobOrder.shift();
                                                if (evicted && evicted !== url) {
                                                    delete blobRegistry[evicted];
                                                }
                                            }
                                        }
                                    } catch (ignored) {}
                                    return url;
                                };
                            }
                            if (window.URL && typeof window.URL.revokeObjectURL === 'function') {
                                var origRevoke = window.URL.revokeObjectURL;
                                window.URL.revokeObjectURL = function (url) {
                                    if (url && blobRegistry[url]) {
                                        setTimeout(function () {
                                            delete blobRegistry[url];
                                            try { origRevoke.call(window.URL, url); } catch (ignored) {}
                                        }, 2000);
                                        return;
                                    }
                                    return origRevoke.call(window.URL, url);
                                };
                            }
                        } catch (ignored) {}

                        function streamBlob(blob, suggestedName, forceDownload) {
                            try {
                                var mimeType = (blob && blob.type) ? String(blob.type) : '';
                                var size = (blob && typeof blob.size === 'number') ? blob.size : -1;
                                var token = bridge.beginBlobDownload(suggestedName || '', mimeType, size, !!forceDownload);
                                if (!token) { return; }
                                if (!blob || size === 0) {
                                    bridge.finishBlobDownload(token);
                                    return;
                                }
                                var offset = 0;
                                function sendNext() {
                                    if (offset >= size) {
                                        bridge.finishBlobDownload(token);
                                        return;
                                    }
                                    var end = Math.min(offset + CHUNK_SIZE, size);
                                    var slice = blob.slice(offset, end);
                                    var reader = new FileReader();
                                    reader.onload = function () {
                                        try {
                                            var resultStr = String(reader.result || '');
                                            var comma = resultStr.indexOf(',');
                                            var b64 = (comma >= 0) ? resultStr.substring(comma + 1) : '';
                                            if (!bridge.appendBlobChunk(token, b64)) {
                                                return;
                                            }
                                            offset = end;
                                            sendNext();
                                        } catch (err) {
                                            try { bridge.failBlobDownload(token, String(err)); } catch (ignored) {}
                                        }
                                    };
                                    reader.onerror = function () {
                                        try { bridge.failBlobDownload(token, 'FileReader failed'); } catch (ignored) {}
                                    };
                                    reader.readAsDataURL(slice);
                                }
                                sendNext();
                            } catch (ignored) {}
                        }

                        function xhrFetchBlob(url, suggestedName, forceDownload) {
                            try {
                                var xhr = new XMLHttpRequest();
                                xhr.open('GET', url, true);
                                xhr.responseType = 'blob';
                                xhr.onload = function () {
                                    if ((xhr.status === 200 || xhr.status === 0) && xhr.response) {
                                        streamBlob(xhr.response, suggestedName, forceDownload);
                                    }
                                };
                                xhr.send();
                            } catch (ignored) {}
                        }

                        function handleAnchorNavigation(absHref, rawHref, downloadAttr, hasDownloadAttr) {
                            var target = (rawHref && isBlobUrl(rawHref) && blobRegistry[rawHref])
                                    ? rawHref
                                    : (absHref || rawHref || '');
                            if (!target) { return false; }
                            var forceDl = !!hasDownloadAttr;
                            var suggested = downloadAttr ? String(downloadAttr) : '';
                            if (isBlobUrl(target)) {
                                var blob = blobRegistry[target];
                                if (blob) {
                                    streamBlob(blob, suggested, forceDl);
                                } else {
                                    xhrFetchBlob(target, suggested, forceDl);
                                }
                                return true;
                            }
                            if (isDataUrl(target)) {
                                bridge.downloadData(target, suggested, forceDl);
                                return true;
                            }
                            if (forceDl && isHttpUrl(target)) {
                                bridge.downloadUrl(target, suggested);
                                return true;
                            }
                            return false;
                        }

                        document.addEventListener('click', function (ev) {
                            try {
                                if (!ev || ev.defaultPrevented) { return; }
                                if (!trustedPage && ev.isTrusted !== true) { return; }
                                var el = ev.target;
                                while (el && el !== document) {
                                    if (el.tagName && el.tagName.toUpperCase() === 'A') { break; }
                                    el = el.parentNode;
                                }
                                if (!el || el === document) { return; }
                                var rawHref = el.getAttribute('href');
                                if (!rawHref) { return; }
                                var absHref = el.href || rawHref;
                                var hasDl = el.hasAttribute('download');
                                var blob = isBlobUrl(absHref) || isBlobUrl(rawHref);
                                var data = isDataUrl(absHref) || isDataUrl(rawHref);
                                if (hasDl || blob || (data && hasDl)) {
                                    if (handleAnchorNavigation(absHref, rawHref, el.getAttribute('download'), hasDl)) {
                                        ev.preventDefault();
                                    }
                                }
                            } catch (ignored) {}
                        }, false);

                        if (trustedPage) {
                            try {
                                if (window.HTMLAnchorElement && window.HTMLAnchorElement.prototype
                                        && typeof window.HTMLAnchorElement.prototype.click === 'function') {
                                    var origAnchorClick = window.HTMLAnchorElement.prototype.click;
                                    window.HTMLAnchorElement.prototype.click = function () {
                                        try {
                                            if (!this.isConnected) {
                                                var rawHref = this.getAttribute ? this.getAttribute('href') : '';
                                                var absHref = this.href || rawHref;
                                                var hasDl = this.hasAttribute ? this.hasAttribute('download') : false;
                                                if (rawHref && (hasDl || isBlobUrl(absHref) || isBlobUrl(rawHref)
                                                        || isDataUrl(absHref) || isDataUrl(rawHref))) {
                                                    if (handleAnchorNavigation(absHref, rawHref,
                                                            this.getAttribute ? this.getAttribute('download') : '', hasDl)) {
                                                        return;
                                                    }
                                                }
                                            }
                                        } catch (ignored) {}
                                        return origAnchorClick.apply(this, arguments);
                                    };
                                }
                            } catch (ignored) {}

                            try {
                                if (typeof window.open === 'function') {
                                    var origWindowOpen = window.open;
                                    window.open = function (url) {
                                        try {
                                            if (typeof url === 'string' && isBlobUrl(url)) {
                                                handleAnchorNavigation(url.trim(), url.trim(), '', false);
                                                return null;
                                            }
                                        } catch (ignored) {}
                                        return origWindowOpen.apply(window, arguments);
                                    };
                                }
                            } catch (ignored) {}
                        }
                    })
                    """);
            if (fnObj instanceof JSObject fn) {
                fn.call("call", null, downloadBridge_, Boolean.valueOf(trustedPage));
            }
        } catch (RuntimeException ignored) {
        }
    }

    private void installEditorCompat(boolean trustedPage) {
        if (webEngine_ == null) {
            return;
        }
        try {
            Object fnObj = webEngine_.executeScript(WebEditorCompat.COMPAT_SHIM_FACTORY_SCRIPT);
            if (fnObj instanceof JSObject fn) {
                Object result = fn.call(
                        "call", null, trustedPage ? clipboardBridge_ : null, Boolean.valueOf(trustedPage));
                editorCompatHandle_ = (trustedPage && (result instanceof JSObject handle)) ? handle : null;
            }
        } catch (RuntimeException ignored) {
        }
    }

    private boolean shouldInterceptFileDrop(DragEvent event) {
        if ((event == null) || cleanedUp_.get() || (webView_ == null) || (webEngine_ == null)
                || (editorCompatHandle_ == null) || onErrorPage_.get() || !isCurrentLocationTrusted()) {
            return false;
        }
        if (event.getGestureSource() == webView_) {
            return false;
        }
        Dragboard dragboard = event.getDragboard();
        return (dragboard != null) && dragboard.hasFiles() && !dragboard.getFiles().isEmpty();
    }

    private void handleFileDragEntered(DragEvent event) {
        handleFileDragHover(event, "enter");
    }

    private void handleFileDragOver(DragEvent event) {
        handleFileDragHover(event, "over");
    }

    private void handleFileDragHover(DragEvent event, String kind) {
        if (!shouldInterceptFileDrop(event)) {
            return;
        }
        fileDragActive_ = true;
        if (dispatchFileDrag(kind, event)) {
            event.acceptTransferModes(TransferMode.COPY);
        }
        event.consume();
    }

    private void handleFileDragExited(DragEvent event) {
        if (!fileDragActive_) {
            return;
        }
        fileDragActive_ = false;
        if ((webView_ != null) && (editorCompatHandle_ != null)) {
            dispatchFileDrag("leave", event);
        }
        event.consume();
    }

    private void handleFileDragDropped(DragEvent event) {
        if (!shouldInterceptFileDrop(event)) {
            return;
        }
        fileDragActive_ = false;
        WebEditorCompat.PreparedDrop prepared = WebEditorCompat.prepareDroppedFiles(event.getDragboard().getFiles());
        for (String reason : prepared.skippedReasons()) {
            write(WebViewer.class.getName(), reason, false);
        }
        boolean accepted = false;
        if (!prepared.files().isEmpty()) {
            accepted = dispatchFileDrop(event, WebEditorCompat.toDroppedFilesJson(prepared.files()));
        }
        event.setDropCompleted(accepted);
        event.consume();
    }

    private boolean dispatchFileDrag(String kind, DragEvent event) {
        JSObject handle = editorCompatHandle_;
        if ((handle == null) || (webView_ == null) || (event == null)) {
            return false;
        }
        double zoom = webView_.getZoom();
        double clientX = WebEditorCompat.toClientCoord(event.getX(), zoom);
        double clientY = WebEditorCompat.toClientCoord(event.getY(), zoom);
        try {
            Object result = handle.call("dispatchFileDrag", kind, Double.valueOf(clientX), Double.valueOf(clientY));
            return Boolean.TRUE.equals(result);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private boolean dispatchFileDrop(DragEvent event, String filesJson) {
        JSObject handle = editorCompatHandle_;
        if ((handle == null) || (webView_ == null) || (event == null)) {
            return false;
        }
        double zoom = webView_.getZoom();
        double clientX = WebEditorCompat.toClientCoord(event.getX(), zoom);
        double clientY = WebEditorCompat.toClientCoord(event.getY(), zoom);
        try {
            Object result = handle.call(
                    "dispatchFileDrop", Double.valueOf(clientX), Double.valueOf(clientY), filesJson);
            return Boolean.TRUE.equals(result);
        } catch (RuntimeException ex) {
            writeStackTrace(WebViewer.class.getName(), ex);
            return false;
        }
    }

    static String buildLoadErrorHtml(String failedUrl, String detail, Path webPath,
            String homeLocation, LadderTheme theme) {
        return buildLoadErrorHtml(failedUrl, detail, webPath, homeLocation, theme, Set.of());
    }

    static String buildLoadErrorHtml(String failedUrl, String detail, Path webPath,
            String homeLocation, LadderTheme theme, Collection<String> trustedOrigins) {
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
                .append(".hint{margin:0 0 18px;padding:10px 12px;border-radius:6px;background:")
                .append(dark ? "#1e293b" : "#fef2f2")
                .append(";border:1px solid ")
                .append(dark ? "#475569" : "#fecaca")
                .append(";font-size:12px;line-height:1.5;color:")
                .append(dark ? "#fca5a5" : "#991b1b")
                .append(";}")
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
                .append("</p>");
        if (isSslHandshakeFailure(null, safeDetail)) {
            html.append("<p class='hint'>")
                    .append(escapeHtml(I18n.get("web.loadFailed.sslHint")))
                    .append("</p>");
        }
        html.append("<div class='actions'>");
        if (isTrustedLocation(failedUrl, webPath, trustedOrigins)) {
            html.append("<button type='button' class='btn primary' onclick='if(window.__decotofuErrorPage)window.__decotofuErrorPage.retry();'>")
                    .append(escapeHtml(I18n.get("web.loadFailed.retry")))
                    .append("</button>");
        }
        String resolvedHome = ((homeLocation != null) && !homeLocation.isEmpty())
                ? homeLocation
                : ((webPath != null) ? webPath.resolve("index.html").toUri().toString() : null);
        if (isTrustedLocation(resolvedHome, webPath, trustedOrigins) && !resolvedHome.equals(failedUrl)) {
            html.append("<button type='button' class='btn' onclick='if(window.__decotofuErrorPage)window.__decotofuErrorPage.goHome();'>")
                    .append(escapeHtml(I18n.get("web.loadFailed.home")))
                    .append("</button>");
        }
        html.append("</div></div></body></html>");
        return html.toString();
    }

    static String summarizeThrowable(Throwable throwable) {
        if (throwable == null) {
            return "";
        }
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        StringBuilder sb = new StringBuilder();
        String lastEntry = null;
        Throwable current = throwable;
        int depth = 0;
        while ((current != null) && (depth < 4) && visited.add(current)) {
            String entry = current.toString();
            if ((entry != null) && !entry.isBlank() && !entry.equals(lastEntry)) {
                if (!sb.isEmpty()) {
                    sb.append(" <- ");
                }
                sb.append(entry);
                lastEntry = entry;
            }
            current = current.getCause();
            depth++;
        }
        return sb.toString();
    }

    static boolean isSslHandshakeFailure(Throwable throwable, String detail) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = throwable;
        int depth = 0;
        while ((current != null) && (depth < 6) && visited.add(current)) {
            if ((current instanceof SSLException) || (current instanceof CertificateException)) {
                return true;
            }
            if (containsSslMarker(current.toString()) || containsSslMarker(current.getMessage())) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return containsSslMarker(detail);
    }

    private static boolean containsSslMarker(String text) {
        if ((text == null) || text.isEmpty()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("ssl handshake")
                || lower.contains("sslhandshake")
                || lower.contains("pkix");
    }

    static String formatLoadErrorLog(String failedUrl, Throwable loadEx) {
        String url = (failedUrl != null) ? failedUrl.trim() : "";
        String causeSummary = summarizeThrowable(loadEx);
        String base;
        if (!url.isEmpty() && !causeSummary.isEmpty()) {
            base = I18n.get("log.web.loadFailed", url, causeSummary);
        } else if (url.isEmpty() && !causeSummary.isEmpty()) {
            base = I18n.get("log.web.loadFailedNoUrl", causeSummary);
        } else if (!url.isEmpty()) {
            base = I18n.get("log.web.loadFailedUnknown", url);
        } else {
            base = I18n.get("web.loadFailed.title");
        }
        if (isSslHandshakeFailure(loadEx, causeSummary)) {
            return base + "\n" + I18n.get("log.web.loadFailedSslHint");
        }
        return base;
    }

    static String formatWebErrorEvent(String location, String message, Throwable exception) {
        String msg = (message != null) ? message.trim() : "";
        String cause = summarizeThrowable(exception);
        StringBuilder sb = new StringBuilder();
        if ((location != null) && !location.isBlank()) {
            sb.append('[').append(location.trim()).append("] ");
        }
        if (!msg.isEmpty()) {
            sb.append(msg);
            if (!cause.isEmpty() && !msg.contains(cause)) {
                sb.append(" (").append(cause).append(')');
            }
        } else if (!cause.isEmpty()) {
            sb.append(cause);
        } else {
            sb.append(WebErrorEvent.class.getSimpleName());
        }
        return sb.toString();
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
        navigationGeneration_.incrementAndGet();
        pdfRequestGeneration_.incrementAndGet();
        cancelPendingPdfProbe();
        cancelPendingWindowPdfLoad();
        cancelOwnerDownloads();
        lastUserSelectedLocalPdf_ = null;
        List<WebViewer> popups = new ArrayList<>(popupViewers_);
        for (Stage popupStage : new ArrayList<>(popupStages_)) {
            try {
                popupStage.close();
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
        for (WebViewer popup : popups) {
            try {
                popup.cleanUp();
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
        popupStages_.clear();
        popupViewers_.clear();
        navigationStateListener_ = null;
        statusTextListener_ = null;
        pdfHost_ = null;
        downloadHost_ = null;
        editorCompatHandle_ = null;
        fileDragActive_ = false;
        clipboardCoordinator_.clear();
        if (webView_ != null) {
            webView_.removeEventFilter(DragEvent.DRAG_ENTERED, fileDragEnteredFilter_);
            webView_.removeEventFilter(DragEvent.DRAG_OVER, fileDragOverFilter_);
            webView_.removeEventFilter(DragEvent.DRAG_EXITED, fileDragExitedFilter_);
            webView_.removeEventFilter(DragEvent.DRAG_DROPPED, fileDragDroppedFilter_);
        }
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
        navigationGeneration_.incrementAndGet();
        pdfRequestGeneration_.incrementAndGet();
        cancelPendingPdfProbe();
        cancelPendingWindowPdfLoad();
        cancelOwnerDownloads();
        lastUserSelectedLocalPdf_ = null;
        List<WebViewer> popups = new ArrayList<>(popupViewers_);
        popupStages_.clear();
        popupViewers_.clear();
        for (WebViewer popup : popups) {
            try {
                popup.cleanUpNonUi();
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
        navigationStateListener_ = null;
        statusTextListener_ = null;
        pdfHost_ = null;
        downloadHost_ = null;
        editorCompatHandle_ = null;
        fileDragActive_ = false;
        clipboardCoordinator_.clear();
        cleanUpPluginsAndLoaders();
    }

    private void cleanUpPluginsAndLoaders() {
        pdfFetchExecutor_.shutdownNow();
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
        webView_.addEventFilter(DragEvent.DRAG_ENTERED, fileDragEnteredFilter_);
        webView_.addEventFilter(DragEvent.DRAG_OVER, fileDragOverFilter_);
        webView_.addEventFilter(DragEvent.DRAG_EXITED, fileDragExitedFilter_);
        webView_.addEventFilter(DragEvent.DRAG_DROPPED, fileDragDroppedFilter_);

        webEngine_.setCreatePopupHandler((PopupFeatures param) -> {
            if (activePopupCount_.get() >= MAX_POPUP_STAGES) {
                return null;
            }
            String openerLocation = webEngine_.getLocation();
            boolean trustedOpener = isLocationTrusted(openerLocation);
            Stage stage = new Stage(StageStyle.DECORATED);
            WebView view = new WebView();
            WebViewer viewer = new WebViewer(view);
            viewer.activePopupCount_ = activePopupCount_;
            viewer.webPath_ = webPath_;
            viewer.lastCommittedLocation_ = openerLocation;
            viewer.popupAutoCloseOnFirstDownload_ = true;
            viewer.setTheme(theme_);
            viewer.setTrustedOrigins(trustedOrigins_);
            viewer.setDownloadHost(downloadHost_);
            final boolean[] popupShowedLoading = { false };
            viewer.setPdfHost(createPopupPdfHost(stage, viewer, popupShowedLoading));

            Scene popupScene = new Scene(view);
            LadderTheme.applyToScene(popupScene, theme_);
            stage.setScene(popupScene);
            List<Image> icons = icons_;
            if ((icons != null) && !icons.isEmpty()) {
                stage.getIcons().addAll(icons);
            }
            stage.setResizable(param.isResizable());
            activePopupCount_.incrementAndGet();
            popupStages_.add(stage);
            popupViewers_.add(viewer);
            stage.setOnHidden((WindowEvent event) -> {
                popupStages_.remove(stage);
                popupViewers_.remove(viewer);
                activePopupCount_.updateAndGet(c -> Math.max(0, c - 1));
                if (popupShowedLoading[0]) {
                    popupShowedLoading[0] = false;
                    PdfHost target = pdfHost_;
                    if (target != null) {
                        target.onPdfNavigationStarted();
                    }
                }
                viewer.cleanUp();
            });
            viewer.startUpPopup(stage, icons, webPath_,
                    trustedOpener ? pluginManager_.snapshotPlugins() : List.of());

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
            String location = (webEngine_ != null) ? webEngine_.getLocation() : null;
            write(WebViewer.class.getName(),
                    formatWebErrorEvent(location, event.getMessage(), event.getException()), true);
        });

        workerState_ = Worker.State.READY;
    }

    private PdfHost createPopupPdfHost(
            Stage popupStage,
            WebViewer popupViewer,
            boolean[] popupShowedLoading) {
        return new PdfHost() {
            @Override
            public void onPdfNavigationStarted() {
                if (!popupShowedLoading[0]) {
                    return;
                }
                popupShowedLoading[0] = false;
                PdfHost target = pdfHost_;
                if (target != null) {
                    target.onPdfNavigationStarted();
                }
            }

            @Override
            public void onPdfLoading(String url, String suggestedTitle) {
                PdfHost target = pdfHost_;
                if (target != null) {
                    popupShowedLoading[0] = true;
                    target.onPdfLoading(url, suggestedTitle);
                }
            }

            @Override
            public void onPdfLoaded(WebPdfLoader.PdfDocument document, boolean replacedWebDocument) {
                popupShowedLoading[0] = false;
                PdfHost target = pdfHost_;
                if (target != null) {
                    target.onPdfLoaded(document, false);
                }
                if (!popupViewer.hasCommittedDocument_) {
                    if (popupStage.isShowing()) {
                        popupStage.close();
                    }
                } else if (replacedWebDocument && popupViewer.canGoBack()) {
                    popupViewer.goBack();
                }
            }

            @Override
            public void onPdfLoadFailed(String url, String detail) {
                popupShowedLoading[0] = false;
                PdfHost target = pdfHost_;
                if (target != null) {
                    target.onPdfLoadFailed(url, detail);
                }
                if (!popupViewer.hasCommittedDocument_ && popupStage.isShowing()) {
                    popupStage.close();
                }
            }
        };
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
    public boolean isLocalOrigin() {
        return currentLocationLocal_;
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
