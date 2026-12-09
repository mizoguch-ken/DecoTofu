package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.image.Image;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.input.KeyCode;
import javafx.stage.Modality;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;

/**
 * Dialogs and headless helpers for batch address replacement, unused I/O cleanup,
 * and static ladder diagnostics.
 */
final class LadderIoToolsDialogs {

    @FunctionalInterface
    interface CellJumpCallback {
        void jumpToCell(int tabIndex, int col, int row);
    }

    private static final class DiagnosticRow {

        private final LadderDiagnostics.DiagnosticIssue issue_;
        private final StringProperty severity_;
        private final StringProperty tab_;
        private final StringProperty position_;
        private final StringProperty address_;
        private final StringProperty block_;
        private final StringProperty message_;

        DiagnosticRow(LadderDiagnostics.DiagnosticIssue issue) {
            issue_ = issue;
            severity_ = new SimpleStringProperty(I18n.get("ladder.diag.severity." + issue.severity().name()));
            tab_ = new SimpleStringProperty(issue.tabName());
            position_ = new SimpleStringProperty("(" + issue.col() + ", " + issue.row() + ")");
            address_ = new SimpleStringProperty(issue.address());
            block_ = new SimpleStringProperty(issue.blockLabel());
            message_ = new SimpleStringProperty(issue.message());
        }
    }

    private static Dialog<Void> diagnosticsDialog_;

    record UnusedIoEntry(int ladderIdx, String scope, String address, String comment, double value) {
    }

    static final class UnusedIoRow {

        private final int ladderIdx_;
        private final StringProperty scope_;
        private final StringProperty address_;
        private final StringProperty comment_;
        private final StringProperty value_;

        UnusedIoRow(UnusedIoEntry entry) {
            ladderIdx_ = entry.ladderIdx();
            scope_ = new SimpleStringProperty(entry.scope());
            address_ = new SimpleStringProperty(entry.address());
            comment_ = new SimpleStringProperty(entry.comment());
            value_ = new SimpleStringProperty(LadderNumber.formatDisplay(entry.value(), LadderNumber.RADIX_DECIMAL));
        }

        int getLadderIdx() {
            return ladderIdx_;
        }

        String getAddress() {
            return address_.get();
        }
    }

    private LadderIoToolsDialogs() {
    }

    static List<UnusedIoEntry> findUnusedIo(
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            List<Ladder> ladders,
            CopyOnWriteArrayList<LadderRegisterSoemIo> soemIn,
            CopyOnWriteArrayList<LadderRegisterSoemIo> soemOut) {
        if ((ioMap == null) || ioMap.isEmpty()) {
            return List.of();
        }
        Set<String> usedGlobal = new HashSet<>();
        List<Set<String>> usedLocal = new ArrayList<>();
        usedLocal.add(usedGlobal);
        if (ladders != null) {
            for (Ladder ladder : ladders) {
                while (usedLocal.size() <= Math.max(0, ladder.getIdx())) {
                    usedLocal.add(new HashSet<>());
                }
                for (LadderGrid g : ladder.getLadderGrids()) {
                    if ((g.getBlock() == LadderBlock.EMPTY) || (g.getBlock() == LadderBlock.CONTENTS)
                            || (g.getBlock() == LadderBlock.CONNECT_LINE)
                            || (g.getBlock() == LadderBlock.BLOCK_COMMENT)) {
                        continue;
                    }
                    if ((g.getBlock() != null) && g.getBlock().usesIoAddress()) {
                        collectAddress(g.getAddress(), ladder.getIdx(), usedGlobal, usedLocal);
                    }
                    LadderGrid.BlockFunction[] fns = g.getBlockFunctions();
                    if (fns != null) {
                        for (LadderGrid.BlockFunction fn : fns) {
                            if ((fn != null) && !fn.isNumber()) {
                                collectAddress(fn.getAddress(), ladder.getIdx(), usedGlobal, usedLocal);
                            }
                        }
                    }
                }
            }
        }
        if (soemIn != null) {
            for (LadderRegisterSoemIo reg : soemIn) {
                usedGlobal.add(reg.address());
            }
        }
        if (soemOut != null) {
            for (LadderRegisterSoemIo reg : soemOut) {
                usedGlobal.add(reg.address());
            }
        }

        List<UnusedIoEntry> unused = new ArrayList<>();
        String globalLabel = I18n.get("ladder.io.global");
        for (int idx = 0; idx < ioMap.size(); idx++) {
            String scope = (idx == LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX) ? globalLabel : ("#" + idx);
            if ((idx > 0) && (ladders != null)) {
                for (Ladder ladder : ladders) {
                    if (ladder.getIdx() == idx) {
                        scope = ladder.getName();
                        break;
                    }
                }
            }
            Set<String> usedSet = (idx < usedLocal.size()) ? usedLocal.get(idx) : Set.of();
            for (Map.Entry<String, LadderIo> entry : ioMap.get(idx).entrySet()) {
                if (!usedSet.contains(entry.getKey())) {
                    LadderIo io = entry.getValue();
                    unused.add(new UnusedIoEntry(idx, scope, entry.getKey(),
                            (io.getComment() != null) ? io.getComment() : "", io.getValue()));
                }
            }
        }
        unused.sort((a, b) -> {
            int cmp = Integer.compare(a.ladderIdx(), b.ladderIdx());
            return (cmp != 0) ? cmp : a.address().compareToIgnoreCase(b.address());
        });
        return unused;
    }

