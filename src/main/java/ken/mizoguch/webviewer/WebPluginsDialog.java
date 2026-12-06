package ken.mizoguch.webviewer;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;

/**
 * Non-modal diagnostic window listing loaded, skipped, and failed WebViewer plug-ins.
 */
final class WebPluginsDialog {

    private static WebPluginsDialog instance_;

    private final Stage stage_;
    private final ObservableList<WebPluginManager.PluginRecord> backingRecords_ = FXCollections.observableArrayList();
    private final FilteredList<WebPluginManager.PluginRecord> filteredRecords_ = new FilteredList<>(backingRecords_,
            r -> true);
    private final TableView<WebPluginManager.PluginRecord> table_ = new TableView<>(filteredRecords_);
    private final TableColumn<WebPluginManager.PluginRecord, String> colFunction_ = new TableColumn<>();
    private final TableColumn<WebPluginManager.PluginRecord, WebPluginManager.PluginRecord> colStatus_ = new TableColumn<>();
    private final TableColumn<WebPluginManager.PluginRecord, String> colSource_ = new TableColumn<>();
    private final TableColumn<WebPluginManager.PluginRecord, String> colName_ = new TableColumn<>();
    private final TableColumn<WebPluginManager.PluginRecord, String> colDetail_ = new TableColumn<>();
    private final TextField txtSearch_ = new TextField();
    private final Button btnCopy_ = new Button();
    private final Label lblSummary_ = new Label();
    private final Consumer<Locale> localeListener_;
    private LadderTheme theme_ = LadderTheme.LIGHT;

    private WebPluginsDialog(Stage owner, List<Image> icons, LadderTheme theme) {
        stage_ = new Stage(StageStyle.DECORATED);
        if (owner != null) {
            stage_.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty()) {
            stage_.getIcons().addAll(icons);
        }

        txtSearch_.setPrefWidth(260.0);
        HBox.setHgrow(txtSearch_, Priority.ALWAYS);

        HBox toolbar = new HBox(8.0, txtSearch_, btnCopy_);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(8.0));
        toolbar.getStyleClass().add("tool-bar");

        setupTable();
        VBox.setVgrow(table_, Priority.ALWAYS);

        HBox footer = new HBox(8.0, lblSummary_);
        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.setPadding(new Insets(4.0, 10.0, 6.0, 10.0));
        footer.getStyleClass().add("status-bar");

        VBox root = new VBox(toolbar, table_, footer);
        Scene scene = new Scene(root, 780.0, 400.0);
        stage_.setScene(scene);
        applySceneTheme(theme);

        txtSearch_.textProperty().addListener((obs, o, n) -> updateFilter());
        btnCopy_.setOnAction(e -> copyVisible());

        localeListener_ = locale -> Platform.runLater(() -> {
            applyLocalizedTexts();
            table_.refresh();
        });
        stage_.setOnHidden(e -> I18n.removeListener(localeListener_));

