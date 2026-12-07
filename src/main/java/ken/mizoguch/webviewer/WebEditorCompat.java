package ken.mizoguch.webviewer;

import com.google.gson.Gson;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

/**
 * Compatibility helpers and JavaScript shims for running unmodified web code editors
 * (such as standard Ace Editor) inside JavaFX {@code WebView}.
 */
final class WebEditorCompat {

    static final int MAX_CLIPBOARD_CHARS = 16 * 1024 * 1024;
    static final int MAX_DROPPED_FILES = 16;
    static final long MAX_DROPPED_FILE_BYTES = 16L * 1024L * 1024L;
    static final long MAX_TOTAL_DROPPED_BYTES = 32L * 1024L * 1024L;

    private static final int FILE_READ_BUFFER_SIZE = 8192;
    private static final Gson GSON = new Gson();
    private static final Map<String, String> EXTENSION_MIME_TYPES = Map.ofEntries(
            Map.entry("js", "text/javascript"),
            Map.entry("mjs", "text/javascript"),
            Map.entry("json", "application/json"),
            Map.entry("html", "text/html"),
            Map.entry("htm", "text/html"),
            Map.entry("css", "text/css"),
            Map.entry("xml", "application/xml"),
            Map.entry("svg", "image/svg+xml"),
            Map.entry("txt", "text/plain"),
            Map.entry("md", "text/plain"),
            Map.entry("java", "text/plain"),
            Map.entry("py", "text/plain"),
            Map.entry("c", "text/plain"),
            Map.entry("h", "text/plain"),
            Map.entry("cpp", "text/plain"),
            Map.entry("ts", "text/plain"),
            Map.entry("tsx", "text/plain"),
            Map.entry("jsx", "text/plain"),
            Map.entry("yml", "text/plain"),
            Map.entry("yaml", "text/plain"),
            Map.entry("sh", "text/plain"),
            Map.entry("sql", "text/plain"),
            Map.entry("csv", "text/plain"),
            Map.entry("properties", "text/plain"),
            Map.entry("ini", "text/plain"),
            Map.entry("log", "text/plain"));

    static final String EDITOR_FOCUS_CHECK_SCRIPT = """
            (function () {
                var el = document.activeElement;
                return Boolean(el && typeof el.closest === 'function'
                        && el.closest('.ace_editor, .ace_search, .CodeMirror, .monaco-editor'));
            })()
            """;

