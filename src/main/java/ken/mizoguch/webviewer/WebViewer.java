/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.webviewer;

import ken.mizoguch.webviewer.plugin.WebViewerPlugin;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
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
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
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
import javafx.scene.control.Dialog;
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
public final class WebViewer implements WebViewerPlugin {

    private static final String UNDEFINED = "undefined";

    private volatile Stage stage_;
    private volatile List<Image> icons_;
    private final WebEngine webEngine_;
    private volatile Worker.State workerState_;
    private volatile Path webPath_;

    private volatile StageSettingsPlugin stageSettingsPlugin_;
    private volatile SoemPlugin soemPlugin_;
    private volatile LaddersPlugin laddersPlugin_;
    private final Object pluginLock_ = new Object();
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
    private final AtomicBoolean started_ = new AtomicBoolean(false);
    private final AtomicBoolean cleanedUp_ = new AtomicBoolean(false);
    private final AtomicBoolean loadingErrorPage_ = new AtomicBoolean(false);
    private volatile String lastAttemptedLocation_;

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
        if (webEngine_ != null) {
            loadingErrorPage_.set(false);
            lastAttemptedLocation_ = index;
            webEngine_.load(index);
        }
    }

    /**
     *
     * @param stage
     * @param icons
     * @param webPath
     */
    public void startUp(Stage stage, List<Image> icons, Path webPath) {
        if (!started_.compareAndSet(false, true)) {
            return;
        }
        stage_ = stage;
        icons_ = icons;
        webPath_ = webPath;

        List<WebViewerPlugin> builtIns = new ArrayList<>(3);
        // add stage settings plugin
        StageSettingsPlugin stageSettings = stageSettingsPlugin_;
        if (stageSettings != null) {
            stageSettings.initialize(this);
            builtIns.add(stageSettings);
        }
        // add soem plugin
        SoemPlugin soem = soemPlugin_;
        if (soem != null) {
            soem.initialize(this);
            builtIns.add(soem);
        }
        // add ladders plugin
        LaddersPlugin ladders = laddersPlugin_;
        if (ladders != null) {
            ladders.initialize(this);
            builtIns.add(ladders);
        }

        Consumer<Locale> listener = this::notifyPluginLanguageChanged;
        boolean aborted;
        synchronized (pluginLock_) {
            aborted = cleanedUp_.get();
            if (!aborted) {
                plugins_.addAll(builtIns);
                ownsPlugins_ = true;
                languageListener_ = listener;
            }
        }
        if (aborted) {
            for (int index = builtIns.size() - 1; index >= 0; index--) {
                safeClosePlugin(builtIns.get(index));
            }
            return;
        }
        I18n.addListener(listener);
        if (cleanedUp_.get()) {
            I18n.removeListener(listener);
            synchronized (pluginLock_) {
                if (languageListener_ == listener) {
                    languageListener_ = null;
                }
            }
            return;
        }

        // web plugins
        try {
            addWebPlugins();
        } catch (IOException ex) {
            writeStackTrace(WebViewer.class.getName(), ex);
        }

        addLoadWorkerListener();
    }

    private List<WebViewerPlugin> snapshotPlugins() {
        synchronized (pluginLock_) {
            return plugins_.isEmpty() ? List.of() : new ArrayList<>(plugins_);
        }
    }

    private List<WebViewerPlugin> snapshotOwnedPlugins() {
        synchronized (pluginLock_) {
            if (!ownsPlugins_ || plugins_.isEmpty()) {
                return List.of();
            }
            return new ArrayList<>(plugins_);
        }
    }

    private void notifyPluginLanguageChanged(Locale locale) {
        Runnable task = () -> {
            List<WebViewerPlugin> owned = snapshotOwnedPlugins();
            for (int index = 0, size = owned.size(); index < size; index++) {
                try {
                    owned.get(index).onLanguageChanged(locale);
                } catch (Exception ex) {
                    writeStackTrace(WebViewer.class.getName(), ex);
                }
            }
        };
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            try {
                Platform.runLater(task);
            } catch (IllegalStateException ignored) {
            }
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
        if (!started_.compareAndSet(false, true)) {
            return;
        }
        stage_ = stage;
        icons_ = icons;
        webPath_ = webPath;

        // Non-stage plug-in instances belong to the parent view : re-initializing them would redirect
        // their stage and web viewer references to the popup and break the parent view.
        // StageSettingsPlugin is replaced per popup so window.stage controls the popup's own Stage.
        if (parentPlugins != null) {
            List<WebViewerPlugin> popupPlugins = new ArrayList<>(parentPlugins.size());
            for (WebViewerPlugin plugin : parentPlugins) {
                if (plugin instanceof StageSettingsPlugin) {
                    StageSettingsPlugin popupStageSettings = new StageSettingsPlugin();
                    popupStageSettings.initialize(this);
                    popupPlugins.add(popupStageSettings);
                } else {
                    popupPlugins.add(plugin);
                }
            }
            synchronized (pluginLock_) {
                if (!cleanedUp_.get()) {
                    plugins_.addAll(popupPlugins);
                }
            }
        }

        addLoadWorkerListener();
    }

    /**
     *
     * @throws IOException
     */
    private void addWebPlugins() throws IOException {
        Path root = webPath_;
        if (root == null) {
            return;
        }
        Path pluginPath = root.resolve("plugins");
        if (!Files.isDirectory(pluginPath)) {
            return;
        }
        Set<String> registeredNames = new HashSet<>();
        for (WebViewerPlugin plugin : snapshotPlugins()) {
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
    void addWebPlugin(Path pluginFile, Set<String> registeredNames) {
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
            boolean committed = false;
            boolean registeredNameAdded = false;
            boolean initializeAttempted = false;
            String fn = null;
            WebViewerPlugin webViewerPlugin = null;

            try {
                Class<?> clazz = loader.loadClass(mainClass);
                if (WebViewerPlugin.class.isAssignableFrom(clazz)) {
                    Class<? extends WebViewerPlugin> pluginClass = clazz.asSubclass(WebViewerPlugin.class);
                    webViewerPlugin = pluginClass.getDeclaredConstructor().newInstance();
                    fn = webViewerPlugin.functionName();
                    if ((fn != null) && !fn.isEmpty()) {
                        if (!registeredNames.add(fn)) {
                            write(WebViewer.class.getName(), I18n.get("log.web.duplicatePluginName", fn), true);
                            return;
                        }
                        registeredNameAdded = true;
                    }
                    initializeAttempted = true;
                    webViewerPlugin.initialize(this);
                    synchronized (pluginLock_) {
                        if (!cleanedUp_.get()) {
                            plugins_.add(webViewerPlugin);
                            pluginLoaders_.add(loader);
                            committed = true;
                        }
                    }
                    if (!committed) {
                        if (registeredNameAdded) {
                            registeredNames.remove(fn);
                        }
                        safeClosePlugin(webViewerPlugin);
                    }
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
                // a plugin which can not be loaded must not stop the other plugins
                if (registeredNameAdded) {
                    registeredNames.remove(fn);
                }
                if (initializeAttempted && (webViewerPlugin != null)) {
                    safeClosePlugin(webViewerPlugin);
                }
                writeStackTrace(WebViewer.class.getName(), ex);
            } finally {
                if (!committed) {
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
        if (uri.isOpaque() || !"file".equalsIgnoreCase(uri.getScheme()) || (uri.getPath() == null)) {
            return false;
        }
        Path target;
        try {
            URI fileUri = new URI(uri.getScheme(), uri.getAuthority(), uri.getPath(), null, null);
            target = Paths.get(fileUri);
        } catch (URISyntaxException | IllegalArgumentException | FileSystemNotFoundException ex) {
            return false;
        }
        try {
            Path canonicalRoot = resolveCanonicalPath(webPath);
            Path canonicalTarget = resolveCanonicalPath(target);
            return canonicalTarget.startsWith(canonicalRoot);
        } catch (IOException ex) {
            return false;
        }
    }

    private static Path resolveCanonicalPath(Path path) throws IOException {
        if (Files.exists(path)) {
            return path.toRealPath();
        }
        if (Files.isSymbolicLink(path)) {
            throw new IOException("Dangling symbolic link: " + path);
        }
        Path abs = path.toAbsolutePath();
        Path resolved = abs.getRoot();
        if (resolved == null) {
            return abs.normalize();
        }
        boolean missingStarted = false;
        for (Path part : abs) {
            String name = part.toString();
            if (".".equals(name)) {
                continue;
            }
            if ("..".equals(name)) {
                if (missingStarted) {
                    throw new IOException("Cannot traverse parent of non-existent path: " + path);
                }
                Path parent = resolved.getParent();
                if (parent != null) {
                    resolved = parent;
                }
                continue;
            }
            Path candidate = resolved.resolve(part);
            if (!missingStarted && Files.exists(candidate)) {
                resolved = candidate.toRealPath();
            } else if (!missingStarted && Files.isSymbolicLink(candidate)) {
                throw new IOException("Dangling symbolic link: " + candidate);
            } else {
                missingStarted = true;
                resolved = candidate;
            }
        }
        return resolved;
    }

    static Worker.State effectivePluginState(Worker.State workerState, String location, Path webPath) {
        if ((workerState == Worker.State.SUCCEEDED) && !isTrustedLocation(location, webPath)) {
            return Worker.State.CANCELLED;
        }
        return workerState;
    }

    void notifyPluginState(Worker.State state) {
        List<WebViewerPlugin> owned = snapshotOwnedPlugins();
        for (int index = 0, size = owned.size(); index < size; index++) {
            try {
                owned.get(index).state(state);
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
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
        if (webEngine_ == null) {
            return;
        }
        loadWorkerListener_ = (ObservableValue<? extends Worker.State> observable, Worker.State oldValue,
                Worker.State newValue) -> handleLoadState(newValue, webEngine_.getLocation());
        webEngine_.getLoadWorker().stateProperty().addListener(loadWorkerListener_);
    }

    void handleNonUiStateForTest(Worker.State newValue, String location) {
        handleLoadState(newValue, location);
    }

    private void handleLoadState(Worker.State newValue, String location) {
        if ((newValue == Worker.State.RUNNING) && !loadingErrorPage_.get() && (location != null) && !location.isEmpty()) {
            lastAttemptedLocation_ = location;
        }
        if (newValue != Worker.State.SUCCEEDED) {
            workerState_ = newValue;
            notifyPluginState(newValue);
            if ((newValue == Worker.State.FAILED) && (webEngine_ != null)) {
                Throwable loadEx = webEngine_.getLoadWorker().getException();
                if (loadEx != null) {
                    write(WebViewer.class.getName(), loadEx.toString(), true);
                }
                if (loadingErrorPage_.compareAndSet(false, true)) {
                    String failedUrl = ((location != null) && !location.isEmpty()) ? location : lastAttemptedLocation_;
                    String detail = (loadEx != null) ? loadEx.toString() : "";
                    webEngine_.loadContent(buildLoadErrorHtml(failedUrl, detail));
                } else {
                    loadingErrorPage_.set(false);
                }
            }
            return;
        }
        if (loadingErrorPage_.compareAndSet(true, false) && !isTrustedLocation(location, webPath_)) {
            workerState_ = Worker.State.FAILED;
            Stage currentStage = stage_;
            if (currentStage != null) {
                currentStage.setTitle(I18n.get("web.loadFailed.title"));
            }
            return;
        }
        Worker.State effectiveState = effectivePluginState(newValue, location, webPath_);
        if (effectiveState != Worker.State.SUCCEEDED) {
            if (webEngine_ != null) {
                Stage currentStage = stage_;
                if (currentStage != null) {
                    String title = webEngine_.getTitle();
                    String baseTitle = (title != null) ? title : "";
                    String badge = "[" + I18n.get("web.untrusted.badge") + "]";
                    currentStage.setTitle(baseTitle.isEmpty() ? badge : (baseTitle + " — " + badge));
                }
            }
            workerState_ = effectiveState;
            notifyPluginState(effectiveState);
            write(WebViewer.class.getName(), I18n.get("log.web.untrustedOrigin", location), true);
            return;
        }
        if (webEngine_ == null) {
            workerState_ = Worker.State.SUCCEEDED;
            notifyPluginState(Worker.State.SUCCEEDED);
            return;
        }
        try {
            String title = webEngine_.getTitle();
            if (title == null) {
                Object docTitle = webEngine_.executeScript("document.title");
                title = ((docTitle instanceof String s) && !UNDEFINED.equals(s)) ? s : "";
            }
            Stage currentStage = stage_;
            if (currentStage != null) {
                currentStage.setTitle(title);
            }
            JSObject window = (JSObject) webEngine_.executeScript("window");
            List<WebViewerPlugin> snapshot = snapshotPlugins();
            for (int index = 0, size = snapshot.size(); index < size; index++) {
                try {
                    WebViewerPlugin plugin = snapshot.get(index);
                    String fn = plugin.functionName();
                    if ((fn != null) && !fn.isEmpty() && UNDEFINED.equals(window.getMember(fn))) {
                        window.setMember(fn, plugin.jsApi());
                    }
                } catch (RuntimeException ex) {
                    writeStackTrace(WebViewer.class.getName(), ex);
                }
            }
            workerState_ = Worker.State.SUCCEEDED;
            notifyPluginState(Worker.State.SUCCEEDED);
            if (Boolean.TRUE.equals(webEngine_.executeScript("typeof window.setup === 'function'"))) {
                webEngine_.executeScript("setup();");
            }
        } catch (JSException | ClassCastException | SecurityException ex) {
            workerState_ = Worker.State.FAILED;
            notifyPluginState(Worker.State.FAILED);
            writeStackTrace(WebViewer.class.getName(), ex);
        }
    }

    private String buildLoadErrorHtml(String failedUrl, String detail) {
        String title = escapeHtml(I18n.get("web.loadFailed.title"));
        String message = escapeHtml(I18n.get("web.loadFailed.message",
                (failedUrl != null) ? failedUrl : "",
                (detail != null) ? detail : ""));
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><meta charset='utf-8'><title>")
                .append(title)
                .append("</title><style>")
                .append("body{font-family:system-ui,-apple-system,sans-serif;background:#f8fafc;color:#1e293b;margin:0;padding:32px;}")
                .append(".card{max-width:640px;margin:24px auto;background:#fff;border:1px solid #fecaca;border-radius:8px;padding:24px;box-shadow:0 2px 8px rgba(0,0,0,0.06);}")
                .append("h1{margin:0 0 12px;font-size:18px;color:#b91c1c;}")
                .append("p{margin:0 0 16px;font-size:13px;line-height:1.5;white-space:pre-wrap;word-break:break-word;color:#475569;}")
                .append("a.btn{display:inline-block;padding:8px 14px;background:#2563eb;color:#fff;text-decoration:none;border-radius:5px;font-size:13px;}")
                .append("</style></head><body><div class='card'><h1>")
                .append(title)
                .append("</h1><p>")
                .append(message)
                .append("</p>");
        if (isTrustedLocation(failedUrl, webPath_)) {
            html.append("<a class='btn' href='").append(escapeHtml(failedUrl)).append("'>")
                    .append(escapeHtml(I18n.get("web.loadFailed.retry")))
                    .append("</a>");
        }
        html.append("</div></body></html>");
        return html.toString();
    }

    private static String escapeHtml(String text) {
        if ((text == null) || text.isEmpty()) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    /**
     *
     */
    public void cleanUp() {
        if (!cleanedUp_.compareAndSet(false, true)) {
            return;
        }
        for (Stage popupStage : new ArrayList<>(popupStages_)) {
            try {
                popupStage.close();
            } catch (Exception ex) {
                writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
        popupStages_.clear();
        if (webEngine_ != null) {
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
        }
        cleanUpPluginsAndLoaders();
    }

    public void cleanUpNonUi() {
        if (!cleanedUp_.compareAndSet(false, true)) {
            return;
        }
        cleanUpPluginsAndLoaders();
    }

    private void cleanUpPluginsAndLoaders() {
        Consumer<Locale> listener;
        List<WebViewerPlugin> pluginsToClose = List.of();
        List<URLClassLoader> loadersToClose;
        synchronized (pluginLock_) {
            listener = languageListener_;
            languageListener_ = null;
            if (ownsPlugins_) {
                pluginsToClose = new ArrayList<>(plugins_);
                ownsPlugins_ = false;
            }
            plugins_.clear();
            loadersToClose = new ArrayList<>(pluginLoaders_);
            pluginLoaders_.clear();
        }
        if (listener != null) {
            I18n.removeListener(listener);
        }
        for (int index = pluginsToClose.size() - 1; index >= 0; index--) {
            safeClosePlugin(pluginsToClose.get(index));
        }
        // the plugins are closed : the jar files of the plugins can be released
        for (int index = loadersToClose.size() - 1; index >= 0; index--) {
            closePluginLoader(loadersToClose.get(index));
        }
    }

    WebViewer() {
        webEngine_ = null;
        workerState_ = Worker.State.READY;
    }

    /**
     *
     * @param webView
     */
    public WebViewer(WebView webView) {
        Objects.requireNonNull(webView, "webView");
        webEngine_ = webView.getEngine();
        webEngine_.setJavaScriptEnabled(true);

        webEngine_.setCreatePopupHandler((PopupFeatures param) -> {
            String openerLocation = webEngine_.getLocation();
            if (!isTrustedLocation(openerLocation, webPath_)) {
                write(WebViewer.class.getName(), I18n.get("log.web.untrustedOrigin", openerLocation), true);
                return null;
            }
            Stage stage = new Stage(StageStyle.DECORATED);
            WebView view = new WebView();
            WebViewer viewer = new WebViewer(view);

            stage.setScene(new Scene(view));
            List<Image> icons = icons_;
            if ((icons != null) && !icons.isEmpty()) {
                stage.getIcons().addAll(icons);
            }
            stage.setResizable(param.isResizable());
            popupStages_.add(stage);
            stage.setOnHidden((WindowEvent event) -> {
                popupStages_.remove(stage);
                viewer.cleanUp();
            });
            viewer.startUpPopup(stage, icons, webPath_, snapshotPlugins());

            stage.show();
            return view.getEngine();
        });

        webEngine_.setOnAlert((WebEvent<String> event) -> {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            configureDialog(alert, "web.alert.title");
            alert.getDialogPane().setContentText(event.getData());
            alert.showAndWait();
        });

        webEngine_.setConfirmHandler((String param) -> {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            configureDialog(alert, "web.confirm.title");
            alert.getDialogPane().setContentText(param);
            Optional<ButtonType> result = alert.showAndWait();
            return result.isPresent() && (result.get() == ButtonType.OK);
        });

        webEngine_.setPromptHandler((PromptData param) -> {
            TextInputDialog dialog = new TextInputDialog(param.getDefaultValue());
            configureDialog(dialog, "web.prompt.title");
            dialog.getDialogPane().setContentText(param.getMessage());
            Optional<String> result = dialog.showAndWait();
            return result.orElse(null);
        });

        webEngine_.setOnError((WebErrorEvent event) -> {
            write(WebViewer.class.getName(), event.getMessage(), true);
        });

        workerState_ = Worker.State.READY;
    }

    private void configureDialog(Dialog<?> dialog, String titleKey) {
        Stage owner = stage_;
        if (owner != null) {
            dialog.initOwner(owner);
        }
        List<Image> icons = icons_;
        if ((icons != null) && !icons.isEmpty()) {
            ((Stage) dialog.getDialogPane().getScene().getWindow()).getIcons().addAll(icons);
        }
        dialog.setResizable(true);
        dialog.setTitle(I18n.get(titleKey));
        dialog.getDialogPane().setHeaderText(null);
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
