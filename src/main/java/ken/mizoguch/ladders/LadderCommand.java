/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TabPane;
import javafx.scene.control.TreeTableView;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import ken.mizoguch.console.Console;

/**
 * Facade coordinating undoable ladder edits, selection, clipboard, structural tab/grid edits,
 * cell mutations, and JSON backup/restore via specialized package collaborators.
 *
 * @author mizoguch-ken
 */
public class LadderCommand {

    static final int MIN_GRID_COLUMNS = 4;
    static final int MAX_GRID_COLUMNS = 32;

    private final Ladders ladders_;
    private final LadderEditTransaction tx_;
    private final LadderBlockMutator mutator_;
    private final LadderStructureEditor editor_;
    private final LadderBlockClipboard clipboard_;

    /**
     *
     * @param stage
     * @param icons
     * @param ladders
     */
    public LadderCommand(Stage stage, List<Image> icons, Ladders ladders) {
        ladders_ = ladders;
        tx_ = new LadderEditTransaction(ladders);
        mutator_ = new LadderBlockMutator(ladders, tx_);
        editor_ = new LadderStructureEditor(stage, icons, ladders, tx_, mutator_);
        clipboard_ = new LadderBlockClipboard(ladders, tx_, editor_);
    }

    /**
     *
     */
    public void clearHistoryManager() {
        tx_.clearHistoryManager();
    }

    /**
     *
     * @return
     */
    public LadderHistoryManager getHistoryManager() {
        return tx_.getHistoryManager();
    }

    /**
     *
     * @param historyManager
     */
    public void setHistoryManager(LadderHistoryManager historyManager) {
        tx_.setHistoryManager(historyManager);
    }

    /**
     *
     * @return
     */
    public int getHistoryGeneration() {
        return tx_.getHistoryGeneration();
    }

    /**
     *
     * @param historyGeneration
     */
    public void setHistoryGeneration(int historyGeneration) {
        tx_.setHistoryGeneration(historyGeneration);
    }

    /**
     *
     * @return true when at least one undoable change exists
     */
    public boolean canUndo() {
        return tx_.canUndo();
    }

    /**
     *
     * @return true when at least one redoable change exists
     */
    public boolean canRedo() {
        return tx_.canRedo();
    }

    /**
     *
     * @return true when the block copy buffer contains at least one grid entry
     */
    public boolean hasCopyBuffer() {
        return clipboard_.hasCopyBuffer();
    }

    /**
     *
     * @return
     */
    public boolean undo() {
        LadderHistory history = tx_.nextUndoHistory();
        if (history != null) {
            tx_.setDisableHistory(true);
            try {
                replayUndo(history);
                return true;
            } catch (Exception ex) {
                Console.writeStackTrace(LadderCommand.class.getName(), ex);
            } finally {
                tx_.setDisableHistory(false);
            }
        }
        return false;
    }

    /**
     *
     * @return
     */
    public boolean redo() {
        LadderHistory history = tx_.nextRedoHistory();
        if (history != null) {
            tx_.setDisableHistory(true);
            try {
                replayRedo(history);
                return true;
            } catch (Exception ex) {
                Console.writeStackTrace(LadderCommand.class.getName(), ex);
            } finally {
                tx_.setDisableHistory(false);
            }
        }
        return false;
    }

