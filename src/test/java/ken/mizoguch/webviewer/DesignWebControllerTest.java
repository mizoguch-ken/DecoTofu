package ken.mizoguch.webviewer;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import ken.mizoguch.decotofu.I18n;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link DesignWebController} non-UI cleanup and property persistence helpers.
 */
class DesignWebControllerTest {

    @AfterEach
    void tearDown() {
        I18n.resetToSystemDefault();
    }

    @Test
    void cleanupOnUninitializedControllerIsSafe() {
        DesignWebController controller = new DesignWebController();

        assertFalse(controller.isExit());
        assertDoesNotThrow(() -> assertTrue(controller.cleanUp()));
        assertDoesNotThrow(controller::cleanUpNonUi);
        assertFalse(controller.isExit());
    }

    @Test
    void isValidStageDimensionRejectsInvalidValues() {
        assertTrue(DesignWebController.isValidStageDimension(1.0));
        assertTrue(DesignWebController.isValidStageDimension(640.0));
        assertFalse(DesignWebController.isValidStageDimension(0.0));
        assertFalse(DesignWebController.isValidStageDimension(-0.0));
        assertFalse(DesignWebController.isValidStageDimension(-100.0));
        assertFalse(DesignWebController.isValidStageDimension(Double.NaN));
        assertFalse(DesignWebController.isValidStageDimension(Double.POSITIVE_INFINITY));
        assertFalse(DesignWebController.isValidStageDimension(Double.NEGATIVE_INFINITY));
    }

    @Test
    void savePropertiesHandlesNullAndWritesValidXml(@TempDir Path tempDir) throws Exception {
        DesignWebController controller = new DesignWebController();
        assertFalse(controller.saveProperties(null));

        I18n.setLanguage(I18n.LANG_JA);
        Path propertyFile = tempDir.resolve("nested").resolve("properties.xml");
        assertTrue(controller.saveProperties(propertyFile));
        assertTrue(Files.isRegularFile(propertyFile));

        Properties loaded = new Properties();
        try (InputStream in = Files.newInputStream(propertyFile)) {
            loaded.loadFromXML(in);
        }
        assertEquals(I18n.LANG_JA, loaded.getProperty("LANGUAGE"));
        assertEquals("false", loaded.getProperty("STAGE_MAXIMIZED"));
        assertEquals("640.0", loaded.getProperty("STAGE_WIDTH"));
        assertEquals("480.0", loaded.getProperty("STAGE_HEIGHT"));
    }
}
