package ken.mizoguch.webviewer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;

/**
 * Coordinates WebView HTTP, {@code data:}, and {@code blob:} file downloads, save destination prompts,
 * auto-save directory handling, and progress reporting in {@link WebDownloadBar}.
 */
final class WebDownloadManager implements WebViewer.DownloadHost {

    private static final int MAX_ACTIVE_BLOB_SESSIONS = 4;
    private static final int PROGRESS_STEP_BYTES = 64 * 1024;
    private static final long BLOB_IDLE_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(60L);

    private record DestinationReservation(Path target, boolean reservedPlaceholder) {
    }

    private static final class ActiveTransfer {
        final long id;
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        final AtomicReference<Runnable> disconnectHook = new AtomicReference<>();
        volatile CompletableFuture<DestinationReservation> destFuture;
        volatile String fileName;
        volatile long bytesRead;
        volatile long totalBytes = -1L;

        ActiveTransfer(long id, String fileName) {
            this.id = id;
            this.fileName = (fileName != null) ? fileName : "";
        }

        void cancel() {
            cancelFlag.set(true);
            CompletableFuture<DestinationReservation> future = destFuture;
            if (future != null) {
                future.cancel(false);
            }
            Runnable hook = disconnectHook.getAndSet(null);
            if (hook != null) {
                Thread t = new Thread(hook, "decotofu-download-cancel");
                t.setDaemon(true);
                t.start();
            }
        }
    }

    private static final class BlobSession {
        final String token;
        final Object owner;
        final long transferId;
        final String suggestedFileName;
        final String mimeType;
        final boolean inlinePdf;
        final WebViewer.PdfHost pdfHost;
        final int maxBytes;
        final long declaredSize;
        final CompletableFuture<DestinationReservation> destFuture;
        final boolean reservedPlaceholder;
        final Path partFile;
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final AtomicBoolean closed = new AtomicBoolean(false);
        final AtomicLong bytesWritten = new AtomicLong(0L);
        volatile long lastActivityNanos = System.nanoTime();
        long lastNotifiedBytes;
        OutputStream fileOut;
        ByteArrayOutputStream memoryOut;

        BlobSession(
                String token,
                Object owner,
                long transferId,
                String suggestedFileName,
                String mimeType,
                boolean inlinePdf,
                WebViewer.PdfHost pdfHost,
                int maxBytes,
                long declaredSize,
                CompletableFuture<DestinationReservation> destFuture,
                boolean reservedPlaceholder,
                Path partFile,
                OutputStream fileOut,
                ByteArrayOutputStream memoryOut) {
            this.token = token;
            this.owner = owner;
            this.transferId = transferId;
            this.suggestedFileName = suggestedFileName;
            this.mimeType = mimeType;
            this.inlinePdf = inlinePdf;
            this.pdfHost = pdfHost;
            this.maxBytes = maxBytes;
            this.declaredSize = declaredSize;
            this.destFuture = destFuture;
            this.reservedPlaceholder = reservedPlaceholder;
            this.partFile = partFile;
            this.fileOut = fileOut;
            this.memoryOut = memoryOut;
        }

        synchronized boolean append(byte[] chunk) throws IOException {
            lastActivityNanos = System.nanoTime();
            if (cancelled.get() || closed.get()) {
                return false;
            }
            if ((destFuture != null) && isFutureNullOrCancelled(destFuture)) {
                return false;
            }
            long cur = bytesWritten.get();
            if ((maxBytes - cur) < chunk.length) {
                throw new IOException(I18n.get(inlinePdf ? "web.pdf.loadFailed.tooLarge" : "web.download.tooLarge"));
            }
            if (inlinePdf) {
                memoryOut.write(chunk);
            } else {
                fileOut.write(chunk);
            }
            bytesWritten.addAndGet(chunk.length);
            return true;
        }

        synchronized byte[] closeMemoryAndClear() {
            closed.set(true);
            byte[] data = (memoryOut != null) ? memoryOut.toByteArray() : new byte[0];
            memoryOut = null;
            return data;
        }

        synchronized void closeFileQuietly() {
            closed.set(true);
            if (fileOut != null) {
                try {
                    fileOut.close();
                } catch (IOException ignored) {
                }
                fileOut = null;
            }
        }

        void cancelAndDeleteTemp() {
            cancelled.set(true);
            DestinationReservation res = getCompletedReservationQuietly(destFuture);
            if (destFuture != null) {
                destFuture.cancel(false);
            }
            closeFileQuietly();
            synchronized (this) {
                memoryOut = null;
            }
            deleteQuietly(partFile);
            if ((res != null) && res.reservedPlaceholder()) {
                deleteQuietly(res.target());
            } else if (reservedPlaceholder && (res == null) && (destFuture != null) && destFuture.isDone()) {
                deleteReservedFromDoneFuture(destFuture);
            }
        }
    }