    static final String COMPAT_SHIM_FACTORY_SCRIPT = """
            (function (bridge, trustedPage) {
                if (window.__decotofuCompatInstalled) {
                    return null;
                }
                window.__decotofuCompatInstalled = true;

                // 1. Clipboard compatibility for JavaFX WebView:
                //    WebKit Java port clears the system clipboard with writePlainText(null)
                //    when a JS copy/cut handler calls clipboardData.setData() + preventDefault(),
                //    and paste clipboardData.getData('text/plain') may return an empty string.
                try {
                    if (typeof ClipboardEvent === 'function' && typeof DataTransfer === 'function') {
                        var cdDesc = Object.getOwnPropertyDescriptor(ClipboardEvent.prototype, 'clipboardData');
                        var origSetData = DataTransfer.prototype.setData;
                        var origGetData = DataTransfer.prototype.getData;
                        var origClearData = DataTransfer.prototype.clearData;

                        if (cdDesc && typeof cdDesc.get === 'function'
                                && typeof origSetData === 'function'
                                && typeof origGetData === 'function') {
                            var dtToEvent = new WeakMap();
                            Object.defineProperty(ClipboardEvent.prototype, 'clipboardData', {
                                configurable: true,
                                enumerable: true,
                                get: function () {
                                    var dt = cdDesc.get.call(this);
                                    if (dt) {
                                        dtToEvent.set(dt, this);
                                    }
                                    return dt;
                                }
                            });

                            if (trustedPage && bridge) {
                                var eventState = new WeakMap();
                                var cancelIfNotPrevented = function (ev) {
                                    var st = eventState.get(ev);
                                    if (st && st.hasWrite && !ev.defaultPrevented) {
                                        bridge.cancelPendingWrite();
                                    }
                                };
                                window.addEventListener('copy', cancelIfNotPrevented, false);
                                window.addEventListener('cut', cancelIfNotPrevented, false);

                                DataTransfer.prototype.setData = function (type, data) {
                                    var ret = origSetData.apply(this, arguments);
                                    var ev = dtToEvent.get(this);
                                    if (ev && ev.isTrusted === true && ev.eventPhase !== 0
                                            && (ev.type === 'copy' || ev.type === 'cut')) {
                                        var st = eventState.get(ev);
                                        if (!st) {
                                            st = { plain: null, html: null, hasWrite: false };
                                            eventState.set(ev, st);
                                        }
                                        var t = String(type || '').toLowerCase();
                                        if (t === 'text/plain' || t === 'text') {
                                            st.plain = String(data);
                                            st.hasWrite = true;
                                            bridge.writeClipboard(st.plain, st.html);
                                        } else if (t === 'text/html') {
                                            st.html = String(data);
                                            st.hasWrite = true;
                                            bridge.writeClipboard(st.plain, st.html);
                                        }
                                    }
                                    return ret;
                                };

                                if (typeof origClearData === 'function') {
                                    DataTransfer.prototype.clearData = function (type) {
                                        var ret = origClearData.apply(this, arguments);
                                        var ev = dtToEvent.get(this);
                                        if (ev && ev.isTrusted === true && ev.eventPhase !== 0
                                                && (ev.type === 'copy' || ev.type === 'cut')) {
                                            var st = eventState.get(ev);
                                            if (st && st.hasWrite) {
                                                if (arguments.length === 0 || type == null || type === '') {
                                                    st.plain = null;
                                                    st.html = null;
                                                } else {
                                                    var t = String(type).toLowerCase();
                                                    if (t === 'text/plain' || t === 'text') {
                                                        st.plain = null;
                                                    } else if (t === 'text/html') {
                                                        st.html = null;
                                                    }
                                                }
                                                if (st.plain === null && st.html === null) {
                                                    st.hasWrite = false;
                                                    bridge.cancelPendingWrite();
                                                } else {
                                                    bridge.writeClipboard(st.plain, st.html);
                                                }
                                            }
                                        }
                                        return ret;
                                    };
                                }

                                DataTransfer.prototype.getData = function (type) {
                                    var nativeVal = origGetData.apply(this, arguments);
                                    var ev = dtToEvent.get(this);
                                    if (ev && ev.isTrusted === true && ev.eventPhase !== 0 && ev.type === 'paste') {
                                        var t = String(type || '').toLowerCase();
                                        if (t === 'text/plain' || t === 'text') {
                                            var bridged = bridge.readText();
                                            if (typeof bridged === 'string') {
                                                return bridged;
                                            }
                                        } else if (t === 'text/html') {
                                            var bridgedHtml = bridge.readHtml();
                                            if (typeof bridgedHtml === 'string') {
                                                return bridgedHtml;
                                            }
                                        }
                                    }
                                    return nativeVal;
                                };
                            } else {
                                // Untrusted pages do not receive a clipboard bridge; return false on
                                // copy/cut setData and undefined on empty paste getData so editors
                                // such as standard Ace fall back to native textarea copy/paste.
                                DataTransfer.prototype.setData = function (type, data) {
                                    var ev = dtToEvent.get(this);
                                    if (ev && ev.isTrusted === true && ev.eventPhase !== 0
                                            && (ev.type === 'copy' || ev.type === 'cut')) {
                                        return false;
                                    }
                                    return origSetData.apply(this, arguments);
                                };
                                DataTransfer.prototype.getData = function (type) {
                                    var nativeVal = origGetData.apply(this, arguments);
                                    var ev = dtToEvent.get(this);
                                    if (!nativeVal && ev && ev.isTrusted === true && ev.eventPhase !== 0
                                            && ev.type === 'paste') {
                                        return undefined;
                                    }
                                    return nativeVal;
                                };
                            }
                        }
                    }
                } catch (ignored) {}

                // 2. Internal drag-and-drop effectAllowed preservation:
                //    JavaFX WebView collapses TransferMode.ANY into effectAllowed='copy'
                //    during dragenter/dragover, turning internal text moves into copies.
                try {
                    if (typeof DataTransfer === 'function') {
                        var eaDesc = Object.getOwnPropertyDescriptor(DataTransfer.prototype, 'effectAllowed');
                        if (eaDesc && typeof eaDesc.get === 'function' && typeof eaDesc.set === 'function') {
                            var internalDrag = false;
                            var internalEffectAllowed = null;
                            var resetInternalDrag = function () {
                                internalDrag = false;
                                internalEffectAllowed = null;
                            };
                            window.addEventListener('dragstart', function () {
                                internalDrag = true;
                                internalEffectAllowed = null;
                            }, true);
                            window.addEventListener('dragstart', function (e) {
                                if (e.defaultPrevented) {
                                    resetInternalDrag();
                                    return;
                                }
                                if (internalDrag && !internalEffectAllowed && e.dataTransfer) {
                                    internalEffectAllowed = eaDesc.get.call(e.dataTransfer);
                                }
                            }, false);
                            window.addEventListener('dragend', resetInternalDrag, true);
                            window.addEventListener('mousedown', resetInternalDrag, true);

                            Object.defineProperty(DataTransfer.prototype, 'effectAllowed', {
                                configurable: true,
                                enumerable: true,
                                get: function () {
                                    var val = eaDesc.get.call(this);
                                    if (internalDrag && internalEffectAllowed && val === 'copy') {
                                        return internalEffectAllowed;
                                    }
                                    return val;
                                },
                                set: function (val) {
                                    var res = eaDesc.set.call(this, val);
                                    if (internalDrag) {
                                        internalEffectAllowed = eaDesc.get.call(this);
                                    }
                                    return res;
                                }
                            });
                        }
                    }
                } catch (ignored) {}

                // 3. OS file-drop dispatcher (returned only as a private handle to Java host).
                var lastDropTarget = null;
                function createFileDataTransfer(fileList, itemList) {
                    return {
                        types: ['Files'],
                        files: fileList,
                        items: itemList,
                        dropEffect: 'copy',
                        effectAllowed: 'copy',
                        getData: function () { return ''; },
                        setData: function () {},
                        clearData: function () {}
                    };
                }
                function resolveDropTarget(clientX, clientY, fallback) {
                    var el = null;
                    if (typeof document.elementFromPoint === 'function') {
                        el = document.elementFromPoint(clientX, clientY);
                    }
                    return el || fallback || document.body || document.documentElement;
                }
                function dispatchDragEvent(target, type, clientX, clientY, dataTransfer) {
                    if (!target || typeof DragEvent !== 'function') {
                        return false;
                    }
                    var ev = new DragEvent(type, {
                        bubbles: true,
                        cancelable: true,
                        clientX: clientX,
                        clientY: clientY
                    });
                    Object.defineProperty(ev, 'dataTransfer', {
                        configurable: true,
                        enumerable: true,
                        value: dataTransfer
                    });
                    target.dispatchEvent(ev);
                    return Boolean(ev.defaultPrevented);
                }

                return {
                    dispatchFileDrag: function (kind, clientX, clientY) {
                        if (!trustedPage) {
                            return false;
                        }
                        var emptyList = [];
                        emptyList.item = function () { return null; };
                        var dt = createFileDataTransfer(emptyList, []);
                        if (kind === 'leave') {
                            if (lastDropTarget) {
                                dispatchDragEvent(lastDropTarget, 'dragleave', clientX, clientY, dt);
                                lastDropTarget = null;
                            }
                            return false;
                        }
                        var target = resolveDropTarget(clientX, clientY, null);
                        if (!target) {
                            return false;
                        }
                        var prevented = false;
                        if (target !== lastDropTarget) {
                            if (lastDropTarget) {
                                dispatchDragEvent(lastDropTarget, 'dragleave', clientX, clientY, dt);
                            }
                            lastDropTarget = target;
                            if (dispatchDragEvent(target, 'dragenter', clientX, clientY, dt)) {
                                prevented = true;
                            }
                        }
                        if (kind === 'over') {
                            if (dispatchDragEvent(target, 'dragover', clientX, clientY, dt)) {
                                prevented = true;
                            }
                        }
                        return prevented;
                    },
                    dispatchFileDrop: function (clientX, clientY, filesJson) {
                        var target = resolveDropTarget(clientX, clientY, lastDropTarget);
                        lastDropTarget = null;
                        if (!trustedPage || !target || typeof File !== 'function') {
                            return false;
                        }
                        var specs = JSON.parse(String(filesJson || '[]'));
                        var fileList = [];
                        var itemList = [];
                        for (var i = 0; i < specs.length; i++) {
                            var spec = specs[i];
                            if (!spec) {
                                continue;
                            }
                            var bin = atob(String(spec.base64 || ''));
                            var bytes = new Uint8Array(bin.length);
                            for (var j = 0; j < bin.length; j++) {
                                bytes[j] = bin.charCodeAt(j);
                            }
                            var file = new File([bytes], String(spec.name || 'file'), {
                                type: String(spec.mimeType || 'application/octet-stream'),
                                lastModified: typeof spec.lastModified === 'number' ? spec.lastModified : Date.now()
                            });
                            fileList.push(file);
                            itemList.push({
                                kind: 'file',
                                type: file.type,
                                getAsFile: (function (f) {
                                    return function () { return f; };
                                })(file)
                            });
                        }
                        if (fileList.length === 0) {
                            return false;
                        }
                        fileList.item = function (index) {
                            return (index >= 0 && index < fileList.length) ? fileList[index] : null;
                        };
                        var dt = createFileDataTransfer(fileList, itemList);
                        return dispatchDragEvent(target, 'drop', clientX, clientY, dt);
                    }
                };
            })
            """;

