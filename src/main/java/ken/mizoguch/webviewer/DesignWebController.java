/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.webviewer;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.concurrent.Worker;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.web.WebView;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.WindowEvent;
import ken.mizoguch.console.Console;
import ken.mizoguch.console.ConsoleViewerWindow;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.decotofu.PathResolver;
import ken.mizoguch.decotofu.ShutdownHook;
import ken.mizoguch.ladders.DesignLaddersController;
import ken.mizoguch.ladders.LadderStatus;
import ken.mizoguch.ladders.LadderTheme;
import ken.mizoguch.ladders.Ladders;
import ken.mizoguch.ladders.LaddersPlugin;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.soem.SoemPlugin;
import ken.mizoguch.webviewer.dbg.Dbg;

/**
 * FXML Controller class
 *
 * @author mizoguch-ken
 */
public class DesignWebController implements Initializable {

    public DesignWebController() {
    }

    @FXML
    private VBox paneRoot;
    @FXML
    private ToolBar webToolBar;
    @FXML
    private Button btnBack;
    @FXML
    private Button btnForward;
    @FXML
    private Button btnReloadStop;
    @FXML
    private Button btnHome;
    @FXML
    private Button btnOpenFile;
    @FXML
    private Button btnLadders;
    @FXML
    private Button btnSoem;
    @FXML
    private Button btnConsole;
    @FXML
    private Button btnDevTools;
    @FXML
    private Button btnPlugins;
    @FXML
    private Button btnZoomOut;
    @FXML
    private Button btnZoomReset;
    @FXML
    private Button btnZoomIn;
    @FXML
    private Button btnTheme;
    @FXML
    private MenuButton menuLanguage;
    @FXML
    private RadioMenuItem menuLangAuto;
    @FXML
    private RadioMenuItem menuLangEn;
    @FXML
    private RadioMenuItem menuLangJa;
    @FXML
    private MenuButton menuMore;
    @FXML
    private CheckMenuItem menuShowToolbar;
    @FXML
    private CheckMenuItem menuShowStatusBar;
    @FXML
    private MenuItem menuFindInPage;
    @FXML
    private MenuItem menuDevTools;
    @FXML
    private CheckMenuItem menuFullScreen;
    @FXML
    private MenuItem menuOpenLocalPage;
    @FXML
    private MenuItem menuTrustedOrigins;
    @FXML
    private MenuItem menuDownloadSettings;
    @FXML
    private MenuItem menuLicenses;
    @FXML
    private MenuItem menuVersion;
    @FXML
    private ProgressBar progressLoad;
    @FXML
    private HBox boxUntrustedBanner;
    @FXML
    private Label lblUntrustedBanner;
    @FXML
    private Button btnBannerTrust;
    @FXML
    private Button btnBannerHome;
    @FXML
    private HBox boxFindBar;
    @FXML
    private TextField txtFind;
    @FXML
    private Button btnFindPrev;
    @FXML
    private Button btnFindNext;
    @FXML
    private Label lblFindStatus;
    @FXML
    private Button btnFindClose;
    @FXML
    private WebView webView;
    @FXML
    private HBox webStatusBar;
    @FXML
    private Label lblTrustBadge;
    @FXML
    private Label lblStatusLocation;
    @FXML
    private Label lblLadderStatus;
    @FXML
    private Label lblZoomStatus;

    private StageSettingsPlugin stageSettingsPlugin_;
    private Soem soem_;
    private SoemPlugin soemPlugin_;
    private volatile Ladders ladders_;
    private volatile DesignLaddersController laddersController_;
    private LaddersPlugin laddersPlugin_;
    private Dbg dbgPlugin_;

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
    private volatile Consumer<Console.LogEntry> consoleListener_;

    private volatile LadderTheme currentTheme_ = LadderTheme.LIGHT;
    private volatile double currentZoom_ = WebSettingsStore.DEFAULT_ZOOM;
    private volatile boolean toolbarVisible_ = true;
    private volatile boolean statusBarVisible_ = true;
    private volatile LadderStatus currentLadderStatus_ = LadderStatus.STOPPED;
    private final AtomicInteger unreadConsoleErrors_ = new AtomicInteger(0);
    private String hoverStatusText_ = "";
    private ToggleGroup languageToggleGroup_;
    private final List<String> trustedOrigins_ = new ArrayList<>();
    private volatile WebPdfViewerWindow pdfViewerWindow_;
    private volatile WebDownloadSupport.DownloadMode downloadMode_ = WebDownloadSupport.DownloadMode.ASK;
    private volatile String downloadDir_ = "";
    private WebDownloadBar downloadBar_;
    private WebDownloadManager downloadManager_;

    private static final DateTimeFormatter LOG_FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    static String buildDefaultIndexHtml(LadderTheme theme) {
        boolean dark = (theme == LadderTheme.DARK);
        String bg = dark ? "#151a20" : "#f8fafc";
        String fg = dark ? "#e2e8f0" : "#0f172a";
        String cardBg = dark ? "#1e242b" : "#ffffff";
        String cardBorder = dark ? "#334155" : "#cbd5e1";
        String subFg = dark ? "#94a3b8" : "#475569";
        String hintFg = dark ? "#64748b" : "#64748b";
        String btnBg = dark ? "#242c35" : "#ffffff";
        String btnBorder = dark ? "#334155" : "#cbd5e1";
        String primaryBg = dark ? "#3b82f6" : "#2563eb";
        String codeBg = dark ? "#0f172a" : "#f1f5f9";

        return """
                <!DOCTYPE html>
                <html>
                <head>
                \t<meta http-equiv="X-UA-Compatible" content="IE=edge">
                \t<meta charset="utf-8">
                \t<title>DecoTofu</title>
                \t<meta name="description" content="DecoTofu Integrated Control &amp; HMI Platform">
                \t<meta name="author" content="">
                \t<meta name="viewport" content="width=device-width, initial-scale=1">
                \t<style>
                \t\t:root { --bg: %s; --fg: %s; --card: %s; --border: %s; --sub: %s; --hint: %s; --btn: %s; --btn-border: %s; --primary: %s; --code: %s; }
                \t\tbody { font-family: system-ui, -apple-system, sans-serif; margin: 0; padding: 28px; background: var(--bg); color: var(--fg); transition: background 0.15s, color 0.15s; }
                \t\t.card { max-width: 600px; margin: 20px auto; background: var(--card); border: 1px solid var(--border); border-radius: 8px; padding: 24px; box-shadow: 0 2px 10px rgba(15, 23, 42, 0.10); }
                \t\th1 { margin: 0 0 8px; font-size: 20px; }
                \t\tp { margin: 0 0 18px; color: var(--sub); font-size: 13px; line-height: 1.55; }
                \t\tcode { background: var(--code); padding: 1px 5px; border-radius: 4px; font-size: 12px; }
                \t\t.actions { display: flex; flex-wrap: wrap; gap: 8px; }
                \t\tbutton { padding: 7px 13px; border: 1px solid var(--btn-border); border-radius: 5px; background: var(--btn); color: var(--fg); cursor: pointer; font-size: 13px; }
                \t\tbutton.primary { background: var(--primary); border-color: var(--primary); color: #ffffff; }
                \t\tbutton:hover { opacity: 0.9; }
                \t\t.hint { margin-top: 16px; font-size: 12px; color: var(--hint); line-height: 1.5; }
                \t</style>
                </head>
                <body>
                \t<div class="card">
                \t\t<h1>DecoTofu</h1>
                \t\t<p id="welcomeText">Welcome to DecoTofu. Open the Ladder Editor or place your custom HMI inside <code>web/index.html</code>.</p>
                \t\t<div class="actions">
                \t\t\t<button id="btnOpenLadders" class="primary" onclick="if (window.ladders) { ladders.show(); ladders.requestFocus(); }">Open Ladder Editor</button>
                \t\t\t<button onclick="if (window.stage) stage.showVersion();">Version</button>
                \t\t\t<button onclick="if (window.stage) stage.showLicenses();">Licenses</button>
                \t\t\t<button onclick="if (window.stage) stage.setTheme(stage.getTheme() === 'dark' ? 'light' : 'dark');">Theme</button>
                \t\t\t<button onclick="if (window.stage) { stage.setLanguage('en'); syncLocale(); }">EN</button>
                \t\t\t<button onclick="if (window.stage) { stage.setLanguage('ja'); syncLocale(); }">日本語</button>
                \t\t</div>
                \t\t<div id="hintText" class="hint">Shortcuts: F5 / Ctrl+R = Reload, Ctrl+F = Find, F12 = DevTools, Ctrl+Shift+B = Toolbar, Ctrl+Shift+L = Ladders, Ctrl+Shift+M = SOEM, Ctrl+Shift+C = Console</div>
                \t</div>
                \t<script>
                \t\tfunction syncLocale() {
                \t\t\tif (!window.stage) return;
                \t\t\tvar ja = stage.getResolvedLanguage() === 'ja';
                \t\t\tdocument.getElementById('welcomeText').innerHTML = ja
                \t\t\t\t? 'DecoTofu へようこそ。ラダーエディタを開くか、<code>web/index.html</code> にカスタム HMI を配置してください。'
                \t\t\t\t: 'Welcome to DecoTofu. Open the Ladder Editor or place your custom HMI inside <code>web/index.html</code>.';
                \t\t\tdocument.getElementById('btnOpenLadders').textContent = ja ? 'ラダーエディタを開く' : 'Open Ladder Editor';
                \t\t}
                \t\tfunction setup() { syncLocale(); }
                \t</script>
                </body>
                </html>""".formatted(bg, fg, cardBg, cardBorder, subFg, hintFg, btnBg, btnBorder, primaryBg, codeBg);
    }

