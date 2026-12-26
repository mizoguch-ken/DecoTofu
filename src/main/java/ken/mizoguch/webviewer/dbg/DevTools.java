package ken.mizoguch.webviewer.dbg;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import javafx.stage.Window;
import netscape.javascript.JSObject;

/**
 * the panel of the plug-in : the window which shows the page as a debugger of the browser does,
 * with the console, the elements, the sources, the requests and the storage of the page.<br>
 * The panel is a page of its own, kept in the application archive and written in the directory
 * created for the run, so the panel needs no network and the user of the panel does not read the
 * files of the page of an other user of the computer.<br>
 * The window of the panel is not modal : the page keeps working while the panel is read. The
 * plug-in gives itself to the panel through a dedicated panel bridge, so the panel calls the
 * panel functions of the plug-in cleanly.
 *
 * @author mizoguch-ken
 */
final class DevTools {

    /**
     * the file of the panel kept in the application resources
     */
    static final String INDEX = "devtools/index.html";

    private static final double WIDTH = 1080;
    private static final double HEIGHT = 680;
    private static final double MIN_WIDTH = 640;
    private static final double MIN_HEIGHT = 420;

    private final Dbg host_;
    private final Bridge bridge_;

    private volatile Stage stage_;
    private volatile WebEngine engine_;
    private volatile String themeOverride_;

    /**
     * the panel of the plug-in
     *
     * @param host the plug-in of the page
     * @param bridge the way between the page and the panel
     */
    DevTools(Dbg host, Bridge bridge) {
        host_ = host;
        bridge_ = bridge;
    }

    /**
     * the window of the panel of the plug-in
     *
     * @return true when the panel is open
     */
    boolean isOpen() {
        return stage_ != null;
    }

    Window ownerWindow() {
        Stage stage = stage_;
        return (stage != null) ? stage : host_.ownerStage();
    }

    String effectiveTheme() {
        String override = themeOverride_;
        return ((override != null) && !override.isBlank())
                ? DbgSupport.normalizeTheme(override)
                : DbgSupport.resolveTheme(host_);
    }

    /**
     * show the panel of the plug-in : the window is written again when it is closed, the window
     * which is already open is only brought in front of the other ones
     */
    void open() {
        runLaterFx(() -> {
            Stage opened = stage_;

            if (opened != null) {
                opened.toFront();
                opened.requestFocus();
                return;
            }
            try {
                show();
            } catch (IOException | RuntimeException ex) {
                host_.writeStackTrace(host_.functionName(), ex);
            }
        });
    }

    void updateTitle(Locale locale) {
        String title = DbgSupport.msg(locale, "dbg.devtools.title");
        runOnFx(() -> {
            Stage window = stage_;
            if (window != null) {
                window.setTitle(title);
            }
        });
    }

    void applyTheme(String theme) {
        themeOverride_ = ((theme == null) || theme.isBlank()) ? null : DbgSupport.normalizeTheme(theme);
        String resolved = effectiveTheme();
        runOnFx(() -> {
            Stage window = stage_;
            if ((window != null) && (window.getScene() != null)) {
                DbgSupport.applyThemeToScene(window.getScene(), host_, resolved);
            }
        });
    }

