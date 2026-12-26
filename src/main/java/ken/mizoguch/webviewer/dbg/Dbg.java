package ken.mizoguch.webviewer.dbg;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.web.WebEngine;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import ken.mizoguch.webviewer.plugin.WebAutoDebugBridge;
import ken.mizoguch.webviewer.plugin.WebViewerDebugHost;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;
import netscape.javascript.JSObject;

/**
 * Built-in WebViewer debugger &amp; DevTools panel ({@code window.dbg}): captures console messages,
 * uncaught page errors/rejections, and XHR/fetch traffic, exposes DOM/Styles/Sources/Storage
 * inspection, legacy Firebug Lite injection, and WebAuto automation session debugging via
 * {@link WebViewerDebugHost} / {@link WebAutoDebugBridge}.
 *
 * <p>DevTools and agent assets are unpacked into a private per-session directory and deleted when
 * the host closes this plug-in.
 *
 * @author mizoguch-ken
 */
public final class Dbg implements WebViewerPlugin, WebViewerDebugHost {

    private static final String FUNCTION_NAME = "dbg";
    private static final Set<String> ALLOWED_WORKS = Set.of(
            "page", "children", "node", "styles", "setAttr", "delAttr", "setText", "removeNode",
            "setStyle", "setHtml", "insertChild", "html", "search", "scripts", "scriptText",
            "sheets", "sheetText", "storage", "writeStorage", "readValue", "writeSource",
            "find", "cookies", "writeCookie", "highlight", "unhighlight", "inspect",
            "scrollIntoView", "exec", "netText", "netFiles", "info", "probe", "unhook",
            "selectors", "testSelector", "record");
    private static final long MAX_WORKFLOW_IMPORT_BYTES = 8L * 1024L * 1024L;
    private static final Pattern UNSAFE_FILENAME_CHARS = Pattern.compile("[\\\\/:*?\"<>|]+");

    /**
     * the tree of the archive which holds Firebug Lite
     */
    private static final String FIREBUG_TREE = "firebug-lite";

    /**
     * the tree of the archive which holds the panel of the plug-in, the agent of the
     * page, the page of the test of the plug-in and the page which probes the engine of the page
     */
    static final String DBG_TREE = "dbg";

    /**
     * the directory of the tree which holds the file of Firebug Lite
     */
    private static final String FIREBUG_BUILD = "build";

    private volatile WebViewerPlugin webViewer_;
    private volatile boolean isConsoleOut_;
    private volatile boolean isHook_;
    private volatile boolean isFirebug_;

    private final Bridge bridge_ = new Bridge(this);
    private final Agent agent_ = new Agent(this);
    private final DevTools devTools_ = new DevTools(this, bridge_);
    private final PageJsApi jsApi_ = new PageJsApi();
    private final PanelJsApi panelJsApi_ = new PanelJsApi();
    private final AgentUpBridge agentUpBridge_ = new AgentUpBridge();
    private final Object webAutoLock_ = new Object();

    private Path filesDir_;
    private boolean isFilesWritten_;
    private boolean isFirebugWritten_;
    private static volatile String cachedVersion_;
    private volatile String lastError_;
    private volatile WebAutoDebugBridge webAutoOverride_;
    private volatile long attachEpoch_;
    private volatile String attachedSessionId_;
    private volatile String attachedUrl_;
    private volatile AutoCloseable attachedDebugHandle_;
    private volatile AutoCloseable webAutoEventHandle_;
    private volatile boolean recording_;
    private volatile String pendingInitialTab_;

    /**
     * Minimal closure-scoped bridge bound transiently during agent installation so inspected pages
     * (including untrusted origins when DevTools is opened manually) can upload telemetry without
     * exposing {@code window.dbg}.
     */
    public final class AgentUpBridge {

        private AgentUpBridge() {
        }

        public void up(String kind, String json) {
            Dbg.this.up(kind, json);
        }
    }

    /**
     * Restricted JavaScript API facade bound to {@code window.dbg} inside trusted WebViewer pages.
     */
    public final class PageJsApi {

        private PageJsApi() {
        }

        public void licenses() {
            Dbg.this.licenses();
        }

        public void firebug() throws IOException {
            Dbg.this.firebug();
        }

        public void devtools() {
            Dbg.this.devtools();
        }

        public void devtoolsClose() {
            Dbg.this.devtoolsClose();
        }

        public boolean isDevtools() {
            return Dbg.this.isDevtools();
        }

        public void setConsoleHook(boolean state) {
            Dbg.this.setConsoleHook(state);
        }

        public boolean isConsoleHook() {
            return Dbg.this.isConsoleHook();
        }

        public String journal(String kind, String limit) {
            return Dbg.this.journal(kind, limit);
        }

        public String cmd(String name, String arguments) {
            return Dbg.this.cmd(name, arguments);
        }

        public void up(String kind, String json) {
            Dbg.this.up(kind, json);
        }

        public void clear() {
            Dbg.this.clear();
        }

        public void clearConsole() {
            Dbg.this.clearConsole();
        }

        public void clearNetwork() {
            Dbg.this.clearNetwork();
        }

        public boolean copyText(String text) {
            return Dbg.this.copyText(text);
        }

        public String save(String kind, String file) {
            return Dbg.this.save(kind, file);
        }

        public String exportJournal(String kind) {
            return Dbg.this.exportJournal(kind);
        }

        public String version() {
            return Dbg.this.version();
        }

        public void setConsoleOut(boolean state) {
            Dbg.this.setConsoleOut(state);
        }

        public boolean isConsoleOut() {
            return Dbg.this.isConsoleOut();
        }

        public void debug(String value) {
            Dbg.this.debug(value);
        }

        public void info(String value) {
            Dbg.this.info(value);
        }

        public void log(String value) {
            Dbg.this.log(value);
        }

        public void error(String value) {
            Dbg.this.error(value);
        }

        public void warn(String value) {
            Dbg.this.warn(value);
        }

        public String lastError() {
            return Dbg.this.lastError();
        }

        public String status() {
            return Dbg.this.status();
        }

        public String attachWebAuto(String sessionId) {
            return Dbg.this.attachWebAuto(sessionId);
        }

        public boolean detachWebAuto() {
            return Dbg.this.detachWebAuto();
        }

        public String attachedSession() {
            return Dbg.this.attachedSession();
        }
    }

    /**
     * Dedicated restricted bridge bound to {@code window.dbg} inside the DevTools panel itself.
     */
    public final class PanelJsApi {

        private PanelJsApi() {
        }

        public void licenses() {
            Dbg.this.licenses();
        }

        public String cmd(String name, String arguments) {
            return Dbg.this.cmd(name, arguments);
        }

        public String journal(String kind, String limit) {
            return Dbg.this.journal(kind, limit);
        }

        public String save(String kind, String file) {
            return Dbg.this.save(kind, file);
        }

        public String exportJournal(String kind) {
            return Dbg.this.exportJournal(kind);
        }

        public void clear() {
            Dbg.this.clear();
        }

        public void clearConsole() {
            Dbg.this.clearConsole();
        }

        public void clearNetwork() {
            Dbg.this.clearNetwork();
        }

        public boolean copyText(String text) {
            return Dbg.this.copyText(text);
        }

        public String version() {
            return Dbg.this.version();
        }

