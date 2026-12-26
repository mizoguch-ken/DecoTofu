package ken.mizoguch.webviewer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
        SKIPPED_POPUP_DISABLED,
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
    private final Map<String, WebViewerPlugin> pluginsByName_ = new HashMap<>();
    /**
     * Class loaders of the plugin jars: a loader has to stay open while its plugin is
     * used, because a plugin loads its own classes and resources lazily.
     */
    private final List<URLClassLoader> pluginLoaders_ = new ArrayList<>();
    private final List<WebViewerPlugin> popupOwnedPlugins_ = new ArrayList<>();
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
                for (int i = 0, size = initialized.size(); i < size; i++) {
                    String fn = builtInRecords.get(i).functionName();
                    if (!fn.isEmpty()) {
                        pluginsByName_.putIfAbsent(fn, initialized.get(i));
                    }
                }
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
        List<String> popupPluginNames = new ArrayList<>(parentPlugins.size());
        List<WebViewerPlugin> createdPopupOwned = new ArrayList<>();
        List<PluginRecord> popupRecords = new ArrayList<>(parentPlugins.size());
        StageSettingsPlugin createdPopupSettings = null;
        for (WebViewerPlugin plugin : parentPlugins) {
            if (plugin == null) {
                continue;
            }
            boolean isBuiltIn = isBuiltInPlugin(plugin);
            WebViewerPlugin.PopupPolicy policy;
            try {
                policy = plugin.popupPolicy();
            } catch (LinkageError | RuntimeException ex) {
                String detail = (ex.getMessage() != null) ? ex.getMessage() : ex.getClass().getSimpleName();
                popupRecords.add(new PluginRecord(
                        plugin.getClass().getSimpleName(),
                        safeFunctionName(plugin),
                        "parent",
                        isBuiltIn,
                        PluginStatus.FAILED,
                        detail));
                if (popupHost != null) {
                    popupHost.writeStackTrace(WebViewer.class.getName(), ex);
                }
                continue;
            }
            if (policy == null) {
                policy = WebViewerPlugin.PopupPolicy.SHARED;
            }
            switch (policy) {
                case ISOLATED -> {
                    WebViewerPlugin popupInstance = createIsolatedPopupInstance(
                            popupHost, plugin, theme, isBuiltIn, popupRecords);
                    if (popupInstance != null) {
                        popupPlugins.add(popupInstance);
                        popupPluginNames.add(safeFunctionName(popupInstance));
                        createdPopupOwned.add(popupInstance);
                        if (popupInstance instanceof StageSettingsPlugin popupStage) {
                            createdPopupSettings = popupStage;
                        }
                    }
                }
                case SHARED -> {
                    String fn = safeFunctionName(plugin);
                    popupPlugins.add(plugin);
                    popupPluginNames.add(fn);
                    popupRecords.add(new PluginRecord(
                            plugin.getClass().getSimpleName(),
                            fn,
                            "parent",
                            isBuiltIn,
                            PluginStatus.LOADED,
                            "shared"));
                }
                case NONE -> popupRecords.add(new PluginRecord(
                        plugin.getClass().getSimpleName(),
                        safeFunctionName(plugin),
                        "parent",
                        isBuiltIn,
                        PluginStatus.SKIPPED_POPUP_DISABLED,
                        ""));
            }
        }
        boolean aborted;
        synchronized (pluginLock_) {
            aborted = cleanedUp.get();
            if (!aborted) {
                plugins_.addAll(popupPlugins);
                for (int i = 0, size = popupPlugins.size(); i < size; i++) {
                    String fn = popupPluginNames.get(i);
                    if (!fn.isEmpty()) {
                        pluginsByName_.putIfAbsent(fn, popupPlugins.get(i));
                    }
                }
                popupOwnedPlugins_.addAll(createdPopupOwned);
                records_.addAll(popupRecords);
                if (createdPopupSettings != null) {
                    popupStageSettings_ = createdPopupSettings;
                }
            }
        }
        if (aborted) {
            for (int index = createdPopupOwned.size() - 1; index >= 0; index--) {
                safeClosePlugin(popupHost, createdPopupOwned.get(index));
            }
        }
    }

    private static WebViewerPlugin createIsolatedPopupInstance(
            WebViewerPlugin popupHost,
            WebViewerPlugin parentPlugin,
            LadderTheme theme,
            boolean isBuiltIn,
            List<PluginRecord> popupRecords) {
        ClassLoader previousTccl = Thread.currentThread().getContextClassLoader();
        WebViewerPlugin popupInstance = null;
        boolean initializeAttempted = false;
        try {
            Thread.currentThread().setContextClassLoader(parentPlugin.getClass().getClassLoader());
            popupInstance = parentPlugin.createPopupInstance();
            if (popupInstance == null) {
                popupRecords.add(new PluginRecord(
                        parentPlugin.getClass().getSimpleName(),
                        safeFunctionName(parentPlugin),
                        "parent",
                        isBuiltIn,
                        PluginStatus.SKIPPED_POPUP_DISABLED,
                        ""));
                return null;
            }
            if (popupInstance instanceof StageSettingsPlugin popupStage) {
                popupStage.applyTheme(theme);
            }
            initializeAttempted = true;
            popupInstance.initialize(popupHost);
            popupRecords.add(new PluginRecord(
                    popupInstance.getClass().getSimpleName(),
                    safeFunctionName(popupInstance),
                    "popup",
                    isBuiltIn,
                    PluginStatus.LOADED,
                    "isolated"));
            return popupInstance;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            if (initializeAttempted && (popupInstance != null)) {
                safeClosePlugin(popupHost, popupInstance);
            }
            String detail = (ex.getMessage() != null) ? ex.getMessage() : ex.getClass().getSimpleName();
            popupRecords.add(new PluginRecord(
                    parentPlugin.getClass().getSimpleName(),
                    safeFunctionName(parentPlugin),
                    "popup",
                    isBuiltIn,
                    PluginStatus.FAILED,
                    detail));
            if (popupHost != null) {
                popupHost.writeStackTrace(WebViewer.class.getName(), ex);
            }
            return null;
        } finally {
            Thread.currentThread().setContextClassLoader(previousTccl);
        }
    }

    private static boolean isBuiltInPlugin(WebViewerPlugin plugin) {
        return (plugin instanceof StageSettingsPlugin)
                || (plugin instanceof ken.mizoguch.soem.SoemPlugin)
                || (plugin instanceof ken.mizoguch.ladders.LaddersPlugin)
                || (plugin instanceof ken.mizoguch.webviewer.dbg.Dbg);
    }

    /**
     * Loads trusted local external plugin JARs from {@code web/plugins/}. Code signing is not
     * enforced; symbolic links and paths escaping the plugin directory are ignored.
     */
    void loadExternalPlugins(WebViewerPlugin host, Path webPath, AtomicBoolean cleanedUp) throws IOException {
        if (webPath == null) {
            return;
        }
        Path pluginPath = webPath.resolve("plugins");
        if (!Files.isDirectory(pluginPath, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        Path canonicalPluginDir = pluginPath.toRealPath();
        Set<String> registeredNames = new HashSet<>();
        for (WebViewerPlugin plugin : snapshotPlugins()) {
            String fn = plugin.functionName();
            if ((fn != null) && !fn.isEmpty()) {
                registeredNames.add(fn);
            }
        }
        try (Stream<Path> pluginFiles = Files.list(pluginPath)) {
            pluginFiles
                    .filter((Path p) -> !Files.isSymbolicLink(p)
                            && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .filter((Path p) -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .filter((Path p) -> {
                        try {
                            return p.toRealPath().startsWith(canonicalPluginDir);
                        } catch (IOException ex) {
                            return false;
                        }
                    })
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
            ClassLoader parentLoader = SharedPluginLibraries.resolveParentClassLoader(
                    jarFile, getClass().getClassLoader());
            URLClassLoader loader = URLClassLoader.newInstance(
                    new URL[] { pluginFile.toUri().toURL() }, parentLoader);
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
                        if ((fn != null) && !fn.isEmpty()) {
                            pluginsByName_.putIfAbsent(fn, webViewerPlugin);
                        }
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

    WebViewerPlugin findPlugin(String functionName) {
        if ((functionName == null) || functionName.isBlank()) {
            return null;
        }
        String target = functionName.trim();
        synchronized (pluginLock_) {
            return pluginsByName_.get(target);
        }
    }

    List<WebViewerPlugin> snapshotOwnedPlugins() {
        synchronized (pluginLock_) {
            if (ownsPlugins_) {
                return plugins_.isEmpty() ? List.of() : new ArrayList<>(plugins_);
            }
            return popupOwnedPlugins_.isEmpty() ? List.of() : new ArrayList<>(popupOwnedPlugins_);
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

    void notifyPopupLanguageChanged(WebViewerPlugin host, Locale locale) {
        List<WebViewerPlugin> targets;
        synchronized (pluginLock_) {
            targets = new ArrayList<>(popupOwnedPlugins_);
            if ((popupStageSettings_ != null) && !containsIdentity(targets, popupStageSettings_)) {
                targets.add(popupStageSettings_);
            }
        }
        for (int index = 0, size = targets.size(); index < size; index++) {
            try {
                targets.get(index).onLanguageChanged(locale);
            } catch (Exception ex) {
                if (host != null) {
                    host.writeStackTrace(WebViewer.class.getName(), ex);
                }
            }
        }
    }

    void closeAll(WebViewerPlugin host) {
        List<WebViewerPlugin> pluginsToClose;
        List<URLClassLoader> loadersToClose;
        synchronized (pluginLock_) {
            if (ownsPlugins_) {
                pluginsToClose = new ArrayList<>(plugins_);
                ownsPlugins_ = false;
            } else {
                pluginsToClose = new ArrayList<>(popupOwnedPlugins_);
                if ((popupStageSettings_ != null) && !containsIdentity(pluginsToClose, popupStageSettings_)) {
                    pluginsToClose.add(popupStageSettings_);
                }
            }
            popupOwnedPlugins_.clear();
            popupStageSettings_ = null;
            plugins_.clear();
            pluginsByName_.clear();
            loadersToClose = new ArrayList<>(pluginLoaders_);
            pluginLoaders_.clear();
            records_.clear();
        }
        for (int index = pluginsToClose.size() - 1; index >= 0; index--) {
            safeClosePlugin(host, pluginsToClose.get(index));
        }
        // the plugins are closed : the jar files of the plugins can be released
        for (int index = loadersToClose.size() - 1; index >= 0; index--) {
            closePluginLoader(host, loadersToClose.get(index));
        }
    }

    private static boolean containsIdentity(List<WebViewerPlugin> list, WebViewerPlugin target) {
        for (int i = 0, size = list.size(); i < size; i++) {
            if (list.get(i) == target) {
                return true;
            }
        }
        return false;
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
            if (host != null) {
                host.writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
    }

    private static void closePluginLoader(WebViewerPlugin host, URLClassLoader loader) {
        try {
            loader.close();
        } catch (IOException ex) {
            if (host != null) {
                host.writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
    }
}