    private void replayUndo(LadderHistory history) {
        switch (history.getCommand()) {
            case CHANGE_ADDRESS -> changeAddress(history.getRevised().getIdx(), history.getRevised().getAddress(),
                    history.getOriginal().getIdx(), history.getOriginal().getAddress());
            case CHANGE_COMMENT -> changeComment(history.getOriginal().getIdx(), history.getOriginal().getAddress(),
                    history.getOriginal().getComment());
            case LADDER_CREATE -> ladderRemove(history.getRevised().getIdx() - 1);
            case LADDER_REMOVE -> {
                LadderPane pane = ladderCreate(history.getOriginal().getIdx(), history.getOriginal().getName(),
                        history.getOriginal().getColumn(), history.getOriginal().getRow(),
                        LadderDefaults.LADDER_DEFAULT_GRID_MIN_SIZE, LadderDefaults.LADDER_DEFAULT_GRID_MAX_SIZE,
                        LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_WIDTH,
                        LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_HIGHT);
                restoreBlocks(history.getOriginal(), pane, true);
                if (history.getOriginal().getBlueprintLayout() != null) {
                    pane.getLadder().getBlueprintLayout().fromJsonMap(history.getOriginal().getBlueprintLayout());
                }
                if (history.getComments() != null) {
                    for (Map.Entry<String, String> entry : history.getComments().entrySet()) {
                        changeComment(history.getOriginal().getIdx(), entry.getKey(), entry.getValue());
                    }
                }
                ladders_.getTabLadder().getSelectionModel().select(history.getOriginal().getIdx() - 1);
            }
            case LADDER_REMOVE_ROW -> {
                ScrollPane scrollPane = selectAndScrollPane(history.getOriginal().getIdx());
                LadderPane pane = (LadderPane) scrollPane.getContent();
                int col = history.getOriginal().getColumnIndex();
                int row = history.getOriginal().getRowIndex();
                if (ladderInsertRow(pane, pane.getLadder().findGrid(col, row))) {
                    LadderGrid grid = pane.getLadder().findGrid(col, row);
                    restoreBlocks(history.getOriginal(), history.getRevised(), pane, true, true);
                    selectNeighborOrClear(scrollPane, pane, grid, true);
                }
            }
            case LADDER_INSERT_ROW -> {
                ScrollPane scrollPane = selectAndScrollPane(history.getRevised().getIdx());
                LadderPane pane = (LadderPane) scrollPane.getContent();
                LadderGrid grid = pane.getLadder().findGrid(
                        history.getRevised().getColumnIndex(), history.getRevised().getRowIndex());
                if (ladderRemoveRow(pane, grid)) {
                    selectNeighborOrClear(scrollPane, pane, grid, false);
                }
            }
            case LADDER_REMOVE_COLUMN -> {
                ScrollPane scrollPane = selectAndScrollPane(history.getOriginal().getIdx());
                LadderPane pane = (LadderPane) scrollPane.getContent();
                int col = history.getOriginal().getColumnIndex();
                int row = history.getOriginal().getRowIndex();
                if (editor_.insertColumn(pane, col, false)) {
                    restoreBlocks(history.getOriginal(), history.getRevised(), pane, true, true);
                    blockChangeSelect(scrollPane, pane, pane.getLadder().findGrid(col, row), false);
                }
            }
            case LADDER_INSERT_COLUMN -> {
                ScrollPane scrollPane = selectAndScrollPane(history.getRevised().getIdx());
                LadderPane pane = (LadderPane) scrollPane.getContent();
                int col = history.getRevised().getColumnIndex();
                int row = history.getRevised().getRowIndex();
                LadderGrid grid = pane.getLadder().findGrid(col, row);
                if (ladderRemoveColumn(pane, grid)) {
                    LadderGrid nextGrid = pane.getLadder().findGrid(col, row);
                    if (nextGrid == null) {
                        nextGrid = pane.getLadder().findGrid(Math.max(1, col - 1), row);
                    }
                    blockChangeSelect(scrollPane, pane, nextGrid, false);
                }
            }
            case LADDER_MOVE_LEFT -> ladderMoveRight(
                    ((LadderPane) selectAndScrollPane(history.getRevised().getIdx()).getContent()).getLadder());
            case LADDER_MOVE_RIGHT -> ladderMoveLeft(
                    ((LadderPane) selectAndScrollPane(history.getRevised().getIdx()).getContent()).getLadder());
            case LADDER_CHANGE_NAME -> ladderChangeName(
                    (LadderPane) selectAndScrollPane(history.getRevised().getIdx()).getContent(),
                    history.getOriginal().getName());
            case BLOCK_CHANGE -> {
                LadderJsonLadder targetRef = (history.getOriginal() != null)
                        ? history.getOriginal()
                        : history.getRevised();
                ScrollPane scrollPane = selectAndScrollPane(targetRef.getIdx());
                LadderPane pane = (LadderPane) scrollPane.getContent();
                LadderGrid grid = pane.getLadder().findGrid(targetRef.getColumnIndex(), targetRef.getRowIndex());
                restoreBlocks(history.getOriginal(), history.getRevised(), pane, true, true);
                blockChangeSelect(scrollPane, pane, grid, false);
            }
        }
    }

