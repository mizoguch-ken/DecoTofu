package ken.mizoguch.webviewer;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;

/**
 * Dedicated non-modal window hosting {@link WebPdfViewerPane} for viewing PDF documents
 * outside the main {@code WebView} viewport.
 */
final class WebPdfViewerWindow {

    private enum TitleMode {
        DEFAULT,
        LOADING,
        DOCUMENT,
        ERROR
    }

    private static final double DEFAULT_WIDTH = 960.0;
    private static final double DEFAULT_HEIGHT = 720.0;
    private static final double MIN_WIDTH = 600.0;
    private static final double MIN_HEIGHT = 440.0;

    private final Supplier<List<Image>> iconsSupplier_;
    private final Consumer<String> onReloadRequested_;
    private final AtomicBoolean disposed_ = new AtomicBoolean(false);

    private volatile LadderTheme theme_ = LadderTheme.LIGHT;
    private volatile Stage stage_;
    private volatile WebPdfViewerPane pane_;
    private TitleMode titleMode_ = TitleMode.DEFAULT;
    private String pendingTitle_;
    private boolean showingPendingFetch_;
    private boolean openedForPendingFetch_;

    WebPdfViewerWindow(Supplier<List<Image>> iconsSupplier, Consumer<String> onReloadRequested) {
        iconsSupplier_ = iconsSupplier;
        onReloadRequested_ = onReloadRequested;
    }

    static String formatWindowTitle(String documentTitle) {
        if ((documentTitle == null) || documentTitle.isBlank()) {
            return I18n.get("web.pdf.windowTitle");
        }
        return I18n.get("web.pdf.windowTitleWithDoc", documentTitle.trim());
    }

    static boolean isReloadableUrl(String url) {
        return (url != null)
                && !url.isBlank()
                && (WebPdfLoader.isHttpOrHttpsUrl(url)
                        || WebPdfLoader.isDataPdfUri(url)
                        || WebPdfLoader.isFileUri(url));
    }

    void showLoading(String url, String suggestedTitle) {
        if (!ensureStage()) {
            return;
        }
        boolean wasHidden = !stage_.isShowing();
        showingPendingFetch_ = true;
        openedForPendingFetch_ = wasHidden || openedForPendingFetch_;
        titleMode_ = TitleMode.LOADING;
        pendingTitle_ = ((suggestedTitle != null) && !suggestedTitle.isBlank())
                ? suggestedTitle
                : WebPdfLoader.extractSuggestedFileName(null, url);
        pane_.showLoading(url, suggestedTitle);
        updateStageTitle();
        showAndFocus();
    }

    void showDocument(WebPdfLoader.PdfDocument document) {
        if ((document == null) || !ensureStage()) {
            return;
        }
        // Clear pending flags before opening so a subsequent goBack() on the main WebView cannot hide this window.
        showingPendingFetch_ = false;
        openedForPendingFetch_ = false;
        titleMode_ = TitleMode.DOCUMENT;
        pendingTitle_ = document.suggestedFileName();
        pane_.openDocument(document);
        updateStageTitle();
        showAndFocus();
        pane_.requestFocus();
    }

    void showError(String url, String detail) {
        if (!ensureStage()) {
            return;
        }
        showingPendingFetch_ = false;
        openedForPendingFetch_ = false;
        titleMode_ = TitleMode.ERROR;
        pendingTitle_ = null;
        pane_.showError(url, detail, null, null);
        updateStageTitle();
        showAndFocus();
    }

    void cancelPendingFetch() {
        if (!showingPendingFetch_) {
            return;
        }
        boolean shouldHide = openedForPendingFetch_;
        showingPendingFetch_ = false;
        openedForPendingFetch_ = false;
        if (shouldHide && (stage_ != null) && stage_.isShowing()) {
            stage_.hide();
            return;
        }
        if (pane_ != null) {
            pane_.clearDocument();
        }
        titleMode_ = TitleMode.DEFAULT;
        pendingTitle_ = null;
        updateStageTitle();
    }

    void setTheme(LadderTheme theme) {
        LadderTheme resolved = (theme != null) ? theme : LadderTheme.LIGHT;
        theme_ = resolved;
        if ((stage_ != null) && (stage_.getScene() != null)) {
            LadderTheme.applyToScene(stage_.getScene(), resolved);
        }
        if (pane_ != null) {
            pane_.setTheme(resolved);
        }
    }

    void refreshLocalizedUi() {
        if (pane_ != null) {
            pane_.refreshLocalizedUi();
        }
        updateStageTitle();
    }

    String getCurrentUrl() {
        WebPdfViewerPane pane = pane_;
        return (pane != null) ? pane.getCurrentUrl() : null;
    }

