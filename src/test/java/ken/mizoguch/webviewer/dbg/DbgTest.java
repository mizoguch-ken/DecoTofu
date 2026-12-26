package ken.mizoguch.webviewer.dbg;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import javafx.application.Platform;
import ken.mizoguch.decotofu.I18n;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * test of the names the page of the WebViewer uses on the plug-in : the page writes the names
 * in its javascript, so a name which is renamed or removed breaks the pages which are already
 * written.
 *
 * @author mizoguch-ken
 */
class DbgTest {

    /**
     * the name of the object of the plug-in in the javascript of the page
     */
    private static final String FUNCTION_NAME = "dbg";

    /**
     * the agent the plug-in writes in the page and the page of the panel of the plug-in, kept under
     * the tree of the plug-in
     */
    private static final String AGENT = "agent.js";
    private static final String PANEL = "devtools/index.html";

    private static void assertCallable(String name, Class<?>... arguments) {
        try {
            assertNotNull(Dbg.class.getMethod(name, arguments));
        } catch (NoSuchMethodException ex) {
            fail("the page calls [" + name + "] of the plug-in", ex);
        }
    }

    @Test
    public void theNameOfTheObjectOfThePageIsKept() throws Exception {
        Field field = Dbg.class.getDeclaredField("FUNCTION_NAME");

        field.setAccessible(true);
        assertEquals(FUNCTION_NAME, field.get(null));
    }

    @Test
    public void theFunctionsOfThePageAreCallable() throws Exception {
        assertCallable("licenses");
        assertCallable("firebug");
        assertCallable("functionName");
        assertCallable("setConsoleOut", boolean.class);
        assertCallable("info", String.class);
        assertCallable("log", String.class);
        assertCallable("error", String.class);
        assertCallable("warn", String.class);
        assertCallable("initialize", ken.mizoguch.webviewer.plugin.WebViewerPlugin.class);
        assertCallable("close");
    }

    @Test
    public void theFunctionsOfTheDebuggerOfThePageAreCallable() throws Exception {
        assertCallable("devtools");
        assertCallable("devtoolsClose");
        assertCallable("isDevtools");
        assertCallable("setConsoleHook", boolean.class);
        assertCallable("isConsoleHook");
        assertCallable("journal", String.class, String.class);
        assertCallable("save", String.class, String.class);
        assertCallable("cmd", String.class, String.class);
        assertCallable("up", String.class, String.class);
        assertCallable("clear");
        assertCallable("version");
    }

    @Test
    public void thePanelOfThePlugInIsOpenedOnAPageOfItsOwn() throws Exception {
        assertCallable("devtools");
        assertFalse(new Dbg().isDevtools(), "the panel of the plug-in is not opened before the page asks for it");
        assertFalse(new Dbg().isConsoleHook(), "the plug-in reads nothing before the page asks for it");
    }

    @Test
    public void theJarOfThePlugInIsRunAloneForTheTestOfThePanel() throws Exception {
        assertNotNull(Dbg.class.getMethod("main", String[].class));
    }

    @Test
    public void theWindowOfTheTestIsMadeByTheToolkitOfJavaFX() throws Exception {
        assertTrue(Modifier.isPublic(Harness.class.getModifiers()),
                "the window of the test is public for the toolkit of javafx");
        assertTrue(Modifier.isPublic(Harness.class.getConstructor().getModifiers()),
                "the toolkit of javafx makes the window of the test without an argument");
    }