    private void replayRedo(LadderHistory history) {
        switch (history.getCommand()) {
            case CHANGE_ADDRESS -> changeAddress(history.getOriginal().getIdx(), history.getOriginal().getAddress(),
                    history.getRevised().getIdx(), history.getRevised().getAddress());
            case CHANGE_COMMENT -> changeComment(history.getRevised().getIdx(), history.getRevised().getAddress(),
                    history.getRevised().getComment());
            case LADDER_CREATE -> {
                LadderPane pane = ladderCreate(history.getRevised().getIdx(), history.getRevised().getName(),
                        history.getRevised().getColumn(), history.getRevised().getRow(),
                        LadderDefaults.LADDER_DEFAULT_GRID_MIN_SIZE, LadderDefaults.LADDER_DEFAULT_GRID_MAX_SIZE,
                        LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_WIDTH,
                        LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_HIGHT);
                restoreBlocks(history.getRevised(), pane, true);
                if (history.getRevised().getBlueprintLayout() != null) {
                    pane.getLadder().getBlueprintLayout().fromJsonMap(history.getRevised().getBlueprintLayout());
                }
                if (history.getComments() != null) {
                    for (Map.Entry<String, String> entry : history.getComments().entrySet()) {
                        changeComment(history.getRevised().getIdx(), entry.getKey(), entry.getValue());
                    }
                }
                ladders_.getTabLadder().getSelectionModel().select(history.getRevised().getIdx() - 1);
            }
            case LADDER_REMOVE -> ladderRemove(history.getOriginal().getIdx() - 1);
            case LADDER_REMOVE_ROW -> {
                ScrollPane scrollPane = selectAndScrollPane(history.getOriginal().getIdx());
                LadderPane pane = (LadderPane) scrollPane.getContent();
                LadderGrid grid = pane.getLadder().findGrid(
                        history.getOriginal().getColumnIndex(), history.getOriginal().getRowIndex());
                if (ladderRemoveRow(pane, grid)) {
                    selectNeighborOrClear(scrollPane, pane, grid, false);
                }
            }
            case LADDER_INSERT_ROW -> {
                ScrollPane scrollPane = selectAndScrollPane(history.getRevised().getIdx());
                LadderPane pane = (LadderPane) scrollPane.getContent();
                int col = history.getRevised().getColumnIndex();
                int row = history.getRevised().getRowIndex();
                if (ladderInsertRow(pane, pane.getLadder().findGrid(col, row))) {
                    LadderGrid grid = pane.getLadder().findGrid(col, row);
                    restoreBlocks(history.getRevised(), history.getOriginal(), pane, true, true);
                    selectNeighborOrClear(scrollPane, pane, grid, true);
                }
            }
            case LADDER_REMOVE_COLUMN -> {
                ScrollPane scrollPane = selectAndScrollPane(history.getOriginal().getIdx());
                LadderPane pane = (LadderPane) scrollPane.getContent();
                int col = history.getOriginal().getColumnIndex();
                int row = history.getOriginal().getRowIndex();
                LadderGrid grid = pane.getLadder().findGrid(col, row);
                if (ladderRemoveColumn(pane, grid)) {
                    LadderGrid nextGrid = pane.getLadder().findGrid(col, row);
                    if (nextGrid == null) {
                        nextGrid = pane.getLadder().findGrid(Math.max(1, col - 1), row);
                    }
                    blockChangeSelect(scrollPane, pane, nextGrid, false);
                }
            }
            case LADDER_INSERT_COLUMN -> {
                ScrollPane scrollPane = selectAndScrollPane(history.getRevised().getIdx());
                LadderPane pane = (LadderPane) scrollPane.getContent();
                int col = history.getRevised().getColumnIndex();
                int row = history.getRevised().getRowIndex();
                if (editor_.insertColumn(pane, col, true)) {
                    blockChangeSelect(scrollPane, pane, pane.getLadder().findGrid(col, row), false);
                }
            }
            case LADDER_MOVE_LEFT -> ladderMoveLeft(
                    ((LadderPane) selectAndScrollPane(history.getOriginal().getIdx()).getContent()).getLadder());
            case LADDER_MOVE_RIGHT -> ladderMoveRight(
                    ((LadderPane) selectAndScrollPane(history.getOriginal().getIdx()).getContent()).getLadder());
            case LADDER_CHANGE_NAME -> ladderChangeName(
                    (LadderPane) selectAndScrollPane(history.getOriginal().getIdx()).getContent(),
                    history.getRevised().getName());
            case BLOCK_CHANGE -> {
                LadderJsonLadder targetRef = (history.getRevised() != null)
                        ? history.getRevised()
                        : history.getOriginal();
                ScrollPane scrollPane = selectAndScrollPane(targetRef.getIdx());
                LadderPane pane = (LadderPane) scrollPane.getContent();
                LadderGrid grid = pane.getLadder().findGrid(targetRef.getColumnIndex(), targetRef.getRowIndex());
                restoreBlocks(history.getRevised(), history.getOriginal(), pane, true, true);
                blockChangeSelect(scrollPane, pane, grid, false);
            }
        }
    }

