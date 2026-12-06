/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.webviewer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.control.Alert;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.DecoTofu;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;

/**
 *
 * @author mizoguch-ken
 */
public class StageSettingsPlugin implements WebViewerPlugin {

    private static final String FUNCTION_NAME = "stage";
    private static volatile String cachedLicensesText_;

    private volatile WebViewerPlugin webViewer_;
    private volatile WebShellHost shellHost_;
    private volatile LadderTheme theme_ = LadderTheme.LIGHT;
    private volatile Stage stage_;
    private Alert licensesAlert_;
    private Alert versionAlert_;
    private final JsApi jsApi_ = new JsApi();

    /**
     * Restricted JavaScript API facade bound to {@code window.stage}.
     */
    public final class JsApi {

        private JsApi() {
        }

        public void showLicenses() {
            StageSettingsPlugin.this.showLicenses();
        }

        public void showVersion() {
            StageSettingsPlugin.this.showVersion();
        }

        public String getVersion() {
            return StageSettingsPlugin.this.getVersion();
        }

        public String getLanguage() {
            return StageSettingsPlugin.this.getLanguage();
        }

        public String getResolvedLanguage() {
            return StageSettingsPlugin.this.getResolvedLanguage();
        }

        public boolean setLanguage(String language) {
            return StageSettingsPlugin.this.setLanguage(language);
        }

        public Boolean isFullScreen() {
            return StageSettingsPlugin.this.isFullScreen();
        }

        public void setFullScreen(boolean state) {
            StageSettingsPlugin.this.setFullScreen(state);
        }

        public Boolean isIconified() {
            return StageSettingsPlugin.this.isIconified();
        }

        public void setIconified(boolean state) {
            StageSettingsPlugin.this.setIconified(state);
        }

        public Boolean isShowing() {
            return StageSettingsPlugin.this.isShowing();
        }

        public void show() {
            StageSettingsPlugin.this.show();
        }

        public void hide() {
            StageSettingsPlugin.this.hide();
        }

        public Boolean isFocused() {
            return StageSettingsPlugin.this.isFocused();
        }

        public void requestFocus() {
            StageSettingsPlugin.this.requestFocus();
        }

        public String getTitle() {
            return StageSettingsPlugin.this.getTitle();
        }

        public void setTitle(String title) {
            StageSettingsPlugin.this.setTitle(title);
        }

        public Double getWidth() {
            return StageSettingsPlugin.this.getWidth();
        }

        public void setWidth(double value) {
            StageSettingsPlugin.this.setWidth(value);
        }

        public Double getMinWidth() {
            return StageSettingsPlugin.this.getMinWidth();
        }

        public void setMinWidth(double value) {
            StageSettingsPlugin.this.setMinWidth(value);
        }

        public Double getMaxWidth() {
            return StageSettingsPlugin.this.getMaxWidth();
        }

        public void setMaxWidth(double value) {
            StageSettingsPlugin.this.setMaxWidth(value);
        }

        public Double getHeight() {
            return StageSettingsPlugin.this.getHeight();
        }

        public void setHeight(double value) {
            StageSettingsPlugin.this.setHeight(value);
        }

        public Double getMinHeight() {
            return StageSettingsPlugin.this.getMinHeight();
        }

        public void setMinHeight(double value) {
            StageSettingsPlugin.this.setMinHeight(value);
        }

        public Double getMaxHeight() {
            return StageSettingsPlugin.this.getMaxHeight();
        }

        public void setMaxHeight(double value) {
            StageSettingsPlugin.this.setMaxHeight(value);
        }

        public Double getOpacity() {
            return StageSettingsPlugin.this.getOpacity();
        }

        public void setOpacity(double value) {
            StageSettingsPlugin.this.setOpacity(value);
        }

        public Boolean isAlwaysOnTop() {
            return StageSettingsPlugin.this.isAlwaysOnTop();
        }

        public void setAlwaysOnTop(boolean state) {
            StageSettingsPlugin.this.setAlwaysOnTop(state);
        }

        public Boolean isMaximized() {
            return StageSettingsPlugin.this.isMaximized();
        }

        public void setMaximized(boolean state) {
            StageSettingsPlugin.this.setMaximized(state);
        }

        public Double getX() {
            return StageSettingsPlugin.this.getX();
        }

        public void setX(double value) {
            StageSettingsPlugin.this.setX(value);
        }

