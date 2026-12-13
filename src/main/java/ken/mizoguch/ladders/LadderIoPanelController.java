package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableRow;
import javafx.scene.control.TreeTableView;
import javafx.scene.control.cell.TextFieldTreeTableCell;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import ken.mizoguch.decotofu.I18n;

/**
 * Manages the IO tree table, filtered IO table, search results table, block value toggling,
 * and split-pane visibility/divider bindings on the ladder editor sidebar.
 */
final class LadderIoPanelController {

    private final DesignLaddersController controller_;
    private final DesignLaddersController.StageSettings stageSettings_;
    private final SplitPane splitIoLadder_;
    private final SplitPane splitIoIo_;
    private final CheckMenuItem menuViewIoPanel_;
    private final TabPane tabLadder_;
    private final TextField txtIoFilter_;
    private final TreeTableView<LadderTreeTableIo> treeTableIo_;
    private final TreeTableColumn<LadderTreeTableIo, String> treeTableIoAddress_;
    private final TreeTableColumn<LadderTreeTableIo, String> treeTableIoComment_;
    private final TreeTableColumn<LadderTreeTableIo, Double> treeTableIoValue_;
    private final TableView<DesignLaddersController.IoFilteredRow> tableIoFiltered_;
    private final TableColumn<DesignLaddersController.IoFilteredRow, String> tableIoFilteredScope_;
    private final TableColumn<DesignLaddersController.IoFilteredRow, String> tableIoFilteredAddress_;
    private final TableColumn<DesignLaddersController.IoFilteredRow, String> tableIoFilteredComment_;
    private final TableColumn<DesignLaddersController.IoFilteredRow, String> tableIoFilteredValue_;
    private final Button btnClearFindResults_;
    private final TableView<LadderTableIo> tableIo_;
    private final TableColumn<LadderTableIo, String> tableIoName_;
    private final TableColumn<LadderTableIo, String> tableIoAddress_;
    private final TableColumn<LadderTableIo, String> tableIoBlock_;
    private final TableColumn<LadderTableIo, String> tableIoPosition_;

    private ChangeListener<Number> ioLadderDividerListener_;

    LadderIoPanelController(DesignLaddersController controller,
            DesignLaddersController.StageSettings stageSettings,
            SplitPane splitIoLadder, SplitPane splitIoIo, CheckMenuItem menuViewIoPanel, TabPane tabLadder,
            TextField txtIoFilter, TreeTableView<LadderTreeTableIo> treeTableIo,
            TreeTableColumn<LadderTreeTableIo, String> treeTableIoAddress,
            TreeTableColumn<LadderTreeTableIo, String> treeTableIoComment,
            TreeTableColumn<LadderTreeTableIo, Double> treeTableIoValue,
            TableView<DesignLaddersController.IoFilteredRow> tableIoFiltered,
            TableColumn<DesignLaddersController.IoFilteredRow, String> tableIoFilteredScope,
            TableColumn<DesignLaddersController.IoFilteredRow, String> tableIoFilteredAddress,
            TableColumn<DesignLaddersController.IoFilteredRow, String> tableIoFilteredComment,
            TableColumn<DesignLaddersController.IoFilteredRow, String> tableIoFilteredValue,
            Button btnClearFindResults, TableView<LadderTableIo> tableIo,
            TableColumn<LadderTableIo, String> tableIoName, TableColumn<LadderTableIo, String> tableIoAddress,
            TableColumn<LadderTableIo, String> tableIoBlock, TableColumn<LadderTableIo, String> tableIoPosition) {
        controller_ = controller;
        stageSettings_ = stageSettings;
        splitIoLadder_ = splitIoLadder;
        splitIoIo_ = splitIoIo;
        menuViewIoPanel_ = menuViewIoPanel;
        tabLadder_ = tabLadder;
        txtIoFilter_ = txtIoFilter;
        treeTableIo_ = treeTableIo;
        treeTableIoAddress_ = treeTableIoAddress;
        treeTableIoComment_ = treeTableIoComment;
        treeTableIoValue_ = treeTableIoValue;
        tableIoFiltered_ = tableIoFiltered;
        tableIoFilteredScope_ = tableIoFilteredScope;
        tableIoFilteredAddress_ = tableIoFilteredAddress;
        tableIoFilteredComment_ = tableIoFilteredComment;
        tableIoFilteredValue_ = tableIoFilteredValue;
        btnClearFindResults_ = btnClearFindResults;
        tableIo_ = tableIo;
        tableIoName_ = tableIoName;
        tableIoAddress_ = tableIoAddress;
        tableIoBlock_ = tableIoBlock;
        tableIoPosition_ = tableIoPosition;
    }

