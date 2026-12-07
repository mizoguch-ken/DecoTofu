package ken.mizoguch.webviewer;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import javafx.fxml.FXML;
import javafx.scene.input.KeyCode;
import javax.xml.parsers.DocumentBuilderFactory;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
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
        assertEquals("960.0", loaded.getProperty("STAGE_WIDTH"));
        assertEquals("640.0", loaded.getProperty("STAGE_HEIGHT"));
        assertEquals("LIGHT", loaded.getProperty("THEME"));
        assertEquals("1.0", loaded.getProperty("WEB_ZOOM"));
        assertEquals("true", loaded.getProperty("VIEW_TOOLBAR"));
        assertEquals("true", loaded.getProperty("VIEW_STATUS_BAR"));
    }

    @Test
    void buildDefaultIndexHtmlSupportsLightAndDarkThemes() {
        String light = DesignWebController.buildDefaultIndexHtml(LadderTheme.LIGHT);
        String dark = DesignWebController.buildDefaultIndexHtml(LadderTheme.DARK);

        assertTrue(light.contains("<!DOCTYPE html>"));
        assertTrue(light.contains("<title>DecoTofu</title>"));
        assertTrue(light.contains("#f8fafc"));
        assertTrue(light.contains("stage.setTheme"));

        assertTrue(dark.contains("<!DOCTYPE html>"));
        assertTrue(dark.contains("#151a20"));
        assertTrue(dark.contains("ladders.show()"));
    }

    @Test
    void editorShortcutsDeferOnlyPlainShortcutFAndRWhenEditorFocused() {
        assertTrue(DesignWebController.shouldDeferShortcutToEditor(KeyCode.F, true, false, false, true));
        assertTrue(DesignWebController.shouldDeferShortcutToEditor(KeyCode.R, true, false, false, true));

        assertFalse(DesignWebController.shouldDeferShortcutToEditor(KeyCode.F, true, false, false, false));
        assertFalse(DesignWebController.shouldDeferShortcutToEditor(KeyCode.R, true, false, false, false));
        assertFalse(DesignWebController.shouldDeferShortcutToEditor(KeyCode.F5, false, false, false, true));
        assertFalse(DesignWebController.shouldDeferShortcutToEditor(KeyCode.F, false, false, false, true));
        assertFalse(DesignWebController.shouldDeferShortcutToEditor(KeyCode.F, true, true, false, true));
        assertFalse(DesignWebController.shouldDeferShortcutToEditor(KeyCode.F, true, false, true, true));
        assertFalse(DesignWebController.shouldDeferShortcutToEditor(KeyCode.EQUALS, true, false, false, true));
    }

    @Test
    void fxmlIdsMatchControllerFieldsWithoutDuplicatesOrMissingBindings() throws Exception {
        Document doc;
        try (InputStream stream = DesignWebControllerTest.class.getResourceAsStream("/fxml/DesignWeb.fxml")) {
            assertNotNull(stream, "DesignWeb.fxml resource must exist");
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            doc = factory.newDocumentBuilder().parse(stream);
            doc.getDocumentElement().normalize();
        }
        Set<String> fxmlIds = new HashSet<>();
        collectFxIds(doc.getDocumentElement(), fxmlIds);
        assertFalse(fxmlIds.isEmpty());

        Set<String> controllerFields = new HashSet<>();
        for (Field field : DesignWebController.class.getDeclaredFields()) {
            if (field.isAnnotationPresent(FXML.class)) {
                controllerFields.add(field.getName());
            }
        }

        Set<String> missingInController = new HashSet<>(fxmlIds);
        missingInController.removeAll(controllerFields);
        assertTrue(missingInController.isEmpty(), "Missing @FXML fields: " + missingInController);

        Set<String> missingInFxml = new HashSet<>(controllerFields);
        missingInFxml.removeAll(fxmlIds);
        assertTrue(missingInFxml.isEmpty(), "Missing fx:id in DesignWeb.fxml: " + missingInFxml);
    }

    private static void collectFxIds(Element element, Set<String> fxmlIds) {
        String fxId = element.getAttribute("fx:id");
        if ((fxId != null) && !fxId.isEmpty()) {
            assertTrue(fxmlIds.add(fxId), "Duplicate fx:id in DesignWeb.fxml: " + fxId);
        }
        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element el) {
                collectFxIds(el, fxmlIds);
            }
        }
    }
}
