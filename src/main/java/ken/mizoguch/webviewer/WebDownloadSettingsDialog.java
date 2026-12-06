package ken.mizoguch.webviewer;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;

/**
 * Non-modal dialog allowing the user to configure download save behavior (Save As vs. Auto-save)
 * and the default download folder.
 */
final class WebDownloadSettingsDialog {

    private static volatile WebDownloadSettingsDialog instance_;

    private final Stage stage_;
    private final Label lblDesc_ = new Label();
    private final RadioButton radioAsk_ = new RadioButton();
    private final RadioButton radioAuto_ = new RadioButton();
    private final ToggleGroup modeGroup_ = new ToggleGroup();
    private final Label lblFolder_ = new Label();
    private final TextField txtFolder_ = new TextField();
    private final Button btnBrowse_ = new Button();
    private final Button btnReset_ = new Button();
    private final Label lblValidation_ = new Label();
    private final Button btnSave_ = new Button();
    private final Button btnCancel_ = new Button();
    private final Consumer<Locale> localeListener_;

    private BiConsumer<WebDownloadSupport.DownloadMode, String> onSaved_;
    private boolean hasValidationError_;

    private WebDownloadSettingsDialog(Stage owner, List<Image> icons, LadderTheme theme) {
        stage_ = new Stage(StageStyle.DECORATED);
        if (owner != null) {
            stage_.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty()) {
            stage_.getIcons().addAll(icons);
        }

        lblDesc_.setWrapText(true);
        radioAsk_.setToggleGroup(modeGroup_);
        radioAuto_.setToggleGroup(modeGroup_);
        VBox modeBox = new VBox(6.0, radioAsk_, radioAuto_);

        HBox.setHgrow(txtFolder_, Priority.ALWAYS);
        HBox folderRow = new HBox(8.0, txtFolder_, btnBrowse_, btnReset_);
        folderRow.setAlignment(Pos.CENTER_LEFT);
        VBox folderBox = new VBox(6.0, lblFolder_, folderRow);

        lblValidation_.setWrapText(true);
        lblValidation_.setVisible(false);
        lblValidation_.setManaged(false);
        lblValidation_.getStyleClass().add("status-error");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(8.0, spacer, btnSave_, btnCancel_);
        footer.setAlignment(Pos.CENTER_RIGHT);

        VBox root = new VBox(12.0, lblDesc_, modeBox, folderBox, lblValidation_, footer);
        root.setPadding(new Insets(14.0));
        Scene scene = new Scene(root, 540.0, 265.0);
        stage_.setScene(scene);
        stage_.setMinWidth(440.0);
        stage_.setMinHeight(240.0);
        applySceneTheme(theme);

        btnSave_.setDefaultButton(true);
        btnCancel_.setCancelButton(true);

        txtFolder_.textProperty().addListener((obs, oldVal, newVal) -> clearValidation());
        btnBrowse_.setOnAction(e -> handleBrowse());
        btnReset_.setOnAction(e -> {
            txtFolder_.clear();
            clearValidation();
        });
        btnSave_.setOnAction(e -> handleSave());
        btnCancel_.setOnAction(e -> stage_.close());

        localeListener_ = locale -> Platform.runLater(this::applyLocalizedTexts);
        stage_.setOnHidden(e -> I18n.removeListener(localeListener_));

        applyLocalizedTexts();
    }

    static void show(
            Stage owner,
            List<Image> icons,
            LadderTheme theme,
            WebDownloadSupport.DownloadMode mode,
            String downloadDir,
            BiConsumer<WebDownloadSupport.DownloadMode, String> onSaved) {
        if (!Platform.isFxApplicationThread()) {
            try {
                Platform.runLater(() -> show(owner, icons, theme, mode, downloadDir, onSaved));
            } catch (IllegalStateException ignored) {
            }
            return;
        }
        if (instance_ == null) {
            instance_ = new WebDownloadSettingsDialog(owner, icons, theme);
        } else {
            instance_.applySceneTheme(theme);
            instance_.applyLocalizedTexts();
        }
        instance_.setData(mode, downloadDir, onSaved);
        I18n.removeListener(instance_.localeListener_);
        I18n.addListener(instance_.localeListener_);
        if (!instance_.stage_.isShowing()) {
            instance_.stage_.show();
        }
        instance_.stage_.toFront();
        instance_.stage_.requestFocus();
    }

