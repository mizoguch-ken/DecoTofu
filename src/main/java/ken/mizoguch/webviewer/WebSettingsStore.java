package ken.mizoguch.webviewer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.decotofu.JavaLibrary;
import ken.mizoguch.ladders.LadderTheme;

/**
 * XML property persistence and validation for WebViewer window and shell settings.
 */
final class WebSettingsStore {

    static final String KEY_TRUSTED_ORIGINS = "TRUSTED_ORIGINS";
    static final String KEY_DOWNLOAD_MODE = "DOWNLOAD_MODE";
    static final String KEY_DOWNLOAD_DIR = "DOWNLOAD_DIR";
    static final double DEFAULT_STAGE_WIDTH = 960.0;
    static final long MAX_SETTINGS_XML_BYTES = 1024L * 1024L;
    static final double DEFAULT_STAGE_HEIGHT = 640.0;
    static final double MIN_ZOOM = 0.5;
    static final double MAX_ZOOM = 2.0;
    static final double DEFAULT_ZOOM = 1.0;
    static final double ZOOM_STEP = 0.1;

    static final class Settings {
        String language = I18n.LANG_AUTO;
        boolean stageMaximized = false;
        double stageWidth = DEFAULT_STAGE_WIDTH;
        double stageHeight = DEFAULT_STAGE_HEIGHT;
        double stageX = Double.NaN;
        double stageY = Double.NaN;
        LadderTheme theme = LadderTheme.LIGHT;
        boolean themeSpecified = false;
        double webZoom = DEFAULT_ZOOM;
        boolean toolbarVisible = true;
        boolean statusBarVisible = true;
        List<String> trustedOrigins = new ArrayList<>();
        WebDownloadSupport.DownloadMode downloadMode = WebDownloadSupport.DownloadMode.ASK;
        String downloadDir = "";
    }

    record LoadResult(boolean loaded, Settings settings) {
    }

    private WebSettingsStore() {
    }

    static boolean isValidStageDimension(double value) {
        return Double.isFinite(value) && (value > 0.0);
    }

    static double clampZoom(double zoom) {
        if (!Double.isFinite(zoom)) {
            return DEFAULT_ZOOM;
        }
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }

    static boolean isVisibleOnAnyScreen(double x, double y, double width, double height) {
        if (!Double.isFinite(x) || !Double.isFinite(y)
                || !isValidStageDimension(width) || !isValidStageDimension(height)) {
            return false;
        }
        try {
            for (Screen screen : Screen.getScreens()) {
                Rectangle2D bounds = screen.getVisualBounds();
                double overlapW = Math.min(x + width, bounds.getMaxX()) - Math.max(x, bounds.getMinX());
                double overlapH = Math.min(y + height, bounds.getMaxY()) - Math.max(y, bounds.getMinY());
                if ((overlapW >= 40.0) && (overlapH >= 30.0)) {
                    return true;
                }
            }
        } catch (IllegalStateException ignored) {
        }
        return false;
    }

    static LoadResult load(Path propertyFile) {
        Settings s = new Settings();
        if ((propertyFile == null) || !Files.exists(propertyFile)
                || !Files.isRegularFile(propertyFile) || !Files.isReadable(propertyFile)) {
            return new LoadResult(false, s);
        }

        Properties properties = new Properties();
        try {
            if (Files.size(propertyFile) > MAX_SETTINGS_XML_BYTES) {
                Console.write(DesignWebController.class.getName(),
                        "Settings XML exceeds maximum allowed size: " + propertyFile, true);
                return new LoadResult(false, s);
            }
            byte[] xmlBytes = Files.readAllBytes(propertyFile);
            String xmlUpper = new String(xmlBytes, StandardCharsets.UTF_8).toUpperCase(Locale.ROOT);
            if (xmlUpper.contains("<!ENTITY")) {
                Console.write(DesignWebController.class.getName(),
                        "Rejected settings XML containing entity declarations: " + propertyFile, true);
                return new LoadResult(false, s);
            }
            try (InputStream inputStream = new ByteArrayInputStream(xmlBytes)) {
                properties.loadFromXML(inputStream);
            }

            String normalizedLang = I18n.normalizeLanguageSetting(properties.getProperty("LANGUAGE", I18n.LANG_AUTO));
            s.language = (normalizedLang != null) ? normalizedLang : I18n.LANG_AUTO;
            s.stageMaximized = Boolean.parseBoolean(properties.getProperty("STAGE_MAXIMIZED", "false"));
            s.stageWidth = parsePositiveDouble(properties, "STAGE_WIDTH", DEFAULT_STAGE_WIDTH);
            s.stageHeight = parsePositiveDouble(properties, "STAGE_HEIGHT", DEFAULT_STAGE_HEIGHT);
            s.stageX = parseCoordinate(properties, "STAGE_X");
            s.stageY = parseCoordinate(properties, "STAGE_Y");

            String rawTheme = properties.getProperty("THEME");
            if (rawTheme != null) {
                s.themeSpecified = true;
                s.theme = LadderTheme.parse(rawTheme);
            }
            s.webZoom = clampZoom(parsePositiveDouble(properties, "WEB_ZOOM", DEFAULT_ZOOM));
            s.toolbarVisible = parseBooleanProperty(properties, "VIEW_TOOLBAR", true);
            s.statusBarVisible = parseBooleanProperty(properties, "VIEW_STATUS_BAR", true);
            s.trustedOrigins = new ArrayList<>(
                    WebOriginPolicy.parseTrustedOrigins(properties.getProperty(KEY_TRUSTED_ORIGINS)));
            s.downloadMode = WebDownloadSupport.DownloadMode.parse(properties.getProperty(KEY_DOWNLOAD_MODE));
            s.downloadDir = WebDownloadSupport.normalizeConfiguredDir(properties.getProperty(KEY_DOWNLOAD_DIR));
            return new LoadResult(true, s);
        } catch (IOException ex) {
            Console.writeStackTrace(DesignWebController.class.getName(), ex);
            return new LoadResult(false, s);
        }
    }

