package ken.mizoguch.ladders;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Evaluates upstream ladder contact/comparison power flow with zero per-cell heap allocation,
 * delegating comparison instructions to {@link LadderComparisonEvaluator}.
 */
final class LadderRungEvaluator {

    private LadderRungEvaluator() {
    }

    static boolean checkRunIo(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, int idx, LadderGrid grid) {
        LadderBlock block = grid.getBlock();
        if (block == null) {
            return false;
        }
        if (block.usesIoAddress()) {
            String address = grid.getAddress();
            if ((address == null) || address.isEmpty()) {
                return state.writeRunIoError(ladder, grid, "");
            }
            if ((idx < 0) || (idx >= ioMap.size()) || (ioMap.get(idx).get(address) == null)) {
                return state.writeRunIoError(ladder, grid, address);
            }
        }

        LadderGrid.BlockFunction[] functions = grid.getBlockFunctions();
        int size = Math.min(block.operandCount(), functions.length);
        for (int index = 0; index < size; index++) {
            if (functions[index].isNumber()) {
                if (block.requiresAddressOperand(index)) {
                    return state.writeRunIoError(ladder, grid, "");
                }
                continue;
            }
            String fnAddr = functions[index].getAddress();
            if ((fnAddr == null) || fnAddr.isEmpty()) {
                return state.writeRunIoError(ladder, grid, "");
            }
            int funcIdx = ladder.addressIndex(fnAddr);
            if ((funcIdx < 0) || (funcIdx >= ioMap.size()) || (ioMap.get(funcIdx).get(fnAddr) == null)) {
                return state.writeRunIoError(ladder, grid, fnAddr);
            }
        }
        return true;
    }

    static boolean runRouteBegin(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, LadderGrid grid) {
        if (grid != null) {
            int connectNumber = grid.getInConnectNumber();

            if (connectNumber > 1) {
                LadderGrid[] connectGrids = ((state.outConnectGridArray_ != null)
                        && (connectNumber < state.outConnectGridArray_.length))
                                ? state.outConnectGridArray_[connectNumber]
                                : null;
                if (connectGrids == null) {
                    return false;
                }
                for (LadderGrid ladderGrid : connectGrids) {
                    int bidx = ladder.blockIndex(ladderGrid);
                    if (state.runConnectNumbers_[bidx] == 0) {
                        state.runConnectNumbers_[bidx] = -2;
                        if (runRoute(ladder, state, ioMap, ladderGrid)) {
                            state.runConnectNumbers_[bidx] = 1;
                            return true;
                        }
                        state.runConnectNumbers_[bidx] = -1;
                    } else if (state.runConnectNumbers_[bidx] > 0) {
                        return true;
                    }
                }
            } else if (connectNumber == 1) {
                return true;
            }
        }
        return false;
    }

