package ken.mizoguch.webviewer;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.Stage;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;

/**
 * Compact bottom status strip displaying active download progress and completion actions.
 */
final class WebDownloadBar extends HBox {

    private enum BarState {
        HIDDEN,
        IN_PROGRESS,
        COMPLETED,
        FAILED
    }

    private final Supplier<Stage> stageSupplier_;
    private final Supplier<List<Image>> iconsSupplier_;
    private final Consumer<Path> onViewPdf_;
    private final Runnable onOpenSettings_;

    private final Label lblMessage_ = new Label();
    private final ProgressBar progressBar_ = new ProgressBar(0.0);
    private final Button btnCancel_ = new Button();
    private final Button btnViewPdf_ = new Button();
    private final Button btnOpenFile_ = new Button();
    private final Button btnOpenFolder_ = new Button();
    private final Button btnSettings_ = new Button();
    private final Button btnDismiss_ = new Button("×");

    private LadderTheme theme_ = LadderTheme.LIGHT;
    private BarState state_ = BarState.HIDDEN;
    private String lastFileName_ = "";
    private long lastBytesRead_;
    private long lastTotalBytes_ = -1L;
    private Path lastSavedFile_;
    private String lastErrorDetail_ = "";
    private Runnable currentCancelAction_;
    private long activeBarId_;

    WebDownloadBar(
            Supplier<Stage> stageSupplier,
            Supplier<List<Image>> iconsSupplier,
            Consumer<Path> onViewPdf,
            Runnable onOpenSettings) {
        stageSupplier_ = stageSupplier;
        iconsSupplier_ = iconsSupplier;
        onViewPdf_ = onViewPdf;
        onOpenSettings_ = onOpenSettings;

        getStyleClass().add("web-download-bar");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(8.0);
        setVisible(false);
        setManaged(false);

        lblMessage_.getStyleClass().add("web-download-label");
        lblMessage_.setMaxWidth(Double.MAX_VALUE);
        lblMessage_.setMinWidth(0.0);
        HBox.setHgrow(lblMessage_, Priority.ALWAYS);

        progressBar_.getStyleClass().add("web-download-progress");
        progressBar_.setPrefWidth(140.0);
        progressBar_.setMinWidth(90.0);
        progressBar_.setMaxWidth(180.0);

        btnCancel_.setFocusTraversable(false);
        btnViewPdf_.setFocusTraversable(false);
        btnOpenFile_.setFocusTraversable(false);
        btnOpenFolder_.setFocusTraversable(false);
        btnSettings_.setFocusTraversable(false);
        btnDismiss_.setFocusTraversable(false);

        btnCancel_.setOnAction(e -> {
            Runnable action = currentCancelAction_;
            currentCancelAction_ = null;
            if (action != null) {
                action.run();
            }
        });
        btnViewPdf_.setOnAction(e -> {
            if ((onViewPdf_ != null) && (lastSavedFile_ != null) && Files.isRegularFile(lastSavedFile_)) {
                onViewPdf_.accept(lastSavedFile_);
            }
        });
        btnOpenFile_.setOnAction(e -> {
            if (lastSavedFile_ != null) {
                openPathOnDesktop(lastSavedFile_);
            }
        });
        btnOpenFolder_.setOnAction(e -> {
            if (lastSavedFile_ != null) {
                Path parent = lastSavedFile_.getParent();
                if (parent != null) {
                    openPathOnDesktop(parent);
                }
            }
        });
        btnSettings_.setOnAction(e -> {
            if (onOpenSettings_ != null) {
                onOpenSettings_.run();
            }
        });
        btnDismiss_.setOnAction(e -> hideBar());

        getChildren().addAll(
                lblMessage_,
                progressBar_,
                btnCancel_,
                btnViewPdf_,
                btnOpenFile_,
                btnOpenFolder_,
                btnSettings_,
                btnDismiss_);

        refreshLocalizedUi();
    }

    void setTheme(LadderTheme theme) {
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;
    }

    void showInProgress(String fileName, long bytesRead, long totalBytes, Runnable onCancel) {
        showInProgress(0L, fileName, bytesRead, totalBytes, onCancel);
    }

