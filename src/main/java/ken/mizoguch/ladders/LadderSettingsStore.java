package ken.mizoguch.ladders;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;

/**
 * XML property persistence and validation for Ladders editor settings.
 */
final class LadderSettingsStore {

    static final double MIN_ZOOM = 0.5;
    static final double MAX_ZOOM = 2.0;
    static final double DEFAULT_ZOOM = 1.0;

    static final class Settings {
        boolean stageMaximized = false;
        double stageX = Double.NaN;
        double stageY = Double.NaN;
        double stageWidth = 640.0;
        double stageHeight = 480.0;
        double rootWidth = 640.0;
        double rootHeight = 480.0;
        double dividerIoLadder = 0.382;
        double dividerIoIo = 0.618;
        String workFilePath = "";
        int historyGeneration = -1;
        long idealCycleTime = 0L;
        boolean scriptEnable = true;
        LadderTheme theme = LadderTheme.LIGHT;
        double zoomLevel = DEFAULT_ZOOM;
        boolean viewToolbar = true;
        boolean viewIoPanel = true;
        boolean viewStatusBar = true;
        boolean viewBlueprint = false;
        final List<String> recentFiles = new ArrayList<>();
    }

    record LoadResult(boolean loaded, Settings settings) {
    }

    private LadderSettingsStore() {
    }

    static double clampZoom(double zoom) {
        if (!Double.isFinite(zoom)) {
            return DEFAULT_ZOOM;
        }
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }

    static boolean isVisibleOnAnyScreen(double x, double y, double width, double height) {
        if (!Double.isFinite(x) || !Double.isFinite(y)
                || !Double.isFinite(width) || (width <= 0.0)
                || !Double.isFinite(height) || (height <= 0.0)) {
            return false;
        }
        for (Screen screen : Screen.getScreens()) {
            Rectangle2D bounds = screen.getVisualBounds();
            double overlapW = Math.min(x + width, bounds.getMaxX()) - Math.max(x, bounds.getMinX());
            double overlapH = Math.min(y + height, bounds.getMaxY()) - Math.max(y, bounds.getMinY());
            if ((overlapW >= 40.0) && (overlapH >= 30.0)) {
                return true;
            }
        }
        return false;
    }

    static LoadResult load(Path propertyFile, int recentCount) {
        Settings s = new Settings();
        for (int i = 0; i < recentCount; i++) {
            s.recentFiles.add("");
        }
        if ((propertyFile == null) || !Files.exists(propertyFile)
                || !Files.isRegularFile(propertyFile) || !Files.isReadable(propertyFile)) {
            return new LoadResult(false, s);
        }

        Properties properties = new Properties();
        try (InputStream inputStream = Files.newInputStream(propertyFile)) {
            properties.loadFromXML(inputStream);

            s.stageMaximized = Boolean.parseBoolean(properties.getProperty("STAGE_MAXIMIZED", "false"));
            s.stageX = parseFiniteDouble(properties, "STAGE_X", Double.NaN);
            s.stageY = parseFiniteDouble(properties, "STAGE_Y", Double.NaN);
            s.stageWidth = parsePositiveDouble(properties, "STAGE_WIDTH", 640.0);
            s.stageHeight = parsePositiveDouble(properties, "STAGE_HEIGHT", 480.0);
            s.rootWidth = parsePositiveDouble(properties, "PANE_ROOT_WIDTH", 640.0);
            s.rootHeight = parsePositiveDouble(properties, "PANE_ROOT_HEIGHT", 480.0);
            s.dividerIoLadder = parsePositiveDouble(properties, "SPLIT_DIVIDER_IO_LADDER", 0.382);
            s.dividerIoIo = parsePositiveDouble(properties, "SPLIT_DIVIDER_IO_IO", 0.618);
            s.workFilePath = properties.getProperty("WORK_FILE_PATH", "");
            s.historyGeneration = parseIntProperty(properties, "HISTORY_GENERATION", -1);
            s.idealCycleTime = parseLongProperty(properties, "IDEAL_CYCLE_TIME", 0L);
            s.scriptEnable = Boolean.parseBoolean(properties.getProperty("LADDER_SCRIPT_ENABLE", "true"));
            s.theme = LadderTheme.parse(properties.getProperty("THEME", "LIGHT"));
            s.zoomLevel = clampZoom(parsePositiveDouble(properties, "ZOOM_LEVEL", DEFAULT_ZOOM));
            s.viewToolbar = parseBooleanProperty(properties, "VIEW_TOOLBAR", true);
            s.viewIoPanel = parseBooleanProperty(properties, "VIEW_IO_PANEL", true);
            s.viewStatusBar = parseBooleanProperty(properties, "VIEW_STATUS_BAR", true);
            s.viewBlueprint = parseBooleanProperty(properties, "VIEW_BLUEPRINT", false);

            for (int i = 0; i < recentCount; i++) {
                s.recentFiles.set(i, properties.getProperty("MENU_RECENT_FILE_" + (i + 1), ""));
            }
            return new LoadResult(true, s);
        } catch (IOException ex) {
            Console.writeStackTrace(LadderSettingsStore.class.getName(), ex);
            return new LoadResult(false, s);
        }
    }

