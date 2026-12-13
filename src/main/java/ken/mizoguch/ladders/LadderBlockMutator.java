package ken.mizoguch.ladders;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Performs individual cell mutations (block type, address, comment, operand functions,
 * script text, and vertical/horizontal connecting lines) while recording deltas into
 * {@link LadderEditTransaction}.
 */
final class LadderBlockMutator {

    private final Ladders ladders_;
    private final LadderEditTransaction tx_;

    LadderBlockMutator(Ladders ladders, LadderEditTransaction tx) {
        ladders_ = ladders;
        tx_ = tx;
    }

    void blockChangeVerticalOrVertical(Ladder ladder, LadderGrid previousGrid, LadderGridPane previousGridPane,
            LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        if (tx_.shouldRecordHistory()) {
            tx_.startBlockChange(tx_.jsonLadderAt(ladder, previousGrid), grid, previousGrid);
        }

        grid.setVerticalOr(isVertical);
        gridPane.changeStrokeVerticalOr();
        previousGrid.setVertical(isVertical);
        previousGridPane.changeStrokeVertical();

        tx_.markBlockEditing(gridPane);
        tx_.markBlockEditing(previousGridPane);

        if (tx_.shouldRecordHistory()) {
            tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid, previousGrid);
        }
    }

    void blockChangeVerticalVerticalOr(Ladder ladder, LadderGrid previousGrid, LadderGridPane previousGridPane,
            LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        if (tx_.shouldRecordHistory()) {
            tx_.startBlockChange(tx_.jsonLadderAt(ladder, previousGrid), grid, previousGrid);
        }

        grid.setVertical(isVertical);
        gridPane.changeStrokeVertical();
        previousGrid.setVerticalOr(isVertical);
        previousGridPane.changeStrokeVerticalOr();

        tx_.markBlockEditing(gridPane);
        tx_.markBlockEditing(previousGridPane);

        if (tx_.shouldRecordHistory()) {
            tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid, previousGrid);
        }
    }

    void blockChangeVertical(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        if (tx_.shouldRecordHistory()) {
            tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
        }

        grid.setVertical(isVertical);
        gridPane.changeStrokeVertical();

        tx_.markBlockEditing(gridPane);

        if (tx_.shouldRecordHistory()) {
            tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
        }
    }

    void blockChangeVerticalOr(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, boolean isVertical) {
        if (tx_.shouldRecordHistory()) {
            tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
        }

        grid.setVerticalOr(isVertical);
        gridPane.changeStrokeVerticalOr();

        tx_.markBlockEditing(gridPane);

        if (tx_.shouldRecordHistory()) {
            tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
        }
    }

    void blockChangeConnectLineLeft(Ladder ladder, LadderGrid previousGrid, LadderGrid grid,
            LadderGridPane gridPane, boolean isConnect) {
        if (tx_.shouldRecordHistory()) {
            tx_.startBlockChange(tx_.jsonLadderAt(ladder, previousGrid), grid, previousGrid);
        }

        grid.clear();
        grid.setBlock(isConnect ? LadderBlock.CONNECT_LINE : LadderBlock.EMPTY);
        gridPane.changeBlock();

        tx_.markBlockEditing(gridPane);

        if (tx_.shouldRecordHistory()) {
            tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid, previousGrid);
        }
    }

    void blockChangeConnectLineRight(Ladder ladder, LadderGrid previousGrid, LadderGrid grid,
            LadderGridPane previousGridPane, boolean isConnect) {
        if ((previousGrid == null) || (grid == null) || (previousGridPane == null)) {
            return;
        }
        if (tx_.shouldRecordHistory()) {
            tx_.startBlockChange(tx_.jsonLadderAt(ladder, previousGrid), grid, previousGrid);
        }

        previousGrid.clear();
        previousGrid.setBlock(isConnect ? LadderBlock.CONNECT_LINE : LadderBlock.EMPTY);
        previousGridPane.changeBlock();

        tx_.markBlockEditing(previousGridPane);

        if (tx_.shouldRecordHistory()) {
            tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid, previousGrid);
        }
    }

    boolean blockChangeBlock(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, LadderBlock block) {
        if (!grid.getBlock().equals(block)) {
            if (tx_.shouldRecordHistory()) {
                tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
            }

            grid.setBlock(block);
            gridPane.changeBlock();

            tx_.markBlockEditing(gridPane);

            if (tx_.shouldRecordHistory()) {
                tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
            }
            return true;
        }
        return false;
    }

    boolean blockChangeAddress(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, String address) {
        return blockChangeAddress(ladder, grid, gridPane, address,
                (ladders_ != null) ? ladders_.getCommentMap() : null);
    }

    boolean blockChangeAddress(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, String address,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        if (!Objects.equals(grid.getAddress(), address)) {
            if (tx_.shouldRecordHistory()) {
                tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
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

            tx_.markBlockEditing(gridPane);

            if (tx_.shouldRecordHistory()) {
                tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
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

    boolean blockChangeComment(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, String comment) {
        if (!Objects.equals(grid.getComment(), comment)) {
            if (tx_.shouldRecordHistory()) {
                tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
            }

            grid.setComment(comment);
            gridPane.changeComment();

            tx_.markBlockEditing(gridPane);

            if (tx_.shouldRecordHistory()) {
                tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
            }
            return true;
        }
        return false;
    }

    boolean blockChangeFunction(Ladder ladder, LadderGrid grid, LadderGridPane gridPane,
            List<LadderJsonBlock.JsonBlockFunction> blockFunctions) {
        boolean result = false;

        if (blockFunctions != null) {
            boolean changed = false;
            int size = Math.min(blockFunctions.size(), LadderGrid.LADDER_BLOCK_FUNCTIONS);
            result = true;
            for (int i = 0; i < size; i++) {
                LadderJsonBlock.JsonBlockFunction jsonFn = blockFunctions.get(i);
                if (jsonFn == null) {
                    result = false;
                } else if (jsonFn.address() != null) {
                    if (!jsonFn.address().equals(grid.getBlockFunctions()[i].getAddress())
                            || grid.getBlockFunctions()[i].isNumber()) {
                        if (!changed && tx_.shouldRecordHistory()) {
                            tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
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
                        if (!changed && tx_.shouldRecordHistory()) {
                            tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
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
            for (int i = size; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                LadderGrid.BlockFunction fn = grid.getBlockFunctions()[i];
                if (!Objects.equals(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_ADDRESS, fn.getAddress())
                        || (fn.getValue() != LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_VALUE)
                        || (fn.getRadix() != LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_RADIX)
                        || fn.isNumber()) {
                    if (!changed && tx_.shouldRecordHistory()) {
                        tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
                    }
                    fn.clear();
                    changed = true;
                }
            }

            if (changed) {
                gridPane.changeBlockFunction();

                tx_.markBlockEditing(gridPane);

                if (tx_.shouldRecordHistory()) {
                    tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
                }
            }
        }
        return result;
    }

    boolean blockChangeFunctionValue(Ladder ladder, LadderGrid grid, LadderGridPane gridPane,
            String functionValue, int index) {
        LadderNumber.Value number = LadderNumber.parse(functionValue);

        if (number != null) {
            if (!grid.getBlockFunctions()[index].isNumber()
                    || (grid.getBlockFunctions()[index].getValue() != number.getValue())
                    || (grid.getBlockFunctions()[index].getRadix() != number.getRadix())) {
                if (tx_.shouldRecordHistory()) {
                    tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
                }

                grid.getBlockFunctions()[index].setAddress(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_ADDRESS);
                grid.getBlockFunctions()[index].setValue(number.getValue());
                grid.getBlockFunctions()[index].setRadix(number.getRadix());
                grid.getBlockFunctions()[index].setNumber(true);
                gridPane.changeBlockFunction();

                tx_.markBlockEditing(gridPane);

                if (tx_.shouldRecordHistory()) {
                    tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
                }
                return true;
            }
        } else {
            if (grid.getBlockFunctions()[index].isNumber()
                    || !Objects.equals(functionValue, grid.getBlockFunctions()[index].getAddress())) {
                if (tx_.shouldRecordHistory()) {
                    tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
                }

                grid.getBlockFunctions()[index].setAddress(functionValue);
                grid.getBlockFunctions()[index].setValue(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_VALUE);
                grid.getBlockFunctions()[index].setRadix(LadderGrid.LADDER_GRID_INITIAL_BLOCK_FUNCTION_RADIX);
                grid.getBlockFunctions()[index].setNumber(false);
                gridPane.changeBlockFunction();

                tx_.markBlockEditing(gridPane);

                if (tx_.shouldRecordHistory()) {
                    tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
                }
                return true;
            }
        }
        return false;
    }

    boolean blockChangeScript(Ladder ladder, LadderGrid grid, LadderGridPane gridPane, String script) {
        if (!Objects.equals(script, grid.getBlockScript())) {
            if (tx_.shouldRecordHistory()) {
                tx_.startBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
            }

            grid.setBlockScript(script);
            gridPane.changeBlockScript();

            tx_.markBlockEditing(gridPane);

            if (tx_.shouldRecordHistory()) {
                tx_.finishBlockChange(tx_.jsonLadderAt(ladder, grid), grid);
            }
            return true;
        }
        return false;
    }
}
