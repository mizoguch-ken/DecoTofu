package ken.mizoguch.webviewer;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Collectors;
import javafx.concurrent.Worker;
import javafx.scene.image.Image;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import ken.mizoguch.ladders.LaddersPlugin;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemPlugin;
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
    private static final List<String> FIRST_THEMES = new ArrayList<>();
    private static final List<Worker.State> SECOND_STATES = new ArrayList<>();
    private static int duplicateInitializeCalls;
    private static int duplicateCloseCalls;

    @BeforeEach
    void resetPluginCounters() {
        INIT_ORDER.clear();
        CLOSE_ORDER.clear();
        FIRST_STATES.clear();
        FIRST_THEMES.clear();
        SECOND_STATES.clear();
        duplicateInitializeCalls = 0;
        duplicateCloseCalls = 0;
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
        assertTrue(darkHtml.contains("Retry"));
        assertTrue(darkHtml.contains("Return Home"));

        String untrustedHtml = WebViewer.buildLoadErrorHtml(
                "https://untrusted.example/<bad>",
                "Timeout",
                webRoot,
                home.toUri().toString(),
                LadderTheme.LIGHT);
        assertTrue(untrustedHtml.contains("background:#f8fafc"));
        assertTrue(untrustedHtml.contains("https://untrusted.example/&lt;bad&gt;"));
        assertFalse(untrustedHtml.contains(">Retry<"));
        assertTrue(untrustedHtml.contains("Return Home"));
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
            assertEquals("dark", viewer.theme());
            assertEquals(LadderTheme.resolveStylesheetUrl(LadderTheme.DARK), viewer.themeStylesheetUrl());

            viewer.dispatchPluginThemeChanged(viewer.theme());
            assertEquals(List.of("dark"), FIRST_THEMES);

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
}
