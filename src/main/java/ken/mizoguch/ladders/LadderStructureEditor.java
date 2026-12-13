package ken.mizoguch.ladders;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableView;
import javafx.scene.image.Image;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;

/**
 * Performs structural edits across ladder sheets, tabs, addresses, comments, rows, and columns.
 */
final class LadderStructureEditor {

    private final Stage stage_;
    private final List<Image> icons_;
    private final Ladders ladders_;
    private final LadderEditTransaction tx_;
    private final LadderBlockMutator mutator_;

    LadderStructureEditor(Stage stage, List<Image> icons, Ladders ladders,
            LadderEditTransaction tx, LadderBlockMutator mutator) {
        stage_ = stage;
        icons_ = icons;
        ladders_ = ladders;
        tx_ = tx;
        mutator_ = mutator;
    }

    void changeAddress(int oldIdx, String oldAddress, int newIdx, String newAddress) {
        if ((oldAddress == null) || (newAddress == null)) {
            return;
        }
        if ((oldIdx == newIdx) && oldAddress.equals(newAddress)) {
            return;
        }

        synchronized (ladders_.getLock()) {
            int ioSize = ladders_.getIoMap().size();
            if ((oldIdx < 0) || (oldIdx >= ioSize) || (newIdx < 0) || (newIdx >= ioSize)) {
                return;
            }
            if (ladders_.getIoMap().get(newIdx).containsKey(newAddress)) {
                return;
            }

            if (tx_.shouldRecordHistory()) {
                LadderHistory history = tx_.startHistory(LadderCommandType.CHANGE_ADDRESS);
                history.setOriginal(new LadderJsonLadder(oldIdx, oldAddress, null));
                history.setRevised(new LadderJsonLadder(newIdx, newAddress, null));
                tx_.pushHistory();
            }

            LadderPane pane;
            int index, size;

            if (oldIdx == LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX) {
                if (ladders_.getLadders() != null) {
                    for (index = 0, size = ladders_.getLadders().length; index < size; index++) {
                        replaceLadderAddress(ladders_.getLadders()[index], oldAddress, newAddress, null);
                    }
                }
                for (index = 0, size = ladders_.getTabLadder().getTabs().size(); index < size; index++) {
                    pane = ((LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs().get(index).getContent())
                            .getContent());
                    replaceLadderAddress(pane.getLadder(), oldAddress, newAddress, pane);
                }
            } else {
                int tabIndex = oldIdx - 1;
                if ((ladders_.getLadders() != null) && (tabIndex >= 0)
                        && (tabIndex < ladders_.getLadders().length)) {
                    replaceLadderAddress(ladders_.getLadders()[tabIndex], oldAddress, newAddress, null);
                }
                if ((tabIndex >= 0) && (tabIndex < ladders_.getTabLadder().getTabs().size())) {
                    pane = ((LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs().get(tabIndex).getContent())
                            .getContent());
                    replaceLadderAddress(pane.getLadder(), oldAddress, newAddress, pane);
                }
            }

            ObservableList<TreeItem<LadderTreeTableIo>> oldLaddersAddress = ladders_.getTreeTableIo().getRoot()
                    .getChildren().get(oldIdx).getChildren();
            TreeItem<LadderTreeTableIo> movedItem = null;
            for (index = 0, size = oldLaddersAddress.size(); index < size; index++) {
                TreeItem<LadderTreeTableIo> candidate = oldLaddersAddress.get(index);
                if ((candidate.getValue() != null) && oldAddress.equals(candidate.getValue().getAddress())) {
                    candidate.getValue().setAddress(newAddress);
                    if (oldIdx != newIdx) {
                        oldLaddersAddress.remove(index);
                        movedItem = candidate;
                    }
                    break;
                }
            }
            if (movedItem != null) {
                ladders_.getTreeTableIo().getRoot().getChildren().get(newIdx).getChildren().add(movedItem);
            }

            LadderIo io = ladders_.getIoMap().get(oldIdx).remove(oldAddress);
            if (io != null) {
                io.setAddress(newAddress);
                ladders_.getIoMap().get(newIdx).put(newAddress, io);
            }

            if ((oldIdx < ladders_.getCommentMap().size()) && (newIdx < ladders_.getCommentMap().size())) {
                String comment = ladders_.getCommentMap().get(oldIdx).remove(oldAddress);
                if (comment != null) {
                    ladders_.getCommentMap().get(newIdx).put(newAddress, comment);
                }
            }

            if ((oldIdx < ladders_.getScriptIoMap().size()) && (newIdx < ladders_.getScriptIoMap().size())) {
                LadderIo scriptIo = ladders_.getScriptIoMap().get(oldIdx).remove(oldAddress);
                if (scriptIo != null) {
                    scriptIo.setAddress(newAddress);
                    ladders_.getScriptIoMap().get(newIdx).put(newAddress, scriptIo);
                }
            }
        }
    }

