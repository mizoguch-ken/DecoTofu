package ken.mizoguch.webviewer;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.CertificateException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Collectors;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.image.Image;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import javax.net.ssl.SSLHandshakeException;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import ken.mizoguch.ladders.LaddersPlugin;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemPlugin;
import ken.mizoguch.webviewer.dbg.Dbg;
import ken.mizoguch.webviewer.plugin.WebViewerDebugHost;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WebViewer} origin checks, plugin lifecycle, error pages, and minimal {@code jsApi()} surface exposure.
 */
class WebViewerTest {

    private static final List<String> INIT_ORDER = new ArrayList<>();
    private static final List<String> CLOSE_ORDER = new ArrayList<>();
    private static final List<Worker.State> FIRST_STATES = new ArrayList<>();
    private static final List<String> FIRST_THEMES = new CopyOnWriteArrayList<>();
    private static final List<Worker.State> SECOND_STATES = new ArrayList<>();
    private static int duplicateInitializeCalls;
    private static int duplicateDbgInitializeCalls;
    private static int duplicateCloseCalls;
    private static ClassLoader capturedCtorTccl;
    private static ClassLoader capturedInitTccl;

    @BeforeEach
    void resetPluginCounters() {
        INIT_ORDER.clear();
        CLOSE_ORDER.clear();
        FIRST_STATES.clear();
        FIRST_THEMES.clear();
        SECOND_STATES.clear();
        duplicateInitializeCalls = 0;
        duplicateDbgInitializeCalls = 0;
        duplicateCloseCalls = 0;
        capturedCtorTccl = null;
        capturedInitTccl = null;
    }

    @AfterEach
    void resetLocale() {
        System.clearProperty("decotofu.language");
        System.clearProperty("decotofu.theme");
        I18n.resetToSystemDefault();
    }

    public abstract static class AbstractStubPlugin implements WebViewerPlugin {

        @Override
        public Stage stage() {
            return null;
        }

        @Override
        public List<Image> icons() {
            return null;
        }

        @Override
        public WebEngine webEngine() {
            return null;
        }

        @Override
        public Path webPath() {
            return null;
        }

        @Override
        public void writeStackTrace(String name, Throwable throwable) {
        }

        @Override
        public void write(String name, String msg, boolean err) {
        }
    }

