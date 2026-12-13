package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles clearing, cutting, copying, and pasting of single or multi-cell selections on
 * {@link LadderPane} while syncing vertical link strokes and IO comments.
 */
final class LadderBlockClipboard {

    private final Ladders ladders_;
    private final LadderEditTransaction tx_;
    private final LadderStructureEditor editor_;
    private final List<LadderGrid> copyGrids_ = new ArrayList<>();

    LadderBlockClipboard(Ladders ladders, LadderEditTransaction tx, LadderStructureEditor editor) {
        ladders_ = ladders;
        tx_ = tx;
        editor_ = editor;
    }

    boolean hasCopyBuffer() {
        return !copyGrids_.isEmpty();
    }

    boolean blockClear(Ladder ladder, LadderGrid grid, LadderGridPane gridPane) {
        if (grid.getBlock() != LadderBlock.CONTENTS) {
            if (tx_.shouldRecordHistory()) {
                tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
            }

            grid.clear();
            gridPane.changeBlock();

            tx_.markBlockEditing(gridPane);

            if (tx_.shouldRecordHistory()) {
                tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
            }
            return true;
        }
        return false;
    }

    boolean blocksClear(LadderPane pane, List<LadderGrid> grids) {
        return clearSelectedBlocks(pane, grids, false);
    }

    void blocksCopy(List<LadderGrid> grids) {
        if (!hasCopyableGrid(grids)) {
            return;
        }
        copyGrids_.clear();
        for (int index = 0, size = grids.size(); index < size; index++) {
            LadderGrid grid = grids.get(index);
            if ((grid != null) && (grid.getBlock() != LadderBlock.CONTENTS)) {
                copyGrids_.add(grid.copy());
            }
        }
    }

    boolean blocksCut(LadderPane pane, List<LadderGrid> grids) {
        if (!hasCopyableGrid(grids)) {
            return false;
        }
        return clearSelectedBlocks(pane, grids, true);
    }

    private boolean clearSelectedBlocks(LadderPane pane, List<LadderGrid> grids, boolean copyToBuffer) {
        Ladder ladder = pane.getLadder();
        if (copyToBuffer) {
            copyGrids_.clear();
        }
        tx_.blockChangeStart();
        for (int index = 0, size = grids.size(); index < size; index++) {
            LadderGrid grid = grids.get(index);
            if ((grid != null) && (grid.getBlock() != LadderBlock.CONTENTS)) {
                tx_.blockChangeOriginal(ladder, grid);
                if (copyToBuffer) {
                    copyGrids_.add(grid.copy());
                }
            }
        }

        for (int index = 0, size = grids.size(); index < size; index++) {
            LadderGrid grid = grids.get(index);
            if ((grid != null) && (grid.getBlock() != LadderBlock.CONTENTS)) {
                LadderGridPane gridPane = pane.findGridPane(grid);
                grid.clear();
                gridPane.changeBlock();
                if (copyToBuffer) {
                    tx_.markBlockEditing(gridPane);
                } else {
                    tx_.addChangedGridPane(gridPane);
                }

                if (grid.isVertical() && grids.contains(grid.getUpLadderGrid())) {
                    grid.setVertical(false);
                    grid.getUpLadderGrid().setVerticalOr(false);
                    gridPane.changeStrokeVertical();
                    pane.findGridPane(grid.getUpLadderGrid()).changeStrokeVerticalOr();
                }

                if (grid.isVerticalOr() && grids.contains(grid.getDownLadderGrid())) {
                    grid.setVerticalOr(false);
                    grid.getDownLadderGrid().setVertical(false);
                    gridPane.changeStrokeVerticalOr();
                    pane.findGridPane(grid.getDownLadderGrid()).changeStrokeVertical();
                }
            }
        }
        for (int index = 0, size = grids.size(); index < size; index++) {
            LadderGrid grid = grids.get(index);
            if ((grid != null) && (grid.getBlock() != LadderBlock.CONTENTS)) {
                tx_.blockChangeRevised(ladder, grid);
            }
        }
        return tx_.blockChangeEnd(ladder.getColumn(), ladder.getRow());
    }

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

