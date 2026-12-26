package ken.mizoguch.webviewer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import ken.mizoguch.decotofu.I18n;

/**
 * Pure download detection, filename sanitization, data-URI decoding, and safe HTTP transfer helpers.
 */
final class WebDownloadSupport {

    enum DownloadMode {
        ASK,
        AUTO;

        static DownloadMode parse(String raw) {
            if ((raw != null) && "AUTO".equalsIgnoreCase(raw.trim())) {
                return AUTO;
            }
            return ASK;
        }
    }

    enum ProbeKind {
        INLINE_PDF,
        DOWNLOAD,
        NOT_HANDLED,
        TOO_LARGE,
        CANCELLED,
        ERROR
    }

    record DownloadMeta(
            String finalUrl,
            String suggestedFileName,
            String mimeType,
            long contentLength) {
    }

    record DataPayload(
            String mimeType,
            String suggestedFileName,
            byte[] bytes) {
    }

    record ProbeResult(
            ProbeKind kind,
            WebPdfLoader.PdfDocument pdfDocument,
            Path savedFile,
            String suggestedFileName,
            String mimeType,
            long totalBytes,
            String errorDetail) {
    }

    @FunctionalInterface
    interface DownloadProgressListener {
        void onProgress(long bytesRead, long totalBytes);
    }

    static final String PROPERTY_MAX_DOWNLOAD_BYTES = "decotofu.download.maxBytes";
    static final long DEFAULT_MAX_HTTP_DOWNLOAD_BYTES = 512L * 1024L * 1024L;
    static final long MIN_MAX_HTTP_DOWNLOAD_BYTES = 1024L * 1024L;
    static final long MAX_MAX_HTTP_DOWNLOAD_BYTES = 2L * 1024L * 1024 * 1024L;
    static final int DEFAULT_MAX_BLOB_BYTES = 128 * 1024 * 1024;
    static final int DEFAULT_MAX_DATA_BYTES = 64 * 1024 * 1024;
    static final int STREAM_BUFFER_SIZE = 16_384;

    private static volatile Path sharedTempDir_;
    private static final Object TEMP_DIR_LOCK = new Object();

