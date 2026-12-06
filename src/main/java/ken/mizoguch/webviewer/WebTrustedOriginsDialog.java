package ken.mizoguch.webviewer;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;

/**
 * Non-modal dialog allowing the user to view, add, and remove trusted {@code http://} and {@code https://}
 * origins permitted to access the DecoTofu JS hardware/plug-in bridge.
 */
final class WebTrustedOriginsDialog {

    private record OriginEntry(String origin, boolean jvmManaged) {
    }

    private static volatile WebTrustedOriginsDialog instance_;

    private final Stage stage_;
    private final Label lblDesc_ = new Label();
    private final TextField txtOrigin_ = new TextField();
    private final Button btnAdd_ = new Button();
    private final Label lblValidation_ = new Label();
    private final ObservableList<OriginEntry> entries_ = FXCollections.observableArrayList();
    private final ListView<OriginEntry> listView_ = new ListView<>(entries_);
    private final Label lblPlaceholder_ = new Label();
    private final Button btnRemove_ = new Button();
    private final Button btnClose_ = new Button();
    private final Consumer<Locale> localeListener_;

    private final List<String> savedOrigins_ = new ArrayList<>();
    private Consumer<List<String>> onChanged_;
    private String lastValidationKey_;

    private WebTrustedOriginsDialog(Stage owner, List<Image> icons, LadderTheme theme) {
        stage_ = new Stage(StageStyle.DECORATED);
        if (owner != null) {
            stage_.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty()) {
            stage_.getIcons().addAll(icons);
        }

        lblDesc_.setWrapText(true);

        HBox.setHgrow(txtOrigin_, Priority.ALWAYS);
        HBox inputRow = new HBox(8.0, txtOrigin_, btnAdd_);
        inputRow.setAlignment(Pos.CENTER_LEFT);

        lblValidation_.setWrapText(true);
        lblValidation_.setVisible(false);
        lblValidation_.setManaged(false);
        lblValidation_.getStyleClass().add("status-error");

        listView_.setPlaceholder(lblPlaceholder_);
        listView_.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(OriginEntry item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || (item == null)) {
                    setText(null);
                } else if (item.jvmManaged()) {
                    setText(item.origin() + "  " + I18n.get("web.trustedOrigins.jvmTag"));
                } else {
                    setText(item.origin());
                }
            }
        });
        VBox.setVgrow(listView_, Priority.ALWAYS);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(8.0, btnRemove_, spacer, btnClose_);
        footer.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(8.0, lblDesc_, inputRow, lblValidation_, listView_, footer);
        root.setPadding(new Insets(12.0));
        Scene scene = new Scene(root, 520.0, 360.0);
        stage_.setScene(scene);
        stage_.setMinWidth(420.0);
        stage_.setMinHeight(300.0);
        applySceneTheme(theme);

        btnAdd_.setDefaultButton(true);
        btnClose_.setCancelButton(true);
        btnRemove_.setDisable(true);

        btnAdd_.setOnAction(e -> handleAdd());
        txtOrigin_.textProperty().addListener((obs, oldVal, newVal) -> clearValidation());
        btnRemove_.setOnAction(e -> handleRemove());
        btnClose_.setOnAction(e -> stage_.close());
        listView_.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) ->
                btnRemove_.setDisable((selected == null) || selected.jvmManaged()));

        localeListener_ = locale -> Platform.runLater(() -> {
            applyLocalizedTexts();
            listView_.refresh();
        });
        stage_.setOnHidden(e -> I18n.removeListener(localeListener_));

        applyLocalizedTexts();
    }

    static void show(Stage owner, List<Image> icons, LadderTheme theme, List<String> savedOrigins,
            String suggestedOrigin, Consumer<List<String>> onChanged) {
        if (!Platform.isFxApplicationThread()) {
            try {
                Platform.runLater(() -> show(owner, icons, theme, savedOrigins, suggestedOrigin, onChanged));
            } catch (IllegalStateException ignored) {
            }
            return;
        }
        if (instance_ == null) {
            instance_ = new WebTrustedOriginsDialog(owner, icons, theme);
        } else {
            instance_.applySceneTheme(theme);
            instance_.applyLocalizedTexts();
        }
        instance_.setData(savedOrigins, suggestedOrigin, onChanged);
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
            WebTrustedOriginsDialog dlg = instance_;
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

    static void refreshIfShowing(List<String> savedOrigins) {
        if (instance_ == null) {
            return;
        }
        Runnable task = () -> {
            WebTrustedOriginsDialog dlg = instance_;
            if ((dlg != null) && dlg.stage_.isShowing()) {
                dlg.refreshSavedOrigins(savedOrigins);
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
            WebTrustedOriginsDialog dlg = instance_;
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
        stage_.setTitle(I18n.get("web.trustedOrigins.title"));
        lblDesc_.setText(I18n.get("web.trustedOrigins.desc"));
        txtOrigin_.setPromptText(I18n.get("web.trustedOrigins.prompt"));
        btnAdd_.setText(I18n.get("web.trustedOrigins.add"));
        btnRemove_.setText(I18n.get("web.trustedOrigins.remove"));
        btnClose_.setText(I18n.get("web.trustedOrigins.close"));
        lblPlaceholder_.setText(I18n.get("web.trustedOrigins.empty"));
        if (lastValidationKey_ != null) {
            lblValidation_.setText(I18n.get(lastValidationKey_));
        }
    }

    private void setData(List<String> savedOrigins, String suggestedOrigin, Consumer<List<String>> onChanged) {
        onChanged_ = onChanged;
        refreshSavedOrigins(savedOrigins);
        String suggested = WebOriginPolicy.normalizeOrigin(suggestedOrigin);
        if ((suggested != null) && !savedOrigins_.contains(suggested)
                && !WebOriginPolicy.systemTrustedOrigins().contains(suggested)) {
            txtOrigin_.setText(suggested);
            txtOrigin_.selectAll();
        } else {
            txtOrigin_.clear();
        }
    }

    private void refreshSavedOrigins(List<String> savedOrigins) {
        savedOrigins_.clear();
        if (savedOrigins != null) {
            Set<String> dedup = new LinkedHashSet<>();
            for (String origin : savedOrigins) {
                String normalized = WebOriginPolicy.normalizeOrigin(origin);
                if (normalized != null) {
                    dedup.add(normalized);
                }
            }
            savedOrigins_.addAll(dedup);
        }
        rebuildList();
        clearValidation();
    }

    private void rebuildList() {
        List<OriginEntry> items = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String origin : savedOrigins_) {
            if (seen.add(origin)) {
                items.add(new OriginEntry(origin, false));
            }
        }
        for (String sysOrigin : WebOriginPolicy.systemTrustedOrigins()) {
            if (seen.add(sysOrigin)) {
                items.add(new OriginEntry(sysOrigin, true));
            }
        }
        entries_.setAll(items);
        OriginEntry selected = listView_.getSelectionModel().getSelectedItem();
        btnRemove_.setDisable((selected == null) || selected.jvmManaged());
    }

    private void handleAdd() {
        String normalized = WebOriginPolicy.normalizeOrigin(txtOrigin_.getText());
        if (normalized == null) {
            showValidation("web.trustedOrigins.invalid");
            return;
        }
        if (savedOrigins_.contains(normalized) || WebOriginPolicy.systemTrustedOrigins().contains(normalized)) {
            showValidation("web.trustedOrigins.duplicate");
            return;
        }
        savedOrigins_.add(normalized);
        txtOrigin_.clear();
        clearValidation();
        rebuildList();
        notifyChanged();
    }

    private void handleRemove() {
        OriginEntry selected = listView_.getSelectionModel().getSelectedItem();
        if ((selected == null) || selected.jvmManaged()) {
            return;
        }
        if (savedOrigins_.remove(selected.origin())) {
            clearValidation();
            rebuildList();
            notifyChanged();
        }
    }

    private void notifyChanged() {
        if (onChanged_ != null) {
            onChanged_.accept(List.copyOf(savedOrigins_));
        }
    }

    private void showValidation(String key) {
        lastValidationKey_ = key;
        lblValidation_.setText(I18n.get(key));
        lblValidation_.setVisible(true);
        lblValidation_.setManaged(true);
    }

    private void clearValidation() {
        lastValidationKey_ = null;
        lblValidation_.setText("");
        lblValidation_.setVisible(false);
        lblValidation_.setManaged(false);
    }
}