    void bindEvents() {
        treeTableIo_.setRowFactory(tv -> new TreeTableRow<>() {
            private final Tooltip rowTooltip = new Tooltip();

            @Override
            protected void updateItem(LadderTreeTableIo item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || (item == null) || (getTreeItem() == null)
                        || (getTreeItem().getParent() == null)
                        || (getTreeItem().getParent() == tv.getRoot())) {
                    setTooltip(null);
                    return;
                }
                String tip = buildIoRowTooltip(item.getAddress());
                if ((tip != null) && !tip.isEmpty()) {
                    rowTooltip.setText(tip);
                    setTooltip(rowTooltip);
                } else {
                    setTooltip(null);
                }
            }
        });
        treeTableIo_.setOnContextMenuRequested((ContextMenuEvent event) -> {
            controller_.showManagedContextMenu(
                    LadderContextMenuBuilder.buildIoTreeContextMenu(controller_, controller_.getLadders(), treeTableIo_),
                    treeTableIo_, event.getScreenX(), event.getScreenY());
            event.consume();
        });
        treeTableIo_.setOnKeyPressed((KeyEvent event) -> {
            if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                if ((event.getCode() == KeyCode.F) && findSelectedTreeTableIo()) {
                    event.consume();
                }
            } else if (!event.isShortcutDown() && !event.isAltDown() && (event.getCode() == KeyCode.DELETE)) {
                event.consume();
            }
        });
        treeTableIoAddress_.setCellFactory(param -> new TextFieldTreeTableCell<>(new LadderAddressStringConverter()));
        treeTableIoAddress_.setCellValueFactory(param -> param.getValue().getValue().addressProperty());
        treeTableIoAddress_.setOnEditCommit(event -> {
            if ((event.getOldValue() != null) && (event.getNewValue() != null)
                    && !event.getOldValue().equals(event.getNewValue())) {
                TreeItem<LadderTreeTableIo> parent = event.getRowValue().getParent();
                if (parent == event.getTreeTableView().getRoot()) {
                    int idx = indexOfGroup(event.getTreeTableView(), event.getRowValue());
                    if ((LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX < idx)
                            && (idx < event.getTreeTableView().getRoot().getChildren().size())
                            && controller_.getLadders().ladderChangeTabName(idx, event.getNewValue())) {
                        return;
                    }
                } else {
                    int idx = indexOfGroup(event.getTreeTableView(), parent);
                    if (idx < event.getTreeTableView().getRoot().getChildren().size()) {
                        int oldIdx = event.getOldValue().startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                                ? idx
                                : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
                        int newIdx = event.getNewValue().startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                                ? idx
                                : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
                        controller_.getLadders().changeAddress(oldIdx, event.getOldValue(), newIdx,
                                event.getNewValue());
                    }
                }
            }
            treeTableIo_.refresh();
        });
        treeTableIoComment_.setCellFactory(param -> new TextFieldTreeTableCell<>(new LadderCommentStringConverter()) {
            @Override
            public void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || (item == null)) {
                    ((LadderCommentStringConverter) getConverter()).toString("");
                    setText(null);
                }
            }
        });
        treeTableIoComment_.setCellValueFactory(param -> param.getValue().getValue().commentProperty());
        treeTableIoComment_.setOnEditCommit(event -> {
            if ((event.getOldValue() != null) && (event.getNewValue() != null)
                    && !event.getOldValue().equals(event.getNewValue())) {
                TreeItem<LadderTreeTableIo> parent = event.getRowValue().getParent();
                if ((parent != null) && (parent != event.getTreeTableView().getRoot())) {
                    int idx = indexOfGroup(event.getTreeTableView(), parent);
                    if ((idx < event.getTreeTableView().getRoot().getChildren().size())
                            && controller_.getLadders().changeComment(idx,
                                    event.getRowValue().getValue().getAddress(), event.getNewValue())) {
                        return;
                    }
                }
            }
            treeTableIo_.refresh();
        });
        treeTableIoValue_.setCellFactory(param -> new TextFieldTreeTableCell<>(new LadderValueStringConverter()) {
            @Override
            public void updateItem(Double item, boolean empty) {
                LadderValueStringConverter conv = (LadderValueStringConverter) getConverter();
                TreeTableRow<LadderTreeTableIo> row = getTableRow();
                LadderTreeTableIo rowIo = (row != null) ? row.getItem() : null;
                int radix = (rowIo != null) ? rowIo.getDisplayRadix() : LadderNumber.RADIX_DECIMAL;
                conv.setRadix(radix);
                super.updateItem(item, empty);
                if (empty || (item == null)) {
                    setText(null);
                } else if (!isEditing()) {
                    setText(LadderNumber.formatDisplay(item, radix));
                }
            }

            @Override
            public void commitEdit(Double newValue) {
                LadderValueStringConverter conv = (LadderValueStringConverter) getConverter();
                TreeTableRow<LadderTreeTableIo> row = getTableRow();
                LadderTreeTableIo rowIo = (row != null) ? row.getItem() : null;
                if (rowIo != null) {
                    rowIo.setDisplayRadix(conv.getRadix());
                }
                super.commitEdit(newValue);
            }
        });
        treeTableIoValue_.setCellValueFactory(param -> param.getValue().getValue().valueProperty().asObject());
        treeTableIoValue_.setOnEditCommit(event -> {
            if ((event.getOldValue() != null) && (event.getNewValue() != null)) {
                TreeItem<LadderTreeTableIo> parent = event.getRowValue().getParent();
                if ((parent != null) && (parent != event.getTreeTableView().getRoot())) {
                    int idx = indexOfGroup(event.getTreeTableView(), parent);
                    if (idx < event.getTreeTableView().getRoot().getChildren().size()) {
                        String ioAddress = event.getRowValue().getValue().getAddress();
                        if ((ioAddress != null) && !ioAddress.isEmpty()) {
                            int targetIdx = ioAddress.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                                    ? idx
                                    : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
                            controller_.getLadders().setValue(targetIdx, ioAddress, event.getNewValue());
                            if (!controller_.getLadders().isCycling()) {
                                controller_.refreshLadder();
                            }
                            treeTableIo_.refresh();
                            return;
                        }
                    }
                }
            }
            treeTableIo_.refresh();
        });

        tableIo_.setOnKeyPressed((KeyEvent event) -> {
            if (!event.isShortcutDown() && !event.isAltDown() && (event.getCode() == KeyCode.DELETE)) {
                event.consume();
            }
        });
        tableIo_.setOnKeyReleased((KeyEvent event) -> {
            if ((event.getCode() == KeyCode.UP) || (event.getCode() == KeyCode.DOWN)) {
                event.consume();
                jumpToTableIo(tableIo_.getSelectionModel().getSelectedItem());
            }
        });
        tableIo_.setOnMouseClicked((MouseEvent event) -> {
            event.consume();
            if (event.getClickCount() == 1) {
                jumpToTableIo(tableIo_.getSelectionModel().getSelectedItem());
            }
        });
        tableIoName_.setCellValueFactory(param -> param.getValue().nameProperty());
        tableIoAddress_.setCellValueFactory(param -> param.getValue().addressProperty());
        tableIoBlock_.setCellValueFactory(param -> param.getValue().blockProperty());
        tableIoPosition_.setCellValueFactory(param -> param.getValue().positionProperty());
        tableIo_.setOnContextMenuRequested((ContextMenuEvent event) -> {
            controller_.showManagedContextMenu(
                    LadderContextMenuBuilder.buildFindTableContextMenu(controller_, tableIo_),
                    tableIo_, event.getScreenX(), event.getScreenY());
            event.consume();
        });
        if (btnClearFindResults_ != null) {
            btnClearFindResults_.setOnAction(e -> tableIo_.getItems().clear());
        }

        if (tableIoFiltered_ != null) {
            tableIoFilteredScope_.setCellValueFactory(p -> p.getValue().scope_);
            tableIoFilteredAddress_.setCellValueFactory(p -> p.getValue().address_);
            tableIoFilteredComment_.setCellValueFactory(p -> p.getValue().comment_);
            tableIoFilteredValue_.setCellValueFactory(p -> p.getValue().value_);
            tableIoFiltered_.setOnMouseClicked((MouseEvent event) -> {
                if (event.getClickCount() == 2) {
                    DesignLaddersController.IoFilteredRow row = tableIoFiltered_.getSelectionModel().getSelectedItem();
                    if ((row != null) && (row.sourceItem_ != null) && (row.sourceItem_.getAddress() != null)) {
                        String addr = row.sourceItem_.getAddress();
                        tableIo_.getItems().clear();
                        if (addr.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX) && (row.groupIdx_ > 0)) {
                            int tabIdx = row.groupIdx_ - 1;
                            if ((tabIdx >= 0) && (tabIdx < tabLadder_.getTabs().size())
                                    && (tabLadder_.getTabs().get(tabIdx).getContent() instanceof ScrollPane sp)
                                    && (sp.getContent() instanceof LadderPane lp)) {
                                addMatchingAddressRows(lp, addr);
                            }
                        } else {
                            for (Tab tab : tabLadder_.getTabs()) {
                                if ((tab.getContent() instanceof ScrollPane sp)
                                        && (sp.getContent() instanceof LadderPane lp)) {
                                    addMatchingAddressRows(lp, addr);
                                }
                            }
                        }
                    }
                }
            });
        }
        if (txtIoFilter_ != null) {
            txtIoFilter_.textProperty().addListener((obs, o, n) -> refreshIoFilter());
        }
    }

    private static int indexOfGroup(TreeTableView<LadderTreeTableIo> tv, TreeItem<LadderTreeTableIo> target) {
        ObservableList<TreeItem<LadderTreeTableIo>> groups = tv.getRoot().getChildren();
        for (int idx = 0; idx < groups.size(); idx++) {
            if (groups.get(idx) == target) {
                return idx;
            }
        }
        return groups.size();
    }

    void attachIoLadderDividerListener() {
        if (!splitIoLadder_.getDividers().isEmpty()) {
            if (ioLadderDividerListener_ == null) {
                ioLadderDividerListener_ = (ObservableValue<? extends Number> observable, Number oldValue,
                        Number newValue) -> {
                    if (newValue != null) {
                        stageSettings_.setIoLadderDividerPositions(newValue.doubleValue(), false);
                    }
                };
            }
            var posProp = splitIoLadder_.getDividers().get(0).positionProperty();
            posProp.removeListener(ioLadderDividerListener_);
            posProp.addListener(ioLadderDividerListener_);
        }
    }

    void setIoPanelVisible(boolean visible) {
        boolean currentlyVisible = splitIoLadder_.getItems().contains(splitIoIo_);
        if (visible && !currentlyVisible) {
            splitIoLadder_.getItems().add(0, splitIoIo_);
            attachIoLadderDividerListener();
            stageSettings_.setIoLadderDividerPositions(stageSettings_.getIoLadderDividerPositions(), true);
        } else if (!visible && currentlyVisible) {
            if (!splitIoLadder_.getDividers().isEmpty()) {
                stageSettings_.setIoLadderDividerPositions(splitIoLadder_.getDividers().get(0).getPosition(), false);
            }
            splitIoLadder_.getItems().remove(splitIoIo_);
        }
        if (menuViewIoPanel_ != null) {
            menuViewIoPanel_.setSelected(visible);
        }
    }

    void refreshIoFilter() {
        if ((txtIoFilter_ == null) || (tableIoFiltered_ == null) || (treeTableIo_ == null)) {
            return;
        }
        String raw = txtIoFilter_.getText();
        String query = (raw == null) ? "" : raw.trim().toLowerCase(Locale.ROOT);
        boolean filtering = !query.isEmpty();

        treeTableIo_.setVisible(!filtering);
        treeTableIo_.setManaged(!filtering);
        tableIoFiltered_.setVisible(filtering);
        tableIoFiltered_.setManaged(filtering);

        if (!filtering) {
            tableIoFiltered_.getItems().clear();
            return;
        }

        List<DesignLaddersController.IoFilteredRow> matches = new ArrayList<>();
        TreeItem<LadderTreeTableIo> root = treeTableIo_.getRoot();
        if (root != null) {
            ObservableList<TreeItem<LadderTreeTableIo>> groups = root.getChildren();
            for (int gIdx = 0; gIdx < groups.size(); gIdx++) {
                TreeItem<LadderTreeTableIo> group = groups.get(gIdx);
                String scopeName = (group.getValue() != null) ? group.getValue().getAddress() : ("#" + gIdx);
                for (TreeItem<LadderTreeTableIo> child : group.getChildren()) {
                    LadderTreeTableIo row = child.getValue();
                    if (row == null) {
                        continue;
                    }
                    String addr = (row.getAddress() != null) ? row.getAddress() : "";
                    String cmt = (row.getComment() != null) ? row.getComment() : "";
                    if (addr.toLowerCase(Locale.ROOT).contains(query)
                            || cmt.toLowerCase(Locale.ROOT).contains(query)
                            || scopeName.toLowerCase(Locale.ROOT).contains(query)) {
                        matches.add(new DesignLaddersController.IoFilteredRow(gIdx, scopeName, row));
                    }
                }
            }
        }
        tableIoFiltered_.getItems().setAll(matches);
    }

    void refreshFilteredIfNonBlank() {
        if ((txtIoFilter_ != null) && !txtIoFilter_.getText().isBlank()) {
            refreshIoFilter();
        }
    }

    void setAllIoExpanded(boolean expanded) {
        if (treeTableIo_.getRoot() != null) {
            for (TreeItem<LadderTreeTableIo> item : treeTableIo_.getRoot().getChildren()) {
                item.setExpanded(expanded);
            }
        }
    }

    void jumpToTableIo(LadderTableIo tblIo) {
        if (tblIo == null) {
            return;
        }
        for (int index = 0, size = tabLadder_.getTabs().size(); index < size; index++) {
            ScrollPane scrollPane = (ScrollPane) tabLadder_.getTabs().get(index).getContent();
            LadderPane pane = (LadderPane) scrollPane.getContent();
            if (pane.getLadder().getName().equals(tblIo.getName())) {
                LadderGridPane gridPane = pane.findGridPane(tblIo.getColumn(), tblIo.getRow());
                if (gridPane != null) {
                    tabLadder_.getSelectionModel().select(index);
                    controller_.getLadders().getLadderCommand().blockChangeSelect(scrollPane, pane,
                            gridPane.getLadderGrid(), false);
                    controller_.focusCellIfBlueprint(index, tblIo.getColumn(), tblIo.getRow());
                }
                break;
            }
        }
    }

    boolean canToggleSelectedBlockValue() {
        LadderPane pane = controller_.selectedLadderPane();
        if ((pane == null) || (pane.getPreviousGrids().size() != 1)) {
            return false;
        }
        LadderGrid grid = pane.getPreviousGrids().get(0);
        if ((grid == null) || (grid.getBlock() == null) || !grid.getBlock().usesIoAddress()) {
            return false;
        }
        String address = grid.getAddress();
        if ((address == null) || address.isEmpty() || LadderNumber.isNumber(address)) {
            return false;
        }
        int idx = address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                ? pane.getLadder().getIdx()
                : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
        return controller_.getLadders().getValue(idx, address) != null;
    }

    void toggleSelectedBlockValue() {
        LadderPane pane = controller_.selectedLadderPane();
        if ((pane == null) || (pane.getPreviousGrids().size() != 1)) {
            return;
        }
        LadderGrid grid = pane.getPreviousGrids().get(0);
        if ((grid == null) || (grid.getBlock() == null) || !grid.getBlock().usesIoAddress()) {
            return;
        }
        String address = grid.getAddress();
        if ((address == null) || address.isEmpty() || LadderNumber.isNumber(address)) {
            return;
        }
        int idx = address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                ? pane.getLadder().getIdx()
                : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
        LadderIo io = controller_.getLadders().getIoStore().io(idx, address);
        if (io != null) {
            controller_.getLadders().setValue(idx, address, Ladders.nextToggleValue(grid.getBlock(), io));
            if (!controller_.getLadders().isCycling()) {
                controller_.refreshLadder();
            }
        }
    }

    private void addMatchingAddressRows(LadderPane pane, String address) {
        for (int index = 0, size = pane.getChildren().size(); index < size; index++) {
            LadderGrid grid = ((LadderGridPane) pane.getChildren().get(index)).getLadderGrid();
            if (grid.getBlock() == LadderBlock.BLOCK_COMMENT) {
                continue;
            }
            boolean matched = address.equals(grid.getAddress());
            if (!matched) {
                LadderGrid.BlockFunction[] functions = grid.getBlockFunctions();
                if (functions != null) {
                    for (int i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                        if (!functions[i].isNumber() && address.equals(functions[i].getAddress())) {
                            matched = true;
                            break;
                        }
                    }
                }
            }
            if (matched) {
                tableIo_.getItems().add(new LadderTableIo(pane.getLadder().getName(), address,
                        LadderPane.formatBlockLabel(grid.getBlock()), grid.getColumnIndex(), grid.getRowIndex()));
            }
        }
    }

    boolean findSelectedTreeTableIo() {
        TreeItem<LadderTreeTableIo> selectedItem = treeTableIo_.getSelectionModel().getSelectedItem();
        if ((selectedItem == null) || (selectedItem.getParent() == null)) {
            return false;
        }
        LadderTreeTableIo treTableIo = selectedItem.getValue();
        LadderTreeTableIo treTableIoParent = selectedItem.getParent().getValue();
        if ((treTableIo == null) || (treTableIoParent == null)
                || (treTableIoParent == treeTableIo_.getRoot().getValue())) {
            return false;
        }

        String address = treTableIo.getAddress();
        if ((address == null) || address.isEmpty()) {
            return false;
        }
        tableIo_.getItems().clear();
        if (address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
            for (int index = 0, size = tabLadder_.getTabs().size(); index < size; index++) {
                LadderPane pane = (LadderPane) ((ScrollPane) tabLadder_.getTabs().get(index).getContent()).getContent();
                if (pane.getLadder().getName().replace(" ", "_").equals(treTableIoParent.getAddress())) {
                    addMatchingAddressRows(pane, address);
                    break;
                }
            }
        } else {
            for (int idx = 0, siz = tabLadder_.getTabs().size(); idx < siz; idx++) {
                LadderPane pane = (LadderPane) ((ScrollPane) tabLadder_.getTabs().get(idx).getContent()).getContent();
                addMatchingAddressRows(pane, address);
            }
        }
        return true;
    }

    void findBlocksByQuery(String query) {
        if ((query == null) || query.trim().isEmpty()) {
            return;
        }
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        setIoPanelVisible(true);
        tableIo_.getItems().clear();
        for (int idx = 0, siz = tabLadder_.getTabs().size(); idx < siz; idx++) {
            LadderPane pane = (LadderPane) ((ScrollPane) tabLadder_.getTabs().get(idx).getContent()).getContent();
            for (int i = 0, size = pane.getChildren().size(); i < size; i++) {
                LadderGrid grid = ((LadderGridPane) pane.getChildren().get(i)).getLadderGrid();
                if (DesignLaddersController.matchesSearchQuery(grid, normalized)) {
                    String addr = grid.getAddress();
                    String displayAddress = ((addr != null) && !addr.isEmpty()) ? addr : grid.getComment();
                    tableIo_.getItems().add(new LadderTableIo(pane.getLadder().getName(), displayAddress,
                            LadderPane.formatBlockLabel(grid.getBlock()), grid.getColumnIndex(), grid.getRowIndex()));
                }
            }
        }
    }

    private String buildIoRowTooltip(String address) {
        Ladders ladders = controller_.getLadders();
        if ((address == null) || address.isEmpty() || (ladders == null)) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        appendSoemTooltips(sb, ladders.getRegisterSoemIn(), address, "IN");
        appendSoemTooltips(sb, ladders.getRegisterSoemOut(), address, "OUT");
        String bounds = ladders.getTelemetry().formatWritableBounds(address);
        if (bounds != null) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(I18n.get("ladder.io.tooltip.bounds", bounds));
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    private static void appendSoemTooltips(StringBuilder sb, List<LadderRegisterSoemIo> regs, String address,
            String dir) {
        for (LadderRegisterSoemIo reg : regs) {
            if (address.equals(reg.address())) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(I18n.get("ladder.io.tooltip.soem", dir, reg.slave(), reg.bitsOffset(),
                        "0x" + Long.toHexString(reg.bitsMask()).toUpperCase(Locale.ROOT)));
            }
        }
    }

    void syncTreeTableIoValues(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            boolean expandedOnly) {
        if ((treeTableIo_ == null) || (treeTableIo_.getRoot() == null) || (ioMap == null)) {
            return;
        }
        ObservableList<TreeItem<LadderTreeTableIo>> ladderRows = treeTableIo_.getRoot().getChildren();
        for (int ladderIndex = 0; ladderIndex < ladderRows.size(); ladderIndex++) {
            TreeItem<LadderTreeTableIo> ladderRow = ladderRows.get(ladderIndex);
            if ((expandedOnly && !ladderRow.isExpanded()) || (ladderIndex >= ioMap.size())) {
                continue;
            }
            ConcurrentHashMap<String, LadderIo> ladderIoMap = ioMap.get(ladderIndex);
            for (TreeItem<LadderTreeTableIo> ioRow : ladderRow.getChildren()) {
                LadderTreeTableIo tableIo = ioRow.getValue();
                if (tableIo == null) {
                    continue;
                }
                LadderIo ladderIo = ladderIoMap.get(tableIo.getAddress());
                if (ladderIo == null) {
                    continue;
                }
                double value = ladderIo.getValue();
                if (value != tableIo.getValue()) {
                    tableIo.setValue(value);
                }
            }
        }
    }
}
