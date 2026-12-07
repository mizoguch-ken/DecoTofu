/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Arrays;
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
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;

/**
 *
 * @author mizoguch-ken
 */
public class LadderCommand {

    static final int MIN_GRID_COLUMNS = 4;
    static final int MAX_GRID_COLUMNS = 32;

    private final Stage stage_;
    private final List<Image> icons_;
    private final Ladders ladders_;

    private final LadderHistoryManager historyManager_;
    private int historyGeneration_;
    private LadderHistory history_;
    private final List<LadderGrid> copyGrids_;
    private final List<LadderGridPane> blockChangingGridPane_;
    private boolean isDisableHistory_, isBlockChanging_;

    private final Gson gson_ = new Gson();

    /**
     *
     * @param stage
     * @param icons
     * @param ladders
     */
    public LadderCommand(Stage stage, List<Image> icons, Ladders ladders) {
        stage_ = stage;
        icons_ = icons;
        ladders_ = ladders;
        historyManager_ = new LadderHistoryManager();
        historyGeneration_ = -1;
        history_ = null;
        copyGrids_ = new ArrayList<>();
        blockChangingGridPane_ = new ArrayList<>();
        isDisableHistory_ = false;
        isBlockChanging_ = false;
    }

    /**
     *
     */
    public void clearHistoryManager() {
        releaseBlockChange();
        historyManager_.clear();
    }

    /**
     *
     */
    private void releaseBlockChange() {
        blockChangingGridPane_.clear();
        history_ = null;
        isBlockChanging_ = false;
    }

    /**
     *
     * @return
     */
    public LadderHistoryManager getHistoryManager() {
        return historyManager_;
    }

    /**
     *
     * @param historyManager
     */
    public void setHistoryManager(LadderHistoryManager historyManager) {
        historyManager_.set(historyManager, historyGeneration_);
    }

    /**
     *
     * @return
     */
    public int getHistoryGeneration() {
        return historyGeneration_;
    }

    /**
     *
     * @param historyGeneration
     */
    public void setHistoryGeneration(int historyGeneration) {
        historyGeneration_ = historyGeneration;
        historyManager_.set(historyManager_, historyGeneration_);
    }

    /**
     *
     * @return true when at least one undoable change exists
     */
    public boolean canUndo() {
        return (historyGeneration_ != 0) && (historyManager_.getPasts() != null)
                && !historyManager_.getPasts().isEmpty();
    }

    /**
     *
     * @return true when at least one redoable change exists
     */
    public boolean canRedo() {
        return (historyGeneration_ != 0) && (historyManager_.getFutures() != null)
                && !historyManager_.getFutures().isEmpty();
    }

    /**
     *
     * @return true when the block copy buffer contains at least one grid entry
     */
    public boolean hasCopyBuffer() {
        return !copyGrids_.isEmpty();
    }