    private static final int MAGIC_SCAN_LIMIT = 1024;
    private static final int PROGRESS_STEP_BYTES = 64 * 1024;
    private static final int MAX_FILENAME_LENGTH = 150;
    private static final Set<String> WINDOWS_RESERVED_NAMES = Set.of(
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9");
    private static final Set<String> COMMON_DOWNLOAD_EXTENSIONS = Set.of(
            ".zip", ".tar", ".gz", ".tgz", ".7z", ".rar",
            ".csv", ".tsv", ".xlsx", ".xls", ".docx", ".doc", ".pptx", ".ppt",
            ".bin", ".exe", ".msi", ".dmg", ".deb", ".rpm", ".iso", ".jar", ".apk",
            ".json", ".xml", ".txt", ".md",
            ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg",
            ".mp3", ".mp4", ".wav", ".pdf");
    private static final List<String> COMPOUND_EXTENSIONS = List.of(".tar.gz", ".tar.bz2", ".tar.xz");

    private WebDownloadSupport() {
    }

    static Path defaultDownloadDirectory() {
        String home = System.getProperty("user.home");
        if ((home == null) || home.isBlank()) {
            return Path.of(".").toAbsolutePath().normalize();
        }
        return Path.of(home, "Downloads");
    }

    static Path resolveDownloadDirectory(String configuredDir) {
        if ((configuredDir != null) && !configuredDir.isBlank()) {
            try {
                Path custom = Path.of(configuredDir.trim());
                if (!custom.toString().isBlank()) {
                    return custom;
                }
            } catch (InvalidPathException ignored) {
            }
        }
        return defaultDownloadDirectory();
    }

    static String normalizeConfiguredDir(String rawDir) {
        if ((rawDir == null) || rawDir.isBlank()) {
            return "";
        }
        String trimmed = rawDir.trim();
        try {
            Path parsed = Path.of(trimmed);
            return parsed.toString().isBlank() ? "" : trimmed;
        } catch (InvalidPathException ex) {
            return "";
        }
    }

    static long configuredMaxDownloadBytes() {
        String raw = System.getProperty(PROPERTY_MAX_DOWNLOAD_BYTES);
        if ((raw == null) || raw.isBlank()) {
            return DEFAULT_MAX_HTTP_DOWNLOAD_BYTES;
        }
        try {
            long val = Long.parseLong(raw.trim());
            return Math.max(MIN_MAX_HTTP_DOWNLOAD_BYTES, Math.min(MAX_MAX_HTTP_DOWNLOAD_BYTES, val));
        } catch (NumberFormatException ex) {
            return DEFAULT_MAX_HTTP_DOWNLOAD_BYTES;
        }
    }

    static Path getOrCreateTempDir() throws IOException {
        Path existing = sharedTempDir_;
        if ((existing != null) && Files.isDirectory(existing)) {
            return existing;
        }
        synchronized (TEMP_DIR_LOCK) {
            if ((sharedTempDir_ != null) && Files.isDirectory(sharedTempDir_)) {
                return sharedTempDir_;
            }
            Path dir;
            try {
                Set<PosixFilePermission> perms = PosixFilePermissions.fromString("rwx------");
                dir = Files.createTempDirectory("decotofu-downloads-", PosixFilePermissions.asFileAttribute(perms));
            } catch (UnsupportedOperationException ex) {
                dir = Files.createTempDirectory("decotofu-downloads-");
            }
            sharedTempDir_ = dir;
            return dir;
        }
    }

    static boolean isValidConfiguredDir(String rawDir) {
        if ((rawDir == null) || rawDir.isBlank()) {
            return true;
        }
        try {
            Path p = Path.of(rawDir.trim());
            return !Files.exists(p) || Files.isDirectory(p);
        } catch (InvalidPathException ex) {
            return false;
        }
    }

    static boolean isAttachmentDisposition(String contentDisposition) {
        if ((contentDisposition == null) || contentDisposition.isBlank()) {
            return false;
        }
        int semi = contentDisposition.indexOf(';');
        String type = (semi >= 0) ? contentDisposition.substring(0, semi) : contentDisposition;
        return "attachment".equals(type.trim().toLowerCase(Locale.ROOT));
    }

    static boolean isHtmlMimeType(String contentType) {
        String base = normalizeMimeType(contentType);
        return "text/html".equals(base) || "application/xhtml+xml".equals(base);
    }

    static String extensionForMimeType(String contentType) {
        String base = normalizeMimeType(contentType);
        return switch (base) {
            case "application/pdf", "application/x-pdf", "application/acrobat",
                    "applications/vnd.pdf", "text/pdf", "text/x-pdf" -> ".pdf";
            case "application/json", "text/json", "application/ld+json" -> ".json";
            case "text/csv", "application/csv" -> ".csv";
            case "text/tab-separated-values" -> ".tsv";
            case "text/plain" -> ".txt";
            case "text/markdown" -> ".md";
            case "text/html", "application/xhtml+xml" -> ".html";
            case "application/xml", "text/xml" -> ".xml";
            case "application/zip", "application/x-zip-compressed" -> ".zip";
            case "application/gzip", "application/x-gzip" -> ".gz";
            case "application/x-tar" -> ".tar";
            case "application/x-7z-compressed" -> ".7z";
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            case "image/svg+xml" -> ".svg";
            case "audio/mpeg" -> ".mp3";
            case "video/mp4" -> ".mp4";
            case "audio/wav", "audio/x-wav" -> ".wav";
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> ".docx";
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> ".xlsx";
            case "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> ".pptx";
            default -> "";
        };
    }

    static String sanitizeFileName(String rawName, String contentType) {
        String name = (rawName != null) ? rawName.trim() : "";
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (WebPdfLoader.isUnsafeFileNameControlChar(c)) {
                continue;
            }
            if ((c == '<') || (c == '>') || (c == ':')
                    || (c == '"') || (c == '/') || (c == '\\')
                    || (c == '|') || (c == '?') || (c == '*')) {
                sb.append('_');
            } else {
                sb.append(c);
            }
        }
        String cleaned = WebPdfLoader.stripTrailingDotsAndSpaces(sb.toString().trim());
        String mimeExt = extensionForMimeType(contentType);
        if (cleaned.isEmpty() || ".".equals(cleaned) || "..".equals(cleaned)) {
            return "download" + mimeExt;
        }
        int firstDot = cleaned.indexOf('.');
        String baseStem = ((firstDot >= 0) ? cleaned.substring(0, firstDot) : cleaned).trim();
        if (WINDOWS_RESERVED_NAMES.contains(baseStem.toUpperCase(Locale.ROOT))) {
            cleaned = "_" + cleaned;
        }
        int lastDot = cleaned.lastIndexOf('.');
        boolean hasExtension = (lastDot > 0) && (lastDot < cleaned.length() - 1);
        if (!hasExtension && !mimeExt.isEmpty()) {
            cleaned = cleaned + mimeExt;
        }
        if (cleaned.length() > MAX_FILENAME_LENGTH) {
            int extDot = findExtensionSplitIndex(cleaned);
            if ((extDot > 0) && ((cleaned.length() - extDot) <= 20)) {
                String ext = cleaned.substring(extDot);
                int stemLen = Math.max(1, MAX_FILENAME_LENGTH - ext.length());
                String stem = WebPdfLoader.stripTrailingDotsAndSpaces(
                        WebPdfLoader.truncatePreservingSurrogates(cleaned.substring(0, extDot), stemLen));
                cleaned = (stem.isEmpty() ? "download" : stem) + ext;
            } else {
                cleaned = WebPdfLoader.stripTrailingDotsAndSpaces(
                        WebPdfLoader.truncatePreservingSurrogates(cleaned, MAX_FILENAME_LENGTH));
                if (cleaned.isEmpty()) {
                    cleaned = "download" + mimeExt;
                }
            }
        }
        return cleaned;
    }