    private void replaceLadderAddress(Ladder ladder, String oldAddress, String newAddress, LadderPane pane) {
        if (ladder == null) {
            return;
        }
        for (int index = 0, size = ladder.getLadderGrids().size(); index < size; index++) {
            LadderGrid ladderGrid = ladder.getLadderGrids().get(index);
            boolean addrChanged = Objects.equals(ladderGrid.getAddress(), oldAddress);
            if (addrChanged) {
                ladderGrid.setAddress(newAddress);
            }
            boolean fnChanged = false;
            for (int fnIndex = 0; fnIndex < LadderGrid.LADDER_BLOCK_FUNCTIONS; fnIndex++) {
                LadderGrid.BlockFunction fn = ladderGrid.getBlockFunctions()[fnIndex];
                if (!fn.isNumber() && Objects.equals(oldAddress, fn.getAddress())) {
                    fn.setAddress(newAddress);
                    fnChanged = true;
                }
            }
            if (pane != null) {
                LadderGridPane gridPane = pane.findGridPane(ladderGrid);
                if (gridPane != null) {
                    if (addrChanged) {
                        gridPane.changeAddress();
                    }
                    if (fnChanged) {
                        gridPane.changeBlockFunction();
                    }
                }
            }
        }
    }

    boolean changeComment(int idx, String address, String comment) {
        return changeComment(ladders_.getTabLadder(), ladders_.getTreeTableIo(), ladders_.getIoMap(),
                ladders_.getCommentMap(), idx, address, comment);
    }

    boolean changeComment(TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap, int idx, String address,
            String comment) {
        if ((idx < 0) || (idx >= commentMap.size()) || (idx >= ioMap.size())) {
            return false;
        }
        String oldComment = LadderGrid.LADDER_GRID_INITIAL_COMMENT;

        if (comment == null) {
            comment = LadderGrid.LADDER_GRID_INITIAL_COMMENT;
        }

        if (comment.isEmpty()) {
            if (commentMap.get(idx).containsKey(address)) {
                oldComment = commentMap.get(idx).get(address);
                commentMap.get(idx).remove(address);
            }
        } else {
            if (commentMap.get(idx).containsKey(address)) {
                if (comment.equals(commentMap.get(idx).get(address))) {
                    return false;
                }
                oldComment = commentMap.get(idx).get(address);
            }
            commentMap.get(idx).put(address, comment);
        }

        if (tx_.shouldRecordHistory()) {
            LadderHistory history = tx_.startHistory(LadderCommandType.CHANGE_COMMENT);
            history.setOriginal(new LadderJsonLadder(idx, address, oldComment));
            history.setRevised(new LadderJsonLadder(idx, address, comment));
            tx_.pushHistory();
        }

        int index, size;

        if (idx == LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX) {
            for (index = 0, size = tabPane.getTabs().size(); index < size; index++) {
                ((LadderPane) ((ScrollPane) tabPane.getTabs().get(index).getContent()).getContent())
                        .setComments(address, comment);
            }
        } else if ((idx - 1) < tabPane.getTabs().size()) {
            ((LadderPane) ((ScrollPane) tabPane.getTabs().get(idx - 1).getContent()).getContent()).setComments(address,
                    comment);
        }

        if (!ioMap.get(idx).containsKey(address)) {
            ioMap.get(idx).put(address, new LadderIo(address));
            treeTableView.getRoot().getChildren().get(idx).getChildren()
                    .add(new TreeItem<>(new LadderTreeTableIo(address, comment)));
        }
        ioMap.get(idx).get(address).setComment(comment);

        ObservableList<TreeItem<LadderTreeTableIo>> ovLaddersAddress = treeTableView.getRoot().getChildren().get(idx)
                .getChildren();
        for (index = 0, size = ovLaddersAddress.size(); index < size; index++) {
            if (ovLaddersAddress.get(index).getValue().getAddress().equals(address)) {
                ovLaddersAddress.get(index).getValue().setComment(comment);
            }
        }
        return true;
    }

