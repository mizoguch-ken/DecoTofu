package ken.mizoguch.ladders;

import java.util.List;
import java.util.Optional;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.image.Image;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;

/**
 * Dialog for configuring PDF export layout and appendix options.
 */
final class PdfExportOptionsDialog {

    private PdfExportOptionsDialog() {
    }

    static Optional<LadderPdfOptions> show(Stage owner, List<Image> icons, LadderTheme theme,
            LadderPdfOptions initial) {
        LadderPdfOptions defaults = (initial != null) ? initial : LadderPdfOptions.DEFAULT;

        Dialog<LadderPdfOptions> dialog = new Dialog<>();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty() && (dialog.getDialogPane().getScene() != null)
                && (dialog.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(icons);
        }
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), theme);
        dialog.setTitle(I18n.get("ladder.dialog.pdf.title"));

        ButtonType exportType = new ButtonType(I18n.get("ladder.dialog.pdf.export"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelType = new ButtonType(I18n.get("ladder.input.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(exportType, cancelType);

        ComboBox<LadderPdfOptions.PaperSize> cmbPaper = new ComboBox<>();
        cmbPaper.getItems().setAll(LadderPdfOptions.PaperSize.A4, LadderPdfOptions.PaperSize.A3);
        cmbPaper.setValue(defaults.paperSize());

        ComboBox<LadderPdfOptions.Orientation> cmbOrient = new ComboBox<>();
        cmbOrient.getItems().setAll(LadderPdfOptions.Orientation.PORTRAIT, LadderPdfOptions.Orientation.LANDSCAPE);
        cmbOrient.setValue(defaults.orientation());
        cmbOrient.setCellFactory(lv -> orientationCell());
        cmbOrient.setButtonCell(orientationCell());

        CheckBox chkGridLines = new CheckBox(I18n.get("ladder.dialog.pdf.drawGridLines"));
        chkGridLines.setSelected(defaults.drawGridLines());

        CheckBox chkIncludeIo = new CheckBox(I18n.get("ladder.dialog.pdf.includeIoTable"));
        chkIncludeIo.setSelected(defaults.includeIoTable());

        GridPane grid = new GridPane();
        grid.setHgap(12.0);
        grid.setVgap(10.0);
        grid.setPadding(new Insets(12.0));
        grid.add(new Label(I18n.get("ladder.dialog.pdf.paperSize")), 0, 0);
        grid.add(cmbPaper, 1, 0);
        grid.add(new Label(I18n.get("ladder.dialog.pdf.orientation")), 0, 1);
        grid.add(cmbOrient, 1, 1);
        grid.add(chkGridLines, 0, 2, 2, 1);
        grid.add(chkIncludeIo, 0, 3, 2, 1);

        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(btn -> {
            if (btn == exportType) {
                return new LadderPdfOptions(
                        cmbPaper.getValue(),
                        cmbOrient.getValue(),
                        chkIncludeIo.isSelected(),
                        chkGridLines.isSelected());
            }
            return null;
        });

        Optional<LadderPdfOptions> result = dialog.showAndWait();
        if (owner != null) {
            owner.requestFocus();
        }
        return result;
    }

    private static ListCell<LadderPdfOptions.Orientation> orientationCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(LadderPdfOptions.Orientation item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || (item == null)) {
                    setText(null);
                } else {
                    setText((item == LadderPdfOptions.Orientation.LANDSCAPE)
                            ? I18n.get("ladder.dialog.pdf.orientation.landscape")
                            : I18n.get("ladder.dialog.pdf.orientation.portrait"));
                }
            }
        };
    }
}
