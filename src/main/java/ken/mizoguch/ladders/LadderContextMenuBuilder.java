package ken.mizoguch.ladders;

import javafx.collections.ObservableList;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableView;
import javafx.scene.input.KeyCode;
import ken.mizoguch.decotofu.I18n;

/**
 * Factory for context menus across ladder grid cells, tab headers, I/O tree rows, and search results.
 */
final class LadderContextMenuBuilder {

    private LadderContextMenuBuilder() {
    }

    static ContextMenu buildGridContextMenu(DesignLaddersController controller, Ladders ladders,
            LadderPane pane, LadderGridPane gridPane, ScrollPane scrollPane) {
        ContextMenu menu = new ContextMenu();
        if ((controller == null) || (ladders == null) || (pane == null) || (gridPane == null)) {
            return menu;
        }
        LadderGrid grid = gridPane.getLadderGrid();
        boolean cycling = ladders.isCycling();
        boolean editableCell = (grid != null) && (grid.getColumnIndex() > 0) && (grid.getRowIndex() > 0);
        boolean multiSelect = pane.getPreviousGrids().size() > 1;

        MenuItem miEdit = new MenuItem(I18n.get("menu.edit.block"));
        miEdit.setDisable(cycling || !editableCell || multiSelect);
        miEdit.setOnAction(e -> {
            if (grid.getBlock() == LadderBlock.SCRIPT) {
                controller.openScriptEditorDialog(pane, scrollPane, grid);
            } else {
                controller.showCommandInput(pane, scrollPane, LadderPane.formatGridCommand(grid), true, null);
            }
        });
        menu.getItems().add(miEdit);

        if (editableCell && !multiSelect && (grid.getBlock() == LadderBlock.SCRIPT)) {
            MenuItem miScript = new MenuItem(I18n.get("ladder.context.editScript"));
            miScript.setDisable(cycling);
            miScript.setOnAction(e -> controller.openScriptEditorDialog(pane, scrollPane, grid));
            menu.getItems().add(miScript);
        }

        if (controller.canToggleSelectedBlockValue()) {
            MenuItem miToggle = new MenuItem(I18n.get("menu.tools.toggleValue"));
            miToggle.setOnAction(e -> controller.toggleSelectedBlockValue());
            menu.getItems().add(miToggle);
        }

        menu.getItems().add(new SeparatorMenuItem());

        MenuItem miCut = new MenuItem(I18n.get("menu.edit.cut"));
        miCut.setDisable(cycling || !editableCell);
        miCut.setOnAction(e -> controller.dispatchPaneKey(KeyCode.X, false, true, false));

        MenuItem miCopy = new MenuItem(I18n.get("menu.edit.copy"));
        miCopy.setDisable(!editableCell);
        miCopy.setOnAction(e -> controller.dispatchPaneKey(KeyCode.C, false, true, false));

        MenuItem miPaste = new MenuItem(I18n.get("menu.edit.paste"));
        miPaste.setDisable(cycling || !editableCell || multiSelect);
        miPaste.setOnAction(e -> controller.dispatchPaneKey(KeyCode.V, false, true, false));

        MenuItem miDelete = new MenuItem(I18n.get("menu.edit.delete"));
        miDelete.setDisable(cycling || !editableCell);
        miDelete.setOnAction(e -> controller.dispatchPaneKey(KeyCode.DELETE, false, false, false));

        menu.getItems().addAll(miCut, miCopy, miPaste, miDelete, new SeparatorMenuItem());

        MenuItem miInvert = new MenuItem(I18n.get("menu.edit.invertBlock"));
        miInvert.setDisable(cycling || !editableCell || multiSelect
                || !DesignLaddersController.isInvertibleBlock(grid.getBlock()));
        miInvert.setOnAction(e -> controller.invertSelectedBlockInActivePane());

        MenuItem miEdge = new MenuItem(I18n.get("menu.edit.cycleEdge"));
        miEdge.setDisable(cycling || !editableCell || multiSelect
                || !DesignLaddersController.isEdgeCyclableBlock(grid.getBlock()));
        miEdge.setOnAction(e -> controller.dispatchPaneKey(KeyCode.SLASH, false, true, false));

        MenuItem miWireRight = new MenuItem(I18n.get("menu.edit.wireRight"));
        miWireRight.setDisable(cycling || !editableCell || multiSelect);
        miWireRight.setOnAction(e -> controller.dispatchPaneKey(KeyCode.RIGHT, false, true, false));

        MenuItem miWireDown = new MenuItem(I18n.get("menu.edit.wireDown"));
        miWireDown.setDisable(cycling || !editableCell || multiSelect);
        miWireDown.setOnAction(e -> controller.dispatchPaneKey(KeyCode.DOWN, false, true, false));

        menu.getItems().addAll(miInvert, miEdge, miWireRight, miWireDown, new SeparatorMenuItem());

        MenuItem miInsRow = new MenuItem(I18n.get("menu.edit.insertRow"));
        miInsRow.setDisable(cycling || (grid == null) || (grid.getRowIndex() <= 0));
        miInsRow.setOnAction(e -> controller.dispatchPaneKey(KeyCode.INSERT, true, false, false));

        MenuItem miDelRow = new MenuItem(I18n.get("menu.edit.deleteRow"));
        miDelRow.setDisable(cycling || (grid == null) || (grid.getRowIndex() <= 0));
        miDelRow.setOnAction(e -> controller.dispatchPaneKey(KeyCode.DELETE, true, false, false));

        MenuItem miInsCol = new MenuItem(I18n.get("menu.edit.insertColumn"));
        miInsCol.setDisable(cycling || (pane.getLadder().getColumn() >= LadderCommand.MAX_GRID_COLUMNS));
        miInsCol.setOnAction(e -> controller.insertColumnInActivePane(pane, scrollPane, grid));

        MenuItem miDelCol = new MenuItem(I18n.get("menu.edit.deleteColumn"));
        miDelCol.setDisable(cycling || !editableCell
                || (pane.getLadder().getColumn() <= LadderCommand.MIN_GRID_COLUMNS));
        miDelCol.setOnAction(e -> controller.deleteColumnInActivePane(pane, scrollPane, grid));

        menu.getItems().addAll(miInsRow, miDelRow, miInsCol, miDelCol);

        if (editableCell && !multiSelect && (grid.getBlock() != LadderBlock.EMPTY)
                && (grid.getBlock() != LadderBlock.CONTENTS)
                && (grid.getBlock() != LadderBlock.CONNECT_LINE)
                && (grid.getBlock() != LadderBlock.BLOCK_COMMENT)) {
            MenuItem miFind = new MenuItem(I18n.get("menu.edit.findUsages"));
            miFind.setOnAction(e -> controller.dispatchPaneKey(KeyCode.F, false, true, false));
            menu.getItems().addAll(new SeparatorMenuItem(), miFind);
        }
        return menu;
    }