    LadderPane ladderCreate(int idx, String name, int gridColumn, int gridRow, double gridMinSize,
            double gridMaxSize, double gridContentsWidth, double gridContentsHight) {
        return ladderCreate(ladders_, ladders_.getTabLadder(), ladders_.getTreeTableIo(), ladders_.getIoMap(),
                ladders_.getCommentMap(), ladders_.getScriptIoMap(), idx, name, gridColumn, gridRow, gridMinSize,
                gridMaxSize, gridContentsWidth, gridContentsHight);
    }

    LadderPane ladderCreate(Ladders ladders, TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> scriptIoMap, int idx, String name, int gridColumn,
            int gridRow, double gridMinSize, double gridMaxSize, double gridContentsWidth, double gridContentsHight) {
        if (tx_.shouldRecordHistory()) {
            LadderHistory history = tx_.startHistory(LadderCommandType.LADDER_CREATE);
            history.setRevised(new LadderJsonLadder(idx, name, gridColumn, gridRow));
            tx_.pushCurrentHistoryDirectly();
        }

        treeTableView.getRoot().getChildren().add(idx,
                new TreeItem<>(new LadderTreeTableIo(name.replace(" ", "_"), idx)));
        LadderIoStore.addRows(ioMap, commentMap, scriptIoMap, idx);

        LadderPane pane = new LadderPane(ladders, idx, name, gridColumn, gridRow, gridMinSize, gridMaxSize,
                gridContentsWidth, gridContentsHight);
        ScrollPane scrollPane = new ScrollPane(pane);
        scrollPane.setFitToWidth(true);
        scrollPane.setFitToHeight(true);
        scrollPane.hvalueProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    scrollPane.requestLayout();
                });
        scrollPane.vvalueProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    scrollPane.requestLayout();
                });
        scrollPane.addEventFilter(MouseEvent.MOUSE_PRESSED, (MouseEvent event) -> {
            scrollPane.requestFocus();
        });
        tabPane.getTabs().add(idx - 1, new Tab(name, scrollPane));
        for (int i = idx, size = tabPane.getTabs().size(); i < size; i++) {
            LadderPane existingPane = (LadderPane) ((ScrollPane) tabPane.getTabs().get(i).getContent()).getContent();
            existingPane.getLadder().setIdx(i + 1);
            updateTreeTableGroupIdx(treeTableView, i + 1, i + 1);
        }
        pane.startUp(stage_, icons_);
        return pane;
    }

    LadderPane ladderDuplicate(LadderPane sourcePane, int idx, String name, double gridMinSize,
            double gridMaxSize, double gridContentsWidth, double gridContentsHight) {
        if (sourcePane == null) {
            return null;
        }
        Ladder src = sourcePane.getLadder();
        LadderJsonLadder snapshot = new LadderJsonLadder(idx, name, src.getColumn(), src.getRow());
        LadderSnapshotCodec.backupBlocks(snapshot, sourcePane);
        if (!src.getBlueprintLayout().isEmpty()) {
            snapshot.setBlueprintLayout(src.getBlueprintLayout().toJsonMap());
        }

        Map<String, String> copiedComments = null;
        int srcIdx = src.getIdx();
        if ((srcIdx > 0) && (srcIdx < ladders_.getCommentMap().size())
                && !ladders_.getCommentMap().get(srcIdx).isEmpty()) {
            copiedComments = new HashMap<>(ladders_.getCommentMap().get(srcIdx));
        }

        if (tx_.shouldRecordHistory()) {
            LadderHistory history = tx_.startHistory(LadderCommandType.LADDER_CREATE);
            history.setRevised(snapshot);
            if (copiedComments != null) {
                history.setComments(new HashMap<>(copiedComments));
            }
            tx_.pushHistory();
        }

        boolean prevDisable = tx_.isDisableHistory();
        tx_.setDisableHistory(true);
        LadderPane pane;
        try {
            pane = ladderCreate(idx, name, src.getColumn(), src.getRow(),
                    gridMinSize, gridMaxSize, gridContentsWidth, gridContentsHight);
            LadderSnapshotCodec.restoreBlocks(tx_, mutator_, ladders_, snapshot, pane, true);
            pane.getLadder().getBlueprintLayout().copyFrom(src.getBlueprintLayout());
            if (copiedComments != null) {
                for (Map.Entry<String, String> entry : copiedComments.entrySet()) {
                    changeComment(idx, entry.getKey(), entry.getValue());
                }
            }
        } finally {
            tx_.setDisableHistory(prevDisable);
        }
        return pane;
    }

    void ladderRemove(int tabIndex) {
        if (tx_.shouldRecordHistory()) {
            LadderPane pane = (LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs().get(tabIndex)
                    .getContent()).getContent();
            LadderHistory history = tx_.startHistory(LadderCommandType.LADDER_REMOVE);
            history.setOriginal(new LadderJsonLadder(pane.getLadder().getIdx(), pane.getLadder().getName(),
                    pane.getLadder().getColumn(), pane.getLadder().getRow()));
            LadderSnapshotCodec.backupBlocks(history.getOriginal(), pane);
            if (!pane.getLadder().getBlueprintLayout().isEmpty()) {
                history.getOriginal().setBlueprintLayout(pane.getLadder().getBlueprintLayout().toJsonMap());
            }
            int commentIdx = tabIndex + 1;
            if ((commentIdx < ladders_.getCommentMap().size())
                    && !ladders_.getCommentMap().get(commentIdx).isEmpty()) {
                history.setComments(new HashMap<>(ladders_.getCommentMap().get(commentIdx)));
            }
            tx_.pushHistory();
        }

        ladders_.getTreeTableIo().getRoot().getChildren().remove(tabIndex + 1);
        ladders_.getIoStore().removeLadderRow(tabIndex + 1);

        for (int index = tabIndex + 1, size = ladders_.getTabLadder().getTabs().size(); index < size; index++) {
            ((LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs().get(index).getContent()).getContent())
                    .getLadder().setIdx(index);
            updateTreeTableGroupIdx(ladders_.getTreeTableIo(), index, index);
        }
        ladders_.getTabLadder().getTabs().remove(tabIndex);
    }

    private void updateTreeTableGroupIdx(TreeTableView<LadderTreeTableIo> treeTableView, int treeChildIdx,
            int ladderIdx) {
        if ((treeTableView != null) && (treeTableView.getRoot() != null)) {
            ObservableList<TreeItem<LadderTreeTableIo>> children = treeTableView.getRoot().getChildren();
            if ((treeChildIdx > 0) && (treeChildIdx < children.size())
                    && (children.get(treeChildIdx).getValue() != null)) {
                children.get(treeChildIdx).getValue().setValue((double) ladderIdx);
            }
        }
    }

    boolean ladderRemoveRow(LadderPane pane, LadderGrid grid) {
        Ladder ladder = pane.getLadder();

        if (ladder.getRow() > 2) {
            if (tx_.shouldRecordHistory()) {
                LadderHistory history = tx_.startHistory(LadderCommandType.LADDER_REMOVE_ROW);
                history.setOriginal(
                        new LadderJsonLadder(pane.getLadder().getIdx(), grid.getColumnIndex(), grid.getRowIndex()));
                LadderSnapshotCodec.backupBlocksRow(history.getOriginal(), pane, grid.getRowIndex());
                tx_.pushHistory();
            }

            LadderGrid gridBuf, gridColumnBegin;
            LadderGridPane gridPaneBuf;
            int columnIndex, columnSize, rowIndex, rowSize;

            int removedRow = grid.getRowIndex();
            gridColumnBegin = ladder.findGrid(0, removedRow);
            gridBuf = gridColumnBegin;

            for (columnIndex = 0, columnSize = ladder.getColumn(); columnIndex < columnSize; columnIndex++) {
                if (gridBuf.getUpLadderGrid() != null) {
                    gridBuf.getUpLadderGrid().setDownLadderGrid(gridBuf.getDownLadderGrid());
                }
                if (gridBuf.getDownLadderGrid() != null) {
                    gridBuf.getDownLadderGrid().setUpLadderGrid(gridBuf.getUpLadderGrid());
                    if (gridBuf.isVertical() != gridBuf.getDownLadderGrid().isVertical()) {
                        gridPaneBuf = pane.findGridPane(gridBuf.getDownLadderGrid());
                        gridBuf.getDownLadderGrid().setVertical(gridBuf.isVertical());
                        gridPaneBuf.changeStrokeVertical();
                        gridPaneBuf.setEditing(true);
                    }
                } else {
                    if (gridBuf.isVertical() && (gridBuf.getUpLadderGrid() != null)) {
                        gridPaneBuf = pane.findGridPane(gridBuf.getUpLadderGrid());
                        gridBuf.getUpLadderGrid().setVerticalOr(false);
                        gridPaneBuf.changeStrokeVerticalOr();
                        gridPaneBuf.setEditing(true);
                    }
                }
                ladder.removeLadderGrid(gridBuf);
                pane.getChildren().remove(pane.findGridPane(gridBuf));
                gridBuf = gridBuf.getRightLadderGrid();
            }

            for (rowIndex = gridColumnBegin.getRowIndex() + 1, rowSize = ladder.getRow(); rowIndex < rowSize; rowIndex++) {
                gridColumnBegin = gridColumnBegin.getDownLadderGrid();
                gridBuf = gridColumnBegin;
                for (columnIndex = 0, columnSize = ladder.getColumn(); columnIndex < columnSize; columnIndex++) {
                    gridPaneBuf = pane.findGridPane(gridBuf);
                    gridBuf.setRowIndex(rowIndex - 1);
                    pane.setGridRowIndex(gridPaneBuf, rowIndex - 1);
                    if (gridBuf.getBlock() == LadderBlock.CONTENTS) {
                        gridPaneBuf.changeContents();
                    }
                    gridBuf = gridBuf.getRightLadderGrid();
                }
            }
            ladder.setRow(ladder.getRow() - 1);
            ladder.getBlueprintLayout().onRemoveRow(removedRow);
            pane.layout();
            return true;
        }
        return false;
    }

    boolean ladderInsertRow(LadderPane pane, LadderGrid grid) {
        Ladder ladder = pane.getLadder();
        LadderGrid gridNew, gridBuf, gridRight;
        LadderGridPane gridPaneNew;
        int columnIndex, columnSize, rowIndex;

        if (grid != null) {
            LadderGrid gridColumnBegin;
            LadderGridPane gridPaneBuf;
            int rowSize;

            if (tx_.shouldRecordHistory()) {
                LadderHistory history = tx_.startHistory(LadderCommandType.LADDER_INSERT_ROW);
                history.setRevised(
                        new LadderJsonLadder(pane.getLadder().getIdx(), grid.getColumnIndex(), grid.getRowIndex()));
                tx_.pushHistory();
            }

            gridColumnBegin = ladder.findGrid(0, ladder.getRow() - 1);
            int insertedRow = grid.getRowIndex();
            rowIndex = insertedRow;
            gridBuf = ladder.findGrid(0, rowIndex);
            gridRight = null;

            for (columnIndex = 0, columnSize = ladder.getColumn(); columnIndex < columnSize; columnIndex++) {
                gridPaneNew = pane.addGrid(columnIndex, rowIndex);
                gridNew = gridPaneNew.getLadderGrid();
                gridNew.setLeftLadderGrid(gridRight);
                gridNew.setUpLadderGrid(gridBuf.getUpLadderGrid());
                if (gridRight != null) {
                    gridRight.setRightLadderGrid(gridNew);
                }
                gridNew.setDownLadderGrid(gridBuf);
                if (columnIndex > 0) {
                    gridNew.setVertical(gridBuf.isVertical());
                    gridPaneNew.changeStrokeVertical();
                    gridNew.setVerticalOr(gridBuf.isVertical());
                    gridPaneNew.changeStrokeVerticalOr();
                    gridPaneNew.setEditing(true);
                }
                gridRight = gridNew;
                if (gridBuf.getUpLadderGrid() != null) {
                    gridBuf.getUpLadderGrid().setDownLadderGrid(gridNew);
                }
                gridBuf.setUpLadderGrid(gridNew);
                gridBuf = gridBuf.getRightLadderGrid();
            }

            for (rowIndex = gridColumnBegin.getRowIndex(), rowSize = grid.getRowIndex(); rowIndex >= rowSize; rowIndex--) {
                gridBuf = gridColumnBegin;
                for (columnIndex = 0, columnSize = ladder.getColumn(); columnIndex < columnSize; columnIndex++) {
                    gridPaneBuf = pane.findGridPane(gridBuf);
                    gridBuf.setRowIndex(rowIndex + 1);
                    pane.setGridRowIndex(gridPaneBuf, rowIndex + 1);
                    if (gridBuf.getBlock() == LadderBlock.CONTENTS) {
                        gridPaneBuf.changeContents();
                    }
                    gridBuf = gridBuf.getRightLadderGrid();
                }
                gridColumnBegin = gridColumnBegin.getUpLadderGrid();
            }
            ladder.setRow(ladder.getRow() + 1);
            ladder.getBlueprintLayout().onInsertRow(insertedRow);
            pane.layout();
            return true;
        } else {
            if (tx_.shouldRecordHistory()) {
                LadderHistory history = tx_.startHistory(LadderCommandType.LADDER_INSERT_ROW);
                history.setRevised(new LadderJsonLadder(pane.getLadder().getIdx(), 0, ladder.getRow()));
                tx_.pushHistory();
            }

            rowIndex = ladder.getRow();
            gridBuf = ladder.findGrid(0, rowIndex - 1);
            gridRight = null;

            for (columnIndex = 0, columnSize = ladder.getColumn(); columnIndex < columnSize; columnIndex++) {
                gridPaneNew = pane.addGrid(columnIndex, rowIndex);
                gridNew = gridPaneNew.getLadderGrid();
                gridNew.setLeftLadderGrid(gridRight);
                gridNew.setUpLadderGrid(gridBuf);
                if (gridRight != null) {
                    gridRight.setRightLadderGrid(gridNew);
                }
                gridNew.setDownLadderGrid(null);
                if (columnIndex > 0) {
                    gridPaneNew.setEditing(true);
                }
                gridRight = gridNew;
                gridBuf.setDownLadderGrid(gridNew);
                gridBuf = gridBuf.getRightLadderGrid();
            }
        }
        ladder.setRow(ladder.getRow() + 1);
        pane.layout();
        return true;
    }

    boolean ladderRemoveColumn(LadderPane pane, LadderGrid grid) {
        if ((pane == null) || (grid == null)) {
            return false;
        }
        Ladder ladder = pane.getLadder();
        int oldCols = ladder.getColumn();
        int oldRows = ladder.getRow();
        int targetCol = grid.getColumnIndex();
        if ((targetCol <= 0) || (targetCol >= oldCols) || (oldCols <= LadderCommand.MIN_GRID_COLUMNS)) {
            return false;
        }

        if (tx_.shouldRecordHistory()) {
            LadderHistory history = tx_.startHistory(LadderCommandType.LADDER_REMOVE_COLUMN);
            history.setOriginal(new LadderJsonLadder(ladder.getIdx(), targetCol, grid.getRowIndex()));
            LadderSnapshotCodec.backupBlocksColumn(history.getOriginal(), pane, targetCol);
            tx_.pushHistory();
        }

        LadderGridPane[][] existing = collectGridPaneMatrix(pane, oldCols, oldRows);

        for (int r = 0; r < oldRows; r++) {
            LadderGridPane gp = existing[targetCol][r];
            if (gp != null) {
                ladder.removeLadderGrid(gp.getLadderGrid());
                pane.getChildren().remove(gp);
            }
        }

        for (int c = targetCol + 1; c < oldCols; c++) {
            for (int r = 0; r < oldRows; r++) {
                LadderGridPane gp = existing[c][r];
                if (gp != null) {
                    LadderGrid g = gp.getLadderGrid();
                    g.setColumnIndex(c - 1);
                    pane.setGridColumnIndex(gp, c - 1);
                    if (g.getBlock() == LadderBlock.CONTENTS) {
                        gp.changeContents();
                    }
                }
            }
        }

        ladder.setColumn(oldCols - 1);
        ladder.getBlueprintLayout().onRemoveColumn(targetCol);
        relinkAllGrids(pane);
        pane.layout();
        return true;
    }

    boolean ladderInsertColumn(LadderPane pane, LadderGrid grid) {
        if (pane == null) {
            return false;
        }
        Ladder ladder = pane.getLadder();
        int oldCols = ladder.getColumn();
        int oldRows = ladder.getRow();
        if (oldCols >= LadderCommand.MAX_GRID_COLUMNS) {
            return false;
        }
        int targetCol = ((grid != null) && (grid.getColumnIndex() >= 1) && (grid.getColumnIndex() < oldCols))
                ? grid.getColumnIndex()
                : oldCols;
        int histRow = ((grid != null) && (grid.getRowIndex() > 0)) ? grid.getRowIndex() : ((oldRows > 1) ? 1 : 0);

        if (tx_.shouldRecordHistory()) {
            LadderHistory history = tx_.startHistory(LadderCommandType.LADDER_INSERT_COLUMN);
            history.setRevised(new LadderJsonLadder(ladder.getIdx(), targetCol, histRow));
            tx_.pushHistory();
        }
        return insertColumn(pane, targetCol, true);
    }

    boolean insertColumn(LadderPane pane, int targetCol, boolean autoBridge) {
        Ladder ladder = pane.getLadder();
        int oldCols = ladder.getColumn();
        int oldRows = ladder.getRow();
        if ((targetCol < 1) || (targetCol > oldCols) || (oldCols >= LadderCommand.MAX_GRID_COLUMNS)) {
            return false;
        }

        LadderGridPane[][] existing = collectGridPaneMatrix(pane, oldCols, oldRows);

        for (int c = oldCols - 1; c >= targetCol; c--) {
            for (int r = 0; r < oldRows; r++) {
                LadderGridPane gp = existing[c][r];
                if (gp != null) {
                    LadderGrid g = gp.getLadderGrid();
                    g.setColumnIndex(c + 1);
                    pane.setGridColumnIndex(gp, c + 1);
                    if (g.getBlock() == LadderBlock.CONTENTS) {
                        gp.changeContents();
                    }
                }
            }
        }

        ladder.setColumn(oldCols + 1);
        for (int r = 0; r < oldRows; r++) {
            LadderGridPane gpNew = pane.addGrid(targetCol, r);
            LadderGrid gNew = gpNew.getLadderGrid();
            if (r > 0) {
                gpNew.setEditing(true);
                if (autoBridge && (targetCol > 1) && (targetCol < oldCols)) {
                    LadderGridPane leftGp = existing[targetCol - 1][r];
                    LadderGridPane rightGp = existing[targetCol][r];
                    if ((leftGp != null) && (rightGp != null)) {
                        LadderBlock leftBlock = leftGp.getLadderGrid().getBlock();
                        LadderBlock rightBlock = rightGp.getLadderGrid().getBlock();
                        if (isHorizontalPassThroughLeft(leftBlock)
                                && (rightBlock != null)
                                && (rightBlock != LadderBlock.EMPTY)
                                && (rightBlock != LadderBlock.BLOCK_COMMENT)
                                && (rightBlock != LadderBlock.CONTENTS)) {
                            gNew.setBlock(LadderBlock.CONNECT_LINE);
                            gpNew.changeBlock();
                        }
                    }
                }
            }
        }

        relinkAllGrids(pane);
        ladder.getBlueprintLayout().onInsertColumn(targetCol);
        pane.layout();
        return true;
    }

    private static LadderGridPane[][] collectGridPaneMatrix(LadderPane pane, int cols, int rows) {
        LadderGridPane[][] existing = new LadderGridPane[cols][rows];
        for (Node node : pane.getChildren()) {
            LadderGridPane gp = (LadderGridPane) node;
            LadderGrid g = gp.getLadderGrid();
            int c = g.getColumnIndex();
            int r = g.getRowIndex();
            if ((c >= 0) && (c < cols) && (r >= 0) && (r < rows)) {
                existing[c][r] = gp;
            }
        }
        return existing;
    }

    private static boolean isHorizontalPassThroughLeft(LadderBlock block) {
        if (block == null) {
            return false;
        }
        return switch (block) {
            case CONNECT_LINE, LOAD, LOAD_NOT, LOAD_RISING, LOAD_RISING_NOT, LOAD_FALLING, LOAD_FALLING_NOT,
                    COMPARISON_EQUAL, COMPARISON_NOT_EQUAL, COMPARISON_LESS, COMPARISON_LESS_EQUAL,
                    COMPARISON_GREATER, COMPARISON_GREATER_EQUAL, COMPARISON_AND_BITS, COMPARISON_OR_BITS,
                    COMPARISON_XOR_BITS -> true;
            default -> false;
        };
    }

    private void relinkAllGrids(LadderPane pane) {
        Ladder ladder = pane.getLadder();
        int cols = ladder.getColumn();
        int rows = ladder.getRow();
        LadderGrid[][] matrix = new LadderGrid[cols][rows];
        for (LadderGrid g : ladder.getLadderGrids()) {
            int c = g.getColumnIndex();
            int r = g.getRowIndex();
            if ((c >= 0) && (c < cols) && (r >= 0) && (r < rows)) {
                matrix[c][r] = g;
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                LadderGrid g = matrix[c][r];
                if (g != null) {
                    g.setLeftLadderGrid((c > 0) ? matrix[c - 1][r] : null);
                    g.setRightLadderGrid((c + 1 < cols) ? matrix[c + 1][r] : null);
                    g.setUpLadderGrid((r > 0) ? matrix[c][r - 1] : null);
                    g.setDownLadderGrid((r + 1 < rows) ? matrix[c][r + 1] : null);
                }
            }
        }
    }

    void ladderMoveLeft(Ladder ladder) {
        int idx = ladder.getIdx();
        if (idx > 1) {
            LadderHistory history = null;
            if (tx_.shouldRecordHistory()) {
                history = tx_.startHistory(LadderCommandType.LADDER_MOVE_LEFT);
                history.setOriginal(new LadderJsonLadder(ladder.getIdx()));
            }

            ObservableList<TreeItem<LadderTreeTableIo>> treeChildren = ladders_.getTreeTableIo().getRoot().getChildren();
            if (idx < treeChildren.size()) {
                TreeItem<LadderTreeTableIo> treeItem = treeChildren.remove(idx);
                treeChildren.add(idx - 1, treeItem);
            }
            ladders_.getIoStore().swapLadderRows(idx, idx - 1);

            ((LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs().get(idx - 2).getContent()).getContent())
                    .getLadder().setIdx(idx);
            ladder.setIdx(idx - 1);
            updateTreeTableGroupIdx(ladders_.getTreeTableIo(), idx - 1, idx - 1);
            updateTreeTableGroupIdx(ladders_.getTreeTableIo(), idx, idx);
            sortTabsByLadderIdx();

            if (history != null) {
                history.setRevised(new LadderJsonLadder(ladder.getIdx()));
                tx_.pushHistory();
            }
        }
    }

    void ladderMoveRight(Ladder ladder) {
        int idx = ladder.getIdx();
        if (idx < ladders_.getTabLadder().getTabs().size()) {
            LadderHistory history = null;
            if (tx_.shouldRecordHistory()) {
                history = tx_.startHistory(LadderCommandType.LADDER_MOVE_RIGHT);
                history.setOriginal(new LadderJsonLadder(ladder.getIdx()));
            }

            ObservableList<TreeItem<LadderTreeTableIo>> treeChildren = ladders_.getTreeTableIo().getRoot().getChildren();
            if ((idx + 1) < treeChildren.size()) {
                TreeItem<LadderTreeTableIo> treeItem = treeChildren.remove(idx);
                treeChildren.add(idx + 1, treeItem);
            }
            ladders_.getIoStore().swapLadderRows(idx, idx + 1);

            ((LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs().get(idx).getContent()).getContent())
                    .getLadder().setIdx(idx);
            ladder.setIdx(idx + 1);
            updateTreeTableGroupIdx(ladders_.getTreeTableIo(), idx, idx);
            updateTreeTableGroupIdx(ladders_.getTreeTableIo(), idx + 1, idx + 1);
            sortTabsByLadderIdx();

            if (history != null) {
                history.setRevised(new LadderJsonLadder(ladder.getIdx()));
                tx_.pushHistory();
            }
        }
    }

    private void sortTabsByLadderIdx() {
        ladders_.getTabLadder().getTabs().sort((o1, o2) -> ((LadderPane) ((ScrollPane) o1.getContent()).getContent())
                .getLadder().getIdx()
                - ((LadderPane) ((ScrollPane) o2.getContent()).getContent()).getLadder().getIdx());
    }

    void ladderChangeName(LadderPane pane, String name) {
        if (!pane.getLadder().getName().equals(name)) {
            LadderHistory history = null;
            if (tx_.shouldRecordHistory()) {
                history = tx_.startHistory(LadderCommandType.LADDER_CHANGE_NAME);
                history.setOriginal(new LadderJsonLadder(pane.getLadder().getIdx(), pane.getLadder().getName()));
            }

            pane.getLadder().setName(name);
            ObservableList<TreeItem<LadderTreeTableIo>> treeChildren = ladders_.getTreeTableIo().getRoot().getChildren();
            int idx = pane.getLadder().getIdx();
            if ((idx > LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX) && (idx < treeChildren.size())) {
                treeChildren.get(idx).getValue().setAddress(name.replace(" ", "_"));
            }

            if (history != null) {
                history.setRevised(new LadderJsonLadder(pane.getLadder().getIdx(), pane.getLadder().getName()));
                tx_.pushHistory();
            }
        }
        ladders_.getTabLadder().getTabs().get(pane.getLadder().getIdx() - 1)
                .setText(pane.isChanged() ? (name + " *") : name);
    }

    void ladderChangeSelect(int index) {
        ladders_.getTabLadder().getSelectionModel().select(index);
    }
}