    interface SystemClipboard {

        String getString();

        String getHtml();

        void setContent(String plainText, String htmlText);
    }

    static SystemClipboard fxSystemClipboard() {
        return new SystemClipboard() {
            @Override
            public String getString() {
                return Clipboard.getSystemClipboard().getString();
            }

            @Override
            public String getHtml() {
                return Clipboard.getSystemClipboard().getHtml();
            }

            @Override
            public void setContent(String plainText, String htmlText) {
                ClipboardContent content = new ClipboardContent();
                if (plainText != null) {
                    content.putString(plainText);
                }
                if (htmlText != null) {
                    content.putHtml(htmlText);
                }
                if (!content.isEmpty()) {
                    Clipboard.getSystemClipboard().setContent(content);
                }
            }
        };
    }

    private record PendingWrite(long seq, String plainText, String htmlText) {
    }

    /**
     * Coordinates deferred writes to the system clipboard so they execute after WebKit's
     * synchronous {@code WCPasteboard.writePlainText(null)} during prevented copy/cut events.
     */
    static final class ClipboardCoordinator {

        private final Object lock_ = new Object();
        private final SystemClipboard clipboard_;
        private final Consumer<Runnable> deferTask_;
        private final AtomicLong sequence_ = new AtomicLong(0);
        private PendingWrite pendingWrite_;

