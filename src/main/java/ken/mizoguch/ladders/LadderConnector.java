package ken.mizoguch.ladders;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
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
        if (ladder == null) {
            return;
        }
        int column = ladder.getColumn();
        int row = ladder.getRow();
        if ((column <= 0) || (row <= 0)) {
            return;
        }
        LadderGrid[] gridUps = new LadderGrid[column];
        LadderGrid grid, gridLeft;
        int columnIndex, rowIndex;

        for (rowIndex = 1; rowIndex < row; rowIndex++) {
            gridLeft = null;
            for (columnIndex = 1; columnIndex < column; columnIndex++) {
                grid = ladder.findGrid(columnIndex, rowIndex);
                if (grid == null) {
                    gridUps[columnIndex] = null;
                    gridLeft = null;
                    continue;
                }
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

    private static final class CycleFrame {
        final int idx;
        final LadderGrid[] upstreams;
        int nextPos;

        CycleFrame(int idx, LadderGrid[] upstreams) {
            this.idx = idx;
            this.upstreams = upstreams;
            this.nextPos = 0;
        }
    }

    private static void detectCycleFrom(Ladder ladder, LadderExecutionState state, LadderGrid startGrid, int[] color) {
        if (startGrid == null) {
            return;
        }
        int startIdx = ladder.blockIndex(startGrid);
        if ((startIdx < 0) || (startIdx >= color.length) || (color[startIdx] == 2)) {
            return;
        }
        if (color[startIdx] == 1) {
            state.writeCycleError(ladder, startGrid);
            return;
        }
        Deque<CycleFrame> stack = new ArrayDeque<>();
        color[startIdx] = 1;
        stack.push(new CycleFrame(startIdx, upstreamsFor(state, startGrid)));

        while (!stack.isEmpty()) {
            CycleFrame frame = stack.peek();
            if ((frame.upstreams == null) || (frame.nextPos >= frame.upstreams.length)) {
                color[frame.idx] = 2;
                stack.pop();
                continue;
            }
            LadderGrid upstream = frame.upstreams[frame.nextPos++];
            if (upstream == null) {
                continue;
            }
            int upIdx = ladder.blockIndex(upstream);
            if ((upIdx < 0) || (upIdx >= color.length)) {
                continue;
            }
            if (color[upIdx] == 1) {
                state.writeCycleError(ladder, upstream);
            } else if (color[upIdx] == 0) {
                color[upIdx] = 1;
                stack.push(new CycleFrame(upIdx, upstreamsFor(state, upstream)));
            }
        }
    }

    private static LadderGrid[] upstreamsFor(LadderExecutionState state, LadderGrid grid) {
        int connectNumber = grid.getInConnectNumber();
        if ((connectNumber > 1) && (state.outConnectGridArray_ != null)
                && (connectNumber < state.outConnectGridArray_.length)) {
            return state.outConnectGridArray_[connectNumber];
        }
        return null;
    }

    private static final class ConnectFrame {
        final LadderGrid grid;
        final int connectNumber;
        int phase;

        ConnectFrame(LadderGrid grid, int connectNumber) {
            this.grid = grid;
            this.connectNumber = connectNumber;
            this.phase = 0;
        }
    }

    private static int connectRoute(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            TreeTableView<LadderTreeTableIo> ioTreeTable, LadderGrid startGrid, int startConnectNumber,
            int connectNumberLast) {
        if (startGrid == null) {
            return connectNumberLast;
        }
        Deque<ConnectFrame> stack = new ArrayDeque<>();
        stack.push(new ConnectFrame(startGrid, startConnectNumber));

        while (!stack.isEmpty()) {
            ConnectFrame frame = stack.peek();
            LadderGrid grid = frame.grid;
            int connectNumber = frame.connectNumber;
            switch (frame.phase) {
                case 0 -> {
                    frame.phase = 1;
                    int bidx = ladder.blockIndex(grid);
                    if ((bidx < 0) || (bidx >= state.connectNumbers_.length)) {
                        stack.pop();
                        continue;
                    }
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
                }
                case 1 -> {
                    frame.phase = 2;
                    LadderGrid lgrid = grid.getLeftLadderGrid();
                    if ((lgrid != null) && (lgrid.getBlock() == LadderBlock.CONNECT_LINE)) {
                        int lidx = ladder.blockIndex(lgrid);
                        if ((lidx >= 0) && (lidx < state.connectNumbers_.length)) {
                            if (state.connectNumbers_[lidx] == 0) {
                                stack.push(new ConnectFrame(lgrid, connectNumber));
                            } else if (state.connectNumbers_[lidx] != connectNumber) {
                                state.writeConnectError(ladder, grid, lgrid);
                            }
                        }
                    }
                }
                case 2 -> {
                    frame.phase = 3;
                    LadderGrid ugrid = grid.getUpLadderGrid();
                    if ((ugrid != null) && grid.isVertical()) {
                        int uidx = ladder.blockIndex(ugrid);
                        if ((uidx >= 0) && (uidx < state.connectNumbers_.length)) {
                            if (state.connectNumbers_[uidx] == 0) {
                                stack.push(new ConnectFrame(ugrid, connectNumber));
                            } else if (state.connectNumbers_[uidx] != connectNumber) {
                                state.writeConnectError(ladder, grid, ugrid);
                            }
                        }
                    }
                }
                case 3 -> {
                    frame.phase = 4;
                    LadderGrid rgrid = grid.getRightLadderGrid();
                    if (rgrid != null) {
                        int ridx = ladder.blockIndex(rgrid);
                        if ((ridx >= 0) && (ridx < state.connectNumbers_.length)) {
                            if (grid.getBlock() == LadderBlock.CONNECT_LINE) {
                                if (state.connectNumbers_[ridx] == 0) {
                                    stack.push(new ConnectFrame(rgrid, connectNumber));
                                } else if (state.connectNumbers_[ridx] != connectNumber) {
                                    state.writeConnectError(ladder, grid, rgrid);
                                }
                            } else if ((grid.getBlock() != null) && grid.getBlock().isContact()) {
                                if (state.connectNumbers_[ridx] == 0) {
                                    int nextConnect = connectNumberLast + 1;
                                    connectNumberLast = nextConnect;
                                    grid.setOutConnectNumber(nextConnect);
                                    state.outConnectGrids_.computeIfAbsent(nextConnect, k -> new ArrayList<>())
                                            .add(grid);
                                    stack.push(new ConnectFrame(rgrid, nextConnect));
                                } else if (grid.getOutConnectNumber() == 0) {
                                    int targetConnect = state.connectNumbers_[ridx];
                                    if (targetConnect == connectNumber) {
                                        state.writeConnectError(ladder, grid, rgrid);
                                    } else {
                                        grid.setOutConnectNumber(targetConnect);
                                        state.outConnectGrids_.computeIfAbsent(targetConnect, k -> new ArrayList<>())
                                                .add(grid);
                                    }
                                }
                            }
                        }
                    }
                }
                case 4 -> {
                    frame.phase = 5;
                    LadderGrid dgrid = grid.getDownLadderGrid();
                    if ((dgrid != null) && grid.isVerticalOr()) {
                        int didx = ladder.blockIndex(dgrid);
                        if ((didx >= 0) && (didx < state.connectNumbers_.length)) {
                            if (state.connectNumbers_[didx] == 0) {
                                stack.push(new ConnectFrame(dgrid, connectNumber));
                            } else if (state.connectNumbers_[didx] != connectNumber) {
                                state.writeConnectError(ladder, grid, dgrid);
                            }
                        }
                    }
                }
                default -> stack.pop();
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