    @Test
    public void theFilesOfThePlugInAreRemovedWhenThePlugInCloses() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException ex) {
        }

        Dbg plugin = new Dbg();
        Path local = plugin.files();

        assertTrue(Files.isDirectory(local), "the plug-in writes the files of its panel for the run");
        assertTrue(Files.exists(local.resolve(Dbg.DBG_TREE).resolve(AGENT)),
                "the plug-in writes the agent of the page in the directory of the run");
        assertTrue(Files.exists(local.resolve(Dbg.DBG_TREE).resolve(PANEL)),
                "the plug-in writes the page of its panel in the directory of the run");
        assertFalse(Files.exists(local.resolve("firebug-lite")),
                "firebug-lite is lazily omitted until firebug() is requested");

        assertEquals(local, plugin.firebugFiles());
        assertTrue(Files.exists(local.resolve("firebug-lite/build/firebug-lite-beta.js")),
                "firebugFiles() unpacks firebug-lite on demand");

        plugin.close();
        assertFalse(Files.exists(local), "the plug-in removes the files it wrote for the run");
    }

    @Test
    public void theJournalOfThePageIsWrittenInAFileOfThePlugIn() throws Exception {
        Dbg plugin = new Dbg();

        plugin.up(Bridge.LOG, "{\"level\":\"warn\",\"time\":1700000000000,\"src\":\"page\",\"args\":["
                + "{\"t\":\"string\",\"v\":\"a message of the page\"}]}");
        plugin.up(Bridge.NET, "{\"method\":\"GET\",\"url\":\"a file of the page\",\"status\":200,"
                + "\"kind\":\"xhr\",\"time\":1700000001000,\"duration\":12,\"size\":120}");

        String kept = plugin.save("console", "journal.txt");

        assertTrue(kept.contains("\"file\":\"journal.txt\""), "the plug-in gives the file it wrote");
        assertTrue(kept.contains("\"count\":1"), "the plug-in gives the number of the messages it wrote");

        String text = Files.readString(plugin.files().resolve("journal.txt"));

        assertTrue(text.contains("warn: a message of the page"), "the file holds the message of the page");
        assertFalse(text.contains(" \n"), "the plug-in writes no space at the end of a line");

        kept = plugin.save("network", "journal.json");
        assertTrue(kept.contains("\"count\":1"), "the plug-in counts the requests of the page");
        assertTrue(Files.readString(plugin.files().resolve("journal.json")).contains("a file of the page"),
                "the file holds the request of the page in json");

        assertTrue(plugin.save("console", "../an other file.txt").contains("Incorrect file path"),
                "the plug-in writes its file under the directory of the run only");

        plugin.clear();
        assertTrue(plugin.save("console", "an empty file.txt").contains("\"count\":0"),
                "the plug-in tells the user it wrote no message");
        assertEquals("", Files.readString(plugin.files().resolve("an empty file.txt")),
                "the plug-in writes an empty file when the page wrote no message");
        plugin.close();
    }

    @Test
    public void theLicensesAreLoadedForThePlugIn() {
        Licenses licenses = new Licenses();

        assertTrue(licenses.text().contains("Third Party Licenses"));
    }

    @Test
    public void consoleOutMirroringDebugClearSplitAndClipboardCopyWork() throws Exception {
        assertCallable("isConsoleOut");
        assertCallable("debug", String.class);
        assertCallable("clearConsole");
        assertCallable("clearNetwork");
        assertCallable("copyText", String.class);

        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException ex) {
        }

        List<String> hostWrites = new ArrayList<>();
        Dbg plugin = new Dbg();
        plugin.initialize(new ken.mizoguch.webviewer.plugin.WebViewerPlugin() {
            @Override
            public void initialize(ken.mizoguch.webviewer.plugin.WebViewerPlugin webViewer) {
            }

            @Override
            public String functionName() {
                return "test";
            }

            @Override
            public void state(javafx.concurrent.Worker.State state) {
            }

            @Override
            public void close() {
            }

            @Override
            public javafx.stage.Stage stage() {
                return null;
            }

            @Override
            public List<javafx.scene.image.Image> icons() {
                return List.of();
            }

            @Override
            public javafx.scene.web.WebEngine webEngine() {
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
                hostWrites.add(name + "|" + err + "|" + msg);
            }
        });

        try {
            assertFalse(plugin.isConsoleOut());
            plugin.setConsoleOut(true);
            assertTrue(plugin.isConsoleOut());

            plugin.up(Bridge.LOG, "{\"level\":\"warn\",\"time\":1700000000000,\"src\":\"page\",\"args\":["
                    + "{\"t\":\"string\",\"v\":\"mirrored page msg\"}]}");
            assertEquals(1, hostWrites.size());
            assertTrue(hostWrites.get(0).contains("mirrored page msg"));

            plugin.up(Bridge.NET, "{\"method\":\"GET\",\"url\":\"u\",\"status\":200}");
            plugin.clearNetwork();
            assertEquals("[]", plugin.journal("network", "10"));
            assertTrue(plugin.journal("console", "10").contains("mirrored page msg"));

            plugin.debug("debug msg");
            plugin.clearConsole();
            assertEquals("[]", plugin.journal("console", "10"));

            assertFalse(plugin.copyText(null));
            assertTrue(plugin.copyText("dbg copy check"));
        } finally {
            plugin.close();
        }
    }

    @Test
    public void i18nBundleAndDynamicLanguageAreSupported() {
        for (String key : List.of("dbg.devtools.title", "dbg.save.pathIncorrect",
                "dbg.cmd.incorrectWorkName", "dbg.script.invalidFunctionName", "dbg.licenses.title")) {
            assertNotEquals(key, I18n.get(Locale.ENGLISH, key), key);
            assertNotEquals(key, I18n.get(Locale.JAPANESE, key), key);
        }

        Dbg plugin = new Dbg();
        try {
            System.setProperty(I18n.PROPERTY_LANGUAGE, I18n.LANG_JA);
            assertTrue(plugin.panelState().contains("\"lang\":\"ja\""));
            assertTrue(plugin.save("console", "../bad.txt").contains("ファイルパスが不正です"));
            assertTrue(plugin.cmd("bad name!", "{}").contains("ページの処理名が不正です"));

            System.setProperty(I18n.PROPERTY_LANGUAGE, I18n.LANG_EN);
            assertTrue(plugin.panelState().contains("\"lang\":\"en\""));
            assertTrue(plugin.save("console", "../bad.txt").contains("Incorrect file path"));
            assertTrue(plugin.cmd("bad name!", "{}").contains("incorrect name of the work of the page"));
        } finally {
            System.clearProperty(I18n.PROPERTY_LANGUAGE);
            I18n.resetToSystemDefault();
            plugin.close();
        }
    }

    @Test
    public void jsApiPanelApiAndAgentUpBridgeExposeOnlyIntendedMethodsAndTrackLastError() {
        Dbg plugin = new Dbg();
        try {
            Object pageApi = plugin.jsApi();
            assertNotNull(pageApi);
            assertEquals(Dbg.PageJsApi.class, pageApi.getClass());
            Set<String> pageMethods = Arrays.stream(pageApi.getClass().getMethods())
                    .filter(m -> m.getDeclaringClass() != Object.class)
                    .map(Method::getName)
                    .collect(Collectors.toSet());
            assertTrue(pageMethods.containsAll(Set.of(
                    "devtools", "devtoolsClose", "isDevtools", "setConsoleHook", "isConsoleHook",
                    "journal", "cmd", "up", "clear", "clearConsole", "clearNetwork",
                    "copyText", "save", "exportJournal", "version", "setConsoleOut", "isConsoleOut",
                    "log", "info", "warn", "error", "debug", "licenses", "status", "lastError")));
            for (String forbidden : Set.of("initialize", "close", "state", "stage", "icons",
                    "webEngine", "webPath", "write", "writeStackTrace", "locale",
                    "onLanguageChanged", "theme", "themeStylesheetUrl", "onThemeChanged",
                    "functionName", "jsApi", "main", "onUntrustedPageLoaded")) {
                assertFalse(pageMethods.contains(forbidden), "PageJsApi leaked " + forbidden);
            }

            Object panelApi = plugin.panelApi();
            assertEquals(Dbg.PanelJsApi.class, panelApi.getClass());
            Set<String> panelMethods = Arrays.stream(panelApi.getClass().getMethods())
                    .filter(m -> m.getDeclaringClass() != Object.class)
                    .map(Method::getName)
                    .collect(Collectors.toSet());
            assertTrue(panelMethods.containsAll(Set.of(
                    "cmd", "journal", "save", "exportJournal", "clear", "clearConsole",
                    "clearNetwork", "copyText", "licenses", "version", "theme", "setTheme")));
            assertFalse(panelMethods.contains("initialize"));
            assertFalse(panelMethods.contains("firebug"));

            Set<String> agentUpMethods = Arrays.stream(Dbg.AgentUpBridge.class.getMethods())
                    .filter(m -> m.getDeclaringClass() != Object.class)
                    .map(Method::getName)
                    .collect(Collectors.toSet());
            assertEquals(Set.of("up"), agentUpMethods);
            assertEquals(1, Dbg.AgentUpBridge.class.getDeclaredConstructors().length);
            assertTrue(Modifier.isPrivate(Dbg.AgentUpBridge.class.getDeclaredConstructors()[0].getModifiers()));

            assertNull(plugin.lastError());
            plugin.write("dbg", "something went wrong", true);
            assertEquals("something went wrong", plugin.lastError());
            String status = plugin.status();
            assertTrue(status.contains("\"lastError\":\"something went wrong\""));
            assertTrue(status.contains("\"theme\":\"light\"") || status.contains("\"theme\":\"dark\""));

            assertTrue(plugin.save("console", "dbg/overwrite.html").contains("Incorrect file path"));
            String beforeMalformed = plugin.journal("console", "10");
            plugin.up(Bridge.LOG, "{\"broken\":");
            assertEquals(beforeMalformed, plugin.journal("console", "10"));
        } finally {
            plugin.close();
        }
    }

    @Test
    public void cmdAllowlistPageUriTraversalAndDevToolsPrefixBoundaryAreEnforced() throws Exception {
        Dbg plugin = new Dbg();
        try {
            assertTrue(plugin.cmd("unknownValidIdent", "{}").contains("incorrect name"));
            assertTrue(plugin.cmd("toString", "{}").contains("incorrect name"));
            assertTrue(plugin.cmd("page", "{}").contains("\"id\":"));
            assertThrows(IllegalArgumentException.class, () -> plugin.pageUri("../secret.txt"));

            java.nio.file.Path dbgDir = plugin.files().toAbsolutePath().normalize().resolve(Dbg.DBG_TREE);
            java.nio.file.Path siblingDir = dbgDir.resolveSibling(Dbg.DBG_TREE + "2");
            assertTrue(DevTools.isTrustedPanelLocation(dbgDir.resolve("devtools/index.html").toUri().toString(), dbgDir));
            assertFalse(DevTools.isTrustedPanelLocation(siblingDir.resolve("index.html").toUri().toString(), dbgDir));
            assertFalse(DevTools.isTrustedPanelLocation(dbgDir.resolve("../other.html").toUri().toString(), dbgDir));
        } finally {
            plugin.close();
        }
    }
}