    private ScrollPane selectAndScrollPane(int ladderIdx) {
        int tabIdx = ladderIdx - 1;
        ladders_.getTabLadder().getSelectionModel().select(tabIdx);
        return (ScrollPane) ladders_.getTabLadder().getTabs().get(tabIdx).getContent();
    }

    private void selectNeighborOrClear(ScrollPane scrollPane, LadderPane pane, LadderGrid grid, boolean upFirst) {
        LadderGrid primary = upFirst ? grid.getUpLadderGrid() : grid.getDownLadderGrid();
        LadderGrid secondary = upFirst ? grid.getDownLadderGrid() : grid.getUpLadderGrid();
        if (primary != null) {
            blockChangeSelect(scrollPane, pane, primary, false);
        } else if (secondary != null) {
            blockChangeSelect(scrollPane, pane, secondary, false);
        } else {
            blockChangeSelect(scrollPane, pane, null, false);
        }
    }

    /**
     *
     * @return
     */
    public boolean isDisableHistory() {
        return tx_.isDisableHistory();
    }

    /**
     *
     * @param isDisableHistory
     */
    public void setDisableHistory(boolean isDisableHistory) {
        tx_.setDisableHistory(isDisableHistory);
    }

    /**
     *
     * @param oldIdx
     * @param oldAddress
     * @param newIdx
     * @param newAddress
     */
    public void changeAddress(int oldIdx, String oldAddress, int newIdx, String newAddress) {
        editor_.changeAddress(oldIdx, oldAddress, newIdx, newAddress);
    }

    /**
     *
     * @param idx
     * @param address
     * @param comment
     * @return
     */
    public boolean changeComment(int idx, String address, String comment) {
        return editor_.changeComment(idx, address, comment);
    }

    /**
     *
     * @param tabPane
     * @param treeTableView
     * @param ioMap
     * @param commentMap
     * @param idx
     * @param address
     * @param comment
     * @return
     */
    public boolean changeComment(TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap, int idx, String address,
            String comment) {
        return editor_.changeComment(tabPane, treeTableView, ioMap, commentMap, idx, address, comment);
    }

    /**
     *
     * @param idx
     * @param name
     * @param gridColumn
     * @param gridRow
     * @param gridMinSize
     * @param gridMaxSize
     * @param gridContentsWidth
     * @param gridContentsHight
     * @return
     */
    public LadderPane ladderCreate(int idx, String name, int gridColumn, int gridRow, double gridMinSize,
            double gridMaxSize, double gridContentsWidth, double gridContentsHight) {
        return editor_.ladderCreate(idx, name, gridColumn, gridRow, gridMinSize, gridMaxSize, gridContentsWidth,
                gridContentsHight);
    }

    /**
     *
     * @param ladders
     * @param tabPane
     * @param treeTableView
     * @param ioMap
     * @param commentMap
     * @param scriptIoMap
     * @param idx
     * @param name
     * @param gridColumn
     * @param gridRow
     * @param gridMinSize
     * @param gridMaxSize
     * @param gridContentsWidth
     * @param gridContentsHight
     * @return
     */
    public LadderPane ladderCreate(Ladders ladders, TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> scriptIoMap, int idx, String name, int gridColumn,
            int gridRow, double gridMinSize, double gridMaxSize, double gridContentsWidth, double gridContentsHight) {
        return editor_.ladderCreate(ladders, tabPane, treeTableView, ioMap, commentMap, scriptIoMap, idx, name,
                gridColumn, gridRow, gridMinSize, gridMaxSize, gridContentsWidth, gridContentsHight);
    }

