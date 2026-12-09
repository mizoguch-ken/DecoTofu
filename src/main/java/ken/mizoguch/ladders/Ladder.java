/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.collections.ObservableList;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableView;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;

/**
 *
 * @author mizoguch-ken
 */
public class Ladder {

    private static final int MAX_JUMPS_PER_SCAN = 1024;
    private static final int MAX_BLOCK_LEN = 1024;
    private static final int MAX_PREREGISTER_LEN = 256;
    private static final int MAX_CALL_DEPTH = 32;
    private static final int MAX_LOOP_DEPTH = 32;
    private static final int MAX_FOR_ITERATIONS = 1024;
    private static final int MAX_LOOP_ITERS_PER_SCAN = 4096;

    private final List<LadderGrid> ladderGrids_;
    private final List<LadderGrid> inGrids_;
    private final List<LadderGrid> outGrids_;
    private final Map<Integer, List<LadderGrid>> inConnectGrids_;
    private final Map<Integer, List<LadderGrid>> outConnectGrids_;
    private LadderGrid[][] outConnectGridArray_;
    private final Map<String, Integer> labelIndexMap_;
    private final Map<String, Integer> sbrIndexMap_;
    private final Map<Integer, Integer> sbrToRetMap_;
    private final Map<Integer, Integer> forToNextMap_;
    private final List<String> mcZones_;
    private final List<Boolean> mcStates_;

    private int[] connectNumbers_;
    private int[] runConnectNumbers_;
    private boolean[] prevRungEdge_;
    private long scanCount_;
    private long elapsedTimeNs_;
    /**
     * addresses whose io is not registered in the io map : every address is reported
     * only once, so that the cycle does not write a message at every cycle
     */
    private final Set<String> runIoErrorSet_;
    private final Set<String> runDivZeroErrorSet_;
    private final Set<LadderIo> writtenIoThisScan_;
    private final List<LadderStatusTracker.ErrorLocation> connectErrorLocations_;
    private final LadderBlueprintLayout blueprintLayout_;
    private int column_, row_;
    private int idx_;
    private String name_;
    private boolean isConnectFailed_;
    private volatile Consumer<String> errorListener_;
    private volatile BiConsumer<String, LadderStatusTracker.ErrorLocation> structuredErrorListener_;

    /**
     *
     * @param idx
     * @param name
     * @param gridColumn
     * @param gridRow
     */
    public Ladder(int idx, String name, int gridColumn, int gridRow) {
        ladderGrids_ = new ArrayList<>();
        inGrids_ = new ArrayList<>();
        outGrids_ = new ArrayList<>();
        inConnectGrids_ = new HashMap<>();
        outConnectGrids_ = new HashMap<>();
        outConnectGridArray_ = new LadderGrid[0][];
        labelIndexMap_ = new HashMap<>();
        sbrIndexMap_ = new HashMap<>();
        sbrToRetMap_ = new HashMap<>();
        forToNextMap_ = new HashMap<>();
        mcZones_ = new ArrayList<>();
        mcStates_ = new ArrayList<>();
        runIoErrorSet_ = new HashSet<>();
        runDivZeroErrorSet_ = new HashSet<>();
        writtenIoThisScan_ = Collections.newSetFromMap(new IdentityHashMap<>());
        connectErrorLocations_ = new ArrayList<>();
        blueprintLayout_ = new LadderBlueprintLayout();

        column_ = gridColumn;
        row_ = gridRow;
        connectNumbers_ = new int[column_ * row_];
        runConnectNumbers_ = new int[column_ * row_];
        prevRungEdge_ = new boolean[column_ * row_];
        scanCount_ = 0L;
        elapsedTimeNs_ = 0L;

        idx_ = idx;
        name_ = name;
        isConnectFailed_ = false;
        errorListener_ = null;
        structuredErrorListener_ = null;
    }

    void setErrorListener(Consumer<String> errorListener) {
        errorListener_ = errorListener;
    }

    void setStructuredErrorListener(BiConsumer<String, LadderStatusTracker.ErrorLocation> listener) {
        structuredErrorListener_ = listener;
    }

