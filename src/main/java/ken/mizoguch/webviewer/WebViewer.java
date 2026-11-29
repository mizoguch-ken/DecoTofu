/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.webviewer;

import ken.mizoguch.webviewer.plugin.WebViewerPlugin;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.concurrent.Worker;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextInputDialog;
import javafx.scene.image.Image;
import javafx.scene.web.PopupFeatures;
import javafx.scene.web.PromptData;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebErrorEvent;
import javafx.scene.web.WebEvent;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.WindowEvent;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LaddersPlugin;
import ken.mizoguch.soem.SoemPlugin;
import netscape.javascript.JSException;
import netscape.javascript.JSObject;

/**
 *
 * @author mizoguch-ken
 */
public class WebViewer implements WebViewerPlugin {

    private Stage stage_;
    private List<Image> icons_;
    private final WebEngine webEngine_;
    private Worker.State workerState_;
    private Path webPath_;

    private StageSettingsPlugin stageSettingsPlugin_;
    private SoemPlugin soemPlugin_;
    private LaddersPlugin laddersPlugin_;
    private final List<WebViewerPlugin> plugins_ = new ArrayList<>();
    /**
     * class loaders of the plugin jars : a loader has to stay open while its plugin is
     * used, because a plugin loads its own classes and resources lazily
     */
    private final List<URLClassLoader> pluginLoaders_ = new ArrayList<>();
    private final List<Stage> popupStages_ = new ArrayList<>();
    private Consumer<Locale> languageListener_;
    private ChangeListener<Worker.State> loadWorkerListener_;

    private boolean ownsPlugins_;
    private boolean cleanedUp_;

    private final String undefined_ = "undefined";

    /**
     *
     * @return
     */
    public WebEngine getWebEngine() {
        return webEngine_;
    }

    /**
     *
     * @return
     */
    public Worker.State getWorkerState() {
        return workerState_;
    }

    /**
     *
     * @param stageSettingsPlugin
     */
    public void setStageSettings(StageSettingsPlugin stageSettingsPlugin) {
        stageSettingsPlugin_ = stageSettingsPlugin;
    }

    /**
     *
     * @param soemPlugin
     */
    public void setSoem(SoemPlugin soemPlugin) {
        soemPlugin_ = soemPlugin;
    }

    /**
     *
     * @param laddersPlugin
     */
    public void setLadders(LaddersPlugin laddersPlugin) {
        laddersPlugin_ = laddersPlugin;
    }

    /**
     *
     * @param index
     */
    public void load(String index) {
        webEngine_.load(index);
    }

    /**
     *
     * @param stage
     * @param icons
     * @param webPath
     */
    public void startUp(Stage stage, List<Image> icons, Path webPath) {
        stage_ = stage;
        icons_ = icons;
        webPath_ = webPath;

        // add stage settings plugin
        if (stageSettingsPlugin_ != null) {
            stageSettingsPlugin_.initialize(this);
            plugins_.add(stageSettingsPlugin_);
        }
        // add soem plugin
        if (soemPlugin_ != null) {
            soemPlugin_.initialize(this);
            plugins_.add(soemPlugin_);
        }

        // add ladders plugin
        if (laddersPlugin_ != null) {
            laddersPlugin_.initialize(this);
            plugins_.add(laddersPlugin_);
        }

        ownsPlugins_ = true;
        languageListener_ = this::notifyPluginLanguageChanged;
        I18n.addListener(languageListener_);

        // web plugins
        try {
            addWebPlugins();
        } catch (IOException ex) {
            writeStackTrace(WebViewer.class.getName(), ex);
        }

        addLoadWorkerListener();
    }

