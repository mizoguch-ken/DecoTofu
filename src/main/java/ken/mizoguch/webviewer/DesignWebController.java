/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.webviewer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.WindowEvent;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.decotofu.JavaLibrary;
import ken.mizoguch.decotofu.PathResolver;
import ken.mizoguch.decotofu.ShutdownHook;
import ken.mizoguch.ladders.DesignLaddersController;
import ken.mizoguch.ladders.Ladders;
import ken.mizoguch.ladders.LaddersPlugin;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemPlugin;

/**
 * FXML Controller class
 *
 * @author mizoguch-ken
 */
public class DesignWebController implements Initializable {

    public DesignWebController() {
    }

    @FXML
    private WebView webView;

    private StageSettingsPlugin stageSettingsPlugin_;
    private Soem soem_;
    private SoemPlugin soemPlugin_;
    private volatile Ladders ladders_;
    private LaddersPlugin laddersPlugin_;

    private Stage stage_;
    private volatile StageSettings stageSettings_;
    private List<Image> icons_;
    private volatile Path currentPath_;
    private Path webPath_, logPath_;
    private volatile WebViewer webViewer_;
    private final AtomicBoolean cleaningUp_ = new AtomicBoolean(false);
    private boolean confirmingClose_;
    private final Object propertiesLock_ = new Object();
    private volatile ShutdownHook shutdownHook_;
    private volatile Consumer<Locale> languageListener_;

    /**
     * default window size used when properties.xml is absent or damaged
     */
    private static final double DEFAULT_STAGE_WIDTH = 640.0;
    private static final double DEFAULT_STAGE_HEIGHT = 480.0;
    private static final DateTimeFormatter LOG_FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final String DEFAULT_INDEX_HTML = """
            <!DOCTYPE html>
            <html>
            <head>
            \t<meta http-equiv="X-UA-Compatible" content="IE=edge">
            \t<meta charset="utf-8">
            \t<title>DecoTofu</title>
            \t<meta name="description" content="">
            \t<meta name="author" content="">
            \t<meta name="viewport" content="width=device-width, initial-scale=1">
            </head>
            <body>
            </body>
            </html>""";

    // stage settings
    private final class StageSettings {

        private volatile boolean bExit;
        private volatile boolean stageMaximized;
        private volatile double stageWidth, stageHeight;

        public boolean isExit() {
            return bExit;
        }

        private void setExit(boolean bln) {
            bExit = bln;
        }

        public boolean isStageMaximized() {
            return stageMaximized;
        }

        public void setStageMaximized(boolean bln, boolean update) {
            stageMaximized = bln;
            if (update) {
                runOnFx(() -> {
                    if (stage_ != null) {
                        stage_.setMaximized(stageMaximized);
                    }
                });
            }
        }

        public double getStageWidth() {
            return stageWidth;
        }

        public void setStageWidth(double value, boolean update) {
            if (!isValidStageDimension(value)) {
                return;
            }
            stageWidth = value;
            if (update) {
                runOnFx(() -> {
                    if ((stage_ != null) && !stageMaximized) {
                        stage_.setWidth(stageWidth);
                    }
                });
            }
        }

        public double getStageHeight() {
            return stageHeight;
        }

        public void setStageHeight(double value, boolean update) {
            if (!isValidStageDimension(value)) {
                return;
            }
            stageHeight = value;
            if (update) {
                runOnFx(() -> {
                    if ((stage_ != null) && !stageMaximized) {
                        stage_.setHeight(stageHeight);
                    }
                });
            }
        }

        private void runOnFx(Runnable action) {
            if (Platform.isFxApplicationThread()) {
                action.run();
            } else {
                try {
                    Platform.runLater(action);
                } catch (IllegalStateException ignored) {
                }
            }
        }
    }

    static boolean isValidStageDimension(double value) {
        return Double.isFinite(value) && (value > 0.0);
    }

