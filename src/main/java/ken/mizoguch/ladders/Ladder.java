/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.scene.control.TreeTableView;

/**
 * Facade representing a single ladder program sheet: grid storage, topology compilation
 * via {@link LadderConnector}, and PLC scan execution via {@link LadderScanRunner}.
 *
 * @author mizoguch-ken
 */
public class Ladder {

    private final List<LadderGrid> ladderGrids_;
    private final List<LadderGrid> inGrids_;
    private final List<LadderGrid> outGrids_;
    private final LadderBlueprintLayout blueprintLayout_;
    private final LadderExecutionState state_;
    private int column_, row_;
    private int idx_;
    private String name_;

    /**
     *
     * @param idx
     * @param name
     * @param gridColumn
     * @param gridRow
     */
    static void validateDimensions(int column, int row) {
        if ((column <= 0) || (row <= 0)) {
            throw new IllegalArgumentException(
                    "Ladder dimensions must be positive: column=" + column + ", row=" + row);
        }
        if (((long) column * (long) row) > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                    "Ladder dimensions overflow array capacity: column=" + column + ", row=" + row);
        }
    }

    public Ladder(int idx, String name, int gridColumn, int gridRow) {
        validateDimensions(gridColumn, gridRow);
        ladderGrids_ = new ArrayList<>();
        inGrids_ = new ArrayList<>();
        outGrids_ = new ArrayList<>();
        blueprintLayout_ = new LadderBlueprintLayout();

        column_ = gridColumn;
        row_ = gridRow;
        state_ = new LadderExecutionState(column_, row_);
        idx_ = idx;
        name_ = name;
    }

    void setErrorListener(Consumer<String> errorListener) {
        state_.errorListener_ = errorListener;
    }

    void setStructuredErrorListener(BiConsumer<String, LadderStatusTracker.ErrorLocation> listener) {
        state_.structuredErrorListener_ = listener;
    }

    List<LadderStatusTracker.ErrorLocation> getConnectErrorLocations() {
        return List.copyOf(state_.connectErrorLocations_);
    }

    LadderBlueprintLayout getBlueprintLayout() {
        return blueprintLayout_;
    }

    /**
     *
     * @return
     */
    public Ladder copy() {
        Ladder ladder = new Ladder(idx_, name_, column_, row_);
        ladder.state_.copyErrorListenersFrom(state_);
        for (int index = 0, size = ladderGrids_.size(); index < size; index++) {
            ladder.getLadderGrids().add(ladderGrids_.get(index).copy());
        }
        ladder.connectGrids();
        ladder.getBlueprintLayout().copyFrom(blueprintLayout_);
        return ladder;
    }

    /**
     *
     * @param grid
     */
    public void removeLadderGrid(LadderGrid grid) {
        ladderGrids_.remove(grid);
    }

    /**
     *
     * @param grid
     */
    public void addLadderGrid(LadderGrid grid) {
        ladderGrids_.add(grid);
    }

    /**
     *
     * @return
     */
    public List<LadderGrid> getLadderGrids() {
        return ladderGrids_;
    }

    /**
     *
     * @return
     */
    public List<LadderGrid> getInGrids() {
        return inGrids_;
    }

    /**
     *
     * @param inGrids
     */
    public void setInGrids(List<LadderGrid> inGrids) {
        inGrids_.clear();
        for (int index = 0, size = inGrids.size(); index < size; index++) {
            inGrids_.add(inGrids.get(index));
        }
    }

    /**
     *
     * @return
     */
    public List<LadderGrid> getOutGrids() {
        return outGrids_;
    }

    /**
     *
     * @param OutGrids
     */
    public void setOutGrids(List<LadderGrid> OutGrids) {
        outGrids_.clear();
        for (int index = 0, size = OutGrids.size(); index < size; index++) {
            outGrids_.add(OutGrids.get(index));
        }
    }

    /**
     *
     * @return
     */
    public int getColumn() {
        return column_;
    }

    /**
     *
     * @param column
     */
    public void setColumn(int column) {
        validateDimensions(column, row_);
        if (column_ != column) {
            column_ = column;
            state_.resize(column_, row_);
        }
    }

    /**
     *
     * @return
     */
    public int getRow() {
        return row_;
    }

    /**
     *
     * @param row
     */
    public void setRow(int row) {
        validateDimensions(column_, row);
        if (row_ != row) {
            row_ = row;
            state_.resize(column_, row_);
        }
    }

    /**
     *
     * @return
     */
    public int getIdx() {
        return idx_;
    }

    /**
     *
     * @param idx
     */
    public void setIdx(int idx) {
        idx_ = idx;
    }

    /**
     *
     * @return
     */
    public String getName() {
        return name_;
    }

    /**
     *
     * @param name
     */
    public void setName(String name) {
        name_ = name;
    }

    /**
     *
     * @param address
     * @param comment
     */
    public void setComments(String address, String comment) {
        for (int index = 0, size = ladderGrids_.size(); index < size; index++) {
            LadderGrid grid = ladderGrids_.get(index);
            if (address.equals(grid.getAddress())) {
                grid.setComment(comment);
            }
        }
    }

    /**
     *
     */
    public void connectGrids() {
        LadderConnector.connectGrids(this);
    }

    /**
     *
     * @param ioMap
     * @param ioTreeTable
     * @return
     */
    public boolean connectLadder(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable) {
        return LadderConnector.connectLadder(this, state_, ioMap, ioTreeTable);
    }

    /**
     *
     * @param ioMap
     * @param cycleTime
     */
    public void run(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, long cycleTime) {
        run(ioMap, cycleTime, true);
    }

    public void run(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, long cycleTime,
            boolean scriptEnable) {
        LadderScanRunner.run(this, state_, ioMap, cycleTime, scriptEnable);
    }

    static String offsetAddress(String base, int offset) {
        if ((base == null) || base.isEmpty()) {
            return "";
        }
        if (offset == 0) {
            return base;
        }
        int split = base.length();
        while ((split > 0) && Character.isDigit(base.charAt(split - 1))) {
            split--;
        }
        if (split == base.length()) {
            return base + Math.max(0, offset);
        }
        String prefix = base.substring(0, split);
        String digits = base.substring(split);
        try {
            long num = Long.parseLong(digits);
            long next = Math.max(0L, num + offset);
            String nextStr = Long.toString(next);
            if (nextStr.length() < digits.length()) {
                return prefix + "0".repeat(digits.length() - nextStr.length()) + nextStr;
            }
            return prefix + nextStr;
        } catch (NumberFormatException ex) {
            return base + Math.max(0, offset);
        }
    }

    /**
     *
     * @param column
     * @param row
     * @return
     */
    public LadderGrid findGrid(int column, int row) {
        int size = ladderGrids_.size();
        if ((column >= 0) && (column < column_) && (row >= 0)) {
            int index = column + (row * column_);
            if ((index >= 0) && (index < size)) {
                LadderGrid grid = ladderGrids_.get(index);
                if ((grid.getColumnIndex() == column) && (grid.getRowIndex() == row)) {
                    return grid;
                }
            }
        }
        for (int index = 0; index < size; index++) {
            LadderGrid grid = ladderGrids_.get(index);
            if ((grid.getColumnIndex() == column) && (grid.getRowIndex() == row)) {
                return grid;
            }
        }
        return null;
    }

    /**
     *
     * @param grid
     * @return
     */
    public boolean checkGridOut(LadderGrid grid) {
        while (grid != null) {
            LadderGrid rgrid = grid.getRightLadderGrid();
            if ((rgrid != null) && rgrid.isVertical() && rgrid.isVerticalOr()) {
                return false;
            }
            if (grid.getBlock().isContact()) {
                return false;
            }
            grid = rgrid;
        }
        return true;
    }

    int blockIndex(LadderGrid grid) {
        return grid.getColumnIndex() + (grid.getRowIndex() * column_);
    }

    int addressIndex(String address) {
        if ((address != null) && address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
            return idx_;
        }
        return LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
    }
}