    void dispose() {
        if (!disposed_.compareAndSet(false, true)) {
            return;
        }
        Stage stage = stage_;
        stage_ = null;
        WebPdfViewerPane pane = pane_;
        pane_ = null;
        showingPendingFetch_ = false;
        openedForPendingFetch_ = false;
        if (stage != null) {
            if (Platform.isFxApplicationThread()) {
                if (stage.isShowing()) {
                    stage.close();
                }
            } else {
                try {
                    Platform.runLater(() -> {
                        if (stage.isShowing()) {
                            stage.close();
                        }
                    });
                } catch (IllegalStateException ignored) {
                }
            }
        }
        if (pane != null) {
            pane.dispose();
        }
    }

    private boolean ensureStage() {
        if (disposed_.get()) {
            return false;
        }
        if (stage_ != null) {
            return true;
        }
        Stage stage = new Stage(StageStyle.DECORATED);
        stage.setResizable(true);
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        List<Image> icons = (iconsSupplier_ != null) ? iconsSupplier_.get() : null;
        if ((icons != null) && !icons.isEmpty()) {
            stage.getIcons().addAll(icons);
        }

        WebPdfViewerPane pane = new WebPdfViewerPane(() -> stage, iconsSupplier_, this::hideWindow);
        pane.setTheme(theme_);
        pane.setOnRetryRequested(onReloadRequested_);
        pane.setOnStateChanged(this::syncTitleFromPane);

        Scene scene = new Scene(pane, DEFAULT_WIDTH, DEFAULT_HEIGHT);
        LadderTheme.applyToScene(scene, theme_);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::handleSceneKeyPressed);
        stage.setScene(scene);
        stage.setOnHidden(e -> handleWindowHidden());

        stage_ = stage;
        pane_ = pane;
        updateStageTitle();
        return true;
    }

    private void handleSceneKeyPressed(KeyEvent event) {
        if (pane_ == null) {
            return;
        }
        KeyCode code = event.getCode();
        if (code == KeyCode.F5) {
            pane_.requestReload();
            event.consume();
        } else if (code == KeyCode.ESCAPE) {
            if (pane_.isPageInputFocused()) {
                pane_.requestFocus();
            } else {
                hideWindow();
            }
            event.consume();
        } else if (event.isShortcutDown() && !event.isAltDown()) {
            if (!event.isShiftDown()) {
                if (code == KeyCode.W) {
                    hideWindow();
                    event.consume();
                } else if (code == KeyCode.R) {
                    pane_.requestReload();
                    event.consume();
                } else if ((code == KeyCode.EQUALS) || (code == KeyCode.PLUS) || (code == KeyCode.ADD)) {
                    pane_.zoomIn();
                    event.consume();
                } else if ((code == KeyCode.MINUS) || (code == KeyCode.SUBTRACT)) {
                    pane_.zoomOut();
                    event.consume();
                } else if ((code == KeyCode.DIGIT0) || (code == KeyCode.NUMPAD0)) {
                    pane_.resetZoom();
                    event.consume();
                }
            } else if ((code == KeyCode.EQUALS) || (code == KeyCode.PLUS) || (code == KeyCode.ADD)) {
                pane_.zoomIn();
                event.consume();
            }
        }
    }

    private void handleWindowHidden() {
        showingPendingFetch_ = false;
        openedForPendingFetch_ = false;
        titleMode_ = TitleMode.DEFAULT;
        pendingTitle_ = null;
        if (pane_ != null) {
            pane_.clearDocument();
        }
    }

    private void hideWindow() {
        if ((stage_ != null) && stage_.isShowing()) {
            stage_.hide();
        }
    }

    private void showAndFocus() {
        if (stage_ == null) {
            return;
        }
        if (!stage_.isShowing()) {
            stage_.show();
        } else if (stage_.isIconified()) {
            stage_.setIconified(false);
        }
        stage_.toFront();
        stage_.requestFocus();
    }

    private void syncTitleFromPane() {
        if ((pane_ != null) && pane_.isShowingDocument()) {
            titleMode_ = TitleMode.DOCUMENT;
            updateStageTitle();
        }
    }

    private void updateStageTitle() {
        if (stage_ == null) {
            return;
        }
        String title = switch (titleMode_) {
            case DOCUMENT -> {
                String docTitle = ((pane_ != null) && pane_.isShowingDocument())
                        ? pane_.getDisplayTitle()
                        : pendingTitle_;
                yield formatWindowTitle(docTitle);
            }
            case LOADING -> formatWindowTitle(pendingTitle_);
            case ERROR -> formatWindowTitle(I18n.get("web.pdf.loadFailed.title"));
            case DEFAULT -> formatWindowTitle(null);
        };
        stage_.setTitle(title);
    }
}