    private void addEventDesign() {
        // root
        stage_.setOnCloseRequest((WindowEvent event) -> {
            if (!cleanUp()) {
                event.consume();
            }
        });
        stage_.maximizedProperty()
                .addListener((ObservableValue<? extends Boolean> observable, Boolean oldValue, Boolean newValue) -> {
                    if (newValue != null) {
                        stageSettings_.setStageMaximized(newValue, false);
                        if (!newValue && !stage_.isFullScreen() && !stage_.isIconified()) {
                            stageSettings_.setStageWidth(stageSettings_.getStageWidth(), true);
                            stageSettings_.setStageHeight(stageSettings_.getStageHeight(), true);
                        }
                    }
                });
        stage_.widthProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings_.isStageMaximized() && !stage_.isMaximized()
                            && !stage_.isFullScreen() && !stage_.isIconified()) {
                        double width = stage_.getWidth();
                        if (isValidStageDimension(width)) {
                            stageSettings_.setStageWidth(width, false);
                        }
                    }
                });
        stage_.heightProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings_.isStageMaximized() && !stage_.isMaximized()
                            && !stage_.isFullScreen() && !stage_.isIconified()) {
                        double height = stage_.getHeight();
                        if (isValidStageDimension(height)) {
                            stageSettings_.setStageHeight(height, false);
                        }
                    }
                });
    }

    private void initProperties() {
        // stage
        stageSettings_.setStageMaximized(false, false);
        stageSettings_.setStageWidth(DEFAULT_STAGE_WIDTH, false);
        stageSettings_.setStageHeight(DEFAULT_STAGE_HEIGHT, false);
    }

    /**
     * read a double property : a damaged properties.xml has to keep the application
     * running, so an unreadable value is only reported and the default is used
     *
     * @param properties
     * @param key
     * @param defaultValue
     * @return
     */
    private double parseDoubleProperty(Properties properties, String key, double defaultValue) {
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

    private boolean loadProperties(Path propertyFile) {
        if (Files.exists(propertyFile) && Files.isRegularFile(propertyFile) && Files.isReadable(propertyFile)) {
            Properties properties = new Properties();
            try (InputStream inputStream = Files.newInputStream(propertyFile)) {
                properties.loadFromXML(inputStream);

                // language
                if (!I18n.setLanguage(properties.getProperty("LANGUAGE", I18n.LANG_AUTO))) {
                    I18n.setLanguage(I18n.LANG_AUTO);
                }

                // stage : apply non-maximized bounds before maximized state so unmaximizing restores them
                stageSettings_.setStageMaximized(false, false);
                stageSettings_.setStageWidth(
                        parseDoubleProperty(properties, "STAGE_WIDTH", DEFAULT_STAGE_WIDTH), true);
                stageSettings_.setStageHeight(
                        parseDoubleProperty(properties, "STAGE_HEIGHT", DEFAULT_STAGE_HEIGHT), true);
                stageSettings_.setStageMaximized(
                        Boolean.parseBoolean(properties.getProperty("STAGE_MAXIMIZED", "false")), true);

                return true;
            } catch (IOException ex) {
                Console.writeStackTrace(DesignWebController.class.getName(), ex);
            }
        }
        I18n.setLanguage(I18n.LANG_AUTO);
        // stage
        boolean targetMaximized = stageSettings_.isStageMaximized();
        stageSettings_.setStageMaximized(false, false);
        stageSettings_.setStageWidth(stageSettings_.getStageWidth(), true);
        stageSettings_.setStageHeight(stageSettings_.getStageHeight(), true);
        stageSettings_.setStageMaximized(targetMaximized, true);
        return false;
    }

    boolean saveProperties(Path propertyFile) {
        if (propertyFile == null) {
            return false;
        }
        synchronized (propertiesLock_) {
            Path tempFile = null;
            try {
                Path parent = propertyFile.toAbsolutePath().getParent();
                if (parent == null) {
                    return false;
                }
                Files.createDirectories(parent);
                if (Files.exists(propertyFile) && !Files.isWritable(propertyFile)) {
                    return false;
                }
                Properties properties = new Properties();
                StageSettings settings = stageSettings_;
                boolean maximized = (settings != null) && settings.isStageMaximized();
                double width = ((settings != null) && isValidStageDimension(settings.getStageWidth()))
                        ? settings.getStageWidth()
                        : DEFAULT_STAGE_WIDTH;
                double height = ((settings != null) && isValidStageDimension(settings.getStageHeight()))
                        ? settings.getStageHeight()
                        : DEFAULT_STAGE_HEIGHT;

                // language
                properties.setProperty("LANGUAGE", I18n.getLanguageSetting());

                // stage
                properties.setProperty("STAGE_MAXIMIZED", Boolean.toString(maximized));
                properties.setProperty("STAGE_WIDTH", Double.toString(width));
                properties.setProperty("STAGE_HEIGHT", Double.toString(height));

                tempFile = Files.createTempFile(parent, ".properties-", ".tmp");
                try (OutputStream outputStream = Files.newOutputStream(tempFile)) {
                    properties.storeToXML(outputStream, JavaLibrary.getClassName());
                }
                try {
                    Files.move(tempFile, propertyFile, StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(tempFile, propertyFile, StandardCopyOption.REPLACE_EXISTING);
                }
                tempFile = null;
                return true;
            } catch (IOException ex) {
                Console.writeStackTrace(DesignWebController.class.getName(), ex);
            } finally {
                if (tempFile != null) {
                    try {
                        Files.deleteIfExists(tempFile);
                    } catch (IOException ignored) {
                    }
                }
            }
            return false;
        }
    }

    /**
     *
     * @param stage
     * @param icons
     */
    public void startUp(Stage stage, List<Image> icons) {
        Path indexPath;

        stage_ = stage;
        icons_ = icons;

        // current path
        currentPath_ = PathResolver.applicationDirectory(DesignWebController.class);

        // log path (initialize before creating web directory or index.html so startup errors are captured)
        logPath_ = currentPath_.resolve("log");
        // If the log path exists, the log file will be output
        if (Files.isDirectory(logPath_)) {
            Console.setPrintStream(logPath_.resolve("Console_" + LOG_FILE_TIMESTAMP.format(LocalDateTime.now()) + ".txt"));
        }

        // web path
        webPath_ = currentPath_.resolve("web");
        if (!Files.exists(webPath_)) {
            try {
                Files.createDirectories(webPath_);
            } catch (IOException ex) {
                Console.writeStackTrace(DesignWebController.class.getName(), ex);
            }
        }

        // index path
        indexPath = webPath_.resolve("index.html");
        if (!Files.exists(indexPath)) {
            try {
                Files.writeString(indexPath, DEFAULT_INDEX_HTML, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                Console.writeStackTrace(DesignWebController.class.getName(), ex);
            }
        }

        // load properties
        initProperties();
        loadProperties(currentPath_.resolve("properties.xml"));
        languageListener_ = locale -> {
            Path path = currentPath_;
            if (path != null) {
                saveProperties(path.resolve("properties.xml"));
            }
        };
        I18n.addListener(languageListener_);

        // add Event
        addEventDesign();

        // stage settings
        stageSettingsPlugin_ = new StageSettingsPlugin();

        // soem
        soem_ = new Soem();
        soemPlugin_ = new SoemPlugin(soem_);

        // ladder
        URL ladderFxml = this.getClass().getResource("/fxml/DesignLadders.fxml");
        if (ladderFxml == null) {
            Console.write(DesignWebController.class.getName(),
                    I18n.get("log.javaLibrary.resourceNotFound", "/fxml/DesignLadders.fxml"), true);
        } else {
            try {
                Stage stageLadder = new Stage(StageStyle.DECORATED);
                FXMLLoader loader = new FXMLLoader();
                loader.setLocation(ladderFxml);
                Parent root = (Parent) loader.load();
                DesignLaddersController laddersController = (DesignLaddersController) loader.getController();
                stageLadder.setScene(new Scene(root));
                if ((icons_ != null) && !icons_.isEmpty()) {
                    stageLadder.getIcons().addAll(icons_);
                }
                laddersController.startUp(stageLadder, icons_, currentPath_);
                ladders_ = laddersController.getLadders();
                laddersPlugin_ = new LaddersPlugin(soem_, ladders_);
            } catch (IOException ex) {
                Console.writeStackTrace(DesignWebController.class.getName(), ex);
            }
        }

        // web viewer
        webViewer_.setStageSettings(stageSettingsPlugin_);
        webViewer_.setSoem(soemPlugin_);
        webViewer_.setLadders(laddersPlugin_);
        webViewer_.startUp(stage_, icons_, webPath_);
        webViewer_.load(indexPath.toUri().toString());
    }

    public boolean isExit() {
        StageSettings settings = stageSettings_;
        return (settings != null) && settings.isExit();
    }

    /**
     *
     * @return
     */
    public boolean cleanUp() {
        if (isExit()) {
            return true;
        }
        if (confirmingClose_ || cleaningUp_.get()) {
            return false;
        }
        Ladders ladders = ladders_;
        // ladder save confirmation (cancellable on FX thread before committing cleanup)
        if (ladders != null) {
            confirmingClose_ = true;
            boolean confirmed;
            try {
                confirmed = ladders.getDesignController().cleanUp();
            } finally {
                confirmingClose_ = false;
            }
            if (!confirmed) {
                return false;
            }
            if (isExit()) {
                return true;
            }
        }
        if (!cleaningUp_.compareAndSet(false, true)) {
            return isExit();
        }
        try {
            if (ladders != null) {
                Stage ladderStage = ladders.getDesignController().getStage();
                if ((ladderStage != null) && ladderStage.isShowing()) {
                    ladderStage.close();
                }
            }

            Consumer<Locale> languageListener = languageListener_;
            languageListener_ = null;
            if (languageListener != null) {
                I18n.removeListener(languageListener);
            }

            // wait the end of the ladder cycle before to clean up the plugins
            final long cycleWaitMillis = 2000;
            if ((ladders != null) && !ladders.awaitCycleStop(cycleWaitMillis)) {
                Console.write(DesignWebController.class.getName(),
                        I18n.get("log.web.ladderCycleRunning"), true);
            }

            WebViewer webViewer = webViewer_;
            webViewer_ = null;
            if (webViewer != null) {
                webViewer.cleanUp();
            }

            // save properties
            Path currentPath = currentPath_;
            if (currentPath != null) {
                saveProperties(currentPath.resolve("properties.xml"));
            }

            // console
            Console.close();

            // exit
            StageSettings settings = stageSettings_;
            if (settings != null) {
                settings.setExit(true);
            }
            removeShutdownHookSafe();
            return true;
        } finally {
            if (!isExit()) {
                cleaningUp_.set(false);
            }
        }
    }

    /**
     * Non-UI fallback cleanup invoked from {@link ShutdownHook} if the JavaFX toolkit
     * has already exited without firing the stage close handler.
     */
    public void cleanUpNonUi() {
        if (isExit() || !cleaningUp_.compareAndSet(false, true)) {
            return;
        }
        try {
            Consumer<Locale> languageListener = languageListener_;
            languageListener_ = null;
            if (languageListener != null) {
                I18n.removeListener(languageListener);
            }
            Ladders ladders = ladders_;
            if (ladders != null) {
                ladders.stopLadder();
                if (!ladders.awaitCycleStop(2000L)) {
                    Console.write(DesignWebController.class.getName(),
                            I18n.get("log.web.ladderCycleRunning"), true);
                }
            }
            WebViewer webViewer = webViewer_;
            webViewer_ = null;
            if (webViewer != null) {
                webViewer.cleanUpNonUi();
            }
            Path currentPath = currentPath_;
            if (currentPath != null) {
                saveProperties(currentPath.resolve("properties.xml"));
            }
            Console.close();
            StageSettings settings = stageSettings_;
            if (settings != null) {
                settings.setExit(true);
            }
        } finally {
            if (!isExit()) {
                cleaningUp_.set(false);
            }
        }
    }

    private void removeShutdownHookSafe() {
        ShutdownHook hook = shutdownHook_;
        shutdownHook_ = null;
        if (hook != null) {
            try {
                Runtime.getRuntime().removeShutdownHook(hook);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        stageSettings_ = new StageSettings();
        webViewer_ = new WebViewer(webView);

        shutdownHook_ = new ShutdownHook(this);
        Runtime.getRuntime().addShutdownHook(shutdownHook_);

        stageSettings_.setExit(false);
    }
}