    public static final class FirstJarPlugin extends AbstractStubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            INIT_ORDER.add("alpha");
        }

        @Override
        public String functionName() {
            return "alpha";
        }

        @Override
        public void state(Worker.State state) {
            FIRST_STATES.add(state);
        }

        @Override
        public void onThemeChanged(String theme) {
            FIRST_THEMES.add(theme);
        }

        @Override
        public void close() {
            CLOSE_ORDER.add("alpha");
        }
    }

    public static final class DuplicateAlphaJarPlugin extends AbstractStubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            duplicateInitializeCalls++;
        }

        @Override
        public String functionName() {
            return "alpha";
        }

        @Override
        public void state(Worker.State state) {
        }

        @Override
        public void close() {
            duplicateCloseCalls++;
        }
    }

    public static final class DuplicateDbgJarPlugin extends AbstractStubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            duplicateDbgInitializeCalls++;
        }

        @Override
        public String functionName() {
            return "dbg";
        }

        @Override
        public void state(Worker.State state) {
        }

        @Override
        public void close() {
        }
    }

    public static final class SecondJarPlugin extends AbstractStubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            INIT_ORDER.add("beta");
        }

        @Override
        public String functionName() {
            return "beta";
        }

        @Override
        public void state(Worker.State state) {
            SECOND_STATES.add(state);
        }

        @Override
        public void close() {
            CLOSE_ORDER.add("beta");
        }
    }

    public static final class CapturesTcclPlugin extends AbstractStubPlugin {

        public CapturesTcclPlugin() {
            capturedCtorTccl = Thread.currentThread().getContextClassLoader();
        }

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            capturedInitTccl = Thread.currentThread().getContextClassLoader();
        }

        @Override
        public String functionName() {
            return "tcclcap";
        }

        @Override
        public void state(Worker.State state) {
        }

        @Override
        public void close() {
        }
    }

    public static final class TrackingStageSettingsPlugin extends StageSettingsPlugin {

        boolean closed;

        @Override
        public void close() {
            closed = true;
            super.close();
        }
    }

    private static void writeManifestPluginJar(Path jarPath, String mainClass) throws IOException {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, mainClass);
        try (OutputStream out = Files.newOutputStream(jarPath);
                JarOutputStream jar = new JarOutputStream(out, manifest)) {
            jar.flush();
        }
    }

    private static final Set<String> FORBIDDEN_FACADE_METHODS = Set.of(
            "initialize", "functionName", "state", "close", "jsApi",
            "stage", "icons", "webEngine", "webPath", "locale", "theme", "themeStylesheetUrl",
            "writeStackTrace", "write", "onLanguageChanged", "onThemeChanged", "setShellHost",
            "applyTheme", "getSoem",
            "errorSafeOpErrorSoemEcatCheck", "errorLostSoemEcatCheck",
            "warningSafeOpSoemEcatCheck", "messageReconfiguredSoemEcatCheck",
            "messageRecoveredSoemEcatCheck", "messageFoundSoemEcatCheck",
            "messageAllSlavesResumedOperationalSoemEcatCheck");

    private static Set<String> publicApiMethodNames(Class<?> type) {
        return Arrays.stream(type.getMethods())
                .filter(m -> m.getDeclaringClass() != Object.class)
                .map(Method::getName)
                .collect(Collectors.toSet());
    }

    @Test
    void isTrustedLocationAllowsOnlyLocalFilesInsideWebRoot(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path subDir = Files.createDirectory(webRoot.resolve("sub dir"));
        Path index = Files.writeString(webRoot.resolve("index.html"), "");
        Path nested = Files.writeString(subDir.resolve("page name.html"), "");
        Path outside = Files.writeString(tempDir.resolve("outside.html"), "");
        Path siblingRoot = Files.createDirectory(tempDir.resolve("web-evil"));
        Path siblingFile = Files.writeString(siblingRoot.resolve("index.html"), "");

        assertTrue(WebViewer.isTrustedLocation(index.toUri().toString(), webRoot));
        assertTrue(WebViewer.isTrustedLocation(index.toUri() + "?mode=edit", webRoot));
        assertTrue(WebViewer.isTrustedLocation(index.toUri() + "#section", webRoot));
        assertTrue(WebViewer.isTrustedLocation(index.toUri() + "?mode=edit#section", webRoot));
        assertTrue(WebViewer.isTrustedLocation(nested.toUri() + "?q=1#top", webRoot));
        assertTrue(WebViewer.isTrustedLocation(webRoot.resolve("new-page.html").toUri().toString(), webRoot));

        assertFalse(WebViewer.isTrustedLocation(outside.toUri().toString(), webRoot));
        assertFalse(WebViewer.isTrustedLocation(siblingFile.toUri().toString(), webRoot));
        assertFalse(WebViewer.isTrustedLocation(webRoot.toUri() + "../outside.html", webRoot));
        assertFalse(WebViewer.isTrustedLocation(webRoot.toUri() + "../outside.html?a=1#frag", webRoot));
        assertFalse(WebViewer.isTrustedLocation("file:index.html", webRoot));
        assertFalse(WebViewer.isTrustedLocation("https://c9.io", webRoot));
        assertFalse(WebViewer.isTrustedLocation("http://localhost:8080/index.html", webRoot));
        assertFalse(WebViewer.isTrustedLocation("javascript:alert(1)", webRoot));
        assertFalse(WebViewer.isTrustedLocation("http://[invalid", webRoot));
        assertFalse(WebViewer.isTrustedLocation(null, webRoot));
        assertFalse(WebViewer.isTrustedLocation("", webRoot));
        assertFalse(WebViewer.isTrustedLocation(index.toUri().toString(), null));
    }

    @Test
    void isTrustedLocationRejectsNonExistentTargetsThroughSymlinks(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path outsideDir = Files.createDirectory(tempDir.resolve("outside"));
        Path missingTarget = tempDir.resolve("missing-target");
        Path linkOutside = webRoot.resolve("link-outside");
        Path danglingLink = webRoot.resolve("dangling");

        boolean symlinksSupported = true;
        try {
            Files.createSymbolicLink(linkOutside, outsideDir);
            Files.createSymbolicLink(danglingLink, missingTarget);
        } catch (IOException | UnsupportedOperationException | SecurityException ex) {
            symlinksSupported = false;
        }
        Assumptions.assumeTrue(symlinksSupported, "Symbolic links cannot be created in this environment");

        assertFalse(WebViewer.isTrustedLocation(linkOutside.resolve("new-page.html").toUri().toString(), webRoot));
        assertFalse(WebViewer.isTrustedLocation(danglingLink.toUri().toString(), webRoot));
        assertFalse(WebViewer.isTrustedLocation(danglingLink.resolve("child.html").toUri().toString(), webRoot));
    }

    @Test
    void effectivePluginStateAndNonUiDispatchBlockUntrustedSucceeded(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path pluginsDir = Files.createDirectory(webRoot.resolve("plugins"));
        writeManifestPluginJar(pluginsDir.resolve("01-first.jar"), FirstJarPlugin.class.getName());
        writeManifestPluginJar(pluginsDir.resolve("02-duplicate.jar"), DuplicateAlphaJarPlugin.class.getName());
        writeManifestPluginJar(pluginsDir.resolve("03-second.jar"), SecondJarPlugin.class.getName());

        Path index = Files.writeString(webRoot.resolve("index.html"), "");
        assertEquals(Worker.State.CANCELLED,
                WebViewer.effectivePluginState(Worker.State.SUCCEEDED, "https://c9.io", webRoot));
        assertEquals(Worker.State.SUCCEEDED,
                WebViewer.effectivePluginState(Worker.State.SUCCEEDED, index.toUri() + "?tab=1#main", webRoot));
        assertEquals(Worker.State.RUNNING,
                WebViewer.effectivePluginState(Worker.State.RUNNING, "https://c9.io", webRoot));

        WebViewer viewer = new WebViewer();
        try {
            viewer.startUp(null, null, webRoot);
            assertEquals(List.of("alpha", "beta"), INIT_ORDER);
            assertEquals(0, duplicateInitializeCalls, "Duplicate plugin must not be initialized");

            viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, "https://c9.io/untrusted.html");
            assertEquals(Worker.State.CANCELLED, viewer.getWorkerState());
            assertEquals(List.of(Worker.State.CANCELLED), FIRST_STATES);
            assertEquals(List.of(Worker.State.CANCELLED), SECOND_STATES);

            viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, index.toUri() + "?ok=1#home");
            assertEquals(Worker.State.SUCCEEDED, viewer.getWorkerState());
            assertEquals(List.of(Worker.State.CANCELLED, Worker.State.SUCCEEDED), FIRST_STATES);
            assertEquals(List.of(Worker.State.CANCELLED, Worker.State.SUCCEEDED), SECOND_STATES);
        } finally {
            viewer.cleanUpNonUi();
        }
        viewer.cleanUpNonUi();

        assertEquals(List.of("beta", "alpha"), CLOSE_ORDER);
        assertEquals(0, duplicateCloseCalls, "Skipped duplicate plugin must not be closed");
    }

    @Test
    void jsApiFacadesExposeOnlyDocumentedMethodsAndHideLifecycleInternals() {
        Object stageJsApi = new StageSettingsPlugin().jsApi();
        assertNotNull(stageJsApi);
        assertEquals(StageSettingsPlugin.JsApi.class, stageJsApi.getClass());
        Set<String> stageMethods = publicApiMethodNames(stageJsApi.getClass());
        assertTrue(stageMethods.containsAll(Set.of(
                "getVersion", "getLanguage", "setLanguage", "getTitle", "setTitle",
                "getTheme", "setTheme", "getZoom", "setZoom", "resetZoom",
                "isToolbarVisible", "setToolbarVisible", "isStatusBarVisible", "setStatusBarVisible",
                "reload", "goHome", "getPlugins")));
        for (String forbidden : FORBIDDEN_FACADE_METHODS) {
            assertFalse(stageMethods.contains(forbidden), "StageSettings JsApi leaked " + forbidden);
        }

        Object soemJsApi = new SoemPlugin(new Soem()).jsApi();
        assertNotNull(soemJsApi);
        assertEquals(SoemPlugin.JsApi.class, soemJsApi.getClass());
        Set<String> soemMethods = publicApiMethodNames(soemJsApi.getClass());
        assertTrue(soemMethods.containsAll(Set.of(
                "load", "isLoaded", "start", "stop", "slaveinfo", "sdoRead", "sdoWrite", "state")));
        assertTrue(Arrays.stream(SoemPlugin.JsApi.class.getMethods())
                .filter(m -> "state".equals(m.getName()))
                .allMatch(m -> Arrays.equals(m.getParameterTypes(), new Class<?>[] { int.class })));
        for (String forbidden : FORBIDDEN_FACADE_METHODS) {
            if (!"state".equals(forbidden)) {
                assertFalse(soemMethods.contains(forbidden), "Soem JsApi leaked " + forbidden);
            }
        }

        assertEquals(1, LaddersPlugin.JsApi.class.getDeclaredConstructors().length);
        assertTrue(Modifier.isPrivate(LaddersPlugin.JsApi.class.getDeclaredConstructors()[0].getModifiers()));
        Set<String> laddersMethods = publicApiMethodNames(LaddersPlugin.JsApi.class);
        assertTrue(laddersMethods.containsAll(Set.of(
                "isShowing", "show", "run", "stop", "getValue", "setValue",
                "snapshot", "setValues", "applySafeAction", "startTrace", "drainTrace")));
        for (String forbidden : FORBIDDEN_FACADE_METHODS) {
            assertFalse(laddersMethods.contains(forbidden), "Ladders JsApi leaked " + forbidden);
        }
    }

    @Test
    void buildLoadErrorHtmlRendersEscapedDetailsThemesAndActions(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path home = Files.writeString(webRoot.resolve("index.html"), "");
        Path missingPage = webRoot.resolve("missing.html");

        I18n.setLanguage(I18n.LANG_EN);
        String darkHtml = WebViewer.buildLoadErrorHtml(
                missingPage.toUri().toString(),
                "FileNotFoundException: <missing>",
                webRoot,
                home.toUri().toString(),
                LadderTheme.DARK);
        assertTrue(darkHtml.contains("background:#151a20"));
        assertTrue(darkHtml.contains(missingPage.toUri().toString()));
        assertTrue(darkHtml.contains("FileNotFoundException: &lt;missing&gt;"));
        assertTrue(darkHtml.contains("<button type='button'"));
        assertTrue(darkHtml.contains("window.__decotofuErrorPage.retry()"));
        assertTrue(darkHtml.contains("window.__decotofuErrorPage.goHome()"));
        assertTrue(darkHtml.contains("Retry"));
        assertTrue(darkHtml.contains("Return Home"));
        assertFalse(darkHtml.contains("href='file:"));

        String untrustedHtml = WebViewer.buildLoadErrorHtml(
                "https://untrusted.example/<bad>",
                "Timeout",
                webRoot,
                home.toUri().toString(),
                LadderTheme.LIGHT);
        assertTrue(untrustedHtml.contains("background:#f8fafc"));
        assertTrue(untrustedHtml.contains("https://untrusted.example/&lt;bad&gt;"));
        assertFalse(untrustedHtml.contains("window.__decotofuErrorPage.retry()"));
        assertTrue(untrustedHtml.contains("window.__decotofuErrorPage.goHome()"));
        assertTrue(untrustedHtml.contains("Return Home"));
        assertFalse(untrustedHtml.contains("href='file:"));
        assertEquals(Set.of("retry", "goHome"), publicApiMethodNames(WebViewer.ErrorPageBridge.class));
    }

    @Test
    void hostThemeContractAndAutoLocaleFallthroughWork(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path pluginsDir = Files.createDirectory(webRoot.resolve("plugins"));
        writeManifestPluginJar(pluginsDir.resolve("01-first.jar"), FirstJarPlugin.class.getName());

        WebViewer viewer = new WebViewer();
        try {
            viewer.startUp(null, null, webRoot);
            assertEquals("light", viewer.theme());
            assertEquals(LadderTheme.resolveStylesheetUrl(LadderTheme.LIGHT), viewer.themeStylesheetUrl());

            viewer.setTheme(LadderTheme.DARK);
            viewer.setTheme(LadderTheme.DARK);
            assertEquals("dark", viewer.theme());
            assertEquals(LadderTheme.resolveStylesheetUrl(LadderTheme.DARK), viewer.themeStylesheetUrl());

            flushFxIfRunning();
            FIRST_THEMES.clear();
            viewer.dispatchPluginThemeChanged(viewer.theme());
            assertEquals(List.of("dark"), FIRST_THEMES);
            assertDoesNotThrow(() -> viewer.notifyPopupLanguageChanged(Locale.JAPANESE));

            WebViewerPlugin stub = new FirstJarPlugin();
            Locale prevDisplay = Locale.getDefault(Locale.Category.DISPLAY);
            try {
                Locale.setDefault(Locale.Category.DISPLAY, Locale.JAPAN);
                System.setProperty("decotofu.language", "auto");
                assertEquals(Locale.JAPANESE, stub.locale());

                System.setProperty("decotofu.language", "en");
                assertEquals(Locale.ENGLISH, stub.locale());

                System.setProperty("decotofu.theme", "dark");
                assertEquals("dark", stub.theme());
                assertNull(stub.themeStylesheetUrl());
            } finally {
                Locale.setDefault(Locale.Category.DISPLAY, prevDisplay);
            }
        } finally {
            viewer.cleanUpNonUi();
        }
    }

    @Test
    void loadingStateUpdatesSynchronouslyWithNavigationNotifications(@TempDir Path tempDir) throws Exception {
        assertFalse(WebViewer.isLoadingState(null));
        assertFalse(WebViewer.isLoadingState(Worker.State.READY));
        assertTrue(WebViewer.isLoadingState(Worker.State.SCHEDULED));
        assertTrue(WebViewer.isLoadingState(Worker.State.RUNNING));
        assertFalse(WebViewer.isLoadingState(Worker.State.SUCCEEDED));
        assertFalse(WebViewer.isLoadingState(Worker.State.FAILED));
        assertFalse(WebViewer.isLoadingState(Worker.State.CANCELLED));

        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        String trustedUri = Files.writeString(webRoot.resolve("index.html"), "").toUri().toString();
        String untrustedUri = "https://c9.io/untrusted.html";

        WebViewer viewer = new WebViewer();
        List<Boolean> observedLoading = new ArrayList<>();
        try {
            viewer.startUp(null, null, webRoot);
            assertFalse(viewer.isLoading());
            viewer.setNavigationStateListener(() -> observedLoading.add(viewer.isLoading()));

            viewer.handleNonUiStateForTest(Worker.State.SCHEDULED, trustedUri);
            viewer.handleNonUiStateForTest(Worker.State.RUNNING, trustedUri);
            viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, trustedUri);
            viewer.handleNonUiStateForTest(Worker.State.RUNNING, untrustedUri);
            viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, untrustedUri);
            viewer.handleNonUiStateForTest(Worker.State.RUNNING, trustedUri);
            viewer.handleNonUiStateForTest(Worker.State.FAILED, trustedUri);
            viewer.handleNonUiStateForTest(Worker.State.RUNNING, trustedUri);
            viewer.handleNonUiStateForTest(Worker.State.CANCELLED, trustedUri);

            assertEquals(List.of(true, true, false, true, false, true, false, true, false), observedLoading);
            assertFalse(viewer.isLoading());
        } finally {
            viewer.cleanUpNonUi();
        }
    }

    @Test
    void benignResizeObserverErrorsAreIgnored() {
        assertTrue(WebViewer.isBenignJsError("ResizeObserver loop completed with undelivered notifications."));
        assertTrue(WebViewer.isBenignJsError(
                "ResizeObserver loop completed with undelivered notifications. (file:///C:/Users/mizog/Downloads/web/index.html:0:0)"));
        assertTrue(WebViewer.isBenignJsError("  ResizeObserver loop limit exceeded (file:///index.html:0:0) "));

        assertFalse(WebViewer.isBenignJsError(null));
        assertFalse(WebViewer.isBenignJsError(""));
        assertFalse(WebViewer.isBenignJsError("   "));
        assertFalse(WebViewer.isBenignJsError("TypeError: x is not a function"));
        assertFalse(WebViewer.isBenignJsError("ReferenceError: foo is not defined"));
    }

    @Test
    void externalPluginGetsPluginClassLoaderAsTcclAndDetachedBuiltInsStaySafe(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path pluginsDir = Files.createDirectory(webRoot.resolve("plugins"));
        writeManifestPluginJar(pluginsDir.resolve("01-tccl.jar"), CapturesTcclPlugin.class.getName());

        ClassLoader callerTccl = Thread.currentThread().getContextClassLoader();
        WebViewer viewer = new WebViewer();
        try {
            viewer.startUp(null, null, webRoot);
            assertNotNull(capturedCtorTccl);
            assertNotNull(capturedInitTccl);
            assertNotSame(callerTccl, capturedCtorTccl);
            assertSame(capturedCtorTccl, capturedInitTccl);
            assertInstanceOf(java.net.URLClassLoader.class, capturedCtorTccl);
            assertSame(callerTccl, Thread.currentThread().getContextClassLoader(),
                    "Caller TCCL must be restored after plugin loading");
        } finally {
            viewer.cleanUpNonUi();
        }

        SoemPlugin detachedSoem = new SoemPlugin(new Soem());
        assertNull(detachedSoem.stage());
        assertTrue(detachedSoem.icons().isEmpty());
        assertNull(detachedSoem.webEngine());
        assertNull(detachedSoem.webPath());

        LaddersPlugin detachedLadders = new LaddersPlugin(new Soem(), null);
        assertNull(detachedLadders.stage());
        assertTrue(detachedLadders.icons().isEmpty());
        assertNull(detachedLadders.webEngine());
        assertNull(detachedLadders.webPath());

        TrackingStageSettingsPlugin popupSettings = new TrackingStageSettingsPlugin();
        WebPluginManager manager = new WebPluginManager();
        java.util.concurrent.atomic.AtomicBoolean cleanedUp = new java.util.concurrent.atomic.AtomicBoolean(false);
        WebViewer host = new WebViewer();
        WebViewerPlugin parentPlugin = new FirstJarPlugin();
        manager.registerPopupPlugins(host, List.of(parentPlugin), LadderTheme.DARK, cleanedUp);
        java.lang.reflect.Field field = WebPluginManager.class.getDeclaredField("popupStageSettings_");
        field.setAccessible(true);
        field.set(manager, popupSettings);
        manager.closeAll(host);
        assertTrue(popupSettings.closed, "Popup closeAll must close its owned popup StageSettingsPlugin");
        assertTrue(CLOSE_ORDER.isEmpty(), "Popup closeAll must not close parent-owned plugins");
    }

    @Test
    void loadErrorFormattingAndSslDiagnosticsWork(@TempDir Path tempDir) throws Exception {
        assertEquals("", WebViewer.summarizeThrowable(null));

        Exception root = new CertificateException("PKIX path building failed");
        Exception outer = new SSLHandshakeException("handshake aborted");
        outer.initCause(root);
        String summary = WebViewer.summarizeThrowable(outer);
        assertTrue(summary.contains("SSLHandshakeException: handshake aborted"));
        assertTrue(summary.contains("CertificateException: PKIX path building failed"));
        assertTrue(summary.contains(" <- "));

        Throwable c1 = new Throwable("A");
        Throwable c2 = new Throwable("B", c1);
        c1.initCause(c2);
        String cycleSummary = WebViewer.summarizeThrowable(c2);
        assertEquals("java.lang.Throwable: B <- java.lang.Throwable: A", cycleSummary);

        Throwable webkitSsl = new Throwable("SSL handshake failed");
        assertTrue(WebViewer.isSslHandshakeFailure(webkitSsl, ""));
        assertTrue(WebViewer.isSslHandshakeFailure(outer, ""));
        assertTrue(WebViewer.isSslHandshakeFailure(null, "java.lang.Throwable: SSL handshake failed"));
        assertFalse(WebViewer.isSslHandshakeFailure(new IOException("Connection refused"), "Connection refused"));

        String sslLog = WebViewer.formatLoadErrorLog("https://intranet.local/", webkitSsl);
        assertTrue(sslLog.contains("https://intranet.local/"));
        assertTrue(sslLog.contains("SSL handshake failed"));
        assertTrue(sslLog.contains(I18n.get("log.web.loadFailedSslHint")));

        String ioLog = WebViewer.formatLoadErrorLog("https://example.com/", new IOException("Timed out"));
        assertTrue(ioLog.contains("https://example.com/"));
        assertTrue(ioLog.contains("Timed out"));
        assertFalse(ioLog.contains(I18n.get("log.web.loadFailedSslHint")));

        String noExLog = WebViewer.formatLoadErrorLog("https://example.com/down", null);
        assertTrue(noExLog.contains("https://example.com/down"));

        assertEquals("[https://a.test/] boom (java.io.IOException: io)",
                WebViewer.formatWebErrorEvent("https://a.test/", "boom", new IOException("io")));
        assertEquals("[https://a.test/] java.io.IOException: io",
                WebViewer.formatWebErrorEvent("https://a.test/", "java.io.IOException: io", new IOException("io")));

        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path home = Files.writeString(webRoot.resolve("index.html"), "");
        String sslHtml = WebViewer.buildLoadErrorHtml(
                "https://intranet.local/",
                WebViewer.summarizeThrowable(webkitSsl),
                webRoot,
                home.toUri().toString(),
                LadderTheme.LIGHT);
        assertTrue(sslHtml.contains("<p class='hint'>"));
        assertTrue(sslHtml.contains(I18n.get("web.loadFailed.sslHint")));

        String plainHtml = WebViewer.buildLoadErrorHtml(
                "https://example.com/",
                "java.io.IOException: Connection timed out",
                webRoot,
                home.toUri().toString(),
                LadderTheme.LIGHT);
        assertFalse(plainHtml.contains("<p class='hint'>"));
    }

    @Test
    void trustedOriginsAllowlistAndNonErrorUntrustedLogWork(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path home = Files.writeString(webRoot.resolve("index.html"), "");

        assertEquals(Worker.State.CANCELLED,
                WebViewer.effectivePluginState(Worker.State.SUCCEEDED, "https://llama.mizog.net/", webRoot));
        assertEquals(Worker.State.SUCCEEDED,
                WebViewer.effectivePluginState(Worker.State.SUCCEEDED, "https://llama.mizog.net/chat",
                        webRoot, List.of("https://llama.mizog.net")));

        String trustedHttpsHtml = WebViewer.buildLoadErrorHtml(
                "https://llama.mizog.net/chat",
                "Timeout",
                webRoot,
                home.toUri().toString(),
                LadderTheme.LIGHT,
                Set.of("https://llama.mizog.net"));
        assertTrue(trustedHttpsHtml.contains("window.__decotofuErrorPage.retry()"));

        String untrustedHttpsHtml = WebViewer.buildLoadErrorHtml(
                "https://other.example/chat",
                "Timeout",
                webRoot,
                home.toUri().toString(),
                LadderTheme.LIGHT,
                Set.of("https://llama.mizog.net"));
        assertFalse(untrustedHttpsHtml.contains("window.__decotofuErrorPage.retry()"));

        String prevProp = System.getProperty(WebOriginPolicy.PROPERTY_TRUSTED_ORIGINS);
        System.setProperty(WebOriginPolicy.PROPERTY_TRUSTED_ORIGINS, "http://localhost:8080/app");
        List<Console.LogEntry> captured = new ArrayList<>();
        Consumer<Console.LogEntry> listener = captured::add;
        Console.addListener(listener);
        try {
            WebViewer viewer = new WebViewer();
            try {
                viewer.startUp(null, null, webRoot);
                assertTrue(viewer.getTrustedOrigins().contains("http://localhost:8080"));
                assertTrue(viewer.isLocationTrusted("http://localhost:8080/index.html"));
                assertFalse(viewer.isLocationTrusted("https://llama.mizog.net/"));

                viewer.setTrustedOrigins(List.of("https://llama.mizog.net/chat"));
                assertEquals(Set.of("https://llama.mizog.net", "http://localhost:8080"), viewer.getTrustedOrigins());
                assertTrue(viewer.isLocationTrusted("https://llama.mizog.net/"));
                assertTrue(viewer.isLocationTrusted("http://localhost:8080/"));

                viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, "https://llama.mizog.net/");
                assertEquals(Worker.State.SUCCEEDED, viewer.getWorkerState());

                viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, "https://untrusted.example/page");
                assertEquals(Worker.State.CANCELLED, viewer.getWorkerState());
                Console.LogEntry blockedEntry = captured.stream()
                        .filter(e -> (e.message() != null) && e.message().contains("https://untrusted.example/page"))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Expected untrusted origin log entry"));
                assertFalse(blockedEntry.error(), "Untrusted origin block log must not be marked as error");
            } finally {
                viewer.cleanUpNonUi();
            }
        } finally {
            Console.removeListener(listener);
            if (prevProp != null) {
                System.setProperty(WebOriginPolicy.PROPERTY_TRUSTED_ORIGINS, prevProp);
            } else {
                System.clearProperty(WebOriginPolicy.PROPERTY_TRUSTED_ORIGINS);
            }
        }
    }

    @Test
    void pdfNavigationSecurityAndDisplayLocationWork() {
        assertTrue(WebViewer.isLocalPdfNavigationAllowed(null));
        assertTrue(WebViewer.isLocalPdfNavigationAllowed(""));
        assertTrue(WebViewer.isLocalPdfNavigationAllowed("file:///C:/web/index.html"));
        assertFalse(WebViewer.isLocalPdfNavigationAllowed("https://llama.mizog.net/"));
        assertFalse(WebViewer.isLocalPdfNavigationAllowed("http://localhost:8080/"));

        WebViewer viewer = new WebViewer();
        try {
            assertNull(viewer.getDisplayLocation());
            viewer.setNonUiInterceptedPdfStateForTest("https://llama.mizog.net/chat", true);
            assertEquals("https://llama.mizog.net/chat", viewer.getDisplayLocation());
            viewer.load("https://example.com/next");
            assertEquals("https://llama.mizog.net/chat", viewer.getDisplayLocation());
            viewer.setNonUiInterceptedPdfStateForTest(null, false);
            assertNull(viewer.getDisplayLocation());
            viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, "about:blank");
            assertFalse(viewer.isOnErrorPage());
            viewer.load("https://example.com/reset");
            assertFalse(viewer.isOnErrorPage());
        } finally {
            viewer.cleanUpNonUi();
        }
        assertEquals(
                Set.of("downloadUrl", "downloadData", "beginBlobDownload",
                        "appendBlobChunk", "finishBlobDownload", "failBlobDownload"),
                publicApiMethodNames(WebViewer.DownloadBridge.class));
        assertEquals(
                Set.of("writeClipboard", "cancelPendingWrite", "readText", "readHtml"),
                publicApiMethodNames(WebViewer.ClipboardBridge.class));
        assertFalse(new WebViewer().isEditorFocused());
    }

    @Test
    void isLocalOriginReflectsTrustedLocalVsRemoteLocations(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path home = Files.writeString(webRoot.resolve("index.html"), "");

        WebViewer viewer = new WebViewer();
        try {
            viewer.setTrustedOrigins(List.of("https://trusted.example.com"));
            viewer.startUp(null, null, webRoot);
            assertFalse(viewer.isLocalOrigin(), "Origin locality must default fail-closed before load");

            viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, home.toUri().toString());
            assertEquals(Worker.State.SUCCEEDED, viewer.getWorkerState());
            assertTrue(viewer.isLocalOrigin(), "Local file under webRoot must be marked local");

            viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, "https://trusted.example.com/app");
            assertEquals(Worker.State.SUCCEEDED, viewer.getWorkerState());
            assertFalse(viewer.isLocalOrigin(), "Remote trusted HTTPS origin must not be treated as local");

            viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, home.toUri().toString());
            assertTrue(viewer.isLocalOrigin());

            viewer.handleNonUiStateForTest(Worker.State.SUCCEEDED, "https://untrusted.example.com/page");
            assertEquals(Worker.State.CANCELLED, viewer.getWorkerState());
            assertFalse(viewer.isLocalOrigin(), "Untrusted remote origin must clear local origin flag");
        } finally {
            viewer.cleanUpNonUi();
        }
    }

    @Test
    void builtInDbgRegistersBeforeExternalJarsIsolatesPopupsAndStaysSafeWhenUntrusted(@TempDir Path tempDir)
            throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path pluginsDir = Files.createDirectory(webRoot.resolve("plugins"));
        writeManifestPluginJar(pluginsDir.resolve("01-dup-dbg.jar"), DuplicateDbgJarPlugin.class.getName());

        Dbg builtInDbg = new Dbg();
        WebViewer mainViewer = new WebViewer();
        mainViewer.setDbg(builtInDbg);
        try {
            mainViewer.startUp(null, null, webRoot);
            assertEquals(0, duplicateDbgInitializeCalls, "External JAR colliding with built-in dbg must be skipped");
            assertSame(builtInDbg, mainViewer.findPlugin("dbg"));
            assertInstanceOf(WebViewerDebugHost.class, mainViewer.findPlugin("dbg"));

            List<WebPluginManager.PluginRecord> mainRecords = mainViewer.getPluginRecords();
            assertTrue(mainRecords.stream().anyMatch(r -> r.builtIn()
                    && "dbg".equals(r.functionName())
                    && (r.status() == WebPluginManager.PluginStatus.LOADED)));
            assertTrue(mainRecords.stream().anyMatch(r -> !r.builtIn()
                    && "dbg".equals(r.functionName())
                    && (r.status() == WebPluginManager.PluginStatus.SKIPPED_DUPLICATE)));

            WebViewer popupViewer = new WebViewer();
            try {
                popupViewer.startUpPopup(null, List.of(), webRoot, List.of(mainViewer.findPlugin("dbg")));
                WebViewerPlugin popupDbg = popupViewer.findPlugin("dbg");
                assertInstanceOf(Dbg.class, popupDbg);
                assertNotSame(builtInDbg, popupDbg);
                assertTrue(popupViewer.getPluginRecords().stream().anyMatch(r -> r.builtIn()
                        && "dbg".equals(r.functionName())
                        && (r.status() == WebPluginManager.PluginStatus.LOADED)
                        && "isolated".equals(r.detail())));
            } finally {
                popupViewer.cleanUpNonUi();
            }

            assertEquals(Worker.State.CANCELLED,
                    WebViewer.effectivePluginState(Worker.State.SUCCEEDED, "https://untrusted.example/page", webRoot));
            assertDoesNotThrow(builtInDbg::onUntrustedPageLoaded);
            assertSame(builtInDbg, mainViewer.findPlugin("dbg"));
        } finally {
            mainViewer.cleanUpNonUi();
        }
    }

    private static void flushFxIfRunning() {
        if (Platform.isFxApplicationThread()) {
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.runLater(latch::countDown);
            latch.await(5, TimeUnit.SECONDS);
        } catch (IllegalStateException ignored) {
            // JavaFX toolkit not running in this test process
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