        public Double getY() {
            return StageSettingsPlugin.this.getY();
        }

        public void setY(double value) {
            StageSettingsPlugin.this.setY(value);
        }

        public void toBack() {
            StageSettingsPlugin.this.toBack();
        }

        public void toFront() {
            StageSettingsPlugin.this.toFront();
        }

        public String getTheme() {
            return StageSettingsPlugin.this.getTheme();
        }

        public boolean setTheme(String theme) {
            return StageSettingsPlugin.this.setTheme(theme);
        }

        public Double getZoom() {
            return StageSettingsPlugin.this.getZoom();
        }

        public void setZoom(double value) {
            StageSettingsPlugin.this.setZoom(value);
        }

        public void resetZoom() {
            StageSettingsPlugin.this.resetZoom();
        }

        public Boolean isToolbarVisible() {
            return StageSettingsPlugin.this.isToolbarVisible();
        }

        public void setToolbarVisible(boolean visible) {
            StageSettingsPlugin.this.setToolbarVisible(visible);
        }

        public Boolean isStatusBarVisible() {
            return StageSettingsPlugin.this.isStatusBarVisible();
        }

        public void setStatusBarVisible(boolean visible) {
            StageSettingsPlugin.this.setStatusBarVisible(visible);
        }

        public void reload() {
            StageSettingsPlugin.this.reload();
        }

        public void goHome() {
            StageSettingsPlugin.this.goHome();
        }

        public String getPlugins() {
            return StageSettingsPlugin.this.getPlugins();
        }
    }

    /**
     *
     */
    public StageSettingsPlugin() {
        stage_ = null;
    }

    void setShellHost(WebShellHost shellHost) {
        shellHost_ = shellHost;
    }

    void applyTheme(LadderTheme theme) {
        LadderTheme resolved = (theme != null) ? theme : LadderTheme.LIGHT;
        theme_ = resolved;
        runOnFx(() -> {
            if ((licensesAlert_ != null) && licensesAlert_.isShowing()) {
                LadderTheme.applyToScene(licensesAlert_.getDialogPane().getScene(), resolved);
            }
            if ((versionAlert_ != null) && versionAlert_.isShowing()) {
                LadderTheme.applyToScene(versionAlert_.getDialogPane().getScene(), resolved);
            }
        });
    }

    private LadderTheme activeTheme() {
        WebShellHost host = shellHost_;
        if ((host != null) && (host.currentTheme() != null)) {
            return host.currentTheme();
        }
        return theme_;
    }