    private final Supplier<Stage> stageSupplier_;
    private final WebDownloadBar downloadBar_;
    private final ExecutorService downloadExecutor_;
    private final AtomicBoolean disposed_ = new AtomicBoolean(false);
    private final AtomicBoolean saveDialogOpen_ = new AtomicBoolean(false);
    private final AtomicLong nextTransferId_ = new AtomicLong(1L);
    private final Object downloadDirLock_ = new Object();
    private final Object settingsLock_ = new Object();
    private final ConcurrentHashMap<Long, ActiveTransfer> activeTransfers_ = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, BlobSession> blobSessions_ = new ConcurrentHashMap<>();

    private volatile WebDownloadSupport.DownloadMode mode_ = WebDownloadSupport.DownloadMode.ASK;
    private volatile String configuredDownloadDir_ = "";

    WebDownloadManager(Supplier<Stage> stageSupplier, WebDownloadBar downloadBar) {
        stageSupplier_ = stageSupplier;
        downloadBar_ = downloadBar;
        downloadExecutor_ = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "decotofu-downloader");
            t.setDaemon(true);
            return t;
        });
    }

    void setSettings(WebDownloadSupport.DownloadMode mode, String downloadDir) {
        synchronized (settingsLock_) {
            mode_ = (mode != null) ? mode : WebDownloadSupport.DownloadMode.ASK;
            configuredDownloadDir_ = WebDownloadSupport.normalizeConfiguredDir(downloadDir);
        }
    }

    WebDownloadSupport.DownloadMode getMode() {
        return mode_;
    }

    String getConfiguredDownloadDir() {
        return configuredDownloadDir_;
    }

    void setTheme(LadderTheme theme) {
        if (downloadBar_ != null) {
            downloadBar_.setTheme(theme);
        }
    }

    @Override
    public void probeOrDownloadNavigation(
            String url,
            String referer,
            String userAgent,
            int maxPdfBytes,
            boolean untrustedOrigin,
            BooleanSupplier externalCancelled,
            Consumer<WebDownloadSupport.ProbeResult> onComplete) {
        if (disposed_.get()) {
            return;
        }
        String initialName = WebDownloadSupport.sanitizeFileName(WebPdfLoader.extractFileNameFromUrl(url), null);
        ActiveTransfer transfer = new ActiveTransfer(nextTransferId_.incrementAndGet(), initialName);
        AtomicBoolean downloadStarted = new AtomicBoolean(false);
        BooleanSupplier combinedCancelled = () -> disposed_.get()
                || transfer.cancelFlag.get()
                || (!downloadStarted.get() && (externalCancelled != null) && externalCancelled.getAsBoolean());

        try {
            downloadExecutor_.submit(() -> {
                AtomicReference<DestinationReservation> reservationRef = new AtomicReference<>();
                WebDownloadSupport.ProbeResult result = WebDownloadSupport.probeOrDownloadHttp(
                        url,
                        referer,
                        userAgent,
                        false,
                        null,
                        maxPdfBytes,
                        untrustedOrigin,
                        WebDownloadSupport.configuredMaxDownloadBytes(),
                        transfer.disconnectHook::set,
                        meta -> {
                            downloadStarted.set(true);
                            transfer.fileName = meta.suggestedFileName();
                            transfer.totalBytes = meta.contentLength();
                            activeTransfers_.put(transfer.id, transfer);
                            CompletableFuture<DestinationReservation> destFuture = requestDestinationAsync(
                                    meta.suggestedFileName(), meta.mimeType(), untrustedOrigin);
                            transfer.destFuture = destFuture;
                            runOnFx(() -> showDownloadStarted(transfer));
                            return destFuture.thenApply(res -> {
                                reservationRef.set(res);
                                return (res != null) ? res.target() : null;
                            });
                        },
                        (bytesRead, totalBytes) -> {
                            transfer.bytesRead = bytesRead;
                            transfer.totalBytes = totalBytes;
                            runOnFx(() -> {
                                if (!transfer.cancelFlag.get() && !disposed_.get() && (downloadBar_ != null)) {
                                    downloadBar_.updateProgress(transfer.id, transfer.fileName, bytesRead, totalBytes);
                                }
                            });
                        },
                        combinedCancelled);

                activeTransfers_.remove(transfer.id);
                cleanupUnusedPlaceholder(reservationRef.get(), result);

                runOnFx(() -> {
                    if (disposed_.get()) {
                        return;
                    }
                    if (downloadStarted.get() || (result.kind() == WebDownloadSupport.ProbeKind.DOWNLOAD)) {
                        handleDownloadCompletionUi(transfer.id, transfer.fileName, result);
                    }
                    if (onComplete != null) {
                        onComplete.accept(result);
                    }
                });
            });
        } catch (RejectedExecutionException ignored) {
            activeTransfers_.remove(transfer.id);
        }
    }

    @Override
    public void downloadUrl(
            String url,
            String referer,
            String userAgent,
            String suggestedFileName,
            boolean untrustedOrigin) {
        if (disposed_.get() || !WebPdfLoader.isHttpOrHttpsUrl(url)) {
            return;
        }
        String initialName = WebDownloadSupport.sanitizeFileName(
                ((suggestedFileName != null) && !suggestedFileName.isBlank())
                        ? suggestedFileName
                        : WebPdfLoader.extractFileNameFromUrl(url),
                null);
        ActiveTransfer transfer = new ActiveTransfer(nextTransferId_.incrementAndGet(), initialName);
        activeTransfers_.put(transfer.id, transfer);
        runOnFx(() -> showDownloadStarted(transfer));

        try {
            downloadExecutor_.submit(() -> {
                AtomicReference<DestinationReservation> reservationRef = new AtomicReference<>();
                WebDownloadSupport.ProbeResult result = WebDownloadSupport.probeOrDownloadHttp(
                        url,
                        referer,
                        userAgent,
                        true,
                        suggestedFileName,
                        WebPdfLoader.configuredMaxPdfBytes(),
                        untrustedOrigin,
                        WebDownloadSupport.configuredMaxDownloadBytes(),
                        transfer.disconnectHook::set,
                        meta -> {
                            transfer.fileName = meta.suggestedFileName();
                            transfer.totalBytes = meta.contentLength();
                            CompletableFuture<DestinationReservation> destFuture = requestDestinationAsync(
                                    meta.suggestedFileName(), meta.mimeType(), untrustedOrigin);
                            transfer.destFuture = destFuture;
                            runOnFx(() -> {
                                if (!transfer.cancelFlag.get() && !disposed_.get() && (downloadBar_ != null)) {
                                    downloadBar_.updateProgress(transfer.id, transfer.fileName, 0L, transfer.totalBytes);
                                }
                            });
                            return destFuture.thenApply(res -> {
                                reservationRef.set(res);
                                return (res != null) ? res.target() : null;
                            });
                        },
                        (bytesRead, totalBytes) -> {
                            transfer.bytesRead = bytesRead;
                            transfer.totalBytes = totalBytes;
                            runOnFx(() -> {
                                if (!transfer.cancelFlag.get() && !disposed_.get() && (downloadBar_ != null)) {
                                    downloadBar_.updateProgress(transfer.id, transfer.fileName, bytesRead, totalBytes);
                                }
                            });
                        },
                        () -> disposed_.get() || transfer.cancelFlag.get());

                activeTransfers_.remove(transfer.id);
                cleanupUnusedPlaceholder(reservationRef.get(), result);

                runOnFx(() -> {
                    if (!disposed_.get()) {
                        handleDownloadCompletionUi(transfer.id, transfer.fileName, result);
                    }
                });
            });
        } catch (RejectedExecutionException ignored) {
            activeTransfers_.remove(transfer.id);
        }
    }

    @Override
    public void downloadData(
            String dataUri,
            String suggestedFileName,
            boolean forceDownload,
            boolean untrustedOrigin,
            WebViewer.PdfHost pdfHost) {
        if (disposed_.get() || (dataUri == null) || dataUri.isBlank()) {
            return;
        }
        String initialName = WebDownloadSupport.sanitizeFileName(suggestedFileName, null);
        ActiveTransfer transfer = new ActiveTransfer(nextTransferId_.incrementAndGet(), initialName);

        try {
            downloadExecutor_.submit(() -> {
                WebDownloadSupport.DataPayload payload;
                try {
                    payload = WebDownloadSupport.parseDataUri(
                            dataUri, suggestedFileName, WebDownloadSupport.DEFAULT_MAX_DATA_BYTES);
                } catch (IOException | RuntimeException ex) {
                    String msg = WebViewer.summarizeThrowable(ex);
                    Console.write(WebDownloadManager.class.getName(),
                            I18n.get("log.web.downloadFailed", initialName, msg), true);
                    runOnFx(() -> {
                        if (!disposed_.get() && (downloadBar_ != null)) {
                            downloadBar_.showFailed(transfer.id, initialName, msg);
                        }
                    });
                    return;
                }

                if (!forceDownload && WebPdfLoader.isPdfMimeType(payload.mimeType()) && (pdfHost != null)) {
                    int maxPdf = WebPdfLoader.configuredMaxPdfBytes();
                    if (payload.bytes().length > maxPdf) {
                        runOnFx(() -> {
                            if (!disposed_.get()) {
                                pdfHost.onPdfLoadFailed(dataUri, I18n.get("web.pdf.loadFailed.tooLarge"));
                            }
                        });
                        return;
                    }
                    if (!WebPdfLoader.containsPdfMagic(payload.bytes(), payload.bytes().length)) {
                        runOnFx(() -> {
                            if (!disposed_.get()) {
                                pdfHost.onPdfLoadFailed(dataUri, I18n.get("web.pdf.loadFailed.invalid"));
                            }
                        });
                        return;
                    }
                    WebPdfLoader.PdfDocument pdfDoc = new WebPdfLoader.PdfDocument(
                            dataUri, null, payload.suggestedFileName(), 1, payload.bytes());
                    runOnFx(() -> {
                        if (!disposed_.get()) {
                            pdfHost.onPdfLoaded(pdfDoc, false);
                        }
                    });
                    return;
                }

                transfer.fileName = payload.suggestedFileName();
                transfer.totalBytes = payload.bytes().length;
                activeTransfers_.put(transfer.id, transfer);
                runOnFx(() -> showDownloadStarted(transfer));

                CompletableFuture<DestinationReservation> destFuture = requestDestinationAsync(
                        payload.suggestedFileName(), payload.mimeType(), untrustedOrigin);
                transfer.destFuture = destFuture;
                if (isFutureNullOrCancelled(destFuture)) {
                    activeTransfers_.remove(transfer.id);
                    runOnFx(() -> finishOrSwitchBarOnCancel(transfer.id));
                    return;
                }
                DestinationReservation res = null;
                Path partFile = null;
                boolean moved = false;
                try {
                    res = awaitDestination(destFuture, () -> disposed_.get() || transfer.cancelFlag.get());
                    if ((res == null) || (res.target() == null) || transfer.cancelFlag.get() || disposed_.get()) {
                        if ((res != null) && res.reservedPlaceholder()) {
                            deleteQuietly(res.target());
                        }
                        runOnFx(() -> finishOrSwitchBarOnCancel(transfer.id));
                        return;
                    }
                    partFile = createPartFile();
                    Files.write(partFile, payload.bytes());
                    WebDownloadSupport.moveOrCopyReplace(partFile, res.target());
                    moved = true;
                    Path saved = res.target();
                    long len = payload.bytes().length;
                    Console.write(WebDownloadManager.class.getName(),
                            I18n.get("log.web.downloadSaved", saved.toString()), false);
                    runOnFx(() -> {
                        if (!disposed_.get() && (downloadBar_ != null)) {
                            downloadBar_.showCompleted(transfer.id, saved, len);
                        }
                    });
                } catch (IOException | ExecutionException ex) {
                    if ((res != null) && res.reservedPlaceholder()) {
                        deleteQuietly(res.target());
                    }
                    Throwable cause = (ex instanceof ExecutionException ee && (ee.getCause() != null)) ? ee.getCause() : ex;
                    String msg = WebViewer.summarizeThrowable(cause);
                    Console.write(WebDownloadManager.class.getName(),
                            I18n.get("log.web.downloadFailed", payload.suggestedFileName(), msg), true);
                    runOnFx(() -> {
                        if (!disposed_.get() && (downloadBar_ != null)) {
                            downloadBar_.showFailed(transfer.id, payload.suggestedFileName(), msg);
                        }
                    });
                } finally {
                    activeTransfers_.remove(transfer.id);
                    if (!moved) {
                        deleteQuietly(partFile);
                    }
                }
            });
        } catch (RejectedExecutionException ignored) {
            activeTransfers_.remove(transfer.id);
        }
    }

    @Override
    public String beginBlobDownload(
            Object owner,
            String suggestedFileName,
            String mimeType,
            double declaredSize,
            boolean forceDownload,
            boolean untrustedOrigin,
            WebViewer.PdfHost pdfHost) {
        if (disposed_.get()) {
            return null;
        }
        pruneStaleBlobSessions();
        if (blobSessions_.size() >= MAX_ACTIVE_BLOB_SESSIONS) {
            Console.write(WebDownloadManager.class.getName(),
                    I18n.get("log.web.downloadFailed",
                            WebDownloadSupport.sanitizeFileName(suggestedFileName, mimeType),
                            I18n.get("web.download.tooManyActive")),
                    true);
            return null;
        }
        String safeMime = (mimeType != null) ? mimeType.trim().toLowerCase(Locale.ROOT) : "";
        String safeName = WebDownloadSupport.sanitizeFileName(suggestedFileName, safeMime);
        long sizeLong = (Double.isFinite(declaredSize) && (declaredSize >= 0.0)) ? (long) declaredSize : -1L;
        if (sizeLong > WebDownloadSupport.DEFAULT_MAX_BLOB_BYTES) {
            if (downloadBar_ != null) {
                downloadBar_.showFailed(nextTransferId_.incrementAndGet(), safeName, I18n.get("web.download.tooLarge"));
            }
            return null;
        }

        int maxPdfBytes = WebPdfLoader.configuredMaxPdfBytes();
        boolean inlinePdf = !forceDownload
                && WebPdfLoader.isPdfMimeType(safeMime)
                && (pdfHost != null)
                && ((sizeLong < 0L) || (sizeLong <= maxPdfBytes));

        String token = UUID.randomUUID().toString();
        long transferId = nextTransferId_.incrementAndGet();
        if (inlinePdf) {
            if (pdfHost != null) {
                pdfHost.onPdfLoading("blob:pdf/" + safeName, safeName);
            }
            BlobSession session = new BlobSession(
                    token, owner, transferId, safeName, safeMime, true, pdfHost, maxPdfBytes, sizeLong,
                    null, false, null, null, new ByteArrayOutputStream(8192));
            blobSessions_.put(token, session);
            return token;
        }

        CompletableFuture<DestinationReservation> destFuture = requestDestinationAsync(safeName, safeMime, untrustedOrigin);
        if (isFutureNullOrCancelled(destFuture)) {
            DestinationReservation completed = getCompletedReservationQuietly(destFuture);
            if ((completed != null) && completed.reservedPlaceholder()) {
                deleteQuietly(completed.target());
            }
            return null;
        }
        if (disposed_.get()) {
            DestinationReservation completed = getCompletedReservationQuietly(destFuture);
            if ((completed != null) && completed.reservedPlaceholder()) {
                deleteQuietly(completed.target());
            }
            destFuture.cancel(false);
            return null;
        }
        DestinationReservation initialRes = getCompletedReservationQuietly(destFuture);
        boolean reserved = (initialRes != null) && initialRes.reservedPlaceholder();
        Path partFile = null;
        try {
            partFile = createPartFile();
            OutputStream fileOut = Files.newOutputStream(partFile);
            BlobSession session = new BlobSession(
                    token, owner, transferId, safeName, safeMime, false, null, WebDownloadSupport.DEFAULT_MAX_BLOB_BYTES,
                    sizeLong, destFuture, reserved, partFile, fileOut, null);
            ActiveTransfer transfer = new ActiveTransfer(transferId, safeName);
            transfer.totalBytes = sizeLong;
            transfer.destFuture = destFuture;
            transfer.disconnectHook.set(() -> {
                BlobSession removed = blobSessions_.remove(token);
                if (removed != null) {
                    removed.cancelAndDeleteTemp();
                } else {
                    session.cancelAndDeleteTemp();
                }
            });
            blobSessions_.put(token, session);
            activeTransfers_.put(transferId, transfer);
            if (disposed_.get()) {
                blobSessions_.remove(token);
                activeTransfers_.remove(transferId);
                session.cancelAndDeleteTemp();
                return null;
            }
            showDownloadStarted(transfer);
            return token;
        } catch (IOException ex) {
            deleteQuietly(partFile);
            if (reserved && (initialRes != null)) {
                deleteQuietly(initialRes.target());
            }
            destFuture.cancel(false);
            String msg = WebViewer.summarizeThrowable(ex);
            Console.write(WebDownloadManager.class.getName(),
                    I18n.get("log.web.downloadFailed", safeName, msg), true);
            if (downloadBar_ != null) {
                downloadBar_.showFailed(transferId, safeName, msg);
            }
            return null;
        }
    }

    @Override
    public boolean appendBlobChunk(String token, String base64Chunk) {
        if (disposed_.get() || (token == null)) {
            return false;
        }
        BlobSession session = blobSessions_.get(token);
        if (session == null) {
            return false;
        }
        if (session.cancelled.get() || session.closed.get()) {
            cleanupBlobSession(token, true);
            return false;
        }
        if ((session.destFuture != null) && isFutureNullOrCancelled(session.destFuture)) {
            cleanupBlobSession(token, true);
            activeTransfers_.remove(session.transferId);
            runOnFx(() -> finishOrSwitchBarOnCancel(session.transferId));
            return false;
        }
        if ((base64Chunk == null) || base64Chunk.isEmpty()) {
            session.lastActivityNanos = System.nanoTime();
            return true;
        }
        byte[] chunk;
        try {
            chunk = Base64.getDecoder().decode(base64Chunk);
        } catch (IllegalArgumentException ex) {
            failBlobDownload(token, ex.getMessage());
            return false;
        }
        try {
            if (!session.append(chunk)) {
                cleanupBlobSession(token, true);
                return false;
            }
        } catch (IOException ex) {
            failBlobDownload(token, WebViewer.summarizeThrowable(ex));
            return false;
        }
        long written = session.bytesWritten.get();
        ActiveTransfer active = activeTransfers_.get(session.transferId);
        if (active != null) {
            active.bytesRead = written;
        }
        if (!session.inlinePdf && ((written - session.lastNotifiedBytes) >= PROGRESS_STEP_BYTES)) {
            session.lastNotifiedBytes = written;
            runOnFx(() -> {
                if (!disposed_.get() && !session.cancelled.get() && (downloadBar_ != null)) {
                    downloadBar_.updateProgress(session.transferId, session.suggestedFileName,
                            written, session.declaredSize);
                }
            });
        }
        return true;
    }

    @Override
    public void finishBlobDownload(String token) {
        if (token == null) {
            return;
        }
        BlobSession session = blobSessions_.remove(token);
        if (session == null) {
            return;
        }
        if (disposed_.get() || session.cancelled.get()) {
            activeTransfers_.remove(session.transferId);
            session.cancelAndDeleteTemp();
            runOnFx(() -> finishOrSwitchBarOnCancel(session.transferId));
            return;
        }
        if (session.inlinePdf) {
            byte[] bytes = session.closeMemoryAndClear();
            String sourceUrl = "blob:pdf/" + session.suggestedFileName;
            if (!WebPdfLoader.containsPdfMagic(bytes, bytes.length)) {
                runOnFx(() -> {
                    if (!disposed_.get() && (session.pdfHost != null)) {
                        session.pdfHost.onPdfLoadFailed(sourceUrl, I18n.get("web.pdf.loadFailed.invalid"));
                    }
                });
                return;
            }
            WebPdfLoader.PdfDocument pdfDoc = new WebPdfLoader.PdfDocument(
                    sourceUrl, null, session.suggestedFileName, 1, bytes);
            runOnFx(() -> {
                if (!disposed_.get() && (session.pdfHost != null)) {
                    session.pdfHost.onPdfLoaded(pdfDoc, false);
                }
            });
            return;
        }

        session.closeFileQuietly();
        long totalBytes = session.bytesWritten.get();
        runOnFx(() -> {
            if (!disposed_.get() && !session.cancelled.get() && (downloadBar_ != null)) {
                downloadBar_.updateProgress(session.transferId, session.suggestedFileName, totalBytes,
                        (session.declaredSize > 0L) ? session.declaredSize : totalBytes);
            }
        });

        try {
            downloadExecutor_.submit(() -> {
                DestinationReservation res = null;
                boolean moved = false;
                try {
                    res = awaitDestination(session.destFuture, () -> disposed_.get() || session.cancelled.get());
                    if ((res == null) || (res.target() == null) || disposed_.get() || session.cancelled.get()) {
                        if ((res != null) && res.reservedPlaceholder()) {
                            deleteQuietly(res.target());
                        }
                        runOnFx(() -> finishOrSwitchBarOnCancel(session.transferId));
                        return;
                    }
                    WebDownloadSupport.moveOrCopyReplace(session.partFile, res.target());
                    moved = true;
                    Path savedTarget = res.target();
                    Console.write(WebDownloadManager.class.getName(),
                            I18n.get("log.web.downloadSaved", savedTarget.toString()), false);
                    runOnFx(() -> {
                        if (!disposed_.get() && (downloadBar_ != null)) {
                            downloadBar_.showCompleted(session.transferId, savedTarget, totalBytes);
                        }
                    });
                } catch (IOException | ExecutionException ex) {
                    if ((res != null) && res.reservedPlaceholder()) {
                        deleteQuietly(res.target());
                    }
                    Throwable cause = (ex instanceof ExecutionException ee && (ee.getCause() != null)) ? ee.getCause() : ex;
                    String msg = WebViewer.summarizeThrowable(cause);
                    Console.write(WebDownloadManager.class.getName(),
                            I18n.get("log.web.downloadFailed", session.suggestedFileName, msg), true);
                    runOnFx(() -> {
                        if (!disposed_.get() && (downloadBar_ != null)) {
                            downloadBar_.showFailed(session.transferId, session.suggestedFileName, msg);
                        }
                    });
                } finally {
                    activeTransfers_.remove(session.transferId);
                    if (!moved) {
                        deleteQuietly(session.partFile);
                    }
                }
            });
        } catch (RejectedExecutionException ignored) {
            activeTransfers_.remove(session.transferId);
            session.cancelAndDeleteTemp();
        }
    }

    @Override
    public void failBlobDownload(String token, String detail) {
        if (token == null) {
            return;
        }
        BlobSession session = blobSessions_.remove(token);
        if (session == null) {
            return;
        }
        activeTransfers_.remove(session.transferId);
        boolean wasCancelled = session.cancelled.get();
        session.cancelAndDeleteTemp();
        if (wasCancelled || disposed_.get()) {
            runOnFx(() -> finishOrSwitchBarOnCancel(session.transferId));
            return;
        }
        String safeDetail = (detail != null) ? detail.trim() : "";
        if (session.inlinePdf) {
            String sourceUrl = "blob:pdf/" + session.suggestedFileName;
            runOnFx(() -> {
                if (!disposed_.get() && (session.pdfHost != null)) {
                    session.pdfHost.onPdfLoadFailed(sourceUrl, safeDetail);
                }
            });
            return;
        }
        Console.write(WebDownloadManager.class.getName(),
                I18n.get("log.web.downloadFailed", session.suggestedFileName, safeDetail), true);
        runOnFx(() -> {
            if (!disposed_.get() && (downloadBar_ != null)) {
                downloadBar_.showFailed(session.transferId, session.suggestedFileName, safeDetail);
            }
        });
    }

    @Override
    public void cancelForOwner(Object owner) {
        if (owner == null) {
            return;
        }
        Iterator<Map.Entry<String, BlobSession>> it = blobSessions_.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, BlobSession> entry = it.next();
            BlobSession session = entry.getValue();
            if ((session != null) && (session.owner == owner)) {
                if (blobSessions_.remove(entry.getKey(), session)) {
                    activeTransfers_.remove(session.transferId);
                    session.cancelAndDeleteTemp();
                    runOnFx(() -> finishOrSwitchBarOnCancel(session.transferId));
                }
            }
        }
    }

    void dispose() {
        if (!disposed_.compareAndSet(false, true)) {
            return;
        }
        List<ActiveTransfer> active = new ArrayList<>(activeTransfers_.values());
        activeTransfers_.clear();
        for (ActiveTransfer transfer : active) {
            transfer.cancel();
        }
        List<BlobSession> remaining = new ArrayList<>(blobSessions_.values());
        blobSessions_.clear();
        for (BlobSession session : remaining) {
            session.cancelAndDeleteTemp();
        }
        downloadExecutor_.shutdownNow();
    }

    private void pruneStaleBlobSessions() {
        long now = System.nanoTime();
        Iterator<Map.Entry<String, BlobSession>> it = blobSessions_.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, BlobSession> entry = it.next();
            BlobSession session = entry.getValue();
            if ((session != null) && ((now - session.lastActivityNanos) > BLOB_IDLE_TIMEOUT_NANOS)) {
                if (blobSessions_.remove(entry.getKey(), session)) {
                    activeTransfers_.remove(session.transferId);
                    session.cancelAndDeleteTemp();
                    runOnFx(() -> finishOrSwitchBarOnCancel(session.transferId));
                }
            }
        }
    }

    private CompletableFuture<DestinationReservation> requestDestinationAsync(
            String suggestedFileName, String mimeType, boolean forceAsk) {
        String safeName = WebDownloadSupport.sanitizeFileName(suggestedFileName, mimeType);
        WebDownloadSupport.DownloadMode mode;
        String configuredDir;
        synchronized (settingsLock_) {
            mode = mode_;
            configuredDir = configuredDownloadDir_;
        }
        if (!forceAsk && (mode == WebDownloadSupport.DownloadMode.AUTO)) {
            synchronized (downloadDirLock_) {
                Path dir = WebDownloadSupport.resolveDownloadDirectory(configuredDir);
                try {
                    Files.createDirectories(dir);
                    Path reserved = reserveUniqueTarget(dir, safeName);
                    return CompletableFuture.completedFuture(new DestinationReservation(reserved, true));
                } catch (IOException ex) {
                    CompletableFuture<DestinationReservation> failed = new CompletableFuture<>();
                    failed.completeExceptionally(ex);
                    return failed;
                }
            }
        }

        if (!saveDialogOpen_.compareAndSet(false, true)) {
            return CompletableFuture.completedFuture(null);
        }
        CompletableFuture<DestinationReservation> future = new CompletableFuture<>();
        runOnFx(() -> {
            try {
                if (disposed_.get()) {
                    future.complete(null);
                    return;
                }
                FileChooser chooser = new FileChooser();
                chooser.setTitle(I18n.get("web.download.saveTitle"));
                chooser.setInitialFileName(safeName);
                Path initialDir = WebDownloadSupport.resolveDownloadDirectory(configuredDir);
                if (Files.isDirectory(initialDir)) {
                    chooser.setInitialDirectory(initialDir.toFile());
                }
                addExtensionFilters(chooser, safeName);
                Stage owner = (stageSupplier_ != null) ? stageSupplier_.get() : null;
                java.io.File chosen = chooser.showSaveDialog(owner);
                future.complete((chosen != null) ? new DestinationReservation(chosen.toPath(), false) : null);
            } catch (RuntimeException ex) {
                future.completeExceptionally(ex);
            } finally {
                saveDialogOpen_.set(false);
            }
        });
        return future;
    }

    private static Path reserveUniqueTarget(Path directory, String sanitizedFileName) throws IOException {
        String safeName = WebDownloadSupport.sanitizeFileName(sanitizedFileName, null);
        Path candidate = directory.resolve(safeName);
        try {
            return Files.createFile(candidate);
        } catch (FileAlreadyExistsException ignored) {
        }
        int dot = safeName.lastIndexOf('.');
        String stem = (dot > 0) ? safeName.substring(0, dot) : safeName;
        String ext = (dot > 0) ? safeName.substring(dot) : "";
        for (int i = 1; i <= 9999; i++) {
            Path numbered = directory.resolve(stem + " (" + i + ")" + ext);
            try {
                return Files.createFile(numbered);
            } catch (FileAlreadyExistsException ignored) {
            }
        }
        return Files.createFile(directory.resolve(stem + "-" + System.currentTimeMillis() + ext));
    }

    private static void cleanupUnusedPlaceholder(
            DestinationReservation res, WebDownloadSupport.ProbeResult result) {
        if ((res != null) && res.reservedPlaceholder()
                && ((result == null) || (result.kind() != WebDownloadSupport.ProbeKind.DOWNLOAD))) {
            deleteQuietly(res.target());
        }
    }

    private void handleDownloadCompletionUi(long transferId, String fallbackName, WebDownloadSupport.ProbeResult result) {
        if (result == null) {
            return;
        }
        switch (result.kind()) {
            case DOWNLOAD -> {
                if (result.savedFile() != null) {
                    Console.write(WebDownloadManager.class.getName(),
                            I18n.get("log.web.downloadSaved", result.savedFile().toString()), false);
                    if (downloadBar_ != null) {
                        downloadBar_.showCompleted(transferId, result.savedFile(), result.totalBytes());
                    }
                }
            }
            case CANCELLED -> finishOrSwitchBarOnCancel(transferId);
            case ERROR -> {
                String name = ((result.suggestedFileName() != null) && !result.suggestedFileName().isBlank())
                        ? result.suggestedFileName()
                        : fallbackName;
                String detail = (result.errorDetail() != null) ? result.errorDetail() : "";
                Console.write(WebDownloadManager.class.getName(),
                        I18n.get("log.web.downloadFailed", name, detail), true);
                if (downloadBar_ != null) {
                    downloadBar_.showFailed(transferId, name, detail);
                }
            }
            case INLINE_PDF, NOT_HANDLED, TOO_LARGE -> {
                // Handled by PdfHost / WebViewer
            }
        }
    }

    private void showDownloadStarted(ActiveTransfer transfer) {
        if ((downloadBar_ == null) || disposed_.get()) {
            return;
        }
        downloadBar_.showInProgress(transfer.id, transfer.fileName, transfer.bytesRead, transfer.totalBytes, () -> {
            transfer.cancel();
            activeTransfers_.remove(transfer.id);
            finishOrSwitchBarOnCancel(transfer.id);
        });
    }

    private void finishOrSwitchBarOnCancel(long cancelledId) {
        if ((downloadBar_ == null) || disposed_.get()) {
            return;
        }
        for (ActiveTransfer next : activeTransfers_.values()) {
            if (!next.cancelFlag.get()) {
                showDownloadStarted(next);
                return;
            }
        }
        downloadBar_.hideBar(cancelledId);
    }

    private void cleanupBlobSession(String token, boolean cancel) {
        BlobSession removed = blobSessions_.remove(token);
        if ((removed != null) && cancel) {
            activeTransfers_.remove(removed.transferId);
            removed.cancelAndDeleteTemp();
        }
    }

    private static void addExtensionFilters(FileChooser chooser, String fileName) {
        int dot = fileName.lastIndexOf('.');
        if ((dot > 0) && (dot < fileName.length() - 1)) {
            String ext = fileName.substring(dot + 1);
            if (!ext.isEmpty() && (ext.length() <= 10)) {
                chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                        ext.toUpperCase(Locale.ROOT) + " (*." + ext + ")", "*." + ext));
            }
        }
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("All Files (*.*)", "*.*"));
    }

    private static Path createPartFile() throws IOException {
        return Files.createTempFile(WebDownloadSupport.getOrCreateTempDir(), "dl-", ".part");
    }

    private static DestinationReservation awaitDestination(
            CompletableFuture<DestinationReservation> destFuture, BooleanSupplier cancelled)
            throws ExecutionException {
        while (!WebPdfLoader.isCancelled(cancelled)) {
            if (destFuture.isCancelled()) {
                return null;
            }
            try {
                return destFuture.get(150L, TimeUnit.MILLISECONDS);
            } catch (TimeoutException timeout) {
                // Continue polling while FileChooser is open
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }

    private static DestinationReservation getCompletedReservationQuietly(
            CompletableFuture<DestinationReservation> future) {
        if ((future == null) || !future.isDone() || future.isCancelled()) {
            return null;
        }
        try {
            return future.getNow(null);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void deleteReservedFromDoneFuture(CompletableFuture<DestinationReservation> future) {
        DestinationReservation res = getCompletedReservationQuietly(future);
        if ((res != null) && res.reservedPlaceholder()) {
            deleteQuietly(res.target());
        }
    }

    private static boolean isFutureNullOrCancelled(CompletableFuture<DestinationReservation> future) {
        if (future == null) {
            return true;
        }
        if (future.isCancelled()) {
            return true;
        }
        if (future.isDone()) {
            try {
                DestinationReservation res = future.getNow(null);
                return (res == null) || (res.target() == null);
            } catch (RuntimeException ex) {
                return true;
            }
        }
        return false;
    }

    private static void deleteQuietly(Path file) {
        if (file != null) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
            }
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
}
