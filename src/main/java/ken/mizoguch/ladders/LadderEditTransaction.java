package ken.mizoguch.ladders;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import ken.mizoguch.console.Console;

/**
 * Owns undo/redo history management and multi-block edit transaction batching for
 * {@link LadderCommand}.
 */
final class LadderEditTransaction {

    private final Ladders ladders_;
    private final LadderHistoryManager historyManager_;
    private int historyGeneration_;
    private LadderHistory history_;
    private final List<LadderGridPane> blockChangingGridPane_;
    private boolean isDisableHistory_, isBlockChanging_;
    private final Gson gson_ = new Gson();

    LadderEditTransaction(Ladders ladders) {
        ladders_ = ladders;
        historyManager_ = new LadderHistoryManager();
        historyGeneration_ = -1;
        history_ = null;
        blockChangingGridPane_ = new ArrayList<>();
        isDisableHistory_ = false;
        isBlockChanging_ = false;
    }

    void clearHistoryManager() {
        releaseBlockChange();
        historyManager_.clear();
    }

    void releaseBlockChange() {
        blockChangingGridPane_.clear();
        history_ = null;
        isBlockChanging_ = false;
    }

    LadderHistoryManager getHistoryManager() {
        return historyManager_;
    }

    void setHistoryManager(LadderHistoryManager historyManager) {
        historyManager_.set(historyManager, historyGeneration_);
    }

    int getHistoryGeneration() {
        return historyGeneration_;
    }

    void setHistoryGeneration(int historyGeneration) {
        historyGeneration_ = historyGeneration;
        historyManager_.set(historyManager_, historyGeneration_);
    }

    boolean canUndo() {
        return (historyGeneration_ != 0) && (historyManager_.getPasts() != null)
                && !historyManager_.getPasts().isEmpty();
    }

    boolean canRedo() {
        return (historyGeneration_ != 0) && (historyManager_.getFutures() != null)
                && !historyManager_.getFutures().isEmpty();
    }

    boolean isDisableHistory() {
        return isDisableHistory_;
    }

    void setDisableHistory(boolean isDisableHistory) {
        isDisableHistory_ = isDisableHistory;
    }

    boolean isBlockChanging() {
        return isBlockChanging_;
    }

    boolean shouldRecordHistory() {
        return !isDisableHistory_ && !isBlockChanging_;
    }

    LadderHistory nextUndoHistory() {
        history_ = historyManager_.undo(historyGeneration_);
        return history_;
    }

    LadderHistory nextRedoHistory() {
        history_ = historyManager_.redo(historyGeneration_);
        return history_;
    }

    LadderHistory startHistory(LadderCommandType type) {
        history_ = new LadderHistory(type);
        return history_;
    }

    void pushCurrentHistoryDirectly() {
        historyManager_.push(history_, historyGeneration_);
    }

    void addChangedGridPane(LadderGridPane gridPane) {
        if (gridPane != null) {
            blockChangingGridPane_.add(gridPane);
        }
    }

    void markBlockEditing(LadderGridPane gridPane) {
        if (gridPane != null) {
            if (isBlockChanging_) {
                blockChangingGridPane_.add(gridPane);
            } else {
                gridPane.setEditing(true);
            }
        }
    }

    boolean blockChangeStart() {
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

    boolean blockChangeOriginal(Ladder ladder, LadderGrid grid) {
        if (!isDisableHistory_ && isBlockChanging_) {
            if (history_.getOriginal() == null) {
                history_.setOriginal(new LadderJsonLadder(ladder.getIdx(), grid.getColumnIndex(), grid.getRowIndex()));
            }
            history_.getOriginal().addBlock(LadderSnapshotCodec.backupBlock(grid));
            return true;
        }
        return false;
    }

    boolean blockChangeRevised(Ladder ladder, LadderGrid grid) {
        if (!isDisableHistory_ && isBlockChanging_) {
            if (history_.getRevised() == null) {
                history_.setRevised(new LadderJsonLadder(ladder.getIdx(), grid.getColumnIndex(), grid.getRowIndex()));
            }
            history_.getRevised().addBlock(LadderSnapshotCodec.backupBlock(grid));
            return true;
        }
        return false;
    }

    boolean blockChangeEnd(int column, int row) {
        if (!isDisableHistory_ && isBlockChanging_) {
            isBlockChanging_ = false;

            if (history_.getOriginal() != null) {
                if ((history_.getOriginal().getBlocks() != null) && !history_.getOriginal().getBlocks().isEmpty()) {
                    history_.getOriginal().sortBlocks(column, row);
                } else {
                    history_.setOriginal(null);
                }
            }

            if (history_.getRevised() != null) {
                if ((history_.getRevised().getBlocks() != null) && !history_.getRevised().getBlocks().isEmpty()) {
                    history_.getRevised().sortBlocks(column, row);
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

    LadderJsonLadder jsonLadderAt(Ladder ladder, LadderGrid grid) {
        return new LadderJsonLadder(ladder.getIdx(), grid.getColumnIndex(), grid.getRowIndex());
    }

    void startBlockChange(LadderJsonLadder jsonLadder, LadderGrid... grids) {
        history_ = new LadderHistory(LadderCommandType.BLOCK_CHANGE);
        history_.setOriginal(jsonLadder);
        for (LadderGrid grid : grids) {
            history_.getOriginal().addBlock(LadderSnapshotCodec.backupBlock(grid));
        }
    }

    void finishBlockChange(LadderJsonLadder jsonLadder, LadderGrid... grids) {
        history_.setRevised(jsonLadder);
        for (LadderGrid grid : grids) {
            history_.getRevised().addBlock(LadderSnapshotCodec.backupBlock(grid));
        }
        pushHistory();
    }

    void pushHistory() {
        if (checkDelta()) {
            historyManager_.push(history_, historyGeneration_);
        }
    }

    boolean checkDelta() {
        if ((history_.getOriginal() != null) || (history_.getRevised() != null)) {
            if ((history_.getOriginal() != null) && (history_.getRevised() != null)) {
                return !gson_.toJson(history_.getOriginal()).equals(gson_.toJson(history_.getRevised()));
            }
            return true;
        }
        return false;
    }

    void writeLog(final String msg, final boolean err) {
        Console.write(LadderCommand.class.getName(), msg, err);
        if (err && (ladders_ != null)) {
            ladders_.reportError(msg);
        }
    }
}