    // stage settings
    private final class StageSettings {

        private volatile boolean bExit;
        private volatile boolean stageMaximized;
        private volatile double stageWidth, stageHeight;
        private volatile double stageX = Double.NaN, stageY = Double.NaN;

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

        public double getStageX() {
            return stageX;
        }

        public void setStageX(double value, boolean update) {
            if (!Double.isFinite(value)) {
                return;
            }
            stageX = value;
            if (update) {
                runOnFx(() -> {
                    if ((stage_ != null) && !stageMaximized) {
                        stage_.setX(stageX);
                    }
                });
            }
        }

        public double getStageY() {
            return stageY;
        }

        public void setStageY(double value, boolean update) {
            if (!Double.isFinite(value)) {
                return;
            }
            stageY = value;
            if (update) {
                runOnFx(() -> {
                    if ((stage_ != null) && !stageMaximized) {
                        stage_.setY(stageY);
                    }
                });
            }
        }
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

    static boolean isValidStageDimension(double value) {
        return WebSettingsStore.isValidStageDimension(value);
    }

    static boolean isVisibleOnAnyScreen(double x, double y, double width, double height) {
        return WebSettingsStore.isVisibleOnAnyScreen(x, y, width, height);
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
        stage_.fullScreenProperty()
                .addListener((ObservableValue<? extends Boolean> observable, Boolean oldValue, Boolean newValue) -> {
                    if ((menuFullScreen != null) && (newValue != null)) {
                        menuFullScreen.setSelected(newValue);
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
        stage_.xProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings_.isStageMaximized() && !stage_.isMaximized()
                            && !stage_.isFullScreen() && !stage_.isIconified()) {
                        double x = stage_.getX();
                        if (Double.isFinite(x)) {
                            stageSettings_.setStageX(x, false);
                        }
                    }
                });
        stage_.yProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings_.isStageMaximized() && !stage_.isMaximized()
                            && !stage_.isFullScreen() && !stage_.isIconified()) {
                        double y = stage_.getY();
                        if (Double.isFinite(y)) {
                            stageSettings_.setStageY(y, false);
                        }
                    }
                });
        if (webView != null) {
            webView.addEventFilter(ScrollEvent.SCROLL, (ScrollEvent event) -> {
                if (event.isShortcutDown() && (event.getDeltaY() != 0.0)) {
                    double delta = (event.getDeltaY() > 0.0)
                            ? WebSettingsStore.ZOOM_STEP
                            : -WebSettingsStore.ZOOM_STEP;
                    applyZoom(currentZoom_ + delta, true);
                    event.consume();
                }
            });
        }
        Scene scene = stage_.getScene();
        if (scene != null) {
            scene.addEventFilter(KeyEvent.KEY_PRESSED, this::handleSceneKeyPressed);
        }
    }

    static boolean shouldDeferShortcutToEditor(
            KeyCode code,
            boolean shortcutDown,
            boolean shiftDown,
            boolean altDown,
            boolean editorFocused) {
        return editorFocused
                && shortcutDown
                && !shiftDown
                && !altDown
                && ((code == KeyCode.F) || (code == KeyCode.R));
    }

    private void handleSceneKeyPressed(KeyEvent event) {
        KeyCode code = event.getCode();
        if (code == KeyCode.F5) {
            if (webViewer_ != null) {
                webViewer_.reload();
                event.consume();
            }
        } else if (code == KeyCode.F11) {
            if (stage_ != null) {
                stage_.setFullScreen(!stage_.isFullScreen());
                event.consume();
            }
        } else if (code == KeyCode.F12) {
            toggleDevTools();
            event.consume();
        } else if (code == KeyCode.ESCAPE) {
            if ((boxFindBar != null) && boxFindBar.isVisible()) {
                hideFindBar();
                event.consume();
            } else if ((webViewer_ != null) && webViewer_.isLoading()) {
                webViewer_.stopLoading();
                event.consume();
            }
        } else if (event.isAltDown() && !event.isShortcutDown() && !event.isShiftDown()) {
            if (code == KeyCode.LEFT) {
                if (webViewer_ != null) {
                    webViewer_.goBack();
                    event.consume();
                }
            } else if ((code == KeyCode.RIGHT) && (webViewer_ != null)) {
                if (webViewer_.canGoForward()) {
                    webViewer_.goForward();
                }
                event.consume();
            } else if ((code == KeyCode.HOME) && (webViewer_ != null)) {
                webViewer_.goHome();
                event.consume();
            }
        } else if (event.isShortcutDown() && !event.isAltDown()) {
            if (event.isShiftDown()) {
                if (code == KeyCode.L) {
                    showLaddersWindow();
                    event.consume();
                } else if (code == KeyCode.M) {
                    showSoemMonitorWindow();
                    event.consume();
                } else if (code == KeyCode.C) {
                    openConsoleViewer();
                    event.consume();
                } else if (code == KeyCode.B) {
                    setToolbarVisible(!toolbarVisible_, true);
                    event.consume();
                } else if (code == KeyCode.I) {
                    toggleDevTools();
                    event.consume();
                } else if ((code == KeyCode.EQUALS) || (code == KeyCode.PLUS)) {
                    zoomInShell();
                    event.consume();
                }
            } else {
                if (((code == KeyCode.F) || (code == KeyCode.R))
                        && (webView != null) && webView.isFocused()
                        && (webViewer_ != null)
                        && shouldDeferShortcutToEditor(code, true, false, false, webViewer_.isEditorFocused())) {
                    return;
                }
                if (code == KeyCode.R) {
                    if (webViewer_ != null) {
                        webViewer_.reload();
                        event.consume();
                    }
                } else if (code == KeyCode.F) {
                    showFindBar();
                    event.consume();
                } else if ((code == KeyCode.EQUALS) || (code == KeyCode.PLUS) || (code == KeyCode.ADD)) {
                    zoomInShell();
                    event.consume();
                } else if ((code == KeyCode.MINUS) || (code == KeyCode.SUBTRACT)) {
                    zoomOutShell();
                    event.consume();
                } else if ((code == KeyCode.DIGIT0) || (code == KeyCode.NUMPAD0)) {
                    resetZoomShell();
                    event.consume();
                }
            }
        }
    }

    private void initShellControls() {
        languageToggleGroup_ = new ToggleGroup();
        if (menuLangAuto != null) {
            menuLangAuto.setToggleGroup(languageToggleGroup_);
            menuLangAuto.setOnAction(e -> I18n.setLanguage(I18n.LANG_AUTO));
        }
        if (menuLangEn != null) {
            menuLangEn.setToggleGroup(languageToggleGroup_);
            menuLangEn.setOnAction(e -> I18n.setLanguage(I18n.LANG_EN));
        }
        if (menuLangJa != null) {
            menuLangJa.setToggleGroup(languageToggleGroup_);
            menuLangJa.setOnAction(e -> I18n.setLanguage(I18n.LANG_JA));
        }

        if (btnBack != null) {
            btnBack.setOnAction(e -> {
                if (webViewer_ != null) {
                    webViewer_.goBack();
                }
            });
        }
        if (btnForward != null) {
            btnForward.setOnAction(e -> {
                if ((webViewer_ != null) && webViewer_.canGoForward()) {
                    webViewer_.goForward();
                }
            });
        }
        if (btnReloadStop != null) {
            btnReloadStop.setOnAction(e -> {
                WebViewer viewer = webViewer_;
                if (viewer == null) {
                    return;
                }
                if (viewer.isLoading()) {
                    viewer.stopLoading();
                } else {
                    viewer.reload();
                }
            });
        }
        if (btnHome != null) {
            btnHome.setOnAction(e -> {
                if (webViewer_ != null) {
                    webViewer_.goHome();
                }
            });
        }
        if (btnBannerTrust != null) {
            btnBannerTrust.setOnAction(e -> trustCurrentOrigin());
        }
        if (btnBannerHome != null) {
            btnBannerHome.setOnAction(e -> {
                if (webViewer_ != null) {
                    webViewer_.goHome();
                }
            });
        }
        if (btnOpenFile != null) {
            btnOpenFile.setOnAction(e -> openLocalPage());
        }
        if (menuOpenLocalPage != null) {
            menuOpenLocalPage.setOnAction(e -> openLocalPage());
        }
        if (menuTrustedOrigins != null) {
            menuTrustedOrigins.setOnAction(e -> showTrustedOriginsDialog());
        }
        if (menuDownloadSettings != null) {
            menuDownloadSettings.setOnAction(e -> showDownloadSettingsDialog());
        }
        if (lblTrustBadge != null) {
            if (!lblTrustBadge.getStyleClass().contains("web-status-clickable")) {
                lblTrustBadge.getStyleClass().add("web-status-clickable");
            }
            lblTrustBadge.setOnMouseClicked(e -> showTrustedOriginsDialog());
        }
        if (btnLadders != null) {
            btnLadders.setOnAction(e -> showLaddersWindow());
        }
        if (lblLadderStatus != null) {
            lblLadderStatus.setOnMouseClicked(e -> showLaddersWindow());
        }
        if (btnSoem != null) {
            btnSoem.setOnAction(e -> showSoemMonitorWindow());
        }
        if (btnConsole != null) {
            btnConsole.setOnAction(e -> openConsoleViewer());
        }
        if (btnDevTools != null) {
            btnDevTools.setOnAction(e -> openDevTools());
        }
        if (btnPlugins != null) {
            btnPlugins.setOnAction(e -> showPluginsWindow());
        }
        if (btnZoomOut != null) {
            btnZoomOut.setOnAction(e -> zoomOutShell());
        }
        if (btnZoomIn != null) {
            btnZoomIn.setOnAction(e -> zoomInShell());
        }
        if (btnZoomReset != null) {
            btnZoomReset.setOnAction(e -> resetZoomShell());
        }
        if (lblZoomStatus != null) {
            lblZoomStatus.setOnMouseClicked(e -> resetZoomShell());
        }
        if (btnTheme != null) {
            btnTheme.setOnAction(e -> applyTheme(
                    (currentTheme_ == LadderTheme.DARK) ? LadderTheme.LIGHT : LadderTheme.DARK, true));
        }
        if (menuShowToolbar != null) {
            menuShowToolbar.setOnAction(e -> setToolbarVisible(menuShowToolbar.isSelected(), true));
        }
        if (menuShowStatusBar != null) {
            menuShowStatusBar.setOnAction(e -> setStatusBarVisible(menuShowStatusBar.isSelected(), true));
        }
        if (menuFindInPage != null) {
            menuFindInPage.setOnAction(e -> showFindBar());
        }
        if (menuDevTools != null) {
            menuDevTools.setOnAction(e -> openDevTools());
        }
        if (menuFullScreen != null) {
            menuFullScreen.setOnAction(e -> {
                if (stage_ != null) {
                    stage_.setFullScreen(menuFullScreen.isSelected());
                }
            });
        }
        if (menuLicenses != null) {
            menuLicenses.setOnAction(e -> {
                if (stageSettingsPlugin_ != null) {
                    stageSettingsPlugin_.showLicenses();
                }
            });
        }
        if (menuVersion != null) {
            menuVersion.setOnAction(e -> {
                if (stageSettingsPlugin_ != null) {
                    stageSettingsPlugin_.showVersion();
                }
            });
        }

        if (txtFind != null) {
            txtFind.textProperty().addListener((obs, o, n) -> {
                if (lblFindStatus != null) {
                    lblFindStatus.setText("");
                }
            });
            txtFind.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) {
                    performFind(e.isShiftDown());
                    e.consume();
                } else if (e.getCode() == KeyCode.ESCAPE) {
                    hideFindBar();
                    e.consume();
                }
            });
        }
        if (btnFindNext != null) {
            btnFindNext.setOnAction(e -> performFind(false));
        }
        if (btnFindPrev != null) {
            btnFindPrev.setOnAction(e -> performFind(true));
        }
        if (btnFindClose != null) {
            btnFindClose.setOnAction(e -> hideFindBar());
        }
    }

    private void showLaddersWindow() {
        LaddersPlugin lp = laddersPlugin_;
        if (lp != null) {
            lp.show();
            lp.requestFocus();
        }
    }

    private void showSoemMonitorWindow() {
        DesignLaddersController lc = laddersController_;
        if (lc != null) {
            lc.showSoemMonitor(stage_);
        }
    }

    private void openConsoleViewer() {
        unreadConsoleErrors_.set(0);
        updateConsoleButtonBadge();
        DesignLaddersController lc = laddersController_;
        String cssUrl = (lc != null) ? lc.getThemeStylesheetUrl()
                : LadderTheme.resolveStylesheetUrl(currentTheme_);
        ConsoleViewerWindow.show(stage_, icons_, cssUrl);
    }

    private Dbg activeDbg() {
        WebViewer viewer = webViewer_;
        if ((viewer != null) && (viewer.findPlugin("dbg") instanceof Dbg registered)) {
            return registered;
        }
        return dbgPlugin_;
    }

    private void openDevTools() {
        Dbg dbg = activeDbg();
        if (dbg != null) {
            dbg.devtools();
        }
    }

    private void toggleDevTools() {
        Dbg dbg = activeDbg();
        if (dbg != null) {
            if (dbg.isDevtools()) {
                dbg.devtoolsClose();
            } else {
                dbg.devtools();
            }
        }
    }

    private void showPluginsWindow() {
        WebViewer viewer = webViewer_;
        List<WebPluginManager.PluginRecord> records = (viewer != null) ? viewer.getPluginRecords() : List.of();
        WebPluginsDialog.show(stage_, icons_, currentTheme_, records, webPath_);
    }

    private List<String> snapshotTrustedOrigins() {
        synchronized (propertiesLock_) {
            return List.copyOf(trustedOrigins_);
        }
    }

    private void showTrustedOriginsDialog() {
        WebViewer viewer = webViewer_;
        String location = (viewer != null) ? viewer.getDisplayLocation() : null;
        String suggested = WebOriginPolicy.normalizeOrigin(location);
        WebTrustedOriginsDialog.show(stage_, icons_, currentTheme_, snapshotTrustedOrigins(), suggested,
                updated -> updateTrustedOrigins(updated, true));
    }

    private void showDownloadSettingsDialog() {
        WebDownloadSupport.DownloadMode mode;
        String dir;
        synchronized (propertiesLock_) {
            mode = downloadMode_;
            dir = downloadDir_;
        }
        WebDownloadSettingsDialog.show(stage_, icons_, currentTheme_, mode, dir, this::updateDownloadSettings);
    }

    private void updateDownloadSettings(WebDownloadSupport.DownloadMode mode, String downloadDir) {
        WebDownloadSupport.DownloadMode resolvedMode = (mode != null) ? mode : WebDownloadSupport.DownloadMode.ASK;
        String normalizedDir = WebDownloadSupport.normalizeConfiguredDir(downloadDir);
        synchronized (propertiesLock_) {
            downloadMode_ = resolvedMode;
            downloadDir_ = normalizedDir;
        }
        persistCurrentProperties();
        if (downloadManager_ != null) {
            downloadManager_.setSettings(resolvedMode, normalizedDir);
        }
    }

    private void openSavedPdfFromDownloadBar(Path pdfFile) {
        if ((pdfFile != null) && Files.isRegularFile(pdfFile) && (webViewer_ != null)) {
            webViewer_.loadLocalPdf(pdfFile);
        }
    }

    private void trustCurrentOrigin() {
        WebViewer viewer = webViewer_;
        if (viewer == null) {
            return;
        }
        String origin = WebOriginPolicy.normalizeOrigin(viewer.getDisplayLocation());
        if (origin == null) {
            return;
        }
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        configureWebDialog(alert, "web.untrusted.trustConfirm.title");
        String msg = I18n.get("web.untrusted.trustConfirm.message", origin);
        if (origin.startsWith("http://")) {
            msg += I18n.get("web.untrusted.trustConfirm.httpWarning");
        }
        alert.setContentText(msg);
        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && (result.get() == ButtonType.OK)) {
            List<String> next = new ArrayList<>(snapshotTrustedOrigins());
            if (!next.contains(origin)) {
                next.add(origin);
                updateTrustedOrigins(next, true);
            }
        }
    }

    private void updateTrustedOrigins(List<String> updatedOrigins, boolean reloadIfTrustChanged) {
        Set<String> normalized = new LinkedHashSet<>();
        if (updatedOrigins != null) {
            for (String origin : updatedOrigins) {
                String value = WebOriginPolicy.normalizeOrigin(origin);
                if (value != null) {
                    normalized.add(value);
                }
            }
        }
        synchronized (propertiesLock_) {
            trustedOrigins_.clear();
            trustedOrigins_.addAll(normalized);
        }
        persistCurrentProperties();
        WebTrustedOriginsDialog.refreshIfShowing(snapshotTrustedOrigins());
        WebViewer viewer = webViewer_;
        if (viewer != null) {
            boolean wasTrusted = viewer.isCurrentLocationTrusted();
            viewer.setTrustedOrigins(normalized, reloadIfTrustChanged);
            boolean nowTrusted = viewer.isCurrentLocationTrusted();
            if (reloadIfTrustChanged && (wasTrusted != nowTrusted) && !viewer.isLoading()
                    && !viewer.isOnErrorPage()) {
                viewer.reload();
            }
        }
        refreshShellState();
    }

    private void configureWebDialog(Alert alert, String titleKey) {
        if (stage_ != null) {
            alert.initOwner(stage_);
        }
        if ((icons_ != null) && !icons_.isEmpty()) {
            ((Stage) alert.getDialogPane().getScene().getWindow()).getIcons().addAll(icons_);
        }
        LadderTheme.applyToScene(alert.getDialogPane().getScene(), currentTheme_);
        alert.setTitle(I18n.get(titleKey));
        alert.setHeaderText(null);
    }

    private void openLocalPage() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.get("web.fileChooser.title"));
        if ((webPath_ != null) && Files.isDirectory(webPath_)) {
            chooser.setInitialDirectory(webPath_.toFile());
        }
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(I18n.get("web.fileChooser.webAndPdf"), "*.html", "*.htm", "*.pdf"),
                new FileChooser.ExtensionFilter(I18n.get("web.fileChooser.html"), "*.html", "*.htm"),
                new FileChooser.ExtensionFilter(I18n.get("web.fileChooser.pdf"), "*.pdf"),
                new FileChooser.ExtensionFilter("All Files (*.*)", "*.*"));
        File selected = chooser.showOpenDialog(stage_);
        if ((selected == null) || (webViewer_ == null)) {
            return;
        }
        if (selected.getName().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            webViewer_.loadLocalPdf(selected.toPath());
            return;
        }
        String uri = selected.toPath().toUri().toString();
        if (!WebOriginPolicy.isTrustedLocation(uri, webPath_)) {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            configureWebDialog(alert, "web.untrusted.badge");
            alert.setContentText(I18n.get("web.untrusted.banner"));
            alert.showAndWait();
            return;
        }
        webViewer_.load(uri);
    }

    private void showFindBar() {
        if (boxFindBar == null) {
            return;
        }
        boxFindBar.setVisible(true);
        boxFindBar.setManaged(true);
        if (lblFindStatus != null) {
            lblFindStatus.setText("");
        }
        if (txtFind != null) {
            txtFind.requestFocus();
            txtFind.selectAll();
        }
    }

    private void hideFindBar() {
        if (boxFindBar != null) {
            boxFindBar.setVisible(false);
            boxFindBar.setManaged(false);
        }
        if (lblFindStatus != null) {
            lblFindStatus.setText("");
        }
        if (webViewer_ != null) {
            webViewer_.clearFindSelection();
        }
        if (webView != null) {
            webView.requestFocus();
        }
    }

    private void performFind(boolean backwards) {
        if ((txtFind == null) || (webViewer_ == null)) {
            return;
        }
        String query = txtFind.getText();
        if ((query == null) || query.isEmpty()) {
            if (lblFindStatus != null) {
                lblFindStatus.setText("");
            }
            return;
        }
        boolean found = webViewer_.findInPage(query, backwards);
        if (lblFindStatus != null) {
            lblFindStatus.setText(found ? "" : I18n.get("web.find.notFound"));
        }
    }

    private void applyTheme(LadderTheme theme) {
        applyTheme(theme, true);
    }

    private void applyTheme(LadderTheme theme, boolean persist) {
        LadderTheme resolved = (theme != null) ? theme : LadderTheme.LIGHT;
        if (resolved == currentTheme_) {
            return;
        }
        currentTheme_ = resolved;
        applyThemeToShell();
        DesignLaddersController lc = laddersController_;
        if (lc != null) {
            lc.setTheme(resolved);
        } else {
            ConsoleViewerWindow.applyStylesheet(LadderTheme.resolveStylesheetUrl(resolved));
        }
        if (persist) {
            persistCurrentProperties();
        }
    }

    private void applyThemeToShell() {
        LadderTheme resolved = currentTheme_;
        if ((stage_ != null) && (stage_.getScene() != null)) {
            LadderTheme.applyToScene(stage_.getScene(), resolved);
        }
        if (webViewer_ != null) {
            webViewer_.setTheme(resolved);
        }
        if (pdfViewerWindow_ != null) {
            pdfViewerWindow_.setTheme(resolved);
        }
        if (downloadBar_ != null) {
            downloadBar_.setTheme(resolved);
        }
        if (downloadManager_ != null) {
            downloadManager_.setTheme(resolved);
        }
        if (stageSettingsPlugin_ != null) {
            stageSettingsPlugin_.applyTheme(resolved);
        }
        WebPluginsDialog.applyTheme(resolved);
        WebTrustedOriginsDialog.applyTheme(resolved);
        WebDownloadSettingsDialog.applyTheme(resolved);
        if (btnTheme != null) {
            btnTheme.setText(I18n.get((resolved == LadderTheme.DARK)
                    ? "ladder.toolbar.themeLight"
                    : "ladder.toolbar.themeDark"));
        }
    }

    private void applyZoom(double zoom, boolean persist) {
        double clamped = WebSettingsStore.clampZoom(zoom);
        currentZoom_ = clamped;
        if (webView != null) {
            webView.setZoom(clamped);
        }
        String label = Math.round(clamped * 100.0) + "%";
        if (btnZoomReset != null) {
            btnZoomReset.setText(label);
        }
        if (lblZoomStatus != null) {
            lblZoomStatus.setText(label);
        }
        if (persist) {
            persistCurrentProperties();
        }
    }

    private void zoomInShell() {
        applyZoom(currentZoom_ + WebSettingsStore.ZOOM_STEP, true);
    }

    private void zoomOutShell() {
        applyZoom(currentZoom_ - WebSettingsStore.ZOOM_STEP, true);
    }

    private void resetZoomShell() {
        applyZoom(WebSettingsStore.DEFAULT_ZOOM, true);
    }

    private WebViewer.PdfHost createMainPdfHost() {
        return new WebViewer.PdfHost() {
            @Override
            public void onPdfNavigationStarted() {
                WebPdfViewerWindow pdfWindow = pdfViewerWindow_;
                if (pdfWindow != null) {
                    pdfWindow.cancelPendingFetch();
                }
                refreshShellState();
            }

            @Override
            public void onPdfLoading(String url, String suggestedTitle) {
                WebPdfViewerWindow pdfWindow = pdfViewerWindow_;
                if (pdfWindow != null) {
                    pdfWindow.showLoading(url, suggestedTitle);
                }
                refreshShellState();
            }

            @Override
            public void onPdfLoaded(WebPdfLoader.PdfDocument document, boolean replacedWebDocument) {
                WebPdfViewerWindow pdfWindow = pdfViewerWindow_;
                if (pdfWindow != null) {
                    pdfWindow.showDocument(document);
                }
                if (replacedWebDocument && (webViewer_ != null) && webViewer_.canGoBack()) {
                    webViewer_.goBack();
                } else {
                    refreshShellState();
                }
            }

            @Override
            public void onPdfLoadFailed(String url, String detail) {
                WebPdfViewerWindow pdfWindow = pdfViewerWindow_;
                if (pdfWindow != null) {
                    pdfWindow.showError(url, detail);
                }
                refreshShellState();
            }
        };
    }

    private void reloadActivePdf(String url) {
        WebViewer viewer = webViewer_;
        if (viewer == null) {
            return;
        }
        WebPdfViewerWindow pdfWindow = pdfViewerWindow_;
        String target = ((url != null) && !url.isBlank())
                ? url
                : ((pdfWindow != null) ? pdfWindow.getCurrentUrl() : null);
        if ((target != null) && !target.isBlank()) {
            viewer.reloadPdf(target);
        }
    }

    private void setToolbarVisible(boolean visible, boolean persist) {
        toolbarVisible_ = visible;
        if (webToolBar != null) {
            webToolBar.setVisible(visible);
            webToolBar.setManaged(visible);
        }
        if (menuShowToolbar != null) {
            menuShowToolbar.setSelected(visible);
        }
        if (persist) {
            persistCurrentProperties();
        }
    }

    private void setStatusBarVisible(boolean visible, boolean persist) {
        statusBarVisible_ = visible;
        if (webStatusBar != null) {
            webStatusBar.setVisible(visible);
            webStatusBar.setManaged(visible);
        }
        if (menuShowStatusBar != null) {
            menuShowStatusBar.setSelected(visible);
        }
        if (persist) {
            persistCurrentProperties();
        }
    }

    private void updateHoverStatusText(String text) {
        hoverStatusText_ = (text != null) ? text.trim() : "";
        refreshStatusLocationLabel();
    }

    private void refreshStatusLocationLabel() {
        if (lblStatusLocation == null) {
            return;
        }
        if (!hoverStatusText_.isEmpty()) {
            lblStatusLocation.setText(hoverStatusText_);
            return;
        }
        WebViewer viewer = webViewer_;
        if ((viewer == null) || (viewer.getWebEngine() == null)) {
            lblStatusLocation.setText("");
            return;
        }
        if (viewer.isOnErrorPage()) {
            lblStatusLocation.setText(I18n.get("web.loadFailed.title"));
            return;
        }
        lblStatusLocation.setText(WebOriginPolicy.formatDisplayLocation(
                viewer.getDisplayLocation(), webPath_));
    }

    private void refreshShellState() {
        WebViewer viewer = webViewer_;
        if (viewer == null) {
            return;
        }
        boolean running = viewer.isLoading();
        boolean errorPage = viewer.isOnErrorPage();
        String location = viewer.getDisplayLocation();
        boolean trusted = viewer.isCurrentLocationTrusted();
        boolean untrusted = !running && !errorPage && !trusted
                && (location != null) && !location.isEmpty();

        if (progressLoad != null) {
            progressLoad.setVisible(running);
            progressLoad.setManaged(running);
        }
        if (boxUntrustedBanner != null) {
            boxUntrustedBanner.setVisible(untrusted);
            boxUntrustedBanner.setManaged(untrusted);
        }
        if (btnBannerTrust != null) {
            boolean canTrust = untrusted && (WebOriginPolicy.normalizeOrigin(location) != null);
            btnBannerTrust.setVisible(canTrust);
            btnBannerTrust.setManaged(canTrust);
        }
        if (btnBack != null) {
            btnBack.setDisable(!viewer.canGoBack());
        }
        if (btnForward != null) {
            btnForward.setDisable(!viewer.canGoForward());
        }
        if (btnReloadStop != null) {
            btnReloadStop.setText(running ? "×" : "↻");
            setTooltipText(btnReloadStop, I18n.get(running ? "web.toolbar.stop" : "web.toolbar.reload"));
        }
        String zoomLabel = Math.round(currentZoom_ * 100.0) + "%";
        if (btnZoomReset != null) {
            btnZoomReset.setText(zoomLabel);
        }
        if (lblZoomStatus != null) {
            lblZoomStatus.setText(zoomLabel);
        }
        if (lblTrustBadge != null) {
            lblTrustBadge.getStyleClass().removeAll("status-stopped", "status-connected",
                    "status-running", "status-error", "status-modified");
            if (running) {
                lblTrustBadge.setText(I18n.get("web.loading.badge"));
                lblTrustBadge.getStyleClass().add("status-connected");
            } else if (errorPage) {
                lblTrustBadge.setText(I18n.get("web.error.badge"));
                lblTrustBadge.getStyleClass().add("status-error");
            } else if (trusted) {
                lblTrustBadge.setText(I18n.get("web.trusted.badge"));
                lblTrustBadge.getStyleClass().add("status-running");
            } else if (untrusted) {
                lblTrustBadge.setText(I18n.get("web.untrusted.badge"));
                lblTrustBadge.getStyleClass().add("status-modified");
            } else {
                lblTrustBadge.setText(I18n.get("web.trusted.badge"));
                lblTrustBadge.getStyleClass().add("status-stopped");
            }
        }
        refreshStatusLocationLabel();
    }

    private void updateLadderStatusBadge(LadderStatus status) {
        currentLadderStatus_ = (status != null) ? status : LadderStatus.STOPPED;
        runOnFx(this::applyLadderStatusBadge);
    }

    private void applyLadderStatusBadge() {
        LadderStatus status = currentLadderStatus_;
        String key = switch (status) {
            case CONNECTED -> "ladder.status.state.connected";
            case RUNNING -> "ladder.status.state.running";
            case ERROR -> "ladder.status.state.error";
            case STOPPED -> "ladder.status.state.stopped";
        };
        String text = I18n.get(key);
        if (lblLadderStatus != null) {
            lblLadderStatus.setText(text);
            lblLadderStatus.getStyleClass().removeAll("status-stopped", "status-connected",
                    "status-running", "status-error", "status-modified");
            String stateClass = switch (status) {
                case CONNECTED -> "status-connected";
                case RUNNING -> "status-running";
                case ERROR -> "status-error";
                case STOPPED -> "status-stopped";
            };
            lblLadderStatus.getStyleClass().add(stateClass);
        }
    }

    private void updateConsoleButtonBadge() {
        if (btnConsole == null) {
            return;
        }
        int errs = unreadConsoleErrors_.get();
        btnConsole.getStyleClass().remove("web-console-alert");
        if (errs > 0) {
            btnConsole.setText(I18n.get("web.toolbar.consoleWithErrors", errs));
            btnConsole.getStyleClass().add("web-console-alert");
        } else {
            btnConsole.setText(I18n.get("web.toolbar.console"));
        }
    }

    private void updateLanguageMenuSelection() {
        String setting = I18n.getLanguageSetting();
        if (I18n.LANG_JA.equals(setting) && (menuLangJa != null)) {
            menuLangJa.setSelected(true);
        } else if (I18n.LANG_EN.equals(setting) && (menuLangEn != null)) {
            menuLangEn.setSelected(true);
        } else if (menuLangAuto != null) {
            menuLangAuto.setSelected(true);
        }
    }

    private static void setTooltipText(Control control, String text) {
        if (control == null) {
            return;
        }
        Tooltip existing = control.getTooltip();
        if ((text == null) || text.isEmpty()) {
            if (existing != null) {
                control.setTooltip(null);
            }
        } else if (existing != null) {
            existing.setText(text);
        } else {
            control.setTooltip(new Tooltip(text));
        }
    }

    private void refreshLocalizedUi() {
        setTooltipText(btnBack, I18n.get("web.toolbar.back"));
        setTooltipText(btnForward, I18n.get("web.toolbar.forward"));
        if (btnHome != null) {
            btnHome.setText(I18n.get("web.toolbar.home"));
        }
        if (btnOpenFile != null) {
            btnOpenFile.setText(I18n.get("web.toolbar.open"));
            setTooltipText(btnOpenFile, I18n.get("web.toolbar.openTooltip"));
        }
        if (btnLadders != null) {
            btnLadders.setText(I18n.get("web.toolbar.ladders"));
            setTooltipText(btnLadders, I18n.get("web.toolbar.laddersTooltip"));
        }
        if (btnSoem != null) {
            btnSoem.setText(I18n.get("web.toolbar.soem"));
            setTooltipText(btnSoem, I18n.get("web.toolbar.soemTooltip"));
        }
        setTooltipText(btnConsole, I18n.get("web.toolbar.consoleTooltip"));
        updateConsoleButtonBadge();
        if (btnDevTools != null) {
            btnDevTools.setText(I18n.get("web.toolbar.devtools"));
            setTooltipText(btnDevTools, I18n.get("web.toolbar.devtoolsTooltip"));
        }
        if (btnPlugins != null) {
            btnPlugins.setText(I18n.get("web.toolbar.plugins"));
            setTooltipText(btnPlugins, I18n.get("web.toolbar.pluginsTooltip"));
        }
        setTooltipText(btnZoomOut, I18n.get("web.toolbar.zoomOutTooltip"));
        setTooltipText(btnZoomReset, I18n.get("web.toolbar.zoomResetTooltip"));
        setTooltipText(btnZoomIn, I18n.get("web.toolbar.zoomInTooltip"));
        if (btnTheme != null) {
            btnTheme.setText(I18n.get((currentTheme_ == LadderTheme.DARK)
                    ? "ladder.toolbar.themeLight"
                    : "ladder.toolbar.themeDark"));
        }
        if (menuLanguage != null) {
            menuLanguage.setText(I18n.get("web.toolbar.language"));
        }
        if (menuLangAuto != null) {
            menuLangAuto.setText(I18n.get("menu.view.language.auto"));
        }
        if (menuLangEn != null) {
            menuLangEn.setText(I18n.get("menu.view.language.en"));
        }
        if (menuLangJa != null) {
            menuLangJa.setText(I18n.get("menu.view.language.ja"));
        }
        updateLanguageMenuSelection();
        setTooltipText(menuMore, I18n.get("web.toolbar.moreTooltip"));
        if (menuShowToolbar != null) {
            menuShowToolbar.setText(I18n.get("web.menu.toolbar"));
        }
        if (menuShowStatusBar != null) {
            menuShowStatusBar.setText(I18n.get("web.menu.statusBar"));
        }
        if (menuFindInPage != null) {
            menuFindInPage.setText(I18n.get("web.menu.find"));
        }
        if (menuDevTools != null) {
            menuDevTools.setText(I18n.get("web.menu.devtools"));
        }
        if (menuFullScreen != null) {
            menuFullScreen.setText(I18n.get("web.menu.fullScreen"));
        }
        if (menuOpenLocalPage != null) {
            menuOpenLocalPage.setText(I18n.get("web.menu.openFile"));
        }
        if (menuTrustedOrigins != null) {
            menuTrustedOrigins.setText(I18n.get("web.menu.trustedOrigins"));
        }
        if (menuDownloadSettings != null) {
            menuDownloadSettings.setText(I18n.get("web.menu.downloadSettings"));
        }
        if (menuLicenses != null) {
            menuLicenses.setText(I18n.get("menu.help.licenses"));
        }
        if (menuVersion != null) {
            menuVersion.setText(I18n.get("stage.version.title"));
        }
        if (lblUntrustedBanner != null) {
            lblUntrustedBanner.setText(I18n.get("web.untrusted.banner"));
        }
        if (btnBannerTrust != null) {
            btnBannerTrust.setText(I18n.get("web.untrusted.trustOrigin"));
        }
        if (btnBannerHome != null) {
            btnBannerHome.setText(I18n.get("web.loadFailed.home"));
        }
        if (txtFind != null) {
            txtFind.setPromptText(I18n.get("web.find.prompt"));
        }
        if (btnFindPrev != null) {
            btnFindPrev.setText(I18n.get("web.find.prev"));
        }
        if (btnFindNext != null) {
            btnFindNext.setText(I18n.get("web.find.next"));
        }
        if (pdfViewerWindow_ != null) {
            pdfViewerWindow_.refreshLocalizedUi();
        }
        if (downloadBar_ != null) {
            downloadBar_.refreshLocalizedUi();
        }
        applyLadderStatusBadge();
        refreshShellState();
    }

    private WebShellHost createShellHost() {
        return new WebShellHost() {
            @Override
            public String getTheme() {
                return currentTheme_.id();
            }

            @Override
            public boolean setTheme(String theme) {
                LadderTheme parsed = LadderTheme.parse(theme);
                runOnFx(() -> applyTheme(parsed, true));
                return true;
            }

            @Override
            public double getZoom() {
                return currentZoom_;
            }

            @Override
            public void setZoom(double zoom) {
                runOnFx(() -> applyZoom(zoom, true));
            }

            @Override
            public boolean isToolbarVisible() {
                return toolbarVisible_;
            }

            @Override
            public void setToolbarVisible(boolean visible) {
                runOnFx(() -> DesignWebController.this.setToolbarVisible(visible, true));
            }

            @Override
            public boolean isStatusBarVisible() {
                return statusBarVisible_;
            }

            @Override
            public void setStatusBarVisible(boolean visible) {
                runOnFx(() -> DesignWebController.this.setStatusBarVisible(visible, true));
            }

            @Override
            public void reload() {
                runOnFx(() -> {
                    if (webViewer_ != null) {
                        webViewer_.reload();
                    }
                });
            }

            @Override
            public void goHome() {
                runOnFx(() -> {
                    if (webViewer_ != null) {
                        webViewer_.goHome();
                    }
                });
            }

            @Override
            public String getPluginsJson() {
                WebViewer viewer = webViewer_;
                return (viewer != null) ? viewer.getPluginRecordsJson() : "[]";
            }

            @Override
            public LadderTheme currentTheme() {
                return currentTheme_;
            }
        };
    }

    private void initProperties() {
        // stage
        stageSettings_.setStageMaximized(false, false);
        stageSettings_.setStageWidth(WebSettingsStore.DEFAULT_STAGE_WIDTH, false);
        stageSettings_.setStageHeight(WebSettingsStore.DEFAULT_STAGE_HEIGHT, false);
        currentTheme_ = LadderTheme.LIGHT;
        currentZoom_ = WebSettingsStore.DEFAULT_ZOOM;
        toolbarVisible_ = true;
        statusBarVisible_ = true;
        synchronized (propertiesLock_) {
            trustedOrigins_.clear();
            downloadMode_ = WebDownloadSupport.DownloadMode.ASK;
            downloadDir_ = "";
        }
    }

    private WebSettingsStore.LoadResult loadProperties(Path propertyFile) {
        WebSettingsStore.LoadResult result = WebSettingsStore.load(propertyFile);
        WebSettingsStore.Settings s = result.settings();
        if (!I18n.setLanguage(s.language)) {
            I18n.setLanguage(I18n.LANG_AUTO);
        }
        currentTheme_ = s.theme;
        currentZoom_ = s.webZoom;
        toolbarVisible_ = s.toolbarVisible;
        statusBarVisible_ = s.statusBarVisible;
        synchronized (propertiesLock_) {
            trustedOrigins_.clear();
            trustedOrigins_.addAll(s.trustedOrigins);
            downloadMode_ = (s.downloadMode != null) ? s.downloadMode : WebDownloadSupport.DownloadMode.ASK;
            downloadDir_ = WebDownloadSupport.normalizeConfiguredDir(s.downloadDir);
        }

        // stage : apply non-maximized bounds before maximized state so unmaximizing restores them
        stageSettings_.setStageMaximized(false, false);
        stageSettings_.setStageWidth(s.stageWidth, true);
        stageSettings_.setStageHeight(s.stageHeight, true);
        if (isVisibleOnAnyScreen(s.stageX, s.stageY, s.stageWidth, s.stageHeight)) {
            stageSettings_.setStageX(s.stageX, true);
            stageSettings_.setStageY(s.stageY, true);
        }
        stageSettings_.setStageMaximized(s.stageMaximized, true);
        return result;
    }

    private void persistCurrentProperties() {
        Path path = currentPath_;
        if (path != null) {
            saveProperties(path.resolve("properties.xml"));
        }
    }

    boolean saveProperties(Path propertyFile) {
        if (propertyFile == null) {
            return false;
        }
        synchronized (propertiesLock_) {
            WebSettingsStore.Settings s = new WebSettingsStore.Settings();
            StageSettings settings = stageSettings_;
            s.language = I18n.getLanguageSetting();
            s.stageMaximized = (settings != null) && settings.isStageMaximized();
            s.stageWidth = ((settings != null) && isValidStageDimension(settings.getStageWidth()))
                    ? settings.getStageWidth()
                    : WebSettingsStore.DEFAULT_STAGE_WIDTH;
            s.stageHeight = ((settings != null) && isValidStageDimension(settings.getStageHeight()))
                    ? settings.getStageHeight()
                    : WebSettingsStore.DEFAULT_STAGE_HEIGHT;
            if (settings != null) {
                s.stageX = settings.getStageX();
                s.stageY = settings.getStageY();
            }
            s.theme = currentTheme_;
            s.webZoom = currentZoom_;
            s.toolbarVisible = toolbarVisible_;
            s.statusBarVisible = statusBarVisible_;
            s.trustedOrigins = new ArrayList<>(trustedOrigins_);
            s.downloadMode = downloadMode_;
            s.downloadDir = downloadDir_;
            return WebSettingsStore.save(propertyFile, s);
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

        // load properties
        initProperties();
        WebSettingsStore.LoadResult loadedProps = loadProperties(currentPath_.resolve("properties.xml"));

        // web path
        webPath_ = currentPath_.resolve("web");
        if (!Files.exists(webPath_)) {
            try {
                Files.createDirectories(webPath_);
            } catch (IOException ex) {
                Console.writeStackTrace(DesignWebController.class.getName(), ex);
            }
        }

        languageListener_ = locale -> {
            persistCurrentProperties();
            runOnFx(this::refreshLocalizedUi);
        };
        I18n.addListener(languageListener_);

        consoleListener_ = entry -> {
            if ((entry != null) && entry.error()) {
                unreadConsoleErrors_.incrementAndGet();
                runOnFx(this::updateConsoleButtonBadge);
            }
        };
        Console.addListener(consoleListener_);

        // add Event and shell controls
        addEventDesign();
        initShellControls();

        // stage settings
        stageSettingsPlugin_ = new StageSettingsPlugin();
        stageSettingsPlugin_.setShellHost(createShellHost());
        dbgPlugin_ = new Dbg();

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
                laddersController.setHostServices(soem_, stageSettingsPlugin_);
                laddersController_ = laddersController;
                ladders_ = laddersController.getLadders();
                laddersPlugin_ = new LaddersPlugin(soem_, ladders_);

                if (!loadedProps.settings().themeSpecified) {
                    currentTheme_ = laddersController.getCurrentTheme();
                } else {
                    laddersController.setTheme(currentTheme_);
                }
                laddersController.setThemeChangeListener(this::applyTheme);
                laddersController.setStatusChangeListener(this::updateLadderStatusBadge);
            } catch (IOException ex) {
                Console.writeStackTrace(DesignWebController.class.getName(), ex);
            }
        }

        // index path (created after theme resolution so a new welcome page matches active theme)
        indexPath = webPath_.resolve("index.html");
        if (!Files.exists(indexPath)) {
            try {
                Files.writeString(indexPath, buildDefaultIndexHtml(currentTheme_), StandardCharsets.UTF_8);
            } catch (IOException ex) {
                Console.writeStackTrace(DesignWebController.class.getName(), ex);
            }
        }

        // web viewer
        pdfViewerWindow_ = new WebPdfViewerWindow(() -> icons_, this::reloadActivePdf);
        pdfViewerWindow_.setTheme(currentTheme_);

        downloadBar_ = new WebDownloadBar(
                () -> stage_,
                () -> icons_,
                this::openSavedPdfFromDownloadBar,
                this::showDownloadSettingsDialog);
        if (paneRoot != null) {
            int statusIdx = paneRoot.getChildren().indexOf(webStatusBar);
            if (statusIdx >= 0) {
                paneRoot.getChildren().add(statusIdx, downloadBar_);
            } else {
                paneRoot.getChildren().add(downloadBar_);
            }
        }
        downloadManager_ = new WebDownloadManager(
                () -> stage_,
                downloadBar_);
        synchronized (propertiesLock_) {
            downloadManager_.setSettings(downloadMode_, downloadDir_);
        }

        webViewer_.setTheme(currentTheme_);
        webViewer_.setTrustedOrigins(snapshotTrustedOrigins());
        webViewer_.setStageSettings(stageSettingsPlugin_);
        webViewer_.setSoem(soemPlugin_);
        webViewer_.setLadders(laddersPlugin_);
        webViewer_.setDbg(dbgPlugin_);
        webViewer_.setPdfHost(createMainPdfHost());
        webViewer_.setDownloadHost(downloadManager_);
        webViewer_.setNavigationStateListener(this::refreshShellState);
        webViewer_.setStatusTextListener(this::updateHoverStatusText);
        if ((progressLoad != null) && (webViewer_.getWebEngine() != null)) {
            progressLoad.progressProperty().bind(webViewer_.getWebEngine().getLoadWorker().progressProperty());
        }
        webViewer_.startUp(stage_, icons_, webPath_);

        applyThemeToShell();
        applyZoom(currentZoom_, false);
        setToolbarVisible(toolbarVisible_, false);
        setStatusBarVisible(statusBarVisible_, false);
        refreshLocalizedUi();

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
            DesignLaddersController lc = laddersController_;
            if (lc != null) {
                lc.setThemeChangeListener(null);
                lc.setStatusChangeListener(null);
            }
            if (ladders != null) {
                Stage ladderStage = ladders.getDesignController().getStage();
                if ((ladderStage != null) && ladderStage.isShowing()) {
                    ladderStage.close();
                }
            }
            WebPluginsDialog.closeIfShowing();
            WebTrustedOriginsDialog.closeIfShowing();
            WebDownloadSettingsDialog.closeIfShowing();
            ConsoleViewerWindow.closeIfShowing();

            Consumer<Locale> languageListener = languageListener_;
            languageListener_ = null;
            if (languageListener != null) {
                I18n.removeListener(languageListener);
            }
            Consumer<Console.LogEntry> consoleListener = consoleListener_;
            consoleListener_ = null;
            if (consoleListener != null) {
                Console.removeListener(consoleListener);
            }
            if (progressLoad != null) {
                progressLoad.progressProperty().unbind();
            }

            // wait the end of the ladder cycle before to clean up the plugins
            final long cycleWaitMillis = 2000;
            if ((ladders != null) && !ladders.awaitCycleStop(cycleWaitMillis)) {
                Console.write(DesignWebController.class.getName(),
                        I18n.get("log.web.ladderCycleRunning"), true);
            }

            WebPdfViewerWindow pdfViewerWindow = pdfViewerWindow_;
            pdfViewerWindow_ = null;
            if (pdfViewerWindow != null) {
                pdfViewerWindow.dispose();
            }
            WebDownloadManager downloadManager = downloadManager_;
            downloadManager_ = null;
            if (downloadManager != null) {
                downloadManager.dispose();
            }

            WebViewer webViewer = webViewer_;
            webViewer_ = null;
            if (webViewer != null) {
                webViewer.cleanUp();
            }
            dbgPlugin_ = null;

            // save properties
            persistCurrentProperties();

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
            DesignLaddersController lc = laddersController_;
            if (lc != null) {
                lc.setThemeChangeListener(null);
                lc.setStatusChangeListener(null);
            }
            Consumer<Locale> languageListener = languageListener_;
            languageListener_ = null;
            if (languageListener != null) {
                I18n.removeListener(languageListener);
            }
            Consumer<Console.LogEntry> consoleListener = consoleListener_;
            consoleListener_ = null;
            if (consoleListener != null) {
                Console.removeListener(consoleListener);
            }
            Ladders ladders = ladders_;
            if (ladders != null) {
                ladders.stopLadder();
                if (!ladders.awaitCycleStop(2000L)) {
                    Console.write(DesignWebController.class.getName(),
                            I18n.get("log.web.ladderCycleRunning"), true);
                }
            }
            WebPdfViewerWindow pdfViewerWindow = pdfViewerWindow_;
            pdfViewerWindow_ = null;
            if (pdfViewerWindow != null) {
                pdfViewerWindow.dispose();
            }
            WebDownloadManager downloadManager = downloadManager_;
            downloadManager_ = null;
            if (downloadManager != null) {
                downloadManager.dispose();
            }
            WebViewer webViewer = webViewer_;
            webViewer_ = null;
            if (webViewer != null) {
                webViewer.cleanUpNonUi();
            }
            dbgPlugin_ = null;
            persistCurrentProperties();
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
