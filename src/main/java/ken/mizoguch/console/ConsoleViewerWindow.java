package ken.mizoguch.console;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import ken.mizoguch.decotofu.I18n;

/**
 * Non-modal live console log viewer backed by {@link Console}'s ring buffer and listener API.
 */
public final class ConsoleViewerWindow {

    private static final int MAX_VIEW_ENTRIES = 1000;
    private static ConsoleViewerWindow instance_;

    private final Stage stage_;
    private final ObservableList<Console.LogEntry> backingEntries_ = FXCollections.observableArrayList();
    private final FilteredList<Console.LogEntry> filteredEntries_ = new FilteredList<>(backingEntries_, e -> true);
    private final ListView<Console.LogEntry> listView_ = new ListView<>(filteredEntries_);
    private final TextField txtSearch_ = new TextField();
    private final CheckBox chkErrorsOnly_ = new CheckBox();
    private final CheckBox chkAutoScroll_ = new CheckBox();
    private final Button btnCopy_ = new Button();
    private final Button btnSave_ = new Button();
    private final Button btnClear_ = new Button();
    private final Label lblCount_ = new Label();
    private final Consumer<Console.LogEntry> logListener_;
    private final Consumer<Locale> localeListener_;
    private String currentStylesheetUrl_;

    private ConsoleViewerWindow(Stage owner, List<Image> icons, String stylesheetUrl) {
        stage_ = new Stage(StageStyle.DECORATED);
        if (owner != null) {
            stage_.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty()) {
            stage_.getIcons().addAll(icons);
        }

        chkAutoScroll_.setSelected(true);

        txtSearch_.setPrefWidth(220.0);
        HBox.setHgrow(txtSearch_, Priority.ALWAYS);

        HBox toolbar = new HBox(8.0,
                txtSearch_, chkErrorsOnly_, chkAutoScroll_, btnCopy_, btnSave_, btnClear_);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(8.0));
        toolbar.getStyleClass().add("tool-bar");