    boolean blockPaste(LadderPane pane, LadderGrid grid) {
        if (!copyGrids_.isEmpty() && (grid != null) && (grid.getColumnIndex() > 0) && (grid.getRowIndex() > 0)) {
            int minColumnIndex = Integer.MAX_VALUE;
            int minRowIndex = Integer.MAX_VALUE;
            int maxColumnIndex = 0;
            int maxRowIndex = 0;
            boolean isOut = false;
            boolean isNonEmptyIn = false;

            for (int index = 0, size = copyGrids_.size(); index < size; index++) {
                LadderGrid copyGrid = copyGrids_.get(index);
                if (copyGrid.getBlock() != LadderBlock.CONTENTS) {
                    int columnIndex = copyGrid.getColumnIndex();
                    minColumnIndex = Math.min(minColumnIndex, columnIndex);
                    maxColumnIndex = Math.max(maxColumnIndex, columnIndex);

                    int rowIndex = copyGrid.getRowIndex();
                    minRowIndex = Math.min(minRowIndex, rowIndex);
                    maxRowIndex = Math.max(maxRowIndex, rowIndex);

                    LadderBlock copyBlk = copyGrid.getBlock();
                    if ((copyBlk != null) && (copyBlk != LadderBlock.EMPTY)) {
                        if (copyBlk.isOutput()) {
                            isOut = true;
                        } else {
                            isNonEmptyIn = true;
                        }
                    }
                }
            }

            Ladder ladder = pane.getLadder();
            int baseCol = grid.getColumnIndex();
            int baseRow = grid.getRowIndex();
            int pasteMaxCol = baseCol + (maxColumnIndex - minColumnIndex);
            int pasteMaxRow = baseRow + (maxRowIndex - minRowIndex);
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

            tx_.blockChangeStart();
            for (int index = 0, size = copyGrids_.size(); index < size; index++) {
                LadderGrid copyGrid = copyGrids_.get(index);
                if (copyGrid.getBlock() != LadderBlock.CONTENTS) {
                    LadderGrid target = ladder.findGrid(baseCol + copyGrid.getColumnIndex() - minColumnIndex,
                            baseRow + copyGrid.getRowIndex() - minRowIndex);
                    LadderBlock copyBlk = copyGrid.getBlock();
                    if (isPasteTargetValid(ladder, target, copyBlk)) {
                        tx_.blockChangeOriginal(ladder, target);
                    }
                }
            }

            for (int index = 0, size = copyGrids_.size(); index < size; index++) {
                LadderGrid copyGrid = copyGrids_.get(index);
                if (copyGrid.getBlock() != LadderBlock.CONTENTS) {
                    LadderGrid target = ladder.findGrid(baseCol + copyGrid.getColumnIndex() - minColumnIndex,
                            baseRow + copyGrid.getRowIndex() - minRowIndex);
                    LadderGridPane gridPane = pane.findGridPane(target);
                    LadderBlock copyBlk = copyGrid.getBlock();
                    if (!isPasteTargetValid(ladder, target, copyBlk)) {
                        continue;
                    }
                    if (copyBlk == LadderBlock.EMPTY) {
                        target.clear();
                        pasteSyncVertical(pane, target, gridPane, copyGrid);
                        gridPane.changeBlock();
                        gridPane.changeBlockIO();
                        gridPane.changeAddress();
                        gridPane.changeComment();
                        gridPane.changeBlockFunction();
                        gridPane.changeBlockScript();
                    } else if (copyBlk == LadderBlock.BLOCK_COMMENT) {
                        target.setBlock(copyBlk);
                        target.setBlockFunctions(copyGrid.getBlockFunctions());
                        pasteSyncVertical(pane, target, gridPane, copyGrid);
                        target.setAddress(copyGrid.getAddress());
                        gridPane.changeBlock();
                        target.setComment(copyGrid.getComment());
                        gridPane.changeComment();
                    } else if ((copyBlk == LadderBlock.CONNECT_LINE) || copyBlk.isContact()) {
                        target.setBlock(copyBlk);
                        target.setBlockFunctions(copyGrid.getBlockFunctions());
                        pasteSyncVertical(pane, target, gridPane, copyGrid);
                        target.setAddress(copyGrid.getAddress());
                        gridPane.changeBlock();
                        pasteRestoreComment(ladder, target, copyGrid);
                        gridPane.changeComment();
                    } else if (copyBlk.isOutput()) {
                        target.setBlock(copyBlk);
                        target.setBlockValue(copyGrid.getBlockValue());
                        target.setBlockFunctions(copyGrid.getBlockFunctions());
                        target.setBlockScript(copyGrid.getBlockScript());
                        pasteSyncVertical(pane, target, gridPane, copyGrid);
                        target.setAddress(copyGrid.getAddress());
                        gridPane.changeBlock();
                        pasteRestoreComment(ladder, target, copyGrid);
                        gridPane.changeComment();
                    }
                    tx_.markBlockEditing(gridPane);
                    tx_.blockChangeRevised(ladder, target);
                }
            }
            return tx_.blockChangeEnd(ladder.getColumn(), ladder.getRow());
        }
        return false;
    }