    static boolean runRoute(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, LadderGrid grid) {
        if (grid != null) {
            LadderBlock block = grid.getBlock();
            if (block == null) {
                return false;
            }
            if (!block.usesIoAddress()) {
                return switch (block) {
                    case LOGIC_INVERT -> !runRouteBegin(ladder, state, ioMap, grid);
                    case PULSE_RISING -> {
                        boolean up = runRouteBegin(ladder, state, ioMap, grid);
                        int bidx = ladder.blockIndex(grid);
                        boolean edge = up && !state.prevRungEdge_[bidx];
                        state.prevRungEdge_[bidx] = up;
                        yield edge;
                    }
                    case PULSE_FALLING -> {
                        boolean up = runRouteBegin(ladder, state, ioMap, grid);
                        int bidx = ladder.blockIndex(grid);
                        boolean edge = !up && state.prevRungEdge_[bidx];
                        state.prevRungEdge_[bidx] = up;
                        yield edge;
                    }
                    case ALWAYS_ON -> runRouteBegin(ladder, state, ioMap, grid);
                    case ALWAYS_OFF -> false;
                    case FIRST_SCAN -> (state.scanCount_ == 1L) && runRouteBegin(ladder, state, ioMap, grid);
                    case CLOCK_100MS -> (((state.elapsedTimeNs_ / 1_000_000L) % 100L) < 50L)
                            && runRouteBegin(ladder, state, ioMap, grid);
                    case CLOCK_1S -> (((state.elapsedTimeNs_ / 1_000_000L) % 1000L) < 500L)
                            && runRouteBegin(ladder, state, ioMap, grid);
                    default -> false;
                };
            }

            int idx = ladder.addressIndex(grid.getAddress());
            if (!checkRunIo(ladder, state, ioMap, idx, grid)) {
                return false;
            }

            LadderIo io = ioMap.get(idx).get(grid.getAddress());
            boolean result = switch (block) {
                case LOAD -> io.isLd();
                case LOAD_NOT -> !io.isLd();
                case LOAD_RISING -> io.isLdRising();
                case LOAD_RISING_NOT -> !io.isLdRising();
                case LOAD_FALLING -> io.isLdFalling();
                case LOAD_FALLING_NOT -> !io.isLdFalling();
                case COMPARISON_EQUAL, COMPARISON_NOT_EQUAL, COMPARISON_LESS, COMPARISON_LESS_EQUAL,
                        COMPARISON_GREATER, COMPARISON_GREATER_EQUAL,
                        COMPARISON_AND_BITS, COMPARISON_OR_BITS, COMPARISON_XOR_BITS,
                        COMPARISON_BIT_TEST, COMPARISON_BIT_TEST_NOT ->
                    LadderComparisonEvaluator.isEnergized(block, io.getValue(),
                            functionValue(ladder, ioMap, grid, 0), 0.0);
                case COMPARISON_IN_RANGE, COMPARISON_OUT_RANGE ->
                    LadderComparisonEvaluator.isEnergized(block, io.getValue(),
                            functionValue(ladder, ioMap, grid, 0),
                            functionValue(ladder, ioMap, grid, 1));
                default -> false;
            };

            if (result) {
                int connectNumber = grid.getInConnectNumber();
                if (connectNumber > 1) {
                    LadderGrid[] connectGrids = ((state.outConnectGridArray_ != null)
                            && (connectNumber < state.outConnectGridArray_.length))
                                    ? state.outConnectGridArray_[connectNumber]
                                    : null;
                    if (connectGrids == null) {
                        return false;
                    }
                    for (LadderGrid ladderGrid : connectGrids) {
                        int bidx = ladder.blockIndex(ladderGrid);
                        if (state.runConnectNumbers_[bidx] == 0) {
                            state.runConnectNumbers_[bidx] = -2;
                            if (runRoute(ladder, state, ioMap, ladderGrid)) {
                                state.runConnectNumbers_[bidx] = 1;
                                return true;
                            }
                            state.runConnectNumbers_[bidx] = -1;
                        } else if (state.runConnectNumbers_[bidx] > 0) {
                            return true;
                        }
                    }
                } else {
                    return true;
                }
            }
        }
        return false;
    }

    static double functionValue(Ladder ladder, CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            LadderGrid grid, int function) {
        if (grid.getBlockFunctions()[function].isNumber()) {
            return grid.getBlockFunctions()[function].getValue();
        }
        return ioMap.get(functionIndex(ladder, grid, function))
                .get(grid.getBlockFunctions()[function].getAddress()).getValue();
    }

    private static int functionIndex(Ladder ladder, LadderGrid grid, int function) {
        if (grid.getBlockFunctions()[function].getAddress().startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
            return ladder.getIdx();
        }
        return LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
    }

    static void markAndClearContactCache(Ladder ladder, LadderExecutionState state) {
        List<LadderGrid> inGrids = ladder.getInGrids();
        for (int i = 0, inSize = inGrids.size(); i < inSize; i++) {
            int bidx = ladder.blockIndex(inGrids.get(i));
            if (state.runConnectNumbers_[bidx] != 0) {
                state.visitedInScan_[bidx] = true;
                state.runConnectNumbers_[bidx] = 0;
            }
        }
    }
}