    void showInProgress(long barId, String fileName, long bytesRead, long totalBytes, Runnable onCancel) {
        activeBarId_ = barId;
        state_ = BarState.IN_PROGRESS;
        lastFileName_ = (fileName != null) ? fileName : "";
        lastBytesRead_ = Math.max(0L, bytesRead);
        lastTotalBytes_ = totalBytes;
        lastSavedFile_ = null;
        lastErrorDetail_ = "";
        currentCancelAction_ = onCancel;

        lblMessage_.getStyleClass().remove("web-download-error");
        setControlVisible(progressBar_, true);
        setControlVisible(btnCancel_, onCancel != null);
        setControlVisible(btnViewPdf_, false);
        setControlVisible(btnOpenFile_, false);
        setControlVisible(btnOpenFolder_, false);

        applyProgressUi();
        setVisible(true);
        setManaged(true);
    }

    void updateProgress(String fileName, long bytesRead, long totalBytes) {
        updateProgress(activeBarId_, fileName, bytesRead, totalBytes);
    }

    void updateProgress(long barId, String fileName, long bytesRead, long totalBytes) {
        if ((barId != activeBarId_) || ((state_ != BarState.IN_PROGRESS) && (state_ != BarState.HIDDEN))) {
            return;
        }
        state_ = BarState.IN_PROGRESS;
        if ((fileName != null) && !fileName.isBlank()) {
            lastFileName_ = fileName;
        }
        lastBytesRead_ = Math.max(0L, bytesRead);
        lastTotalBytes_ = totalBytes;

        lblMessage_.getStyleClass().remove("web-download-error");
        setControlVisible(progressBar_, true);
        setControlVisible(btnCancel_, currentCancelAction_ != null);
        setControlVisible(btnViewPdf_, false);
        setControlVisible(btnOpenFile_, false);
        setControlVisible(btnOpenFolder_, false);

        applyProgressUi();
        setVisible(true);
        setManaged(true);
    }

    void showCompleted(Path savedFile, long totalBytes) {
        showCompleted(activeBarId_, savedFile, totalBytes);
    }

    void showCompleted(long barId, Path savedFile, long totalBytes) {
        activeBarId_ = barId;
        state_ = BarState.COMPLETED;
        lastSavedFile_ = savedFile;
        lastFileName_ = ((savedFile != null) && (savedFile.getFileName() != null))
                ? savedFile.getFileName().toString()
                : "";
        lastBytesRead_ = Math.max(0L, totalBytes);
        lastTotalBytes_ = totalBytes;
        lastErrorDetail_ = "";
        currentCancelAction_ = null;

        lblMessage_.getStyleClass().remove("web-download-error");
        setControlVisible(progressBar_, false);
        setControlVisible(btnCancel_, false);

        boolean canOpen = (savedFile != null) && Files.exists(savedFile);
        boolean isPdf = canOpen && lastFileName_.toLowerCase(Locale.ROOT).endsWith(".pdf");
        setControlVisible(btnViewPdf_, isPdf && (onViewPdf_ != null));
        setControlVisible(btnOpenFile_, canOpen);
        setControlVisible(btnOpenFolder_, (savedFile != null) && (savedFile.getParent() != null));

        applyCompletedUi();
        setVisible(true);
        setManaged(true);
    }

    void showFailed(String fileName, String detail) {
        showFailed(activeBarId_, fileName, detail);
    }

    void showFailed(long barId, String fileName, String detail) {
        activeBarId_ = barId;
        state_ = BarState.FAILED;
        lastFileName_ = ((fileName != null) && !fileName.isBlank()) ? fileName : "";
        lastErrorDetail_ = (detail != null) ? detail.trim() : "";
        lastSavedFile_ = null;
        currentCancelAction_ = null;

        if (!lblMessage_.getStyleClass().contains("web-download-error")) {
            lblMessage_.getStyleClass().add("web-download-error");
        }
        setControlVisible(progressBar_, false);
        setControlVisible(btnCancel_, false);
        setControlVisible(btnViewPdf_, false);
        setControlVisible(btnOpenFile_, false);
        setControlVisible(btnOpenFolder_, false);

        applyFailedUi();
        setVisible(true);
        setManaged(true);
    }

    void hideBar() {
        hideBar(activeBarId_);
    }

    void hideBar(long barId) {
        if ((barId != 0L) && (barId != activeBarId_)) {
            return;
        }
        activeBarId_ = 0L;
        state_ = BarState.HIDDEN;
        currentCancelAction_ = null;
        lblMessage_.setText("");
        setTooltipText(lblMessage_, null);
        setVisible(false);
        setManaged(false);
    }

