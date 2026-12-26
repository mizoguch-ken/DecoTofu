package ken.mizoguch.webviewer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WebSettingsStore}.
 */
class WebSettingsStoreTest {

    @Test
    void roundTripSaveAndLoadPreservesShellSettings(@TempDir Path tempDir) {
        Path file = tempDir.resolve("sub").resolve("properties.xml");
        WebSettingsStore.Settings s = new WebSettingsStore.Settings();
        s.language = I18n.LANG_JA;
        s.stageMaximized = true;
        s.stageWidth = 1024.0;
        s.stageHeight = 768.0;
        s.stageX = 120.0;
        s.stageY = 80.0;
        s.theme = LadderTheme.DARK;
        s.webZoom = 1.3;
        s.toolbarVisible = false;
        s.statusBarVisible = false;
        s.trustedOrigins = List.of("https://llama.mizog.net/chat", "http://localhost:8080/",
                "HTTPS://LLAMA.MIZOG.NET:443");
        s.downloadMode = WebDownloadSupport.DownloadMode.AUTO;
        s.downloadDir = "  C:\\Downloads\\DecoTofu  ";

        assertTrue(WebSettingsStore.save(file, s));
        assertTrue(Files.isRegularFile(file));

        WebSettingsStore.LoadResult res = WebSettingsStore.load(file);
        assertTrue(res.loaded());
        WebSettingsStore.Settings loaded = res.settings();
        assertEquals(I18n.LANG_JA, loaded.language);
        assertTrue(loaded.stageMaximized);
        assertEquals(1024.0, loaded.stageWidth);
        assertEquals(768.0, loaded.stageHeight);
        assertEquals(120.0, loaded.stageX);
        assertEquals(80.0, loaded.stageY);
        assertTrue(loaded.themeSpecified);
        assertEquals(LadderTheme.DARK, loaded.theme);
        assertEquals(1.3, loaded.webZoom);
        assertFalse(loaded.toolbarVisible);
        assertFalse(loaded.statusBarVisible);
        assertEquals(List.of("https://llama.mizog.net", "http://localhost:8080"), loaded.trustedOrigins);
        assertEquals(WebDownloadSupport.DownloadMode.AUTO, loaded.downloadMode);
        assertEquals("C:\\Downloads\\DecoTofu", loaded.downloadDir);
    }

    @Test
    void loadFallsBackSafelyForMissingOrCorruptedProperties(@TempDir Path tempDir) throws Exception {
        WebSettingsStore.LoadResult missing = WebSettingsStore.load(tempDir.resolve("missing.xml"));
        assertFalse(missing.loaded());
        assertFalse(missing.settings().themeSpecified);
        assertEquals(LadderTheme.LIGHT, missing.settings().theme);
        assertEquals(WebSettingsStore.DEFAULT_ZOOM, missing.settings().webZoom);
        assertTrue(missing.settings().toolbarVisible);
        assertTrue(missing.settings().statusBarVisible);
        assertEquals(WebDownloadSupport.DownloadMode.ASK, missing.settings().downloadMode);
        assertEquals("", missing.settings().downloadDir);

        Path corrupt = tempDir.resolve("corrupt.xml");
        Files.writeString(corrupt, """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE properties SYSTEM "http://java.sun.com/dtd/properties.dtd">
                <properties>
                <entry key="LANGUAGE">invalid_lang</entry>
                <entry key="STAGE_WIDTH">-50</entry>
                <entry key="STAGE_HEIGHT">not-a-number</entry>
                <entry key="STAGE_X">NaN</entry>
                <entry key="WEB_ZOOM">99.0</entry>
                <entry key="TRUSTED_ORIGINS">https://llama.mizog.net/path, invalid-url, file:///C:/bad, http://LOCALHOST:80</entry>
                <entry key="DOWNLOAD_MODE">invalid_mode</entry>
                <entry key="DOWNLOAD_DIR">   </entry>
                </properties>
                """);
        WebSettingsStore.LoadResult res = WebSettingsStore.load(corrupt);
        assertTrue(res.loaded());
        assertEquals(I18n.LANG_AUTO, res.settings().language);
        assertEquals(WebSettingsStore.DEFAULT_STAGE_WIDTH, res.settings().stageWidth);
        assertEquals(WebSettingsStore.DEFAULT_STAGE_HEIGHT, res.settings().stageHeight);
        assertTrue(Double.isNaN(res.settings().stageX));
        assertEquals(WebSettingsStore.MAX_ZOOM, res.settings().webZoom);
        assertEquals(List.of("https://llama.mizog.net", "http://localhost"), res.settings().trustedOrigins);
        assertEquals(WebDownloadSupport.DownloadMode.ASK, res.settings().downloadMode);
        assertEquals("", res.settings().downloadDir);
    }

    @Test
    void clampZoomAndValidationHelpersRejectNonFinite() {
        assertEquals(WebSettingsStore.MIN_ZOOM, WebSettingsStore.clampZoom(0.1));
        assertEquals(WebSettingsStore.MAX_ZOOM, WebSettingsStore.clampZoom(5.0));
        assertEquals(1.25, WebSettingsStore.clampZoom(1.25));
        assertEquals(WebSettingsStore.DEFAULT_ZOOM, WebSettingsStore.clampZoom(Double.NaN));
        assertEquals(WebSettingsStore.DEFAULT_ZOOM, WebSettingsStore.clampZoom(Double.POSITIVE_INFINITY));

        assertFalse(WebSettingsStore.isValidStageDimension(0.0));
        assertFalse(WebSettingsStore.isValidStageDimension(-10.0));
        assertFalse(WebSettingsStore.isValidStageDimension(Double.NaN));
        assertTrue(WebSettingsStore.isValidStageDimension(800.0));

        assertFalse(WebSettingsStore.save(null, new WebSettingsStore.Settings()));
        assertFalse(WebSettingsStore.save(Path.of("properties.xml"), null));
    }

    @Test
    void loadRejectsEntityDeclarationsAndOversizedXml(@TempDir Path tempDir) throws Exception {
        Path entityFile = tempDir.resolve("entity.xml");
        Files.writeString(entityFile, """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE properties [
                  <!ENTITY xxe "boom">
                ]>
                <properties><entry key="LANGUAGE">ja</entry></properties>
                """);
        assertFalse(WebSettingsStore.load(entityFile).loaded());

        Path oversized = tempDir.resolve("big.xml");
        Files.write(oversized, new byte[(int) WebSettingsStore.MAX_SETTINGS_XML_BYTES + 1]);
        assertFalse(WebSettingsStore.load(oversized).loaded());
    }
}
