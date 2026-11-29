package ken.mizoguch.webviewer;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import ken.mizoguch.ladders.LaddersPlugin;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WebViewer#isTrustedLocation} and minimal {@code jsApi()} surface exposure.
 */
class WebViewerTest {

    private static final Set<String> FORBIDDEN_FACADE_METHODS = Set.of(
            "initialize", "functionName", "state", "close", "jsApi",
            "stage", "icons", "webEngine", "webPath", "locale",
            "writeStackTrace", "write", "onLanguageChanged", "getSoem",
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
        Path subDir = Files.createDirectory(webRoot.resolve("sub"));
        Path index = Files.writeString(webRoot.resolve("index.html"), "");
        Path nested = Files.writeString(subDir.resolve("page.html"), "");
        Path outside = Files.writeString(tempDir.resolve("outside.html"), "");
        Path siblingRoot = Files.createDirectory(tempDir.resolve("web-evil"));
        Path siblingFile = Files.writeString(siblingRoot.resolve("index.html"), "");

        assertTrue(WebViewer.isTrustedLocation(index.toUri().toString(), webRoot));
        assertTrue(WebViewer.isTrustedLocation(nested.toUri().toString(), webRoot));
        assertTrue(WebViewer.isTrustedLocation(webRoot.resolve("new-page.html").toUri().toString(), webRoot));

        assertFalse(WebViewer.isTrustedLocation(outside.toUri().toString(), webRoot));
        assertFalse(WebViewer.isTrustedLocation(siblingFile.toUri().toString(), webRoot));
        assertFalse(WebViewer.isTrustedLocation(webRoot.toUri() + "../outside.html", webRoot));
        assertFalse(WebViewer.isTrustedLocation("https://c9.io", webRoot));
        assertFalse(WebViewer.isTrustedLocation("http://localhost:8080/index.html", webRoot));
        assertFalse(WebViewer.isTrustedLocation("javascript:alert(1)", webRoot));
        assertFalse(WebViewer.isTrustedLocation("http://[invalid", webRoot));
        assertFalse(WebViewer.isTrustedLocation(null, webRoot));
        assertFalse(WebViewer.isTrustedLocation("", webRoot));
        assertFalse(WebViewer.isTrustedLocation(index.toUri().toString(), null));
    }

    @Test
    void jsApiFacadesExposeOnlyDocumentedMethodsAndHideLifecycleInternals() {
        Object stageJsApi = new StageSettingsPlugin().jsApi();
        assertNotNull(stageJsApi);
        assertEquals(StageSettingsPlugin.JsApi.class, stageJsApi.getClass());
        Set<String> stageMethods = publicApiMethodNames(stageJsApi.getClass());
        assertTrue(stageMethods.containsAll(Set.of(
                "getVersion", "getLanguage", "setLanguage", "getTitle", "setTitle")));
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
}