        ClipboardCoordinator(SystemClipboard clipboard, Consumer<Runnable> deferTask) {
            this.clipboard_ = Objects.requireNonNull(clipboard, "clipboard");
            this.deferTask_ = Objects.requireNonNull(deferTask, "deferTask");
        }

        boolean scheduleWrite(String plainText, String htmlText) {
            if ((plainText == null) && (htmlText == null)) {
                return false;
            }
            if (((plainText != null) && (plainText.length() > MAX_CLIPBOARD_CHARS))
                    || ((htmlText != null) && (htmlText.length() > MAX_CLIPBOARD_CHARS))) {
                return false;
            }
            long seq;
            synchronized (lock_) {
                seq = sequence_.incrementAndGet();
                pendingWrite_ = new PendingWrite(seq, plainText, htmlText);
            }
            deferTask_.accept(() -> flush(seq));
            return true;
        }

        void cancelPendingWrite() {
            synchronized (lock_) {
                sequence_.incrementAndGet();
                pendingWrite_ = null;
            }
        }

        void clear() {
            cancelPendingWrite();
        }

        String readText() {
            PendingWrite pending;
            synchronized (lock_) {
                pending = pendingWrite_;
            }
            if ((pending != null) && (pending.plainText() != null)) {
                return pending.plainText();
            }
            try {
                return clipboard_.getString();
            } catch (RuntimeException ignored) {
                return null;
            }
        }

        String readHtml() {
            PendingWrite pending;
            synchronized (lock_) {
                pending = pendingWrite_;
            }
            if ((pending != null) && (pending.htmlText() != null)) {
                return pending.htmlText();
            }
            try {
                return clipboard_.getHtml();
            } catch (RuntimeException ignored) {
                return null;
            }
        }

        private void flush(long seq) {
            PendingWrite target;
            synchronized (lock_) {
                PendingWrite current = pendingWrite_;
                if ((current == null) || (current.seq() != seq)) {
                    return;
                }
                target = current;
            }
            try {
                clipboard_.setContent(target.plainText(), target.htmlText());
            } catch (RuntimeException ignored) {
            } finally {
                synchronized (lock_) {
                    if ((pendingWrite_ != null) && (pendingWrite_.seq() == seq)) {
                        pendingWrite_ = null;
                    }
                }
            }
        }
    }

    record DroppedFilePayload(String name, String mimeType, long lastModified, String base64) {
    }

    record PreparedDrop(List<DroppedFilePayload> files, List<String> skippedReasons) {
    }

    private WebEditorCompat() {
    }