    private static void collectAddress(String addr, int ladderIdx, Set<String> usedGlobal, List<Set<String>> usedLocal) {
        if ((addr == null) || addr.isBlank() || LadderNumber.isNumber(addr)) {
            return;
        }
        if (addr.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
            if ((ladderIdx > 0) && (ladderIdx < usedLocal.size())) {
                usedLocal.get(ladderIdx).add(addr);
            }
        } else {
            usedGlobal.add(addr);
        }
    }

    static void showReplaceAddressDialog(Stage owner, List<Image> icons, LadderTheme theme,
            Ladders ladders, Tab selectedTab) {
        showReplaceAddressDialog(owner, icons, theme, ladders, selectedTab, null);
    }

    static void showReplaceAddressDialog(Stage owner, List<Image> icons, LadderTheme theme,
            Ladders ladders, Tab selectedTab, String initialFind) {
        if (ladders == null) {
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty() && (dialog.getDialogPane().getScene() != null)
                && (dialog.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(icons);
        }
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), theme);
        dialog.setTitle(I18n.get("ladder.dialog.replaceAddress.title"));

        ButtonType replaceType = new ButtonType(I18n.get("ladder.dialog.replaceAddress.action"),
                ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelType = new ButtonType(I18n.get("ladder.input.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(replaceType, cancelType);

        TextField txtFind = new TextField((initialFind != null) ? initialFind : "");
        TextField txtReplace = new TextField();
        CheckBox chkCurrentTabOnly = new CheckBox(I18n.get("ladder.dialog.replaceAddress.currentTabOnly"));
        if (selectedTab == null) {
            chkCurrentTabOnly.setDisable(true);
        }

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);
        grid.setPadding(new Insets(10));
        grid.add(new Label(I18n.get("ladder.dialog.replaceAddress.find") + ":"), 0, 0);
        grid.add(txtFind, 1, 0);
        grid.add(new Label(I18n.get("ladder.dialog.replaceAddress.replace") + ":"), 0, 1);
        grid.add(txtReplace, 1, 1);
        grid.add(chkCurrentTabOnly, 1, 2);
        GridPane.setHgrow(txtFind, Priority.ALWAYS);
        GridPane.setHgrow(txtReplace, Priority.ALWAYS);
        dialog.getDialogPane().setContent(grid);

        Optional<ButtonType> result = dialog.showAndWait();
        if (owner != null) {
            owner.requestFocus();
        }
        if (result.isEmpty() || (result.get() != replaceType)) {
            return;
        }

        String oldAddr = txtFind.getText().trim();
        String newAddr = txtReplace.getText().trim();
        if (oldAddr.isEmpty() || newAddr.isEmpty() || oldAddr.equals(newAddr) || LadderNumber.isNumber(newAddr)) {
            return;
        }
        int replacedCount = replaceAddress(ladders, chkCurrentTabOnly.isSelected() ? selectedTab : null, oldAddr, newAddr);
        Alert info = new Alert(Alert.AlertType.INFORMATION);
        if (owner != null) {
            info.initOwner(owner);
        }
        LadderTheme.applyToScene(info.getDialogPane().getScene(), theme);
        info.setTitle(I18n.get("ladder.dialog.replaceAddress.title"));
        info.setHeaderText(null);
        info.setContentText(I18n.get("ladder.dialog.replaceAddress.done", replacedCount));
        info.showAndWait();
    }

    private static int replaceAddress(Ladders ladders, Tab onlyTab, String oldAddr, String newAddr) {
        if (!oldAddr.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                && !newAddr.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                && (onlyTab == null)) {
            ladders.changeAddress(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, oldAddr,
                    LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, newAddr);
            return countOccurrences(ladders, null, newAddr);
        }
        LadderCommand cmd = ladders.getLadderCommand();
        if (cmd == null) {
            return 0;
        }
        int count = 0;
        for (Tab tab : ladders.getTabLadder().getTabs()) {
            if ((onlyTab != null) && (tab != onlyTab)) {
                continue;
            }
            if (!((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane))) {
                continue;
            }
            Ladder ladder = pane.getLadder();
            boolean tabModified = false;
            cmd.blockChangeStart();
            for (var node : pane.getChildren()) {
                if (!(node instanceof LadderGridPane gp)) {
                    continue;
                }
                LadderGrid g = gp.getLadderGrid();
                if ((g.getColumnIndex() <= 0) || (g.getRowIndex() <= 0)
                        || (g.getBlock() == LadderBlock.EMPTY) || (g.getBlock() == LadderBlock.CONTENTS)
                        || (g.getBlock() == LadderBlock.CONNECT_LINE)
                        || (g.getBlock() == LadderBlock.BLOCK_COMMENT)) {
                    continue;
                }
                boolean matchMain = (g.getBlock() != null) && g.getBlock().usesIoAddress()
                        && oldAddr.equals(g.getAddress());
                int ops = (g.getBlock() != null) ? g.getBlock().operandCount() : 0;
                boolean[] matchFns = new boolean[LadderGrid.LADDER_BLOCK_FUNCTIONS];
                boolean anyMatch = matchMain;
                for (int fnIdx = 0; fnIdx < Math.min(ops, g.getBlockFunctions().length); fnIdx++) {
                    LadderGrid.BlockFunction fn = g.getBlockFunctions()[fnIdx];
                    if ((fn != null) && !fn.isNumber() && oldAddr.equals(fn.getAddress())) {
                        matchFns[fnIdx] = true;
                        anyMatch = true;
                    }
                }
                if (anyMatch) {
                    cmd.blockChangeOriginal(ladder, g);
                    if (matchMain) {
                        cmd.blockChangeAddress(ladder, g, gp, newAddr);
                        count++;
                    }
                    for (int fnIdx = 0; fnIdx < matchFns.length; fnIdx++) {
                        if (matchFns[fnIdx]) {
                            cmd.blockChangeFunctionValue(ladder, g, gp, newAddr, fnIdx);
                            count++;
                        }
                    }
                    cmd.blockChangeRevised(ladder, g);
                    tabModified = true;
                }
            }
            cmd.blockChangeEnd(ladder.getColumn(), ladder.getRow());
            if (tabModified) {
                pane.setChanged(true);
                tab.setText(ladder.getName() + " *");
                ladders.setChanged(true);
            }
        }
        ladders.setTitle();
        return count;
    }

    private static int countOccurrences(Ladders ladders, Tab onlyTab, String addr) {
        int count = 0;
        for (Tab tab : ladders.getTabLadder().getTabs()) {
            if ((onlyTab != null) && (tab != onlyTab)) {
                continue;
            }
            if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane)) {
                for (LadderGrid g : pane.getLadder().getLadderGrids()) {
                    if (addr.equals(g.getAddress())) {
                        count++;
                    }
                    for (LadderGrid.BlockFunction fn : g.getBlockFunctions()) {
                        if ((fn != null) && !fn.isNumber() && addr.equals(fn.getAddress())) {
                            count++;
                        }
                    }
                }
            }
        }
        return count;
    }

    static void showUnusedIoDialog(Stage owner, List<Image> icons, LadderTheme theme, Ladders ladders) {
        if (ladders == null) {
            return;
        }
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
        dialog.setTitle(I18n.get("ladder.dialog.unusedIo.title"));
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);

        TableView<UnusedIoRow> table = new TableView<>();
        table.setPrefSize(520, 300);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label(I18n.get("ladder.dialog.unusedIo.empty")));

        TableColumn<UnusedIoRow, String> colScope = new TableColumn<>(I18n.get("ladder.col.name"));
        colScope.setCellValueFactory(p -> p.getValue().scope_);
        TableColumn<UnusedIoRow, String> colAddr = new TableColumn<>(I18n.get("ladder.col.address"));
        colAddr.setCellValueFactory(p -> p.getValue().address_);
        TableColumn<UnusedIoRow, String> colComment = new TableColumn<>(I18n.get("ladder.col.comment"));
        colComment.setCellValueFactory(p -> p.getValue().comment_);
        TableColumn<UnusedIoRow, String> colValue = new TableColumn<>(I18n.get("ladder.col.value"));
        colValue.setCellValueFactory(p -> p.getValue().value_);
        table.getColumns().setAll(List.of(colScope, colAddr, colComment, colValue));

        Runnable reload = () -> {
            table.getItems().clear();
            List<Ladder> editorLadders = new ArrayList<>();
            for (Tab tab : ladders.getTabLadder().getTabs()) {
                if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane)) {
                    editorLadders.add(pane.getLadder());
                }
            }
            for (UnusedIoEntry entry : findUnusedIo(ladders.getIoMap(), editorLadders,
                    ladders.getRegisterSoemIn(), ladders.getRegisterSoemOut())) {
                table.getItems().add(new UnusedIoRow(entry));
            }
        };
        reload.run();

        Button btnRemoveSelected = new Button(I18n.get("ladder.dialog.unusedIo.removeSelected"));
        Button btnRemoveAll = new Button(I18n.get("ladder.dialog.unusedIo.removeAll"));
        boolean cycling = ladders.isCycling();
        btnRemoveSelected.setDisable(cycling);
        btnRemoveAll.setDisable(cycling);

        btnRemoveSelected.setOnAction(ev -> {
            UnusedIoRow row = table.getSelectionModel().getSelectedItem();
            if (row != null) {
                removeIoEntries(ladders, List.of(row));
                reload.run();
            }
        });
        btnRemoveAll.setOnAction(ev -> {
            if (!table.getItems().isEmpty()) {
                removeIoEntries(ladders, List.copyOf(table.getItems()));
                reload.run();
            }
        });

        HBox actions = new HBox(8, btnRemoveSelected, btnRemoveAll);
        VBox content = new VBox(8, actions, table);
        content.setPadding(new Insets(10));
        VBox.setVgrow(table, Priority.ALWAYS);
        dialog.getDialogPane().setContent(content);
        dialog.showAndWait();
        if (owner != null) {
            owner.requestFocus();
        }
    }

    private static void removeIoEntries(Ladders ladders, List<UnusedIoRow> rows) {
        if (ladders.isCycling()) {
            return;
        }
        synchronized (ladders.getLock()) {
            var ioMap = ladders.getIoMap();
            var commentMap = ladders.getCommentMap();
            var scriptMap = ladders.getScriptIoMap();
            var treeRoot = ladders.getTreeTableIo().getRoot();
            for (UnusedIoRow row : rows) {
                int idx = row.getLadderIdx();
                String addr = row.getAddress();
                if ((idx >= 0) && (idx < ioMap.size())) {
                    ioMap.get(idx).remove(addr);
                }
                if ((idx >= 0) && (idx < commentMap.size())) {
                    commentMap.get(idx).remove(addr);
                }
                if ((idx >= 0) && (idx < scriptMap.size())) {
                    scriptMap.get(idx).remove(addr);
                }
                if ((treeRoot != null) && (idx >= 0) && (idx < treeRoot.getChildren().size())) {
                    TreeItem<LadderTreeTableIo> group = treeRoot.getChildren().get(idx);
                    group.getChildren().removeIf(child -> (child.getValue() != null)
                            && addr.equals(child.getValue().getAddress()));
                }
            }
        }
        ladders.setChanged(true);
        ladders.setTitle();
    }

    static void closeDiagnosticsIfShowing() {
        if (diagnosticsDialog_ != null) {
            diagnosticsDialog_.close();
            diagnosticsDialog_ = null;
        }
    }

    static void showDiagnosticsDialog(
            Stage owner,
            List<Image> icons,
            LadderTheme theme,
            Ladders ladders,
            CellJumpCallback onJump) {
        if (ladders == null) {
            return;
        }
        closeDiagnosticsIfShowing();

        Dialog<Void> dialog = new Dialog<>();
        diagnosticsDialog_ = dialog;
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.initModality(Modality.NONE);
        if ((icons != null) && !icons.isEmpty() && (dialog.getDialogPane().getScene() != null)
                && (dialog.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(icons);
        }
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), theme);
        dialog.setResizable(true);
        dialog.setTitle(I18n.get("ladder.dialog.diagnostics.title"));
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        dialog.setOnHidden(e -> {
            if (diagnosticsDialog_ == dialog) {
                diagnosticsDialog_ = null;
            }
        });

        Label lblSummary = new Label();
        Label lblHint = new Label(I18n.get("ladder.dialog.diagnostics.jumpHint"));
        Button btnRecheck = new Button(I18n.get("ladder.dialog.diagnostics.recheck"));

        TableView<DiagnosticRow> table = new TableView<>();
        table.setPrefSize(720, 340);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label(I18n.get("ladder.dialog.diagnostics.empty")));

        TableColumn<DiagnosticRow, String> colSeverity = new TableColumn<>(
                I18n.get("ladder.dialog.diagnostics.col.severity"));
        colSeverity.setCellValueFactory(p -> p.getValue().severity_);
        colSeverity.setMaxWidth(90.0);
        TableColumn<DiagnosticRow, String> colTab = new TableColumn<>(
                I18n.get("ladder.dialog.diagnostics.col.tab"));
        colTab.setCellValueFactory(p -> p.getValue().tab_);
        colTab.setMaxWidth(130.0);
        TableColumn<DiagnosticRow, String> colPos = new TableColumn<>(
                I18n.get("ladder.dialog.diagnostics.col.position"));
        colPos.setCellValueFactory(p -> p.getValue().position_);
        colPos.setMaxWidth(85.0);
        TableColumn<DiagnosticRow, String> colAddr = new TableColumn<>(
                I18n.get("ladder.dialog.diagnostics.col.address"));
        colAddr.setCellValueFactory(p -> p.getValue().address_);
        colAddr.setMaxWidth(95.0);
        TableColumn<DiagnosticRow, String> colBlock = new TableColumn<>(
                I18n.get("ladder.dialog.diagnostics.col.block"));
        colBlock.setCellValueFactory(p -> p.getValue().block_);
        colBlock.setMaxWidth(75.0);
        TableColumn<DiagnosticRow, String> colMessage = new TableColumn<>(
                I18n.get("ladder.dialog.diagnostics.col.message"));
        colMessage.setCellValueFactory(p -> p.getValue().message_);
        table.getColumns().setAll(List.of(colSeverity, colTab, colPos, colAddr, colBlock, colMessage));

        Runnable reload = () -> {
            table.getItems().clear();
            List<Ladder> editorLadders = new ArrayList<>();
            for (Tab tab : ladders.getTabLadder().getTabs()) {
                if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane)) {
                    editorLadders.add(pane.getLadder());
                }
            }
            List<LadderDiagnostics.DiagnosticIssue> issues = LadderDiagnostics.analyze(editorLadders);
            int errors = 0;
            int warnings = 0;
            int infos = 0;
            for (LadderDiagnostics.DiagnosticIssue issue : issues) {
                table.getItems().add(new DiagnosticRow(issue));
                switch (issue.severity()) {
                    case ERROR -> errors++;
                    case WARNING -> warnings++;
                    case INFO -> infos++;
                }
            }
            lblSummary.setText(I18n.get("ladder.dialog.diagnostics.summary", errors, warnings, infos));
        };
        reload.run();

        Runnable jumpSelected = () -> {
            DiagnosticRow row = table.getSelectionModel().getSelectedItem();
            if ((row != null) && (onJump != null)) {
                LadderDiagnostics.DiagnosticIssue issue = row.issue_;
                onJump.jumpToCell(issue.tabIndex(), issue.col(), issue.row());
            }
        };
        table.setOnMouseClicked(ev -> {
            if (ev.getClickCount() >= 1) {
                jumpSelected.run();
            }
        });
        table.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ENTER) {
                jumpSelected.run();
            }
        });
        btnRecheck.setOnAction(ev -> reload.run());

        HBox topBar = new HBox(12, lblSummary, btnRecheck);
        HBox.setHgrow(lblSummary, Priority.ALWAYS);
        lblSummary.setMaxWidth(Double.MAX_VALUE);
        VBox content = new VBox(8, topBar, lblHint, table);
        content.setPadding(new Insets(10));
        VBox.setVgrow(table, Priority.ALWAYS);
        dialog.getDialogPane().setContent(content);
        dialog.show();
    }
}