    /**
     * write the window of the panel and read the files of the panel : the plug-in is given to the
     * panel when its page is ready, so the panel calls the functions of the plug-in
     *
     * @throws java.io.IOException when the files of the panel can not be written
     */
    private void show() throws IOException {
        Path local = host_.files();
        WebView view = new WebView();
        final WebEngine panel = view.getEngine();

        panel.setOnError(event -> {
            /* the javascript of the panel is read by the web engine of the page : an error of the
            panel is written in the console of the WebViewer, so the panel does not fail without a
            word ; the engine of the page keeps the message of its error only */
            host_.write(host_.functionName(),
                    DbgSupport.msg(host_, "dbg.devtools.panelError", event.getMessage()), true);
        });
        panel.getLoadWorker().stateProperty().addListener(
                (observable, was, now) -> {
                    if (now == Worker.State.SUCCEEDED) {
                        ready(panel);
                    }
                });

        Stage window = new Stage();

        window.setTitle(DbgSupport.msg(host_, "dbg.devtools.title"));
        window.setMinWidth(MIN_WIDTH);
        window.setMinHeight(MIN_HEIGHT);
        Stage owner = host_.ownerStage();

        if (owner != null) {
            window.initOwner(owner);
        }
        List<Image> icons = host_.icons();
        if ((icons != null) && !icons.isEmpty()) {
            window.getIcons().addAll(icons);
        }
        window.setOnCloseRequest(event -> close());
        window.setOnHidden(event -> {
            if (stage_ == window) {
                close();
            }
        });
        Scene scene = new Scene(view, WIDTH, HEIGHT);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            KeyCode code = event.getCode();
            boolean toggleShortcut = (code == KeyCode.F12)
                    || (event.isShortcutDown() && event.isShiftDown() && !event.isAltDown() && (code == KeyCode.I));
            if (toggleShortcut) {
                close();
                event.consume();
            }
        });
        DbgSupport.applyThemeToScene(scene, host_, themeOverride_);
        window.setScene(scene);

        stage_ = window;
        engine_ = panel;
        window.show();
        panel.load(local.resolve(Dbg.DBG_TREE).resolve(INDEX).toUri().toString());
    }

    /**
     * the page of the panel is read : the restricted panel bridge is given to the panel and the
     * panel reads the messages of the page which are kept already
     *
     * @param panel engine of the panel
     */
    static boolean isTrustedPanelLocation(String location, Path dbgDir) {
        if ((location == null) || location.isBlank() || (dbgDir == null)) {
            return false;
        }
        URI uri;
        try {
            uri = URI.create(location).normalize();
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (!"file".equalsIgnoreCase(uri.getScheme())) {
            return false;
        }
        String expectedPrefix = dbgDir.toAbsolutePath().normalize().toUri().toString();
        if (!expectedPrefix.endsWith("/")) {
            expectedPrefix += "/";
        }
        return uri.toString().startsWith(expectedPrefix);
    }

    private void ready(WebEngine panel) {
        if (engine_ != panel) {
            return;
        }
        String loc = panel.getLocation();
        try {
            if (!isTrustedPanelLocation(loc, host_.files().resolve(Dbg.DBG_TREE))) {
                return;
            }
        } catch (IOException | RuntimeException ex) {
            host_.writeStackTrace(host_.functionName(), ex);
            return;
        }
        try {
            Object window = panel.executeScript("window");

            if (window instanceof JSObject object) {
                object.setMember(host_.functionName(), host_.panelApi());
            }
        } catch (RuntimeException ex) {
            host_.writeStackTrace(host_.functionName(), ex);
        }
        bridge_.setPanel(panel);
        host_.onPanelOpened();
        bridge_.send("dbgUi.state", host_.panelState());
    }

    /**
     * close the window of the panel : the page keeps the agent of the plug-in, so the messages of
     * the page are kept while the panel is closed and read again when the panel is opened again
     */
    void close() {
        close(null);
    }

    void close(Runnable afterClose) {
        if (stage_ == null) {
            bridge_.setPanel(null);
            host_.onPanelClosed();
            if (afterClose != null) {
                afterClose.run();
            }
            return;
        }
        AtomicBoolean finalized = new AtomicBoolean(false);
        Runnable finalizeOnce = () -> {
            if (!finalized.compareAndSet(false, true)) {
                return;
            }
            WebEngine panel = engine_;
            bridge_.setPanel(null);
            host_.onPanelClosed();
            Stage window = stage_;
            stage_ = null;
            engine_ = null;
            if (panel != null) {
                if (Platform.isFxApplicationThread()) {
                    clearPanelEngine(panel);
                } else {
                    runLaterFx(() -> clearPanelEngine(panel));
                }
            }
            if (window != null) {
                if (Platform.isFxApplicationThread()) {
                    window.close();
                } else {
                    runLaterFx(window::close);
                }
            }
            if (afterClose != null) {
                afterClose.run();
            }
        };
        if (Platform.isFxApplicationThread()) {
            finalizeOnce.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.runLater(() -> {
                try {
                    finalizeOnce.run();
                } finally {
                    latch.countDown();
                }
            });
            latch.await(2, TimeUnit.SECONDS);
        } catch (IllegalStateException ex) {
            // Toolkit not running; finalize off-FX without touching Stage directly
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } finally {
            finalizeOnce.run();
        }
    }

    private static void clearPanelEngine(WebEngine panel) {
        try {
            panel.setOnError(null);
            panel.load(null);
        } catch (RuntimeException ignored) {
        }
    }

    private static void runLaterFx(Runnable task) {
        try {
            Platform.runLater(task);
        } catch (IllegalStateException ignored) {
        }
    }

    private static void runOnFx(Runnable task) {
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            runLaterFx(task);
        }
    }
}