    /**
     *
     * @return
     */
    public boolean undo() {
        history_ = historyManager_.undo(historyGeneration_);

        if (history_ != null) {
            ScrollPane scrollPane;
            LadderPane pane;
            LadderGrid grid;
            int columnIndex, rowIndex;

            isDisableHistory_ = true;
            try {
                switch (history_.getCommand()) {
                    case CHANGE_ADDRESS:
                        changeAddress(history_.getRevised().getIdx(), history_.getRevised().getAddress(),
                                history_.getOriginal().getIdx(), history_.getOriginal().getAddress());
                        break;
                    case CHANGE_COMMENT:
                        changeComment(history_.getOriginal().getIdx(), history_.getOriginal().getAddress(),
                                history_.getOriginal().getComment());
                        break;
                    case LADDER_CREATE:
                        ladderRemove(history_.getRevised().getIdx() - 1);
                        break;
                    case LADDER_REMOVE:
                        pane = ladderCreate(history_.getOriginal().getIdx(), history_.getOriginal().getName(),
                                history_.getOriginal().getColumn(), history_.getOriginal().getRow(),
                                LadderDefaults.LADDER_DEFAULT_GRID_MIN_SIZE, LadderDefaults.LADDER_DEFAULT_GRID_MAX_SIZE,
                                LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_WIDTH,
                                LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_HIGHT);
                        restoreBlocks(history_.getOriginal(), pane, true);
                        if (history_.getOriginal().getBlueprintLayout() != null) {
                            pane.getLadder().getBlueprintLayout().fromJsonMap(history_.getOriginal().getBlueprintLayout());
                        }
                        if (history_.getComments() != null) {
                            for (Map.Entry<String, String> entry : history_.getComments().entrySet()) {
                                changeComment(history_.getOriginal().getIdx(), entry.getKey(), entry.getValue());
                            }
                        }
                        ladders_.getTabLadder().getSelectionModel().select(history_.getOriginal().getIdx() - 1);
                        break;
                    case LADDER_REMOVE_ROW:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getOriginal().getIdx() - 1);
                        scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getOriginal().getIdx() - 1).getContent();
                        pane = (LadderPane) scrollPane.getContent();
                        columnIndex = history_.getOriginal().getColumnIndex();
                        rowIndex = history_.getOriginal().getRowIndex();
                        if (ladderInsertRow(pane, pane.getLadder().findGrid(columnIndex, rowIndex))) {
                            grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                            restoreBlocks(history_.getOriginal(), history_.getRevised(), pane, true, true);
                            if (grid.getUpLadderGrid() != null) {
                                blockChangeSelect(scrollPane, pane, grid.getUpLadderGrid(), false);
                            } else if (grid.getDownLadderGrid() != null) {
                                blockChangeSelect(scrollPane, pane, grid.getDownLadderGrid(), false);
                            } else {
                                blockChangeSelect(scrollPane, pane, null, false);
                            }
                        }
                        break;
                    case LADDER_INSERT_ROW:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getRevised().getIdx() - 1);
                        scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getRevised().getIdx() - 1).getContent();
                        pane = (LadderPane) scrollPane.getContent();
                        columnIndex = history_.getRevised().getColumnIndex();
                        rowIndex = history_.getRevised().getRowIndex();
                        grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                        if (ladderRemoveRow(pane, grid)) {
                            if (grid.getDownLadderGrid() != null) {
                                blockChangeSelect(scrollPane, pane, grid.getDownLadderGrid(), false);
                            } else if (grid.getUpLadderGrid() != null) {
                                blockChangeSelect(scrollPane, pane, grid.getUpLadderGrid(), false);
                            } else {
                                blockChangeSelect(scrollPane, pane, null, false);
                            }
                        }
                        break;
                    case LADDER_REMOVE_COLUMN:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getOriginal().getIdx() - 1);
                        scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getOriginal().getIdx() - 1).getContent();
                        pane = (LadderPane) scrollPane.getContent();
                        columnIndex = history_.getOriginal().getColumnIndex();
                        rowIndex = history_.getOriginal().getRowIndex();
                        if (insertColumn(pane, columnIndex, false)) {
                            restoreBlocks(history_.getOriginal(), history_.getRevised(), pane, true, true);
                            grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                            blockChangeSelect(scrollPane, pane, grid, false);
                        }
                        break;
                    case LADDER_INSERT_COLUMN:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getRevised().getIdx() - 1);
                        scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getRevised().getIdx() - 1).getContent();
                        pane = (LadderPane) scrollPane.getContent();
                        columnIndex = history_.getRevised().getColumnIndex();
                        rowIndex = history_.getRevised().getRowIndex();
                        grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                        if (ladderRemoveColumn(pane, grid)) {
                            LadderGrid nextGrid = pane.getLadder().findGrid(columnIndex, rowIndex);
                            if (nextGrid == null) {
                                nextGrid = pane.getLadder().findGrid(Math.max(1, columnIndex - 1), rowIndex);
                            }
                            blockChangeSelect(scrollPane, pane, nextGrid, false);
                        }
                        break;
                    case LADDER_MOVE_LEFT:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getRevised().getIdx() - 1);
                        ladderMoveRight(((LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getRevised().getIdx() - 1).getContent()).getContent()).getLadder());
                        break;
                    case LADDER_MOVE_RIGHT:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getRevised().getIdx() - 1);
                        ladderMoveLeft(((LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getRevised().getIdx() - 1).getContent()).getContent()).getLadder());
                        break;
                    case LADDER_CHANGE_NAME:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getRevised().getIdx() - 1);
                        ladderChangeName(
                                (LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs()
                                        .get(history_.getRevised().getIdx() - 1).getContent()).getContent(),
                                history_.getOriginal().getName());
                        break;
                    case BLOCK_CHANGE:
                        if (history_.getOriginal() != null) {
                            ladders_.getTabLadder().getSelectionModel().select(history_.getOriginal().getIdx() - 1);
                            scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                    .get(history_.getOriginal().getIdx() - 1).getContent();
                            pane = (LadderPane) scrollPane.getContent();
                            columnIndex = history_.getOriginal().getColumnIndex();
                            rowIndex = history_.getOriginal().getRowIndex();
                            grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                        } else {
                            ladders_.getTabLadder().getSelectionModel().select(history_.getRevised().getIdx() - 1);
                            scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                    .get(history_.getRevised().getIdx() - 1).getContent();
                            pane = (LadderPane) scrollPane.getContent();
                            columnIndex = history_.getRevised().getColumnIndex();
                            rowIndex = history_.getRevised().getRowIndex();
                            grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                        }
                        restoreBlocks(history_.getOriginal(), history_.getRevised(), pane, true, true);
                        blockChangeSelect(scrollPane, pane, grid, false);
                        break;
                }
                return true;
            } catch (Exception ex) {
                Console.writeStackTrace(LadderCommand.class.getName(), ex);
            } finally {
                isDisableHistory_ = false;
            }
        }
        return false;
    }

    /**
     *
     * @return
     */
    public boolean redo() {
        history_ = historyManager_.redo(historyGeneration_);

        if (history_ != null) {
            ScrollPane scrollPane;
            LadderPane pane;
            LadderGrid grid;
            int columnIndex, rowIndex;

            isDisableHistory_ = true;
            try {
                switch (history_.getCommand()) {
                    case CHANGE_ADDRESS:
                        changeAddress(history_.getOriginal().getIdx(), history_.getOriginal().getAddress(),
                                history_.getRevised().getIdx(), history_.getRevised().getAddress());
                        break;
                    case CHANGE_COMMENT:
                        changeComment(history_.getRevised().getIdx(), history_.getRevised().getAddress(),
                                history_.getRevised().getComment());
                        break;
                    case LADDER_CREATE:
                        pane = ladderCreate(history_.getRevised().getIdx(), history_.getRevised().getName(),
                                history_.getRevised().getColumn(), history_.getRevised().getRow(),
                                LadderDefaults.LADDER_DEFAULT_GRID_MIN_SIZE, LadderDefaults.LADDER_DEFAULT_GRID_MAX_SIZE,
                                LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_WIDTH,
                                LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_HIGHT);
                        restoreBlocks(history_.getRevised(), pane, true);
                        if (history_.getRevised().getBlueprintLayout() != null) {
                            pane.getLadder().getBlueprintLayout().fromJsonMap(history_.getRevised().getBlueprintLayout());
                        }
                        if (history_.getComments() != null) {
                            for (Map.Entry<String, String> entry : history_.getComments().entrySet()) {
                                changeComment(history_.getRevised().getIdx(), entry.getKey(), entry.getValue());
                            }
                        }
                        ladders_.getTabLadder().getSelectionModel().select(history_.getRevised().getIdx() - 1);
                        break;
                    case LADDER_REMOVE:
                        ladderRemove(history_.getOriginal().getIdx() - 1);
                        break;
                    case LADDER_REMOVE_ROW:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getOriginal().getIdx() - 1);
                        scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getOriginal().getIdx() - 1).getContent();
                        pane = (LadderPane) scrollPane.getContent();
                        columnIndex = history_.getOriginal().getColumnIndex();
                        rowIndex = history_.getOriginal().getRowIndex();
                        grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                        if (ladderRemoveRow(pane, grid)) {
                            if (grid.getDownLadderGrid() != null) {
                                blockChangeSelect(scrollPane, pane, grid.getDownLadderGrid(), false);
                            } else if (grid.getUpLadderGrid() != null) {
                                blockChangeSelect(scrollPane, pane, grid.getUpLadderGrid(), false);
                            } else {
                                blockChangeSelect(scrollPane, pane, null, false);
                            }
                        }
                        break;
                    case LADDER_INSERT_ROW:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getRevised().getIdx() - 1);
                        scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getRevised().getIdx() - 1).getContent();
                        pane = (LadderPane) scrollPane.getContent();
                        columnIndex = history_.getRevised().getColumnIndex();
                        rowIndex = history_.getRevised().getRowIndex();
                        if (ladderInsertRow(pane, pane.getLadder().findGrid(columnIndex, rowIndex))) {
                            grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                            restoreBlocks(history_.getRevised(), history_.getOriginal(), pane, true, true);
                            if (grid.getUpLadderGrid() != null) {
                                blockChangeSelect(scrollPane, pane, grid.getUpLadderGrid(), false);
                            } else if (grid.getDownLadderGrid() != null) {
                                blockChangeSelect(scrollPane, pane, grid.getDownLadderGrid(), false);
                            } else {
                                blockChangeSelect(scrollPane, pane, null, false);
                            }
                        }
                        break;
                    case LADDER_REMOVE_COLUMN:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getOriginal().getIdx() - 1);
                        scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getOriginal().getIdx() - 1).getContent();
                        pane = (LadderPane) scrollPane.getContent();
                        columnIndex = history_.getOriginal().getColumnIndex();
                        rowIndex = history_.getOriginal().getRowIndex();
                        grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                        if (ladderRemoveColumn(pane, grid)) {
                            LadderGrid nextGrid = pane.getLadder().findGrid(columnIndex, rowIndex);
                            if (nextGrid == null) {
                                nextGrid = pane.getLadder().findGrid(Math.max(1, columnIndex - 1), rowIndex);
                            }
                            blockChangeSelect(scrollPane, pane, nextGrid, false);
                        }
                        break;
                    case LADDER_INSERT_COLUMN:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getRevised().getIdx() - 1);
                        scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getRevised().getIdx() - 1).getContent();
                        pane = (LadderPane) scrollPane.getContent();
                        columnIndex = history_.getRevised().getColumnIndex();
                        rowIndex = history_.getRevised().getRowIndex();
                        if (insertColumn(pane, columnIndex, true)) {
                            grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                            blockChangeSelect(scrollPane, pane, grid, false);
                        }
                        break;
                    case LADDER_MOVE_LEFT:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getOriginal().getIdx() - 1);
                        ladderMoveLeft(((LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getOriginal().getIdx() - 1).getContent()).getContent()).getLadder());
                        break;
                    case LADDER_MOVE_RIGHT:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getOriginal().getIdx() - 1);
                        ladderMoveRight(((LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs()
                                .get(history_.getOriginal().getIdx() - 1).getContent()).getContent()).getLadder());
                        break;
                    case LADDER_CHANGE_NAME:
                        ladders_.getTabLadder().getSelectionModel().select(history_.getOriginal().getIdx() - 1);
                        ladderChangeName(
                                (LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs()
                                        .get(history_.getOriginal().getIdx() - 1).getContent()).getContent(),
                                history_.getRevised().getName());
                        break;
                    case BLOCK_CHANGE:
                        if (history_.getRevised() != null) {
                            ladders_.getTabLadder().getSelectionModel().select(history_.getRevised().getIdx() - 1);
                            scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                    .get(history_.getRevised().getIdx() - 1).getContent();
                            pane = (LadderPane) scrollPane.getContent();
                            columnIndex = history_.getRevised().getColumnIndex();
                            rowIndex = history_.getRevised().getRowIndex();
                            grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                        } else {
                            ladders_.getTabLadder().getSelectionModel().select(history_.getOriginal().getIdx() - 1);
                            scrollPane = (ScrollPane) ladders_.getTabLadder().getTabs()
                                    .get(history_.getOriginal().getIdx() - 1).getContent();
                            pane = (LadderPane) scrollPane.getContent();
                            columnIndex = history_.getOriginal().getColumnIndex();
                            rowIndex = history_.getOriginal().getRowIndex();
                            grid = pane.getLadder().findGrid(columnIndex, rowIndex);
                        }
                        restoreBlocks(history_.getRevised(), history_.getOriginal(), pane, true, true);
                        blockChangeSelect(scrollPane, pane, grid, false);
                        break;
                }
                return true;
            } catch (Exception ex) {
                Console.writeStackTrace(LadderCommand.class.getName(), ex);
            } finally {
                isDisableHistory_ = false;
            }
        }
        return false;
    }

    /**
     *
     * @return
     */
    public boolean isDisableHistory() {
        return isDisableHistory_;
    }

    /**
     *
     * @param isDisableHistory
     */
    public void setDisableHistory(boolean isDisableHistory) {
        isDisableHistory_ = isDisableHistory;
    }

    /**
     *
     * @param oldIdx
     * @param oldAddress
     * @param newIdx
     * @param newAddress
     */
    public void changeAddress(int oldIdx, String oldAddress, int newIdx, String newAddress) {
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

            if (!isDisableHistory_ && !isBlockChanging_) {
                history_ = new LadderHistory(LadderCommandType.CHANGE_ADDRESS);
                history_.setOriginal(new LadderJsonLadder(oldIdx, oldAddress, null));
                history_.setRevised(new LadderJsonLadder(newIdx, newAddress, null));
                pushHistory();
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

    /**
     *
     * @param idx
     * @param address
     * @param comment
     * @return
     */
    public boolean changeComment(int idx, String address, String comment) {
        return changeComment(ladders_.getTabLadder(), ladders_.getTreeTableIo(), ladders_.getIoMap(),
                ladders_.getCommentMap(), idx, address, comment);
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

        if (!isDisableHistory_ && !isBlockChanging_) {
            history_ = new LadderHistory(LadderCommandType.CHANGE_COMMENT);
            history_.setOriginal(new LadderJsonLadder(idx, address, oldComment));
            history_.setRevised(new LadderJsonLadder(idx, address, comment));
            pushHistory();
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
        return ladderCreate(ladders_, ladders_.getTabLadder(), ladders_.getTreeTableIo(), ladders_.getIoMap(),
                ladders_.getCommentMap(), ladders_.getScriptIoMap(), idx, name, gridColumn, gridRow, gridMinSize,
                gridMaxSize, gridContentsWidth, gridContentsHight);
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
        if (!isDisableHistory_ && !isBlockChanging_) {
            history_ = new LadderHistory(LadderCommandType.LADDER_CREATE);
            history_.setRevised(new LadderJsonLadder(idx, name, gridColumn, gridRow));
            historyManager_.push(history_, historyGeneration_);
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

    public LadderPane ladderDuplicate(LadderPane sourcePane, int idx, String name, double gridMinSize,
            double gridMaxSize, double gridContentsWidth, double gridContentsHight) {
        if (sourcePane == null) {
            return null;
        }
        Ladder src = sourcePane.getLadder();
        LadderJsonLadder snapshot = new LadderJsonLadder(idx, name, src.getColumn(), src.getRow());
        backupBlocks(snapshot, sourcePane);
        if (!src.getBlueprintLayout().isEmpty()) {
            snapshot.setBlueprintLayout(src.getBlueprintLayout().toJsonMap());
        }

        Map<String, String> copiedComments = null;
        int srcIdx = src.getIdx();
        if ((srcIdx > 0) && (srcIdx < ladders_.getCommentMap().size())
                && !ladders_.getCommentMap().get(srcIdx).isEmpty()) {
            copiedComments = new HashMap<>(ladders_.getCommentMap().get(srcIdx));
        }

        if (!isDisableHistory_ && !isBlockChanging_) {
            history_ = new LadderHistory(LadderCommandType.LADDER_CREATE);
            history_.setRevised(snapshot);
            if (copiedComments != null) {
                history_.setComments(new HashMap<>(copiedComments));
            }
            pushHistory();
        }

        boolean prevDisable = isDisableHistory_;
        isDisableHistory_ = true;
        LadderPane pane;
        try {
            pane = ladderCreate(idx, name, src.getColumn(), src.getRow(),
                    gridMinSize, gridMaxSize, gridContentsWidth, gridContentsHight);
            restoreBlocks(snapshot, pane, true);
            pane.getLadder().getBlueprintLayout().copyFrom(src.getBlueprintLayout());
            if (copiedComments != null) {
                for (Map.Entry<String, String> entry : copiedComments.entrySet()) {
                    changeComment(idx, entry.getKey(), entry.getValue());
                }
            }
        } finally {
            isDisableHistory_ = prevDisable;
        }
        return pane;
    }

    /**
     *
     * @param tabIndex
     */
    public void ladderRemove(int tabIndex) {
        if (!isDisableHistory_ && !isBlockChanging_) {
            LadderPane pane = (LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs().get(tabIndex)
                    .getContent()).getContent();
            history_ = new LadderHistory(LadderCommandType.LADDER_REMOVE);
            history_.setOriginal(new LadderJsonLadder(pane.getLadder().getIdx(), pane.getLadder().getName(),
                    pane.getLadder().getColumn(), pane.getLadder().getRow()));
            backupBlocks(history_.getOriginal(), pane);
            if (!pane.getLadder().getBlueprintLayout().isEmpty()) {
                history_.getOriginal().setBlueprintLayout(pane.getLadder().getBlueprintLayout().toJsonMap());
            }
            int commentIdx = tabIndex + 1;
            if ((commentIdx < ladders_.getCommentMap().size())
                    && !ladders_.getCommentMap().get(commentIdx).isEmpty()) {
                history_.setComments(new HashMap<>(ladders_.getCommentMap().get(commentIdx)));
            }
            pushHistory();
        }

        ladders_.getTreeTableIo().getRoot().getChildren().remove(tabIndex + 1);
        ladders_.getIoStore().removeLadderRow(tabIndex + 1);

        int index, size;

        for (index = tabIndex + 1, size = ladders_.getTabLadder()
                .getTabs().size(); index < size; index++) {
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

    /**
     *
     * @param pane
     * @param grid
     * @return
     */
    public boolean ladderRemoveRow(LadderPane pane, LadderGrid grid) {
        Ladder ladder = pane.getLadder();

        if (ladder.getRow() > 2) {
            if (!isDisableHistory_ && !isBlockChanging_) {
                history_ = new LadderHistory(LadderCommandType.LADDER_REMOVE_ROW);
                history_.setOriginal(
                        new LadderJsonLadder(pane.getLadder().getIdx(), grid.getColumnIndex(), grid.getRowIndex()));
                backupBlocksRow(history_.getOriginal(), pane, grid.getRowIndex());
                pushHistory();
            }

            LadderGrid gridBuf, gridColumnBegin;
            LadderGridPane gridPaneBuf;
            int columnIndex, columnSize, rowIndex, rowSize;

            // delete line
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
                    if (gridBuf.isVertical()) {
                        if (gridBuf.getUpLadderGrid() != null) {
                            gridPaneBuf = pane.findGridPane(gridBuf.getUpLadderGrid());
                            gridBuf.getUpLadderGrid().setVerticalOr(false);
                            gridPaneBuf.changeStrokeVerticalOr();
                            gridPaneBuf.setEditing(true);
                        }
                    }
                }
                ladder.removeLadderGrid(gridBuf);
                pane.getChildren().remove(pane.findGridPane(gridBuf));
                gridBuf = gridBuf.getRightLadderGrid();
            }

            // move line
            for (rowIndex = gridColumnBegin.getRowIndex() + 1, rowSize = ladder
                    .getRow(); rowIndex < rowSize; rowIndex++) {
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

    /**
     *
     * @param pane
     * @param grid
     * @return
     */
    public boolean ladderInsertRow(LadderPane pane, LadderGrid grid) {
        Ladder ladder = pane.getLadder();
        LadderGrid gridNew, gridBuf, gridRight;
        LadderGridPane gridPaneNew;
        int columnIndex, columnSize, rowIndex;

        if (grid != null) {
            LadderGrid gridColumnBegin;
            LadderGridPane gridPaneBuf;
            int rowSize;

            if (!isDisableHistory_ && !isBlockChanging_) {
                history_ = new LadderHistory(LadderCommandType.LADDER_INSERT_ROW);
                history_.setRevised(
                        new LadderJsonLadder(pane.getLadder().getIdx(), grid.getColumnIndex(), grid.getRowIndex()));
                pushHistory();
            }

            // insert line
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

            for (rowIndex = gridColumnBegin.getRowIndex(), rowSize = grid
                    .getRowIndex(); rowIndex >= rowSize; rowIndex--) {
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
            if (!isDisableHistory_ && !isBlockChanging_) {
                history_ = new LadderHistory(LadderCommandType.LADDER_INSERT_ROW);
                history_.setRevised(new LadderJsonLadder(pane.getLadder().getIdx(), 0, ladder.getRow()));
                pushHistory();
            }

            // insert line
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

    public boolean ladderRemoveColumn(LadderPane pane, LadderGrid grid) {
        if ((pane == null) || (grid == null)) {
            return false;
        }
        Ladder ladder = pane.getLadder();
        int oldCols = ladder.getColumn();
        int oldRows = ladder.getRow();
        int targetCol = grid.getColumnIndex();
        if ((targetCol <= 0) || (targetCol >= oldCols) || (oldCols <= MIN_GRID_COLUMNS)) {
            return false;
        }

        if (!isDisableHistory_ && !isBlockChanging_) {
            history_ = new LadderHistory(LadderCommandType.LADDER_REMOVE_COLUMN);
            history_.setOriginal(new LadderJsonLadder(ladder.getIdx(), targetCol, grid.getRowIndex()));
            backupBlocksColumn(history_.getOriginal(), pane, targetCol);
            pushHistory();
        }

        LadderGridPane[][] existing = new LadderGridPane[oldCols][oldRows];
        for (Node node : pane.getChildren()) {
            LadderGridPane gp = (LadderGridPane) node;
            LadderGrid g = gp.getLadderGrid();
            int c = g.getColumnIndex();
            int r = g.getRowIndex();
            if ((c >= 0) && (c < oldCols) && (r >= 0) && (r < oldRows)) {
                existing[c][r] = gp;
            }
        }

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

    public boolean ladderInsertColumn(LadderPane pane, LadderGrid grid) {
        if (pane == null) {
            return false;
        }
        Ladder ladder = pane.getLadder();
        int oldCols = ladder.getColumn();
        int oldRows = ladder.getRow();
        if (oldCols >= MAX_GRID_COLUMNS) {
            return false;
        }
        int targetCol = ((grid != null) && (grid.getColumnIndex() >= 1) && (grid.getColumnIndex() < oldCols))
                ? grid.getColumnIndex()
                : oldCols;
        int histRow = ((grid != null) && (grid.getRowIndex() > 0)) ? grid.getRowIndex() : ((oldRows > 1) ? 1 : 0);

        if (!isDisableHistory_ && !isBlockChanging_) {
            history_ = new LadderHistory(LadderCommandType.LADDER_INSERT_COLUMN);
            history_.setRevised(new LadderJsonLadder(ladder.getIdx(), targetCol, histRow));
            pushHistory();
        }
        return insertColumn(pane, targetCol, true);
    }

    private boolean insertColumn(LadderPane pane, int targetCol, boolean autoBridge) {
        Ladder ladder = pane.getLadder();
        int oldCols = ladder.getColumn();
        int oldRows = ladder.getRow();
        if ((targetCol < 1) || (targetCol > oldCols) || (oldCols >= MAX_GRID_COLUMNS)) {
            return false;
        }

        LadderGridPane[][] existing = new LadderGridPane[oldCols][oldRows];
        for (Node node : pane.getChildren()) {
            LadderGridPane gp = (LadderGridPane) node;
            LadderGrid g = gp.getLadderGrid();
            int c = g.getColumnIndex();
            int r = g.getRowIndex();
            if ((c >= 0) && (c < oldCols) && (r >= 0) && (r < oldRows)) {
                existing[c][r] = gp;
            }
        }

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

    /**
     *
     * @param ladder
     */
    public void ladderMoveLeft(Ladder ladder) {
        int idx = ladder.getIdx();

        if (idx > 1) {
            if (!isDisableHistory_ && !isBlockChanging_) {
                history_ = new LadderHistory(LadderCommandType.LADDER_MOVE_LEFT);
                history_.setOriginal(new LadderJsonLadder(ladder.getIdx()));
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
            ladders_.getTabLadder().getTabs().sort((o1, o2) -> {
                return ((LadderPane) ((ScrollPane) o1.getContent()).getContent()).getLadder().getIdx()
                        - ((LadderPane) ((ScrollPane) o2.getContent()).getContent()).getLadder().getIdx();
            });

            if (!isDisableHistory_ && !isBlockChanging_) {
                history_.setRevised(new LadderJsonLadder(ladder.getIdx()));
                pushHistory();
            }
        }
    }

    /**
     *
     * @param ladder
     */
    public void ladderMoveRight(Ladder ladder) {
        int idx = ladder.getIdx();

        if (idx < ladders_.getTabLadder().getTabs().size()) {
            if (!isDisableHistory_ && !isBlockChanging_) {
                history_ = new LadderHistory(LadderCommandType.LADDER_MOVE_RIGHT);
                history_.setOriginal(new LadderJsonLadder(ladder.getIdx()));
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
            ladders_.getTabLadder().getTabs().sort((o1, o2) -> {
                return ((LadderPane) ((ScrollPane) o1.getContent()).getContent()).getLadder().getIdx()
                        - ((LadderPane) ((ScrollPane) o2.getContent()).getContent()).getLadder().getIdx();
            });

            if (!isDisableHistory_ && !isBlockChanging_) {
                history_.setRevised(new LadderJsonLadder(ladder.getIdx()));
                pushHistory();
            }
        }
    }

    /**
     *
     * @param pane
     * @param name
     */
    public void ladderChangeName(LadderPane pane, String name) {
        if (!pane.getLadder().getName().equals(name)) {
            if (!isDisableHistory_ && !isBlockChanging_) {
                history_ = new LadderHistory(LadderCommandType.LADDER_CHANGE_NAME);
                history_.setOriginal(new LadderJsonLadder(pane.getLadder().getIdx(), pane.getLadder().getName()));
            }

            pane.getLadder().setName(name);
            ObservableList<TreeItem<LadderTreeTableIo>> treeChildren = ladders_.getTreeTableIo().getRoot().getChildren();
            int idx = pane.getLadder().getIdx();
            if ((idx > LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX) && (idx < treeChildren.size())) {
                treeChildren.get(idx).getValue().setAddress(name.replace(" ", "_"));
            }

            if (!isDisableHistory_ && !isBlockChanging_) {
                history_.setRevised(new LadderJsonLadder(pane.getLadder().getIdx(), pane.getLadder().getName()));
                pushHistory();
            }
        }
        if (pane.isChanged()) {
            ladders_.getTabLadder().getTabs().get(pane.getLadder().getIdx() - 1).setText(name + " *");
        } else {
            ladders_.getTabLadder().getTabs().get(pane.getLadder().getIdx() - 1).setText(name);
        }
    }

    /**
     *
     * @param index
     */
    public void ladderChangeSelect(int index) {
        ladders_.getTabLadder().getSelectionModel().select(index);
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @return
     */
    public boolean blockClear(Ladder ladder, LadderGrid grid, LadderGridPane gridPane) {
        if (grid.getBlock() != LadderBlock.CONTENTS) {
            if (!isDisableHistory_ && !isBlockChanging_) {
                startBlockChange(jsonLadderAt(ladder, grid), grid);
            }

            grid.clear();
            gridPane.changeBlock();

            if (isBlockChanging_) {
                blockChangingGridPane_.add(gridPane);
            } else {
                gridPane.setEditing(true);
            }

            if (!isDisableHistory_ && !isBlockChanging_) {
                finishBlockChange(jsonLadderAt(ladder, grid), grid);
            }
            return true;
        }
        return false;
    }

    /**
     *
     * @param pane
     * @param grids
     * @return
     */
    public boolean blocksClear(LadderPane pane, List<LadderGrid> grids) {
        Ladder ladder;
        LadderGrid grid;
        LadderGridPane gridPane;
        int index, size;

        ladder = pane.getLadder();
        blockChangeStart();
        for (index = 0, size = grids.size(); index < size; index++) {
            grid = grids.get(index);
            if (grid.getBlock() != LadderBlock.CONTENTS) {
                blockChangeOriginal(ladder, grid);
            }
        }

        for (index = 0, size = grids.size(); index < size; index++) {
            grid = grids.get(index);
            if (grid.getBlock() != LadderBlock.CONTENTS) {
                gridPane = pane.findGridPane(grid);
                grid.clear();
                gridPane.changeBlock();
                blockChangingGridPane_.add(gridPane);

                if (grid.isVertical()) {
                    if (grids.contains(grid.getUpLadderGrid())) {
                        grid.setVertical(false);
                        grid.getUpLadderGrid().setVerticalOr(false);
                        gridPane.changeStrokeVertical();
                        pane.findGridPane(grid.getUpLadderGrid()).changeStrokeVerticalOr();
                    }
                }

                if (grid.isVerticalOr()) {
                    if (grids.contains(grid.getDownLadderGrid())) {
                        grid.setVerticalOr(false);
                        grid.getDownLadderGrid().setVertical(false);
                        gridPane.changeStrokeVerticalOr();
                        pane.findGridPane(grid.getDownLadderGrid()).changeStrokeVertical();
                    }
                }
            }
        }
        for (index = 0, size = grids.size(); index < size; index++) {
            grid = grids.get(index);
            if (grid.getBlock() != LadderBlock.CONTENTS) {
                blockChangeRevised(ladder, grid);
            }
        }
        return blockChangeEnd(ladder.getColumn(), ladder.getRow());
    }

    /**
     *
     * @param grids
     */
    private static boolean hasCopyableGrid(List<LadderGrid> grids) {
        if ((grids == null) || grids.isEmpty()) {
            return false;
        }
        for (LadderGrid grid : grids) {
            if ((grid != null) && (grid.getBlock() != LadderBlock.CONTENTS)) {
                return true;
            }
        }
        return false;
    }

    private void markBlockEditing(LadderGridPane gridPane) {
        if (gridPane != null) {
            if (isBlockChanging_) {
                blockChangingGridPane_.add(gridPane);
            } else {
                gridPane.setEditing(true);
            }
        }
    }

    public void blocksCopy(List<LadderGrid> grids) {
        if (!hasCopyableGrid(grids)) {
            return;
        }
        LadderGrid grid;
        int index, size;

        copyGrids_.clear();
        for (index = 0, size = grids.size(); index < size; index++) {
            grid = grids.get(index);
            if ((grid != null) && (grid.getBlock() != LadderBlock.CONTENTS)) {
                copyGrids_.add(grid.copy());
            }
        }
    }

    /**
     *
     * @param pane
     * @param grids
     * @return
     */
    public boolean blocksCut(LadderPane pane, List<LadderGrid> grids) {
        if (!hasCopyableGrid(grids)) {
            return false;
        }
        Ladder ladder;
        LadderGrid grid;
        LadderGridPane gridPane;
        int index, size;

        copyGrids_.clear();
        ladder = pane.getLadder();
        blockChangeStart();
        for (index = 0, size = grids.size(); index < size; index++) {
            grid = grids.get(index);
            if ((grid != null) && (grid.getBlock() != LadderBlock.CONTENTS)) {
                blockChangeOriginal(ladder, grid);
                copyGrids_.add(grid.copy());
            }
        }

        for (index = 0, size = grids.size(); index < size; index++) {
            grid = grids.get(index);
            if ((grid != null) && (grid.getBlock() != LadderBlock.CONTENTS)) {
                gridPane = pane.findGridPane(grid);
                grid.clear();
                gridPane.changeBlock();
                markBlockEditing(gridPane);

                if (grid.isVertical()) {
                    if (grids.contains(grid.getUpLadderGrid())) {
                        grid.setVertical(false);
                        grid.getUpLadderGrid().setVerticalOr(false);
                        gridPane.changeStrokeVertical();
                        pane.findGridPane(grid.getUpLadderGrid()).changeStrokeVerticalOr();
                    }
                }

                if (grid.isVerticalOr()) {
                    if (grids.contains(grid.getDownLadderGrid())) {
                        grid.setVerticalOr(false);
                        grid.getDownLadderGrid().setVertical(false);
                        gridPane.changeStrokeVerticalOr();
                        pane.findGridPane(grid.getDownLadderGrid()).changeStrokeVertical();
                    }
                }
            }
        }
        for (index = 0, size = grids.size(); index < size; index++) {
            grid = grids.get(index);
            if ((grid != null) && (grid.getBlock() != LadderBlock.CONTENTS)) {
                blockChangeRevised(ladder, grid);
            }
        }
        return blockChangeEnd(ladder.getColumn(), ladder.getRow());
    }

    /**
     *
     * @param pane
     * @param grid
     * @return
     */
    public boolean blockPaste(LadderPane pane, LadderGrid grid) {
        if (!copyGrids_.isEmpty() && (grid != null) && (grid.getColumnIndex() > 0) && (grid.getRowIndex() > 0)) {
            Ladder ladder;
            LadderGrid copyGrid;
            LadderGridPane gridPane, gridPaneBuf;
            int columnIndex, rowIndex, minColumnIndex, minRowIndex, maxColumnIndex, maxRowIndex, index, size;
            boolean isOut = false;
            boolean isNonEmptyIn = false;

            minColumnIndex = Integer.MAX_VALUE;
            minRowIndex = Integer.MAX_VALUE;
            maxColumnIndex = 0;
            maxRowIndex = 0;
            for (index = 0, size = copyGrids_.size(); index < size; index++) {
                copyGrid = copyGrids_.get(index);

                if (copyGrid.getBlock() != LadderBlock.CONTENTS) {
                    columnIndex = copyGrid.getColumnIndex();
                    if (columnIndex < minColumnIndex) {
                        minColumnIndex = columnIndex;
                    }
                    if (columnIndex > maxColumnIndex) {
                        maxColumnIndex = columnIndex;
                    }

                    rowIndex = copyGrid.getRowIndex();
                    if (rowIndex < minRowIndex) {
                        minRowIndex = rowIndex;
                    }
                    if (rowIndex > maxRowIndex) {
                        maxRowIndex = rowIndex;
                    }

                    switch (copyGrid.getBlock()) {
                        case EMPTY:
                            break;
                        case OUT:
                        case OUT_NOT:
                        case OUT_RISING:
                        case OUT_RISING_NOT:
                        case OUT_FALLING:
                        case OUT_FALLING_NOT:
                        case SET:
                        case RESET:
                        case ALTERNATE:
                        case INCREMENT:
                        case DECREMENT:
                        case AND_BITS:
                        case OR_BITS:
                        case XOR_BITS:
                        case NOT_BITS:
                        case ABSOLUTE:
                        case ADDITION:
                        case SUBTRACTION:
                        case MULTIPLICATION:
                        case DIVISION:
                        case MODULO:
                        case MINIMUM:
                        case MAXIMUM:
                        case AVERAGE:
                        case SHIFT_LEFT_BITS:
                        case SHIFT_RIGHT_BITS:
                        case SIGMOID:
                        case RANDOM:
                        case TIMER:
                        case TIMER_NOT:
                        case TIMER_OFF:
                        case TIMER_RETENTIVE:
                        case COUNTER:
                        case COUNTER_NOT:
                        case MOVE:
                        case SCRIPT:
                            isOut = true;
                            break;
                        default:
                            isNonEmptyIn = true;
                            break;
                    }
                }
            }

            ladder = pane.getLadder();
            columnIndex = grid.getColumnIndex();
            rowIndex = grid.getRowIndex();
            int pasteMaxCol = columnIndex + (maxColumnIndex - minColumnIndex);
            int pasteMaxRow = rowIndex + (maxRowIndex - minRowIndex);
            if (pasteMaxRow > (ladder.getRow() - 1)) {
                return false;
            }
            if (isOut) {
                if (pasteMaxCol != (ladder.getColumn() - 1)) {
                    return false;
                }
            } else if (isNonEmptyIn) {
                if (pasteMaxCol > (ladder.getColumn() - 2)) {
                    return false;
                }
            } else {
                if (pasteMaxCol > (ladder.getColumn() - 1)) {
                    return false;
                }
            }

            blockChangeStart();
            for (index = 0, size = copyGrids_.size(); index < size; index++) {
                copyGrid = copyGrids_.get(index);

                if (copyGrid.getBlock() != LadderBlock.CONTENTS) {
                    grid = ladder.findGrid(columnIndex + copyGrid.getColumnIndex() - minColumnIndex,
                            rowIndex + copyGrid.getRowIndex() - minRowIndex);
                    switch (copyGrid.getBlock()) {
                        case EMPTY:
                            if ((grid.getColumnIndex() > 0) && (grid.getColumnIndex() < ladder.getColumn())) {
                                blockChangeOriginal(ladder, grid);
                            }
                            break;
                        case BLOCK_COMMENT:
                        case CONNECT_LINE:
                        case LOAD:
                        case LOAD_NOT:
                        case LOAD_RISING:
                        case LOAD_RISING_NOT:
                        case LOAD_FALLING:
                        case LOAD_FALLING_NOT:
                        case COMPARISON_EQUAL:
                        case COMPARISON_NOT_EQUAL:
                        case COMPARISON_LESS:
                        case COMPARISON_LESS_EQUAL:
                        case COMPARISON_GREATER:
                        case COMPARISON_GREATER_EQUAL:
                        case COMPARISON_AND_BITS:
                        case COMPARISON_OR_BITS:
                        case COMPARISON_XOR_BITS:
                            if ((grid.getColumnIndex() > 0) && (grid.getColumnIndex() < (ladder.getColumn() - 1))) {
                                blockChangeOriginal(ladder, grid);
                            }
                            break;
                        case OUT:
                        case OUT_NOT:
                        case OUT_RISING:
                        case OUT_RISING_NOT:
                        case OUT_FALLING:
                        case OUT_FALLING_NOT:
                        case SET:
                        case RESET:
                        case ALTERNATE:
                        case INCREMENT:
                        case DECREMENT:
                        case AND_BITS:
                        case OR_BITS:
                        case XOR_BITS:
                        case NOT_BITS:
                        case ABSOLUTE:
                        case ADDITION:
                        case SUBTRACTION:
                        case MULTIPLICATION:
                        case DIVISION:
                        case MODULO:
                        case MINIMUM:
                        case MAXIMUM:
                        case AVERAGE:
                        case SHIFT_LEFT_BITS:
                        case SHIFT_RIGHT_BITS:
                        case SIGMOID:
                        case RANDOM:
                        case TIMER:
                        case TIMER_NOT:
                        case TIMER_OFF:
                        case TIMER_RETENTIVE:
                        case COUNTER:
                        case COUNTER_NOT:
                        case MOVE:
                        case SCRIPT:
                            if (grid.getColumnIndex() == (ladder.getColumn() - 1)) {
                                blockChangeOriginal(ladder, grid);
                            }
                            break;
                        default:
                            break;
                    }
                }
            }

            for (index = 0, size = copyGrids_.size(); index < size; index++) {
                copyGrid = copyGrids_.get(index);

                if (copyGrid.getBlock() != LadderBlock.CONTENTS) {
                    grid = ladder.findGrid(columnIndex + copyGrid.getColumnIndex() - minColumnIndex,
                            rowIndex + copyGrid.getRowIndex() - minRowIndex);
                    gridPane = pane.findGridPane(grid);
                    switch (copyGrid.getBlock()) {
                        case EMPTY:
                            if ((grid.getColumnIndex() > 0) && (grid.getColumnIndex() < ladder.getColumn())) {
                                grid.clear();
                                if ((grid.getColumnIndex() > 1) && (grid.getRowIndex() > 1)) {
                                    if (grid.isVertical() != copyGrid.isVertical()) {
                                        grid.setVertical(copyGrid.isVertical());
                                        gridPane.changeStrokeVertical();
                                    }
                                    if (grid.getUpLadderGrid().isVerticalOr() != copyGrid.isVertical()) {
                                        grid.getUpLadderGrid().setVerticalOr(copyGrid.isVertical());
                                        gridPaneBuf = pane.findGridPane(grid.getUpLadderGrid());
                                        gridPaneBuf.changeStrokeVerticalOr();
                                        markBlockEditing(gridPaneBuf);
                                    }
                                }
                                gridPane.changeBlock();
                                gridPane.changeBlockIO();
                                gridPane.changeAddress();
                                gridPane.changeComment();
                                gridPane.changeBlockFunction();
                                gridPane.changeBlockScript();
                                markBlockEditing(gridPane);

                                blockChangeRevised(ladder, grid);
                            }
                            break;
                        case BLOCK_COMMENT:
                            if ((grid.getColumnIndex() > 0) && (grid.getColumnIndex() < ladder.getColumn())) {
                                grid.setBlock(copyGrid.getBlock());
                                grid.setBlockFunctions(copyGrid.getBlockFunctions());
                                if ((grid.getColumnIndex() > 1) && (grid.getRowIndex() > 1)) {
                                    if (grid.isVertical() != copyGrid.isVertical()) {
                                        grid.setVertical(copyGrid.isVertical());
                                        gridPane.changeStrokeVertical();
                                    }
                                    if (grid.getUpLadderGrid().isVerticalOr() != copyGrid.isVertical()) {
                                        grid.getUpLadderGrid().setVerticalOr(copyGrid.isVertical());
                                        gridPaneBuf = pane.findGridPane(grid.getUpLadderGrid());
                                        gridPaneBuf.changeStrokeVerticalOr();
                                        markBlockEditing(gridPaneBuf);
                                    }
                                }
                                grid.setAddress(copyGrid.getAddress());
                                gridPane.changeBlock();
                                grid.setComment(copyGrid.getComment());
                                gridPane.changeComment();
                                markBlockEditing(gridPane);

                                blockChangeRevised(ladder, grid);
                            }
                            break;
                        case CONNECT_LINE:
                        case LOAD:
                        case LOAD_NOT:
                        case LOAD_RISING:
                        case LOAD_RISING_NOT:
                        case LOAD_FALLING:
                        case LOAD_FALLING_NOT:
                        case COMPARISON_EQUAL:
                        case COMPARISON_NOT_EQUAL:
                        case COMPARISON_LESS:
                        case COMPARISON_LESS_EQUAL:
                        case COMPARISON_GREATER:
                        case COMPARISON_GREATER_EQUAL:
                        case COMPARISON_AND_BITS:
                        case COMPARISON_OR_BITS:
                        case COMPARISON_XOR_BITS:
                            if ((grid.getColumnIndex() > 0) && (grid.getColumnIndex() < (ladder.getColumn() - 1))) {
                                grid.setBlock(copyGrid.getBlock());
                                grid.setBlockFunctions(copyGrid.getBlockFunctions());
                                if ((grid.getColumnIndex() > 1) && (grid.getRowIndex() > 1)) {
                                    if (grid.isVertical() != copyGrid.isVertical()) {
                                        grid.setVertical(copyGrid.isVertical());
                                        gridPane.changeStrokeVertical();
                                    }
                                    if (grid.getUpLadderGrid().isVerticalOr() != copyGrid.isVertical()) {
                                        grid.getUpLadderGrid().setVerticalOr(copyGrid.isVertical());
                                        gridPaneBuf = pane.findGridPane(grid.getUpLadderGrid());
                                        gridPaneBuf.changeStrokeVerticalOr();
                                        markBlockEditing(gridPaneBuf);
                                    }
                                }
                                grid.setAddress(copyGrid.getAddress());
                                gridPane.changeBlock();

                                if (LadderGrid.LADDER_GRID_INITIAL_ADDRESS.equals(copyGrid.getAddress())) {
                                    grid.setComment(LadderGrid.LADDER_GRID_INITIAL_COMMENT);
                                } else {
                                    if (copyGrid.getAddress().startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
                                        if (ladders_.isComment(ladder.getIdx(), copyGrid.getAddress())) {
                                            grid.setComment(
                                                    ladders_.getComment(ladder.getIdx(), copyGrid.getAddress()));
                                        } else {
                                            changeComment(ladder.getIdx(), copyGrid.getAddress(),
                                                    copyGrid.getComment());
                                        }
                                    } else {
                                        if (ladders_.isComment(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX,
                                                copyGrid.getAddress())) {
                                            grid.setComment(ladders_.getComment(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX,
                                                    copyGrid.getAddress()));
                                        } else {
                                            changeComment(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, copyGrid.getAddress(),
                                                    copyGrid.getComment());
                                        }
                                    }
                                }
                                gridPane.changeComment();
                                markBlockEditing(gridPane);

                                blockChangeRevised(ladder, grid);
                            }
                            break;
                        case OUT:
                        case OUT_NOT:
                        case OUT_RISING:
                        case OUT_RISING_NOT:
                        case OUT_FALLING:
                        case OUT_FALLING_NOT:
                        case SET:
                        case RESET:
                        case ALTERNATE:
                        case INCREMENT:
                        case DECREMENT:
                        case AND_BITS:
                        case OR_BITS:
                        case XOR_BITS:
                        case NOT_BITS:
                        case ABSOLUTE:
                        case ADDITION:
                        case SUBTRACTION:
                        case MULTIPLICATION:
                        case DIVISION:
                        case MODULO:
                        case MINIMUM:
                        case MAXIMUM:
                        case AVERAGE:
                        case SHIFT_LEFT_BITS:
                        case SHIFT_RIGHT_BITS:
                        case SIGMOID:
                        case RANDOM:
                        case TIMER:
                        case TIMER_NOT:
                        case TIMER_OFF:
                        case TIMER_RETENTIVE:
                        case COUNTER:
                        case COUNTER_NOT:
                        case MOVE:
                        case SCRIPT:
                            if (grid.getColumnIndex() == (ladder.getColumn() - 1)) {
                                grid.setBlock(copyGrid.getBlock());
                                grid.setBlockValue(copyGrid.getBlockValue());
                                grid.setBlockFunctions(copyGrid.getBlockFunctions());
                                grid.setBlockScript(copyGrid.getBlockScript());
                                if ((grid.getColumnIndex() > 1) && (grid.getRowIndex() > 1)) {
                                    if (grid.isVertical() != copyGrid.isVertical()) {
                                        grid.setVertical(copyGrid.isVertical());
                                        gridPane.changeStrokeVertical();
                                    }
                                    if (grid.getUpLadderGrid().isVerticalOr() != copyGrid.isVertical()) {
                                        grid.getUpLadderGrid().setVerticalOr(copyGrid.isVertical());
                                        gridPaneBuf = pane.findGridPane(grid.getUpLadderGrid());
                                        gridPaneBuf.changeStrokeVerticalOr();
                                        markBlockEditing(gridPaneBuf);
                                    }
                                }
                                grid.setAddress(copyGrid.getAddress());
                                gridPane.changeBlock();

                                if (LadderGrid.LADDER_GRID_INITIAL_ADDRESS.equals(copyGrid.getAddress())) {
                                    grid.setComment(LadderGrid.LADDER_GRID_INITIAL_COMMENT);
                                } else {
                                    if (copyGrid.getAddress().startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
                                        if (ladders_.isComment(ladder.getIdx(), copyGrid.getAddress())) {
                                            grid.setComment(
                                                    ladders_.getComment(ladder.getIdx(), copyGrid.getAddress()));
                                        } else {
                                            changeComment(ladder.getIdx(), copyGrid.getAddress(),
                                                    copyGrid.getComment());
                                        }
                                    } else {
                                        if (ladders_.isComment(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX,
                                                copyGrid.getAddress())) {
                                            grid.setComment(ladders_.getComment(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX,
                                                    copyGrid.getAddress()));
                                        } else {
                                            changeComment(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, copyGrid.getAddress(),
                                                    copyGrid.getComment());
                                        }
                                    }
                                }
                                gridPane.changeComment();
                                markBlockEditing(gridPane);

                                blockChangeRevised(ladder, grid);
                            }
                            break;
                        default:
                            break;
                    }
                }
            }
            return blockChangeEnd(ladder.getColumn(), ladder.getRow());
        }
        return false;
    }

    /**
     *
     * @param scrollPane
     * @param pane
     * @param grid
     * @param isSelectRange
     */
    public void blockChangeSelect(ScrollPane scrollPane, LadderPane pane, LadderGrid grid, boolean isSelectRange) {
        if (pane != null) {
            LadderGrid previousGrid;
            LadderGridPane previousGridPane;

            if (grid != null) {
                LadderGridPane gridPane;

                if (pane.getPreviousGrids().isEmpty()) {
                    gridPane = pane.findGridPane(grid);

                    grid.setSelect(true);
                    gridPane.changeStrokeSelect();
                    if (grid.getBlock() != LadderBlock.CONTENTS) {
                        grid.setSelectRange(false);
                        gridPane.changeBackGroundSelect();
                    }

                    blockChangeView(scrollPane, gridPane);
                    pane.getPreviousGrids().add(grid);
                } else {
                    int index, size;

                    if (isSelectRange) {
                        for (index = 0, size = pane.getPreviousGrids().size(); index < size; index++) {
                            if (pane.getPreviousGrids().get(index).equals(grid)) {
                                pane.getPreviousGrids().remove(index);
                                break;
                            }
                        }

                        if (!grid.isSelect() && !grid.isSelectRange()) {
                            gridPane = pane.findGridPane(grid);
                            grid.setSelect(true);
                            gridPane.changeStrokeSelect();
                            if (grid.getBlock() != LadderBlock.CONTENTS) {
                                grid.setSelectRange(false);
                                gridPane.changeBackGroundSelect();
                            }
                        } else {
                            gridPane = pane.findGridPane(grid);
                            grid.setSelect(grid.isSelectRange());
                            gridPane.changeStrokeSelect();
                            if (grid.getBlock() != LadderBlock.CONTENTS) {
                                grid.setSelectRange(!grid.isSelectRange());
                                gridPane.changeBackGroundSelect();
                            }
                        }

                        if (!pane.getPreviousGrids().isEmpty()) {
                            previousGrid = pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1);
                            previousGridPane = pane.findGridPane(previousGrid);
                            previousGrid.setSelect(false);
                            previousGridPane.changeStrokeSelect();
                            if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                                previousGrid.setSelectRange(true);
                                previousGridPane.changeBackGroundSelect();
                            }
                        }

                        blockChangeView(scrollPane, gridPane);
                        pane.getPreviousGrids().add(grid);
                    } else {
                        size = pane.getPreviousGrids().size();
                        if (size == 1) {
                            if (!grid.equals(pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1))) {
                                gridPane = pane.findGridPane(grid);
                                grid.setSelect(true);
                                gridPane.changeStrokeSelect();
                                if (grid.getBlock() != LadderBlock.CONTENTS) {
                                    grid.setSelectRange(false);
                                    gridPane.changeBackGroundSelect();
                                }

                                previousGrid = pane.getPreviousGrids().get(0);
                                previousGridPane = pane.findGridPane(previousGrid);
                                if (previousGridPane != null) {
                                    previousGrid.setSelect(false);
                                    previousGridPane.changeStrokeSelect();
                                    if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                                        previousGrid.setSelectRange(false);
                                        previousGridPane.changeBackGroundSelect();
                                    }
                                }

                                blockChangeView(scrollPane, gridPane);
                                pane.getPreviousGrids().set(0, grid);
                            }
                        } else {
                            for (index = 0; index < size; index++) {
                                previousGrid = pane.getPreviousGrids().get(index);
                                if (!grid.equals(previousGrid)) {
                                    previousGridPane = pane.findGridPane(previousGrid);
                                    if (previousGridPane != null) {
                                        previousGrid.setSelect(false);
                                        previousGridPane.changeStrokeSelect();
                                        if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                                            previousGrid.setSelectRange(false);
                                            previousGridPane.changeBackGroundSelect();
                                        }
                                    }
                                }
                            }
                            pane.getPreviousGrids().clear();

                            gridPane = pane.findGridPane(grid);
                            grid.setSelect(true);
                            gridPane.changeStrokeSelect();
                            if (grid.getBlock() != LadderBlock.CONTENTS) {
                                grid.setSelectRange(false);
                                gridPane.changeBackGroundSelect();
                            }

                            blockChangeView(scrollPane, gridPane);
                            pane.getPreviousGrids().add(grid);
                        }
                    }
                }
            } else {
                if (!pane.getPreviousGrids().isEmpty()) {
                    int index, size;

                    for (index = 0, size = pane.getPreviousGrids().size(); index < size; index++) {
                        previousGrid = pane.getPreviousGrids().get(index);
                        previousGrid.setSelect(false);
                        previousGrid.setSelectRange(false);
                        previousGridPane = pane.findGridPane(previousGrid);
                        if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                            previousGridPane.changeBackGroundSelect();
                            previousGridPane.changeStrokeSelect();
                        }
                    }
                    pane.getPreviousGrids().clear();
                }
            }
        }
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
        if ((pane != null) && (grid != null)) {
            LadderGrid gridBuf, previousGrid;
            LadderGridPane gridPane, previousGridPane;
            int index, size;

            gridBuf = grid;
            if (!pane.getPreviousGrids().isEmpty()) {
                if (isSelectRange) {
                    previousGrid = pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1);

                    if (!gridBuf.equals(previousGrid)) {
                        previousGridPane = pane.findGridPane(previousGrid);
                        previousGrid.setSelect(false);
                        previousGridPane.changeStrokeSelect();
                        if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                            previousGrid.setSelectRange(true);
                            previousGridPane.changeBackGroundSelect();
                        }
                    }
                } else {
                    for (index = 0, size = pane.getPreviousGrids().size(); index < size; index++) {
                        previousGrid = pane.getPreviousGrids().get(index);
                        previousGrid.setSelect(false);
                        previousGrid.setSelectRange(false);
                        previousGridPane = pane.findGridPane(previousGrid);
                        if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                            previousGridPane.changeBackGroundSelect();
                            previousGridPane.changeStrokeSelect();
                        }
                    }
                    pane.getPreviousGrids().clear();
                }
            }

            for (index = 0, size = pane.getPreviousGrids().size(); index < size; index++) {
                if (pane.getPreviousGrids().get(index).equals(gridBuf)) {
                    pane.getPreviousGrids().remove(index);
                    break;
                }
            }

            grid = pane.getLadder().findGrid(0, rowIndex);
            for (index = 1, size = pane.getLadder().getColumn(); index < size; index++) {
                grid = grid.getRightLadderGrid();
                gridPane = pane.findGridPane(grid);
                if ((!grid.equals(gridBuf)) && (!grid.isSelectRange())) {
                    grid.setSelect(false);
                    gridPane.changeStrokeSelect();
                    if (grid.getBlock() != LadderBlock.CONTENTS) {
                        grid.setSelectRange(true);
                        gridPane.changeBackGroundSelect();
                    }

                    if (!grid.isSelect()) {
                        pane.getPreviousGrids().add(grid);
                    }
                }
            }

            gridPane = pane.findGridPane(gridBuf);
            gridBuf.setSelect(true);
            gridPane.changeStrokeSelect();
            if (gridBuf.getBlock() != LadderBlock.CONTENTS) {
                gridBuf.setSelectRange(false);
                gridPane.changeBackGroundSelect();
            }
            blockChangeView(scrollPane, gridPane);
            pane.getPreviousGrids().add(gridBuf);
        }
    }

    private void blockChangeView(ScrollPane scrollPane, LadderGridPane gridPane) {
        if (scrollPane != null) {
            double viewMinX, viewMinY, viewMaxX, viewMaxY;
            double gridMinX, gridMinY, gridMaxX, gridMaxY;
            double hMin, hSub, contWidth, contHeight;
            double vMin, vSub, viewWidth, viewHeight;

            viewMinX = -scrollPane.getViewportBounds().getMinX();
            viewMinY = -scrollPane.getViewportBounds().getMinY();
            viewMaxX = scrollPane.getViewportBounds().getWidth() + viewMinX;
            viewMaxY = scrollPane.getViewportBounds().getHeight() + viewMinY;

            gridMinX = gridPane.getBoundsInParent().getMinX();
            gridMinY = gridPane.getBoundsInParent().getMinY();
            gridMaxX = gridPane.getBoundsInParent().getMaxX();
            gridMaxY = gridPane.getBoundsInParent().getMaxY();

            if (gridMinX < viewMinX) {
                hMin = scrollPane.getHmin();
                hSub = scrollPane.getHmax() - hMin;
                contWidth = scrollPane.getContent().getLayoutBounds().getWidth();
                viewWidth = scrollPane.getViewportBounds().getWidth();
                if (contWidth > viewWidth) {
                    scrollPane.setHvalue(((gridMinX / (contWidth - viewWidth)) * hSub) + hMin);
                }
            } else if (gridMaxX > viewMaxX) {
                hMin = scrollPane.getHmin();
                hSub = scrollPane.getHmax() - hMin;
                contWidth = scrollPane.getContent().getLayoutBounds().getWidth();
                viewWidth = scrollPane.getViewportBounds().getWidth();
                if (contWidth > viewWidth) {
                    scrollPane.setHvalue((((gridMaxX - viewWidth) / (contWidth - viewWidth)) * hSub) + hMin);
                }
            }

            if (gridMinY < viewMinY) {
                vMin = scrollPane.getVmin();
                vSub = scrollPane.getVmax() - vMin;
                contHeight = scrollPane.getContent().getLayoutBounds().getHeight();
                viewHeight = scrollPane.getViewportBounds().getHeight();
                if (contHeight > viewHeight) {
                    scrollPane.setVvalue(((gridMinY / (contHeight - viewHeight)) * vSub) + vMin);
                }
            } else if (gridMaxY > viewMaxY) {
                vMin = scrollPane.getVmin();
                vSub = scrollPane.getVmax() - vMin;
                contHeight = scrollPane.getContent().getLayoutBounds().getHeight();
                viewHeight = scrollPane.getViewportBounds().getHeight();
                if (contHeight > viewHeight) {
                    scrollPane.setVvalue((((gridMaxY - viewHeight) / (contHeight - viewHeight)) * vSub) + vMin);
                }
            }
        }
    }

    /**
     *
     * @return
     */
    public boolean blockChangeStart() {
        if (!isDisableHistory_) {
            if (isBlockChanging_) {
                // a previous block change is still opened : it can only come from an exception or
                // an early exit because a block change is never nested. It is released here to
                // avoid to poison all the next history checks with isBlockChanging_.
                releaseBlockChange();
            }
            blockChangingGridPane_.clear();
            isBlockChanging_ = true;
            history_ = new LadderHistory(LadderCommandType.BLOCK_CHANGE);
            return true;
        }
        return false;
    }

    /**
     *
     * @param ladder
     * @param grid
     * @return
     */
    public boolean blockChangeOriginal(Ladder ladder, LadderGrid grid) {
        if (!isDisableHistory_ && isBlockChanging_) {
            if (history_.getOriginal() == null) {
                history_.setOriginal(new LadderJsonLadder(ladder.getIdx(), grid.getColumnIndex(), grid.getRowIndex()));
            }
            history_.getOriginal().addBlock(backupBlock(grid));
            return true;
        }
        return false;
    }

    /**
     *
     * @param ladder
     * @param grid
     * @return
     */
    public boolean blockChangeRevised(Ladder ladder, LadderGrid grid) {
        if (!isDisableHistory_ && isBlockChanging_) {
            if (history_.getRevised() == null) {
                history_.setRevised(new LadderJsonLadder(ladder.getIdx(), grid.getColumnIndex(), grid.getRowIndex()));
            }
            history_.getRevised().addBlock(backupBlock(grid));
            return true;
        }
        return false;
    }

    /**
     *
     * @param column
     * @param row
     * @return
     */
    public boolean blockChangeEnd(int column, int row) {
        if (!isDisableHistory_ && isBlockChanging_) {
            isBlockChanging_ = false;

            if (history_.getOriginal() != null) {
                if (history_.getOriginal().getBlocks() != null) {
                    if (!history_.getOriginal().getBlocks().isEmpty()) {
                        history_.getOriginal().sortBlocks(column, row);
                    } else {
                        history_.setOriginal(null);
                    }
                } else {
                    history_.setOriginal(null);
                }
            }

            if (history_.getRevised() != null) {
                if (history_.getRevised().getBlocks() != null) {
                    if (!history_.getRevised().getBlocks().isEmpty()) {
                        history_.getRevised().sortBlocks(column, row);
                    } else {
                        history_.setRevised(null);
                    }
                } else {
                    history_.setRevised(null);
                }
            }

            boolean changed = checkDelta();

            if (changed) {
                historyManager_.push(history_, historyGeneration_);
                for (int index = 0, size = blockChangingGridPane_.size(); index < size; index++) {
                    blockChangingGridPane_.get(index).setEditing(true);
                }
            }

            // release the block change : never keep an history which is not pushed
            releaseBlockChange();
            return changed;
        }
        return false;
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
        if (!isDisableHistory_ && !isBlockChanging_) {
            startBlockChange(jsonLadderAt(ladder, previousGrid), grid, previousGrid);
        }

        grid.setVerticalOr(isVertical);
        gridPane.changeStrokeVerticalOr();
        previousGrid.setVertical(isVertical);
        previousGridPane.changeStrokeVertical();

        if (isBlockChanging_) {
            blockChangingGridPane_.add(gridPane);
            blockChangingGridPane_.add(previousGridPane);
        } else {
            gridPane.setEditing(true);
            previousGridPane.setEditing(true);
        }

        if (!isDisableHistory_ && !isBlockChanging_) {
            finishBlockChange(jsonLadderAt(ladder, grid), grid, previousGrid);
        }
    }

    /**
     *
     * @param ladder
     * @param previousGrid
     * @param grid
     * @param previousGridPane
     * @param gridPane
     * @param isVertical
     */
    public void blockChangeVerticalVerticalOr(Ladder ladder, LadderGrid previousGrid, LadderGridPane previousGridPane,
            LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        if (!isDisableHistory_ && !isBlockChanging_) {
            startBlockChange(jsonLadderAt(ladder, previousGrid), grid, previousGrid);
        }

        grid.setVertical(isVertical);
        gridPane.changeStrokeVertical();
        previousGrid.setVerticalOr(isVertical);
        previousGridPane.changeStrokeVerticalOr();

        if (isBlockChanging_) {
            blockChangingGridPane_.add(gridPane);
            blockChangingGridPane_.add(previousGridPane);
        } else {
            gridPane.setEditing(true);
            previousGridPane.setEditing(true);
        }

        if (!isDisableHistory_ && !isBlockChanging_) {
            finishBlockChange(jsonLadderAt(ladder, grid), grid, previousGrid);
        }
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param isVertical
     */
    public void blockChangeVertical(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        if (!isDisableHistory_ && !isBlockChanging_) {
            startBlockChange(jsonLadderAt(ladder, grid), grid);
        }

        grid.setVertical(isVertical);
        gridPane.changeStrokeVertical();

        if (isBlockChanging_) {
            blockChangingGridPane_.add(gridPane);
        } else {
            gridPane.setEditing(true);
        }

        if (!isDisableHistory_ && !isBlockChanging_) {
            finishBlockChange(jsonLadderAt(ladder, grid), grid);
        }
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param isVertical
     */
    public void blockChangeVerticalOr(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        if (!isDisableHistory_ && !isBlockChanging_) {
            startBlockChange(jsonLadderAt(ladder, grid), grid);
        }

        grid.setVerticalOr(isVertical);
        gridPane.changeStrokeVerticalOr();

        if (isBlockChanging_) {
            blockChangingGridPane_.add(gridPane);
        } else {
            gridPane.setEditing(true);
        }

        if (!isDisableHistory_ && !isBlockChanging_) {
            finishBlockChange(jsonLadderAt(ladder, grid), grid);
        }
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
        if (!isDisableHistory_ && !isBlockChanging_) {
            startBlockChange(jsonLadderAt(ladder, previousGrid), grid, previousGrid);
        }

        grid.clear();
        if (isConnect) {
            grid.setBlock(LadderBlock.CONNECT_LINE);
        } else {
            grid.setBlock(LadderBlock.EMPTY);
        }
        gridPane.changeBlock();

        if (isBlockChanging_) {
            blockChangingGridPane_.add(gridPane);
        } else {
            gridPane.setEditing(true);
        }

        if (!isDisableHistory_ && !isBlockChanging_) {
            finishBlockChange(jsonLadderAt(ladder, grid), grid, previousGrid);
        }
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
        if ((previousGrid == null) || (grid == null) || (previousGridPane == null)) {
            return;
        }
        if (!isDisableHistory_ && !isBlockChanging_) {
            startBlockChange(jsonLadderAt(ladder, previousGrid), grid, previousGrid);
        }

        previousGrid.clear();
        if (isConnect) {
            previousGrid.setBlock(LadderBlock.CONNECT_LINE);
        } else {
            previousGrid.setBlock(LadderBlock.EMPTY);
        }
        previousGridPane.changeBlock();

        if (isBlockChanging_) {
            blockChangingGridPane_.add(previousGridPane);
        } else {
            previousGridPane.setEditing(true);
        }

        if (!isDisableHistory_ && !isBlockChanging_) {
            finishBlockChange(jsonLadderAt(ladder, grid), grid, previousGrid);
        }
    }

    /**
     *
     * @param ladder
     * @param grid
     * @param gridPane
     * @param block
     * @return
     */
    public boolean blockChangeBlock(Ladder ladder, LadderGrid grid, LadderGridPane gridPane,
            LadderBlock block) {
        if (!grid.getBlock().equals(block)) {
            if (!isDisableHistory_ && !isBlockChanging_) {
                startBlockChange(jsonLadderAt(ladder, grid), grid);
            }

            grid.setBlock(block);
            gridPane.changeBlock();

            if (isBlockChanging_) {
                blockChangingGridPane_.add(gridPane);
            } else {
                gridPane.setEditing(true);
            }

            if (!isDisableHistory_ && !isBlockChanging_) {
                finishBlockChange(jsonLadderAt(ladder, grid), grid);
            }
            return true;
        }
        return false;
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
        return blockChangeAddress(ladder, grid, gridPane, address,
                (ladders_ != null) ? ladders_.getCommentMap() : null);
    }

    private boolean blockChangeAddress(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, String address,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        if (!Objects.equals(grid.getAddress(), address)) {
            if (!isDisableHistory_ && !isBlockChanging_) {
                startBlockChange(jsonLadderAt(ladder, grid), grid);
            }

            grid.setAddress(address);
            gridPane.changeAddress();
            gridPane.changeBlockIO();

            if ((address == null) || LadderGrid.LADDER_GRID_INITIAL_ADDRESS.equals(address)) {
                grid.setComment(LadderGrid.LADDER_GRID_INITIAL_COMMENT);
            } else {
                int commentIdx = address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                        ? ladder.getIdx()
                        : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
                String resolvedComment = resolveComment(commentMap, commentIdx, address);
                grid.setComment((resolvedComment != null) ? resolvedComment : LadderGrid.LADDER_GRID_INITIAL_COMMENT);
            }
            gridPane.changeComment();

            if (isBlockChanging_) {
                blockChangingGridPane_.add(gridPane);
            } else {
                gridPane.setEditing(true);
            }

            if (!isDisableHistory_ && !isBlockChanging_) {
                finishBlockChange(jsonLadderAt(ladder, grid), grid);
            }
            return true;
        }
        return false;
    }

    private String resolveComment(CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap, int idx,
            String address) {
        if (commentMap != null) {
            if ((address != null) && (idx >= 0) && (idx < commentMap.size())) {
                ConcurrentHashMap<String, String> map = commentMap.get(idx);
                if (map != null) {
                    return map.get(address);
                }
            }
            return null;
        }
        return (ladders_ != null) ? ladders_.getComment(idx, address) : null;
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
        if (!Objects.equals(grid.getComment(), comment)) {
            if (!isDisableHistory_ && !isBlockChanging_) {
                startBlockChange(jsonLadderAt(ladder, grid), grid);
            }

            grid.setComment(comment);
            gridPane.changeComment();

            if (isBlockChanging_) {
                blockChangingGridPane_.add(gridPane);
            } else {
                gridPane.setEditing(true);
            }

            if (!isDisableHistory_ && !isBlockChanging_) {
                finishBlockChange(jsonLadderAt(ladder, grid), grid);
            }
            return true;
        }
        return false;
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
        boolean result = false;

        if (blockFunctions != null) {
            boolean changed = false;
            int i, size;

            result = true;
            size = Math.min(blockFunctions.size(), LadderGrid.LADDER_BLOCK_FUNCTIONS);
            for (i = 0; i < size; i++) {
                LadderJsonBlock.JsonBlockFunction jsonFn = blockFunctions.get(i);
                if (jsonFn == null) {
                    result = false;
                } else if (jsonFn.address() != null) {
                    if (!jsonFn.address().equals(grid.getBlockFunctions()[i].getAddress())
                            || grid.getBlockFunctions()[i].isNumber()) {
                        if (!changed && !isDisableHistory_ && !isBlockChanging_) {
                            startBlockChange(jsonLadderAt(ladder, grid), grid);
                        }

                        grid.getBlockFunctions()[i].setAddress(jsonFn.address());
                        grid.getBlockFunctions()[i].setValue(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_VALUE);
                        grid.getBlockFunctions()[i].setRadix(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_RADIX);
                        grid.getBlockFunctions()[i].setNumber(false);
                        changed = true;
                    }
                } else if ((jsonFn.value() != null) && (jsonFn.radix() != null)) {
                    if (!grid.getBlockFunctions()[i].isNumber()
                            || (jsonFn.value() != grid.getBlockFunctions()[i].getValue())
                            || (jsonFn.radix() != grid.getBlockFunctions()[i].getRadix())) {
                        if (!changed && !isDisableHistory_ && !isBlockChanging_) {
                            startBlockChange(jsonLadderAt(ladder, grid), grid);
                        }

                        grid.getBlockFunctions()[i].setAddress(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_ADDRESS);
                        grid.getBlockFunctions()[i].setValue(jsonFn.value());
                        grid.getBlockFunctions()[i].setRadix(jsonFn.radix());
                        grid.getBlockFunctions()[i].setNumber(true);
                        changed = true;
                    }
                } else {
                    result = false;
                }
            }
            for (i = size; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                LadderGrid.BlockFunction fn = grid.getBlockFunctions()[i];
                if (!Objects.equals(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_ADDRESS, fn.getAddress())
                        || (fn.getValue() != LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_VALUE)
                        || (fn.getRadix() != LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_RADIX)
                        || fn.isNumber()) {
                    if (!changed && !isDisableHistory_ && !isBlockChanging_) {
                        startBlockChange(jsonLadderAt(ladder, grid), grid);
                    }
                    fn.clear();
                    changed = true;
                }
            }

            if (changed) {
                gridPane.changeBlockFunction();

                if (isBlockChanging_) {
                    blockChangingGridPane_.add(gridPane);
                } else {
                    gridPane.setEditing(true);
                }

                if (!isDisableHistory_ && !isBlockChanging_) {
                    finishBlockChange(jsonLadderAt(ladder, grid), grid);
                }
            }
        }
        return result;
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
        LadderNumber.Value number = LadderNumber.parse(functionValue);

        if (number != null) {
            if (!grid.getBlockFunctions()[index].isNumber()
                    || (grid.getBlockFunctions()[index].getValue() != number.getValue())
                    || (grid.getBlockFunctions()[index].getRadix() != number.getRadix())) {
                if (!isDisableHistory_ && !isBlockChanging_) {
                    startBlockChange(jsonLadderAt(ladder, grid), grid);
                }

                grid.getBlockFunctions()[index].setAddress(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_ADDRESS);
                grid.getBlockFunctions()[index].setValue(number.getValue());
                grid.getBlockFunctions()[index].setRadix(number.getRadix());
                grid.getBlockFunctions()[index].setNumber(true);
                gridPane.changeBlockFunction();

                if (isBlockChanging_) {
                    blockChangingGridPane_.add(gridPane);
                } else {
                    gridPane.setEditing(true);
                }

                if (!isDisableHistory_ && !isBlockChanging_) {
                    finishBlockChange(jsonLadderAt(ladder, grid), grid);
                }
                return true;
            }
        } else {
            if (grid.getBlockFunctions()[index].isNumber()
                    || !Objects.equals(functionValue, grid.getBlockFunctions()[index].getAddress())) {
                if (!isDisableHistory_ && !isBlockChanging_) {
                    startBlockChange(jsonLadderAt(ladder, grid), grid);
                }

                grid.getBlockFunctions()[index].setAddress(functionValue);
                grid.getBlockFunctions()[index].setValue(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_VALUE);
                grid.getBlockFunctions()[index].setRadix(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_RADIX);
                grid.getBlockFunctions()[index].setNumber(false);
                gridPane.changeBlockFunction();

                if (isBlockChanging_) {
                    blockChangingGridPane_.add(gridPane);
                } else {
                    gridPane.setEditing(true);
                }

                if (!isDisableHistory_ && !isBlockChanging_) {
                    finishBlockChange(jsonLadderAt(ladder, grid), grid);
                }
                return true;
            }
        }
        return false;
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
        if (!Objects.equals(script, grid.getBlockScript())) {
            if (!isDisableHistory_ && !isBlockChanging_) {
                startBlockChange(jsonLadderAt(ladder, grid), grid);
            }

            grid.setBlockScript(script);
            gridPane.changeBlockScript();

            if (isBlockChanging_) {
                blockChangingGridPane_.add(gridPane);
            } else {
                gridPane.setEditing(true);
            }

            if (!isDisableHistory_ && !isBlockChanging_) {
                finishBlockChange(jsonLadderAt(ladder, grid), grid);
            }
            return true;
        }
        return false;
    }

    /**
     *
     * @param ladderJson
     * @param tabPane
     */
    public void backupLadders(LadderJson ladderJson, TabPane tabPane) {
        Tab tab;
        LadderPane pane;
        int index, size;

        for (index = 0, size = tabPane.getTabs().size(); index < size; index++) {
            tab = tabPane.getTabs().get(index);
            pane = (LadderPane) ((ScrollPane) tab.getContent()).getContent();
            ladderJson.addLadder(backupLadder(pane));
        }
        ladderJson.sortLadders();
    }

    /**
     *
     * @param pane
     * @return
     */
    public LadderJsonLadder backupLadder(LadderPane pane) {
        Ladder ladder = pane.getLadder();
        LadderJsonLadder jsonLadder = new LadderJsonLadder(ladder.getIdx(), ladder.getName(), ladder.getColumn(),
                ladder.getRow());
        backupBlocks(jsonLadder, pane);
        if (!ladder.getBlueprintLayout().isEmpty()) {
            jsonLadder.setBlueprintLayout(ladder.getBlueprintLayout().toJsonMap());
        }
        return jsonLadder;
    }

    /**
     *
     * @param jsonLadder
     * @param pane
     */
    public void backupBlocks(LadderJsonLadder jsonLadder, LadderPane pane) {
        LadderGrid grid;
        LadderGridPane ladderGridPane;

        for (Node node : pane.getChildren()) {
            ladderGridPane = (LadderGridPane) node;
            grid = ladderGridPane.getLadderGrid();
            jsonLadder.addBlock(backupBlock(grid));
        }
        if (jsonLadder.getBlocks() != null) {
            jsonLadder.sortBlocks(jsonLadder.getColumn(), jsonLadder.getRow());
        }
    }

    /**
     *
     * @param jsonLadder
     * @param pane
     * @param rowIndex
     */
    public void backupBlocksRow(LadderJsonLadder jsonLadder, LadderPane pane, int rowIndex) {
        LadderGrid grid;
        LadderGridPane ladderGridPane;

        for (Node node : pane.getChildren()) {
            ladderGridPane = (LadderGridPane) node;
            grid = ladderGridPane.getLadderGrid();
            if (grid.getRowIndex() == rowIndex) {
                jsonLadder.addBlock(backupBlock(grid));
            }
        }
    }

    public void backupBlocksColumn(LadderJsonLadder jsonLadder, LadderPane pane, int columnIndex) {
        for (Node node : pane.getChildren()) {
            LadderGridPane ladderGridPane = (LadderGridPane) node;
            LadderGrid grid = ladderGridPane.getLadderGrid();
            if ((grid.getColumnIndex() == columnIndex) && (grid.getRowIndex() > 0)) {
                jsonLadder.addBlock(backupBlock(grid));
            }
        }
    }

    /**
     *
     * @param grid
     * @return
     */
    public LadderJsonBlock backupBlock(LadderGrid grid) {
        switch (grid.getBlock()) {
            case EMPTY:
                if (grid.isVertical() || grid.isVerticalOr()) {
                    return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                            grid.getBlock().toString(),
                            grid.isVertical(), grid.isVerticalOr(),
                            null,
                            null,
                            null,
                            null);
                }
                break;
            case BLOCK_COMMENT:
                if (grid.getComment() != null) {
                    return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                            grid.getBlock().toString(),
                            grid.isVertical(), grid.isVerticalOr(),
                            null,
                            grid.getComment(),
                            null,
                            null);
                }
                break;
            case CONNECT_LINE:
                return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                        grid.getBlock().toString(),
                        grid.isVertical(), grid.isVerticalOr(),
                        null,
                        null,
                        null,
                        null);
            case LOAD:
            case LOAD_NOT:
            case LOAD_RISING:
            case LOAD_RISING_NOT:
            case LOAD_FALLING:
            case LOAD_FALLING_NOT:
            case OUT:
            case OUT_NOT:
            case OUT_RISING:
            case OUT_RISING_NOT:
            case OUT_FALLING:
            case OUT_FALLING_NOT:
            case SET:
            case RESET:
            case ALTERNATE:
            case INCREMENT:
            case DECREMENT:
            case RANDOM:
                return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                        grid.getBlock().toString(),
                        grid.isVertical(), grid.isVerticalOr(),
                        grid.getAddress(),
                        null,
                        null,
                        null);
            case COMPARISON_EQUAL:
            case COMPARISON_NOT_EQUAL:
            case COMPARISON_LESS:
            case COMPARISON_LESS_EQUAL:
            case COMPARISON_GREATER:
            case COMPARISON_GREATER_EQUAL:
            case COMPARISON_AND_BITS:
            case COMPARISON_OR_BITS:
            case COMPARISON_XOR_BITS:
            case AND_BITS:
            case OR_BITS:
            case XOR_BITS:
            case NOT_BITS:
            case ABSOLUTE:
            case ADDITION:
            case SUBTRACTION:
            case MULTIPLICATION:
            case DIVISION:
            case MODULO:
            case MINIMUM:
            case MAXIMUM:
            case AVERAGE:
            case SHIFT_LEFT_BITS:
            case SHIFT_RIGHT_BITS:
            case SIGMOID:
            case TIMER:
            case TIMER_NOT:
            case TIMER_OFF:
            case TIMER_RETENTIVE:
            case COUNTER:
            case COUNTER_NOT:
            case MOVE:
                return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                        grid.getBlock().toString(),
                        grid.isVertical(), grid.isVerticalOr(),
                        grid.getAddress(),
                        null,
                        Arrays.asList(grid.getBlockFunctions()),
                        null);
            case SCRIPT:
                return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                        grid.getBlock().toString(),
                        grid.isVertical(), grid.isVerticalOr(),
                        grid.getAddress(),
                        null,
                        null,
                        grid.getBlockScript());
            default:
                break;
        }
        return null;
    }

    /**
     *
     * @param ladderJson
     * @param ioMap
     * @param commentMap
     */
    public void backupComments(LadderJson ladderJson, CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        for (int idx = 0; idx < commentMap.size(); idx++) {
            for (Map.Entry<String, String> entry : commentMap.get(idx).entrySet()) {
                LadderIo io = (idx < ioMap.size()) ? ioMap.get(idx).get(entry.getKey()) : null;
                ladderJson.addComment(new LadderJsonComment(idx, entry.getKey(), entry.getValue(),
                        (io != null) ? io.getValue() : 0.0));
            }
        }
        ladderJson.sortComments();
    }

    /**
     *
     * @param ladderJson
     * @param isEditing
     * @return
     */
    public boolean restoreLadders(LadderJson ladderJson, boolean isEditing) {
        return restoreLadders(ladders_, ladders_.getTabLadder(), ladders_.getTreeTableIo(), ladders_.getIoMap(),
                ladders_.getCommentMap(), ladders_.getScriptIoMap(), ladderJson, isEditing);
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
        if ((ladderJson == null) || (ladderJson.getLadders() == null) || ladderJson.getLadders().isEmpty()) {
            return false;
        }
        LadderJsonLadder jsonLadder;
        int index, size;

        for (index = 0, size = ladderJson.getLadders().size(); index < size; index++) {
            jsonLadder = ladderJson.getLadders().get(index);

            if (!restoreLadder(ladders, tabPane, treeTableView, ioMap, commentMap, scriptIoMap, jsonLadder,
                    isEditing)) {
                return false;
            }
        }
        return true;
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
        if ((jsonLadder == null) || (jsonLadder.getIdx() == null) || (jsonLadder.getName() == null)
                || (jsonLadder.getColumn() == null) || (jsonLadder.getRow() == null)) {
            writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[idx][name][column][row]"), true);
            return false;
        }
        int idx = jsonLadder.getIdx();
        int column = jsonLadder.getColumn();
        int row = jsonLadder.getRow();
        if ((column < 2) || (column > 256) || (row < 2) || (row > 10000) || ((long) column * row > 500_000L)
                || (idx != (tabPane.getTabs().size() + 1))) {
            writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[idx][name][column][row]"), true);
            return false;
        }
        LadderPane pane = ladderCreate(ladders, tabPane, treeTableView, ioMap, commentMap, scriptIoMap, idx,
                jsonLadder.getName(), column, row,
                LadderDefaults.LADDER_DEFAULT_GRID_MIN_SIZE, LadderDefaults.LADDER_DEFAULT_GRID_MAX_SIZE,
                LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_WIDTH, LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_HIGHT);
        if (!restoreBlocks(jsonLadder, pane, isEditing, commentMap)) {
            return false;
        }
        if ((pane != null) && (jsonLadder.getBlueprintLayout() != null)) {
            pane.getLadder().getBlueprintLayout().fromJsonMap(jsonLadder.getBlueprintLayout());
        }
        return true;
    }

    /**
     *
     * @param jsonLadder
     * @param pane
     * @param isEditing
     * @return
     */
    public boolean restoreBlocks(LadderJsonLadder jsonLadder, LadderPane pane, boolean isEditing) {
        return restoreBlocks(jsonLadder, pane, isEditing, (ladders_ != null) ? ladders_.getCommentMap() : null);
    }

    private boolean restoreBlocks(LadderJsonLadder jsonLadder, LadderPane pane, boolean isEditing,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        if (jsonLadder.getBlocks() != null) {
            LadderJsonBlock jsonBlock;
            int index, size;

            for (index = 0, size = jsonLadder.getBlocks().size(); index < size; index++) {
                jsonBlock = jsonLadder.getBlocks().get(index);
                if (!restoreBlock(jsonBlock, pane, isEditing, false, commentMap)) {
                    return false;
                }
            }
        }
        return true;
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
        CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap = (ladders_ != null)
                ? ladders_.getCommentMap()
                : null;
        if ((jsonLadderOriginal != null) && (jsonLadderRevised != null)) {
            if ((jsonLadderOriginal.getBlocks() != null) && (jsonLadderRevised.getBlocks() != null)) {
                LadderJsonBlock jsonBlock;
                int index, size;

                for (index = 0, size = jsonLadderRevised.getBlocks().size(); index < size; index++) {
                    jsonBlock = jsonLadderRevised.getBlocks().get(index);
                    if ((jsonBlock == null) || !restoreBlock(
                            new LadderJsonBlock(jsonBlock.getColumnIndex(), jsonBlock.getRowIndex()),
                            pane, isEditing, isVerticalCheck, commentMap)) {
                        return false;
                    }
                }

                for (index = 0, size = jsonLadderOriginal.getBlocks().size(); index < size; index++) {
                    jsonBlock = jsonLadderOriginal.getBlocks().get(index);
                    if (!restoreBlock(jsonBlock, pane, isEditing, isVerticalCheck, commentMap)) {
                        return false;
                    }
                }
            } else if (jsonLadderOriginal.getBlocks() != null) {
                LadderJsonBlock jsonBlock;
                int index, size;

                for (index = 0, size = jsonLadderOriginal.getBlocks().size(); index < size; index++) {
                    jsonBlock = jsonLadderOriginal.getBlocks().get(index);
                    if (!restoreBlock(jsonBlock, pane, isEditing, isVerticalCheck, commentMap)) {
                        return false;
                    }
                }
            } else if (jsonLadderRevised.getBlocks() != null) {
                LadderJsonBlock jsonBlock;
                int index, size;

                for (index = 0, size = jsonLadderRevised.getBlocks().size(); index < size; index++) {
                    jsonBlock = jsonLadderRevised.getBlocks().get(index);
                    if ((jsonBlock == null) || !restoreBlock(
                            new LadderJsonBlock(jsonBlock.getColumnIndex(), jsonBlock.getRowIndex()),
                            pane, isEditing, isVerticalCheck, commentMap)) {
                        return false;
                    }
                }
            }
        } else if (jsonLadderOriginal != null) {
            if (jsonLadderOriginal.getBlocks() != null) {
                LadderJsonBlock jsonBlock;
                int index, size;

                for (index = 0, size = jsonLadderOriginal.getBlocks().size(); index < size; index++) {
                    jsonBlock = jsonLadderOriginal.getBlocks().get(index);
                    if (!restoreBlock(jsonBlock, pane, isEditing, isVerticalCheck, commentMap)) {
                        return false;
                    }
                }
            }
        } else if (jsonLadderRevised != null) {
            if (jsonLadderRevised.getBlocks() != null) {
                LadderJsonBlock jsonBlock;
                int index, size;

                for (index = 0, size = jsonLadderRevised.getBlocks().size(); index < size; index++) {
                    jsonBlock = jsonLadderRevised.getBlocks().get(index);
                    if ((jsonBlock == null) || !restoreBlock(
                            new LadderJsonBlock(jsonBlock.getColumnIndex(), jsonBlock.getRowIndex()),
                            pane, isEditing, isVerticalCheck, commentMap)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     *
     * @param pane
     * @param jsonBlock
     * @param isEditing
     * @param isVerticalCheck
     * @return
     */
    public boolean restoreBlock(LadderJsonBlock jsonBlock, LadderPane pane, boolean isEditing,
            boolean isVerticalCheck) {
        return restoreBlock(jsonBlock, pane, isEditing, isVerticalCheck,
                (ladders_ != null) ? ladders_.getCommentMap() : null);
    }

    private boolean restoreBlock(LadderJsonBlock jsonBlock, LadderPane pane, boolean isEditing,
            boolean isVerticalCheck, CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        LadderGrid grid;
        LadderGridPane gridPane;
        int i;

        if ((jsonBlock == null) || (jsonBlock.getColumnIndex() == null) || (jsonBlock.getRowIndex() == null)
                || (jsonBlock.getColumnIndex() <= 0) || (jsonBlock.getRowIndex() <= 0)) {
            writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[columnIndex][rowIndex]"), true);
            return false;
        }
        grid = pane.getLadder().findGrid(jsonBlock.getColumnIndex(), jsonBlock.getRowIndex());
        gridPane = pane.findGridPane(grid);
        if ((grid == null) || (gridPane == null)) {
            writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[columnIndex][rowIndex]"), true);
            return false;
        }

        if (jsonBlock.getBlock() == null) {
            writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[block]"), true);
            return false;
        }
        LadderBlock blockType;
        try {
            blockType = LadderBlock.valueOf(jsonBlock.getBlock());
        } catch (IllegalArgumentException ex) {
            writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[block]"), true);
            return false;
        }
        if (blockType == LadderBlock.CONTENTS) {
            writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[block]"), true);
            return false;
        }
        blockChangeBlock(pane.getLadder(), grid, gridPane, blockType);

        if (jsonBlock.isVertical() == null) {
            writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[vertical]"), true);
            return false;
        }
        blockChangeVertical(pane.getLadder(), grid, gridPane, jsonBlock.isVertical());
        if (isVerticalCheck) {
            if (grid.getUpLadderGrid() != null) {
                grid.getUpLadderGrid().setVerticalOr(jsonBlock.isVertical());
                LadderGridPane upGridPane = pane.findGridPane(grid.getUpLadderGrid());
                if (upGridPane != null) {
                    upGridPane.changeStrokeVerticalOr();
                }
            }
        }

        if (jsonBlock.isVerticalOr() == null) {
            writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[verticalOr]"), true);
            return false;
        }
        blockChangeVerticalOr(pane.getLadder(), grid, gridPane, jsonBlock.isVerticalOr());
        if (isVerticalCheck) {
            if (grid.getDownLadderGrid() != null) {
                grid.getDownLadderGrid().setVertical(jsonBlock.isVerticalOr());
                LadderGridPane downGridPane = pane.findGridPane(grid.getDownLadderGrid());
                if (downGridPane != null) {
                    downGridPane.changeStrokeVertical();
                }
            }
        }

        switch (grid.getBlock()) {
            case EMPTY:
            case CONNECT_LINE:
                grid.setAddress(LadderGrid.LADDER_GRID_INITIAL_ADDRESS);
                grid.setBlockValue(LadderGrid.LADDER_GRID_INITIAL_BLOCK_VALUE);
                for (i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                    grid.getBlockFunctions()[i].clear();
                }
                grid.setBlockScript(LadderGrid.LADDER_GRID_INITIAL_BLOCK_SCRIPT);
                break;
            case BLOCK_COMMENT:
                if (jsonBlock.getComment() == null) {
                    writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[comment]"), true);
                    return false;
                }
                blockChangeComment(pane.getLadder(), grid, gridPane, jsonBlock.getComment());

                grid.setAddress(LadderGrid.LADDER_GRID_INITIAL_ADDRESS);
                grid.setBlockValue(LadderGrid.LADDER_GRID_INITIAL_BLOCK_VALUE);
                for (i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                    grid.getBlockFunctions()[i].clear();
                }
                grid.setBlockScript(LadderGrid.LADDER_GRID_INITIAL_BLOCK_SCRIPT);
                break;
            case LOAD:
            case LOAD_NOT:
            case LOAD_RISING:
            case LOAD_RISING_NOT:
            case LOAD_FALLING:
            case LOAD_FALLING_NOT:
            case OUT:
            case OUT_NOT:
            case OUT_RISING:
            case OUT_RISING_NOT:
            case OUT_FALLING:
            case OUT_FALLING_NOT:
            case SET:
            case RESET:
            case ALTERNATE:
            case INCREMENT:
            case DECREMENT:
            case RANDOM:
                if (jsonBlock.getAddress() == null) {
                    writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[address]"), true);
                    return false;
                }
                blockChangeAddress(pane.getLadder(), grid, gridPane, jsonBlock.getAddress(), commentMap);

                for (i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                    grid.getBlockFunctions()[i].clear();
                }
                grid.setBlockScript(LadderGrid.LADDER_GRID_INITIAL_BLOCK_SCRIPT);
                break;
            case COMPARISON_EQUAL:
            case COMPARISON_NOT_EQUAL:
            case COMPARISON_LESS:
            case COMPARISON_LESS_EQUAL:
            case COMPARISON_GREATER:
            case COMPARISON_GREATER_EQUAL:
            case COMPARISON_AND_BITS:
            case COMPARISON_OR_BITS:
            case COMPARISON_XOR_BITS:
            case AND_BITS:
            case OR_BITS:
            case XOR_BITS:
            case NOT_BITS:
            case ABSOLUTE:
            case ADDITION:
            case SUBTRACTION:
            case MULTIPLICATION:
            case DIVISION:
            case MODULO:
            case MINIMUM:
            case MAXIMUM:
            case AVERAGE:
            case SHIFT_LEFT_BITS:
            case SHIFT_RIGHT_BITS:
            case SIGMOID:
            case TIMER:
            case TIMER_NOT:
            case TIMER_OFF:
            case TIMER_RETENTIVE:
            case COUNTER:
            case COUNTER_NOT:
            case MOVE:
                if (jsonBlock.getAddress() == null) {
                    writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[address]"), true);
                    return false;
                }
                blockChangeAddress(pane.getLadder(), grid, gridPane, jsonBlock.getAddress(), commentMap);

                if (!blockChangeFunction(pane.getLadder(), grid, gridPane, jsonBlock.getBlockFunctions())) {
                    writeLog(I18n.get("log.ladder.unexpectedDataFormat",
                            "[blockFunctionAddress][blockFunctionValue][blockFunctionValueRadix]"), true);
                    return false;
                }

                grid.setBlockScript(LadderGrid.LADDER_GRID_INITIAL_BLOCK_SCRIPT);
                break;
            case SCRIPT:
                if (jsonBlock.getAddress() == null) {
                    writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[address]"), true);
                    return false;
                }
                blockChangeAddress(pane.getLadder(), grid, gridPane, jsonBlock.getAddress(), commentMap);

                for (i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                    grid.getBlockFunctions()[i].clear();
                }

                blockChangeScript(pane.getLadder(), grid, gridPane, jsonBlock.getBlockScript());
                break;
            default:
                break;
        }
        if (isEditing) {
            gridPane.setEditing(true);
        }
        return true;
    }

    /**
     *
     * @param ladderJson
     * @return
     */
    public boolean restoreComments(LadderJson ladderJson) {
        return restoreComments(ladders_.getTabLadder(), ladders_.getTreeTableIo(), ladders_.getIoMap(),
                ladders_.getCommentMap(), ladderJson);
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
        if ((ladderJson != null) && (ladderJson.getComments() != null)) {
            LadderJsonComment jsonComment;
            int index, size;

            for (index = 0, size = ladderJson.getComments().size(); index < size; index++) {
                jsonComment = ladderJson.getComments().get(index);

                if ((jsonComment == null) || (jsonComment.idx() == null) || (jsonComment.address() == null)
                        || (jsonComment.comment() == null)) {
                    writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[idx][address][comment]"), true);
                    return false;
                }
                int idx = jsonComment.idx();
                if ((idx < 0) || (idx >= commentMap.size()) || (idx >= ioMap.size())) {
                    writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[idx]"), true);
                    return false;
                }
                changeComment(tabPane, treeTableView, ioMap, commentMap, idx, jsonComment.address(),
                        jsonComment.comment());
                if (jsonComment.value() != null) {
                    if (ioMap == ladders_.getIoMap()) {
                        ladders_.setInitialValue(idx, jsonComment.address(), jsonComment.value());
                    } else {
                        LadderIo io = ioMap.get(idx).get(jsonComment.address());
                        if (io != null) {
                            io.setValue(jsonComment.value());
                        }
                        if ((treeTableView != null) && (treeTableView.getRoot() != null)) {
                            ObservableList<TreeItem<LadderTreeTableIo>> ladderRows = treeTableView.getRoot().getChildren();
                            if (idx < ladderRows.size()) {
                                for (TreeItem<LadderTreeTableIo> row : ladderRows.get(idx).getChildren()) {
                                    if ((row.getValue() != null)
                                            && jsonComment.address().equals(row.getValue().getAddress())) {
                                        row.getValue().setValue(jsonComment.value());
                                        break;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return true;
    }

    /**
     * the position of the history of a block change : the ladder and the position of a block
     *
     * @param ladder
     * @param grid
     * @return the json ladder at the position of the block
     */
    private LadderJsonLadder jsonLadderAt(Ladder ladder, LadderGrid grid) {
        return new LadderJsonLadder(ladder.getIdx(), grid.getColumnIndex(), grid.getRowIndex());
    }

    /**
     * a block change is started : keep the original content of the blocks
     *
     * @param jsonLadder the ladder and the position of the history
     * @param grids the blocks to keep
     */
    private void startBlockChange(LadderJsonLadder jsonLadder, LadderGrid... grids) {
        history_ = new LadderHistory(LadderCommandType.BLOCK_CHANGE);
        history_.setOriginal(jsonLadder);
        for (LadderGrid grid : grids) {
            history_.getOriginal().addBlock(backupBlock(grid));
        }
    }

    /**
     * a block change is finished : keep the revised content of the blocks and push the history
     *
     * @param jsonLadder the ladder and the position of the history
     * @param grids the blocks to keep
     */
    private void finishBlockChange(LadderJsonLadder jsonLadder, LadderGrid... grids) {
        history_.setRevised(jsonLadder);
        for (LadderGrid grid : grids) {
            history_.getRevised().addBlock(backupBlock(grid));
        }
        pushHistory();
    }

    /**
     * the current history is pushed only when the original and the revised are different
     */
    private void pushHistory() {
        if (checkDelta()) {
            historyManager_.push(history_, historyGeneration_);
        }
    }

    private boolean checkDelta() {
        if ((history_.getOriginal() != null) || (history_.getRevised() != null)) {
            if ((history_.getOriginal() != null) && (history_.getRevised() != null)) {
                return !gson_.toJson(history_.getOriginal()).equals(gson_.toJson(history_.getRevised()));
            }
            return true;
        }
        return false;
    }

    private void writeLog(final String msg, final boolean err) {
        Console.write(LadderCommand.class.getName(), msg, err);
        if (err && (ladders_ != null)) {
            ladders_.reportError(msg);
        }
    }
}