        applyLocalizedTexts();
    }

    private void setupTable() {
        table_.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        colFunction_.setCellValueFactory(p -> {
            String fn = p.getValue().functionName();
            return new SimpleStringProperty(
                    ((fn != null) && !fn.isEmpty()) ? ("window." + fn) : "-");
        });
        colStatus_.setCellValueFactory(p -> new ReadOnlyObjectWrapper<>(p.getValue()));
        colStatus_.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(WebPluginManager.PluginRecord item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-op", "soem-state-warn", "soem-state-err");
                if (empty || (item == null)) {
                    setText(null);
                    return;
                }
                setText(statusText(item.status()));
                switch (item.status()) {
                    case LOADED -> getStyleClass().add("soem-state-op");
                    case SKIPPED_DUPLICATE, SKIPPED_NON_PLUGIN -> getStyleClass().add("soem-state-warn");
                    case FAILED -> getStyleClass().add("soem-state-err");
                }
            }
        });
        colSource_.setCellValueFactory(p -> {
            WebPluginManager.PluginRecord r = p.getValue();
            return new SimpleStringProperty(r.builtIn() ? I18n.get("web.plugins.source.builtIn") : r.source());
        });
        colName_.setCellValueFactory(p -> new SimpleStringProperty(p.getValue().name()));
        colDetail_.setCellValueFactory(p -> new SimpleStringProperty(p.getValue().detail()));

        table_.getColumns().setAll(List.of(colFunction_, colStatus_, colSource_, colName_, colDetail_));
    }

    static void show(Stage owner, List<Image> icons, LadderTheme theme,
            List<WebPluginManager.PluginRecord> records, Path webPath) {
        if (!Platform.isFxApplicationThread()) {
            try {
                Platform.runLater(() -> show(owner, icons, theme, records, webPath));
            } catch (IllegalStateException ignored) {
            }
            return;
        }
        if (instance_ == null) {
            instance_ = new WebPluginsDialog(owner, icons, theme);
        } else {
            instance_.applySceneTheme(theme);
            instance_.applyLocalizedTexts();
            instance_.updateFilter();
            instance_.table_.refresh();
        }
        instance_.setRecords(records, webPath);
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
        Runnable task = () -> instance_.applySceneTheme(theme);
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            try {
                Platform.runLater(task);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    static void refreshLocalizedUi() {
        if (instance_ == null) {
            return;
        }
        Runnable task = () -> {
            instance_.applyLocalizedTexts();
            instance_.table_.refresh();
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

    private void applySceneTheme(LadderTheme theme) {
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;
        LadderTheme.applyToScene(stage_.getScene(), theme_);
    }

    private void setRecords(List<WebPluginManager.PluginRecord> records, Path webPath) {
        backingRecords_.setAll((records != null) ? records : List.of());
        if (webPath != null) {
            lblSummary_.setTooltip(new javafx.scene.control.Tooltip(webPath.resolve("plugins").toString()));
        }
        updateSummary();
    }

    private void applyLocalizedTexts() {
        stage_.setTitle(I18n.get("web.plugins.title"));
        txtSearch_.setPromptText(I18n.get("web.plugins.searchPrompt"));
        btnCopy_.setText(I18n.get("web.plugins.copy"));
        colFunction_.setText(I18n.get("web.plugins.col.function"));
        colStatus_.setText(I18n.get("web.plugins.col.status"));
        colSource_.setText(I18n.get("web.plugins.col.source"));
        colName_.setText(I18n.get("web.plugins.col.name"));
        colDetail_.setText(I18n.get("web.plugins.col.detail"));
        table_.setPlaceholder(new Label(I18n.get("web.plugins.empty")));
        updateSummary();
    }

    private void updateFilter() {
        String raw = txtSearch_.getText();
        String query = (raw == null) ? "" : raw.trim().toLowerCase(Locale.ROOT);
        filteredRecords_.setPredicate(r -> {
            if (r == null) {
                return false;
            }
            if (query.isEmpty()) {
                return true;
            }
            String sourceText = r.builtIn() ? I18n.get("web.plugins.source.builtIn") : r.source();
            return r.functionName().toLowerCase(Locale.ROOT).contains(query)
                    || statusText(r.status()).toLowerCase(Locale.ROOT).contains(query)
                    || sourceText.toLowerCase(Locale.ROOT).contains(query)
                    || r.name().toLowerCase(Locale.ROOT).contains(query)
                    || r.detail().toLowerCase(Locale.ROOT).contains(query);
        });
        updateSummary();
    }

    private void updateSummary() {
        int loaded = 0;
        for (WebPluginManager.PluginRecord r : backingRecords_) {
            if (r.status() == WebPluginManager.PluginStatus.LOADED) {
                loaded++;
            }
        }
        lblSummary_.setText(I18n.get("web.plugins.summary", loaded, backingRecords_.size()));
    }

    private void copyVisible() {
        StringBuilder sb = new StringBuilder();
        for (WebPluginManager.PluginRecord r : filteredRecords_) {
            String fn = r.functionName().isEmpty() ? "-" : ("window." + r.functionName());
            String sourceText = r.builtIn() ? I18n.get("web.plugins.source.builtIn") : r.source();
            sb.append(fn).append('\t')
                    .append(statusText(r.status())).append('\t')
                    .append(sourceText).append('\t')
                    .append(r.name());
            if (!r.detail().isEmpty()) {
                sb.append('\t').append(r.detail());
            }
            sb.append(System.lineSeparator());
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(sb.toString());
        Clipboard.getSystemClipboard().setContent(content);
    }

    private static String statusText(WebPluginManager.PluginStatus status) {
        return switch (status) {
            case LOADED -> I18n.get("web.plugins.status.loaded");
            case SKIPPED_DUPLICATE -> I18n.get("web.plugins.status.duplicate");
            case SKIPPED_NON_PLUGIN -> I18n.get("web.plugins.status.nonPlugin");
            case SKIPPED_POPUP_DISABLED -> I18n.get("web.plugins.status.popupDisabled");
            case FAILED -> I18n.get("web.plugins.status.failed");
        };
    }
}
