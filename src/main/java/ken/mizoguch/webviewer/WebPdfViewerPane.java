package ken.mizoguch.webviewer;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Control;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

/**
 * Built-in PDF viewer component powered by PDFBox {@link WebPdfDocument}.
 */
final class WebPdfViewerPane extends BorderPane {

    enum FitMode {
        FIT_WIDTH,
        FIT_PAGE,
        CUSTOM
    }

    private record PageCacheKey(
            long docGeneration,
            int pageIndex,
            int zoomMillis,
            int rotationDegrees,
            int scalePercent) {
    }

    private static final double MIN_ZOOM = 0.25;
    private static final double MAX_ZOOM = 4.0;
    private static final double ZOOM_STEP_SMALL = 0.15;
    private static final double ZOOM_STEP_LARGE = 0.25;
    private static final double VIEWPORT_PADDING = 36.0;
    private static final int PAGE_CACHE_MAX_ENTRIES = 4;

    private final Supplier<Stage> stageSupplier_;
    private final Supplier<List<Image>> iconsSupplier_;
    private final Runnable onClose_;
    private final ExecutorService renderExecutor_;
    private final AtomicBoolean disposed_ = new AtomicBoolean(false);
    private final AtomicLong documentGeneration_ = new AtomicLong(0);
    private final AtomicLong renderGeneration_ = new AtomicLong(0);