    static Path resolveUniqueTarget(Path directory, String sanitizedFileName) {
        String safeName = sanitizeFileName(sanitizedFileName, null);
        Path candidate = directory.resolve(safeName);
        if (!Files.exists(candidate)) {
            return candidate;
        }
        int split = findExtensionSplitIndex(safeName);
        String stem = (split > 0) ? safeName.substring(0, split) : safeName;
        String ext = (split > 0) ? safeName.substring(split) : "";
        for (int i = 1; i <= 9999; i++) {
            Path numbered = directory.resolve(stem + " (" + i + ")" + ext);
            if (!Files.exists(numbered)) {
                return numbered;
            }
        }
        return directory.resolve(stem + "-" + System.currentTimeMillis() + ext);
    }

    static boolean isPossibleDownloadOrPdfFailure(String url, Throwable loadEx) {
        if (WebPdfLoader.isPossiblePdfFailure(url, loadEx)) {
            return true;
        }
        String summary = (loadEx != null) ? WebViewer.summarizeThrowable(loadEx) : "";
        String lower = summary.toLowerCase(Locale.ROOT);
        if (lower.contains("ssl handshake")
                || lower.contains("sslhandshake")
                || lower.contains("pkix")
                || lower.contains("unknown host")
                || lower.contains("malformed url")
                || lower.contains("connection refused")
                || lower.contains("connection reset")
                || lower.contains("no route to host")
                || lower.contains("connection timed out")
                || lower.contains("permission denied")
                || lower.contains("too many redirects")
                || lower.contains("file not found")) {
            return false;
        }
        String path = extractPath(url);
        if ((path == null) || path.isEmpty()) {
            return false;
        }
        String lowerPath = path.toLowerCase(Locale.ROOT);
        for (String ext : COMMON_DOWNLOAD_EXTENSIONS) {
            if (lowerPath.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    static boolean isDownloadableResponse(
            int statusCode,
            String contentType,
            String contentDisposition,
            byte[] prefix,
            int prefixLen) {
        if ((statusCode < 200) || (statusCode >= 300) || (statusCode == HttpURLConnection.HTTP_NO_CONTENT)) {
            return false;
        }
        if (isAttachmentDisposition(contentDisposition)) {
            return true;
        }
        return !isHtmlMimeType(contentType) && !WebPdfLoader.looksLikeHtml(prefix, prefixLen);
    }

    static DataPayload parseDataUri(String dataUri, String suggestedFileName, int maxBytes) throws IOException {
        if ((dataUri == null) || !dataUri.trim().toLowerCase(Locale.ROOT).startsWith("data:")) {
            throw new IOException(I18n.get("web.download.invalidDataUri"));
        }
        String trimmed = dataUri.trim();
        int comma = trimmed.indexOf(',');
        if (comma < 0) {
            throw new IOException(I18n.get("web.download.invalidDataUri"));
        }
        String meta = trimmed.substring("data:".length(), comma);
        String[] tokens = meta.split(";");
        String mimeType = "";
        boolean isBase64 = false;
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i].trim();
            if ((i == 0) && token.contains("/")) {
                mimeType = token.toLowerCase(Locale.ROOT);
            } else if ("base64".equalsIgnoreCase(token)) {
                isBase64 = true;
            }
        }
        if (mimeType.isEmpty()) {
            mimeType = "text/plain";
        }
        String payload = trimmed.substring(comma + 1);
        byte[] bytes;
        if (isBase64) {
            String compact = WebPdfLoader.stripWhitespace(payload);
            long estimatedMax = (compact.length() / 4L) * 3L;
            if (estimatedMax > (maxBytes + 3L)) {
                throw new IOException(I18n.get("web.download.tooLarge"));
            }
            try {
                bytes = Base64.getDecoder().decode(compact);
            } catch (IllegalArgumentException ex) {
                throw new IOException(ex.getMessage(), ex);
            }
        } else {
            bytes = WebPdfLoader.decodePercentEncodedBytes(payload, maxBytes);
            if (bytes == null) {
                throw new IOException(I18n.get("web.download.tooLarge"));
            }
        }
        if (bytes.length > maxBytes) {
            throw new IOException(I18n.get("web.download.tooLarge"));
        }
        String fileName = sanitizeFileName(suggestedFileName, mimeType);
        return new DataPayload(mimeType, fileName, bytes);
    }

    static String formatByteSize(long bytes) {
        if (bytes < 0L) {
            return "";
        }
        if (bytes < 1024L) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024.0) {
            return String.format(Locale.ROOT, "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024.0) {
            return String.format(Locale.ROOT, "%.1f MB", mb);
        }
        double gb = mb / 1024.0;
        return String.format(Locale.ROOT, "%.1f GB", gb);
    }

    static void moveOrCopyReplace(Path source, Path target) throws IOException {
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException moveEx) {
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(source);
        }
    }