        public String theme() {
            return devTools_.effectiveTheme();
        }

        public void setTheme(String theme) {
            Dbg.this.setTheme(theme);
        }

        public boolean webautoAvailable() {
            return Dbg.this.webautoAvailable();
        }

        public String webautoSessions() {
            return Dbg.this.webautoSessions();
        }

        public String webautoDetectBrowsers() {
            return Dbg.this.webautoDetectBrowsers();
        }

        public String webautoCreateSession(String configJson) {
            return Dbg.this.webautoCreateSession(configJson);
        }

        public boolean webautoCloseSession(String sessionId) {
            return Dbg.this.webautoCloseSession(sessionId);
        }

        public boolean webautoShowSession(String sessionId) {
            return Dbg.this.webautoShowSession(sessionId);
        }

        public boolean webautoHideSession(String sessionId) {
            return Dbg.this.webautoHideSession(sessionId);
        }

        public String webautoAttach(String sessionId) {
            return Dbg.this.attachWebAuto(sessionId);
        }

        public String webautoNavigate(String sessionId, String url) {
            return Dbg.this.webautoNavigate(sessionId, url);
        }

        public String webautoReload(String sessionId) {
            return Dbg.this.webautoReload(sessionId);
        }

        public String webautoBack(String sessionId) {
            return Dbg.this.webautoBack(sessionId);
        }

        public String webautoForward(String sessionId) {
            return Dbg.this.webautoForward(sessionId);
        }

        public String webautoSetRecording(boolean active) {
            return Dbg.this.webautoSetRecording(active);
        }

        public String webautoValidate(String workflowJson) {
            return Dbg.this.webautoValidate(workflowJson);
        }

        public String webautoRunWorkflow(String sessionId, String workflowJson, String optionsJson) {
            return Dbg.this.webautoRunWorkflow(sessionId, workflowJson, optionsJson);
        }

        public String webautoRunStep(String sessionId, String stepJson, String varsJson) {
            return Dbg.this.webautoRunStep(sessionId, stepJson, varsJson);
        }

        public String webautoSnapshot(String sessionId, String optionsJson) {
            return Dbg.this.webautoSnapshot(sessionId, optionsJson);
        }

        public String webautoTestTarget(String sessionId, String target, boolean highlight) {
            return Dbg.this.webautoTestTarget(sessionId, target, highlight);
        }

        public boolean webautoCancelTask(String taskId) {
            return Dbg.this.webautoCancelTask(taskId);
        }

        public int webautoCancelSession(String sessionId) {
            return Dbg.this.webautoCancelSession(sessionId);
        }

        public boolean webautoConfirm(String confirmId, boolean approved) {
            return Dbg.this.webautoConfirm(confirmId, approved);
        }

        public String webautoTaskStatus(String taskId) {
            return Dbg.this.webautoTaskStatus(taskId);
        }

        public String webautoTaskResult(String taskId) {
            return Dbg.this.webautoTaskResult(taskId);
        }

        public String exportWorkflow(String content, String suggestedName) {
            return Dbg.this.exportWorkflow(content, suggestedName);
        }

        public String importWorkflow() {
            return Dbg.this.importWorkflow();
        }
    }

    /**
     * the page and the window of the test of the plug-in, kept when the plug-in is not loaded by a
     * WebViewer, as when run standalone via {@link #main(String[])}
     */
    private WebEngine localEngine_;
    private Stage localStage_;

    public Dbg() {
        isConsoleOut_ = false;
        isHook_ = false;
        isFirebug_ = false;
        filesDir_ = null;
        isFilesWritten_ = false;
    }

    /**
     * show the licenses of the third-party libraries bundled with this debugger
     */
    public void licenses() {
        new Licenses().show(this);
    }

    /**
     * @return the most recent error logged by this plug-in, or null
     */
    public String lastError() {
        return lastError_;
    }

    /**
     * @return runtime status snapshot JSON for the debugger plug-in
     */
    public String status() {
        Journal journal = bridge_.journal();
        String err = lastError_;
        return "{" + Json.field("devtools", devTools_.isOpen())
                + "," + Json.field("hook", isHook_)
                + "," + Json.field("consoleOut", isConsoleOut_)
                + "," + Json.field("firebug", isFirebug_)
                + "," + Json.field("consoleCount", journal.size(Journal.CONSOLE))
                + "," + Json.field("networkCount", journal.size(Journal.NETWORK))
                + "," + Json.field("dropped", journal.dropped())
                + "," + Json.field("version", version())
                + "," + Json.field("theme", devTools_.effectiveTheme())
                + "," + Json.nullableField("attachedSession", attachedSessionId_)
                + "," + Json.nullableField("lastError", err)
                + "}";
    }

    /**
     * updates the DevTools panel visual theme ({@code "light"} or {@code "dark"})
     *
     * @param theme requested theme identifier
     */
    public void setTheme(String theme) {
        devTools_.applyTheme(theme);
        bridge_.send("dbgUi.theme", "{\"theme\":" + Json.string(devTools_.effectiveTheme()) + "}");
    }

    /**
     * show the debugger of the page kept in the archive : Firebug Lite is an other
     * debugger than the panel of the plug-in, which reads less of the page ; the page keeps
     * calling it, so the plug-in writes it again when the page is loaded again
     */
    public void firebug() throws IOException {
        isFirebug_ = true;
        injectFirebug();
    }

    /**
     * write the script tag of Firebug Lite in the page
     *
     * @throws java.io.IOException when the files of the plug-in can not be written
     */
    private void injectFirebug() throws IOException {
        final Path local = firebugFiles().resolve(FIREBUG_TREE);
        final String build = local.resolve(FIREBUG_BUILD).toUri().toString();
        final String base = local.toUri().toString();

        runLaterFx(() -> {
            WebEngine webEngine = pageEngine();

            if (webEngine == null) {
                return;
            }
            try {
                webEngine.executeScript(
                        "if(!document.getElementById('FirebugLite')){"
                                + "E=document['createElement'+'NS']&&document.documentElement.namespaceURI;"
                                + "E=E?document['createElement'+'NS'](E,'script'):document['createElement']('script');"
                                + "E['setAttribute']('id','FirebugLite');"
                                + "E['setAttribute']('src','"
                                + DbgSupport.quoteScript(build)
                                + "' + 'firebug-lite-beta.js'+'#startOpened');"
                                + "E['setAttribute']('FirebugLite','4');"
                                + "(document['getElementsByTagName']('head')[0]||document['getElementsByTagName']('body')[0]).appendChild(E);"
                                + "E=new Image;"
                                + "E['setAttribute']('src','" + DbgSupport.quoteScript(base) + "'+'#startOpened');"
                                + "}");
            } catch (RuntimeException ex) {
                writeStackTrace(FUNCTION_NAME, ex);
            }
        });
    }

    /**
     * show the panel of the plug-in : the console, the elements, the sources, the requests and the
     * storage of the page. The agent of the page is written when the panel is opened, so the panel
     * reads the messages of the page from its opening
     */
    public void devtools() {
        setConsoleHook(true);
        devTools_.open();
    }

    /**
     * close the panel of the plug-in : the plug-in keeps the messages of the page it read, so the
     * panel shows them again when it is opened again
     */
    public void devtoolsClose() {
        devTools_.close();
    }