    static void applyTheme(LadderTheme theme) {
        if (instance_ == null) {
            return;
        }
        Runnable task = () -> {
            WebDownloadSettingsDialog dlg = instance_;
            if (dlg != null) {
                dlg.applySceneTheme(theme);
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

    static void closeIfShowing() {
        if (instance_ == null) {
            return;
        }
        Runnable task = () -> {
            WebDownloadSettingsDialog dlg = instance_;
            if (dlg == null) {
                return;
            }
            I18n.removeListener(dlg.localeListener_);
            if (dlg.stage_.isShowing()) {
                dlg.stage_.close();
            }
            instance_ = null;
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

    private void applySceneTheme(LadderTheme theme) {
        LadderTheme resolved = (theme != null) ? theme : LadderTheme.LIGHT;
        LadderTheme.applyToScene(stage_.getScene(), resolved);
    }

    private void applyLocalizedTexts() {
        stage_.setTitle(I18n.get("web.downloadSettings.title"));
        lblDesc_.setText(I18n.get("web.downloadSettings.desc"));
        radioAsk_.setText(I18n.get("web.downloadSettings.modeAsk"));
        radioAuto_.setText(I18n.get("web.downloadSettings.modeAuto"));
        lblFolder_.setText(I18n.get("web.downloadSettings.folderLabel"));
        txtFolder_.setPromptText(WebDownloadSupport.defaultDownloadDirectory().toString());
        btnBrowse_.setText(I18n.get("web.downloadSettings.browse"));
        btnReset_.setText(I18n.get("web.downloadSettings.reset"));
        btnSave_.setText(I18n.get("web.downloadSettings.save"));
        btnCancel_.setText(I18n.get("dialog.button.cancel"));
        if (hasValidationError_) {
            lblValidation_.setText(I18n.get("web.downloadSettings.invalidFolder"));
        }
    }

    private void setData(
            WebDownloadSupport.DownloadMode mode,
            String downloadDir,
            BiConsumer<WebDownloadSupport.DownloadMode, String> onSaved) {
        onSaved_ = onSaved;
        if (mode == WebDownloadSupport.DownloadMode.AUTO) {
            radioAuto_.setSelected(true);
        } else {
            radioAsk_.setSelected(true);
        }
        txtFolder_.setText(WebDownloadSupport.normalizeConfiguredDir(downloadDir));
        clearValidation();
    }

    private void handleBrowse() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(I18n.get("web.downloadSettings.browseTitle"));
        Path current = WebDownloadSupport.resolveDownloadDirectory(txtFolder_.getText());
        if ((current != null) && Files.isDirectory(current)) {
            chooser.setInitialDirectory(current.toFile());
        } else {
            Path home = Path.of(System.getProperty("user.home", "."));
            if (Files.isDirectory(home)) {
                chooser.setInitialDirectory(home.toFile());
            }
        }
        File chosen = chooser.showDialog(stage_);
        if (chosen != null) {
            txtFolder_.setText(chosen.toPath().toString());
            clearValidation();
        }
    }

    private void handleSave() {
        String rawDir = txtFolder_.getText();
        if (!WebDownloadSupport.isValidConfiguredDir(rawDir)) {
            showValidation();
            return;
        }
        WebDownloadSupport.DownloadMode selectedMode = radioAuto_.isSelected()
                ? WebDownloadSupport.DownloadMode.AUTO
                : WebDownloadSupport.DownloadMode.ASK;
        String normalizedDir = WebDownloadSupport.normalizeConfiguredDir(rawDir);
        if (onSaved_ != null) {
            onSaved_.accept(selectedMode, normalizedDir);
        }
        stage_.close();
    }

    private void showValidation() {
        hasValidationError_ = true;
        lblValidation_.setText(I18n.get("web.downloadSettings.invalidFolder"));
        lblValidation_.setVisible(true);
        lblValidation_.setManaged(true);
    }

    private void clearValidation() {
        hasValidationError_ = false;
        lblValidation_.setText("");
        lblValidation_.setVisible(false);
        lblValidation_.setManaged(false);
    }
}