    static ProbeResult probeOrDownloadHttp(
            String rawUrl,
            String referer,
            String userAgent,
            boolean forceDownload,
            int maxPdfBytes,
            Function<DownloadMeta, CompletableFuture<Path>> destinationSupplier,
            DownloadProgressListener progressListener,
            BooleanSupplier cancelled) {
        return probeOrDownloadHttp(rawUrl, referer, userAgent, forceDownload, null, maxPdfBytes,
                false, configuredMaxDownloadBytes(), null, destinationSupplier, progressListener, cancelled);
    }

    static ProbeResult probeOrDownloadHttp(
            String rawUrl,
            String referer,
            String userAgent,
            boolean forceDownload,
            String suggestedNameHint,
            int maxPdfBytes,
            Function<DownloadMeta, CompletableFuture<Path>> destinationSupplier,
            DownloadProgressListener progressListener,
            BooleanSupplier cancelled) {
        return probeOrDownloadHttp(rawUrl, referer, userAgent, forceDownload, suggestedNameHint, maxPdfBytes,
                false, configuredMaxDownloadBytes(), null, destinationSupplier, progressListener, cancelled);
    }

    static ProbeResult probeOrDownloadHttp(
            String rawUrl,
            String referer,
            String userAgent,
            boolean forceDownload,
            String suggestedNameHint,
            int maxPdfBytes,
            boolean untrustedOrigin,
            long maxDownloadBytes,
            Consumer<Runnable> cancelHookRegistrar,
            Function<DownloadMeta, CompletableFuture<Path>> destinationSupplier,
            DownloadProgressListener progressListener,
            BooleanSupplier cancelled) {
        if ((rawUrl == null) || rawUrl.isBlank()) {
            return new ProbeResult(ProbeKind.ERROR, null, null, null, null, 0L,
                    I18n.get("web.download.invalidUrl"));
        }
        URI initialUri;
        try {
            initialUri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException ex) {
            return new ProbeResult(ProbeKind.ERROR, null, null, null, null, 0L, ex.getMessage());
        }
        if (!WebPdfLoader.isAllowedHttpUri(initialUri) || isSsrfBlocked(initialUri, referer, untrustedOrigin)) {
            return new ProbeResult(ProbeKind.ERROR, null, null, null, null, 0L,
                    I18n.get("web.download.invalidUrl"));
        }

        long effectiveMaxDownload = (maxDownloadBytes > 0L) ? maxDownloadBytes : configuredMaxDownloadBytes();
        String preservedFragment = initialUri.getRawFragment();
        URI currentUri = initialUri;
        String currentReferer = referer;

        for (int redirectCount = 0; redirectCount <= WebPdfLoader.MAX_REDIRECTS; redirectCount++) {
            if (WebPdfLoader.isCancelled(cancelled)) {
                return new ProbeResult(ProbeKind.CANCELLED, null, null, null, null, 0L, null);
            }
            HttpURLConnection conn = null;
            try {
                URL targetUrl = currentUri.toURL();
                conn = (HttpURLConnection) targetUrl.openConnection();
                final HttpURLConnection activeConn = conn;
                if (cancelHookRegistrar != null) {
                    cancelHookRegistrar.accept(activeConn::disconnect);
                }
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(WebPdfLoader.CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(WebPdfLoader.READ_TIMEOUT_MS);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("Accept", forceDownload
                        ? "*/*"
                        : "application/pdf, application/octet-stream;q=0.9, */*;q=0.5");
                if ((userAgent != null) && !userAgent.isBlank()) {
                    conn.setRequestProperty("User-Agent", userAgent);
                }
                String safeReferer = WebPdfLoader.sanitizeReferer(currentReferer, currentUri);
                if (safeReferer != null) {
                    conn.setRequestProperty("Referer", safeReferer);
                }

                int status = conn.getResponseCode();
                if (WebPdfLoader.isRedirectStatus(status)) {
                    String location = conn.getHeaderField("Location");
                    if ((location == null) || location.isBlank()) {
                        return new ProbeResult(ProbeKind.ERROR, null, null, null, null, 0L, "HTTP " + status);
                    }
                    URI nextUri;
                    try {
                        nextUri = currentUri.resolve(location.trim());
                    } catch (IllegalArgumentException ex) {
                        return new ProbeResult(ProbeKind.ERROR, null, null, null, null, 0L, ex.getMessage());
                    }
                    if (!WebPdfLoader.isAllowedHttpUri(nextUri) || isSsrfBlocked(nextUri, currentReferer, untrustedOrigin)) {
                        return new ProbeResult(ProbeKind.ERROR, null, null, null, null, 0L,
                                I18n.get("web.download.invalidUrl"));
                    }
                    if (!WebPdfLoader.isSafeReferer(currentReferer, nextUri)) {
                        currentReferer = null;
                    }
                    currentUri = nextUri;
                    continue;
                }

                if ((status < 200) || (status >= 300)) {
                    return new ProbeResult(
                            forceDownload ? ProbeKind.ERROR : ProbeKind.NOT_HANDLED,
                            null, null, null, null, 0L, "HTTP " + status);
                }

                String contentType = conn.getContentType();
                String contentDisposition = conn.getHeaderField("Content-Disposition");
                long contentLength = conn.getContentLengthLong();
                String finalUrl = WebPdfLoader.appendFragmentIfMissing(currentUri.toString(), preservedFragment);

                if (!forceDownload
                        && !isAttachmentDisposition(contentDisposition)
                        && WebPdfLoader.isPdfMimeType(contentType)
                        && (contentLength > maxPdfBytes)) {
                    return new ProbeResult(ProbeKind.TOO_LARGE, null, null,
                            WebPdfLoader.extractSuggestedFileName(contentDisposition, finalUrl),
                            contentType, contentLength, I18n.get("web.pdf.loadFailed.tooLarge"));
                }

                try (InputStream body = conn.getInputStream()) {
                    byte[] prefix = new byte[MAGIC_SCAN_LIMIT];
                    int prefixLen = 0;
                    while (prefixLen < prefix.length) {
                        if (WebPdfLoader.isCancelled(cancelled)) {
                            return new ProbeResult(ProbeKind.CANCELLED, null, null, null, contentType, 0L, null);
                        }
                        int n = body.read(prefix, prefixLen, prefix.length - prefixLen);
                        if (n < 0) {
                            break;
                        }
                        prefixLen += n;
                    }

                    boolean inlinePdfCandidate = !forceDownload
                            && !isAttachmentDisposition(contentDisposition)
                            && (prefixLen > 0)
                            && ((WebPdfLoader.isPdfMimeType(contentType)
                                    && !WebPdfLoader.looksLikeHtml(prefix, prefixLen))
                                    || WebPdfLoader.containsPdfMagic(prefix, prefixLen));
                    if (inlinePdfCandidate) {
                        return readInlinePdfFromPrefix(
                                finalUrl, contentType, contentDisposition, prefix, prefixLen,
                                body, maxPdfBytes, cancelled);
                    }

                    boolean downloadable = forceDownload
                            || isAttachmentDisposition(contentDisposition)
                            || ((prefixLen > 0)
                                    && isDownloadableResponse(status, contentType, contentDisposition, prefix, prefixLen));
                    if (!downloadable) {
                        return new ProbeResult(ProbeKind.NOT_HANDLED, null, null, null, contentType, 0L, null);
                    }

                    String dispName = WebPdfLoader.parseContentDispositionFileName(contentDisposition);
                    String rawSuggested = firstNonBlank(dispName, suggestedNameHint,
                            WebPdfLoader.extractFileNameFromUrl(finalUrl));
                    String suggestedName = sanitizeFileName(rawSuggested, contentType);
                    if (contentLength > effectiveMaxDownload) {
                        return new ProbeResult(ProbeKind.ERROR, null, null, suggestedName, contentType,
                                contentLength, I18n.get("web.download.tooLarge"));
                    }
                    DownloadMeta meta = new DownloadMeta(finalUrl, suggestedName, contentType, contentLength);
                    CompletableFuture<Path> destFuture = (destinationSupplier != null)
                            ? destinationSupplier.apply(meta)
                            : null;
                    if ((destFuture == null) || isFutureResolvedNullOrCancelled(destFuture)) {
                        return new ProbeResult(ProbeKind.CANCELLED, null, null, suggestedName, contentType, 0L, null);
                    }

                    return streamDownloadToDestination(
                            suggestedName, contentType, contentLength, prefix, prefixLen,
                            body, effectiveMaxDownload, destFuture, progressListener, cancelled);
                }
            } catch (IOException ex) {
                if (WebPdfLoader.isCancelled(cancelled)) {
                    return new ProbeResult(ProbeKind.CANCELLED, null, null, null, null, 0L, null);
                }
                return new ProbeResult(ProbeKind.ERROR, null, null, null, null, 0L,
                        WebViewer.summarizeThrowable(ex));
            } finally {
                if (cancelHookRegistrar != null) {
                    cancelHookRegistrar.accept(null);
                }
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        return new ProbeResult(ProbeKind.ERROR, null, null, null, null, 0L, "Too many redirects");
    }

    static boolean isSsrfBlocked(URI targetUri, String referer, boolean untrustedOrigin) {
        if (!untrustedOrigin || (targetUri == null)) {
            return false;
        }
        String host = targetUri.getHost();
        if ((host == null) || host.isBlank()) {
            return true;
        }
        String cleanHost = (host.startsWith("[") && host.endsWith("]"))
                ? host.substring(1, host.length() - 1)
                : host;
        InetAddress[] addrs;
        try {
            addrs = InetAddress.getAllByName(cleanHost);
        } catch (UnknownHostException ex) {
            // Fail closed when host cannot be resolved for an untrusted origin
            return true;
        }
        boolean isLoopbackOrPrivate = false;
        for (InetAddress addr : addrs) {
            if (isAlwaysBlockedAddress(addr)) {
                return true;
            }
            if (isLoopbackOrPrivateAddress(addr)) {
                isLoopbackOrPrivate = true;
            }
        }
        if (!isLoopbackOrPrivate) {
            return false;
        }
        String refOrigin = WebOriginPolicy.normalizeOrigin(referer);
        String targetOrigin = WebOriginPolicy.normalizeOrigin(targetUri.toString());
        return (refOrigin == null) || !refOrigin.equals(targetOrigin);
    }

    static boolean isAlwaysBlockedAddress(InetAddress addr) {
        if (addr == null) {
            return true;
        }
        if (addr.isAnyLocalAddress() || addr.isLinkLocalAddress() || addr.isMulticastAddress()) {
            return true;
        }
        byte[] raw = addr.getAddress();
        if (raw.length == 4) {
            int b0 = raw[0] & 0xff;
            int b1 = raw[1] & 0xff;
            // IPv4 CGNAT 100.64.0.0/10
            if ((b0 == 100) && ((b1 & 0xc0) == 64)) {
                return true;
            }
        } else if (raw.length == 16) {
            // IPv6 Unique Local Address fc00::/7
            if ((raw[0] & 0xfe) == 0xfc) {
                return true;
            }
        }
        return false;
    }

    static boolean isLoopbackOrPrivateAddress(InetAddress addr) {
        return (addr != null) && (addr.isLoopbackAddress() || addr.isSiteLocalAddress());
    }

    private static ProbeResult readInlinePdfFromPrefix(
            String finalUrl,
            String contentType,
            String contentDisposition,
            byte[] prefix,
            int prefixLen,
            InputStream body,
            int maxPdfBytes,
            BooleanSupplier cancelled) throws IOException {
        String suggestedPdf = WebPdfLoader.extractSuggestedFileName(contentDisposition, finalUrl);
        if (prefixLen > maxPdfBytes) {
            return new ProbeResult(ProbeKind.TOO_LARGE, null, null, suggestedPdf, contentType, prefixLen,
                    I18n.get("web.pdf.loadFailed.tooLarge"));
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(prefixLen, STREAM_BUFFER_SIZE));
        out.write(prefix, 0, prefixLen);
        int total = prefixLen;
        byte[] buf = new byte[STREAM_BUFFER_SIZE];
        int n;
        while ((n = body.read(buf)) >= 0) {
            if (WebPdfLoader.isCancelled(cancelled)) {
                return new ProbeResult(ProbeKind.CANCELLED, null, null, suggestedPdf, contentType, total, null);
            }
            if (n == 0) {
                continue;
            }
            if ((maxPdfBytes - total) < n) {
                return new ProbeResult(ProbeKind.TOO_LARGE, null, null, suggestedPdf, contentType, total,
                        I18n.get("web.pdf.loadFailed.tooLarge"));
            }
            out.write(buf, 0, n);
            total += n;
        }
        WebPdfLoader.PdfDocument pdfDoc = new WebPdfLoader.PdfDocument(
                finalUrl,
                null,
                suggestedPdf,
                WebPdfLoader.extractInitialPage(finalUrl),
                out.toByteArray());
        return new ProbeResult(ProbeKind.INLINE_PDF, pdfDoc, null, suggestedPdf, contentType, total, null);
    }

    private static ProbeResult streamDownloadToDestination(
            String suggestedName,
            String contentType,
            long contentLength,
            byte[] prefix,
            int prefixLen,
            InputStream body,
            long maxDownloadBytes,
            CompletableFuture<Path> destFuture,
            DownloadProgressListener progressListener,
            BooleanSupplier cancelled) throws IOException {
        Path target;
        try {
            target = awaitDestination(destFuture, cancelled);
        } catch (ExecutionException ex) {
            return new ProbeResult(ProbeKind.ERROR, null, null, suggestedName, contentType, 0L,
                    WebViewer.summarizeThrowable(ex.getCause()));
        }
        if (target == null) {
            return new ProbeResult(ProbeKind.CANCELLED, null, null, suggestedName, contentType, 0L, null);
        }

        Path tempDir = getOrCreateTempDir();
        Path partFile = Files.createTempFile(tempDir, "dl-", ".part");
        long totalRead = 0L;
        boolean moved = false;
        try {
            try (OutputStream out = Files.newOutputStream(partFile)) {
                if (prefixLen > 0) {
                    if (prefixLen > maxDownloadBytes) {
                        return new ProbeResult(ProbeKind.ERROR, null, null, suggestedName, contentType,
                                totalRead, I18n.get("web.download.tooLarge"));
                    }
                    out.write(prefix, 0, prefixLen);
                    totalRead += prefixLen;
                }
                long nextNotify = totalRead + PROGRESS_STEP_BYTES;
                if (progressListener != null) {
                    progressListener.onProgress(totalRead, contentLength);
                }
                byte[] buf = new byte[STREAM_BUFFER_SIZE];
                int n;
                while ((n = body.read(buf)) >= 0) {
                    if (WebPdfLoader.isCancelled(cancelled)) {
                        return new ProbeResult(ProbeKind.CANCELLED, null, null, suggestedName,
                                contentType, totalRead, null);
                    }
                    if (n == 0) {
                        continue;
                    }
                    if ((maxDownloadBytes - totalRead) < n) {
                        return new ProbeResult(ProbeKind.ERROR, null, null, suggestedName, contentType,
                                totalRead, I18n.get("web.download.tooLarge"));
                    }
                    out.write(buf, 0, n);
                    totalRead += n;
                    if ((progressListener != null) && (totalRead >= nextNotify)) {
                        progressListener.onProgress(totalRead, contentLength);
                        nextNotify = totalRead + PROGRESS_STEP_BYTES;
                    }
                }
                if (progressListener != null) {
                    progressListener.onProgress(totalRead, contentLength);
                }
            }

            moveOrCopyReplace(partFile, target);
            moved = true;
            String savedName = (target.getFileName() != null) ? target.getFileName().toString() : suggestedName;
            return new ProbeResult(ProbeKind.DOWNLOAD, null, target, savedName, contentType, totalRead, null);
        } finally {
            if (!moved) {
                try {
                    Files.deleteIfExists(partFile);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static Path awaitDestination(CompletableFuture<Path> destFuture, BooleanSupplier cancelled)
            throws ExecutionException {
        while (!WebPdfLoader.isCancelled(cancelled)) {
            if (destFuture.isCancelled()) {
                return null;
            }
            try {
                return destFuture.get(150L, TimeUnit.MILLISECONDS);
            } catch (TimeoutException timeout) {
                // Keep waiting while FileChooser is open
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }

    private static boolean isFutureResolvedNullOrCancelled(CompletableFuture<Path> future) {
        if (future.isCancelled()) {
            return true;
        }
        if (future.isDone()) {
            try {
                return future.getNow(null) == null;
            } catch (RuntimeException ex) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeMimeType(String contentType) {
        if ((contentType == null) || contentType.isBlank()) {
            return "";
        }
        int semi = contentType.indexOf(';');
        String base = (semi >= 0) ? contentType.substring(0, semi) : contentType;
        return base.trim().toLowerCase(Locale.ROOT);
    }

    private static int findExtensionSplitIndex(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        for (String compound : COMPOUND_EXTENSIONS) {
            if (lower.endsWith(compound) && (fileName.length() > compound.length())) {
                return fileName.length() - compound.length();
            }
        }
        int dot = fileName.lastIndexOf('.');
        return (dot > 0) ? dot : -1;
    }

    private static String extractPath(String url) {
        if ((url == null) || url.isBlank()) {
            return null;
        }
        String trimmed = url.trim();
        try {
            return URI.create(trimmed).getPath();
        } catch (IllegalArgumentException ex) {
            return WebPdfLoader.stripQueryAndFragment(trimmed);
        }
    }

    private static String firstNonBlank(String... candidates) {
        if (candidates == null) {
            return null;
        }
        for (String candidate : candidates) {
            if ((candidate != null) && !candidate.isBlank()) {
                return candidate;
            }
        }
        return null;
    }
}
