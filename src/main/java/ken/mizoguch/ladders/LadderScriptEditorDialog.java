package ken.mizoguch.ladders;

import java.util.List;
import java.util.Optional;
import javafx.beans.binding.BooleanBinding;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;

/**
 * Multiline JavaScript editor dialog for {@code SCR} ladder blocks.
 */
final class LadderScriptEditorDialog {

    static final int MAX_SCRIPT_CHARS = 4096;

    record Result(String address, String script, String comment) {
    }

    private LadderScriptEditorDialog() {
    }

    static Optional<Result> show(Stage owner, List<Image> icons, LadderTheme theme,
            String initialAddress, String initialScript, String initialComment) {
        Dialog<Result> dialog = new Dialog<>();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty() && (dialog.getDialogPane().getScene() != null)
                && (dialog.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(icons);
        }
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), theme);
        dialog.setResizable(true);
        dialog.setTitle(I18n.get("ladder.dialog.scriptEditor.title"));

        ButtonType okType = new ButtonType(I18n.get("ladder.input.ok"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelType = new ButtonType(I18n.get("ladder.input.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(okType, cancelType);

        TextField txtAddress = new TextField((initialAddress != null) ? initialAddress : "");
        txtAddress.setPromptText("X0");
        TextField txtComment = new TextField((initialComment != null) ? initialComment : "");
        TextArea txtScript = new TextArea((initialScript != null) ? initialScript : "");
        txtScript.setStyle("-fx-font-family: 'Consolas', 'Monospaced'; -fx-font-size: 12px;");
        txtScript.setPrefRowCount(12);
        txtScript.setPrefColumnCount(60);
        Label lblCount = new Label();

        Runnable updateCounter = () -> {
            int len = txtScript.getText().length();
            lblCount.setText(I18n.get("ladder.dialog.scriptEditor.charCount", len, MAX_SCRIPT_CHARS));
            lblCount.getStyleClass().removeAll("command-input-error", "command-input-hint");
            lblCount.getStyleClass().add((len > MAX_SCRIPT_CHARS) ? "command-input-error" : "command-input-hint");
        };
        txtScript.textProperty().addListener((obs, o, n) -> updateCounter.run());
        updateCounter.run();

        GridPane headerGrid = new GridPane();
        headerGrid.setHgap(8);
        headerGrid.setVgap(8);
        headerGrid.add(new Label(I18n.get("ladder.col.address") + ":"), 0, 0);
        headerGrid.add(txtAddress, 1, 0);
        headerGrid.add(new Label(I18n.get("ladder.col.comment") + ":"), 0, 1);
        headerGrid.add(txtComment, 1, 1);
        GridPane.setHgrow(txtAddress, Priority.ALWAYS);
        GridPane.setHgrow(txtComment, Priority.ALWAYS);

        VBox content = new VBox(8,
                headerGrid,
                new Label(I18n.get("ladder.dialog.scriptEditor.scriptLabel")),
                txtScript,
                lblCount);
        content.setPadding(new Insets(10));
        VBox.setVgrow(txtScript, Priority.ALWAYS);
        dialog.getDialogPane().setContent(content);

        var okButton = dialog.getDialogPane().lookupButton(okType);
        BooleanBinding invalid = new BooleanBinding() {
            {
                super.bind(txtAddress.textProperty(), txtScript.textProperty());
            }

            @Override
            protected boolean computeValue() {
                String addr = txtAddress.getText().trim();
                String script = txtScript.getText().trim();
                return addr.isEmpty() || LadderNumber.isNumber(addr) || containsWhitespace(addr)
                        || script.isEmpty() || (txtScript.getText().length() > MAX_SCRIPT_CHARS);
            }
        };
        okButton.disableProperty().bind(invalid);

        dialog.setResultConverter(btn -> {
            if (btn == okType) {
                return new Result(txtAddress.getText().trim(), txtScript.getText().trim(), txtComment.getText().trim());
            }
            return null;
        });

        Optional<Result> res = dialog.showAndWait();
        if (owner != null) {
            owner.requestFocus();
        }
        return res;
    }

    private static boolean containsWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