    public LadderPane ladderDuplicate(LadderPane sourcePane, int idx, String name, double gridMinSize,
            double gridMaxSize, double gridContentsWidth, double gridContentsHight) {
        return editor_.ladderDuplicate(sourcePane, idx, name, gridMinSize, gridMaxSize, gridContentsWidth,
                gridContentsHight);
    }

    /**
     *
     * @param tabIndex
     */
    public void ladderRemove(int tabIndex) {
        editor_.ladderRemove(tabIndex);
    }

    /**
     *
     * @param pane
     * @param grid
     * @return
     */
    public boolean ladderRemoveRow(LadderPane pane, LadderGrid grid) {
        return editor_.ladderRemoveRow(pane, grid);
    }

    /**
     *
     * @param pane
     * @param grid
     * @return
     */
    public boolean ladderInsertRow(LadderPane pane, LadderGrid grid) {
        return editor_.ladderInsertRow(pane, grid);
    }

    public boolean ladderRemoveColumn(LadderPane pane, LadderGrid grid) {
        return editor_.ladderRemoveColumn(pane, grid);
    }

    public boolean ladderInsertColumn(LadderPane pane, LadderGrid grid) {
        return editor_.ladderInsertColumn(pane, grid);
    }

    /**
     *
     * @param ladder
     */
    public void ladderMoveLeft(Ladder ladder) {
        editor_.ladderMoveLeft(ladder);
    }

    /**
     *
     * @param ladder
     */
    public void ladderMoveRight(Ladder ladder) {
        editor_.ladderMoveRight(ladder);
    }

    /**
     *
     * @param pane
     * @param name
     */
    public void ladderChangeName(LadderPane pane, String name) {
        editor_.ladderChangeName(pane, name);
    }