    static ContextMenu buildTabContextMenu(DesignLaddersController controller, Ladders ladders,
            TabPane tabPane, Tab targetTab) {
        ContextMenu menu = new ContextMenu();
        if ((controller == null) || (ladders == null) || (tabPane == null)) {
            return menu;
        }
        boolean cycling = ladders.isCycling();
        int tabCount = tabPane.getTabs().size();
        int idx = (targetTab != null) ? tabPane.getTabs().indexOf(targetTab) : -1;
        LadderPane pane = ((targetTab != null) && (targetTab.getContent() instanceof ScrollPane sp)
                && (sp.getContent() instanceof LadderPane lp)) ? lp : null;

        MenuItem miNew = new MenuItem(I18n.get("menu.tab.new"));
        miNew.setDisable(cycling);
        miNew.setOnAction(e -> ladders.ladderNewTab());

        MenuItem miRename = new MenuItem(I18n.get("menu.tab.rename"));
        miRename.setDisable(pane == null);
        miRename.setOnAction(e -> {
            if (pane != null) {
                ladders.ladderChangeTabName(pane);
            }
        });

        MenuItem miDuplicate = new MenuItem(I18n.get("menu.tab.duplicate"));
        miDuplicate.setDisable(cycling || (pane == null));
        miDuplicate.setOnAction(e -> {
            if (pane != null) {
                ladders.ladderDuplicateTab(pane);
            }
        });

        MenuItem miGridSize = new MenuItem(I18n.get("menu.tab.gridSize"));
        miGridSize.setDisable(cycling || (pane == null));
        miGridSize.setOnAction(e -> {
            if (pane != null) {
                controller.promptTabGridSize(pane);
            }
        });

        MenuItem miMoveLeft = new MenuItem(I18n.get("menu.tab.moveLeft"));
        miMoveLeft.setDisable(cycling || (pane == null) || (idx <= 0));
        miMoveLeft.setOnAction(e -> {
            if (pane != null) {
                ladders.ladderMoveLeft(pane.getLadder());
            }
        });

        MenuItem miMoveRight = new MenuItem(I18n.get("menu.tab.moveRight"));
        miMoveRight.setDisable(cycling || (pane == null) || (idx < 0) || (idx >= (tabCount - 1)));
        miMoveRight.setOnAction(e -> {
            if (pane != null) {
                ladders.ladderMoveRight(pane.getLadder());
            }
        });

        MenuItem miClose = new MenuItem(I18n.get("menu.tab.close"));
        miClose.setDisable(cycling || (idx < 0) || (tabCount <= 1));
        miClose.setOnAction(e -> {
            if ((idx >= 0) && (tabPane.getTabs().size() > 1)) {
                ladders.ladderRemoveTab(idx);
            }
        });

        menu.getItems().addAll(miNew, miRename, miDuplicate, miGridSize,
                new SeparatorMenuItem(), miMoveLeft, miMoveRight,
                new SeparatorMenuItem(), miClose);
        return menu;
    }

