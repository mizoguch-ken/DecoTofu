package ken.mizoguch.ladders;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link LadderTheme}.
 */
class LadderThemeTest {

    @Test
    void parsesThemesAndResolvesExistingStylesheets() {
        assertEquals(LadderTheme.LIGHT, LadderTheme.parse(null));
        assertEquals(LadderTheme.LIGHT, LadderTheme.parse("unknown"));
        assertEquals(LadderTheme.LIGHT, LadderTheme.parse("light"));
        assertEquals(LadderTheme.DARK, LadderTheme.parse("dark"));
        assertEquals(LadderTheme.DARK, LadderTheme.parse(" DARK "));

        String lightCss = LadderTheme.resolveStylesheetUrl(LadderTheme.LIGHT);
        String darkCss = LadderTheme.resolveStylesheetUrl(LadderTheme.DARK);
        assertNotNull(lightCss);
        assertNotNull(darkCss);
        assertTrue(lightCss.endsWith("decotofu-light.css"));
        assertTrue(darkCss.endsWith("decotofu-dark.css"));
        assertNotEquals(LadderTheme.LIGHT.baseBg(), LadderTheme.DARK.baseBg());
        assertNotEquals(LadderTheme.LIGHT.stroke(), LadderTheme.DARK.stroke());
    }

    @Test
    void applyToGridDefaultsUpdatesStaticRenderColors() {
        try {
            LadderTheme.applyToGridDefaults(LadderTheme.DARK);
            assertEquals(LadderTheme.DARK.baseBg(), LadderGridPane.getBaseBackGroundColor());
            assertEquals(LadderTheme.DARK.stroke(), LadderGridPane.getBaseStrokeColor());
            assertEquals(LadderTheme.DARK.errorBg(), LadderGridPane.getErrorBackGroundColor());
        } finally {
            LadderTheme.applyToGridDefaults(LadderTheme.LIGHT);
            assertEquals(LadderTheme.LIGHT.baseBg(), LadderGridPane.getBaseBackGroundColor());
        }
    }
}