    /**
     *
     * @param index
     */
    public void ladderChangeSelect(int index) {
        editor_.ladderChangeSelect(index);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @return
     */
    public boolean blockClear(Ladder ladder, LadderGrid grid, LadderGridPane gridPane) {
        return clipboard_.blockClear(ladder, grid, gridPane);
    }

    /**
     *
     * @param pane
     * @param grids
     * @return
     */
    public boolean blocksClear(LadderPane pane, List<LadderGrid> grids) {
        return clipboard_.blocksClear(pane, grids);
    }

    public void blocksCopy(List<LadderGrid> grids) {
        clipboard_.blocksCopy(grids);
    }

    /**
     *
     * @param pane
     * @param grids
     * @return
     */
    public boolean blocksCut(LadderPane pane, List<LadderGrid> grids) {
        return clipboard_.blocksCut(pane, grids);
    }

    /**
     *
     * @param pane
     * @param grid
     * @return
     */
    public boolean blockPaste(LadderPane pane, LadderGrid grid) {
        return clipboard_.blockPaste(pane, grid);
    }

    /**
     *
     * @param scrollPane
     * @param pane
     * @param grid
     * @param isSelectRange
     */
    public void blockChangeSelect(ScrollPane scrollPane, LadderPane pane, LadderGrid grid, boolean isSelectRange) {
        LadderSelectionController.blockChangeSelect(scrollPane, pane, grid, isSelectRange);
    }

    /**
     *
     * @param scrollPane
     * @param pane
     * @param rowIndex
     * @param grid
     * @param isSelectRange
     */
    public void blockChangeSelectRow(ScrollPane scrollPane, LadderPane pane, int rowIndex, LadderGrid grid,
            boolean isSelectRange) {
        LadderSelectionController.blockChangeSelectRow(scrollPane, pane, rowIndex, grid, isSelectRange);
    }

    /**
     *
     * @return
     */
    public boolean blockChangeStart() {
        return tx_.blockChangeStart();
    }

    /**
     *
     * @param ladder
     * @param grid
     * @return
     */
    public boolean blockChangeOriginal(Ladder ladder, LadderGrid grid) {
        return tx_.blockChangeOriginal(ladder, grid);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @return
     */
    public boolean blockChangeRevised(Ladder ladder, LadderGrid grid) {
        return tx_.blockChangeRevised(ladder, grid);
    }

    /**
     *
     * @param column
     * @param row
     * @return
     */
    public boolean blockChangeEnd(int column, int row) {
        return tx_.blockChangeEnd(column, row);
    }

    /**
     *
     * @param ladder
     * @param previousGrid
     * @param previousGridPane
     * @param grid
     * @param gridPane
     * @param isVertical
     */
    public void blockChangeVerticalOrVertical(Ladder ladder, LadderGrid previousGrid, LadderGridPane previousGridPane,
            LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        mutator_.blockChangeVerticalOrVertical(ladder, previousGrid, previousGridPane, grid, gridPane, isVertical);
    }

    /**
     *
     * @param ladder
     * @param previousGrid
     * @param previousGridPane
     * @param grid
     * @param gridPane
     * @param isVertical
     */
    public void blockChangeVerticalVerticalOr(Ladder ladder, LadderGrid previousGrid, LadderGridPane previousGridPane,
            LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        mutator_.blockChangeVerticalVerticalOr(ladder, previousGrid, previousGridPane, grid, gridPane, isVertical);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param isVertical
     */
    public void blockChangeVertical(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        mutator_.blockChangeVertical(ladder, grid, gridPane, isVertical);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param isVertical
     */
    public void blockChangeVerticalOr(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        mutator_.blockChangeVerticalOr(ladder, grid, gridPane, isVertical);
    }

    /**
     *
     * @param ladder
     * @param previousGrid
     * @param grid
     * @param gridPane
     * @param isConnect
     */
    public void blockChangeConnectLineLeft(Ladder ladder, LadderGrid previousGrid, LadderGrid grid,
            LadderGridPane gridPane, boolean isConnect) {
        mutator_.blockChangeConnectLineLeft(ladder, previousGrid, grid, gridPane, isConnect);
    }

    /**
     *
     * @param ladder
     * @param previousGrid
     * @param grid
     * @param previousGridPane
     * @param isConnect
     */
    public void blockChangeConnectLineRight(Ladder ladder, LadderGrid previousGrid, LadderGrid grid,
            LadderGridPane previousGridPane, boolean isConnect) {
        mutator_.blockChangeConnectLineRight(ladder, previousGrid, grid, previousGridPane, isConnect);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param block
     * @return
     */
    public boolean blockChangeBlock(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, LadderBlock block) {
        return mutator_.blockChangeBlock(ladder, grid, gridPane, block);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param address
     * @return
     */
    public boolean blockChangeAddress(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, String address) {
        return mutator_.blockChangeAddress(ladder, grid, gridPane, address);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param comment
     * @return
     */
    public boolean blockChangeComment(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, String comment) {
        return mutator_.blockChangeComment(ladder, grid, gridPane, comment);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param blockFunctions
     * @return
     */
    public boolean blockChangeFunction(Ladder ladder, LadderGrid grid, LadderGridPane gridPane,
            List<LadderJsonBlock.JsonBlockFunction> blockFunctions) {
        return mutator_.blockChangeFunction(ladder, grid, gridPane, blockFunctions);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param functionValue
     * @param index
     * @return
     */
    public boolean blockChangeFunctionValue(Ladder ladder, LadderGrid grid, LadderGridPane gridPane,
            String functionValue, int index) {
        return mutator_.blockChangeFunctionValue(ladder, grid, gridPane, functionValue, index);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param script
     * @return
     */
    public boolean blockChangeScript(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, String script) {
        return mutator_.blockChangeScript(ladder, grid, gridPane, script);
    }

    /**
     *
     * @param ladderJson
     * @param tabPane
     */
    public void backupLadders(LadderJson ladderJson, TabPane tabPane) {
        LadderSnapshotCodec.backupLadders(ladderJson, tabPane);
    }

    /**
     *
     * @param pane
     * @return
     */
    public LadderJsonLadder backupLadder(LadderPane pane) {
        return LadderSnapshotCodec.backupLadder(pane);
    }

    /**
     *
     * @param jsonLadder
     * @param pane
     */
    public void backupBlocks(LadderJsonLadder jsonLadder, LadderPane pane) {
        LadderSnapshotCodec.backupBlocks(jsonLadder, pane);
    }

    /**
     *
     * @param jsonLadder
     * @param pane
     * @param rowIndex
     */
    public void backupBlocksRow(LadderJsonLadder jsonLadder, LadderPane pane, int rowIndex) {
        LadderSnapshotCodec.backupBlocksRow(jsonLadder, pane, rowIndex);
    }

    public void backupBlocksColumn(LadderJsonLadder jsonLadder, LadderPane pane, int columnIndex) {
        LadderSnapshotCodec.backupBlocksColumn(jsonLadder, pane, columnIndex);
    }

    /**
     *
     * @param grid
     * @return
     */
    public LadderJsonBlock backupBlock(LadderGrid grid) {
        return LadderSnapshotCodec.backupBlock(grid);
    }

    /**
     *
     * @param ladderJson
     * @param ioMap
     * @param commentMap
     */
    public void backupComments(LadderJson ladderJson, CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        LadderSnapshotCodec.backupComments(ladderJson, ioMap, commentMap);
    }

    /**
     *
     * @param ladderJson
     * @param isEditing
     * @return
     */
    public boolean restoreLadders(LadderJson ladderJson, boolean isEditing) {
        return LadderSnapshotCodec.restoreLadders(tx_, editor_, mutator_, ladders_, ladderJson, isEditing);
    }

    /**
     *
     * @param ladders
     * @param tabPane
     * @param treeTableView
     * @param ioMap
     * @param commentMap
     * @param scriptIoMap
     * @param ladderJson
     * @param isEditing
     * @return
     */
    public boolean restoreLadders(Ladders ladders, TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> scriptIoMap, LadderJson ladderJson,
            boolean isEditing) {
        return LadderSnapshotCodec.restoreLadders(tx_, editor_, mutator_, ladders, tabPane, treeTableView,
                ioMap, commentMap, scriptIoMap, ladderJson, isEditing);
    }

    /**
     *
     * @param ladders
     * @param tabPane
     * @param treeTableView
     * @param ioMap
     * @param jsonLadder
     * @param commentMap
     * @param scriptIoMap
     * @param isEditing
     * @return
     */
    public boolean restoreLadder(Ladders ladders, TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> scriptIoMap, LadderJsonLadder jsonLadder,
            boolean isEditing) {
        return LadderSnapshotCodec.restoreLadder(tx_, editor_, mutator_, ladders, tabPane, treeTableView,
                ioMap, commentMap, scriptIoMap, jsonLadder, isEditing);
    }

    /**
     *
     * @param jsonLadder
     * @param pane
     * @param isEditing
     * @return
     */
    public boolean restoreBlocks(LadderJsonLadder jsonLadder, LadderPane pane, boolean isEditing) {
        return LadderSnapshotCodec.restoreBlocks(tx_, mutator_, ladders_, jsonLadder, pane, isEditing);
    }

    /**
     *
     * @param jsonLadderOriginal
     * @param jsonLadderRevised
     * @param pane
     * @param isEditing
     * @param isVerticalCheck
     * @return
     */
    public boolean restoreBlocks(LadderJsonLadder jsonLadderOriginal, LadderJsonLadder jsonLadderRevised,
            LadderPane pane, boolean isEditing, boolean isVerticalCheck) {
        return LadderSnapshotCodec.restoreBlocks(tx_, mutator_, ladders_, jsonLadderOriginal, jsonLadderRevised,
                pane, isEditing, isVerticalCheck);
    }

    /**
     *
     * @param jsonBlock
     * @param pane
     * @param isEditing
     * @param isVerticalCheck
     * @return
     */
    public boolean restoreBlock(LadderJsonBlock jsonBlock, LadderPane pane, boolean isEditing,
            boolean isVerticalCheck) {
        return LadderSnapshotCodec.restoreBlock(tx_, mutator_, ladders_, jsonBlock, pane, isEditing, isVerticalCheck);
    }

    /**
     *
     * @param ladderJson
     * @return
     */
    public boolean restoreComments(LadderJson ladderJson) {
        return LadderSnapshotCodec.restoreComments(tx_, editor_, ladders_, ladderJson);
    }

    /**
     *
     * @param tabPane
     * @param treeTableView
     * @param ioMap
     * @param commentMap
     * @param ladderJson
     * @return
     */
    public boolean restoreComments(TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap, LadderJson ladderJson) {
        return LadderSnapshotCodec.restoreComments(tx_, editor_, ladders_, tabPane, treeTableView, ioMap,
                commentMap, ladderJson);
    }
}