    private static void runOnFx(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            try {
                Platform.runLater(action);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    static boolean isValidPositiveSize(double value) {
        return Double.isFinite(value) && (value > 0.0);
    }

    static boolean isValidNonNegativeSize(double value) {
        return Double.isFinite(value) && (value >= 0.0);
    }

    static double clampOpacity(double value) {
        return Math.clamp(value, 0.0, 1.0);
    }

    private void configureAlert(Alert alert, String titleKey) {
        Stage stage = stage_;
        if (stage != null) {
            alert.initOwner(stage);
        }
        List<Image> icons = icons();
        if ((icons != null) && !icons.isEmpty()) {
            ((Stage) alert.getDialogPane().getScene().getWindow()).getIcons().addAll(icons);
        }
        alert.setResizable(true);
        alert.setTitle(I18n.get(titleKey));
        LadderTheme.applyToScene(alert.getDialogPane().getScene(), activeTheme());
    }

    private String loadLicensesText() {
        String cached = cachedLicensesText_;
        if (cached != null) {
            return cached;
        }
        StringBuilder stringBuilder = new StringBuilder();
        try (InputStream licenseStream = this.getClass().getClassLoader().getResourceAsStream("LICENSES")) {
            if (licenseStream != null) {
                try (BufferedReader bufferedReader = new BufferedReader(
                        new InputStreamReader(licenseStream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = bufferedReader.readLine()) != null) {
                        stringBuilder.append(line).append('\n');
                    }
                }
                String loaded = stringBuilder.toString();
                cachedLicensesText_ = loaded;
                return loaded;
            }
            write(StageSettingsPlugin.class.getName(), I18n.get("log.stage.licensesNotFound"), true);
        } catch (IOException ex) {
            writeStackTrace(StageSettingsPlugin.class.getName(), ex);
        }
        return "";
    }

    /**
     *
     */
    public void showLicenses() {
        runOnFx(() -> {
            if ((licensesAlert_ != null) && licensesAlert_.isShowing()) {
                licensesAlert_.setTitle(I18n.get("stage.licenses.title"));
                Stage alertStage = (Stage) licensesAlert_.getDialogPane().getScene().getWindow();
                if (alertStage != null) {
                    alertStage.toFront();
                    alertStage.requestFocus();
                }
                return;
            }
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            TextArea textArea = new TextArea(loadLicensesText());

            configureAlert(alert, "stage.licenses.title");
            alert.getDialogPane().setHeaderText(null);
            textArea.setEditable(false);
            textArea.setWrapText(true);
            alert.getDialogPane().setContent(textArea);
            alert.setOnHidden(event -> licensesAlert_ = null);
            licensesAlert_ = alert;
            alert.show();
        });
    }

    /**
     *
     */
    public void showVersion() {
        runOnFx(() -> {
            String version = I18n.get("stage.version.content", getVersion());
            if ((versionAlert_ != null) && versionAlert_.isShowing()) {
                versionAlert_.setTitle(I18n.get("stage.version.title"));
                versionAlert_.setContentText(version);
                Stage alertStage = (Stage) versionAlert_.getDialogPane().getScene().getWindow();
                if (alertStage != null) {
                    alertStage.toFront();
                    alertStage.requestFocus();
                }
                return;
            }
            Alert alert = new Alert(Alert.AlertType.INFORMATION);

            configureAlert(alert, "stage.version.title");
            alert.setHeaderText("DecoTofu");
            alert.setContentText(version);
            alert.setOnHidden(event -> versionAlert_ = null);
            versionAlert_ = alert;
            alert.show();
        });
    }

    public String getVersion() {
        String implVersion = DecoTofu.class.getPackage().getImplementationVersion();
        return (implVersion != null) ? implVersion : "unknown";
    }

    public String getLanguage() {
        return I18n.getLanguageSetting();
    }

    public String getResolvedLanguage() {
        return I18n.getResolvedLanguage();
    }

    public boolean setLanguage(String language) {
        return I18n.setLanguage(language);
    }

    public Boolean isFullScreen() {
        Stage stage = stage_;
        return (stage != null) ? stage.isFullScreen() : null;
    }

    public void setFullScreen(boolean state) {
        Stage stage = stage_;
        if (stage != null) {
            runOnFx(() -> stage.setFullScreen(state));
        }
    }

    public Boolean isIconified() {
        Stage stage = stage_;
        return (stage != null) ? stage.isIconified() : null;
    }

    public void setIconified(boolean state) {
        Stage stage = stage_;
        if (stage != null) {
            runOnFx(() -> stage.setIconified(state));
        }
    }

    /**
     *
     * @return
     */
    public Boolean isShowing() {
        Stage stage = stage_;
        return (stage != null) ? stage.isShowing() : null;
    }

    /**
     *
     */
    public void show() {
        Stage stage = stage_;
        if (stage != null) {
            runOnFx(stage::show);
        }
    }

    /**
     *
     */
    public void hide() {
        Stage stage = stage_;
        if (stage != null) {
            runOnFx(stage::hide);
        }
    }

    /**
     *
     * @return
     */
    public Boolean isFocused() {
        Stage stage = stage_;
        return (stage != null) ? stage.isFocused() : null;
    }

    /**
     *
     */
    public void requestFocus() {
        Stage stage = stage_;
        if (stage != null) {
            runOnFx(stage::requestFocus);
        }
    }

    /**
     *
     * @return
     */
    public String getTitle() {
        Stage stage = stage_;
        return (stage != null) ? stage.getTitle() : null;
    }

    /**
     *
     * @param title
     */
    public void setTitle(String title) {
        Stage stage = stage_;
        if (stage != null) {
            runOnFx(() -> stage.setTitle(title));
        }
    }

    /**
     *
     * @return
     */
    public Double getWidth() {
        Stage stage = stage_;
        return (stage != null) ? stage.getWidth() : null;
    }

    /**
     *
     * @param value
     */
    public void setWidth(double value) {
        Stage stage = stage_;
        if ((stage != null) && isValidPositiveSize(value)) {
            runOnFx(() -> stage.setWidth(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getMinWidth() {
        Stage stage = stage_;
        return (stage != null) ? stage.getMinWidth() : null;
    }

    /**
     *
     * @param value
     */
    public void setMinWidth(double value) {
        Stage stage = stage_;
        if ((stage != null) && isValidNonNegativeSize(value)) {
            runOnFx(() -> stage.setMinWidth(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getMaxWidth() {
        Stage stage = stage_;
        return (stage != null) ? stage.getMaxWidth() : null;
    }

    /**
     *
     * @param value
     */
    public void setMaxWidth(double value) {
        Stage stage = stage_;
        if ((stage != null) && isValidNonNegativeSize(value)) {
            runOnFx(() -> stage.setMaxWidth(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getHeight() {
        Stage stage = stage_;
        return (stage != null) ? stage.getHeight() : null;
    }

    /**
     *
     * @param value
     */
    public void setHeight(double value) {
        Stage stage = stage_;
        if ((stage != null) && isValidPositiveSize(value)) {
            runOnFx(() -> stage.setHeight(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getMinHeight() {
        Stage stage = stage_;
        return (stage != null) ? stage.getMinHeight() : null;
    }

    /**
     *
     * @param value
     */
    public void setMinHeight(double value) {
        Stage stage = stage_;
        if ((stage != null) && isValidNonNegativeSize(value)) {
            runOnFx(() -> stage.setMinHeight(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getMaxHeight() {
        Stage stage = stage_;
        return (stage != null) ? stage.getMaxHeight() : null;
    }

    /**
     *
     * @param value
     */
    public void setMaxHeight(double value) {
        Stage stage = stage_;
        if ((stage != null) && isValidNonNegativeSize(value)) {
            runOnFx(() -> stage.setMaxHeight(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getOpacity() {
        Stage stage = stage_;
        return (stage != null) ? stage.getOpacity() : null;
    }

    /**
     *
     * @param value
     */
    public void setOpacity(double value) {
        Stage stage = stage_;
        if ((stage != null) && Double.isFinite(value)) {
            double clamped = clampOpacity(value);
            runOnFx(() -> stage.setOpacity(clamped));
        }
    }

    /**
     *
     * @return
     */
    public Boolean isAlwaysOnTop() {
        Stage stage = stage_;
        return (stage != null) ? stage.isAlwaysOnTop() : null;
    }

    /**
     *
     * @param state
     */
    public void setAlwaysOnTop(boolean state) {
        Stage stage = stage_;
        if (stage != null) {
            runOnFx(() -> stage.setAlwaysOnTop(state));
        }
    }

    /**
     *
     * @return
     */
    public Boolean isMaximized() {
        Stage stage = stage_;
        return (stage != null) ? stage.isMaximized() : null;
    }

    /**
     *
     * @param state
     */
    public void setMaximized(boolean state) {
        Stage stage = stage_;
        if (stage != null) {
            runOnFx(() -> stage.setMaximized(state));
        }
    }

    /**
     *
     * @return
     */
    public Double getX() {
        Stage stage = stage_;
        return (stage != null) ? stage.getX() : null;
    }

    /**
     *
     * @param value
     */
    public void setX(double value) {
        Stage stage = stage_;
        if ((stage != null) && Double.isFinite(value)) {
            runOnFx(() -> stage.setX(value));
        }
    }

    /**
     *
     * @return
     */
    public Double getY() {
        Stage stage = stage_;
        return (stage != null) ? stage.getY() : null;
    }

    /**
     *
     * @param value
     */
    public void setY(double value) {
        Stage stage = stage_;
        if ((stage != null) && Double.isFinite(value)) {
            runOnFx(() -> stage.setY(value));
        }
    }

    /**
     *
     */
    public void toBack() {
        Stage stage = stage_;
        if (stage != null) {
            runOnFx(stage::toBack);
        }
    }

    /**
     *
     */
    public void toFront() {
        Stage stage = stage_;
        if (stage != null) {
            runOnFx(stage::toFront);
        }
    }

    public String getTheme() {
        WebShellHost host = shellHost_;
        return (host != null) ? host.getTheme() : theme_.id();
    }

    public boolean setTheme(String theme) {
        if (theme == null) {
            return false;
        }
        String norm = theme.trim().toLowerCase(Locale.ROOT);
        LadderTheme parsed;
        if ("light".equals(norm)) {
            parsed = LadderTheme.LIGHT;
        } else if ("dark".equals(norm)) {
            parsed = LadderTheme.DARK;
        } else {
            return false;
        }
        WebShellHost host = shellHost_;
        if (host != null) {
            return host.setTheme(parsed.id());
        }
        applyTheme(parsed);
        WebViewerPlugin viewer = webViewer_;
        if (viewer instanceof WebViewer webViewer) {
            runOnFx(() -> webViewer.setTheme(parsed));
        }
        return true;
    }

    public Double getZoom() {
        WebShellHost host = shellHost_;
        return (host != null) ? host.getZoom() : null;
    }

    public void setZoom(double value) {
        WebShellHost host = shellHost_;
        if ((host != null) && Double.isFinite(value)) {
            host.setZoom(WebSettingsStore.clampZoom(value));
        }
    }

    public void resetZoom() {
        setZoom(WebSettingsStore.DEFAULT_ZOOM);
    }

    public Boolean isToolbarVisible() {
        WebShellHost host = shellHost_;
        return (host != null) ? host.isToolbarVisible() : null;
    }

    public void setToolbarVisible(boolean visible) {
        WebShellHost host = shellHost_;
        if (host != null) {
            host.setToolbarVisible(visible);
        }
    }

    public Boolean isStatusBarVisible() {
        WebShellHost host = shellHost_;
        return (host != null) ? host.isStatusBarVisible() : null;
    }

    public void setStatusBarVisible(boolean visible) {
        WebShellHost host = shellHost_;
        if (host != null) {
            host.setStatusBarVisible(visible);
        }
    }

    public void reload() {
        WebShellHost host = shellHost_;
        if (host != null) {
            host.reload();
            return;
        }
        WebViewerPlugin viewer = webViewer_;
        if (viewer != null) {
            WebEngine engine = viewer.webEngine();
            if (engine != null) {
                runOnFx(engine::reload);
            }
        }
    }

    public void goHome() {
        WebShellHost host = shellHost_;
        if (host != null) {
            host.goHome();
        }
    }

    public String getPlugins() {
        WebShellHost host = shellHost_;
        return (host != null) ? host.getPluginsJson() : "[]";
    }

    @Override
    public Object jsApi() {
        return jsApi_;
    }

    @Override
    public PopupPolicy popupPolicy() {
        return PopupPolicy.ISOLATED;
    }

    @Override
    public WebViewerPlugin createPopupInstance() {
        return new StageSettingsPlugin();
    }

    @Override
    public void initialize(WebViewerPlugin webViewer) {
        webViewer_ = webViewer;
        stage_ = (webViewer != null) ? webViewer.stage() : null;
    }

    @Override
    public String functionName() {
        return FUNCTION_NAME;
    }

    @Override
    public void state(Worker.State state) {
    }

    @Override
    public void close() {
        // The window is closed by its own close request handler. Closing the stage from
        // here would re-enter the close request of the window that is already closing.
    }

    @Override
    public Stage stage() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.stage() : null;
    }

    @Override
    public List<Image> icons() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.icons() : null;
    }

    @Override
    public WebEngine webEngine() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.webEngine() : null;
    }

    @Override
    public Path webPath() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.webPath() : null;
    }

    @Override
    public Locale locale() {
        WebViewerPlugin viewer = webViewer_;
        return (viewer != null) ? viewer.locale() : I18n.getLocale();
    }

    @Override
    public void onLanguageChanged(Locale locale) {
        Locale target = (locale != null) ? locale : I18n.getLocale();
        runOnFx(() -> {
            if ((licensesAlert_ != null) && licensesAlert_.isShowing()) {
                licensesAlert_.setTitle(I18n.get(target, "stage.licenses.title"));
            }
            if ((versionAlert_ != null) && versionAlert_.isShowing()) {
                versionAlert_.setTitle(I18n.get(target, "stage.version.title"));
                versionAlert_.setContentText(I18n.get(target, "stage.version.content", getVersion()));
            }
        });
    }

    @Override
    public void writeStackTrace(String name, Throwable throwable) {
        WebViewerPlugin viewer = webViewer_;
        if (viewer != null) {
            viewer.writeStackTrace(name, throwable);
        } else {
            Console.writeStackTrace(name, throwable);
        }
    }

    @Override
    public void write(String name, String msg, boolean err) {
        WebViewerPlugin viewer = webViewer_;
        if (viewer != null) {
            viewer.write(name, msg, err);
        } else {
            Console.write(name, msg, err);
        }
    }
}
