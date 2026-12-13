package ken.mizoguch.webviewer;

import java.nio.file.Path;
import java.security.cert.CertificateException;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import javafx.scene.web.WebErrorEvent;
import javax.net.ssl.SSLException;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;

/**
 * Formats localized load-error HTML pages, SSL handshake diagnostics,
 * JS error filters, and exception summaries for {@link WebViewer}.
 */
final class WebErrorPageFormatter {

    private WebErrorPageFormatter() {
    }

    static boolean isBenignJsError(String message) {
        if (message == null) {
            return false;
        }
        String lower = message.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("resizeobserver loop completed with undelivered notifications")
                || lower.startsWith("resizeobserver loop limit exceeded");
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
        if (WebOriginPolicy.isTrustedLocation(failedUrl, webPath, trustedOrigins)) {
            html.append("<button type='button' class='btn primary' onclick='if(window.__decotofuErrorPage)window.__decotofuErrorPage.retry();'>")
                    .append(escapeHtml(I18n.get("web.loadFailed.retry")))
                    .append("</button>");
        }
        String resolvedHome = ((homeLocation != null) && !homeLocation.isEmpty())
                ? homeLocation
                : ((webPath != null) ? webPath.resolve("index.html").toUri().toString() : null);
        if (WebOriginPolicy.isTrustedLocation(resolvedHome, webPath, trustedOrigins)
                && !resolvedHome.equals(failedUrl)) {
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
}
