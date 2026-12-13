package ken.mizoguch.webviewer;

import com.google.gson.JsonPrimitive;
import javafx.scene.web.WebEngine;
import netscape.javascript.JSObject;

/**
 * Installs JS bridges/shims and runs DOM queries against a {@link WebEngine}.
 */
final class WebPageScripts {

    private static final String JS_ERROR_LISTENER_SCRIPT = """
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
            """;

    private static final String DOWNLOAD_INTERCEPTOR_FACTORY_SCRIPT = """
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
            """;

    private WebPageScripts() {
    }

    static void installJsErrorListener(WebEngine engine, JSObject window, WebViewer.JsErrorBridge bridge) {
        if ((engine == null) || (window == null)) {
            return;
        }
        window.setMember("__decotofuJsErrorBridge", bridge);
        engine.executeScript(JS_ERROR_LISTENER_SCRIPT);
    }

    static void installDownloadInterceptor(
            WebEngine engine, WebViewer.DownloadBridge bridge, boolean trustedPage) {
        if (engine == null) {
            return;
        }
        try {
            Object fnObj = engine.executeScript(DOWNLOAD_INTERCEPTOR_FACTORY_SCRIPT);
            if (fnObj instanceof JSObject fn) {
                fn.call("call", null, bridge, Boolean.valueOf(trustedPage));
            }
        } catch (RuntimeException ignored) {
        }
    }

    static JSObject installEditorCompat(
            WebEngine engine, WebViewer.ClipboardBridge bridge, boolean trustedPage) {
        if (engine == null) {
            return null;
        }
        try {
            Object fnObj = engine.executeScript(WebEditorCompat.COMPAT_SHIM_FACTORY_SCRIPT);
            if (fnObj instanceof JSObject fn) {
                Object result = fn.call("call", null, trustedPage ? bridge : null, Boolean.valueOf(trustedPage));
                return (trustedPage && (result instanceof JSObject handle)) ? handle : null;
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    static boolean findInPage(WebEngine engine, String query, boolean backwards) {
        if ((engine == null) || (query == null) || query.isEmpty()) {
            return false;
        }
        try {
            String literal = new JsonPrimitive(query).toString();
            Object result = engine.executeScript(
                    "typeof window.find === 'function' ? Boolean(window.find(" + literal + ", false, "
                            + backwards + ", true, false, false, false)) : false");
            return Boolean.TRUE.equals(result);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    static void clearFindSelection(WebEngine engine) {
        if (engine == null) {
            return;
        }
        try {
            engine.executeScript(
                    "if (window.getSelection) { window.getSelection().removeAllRanges(); }");
        } catch (RuntimeException ignored) {
        }
    }

    static boolean isEditorFocused(WebEngine engine) {
        if (engine == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(engine.executeScript(WebEditorCompat.EDITOR_FOCUS_CHECK_SCRIPT));
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    static boolean isRenderedDocumentPdf(WebEngine engine, String location) {
        if (engine == null) {
            return false;
        }
        try {
            Object contentType = engine.executeScript(
                    "document && document.contentType ? String(document.contentType) : ''");
            if ((contentType instanceof String s) && WebPdfLoader.isPdfMimeType(s)) {
                return true;
            }
            if (WebPdfLoader.hasPdfUrlExtension(location)) {
                Object pdfInDom = engine.executeScript(
                        "Boolean(document && ((document.querySelector && document.querySelector(\"embed[type='application/pdf'], object[type='application/pdf']\")) || (document.body && typeof document.body.innerText === 'string' && document.body.innerText.trim().indexOf('%PDF-') === 0)))");
                return Boolean.TRUE.equals(pdfInDom);
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }
}
