package ken.mizoguch.webviewer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WebPluginManager}.
 */
class WebPluginManagerTest {

    private static final List<String> EVENTS = new ArrayList<>();
    private static int duplicateInitCount;

    @BeforeEach
    void reset() {
        EVENTS.clear();
        duplicateInitCount = 0;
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
}
