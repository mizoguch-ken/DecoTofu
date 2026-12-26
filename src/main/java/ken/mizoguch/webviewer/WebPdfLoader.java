package ken.mizoguch.webviewer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import ken.mizoguch.decotofu.I18n;

/**
 * Detects, validates, and loads PDF documents from HTTP/HTTPS responses, {@code data:application/pdf}
 * URIs, and local {@code file://} paths for {@link WebViewer}.
 */
final class WebPdfLoader {

    enum FetchStatus {
        PDF,
        NOT_PDF,
        TOO_LARGE,
        CANCELLED,
        ERROR
    }

    record PdfDocument(
            String sourceUrl,
            Path sourceFile,
            String suggestedFileName,
            int initialPage,
            byte[] bytes) {
    }

    record FetchResult(
            FetchStatus status,
            PdfDocument document,
            String errorDetail) {
    }

    static final String PROPERTY_MAX_PDF_BYTES = "decotofu.pdf.maxBytes";
    static final int DEFAULT_MAX_PDF_BYTES = 64 * 1024 * 1024;
    static final int MIN_MAX_PDF_BYTES = 1024 * 1024;
    static final int MAX_MAX_PDF_BYTES = 256 * 1024 * 1024;
    static final int MAX_REDIRECTS = 10;
    static final int CONNECT_TIMEOUT_MS = 15_000;
    static final int READ_TIMEOUT_MS = 30_000;

