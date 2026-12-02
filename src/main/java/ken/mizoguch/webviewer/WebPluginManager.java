package ken.mizoguch.webviewer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;

/**
 * Manages built-in and external {@link WebViewerPlugin} registration, class loaders,
 * diagnostic records, and reverse-order cleanup.
 */
final class WebPluginManager {

    enum PluginStatus {
        LOADED,
        SKIPPED_DUPLICATE,
        SKIPPED_NON_PLUGIN,
        FAILED
    }

    record PluginRecord(
            String name,
            String functionName,
            String source,
            boolean builtIn,
            PluginStatus status,
            String detail) {
    }

    private final Object pluginLock_ = new Object();
    private final List<WebViewerPlugin> plugins_ = new ArrayList<>();
    /**
     * Class loaders of the plugin jars: a loader has to stay open while its plugin is
     * used, because a plugin loads its own classes and resources lazily.
     */
    private final List<URLClassLoader> pluginLoaders_ = new ArrayList<>();
    private final List<PluginRecord> records_ = new ArrayList<>();
    private boolean ownsPlugins_;
    private StageSettingsPlugin popupStageSettings_;

    boolean registerBuiltIns(WebViewerPlugin host, List<WebViewerPlugin> builtIns, AtomicBoolean cleanedUp) {
        List<WebViewerPlugin> initialized = new ArrayList<>(builtIns.size());
        List<PluginRecord> builtInRecords = new ArrayList<>(builtIns.size());
        for (WebViewerPlugin plugin : builtIns) {
            if (plugin != null) {
                plugin.initialize(host);
                initialized.add(plugin);
                builtInRecords.add(new PluginRecord(
                        plugin.getClass().getSimpleName(),
                        safeFunctionName(plugin),
                        "built-in",
                        true,
                        PluginStatus.LOADED,
                        ""));
            }
        }
        boolean aborted;
        synchronized (pluginLock_) {
            aborted = cleanedUp.get();
            if (!aborted) {
                plugins_.addAll(initialized);
                records_.addAll(builtInRecords);
                ownsPlugins_ = true;
            }
        }
        if (aborted) {
            for (int index = initialized.size() - 1; index >= 0; index--) {
                safeClosePlugin(host, initialized.get(index));
            }
            return false;
        }
        return true;
    }

    void registerPopupPlugins(WebViewerPlugin popupHost, List<WebViewerPlugin> parentPlugins,
            LadderTheme theme, AtomicBoolean cleanedUp) {
        if (parentPlugins == null) {
            return;
        }
        List<WebViewerPlugin> popupPlugins = new ArrayList<>(parentPlugins.size());
        List<PluginRecord> popupRecords = new ArrayList<>(parentPlugins.size());
        StageSettingsPlugin createdPopupSettings = null;
        for (WebViewerPlugin plugin : parentPlugins) {
            if (plugin instanceof StageSettingsPlugin) {
                StageSettingsPlugin popupStageSettings = new StageSettingsPlugin();
                popupStageSettings.applyTheme(theme);
                popupStageSettings.initialize(popupHost);
                createdPopupSettings = popupStageSettings;
                popupPlugins.add(popupStageSettings);
                popupRecords.add(new PluginRecord(
                        popupStageSettings.getClass().getSimpleName(),
                        safeFunctionName(popupStageSettings),
                        "popup",
                        true,
                        PluginStatus.LOADED,
                        ""));
            } else if (plugin != null) {
                popupPlugins.add(plugin);
                popupRecords.add(new PluginRecord(
                        plugin.getClass().getSimpleName(),
                        safeFunctionName(plugin),
                        "parent",
                        false,
                        PluginStatus.LOADED,
                        ""));
            }
        }
        synchronized (pluginLock_) {
            if (!cleanedUp.get()) {
                plugins_.addAll(popupPlugins);
                records_.addAll(popupRecords);
                if (createdPopupSettings != null) {
                    popupStageSettings_ = createdPopupSettings;
                }
            }
        }
    }

