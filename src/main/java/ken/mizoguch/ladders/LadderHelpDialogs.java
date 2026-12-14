package ken.mizoguch.ladders;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;

/**
 * Built-in Help dialogs: keyboard shortcuts, command reference, and About metadata.
 */
final class LadderHelpDialogs {

    private static final class ShortcutRow {

        private final StringProperty category_;
        private final StringProperty keys_;
        private final StringProperty action_;

        ShortcutRow(String category, String keys, String action) {
            category_ = new SimpleStringProperty(category);
            keys_ = new SimpleStringProperty(keys);
            action_ = new SimpleStringProperty(action);
        }
    }

    private static final class CommandRefRow {

        private final StringProperty category_;
        private final StringProperty mnemonic_;
        private final StringProperty name_;
        private final StringProperty syntax_;

        CommandRefRow(LadderCommandCatalog.CommandSpec spec) {
            category_ = new SimpleStringProperty(spec.category().title());
            mnemonic_ = new SimpleStringProperty(spec.mnemonic());
            name_ = new SimpleStringProperty(spec.menuLabel());
            syntax_ = new SimpleStringProperty(spec.syntaxHint());
        }
    }

    private LadderHelpDialogs() {
    }

    static void showShortcutsDialog(Stage owner, List<Image> icons, LadderTheme theme) {
        Dialog<Void> dialog = createDialog(owner, icons, theme, I18n.get("ladder.dialog.shortcuts.title"));

        TextField txtFilter = new TextField();
        txtFilter.setPromptText(I18n.get("ladder.dialog.help.searchPrompt"));

        ObservableList<ShortcutRow> rows = FXCollections.observableArrayList(
                shortcutRow("cat.file", "Ctrl+N", "action.new"),
                shortcutRow("cat.file", "Ctrl+O", "action.open"),
                shortcutRow("cat.file", "Ctrl+S", "action.save"),
                shortcutRow("cat.file", "Ctrl+Shift+S", "action.saveAs"),
                shortcutRow("cat.file", "Ctrl+P", "action.exportPdf"),
                shortcutRow("cat.edit", "Ctrl+Z / Ctrl+Y", "action.undoRedo"),
                shortcutRow("cat.edit", "Ctrl+X / Ctrl+C / Ctrl+V", "action.cutCopyPaste"),
                shortcutRow("cat.edit", "Enter / Double Click", "action.editBlock"),
                shortcutRow("cat.edit", "F2", "action.editComment"),
                shortcutRow("cat.edit", "Delete", "action.deleteBlock"),
                shortcutRow("cat.edit", "/", "action.invertBlock"),
                shortcutRow("cat.edit", "Ctrl+/", "action.cycleEdge"),
                shortcutRow("cat.edit", "Ctrl+Left/Right/Up/Down", "action.toggleWire"),
                shortcutRow("cat.edit", "Shift+Insert / Shift+Delete", "action.insertDeleteRow"),
                shortcutRow("cat.edit", "Ctrl+Shift+Insert / Ctrl+Shift+Delete", "action.insertDeleteColumn"),
                shortcutRow("cat.edit", "Ctrl+F / Ctrl+Shift+F", "action.findAddress"),
                shortcutRow("cat.edit", "Ctrl+H", "action.replaceAddress"),
                shortcutRow("cat.tab", "Ctrl+T / Ctrl+D / Ctrl+F4", "action.tabManage"),
                shortcutRow("cat.tab", "Ctrl+F2", "action.tabRename"),
                shortcutRow("cat.tab", "Alt+Left / Alt+Right", "action.tabMove"),
                shortcutRow("cat.tab", "Ctrl+Tab / Ctrl+Shift+Tab", "action.tabSwitch"),
                shortcutRow("cat.view", "Ctrl+= / Ctrl+- / Ctrl+0 / Ctrl+Scroll", "action.zoom"),
                shortcutRow("cat.view", "Ctrl+Shift+C", "action.console"),
                shortcutRow("cat.tools", "F7 / F5 / Shift+F5", "action.connectRunStop"),
                shortcutRow("cat.tools", "F10 / Ctrl+Shift+R / Ctrl+Shift+D", "action.stepResetDiag"),
                shortcutRow("cat.tools", "Ctrl+Shift+M", "action.soemMonitor"),
                shortcutRow("cat.web", "F5 / Ctrl+R / Ctrl+Shift+L", "action.webShortcuts"),
                shortcutRow("cat.web", "Alt+Left / Alt+Right / Alt+Home / Ctrl+F", "action.webNav"),
                shortcutRow("cat.web", "Ctrl+Shift+B / F11 / Ctrl+Shift+M", "action.webView"),
                shortcutRow("cat.web", "F12 / Ctrl+Shift+I", "action.webDevTools"));

        FilteredList<ShortcutRow> filtered = new FilteredList<>(rows, r -> true);
        txtFilter.textProperty().addListener((obs, o, n) -> {
            String q = (n == null) ? "" : n.trim().toLowerCase(Locale.ROOT);
            filtered.setPredicate(r -> q.isEmpty()
                    || r.category_.get().toLowerCase(Locale.ROOT).contains(q)
                    || r.keys_.get().toLowerCase(Locale.ROOT).contains(q)
                    || r.action_.get().toLowerCase(Locale.ROOT).contains(q));
        });

        TableView<ShortcutRow> table = new TableView<>(filtered);
        table.setPrefSize(660.0, 420.0);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        TableColumn<ShortcutRow, String> colCat = new TableColumn<>(I18n.get("ladder.dialog.help.col.category"));
        colCat.setCellValueFactory(p -> p.getValue().category_);
        colCat.setMaxWidth(150.0);
        TableColumn<ShortcutRow, String> colKey = new TableColumn<>(I18n.get("ladder.dialog.help.col.shortcut"));
        colKey.setCellValueFactory(p -> p.getValue().keys_);
        colKey.setMaxWidth(230.0);
        TableColumn<ShortcutRow, String> colAct = new TableColumn<>(I18n.get("ladder.dialog.help.col.description"));
        colAct.setCellValueFactory(p -> p.getValue().action_);
        table.getColumns().setAll(List.of(colCat, colKey, colAct));

        VBox content = new VBox(8.0, txtFilter, table);
        VBox.setVgrow(table, Priority.ALWAYS);
        dialog.getDialogPane().setContent(content);
        dialog.showAndWait();
        if (owner != null) {
            owner.requestFocus();
        }
    }