    List<LadderStatusTracker.ErrorLocation> getConnectErrorLocations() {
        return List.copyOf(connectErrorLocations_);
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
        int index, size;

        ladder.setErrorListener(errorListener_);
        ladder.setStructuredErrorListener(structuredErrorListener_);
        for (index = 0, size = ladderGrids_.size(); index < size; index++) {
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
        int index, size;

        inGrids_.clear();
        for (index = 0, size = inGrids.size(); index < size; index++) {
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
        int index, size;

        outGrids_.clear();
        for (index = 0, size = OutGrids.size(); index < size; index++) {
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
        if (column_ != column) {
            column_ = column;
            connectNumbers_ = new int[column_ * row_];
            runConnectNumbers_ = new int[column_ * row_];
            prevRungEdge_ = new boolean[column_ * row_];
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
        if (row_ != row) {
            row_ = row;
            connectNumbers_ = new int[column_ * row_];
            runConnectNumbers_ = new int[column_ * row_];
            prevRungEdge_ = new boolean[column_ * row_];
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
        LadderGrid grid;
        int index, size;

        for (index = 0, size = ladderGrids_.size(); index < size; index++) {
            grid = ladderGrids_.get(index);
            if (address.equals(grid.getAddress())) {
                grid.setComment(comment);
            }
        }
    }

    /**
     *
     */
    public void connectGrids() {
        LadderGrid[] gridUps = new LadderGrid[column_];
        LadderGrid grid, gridLeft;
        int columnIndex, columnSize, rowIndex, rowSize;

        for (rowIndex = 1, rowSize = row_; rowIndex < rowSize; rowIndex++) {
            gridLeft = null;
            for (columnIndex = 1, columnSize = column_; columnIndex < columnSize; columnIndex++) {
                grid = findGrid(columnIndex, rowIndex);
                grid.setLeftLadderGrid(gridLeft);
                grid.setUpLadderGrid(gridUps[columnIndex]);
                if (gridLeft != null) {
                    gridLeft.setRightLadderGrid(grid);
                }
                if (gridUps[columnIndex] != null) {
                    gridUps[columnIndex].setDownLadderGrid(grid);
                }
                gridUps[columnIndex] = grid;
                gridLeft = grid;
            }
        }
    }

    /**
     *
     * @param ioMap
     * @param ioTreeTable
     * @return
     */
    public boolean connectLadder(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable) {
        LadderGrid grid = findGrid(1, 1);
        int connectNumberLast;

        Arrays.fill(connectNumbers_, 0);
        inGrids_.clear();
        outGrids_.clear();
        inConnectGrids_.clear();
        outConnectGrids_.clear();
        outConnectGridArray_ = new LadderGrid[0][];
        labelIndexMap_.clear();
        sbrIndexMap_.clear();
        sbrToRetMap_.clear();
        forToNextMap_.clear();
        runIoErrorSet_.clear();
        runDivZeroErrorSet_.clear();
        connectErrorLocations_.clear();
        isConnectFailed_ = false;

        connectNumberLast = 1;
        while (grid != null) {
            if (grid.getBlock() != LadderBlock.EMPTY) {
                if (connectNumbers_[blockIndex(grid)] == 0) {
                    connectNumberLast = connectRoute(ioMap, ioTreeTable, grid, 1, connectNumberLast);
                }
            }
            grid = grid.getDownLadderGrid();
        }
        outGrids_.sort((LadderGrid t, LadderGrid t1) -> {
            return Integer.compare(t.getRowIndex(), t1.getRowIndex());
        });
        List<Integer> sbrStack = new ArrayList<>();
        List<Integer> forStack = new ArrayList<>();
        for (int i = 0; i < outGrids_.size(); i++) {
            LadderGrid outGrid = outGrids_.get(i);
            LadderBlock b = outGrid.getBlock();
            String bAddr = outGrid.getAddress();
            if ((b == LadderBlock.LABEL) && (bAddr != null) && !bAddr.isEmpty()) {
                labelIndexMap_.putIfAbsent(bAddr, i);
            } else if (b == LadderBlock.SUBROUTINE) {
                if ((bAddr != null) && !bAddr.isEmpty()) {
                    sbrIndexMap_.putIfAbsent(bAddr, i);
                }
                while (!sbrStack.isEmpty()) {
                    int prevSbr = sbrStack.remove(sbrStack.size() - 1);
                    sbrToRetMap_.put(prevSbr, i - 1);
                }
                sbrStack.add(i);
            } else if ((b == LadderBlock.RETURN) && (outGrid.getInConnectNumber() <= 1)) {
                while (!sbrStack.isEmpty()) {
                    int prevSbr = sbrStack.remove(sbrStack.size() - 1);
                    sbrToRetMap_.put(prevSbr, i);
                }
            } else if (b == LadderBlock.FOR_LOOP) {
                forStack.add(i);
            } else if (b == LadderBlock.NEXT_LOOP) {
                if (!forStack.isEmpty()) {
                    int forIdx = forStack.remove(forStack.size() - 1);
                    forToNextMap_.put(forIdx, i);
                }
            }
        }
        while (!sbrStack.isEmpty()) {
            int prevSbr = sbrStack.remove(sbrStack.size() - 1);
            sbrToRetMap_.put(prevSbr, outGrids_.size() - 1);
        }

        outConnectGridArray_ = new LadderGrid[connectNumberLast + 1][];
        for (Map.Entry<Integer, List<LadderGrid>> entry : outConnectGrids_.entrySet()) {
            int connectNumber = entry.getKey();
            List<LadderGrid> grids = entry.getValue();
            if ((connectNumber >= 0) && (connectNumber < outConnectGridArray_.length) && (grids != null)) {
                outConnectGridArray_[connectNumber] = grids.toArray(new LadderGrid[0]);
            }
        }
        detectConnectCycles();

        runConnectNumbers_ = new int[column_ * row_];
        prevRungEdge_ = new boolean[column_ * row_];
        scanCount_ = 0L;
        elapsedTimeNs_ = 0L;
        return !isConnectFailed_;
    }

    private void detectConnectCycles() {
        int[] color = new int[column_ * row_];
        for (LadderGrid g : outGrids_) {
            detectCycleFrom(g, color);
        }
        for (List<LadderGrid> list : outConnectGrids_.values()) {
            if (list != null) {
                for (LadderGrid g : list) {
                    detectCycleFrom(g, color);
                }
            }
        }
    }

    private void detectCycleFrom(LadderGrid grid, int[] color) {
        if (grid == null) {
            return;
        }
        int idx = blockIndex(grid);
        if (color[idx] == 2) {
            return;
        }
        if (color[idx] == 1) {
            writeCycleError(grid);
            return;
        }
        color[idx] = 1;
        int connectNumber = grid.getInConnectNumber();
        if ((connectNumber > 1) && (connectNumber < outConnectGridArray_.length)) {
            LadderGrid[] upstreams = outConnectGridArray_[connectNumber];
            if (upstreams != null) {
                for (LadderGrid upstream : upstreams) {
                    int upIdx = blockIndex(upstream);
                    if (color[upIdx] == 1) {
                        writeCycleError(upstream);
                    } else if (color[upIdx] == 0) {
                        detectCycleFrom(upstream, color);
                    }
                }
            }
        }
        color[idx] = 2;
    }

    private int connectRoute(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, LadderGrid grid, int connectNumber, int connectNumberLast) {
        LadderGrid lgrid, ugrid, rgrid, dgrid;
        String address;

        if (grid != null) {
            lgrid = grid.getLeftLadderGrid();
            ugrid = grid.getUpLadderGrid();
            rgrid = grid.getRightLadderGrid();
            dgrid = grid.getDownLadderGrid();

            if (connectNumbers_[blockIndex(grid)] == 0) {
                LadderBlock block = grid.getBlock();
                if ((block != null) && (block != LadderBlock.EMPTY) && (block != LadderBlock.CONTENTS)
                        && (block != LadderBlock.BLOCK_COMMENT) && (block != LadderBlock.CONNECT_LINE)) {
                    boolean valid = true;
                    if (block.usesIoAddress()) {
                        address = grid.getAddress();
                        if ((address != null) && !address.isEmpty() && !LadderNumber.isNumber(address)) {
                            registerIo(ioMap, ioTreeTable, addressIndex(address), address);
                        } else {
                            writeNumericAddressError(grid);
                            valid = false;
                        }
                    } else if (block.hasAddress()) {
                        address = grid.getAddress();
                        if ((address == null) || address.isEmpty() || LadderNumber.isNumber(address)) {
                            writeNumericAddressError(grid);
                            valid = false;
                        }
                    }
                    if (valid) {
                        int ops = Math.min(block.operandCount(), grid.getBlockFunctions().length);
                        for (int op = 0; op < ops; op++) {
                            if (block.requiresAddressOperand(op) && grid.getBlockFunctions()[op].isNumber()) {
                                writeNumericAddressError(grid);
                            } else {
                                registerFunctionIo(ioMap, ioTreeTable, grid, op);
                            }
                        }
                        preRegisterRangeIos(ioMap, ioTreeTable, grid, block);
                        grid.setInConnectNumber(connectNumber);
                        grid.setOutConnectNumber(0);
                        if (block.isContact()) {
                            inGrids_.add(grid);
                        } else {
                            outGrids_.add(grid);
                        }
                        inConnectGrids_.putIfAbsent(connectNumber, new ArrayList<>());
                        inConnectGrids_.get(connectNumber).add(grid);
                    }
                }
                connectNumbers_[blockIndex(grid)] = connectNumber;
            } else {
                writeConnectError(grid);
            }

            if (lgrid != null) {
                if (lgrid.getBlock() == LadderBlock.CONNECT_LINE) {
                    if (connectNumbers_[blockIndex(lgrid)] == 0) {
                        connectNumberLast = connectRoute(ioMap, ioTreeTable, lgrid, connectNumber,
                                connectNumberLast);
                    } else if (connectNumbers_[blockIndex(lgrid)] != connectNumber) {
                        writeConnectError(grid, lgrid);
                    }
                }
            }

            if (ugrid != null) {
                if (grid.isVertical()) {
                    if (connectNumbers_[blockIndex(ugrid)] == 0) {
                        connectNumberLast = connectRoute(ioMap, ioTreeTable, ugrid, connectNumber, connectNumberLast);
                    } else if (connectNumbers_[blockIndex(ugrid)] != connectNumber) {
                        writeConnectError(grid, ugrid);
                    }
                }
            }

            if (rgrid != null) {
                if (grid.getBlock() == LadderBlock.CONNECT_LINE) {
                    if (connectNumbers_[blockIndex(rgrid)] == 0) {
                        connectNumberLast = connectRoute(ioMap, ioTreeTable, rgrid, connectNumber,
                                connectNumberLast);
                    } else if (connectNumbers_[blockIndex(rgrid)] != connectNumber) {
                        writeConnectError(grid, rgrid);
                    }
                } else if (grid.getBlock().isContact()) {
                    if (connectNumbers_[blockIndex(rgrid)] == 0) {
                        grid.setOutConnectNumber(connectNumberLast + 1);
                        outConnectGrids_.putIfAbsent(connectNumberLast + 1, new ArrayList<>());
                        outConnectGrids_.get(connectNumberLast + 1).add(grid);
                        connectNumberLast = connectRoute(ioMap, ioTreeTable, rgrid, connectNumberLast + 1,
                                connectNumberLast + 1);
                    } else if (grid.getOutConnectNumber() == 0) {
                        int targetConnect = connectNumbers_[blockIndex(rgrid)];
                        if (targetConnect == connectNumber) {
                            writeConnectError(grid, rgrid);
                        } else {
                            grid.setOutConnectNumber(targetConnect);
                            outConnectGrids_.putIfAbsent(targetConnect, new ArrayList<>());
                            outConnectGrids_.get(targetConnect).add(grid);
                        }
                    }
                }
            }

            if (dgrid != null) {
                if (grid.isVerticalOr()) {
                    if (connectNumbers_[blockIndex(dgrid)] == 0) {
                        connectNumberLast = connectRoute(ioMap, ioTreeTable, dgrid, connectNumber, connectNumberLast);
                    } else if (connectNumbers_[blockIndex(dgrid)] != connectNumber) {
                        writeConnectError(grid, dgrid);
                    }
                }
            }
        }
        return connectNumberLast;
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
        LadderGrid grid;
        LadderIo io;
        int idx, index, size;
        boolean mcActive = true;
        int jumpCount = 0;
        boolean endedEarly = false;
        int endedRow = -1;

        scanCount_++;
        Arrays.fill(runConnectNumbers_, 0);
        boolean[] visitedInScan = new boolean[column_ * row_];
        writtenIoThisScan_.clear();
        mcZones_.clear();
        mcStates_.clear();
        int[] callReturnStack = new int[MAX_CALL_DEPTH];
        int callDepth = 0;
        int callCount = 0;
        int[] loopForIdx = new int[MAX_LOOP_DEPTH];
        int[] loopNextIdx = new int[MAX_LOOP_DEPTH];
        int[] loopCur = new int[MAX_LOOP_DEPTH];
        int[] loopLimit = new int[MAX_LOOP_DEPTH];
        LadderIo[] loopIo = new LadderIo[MAX_LOOP_DEPTH];
        int loopDepth = 0;
        int loopIters = 0;

        for (index = 0, size = outGrids_.size(); index < size; index++) {
            grid = outGrids_.get(index);
            LadderBlock block = grid.getBlock();
            int gBidx = blockIndex(grid);
            visitedInScan[gBidx] = true;

            if (block == LadderBlock.MASTER_CONTROL_RESET) {
                mcActive = popMcZone(grid.getAddress());
                runConnectNumbers_[gBidx] = mcActive ? 1 : -1;
                continue;
            }
            if ((block == LadderBlock.LABEL) || (block == LadderBlock.NOP)) {
                runConnectNumbers_[gBidx] = mcActive ? 1 : -1;
                continue;
            }
            if (block == LadderBlock.JUMP) {
                if (mcActive && runRouteBegin(ioMap, grid)) {
                    Integer target = (grid.getAddress() != null) ? labelIndexMap_.get(grid.getAddress()) : null;
                    if ((target != null) && (jumpCount < MAX_JUMPS_PER_SCAN)) {
                        jumpCount++;
                        if (target <= index) {
                            markAndClearContactCache(visitedInScan);
                        }
                        runConnectNumbers_[gBidx] = 1;
                        index = target;
                        continue;
                    }
                }
                runConnectNumbers_[gBidx] = -1;
                continue;
            }
            if (block == LadderBlock.CALL) {
                if (mcActive && runRouteBegin(ioMap, grid)) {
                    String callAddr = grid.getAddress();
                    Integer target = (callAddr != null) ? sbrIndexMap_.get(callAddr) : null;
                    if ((target == null) && (callAddr != null)) {
                        target = labelIndexMap_.get(callAddr);
                    }
                    if ((target != null) && (callDepth < MAX_CALL_DEPTH) && (callCount < MAX_LOOP_ITERS_PER_SCAN)) {
                        callCount++;
                        callReturnStack[callDepth++] = index;
                        markAndClearContactCache(visitedInScan);
                        runConnectNumbers_[gBidx] = 1;
                        index = target;
                        continue;
                    }
                }
                runConnectNumbers_[gBidx] = -1;
                continue;
            }
            if (block == LadderBlock.SUBROUTINE) {
                if (callDepth > 0) {
                    markAndClearContactCache(visitedInScan);
                    index = callReturnStack[--callDepth];
                    continue;
                }
                runConnectNumbers_[gBidx] = mcActive ? 1 : -1;
                index = sbrToRetMap_.getOrDefault(index, size - 1);
                continue;
            }
            if (block == LadderBlock.RETURN) {
                if (mcActive && runRouteBegin(ioMap, grid)) {
                    runConnectNumbers_[gBidx] = 1;
                    if (callDepth > 0) {
                        markAndClearContactCache(visitedInScan);
                        index = callReturnStack[--callDepth];
                        continue;
                    }
                } else {
                    runConnectNumbers_[gBidx] = -1;
                }
                continue;
            }
            if (block == LadderBlock.NEXT_LOOP) {
                if (loopDepth > 0) {
                    if (mcActive && (loopIters < MAX_LOOP_ITERS_PER_SCAN)) {
                        loopIters++;
                        int top = loopDepth - 1;
                        loopCur[top]++;
                        if (loopCur[top] < loopLimit[top]) {
                            if (loopIo[top] != null) {
                                loopIo[top].setValue(loopCur[top]);
                                writtenIoThisScan_.add(loopIo[top]);
                            }
                            markAndClearContactCache(visitedInScan);
                            runConnectNumbers_[gBidx] = 1;
                            index = loopForIdx[top];
                            continue;
                        }
                    }
                    loopDepth--;
                    runConnectNumbers_[gBidx] = mcActive ? 1 : -1;
                } else {
                    runConnectNumbers_[gBidx] = -1;
                }
                continue;
            }
            if (block == LadderBlock.BREAK_LOOP) {
                if (mcActive && runRouteBegin(ioMap, grid)) {
                    runConnectNumbers_[gBidx] = 1;
                    if (loopDepth > 0) {
                        int top = loopDepth - 1;
                        int nextIdx = loopNextIdx[top];
                        loopDepth--;
                        markAndClearContactCache(visitedInScan);
                        index = nextIdx;
                        continue;
                    }
                } else {
                    runConnectNumbers_[gBidx] = -1;
                }
                continue;
            }
            if (block == LadderBlock.END) {
                if (mcActive && runRouteBegin(ioMap, grid)) {
                    runConnectNumbers_[gBidx] = 1;
                    endedEarly = true;
                    endedRow = grid.getRowIndex();
                    break;
                }
                runConnectNumbers_[gBidx] = -1;
                continue;
            }

            idx = addressIndex(grid.getAddress());

            if (!checkRunIo(ioMap, idx, grid)) {
                // the io of the block is not registered : the block is only ignored, the
                // other blocks of the ladder are run
                runConnectNumbers_[gBidx] = -1;
                if (block == LadderBlock.MASTER_CONTROL) {
                    mcZones_.add((grid.getAddress() != null) ? grid.getAddress() : "");
                    mcStates_.add(Boolean.FALSE);
                    mcActive = false;
                } else if (block == LadderBlock.FOR_LOOP) {
                    Integer nextIdx = forToNextMap_.get(index);
                    if (nextIdx != null) {
                        index = nextIdx;
                    }
                }
                continue;
            }

            // the io of the block is looked up only once : every case of the block uses it
            io = ioMap.get(idx).get(grid.getAddress());
            boolean rungOn = mcActive && runRouteBegin(ioMap, grid);

            if (block == LadderBlock.MASTER_CONTROL) {
                io.setValue(rungOn ? 1.0 : 0.0);
                writtenIoThisScan_.add(io);
                runConnectNumbers_[gBidx] = rungOn ? 1 : -1;
                mcZones_.add(grid.getAddress());
                mcStates_.add(rungOn);
                mcActive = mcActive && rungOn;
                continue;
            }
            if (block == LadderBlock.FOR_LOOP) {
                Integer nextIdx = forToNextMap_.get(index);
                double rawLimit = functionValue(ioMap, grid, 0);
                int limit = Double.isFinite(rawLimit)
                        ? Math.max(0, Math.min((int) rawLimit, MAX_FOR_ITERATIONS))
                        : 0;
                if (rungOn && (limit > 0) && (nextIdx != null) && (loopDepth < MAX_LOOP_DEPTH)) {
                    loopForIdx[loopDepth] = index;
                    loopNextIdx[loopDepth] = nextIdx;
                    loopCur[loopDepth] = 0;
                    loopLimit[loopDepth] = limit;
                    loopIo[loopDepth] = io;
                    loopDepth++;
                    io.setValue(0.0);
                    writtenIoThisScan_.add(io);
                    markAndClearContactCache(visitedInScan);
                    runConnectNumbers_[gBidx] = 1;
                } else {
                    io.setValue(0.0);
                    writtenIoThisScan_.add(io);
                    runConnectNumbers_[gBidx] = -1;
                    if (nextIdx != null) {
                        index = nextIdx;
                    }
                }
                continue;
            }

            if (rungOn) {
                switch (block) {
                    case OUT -> {
                        io.setValue(1);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case OUT_NOT -> {
                        io.setValueNot(0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case OUT_RISING -> {
                        io.setValueRising(1);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case OUT_RISING_NOT -> {
                        io.setValueRisingNot(0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case OUT_FALLING -> {
                        io.setValueFalling(1);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case OUT_FALLING_NOT -> {
                        io.setValueFallingNot(0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SET -> {
                        io.setValue(1);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case RESET -> {
                        io.resetValue();
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ALTERNATE -> {
                        io.setValue(io.isLd() ? 0.0 : 1.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SR_LATCH -> {
                        io.setValue(1);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case RS_LATCH -> {
                        io.setValue((functionValue(ioMap, grid, 0) != 0.0) ? 0.0 : 1.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case BIT_SET -> {
                        double curVal = io.getValue();
                        long curBits = Double.isFinite(curVal) ? (long) curVal : 0L;
                        double bitVal = functionValue(ioMap, grid, 0);
                        if (Double.isFinite(bitVal)) {
                            long bit = (long) bitVal;
                            if ((bit >= 0L) && (bit < 64L)) {
                                curBits |= (1L << bit);
                            }
                        }
                        io.setValue(curBits);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case BIT_RESET -> {
                        double curVal = io.getValue();
                        long curBits = Double.isFinite(curVal) ? (long) curVal : 0L;
                        double bitVal = functionValue(ioMap, grid, 0);
                        if (Double.isFinite(bitVal)) {
                            long bit = (long) bitVal;
                            if ((bit >= 0L) && (bit < 64L)) {
                                curBits &= ~(1L << bit);
                            }
                        }
                        io.setValue(curBits);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case BIT_INVERT -> {
                        double curVal = io.getValue();
                        long curBits = Double.isFinite(curVal) ? (long) curVal : 0L;
                        double bitVal = functionValue(ioMap, grid, 0);
                        if (Double.isFinite(bitVal)) {
                            long bit = (long) bitVal;
                            if ((bit >= 0L) && (bit < 64L)) {
                                curBits ^= (1L << bit);
                            }
                        }
                        io.setValue(curBits);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case INCREMENT -> {
                        double cur = io.getValue();
                        io.setValue(Double.isFinite(cur) ? (cur + 1.0) : 1.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case DECREMENT -> {
                        double cur = io.getValue();
                        io.setValue(Double.isFinite(cur) ? (cur - 1.0) : -1.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case AND_BITS -> {
                        io.setValue(
                                (long) functionValue(ioMap, grid, 0)
                                        & (long) functionValue(ioMap, grid, 1));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case OR_BITS -> {
                        io.setValue(
                                (long) functionValue(ioMap, grid, 0)
                                        | (long) functionValue(ioMap, grid, 1));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case XOR_BITS -> {
                        io.setValue(
                                (long) functionValue(ioMap, grid, 0)
                                        ^ (long) functionValue(ioMap, grid, 1));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case NOT_BITS -> {
                        io.setValue(~(long) functionValue(ioMap, grid, 0));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ABSOLUTE -> {
                        io.setValue(Math.abs(finiteOrZero(functionValue(ioMap, grid, 0))));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case NEGATE -> {
                        double res = finiteOrZero(-functionValue(ioMap, grid, 0));
                        io.setValue((res == 0.0) ? 0.0 : res);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SQRT -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue((v >= 0.0) ? finiteOrZero(Math.sqrt(v)) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case POWER -> {
                        io.setValue(finiteOrZero(
                                Math.pow(functionValue(ioMap, grid, 0), functionValue(ioMap, grid, 1))));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ADDITION -> {
                        io.setValue(
                                functionValue(ioMap, grid, 0) + functionValue(ioMap, grid, 1));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SUBTRACTION -> {
                        io.setValue(
                                functionValue(ioMap, grid, 0) - functionValue(ioMap, grid, 1));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case MULTIPLICATION -> {
                        io.setValue(
                                functionValue(ioMap, grid, 0) * functionValue(ioMap, grid, 1));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case DIVISION -> {
                        double divisor = functionValue(ioMap, grid, 1);
                        if ((divisor == 0.0) || !Double.isFinite(divisor)) {
                            io.setValue(0.0);
                            writeDivZeroError(grid);
                        } else {
                            io.setValue(functionValue(ioMap, grid, 0) / divisor);
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case MODULO -> {
                        double divisor = functionValue(ioMap, grid, 1);
                        if ((divisor == 0.0) || !Double.isFinite(divisor)) {
                            io.setValue(0.0);
                            writeDivZeroError(grid);
                        } else {
                            io.setValue(functionValue(ioMap, grid, 0) % divisor);
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case MINIMUM -> {
                        io.setValue(
                                Math.min(functionValue(ioMap, grid, 0), functionValue(ioMap, grid, 1)));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case MAXIMUM -> {
                        io.setValue(
                                Math.max(functionValue(ioMap, grid, 0), functionValue(ioMap, grid, 1)));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case AVERAGE -> {
                        io.setValue(
                                (functionValue(ioMap, grid, 0) + functionValue(ioMap, grid, 1))
                                        / 2.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SHIFT_LEFT_BITS -> {
                        long lhs = (long) functionValue(ioMap, grid, 0);
                        long shift = (long) functionValue(ioMap, grid, 1);
                        io.setValue(((shift < 0L) || (shift >= 64L)) ? 0L : (lhs << shift));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SHIFT_RIGHT_BITS -> {
                        long lhs = (long) functionValue(ioMap, grid, 0);
                        long shift = (long) functionValue(ioMap, grid, 1);
                        long res = (shift < 0L) ? 0L : ((shift >= 64L) ? ((lhs < 0L) ? -1L : 0L) : (lhs >> shift));
                        io.setValue(res);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SHIFT_RIGHT_UNSIGNED -> {
                        long lhs = ((long) functionValue(ioMap, grid, 0)) & 0xFFFFFFFFL;
                        long shift = (long) functionValue(ioMap, grid, 1);
                        io.setValue(((shift < 0L) || (shift >= 32L)) ? 0L : (lhs >>> shift));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ROTATE_LEFT -> {
                        int lhs = (int) (long) functionValue(ioMap, grid, 0);
                        int shift = (int) (long) functionValue(ioMap, grid, 1);
                        io.setValue(Integer.rotateLeft(lhs, shift) & 0xFFFFFFFFL);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ROTATE_RIGHT -> {
                        int lhs = (int) (long) functionValue(ioMap, grid, 0);
                        int shift = (int) (long) functionValue(ioMap, grid, 1);
                        io.setValue(Integer.rotateRight(lhs, shift) & 0xFFFFFFFFL);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SWAP_BYTES -> {
                        long v = ((long) functionValue(ioMap, grid, 0)) & 0xFFFFL;
                        io.setValue(((v & 0xFFL) << 8) | ((v >>> 8) & 0xFFL));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case BIT_COUNT -> {
                        io.setValue(Long.bitCount((long) functionValue(ioMap, grid, 0)));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case DECODE -> {
                        double nVal = functionValue(ioMap, grid, 0);
                        long n = Double.isFinite(nVal) ? (long) nVal : -1L;
                        io.setValue(((n >= 0L) && (n < 64L)) ? (double) (1L << n) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ENCODE -> {
                        double srcVal = functionValue(ioMap, grid, 0);
                        long src = Double.isFinite(srcVal) ? (long) srcVal : 0L;
                        io.setValue((src == 0L) ? -1.0 : (double) (63 - Long.numberOfLeadingZeros(src)));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SIGMOID -> {
                        io.setValue(
                                (Math.tanh(functionValue(ioMap, grid, 0)
                                        * functionValue(ioMap, grid, 1) / 2.0)
                                        + 1.0) / 2.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case EXP -> {
                        io.setValue(finiteOrZero(Math.exp(functionValue(ioMap, grid, 0))));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case LN -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue((Double.isFinite(v) && (v > 0.0)) ? finiteOrZero(Math.log(v)) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case LOG10 -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue((Double.isFinite(v) && (v > 0.0)) ? finiteOrZero(Math.log10(v)) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SIN -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue(Double.isFinite(v) ? finiteOrZero(Math.sin(v)) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case COS -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue(Double.isFinite(v) ? finiteOrZero(Math.cos(v)) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TAN -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue(Double.isFinite(v) ? finiteOrZero(Math.tan(v)) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ASIN -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue((Double.isFinite(v) && (v >= -1.0) && (v <= 1.0)) ? Math.asin(v) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ACOS -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue((Double.isFinite(v) && (v >= -1.0) && (v <= 1.0)) ? Math.acos(v) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ATAN -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue(Double.isFinite(v) ? Math.atan(v) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case RANDOM -> {
                        io.setValue(Math.random());
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TIMER -> {
                        io.setValueTimer(1, functionValue(ioMap, grid, 0), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TIMER_NOT -> {
                        io.setValueTimerNot(1, functionValue(ioMap, grid, 0), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TIMER_OFF -> {
                        io.setValueTimerOff(1, functionValue(ioMap, grid, 0), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TIMER_RETENTIVE -> {
                        io.setValueTimerRetentive(1, functionValue(ioMap, grid, 0), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TIMER_PULSE -> {
                        io.setValueTimerPulse(1, functionValue(ioMap, grid, 0), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TIMER_BLINK -> {
                        io.setValueTimerBlink(1, functionValue(ioMap, grid, 0),
                                functionValue(ioMap, grid, 1), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case COUNTER -> {
                        io.setValueCounter(1, functionValue(ioMap, grid, 0));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case COUNTER_NOT -> {
                        io.setValueCounterNot(1, functionValue(ioMap, grid, 0));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case COUNTER_DOWN -> {
                        io.setValueCounterDown(1.0, functionValue(ioMap, grid, 0),
                                functionValue(ioMap, grid, 1));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case COUNTER_UP_DOWN -> {
                        io.setValueCounterUpDown(1.0, functionValue(ioMap, grid, 0),
                                functionValue(ioMap, grid, 1));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case MOVE -> {
                        io.setValue(functionValue(ioMap, grid, 0));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case EXCHANGE -> {
                        String addr2 = grid.getBlockFunctions()[0].getAddress();
                        LadderIo io2 = ioMap.get(addressIndex(addr2)).get(addr2);
                        double v1 = io.getValue();
                        double v2 = io2.getValue();
                        if (io == io2) {
                            writtenIoThisScan_.add(io);
                        } else {
                            io.setValue(v2);
                            io2.setValue(v1);
                            writtenIoThisScan_.add(io);
                            writtenIoThisScan_.add(io2);
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SELECT -> {
                        double g = functionValue(ioMap, grid, 0);
                        double val = (Double.isFinite(g) && (g != 0.0))
                                ? functionValue(ioMap, grid, 2)
                                : functionValue(ioMap, grid, 1);
                        io.setValue(finiteOrZero(val));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case LIMIT -> {
                        double a = functionValue(ioMap, grid, 0);
                        double in = functionValue(ioMap, grid, 1);
                        double b = functionValue(ioMap, grid, 2);
                        double lo = Math.min(a, b);
                        double hi = Math.max(a, b);
                        double res = Math.max(lo, Math.min(hi, in));
                        io.setValue(finiteOrZero(res));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SCALE -> {
                        double in = functionValue(ioMap, grid, 0);
                        double inMax = functionValue(ioMap, grid, 1);
                        double outMax = functionValue(ioMap, grid, 2);
                        if ((inMax == 0.0) || !Double.isFinite(inMax)) {
                            io.setValue(0.0);
                            writeDivZeroError(grid);
                        } else {
                            io.setValue(finiteOrZero((in / inMax) * outMax));
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TO_BCD -> {
                        io.setValue(toBcd(functionValue(ioMap, grid, 0)));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case FROM_BCD -> {
                        io.setValue(fromBcd(functionValue(ioMap, grid, 0)));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TRUNC -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue(Double.isFinite(v) ? (double) (long) v : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ROUND -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue(Double.isFinite(v) ? (double) Math.round(v) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case FLOOR -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue(Double.isFinite(v) ? Math.floor(v) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case CEIL -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue(Double.isFinite(v) ? Math.ceil(v) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TO_DEG -> {
                        io.setValue(finiteOrZero(Math.toDegrees(functionValue(ioMap, grid, 0))));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TO_RAD -> {
                        io.setValue(finiteOrZero(Math.toRadians(functionValue(ioMap, grid, 0))));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case NAND_BITS -> {
                        io.setValue(~((long) functionValue(ioMap, grid, 0) & (long) functionValue(ioMap, grid, 1)));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case NOR_BITS -> {
                        io.setValue(~((long) functionValue(ioMap, grid, 0) | (long) functionValue(ioMap, grid, 1)));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case XNOR_BITS -> {
                        io.setValue(~((long) functionValue(ioMap, grid, 0) ^ (long) functionValue(ioMap, grid, 1)));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case BIT_REVERSE -> {
                        int val = (int) (long) functionValue(ioMap, grid, 0);
                        io.setValue(Integer.reverse(val) & 0xFFFFFFFFL);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SIGN -> {
                        double v = functionValue(ioMap, grid, 0);
                        io.setValue(Double.isFinite(v) ? Math.signum(v) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ATAN2 -> {
                        io.setValue(finiteOrZero(
                                Math.atan2(functionValue(ioMap, grid, 0), functionValue(ioMap, grid, 1))));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case HYPOT -> {
                        io.setValue(finiteOrZero(
                                Math.hypot(functionValue(ioMap, grid, 0), functionValue(ioMap, grid, 1))));
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TO_GRAY -> {
                        double raw = functionValue(ioMap, grid, 0);
                        long v = Double.isFinite(raw) ? (long) raw : -1L;
                        io.setValue((v >= 0L) ? (double) (v ^ (v >>> 1)) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case FROM_GRAY -> {
                        double raw = functionValue(ioMap, grid, 0);
                        long g = Double.isFinite(raw) ? (long) raw : -1L;
                        if (g < 0L) {
                            io.setValue(0.0);
                        } else {
                            for (int shift = 1; shift < 64; shift <<= 1) {
                                g ^= (g >>> shift);
                            }
                            io.setValue((double) g);
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case COMPARE_3WAY -> {
                        double a = functionValue(ioMap, grid, 0);
                        double b = functionValue(ioMap, grid, 1);
                        io.setValue((Double.isFinite(a) && Double.isFinite(b)) ? (double) Double.compare(a, b) : 0.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ZONE_COMPARE -> {
                        double in = functionValue(ioMap, grid, 0);
                        double a = functionValue(ioMap, grid, 1);
                        double b = functionValue(ioMap, grid, 2);
                        if (Double.isFinite(in) && Double.isFinite(a) && Double.isFinite(b)) {
                            double lo = Math.min(a, b);
                            double hi = Math.max(a, b);
                            io.setValue((in < lo) ? -1.0 : ((in > hi) ? 1.0 : 0.0));
                        } else {
                            io.setValue(0.0);
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case BLOCK_MOVE -> {
                        String srcBase = grid.getBlockFunctions()[0].getAddress();
                        int len = clampBlockLength(functionValue(ioMap, grid, 1), MAX_BLOCK_LEN);
                        double[] buf = new double[len];
                        for (int k = 0; k < len; k++) {
                            buf[k] = resolveOrCreateValue(ioMap, offsetAddress(srcBase, k));
                        }
                        for (int k = 0; k < len; k++) {
                            LadderIo dstIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), k));
                            if (dstIo != null) {
                                dstIo.setValue(buf[k]);
                                writtenIoThisScan_.add(dstIo);
                            }
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case FILL_MOVE -> {
                        double fillVal = finiteOrZero(functionValue(ioMap, grid, 0));
                        int len = clampBlockLength(functionValue(ioMap, grid, 1), MAX_BLOCK_LEN);
                        for (int k = 0; k < len; k++) {
                            LadderIo dstIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), k));
                            if (dstIo != null) {
                                dstIo.setValue(fillVal);
                                writtenIoThisScan_.add(dstIo);
                            }
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ZONE_RESET -> {
                        int len = clampBlockLength(functionValue(ioMap, grid, 0), MAX_BLOCK_LEN);
                        for (int k = 0; k < len; k++) {
                            LadderIo dstIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), k));
                            if (dstIo != null) {
                                dstIo.resetValue();
                                writtenIoThisScan_.add(dstIo);
                            }
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ZONE_SET -> {
                        int len = clampBlockLength(functionValue(ioMap, grid, 0), MAX_BLOCK_LEN);
                        for (int k = 0; k < len; k++) {
                            LadderIo dstIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), k));
                            if (dstIo != null) {
                                dstIo.setValue(1.0);
                                writtenIoThisScan_.add(dstIo);
                            }
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ARRAY_SUM, ARRAY_MEAN, ARRAY_MIN, ARRAY_MAX -> {
                        String srcBase = grid.getBlockFunctions()[0].getAddress();
                        int len = clampBlockLength(functionValue(ioMap, grid, 1), MAX_BLOCK_LEN);
                        if (len == 0) {
                            io.setValue(0.0);
                        } else {
                            double sum = 0.0;
                            double min = Double.POSITIVE_INFINITY;
                            double max = Double.NEGATIVE_INFINITY;
                            for (int k = 0; k < len; k++) {
                                double v = finiteOrZero(resolveOrCreateValue(ioMap, offsetAddress(srcBase, k)));
                                sum += v;
                                if (v < min) {
                                    min = v;
                                }
                                if (v > max) {
                                    max = v;
                                }
                            }
                            double out = switch (block) {
                                case ARRAY_MEAN -> sum / len;
                                case ARRAY_MIN -> min;
                                case ARRAY_MAX -> max;
                                default -> sum;
                            };
                            io.setValue(finiteOrZero(out));
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ARRAY_SORT -> {
                        int len = clampBlockLength(functionValue(ioMap, grid, 0), MAX_BLOCK_LEN);
                        double dir = functionValue(ioMap, grid, 1);
                        double[] vals = new double[len];
                        for (int k = 0; k < len; k++) {
                            vals[k] = finiteOrZero(resolveOrCreateValue(ioMap, offsetAddress(grid.getAddress(), k)));
                        }
                        Arrays.sort(vals);
                        boolean descending = Double.isFinite(dir) && (dir != 0.0);
                        for (int k = 0; k < len; k++) {
                            LadderIo dstIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), k));
                            if (dstIo != null) {
                                dstIo.setValue(vals[descending ? (len - 1 - k) : k]);
                                writtenIoThisScan_.add(dstIo);
                            }
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case ARRAY_SEARCH -> {
                        String srcBase = grid.getBlockFunctions()[0].getAddress();
                        int len = clampBlockLength(functionValue(ioMap, grid, 1), MAX_BLOCK_LEN);
                        double key = finiteOrZero(functionValue(ioMap, grid, 2));
                        int found = -1;
                        for (int k = 0; k < len; k++) {
                            double v = finiteOrZero(resolveOrCreateValue(ioMap, offsetAddress(srcBase, k)));
                            if (v == key) {
                                found = k;
                                break;
                            }
                        }
                        io.setValue(found);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case MULTIPLEX -> {
                        String srcBase = grid.getBlockFunctions()[0].getAddress();
                        double idxVal = functionValue(ioMap, grid, 1);
                        int len = clampBlockLength(functionValue(ioMap, grid, 2), MAX_BLOCK_LEN);
                        double res = 0.0;
                        if (Double.isFinite(idxVal)) {
                            long sel = (long) idxVal;
                            if ((sel >= 0L) && (sel < len)) {
                                res = finiteOrZero(resolveOrCreateValue(ioMap, offsetAddress(srcBase, (int) sel)));
                            }
                        }
                        io.setValue(res);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case DEMULTIPLEX -> {
                        double idxVal = functionValue(ioMap, grid, 0);
                        double val = finiteOrZero(functionValue(ioMap, grid, 1));
                        int len = clampBlockLength(functionValue(ioMap, grid, 2), MAX_BLOCK_LEN);
                        if (Double.isFinite(idxVal)) {
                            long sel = (long) idxVal;
                            if ((sel >= 0L) && (sel < len)) {
                                LadderIo dstIo = resolveOrCreateIo(ioMap,
                                        offsetAddress(grid.getAddress(), (int) sel));
                                if (dstIo != null) {
                                    dstIo.setValue(val);
                                    writtenIoThisScan_.add(dstIo);
                                }
                            }
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case FIFO_WRITE -> {
                        double val = finiteOrZero(functionValue(ioMap, grid, 0));
                        int cap = clampBlockLength(functionValue(ioMap, grid, 1), MAX_BLOCK_LEN - 1);
                        int cnt = Math.max(0, (int) finiteOrZero(io.getValue()));
                        if (cnt < cap) {
                            LadderIo slotIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), cnt + 1));
                            if (slotIo != null) {
                                slotIo.setValue(val);
                                writtenIoThisScan_.add(slotIo);
                            }
                            io.setValue(cnt + 1);
                            writtenIoThisScan_.add(io);
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case FIFO_READ -> {
                        String baseAddr = grid.getBlockFunctions()[0].getAddress();
                        LadderIo baseIo = resolveOrCreateIo(ioMap, baseAddr);
                        int cap = clampBlockLength(functionValue(ioMap, grid, 1), MAX_BLOCK_LEN - 1);
                        int cnt = (baseIo != null) ? Math.min(Math.max(0, (int) finiteOrZero(baseIo.getValue())), cap) : 0;
                        if (cnt > 0) {
                            io.setValue(finiteOrZero(resolveOrCreateValue(ioMap, offsetAddress(baseAddr, 1))));
                            for (int k = 1; k < cnt; k++) {
                                LadderIo cur = resolveOrCreateIo(ioMap, offsetAddress(baseAddr, k));
                                double nextVal = finiteOrZero(resolveOrCreateValue(ioMap, offsetAddress(baseAddr, k + 1)));
                                if (cur != null) {
                                    cur.setValue(nextVal);
                                    writtenIoThisScan_.add(cur);
                                }
                            }
                            LadderIo tailIo = resolveOrCreateIo(ioMap, offsetAddress(baseAddr, cnt));
                            if (tailIo != null) {
                                tailIo.setValue(0.0);
                                writtenIoThisScan_.add(tailIo);
                            }
                            baseIo.setValue(cnt - 1);
                            writtenIoThisScan_.add(baseIo);
                        } else {
                            io.setValue(0.0);
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case LIFO_READ -> {
                        String baseAddr = grid.getBlockFunctions()[0].getAddress();
                        LadderIo baseIo = resolveOrCreateIo(ioMap, baseAddr);
                        int cap = clampBlockLength(functionValue(ioMap, grid, 1), MAX_BLOCK_LEN - 1);
                        int cnt = (baseIo != null) ? Math.min(Math.max(0, (int) finiteOrZero(baseIo.getValue())), cap) : 0;
                        if (cnt > 0) {
                            LadderIo topIo = resolveOrCreateIo(ioMap, offsetAddress(baseAddr, cnt));
                            io.setValue((topIo != null) ? finiteOrZero(topIo.getValue()) : 0.0);
                            if (topIo != null) {
                                topIo.setValue(0.0);
                                writtenIoThisScan_.add(topIo);
                            }
                            baseIo.setValue(cnt - 1);
                            writtenIoThisScan_.add(baseIo);
                        } else {
                            io.setValue(0.0);
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case BIT_SHIFT_LEFT, WORD_SHIFT_LEFT -> {
                        double inVal = finiteOrZero(functionValue(ioMap, grid, 0));
                        double entry = (block == LadderBlock.BIT_SHIFT_LEFT) ? ((inVal != 0.0) ? 1.0 : 0.0) : inVal;
                        int len = clampBlockLength(functionValue(ioMap, grid, 1), MAX_BLOCK_LEN);
                        if (len > 0) {
                            double[] vals = new double[len];
                            for (int k = 0; k < len; k++) {
                                double cur = finiteOrZero(resolveOrCreateValue(ioMap, offsetAddress(grid.getAddress(), k)));
                                vals[k] = (block == LadderBlock.BIT_SHIFT_LEFT) ? ((cur != 0.0) ? 1.0 : 0.0) : cur;
                            }
                            for (int k = len - 1; k >= 1; k--) {
                                LadderIo dstIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), k));
                                if (dstIo != null) {
                                    dstIo.setValue(vals[k - 1]);
                                    writtenIoThisScan_.add(dstIo);
                                }
                            }
                            LadderIo firstIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), 0));
                            if (firstIo != null) {
                                firstIo.setValue(entry);
                                writtenIoThisScan_.add(firstIo);
                            }
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case BIT_SHIFT_RIGHT, WORD_SHIFT_RIGHT -> {
                        double inVal = finiteOrZero(functionValue(ioMap, grid, 0));
                        double entry = (block == LadderBlock.BIT_SHIFT_RIGHT) ? ((inVal != 0.0) ? 1.0 : 0.0) : inVal;
                        int len = clampBlockLength(functionValue(ioMap, grid, 1), MAX_BLOCK_LEN);
                        if (len > 0) {
                            double[] vals = new double[len];
                            for (int k = 0; k < len; k++) {
                                double cur = finiteOrZero(resolveOrCreateValue(ioMap, offsetAddress(grid.getAddress(), k)));
                                vals[k] = (block == LadderBlock.BIT_SHIFT_RIGHT) ? ((cur != 0.0) ? 1.0 : 0.0) : cur;
                            }
                            for (int k = 0; k < (len - 1); k++) {
                                LadderIo dstIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), k));
                                if (dstIo != null) {
                                    dstIo.setValue(vals[k + 1]);
                                    writtenIoThisScan_.add(dstIo);
                                }
                            }
                            LadderIo lastIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), len - 1));
                            if (lastIo != null) {
                                lastIo.setValue(entry);
                                writtenIoThisScan_.add(lastIo);
                            }
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case PID_CONTROL -> {
                        double pv = functionValue(ioMap, grid, 0);
                        double sv = functionValue(ioMap, grid, 1);
                        if (grid.getBlockFunctions()[2].isNumber()) {
                            io.setValuePid(true, pv, sv, functionValue(ioMap, grid, 2),
                                    0.0, 0.0, 0.0, 0.0, false, cycleTime);
                        } else {
                            String pBase = grid.getBlockFunctions()[2].getAddress();
                            double kp = resolveOrCreateValue(ioMap, offsetAddress(pBase, 0));
                            double ki = resolveOrCreateValue(ioMap, offsetAddress(pBase, 1));
                            double kd = resolveOrCreateValue(ioMap, offsetAddress(pBase, 2));
                            double outMin = resolveOrCreateValue(ioMap, offsetAddress(pBase, 3));
                            double outMax = resolveOrCreateValue(ioMap, offsetAddress(pBase, 4));
                            boolean clamped = Double.isFinite(outMin) && Double.isFinite(outMax) && (outMin != outMax);
                            io.setValuePid(true, pv, sv, kp, ki, kd, outMin, outMax, clamped, cycleTime);
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case RAMP -> {
                        io.setValueRamp(true, functionValue(ioMap, grid, 0),
                                functionValue(ioMap, grid, 1), functionValue(ioMap, grid, 2), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case HYSTERESIS -> {
                        double in = functionValue(ioMap, grid, 0);
                        double a = functionValue(ioMap, grid, 1);
                        double b = functionValue(ioMap, grid, 2);
                        if (Double.isFinite(in) && Double.isFinite(a) && Double.isFinite(b)) {
                            double lo = Math.min(a, b);
                            double hi = Math.max(a, b);
                            if (in >= hi) {
                                io.setValue(1.0);
                            } else if (in <= lo) {
                                io.setValue(0.0);
                            } else {
                                io.checkEdge();
                            }
                        } else {
                            io.checkEdge();
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case DEADBAND -> {
                        double in = functionValue(ioMap, grid, 0);
                        double a = functionValue(ioMap, grid, 1);
                        double b = functionValue(ioMap, grid, 2);
                        if (Double.isFinite(in) && Double.isFinite(a) && Double.isFinite(b)) {
                            double lo = Math.min(a, b);
                            double hi = Math.max(a, b);
                            if (in < lo) {
                                io.setValue(finiteOrZero(in - lo));
                            } else if (in > hi) {
                                io.setValue(finiteOrZero(in - hi));
                            } else {
                                io.setValue(0.0);
                            }
                        } else {
                            io.setValue(0.0);
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case LOW_PASS_FILTER -> {
                        io.setValueLowPassFilter(true, functionValue(ioMap, grid, 0),
                                functionValue(ioMap, grid, 1), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case TIME_READ -> {
                        LocalDateTime now = LocalDateTime.now();
                        double[] parts = new double[] {
                                now.getYear(), now.getMonthValue(), now.getDayOfMonth(),
                                now.getHour(), now.getMinute(), now.getSecond(),
                                now.getDayOfWeek().getValue()
                        };
                        for (int k = 0; k < parts.length; k++) {
                            LadderIo dstIo = resolveOrCreateIo(ioMap, offsetAddress(grid.getAddress(), k));
                            if (dstIo != null) {
                                dstIo.setValue(parts[k]);
                                writtenIoThisScan_.add(dstIo);
                            }
                        }
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SCAN_TIME -> {
                        io.setValue(Math.max(0L, cycleTime) / 1_000_000.0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    case SCRIPT -> {
                        if (scriptEnable) {
                            io.setScript(grid.getBlockScript());
                        }
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = 1;
                    }
                    default -> {
                    }
                }
            } else {
                switch (block) {
                    case OUT -> {
                        io.setValue(0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case OUT_NOT -> {
                        io.setValueNot(1);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case OUT_RISING -> {
                        io.setValueRising(0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case OUT_RISING_NOT -> {
                        io.setValueRisingNot(1);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case OUT_FALLING -> {
                        io.setValueFalling(0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case OUT_FALLING_NOT -> {
                        io.setValueFallingNot(1);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case SR_LATCH, RS_LATCH -> {
                        if (mcActive && (functionValue(ioMap, grid, 0) != 0.0)) {
                            io.setValue(0);
                            writtenIoThisScan_.add(io);
                        } else if (!writtenIoThisScan_.contains(io)) {
                            io.checkEdge();
                        }
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case TIMER -> {
                        io.setValueTimer(0, 0, 0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case TIMER_NOT -> {
                        io.setValueTimerNot(0, 0, 0);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case TIMER_OFF -> {
                        io.setValueTimerOff(0, functionValue(ioMap, grid, 0), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case TIMER_PULSE -> {
                        io.setValueTimerPulse(0, functionValue(ioMap, grid, 0), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case TIMER_BLINK -> {
                        io.setValueTimerBlink(0, functionValue(ioMap, grid, 0),
                                functionValue(ioMap, grid, 1), cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case COUNTER_DOWN -> {
                        if (mcActive) {
                            io.setValueCounterDown(0.0, functionValue(ioMap, grid, 0),
                                    functionValue(ioMap, grid, 1));
                            writtenIoThisScan_.add(io);
                        } else if (!writtenIoThisScan_.contains(io)) {
                            io.checkEdge();
                        }
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case COUNTER_UP_DOWN -> {
                        if (mcActive) {
                            io.setValueCounterUpDown(0.0, functionValue(ioMap, grid, 0),
                                    functionValue(ioMap, grid, 1));
                            writtenIoThisScan_.add(io);
                        } else if (!writtenIoThisScan_.contains(io)) {
                            io.checkEdge();
                        }
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case PID_CONTROL -> {
                        io.setValuePid(false, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, false, cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case RAMP -> {
                        io.setValueRamp(false, 0.0, 0.0, 0.0, cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    case LOW_PASS_FILTER -> {
                        io.setValueLowPassFilter(false, 0.0, 0.0, cycleTime);
                        writtenIoThisScan_.add(io);
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                    default -> {
                        if (!writtenIoThisScan_.contains(io)) {
                            io.checkEdge();
                        }
                        runConnectNumbers_[blockIndex(grid)] = -1;
                    }
                }
            }
        }

        // Update edge history for any unvisited MEP/MEF contacts (e.g., short-circuited downstream)
        for (int i = 0, inSize = inGrids_.size(); i < inSize; i++) {
            LadderGrid inGrid = inGrids_.get(i);
            LadderBlock inBlock = inGrid.getBlock();
            if ((inBlock == LadderBlock.PULSE_RISING) || (inBlock == LadderBlock.PULSE_FALLING)) {
                int bidx = blockIndex(inGrid);
                if (!visitedInScan[bidx] && (runConnectNumbers_[bidx] == 0)
                        && (!endedEarly || (inGrid.getRowIndex() <= endedRow))) {
                    prevRungEdge_[bidx] = runRouteBegin(ioMap, inGrid);
                }
            }
        }
        elapsedTimeNs_ += Math.max(0L, cycleTime);
    }

    /**
     * check the io used by a block before the block is run : an address which is not
     * registered in the io map would make a null pointer error in the cycle of the ladder
     *
     * @param ioMap
     * @param idx
     * @param grid
     * @return true when the block can be run
     */
    private boolean checkRunIo(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, int idx,
            LadderGrid grid) {
        LadderBlock block = grid.getBlock();
        if (block == null) {
            return false;
        }
        if (block.usesIoAddress()) {
            String address = grid.getAddress();
            if ((address == null) || address.isEmpty()) {
                return writeRunIoError(grid, "");
            }
            if ((idx < 0) || (idx >= ioMap.size()) || (ioMap.get(idx).get(address) == null)) {
                // the address of the block itself is always looked up in the io map : a
                // number used as an address is reported instead of running the block, which
                // would answer no io at all
                return writeRunIoError(grid, address);
            }
        }

        LadderGrid.BlockFunction[] functions = grid.getBlockFunctions();
        int size = Math.min(block.operandCount(), functions.length);
        for (int index = 0; index < size; index++) {
            if (functions[index].isNumber()) {
                if (block.requiresAddressOperand(index)) {
                    return writeRunIoError(grid, "");
                }
                continue;
            }
            String fnAddr = functions[index].getAddress();
            if ((fnAddr == null) || fnAddr.isEmpty()) {
                return writeRunIoError(grid, "");
            }
            int funcIdx = addressIndex(fnAddr);
            if ((funcIdx < 0) || (funcIdx >= ioMap.size()) || (ioMap.get(funcIdx).get(fnAddr) == null)) {
                return writeRunIoError(grid, fnAddr);
            }
        }
        return true;
    }

    /**
     * report an io which is not registered only the first time it is found, so that the
     * cycle of the ladder does not write a message at every cycle
     *
     * @param address
     * @return false
     */
    private boolean writeRunIoError(LadderGrid grid, String address) {
        if (runIoErrorSet_.add(address)) {
            writeLog(I18n.get("log.ladder.noIo", address), true, grid, false);
        }
        return false;
    }

    private boolean runRouteBegin(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, LadderGrid grid) {
        if (grid != null) {
            int connectNumber = grid.getInConnectNumber();

            if (connectNumber > 1) {
                LadderGrid[] connectGrids = ((outConnectGridArray_ != null)
                        && (connectNumber < outConnectGridArray_.length))
                                ? outConnectGridArray_[connectNumber]
                                : null;
                if (connectGrids == null) {
                    return false;
                }
                for (LadderGrid ladderGrid : connectGrids) {
                    int bidx = blockIndex(ladderGrid);
                    if (runConnectNumbers_[bidx] == 0) {
                        runConnectNumbers_[bidx] = -2;
                        if (runRoute(ioMap, ladderGrid)) {
                            runConnectNumbers_[bidx] = 1;
                            return true;
                        }
                        runConnectNumbers_[bidx] = -1;
                    } else if (runConnectNumbers_[bidx] > 0) {
                        return true;
                    }
                }
            } else if (connectNumber == 1) {
                return true;
            }
        }
        return false;
    }

    private boolean runRoute(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, LadderGrid grid) {
        if (grid != null) {
            LadderBlock block = grid.getBlock();
            if (block == null) {
                return false;
            }
            if (!block.usesIoAddress()) {
                return switch (block) {
                    case LOGIC_INVERT -> !runRouteBegin(ioMap, grid);
                    case PULSE_RISING -> {
                        boolean up = runRouteBegin(ioMap, grid);
                        int bidx = blockIndex(grid);
                        boolean edge = up && !prevRungEdge_[bidx];
                        prevRungEdge_[bidx] = up;
                        yield edge;
                    }
                    case PULSE_FALLING -> {
                        boolean up = runRouteBegin(ioMap, grid);
                        int bidx = blockIndex(grid);
                        boolean edge = !up && prevRungEdge_[bidx];
                        prevRungEdge_[bidx] = up;
                        yield edge;
                    }
                    case ALWAYS_ON -> runRouteBegin(ioMap, grid);
                    case ALWAYS_OFF -> false;
                    case FIRST_SCAN -> (scanCount_ == 1L) && runRouteBegin(ioMap, grid);
                    case CLOCK_100MS -> (((elapsedTimeNs_ / 1_000_000L) % 100L) < 50L)
                            && runRouteBegin(ioMap, grid);
                    case CLOCK_1S -> (((elapsedTimeNs_ / 1_000_000L) % 1000L) < 500L)
                            && runRouteBegin(ioMap, grid);
                    default -> false;
                };
            }

            int idx = addressIndex(grid.getAddress());

            if (!checkRunIo(ioMap, idx, grid)) {
                // the io of the block is not registered : the route does not conduct
                return false;
            }

            // the io of the block is looked up only once : every case of the block uses it
            LadderIo io = ioMap.get(idx).get(grid.getAddress());
            boolean result;

            switch (block) {
                case LOAD -> result = io.isLd();
                case LOAD_NOT -> result = !io.isLd();
                case LOAD_RISING -> result = io.isLdRising();
                case LOAD_RISING_NOT -> result = !io.isLdRising();
                case LOAD_FALLING -> result = io.isLdFalling();
                case LOAD_FALLING_NOT -> result = !io.isLdFalling();
                case COMPARISON_EQUAL -> result = io.getValue() == functionValue(ioMap, grid, 0);
                case COMPARISON_NOT_EQUAL -> result = io.getValue() != functionValue(ioMap, grid, 0);
                case COMPARISON_LESS -> result = io.getValue() < functionValue(ioMap, grid, 0);
                case COMPARISON_LESS_EQUAL -> result = io.getValue() <= functionValue(ioMap, grid, 0);
                case COMPARISON_GREATER -> result = io.getValue() > functionValue(ioMap, grid, 0);
                case COMPARISON_GREATER_EQUAL -> result = io.getValue() >= functionValue(ioMap, grid, 0);
                case COMPARISON_AND_BITS -> result = (((long) io.getValue()) & ((long) functionValue(ioMap, grid, 0))) != 0;
                case COMPARISON_OR_BITS -> result = (((long) io.getValue()) | ((long) functionValue(ioMap, grid, 0))) != 0;
                case COMPARISON_XOR_BITS -> result = (((long) io.getValue()) ^ ((long) functionValue(ioMap, grid, 0))) != 0;
                case COMPARISON_IN_RANGE -> {
                    double v = io.getValue();
                    double a = functionValue(ioMap, grid, 0);
                    double b = functionValue(ioMap, grid, 1);
                    double lo = Math.min(a, b);
                    double hi = Math.max(a, b);
                    result = Double.isFinite(v) && Double.isFinite(lo) && Double.isFinite(hi)
                            && (v >= lo) && (v <= hi);
                }
                case COMPARISON_OUT_RANGE -> {
                    double v = io.getValue();
                    double a = functionValue(ioMap, grid, 0);
                    double b = functionValue(ioMap, grid, 1);
                    double lo = Math.min(a, b);
                    double hi = Math.max(a, b);
                    result = Double.isFinite(v) && Double.isFinite(lo) && Double.isFinite(hi)
                            && ((v < lo) || (v > hi));
                }
                case COMPARISON_BIT_TEST -> {
                    double v = io.getValue();
                    double b = functionValue(ioMap, grid, 0);
                    if (Double.isFinite(v) && Double.isFinite(b)) {
                        long bit = (long) b;
                        result = (bit >= 0L) && (bit < 64L) && ((((long) v) & (1L << bit)) != 0L);
                    } else {
                        result = false;
                    }
                }
                case COMPARISON_BIT_TEST_NOT -> {
                    double v = io.getValue();
                    double b = functionValue(ioMap, grid, 0);
                    if (Double.isFinite(v) && Double.isFinite(b)) {
                        long bit = (long) b;
                        result = !((bit >= 0L) && (bit < 64L) && ((((long) v) & (1L << bit)) != 0L));
                    } else {
                        result = false;
                    }
                }
                default -> result = false;
            }

            if (result) {
                int connectNumber = grid.getInConnectNumber();

                if (connectNumber > 1) {
                    LadderGrid[] connectGrids = ((outConnectGridArray_ != null)
                            && (connectNumber < outConnectGridArray_.length))
                                    ? outConnectGridArray_[connectNumber]
                                    : null;
                    if (connectGrids == null) {
                        return false;
                    }
                    for (LadderGrid ladderGrid : connectGrids) {
                        int bidx = blockIndex(ladderGrid);
                        if (runConnectNumbers_[bidx] == 0) {
                            runConnectNumbers_[bidx] = -2;
                            if (runRoute(ioMap, ladderGrid)) {
                                runConnectNumbers_[bidx] = 1;
                                return true;
                            }
                            runConnectNumbers_[bidx] = -1;
                        } else if (runConnectNumbers_[bidx] > 0) {
                            return true;
                        }
                    }
                } else {
                    return result;
                }
            }
        }
        return false;
    }

    private boolean popMcZone(String zoneName) {
        if (zoneName != null) {
            for (int i = mcZones_.size() - 1; i >= 0; i--) {
                if (zoneName.equals(mcZones_.get(i))) {
                    while (mcZones_.size() > i) {
                        mcZones_.remove(mcZones_.size() - 1);
                        mcStates_.remove(mcStates_.size() - 1);
                    }
                    break;
                }
            }
        }
        for (Boolean b : mcStates_) {
            if (!Boolean.TRUE.equals(b)) {
                return false;
            }
        }
        return true;
    }

    private void markAndClearContactCache(boolean[] visitedInScan) {
        for (int i = 0, inSize = inGrids_.size(); i < inSize; i++) {
            int bidx = blockIndex(inGrids_.get(i));
            if (runConnectNumbers_[bidx] != 0) {
                visitedInScan[bidx] = true;
                runConnectNumbers_[bidx] = 0;
            }
        }
    }

    private static int clampBlockLength(double raw, int maxLen) {
        return Double.isFinite(raw) ? Math.max(0, Math.min((int) raw, maxLen)) : 0;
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

    private LadderIo resolveOrCreateIo(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, String addr) {
        if ((addr == null) || addr.isEmpty() || LadderNumber.isNumber(addr)) {
            return null;
        }
        int targetIdx = addressIndex(addr);
        if ((targetIdx < 0) || (targetIdx >= ioMap.size())) {
            return null;
        }
        return ioMap.get(targetIdx).computeIfAbsent(addr, LadderIo::new);
    }

    private double resolveOrCreateValue(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, String addr) {
        LadderIo found = resolveOrCreateIo(ioMap, addr);
        return (found != null) ? found.getValue() : 0.0;
    }

    private void preRegisterRangeIos(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, LadderGrid grid, LadderBlock block) {
        LadderGrid.BlockFunction[] fns = grid.getBlockFunctions();
        String primary = grid.getAddress();
        switch (block) {
            case TIME_READ -> preRegisterAddressRange(ioMap, ioTreeTable, primary, 7);
            case PID_CONTROL -> {
                if (!fns[2].isNumber()) {
                    preRegisterAddressRange(ioMap, ioTreeTable, fns[2].getAddress(), 5);
                }
            }
            case ZONE_RESET, ZONE_SET -> {
                if (fns[0].isNumber()) {
                    preRegisterAddressRange(ioMap, ioTreeTable, primary,
                            clampBlockLength(fns[0].getValue(), MAX_PREREGISTER_LEN));
                }
            }
            case FILL_MOVE, ARRAY_SORT, BIT_SHIFT_LEFT, BIT_SHIFT_RIGHT, WORD_SHIFT_LEFT, WORD_SHIFT_RIGHT -> {
                int slot = (block == LadderBlock.ARRAY_SORT) ? 0 : 1;
                if (fns[slot].isNumber()) {
                    preRegisterAddressRange(ioMap, ioTreeTable, primary,
                            clampBlockLength(fns[slot].getValue(), MAX_PREREGISTER_LEN));
                }
            }
            case BLOCK_MOVE -> {
                if (fns[1].isNumber()) {
                    int len = clampBlockLength(fns[1].getValue(), MAX_PREREGISTER_LEN);
                    if (!fns[0].isNumber()) {
                        preRegisterAddressRange(ioMap, ioTreeTable, fns[0].getAddress(), len);
                    }
                    preRegisterAddressRange(ioMap, ioTreeTable, primary, len);
                }
            }
            case ARRAY_SUM, ARRAY_MEAN, ARRAY_MIN, ARRAY_MAX, ARRAY_SEARCH, MULTIPLEX -> {
                int lenSlot = (block == LadderBlock.MULTIPLEX) ? 2 : 1;
                if (!fns[0].isNumber() && fns[lenSlot].isNumber()) {
                    preRegisterAddressRange(ioMap, ioTreeTable, fns[0].getAddress(),
                            clampBlockLength(fns[lenSlot].getValue(), MAX_PREREGISTER_LEN));
                }
            }
            case DEMULTIPLEX -> {
                if (fns[2].isNumber()) {
                    preRegisterAddressRange(ioMap, ioTreeTable, primary,
                            clampBlockLength(fns[2].getValue(), MAX_PREREGISTER_LEN));
                }
            }
            case FIFO_WRITE -> {
                if (fns[1].isNumber()) {
                    int cap = clampBlockLength(fns[1].getValue(), MAX_PREREGISTER_LEN - 1);
                    preRegisterAddressRange(ioMap, ioTreeTable, primary, cap + 1);
                }
            }
            case FIFO_READ, LIFO_READ -> {
                if (!fns[0].isNumber() && fns[1].isNumber()) {
                    int cap = clampBlockLength(fns[1].getValue(), MAX_PREREGISTER_LEN - 1);
                    preRegisterAddressRange(ioMap, ioTreeTable, fns[0].getAddress(), cap + 1);
                }
            }
            default -> {
            }
        }
    }

    private void preRegisterAddressRange(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, String base, int count) {
        if ((base == null) || base.isEmpty() || LadderNumber.isNumber(base) || (count <= 0)) {
            return;
        }
        int limit = Math.min(count, MAX_PREREGISTER_LEN);
        for (int k = 0; k < limit; k++) {
            String addr = offsetAddress(base, k);
            registerIo(ioMap, ioTreeTable, addressIndex(addr), addr);
        }
    }

    private static double finiteOrZero(double v) {
        return Double.isFinite(v) ? v : 0.0;
    }

    private static double toBcd(double v) {
        if (!Double.isFinite(v)) {
            return 0.0;
        }
        long val = (long) v;
        if ((val < 0L) || (val > 99_999_999L)) {
            return 0.0;
        }
        long bcd = 0L;
        int shift = 0;
        while (val > 0L) {
            bcd |= ((val % 10L) << shift);
            val /= 10L;
            shift += 4;
        }
        return bcd;
    }

    private static double fromBcd(double v) {
        if (!Double.isFinite(v)) {
            return 0.0;
        }
        long bcd = (long) v;
        if ((bcd < 0L) || (bcd > 0x99999999L)) {
            return 0.0;
        }
        long dec = 0L;
        long mult = 1L;
        for (int i = 0; i < 8; i++) {
            long digit = (bcd >>> (i * 4)) & 0xFL;
            if (digit > 9L) {
                return 0.0;
            }
            dec += digit * mult;
            mult *= 10L;
        }
        return dec;
    }

    /**
     *
     * @param column
     * @param row
     * @return
     */
    public LadderGrid findGrid(int column, int row) {
        LadderGrid grid;
        int index, size;

        size = ladderGrids_.size();
        if ((column >= 0) && (column < column_) && (row >= 0)) {
            index = column + (row * column_);
            if ((index >= 0) && (index < size)) {
                grid = ladderGrids_.get(index);
                if ((grid.getColumnIndex() == column) && (grid.getRowIndex() == row)) {
                    return grid;
                }
            }
        }
        for (index = 0; index < size; index++) {
            grid = ladderGrids_.get(index);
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
        LadderGrid rgrid;

        while (grid != null) {
            rgrid = grid.getRightLadderGrid();
            if (rgrid != null) {
                if (rgrid.isVertical() && rgrid.isVerticalOr()) {
                    return false;
                }
            }

            if (grid.getBlock().isContact()) {
                return false;
            }
            grid = rgrid;
        }
        return true;
    }

    /**
     * the value of a function of the block : the value of the number when the function is
     * written as a number, the value of the io of the address of the function otherwise
     *
     * @param ioMap
     * @param grid
     * @param function index of the function of the block
     * @return the value of the function of the block
     */
    private double functionValue(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, LadderGrid grid,
            int function) {
        if (grid.getBlockFunctions()[function].isNumber()) {
            return grid.getBlockFunctions()[function].getValue();
        }
        return ioMap.get(functionIndex(grid, function)).get(grid.getBlockFunctions()[function].getAddress()).getValue();
    }

    /**
     * the index of the io map which holds the io of the address of a function of the block :
     * the io of an address which begins with the local prefix belongs to the ladder
     *
     * @param grid
     * @param function index of the function of the block
     * @return the index of the io map of the address of the function
     */
    private int functionIndex(LadderGrid grid, int function) {
        if (grid.getBlockFunctions()[function].getAddress().startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
            return idx_;
        }
        return LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
    }

    /**
     * the index of a block in the arrays of the ladder : the blocks of the ladder are kept
     * in a row by row array of column_ blocks
     *
     * @param grid
     * @return the index of the block in the arrays of the ladder
     */
    private int blockIndex(LadderGrid grid) {
        return grid.getColumnIndex() + (grid.getRowIndex() * column_);
    }

    /**
     * the index of the io map which holds the io of an address : an address which begins
     * with the local prefix belongs to the ladder, an other address belongs to the
     * application
     *
     * @param address
     * @return the index of the io map of the address
     */
    private int addressIndex(String address) {
        if ((address != null) && address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
            return idx_;
        }
        return LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
    }

    /**
     * register a block function operand address when it is not a numeric literal
     *
     * @param ioMap
     * @param ioTreeTable
     * @param grid
     * @param functionIndex
     */
    private void registerFunctionIo(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, LadderGrid grid, int functionIndex) {
        LadderGrid.BlockFunction fn = grid.getBlockFunctions()[functionIndex];
        if (!fn.isNumber()) {
            String functionAddress = fn.getAddress();
            if ((functionAddress != null) && !functionAddress.isEmpty() && !LadderNumber.isNumber(functionAddress)) {
                registerIo(ioMap, ioTreeTable, addressIndex(functionAddress), functionAddress);
            } else {
                writeNumericAddressError(grid);
            }
        }
    }

    /**
     * the io of an address used by a block of the ladder is added to the io map and to the
     * tree table of the io when the address is not registered yet
     *
     * @param ioMap
     * @param ioTreeTable
     * @param idx
     * @param address
     */
    private void registerIo(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, int idx, String address) {
        if ((idx < 0) || (idx >= ioMap.size()) || (address == null)) {
            return;
        }
        if (ioMap.get(idx).putIfAbsent(address, new LadderIo(address)) == null) {
            if (ioTreeTable != null) {
                ObservableList<TreeItem<LadderTreeTableIo>> children = ioTreeTable.getRoot().getChildren();
                if (idx < children.size()) {
                    children.get(idx).getChildren().add(new TreeItem<>(new LadderTreeTableIo(address)));
                }
            }
        }
    }

    /**
     * the address of a block which can be a number is written as a number : the block is
     * not connected
     *
     * @param grid
     */
    private void writeNumericAddressError(LadderGrid grid) {
        writeLog(I18n.get("log.ladder.numericAddress", grid.getColumnIndex(), grid.getRowIndex()), true, grid, true);
        isConnectFailed_ = true;
    }

    /**
     * the route of the ladder is broken at the block
     *
     * @param grid
     */
    private void writeConnectError(LadderGrid grid) {
        writeLog(I18n.get("log.ladder.connectionFailed", grid.getColumnIndex(), grid.getRowIndex()), true, grid, true);
        isConnectFailed_ = true;
    }

    /**
     * the route of the ladder is broken between two blocks
     *
     * @param grid
     * @param next the block the route goes to
     */
    private void writeDivZeroError(LadderGrid grid) {
        String key = grid.getColumnIndex() + "," + grid.getRowIndex();
        if (runDivZeroErrorSet_.add(key)) {
            writeLog(I18n.get("log.ladder.divisionByZero", grid.getColumnIndex(), grid.getRowIndex()), true, grid,
                    false);
        }
    }

    private void writeCycleError(LadderGrid grid) {
        writeLog(I18n.get("log.ladder.cycleGraphLoop", grid.getColumnIndex(), grid.getRowIndex()), true, grid, true);
        isConnectFailed_ = true;
    }

    private void writeConnectError(LadderGrid grid, LadderGrid next) {
        String msg = I18n.get("log.ladder.connectionFailedEdge", grid.getColumnIndex(), grid.getRowIndex(),
                next.getColumnIndex(), next.getRowIndex());
        writeLog(msg, true, grid, true);
        if (next != null) {
            connectErrorLocations_.add(new LadderStatusTracker.ErrorLocation(
                    name_, next.getColumnIndex(), next.getRowIndex(), name_ + " : " + msg));
        }
        isConnectFailed_ = true;
    }

    private void writeLog(final String msg, final boolean err) {
        writeLog(msg, err, null, false);
    }

    private void writeLog(final String msg, final boolean err, LadderGrid grid, boolean connectError) {
        String formatted = name_ + " : " + msg;
        Console.write(Ladder.class.getName(), formatted, err);
        LadderStatusTracker.ErrorLocation loc = (grid != null)
                ? new LadderStatusTracker.ErrorLocation(name_, grid.getColumnIndex(), grid.getRowIndex(), formatted)
                : null;
        if (connectError && (loc != null)) {
            connectErrorLocations_.add(loc);
        }
        if (err) {
            BiConsumer<String, LadderStatusTracker.ErrorLocation> structured = structuredErrorListener_;
            if (structured != null) {
                structured.accept(formatted, loc);
            } else {
                Consumer<String> listener = errorListener_;
                if (listener != null) {
                    listener.accept(formatted);
                }
            }
        }
    }
}
