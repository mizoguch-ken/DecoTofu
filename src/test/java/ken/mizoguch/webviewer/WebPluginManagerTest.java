package ken.mizoguch.webviewer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javafx.concurrent.Worker;
import javafx.scene.image.Image;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import ken.mizoguch.ladders.LadderTheme;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WebPluginManager}.
 */
class WebPluginManagerTest {

    private static final List<String> EVENTS = new ArrayList<>();
    private static int duplicateInitCount;
    private static final Map<String, ClassLoader> CAPTURED_LOADERS = new LinkedHashMap<>();
    private static final Map<String, Class<?>> CAPTURED_SHARED_CLASSES = new LinkedHashMap<>();
    private static final Map<String, String> CAPTURED_RESOURCES = new LinkedHashMap<>();

    @BeforeEach
    void reset() {
        EVENTS.clear();
        duplicateInitCount = 0;
        CAPTURED_LOADERS.clear();
        CAPTURED_SHARED_CLASSES.clear();
        CAPTURED_RESOURCES.clear();
    }

    @AfterEach
    void tearDownSharedLibraries() {
        SharedPluginLibraries.clearCacheForTest();
    }

    private abstract static class StubPlugin implements WebViewerPlugin {

        @Override
        public void state(Worker.State state) {
        }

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

    private static final class BuiltInPluginA extends StubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            EVENTS.add("init:a");
        }

        @Override
        public String functionName() {
            return "alpha";
        }

