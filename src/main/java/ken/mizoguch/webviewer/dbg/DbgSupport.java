package ken.mizoguch.webviewer.dbg;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;

/**
 * Self-contained helper utilities (script validation/quoting, path sandboxing, i18n, and theme)
 * used by the built-in {@link Dbg} DevTools plug-in inside DecoTofu.
 */
final class DbgSupport {

    static final int MAX_SCRIPT_LENGTH = 4096;
    static final String PROPERTY_THEME = "decotofu.theme";
    static final String THEME_LIGHT = "light";
    static final String THEME_DARK = "dark";

    private static final Pattern IDENTIFIER = Pattern.compile(
            "[A-Za-z_$][A-Za-z0-9_$]*(?:\\.[A-Za-z_$][A-Za-z0-9_$]*)*");
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private DbgSupport() {
    }

    static boolean isValidScriptFunction(String name) {
        return (name != null) && IDENTIFIER.matcher(name).matches();
    }

    static String quoteScript(String value) {
        return quoteScript(value, MAX_SCRIPT_LENGTH);
    }

    static String quoteScript(String value, int maxLength) {
        if ((value == null) || value.isEmpty()) {
            return "";
        }
        StringBuilder script = new StringBuilder(Math.min(value.length(), (maxLength < 0) ? MAX_SCRIPT_LENGTH : maxLength) + 16);
        appendQuotedScript(script, value, maxLength);
        return script.toString();
    }

    static void appendQuotedScript(StringBuilder script, String value, int maxLength) {
        if ((value == null) || value.isEmpty()) {
            return;
        }
        int limit = (maxLength < 0) ? MAX_SCRIPT_LENGTH : maxLength;
        int end = value.length();
        if (end > limit) {
            end = limit;
            if ((end > 0) && Character.isHighSurrogate(value.charAt(end - 1))) {
                end--;
            }
        }

        for (int index = 0; index < end; index++) {
            char ch = value.charAt(index);
            switch (ch) {
                case '\\' -> script.append("\\\\");
                case '\'' -> script.append("\\'");
                case '"' -> script.append("\\\"");
                case '\r' -> script.append("\\r");
                case '\n' -> script.append("\\n");
                case '\t' -> script.append("\\t");
                default -> {
                    if ((ch < 0x20) || (ch == 0x2028) || (ch == 0x2029)) {
                        script.append("\\u")
                                .append(HEX[(ch >>> 12) & 0xF])
                                .append(HEX[(ch >>> 8) & 0xF])
                                .append(HEX[(ch >>> 4) & 0xF])
                                .append(HEX[ch & 0xF]);
                    } else {
                        script.append(ch);
                    }
                }
            }
        }
    }

    static String literalScript(String value) {
        return literalScript(value, MAX_SCRIPT_LENGTH);
    }

    static String literalScript(String value, int maxLength) {
        if ((value == null) || value.isEmpty()) {
            return "''";
        }
        int cap = Math.min(value.length(), (maxLength < 0) ? MAX_SCRIPT_LENGTH : maxLength) + 18;
        StringBuilder script = new StringBuilder(cap);
        appendLiteralScript(script, value, maxLength);
        return script.toString();
    }

    static void appendLiteralScript(StringBuilder script, String value, int maxLength) {
        script.append('\'');
        appendQuotedScript(script, value, maxLength);
        script.append('\'');
    }

    static Path resolveSandboxPath(Path directory, String path) {
        if ((directory == null) || (path == null) || path.trim().isEmpty()) {
            return null;
        }
        String trimmed = path.trim();
        Path base;
        String name;
        if (trimmed.startsWith("~")) {
            base = directory;
            name = trimmed.substring(1);
            while (name.startsWith("/") || name.startsWith("\\")) {
                name = name.substring(1);
            }
        } else {
            base = directory;
            name = trimmed;
        }
        base = base.toAbsolutePath().normalize();
        Path file;
        if (name.isEmpty()) {
            file = base;
        } else {
            try {
                file = base.resolve(name).normalize();
            } catch (InvalidPathException ex) {
                return null;
            }
            if (!file.startsWith(base)) {
                return null;
            }
        }
        try {
            Path realBase = resolveRealAgainstExistingAncestor(base);
            Path realFile = resolveRealAgainstExistingAncestor(file);
            if ((realBase == null) || (realFile == null) || !realFile.startsWith(realBase)) {
                return null;
            }
        } catch (IOException ex) {
            return null;
        }
        return file;
    }

    private static Path resolveRealAgainstExistingAncestor(Path target) throws IOException {
        Path current = target;
        List<Path> tail = new ArrayList<>();
        while ((current != null) && !Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
            Path fileName = current.getFileName();
            if (fileName != null) {
                tail.add(fileName);
            }
            current = current.getParent();
        }
        if (current == null) {
            return null;
        }
        Path resolved = current.toRealPath();
        for (int i = tail.size() - 1; i >= 0; i--) {
            resolved = resolved.resolve(tail.get(i));
        }
        return resolved.normalize();
    }

    static String normalizeTheme(String theme) {
        if ((theme != null) && THEME_DARK.equalsIgnoreCase(theme.trim())) {
            return THEME_DARK;
        }
        return THEME_LIGHT;
    }

    static String resolveTheme(WebViewerPlugin host) {
        if (host != null) {
            String hostTheme = host.theme();
            if ((hostTheme != null) && !hostTheme.trim().isEmpty()) {
                return normalizeTheme(hostTheme);
            }
        }
        return normalizeTheme(System.getProperty(PROPERTY_THEME));
    }

    static void applyThemeToScene(Scene scene, WebViewerPlugin host, String overrideTheme) {
        if (scene == null) {
            return;
        }
        String effectiveId = ((overrideTheme != null) && !overrideTheme.trim().isEmpty())
                ? normalizeTheme(overrideTheme)
                : resolveTheme(host);
        LadderTheme effective = LadderTheme.parse(effectiveId);
        LadderTheme.applyToScene(scene, effective);
        scene.setFill((effective == LadderTheme.DARK) ? Color.web("#151a20") : Color.web("#f8fafc"));
    }

    static Locale resolveLocale(WebViewerPlugin host) {
        if (host != null) {
            Locale hostLocale = host.locale();
            if (hostLocale != null) {
                return hostLocale;
            }
        }
        String prop = System.getProperty(I18n.PROPERTY_LANGUAGE);
        if (prop != null) {
            String norm = prop.trim().toLowerCase(Locale.ROOT);
            if (I18n.LANG_JA.equals(norm) || "japanese".equals(norm)
                    || norm.startsWith("ja-") || norm.startsWith("ja_")) {
                return Locale.JAPANESE;
            }
            if (!norm.isEmpty() && !I18n.LANG_AUTO.equals(norm)) {
                return Locale.ENGLISH;
            }
        }
        Locale display = Locale.getDefault(Locale.Category.DISPLAY);
        if ((display != null) && I18n.LANG_JA.equalsIgnoreCase(display.getLanguage())) {
            return Locale.JAPANESE;
        }
        return Locale.ENGLISH;
    }

    static boolean isJapanese(Locale locale) {
        return (locale != null) && I18n.LANG_JA.equalsIgnoreCase(locale.getLanguage());
    }

    static String msg(WebViewerPlugin host, String key, Object... args) {
        return I18n.get(resolveLocale(host), key, args);
    }

    static String msg(Locale locale, String key, Object... args) {
        return I18n.get((locale != null) ? locale : resolveLocale(null), key, args);
    }
}