    private static boolean isPasteTargetValid(Ladder ladder, LadderGrid target, LadderBlock copyBlk) {
        if (copyBlk == LadderBlock.EMPTY) {
            return (target.getColumnIndex() > 0) && (target.getColumnIndex() < ladder.getColumn());
        }
        if (copyBlk == LadderBlock.BLOCK_COMMENT) {
            return (target.getColumnIndex() > 0) && (target.getColumnIndex() < ladder.getColumn());
        }
        if ((copyBlk == LadderBlock.CONNECT_LINE) || ((copyBlk != null) && copyBlk.isContact())) {
            return (target.getColumnIndex() > 0) && (target.getColumnIndex() < (ladder.getColumn() - 1));
        }
        if ((copyBlk != null) && copyBlk.isOutput()) {
            return target.getColumnIndex() == (ladder.getColumn() - 1);
        }
        return false;
    }

    private void pasteSyncVertical(LadderPane pane, LadderGrid grid, LadderGridPane gridPane,
            LadderGrid copyGrid) {
        if ((grid.getColumnIndex() > 1) && (grid.getRowIndex() > 1)) {
            if (grid.isVertical() != copyGrid.isVertical()) {
                grid.setVertical(copyGrid.isVertical());
                gridPane.changeStrokeVertical();
            }
            if (grid.getUpLadderGrid().isVerticalOr() != copyGrid.isVertical()) {
                grid.getUpLadderGrid().setVerticalOr(copyGrid.isVertical());
                LadderGridPane gridPaneBuf = pane.findGridPane(grid.getUpLadderGrid());
                gridPaneBuf.changeStrokeVerticalOr();
                tx_.markBlockEditing(gridPaneBuf);
            }
        }
    }

    private void pasteRestoreComment(Ladder ladder, LadderGrid grid, LadderGrid copyGrid) {
        LadderBlock copyBlk = copyGrid.getBlock();
        if ((copyBlk == null) || !copyBlk.hasAddress()
                || LadderGrid.LADDER_GRID_INITIAL_ADDRESS.equals(copyGrid.getAddress())) {
            grid.setComment(LadderGrid.LADDER_GRID_INITIAL_COMMENT);
        } else if (!copyBlk.usesIoAddress()) {
            grid.setComment((copyGrid.getComment() != null)
                    ? copyGrid.getComment()
                    : LadderGrid.LADDER_GRID_INITIAL_COMMENT);
        } else {
            String addr = copyGrid.getAddress();
            int commentIdx = addr.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                    ? ladder.getIdx()
                    : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
            if (ladders_.isComment(commentIdx, addr)) {
                grid.setComment(ladders_.getComment(commentIdx, addr));
            } else {
                editor_.changeComment(commentIdx, addr, copyGrid.getComment());
            }
        }
    }
}
