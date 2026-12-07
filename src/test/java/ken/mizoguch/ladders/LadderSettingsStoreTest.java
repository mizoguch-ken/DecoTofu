package ken.mizoguch.ladders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless unit tests for {@link LadderSettingsStore}.
 */
class LadderSettingsStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void roundTripsExtendedSettingsAndClampsZoom() {
        Path file = tempDir.resolve("properties.xml");
        LadderSettingsStore.Settings s = new LadderSettingsStore.Settings();
        s.stageMaximized = true;
        s.stageX = -120.0;
        s.stageY = 40.0;
        s.stageWidth = 1024.0;
        s.stageHeight = 768.0;
        s.theme = LadderTheme.DARK;
        s.zoomLevel = 5.0; // clamps to MAX_ZOOM on save/load
        s.viewToolbar = false;
        s.viewIoPanel = false;
        s.viewStatusBar = false;
        s.viewBlueprint = true;
        s.recentFiles.add("a.json");
        s.recentFiles.add("b.json");

        assertTrue(LadderSettingsStore.save(file, s));

        LadderSettingsStore.LoadResult res = LadderSettingsStore.load(file, 4);
        assertTrue(res.loaded());
        LadderSettingsStore.Settings loaded = res.settings();
        assertTrue(loaded.stageMaximized);
        assertEquals(-120.0, loaded.stageX);
        assertEquals(40.0, loaded.stageY);
        assertEquals(1024.0, loaded.stageWidth);
        assertEquals(LadderTheme.DARK, loaded.theme);
        assertEquals(LadderSettingsStore.MAX_ZOOM, loaded.zoomLevel);
        assertFalse(loaded.viewToolbar);
        assertFalse(loaded.viewIoPanel);
        assertFalse(loaded.viewStatusBar);
        assertTrue(loaded.viewBlueprint);
        assertEquals("a.json", loaded.recentFiles.get(0));
        assertEquals("b.json", loaded.recentFiles.get(1));
        assertEquals("", loaded.recentFiles.get(2));
    }

    @Test
    void fallsBackSafelyOnMissingOrCorruptValues() throws Exception {
        LadderSettingsStore.LoadResult missing = LadderSettingsStore.load(tempDir.resolve("missing.xml"), 2);
        assertFalse(missing.loaded());
        assertEquals(LadderTheme.LIGHT, missing.settings().theme);
        assertEquals(LadderSettingsStore.DEFAULT_ZOOM, missing.settings().zoomLevel);
        assertFalse(missing.settings().viewBlueprint);

        Path corrupt = tempDir.resolve("corrupt.xml");
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE properties SYSTEM "http://java.sun.com/dtd/properties.dtd">
                <properties>
                    <entry key="STAGE_X">not-a-number</entry>
                    <entry key="STAGE_WIDTH">-50</entry>
                    <entry key="ZOOM_LEVEL">0.1</entry>
                    <entry key="THEME">neon</entry>
                </properties>
                """;
        Files.writeString(corrupt, xml, StandardCharsets.UTF_8);

        LadderSettingsStore.LoadResult parsed = LadderSettingsStore.load(corrupt, 2);
        assertTrue(parsed.loaded());
        assertTrue(Double.isNaN(parsed.settings().stageX));
        assertEquals(640.0, parsed.settings().stageWidth);
        assertEquals(LadderSettingsStore.MIN_ZOOM, parsed.settings().zoomLevel);
        assertEquals(LadderTheme.LIGHT, parsed.settings().theme);
        assertFalse(parsed.settings().viewBlueprint);
    }
}