    /**
     * the panel of the plug-in
     *
     * @return true when the panel of the plug-in is open
     */
    public boolean isDevtools() {
        return devTools_.isOpen();
    }

    /**
     * read the messages of the page : the console of the page, the errors of the page and the
     * requests of the page are read by the agent the plug-in writes in the page
     *
     * @param state state of the hook of the page
     */
    public void setConsoleHook(boolean state) {
        isHook_ = state;
        if (state) {
            agent_.install();
        } else {
            agent_.remove();
        }
    }

    /**
     * the messages of the page
     *
     * @return true when the plug-in reads the console, the errors and the requests of the page
     */
    public boolean isConsoleHook() {
        return isHook_;
    }

    /**
     * Refreshes DevTools inspection when an untrusted origin finishes loading while the user
     * manually has the DevTools panel open, installing only the closure-scoped agent telemetry
     * bridge without injecting Firebug or binding {@code window.dbg}.
     */
    public void onUntrustedPageLoaded() {
        if (!devTools_.isOpen()) {
            return;
        }
        if (isHook_) {
            agent_.install();
        }
        bridge_.send("dbgUi.state", panelState());
    }

    /**
     * the messages of the page kept for the panel, oldest first, as a json array : the panel reads
     * them when it is opened, after the page wrote them already
     *
     * @param kind kind of the messages, network for the requests of the page, console else
     * @param limit maximum number of the messages, the last ones are kept
     * @return a json array of the messages of the page
     */
    public String journal(String kind, String limit) {
        Journal journal = bridge_.journal();

        if (Journal.NETWORK.equals(kind)) {
            return journal.entries(Journal.NETWORK, Journal.limit(limit, Journal.NETWORK_MAX));
        }
        return journal.entries(Journal.CONSOLE, Journal.limit(limit, Journal.CONSOLE_MAX));
    }

    /**
     * a work the panel of the plug-in asks the page for : the page answers with a message which
     * carries the identifier given back here, because the answer of the page is not ready when
     * this function gives back
     *
     * @param name name of the work of the agent of the page
     * @param arguments arguments of the work, written in json by the panel
     * @return a json object which carries the identifier of the work
     */
    public String cmd(String name, String arguments) {
        String work = scriptFunction(name);

        if ((work == null) || !ALLOWED_WORKS.contains(work)) {
            if (work != null) {
                write(FUNCTION_NAME, DbgSupport.msg(this, "dbg.script.invalidFunctionName"), true);
            }
            return "{\"error\":" + Json.string(DbgSupport.msg(this, "dbg.cmd.incorrectWorkName")) + "}";
        }
        return bridge_.command(work, arguments);
    }

    private String scriptFunction(String func) {
        if ((func == null) || DbgSupport.isValidScriptFunction(func)) {
            return func;
        }
        write(FUNCTION_NAME, DbgSupport.msg(this, "dbg.script.invalidFunctionName"), true);
        return null;
    }

    /**
     * a message the agent of the page sends to the plug-in
     *
     * @param kind kind of the message, written by the agent of the plug-in
     * @param json the message of the page, written in json
     */
    public void up(String kind, String json) {
        bridge_.page(kind, json);
    }

    /**
     * forget the messages of the page kept for the panel
     */
    public void clear() {
        bridge_.journal().clear();
        bridge_.send("dbgUi.clear", "{}");
    }

    /**
     * forget only the console messages kept for the panel
     */
    public void clearConsole() {
        bridge_.journal().clearConsole();
        bridge_.send("dbgUi.clearConsole", "{}");
    }

    /**
     * forget only the network request messages kept for the panel
     */
    public void clearNetwork() {
        bridge_.journal().clearNetwork();
        bridge_.send("dbgUi.clearNetwork", "{}");
    }