    void loadExternalPlugins(WebViewerPlugin host, Path webPath, AtomicBoolean cleanedUp) throws IOException {
        if (webPath == null) {
            return;
        }
        Path pluginPath = webPath.resolve("plugins");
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
                    .forEach((Path p) -> loadExternalPluginJar(host, p, registeredNames, cleanedUp));
        }
    }

    void loadExternalPluginJar(WebViewerPlugin host, Path pluginFile,
            Set<String> registeredNames, AtomicBoolean cleanedUp) {
        String jarName = (pluginFile.getFileName() != null)
                ? pluginFile.getFileName().toString()
                : pluginFile.toString();
        try (JarFile jarFile = new JarFile(pluginFile.toFile())) {
            Manifest manifest = jarFile.getManifest();
            if (manifest == null) {
                addRecord(new PluginRecord("", "", jarName, false,
                        PluginStatus.SKIPPED_NON_PLUGIN, "No MANIFEST.MF"));
                return;
            }
            String mainClass = manifest.getMainAttributes().getValue(Attributes.Name.MAIN_CLASS);
            if ((mainClass == null) || mainClass.isBlank()) {
                addRecord(new PluginRecord("", "", jarName, false,
                        PluginStatus.SKIPPED_NON_PLUGIN, "No Main-Class"));
                return;
            }
            URLClassLoader loader = URLClassLoader.newInstance(
                    new URL[] { pluginFile.toUri().toURL() }, getClass().getClassLoader());
            boolean committed = false;
            boolean registeredNameAdded = false;
            boolean initializeAttempted = false;
            String fn = null;
            WebViewerPlugin webViewerPlugin = null;

            ClassLoader previousTccl = Thread.currentThread().getContextClassLoader();
            try {
                Thread.currentThread().setContextClassLoader(loader);
                Class<?> clazz = loader.loadClass(mainClass);
                if (!WebViewerPlugin.class.isAssignableFrom(clazz)) {
                    addRecord(new PluginRecord(mainClass, "", jarName, false,
                            PluginStatus.SKIPPED_NON_PLUGIN, "Does not implement WebViewerPlugin"));
                    return;
                }
                Class<? extends WebViewerPlugin> pluginClass = clazz.asSubclass(WebViewerPlugin.class);
                webViewerPlugin = pluginClass.getDeclaredConstructor().newInstance();
                fn = webViewerPlugin.functionName();
                if ((fn != null) && !fn.isEmpty()) {
                    if (!registeredNames.add(fn)) {
                        host.write(WebViewer.class.getName(), I18n.get("log.web.duplicatePluginName", fn), true);
                        addRecord(new PluginRecord(mainClass, fn, jarName, false,
                                PluginStatus.SKIPPED_DUPLICATE, ""));
                        return;
                    }
                    registeredNameAdded = true;
                }
                initializeAttempted = true;
                webViewerPlugin.initialize(host);
                synchronized (pluginLock_) {
                    if (!cleanedUp.get()) {
                        plugins_.add(webViewerPlugin);
                        pluginLoaders_.add(loader);
                        records_.add(new PluginRecord(
                                mainClass, (fn != null) ? fn : "", jarName, false,
                                PluginStatus.LOADED, ""));
                        committed = true;
                    }
                }
                if (!committed) {
                    if (registeredNameAdded) {
                        registeredNames.remove(fn);
                    }
                    safeClosePlugin(host, webViewerPlugin);
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
                // a plugin which can not be loaded must not stop the other plugins
                if (registeredNameAdded) {
                    registeredNames.remove(fn);
                }
                if (initializeAttempted && (webViewerPlugin != null)) {
                    safeClosePlugin(host, webViewerPlugin);
                }
                String detail = (ex.getMessage() != null) ? ex.getMessage() : ex.getClass().getSimpleName();
                addRecord(new PluginRecord(mainClass, (fn != null) ? fn : "", jarName, false,
                        PluginStatus.FAILED, detail));
                host.writeStackTrace(WebViewer.class.getName(), ex);
            } finally {
                Thread.currentThread().setContextClassLoader(previousTccl);
                if (!committed) {
                    // the jar holds no usable plugin : its file handle is released now
                    closePluginLoader(host, loader);
                }
            }
        } catch (IOException ex) {
            String detail = (ex.getMessage() != null) ? ex.getMessage() : ex.getClass().getSimpleName();
            addRecord(new PluginRecord("", "", jarName, false, PluginStatus.FAILED, detail));
            host.writeStackTrace(WebViewer.class.getName(), ex);
        }
    }

    List<WebViewerPlugin> snapshotPlugins() {
        synchronized (pluginLock_) {
            return plugins_.isEmpty() ? List.of() : new ArrayList<>(plugins_);
        }
    }

    List<WebViewerPlugin> snapshotOwnedPlugins() {
        synchronized (pluginLock_) {
            if (!ownsPlugins_ || plugins_.isEmpty()) {
                return List.of();
            }
            return new ArrayList<>(plugins_);
        }
    }

    List<PluginRecord> snapshotRecords() {
        synchronized (pluginLock_) {
            return records_.isEmpty() ? List.of() : new ArrayList<>(records_);
        }
    }

    String recordsToJson() {
        List<PluginRecord> snapshot = snapshotRecords();
        JsonArray array = new JsonArray();
        for (PluginRecord r : snapshot) {
            JsonObject obj = new JsonObject();
            obj.addProperty("name", r.name());
            obj.addProperty("functionName", r.functionName());
            obj.addProperty("source", r.source());
            obj.addProperty("builtIn", r.builtIn());
            obj.addProperty("status", r.status().name());
            obj.addProperty("detail", r.detail());
            array.add(obj);
        }
        return array.toString();
    }

    void applyPopupTheme(LadderTheme theme) {
        StageSettingsPlugin popupSettings;
        synchronized (pluginLock_) {
            popupSettings = popupStageSettings_;
        }
        if (popupSettings != null) {
            popupSettings.applyTheme(theme);
        }
    }

    void notifyPopupLanguageChanged(Locale locale) {
        StageSettingsPlugin popupSettings;
        synchronized (pluginLock_) {
            popupSettings = popupStageSettings_;
        }
        if (popupSettings != null) {
            popupSettings.onLanguageChanged(locale);
        }
    }

    void closeAll(WebViewerPlugin host) {
        List<WebViewerPlugin> pluginsToClose = List.of();
        StageSettingsPlugin popupSettingsToClose = null;
        List<URLClassLoader> loadersToClose;
        synchronized (pluginLock_) {
            if (ownsPlugins_) {
                pluginsToClose = new ArrayList<>(plugins_);
                ownsPlugins_ = false;
            } else {
                popupSettingsToClose = popupStageSettings_;
            }
            popupStageSettings_ = null;
            plugins_.clear();
            loadersToClose = new ArrayList<>(pluginLoaders_);
            pluginLoaders_.clear();
            records_.clear();
        }
        if (popupSettingsToClose != null) {
            safeClosePlugin(host, popupSettingsToClose);
        }
        for (int index = pluginsToClose.size() - 1; index >= 0; index--) {
            safeClosePlugin(host, pluginsToClose.get(index));
        }
        // the plugins are closed : the jar files of the plugins can be released
        for (int index = loadersToClose.size() - 1; index >= 0; index--) {
            closePluginLoader(host, loadersToClose.get(index));
        }
    }

    private void addRecord(PluginRecord record) {
        synchronized (pluginLock_) {
            records_.add(record);
        }
    }

    private static String safeFunctionName(WebViewerPlugin plugin) {
        try {
            String fn = plugin.functionName();
            return (fn != null) ? fn : "";
        } catch (RuntimeException ex) {
            return "";
        }
    }

    private static void safeClosePlugin(WebViewerPlugin host, WebViewerPlugin plugin) {
        try {
            plugin.close();
        } catch (Exception ex) {
            host.writeStackTrace(WebViewer.class.getName(), ex);
        }
    }

    private static void closePluginLoader(WebViewerPlugin host, URLClassLoader loader) {
        try {
            loader.close();
        } catch (IOException ex) {
            host.writeStackTrace(WebViewer.class.getName(), ex);
        }
    }
}