        @Override
        public void close() {
            EVENTS.add("close:a");
        }
    }

    private static final class BuiltInPluginB extends StubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            EVENTS.add("init:b");
        }

        @Override
        public String functionName() {
            return "beta";
        }

        @Override
        public void close() {
            EVENTS.add("close:b");
        }
    }

    public static final class DuplicateAlphaJar extends StubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            duplicateInitCount++;
        }

        @Override
        public String functionName() {
            return "alpha";
        }

        @Override
        public void close() {
            EVENTS.add("close:dup");
        }
    }

    public static final class FailingJarPlugin extends StubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            throw new IllegalStateException("init failed");
        }

        @Override
        public String functionName() {
            return "broken";
        }

        @Override
        public void close() {
            EVENTS.add("close:broken-cleanup");
        }
    }

    public static final class ValidGammaJar extends StubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            EVENTS.add("init:gamma");
        }

        @Override
        public String functionName() {
            return "gamma";
        }

        @Override
        public void close() {
            EVENTS.add("close:gamma");
        }
    }

    private static void writeEmptyZipJar(Path jarPath) throws IOException {
        try (OutputStream out = Files.newOutputStream(jarPath);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("dummy.txt"));
            zip.write("hi".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    private static void writeManifestJar(Path jarPath, String mainClass) throws IOException {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        if (mainClass != null) {
            manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, mainClass);
        }
        try (OutputStream out = Files.newOutputStream(jarPath);
                JarOutputStream jar = new JarOutputStream(out, manifest)) {
            jar.flush();
        }
    }

    @Test
    void loadsBuiltInsAndExternalJarsTracksDiagnosticsAndClosesLifo(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path pluginsDir = Files.createDirectory(webRoot.resolve("plugins"));
        writeEmptyZipJar(pluginsDir.resolve("01-no-manifest.jar"));
        writeManifestJar(pluginsDir.resolve("02-non-plugin.jar"), String.class.getName());
        writeManifestJar(pluginsDir.resolve("03-dup.jar"), DuplicateAlphaJar.class.getName());
        writeManifestJar(pluginsDir.resolve("04-fail.jar"), FailingJarPlugin.class.getName());
        writeManifestJar(pluginsDir.resolve("05-gamma.jar"), ValidGammaJar.class.getName());

        WebViewer host = new WebViewer();
        WebPluginManager manager = new WebPluginManager();
        AtomicBoolean cleanedUp = new AtomicBoolean(false);

        assertTrue(manager.registerBuiltIns(host, List.of(new BuiltInPluginA(), new BuiltInPluginB()), cleanedUp));
        manager.loadExternalPlugins(host, webRoot, cleanedUp);

        assertEquals(0, duplicateInitCount);
        assertEquals(List.of("init:a", "init:b", "close:broken-cleanup", "init:gamma"), EVENTS);

        List<WebPluginManager.PluginRecord> records = manager.snapshotRecords();
        assertEquals(7, records.size());
        assertEquals(WebPluginManager.PluginStatus.LOADED, records.get(0).status());
        assertEquals(WebPluginManager.PluginStatus.LOADED, records.get(1).status());
        assertEquals(WebPluginManager.PluginStatus.SKIPPED_NON_PLUGIN, records.get(2).status());
        assertEquals(WebPluginManager.PluginStatus.SKIPPED_NON_PLUGIN, records.get(3).status());
        assertEquals(WebPluginManager.PluginStatus.SKIPPED_DUPLICATE, records.get(4).status());
        assertEquals(WebPluginManager.PluginStatus.FAILED, records.get(5).status());
        assertEquals("init failed", records.get(5).detail());
        assertEquals(WebPluginManager.PluginStatus.LOADED, records.get(6).status());

        JsonArray json = JsonParser.parseString(manager.recordsToJson()).getAsJsonArray();
        assertEquals(7, json.size());
        JsonObject last = json.get(6).getAsJsonObject();
        assertEquals("gamma", last.get("functionName").getAsString());
        assertEquals("LOADED", last.get("status").getAsString());

        EVENTS.clear();
        cleanedUp.set(true);
        manager.closeAll(host);
        manager.closeAll(host);

        assertEquals(List.of("close:gamma", "close:b", "close:a"), EVENTS);
    }

    public static final class SharedSerialLikeJar extends StubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            captureSharedState("serial", "test.privatea.OnlyA");
        }

        @Override
        public String functionName() {
            return "serialLike";
        }

        @Override
        public void close() {
        }
    }

    public static final class SharedOnlineArtLikeJar extends StubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            captureSharedState("onlineart", "test.privateb.OnlyB");
        }

        @Override
        public String functionName() {
            return "onlineartLike";
        }

        @Override
        public void close() {
        }
    }

    public static final class SharedReloadedJar extends StubPlugin {

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            captureSharedState("reloaded", null);
        }

        @Override
        public String functionName() {
            return "reloadedLike";
        }

        @Override
        public void close() {
        }
    }

    private static void captureSharedState(String key, String privateClassName) {
        ClassLoader tccl = Thread.currentThread().getContextClassLoader();
        CAPTURED_LOADERS.put(key, tccl);
        try {
            Class<?> sharedClass = tccl.loadClass("gnu.io.NativeResource");
            CAPTURED_SHARED_CLASSES.put(key, sharedClass);
            try (InputStream in = sharedClass.getResourceAsStream("/native/test/marker.txt")) {
                CAPTURED_RESOURCES.put(key, (in != null)
                        ? new String(in.readAllBytes(), StandardCharsets.UTF_8)
                        : null);
            }
            if (privateClassName != null) {
                Class<?> ownClass = tccl.loadClass(privateClassName);
                assertSame(tccl, ownClass.getClassLoader(), "Private plugin class must use child loader");
            }
        } catch (IOException | ClassNotFoundException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static byte[] generateEmptyPublicClassBytes(String internalName) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                internalName, null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(1, 1);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static void writeManifestJarWithEntries(
            Path jarPath, String mainClass, Map<String, byte[]> entries) throws IOException {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, mainClass);
        try (OutputStream out = Files.newOutputStream(jarPath);
                JarOutputStream jar = new JarOutputStream(out, manifest)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                jar.putNextEntry(new ZipEntry(entry.getKey()));
                jar.write(entry.getValue());
                jar.closeEntry();
            }
        }
    }

    @Test
    void sharedNrJavaSerialClassesLoadOnceAcrossMultiplePluginsAndReloads(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path pluginsDir = Files.createDirectory(webRoot.resolve("plugins"));
        byte[] nrBytes = generateEmptyPublicClassBytes("gnu/io/NativeResource");
        byte[] markerBytes = "native-marker-ok".getBytes(StandardCharsets.UTF_8);

        Map<String, byte[]> serialEntries = new LinkedHashMap<>();
        serialEntries.put("gnu/io/NativeResource.class", nrBytes);
        serialEntries.put("native/test/marker.txt", markerBytes);
        serialEntries.put("test/privatea/OnlyA.class", generateEmptyPublicClassBytes("test/privatea/OnlyA"));
        Path jarA = pluginsDir.resolve("01-serial-like.jar");
        writeManifestJarWithEntries(jarA, SharedSerialLikeJar.class.getName(), serialEntries);

        Map<String, byte[]> onlineArtEntries = new LinkedHashMap<>();
        onlineArtEntries.put("gnu/io/NativeResource.class", nrBytes);
        onlineArtEntries.put("native/test/marker.txt", markerBytes);
        onlineArtEntries.put("test/privateb/OnlyB.class", generateEmptyPublicClassBytes("test/privateb/OnlyB"));
        Path jarB = pluginsDir.resolve("02-onlineart-like.jar");
        writeManifestJarWithEntries(jarB, SharedOnlineArtLikeJar.class.getName(), onlineArtEntries);

        WebViewer host = new WebViewer();
        WebPluginManager manager = new WebPluginManager();
        AtomicBoolean cleanedUp = new AtomicBoolean(false);
        manager.loadExternalPlugins(host, webRoot, cleanedUp);

        Class<?> nrA = CAPTURED_SHARED_CLASSES.get("serial");
        Class<?> nrB = CAPTURED_SHARED_CLASSES.get("onlineart");
        assertNotNull(nrA);
        assertSame(nrA, nrB, "Multiple plugins bundling nrjavaserial must share one Class<?>");
        assertSame(nrA.getClassLoader(), nrB.getClassLoader());
        assertNotSame(CAPTURED_LOADERS.get("serial"), nrA.getClassLoader());
        assertNotSame(CAPTURED_LOADERS.get("onlineart"), nrB.getClassLoader());
        assertEquals("native-marker-ok", CAPTURED_RESOURCES.get("serial"));
        assertEquals("native-marker-ok", CAPTURED_RESOURCES.get("onlineart"));
        assertThrows(ClassNotFoundException.class,
                () -> CAPTURED_LOADERS.get("onlineart").loadClass("test.privatea.OnlyA"));

        manager.closeAll(host);
        Files.delete(jarA);
        Files.delete(jarB);

        Map<String, byte[]> reloadedEntries = new LinkedHashMap<>();
        reloadedEntries.put("gnu/io/NativeResource.class", nrBytes);
        Path jarC = pluginsDir.resolve("03-reloaded.jar");
        writeManifestJarWithEntries(jarC, SharedReloadedJar.class.getName(), reloadedEntries);

        WebPluginManager secondManager = new WebPluginManager();
        secondManager.loadExternalPlugins(host, webRoot, new AtomicBoolean(false));
        assertSame(nrA, CAPTURED_SHARED_CLASSES.get("reloaded"),
                "Reloading WebViewer must reuse the JVM-scoped shared native library loader");
        secondManager.closeAll(host);
        Files.delete(jarC);
    }

    private static final class IsolatedPopupTestPlugin extends StubPlugin {

        private final String tag;
        private WebViewerPlugin boundHost;

        IsolatedPopupTestPlugin(String tag) {
            this.tag = tag;
        }

        @Override
        public PopupPolicy popupPolicy() {
            return PopupPolicy.ISOLATED;
        }

        @Override
        public WebViewerPlugin createPopupInstance() {
            return new IsolatedPopupTestPlugin(tag + "-popup");
        }

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            boundHost = webViewer;
            EVENTS.add("init:" + tag);
        }

        @Override
        public void onLanguageChanged(Locale locale) {
            EVENTS.add("lang:" + tag);
        }

        @Override
        public String functionName() {
            return tag;
        }

        @Override
        public void close() {
            EVENTS.add("close:" + tag);
        }
    }

    private static final class SharedPopupTestPlugin extends StubPlugin {

        @Override
        public PopupPolicy popupPolicy() {
            return PopupPolicy.SHARED;
        }

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            EVENTS.add("init:shared");
        }

        @Override
        public void onLanguageChanged(Locale locale) {
            EVENTS.add("lang:shared");
        }

        @Override
        public String functionName() {
            return "sharedOne";
        }

        @Override
        public void close() {
            EVENTS.add("close:shared");
        }
    }

    private static final class NonePopupTestPlugin extends StubPlugin {

        @Override
        public PopupPolicy popupPolicy() {
            return PopupPolicy.NONE;
        }

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            EVENTS.add("init:none");
        }

        @Override
        public String functionName() {
            return "noneOne";
        }

        @Override
        public void close() {
            EVENTS.add("close:none");
        }
    }

    private static final class FailingIsolatedPopupTestPlugin extends StubPlugin {

        @Override
        public PopupPolicy popupPolicy() {
            return PopupPolicy.ISOLATED;
        }

        @Override
        public WebViewerPlugin createPopupInstance() throws ReflectiveOperationException {
            throw new InstantiationException("cannot instantiate popup");
        }

        @Override
        public void initialize(WebViewerPlugin webViewer) {
        }

        @Override
        public String functionName() {
            return "failingIsolated";
        }

        @Override
        public void close() {
            EVENTS.add("close:failingIsolated");
        }
    }

    @Test
    void popupPluginsRespectIsolatedSharedAndNonePoliciesAndLifecycle() {
        IsolatedPopupTestPlugin parentIsoA = new IsolatedPopupTestPlugin("isoA");
        SharedPopupTestPlugin parentShared = new SharedPopupTestPlugin();
        NonePopupTestPlugin parentNone = new NonePopupTestPlugin();
        FailingIsolatedPopupTestPlugin parentFailing = new FailingIsolatedPopupTestPlugin();
        IsolatedPopupTestPlugin parentIsoB = new IsolatedPopupTestPlugin("isoB");

        WebViewer parentHost = new WebViewer();
        WebViewer popupHost = new WebViewer();
        WebPluginManager popupManager = new WebPluginManager();
        AtomicBoolean cleanedUp = new AtomicBoolean(false);

        popupManager.registerPopupPlugins(
                popupHost,
                List.of(parentIsoA, parentShared, parentNone, parentFailing, parentIsoB),
                LadderTheme.DARK,
                cleanedUp);

        assertEquals(List.of("init:isoA-popup", "init:isoB-popup"), EVENTS);
        List<WebViewerPlugin> exposed = popupManager.snapshotPlugins();
        assertEquals(3, exposed.size());
        assertNotSame(parentIsoA, exposed.get(0));
        assertSame(parentHost != popupHost ? popupHost : null,
                ((IsolatedPopupTestPlugin) exposed.get(0)).boundHost);
        assertSame(parentShared, exposed.get(1));
        assertNotSame(parentIsoB, exposed.get(2));

        List<WebViewerPlugin> owned = popupManager.snapshotOwnedPlugins();
        assertEquals(2, owned.size());
        assertSame(exposed.get(0), owned.get(0));
        assertSame(exposed.get(2), owned.get(1));

        List<WebPluginManager.PluginRecord> records = popupManager.snapshotRecords();
        assertEquals(5, records.size());
        assertEquals(WebPluginManager.PluginStatus.LOADED, records.get(0).status());
        assertEquals("isolated", records.get(0).detail());
        assertEquals(WebPluginManager.PluginStatus.LOADED, records.get(1).status());
        assertEquals("shared", records.get(1).detail());
        assertEquals(WebPluginManager.PluginStatus.SKIPPED_POPUP_DISABLED, records.get(2).status());
        assertEquals(WebPluginManager.PluginStatus.FAILED, records.get(3).status());
        assertEquals("cannot instantiate popup", records.get(3).detail());
        assertEquals(WebPluginManager.PluginStatus.LOADED, records.get(4).status());

        EVENTS.clear();
        popupManager.notifyPopupLanguageChanged(popupHost, Locale.JAPANESE);
        assertEquals(List.of("lang:isoA-popup", "lang:isoB-popup"), EVENTS);

        EVENTS.clear();
        cleanedUp.set(true);
        popupManager.closeAll(popupHost);
        assertEquals(List.of("close:isoB-popup", "close:isoA-popup"), EVENTS);
    }

    private static final class SameNameIsolatedPopupPlugin extends StubPlugin {

        private final String fn_;
        private WebViewerPlugin boundHost;

        SameNameIsolatedPopupPlugin(String fn) {
            fn_ = fn;
        }

        @Override
        public PopupPolicy popupPolicy() {
            return PopupPolicy.ISOLATED;
        }

        @Override
        public WebViewerPlugin createPopupInstance() {
            return new SameNameIsolatedPopupPlugin(fn_);
        }

        @Override
        public void initialize(WebViewerPlugin webViewer) {
            boundHost = webViewer;
            EVENTS.add("init:" + fn_);
        }

        @Override
        public String functionName() {
            return fn_;
        }

        @Override
        public void close() {
            EVENTS.add("close:" + fn_);
        }
    }

    @Test
    void findPluginResolvesMainAndIsolatedPopupSiblingPlugins(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path pluginsDir = Files.createDirectory(webRoot.resolve("plugins"));
        writeManifestJar(pluginsDir.resolve("01-gamma.jar"), ValidGammaJar.class.getName());

        WebViewer mainHost = new WebViewer();
        WebPluginManager mainManager = new WebPluginManager();
        AtomicBoolean cleanedUp = new AtomicBoolean(false);
        SameNameIsolatedPopupPlugin parentIso = new SameNameIsolatedPopupPlugin("webauto");
        SharedPopupTestPlugin parentShared = new SharedPopupTestPlugin();
        NonePopupTestPlugin parentNone = new NonePopupTestPlugin();

        assertTrue(mainManager.registerBuiltIns(mainHost, List.of(parentIso, parentShared, parentNone), cleanedUp));
        mainManager.loadExternalPlugins(mainHost, webRoot, cleanedUp);

        assertSame(parentIso, mainManager.findPlugin("webauto"));
        assertSame(parentShared, mainManager.findPlugin("sharedOne"));
        assertNotNull(mainManager.findPlugin("gamma"));
        assertNull(mainManager.findPlugin("unknown"));
        assertNull(mainManager.findPlugin(""));
        assertNull(mainManager.findPlugin("   "));
        assertNull(mainManager.findPlugin(null));

        WebViewer popupHost = new WebViewer();
        popupHost.startUpPopup(null, List.of(), webRoot, mainManager.snapshotPlugins());
        WebViewerPlugin popupWebAuto = popupHost.findPlugin("webauto");
        assertNotNull(popupWebAuto);
        assertNotSame(parentIso, popupWebAuto);
        assertSame(popupHost, ((SameNameIsolatedPopupPlugin) popupWebAuto).boundHost);
        assertSame(parentShared, popupHost.findPlugin("sharedOne"));
        assertNull(popupHost.findPlugin("noneOne"));

        cleanedUp.set(true);
        popupHost.cleanUpNonUi();
        mainManager.closeAll(mainHost);
    }
}