    static double toClientCoord(double localCoord, double zoom) {
        if (!Double.isFinite(localCoord)) {
            return 0.0;
        }
        double scale = (Double.isFinite(zoom) && (zoom > 0.0)) ? zoom : 1.0;
        return localCoord / scale;
    }

    static PreparedDrop prepareDroppedFiles(List<File> files) {
        return prepareDroppedFiles(files, MAX_DROPPED_FILES, MAX_DROPPED_FILE_BYTES, MAX_TOTAL_DROPPED_BYTES);
    }

    static PreparedDrop prepareDroppedFiles(
            List<File> files,
            int maxFiles,
            long maxFileBytes,
            long maxTotalBytes) {
        if ((files == null) || files.isEmpty() || (maxFiles <= 0) || (maxFileBytes < 0L) || (maxTotalBytes < 0L)) {
            return new PreparedDrop(List.of(), List.of());
        }
        List<DroppedFilePayload> payloads = new ArrayList<>();
        List<String> skippedReasons = new ArrayList<>();
        long totalBytes = 0L;
        int limit = Math.min(files.size(), maxFiles);
        if (files.size() > maxFiles) {
            skippedReasons.add("Dropped file count (" + files.size()
                    + ") exceeded limit of " + maxFiles + "; extra files were skipped.");
        }
        for (int i = 0; i < limit; i++) {
            File file = files.get(i);
            if (file == null) {
                skippedReasons.add("Skipped null file entry in dropped files.");
                continue;
            }
            Path path;
            try {
                path = file.toPath();
            } catch (InvalidPathException ex) {
                skippedReasons.add("Skipped invalid file path: " + ex.getMessage());
                continue;
            }
            String name = (path.getFileName() != null) ? path.getFileName().toString() : file.getName();
            if ((name == null) || name.isEmpty()) {
                name = "file";
            }
            if (!Files.isRegularFile(path)) {
                skippedReasons.add("Skipped non-regular file: " + name);
                continue;
            }
            if (!Files.isReadable(path)) {
                skippedReasons.add("Skipped unreadable file: " + name);
                continue;
            }
            try {
                long declaredSize = Files.size(path);
                if (declaredSize > maxFileBytes) {
                    skippedReasons.add("Skipped dropped file exceeding single-file size limit ("
                            + declaredSize + " bytes): " + name);
                    continue;
                }
                long remainingBudget = maxTotalBytes - totalBytes;
                if (declaredSize > remainingBudget) {
                    skippedReasons.add("Skipped dropped file exceeding total drop size limit: " + name);
                    continue;
                }
                long effectiveMax = Math.min(maxFileBytes, remainingBudget);
                byte[] bytes = readBoundedBytes(path, effectiveMax);
                if (bytes == null) {
                    skippedReasons.add("Skipped dropped file exceeding size limit while reading: " + name);
                    continue;
                }
                totalBytes += bytes.length;
                String mimeType = detectMimeType(path, name);
                long lastModified = Files.getLastModifiedTime(path).toMillis();
                String base64 = Base64.getEncoder().encodeToString(bytes);
                payloads.add(new DroppedFilePayload(name, mimeType, lastModified, base64));
            } catch (IOException ex) {
                skippedReasons.add("Failed to read dropped file " + name + ": " + ex.getMessage());
            }
        }
        return new PreparedDrop(Collections.unmodifiableList(payloads), Collections.unmodifiableList(skippedReasons));
    }

    static String toDroppedFilesJson(List<DroppedFilePayload> files) {
        return GSON.toJson((files != null) ? files : List.of());
    }

    static String detectMimeType(Path path, String fileName) {
        if (path != null) {
            try {
                String probed = Files.probeContentType(path);
                if ((probed != null) && !probed.isBlank()) {
                    return probed;
                }
            } catch (IOException ignored) {
            }
        }
        if (fileName != null) {
            int dot = fileName.lastIndexOf('.');
            if ((dot >= 0) && (dot < (fileName.length() - 1))) {
                String ext = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
                String mapped = EXTENSION_MIME_TYPES.get(ext);
                if (mapped != null) {
                    return mapped;
                }
            }
        }
        return "application/octet-stream";
    }

    private static byte[] readBoundedBytes(Path path, long maxBytes) throws IOException {
        if (maxBytes < 0L) {
            return null;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[FILE_READ_BUFFER_SIZE];
        long total = 0L;
        try (InputStream in = Files.newInputStream(path)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    return null;
                }
                out.write(buffer, 0, read);
            }
        }
        return out.toByteArray();
    }
}