    private static final int MAGIC_SCAN_LIMIT = 1024;
    private static final int STREAM_BUFFER_SIZE = 16_384;
    private static final Set<String> WINDOWS_RESERVED_NAMES = Set.of(
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9");
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final Set<String> PDF_MIME_TYPES = Set.of(
            "application/pdf",
            "application/x-pdf",
            "application/acrobat",
            "applications/vnd.pdf",
            "text/pdf",
            "text/x-pdf");

    private WebPdfLoader() {
    }

    static int configuredMaxPdfBytes() {
        String raw = System.getProperty(PROPERTY_MAX_PDF_BYTES);
        if ((raw == null) || raw.isBlank()) {
            return DEFAULT_MAX_PDF_BYTES;
        }
        try {
            long parsed = Long.parseLong(raw.trim());
            if (parsed <= 0L) {
                return DEFAULT_MAX_PDF_BYTES;
            }
            if (parsed < MIN_MAX_PDF_BYTES) {
                return MIN_MAX_PDF_BYTES;
            }
            if (parsed > MAX_MAX_PDF_BYTES) {
                return MAX_MAX_PDF_BYTES;
            }
            return (int) parsed;
        } catch (NumberFormatException ex) {
            return DEFAULT_MAX_PDF_BYTES;
        }
    }

    static boolean isPdfMimeType(String contentType) {
        if ((contentType == null) || contentType.isBlank()) {
            return false;
        }
        int semi = contentType.indexOf(';');
        String base = (semi >= 0) ? contentType.substring(0, semi) : contentType;
        return PDF_MIME_TYPES.contains(base.trim().toLowerCase(Locale.ROOT));
    }

    static boolean hasPdfUrlExtension(String url) {
        if ((url == null) || url.isBlank()) {
            return false;
        }
        String trimmed = url.trim();
        String path = null;
        try {
            URI uri = URI.create(trimmed);
            path = uri.getPath();
        } catch (IllegalArgumentException ex) {
            path = stripQueryAndFragment(trimmed);
        }
        if ((path == null) || path.isEmpty()) {
            return false;
        }
        return path.toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    static boolean isDataPdfUri(String url) {
        if ((url == null) || url.isBlank()) {
            return false;
        }
        String lower = url.trim().toLowerCase(Locale.ROOT);
        int prefixLen;
        if (lower.startsWith("data:application/pdf")) {
            prefixLen = "data:application/pdf".length();
        } else if (lower.startsWith("data:application/x-pdf")) {
            prefixLen = "data:application/x-pdf".length();
        } else {
            return false;
        }
        if (lower.length() <= prefixLen) {
            return false;
        }
        char delim = lower.charAt(prefixLen);
        return (delim == ',') || (delim == ';');
    }

    static boolean isFileUri(String url) {
        if ((url == null) || url.isBlank()) {
            return false;
        }
        String trimmed = url.trim();
        try {
            URI uri = URI.create(trimmed);
            return "file".equalsIgnoreCase(uri.getScheme());
        } catch (IllegalArgumentException ex) {
            return trimmed.toLowerCase(Locale.ROOT).startsWith("file:");
        }
    }

    static boolean isHttpOrHttpsUrl(String url) {
        if ((url == null) || url.isBlank()) {
            return false;
        }
        try {
            return isAllowedHttpUri(URI.create(url.trim()));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    static boolean isAllowedHttpUri(URI uri) {
        if ((uri == null) || uri.isOpaque() || (uri.getRawUserInfo() != null)) {
            return false;
        }
        String scheme = uri.getScheme();
        if ((scheme == null)
                || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            return false;
        }
        String host = uri.getHost();
        if ((host == null) || host.isBlank()) {
            return false;
        }
        int port = uri.getPort();
        return (port == -1) || ((port >= 1) && (port <= 65535));
    }

    static Path resolveLocalFilePath(String fileUrl) {
        if ((fileUrl == null) || fileUrl.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(fileUrl.trim());
            if (uri.isOpaque() || !"file".equalsIgnoreCase(uri.getScheme()) || (uri.getPath() == null)) {
                return null;
            }
            String rawAuthority = uri.getRawAuthority();
            if ((rawAuthority != null) && !rawAuthority.isEmpty() && !"localhost".equalsIgnoreCase(rawAuthority)) {
                return null;
            }
            URI fileUri = new URI(uri.getScheme(), null, uri.getPath(), null, null);
            return Paths.get(fileUri);
        } catch (URISyntaxException | IllegalArgumentException | FileSystemNotFoundException ex) {
            return null;
        }
    }

    static boolean containsPdfMagic(byte[] data, int length) {
        if ((data == null) || (length < PDF_MAGIC.length)) {
            return false;
        }
        int limit = Math.min(Math.min(data.length, length), MAGIC_SCAN_LIMIT);
        int maxStart = limit - PDF_MAGIC.length;
        for (int i = 0; i <= maxStart; i++) {
            boolean match = true;
            for (int j = 0; j < PDF_MAGIC.length; j++) {
                if (data[i + j] != PDF_MAGIC[j]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                return true;
            }
        }
        return false;
    }

    static boolean looksLikeHtml(byte[] data, int length) {
        if ((data == null) || (length <= 0)) {
            return false;
        }
        int limit = Math.min(data.length, length);
        int offset = 0;
        if ((limit >= 3)
                && ((data[0] & 0xFF) == 0xEF)
                && ((data[1] & 0xFF) == 0xBB)
                && ((data[2] & 0xFF) == 0xBF)) {
            offset = 3;
        }
        while (offset < limit) {
            int ch = data[offset] & 0xFF;
            if ((ch == ' ') || (ch == '\t') || (ch == '\r') || (ch == '\n') || (ch == '\f')) {
                offset++;
            } else {
                break;
            }
        }
        return startsWithAsciiIgnoreCase(data, offset, limit, "<!doctype")
                || startsWithAsciiIgnoreCase(data, offset, limit, "<html")
                || startsWithAsciiIgnoreCase(data, offset, limit, "<head")
                || startsWithAsciiIgnoreCase(data, offset, limit, "<body")
                || startsWithAsciiIgnoreCase(data, offset, limit, "<script")
                || startsWithAsciiIgnoreCase(data, offset, limit, "<xml")
                || startsWithAsciiIgnoreCase(data, offset, limit, "<?xml");
    }

    static boolean isPossiblePdfFailure(String url, Throwable loadEx) {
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
        return hasPdfUrlExtension(url)
                || (loadEx == null)
                || lower.contains("unknown error")
                || lower.contains("invalid response");
    }

    static int extractInitialPage(String url) {
        if ((url == null) || url.isBlank()) {
            return 1;
        }
        int hash = url.indexOf('#');
        if ((hash < 0) || (hash + 1 >= url.length())) {
            return 1;
        }
        String fragment = url.substring(hash + 1);
        String[] parts = fragment.split("[&;]");
        for (String part : parts) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                String key = part.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                if ("page".equals(key)) {
                    String val = part.substring(eq + 1).trim();
                    try {
                        int page = Integer.parseInt(val);
                        if (page >= 1) {
                            return page;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return 1;
    }

    static String extractSuggestedFileName(String contentDisposition, String finalUrl) {
        String candidate = parseContentDispositionFileName(contentDisposition);
        if ((candidate == null) || candidate.isBlank()) {
            candidate = extractFileNameFromUrl(finalUrl);
        }
        return sanitizePdfFileName(candidate);
    }

    static boolean isSafeReferer(String referer, URI target) {
        if ((referer == null) || referer.isBlank() || (target == null)) {
            return false;
        }
        URI refUri;
        try {
            refUri = URI.create(referer.trim());
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (!isAllowedHttpUri(refUri)) {
            return false;
        }
        if ("https".equalsIgnoreCase(refUri.getScheme()) && !"https".equalsIgnoreCase(target.getScheme())) {
            return false;
        }
        return true;
    }

    static FetchResult parseDataUriPdf(String dataUri, int maxBytes) {
        if (!isDataPdfUri(dataUri)) {
            return new FetchResult(FetchStatus.NOT_PDF, null, null);
        }
        String trimmed = dataUri.trim();
        int comma = trimmed.indexOf(',');
        if (comma < 0) {
            return new FetchResult(FetchStatus.NOT_PDF, null, null);
        }
        String meta = trimmed.substring("data:".length(), comma).toLowerCase(Locale.ROOT);
        boolean isBase64 = false;
        for (String token : meta.split(";")) {
            if ("base64".equals(token.trim())) {
                isBase64 = true;
                break;
            }
        }
        String payload = trimmed.substring(comma + 1);
        byte[] bytes;
        if (isBase64) {
            String compact = stripWhitespace(payload);
            long estimatedMax = (compact.length() / 4L) * 3L;
            if (estimatedMax > (maxBytes + 3L)) {
                return new FetchResult(FetchStatus.TOO_LARGE, null, I18n.get("web.pdf.loadFailed.tooLarge"));
            }
            try {
                bytes = Base64.getDecoder().decode(compact);
            } catch (IllegalArgumentException ex) {
                return new FetchResult(FetchStatus.ERROR, null, ex.getMessage());
            }
        } else {
            bytes = decodePercentEncodedBytes(payload, maxBytes);
            if (bytes == null) {
                return new FetchResult(FetchStatus.TOO_LARGE, null, I18n.get("web.pdf.loadFailed.tooLarge"));
            }
        }
        if (bytes.length > maxBytes) {
            return new FetchResult(FetchStatus.TOO_LARGE, null, I18n.get("web.pdf.loadFailed.tooLarge"));
        }
        if (!containsPdfMagic(bytes, bytes.length)) {
            return new FetchResult(FetchStatus.NOT_PDF, null, I18n.get("web.pdf.loadFailed.invalid"));
        }
        PdfDocument doc = new PdfDocument(
                trimmed,
                null,
                "document.pdf",
                1,
                bytes);
        return new FetchResult(FetchStatus.PDF, doc, null);
    }

    static FetchResult readLocalPdf(Path path, String sourceUrl, int maxBytes) {
        if (path == null) {
            return new FetchResult(FetchStatus.ERROR, null, I18n.get("web.pdf.loadFailed.invalid"));
        }
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            return new FetchResult(FetchStatus.ERROR, null, I18n.get("web.pdf.loadFailed.notFound"));
        }
        if (!Files.isReadable(path)) {
            return new FetchResult(FetchStatus.ERROR, null, I18n.get("web.pdf.loadFailed.unreadable"));
        }
        try {
            long size = Files.size(path);
            if (size > maxBytes) {
                return new FetchResult(FetchStatus.TOO_LARGE, null, I18n.get("web.pdf.loadFailed.tooLarge"));
            }
            byte[] bytes;
            try (InputStream in = Files.newInputStream(path)) {
                bytes = readStreamBounded(in, maxBytes, () -> false);
            }
            if (bytes == null) {
                return new FetchResult(FetchStatus.TOO_LARGE, null, I18n.get("web.pdf.loadFailed.tooLarge"));
            }
            if (!containsPdfMagic(bytes, bytes.length)) {
                return new FetchResult(FetchStatus.NOT_PDF, null, I18n.get("web.pdf.loadFailed.invalid"));
            }
            String url = ((sourceUrl != null) && !sourceUrl.isBlank()) ? sourceUrl : path.toUri().toString();
            String fileName = sanitizePdfFileName((path.getFileName() != null) ? path.getFileName().toString() : null);
            int initialPage = extractInitialPage(url);
            return new FetchResult(
                    FetchStatus.PDF,
                    new PdfDocument(url, path, fileName, initialPage, bytes),
                    null);
        } catch (IOException ex) {
            return new FetchResult(FetchStatus.ERROR, null, WebViewer.summarizeThrowable(ex));
        }
    }

    static FetchResult readPdfResponse(
            int statusCode,
            String contentType,
            String contentDisposition,
            String finalUrl,
            InputStream body,
            int maxBytes,
            BooleanSupplier cancelled) {
        if (isCancelled(cancelled)) {
            return new FetchResult(FetchStatus.CANCELLED, null, null);
        }
        if ((statusCode < 200) || (statusCode >= 300)) {
            return new FetchResult(FetchStatus.NOT_PDF, null, "HTTP " + statusCode);
        }
        if (body == null) {
            return new FetchResult(FetchStatus.NOT_PDF, null, null);
        }
        try {
            byte[] prefix = new byte[Math.min(MAGIC_SCAN_LIMIT, Math.max(1, maxBytes))];
            int prefixLen = 0;
            while (prefixLen < prefix.length) {
                if (isCancelled(cancelled)) {
                    return new FetchResult(FetchStatus.CANCELLED, null, null);
                }
                int n = body.read(prefix, prefixLen, prefix.length - prefixLen);
                if (n < 0) {
                    break;
                }
                prefixLen += n;
            }
            if (prefixLen == 0) {
                return new FetchResult(FetchStatus.NOT_PDF, null, null);
            }
            boolean html = looksLikeHtml(prefix, prefixLen);
            boolean mimePdf = isPdfMimeType(contentType) && !html;
            boolean magicPdf = containsPdfMagic(prefix, prefixLen);
            if (!mimePdf && !magicPdf) {
                return new FetchResult(FetchStatus.NOT_PDF, null, null);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(prefixLen, STREAM_BUFFER_SIZE));
            out.write(prefix, 0, prefixLen);
            int total = prefixLen;
            byte[] buf = new byte[STREAM_BUFFER_SIZE];
            int n;
            while ((n = body.read(buf)) >= 0) {
                if (isCancelled(cancelled)) {
                    return new FetchResult(FetchStatus.CANCELLED, null, null);
                }
                if (n == 0) {
                    continue;
                }
                if ((maxBytes - total) < n) {
                    return new FetchResult(FetchStatus.TOO_LARGE, null, I18n.get("web.pdf.loadFailed.tooLarge"));
                }
                out.write(buf, 0, n);
                total += n;
            }
            byte[] bytes = out.toByteArray();
            String fileName = extractSuggestedFileName(contentDisposition, finalUrl);
            int initialPage = extractInitialPage(finalUrl);
            return new FetchResult(
                    FetchStatus.PDF,
                    new PdfDocument(finalUrl, null, fileName, initialPage, bytes),
                    null);
        } catch (IOException ex) {
            if (isCancelled(cancelled)) {
                return new FetchResult(FetchStatus.CANCELLED, null, null);
            }
            return new FetchResult(FetchStatus.ERROR, null, WebViewer.summarizeThrowable(ex));
        }
    }

    static FetchResult fetchHttpPdf(
            String rawUrl,
            String referer,
            String userAgent,
            int maxBytes,
            BooleanSupplier cancelled) {
        return fetchHttpPdf(rawUrl, referer, userAgent, maxBytes, true, cancelled);
    }

    static FetchResult fetchHttpPdf(
            String rawUrl,
            String referer,
            String userAgent,
            int maxBytes,
            boolean untrustedOrigin,
            BooleanSupplier cancelled) {
        if ((rawUrl == null) || rawUrl.isBlank()) {
            return new FetchResult(FetchStatus.ERROR, null, I18n.get("web.pdf.loadFailed.invalid"));
        }
        URI initialUri;
        try {
            initialUri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException ex) {
            return new FetchResult(FetchStatus.ERROR, null, ex.getMessage());
        }
        if (!isAllowedHttpUri(initialUri)
                || WebDownloadSupport.isSsrfBlocked(initialUri, referer, untrustedOrigin)) {
            return new FetchResult(FetchStatus.ERROR, null, I18n.get("web.pdf.loadFailed.invalid"));
        }

        String preservedFragment = initialUri.getRawFragment();
        URI currentUri = initialUri;
        String currentReferer = referer;

        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            if (isCancelled(cancelled)) {
                return new FetchResult(FetchStatus.CANCELLED, null, null);
            }
            HttpURLConnection conn = null;
            try {
                URL targetUrl = currentUri.toURL();
                conn = (HttpURLConnection) targetUrl.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("Accept", "application/pdf, application/octet-stream;q=0.9, */*;q=0.5");
                if ((userAgent != null) && !userAgent.isBlank()) {
                    conn.setRequestProperty("User-Agent", userAgent);
                }
                String safeReferer = sanitizeReferer(currentReferer, currentUri);
                if (safeReferer != null) {
                    conn.setRequestProperty("Referer", safeReferer);
                }

                int status = conn.getResponseCode();
                if (isRedirectStatus(status)) {
                    String location = conn.getHeaderField("Location");
                    if ((location == null) || location.isBlank()) {
                        return new FetchResult(FetchStatus.ERROR, null, "HTTP " + status);
                    }
                    URI nextUri;
                    try {
                        nextUri = currentUri.resolve(location.trim());
                    } catch (IllegalArgumentException ex) {
                        return new FetchResult(FetchStatus.ERROR, null, ex.getMessage());
                    }
                    if (!isAllowedHttpUri(nextUri)
                            || WebDownloadSupport.isSsrfBlocked(nextUri, currentReferer, untrustedOrigin)) {
                        return new FetchResult(FetchStatus.ERROR, null, I18n.get("web.pdf.loadFailed.invalid"));
                    }
                    if (!isSafeReferer(currentReferer, nextUri)) {
                        currentReferer = null;
                    }
                    currentUri = nextUri;
                    continue;
                }

                if ((status < 200) || (status >= 300)) {
                    return new FetchResult(FetchStatus.NOT_PDF, null, "HTTP " + status);
                }

                String contentType = conn.getContentType();
                String contentDisposition = conn.getHeaderField("Content-Disposition");
                long contentLength = conn.getContentLengthLong();
                if (isPdfMimeType(contentType) && (contentLength > maxBytes)) {
                    return new FetchResult(FetchStatus.TOO_LARGE, null, I18n.get("web.pdf.loadFailed.tooLarge"));
                }

                String finalUrl = appendFragmentIfMissing(currentUri.toString(), preservedFragment);
                try (InputStream in = conn.getInputStream()) {
                    return readPdfResponse(status, contentType, contentDisposition, finalUrl, in, maxBytes, cancelled);
                }
            } catch (IOException ex) {
                if (isCancelled(cancelled)) {
                    return new FetchResult(FetchStatus.CANCELLED, null, null);
                }
                return new FetchResult(FetchStatus.ERROR, null, WebViewer.summarizeThrowable(ex));
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        return new FetchResult(FetchStatus.ERROR, null, "Too many redirects");
    }

    static boolean isRedirectStatus(int status) {
        return (status == HttpURLConnection.HTTP_MOVED_PERM)
                || (status == HttpURLConnection.HTTP_MOVED_TEMP)
                || (status == HttpURLConnection.HTTP_SEE_OTHER)
                || (status == 307)
                || (status == 308);
    }

    static boolean isCancelled(BooleanSupplier cancelled) {
        return ((cancelled != null) && cancelled.getAsBoolean()) || Thread.currentThread().isInterrupted();
    }

    static String appendFragmentIfMissing(String url, String rawFragment) {
        if ((rawFragment == null) || rawFragment.isEmpty() || (url == null) || url.contains("#")) {
            return url;
        }
        return url + "#" + rawFragment;
    }

    static String sanitizeReferer(String referer, URI target) {
        if (!isSafeReferer(referer, target)) {
            return null;
        }
        try {
            URI refUri = URI.create(referer.trim());
            String refOrigin = WebOriginPolicy.normalizeOrigin(referer);
            String targetOrigin = WebOriginPolicy.normalizeOrigin(target.toString());
            if ((refOrigin != null) && refOrigin.equals(targetOrigin)) {
                URI clean = new URI(
                        refUri.getScheme(),
                        null,
                        refUri.getHost(),
                        refUri.getPort(),
                        refUri.getPath(),
                        refUri.getQuery(),
                        null);
                return clean.toString();
            }
            return (refOrigin != null) ? (refOrigin + "/") : null;
        } catch (URISyntaxException | IllegalArgumentException ex) {
            return null;
        }
    }

    static String stripQueryAndFragment(String value) {
        int q = value.indexOf('?');
        int h = value.indexOf('#');
        int cut = -1;
        if ((q >= 0) && (h >= 0)) {
            cut = Math.min(q, h);
        } else if (q >= 0) {
            cut = q;
        } else if (h >= 0) {
            cut = h;
        }
        return (cut >= 0) ? value.substring(0, cut) : value;
    }

    private static boolean startsWithAsciiIgnoreCase(byte[] data, int offset, int limit, String asciiPrefix) {
        int len = asciiPrefix.length();
        if ((offset + len) > limit) {
            return false;
        }
        for (int i = 0; i < len; i++) {
            int b = data[offset + i] & 0xFF;
            char expected = asciiPrefix.charAt(i);
            char actual = (b >= 'A' && b <= 'Z') ? (char) (b + 32) : (char) b;
            if (actual != expected) {
                return false;
            }
        }
        return true;
    }

    static String parseContentDispositionFileName(String header) {
        if ((header == null) || header.isBlank()) {
            return null;
        }
        List<String> params = splitHeaderParameters(header);
        String fallbackFilename = null;
        for (String rawParam : params) {
            int eq = rawParam.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String name = rawParam.substring(0, eq).trim().toLowerCase(Locale.ROOT);
            String value = rawParam.substring(eq + 1).trim();
            if ("filename*".equals(name)) {
                String decoded = decodeRfc5987(unquote(value));
                if ((decoded != null) && !decoded.isBlank()) {
                    return decoded;
                }
            } else if ("filename".equals(name)) {
                String unquoted = unquote(value);
                if ((unquoted != null) && !unquoted.isBlank()) {
                    fallbackFilename = unquoted;
                }
            }
        }
        return fallbackFilename;
    }

    private static List<String> splitHeaderParameters(String header) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean escaped = false;
        for (int i = 0; i < header.length(); i++) {
            char c = header.charAt(i);
            if (escaped) {
                current.append(c);
                escaped = false;
            } else if ((c == '\\') && inQuotes) {
                current.append(c);
                escaped = true;
            } else if (c == '"') {
                inQuotes = !inQuotes;
                current.append(c);
            } else if ((c == ';') && !inQuotes) {
                parts.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            parts.add(current.toString());
        }
        return parts;
    }

    private static String unquote(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if ((trimmed.length() >= 2) && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
        }
        return trimmed;
    }

    private static String decodeRfc5987(String value) {
        if ((value == null) || value.isBlank()) {
            return null;
        }
        int firstQuote = value.indexOf('\'');
        int secondQuote = (firstQuote >= 0) ? value.indexOf('\'', firstQuote + 1) : -1;
        Charset charset = StandardCharsets.UTF_8;
        String encoded = value;
        if (secondQuote >= 0) {
            String csName = value.substring(0, firstQuote).trim();
            encoded = value.substring(secondQuote + 1);
            if (!csName.isEmpty()) {
                try {
                    charset = Charset.forName(csName);
                } catch (RuntimeException ignored) {
                    charset = StandardCharsets.UTF_8;
                }
            }
        }
        try {
            return URLDecoder.decode(encoded.replace("+", "%2B"), charset);
        } catch (IllegalArgumentException ex) {
            return encoded;
        }
    }

    static String extractFileNameFromUrl(String url) {
        if ((url == null) || url.isBlank()) {
            return null;
        }
        String path;
        try {
            path = URI.create(url.trim()).getRawPath();
        } catch (IllegalArgumentException ex) {
            path = stripQueryAndFragment(url.trim());
        }
        if ((path == null) || path.isEmpty()) {
            return null;
        }
        int slash = path.lastIndexOf('/');
        String segment = (slash >= 0) ? path.substring(slash + 1) : path;
        if (segment.isEmpty()) {
            return null;
        }
        try {
            return URLDecoder.decode(segment.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            return segment;
        }
    }

    static boolean isUnsafeFileNameControlChar(char c) {
        if ((c < 0x20) || (c == 0x7F) || ((c >= 0x80) && (c <= 0x9F))) {
            return true;
        }
        return (c == '\u200E') || (c == '\u200F') || (c == '\u061C')
                || ((c >= '\u202A') && (c <= '\u202E'))
                || ((c >= '\u2066') && (c <= '\u2069'));
    }

    static String stripTrailingDotsAndSpaces(String value) {
        String s = value;
        while (!s.isEmpty() && (s.endsWith(".") || s.endsWith(" "))) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    static String truncatePreservingSurrogates(String text, int maxLen) {
        if ((text == null) || (text.length() <= maxLen)) {
            return text;
        }
        int end = Math.max(1, maxLen);
        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end = Math.max(1, end - 1);
        }
        return text.substring(0, end);
    }

    static String sanitizePdfFileName(String raw) {
        String name = (raw != null) ? raw.trim() : "";
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (isUnsafeFileNameControlChar(c)) {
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
        String cleaned = stripTrailingDotsAndSpaces(sb.toString().trim());
        if (cleaned.isEmpty() || ".".equals(cleaned) || "..".equals(cleaned)) {
            return "document.pdf";
        }
        int firstDot = cleaned.indexOf('.');
        String baseStem = ((firstDot >= 0) ? cleaned.substring(0, firstDot) : cleaned).trim();
        if (WINDOWS_RESERVED_NAMES.contains(baseStem.toUpperCase(Locale.ROOT))) {
            cleaned = "_" + cleaned;
        }
        if (!cleaned.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            if (cleaned.length() > 116) {
                cleaned = stripTrailingDotsAndSpaces(truncatePreservingSurrogates(cleaned, 116));
            }
            return (cleaned.isEmpty() ? "document" : cleaned) + ".pdf";
        }
        if (cleaned.length() > 120) {
            String stem = stripTrailingDotsAndSpaces(truncatePreservingSurrogates(cleaned.substring(0, cleaned.length() - 4), 116));
            cleaned = (stem.isEmpty() ? "document" : stem) + ".pdf";
        }
        return cleaned;
    }

    static String stripWhitespace(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!Character.isWhitespace(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static byte[] decodePercentEncodedBytes(String value, int maxBytes) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(value.length(), 8192));
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if ((c == '%') && ((i + 2) < value.length())) {
                int hi = Character.digit(value.charAt(i + 1), 16);
                int lo = Character.digit(value.charAt(i + 2), 16);
                if ((hi >= 0) && (lo >= 0)) {
                    if (out.size() >= maxBytes) {
                        return null;
                    }
                    out.write((hi << 4) | lo);
                    i += 2;
                    continue;
                }
            }
            if (c < 0x80) {
                if (out.size() >= maxBytes) {
                    return null;
                }
                out.write(c);
            } else {
                int cp = value.codePointAt(i);
                if (Character.isSupplementaryCodePoint(cp)) {
                    i++;
                }
                byte[] utf8 = Character.toString(cp).getBytes(StandardCharsets.UTF_8);
                if ((out.size() + utf8.length) > maxBytes) {
                    return null;
                }
                out.write(utf8, 0, utf8.length);
            }
        }
        return out.toByteArray();
    }

    private static byte[] readStreamBounded(InputStream in, int maxBytes, BooleanSupplier cancelled) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(STREAM_BUFFER_SIZE);
        byte[] buf = new byte[STREAM_BUFFER_SIZE];
        int total = 0;
        int n;
        while ((n = in.read(buf)) >= 0) {
            if (isCancelled(cancelled)) {
                return null;
            }
            if ((maxBytes - total) < n) {
                return null;
            }
            out.write(buf, 0, n);
            total += n;
        }
        return out.toByteArray();
    }
}
