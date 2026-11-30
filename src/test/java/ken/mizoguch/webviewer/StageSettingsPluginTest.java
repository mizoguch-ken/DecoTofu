package ken.mizoguch.webviewer;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javafx.concurrent.Worker;
import javafx.scene.image.Image;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link StageSettingsPlugin} stage helpers.
 */
class StageSettingsPluginTest {

    @AfterEach
    void tearDown() {
        I18n.resetToSystemDefault();
    }

    @Test
    void getVersionAnswersNonEmptyString() {
        StageSettingsPlugin plugin = new StageSettingsPlugin();
        String version = plugin.getVersion();

        assertNotNull(version);
        assertFalse(version.isEmpty());
    }

    @Test
    void nullStageMethodsAnswerSafely() {
        StageSettingsPlugin plugin = new StageSettingsPlugin();
        plugin.initialize(null);

        assertNull(plugin.stage());
        assertNull(plugin.icons());
        assertNull(plugin.webEngine());
        assertNull(plugin.webPath());
        assertNull(plugin.isShowing());
        assertNull(plugin.isFocused());
        assertNull(plugin.getTitle());
        assertNull(plugin.isAlwaysOnTop());
        assertNull(plugin.isMaximized());
        assertNull(plugin.isFullScreen());
        assertNull(plugin.isIconified());
        assertNull(plugin.getWidth());
        assertNull(plugin.getHeight());
        assertNull(plugin.getOpacity());

        assertDoesNotThrow(() -> {
            plugin.setTitle("Test");
            plugin.setFullScreen(true);
            plugin.setIconified(true);
            plugin.setAlwaysOnTop(true);
            plugin.setMaximized(true);
            plugin.setWidth(Double.NaN);
            plugin.setHeight(-10.0);
            plugin.setMinWidth(-1.0);
            plugin.setMaxHeight(Double.POSITIVE_INFINITY);
            plugin.setOpacity(Double.NaN);
            plugin.setX(Double.NaN);
            plugin.setY(Double.NEGATIVE_INFINITY);
            plugin.toFront();
            plugin.toBack();
            plugin.show();
            plugin.hide();
            plugin.requestFocus();
            plugin.close();
        });
    }

    @Test
    void numericValidationHelpersRejectInvalidValuesAndClampOpacity() {
        assertTrue(StageSettingsPlugin.isValidPositiveSize(0.5));
        assertTrue(StageSettingsPlugin.isValidPositiveSize(640.0));
        assertFalse(StageSettingsPlugin.isValidPositiveSize(0.0));
        assertFalse(StageSettingsPlugin.isValidPositiveSize(-0.0));
        assertFalse(StageSettingsPlugin.isValidPositiveSize(-1.0));
        assertFalse(StageSettingsPlugin.isValidPositiveSize(Double.NaN));
        assertFalse(StageSettingsPlugin.isValidPositiveSize(Double.POSITIVE_INFINITY));
        assertFalse(StageSettingsPlugin.isValidPositiveSize(Double.NEGATIVE_INFINITY));

        assertTrue(StageSettingsPlugin.isValidNonNegativeSize(0.0));
        assertTrue(StageSettingsPlugin.isValidNonNegativeSize(100.0));
        assertFalse(StageSettingsPlugin.isValidNonNegativeSize(-0.1));
        assertFalse(StageSettingsPlugin.isValidNonNegativeSize(Double.NaN));
        assertFalse(StageSettingsPlugin.isValidNonNegativeSize(Double.POSITIVE_INFINITY));
        assertFalse(StageSettingsPlugin.isValidNonNegativeSize(Double.NEGATIVE_INFINITY));

        assertEquals(0.0, StageSettingsPlugin.clampOpacity(-0.5));
        assertEquals(0.0, StageSettingsPlugin.clampOpacity(0.0));
        assertEquals(0.4, StageSettingsPlugin.clampOpacity(0.4));
        assertEquals(1.0, StageSettingsPlugin.clampOpacity(1.0));
        assertEquals(1.0, StageSettingsPlugin.clampOpacity(2.5));
    }

    @Test
    void localeDelegatesToAttachedHostOrFallsBackToI18n() {
        StageSettingsPlugin plugin = new StageSettingsPlugin();
        I18n.setLanguage(I18n.LANG_JA);
        assertEquals(Locale.JAPANESE, plugin.locale());

        I18n.setLanguage(I18n.LANG_EN);
        assertEquals(Locale.ENGLISH, plugin.locale());

        WebViewerPlugin host = new WebViewerPlugin() {
            @Override
            public void initialize(WebViewerPlugin webViewer) {
            }

            @Override
            public String functionName() {
                return "host";
            }

            @Override
            public void state(Worker.State state) {
            }

            @Override
            public void close() {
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

            @Override
            public Locale locale() {
                return Locale.JAPANESE;
            }
        };
        plugin.initialize(host);
        assertEquals(Locale.JAPANESE, plugin.locale());
    }
}
