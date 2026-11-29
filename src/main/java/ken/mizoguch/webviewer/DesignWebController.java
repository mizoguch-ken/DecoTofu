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
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Date;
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
    private Ladders ladders_;
    private LaddersPlugin laddersPlugin_;

    private Stage stage_;
    private StageSettings stageSettings_;
    private List<Image> icons_;
    private Path currentPath_, webPath_, logPath_;
    private WebViewer webViewer_;
    private final AtomicBoolean cleaningUp_ = new AtomicBoolean(false);
    private final Object propertiesLock_ = new Object();
    private ShutdownHook shutdownHook_;
    private Consumer<Locale> languageListener_;

    /**
     * default window size used when properties.xml is absent or damaged
     */
    private static final double DEFAULT_STAGE_WIDTH = 640.0;
    private static final double DEFAULT_STAGE_HEIGHT = 480.0;
    private final String template_ = """
            <!DOCTYPE html>
            <html>
            <head>
            \t<meta http-equiv="X-UA-Compatible" content="IE=edge">
            \t<meta charset="utf-8">
            \t<title>DecoTofu</title>
            \t<meta name="description" content="">
            \t<meta name="author" content="">
            \t<meta name="viewport" content="width=device-width, initial-scale=1">
            \t<link rel="stylesheet" href="">
            \t<!--[if lt IE 9]>
            \t\t<script src="//cdn.jsdelivr.net/html5shiv/3.7.2/html5shiv.min.js"></script>
            \t\t<script src="//cdnjs.cloudflare.com/ajax/libs/respond.js/1.4.2/respond.min.js"></script>
            \t<![endif]-->
            \t<link rel="shortcut icon" href="">
            </head>
            <body>
            </body>
            </html>""";

    // stage settings
    public class StageSettings {

        public StageSettings() {
        }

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

        public void setStageMaximized(boolean bln) {
            setStageMaximized(bln, true);
        }

        public void setStageMaximized(boolean bln, boolean update) {
            stageMaximized = bln;
            if (update) {
                if (Platform.isFxApplicationThread()) {
                    stage_.setMaximized(stageMaximized);
                } else {
                    Platform.runLater(() -> {
                        stage_.setMaximized(stageMaximized);
                    });
                }
            }
        }

        public double getStageWidth() {
            return stageWidth;
        }

        public void setStageWidth(double value) {
            setStageWidth(value, true);
        }

        public void setStageWidth(double value, boolean update) {
            stageWidth = value;
            if (update) {
                if (Platform.isFxApplicationThread()) {
                    if (!stageMaximized) {
                        stage_.setWidth(stageWidth);
                    }
                } else {
                    Platform.runLater(() -> {
                        if (!stageMaximized) {
                            stage_.setWidth(stageWidth);
                        }
                    });
                }
            }
        }

        public double getStageHeight() {
            return stageHeight;
        }

        public void setStageHeight(double value) {
            setStageHeight(value, true);
        }

        public void setStageHeight(double value, boolean update) {
            stageHeight = value;
            if (update) {
                if (Platform.isFxApplicationThread()) {
                    if (!stageMaximized) {
                        stage_.setHeight(stageHeight);
                    }
                } else {
                    Platform.runLater(() -> {
                        if (!stageMaximized) {
                            stage_.setHeight(stageHeight);
                        }
                    });
                }
            }
        }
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
                        if (!newValue) {
                            stageSettings_.setStageWidth(stageSettings_.getStageWidth(), true);
                            stageSettings_.setStageHeight(stageSettings_.getStageHeight(), true);
                        }
                    }
                });
        stage_.widthProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings_.isStageMaximized()) {
                        stageSettings_.setStageWidth(stage_.getWidth(), false);
                    }
                });
        stage_.heightProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings_.isStageMaximized()) {
                        stageSettings_.setStageHeight(stage_.getHeight(), false);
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
            if (!Double.isFinite(parsed) || (parsed <= 0.0)) {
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

    private boolean saveProperties(Path propertyFile) {
        if (propertyFile == null) {
            return false;
        }
        synchronized (propertiesLock_) {
            Path tempFile = null;
            try {
                Path parent = propertyFile.toAbsolutePath().getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                if (Files.exists(propertyFile) && !Files.isWritable(propertyFile)) {
                    return false;
                }
                Properties properties = new Properties();

                // language
                properties.setProperty("LANGUAGE", I18n.getLanguageSetting());

                // stage
                properties.setProperty("STAGE_MAXIMIZED", Boolean.toString(stageSettings_.isStageMaximized()));
                properties.setProperty("STAGE_WIDTH", Double.toString(stageSettings_.getStageWidth()));
                properties.setProperty("STAGE_HEIGHT", Double.toString(stageSettings_.getStageHeight()));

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
                Files.writeString(indexPath, template_, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                Console.writeStackTrace(DesignWebController.class.getName(), ex);
            }
        }

        // log path
        logPath_ = currentPath_.resolve("log");
        // If the log path exists, the log file will be output
        if (Files.isDirectory(logPath_)) {
            SimpleDateFormat sdfFile = new SimpleDateFormat("yyyyMMddHHmmss");
            Console.setPrintStream(logPath_.resolve("Console_" + sdfFile.format(new Date()) + ".txt"));
        }

        // load properties
        initProperties();
        loadProperties(currentPath_.resolve("properties.xml"));
        languageListener_ = locale -> {
            if (currentPath_ != null) {
                saveProperties(currentPath_.resolve("properties.xml"));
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
        try {
            Stage stageLadder = new Stage(StageStyle.DECORATED);
            FXMLLoader loader = new FXMLLoader();
            loader.setLocation(this.getClass().getResource("/fxml/DesignLadders.fxml"));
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

        // web viewer
        webViewer_.setStageSettings(stageSettingsPlugin_);
        webViewer_.setSoem(soemPlugin_);
        webViewer_.setLadders(laddersPlugin_);
        webViewer_.startUp(stage_, icons_, webPath_);
        webViewer_.load(indexPath.toUri().toString());
    }

    public boolean isExit() {
        return (stageSettings_ != null) && stageSettings_.isExit();
    }

    /**
     *
     * @return
     */
    public boolean cleanUp() {
        if (stageSettings_.isExit()) {
            return true;
        }
        if (!cleaningUp_.compareAndSet(false, true)) {
            return false;
        }
        try {
            // ladder
            if (ladders_ != null) {
                if (!ladders_.getDesignController().cleanUp()) {
                    return false;
                }
                Stage ladderStage = ladders_.getDesignController().getStage();
                if ((ladderStage != null) && ladderStage.isShowing()) {
                    ladderStage.close();
                }
            }

            if (languageListener_ != null) {
                I18n.removeListener(languageListener_);
                languageListener_ = null;
            }

            // wait the end of the ladder cycle before to clean up the plugins
            final long cycleWaitMillis = 2000;
            if ((ladders_ != null) && !ladders_.awaitCycleStop(cycleWaitMillis)) {
                Console.write(DesignWebController.class.getName(),
                        I18n.get("log.web.ladderCycleRunning"), true);
            }

            if (webViewer_ != null) {
                webViewer_.cleanUp();
                webViewer_ = null;
            }

            // save properties
            if (currentPath_ != null) {
                saveProperties(currentPath_.resolve("properties.xml"));
            }

            // console
            Console.close();

            // exit
            stageSettings_.setExit(true);
            removeShutdownHookSafe();
            return true;
        } finally {
            if (!stageSettings_.isExit()) {
                cleaningUp_.set(false);
            }
        }
    }

    /**
     * Non-UI fallback cleanup invoked from {@link ShutdownHook} if the JavaFX toolkit
     * has already exited without firing the stage close handler.
     */
    public void cleanUpNonUi() {
        if (stageSettings_.isExit() || !cleaningUp_.compareAndSet(false, true)) {
            return;
        }
        try {
            if (languageListener_ != null) {
                I18n.removeListener(languageListener_);
                languageListener_ = null;
            }
            if (ladders_ != null) {
                ladders_.stopLadder();
                if (!ladders_.awaitCycleStop(2000L)) {
                    Console.write(DesignWebController.class.getName(),
                            I18n.get("log.web.ladderCycleRunning"), true);
                }
            }
            if (webViewer_ != null) {
                webViewer_.cleanUpNonUi();
                webViewer_ = null;
            }
            if (currentPath_ != null) {
                saveProperties(currentPath_.resolve("properties.xml"));
            }
            Console.close();
            stageSettings_.setExit(true);
        } finally {
            if (!stageSettings_.isExit()) {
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
