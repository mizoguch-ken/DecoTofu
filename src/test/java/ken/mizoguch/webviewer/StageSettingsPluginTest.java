package ken.mizoguch.webviewer;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javafx.concurrent.Worker;
import javafx.scene.image.Image;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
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

    @Test
    void shellHostMethodsValidateAndDelegateSafely() {
        StageSettingsPlugin plugin = new StageSettingsPlugin();

        assertEquals("light", plugin.getTheme());
        assertNull(plugin.getZoom());
        assertNull(plugin.isToolbarVisible());
        assertNull(plugin.isStatusBarVisible());
        assertEquals("[]", plugin.getPlugins());

        assertFalse(plugin.setTheme(null));
        assertFalse(plugin.setTheme("neon"));
        assertTrue(plugin.setTheme(" DARK "));
        assertEquals("dark", plugin.getTheme());

        assertDoesNotThrow(() -> {
            plugin.setZoom(1.5);
            plugin.resetZoom();
            plugin.setToolbarVisible(false);
            plugin.setStatusBarVisible(false);
            plugin.reload();
            plugin.goHome();
        });

        final String[] state = { "light" };
        final double[] zoom = { 1.0 };
        final boolean[] toolbar = { true };
        final boolean[] statusBar = { true };
        final int[] actions = { 0, 0 };

        plugin.setShellHost(new WebShellHost() {
            @Override
            public String getTheme() {
                return state[0];
            }

            @Override
            public boolean setTheme(String theme) {
                state[0] = theme;
                return true;
            }

            @Override
            public double getZoom() {
                return zoom[0];
            }

            @Override
            public void setZoom(double value) {
                zoom[0] = value;
            }

            @Override
            public boolean isToolbarVisible() {
                return toolbar[0];
            }

            @Override
            public void setToolbarVisible(boolean visible) {
                toolbar[0] = visible;
            }

            @Override
            public boolean isStatusBarVisible() {
                return statusBar[0];
            }

            @Override
            public void setStatusBarVisible(boolean visible) {
                statusBar[0] = visible;
            }

            @Override
            public void reload() {
                actions[0]++;
            }

            @Override
            public void goHome() {
                actions[1]++;
            }

            @Override
            public String getPluginsJson() {
                return "[{\"functionName\":\"stage\"}]";
            }

            @Override
            public LadderTheme currentTheme() {
                return LadderTheme.parse(state[0]);
            }
        });

        assertTrue(plugin.setTheme("dark"));
        assertEquals("dark", plugin.getTheme());
        assertFalse(plugin.setTheme("unknown"));

        plugin.setZoom(Double.NaN);
        assertEquals(1.0, plugin.getZoom());
        plugin.setZoom(3.5);
        assertEquals(WebSettingsStore.MAX_ZOOM, plugin.getZoom());
        plugin.resetZoom();
        assertEquals(WebSettingsStore.DEFAULT_ZOOM, plugin.getZoom());

        plugin.setToolbarVisible(false);
        assertFalse(plugin.isToolbarVisible());
        plugin.setStatusBarVisible(false);
        assertFalse(plugin.isStatusBarVisible());

        plugin.reload();
        plugin.goHome();
        assertEquals(1, actions[0]);
        assertEquals(1, actions[1]);
        assertEquals("[{\"functionName\":\"stage\"}]", plugin.getPlugins());
    }
}