    private final Map<PageCacheKey, WritableImage> pageCache_ = new LinkedHashMap<>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<PageCacheKey, WritableImage> eldest) {
            return size() > PAGE_CACHE_MAX_ENTRIES;
        }
    };
    private final List<Path> tempFiles_ = new ArrayList<>();
    private volatile Path tempDir_;

    private final Button btnReload_ = new Button("↻");
    private final Label lblTitle_ = new Label();
    private final Button btnFirstPage_ = new Button("|◀");
    private final Button btnPrevPage_ = new Button("◀");
    private final javafx.scene.control.TextField txtPage_ = new javafx.scene.control.TextField("1");
    private final Label lblPageTotal_ = new Label("/ 0");
    private final Button btnNextPage_ = new Button("▶");
    private final Button btnLastPage_ = new Button("▶|");
    private final Button btnZoomOut_ = new Button("-");
    private final Button btnZoomReset_ = new Button("100%");
    private final Button btnZoomIn_ = new Button("+");
    private final ToggleButton btnFitWidth_ = new ToggleButton();
    private final ToggleButton btnFitPage_ = new ToggleButton();
    private final Button btnRotate_ = new Button("↻ 90°");
    private final Button btnSave_ = new Button();
    private final Button btnOpenExternal_ = new Button();
    private final ToolBar pdfToolBar_ = new ToolBar();

    private final ImageView imageView_ = new ImageView();
    private final StackPane pageFrame_ = new StackPane(imageView_);
    private final StackPane canvasPane_ = new StackPane(pageFrame_);
    private final ScrollPane scrollPane_ = new ScrollPane(canvasPane_);

    private final ProgressIndicator progressIndicator_ = new ProgressIndicator();
    private final Label lblLoading_ = new Label();
    private final VBox loadingOverlay_ = new VBox(10.0, progressIndicator_, lblLoading_);

    private final Label lblErrorTitle_ = new Label();
    private final Label lblErrorDetail_ = new Label();
    private final Button btnErrorRetry_ = new Button();
    private final Button btnErrorOpenExternal_ = new Button();
    private final Button btnErrorClose_ = new Button();
    private final VBox errorOverlay_ = new VBox(12.0);
    private final StackPane centerStack_ = new StackPane();

    private LadderTheme theme_ = LadderTheme.LIGHT;
    private WebPdfLoader.PdfDocument currentData_;
    private String currentUrl_;
    private Path currentSourceFile_;
    private String currentSuggestedFileName_ = "document.pdf";
    private byte[] currentRawBytes_;
    private String documentTitle_;

    // Touched ONLY on renderExecutor_
    private WebPdfDocument openDoc_;

    // Page metadata snapshots safe to read on FX thread
    private int pageCount_;
    private double[] pageBaseWidthsPt_ = new double[0];
    private double[] pageBaseHeightsPt_ = new double[0];

    private int currentPage_ = 1;
    private double zoom_ = 1.0;
    private FitMode fitMode_ = FitMode.FIT_WIDTH;
    private int rotationDegrees_ = 0;

    private Runnable onStateChanged_;
    private Consumer<String> onRetryRequested_;

    WebPdfViewerPane(Supplier<Stage> stageSupplier, Supplier<List<Image>> iconsSupplier, Runnable onClose) {
        stageSupplier_ = stageSupplier;
        iconsSupplier_ = iconsSupplier;
        onClose_ = onClose;
        renderExecutor_ = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "decotofu-pdf-renderer");
            t.setDaemon(true);
            return t;
        });

        buildUi();
        wireEvents();
        refreshLocalizedUi();
        updateControlStates(false);
    }

    private void buildUi() {
        lblTitle_.getStyleClass().add("web-pdf-title");
        lblTitle_.setMaxWidth(260.0);

        txtPage_.getStyleClass().add("web-pdf-page-input");
        txtPage_.setPrefColumnCount(4);
        txtPage_.setAlignment(Pos.CENTER);

        ToggleGroup fitGroup = new ToggleGroup();
        btnFitWidth_.setToggleGroup(fitGroup);
        btnFitPage_.setToggleGroup(fitGroup);
        btnFitWidth_.setSelected(true);
        fitGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == btnFitWidth_) {
                setFitMode(FitMode.FIT_WIDTH);
            } else if (newVal == btnFitPage_) {
                setFitMode(FitMode.FIT_PAGE);
            } else {
                setFitMode(FitMode.CUSTOM);
            }
        });

        btnReload_.setFocusTraversable(false);
        btnFirstPage_.setFocusTraversable(false);
        btnPrevPage_.setFocusTraversable(false);
        btnNextPage_.setFocusTraversable(false);
        btnLastPage_.setFocusTraversable(false);
        btnZoomOut_.setFocusTraversable(false);
        btnZoomReset_.setFocusTraversable(false);
        btnZoomIn_.setFocusTraversable(false);
        btnFitWidth_.setFocusTraversable(false);
        btnFitPage_.setFocusTraversable(false);
        btnRotate_.setFocusTraversable(false);
        btnSave_.setFocusTraversable(false);
        btnOpenExternal_.setFocusTraversable(false);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        pdfToolBar_.getStyleClass().add("web-pdf-toolbar");
        pdfToolBar_.getItems().addAll(
                btnReload_,
                lblTitle_,
                new Separator(Orientation.VERTICAL),
                btnFirstPage_,
                btnPrevPage_,
                txtPage_,
                lblPageTotal_,
                btnNextPage_,
                btnLastPage_,
                new Separator(Orientation.VERTICAL),
                btnZoomOut_,
                btnZoomReset_,
                btnZoomIn_,
                btnFitWidth_,
                btnFitPage_,
                btnRotate_,
                spacer,
                btnSave_,
                btnOpenExternal_);
        setTop(pdfToolBar_);

        imageView_.setPreserveRatio(true);
        imageView_.setSmooth(true);

        pageFrame_.getStyleClass().add("web-pdf-page-frame");
        pageFrame_.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

        canvasPane_.getStyleClass().add("web-pdf-canvas");
        canvasPane_.setAlignment(Pos.CENTER);

        scrollPane_.getStyleClass().add("web-pdf-scroll");
        scrollPane_.setFitToWidth(true);
        scrollPane_.setFitToHeight(true);
        scrollPane_.setPannable(true);

        progressIndicator_.setPrefSize(36.0, 36.0);
        loadingOverlay_.getStyleClass().add("web-pdf-overlay");
        loadingOverlay_.setAlignment(Pos.CENTER);
        loadingOverlay_.setVisible(false);
        loadingOverlay_.setManaged(false);

        lblErrorTitle_.getStyleClass().add("web-pdf-error-title");
        lblErrorDetail_.getStyleClass().add("web-pdf-error-detail");
        lblErrorDetail_.setWrapText(true);
        lblErrorDetail_.setMaxWidth(520.0);

        HBox errButtons = new HBox(8.0, btnErrorRetry_, btnErrorOpenExternal_, btnErrorClose_);
        errButtons.setAlignment(Pos.CENTER);
        if (onClose_ == null) {
            btnErrorClose_.setVisible(false);
            btnErrorClose_.setManaged(false);
        }
        VBox errorCard = new VBox(10.0, lblErrorTitle_, lblErrorDetail_, errButtons);
        errorCard.getStyleClass().add("web-pdf-error-card");
        errorCard.setAlignment(Pos.CENTER);
        errorCard.setMaxWidth(560.0);
        errorCard.setMaxHeight(Region.USE_PREF_SIZE);

        errorOverlay_.setAlignment(Pos.CENTER);
        errorOverlay_.getChildren().setAll(errorCard);
        errorOverlay_.setVisible(false);
        errorOverlay_.setManaged(false);

        centerStack_.getChildren().addAll(scrollPane_, loadingOverlay_, errorOverlay_);
        setCenter(centerStack_);
    }

    private void wireEvents() {
        btnReload_.setOnAction(e -> requestReload());
        btnFirstPage_.setOnAction(e -> goToPage(1));
        btnPrevPage_.setOnAction(e -> goToPage(currentPage_ - 1));
        btnNextPage_.setOnAction(e -> goToPage(currentPage_ + 1));
        btnLastPage_.setOnAction(e -> goToPage(pageCount_));
        txtPage_.setOnAction(e -> commitPageField());
        txtPage_.focusedProperty().addListener((obs, oldVal, focused) -> {
            if (!focused) {
                txtPage_.setText(String.valueOf(Math.max(1, currentPage_)));
            }
        });

        btnZoomOut_.setOnAction(e -> zoomOut());
        btnZoomIn_.setOnAction(e -> zoomIn());
        btnZoomReset_.setOnAction(e -> resetZoom());
        btnRotate_.setOnAction(e -> rotateClockwise());
        btnSave_.setOnAction(e -> saveAs());
        btnOpenExternal_.setOnAction(e -> openExternally());

        btnErrorRetry_.setOnAction(e -> requestReload());
        btnErrorOpenExternal_.setOnAction(e -> openExternally());
        btnErrorClose_.setOnAction(e -> {
            if (onClose_ != null) {
                onClose_.run();
            }
        });

        scrollPane_.viewportBoundsProperty().addListener((obs, oldBounds, newBounds) -> {
            if ((pageCount_ > 0) && ((fitMode_ == FitMode.FIT_WIDTH) || (fitMode_ == FitMode.FIT_PAGE))) {
                double target = computeFitZoom(newBounds);
                if ((target > 0.0) && (Math.abs(target - zoom_) / Math.max(0.01, zoom_) > 0.01)) {
                    zoom_ = target;
                    clearPageCache();
                    updateImageViewLogicalSize();
                    updateControlStates(true);
                    scheduleRenderCurrentPage();
                    notifyStateChanged();
                }
            }
        });

        addEventFilter(ScrollEvent.SCROLL, event -> {
            if (event.isShortcutDown() && (event.getDeltaY() != 0.0)) {
                if (pageCount_ > 0) {
                    if (event.getDeltaY() > 0.0) {
                        zoomIn();
                    } else {
                        zoomOut();
                    }
                    event.consume();
                }
            }
        });

        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);
    }

    private void handleKeyPressed(KeyEvent event) {
        if (txtPage_.isFocused()) {
            return;
        }
        KeyCode code = event.getCode();
        if (event.isShortcutDown() && !event.isAltDown()) {
            if (code == KeyCode.S) {
                if (hasRawBytes()) {
                    saveAs();
                    event.consume();
                }
                return;
            }
        }
        if (pageCount_ <= 0) {
            return;
        }
        if ((code == KeyCode.PAGE_UP) || (code == KeyCode.LEFT)) {
            goToPage(currentPage_ - 1);
            event.consume();
        } else if ((code == KeyCode.PAGE_DOWN) || (code == KeyCode.RIGHT)) {
            goToPage(currentPage_ + 1);
            event.consume();
        } else if (code == KeyCode.HOME) {
            goToPage(1);
            event.consume();
        } else if (code == KeyCode.END) {
            goToPage(pageCount_);
            event.consume();
        }
    }

    void setOnStateChanged(Runnable onStateChanged) {
        onStateChanged_ = onStateChanged;
    }

    void setOnRetryRequested(Consumer<String> onRetryRequested) {
        onRetryRequested_ = onRetryRequested;
        boolean hasHandler = (onRetryRequested_ != null);
        btnReload_.setVisible(hasHandler);
        btnReload_.setManaged(hasHandler);
        updateControlStates(pageCount_ > 0);
    }

    void setTheme(LadderTheme theme) {
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;
    }

    void refreshLocalizedUi() {
        setTooltipText(btnReload_, I18n.get("web.toolbar.reload"));
        setTooltipText(btnFirstPage_, I18n.get("web.pdf.firstPageTooltip"));
        setTooltipText(btnPrevPage_, I18n.get("web.pdf.prevPageTooltip"));
        setTooltipText(btnNextPage_, I18n.get("web.pdf.nextPageTooltip"));
        setTooltipText(btnLastPage_, I18n.get("web.pdf.lastPageTooltip"));
        setTooltipText(txtPage_, I18n.get("web.pdf.pageInputTooltip"));
        setTooltipText(btnZoomOut_, I18n.get("web.toolbar.zoomOutTooltip"));
        setTooltipText(btnZoomReset_, I18n.get("web.toolbar.zoomResetTooltip"));
        setTooltipText(btnZoomIn_, I18n.get("web.toolbar.zoomInTooltip"));
        btnFitWidth_.setText(I18n.get("web.pdf.fitWidth"));
        btnFitPage_.setText(I18n.get("web.pdf.fitPage"));
        btnRotate_.setText("↻ 90°");
        setTooltipText(btnRotate_, I18n.get("web.pdf.rotateTooltip"));
        btnSave_.setText(I18n.get("web.pdf.save"));
        setTooltipText(btnSave_, I18n.get("web.pdf.saveTooltip"));
        btnOpenExternal_.setText(I18n.get("web.pdf.openExternal"));
        setTooltipText(btnOpenExternal_, I18n.get("web.pdf.openExternalTooltip"));

        lblLoading_.setText(I18n.get("web.pdf.loading"));
        lblErrorTitle_.setText(I18n.get("web.pdf.loadFailed.title"));
        btnErrorRetry_.setText(I18n.get("web.pdf.loadFailed.retry"));
        btnErrorOpenExternal_.setText(I18n.get("web.pdf.openExternal"));
        btnErrorClose_.setText(I18n.get("web.pdf.close"));
        lblPageTotal_.setText(I18n.get("web.pdf.pageOf", pageCount_));
    }

    void showLoading(String url, String suggestedTitle) {
        if (disposed_.get()) {
            return;
        }
        long docGen = documentGeneration_.incrementAndGet();
        renderGeneration_.incrementAndGet();
        resetDocumentMetadata();
        currentData_ = null;
        currentUrl_ = url;
        currentSourceFile_ = null;
        currentRawBytes_ = null;
        documentTitle_ = null;
        currentSuggestedFileName_ = ((suggestedTitle != null) && !suggestedTitle.isBlank())
                ? WebPdfLoader.sanitizePdfFileName(suggestedTitle)
                : WebPdfLoader.extractSuggestedFileName(null, url);

        updateTitleLabel(currentSuggestedFileName_, url);
        imageView_.setImage(null);
        clearPageCache();

        loadingOverlay_.setVisible(true);
        loadingOverlay_.setManaged(true);
        errorOverlay_.setVisible(false);
        errorOverlay_.setManaged(false);
        updateControlStates(false);

        submitCloseDocument(docGen);
        notifyStateChanged();
    }

    void openDocument(WebPdfLoader.PdfDocument data) {
        if (disposed_.get() || (data == null) || (data.bytes() == null)) {
            return;
        }
        long docGen = documentGeneration_.incrementAndGet();
        renderGeneration_.incrementAndGet();
        resetDocumentMetadata();
        currentData_ = data;
        currentUrl_ = data.sourceUrl();
        currentSourceFile_ = data.sourceFile();
        currentRawBytes_ = data.bytes();
        currentSuggestedFileName_ = ((data.suggestedFileName() != null) && !data.suggestedFileName().isBlank())
                ? data.suggestedFileName()
                : "document.pdf";
        documentTitle_ = null;
        rotationDegrees_ = 0;

        updateTitleLabel(currentSuggestedFileName_, currentUrl_);
        imageView_.setImage(null);
        clearPageCache();

        loadingOverlay_.setVisible(true);
        loadingOverlay_.setManaged(true);
        errorOverlay_.setVisible(false);
        errorOverlay_.setManaged(false);
        updateControlStates(false);
        notifyStateChanged();

        openDocumentWithPassword(docGen, data, null, false);
    }

    void showError(String url, String detail, byte[] rawBytes, String suggestedFileName) {
        if (disposed_.get()) {
            return;
        }
        long docGen = documentGeneration_.incrementAndGet();
        renderGeneration_.incrementAndGet();
        resetDocumentMetadata();
        currentData_ = null;
        currentUrl_ = url;
        currentSourceFile_ = null;
        currentRawBytes_ = rawBytes;
        documentTitle_ = null;
        currentSuggestedFileName_ = ((suggestedFileName != null) && !suggestedFileName.isBlank())
                ? WebPdfLoader.sanitizePdfFileName(suggestedFileName)
                : WebPdfLoader.extractSuggestedFileName(null, url);

        updateTitleLabel(currentSuggestedFileName_, url);
        imageView_.setImage(null);
        clearPageCache();

        loadingOverlay_.setVisible(false);
        loadingOverlay_.setManaged(false);

        lblErrorDetail_.setText((detail != null) ? detail : "");
        boolean canRetry = (onRetryRequested_ != null) && WebPdfViewerWindow.isReloadableUrl(url);
        btnErrorRetry_.setVisible(canRetry);
        btnErrorRetry_.setManaged(canRetry);
        boolean canExport = hasRawBytes();
        btnErrorOpenExternal_.setVisible(canExport);
        btnErrorOpenExternal_.setManaged(canExport);

        errorOverlay_.setVisible(true);
        errorOverlay_.setManaged(true);
        updateControlStates(false);

        submitCloseDocument(docGen);
        notifyStateChanged();
    }

    void clearDocument() {
        long docGen = documentGeneration_.incrementAndGet();
        renderGeneration_.incrementAndGet();
        resetDocumentMetadata();
        currentData_ = null;
        currentUrl_ = null;
        currentSourceFile_ = null;
        currentRawBytes_ = null;
        documentTitle_ = null;
        imageView_.setImage(null);
        clearPageCache();
        loadingOverlay_.setVisible(false);
        loadingOverlay_.setManaged(false);
        errorOverlay_.setVisible(false);
        errorOverlay_.setManaged(false);
        updateControlStates(false);
        if (!disposed_.get()) {
            submitCloseDocument(docGen);
        }
    }

    void zoomIn() {
        if (pageCount_ <= 0) {
            return;
        }
        double step = (zoom_ >= 1.5 - 1e-6) ? ZOOM_STEP_LARGE : ZOOM_STEP_SMALL;
        setCustomZoom(zoom_ + step);
    }

    void zoomOut() {
        if (pageCount_ <= 0) {
            return;
        }
        double step = (zoom_ > 1.5 + 1e-6) ? ZOOM_STEP_LARGE : ZOOM_STEP_SMALL;
        setCustomZoom(zoom_ - step);
    }

    void resetZoom() {
        if (pageCount_ <= 0) {
            return;
        }
        setCustomZoom(1.0);
    }

    double getZoom() {
        return zoom_;
    }

    String getCurrentUrl() {
        return currentUrl_;
    }

    String getDisplayTitle() {
        if ((documentTitle_ != null) && !documentTitle_.isBlank()) {
            return documentTitle_;
        }
        if ((currentSuggestedFileName_ != null) && !currentSuggestedFileName_.isBlank()) {
            return currentSuggestedFileName_;
        }
        return I18n.get("web.pdf.badge");
    }

    boolean isShowingDocument() {
        return pageCount_ > 0;
    }

    boolean isPageInputFocused() {
        return txtPage_.isFocused();
    }

    void dispose() {
        if (!disposed_.compareAndSet(false, true)) {
            return;
        }
        documentGeneration_.incrementAndGet();
        renderGeneration_.incrementAndGet();
        if (Platform.isFxApplicationThread()) {
            clearPageCache();
            imageView_.setImage(null);
        }
        try {
            renderExecutor_.submit(() -> {
                closeOpenDocQuietly();
                cleanupTempFiles();
            });
        } catch (RejectedExecutionException ignored) {
            cleanupTempFiles();
        }
        renderExecutor_.shutdown();
    }

    private void openDocumentWithPassword(
            long docGen,
            WebPdfLoader.PdfDocument data,
            String password,
            boolean retryingIncorrectPassword) {
        if (disposed_.get()) {
            return;
        }
        try {
            renderExecutor_.submit(() -> {
                if (disposed_.get() || (docGen != documentGeneration_.get())) {
                    return;
                }
                closeOpenDocQuietly();
                WebPdfDocument opened = null;
                try {
                    WebPdfDocument doc = WebPdfDocument.open(data.bytes(), password);
                    opened = doc;
                    if (disposed_.get() || (docGen != documentGeneration_.get())) {
                        closeQuietly(doc);
                        opened = null;
                        return;
                    }
                    int count = doc.getPageCount();
                    double[] widths = new double[count];
                    double[] heights = new double[count];
                    for (int i = 0; i < count; i++) {
                        if (disposed_.get() || (docGen != documentGeneration_.get())) {
                            closeQuietly(doc);
                            opened = null;
                            return;
                        }
                        widths[i] = doc.getPageWidthPt(i, 0);
                        heights[i] = doc.getPageHeightPt(i, 0);
                    }
                    String docTitle = doc.getDocumentTitle();
                    if (disposed_.get() || (docGen != documentGeneration_.get())) {
                        closeQuietly(doc);
                        opened = null;
                        return;
                    }
                    openDoc_ = doc;
                    opened = null;
                    Platform.runLater(() -> onDocumentOpened(docGen, data, count, widths, heights, docTitle));
                } catch (InvalidPasswordException ex) {
                    closeQuietly(opened);
                    Platform.runLater(() -> {
                        if (disposed_.get() || (docGen != documentGeneration_.get())) {
                            return;
                        }
                        Optional<String> entered = promptForPassword(data.suggestedFileName(), retryingIncorrectPassword);
                        if (disposed_.get() || (docGen != documentGeneration_.get())) {
                            return;
                        }
                        if (entered.isPresent()) {
                            openDocumentWithPassword(docGen, data, entered.get(), true);
                        } else {
                            showError(data.sourceUrl(), I18n.get("web.pdf.loadFailed.passwordCancelled"),
                                    data.bytes(), data.suggestedFileName());
                        }
                    });
                } catch (IOException | RuntimeException ex) {
                    closeQuietly(opened);
                    String detail = WebViewer.summarizeThrowable(ex);
                    Console.writeStackTrace(WebPdfViewerPane.class.getName(), ex);
                    Platform.runLater(() -> {
                        if (!disposed_.get() && (docGen == documentGeneration_.get())) {
                            showError(data.sourceUrl(), detail, data.bytes(), data.suggestedFileName());
                        }
                    });
                }
            });
        } catch (RejectedExecutionException ignored) {
        }
    }

    private void onDocumentOpened(
            long docGen,
            WebPdfLoader.PdfDocument data,
            int pageCount,
            double[] widthsPt,
            double[] heightsPt,
            String docTitle) {
        if (disposed_.get() || (docGen != documentGeneration_.get())) {
            return;
        }
        pageCount_ = pageCount;
        pageBaseWidthsPt_ = widthsPt;
        pageBaseHeightsPt_ = heightsPt;
        documentTitle_ = docTitle;
        currentPage_ = clampPage(data.initialPage(), pageCount);

        updateTitleLabel(getDisplayTitle(), data.sourceUrl());

        loadingOverlay_.setVisible(false);
        loadingOverlay_.setManaged(false);
        errorOverlay_.setVisible(false);
        errorOverlay_.setManaged(false);

        if ((fitMode_ == FitMode.FIT_WIDTH) || (fitMode_ == FitMode.FIT_PAGE)) {
            double fitZoom = computeFitZoom(scrollPane_.getViewportBounds());
            if (fitZoom > 0.0) {
                zoom_ = fitZoom;
            }
        }
        updateControlStates(true);
        notifyStateChanged();
        scheduleRenderCurrentPage();
    }

    private void goToPage(int targetPage) {
        if (pageCount_ <= 0) {
            return;
        }
        int clamped = clampPage(targetPage, pageCount_);
        if (clamped == currentPage_) {
            txtPage_.setText(String.valueOf(currentPage_));
            return;
        }
        currentPage_ = clamped;
        scrollPane_.setVvalue(0.0);
        if ((fitMode_ == FitMode.FIT_WIDTH) || (fitMode_ == FitMode.FIT_PAGE)) {
            double fitZoom = computeFitZoom(scrollPane_.getViewportBounds());
            if ((fitZoom > 0.0) && (Math.abs(fitZoom - zoom_) / Math.max(0.01, zoom_) > 0.01)) {
                zoom_ = fitZoom;
                clearPageCache();
            }
        }
        updateControlStates(true);
        notifyStateChanged();
        scheduleRenderCurrentPage();
    }

    private void commitPageField() {
        if (pageCount_ <= 0) {
            return;
        }
        String raw = txtPage_.getText();
        if (raw == null) {
            txtPage_.setText(String.valueOf(currentPage_));
            return;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            goToPage(parsed);
        } catch (NumberFormatException ex) {
            txtPage_.setText(String.valueOf(currentPage_));
        }
    }

    private void setFitMode(FitMode mode) {
        fitMode_ = mode;
        if ((pageCount_ > 0) && ((mode == FitMode.FIT_WIDTH) || (mode == FitMode.FIT_PAGE))) {
            double target = computeFitZoom(scrollPane_.getViewportBounds());
            if (target > 0.0) {
                zoom_ = target;
                clearPageCache();
                updateImageViewLogicalSize();
                updateControlStates(true);
                notifyStateChanged();
                scheduleRenderCurrentPage();
            }
        }
    }

    private void setCustomZoom(double targetZoom) {
        double clamped = clampZoom(targetZoom);
        fitMode_ = FitMode.CUSTOM;
        if (btnFitWidth_.isSelected()) {
            btnFitWidth_.setSelected(false);
        }
        if (btnFitPage_.isSelected()) {
            btnFitPage_.setSelected(false);
        }
        if (Math.abs(clamped - zoom_) < 1e-4) {
            return;
        }
        zoom_ = clamped;
        clearPageCache();
        updateImageViewLogicalSize();
        updateControlStates(true);
        notifyStateChanged();
        scheduleRenderCurrentPage();
    }

    private void rotateClockwise() {
        if (pageCount_ <= 0) {
            return;
        }
        rotationDegrees_ = WebPdfDocument.normalizeRotation(rotationDegrees_ + 90);
        clearPageCache();
        if ((fitMode_ == FitMode.FIT_WIDTH) || (fitMode_ == FitMode.FIT_PAGE)) {
            double target = computeFitZoom(scrollPane_.getViewportBounds());
            if (target > 0.0) {
                zoom_ = target;
            }
        }
        updateImageViewLogicalSize();
        updateControlStates(true);
        notifyStateChanged();
        scheduleRenderCurrentPage();
    }

    private void scheduleRenderCurrentPage() {
        if (disposed_.get() || (pageCount_ <= 0)) {
            return;
        }
        long docGen = documentGeneration_.get();
        int pageIndex = currentPage_ - 1;
        double zoom = zoom_;
        int rotation = rotationDegrees_;
        double outputScale = currentOutputScale();

        PageCacheKey key = new PageCacheKey(
                docGen,
                pageIndex,
                (int) Math.round(zoom * 1000.0),
                rotation,
                (int) Math.round(outputScale * 100.0));
        WritableImage cached = pageCache_.get(key);
        if (cached != null) {
            imageView_.setImage(cached);
            updateImageViewLogicalSize();
            return;
        }

        long renderGen = renderGeneration_.incrementAndGet();
        try {
            renderExecutor_.submit(() -> {
                if (disposed_.get() || (docGen != documentGeneration_.get()) || (renderGen != renderGeneration_.get())) {
                    return;
                }
                WebPdfDocument doc = openDoc_;
                if (doc == null) {
                    return;
                }
                try {
                    WebPdfDocument.RenderedPage rendered = doc.renderPage(pageIndex, zoom, outputScale, rotation);
                    if (disposed_.get() || (docGen != documentGeneration_.get()) || (renderGen != renderGeneration_.get())) {
                        return;
                    }
                    WritableImage fxImage = SwingFXUtils.toFXImage(rendered.image(), null);
                    Platform.runLater(() -> {
                        if (disposed_.get()
                                || (docGen != documentGeneration_.get())
                                || (renderGen != renderGeneration_.get())) {
                            return;
                        }
                        pageCache_.put(key, fxImage);
                        imageView_.setImage(fxImage);
                        imageView_.setFitWidth(rendered.logicalWidth());
                        imageView_.setFitHeight(rendered.logicalHeight());
                    });
                } catch (IOException | RuntimeException ex) {
                    Console.writeStackTrace(WebPdfViewerPane.class.getName(), ex);
                }
            });
        } catch (RejectedExecutionException ignored) {
        }
    }

    private void saveAs() {
        byte[] bytes = currentRawBytes_;
        if ((bytes == null) || (bytes.length == 0)) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.get("web.pdf.save.title"));
        chooser.setInitialFileName(currentSuggestedFileName_);
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(I18n.get("web.pdf.fileFilter"), "*.pdf"));
        Stage owner = (stageSupplier_ != null) ? stageSupplier_.get() : null;
        java.io.File selected = chooser.showSaveDialog(owner);
        if (selected == null) {
            return;
        }
        try {
            Files.write(selected.toPath(), bytes);
        } catch (IOException ex) {
            Console.writeStackTrace(WebPdfViewerPane.class.getName(), ex);
            showErrorAlert(I18n.get("web.pdf.saveFailed", WebViewer.summarizeThrowable(ex)));
        }
    }

    private void openExternally() {
        Path existingFile = currentSourceFile_;
        byte[] rawBytes = currentRawBytes_;
        if (((existingFile == null) || !Files.isRegularFile(existingFile))
                && ((rawBytes == null) || (rawBytes.length == 0))) {
            return;
        }
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            showWarningAlert(I18n.get("web.pdf.openExternalUnsupported"));
            return;
        }
        String fileNameHint = currentSuggestedFileName_;
        Thread opener = new Thread(() -> {
            try {
                Path target = existingFile;
                if ((target == null) || !Files.isRegularFile(target)) {
                    if (disposed_.get()) {
                        return;
                    }
                    Path tempDir = getOrCreatePrivateTempDir();
                    String prefix = sanitizeTempPrefix(fileNameHint);
                    target = Files.createTempFile(tempDir, prefix + "-", ".pdf");
                    Files.write(target, rawBytes);
                    boolean keep = false;
                    synchronized (tempFiles_) {
                        if (!disposed_.get()) {
                            tempFiles_.add(target);
                            keep = true;
                        }
                    }
                    if (!keep) {
                        Files.deleteIfExists(target);
                        return;
                    }
                }
                Desktop.getDesktop().open(target.toFile());
            } catch (IOException | RuntimeException ex) {
                Console.writeStackTrace(WebPdfViewerPane.class.getName(), ex);
                String msg = I18n.get("web.pdf.openExternalFailed", WebViewer.summarizeThrowable(ex));
                Platform.runLater(() -> showWarningAlert(msg));
            }
        }, "decotofu-pdf-external-open");
        opener.setDaemon(true);
        opener.start();
    }

    private Optional<String> promptForPassword(String fileName, boolean incorrect) {
        Dialog<String> dialog = new Dialog<>();
        configureDialog(dialog, I18n.get("web.pdf.password.title"));
        String labelText = I18n.get(
                incorrect ? "web.pdf.password.incorrect" : "web.pdf.password.prompt",
                (fileName != null) ? fileName : "document.pdf");
        Label promptLabel = new Label(labelText);
        promptLabel.setWrapText(true);
        PasswordField passwordField = new PasswordField();
        VBox box = new VBox(8.0, promptLabel, passwordField);
        box.setPrefWidth(360.0);
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(btn -> (btn != null && btn.getButtonData() == ButtonBar.ButtonData.OK_DONE)
                ? passwordField.getText()
                : null);
        Platform.runLater(passwordField::requestFocus);
        return dialog.showAndWait();
    }

    private void showWarningAlert(String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        configureDialog(alert, I18n.get("web.alert.title"));
        alert.getDialogPane().setContentText(message);
        alert.showAndWait();
    }

    private void showErrorAlert(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        configureDialog(alert, I18n.get("web.error.badge"));
        alert.getDialogPane().setContentText(message);
        alert.showAndWait();
    }

    private void configureDialog(Dialog<?> dialog, String title) {
        Stage owner = (stageSupplier_ != null) ? stageSupplier_.get() : null;
        if (owner != null) {
            dialog.initOwner(owner);
        }
        List<Image> icons = (iconsSupplier_ != null) ? iconsSupplier_.get() : null;
        if ((icons != null) && !icons.isEmpty() && (dialog.getDialogPane().getScene() != null)
                && (dialog.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(icons);
        }
        dialog.setResizable(true);
        dialog.setTitle(title);
        dialog.getDialogPane().setHeaderText(null);
        if (dialog.getDialogPane().getScene() != null) {
            LadderTheme.applyToScene(dialog.getDialogPane().getScene(), theme_);
        }
    }

    private void submitCloseDocument(long docGen) {
        try {
            renderExecutor_.submit(() -> {
                if (docGen == documentGeneration_.get()) {
                    closeOpenDocQuietly();
                }
            });
        } catch (RejectedExecutionException ignored) {
        }
    }

    private void closeOpenDocQuietly() {
        WebPdfDocument doc = openDoc_;
        openDoc_ = null;
        closeQuietly(doc);
    }

    private static void closeQuietly(WebPdfDocument doc) {
        if (doc != null) {
            try {
                doc.close();
            } catch (IOException ignored) {
            }
        }
    }

    private Path getOrCreatePrivateTempDir() throws IOException {
        synchronized (tempFiles_) {
            if ((tempDir_ != null) && Files.isDirectory(tempDir_)) {
                return tempDir_;
            }
            Path dir;
            try {
                Set<PosixFilePermission> perms = PosixFilePermissions.fromString("rwx------");
                dir = Files.createTempDirectory("decotofu-pdf-", PosixFilePermissions.asFileAttribute(perms));
            } catch (UnsupportedOperationException ex) {
                dir = Files.createTempDirectory("decotofu-pdf-");
            }
            tempDir_ = dir;
            return dir;
        }
    }

    private void cleanupTempFiles() {
        List<Path> snapshot;
        Path dir;
        synchronized (tempFiles_) {
            snapshot = new ArrayList<>(tempFiles_);
            tempFiles_.clear();
            dir = tempDir_;
            tempDir_ = null;
        }
        for (Path p : snapshot) {
            try {
                Files.deleteIfExists(p);
            } catch (IOException ignored) {
            }
        }
        if (dir != null) {
            try {
                Files.deleteIfExists(dir);
            } catch (IOException ignored) {
            }
        }
    }

    private void resetDocumentMetadata() {
        pageCount_ = 0;
        pageBaseWidthsPt_ = new double[0];
        pageBaseHeightsPt_ = new double[0];
        currentPage_ = 1;
        rotationDegrees_ = 0;
    }

    private void clearPageCache() {
        pageCache_.clear();
    }

    private double currentOutputScale() {
        Stage stage = (stageSupplier_ != null) ? stageSupplier_.get() : null;
        if (stage == null) {
            return 1.0;
        }
        double scale = Math.max(stage.getOutputScaleX(), stage.getOutputScaleY());
        return (Double.isFinite(scale) && (scale > 1.0)) ? scale : 1.0;
    }

    private double effectivePageWidthPt() {
        if ((currentPage_ < 1) || (currentPage_ > pageCount_)) {
            return 595.0;
        }
        int idx = currentPage_ - 1;
        return ((rotationDegrees_ == 90) || (rotationDegrees_ == 270))
                ? pageBaseHeightsPt_[idx]
                : pageBaseWidthsPt_[idx];
    }

    private double effectivePageHeightPt() {
        if ((currentPage_ < 1) || (currentPage_ > pageCount_)) {
            return 842.0;
        }
        int idx = currentPage_ - 1;
        return ((rotationDegrees_ == 90) || (rotationDegrees_ == 270))
                ? pageBaseWidthsPt_[idx]
                : pageBaseHeightsPt_[idx];
    }

    private double computeFitZoom(Bounds viewport) {
        if ((viewport == null) || (viewport.getWidth() <= 48.0) || (viewport.getHeight() <= 48.0)
                || (pageCount_ <= 0)) {
            return 1.0;
        }
        double availW = Math.max(80.0, viewport.getWidth() - VIEWPORT_PADDING);
        double availH = Math.max(80.0, viewport.getHeight() - VIEWPORT_PADDING);
        double ptToPx = (double) WebPdfDocument.BASE_SCREEN_DPI / (double) WebPdfDocument.PDF_USER_SPACE_DPI;
        double pageWAt100 = effectivePageWidthPt() * ptToPx;
        double pageHAt100 = effectivePageHeightPt() * ptToPx;
        if ((pageWAt100 <= 0.0) || (pageHAt100 <= 0.0)) {
            return 1.0;
        }
        double rawZoom = (fitMode_ == FitMode.FIT_PAGE)
                ? Math.min(availW / pageWAt100, availH / pageHAt100)
                : (availW / pageWAt100);
        return clampZoom(rawZoom);
    }

    private void updateImageViewLogicalSize() {
        if (pageCount_ <= 0) {
            return;
        }
        double ptToPx = (double) WebPdfDocument.BASE_SCREEN_DPI / (double) WebPdfDocument.PDF_USER_SPACE_DPI;
        imageView_.setFitWidth(effectivePageWidthPt() * ptToPx * zoom_);
        imageView_.setFitHeight(effectivePageHeightPt() * ptToPx * zoom_);
    }

    private void updateControlStates(boolean hasDoc) {
        boolean hasReloadHandler = (onRetryRequested_ != null);
        btnReload_.setVisible(hasReloadHandler);
        btnReload_.setManaged(hasReloadHandler);
        btnReload_.setDisable(!hasReloadHandler
                || loadingOverlay_.isVisible()
                || !WebPdfViewerWindow.isReloadableUrl(currentUrl_));

        btnFirstPage_.setDisable(!hasDoc || (currentPage_ <= 1));
        btnPrevPage_.setDisable(!hasDoc || (currentPage_ <= 1));
        txtPage_.setDisable(!hasDoc || (pageCount_ <= 1));
        txtPage_.setText(hasDoc ? String.valueOf(currentPage_) : "0");
        lblPageTotal_.setText(I18n.get("web.pdf.pageOf", pageCount_));
        btnNextPage_.setDisable(!hasDoc || (currentPage_ >= pageCount_));
        btnLastPage_.setDisable(!hasDoc || (currentPage_ >= pageCount_));

        btnZoomOut_.setDisable(!hasDoc || (zoom_ <= MIN_ZOOM + 1e-4));
        btnZoomIn_.setDisable(!hasDoc || (zoom_ >= MAX_ZOOM - 1e-4));
        btnZoomReset_.setDisable(!hasDoc);
        btnZoomReset_.setText(Math.round(zoom_ * 100.0) + "%");
        btnFitWidth_.setDisable(!hasDoc);
        btnFitPage_.setDisable(!hasDoc);
        btnRotate_.setDisable(!hasDoc);

        boolean canExport = hasRawBytes();
        btnSave_.setDisable(!canExport);
        btnOpenExternal_.setDisable(!canExport && !hasSourceFile());
    }

    private boolean hasRawBytes() {
        return (currentRawBytes_ != null) && (currentRawBytes_.length > 0);
    }

    private boolean hasSourceFile() {
        return (currentSourceFile_ != null) && Files.isRegularFile(currentSourceFile_);
    }

    private void updateTitleLabel(String title, String fullUrl) {
        String safeTitle = ((title != null) && !title.isBlank()) ? title : I18n.get("web.pdf.badge");
        lblTitle_.setText(safeTitle);
        String tooltipText = ((fullUrl != null) && !fullUrl.isBlank()) ? fullUrl : safeTitle;
        setTooltipText(lblTitle_, tooltipText);
    }

    private void notifyStateChanged() {
        if (onStateChanged_ != null) {
            onStateChanged_.run();
        }
    }

    void requestReload() {
        if (!loadingOverlay_.isVisible()
                && (onRetryRequested_ != null)
                && WebPdfViewerWindow.isReloadableUrl(currentUrl_)) {
            onRetryRequested_.accept(currentUrl_);
        }
    }

    private static int clampPage(int page, int pageCount) {
        if (pageCount <= 0) {
            return 1;
        }
        return Math.max(1, Math.min(page, pageCount));
    }

    private static double clampZoom(double zoom) {
        if (!Double.isFinite(zoom)) {
            return 1.0;
        }
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }

    private static String sanitizeTempPrefix(String fileName) {
        String base = (fileName != null) ? fileName : "document";
        if (base.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            base = base.substring(0, base.length() - 4);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < base.length() && sb.length() < 32; i++) {
            char c = base.charAt(i);
            if (((c >= 'a') && (c <= 'z')) || ((c >= 'A') && (c <= 'Z'))
                    || ((c >= '0') && (c <= '9')) || (c == '-') || (c == '_')) {
                sb.append(c);
            }
        }
        while (sb.length() < 3) {
            sb.append("pdf");
        }
        return sb.toString();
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
}