    static void showCommandReferenceDialog(Stage owner, List<Image> icons, LadderTheme theme) {
        Dialog<Void> dialog = createDialog(owner, icons, theme, I18n.get("ladder.dialog.commands.title"));

        TextField txtFilter = new TextField();
        txtFilter.setPromptText(I18n.get("ladder.dialog.help.searchPrompt"));

        ObservableList<CommandRefRow> rows = FXCollections.observableArrayList();
        for (LadderCommandCatalog.CommandSpec spec : LadderCommandCatalog.entries()) {
            rows.add(new CommandRefRow(spec));
        }
        FilteredList<CommandRefRow> filtered = new FilteredList<>(rows, r -> true);
        txtFilter.textProperty().addListener((obs, o, n) -> {
            String q = (n == null) ? "" : n.trim().toLowerCase(Locale.ROOT);
            filtered.setPredicate(r -> q.isEmpty()
                    || r.category_.get().toLowerCase(Locale.ROOT).contains(q)
                    || r.mnemonic_.get().toLowerCase(Locale.ROOT).contains(q)
                    || r.name_.get().toLowerCase(Locale.ROOT).contains(q)
                    || r.syntax_.get().toLowerCase(Locale.ROOT).contains(q));
        });

        TableView<CommandRefRow> table = new TableView<>(filtered);
        table.setPrefSize(760.0, 440.0);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        TableColumn<CommandRefRow, String> colCat = new TableColumn<>(I18n.get("ladder.dialog.help.col.category"));
        colCat.setCellValueFactory(p -> p.getValue().category_);
        colCat.setMaxWidth(140.0);
        TableColumn<CommandRefRow, String> colMnem = new TableColumn<>(I18n.get("ladder.dialog.help.col.mnemonic"));
        colMnem.setCellValueFactory(p -> p.getValue().mnemonic_);
        colMnem.setMaxWidth(90.0);
        TableColumn<CommandRefRow, String> colName = new TableColumn<>(I18n.get("ladder.dialog.help.col.command"));
        colName.setCellValueFactory(p -> p.getValue().name_);
        colName.setMaxWidth(210.0);
        TableColumn<CommandRefRow, String> colSyntax = new TableColumn<>(I18n.get("ladder.dialog.help.col.syntax"));
        colSyntax.setCellValueFactory(p -> p.getValue().syntax_);
        table.getColumns().setAll(List.of(colCat, colMnem, colName, colSyntax));

        VBox content = new VBox(8.0, txtFilter, table);
        VBox.setVgrow(table, Priority.ALWAYS);
        dialog.getDialogPane().setContent(content);
        dialog.showAndWait();
        if (owner != null) {
            owner.requestFocus();
        }
    }

