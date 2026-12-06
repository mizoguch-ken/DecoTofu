package ken.mizoguch.webviewer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import ken.mizoguch.decotofu.I18n;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WebOriginPolicy}.
 */
class WebOriginPolicyTest {

    @AfterEach
    void tearDown() {
        I18n.resetToSystemDefault();
    }

    @Test
    void formatDisplayLocationShowsRelativeWebPathForTrustedFiles(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path subDir = Files.createDirectory(webRoot.resolve("hmi"));
        Path index = Files.writeString(webRoot.resolve("index.html"), "");
        Path panel = Files.writeString(subDir.resolve("panel.html"), "");

        assertEquals("", WebOriginPolicy.formatDisplayLocation(null, webRoot));
        assertEquals("", WebOriginPolicy.formatDisplayLocation("   ", webRoot));
        assertEquals("web/index.html", WebOriginPolicy.formatDisplayLocation(index.toUri().toString(), webRoot));
        assertEquals("web/hmi/panel.html?unit=1#top",
                WebOriginPolicy.formatDisplayLocation(panel.toUri() + "?unit=1#top", webRoot));
        assertEquals("https://c9.io/docs",
                WebOriginPolicy.formatDisplayLocation("https://c9.io/docs", webRoot));
    }

    @Test
    void formatUntrustedTitleUsesSingleBracketBadge() {
        I18n.setLanguage(I18n.LANG_EN);
        assertEquals("[Untrusted]", WebOriginPolicy.formatUntrustedTitle(null));
        assertEquals("[Untrusted]", WebOriginPolicy.formatUntrustedTitle("  "));
        assertEquals("External Page — [Untrusted]", WebOriginPolicy.formatUntrustedTitle("External Page"));

        I18n.setLanguage(I18n.LANG_JA);
        assertEquals("[信頼外オリジン]", WebOriginPolicy.formatUntrustedTitle(""));
        assertEquals("外部ページ — [信頼外オリジン]", WebOriginPolicy.formatUntrustedTitle("外部ページ"));
    }

    @Test
    void isTrustedLocationValidatesQueriesFragmentsAndSymlinks(@TempDir Path tempDir) throws Exception {
        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        Path index = Files.writeString(webRoot.resolve("index.html"), "");
        Path outsideDir = Files.createDirectory(tempDir.resolve("outside"));
        Path linkOut = webRoot.resolve("link-out");

        assertTrue(WebOriginPolicy.isTrustedLocation(index.toUri() + "?a=1#b", webRoot));
        assertFalse(WebOriginPolicy.isTrustedLocation("file:index.html", webRoot));
        assertFalse(WebOriginPolicy.isTrustedLocation(webRoot.toUri() + "../outside/x.html?a=1#b", webRoot));

        boolean symlinksSupported = true;
        try {
            Files.createSymbolicLink(linkOut, outsideDir);
        } catch (IOException | UnsupportedOperationException | SecurityException ex) {
            symlinksSupported = false;
        }
        Assumptions.assumeTrue(symlinksSupported, "Symbolic links cannot be created in this environment");

        assertFalse(WebOriginPolicy.isTrustedLocation(linkOut.resolve("missing.html").toUri().toString(), webRoot));
    }

    @Test
    void normalizeOriginAndAllowlistEnforceExactSchemeHostAndPort(@TempDir Path tempDir) throws Exception {
        assertEquals("https://llama.mizog.net",
                WebOriginPolicy.normalizeOrigin("  https://llama.mizog.net/chat?q=1#top  "));
        assertEquals("https://llama.mizog.net",
                WebOriginPolicy.normalizeOrigin("HTTPS://LLAMA.MIZOG.NET:443/"));
        assertEquals("http://example.com",
                WebOriginPolicy.normalizeOrigin("http://Example.COM:80/ui"));
        assertEquals("http://localhost:8080",
                WebOriginPolicy.normalizeOrigin("http://localhost:8080/api"));

        assertNull(WebOriginPolicy.normalizeOrigin(null));
        assertNull(WebOriginPolicy.normalizeOrigin("   "));
        assertNull(WebOriginPolicy.normalizeOrigin("https://user:pass@llama.mizog.net/"));
        assertNull(WebOriginPolicy.normalizeOrigin("https://*.mizog.net/"));
        assertNull(WebOriginPolicy.normalizeOrigin("https://llama.mizog.net:"));
        assertNull(WebOriginPolicy.normalizeOrigin("https://llama.mizog.net:0"));
        assertNull(WebOriginPolicy.normalizeOrigin("file:///C:/web/index.html"));
        assertNull(WebOriginPolicy.normalizeOrigin("ftp://llama.mizog.net"));
        assertNull(WebOriginPolicy.normalizeOrigin("https://llama.mizog.net/with space"));

        Set<String> parsed = WebOriginPolicy.parseTrustedOrigins(
                " https://llama.mizog.net/chat , http://localhost:8080; invalid , HTTPS://LLAMA.MIZOG.NET:443 ");
        assertEquals(List.of("https://llama.mizog.net", "http://localhost:8080"), List.copyOf(parsed));

        Path webRoot = Files.createDirectory(tempDir.resolve("web"));
        assertTrue(WebOriginPolicy.isTrustedLocation("https://llama.mizog.net/chat?model=x", webRoot, parsed));
        assertTrue(WebOriginPolicy.isTrustedLocation("https://llama.mizog.net:443/", null, parsed));
        assertFalse(WebOriginPolicy.isTrustedLocation("http://llama.mizog.net/", webRoot, parsed));
        assertFalse(WebOriginPolicy.isTrustedLocation("https://sub.llama.mizog.net/", webRoot, parsed));
        assertFalse(WebOriginPolicy.isTrustedLocation("http://localhost:9090/", webRoot, parsed));
        assertEquals("https://llama.mizog.net/chat",
                WebOriginPolicy.formatDisplayLocation("https://llama.mizog.net/chat", webRoot));

        assertEquals("https://llama.mizog.net",
                WebOriginPolicy.normalizeOrigin("https://llama.mizog.net/search?q=foo*bar"));
        assertEquals("https://xn--r8jz45g.jp",
                WebOriginPolicy.normalizeOrigin("https://例え.jp/path"));
        assertNull(WebOriginPolicy.normalizeOrigin("https://user:pass@例え.jp/"));
        assertTrue(WebOriginPolicy.isTrustedLocation(
                "https://例え.jp/page", webRoot, Set.of("https://xn--r8jz45g.jp")));
        assertFalse(WebOriginPolicy.isTrustedLocation("file://fileserver/share/index.html", webRoot));
    }
}