    private void notifyPluginLanguageChanged(Locale locale) {
        Runnable task = () -> {
            if (ownsPlugins_) {
                for (int index = 0, size = plugins_.size(); index < size; index++) {
                    try {
                        plugins_.get(index).onLanguageChanged(locale);
                    } catch (Exception ex) {
                        writeStackTrace(WebViewer.class.getName(), ex);
                    }
                }
            }
        };
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            Platform.runLater(task);
        }
    }

    /**
     *
     * @param stage
     * @param icons
     * @param webPath
     * @param parentPlugins
     */
    public void startUpPopup(Stage stage, List<Image> icons, Path webPath, List<WebViewerPlugin> parentPlugins) {
        stage_ = stage;
        icons_ = icons;
        webPath_ = webPath;

        // plugin instances belong to the parent view : re-initializing them would redirect
        // their stage and web viewer references to the popup and break the parent view
        plugins_.addAll(parentPlugins);

        addLoadWorkerListener();
    }

    /**
     *
     * @throws IOException
     */
    private void addWebPlugins() throws IOException {
        Path pluginPath = webPath_.resolve("plugins");
        if (!Files.isDirectory(pluginPath)) {
            return;
        }
        Set<String> registeredNames = new HashSet<>();
        for (WebViewerPlugin plugin : plugins_) {
            String fn = plugin.functionName();
            if ((fn != null) && !fn.isEmpty()) {
                registeredNames.add(fn);
            }
        }
        try (Stream<Path> pluginFiles = Files.list(pluginPath)) {
            pluginFiles
                    .filter(Files::isRegularFile)
                    .filter((Path p) -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted()
                    .forEach((Path p) -> addWebPlugin(p, registeredNames));
        }
    }

    /**
     *
     * @param pluginFile
     * @param registeredNames
     */
    private void addWebPlugin(Path pluginFile, Set<String> registeredNames) {
        try (JarFile jarFile = new JarFile(pluginFile.toFile())) {
            Manifest manifest = jarFile.getManifest();
            if (manifest == null) {
                return;
            }
            String mainClass = manifest.getMainAttributes().getValue(Attributes.Name.MAIN_CLASS);
            if (mainClass == null) {
                return;
            }
            URLClassLoader loader = URLClassLoader.newInstance(
                    new URL[] { pluginFile.toUri().toURL() }, getClass().getClassLoader());
            boolean isPlugin = false;
            WebViewerPlugin webViewerPlugin = null;

            try {
                Class<?> clazz = loader.loadClass(mainClass);
                if (WebViewerPlugin.class.isAssignableFrom(clazz)) {
                    Class<? extends WebViewerPlugin> pluginClass = clazz.asSubclass(WebViewerPlugin.class);
                    webViewerPlugin = pluginClass.getDeclaredConstructor().newInstance();
                    webViewerPlugin.initialize(this);
                    String fn = webViewerPlugin.functionName();
                    if ((fn != null) && !fn.isEmpty() && !registeredNames.add(fn)) {
                        write(WebViewer.class.getName(), I18n.get("log.web.duplicatePluginName", fn), true);
                        safeClosePlugin(webViewerPlugin);
                    } else {
                        plugins_.add(webViewerPlugin);
                        isPlugin = true;
                    }
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
                // a plugin which can not be loaded must not stop the other plugins
                if (webViewerPlugin != null) {
                    safeClosePlugin(webViewerPlugin);
                }
                writeStackTrace(WebViewer.class.getName(), ex);
            } finally {
                if (isPlugin) {
                    pluginLoaders_.add(loader);
                } else {
                    // the jar holds no usable plugin : its file handle is released now
                    closePluginLoader(loader);
                }
            }
        } catch (IOException ex) {
            writeStackTrace(WebViewer.class.getName(), ex);
        }
    }

    private void safeClosePlugin(WebViewerPlugin plugin) {
        try {
            plugin.close();
        } catch (Exception ex) {
            writeStackTrace(WebViewer.class.getName(), ex);
        }
    }

    static boolean isTrustedLocation(String location, Path webPath) {
        if ((location == null) || location.isEmpty() || (webPath == null)) {
            return false;
        }
        URI uri;
        try {
            uri = URI.create(location);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (!"file".equalsIgnoreCase(uri.getScheme())) {
            return false;
        }
        Path target;
        try {
            target = Paths.get(uri);
        } catch (IllegalArgumentException | FileSystemNotFoundException ex) {
            return false;
        }
        try {
            Path canonicalRoot = Files.exists(webPath) ? webPath.toRealPath() : webPath.toAbsolutePath().normalize();
            Path canonicalTarget = Files.exists(target) ? target.toRealPath() : target.toAbsolutePath().normalize();
            return canonicalTarget.startsWith(canonicalRoot);
        } catch (IOException ex) {
            return false;
        }
    }

    /**
     *
     * @param loader
     */
    private void closePluginLoader(URLClassLoader loader) {
        try {
            loader.close();
        } catch (IOException ex) {
            writeStackTrace(WebViewer.class.getName(), ex);
        }
    }

    /**
     *
     */
    private void addLoadWorkerListener() {
        loadWorkerListener_ = (ObservableValue<? extends Worker.State> observable, Worker.State oldValue,
                Worker.State newValue) -> {
            workerState_ = newValue;

            if (ownsPlugins_) {
                for (int index = 0, size = plugins_.size(); index < size; index++) {
                    try {
                        plugins_.get(index).state(workerState_);
                    } catch (Exception ex) {
                        writeStackTrace(WebViewer.class.getName(), ex);
                    }
                }
            }
            if (workerState_ == Worker.State.SUCCEEDED) {
                try {
                    String title = webEngine_.getTitle();
                    if (title == null) {
                        Object docTitle = webEngine_.executeScript("document.title");
                        title = ((docTitle instanceof String s) && !undefined_.equals(s)) ? s : "";
                    }
                    stage_.setTitle(title);
                    if (!isTrustedLocation(webEngine_.getLocation(), webPath_)) {
                        write(WebViewer.class.getName(),
                                I18n.get("log.web.untrustedOrigin", webEngine_.getLocation()), true);
                        return;
                    }
                    JSObject window = (JSObject) webEngine_.executeScript("window");
                    for (int index = 0, size = plugins_.size(); index < size; index++) {
                        try {
                            WebViewerPlugin plugin = plugins_.get(index);
                            String fn = plugin.functionName();
                            if ((fn != null) && !fn.isEmpty() && undefined_.equals(window.getMember(fn))) {
                                window.setMember(fn, plugin.jsApi());
                            }
                        } catch (RuntimeException ex) {
                            writeStackTrace(WebViewer.class.getName(), ex);
                        }
                    }
                    if (Boolean.TRUE.equals(webEngine_.executeScript("typeof window.setup === 'function'"))) {
                        webEngine_.executeScript("setup();");
                    }
                } catch (JSException | ClassCastException | SecurityException ex) {
                    writeStackTrace(WebViewer.class.getName(), ex);
                }
            } else if ((workerState_ == Worker.State.FAILED)
                    && (webEngine_.getLoadWorker().getException() != null)) {
                write(WebViewer.class.getName(), webEngine_.getLoadWorker().getException().toString(), true);
            }
        };
        webEngine_.getLoadWorker().stateProperty().addListener(loadWorkerListener_);
    }

    /**
     *
     */
    public void cleanUp() {
        if (cleanedUp_) {
            return;
        }
        cleanedUp_ = true;
        for (Stage popupStage : new ArrayList<>(popupStages_)) {
            try {
                popupStage.close();
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
        popupStages_.clear();
        if (loadWorkerListener_ != null) {
            webEngine_.getLoadWorker().stateProperty().removeListener(loadWorkerListener_);
            loadWorkerListener_ = null;
        }
        try {
            webEngine_.getLoadWorker().cancel();
        } catch (Exception ex) {
            writeStackTrace(WebViewer.class.getName(), ex);
        }
        webEngine_.setCreatePopupHandler(null);
        webEngine_.setOnAlert(null);
        webEngine_.setConfirmHandler(null);
        webEngine_.setPromptHandler(null);
        webEngine_.setOnError(null);
        try {
            webEngine_.load(null);
        } catch (Exception ex) {
            writeStackTrace(WebViewer.class.getName(), ex);
        }
        cleanUpPluginsAndLoaders();
    }

    public void cleanUpNonUi() {
        if (cleanedUp_) {
            return;
        }
        cleanedUp_ = true;
        cleanUpPluginsAndLoaders();
    }

    private void cleanUpPluginsAndLoaders() {
        if (languageListener_ != null) {
            I18n.removeListener(languageListener_);
            languageListener_ = null;
        }
        if (ownsPlugins_) {
            for (int index = 0, size = plugins_.size(); index < size; index++) {
                safeClosePlugin(plugins_.get(index));
            }
            ownsPlugins_ = false;
        }
        plugins_.clear();
        // the plugins are closed : the jar files of the plugins can be released
        for (int index = 0, size = pluginLoaders_.size(); index < size; index++) {
            closePluginLoader(pluginLoaders_.get(index));
        }
        pluginLoaders_.clear();
    }

    /**
     *
     * @param webView
     */
    // the constructor calls members which a subclass could override : the class is never subclassed
    @SuppressWarnings("this-escape")
    public WebViewer(WebView webView) {
        webEngine_ = webView.getEngine();
        webEngine_.setJavaScriptEnabled(true);

        webEngine_.setCreatePopupHandler((PopupFeatures param) -> {
            Stage stage = new Stage(StageStyle.DECORATED);
            WebView view = new WebView();
            WebViewer viewer = new WebViewer(view);

            stage.setScene(new Scene(view));
            if ((icons_ != null) && !icons_.isEmpty()) {
                stage.getIcons().addAll(icons_);
            }
            stage.setResizable(param.isResizable());
            popupStages_.add(stage);
            stage.setOnHidden((WindowEvent event) -> {
                popupStages_.remove(stage);
                viewer.cleanUp();
            });
            viewer.startUpPopup(stage, icons_, webPath_, plugins_);

            stage.show();
            return view.getEngine();
        });

        webEngine_.setOnAlert((WebEvent<String> event) -> {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            if (stage_ != null) {
                alert.initOwner(stage_);
            }
            if ((icons_ != null) && !icons_.isEmpty()) {
                ((Stage) alert.getDialogPane().getScene().getWindow()).getIcons().addAll(icons_);
            }
            alert.setResizable(true);
            alert.setTitle(I18n.get("web.alert.title"));
            alert.getDialogPane().setHeaderText(null);
            alert.getDialogPane().setContentText(event.getData());
            alert.showAndWait();
        });

        webEngine_.setConfirmHandler((String param) -> {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            if (stage_ != null) {
                alert.initOwner(stage_);
            }
            if ((icons_ != null) && !icons_.isEmpty()) {
                ((Stage) alert.getDialogPane().getScene().getWindow()).getIcons().addAll(icons_);
            }
            alert.setResizable(true);
            alert.setTitle(I18n.get("web.confirm.title"));
            alert.getDialogPane().setHeaderText(null);
            alert.getDialogPane().setContentText(param);
            Optional<ButtonType> result = alert.showAndWait();
            return result.isPresent() && (result.get() == ButtonType.OK);
        });

        webEngine_.setPromptHandler((PromptData param) -> {
            TextInputDialog alert = new TextInputDialog(param.getDefaultValue());
            if (stage_ != null) {
                alert.initOwner(stage_);
            }
            if ((icons_ != null) && !icons_.isEmpty()) {
                ((Stage) alert.getDialogPane().getScene().getWindow()).getIcons().addAll(icons_);
            }
            alert.setResizable(true);
            alert.setTitle(I18n.get("web.prompt.title"));
            alert.getDialogPane().setHeaderText(null);
            alert.getDialogPane().setContentText(param.getMessage());
            Optional<String> result = alert.showAndWait();
            if (result.isPresent()) {
                return result.get();
            } else {
                return null;
            }
        });

        webEngine_.setOnError((WebErrorEvent event) -> {
            write(WebViewer.class.getName(), event.getMessage(), true);
        });

        workerState_ = Worker.State.READY;
    }

    @Override
    public void initialize(WebViewerPlugin webViewer) {
    }

    @Override
    public String functionName() {
        return null;
    }

    @Override
    public void state(Worker.State state) {
    }

    @Override
    public void close() {
    }

    @Override
    public Stage stage() {
        return stage_;
    }

    @Override
    public List<Image> icons() {
        return icons_;
    }

    @Override
    public WebEngine webEngine() {
        return webEngine_;
    }

    @Override
    public Path webPath() {
        return webPath_;
    }

    @Override
    public Locale locale() {
        return I18n.getLocale();
    }

    @Override
    public void writeStackTrace(String name, Throwable throwable) {
        Console.writeStackTrace(name, throwable);
    }

    @Override
    public void write(String name, String msg, boolean err) {
        Console.write(name, msg, err);
    }
}
