package ken.mizoguch.webviewer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;

/**
 * Coordinates WebView navigation generations, asynchronous PDF probing/loading,
 * download cancellation, and location/error tracking for {@link WebViewer}.
 */
final class WebPdfNavigationCoordinator {

    interface Host {
        WebEngine webEngine();

        Stage stage();

        Path webPath();

        Collection<String> trustedOrigins();

        AtomicBoolean cleanedUp();

        boolean isLocationTrusted(String location);

        void runOnFx(Runnable task);

        void notifyNavigationState();

        void clearErrorPageFlags();

        boolean isOnErrorPage();

        void finishLoadFailed(String failedUrl, Throwable loadEx);
    }

    private final Host host_;
    private final AtomicLong navigationGeneration_ = new AtomicLong(0);
    private final AtomicLong pdfRequestGeneration_ = new AtomicLong(0);
    private final ExecutorService pdfFetchExecutor_ = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "decotofu-pdf-fetcher");
        t.setDaemon(true);
        return t;
    });

    private volatile WebViewer.PdfHost pdfHost_;
    private volatile WebViewer.DownloadHost downloadHost_;
    private final Object ownerKey_;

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

    WebPdfNavigationCoordinator(Host host, Object ownerKey) {
        host_ = host;
        ownerKey_ = ownerKey;
    }

    void setPdfHost(WebViewer.PdfHost host) {
        pdfHost_ = host;
    }

    WebViewer.PdfHost pdfHost() {
        return pdfHost_;
    }

    void setDownloadHost(WebViewer.DownloadHost host) {
        downloadHost_ = host;
    }

    WebViewer.DownloadHost downloadHost() {
        return downloadHost_;
    }

    boolean isPdfProbeInFlight() {
        return pdfProbeInFlight_;
    }

    boolean isCurrentLocationLocal() {
        return currentLocationLocal_;
    }

    void setCurrentLocationLocal(boolean local) {
        currentLocationLocal_ = local;
    }

    boolean hasCommittedDocument() {
        return hasCommittedDocument_;
    }

    void setCommittedLocation(String location) {
        if (location != null) {
            lastCommittedLocation_ = location;
        }
        hasCommittedDocument_ = true;
        lastLoadWasInterceptedPdf_ = false;
    }

    void configurePopupNavigationState(String openerLocation) {
        lastCommittedLocation_ = openerLocation;
        popupAutoCloseOnFirstDownload_ = true;
    }

    String lastCommittedLocation() {
        return lastCommittedLocation_;
    }

    String lastAttemptedLocation() {
        return lastAttemptedLocation_;
    }

    void setLastAttemptedLocation(String location) {
        if ((location != null) && !location.isEmpty()) {
            lastAttemptedLocation_ = location;
        }
    }

    String getDisplayLocation() {
        if (lastLoadWasInterceptedPdf_ && (lastCommittedLocation_ != null) && !lastCommittedLocation_.isEmpty()) {
            return lastCommittedLocation_;
        }
        WebEngine engine = host_.webEngine();
        return (engine != null) ? engine.getLocation() : lastCommittedLocation_;
    }

    void setNonUiInterceptedPdfStateForTest(String committedLocation, boolean interceptedPdf) {
        lastCommittedLocation_ = committedLocation;
        lastLoadWasInterceptedPdf_ = interceptedPdf;
    }

    static boolean isLocalPdfNavigationAllowed(String previousLocation) {
        return (previousLocation == null)
                || previousLocation.isBlank()
                || WebPdfLoader.isFileUri(previousLocation);
    }

    boolean isLocalPdfLoadAllowed(String targetLocation, String previousLocation) {
        return isLocalPdfNavigationAllowed(previousLocation)
                && WebOriginPolicy.isTrustedLocation(targetLocation, host_.webPath(), host_.trustedOrigins());
    }

    void load(String index) {
        long navGen = navigationGeneration_.incrementAndGet();
        long pdfGen = pdfRequestGeneration_.get();
        cancelPendingPdfProbe();
        cancelOwnerDownloads();
        userCancelled_ = false;
        internalCancel_ = false;
        interceptedNavGeneration_ = -1L;
        lastLoadWasInterceptedPdf_ = false;
        host_.clearErrorPageFlags();
        lastAttemptedLocation_ = index;

        WebViewer.PdfHost pdfHost = pdfHost_;
        if (pdfHost != null) {
            pdfHost.onPdfNavigationStarted();
        }
        WebEngine engine = host_.webEngine();
        if ((pdfHost != null) && (engine != null) && WebPdfLoader.isDataPdfUri(index)) {
            interceptedNavGeneration_ = navGen;
            startDataPdfLoad(navGen, pdfGen, index, false, true);
            return;
        }
        if ((pdfHost != null) && (engine != null)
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
        if (engine != null) {
            engine.load(index);
        }
    }

    void reload() {
        WebEngine engine = host_.webEngine();
        if (engine == null) {
            return;
        }
        if (lastLoadWasInterceptedPdf_ && (lastCommittedLocation_ != null) && !lastCommittedLocation_.isEmpty()) {
            load(lastCommittedLocation_);
        } else if (host_.isOnErrorPage() && (lastAttemptedLocation_ != null) && !lastAttemptedLocation_.isEmpty()) {
            load(lastAttemptedLocation_);
        } else {
            cancelPendingPdfProbe();
            cancelOwnerDownloads();
            userCancelled_ = false;
            internalCancel_ = false;
            interceptedNavGeneration_ = -1L;
            host_.clearErrorPageFlags();
            engine.reload();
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
        WebViewer.PdfHost pdfHost = pdfHost_;
        if ((url == null) || url.isBlank() || (pdfHost == null)) {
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
                pdfHost.onPdfLoadFailed(url, I18n.get("web.pdf.loadFailed.invalid"));
                return;
            }
            Path normalized = localPath.toAbsolutePath().normalize();
            boolean isUserSelected = normalized.equals(lastUserSelectedLocalPdf_);
            if (!isUserSelected && !isLocalPdfLoadAllowed(url, lastCommittedLocation_)) {
                pdfHost.onPdfLoadFailed(url, I18n.get("web.pdf.loadFailed.unreadable"));
                return;
            }
            startLocalPdfLoad(navGen, pdfGen, normalized, url, false, false);
        } else if (WebPdfLoader.isHttpOrHttpsUrl(url)) {
            startHttpPdfProbe(navGen, pdfGen, url, null, false, null, false, true, false);
        }
    }

    void goBack(WebEngine engine) {
        navigationGeneration_.incrementAndGet();
        cancelPendingPdfProbe();
        cancelOwnerDownloads();
        lastLoadWasInterceptedPdf_ = false;
        host_.clearErrorPageFlags();
        engine.getHistory().go(-1);
    }

    void goForward(WebEngine engine) {
        navigationGeneration_.incrementAndGet();
        cancelPendingPdfProbe();
        cancelOwnerDownloads();
        lastLoadWasInterceptedPdf_ = false;
        host_.clearErrorPageFlags();
        engine.getHistory().go(1);
    }

    void stopLoading(WebEngine engine) {
        userCancelled_ = true;
        navigationGeneration_.incrementAndGet();
        boolean hadPdfProbe = pdfProbeInFlight_;
        cancelPendingPdfProbe();
        if (engine != null) {
            engine.getLoadWorker().cancel();
        }
        WebViewer.PdfHost host = pdfHost_;
        if (hadPdfProbe && (host != null)) {
            host.onPdfNavigationStarted();
        }
    }

    boolean onWorkerScheduled(String location, boolean activeEngineWithPdf) {
        currentLocationLocal_ = WebOriginPolicy.isTrustedLocalFile(location, host_.webPath());
        cancelOwnerDownloads();
        setLastAttemptedLocation(location);
        if (activeEngineWithPdf) {
            long navGen = navigationGeneration_.incrementAndGet();
            long pdfGen = pdfRequestGeneration_.get();
            cancelPendingPdfProbe();
            userCancelled_ = false;
            lastLoadWasInterceptedPdf_ = false;
            pdfHost_.onPdfNavigationStarted();
            if (tryInterceptImmediatePdf(navGen, pdfGen, location, false)) {
                currentLocationLocal_ = false;
                return true;
            }
        }
        return false;
    }

    void onWorkerRunning(String location, boolean activeEngineWithPdf) {
        currentLocationLocal_ = WebOriginPolicy.isTrustedLocalFile(location, host_.webPath());
        setLastAttemptedLocation(location);
        if (activeEngineWithPdf && (interceptedNavGeneration_ != navigationGeneration_.get())) {
            tryInterceptImmediatePdf(
                    navigationGeneration_.get(), pdfRequestGeneration_.get(), location, false);
        }
    }

    boolean handleCancelled(String location, boolean activeEngineWithPdf) {
        if (internalCancel_) {
            internalCancel_ = false;
            return true;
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
                                && !host_.cleanedUp().get()
                                && !userCancelled_) {
                            startHttpPdfProbe(
                                    navGen, pdfGen, candidateUrl, referer, false, null, false, false, true);
                        }
                    });
                } catch (IllegalStateException ignored) {
                }
            }
        }
        return false;
    }

    boolean tryHandleFailedAsPdf(String location, Throwable loadEx, boolean wasErrorPageLoad) {
        WebViewer.PdfHost pdfHost = pdfHost_;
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
            return true;
        }
        return false;
    }

    boolean tryInterceptSucceededPdf(String location) {
        WebEngine engine = host_.webEngine();
        if ((pdfHost_ == null) || (engine == null) || !WebPageScripts.isRenderedDocumentPdf(engine, location)) {
            return false;
        }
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
        return true;
    }

    void cleanup() {
        navigationGeneration_.incrementAndGet();
        pdfRequestGeneration_.incrementAndGet();
        cancelPendingPdfProbe();
        cancelPendingWindowPdfLoad();
        cancelOwnerDownloads();
        lastUserSelectedLocalPdf_ = null;
        pdfHost_ = null;
        downloadHost_ = null;
    }

    void shutDownExecutor() {
        pdfFetchExecutor_.shutdownNow();
    }

    void cancelOwnerDownloads() {
        WebViewer.DownloadHost dlHost = downloadHost_;
        if (dlHost != null) {
            dlHost.cancelForOwner(ownerKey_);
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
        WebEngine engine = host_.webEngine();
        if (engine == null) {
            return;
        }
        internalCancel_ = true;
        if (!engine.getLoadWorker().cancel()) {
            internalCancel_ = false;
        }
    }

    private void startDataPdfLoad(
            long navGen,
            long pdfGen,
            String dataUri,
            boolean replacedWebDocument,
            boolean fromWebNavigation) {
        WebViewer.PdfHost host = pdfHost_;
        if ((host == null) || host_.cleanedUp().get()) {
            return;
        }
        if (fromWebNavigation) {
            pdfProbeInFlight_ = true;
        }
        host.onPdfLoading(dataUri, "document.pdf");
        host_.notifyNavigationState();
        int maxBytes = WebPdfLoader.configuredMaxPdfBytes();
        try {
            Future<?> future = pdfFetchExecutor_.submit(() -> {
                WebPdfLoader.FetchResult result = WebPdfLoader.parseDataUriPdf(dataUri, maxBytes);
                host_.runOnFx(() -> handlePdfFetchResult(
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
        WebViewer.PdfHost host = pdfHost_;
        if ((host == null) || host_.cleanedUp().get()) {
            return;
        }
        if (fromWebNavigation) {
            pdfProbeInFlight_ = true;
        }
        String fileName = (localPath.getFileName() != null) ? localPath.getFileName().toString() : "document.pdf";
        host.onPdfLoading(sourceUrl, fileName);
        host_.notifyNavigationState();
        int maxBytes = WebPdfLoader.configuredMaxPdfBytes();
        try {
            Future<?> future = pdfFetchExecutor_.submit(() -> {
                WebPdfLoader.FetchResult result = WebPdfLoader.readLocalPdf(localPath, sourceUrl, maxBytes);
                host_.runOnFx(() -> handlePdfFetchResult(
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
        WebViewer.PdfHost host = pdfHost_;
        if ((host == null) || host_.cleanedUp().get()) {
            return;
        }
        if (fromWebNavigation) {
            pdfProbeInFlight_ = true;
        }
        if (alwaysShowPdfErrorOnNonPdf || replacedWebDocument || WebPdfLoader.hasPdfUrlExtension(url)) {
            host.onPdfLoading(url, WebPdfLoader.extractSuggestedFileName(null, url));
        }
        host_.notifyNavigationState();
        WebEngine engine = host_.webEngine();
        String userAgent = (engine != null) ? engine.getUserAgent() : null;
        int maxBytes = WebPdfLoader.configuredMaxPdfBytes();
        BooleanSupplier cancelled = () -> isPdfTaskCancelled(navGen, pdfGen, fromWebNavigation);
        boolean untrustedOrigin = (referer != null)
                ? !host_.isLocationTrusted(referer)
                : !host_.isLocationTrusted(url);
        WebViewer.DownloadHost dlHost = downloadHost_;
        if ((dlHost != null) && !alwaysShowPdfErrorOnNonPdf) {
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
                        untrustedOrigin,
                        cancelled);
                host_.runOnFx(() -> handlePdfFetchResult(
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
        if (host_.cleanedUp().get() || (pdfGen != pdfRequestGeneration_.get())) {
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
        WebViewer.PdfHost host = pdfHost_;
        if (host == null) {
            host_.notifyNavigationState();
            return;
        }
        if (result == null) {
            host.onPdfNavigationStarted();
            host_.notifyNavigationState();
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
                Stage stage = host_.stage();
                if (popupAutoCloseOnFirstDownload_ && !hasCommittedDocument_ && (stage != null) && stage.isShowing()) {
                    stage.close();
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
                    host_.finishLoadFailed(url, effectiveEx);
                } else {
                    host.onPdfNavigationStarted();
                }
            }
        }
        host_.notifyNavigationState();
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
        WebViewer.PdfHost host = pdfHost_;
        if (host == null) {
            host_.notifyNavigationState();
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
                    host_.finishLoadFailed(url, effectiveEx);
                } else {
                    host.onPdfNavigationStarted();
                }
            }
        }
        host_.notifyNavigationState();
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

    static String nonEmptyLocation(String primary, String fallback) {
        return ((primary != null) && !primary.isEmpty()) ? primary : fallback;
    }
}