        Font mono = Font.font("Monospaced", 12.0);
        listView_.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Console.LogEntry item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("console-log-error", "console-log-info");
                if (empty || (item == null)) {
                    setText(null);
                } else {
                    setFont(mono);
                    setText(item.formatLine());
                    getStyleClass().add(item.error() ? "console-log-error" : "console-log-info");
                }
            }
        });
        VBox.setVgrow(listView_, Priority.ALWAYS);

        HBox footer = new HBox(8.0, lblCount_);
        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.setPadding(new Insets(4.0, 10.0, 6.0, 10.0));
        footer.getStyleClass().add("status-bar");

        VBox root = new VBox(toolbar, listView_, footer);
        Scene scene = new Scene(root, 880.0, 480.0);
        stage_.setScene(scene);
        applySceneStylesheet(stylesheetUrl);

        txtSearch_.textProperty().addListener((obs, o, n) -> updateFilter());
        chkErrorsOnly_.selectedProperty().addListener((obs, o, n) -> updateFilter());

        btnCopy_.setOnAction(e -> copyVisible());
        btnSave_.setOnAction(e -> saveAll());
        btnClear_.setOnAction(e -> {
            Console.clearEntries();
            backingEntries_.clear();
            updateCount();
        });

        logListener_ = entry -> Platform.runLater(() -> {
            if (!stage_.isShowing()) {
                return;
            }
            backingEntries_.add(entry);
            while (backingEntries_.size() > MAX_VIEW_ENTRIES) {
                backingEntries_.remove(0);
            }
            updateCount();
            if (chkAutoScroll_.isSelected() && !filteredEntries_.isEmpty()) {
                listView_.scrollTo(filteredEntries_.size() - 1);
            }
        });

        localeListener_ = locale -> Platform.runLater(this::applyLocalizedTexts);

        stage_.setOnHidden(e -> {
            Console.removeListener(logListener_);
            I18n.removeListener(localeListener_);
        });

        applyLocalizedTexts();
    }

    public static void show(Stage owner, List<Image> icons, String stylesheetUrl) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> show(owner, icons, stylesheetUrl));
            return;
        }
        if (instance_ == null) {
            instance_ = new ConsoleViewerWindow(owner, icons, stylesheetUrl);
        } else {
            instance_.applySceneStylesheet(stylesheetUrl);
            instance_.applyLocalizedTexts();
        }
        instance_.reloadFromConsole();
        Console.addListener(instance_.logListener_);
        I18n.addListener(instance_.localeListener_);
        if (!instance_.stage_.isShowing()) {
            instance_.stage_.show();
        }
        instance_.stage_.toFront();
        instance_.stage_.requestFocus();
    }

    public static void applyStylesheet(String stylesheetUrl) {
        if (instance_ == null) {
            return;
        }
        Runnable task = () -> instance_.applySceneStylesheet(stylesheetUrl);
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            try {
                Platform.runLater(task);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    public static void refreshLocalizedUi() {
        if (instance_ == null) {
            return;
        }
        Runnable task = () -> instance_.applyLocalizedTexts();
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            try {
                Platform.runLater(task);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    public static void closeIfShowing() {
        if (instance_ == null) {
            return;
        }
        Runnable task = () -> {
            Console.removeListener(instance_.logListener_);
            I18n.removeListener(instance_.localeListener_);
            if (instance_.stage_.isShowing()) {
                instance_.stage_.close();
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

    private void applySceneStylesheet(String stylesheetUrl) {
        Scene scene = stage_.getScene();
        if (scene == null) {
            return;
        }
        if ((currentStylesheetUrl_ != null) && !currentStylesheetUrl_.isBlank()) {
            scene.getStylesheets().remove(currentStylesheetUrl_);
        }
        scene.getStylesheets().removeIf(url -> url.contains("decotofu-light.css") || url.contains("decotofu-dark.css"));
        if ((stylesheetUrl != null) && !stylesheetUrl.isBlank()) {
            scene.getStylesheets().add(stylesheetUrl);
            currentStylesheetUrl_ = stylesheetUrl;
        }
    }

    private void applyLocalizedTexts() {
        stage_.setTitle(I18n.get("console.viewer.title"));
        txtSearch_.setPromptText(I18n.get("console.viewer.searchPrompt"));
        chkErrorsOnly_.setText(I18n.get("console.viewer.errorsOnly"));
        chkAutoScroll_.setText(I18n.get("console.viewer.autoScroll"));
        btnCopy_.setText(I18n.get("console.viewer.copy"));
        btnSave_.setText(I18n.get("console.viewer.save"));
        btnClear_.setText(I18n.get("console.viewer.clear"));
        listView_.setPlaceholder(new Label(I18n.get("console.viewer.empty")));
        updateCount();
    }

    private void reloadFromConsole() {
        backingEntries_.setAll(Console.getRecentEntries());
        updateCount();
        if (chkAutoScroll_.isSelected() && !filteredEntries_.isEmpty()) {
            listView_.scrollTo(filteredEntries_.size() - 1);
        }
    }

    private void updateFilter() {
        String query = txtSearch_.getText();
        String lower = (query == null) ? "" : query.trim().toLowerCase(Locale.ROOT);
        boolean errorsOnly = chkErrorsOnly_.isSelected();
        filteredEntries_.setPredicate(entry -> {
            if (entry == null) {
                return false;
            }
            if (errorsOnly && !entry.error()) {
                return false;
            }
            if (lower.isEmpty()) {
                return true;
            }
            return entry.timestamp().toLowerCase(Locale.ROOT).contains(lower)
                    || entry.loggerName().toLowerCase(Locale.ROOT).contains(lower)
                    || entry.message().toLowerCase(Locale.ROOT).contains(lower);
        });
        updateCount();
    }

    private void updateCount() {
        lblCount_.setText(I18n.get("console.viewer.count", filteredEntries_.size(), backingEntries_.size()));
    }

    private void copyVisible() {
        StringBuilder sb = new StringBuilder();
        for (Console.LogEntry entry : filteredEntries_) {
            sb.append(entry.formatLine()).append(System.lineSeparator());
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(sb.toString());
        Clipboard.getSystemClipboard().setContent(content);
    }

    private void saveAll() {
        FileChooser chooser = new FileChooser();
        chooser.setInitialFileName("decotofu-console.log");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Log Files (*.log, *.txt)", "*.log", "*.txt"),
                new FileChooser.ExtensionFilter("All Files (*.*)", "*.*"));
        File file = chooser.showSaveDialog(stage_);
        if (file == null) {
            return;
        }
        List<String> lines = new ArrayList<>(filteredEntries_.size());
        for (Console.LogEntry entry : filteredEntries_) {
            lines.add(entry.formatLine());
        }
        try {
            Files.write(file.toPath(), lines, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            Console.writeStackTrace(ConsoleViewerWindow.class.getName(), ex);
        }
    }
}
