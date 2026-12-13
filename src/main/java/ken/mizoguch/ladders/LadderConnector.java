package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javafx.collections.ObservableList;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableView;

/**
 * Links neighbor grid pointers and compiles ladder rung topology, subroutine/loop indices,
 * cycle diagnostics, and pre-registered IO ranges prior to PLC scan execution.
 */
final class LadderConnector {

    private LadderConnector() {
    }

    static void connectGrids(Ladder ladder) {
        int column = ladder.getColumn();
        int row = ladder.getRow();
        LadderGrid[] gridUps = new LadderGrid[column];
        LadderGrid grid, gridLeft;
        int columnIndex, rowIndex;

        for (rowIndex = 1; rowIndex < row; rowIndex++) {
            gridLeft = null;
            for (columnIndex = 1; columnIndex < column; columnIndex++) {
                grid = ladder.findGrid(columnIndex, rowIndex);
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

    static boolean connectLadder(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable) {
        int cellCount = ladder.getColumn() * ladder.getRow();
        LadderGrid grid = ladder.findGrid(1, 1);

        state.resetForConnect(cellCount);
        ladder.getInGrids().clear();
        ladder.getOutGrids().clear();

        int connectNumberLast = 1;
        while (grid != null) {
            if (grid.getBlock() != LadderBlock.EMPTY) {
                if (state.connectNumbers_[ladder.blockIndex(grid)] == 0) {
                    connectNumberLast = connectRoute(ladder, state, ioMap, ioTreeTable, grid, 1, connectNumberLast);
                }
            }
            grid = grid.getDownLadderGrid();
        }
        List<LadderGrid> outGrids = ladder.getOutGrids();
        outGrids.sort((LadderGrid t, LadderGrid t1) -> Integer.compare(t.getRowIndex(), t1.getRowIndex()));

        List<Integer> sbrStack = new ArrayList<>();
        List<Integer> forStack = new ArrayList<>();
        for (int i = 0; i < outGrids.size(); i++) {
            LadderGrid outGrid = outGrids.get(i);
            LadderBlock b = outGrid.getBlock();
            String bAddr = outGrid.getAddress();
            if ((b == LadderBlock.LABEL) && (bAddr != null) && !bAddr.isEmpty()) {
                state.labelIndexMap_.putIfAbsent(bAddr, i);
            } else if (b == LadderBlock.SUBROUTINE) {
                if ((bAddr != null) && !bAddr.isEmpty()) {
                    state.sbrIndexMap_.putIfAbsent(bAddr, i);
                }
                while (!sbrStack.isEmpty()) {
                    int prevSbr = sbrStack.remove(sbrStack.size() - 1);
                    state.sbrToRetMap_.put(prevSbr, i - 1);
                }
                sbrStack.add(i);
            } else if ((b == LadderBlock.RETURN) && (outGrid.getInConnectNumber() <= 1)) {
                while (!sbrStack.isEmpty()) {
                    int prevSbr = sbrStack.remove(sbrStack.size() - 1);
                    state.sbrToRetMap_.put(prevSbr, i);
                }
            } else if (b == LadderBlock.FOR_LOOP) {
                forStack.add(i);
            } else if (b == LadderBlock.NEXT_LOOP) {
                if (!forStack.isEmpty()) {
                    int forIdx = forStack.remove(forStack.size() - 1);
                    state.forToNextMap_.put(forIdx, i);
                }
            }
        }
        while (!sbrStack.isEmpty()) {
            int prevSbr = sbrStack.remove(sbrStack.size() - 1);
            state.sbrToRetMap_.put(prevSbr, outGrids.size() - 1);
        }

        state.outConnectGridArray_ = new LadderGrid[connectNumberLast + 1][];
        for (Map.Entry<Integer, List<LadderGrid>> entry : state.outConnectGrids_.entrySet()) {
            int connectNumber = entry.getKey();
            List<LadderGrid> grids = entry.getValue();
            if ((connectNumber >= 0) && (connectNumber < state.outConnectGridArray_.length) && (grids != null)) {
                state.outConnectGridArray_[connectNumber] = grids.toArray(new LadderGrid[0]);
            }
        }
        detectConnectCycles(ladder, state);

        state.resetAfterConnect(cellCount);
        return !state.isConnectFailed_;
    }

    private static void detectConnectCycles(Ladder ladder, LadderExecutionState state) {
        int[] color = new int[ladder.getColumn() * ladder.getRow()];
        for (LadderGrid g : ladder.getOutGrids()) {
            detectCycleFrom(ladder, state, g, color);
        }
        for (List<LadderGrid> list : state.outConnectGrids_.values()) {
            if (list != null) {
                for (LadderGrid g : list) {
                    detectCycleFrom(ladder, state, g, color);
                }
            }
        }
    }

    private static void detectCycleFrom(Ladder ladder, LadderExecutionState state, LadderGrid grid, int[] color) {
        if (grid == null) {
            return;
        }
        int idx = ladder.blockIndex(grid);
        if (color[idx] == 2) {
            return;
        }
        if (color[idx] == 1) {
            state.writeCycleError(ladder, grid);
            return;
        }
        color[idx] = 1;
        int connectNumber = grid.getInConnectNumber();
        if ((connectNumber > 1) && (connectNumber < state.outConnectGridArray_.length)) {
            LadderGrid[] upstreams = state.outConnectGridArray_[connectNumber];
            if (upstreams != null) {
                for (LadderGrid upstream : upstreams) {
                    int upIdx = ladder.blockIndex(upstream);
                    if (color[upIdx] == 1) {
                        state.writeCycleError(ladder, upstream);
                    } else if (color[upIdx] == 0) {
                        detectCycleFrom(ladder, state, upstream, color);
                    }
                }
            }
        }
        color[idx] = 2;
    }

    private static int connectRoute(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, LadderGrid grid, int connectNumber, int connectNumberLast) {
        if (grid != null) {
            LadderGrid lgrid = grid.getLeftLadderGrid();
            LadderGrid ugrid = grid.getUpLadderGrid();
            LadderGrid rgrid = grid.getRightLadderGrid();
            LadderGrid dgrid = grid.getDownLadderGrid();
            int bidx = ladder.blockIndex(grid);

            if (state.connectNumbers_[bidx] == 0) {
                LadderBlock block = grid.getBlock();
                if ((block != null) && (block != LadderBlock.EMPTY) && (block != LadderBlock.CONTENTS)
                        && (block != LadderBlock.BLOCK_COMMENT) && (block != LadderBlock.CONNECT_LINE)) {
                    boolean valid = validateAndRegisterBlockIo(ladder, state, ioMap, ioTreeTable, grid, block);
                    if (valid) {
                        int ops = Math.min(block.operandCount(), grid.getBlockFunctions().length);
                        for (int op = 0; op < ops; op++) {
                            if (block.requiresAddressOperand(op) && grid.getBlockFunctions()[op].isNumber()) {
                                state.writeNumericAddressError(ladder, grid);
                            } else {
                                registerFunctionIo(ladder, state, ioMap, ioTreeTable, grid, op);
                            }
                        }
                        preRegisterRangeIos(ladder, ioMap, ioTreeTable, grid, block);
                        grid.setInConnectNumber(connectNumber);
                        grid.setOutConnectNumber(0);
                        if (block.isContact()) {
                            ladder.getInGrids().add(grid);
                        } else {
                            ladder.getOutGrids().add(grid);
                        }
                        state.inConnectGrids_.computeIfAbsent(connectNumber, k -> new ArrayList<>()).add(grid);
                    }
                }
                state.connectNumbers_[bidx] = connectNumber;
            } else {
                state.writeConnectError(ladder, grid);
            }

            if ((lgrid != null) && (lgrid.getBlock() == LadderBlock.CONNECT_LINE)) {
                int lidx = ladder.blockIndex(lgrid);
                if (state.connectNumbers_[lidx] == 0) {
                    connectNumberLast = connectRoute(ladder, state, ioMap, ioTreeTable, lgrid, connectNumber,
                            connectNumberLast);
                } else if (state.connectNumbers_[lidx] != connectNumber) {
                    state.writeConnectError(ladder, grid, lgrid);
                }
            }

            if ((ugrid != null) && grid.isVertical()) {
                int uidx = ladder.blockIndex(ugrid);
                if (state.connectNumbers_[uidx] == 0) {
                    connectNumberLast = connectRoute(ladder, state, ioMap, ioTreeTable, ugrid, connectNumber,
                            connectNumberLast);
                } else if (state.connectNumbers_[uidx] != connectNumber) {
                    state.writeConnectError(ladder, grid, ugrid);
                }
            }

            if (rgrid != null) {
                int ridx = ladder.blockIndex(rgrid);
                if (grid.getBlock() == LadderBlock.CONNECT_LINE) {
                    if (state.connectNumbers_[ridx] == 0) {
                        connectNumberLast = connectRoute(ladder, state, ioMap, ioTreeTable, rgrid, connectNumber,
                                connectNumberLast);
                    } else if (state.connectNumbers_[ridx] != connectNumber) {
                        state.writeConnectError(ladder, grid, rgrid);
                    }
                } else if (grid.getBlock().isContact()) {
                    if (state.connectNumbers_[ridx] == 0) {
                        grid.setOutConnectNumber(connectNumberLast + 1);
                        state.outConnectGrids_.computeIfAbsent(connectNumberLast + 1, k -> new ArrayList<>()).add(grid);
                        connectNumberLast = connectRoute(ladder, state, ioMap, ioTreeTable, rgrid,
                                connectNumberLast + 1, connectNumberLast + 1);
                    } else if (grid.getOutConnectNumber() == 0) {
                        int targetConnect = state.connectNumbers_[ridx];
                        if (targetConnect == connectNumber) {
                            state.writeConnectError(ladder, grid, rgrid);
                        } else {
                            grid.setOutConnectNumber(targetConnect);
                            state.outConnectGrids_.computeIfAbsent(targetConnect, k -> new ArrayList<>()).add(grid);
                        }
                    }
                }
            }

            if ((dgrid != null) && grid.isVerticalOr()) {
                int didx = ladder.blockIndex(dgrid);
                if (state.connectNumbers_[didx] == 0) {
                    connectNumberLast = connectRoute(ladder, state, ioMap, ioTreeTable, dgrid, connectNumber,
                            connectNumberLast);
                } else if (state.connectNumbers_[didx] != connectNumber) {
                    state.writeConnectError(ladder, grid, dgrid);
                }
            }
        }
        return connectNumberLast;
    }

    private static boolean validateAndRegisterBlockIo(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, LadderGrid grid, LadderBlock block) {
        if (block.usesIoAddress()) {
            String address = grid.getAddress();
            if ((address != null) && !address.isEmpty() && !LadderNumber.isNumber(address)) {
                registerIo(ioMap, ioTreeTable, ladder.addressIndex(address), address);
                return true;
            }
            state.writeNumericAddressError(ladder, grid);
            return false;
        }
        if (block.hasAddress()) {
            String address = grid.getAddress();
            if ((address == null) || address.isEmpty() || LadderNumber.isNumber(address)) {
                state.writeNumericAddressError(ladder, grid);
                return false;
            }
        }
        return true;
    }

    private static void preRegisterRangeIos(Ladder ladder,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, LadderGrid grid, LadderBlock block) {
        LadderGrid.BlockFunction[] fns = grid.getBlockFunctions();
        String primary = grid.getAddress();
        switch (block) {
            case TIME_READ -> preRegisterAddressRange(ladder, ioMap, ioTreeTable, primary, 7);
            case PID_CONTROL -> {
                if (!fns[2].isNumber()) {
                    preRegisterAddressRange(ladder, ioMap, ioTreeTable, fns[2].getAddress(), 5);
                }
            }
            case ZONE_RESET, ZONE_SET -> {
                if (fns[0].isNumber()) {
                    preRegisterAddressRange(ladder, ioMap, ioTreeTable, primary,
                            LadderArrayBlockOps.clampBlockLength(fns[0].getValue(),
                                    LadderExecutionState.MAX_PREREGISTER_LEN));
                }
            }
            case FILL_MOVE, ARRAY_SORT, BIT_SHIFT_LEFT, BIT_SHIFT_RIGHT, WORD_SHIFT_LEFT, WORD_SHIFT_RIGHT -> {
                int slot = (block == LadderBlock.ARRAY_SORT) ? 0 : 1;
                if (fns[slot].isNumber()) {
                    preRegisterAddressRange(ladder, ioMap, ioTreeTable, primary,
                            LadderArrayBlockOps.clampBlockLength(fns[slot].getValue(),
                                    LadderExecutionState.MAX_PREREGISTER_LEN));
                }
            }
            case BLOCK_MOVE -> {
                if (fns[1].isNumber()) {
                    int len = LadderArrayBlockOps.clampBlockLength(fns[1].getValue(),
                            LadderExecutionState.MAX_PREREGISTER_LEN);
                    if (!fns[0].isNumber()) {
                        preRegisterAddressRange(ladder, ioMap, ioTreeTable, fns[0].getAddress(), len);
                    }
                    preRegisterAddressRange(ladder, ioMap, ioTreeTable, primary, len);
                }
            }
            case ARRAY_SUM, ARRAY_MEAN, ARRAY_MIN, ARRAY_MAX, ARRAY_SEARCH, MULTIPLEX -> {
                int lenSlot = (block == LadderBlock.MULTIPLEX) ? 2 : 1;
                if (!fns[0].isNumber() && fns[lenSlot].isNumber()) {
                    preRegisterAddressRange(ladder, ioMap, ioTreeTable, fns[0].getAddress(),
                            LadderArrayBlockOps.clampBlockLength(fns[lenSlot].getValue(),
                                    LadderExecutionState.MAX_PREREGISTER_LEN));
                }
            }
            case DEMULTIPLEX -> {
                if (fns[2].isNumber()) {
                    preRegisterAddressRange(ladder, ioMap, ioTreeTable, primary,
                            LadderArrayBlockOps.clampBlockLength(fns[2].getValue(),
                                    LadderExecutionState.MAX_PREREGISTER_LEN));
                }
            }
            case FIFO_WRITE -> {
                if (fns[1].isNumber()) {
                    int cap = LadderArrayBlockOps.clampBlockLength(fns[1].getValue(),
                            LadderExecutionState.MAX_PREREGISTER_LEN - 1);
                    preRegisterAddressRange(ladder, ioMap, ioTreeTable, primary, cap + 1);
                }
            }
            case FIFO_READ, LIFO_READ -> {
                if (!fns[0].isNumber() && fns[1].isNumber()) {
                    int cap = LadderArrayBlockOps.clampBlockLength(fns[1].getValue(),
                            LadderExecutionState.MAX_PREREGISTER_LEN - 1);
                    preRegisterAddressRange(ladder, ioMap, ioTreeTable, fns[0].getAddress(), cap + 1);
                }
            }
            default -> {
            }
        }
    }

    private static void preRegisterAddressRange(Ladder ladder,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, String base, int count) {
        if ((base == null) || base.isEmpty() || LadderNumber.isNumber(base) || (count <= 0)) {
            return;
        }
        int limit = Math.min(count, LadderExecutionState.MAX_PREREGISTER_LEN);
        for (int k = 0; k < limit; k++) {
            String addr = Ladder.offsetAddress(base, k);
            registerIo(ioMap, ioTreeTable, ladder.addressIndex(addr), addr);
        }
    }

    private static void registerFunctionIo(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, LadderGrid grid, int functionIndex) {
        LadderGrid.BlockFunction fn = grid.getBlockFunctions()[functionIndex];
        if (!fn.isNumber()) {
            String functionAddress = fn.getAddress();
            if ((functionAddress != null) && !functionAddress.isEmpty() && !LadderNumber.isNumber(functionAddress)) {
                registerIo(ioMap, ioTreeTable, ladder.addressIndex(functionAddress), functionAddress);
            } else {
                state.writeNumericAddressError(ladder, grid);
            }
        }
    }

    private static void registerIo(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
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
}