    static boolean save(Path propertyFile, Settings s) {
        if ((propertyFile == null) || (s == null)) {
            return false;
        }
        Path target = propertyFile.toAbsolutePath().normalize();
        Path parent = target.getParent();
        if (parent == null) {
            return false;
        }
        Path tempFile = null;
        try {
            Files.createDirectories(parent);
            if (Files.exists(target) && !Files.isWritable(target)) {
                return false;
            }
            Properties properties = new Properties();
            String lang = I18n.normalizeLanguageSetting(s.language);
            properties.setProperty("LANGUAGE", (lang != null) ? lang : I18n.LANG_AUTO);
            properties.setProperty("STAGE_MAXIMIZED", Boolean.toString(s.stageMaximized));
            properties.setProperty("STAGE_WIDTH", Double.toString(
                    isValidStageDimension(s.stageWidth) ? s.stageWidth : DEFAULT_STAGE_WIDTH));
            properties.setProperty("STAGE_HEIGHT", Double.toString(
                    isValidStageDimension(s.stageHeight) ? s.stageHeight : DEFAULT_STAGE_HEIGHT));
            if (Double.isFinite(s.stageX) && Double.isFinite(s.stageY)) {
                properties.setProperty("STAGE_X", Double.toString(s.stageX));
                properties.setProperty("STAGE_Y", Double.toString(s.stageY));
            }
            properties.setProperty("THEME", ((s.theme != null) ? s.theme : LadderTheme.LIGHT).name());
            properties.setProperty("WEB_ZOOM", Double.toString(clampZoom(s.webZoom)));
            properties.setProperty("VIEW_TOOLBAR", Boolean.toString(s.toolbarVisible));
            properties.setProperty("VIEW_STATUS_BAR", Boolean.toString(s.statusBarVisible));
            Set<String> normalizedOrigins = new LinkedHashSet<>();
            if (s.trustedOrigins != null) {
                for (String origin : s.trustedOrigins) {
                    String normalized = WebOriginPolicy.normalizeOrigin(origin);
                    if (normalized != null) {
                        normalizedOrigins.add(normalized);
                    }
                }
            }
            if (!normalizedOrigins.isEmpty()) {
                properties.setProperty(KEY_TRUSTED_ORIGINS, String.join(",", normalizedOrigins));
            }
            WebDownloadSupport.DownloadMode mode = (s.downloadMode != null)
                    ? s.downloadMode
                    : WebDownloadSupport.DownloadMode.ASK;
            properties.setProperty(KEY_DOWNLOAD_MODE, mode.name());
            String normalizedDir = WebDownloadSupport.normalizeConfiguredDir(s.downloadDir);
            if (!normalizedDir.isEmpty()) {
                properties.setProperty(KEY_DOWNLOAD_DIR, normalizedDir);
            }

            tempFile = Files.createTempFile(parent, ".properties-", ".tmp");
            try (OutputStream outputStream = Files.newOutputStream(tempFile)) {
                properties.storeToXML(outputStream, JavaLibrary.getClassName());
            }
            try {
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING);
            }
            tempFile = null;
            return true;
        } catch (IOException ex) {
            Console.writeStackTrace(DesignWebController.class.getName(), ex);
            return false;
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static double parsePositiveDouble(Properties properties, String key, double defaultValue) {
        String value = properties.getProperty(key);
        if (value == null) {
            return defaultValue;
        }
        try {
            double parsed = Double.parseDouble(value);
            if (!isValidStageDimension(parsed)) {
                Console.write(DesignWebController.class.getName(),
                        I18n.get("log.properties.outOfRange", key, value), true);
                return defaultValue;
            }
            return parsed;
        } catch (NumberFormatException ex) {
            Console.write(DesignWebController.class.getName(),
                    I18n.get("log.properties.notNumber", key, value), true);
            return defaultValue;
        }
    }

    private static double parseCoordinate(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null) {
            return Double.NaN;
        }
        try {
            double parsed = Double.parseDouble(value);
            if (!Double.isFinite(parsed)) {
                Console.write(DesignWebController.class.getName(),
                        I18n.get("log.properties.outOfRange", key, value), true);
                return Double.NaN;
            }
            return parsed;
        } catch (NumberFormatException ex) {
            Console.write(DesignWebController.class.getName(),
                    I18n.get("log.properties.notNumber", key, value), true);
            return Double.NaN;
        }
    }

    private static boolean parseBooleanProperty(Properties properties, String key, boolean defaultValue) {
        String value = properties.getProperty(key);
        if (value == null) {
            return defaultValue;
        }
        return Boolean.parseBoolean(value);
    }
}