    static boolean save(Path propertyFile, Settings s) {
        if ((propertyFile == null) || (s == null)) {
            return false;
        }
        Path target = propertyFile.toAbsolutePath().normalize();
        Path parent = target.getParent();
        if ((parent == null) || !Files.isDirectory(parent)) {
            return false;
        }
        Path tmp = null;
        try {
            if (Files.exists(target) && !Files.isWritable(target)) {
                return false;
            }
            Properties properties = new Properties();
            properties.setProperty("STAGE_MAXIMIZED", Boolean.toString(s.stageMaximized));
            if (Double.isFinite(s.stageX)) {
                properties.setProperty("STAGE_X", Double.toString(s.stageX));
            }
            if (Double.isFinite(s.stageY)) {
                properties.setProperty("STAGE_Y", Double.toString(s.stageY));
            }
            properties.setProperty("STAGE_WIDTH", Double.toString(s.stageWidth));
            properties.setProperty("STAGE_HEIGHT", Double.toString(s.stageHeight));
            properties.setProperty("PANE_ROOT_WIDTH", Double.toString(s.rootWidth));
            properties.setProperty("PANE_ROOT_HEIGHT", Double.toString(s.rootHeight));
            properties.setProperty("SPLIT_DIVIDER_IO_LADDER", Double.toString(s.dividerIoLadder));
            properties.setProperty("SPLIT_DIVIDER_IO_IO", Double.toString(s.dividerIoIo));
            properties.setProperty("WORK_FILE_PATH", (s.workFilePath != null) ? s.workFilePath : "");
            properties.setProperty("HISTORY_GENERATION", Integer.toString(s.historyGeneration));
            properties.setProperty("IDEAL_CYCLE_TIME", Long.toString(s.idealCycleTime));
            properties.setProperty("LADDER_SCRIPT_ENABLE", Boolean.toString(s.scriptEnable));
            properties.setProperty("THEME", ((s.theme != null) ? s.theme : LadderTheme.LIGHT).name());
            properties.setProperty("ZOOM_LEVEL", Double.toString(clampZoom(s.zoomLevel)));
            properties.setProperty("VIEW_TOOLBAR", Boolean.toString(s.viewToolbar));
            properties.setProperty("VIEW_IO_PANEL", Boolean.toString(s.viewIoPanel));
            properties.setProperty("VIEW_STATUS_BAR", Boolean.toString(s.viewStatusBar));
            properties.setProperty("VIEW_BLUEPRINT", Boolean.toString(s.viewBlueprint));

            for (int i = 0; i < s.recentFiles.size(); i++) {
                String text = s.recentFiles.get(i);
                properties.setProperty("MENU_RECENT_FILE_" + (i + 1), (text != null) ? text : "");
            }

            tmp = Files.createTempFile(parent, ".properties-", ".tmp");
            try (OutputStream outputStream = Files.newOutputStream(tmp)) {
                properties.storeToXML(outputStream, "Ladders");
            }
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            tmp = null;
            return true;
        } catch (IOException ex) {
            Console.writeStackTrace(LadderSettingsStore.class.getName(), ex);
            return false;
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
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
            if (!Double.isFinite(parsed) || (parsed <= 0.0)) {
                Console.write(DesignLaddersController.class.getName(),
                        I18n.get("log.properties.outOfRange", key, value), true);
                return defaultValue;
            }
            return parsed;
        } catch (NumberFormatException ex) {
            Console.write(DesignLaddersController.class.getName(),
                    I18n.get("log.properties.notNumber", key, value), true);
            return defaultValue;
        }
    }

    private static double parseFiniteDouble(Properties properties, String key, double defaultValue) {
        String value = properties.getProperty(key);
        if (value == null) {
            return defaultValue;
        }
        try {
            double parsed = Double.parseDouble(value);
            if (!Double.isFinite(parsed)) {
                Console.write(DesignLaddersController.class.getName(),
                        I18n.get("log.properties.outOfRange", key, value), true);
                return defaultValue;
            }
            return parsed;
        } catch (NumberFormatException ex) {
            Console.write(DesignLaddersController.class.getName(),
                    I18n.get("log.properties.notNumber", key, value), true);
            return defaultValue;
        }
    }

    private static int parseIntProperty(Properties properties, String key, int defaultValue) {
        String value = properties.getProperty(key);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            Console.write(DesignLaddersController.class.getName(),
                    I18n.get("log.properties.notInt", key, value), true);
            return defaultValue;
        }
    }

    private static long parseLongProperty(Properties properties, String key, long defaultValue) {
        String value = properties.getProperty(key);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            Console.write(DesignLaddersController.class.getName(),
                    I18n.get("log.properties.notLong", key, value), true);
            return defaultValue;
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