    static ContextMenu buildIoTreeContextMenu(DesignLaddersController controller, Ladders ladders,
            TreeTableView<LadderTreeTableIo> treeTableIo) {
        ContextMenu menu = new ContextMenu();
        if ((controller == null) || (ladders == null) || (treeTableIo == null)) {
            return menu;
        }
        TreeItem<LadderTreeTableIo> selected = treeTableIo.getSelectionModel().getSelectedItem();
        if ((selected != null) && (selected.getParent() != null)
                && (selected.getParent() != treeTableIo.getRoot())
                && (selected.getValue() != null)) {
            LadderTreeTableIo row = selected.getValue();
            String address = row.getAddress();

            Menu formatMenu = new Menu(I18n.get("ladder.context.displayFormat"));
            ToggleGroup radixGroup = new ToggleGroup();
            RadioMenuItem decItem = new RadioMenuItem("DEC (10)");
            RadioMenuItem hexItem = new RadioMenuItem("HEX (16)");
            RadioMenuItem binItem = new RadioMenuItem("BIN (2)");
            decItem.setToggleGroup(radixGroup);
            hexItem.setToggleGroup(radixGroup);
            binItem.setToggleGroup(radixGroup);
            int curRadix = row.getDisplayRadix();
            if (curRadix == LadderNumber.RADIX_HEXADECIMAL) {
                hexItem.setSelected(true);
            } else if (curRadix == LadderNumber.RADIX_BINARY) {
                binItem.setSelected(true);
            } else {
                decItem.setSelected(true);
            }
            decItem.setOnAction(e -> {
                row.setDisplayRadix(LadderNumber.RADIX_DECIMAL);
                treeTableIo.refresh();
                controller.refreshLadder();
            });
            hexItem.setOnAction(e -> {
                row.setDisplayRadix(LadderNumber.RADIX_HEXADECIMAL);
                treeTableIo.refresh();
                controller.refreshLadder();
            });
            binItem.setOnAction(e -> {
                row.setDisplayRadix(LadderNumber.RADIX_BINARY);
                treeTableIo.refresh();
                controller.refreshLadder();
            });
            formatMenu.getItems().addAll(decItem, hexItem, binItem);

            MenuItem miToggle = new MenuItem(I18n.get("menu.tools.toggleValue"));
            miToggle.setOnAction(e -> {
                ObservableList<TreeItem<LadderTreeTableIo>> groups = treeTableIo.getRoot().getChildren();
                int groupIdx = groups.indexOf(selected.getParent());
                int targetIdx = ((address != null) && address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX))
                        ? Math.max(0, groupIdx)
                        : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
                Double val = ladders.getValue(targetIdx, address);
                if (val != null) {
                    ladders.setValue(targetIdx, address, (val == 0.0) ? 1.0 : 0.0);
                    controller.refreshLadder();
                }
            });

            MenuItem miFind = new MenuItem(I18n.get("menu.edit.findUsages"));
            miFind.setOnAction(e -> controller.findSelectedTreeTableIo());

            MenuItem miReplace = new MenuItem(I18n.get("menu.edit.replaceAddress"));
            miReplace.setDisable(ladders.isCycling());
            miReplace.setOnAction(e -> controller.openReplaceAddressDialog(address));

            menu.getItems().addAll(formatMenu, miToggle, new SeparatorMenuItem(), miFind, miReplace,
                    new SeparatorMenuItem());
        }

        MenuItem miExpand = new MenuItem(I18n.get("menu.view.expandAllIo"));
        miExpand.setOnAction(e -> controller.setAllIoExpanded(true));
        MenuItem miCollapse = new MenuItem(I18n.get("menu.view.collapseAllIo"));
        miCollapse.setOnAction(e -> controller.setAllIoExpanded(false));
        menu.getItems().addAll(miExpand, miCollapse);
        return menu;
    }

    static ContextMenu buildFindTableContextMenu(DesignLaddersController controller, TableView<LadderTableIo> tableIo) {
        ContextMenu menu = new ContextMenu();
        if ((controller == null) || (tableIo == null)) {
            return menu;
        }
        LadderTableIo sel = tableIo.getSelectionModel().getSelectedItem();
        MenuItem miJump = new MenuItem(I18n.get("ladder.context.jumpToBlock"));
        miJump.setDisable(sel == null);
        miJump.setOnAction(e -> controller.jumpToTableIo(sel));

        MenuItem miClear = new MenuItem(I18n.get("menu.view.clearFindResults"));
        miClear.setDisable(tableIo.getItems().isEmpty());
        miClear.setOnAction(e -> tableIo.getItems().clear());

        menu.getItems().addAll(miJump, miClear);
        return menu;
    }
}