    void refreshLocalizedUi() {
        btnCancel_.setText(I18n.get("web.download.cancel"));
        btnViewPdf_.setText(I18n.get("web.download.viewPdf"));
        btnOpenFile_.setText(I18n.get("web.download.openFile"));
        btnOpenFolder_.setText(I18n.get("web.download.openFolder"));
        btnSettings_.setText(I18n.get("web.download.settings"));
        setTooltipText(btnSettings_, I18n.get("web.menu.downloadSettings"));
        setTooltipText(btnDismiss_, I18n.get("web.download.dismissTooltip"));

        switch (state_) {
            case IN_PROGRESS -> applyProgressUi();
            case COMPLETED -> applyCompletedUi();
            case FAILED -> applyFailedUi();
            case HIDDEN -> {
            }
        }
    }

    private void applyProgressUi() {
        String name = lastFileName_.isEmpty() ? I18n.get("web.download.defaultName") : lastFileName_;
        String text;
        if (lastTotalBytes_ > 0L) {
            double ratio = Math.max(0.0, Math.min(1.0, (double) lastBytesRead_ / (double) lastTotalBytes_));
            progressBar_.setProgress(ratio);
            text = I18n.get("web.download.downloadingWithTotal",
                    name,
                    WebDownloadSupport.formatByteSize(lastBytesRead_),
                    WebDownloadSupport.formatByteSize(lastTotalBytes_));
        } else {
            progressBar_.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
            text = I18n.get("web.download.downloading",
                    name,
                    WebDownloadSupport.formatByteSize(lastBytesRead_));
        }
        lblMessage_.setText(text);
        setTooltipText(lblMessage_, text);
    }

    private void applyCompletedUi() {
        String name = lastFileName_.isEmpty() ? I18n.get("web.download.defaultName") : lastFileName_;
        String folder = ((lastSavedFile_ != null) && (lastSavedFile_.getParent() != null))
                ? lastSavedFile_.getParent().toString()
                : "";
        String text = I18n.get("web.download.completed",
                name,
                WebDownloadSupport.formatByteSize(lastTotalBytes_),
                folder);
        lblMessage_.setText(text);
        setTooltipText(lblMessage_, (lastSavedFile_ != null) ? lastSavedFile_.toString() : text);
    }

    private void applyFailedUi() {
        String name = lastFileName_.isEmpty() ? I18n.get("web.download.defaultName") : lastFileName_;
        String text = I18n.get("web.download.failed", name, lastErrorDetail_);
        lblMessage_.setText(text);
        setTooltipText(lblMessage_, text);
    }

    private void openPathOnDesktop(Path target) {
        if ((target == null) || !Files.exists(target)) {
            return;
        }
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            showWarningAlert(I18n.get("web.download.openUnsupported"));
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                Desktop.getDesktop().open(target.toFile());
            } catch (IOException | RuntimeException ex) {
                Console.writeStackTrace(WebDownloadBar.class.getName(), ex);
                String msg = I18n.get("web.download.openFailed", WebViewer.summarizeThrowable(ex));
                Platform.runLater(() -> showWarningAlert(msg));
            }
        }, "decotofu-download-open");
        thread.setDaemon(true);
        thread.start();
    }

    private void showWarningAlert(String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        Stage owner = (stageSupplier_ != null) ? stageSupplier_.get() : null;
        if (owner != null) {
            alert.initOwner(owner);
        }
        List<Image> icons = (iconsSupplier_ != null) ? iconsSupplier_.get() : null;
        if ((icons != null) && !icons.isEmpty() && (alert.getDialogPane().getScene() != null)
                && (alert.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(icons);
        }
        alert.setResizable(true);
        alert.setTitle(I18n.get("web.alert.title"));
        alert.getDialogPane().setHeaderText(null);
        alert.getDialogPane().setContentText(message);
        if (alert.getDialogPane().getScene() != null) {
            LadderTheme.applyToScene(alert.getDialogPane().getScene(), theme_);
        }
        alert.showAndWait();
    }

    private static void setControlVisible(Control control, boolean visible) {
        control.setVisible(visible);
        control.setManaged(visible);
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