    /**
     * copy text to the system clipboard on the JavaFX application thread
     *
     * @param text text to copy
     * @return true when text was accepted, false if null
     */
    public boolean copyText(String text) {
        if (text == null) {
            return false;
        }
        runOnFx(() -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
        });
        return true;
    }

    /**
     * opens a save file dialog to persistently export captured console or network logs as text or JSON
     *
     * @param kind {@code "network"} for network logs, otherwise console logs
     * @return JSON result with {@code file}/{@code count}, {@code {"cancelled":true}}, or {@code {"error":...}}
     */
    public String exportJournal(String kind) {
        if (!Platform.isFxApplicationThread()) {
            return "{" + Json.field("error", DbgSupport.msg(this, "dbg.export.notFxThread")) + "}";
        }
        boolean net = Journal.NETWORK.equals(kind);
        FileChooser chooser = new FileChooser();
        chooser.setTitle(DbgSupport.msg(this, net ? "dbg.export.title.network" : "dbg.export.title.console"));
        chooser.setInitialFileName(net ? "network-log.txt" : "console-log.txt");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(DbgSupport.msg(this, "dbg.export.filter.txt"), "*.txt"),
                new FileChooser.ExtensionFilter(DbgSupport.msg(this, "dbg.export.filter.json"), "*.json"));
        Path root = webPath();
        if ((root != null) && Files.isDirectory(root)) {
            chooser.setInitialDirectory(root.toFile());
        }
        Window owner = devTools_.ownerWindow();
        java.io.File chosen = chooser.showSaveDialog(owner);
        if (chosen == null) {
            return "{" + Json.field("cancelled", true) + "}";
        }
        Path to = chosen.toPath();
        Journal journal = bridge_.journal();
        String journalKind = net ? Journal.NETWORK : Journal.CONSOLE;
        String text = to.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json")
                ? journal.entries(journalKind, net ? Journal.NETWORK_MAX : Journal.CONSOLE_MAX)
                : journal.text(journalKind);
        try {
            Path parent = to.getParent();
            if ((parent != null) && !Files.isDirectory(parent)) {
                Files.createDirectories(parent);
            }
            Files.writeString(to, text, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return "{" + Json.field("error", DbgSupport.msg(this, "dbg.save.writeFailed", to.toString())) + "}";
        }
        return "{" + Json.field("file", to.toString().replace('\\', '/'))
                + "," + Json.field("count", journal.size(journalKind)) + "}";
    }

    /**
     * write the messages of the page the plug-in keeps in a file of the run of the WebViewer, so
     * the user reads them out of the panel : a name which ends with .txt holds the messages as
     * text, an other name holds them in json, as the panel reads them<br>
     * The file is kept in the directory the plug-in wrote for the run and removed when the
     * WebViewer closes the plug-in, so an other user of the computer can not read the page.
     *
     * @param kind kind of the messages, network for the requests of the page, console else
     * @param file name of the file under the directory of the run, journal.json else
     * @return a json object which carries the file the plug-in wrote and the number of the messages
     */
    public String save(String kind, String file) {
        String name = ((file == null) || file.trim().isEmpty()) ? "journal.json" : file.trim();
        Path local;

        try {
            local = files();
        } catch (IOException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return "{" + Json.field("error", DbgSupport.msg(this, "dbg.save.filesUnavailable")) + "}";
        }
        Path to = DbgSupport.resolveSandboxPath(local, name);

        if (to == null) {
            return "{" + Json.field("error", DbgSupport.msg(this, "dbg.save.pathIncorrect", name)) + "}";
        }
        Path normLocal = local.toAbsolutePath().normalize();
        Path normTo = to.toAbsolutePath().normalize();
        Path dbgDir = normLocal.resolve(DBG_TREE).normalize();
        Path firebugDir = normLocal.resolve(FIREBUG_TREE).normalize();
        if (normTo.equals(normLocal)
                || normTo.equals(dbgDir) || normTo.startsWith(dbgDir)
                || normTo.equals(firebugDir) || normTo.startsWith(firebugDir)) {
            return "{" + Json.field("error", DbgSupport.msg(this, "dbg.save.pathIncorrect", name)) + "}";
        }
        boolean net = Journal.NETWORK.equals(kind);
        Journal journal = bridge_.journal();
        String text = name.toLowerCase(Locale.ROOT).endsWith(".txt")
                ? journal.text(net ? Journal.NETWORK : Journal.CONSOLE)
                : journal.entries(net ? Journal.NETWORK : Journal.CONSOLE, net ? Journal.NETWORK_MAX : Journal.CONSOLE_MAX);

        try {
            Path parent = to.getParent();

            if ((parent != null) && !Files.isDirectory(parent)) {
                Files.createDirectories(parent);
            }
            Files.writeString(to, text, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return "{" + Json.field("error", DbgSupport.msg(this, "dbg.save.writeFailed", name)) + "}";
        }
        return "{" + Json.field("file", local.relativize(to).toString().replace('\\', '/'))
                + "," + Json.field("count", journal.size(net ? Journal.NETWORK : Journal.CONSOLE)) + "}";
    }

    /**
     * the version of the plug-in, kept in the manifest of the archive
     *
     * @return the version of the build, dev when unpacked
     */
    public String version() {
        String v = cachedVersion_;
        if (v == null) {
            v = readVersion();
            cachedVersion_ = v;
        }
        return v;
    }

    private static String readVersion() {
        Package pack = Dbg.class.getPackage();
        String version = (pack == null) ? null : pack.getImplementationVersion();
        if (version != null) {
            return version;
        }
        try {
            Path jar = Path.of(Dbg.class.getProtectionDomain().getCodeSource().getLocation().toURI());

            if (!Files.isDirectory(jar)) {
                try (JarFile jarFile = new JarFile(jar.toFile())) {
                    Manifest manifest = jarFile.getManifest();
                    if (manifest != null) {
                        Attributes attributes = manifest.getMainAttributes();
                        String mfVersion = attributes.getValue(Attributes.Name.IMPLEMENTATION_VERSION);

                        if (mfVersion != null) {
                            return mfVersion;
                        }
                    }
                }
            }
        } catch (Exception ex) {
            // running unpacked out of classes : manifest version is unavailable
        }
        return "dev";
    }

    /**
     * write the messages of the page in the console of the WebViewer too
     *
     * @param state state of the console of the WebViewer
     */
    public void setConsoleOut(boolean state) {
        isConsoleOut_ = state;
    }

    /**
     * @return true when messages are mirrored to the WebViewer console
     */
    public boolean isConsoleOut() {
        return isConsoleOut_;
    }

    public void debug(String value) {
        console("console.debug", value, false);
    }

    public void info(String value) {
        console("console.info", value, false);
    }

    public void log(String value) {
        console("console.log", value, false);
    }

    public void error(String value) {
        console("console.error", value, true);
    }

    public void warn(String value) {
        console("console.warn", value, false);
    }

    /**
     * mirror an incoming page console message to the WebViewer console when enabled
     *
     * @param json serialized console event from agent.js
     */
    void mirrorToConsole(String json) {
        if (!isConsoleOut_ || (json == null) || "webviewer".equals(Json.fieldText(json, "src"))) {
            return;
        }
        String level = Json.fieldText(json, "level");
        String rendered = Journal.renderConsole(json, level);
        if (rendered.isEmpty()) {
            return;
        }
        boolean err = "error".equals(level);
        writeToHostConsole(FUNCTION_NAME, rendered, err);
    }

    private void writeToHostConsole(String name, String msg, boolean err) {
        WebViewerPlugin viewer = webViewer_;
        if (viewer != null) {
            viewer.write(name, msg, err);
        } else {
            // standalone harness run : no WebViewer host console attached
            System.out.println(name + ": " + msg);
        }
    }

    /**
     * write a message on the console of the web page and on the console of the application
     *
     * @param console javascript name of the console function of the web page
     * @param value message of the page
     * @param err error flag of the console of the application
     */
    private void console(String console, String value, boolean err) {
        if (!DbgSupport.isValidScriptFunction(console)) {
            write(FUNCTION_NAME, DbgSupport.msg(this, "dbg.console.invalidFunction", console), true);
            return;
        }
        if (isConsoleOut_ && !isHook_) {
            write(FUNCTION_NAME, value, err);
        }
        runLaterFx(() -> {
            WebEngine webEngine = pageEngine();

            if (webEngine != null) {
                try {
                    webEngine.executeScript(console + "(" + DbgSupport.literalScript(value) + ")");
                } catch (RuntimeException ex) {
                    writeStackTrace(FUNCTION_NAME, ex);
                }
            } else if (isConsoleOut_ && isHook_) {
                write(FUNCTION_NAME, value, err);
            }
        });
    }

    @Override
    public void initialize(WebViewerPlugin webViewer) {
        webViewer_ = webViewer;
    }

    @Override
    public String functionName() {
        return FUNCTION_NAME;
    }

    @Override
    public PopupPolicy popupPolicy() {
        return PopupPolicy.ISOLATED;
    }

    @Override
    public Object jsApi() {
        return jsApi_;
    }

    Object panelApi() {
        return panelJsApi_;
    }

    Bridge bridge() {
        return bridge_;
    }

    @Override
    public Stage stage() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.stage() : null;
    }

    @Override
    public List<Image> icons() {
        WebViewerPlugin viewer = webViewer_;
        if (viewer == null) {
            return List.of();
        }
        List<Image> icons = viewer.icons();
        return (icons == null) ? List.of() : icons;
    }

    @Override
    public WebEngine webEngine() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.webEngine() : null;
    }

    @Override
    public Path webPath() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.webPath() : null;
    }

    @Override
    public boolean isLocalOrigin() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) && viewer.isLocalOrigin();
    }

    @Override
    public WebViewerPlugin findPlugin(String functionName) {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.findPlugin(functionName) : null;
    }

    @Override
    public Locale locale() {
        return DbgSupport.resolveLocale(webViewer_);
    }

    @Override
    public String theme() {
        return DbgSupport.resolveTheme(webViewer_);
    }

    @Override
    public String themeStylesheetUrl() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.themeStylesheetUrl() : null;
    }

    @Override
    public void state(Worker.State state) {
        if (state != Worker.State.SUCCEEDED) {
            return;
        }
        // a page which is loaded again knows nothing of the agent and of the debugger of the page before it
        if (isHook_) {
            agent_.install();
            if (recording_ && !isAttachedToWebAuto()) {
                WebEngine page = pageEngine();
                if (page != null) {
                    runScript(page, "if (window.__dbg && window.__dbg.record) { window.__dbg.record(true); }");
                }
            }
        } else if (recording_ && !isAttachedToWebAuto()) {
            recording_ = false;
        }
        if (isFirebug_) {
            try {
                injectFirebug();
            } catch (IOException ex) {
                writeStackTrace(FUNCTION_NAME, ex);
            }
        }
        bridge_.send("dbgUi.state", panelState());
    }

    @Override
    public void writeStackTrace(String name, Throwable throwable) {
        if (throwable != null) {
            String msg = throwable.getMessage();
            lastError_ = ((msg != null) && !msg.isEmpty()) ? msg : throwable.getClass().getSimpleName();
        }
        WebViewerPlugin viewer = webViewer_;
        if (viewer != null) {
            viewer.writeStackTrace(name, throwable);
        }
    }

    @Override
    public void write(String name, String msg, boolean err) {
        if (err && (msg != null) && !msg.isEmpty()) {
            lastError_ = msg;
        }
        writeToHostConsole(name, msg, err);
        bridge_.page(Bridge.LOG, message(err ? "error" : "log", "webviewer", Json.string(msg)));
    }

    @Override
    public void close() {
        try {
            if (recording_ && !isAttachedToWebAuto()) {
                webautoSetRecording(false);
            }
            detachWebAuto();
            closeWorkflowEventListener();
            devTools_.close(this::removeFiles);
            isHook_ = false;
            isFirebug_ = false;
            lastError_ = null;
        } finally {
            Licenses.closeOpenDialogs(this);
            webViewer_ = null;
        }
    }

    /**
     * Enables unit tests to supply a fake or isolated {@link WebAutoDebugBridge} without a live
     * host plug-in manager.
     */
    void setWebAutoBridgeForTest(WebAutoDebugBridge bridge) {
        webAutoOverride_ = bridge;
    }

    private WebAutoDebugBridge webAutoBridge() {
        WebAutoDebugBridge override = webAutoOverride_;
        if (override != null) {
            return override;
        }
        WebViewerPlugin sibling = findPlugin("webauto");
        return (sibling instanceof WebAutoDebugBridge bridge) ? bridge : null;
    }

    @Override
    public boolean openForAutomationSession(String sessionId, String initialTab) {
        String tab = ((initialTab != null) && !initialTab.isBlank()) ? initialTab.trim() : "webauto";
        pendingInitialTab_ = tab;
        if ((sessionId != null) && !sessionId.isBlank()) {
            attachWebAuto(sessionId.trim());
        }
        devtools();
        if (bridge_.hasPanel()) {
            pendingInitialTab_ = null;
            ensureWorkflowEventListener();
            bridge_.send("dbgUi.webautoState", webAutoStateJson());
            bridge_.send("dbgUi.tab", "{\"tab\":" + Json.string(tab) + "}");
        }
        return true;
    }

    /**
     * @return {@code true} when a {@link WebAutoDebugBridge} plug-in is present in the host
     */
    public boolean webautoAvailable() {
        return webAutoBridge() != null;
    }

    boolean isAttachedToWebAuto() {
        return attachedSessionId_ != null;
    }

    /**
     * @return identifier of the currently attached WebAuto session, or {@code null}
     */
    public String attachedSession() {
        return attachedSessionId_;
    }

    boolean dispatchAttachedCommand(String id, String name, String argsJson) {
        String sid = attachedSessionId_;
        WebAutoDebugBridge bridge = webAutoBridge();
        if ((sid == null) || (bridge == null)) {
            return false;
        }
        try {
            return bridge.dispatchAgentCommand(sid, id, name, argsJson);
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return false;
        }
    }

    /**
     * Attaches DevTools to an active WebAuto browser session, or detaches when {@code sessionId}
     * is blank.
     *
     * @param sessionId target WebAuto session ID, or empty/{@code null} to detach
     * @return serialized attachment state JSON
     */
    public String attachWebAuto(String sessionId) {
        if ((sessionId == null) || sessionId.isBlank()) {
            detachWebAuto();
            return webAutoStateJson();
        }
        String targetSession = sessionId.trim();
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return "{\"ok\":false,\"error\":" + Json.string(DbgSupport.msg(this, "dbg.webauto.unavailable")) + "}";
        }
        String agentSource;
        try {
            agentSource = agent_.source();
        } catch (IOException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return "{\"ok\":false,\"error\":"
                    + Json.string(DbgSupport.msg(this, "dbg.webauto.attachFailed", targetSession)) + "}";
        }
        if (recording_ && !isAttachedToWebAuto()) {
            webautoSetRecording(false);
        }
        detachWebAuto();
        final long epoch;
        synchronized (webAutoLock_) {
            epoch = ++attachEpoch_;
            attachedSessionId_ = targetSession;
            attachedUrl_ = "";
            recording_ = false;
        }
        WebAutoDebugBridge.DebugEventListener listener = new WebAutoDebugBridge.DebugEventListener() {
            @Override
            public void onAgentMessage(String kind, String json) {
                if ((epoch == attachEpoch_) && targetSession.equals(attachedSessionId_)) {
                    bridge_.page(kind, json);
                }
            }

            @Override
            public void onPageNavigated(String url, String title) {
                if ((epoch == attachEpoch_) && targetSession.equals(attachedSessionId_)) {
                    attachedUrl_ = (url != null) ? url : "";
                    bridge_.send("dbgUi.webautoState", webAutoStateJson());
                }
            }

            @Override
            public void onSessionClosed(String closedSessionId) {
                if (epoch != attachEpoch_) {
                    return;
                }
                AutoCloseable staleHandle = null;
                boolean cleared = false;
                synchronized (webAutoLock_) {
                    if ((epoch == attachEpoch_)
                            && targetSession.equals(attachedSessionId_)
                            && ((closedSessionId == null) || targetSession.equals(closedSessionId))) {
                        attachEpoch_++;
                        attachedSessionId_ = null;
                        attachedUrl_ = "";
                        recording_ = false;
                        staleHandle = attachedDebugHandle_;
                        attachedDebugHandle_ = null;
                        cleared = true;
                    }
                }
                closeQuietly(staleHandle);
                if (cleared) {
                    bridge_.send("dbgUi.webautoState", webAutoStateJson());
                    bridge_.send("dbgUi.webautoEvent",
                            "{\"event\":\"session_closed\",\"sessionId\":" + Json.string(targetSession) + "}");
                }
            }
        };
        AutoCloseable handle;
        try {
            handle = bridge.attachDebugger(targetSession, agentSource, listener);
        } catch (RuntimeException ex) {
            clearAttachmentIfMatching(targetSession, epoch);
            writeStackTrace(FUNCTION_NAME, ex);
            return "{\"ok\":false,\"error\":"
                    + Json.string(DbgSupport.msg(this, "dbg.webauto.attachFailed", targetSession)) + "}";
        }
        if (handle == null) {
            clearAttachmentIfMatching(targetSession, epoch);
            return "{\"ok\":false,\"error\":"
                    + Json.string(DbgSupport.msg(this, "dbg.webauto.attachFailed", targetSession)) + "}";
        }
        boolean keepHandle;
        synchronized (webAutoLock_) {
            keepHandle = (epoch == attachEpoch_) && targetSession.equals(attachedSessionId_);
            if (keepHandle) {
                attachedDebugHandle_ = handle;
            }
        }
        if (!keepHandle) {
            closeQuietly(handle);
            return webAutoStateJson();
        }
        ensureWorkflowEventListener();
        bridge_.send("dbgUi.webautoState", webAutoStateJson());
        return webAutoStateJson();
    }

    private void clearAttachmentIfMatching(String targetSession, long epoch) {
        synchronized (webAutoLock_) {
            if ((epoch == attachEpoch_) && targetSession.equals(attachedSessionId_)) {
                attachEpoch_++;
                attachedSessionId_ = null;
                attachedUrl_ = "";
                recording_ = false;
            }
        }
    }

    /**
     * Detaches from the currently attached WebAuto session, if any.
     *
     * @return {@code true} if an attachment was active and removed
     */
    public boolean detachWebAuto() {
        AutoCloseable handle;
        String prev;
        synchronized (webAutoLock_) {
            attachEpoch_++;
            prev = attachedSessionId_;
            handle = attachedDebugHandle_;
            attachedSessionId_ = null;
            attachedUrl_ = "";
            attachedDebugHandle_ = null;
            recording_ = false;
        }
        closeQuietly(handle);
        if (prev != null) {
            bridge_.send("dbgUi.webautoState", webAutoStateJson());
            return true;
        }
        return false;
    }

    String webAutoStateJson() {
        return "{" + Json.field("ok", true)
                + "," + Json.field("available", webautoAvailable())
                + "," + Json.nullableField("attachedSession", attachedSessionId_)
                + "," + Json.field("recording", recording_)
                + "," + Json.field("url", (attachedUrl_ != null) ? attachedUrl_ : "")
                + "}";
    }

    void onPanelOpened() {
        ensureWorkflowEventListener();
    }

    void onPanelClosed() {
        if (recording_) {
            webautoSetRecording(false);
        }
        closeWorkflowEventListener();
    }

    private void ensureWorkflowEventListener() {
        if (!bridge_.hasPanel() || (webAutoEventHandle_ != null)) {
            return;
        }
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return;
        }
        synchronized (webAutoLock_) {
            if (!bridge_.hasPanel() || (webAutoEventHandle_ != null)) {
                return;
            }
            try {
                webAutoEventHandle_ = bridge.addWorkflowEventListener(
                        json -> bridge_.send("dbgUi.webautoEvent", json));
            } catch (RuntimeException ex) {
                writeStackTrace(FUNCTION_NAME, ex);
            }
        }
    }

    private void closeWorkflowEventListener() {
        AutoCloseable handle;
        synchronized (webAutoLock_) {
            handle = webAutoEventHandle_;
            webAutoEventHandle_ = null;
        }
        closeQuietly(handle);
    }

    String webautoSessions() {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return "[]";
        }
        ensureWorkflowEventListener();
        try {
            String res = bridge.listSessionsJson();
            return (res != null) ? res : "[]";
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return "[]";
        }
    }

    String webautoDetectBrowsers() {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return "[]";
        }
        try {
            String res = bridge.detectBrowsersJson();
            return (res != null) ? res : "[]";
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return "[]";
        }
    }

    String webautoCreateSession(String configJson) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return errorJson(DbgSupport.msg(this, "dbg.webauto.unavailable"));
        }
        ensureWorkflowEventListener();
        try {
            return taskIdJson(bridge.createSessionAsync(configJson));
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(exceptionMessage(ex));
        }
    }

    boolean webautoCloseSession(String sessionId) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if ((bridge == null) || (sessionId == null) || sessionId.isBlank()) {
            return false;
        }
        String trimmed = sessionId.trim();
        if (trimmed.equals(attachedSessionId_)) {
            detachWebAuto();
        }
        try {
            return bridge.closeSession(trimmed);
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return false;
        }
    }

    boolean webautoShowSession(String sessionId) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if ((bridge == null) || (sessionId == null) || sessionId.isBlank()) {
            return false;
        }
        try {
            return bridge.showSession(sessionId.trim());
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return false;
        }
    }

    boolean webautoHideSession(String sessionId) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if ((bridge == null) || (sessionId == null) || sessionId.isBlank()) {
            return false;
        }
        try {
            return bridge.hideSession(sessionId.trim());
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return false;
        }
    }

    String webautoNavigate(String sessionId, String url) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return errorJson(DbgSupport.msg(this, "dbg.webauto.unavailable"));
        }
        try {
            return taskIdJson(bridge.navigateSessionAsync(sessionId, url));
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(exceptionMessage(ex));
        }
    }

    String webautoReload(String sessionId) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return errorJson(DbgSupport.msg(this, "dbg.webauto.unavailable"));
        }
        try {
            return taskIdJson(bridge.reloadSessionAsync(sessionId));
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(exceptionMessage(ex));
        }
    }

    String webautoBack(String sessionId) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return errorJson(DbgSupport.msg(this, "dbg.webauto.unavailable"));
        }
        try {
            return taskIdJson(bridge.backSessionAsync(sessionId));
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(exceptionMessage(ex));
        }
    }

    String webautoForward(String sessionId) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return errorJson(DbgSupport.msg(this, "dbg.webauto.unavailable"));
        }
        try {
            return taskIdJson(bridge.forwardSessionAsync(sessionId));
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(exceptionMessage(ex));
        }
    }

    String webautoSetRecording(boolean active) {
        String sid = attachedSessionId_;
        WebAutoDebugBridge bridge = webAutoBridge();
        boolean ok = false;
        if ((sid != null) && (bridge != null)) {
            try {
                ok = bridge.setSessionRecording(sid, active);
            } catch (RuntimeException ex) {
                writeStackTrace(FUNCTION_NAME, ex);
            }
        } else {
            WebEngine engine = pageEngine();
            if (engine != null) {
                if (active && !isHook_) {
                    setConsoleHook(true);
                }
                runScript(engine, "if (window.__dbg && window.__dbg.record) { window.__dbg.record(" + active + "); }");
                ok = true;
            }
        }
        recording_ = active && ok;
        bridge_.send("dbgUi.webautoState", webAutoStateJson());
        return "{" + Json.field("ok", ok) + "," + Json.field("recording", recording_) + "}";
    }

    String webautoValidate(String workflowJson) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return "{\"valid\":false,\"errors\":["
                    + Json.string(DbgSupport.msg(this, "dbg.webauto.unavailable")) + "]}";
        }
        try {
            String res = bridge.validateWorkflowJson(workflowJson);
            return (res != null) ? res : "{\"valid\":false,\"errors\":[]}";
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return "{\"valid\":false,\"errors\":[" + Json.string(exceptionMessage(ex)) + "]}";
        }
    }

    String webautoRunWorkflow(String sessionId, String workflowJson, String optionsJson) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return errorJson(DbgSupport.msg(this, "dbg.webauto.unavailable"));
        }
        ensureWorkflowEventListener();
        try {
            return taskIdJson(bridge.runWorkflowAsync(sessionId, workflowJson, optionsJson));
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(exceptionMessage(ex));
        }
    }

    String webautoRunStep(String sessionId, String stepJson, String varsJson) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return errorJson(DbgSupport.msg(this, "dbg.webauto.unavailable"));
        }
        ensureWorkflowEventListener();
        try {
            return taskIdJson(bridge.runStepAsync(sessionId, stepJson, varsJson));
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(exceptionMessage(ex));
        }
    }

    String webautoSnapshot(String sessionId, String optionsJson) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return errorJson(DbgSupport.msg(this, "dbg.webauto.unavailable"));
        }
        ensureWorkflowEventListener();
        try {
            return taskIdJson(bridge.snapshotSessionAsync(sessionId, optionsJson));
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(exceptionMessage(ex));
        }
    }

    String webautoTestTarget(String sessionId, String target, boolean highlight) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return errorJson(DbgSupport.msg(this, "dbg.webauto.unavailable"));
        }
        ensureWorkflowEventListener();
        try {
            return taskIdJson(bridge.testTargetAsync(sessionId, target, highlight));
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(exceptionMessage(ex));
        }
    }

    boolean webautoCancelTask(String taskId) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return false;
        }
        try {
            return bridge.cancelTask(taskId);
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return false;
        }
    }

    int webautoCancelSession(String sessionId) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return 0;
        }
        try {
            return bridge.cancelSessionTasks(sessionId);
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return 0;
        }
    }

    boolean webautoConfirm(String confirmId, boolean approved) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return false;
        }
        try {
            return bridge.confirmTask(confirmId, approved);
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return false;
        }
    }

    String webautoTaskStatus(String taskId) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return "{}";
        }
        try {
            String res = bridge.taskStatusJson(taskId);
            return (res != null) ? res : "{}";
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return "{}";
        }
    }

    String webautoTaskResult(String taskId) {
        WebAutoDebugBridge bridge = webAutoBridge();
        if (bridge == null) {
            return "{}";
        }
        try {
            String res = bridge.taskResultJson(taskId);
            return (res != null) ? res : "{}";
        } catch (RuntimeException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return "{}";
        }
    }

    /**
     * Opens a save dialog on the FX thread to persist workflow JSON chosen in WebAuto Studio.
     */
    public String exportWorkflow(String content, String suggestedName) {
        if (!Platform.isFxApplicationThread()) {
            return errorJson(DbgSupport.msg(this, "dbg.export.notFxThread"));
        }
        String rawName = (suggestedName == null)
                ? ""
                : UNSAFE_FILENAME_CHARS.matcher(suggestedName.trim()).replaceAll("_");
        if (rawName.isEmpty()) {
            rawName = "workflow.json";
        } else if (!rawName.toLowerCase(Locale.ROOT).endsWith(".json")) {
            rawName = rawName + ".json";
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(DbgSupport.msg(this, "dbg.workflow.export.title"));
        chooser.setInitialFileName(rawName);
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(DbgSupport.msg(this, "dbg.export.filter.json"), "*.json"));
        Path root = webPath();
        if ((root != null) && Files.isDirectory(root)) {
            chooser.setInitialDirectory(root.toFile());
        }
        java.io.File chosen = chooser.showSaveDialog(devTools_.ownerWindow());
        if (chosen == null) {
            return "{" + Json.field("cancelled", true) + "}";
        }
        Path to = chosen.toPath();
        try {
            Path parent = to.getParent();
            if ((parent != null) && !Files.isDirectory(parent)) {
                Files.createDirectories(parent);
            }
            Files.writeString(to, (content != null) ? content : "{}", StandardCharsets.UTF_8);
            return "{" + Json.field("file", to.toString().replace('\\', '/')) + "}";
        } catch (IOException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(DbgSupport.msg(this, "dbg.save.writeFailed", to.toString()));
        }
    }

    /**
     * Opens a file dialog on the FX thread to load a WebAuto workflow JSON file (up to 8 MiB).
     */
    public String importWorkflow() {
        if (!Platform.isFxApplicationThread()) {
            return errorJson(DbgSupport.msg(this, "dbg.export.notFxThread"));
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(DbgSupport.msg(this, "dbg.workflow.import.title"));
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(DbgSupport.msg(this, "dbg.export.filter.json"), "*.json"));
        Path root = webPath();
        if ((root != null) && Files.isDirectory(root)) {
            chooser.setInitialDirectory(root.toFile());
        }
        java.io.File chosen = chooser.showOpenDialog(devTools_.ownerWindow());
        if (chosen == null) {
            return "{" + Json.field("cancelled", true) + "}";
        }
        Path from = chosen.toPath();
        try {
            long size = Files.size(from);
            if (size > MAX_WORKFLOW_IMPORT_BYTES) {
                return errorJson(DbgSupport.msg(this, "dbg.workflow.import.tooLarge", chosen.getName()));
            }
            String content = Files.readString(from, StandardCharsets.UTF_8);
            return "{" + Json.field("file", from.toString().replace('\\', '/'))
                    + "," + Json.field("content", content)
                    + "}";
        } catch (IOException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
            return errorJson(DbgSupport.msg(this, "dbg.workflow.import.readFailed", chosen.getName()));
        }
    }

    private String taskIdJson(String taskId) {
        if ((taskId == null) || taskId.isBlank()) {
            return errorJson(DbgSupport.msg(this, "dbg.webauto.taskRejected"));
        }
        return "{" + Json.field("taskId", taskId) + "}";
    }

    private static String errorJson(String message) {
        return "{" + Json.field("error", (message != null) ? message : "") + "}";
    }

    private static String exceptionMessage(Throwable ex) {
        if (ex == null) {
            return "";
        }
        String msg = ex.getMessage();
        return ((msg != null) && !msg.isEmpty()) ? msg : ex.getClass().getSimpleName();
    }

    private void closeQuietly(AutoCloseable handle) {
        if (handle == null) {
            return;
        }
        try {
            handle.close();
        } catch (Exception ex) {
            writeStackTrace(FUNCTION_NAME, ex);
        }
    }

    /**
     * the messages of the page which are read by the plug-in
     *
     * @param level level of the message of the console
     * @param source origin of the message, the page or the console of the WebViewer
     * @param value value of the message, written in json
     * @return the message of the console, written in json as the agent of the page writes it
     */
    private static String message(String level, String source, String value) {
        return "{\"level\":" + Json.string(level) + ",\"time\":" + System.currentTimeMillis()
                + ",\"src\":" + Json.string(source) + ",\"args\":[{\"t\":\"string\",\"v\":" + value + "}]}";
    }

    /**
     * the directory of the run of the WebViewer which holds the files of the plug-in : the
     * directory is created for the run and removed when the WebViewer closes the plug-in, so an
     * other user of the computer can not read the files of the page
     *
     * @return the path of the directory
     * @throws java.io.IOException when the directory can not be created
     */
    synchronized Path files() throws IOException {
        if (filesDir_ == null) {
            filesDir_ = Files.createTempDirectory(FUNCTION_NAME + "_");
            try {
                Files.setPosixFilePermissions(filesDir_,
                        java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"));
            } catch (UnsupportedOperationException | IOException ignored) {
            }
        }
        if (!isFilesWritten_) {
            Archive.write(Dbg.class, filesDir_,
                    name -> write(FUNCTION_NAME, DbgSupport.msg(this, "dbg.archive.invalidFile", name), true),
                    DBG_TREE);
            isFilesWritten_ = true;
        }
        return filesDir_;
    }

    synchronized Path firebugFiles() throws IOException {
        Path local = files();
        if (!isFirebugWritten_) {
            Archive.write(Dbg.class, local,
                    name -> write(FUNCTION_NAME, DbgSupport.msg(this, "dbg.archive.invalidFile", name), true),
                    FIREBUG_TREE);
            isFirebugWritten_ = true;
        }
        return local;
    }

    /**
     * the address of a file of the plug-in, written in the directory of the run
     *
     * @param file name of the file under the tree of the plug-in
     * @return the address the page of a web view reads
     * @throws java.io.IOException when the files of the plug-in can not be written
     */
    String pageUri(String file) throws IOException {
        if ((file == null) || file.isBlank()) {
            throw new IllegalArgumentException("Invalid dbg resource path: " + file);
        }
        Path root = files().toAbsolutePath().normalize().resolve(DBG_TREE);
        Path target = root.resolve(file).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("Invalid dbg resource path: " + file);
        }
        return target.toUri().toString();
    }

    /**
     * remove the files of the plug-in written for the run of the WebViewer
     */
    private synchronized void removeFiles() {
        Path local = filesDir_;

        filesDir_ = null;
        isFilesWritten_ = false;
        isFirebugWritten_ = false;
        if (local == null) {
            return;
        }
        try (Stream<Path> tree = Files.walk(local)) {
            tree.sorted(Comparator.reverseOrder()).forEach(file -> {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException ex) {
                    writeStackTrace(FUNCTION_NAME, ex);
                }
            });
        } catch (IOException ex) {
            writeStackTrace(FUNCTION_NAME, ex);
        }
    }

    /**
     * the engine of the page of the WebViewer, or the page of the test of the plug-in when the
     * plug-in is run alone
     *
     * @return the engine of the page, null when no page is read
     */
    WebEngine pageEngine() {
        WebEngine engine = webEngine();

        return (engine != null) ? engine : localEngine_;
    }

    /**
     * the window of the WebViewer, or the window of the test of the plug-in when the plug-in is
     * run alone
     *
     * @return the window which owns the window of the panel, null when no window is known
     */
    Stage ownerStage() {
        Stage stage = stage();

        return (stage != null) ? stage : localStage_;
    }

    /**
     * the plug-in is run out of a WebViewer : the page and the window of the test of the plug-in
     * are given to it
     *
     * @param stage the window of the test
     * @param engine the page of the test
     */
    void useLocal(Stage stage, WebEngine engine) {
        localStage_ = stage;
        localEngine_ = engine;
    }

    /**
     * Executes the agent script and command with a temporary {@code window.__dbg_bridge_init}
     * binding removed immediately in a {@code finally} block.
     */
    void runAgentScript(WebEngine engine, String source, String command) {
        if ((engine == null) || (source == null) || source.isEmpty()) {
            return;
        }
        runLaterFx(() -> {
            JSObject window = null;
            try {
                Object winObj = engine.executeScript("window");
                if (winObj instanceof JSObject jsWin) {
                    window = jsWin;
                    window.setMember("__dbg_bridge_init", agentUpBridge_);
                }
                engine.executeScript(source);
                if ((command != null) && !command.isEmpty()) {
                    engine.executeScript(command);
                }
            } catch (RuntimeException ex) {
                reportRefusedScript(ex);
            } finally {
                if (window != null) {
                    try {
                        window.removeMember("__dbg_bridge_init");
                    } catch (RuntimeException ignored) {
                    }
                }
            }
        });
    }

    /**
     * write a script in a page : the script is written on the thread of the page of javafx, and a
     * page which refuses the script is told in the console of the WebViewer only, so a refused
     * script can not ask for the panel of the plug-in again
     *
     * @param engine the engine of the page
     * @param script the javascript of the plug-in
     */
    void runScript(WebEngine engine, String script) {
        if ((engine == null) || (script == null) || script.isEmpty()) {
            return;
        }
        runLaterFx(() -> {
            try {
                engine.executeScript(script);
            } catch (RuntimeException ex) {
                reportRefusedScript(ex);
            }
        });
    }

    private void reportRefusedScript(RuntimeException ex) {
        String msg = DbgSupport.msg(this, "dbg.page.refusedScript", ex.getMessage());
        WebViewerPlugin viewer = webViewer_;
        if (viewer != null) {
            viewer.write(FUNCTION_NAME, msg, true);
        } else {
            System.err.println(FUNCTION_NAME + ": " + msg);
        }
    }

    private static void runLaterFx(Runnable task) {
        try {
            Platform.runLater(task);
        } catch (IllegalStateException ignored) {
        }
    }

    private static void runOnFx(Runnable task) {
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            runLaterFx(task);
        }
    }

    /**
     * the state of the plug-in, which the panel reads when it is opened and when the page is
     * loaded again
     *
     * @return the state of the plug-in, written in json
     */
    String panelState() {
        return panelState(DbgSupport.resolveLocale(this));
    }

    String panelState(Locale locale) {
        Journal journal = bridge_.journal();
        String lang = DbgSupport.isJapanese(locale) ? "ja" : "en";
        String attached = attachedSessionId_;
        String pageDisplay = (attached != null)
                ? (((attachedUrl_ != null) && !attachedUrl_.isEmpty()) ? attachedUrl_ : ("session:" + attached))
                : pageLocation();
        String initTab = pendingInitialTab_;
        if (bridge_.hasPanel()) {
            pendingInitialTab_ = null;
        }

        return "{" + Json.field("k", "state")
                + "," + Json.field("devtools", devTools_.isOpen())
                + "," + Json.field("hook", isHook_)
                + "," + Json.field("firebug", isFirebug_)
                + "," + Json.field("console", journal.size(Journal.CONSOLE))
                + "," + Json.field("network", journal.size(Journal.NETWORK))
                + "," + Json.field("dropped", journal.dropped())
                + "," + Json.field("version", version())
                + "," + Json.field("page", pageDisplay)
                + "," + Json.field("lang", lang)
                + "," + Json.field("theme", devTools_.effectiveTheme())
                + "," + Json.field("webautoAvailable", webautoAvailable())
                + "," + Json.nullableField("attachedSession", attached)
                + "," + Json.field("recording", recording_)
                + "," + Json.nullableField("initialTab", initTab)
                + "}";
    }

    @Override
    public void onLanguageChanged(Locale locale) {
        Licenses.refreshOpenDialogsLocale();
        devTools_.updateTitle(locale);
        String lang = DbgSupport.isJapanese(locale) ? "ja" : "en";
        bridge_.send("dbgUi.lang", "{\"lang\":" + Json.string(lang) + "}");
    }

    @Override
    public void onThemeChanged(String theme) {
        Licenses.applyThemeToOpenDialogs(theme);
        devTools_.applyTheme(theme);
        bridge_.send("dbgUi.theme", "{\"theme\":" + Json.string(devTools_.effectiveTheme()) + "}");
    }

    /**
     * the address of the page the plug-in reads
     *
     * @return the address of the page, empty when no page is read
     */
    private String pageLocation() {
        WebEngine page = pageEngine();

        try {
            return (page == null) ? "" : page.getLocation();
        } catch (RuntimeException ex) {
            return "";
        }
    }

    /**
     * run the plug-in alone : shows a sample page and DevTools without a full WebViewer shell
     *
     * @param arguments name of the page resource to read, sample.html else
     */
    public static void main(String[] arguments) {
        Harness.run(arguments);
    }
}
