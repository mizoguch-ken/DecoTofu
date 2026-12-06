package ken.mizoguch.webviewer;

import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WebPdfViewerWindow} title formatting, reloadable URL checks,
 * and headless lifecycle safety.
 */
class WebPdfViewerWindowTest {

    @AfterEach
    void resetLocale() {
        System.clearProperty(I18n.PROPERTY_LANGUAGE);
        I18n.resetToSystemDefault();
    }

    @Test
    void formatWindowTitleFollowsActiveLocaleAndHandlesBlankTitles() {
        I18n.setLanguage(I18n.LANG_EN);
        assertEquals("PDF Viewer", WebPdfViewerWindow.formatWindowTitle(null));
        assertEquals("PDF Viewer", WebPdfViewerWindow.formatWindowTitle("   "));
        assertEquals("report.pdf - PDF Viewer", WebPdfViewerWindow.formatWindowTitle("  report.pdf  "));

        I18n.setLanguage(I18n.LANG_JA);
        assertEquals("PDF ビューア", WebPdfViewerWindow.formatWindowTitle(null));
        assertEquals("PDF ビューア", WebPdfViewerWindow.formatWindowTitle(""));
        assertEquals("manual.pdf - PDF ビューア", WebPdfViewerWindow.formatWindowTitle("manual.pdf"));
    }

    @Test
    void isReloadableUrlAcceptsHttpFileAndDataPdfOnly() {
        assertTrue(WebPdfViewerWindow.isReloadableUrl("http://example.com/doc.pdf"));
        assertTrue(WebPdfViewerWindow.isReloadableUrl("https://example.com/doc.pdf?download=1#page=2"));
        assertTrue(WebPdfViewerWindow.isReloadableUrl("file:///C:/docs/manual.pdf"));
        assertTrue(WebPdfViewerWindow.isReloadableUrl("data:application/pdf;base64,JVBERi0xLjQ="));

        assertFalse(WebPdfViewerWindow.isReloadableUrl(null));
        assertFalse(WebPdfViewerWindow.isReloadableUrl(""));
        assertFalse(WebPdfViewerWindow.isReloadableUrl("   "));
        assertFalse(WebPdfViewerWindow.isReloadableUrl("blob:pdf/report.pdf"));
        assertFalse(WebPdfViewerWindow.isReloadableUrl("javascript:alert(1)"));
    }

    @Test
    void headlessLifecycleMethodsBeforeStageCreationAreSafeAndIdempotent() {
        WebPdfViewerWindow window = new WebPdfViewerWindow(null, null);

        assertNull(window.getCurrentUrl());
        assertDoesNotThrow(() -> window.setTheme(LadderTheme.DARK));
        assertDoesNotThrow(window::refreshLocalizedUi);
        assertDoesNotThrow(window::cancelPendingFetch);
        assertDoesNotThrow(window::dispose);
        assertDoesNotThrow(window::dispose);
        assertNull(window.getCurrentUrl());
    }
}