    static void showAboutDialog(Stage owner, List<Image> icons, LadderTheme theme) {
        Dialog<Void> dialog = createDialog(owner, icons, theme, I18n.get("ladder.dialog.about.title"));
        dialog.setResizable(false);

        Package pkg = LadderHelpDialogs.class.getPackage();
        String appVersion = ((pkg != null) && (pkg.getImplementationVersion() != null))
                ? pkg.getImplementationVersion()
                : I18n.get("ladder.dialog.about.devVersion");
        String javaVer = System.getProperty("java.version", "-");
        String fxVer = System.getProperty("javafx.runtime.version", System.getProperty("javafx.version", "-"));

        GridPane grid = new GridPane();
        grid.setHgap(12.0);
        grid.setVgap(8.0);
        grid.setPadding(new Insets(10.0));

        Label lblTitle = new Label("DecoTofu");
        lblTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        grid.add(lblTitle, 0, 0, 2, 1);
        grid.add(new Label(I18n.get("ladder.dialog.about.desc")), 0, 1, 2, 1);
        grid.add(new Label(I18n.get("ladder.dialog.about.version")), 0, 2);
        grid.add(new Label(appVersion), 1, 2);
        grid.add(new Label("Java:"), 0, 3);
        grid.add(new Label(javaVer), 1, 3);
        grid.add(new Label("JavaFX:"), 0, 4);
        grid.add(new Label(fxVer), 1, 4);

        dialog.getDialogPane().setContent(grid);
        dialog.showAndWait();
        if (owner != null) {
            owner.requestFocus();
        }
    }

    static void showLicensesDialog(Stage owner, List<Image> icons, LadderTheme theme) {
        Dialog<Void> dialog = createDialog(owner, icons, theme, I18n.get("stage.licenses.title"));
        String text;
        try (InputStream is = LadderHelpDialogs.class.getResourceAsStream("/LICENSES")) {
            text = (is != null)
                    ? new String(is.readAllBytes(), StandardCharsets.UTF_8)
                    : I18n.get("log.stage.licensesNotFound");
        } catch (IOException ex) {
            text = I18n.get("log.stage.licensesNotFound");
        }
        TextArea area = new TextArea(text);
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefSize(660.0, 440.0);
        dialog.getDialogPane().setContent(area);
        dialog.showAndWait();
        if (owner != null) {
            owner.requestFocus();
        }
    }

    private static ShortcutRow shortcutRow(String catKey, String keys, String descKey) {
        return new ShortcutRow(
                I18n.get("ladder.dialog.shortcuts." + catKey),
                keys,
                I18n.get("ladder.dialog.shortcuts." + descKey));
    }

    private static Dialog<Void> createDialog(Stage owner, List<Image> icons, LadderTheme theme, String title) {
        Dialog<Void> dialog = new Dialog<>();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty() && (dialog.getDialogPane().getScene() != null)
                && (dialog.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(icons);
        }
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), theme);
        dialog.setResizable(true);
        dialog.setTitle(title);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        return dialog;
    }
}
