package ken.mizoguch.ladders;

import java.util.ArrayDeque;
import java.util.Deque;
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

    private enum FrameKind {
        CONNECT_LIST,
        INVERT,
        PULSE_RISING,
        PULSE_FALLING
    }

    private static final class EvalFrame {
        final FrameKind kind;
        final LadderGrid[] connectGrids;
        int nextPos;
        int activeBidx = -1;
        final int edgeBidx;

        EvalFrame(LadderGrid[] connectGrids) {
            this.kind = FrameKind.CONNECT_LIST;
            this.connectGrids = connectGrids;
            this.edgeBidx = -1;
        }

        EvalFrame(FrameKind kind, int edgeBidx) {
            this.kind = kind;
            this.connectGrids = null;
            this.edgeBidx = edgeBidx;
        }
    }

    private static boolean inBounds(int idx, int length) {
        return (idx >= 0) && (idx < length);
    }

    static boolean runRouteBegin(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, LadderGrid grid) {
        if (grid == null) {
            return false;
        }
        return evalFromConnectNumber(ladder, state, ioMap, grid.getInConnectNumber());
    }

    static boolean runRoute(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, LadderGrid grid) {
        if (grid == null) {
            return false;
        }
        return evalGridNode(ladder, state, ioMap, grid);
    }

    private static boolean evalFromConnectNumber(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, int connectNumber) {
        if (connectNumber == 1) {
            return true;
        }
        if (connectNumber <= 1) {
            return false;
        }
        LadderGrid[] connectGrids = ((state.outConnectGridArray_ != null)
                && (connectNumber < state.outConnectGridArray_.length))
                        ? state.outConnectGridArray_[connectNumber]
                        : null;
        if (connectGrids == null) {
            return false;
        }
        Deque<EvalFrame> stack = new ArrayDeque<>();
        stack.push(new EvalFrame(connectGrids));
        return drainEvalStack(ladder, state, ioMap, stack);
    }

    private static boolean evalGridNode(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, LadderGrid startGrid) {
        Deque<EvalFrame> stack = new ArrayDeque<>();
        Boolean immediate = pushGridEvaluation(ladder, state, ioMap, startGrid, stack);
        if (immediate != null) {
            return immediate;
        }
        return drainEvalStack(ladder, state, ioMap, stack);
    }

    private static boolean drainEvalStack(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, Deque<EvalFrame> stack) {
        boolean hasResult = false;
        boolean result = false;

        while (!stack.isEmpty()) {
            EvalFrame frame = stack.peek();
            if (frame.kind != FrameKind.CONNECT_LIST) {
                stack.pop();
                boolean up = result;
                result = switch (frame.kind) {
                    case INVERT -> !up;
                    case PULSE_RISING -> {
                        boolean edge = false;
                        if (inBounds(frame.edgeBidx, state.prevRungEdge_.length)) {
                            edge = up && !state.prevRungEdge_[frame.edgeBidx];
                            state.prevRungEdge_[frame.edgeBidx] = up;
                        }
                        yield edge;
                    }
                    case PULSE_FALLING -> {
                        boolean edge = false;
                        if (inBounds(frame.edgeBidx, state.prevRungEdge_.length)) {
                            edge = !up && state.prevRungEdge_[frame.edgeBidx];
                            state.prevRungEdge_[frame.edgeBidx] = up;
                        }
                        yield edge;
                    }
                    default -> false;
                };
                hasResult = true;
                continue;
            }

            if (hasResult) {
                hasResult = false;
                if (inBounds(frame.activeBidx, state.runConnectNumbers_.length)) {
                    state.runConnectNumbers_[frame.activeBidx] = result ? 1 : -1;
                }
                frame.activeBidx = -1;
                if (result) {
                    stack.pop();
                    hasResult = true;
                    continue;
                }
            }

            boolean resolved = false;
            while (frame.nextPos < frame.connectGrids.length) {
                LadderGrid candidate = frame.connectGrids[frame.nextPos++];
                if (candidate == null) {
                    continue;
                }
                int bidx = ladder.blockIndex(candidate);
                if (!inBounds(bidx, state.runConnectNumbers_.length)) {
                    continue;
                }
                int cached = state.runConnectNumbers_[bidx];
                if (cached > 0) {
                    stack.pop();
                    result = true;
                    hasResult = true;
                    resolved = true;
                    break;
                }
                if (cached == 0) {
                    state.runConnectNumbers_[bidx] = -2;
                    Boolean immediate = pushGridEvaluation(ladder, state, ioMap, candidate, stack);
                    if (immediate != null) {
                        state.runConnectNumbers_[bidx] = immediate ? 1 : -1;
                        if (immediate) {
                            stack.pop();
                            result = true;
                            hasResult = true;
                            resolved = true;
                            break;
                        }
                    } else {
                        frame.activeBidx = bidx;
                        resolved = true;
                        break;
                    }
                }
            }
            if (!resolved) {
                stack.pop();
                result = false;
                hasResult = true;
            }
        }
        return result;
    }

    /**
     * Evaluates the local condition of {@code grid}. Returns {@code Boolean.TRUE}/{@code FALSE}
     * if resolved immediately, or {@code null} after pushing upstream frames onto {@code stack}.
     */
    private static Boolean pushGridEvaluation(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, LadderGrid grid, Deque<EvalFrame> stack) {
        if (grid == null) {
            return Boolean.FALSE;
        }
        LadderBlock block = grid.getBlock();
        if (block == null) {
            return Boolean.FALSE;
        }
        if (!block.usesIoAddress()) {
            return switch (block) {
                case LOGIC_INVERT -> {
                    int cn = grid.getInConnectNumber();
                    if (cn == 1) {
                        yield Boolean.FALSE;
                    }
                    LadderGrid[] upstreams = upstreamGrids(state, cn);
                    if (upstreams == null) {
                        yield Boolean.TRUE;
                    }
                    stack.push(new EvalFrame(FrameKind.INVERT, -1));
                    stack.push(new EvalFrame(upstreams));
                    yield null;
                }
                case PULSE_RISING -> {
                    int bidx = ladder.blockIndex(grid);
                    int cn = grid.getInConnectNumber();
                    if (cn == 1) {
                        boolean edge = inBounds(bidx, state.prevRungEdge_.length) && !state.prevRungEdge_[bidx];
                        if (inBounds(bidx, state.prevRungEdge_.length)) {
                            state.prevRungEdge_[bidx] = true;
                        }
                        yield edge;
                    }
                    LadderGrid[] upstreams = upstreamGrids(state, cn);
                    if (upstreams == null) {
                        if (inBounds(bidx, state.prevRungEdge_.length)) {
                            state.prevRungEdge_[bidx] = false;
                        }
                        yield Boolean.FALSE;
                    }
                    stack.push(new EvalFrame(FrameKind.PULSE_RISING, bidx));
                    stack.push(new EvalFrame(upstreams));
                    yield null;
                }
                case PULSE_FALLING -> {
                    int bidx = ladder.blockIndex(grid);
                    int cn = grid.getInConnectNumber();
                    if (cn == 1) {
                        if (inBounds(bidx, state.prevRungEdge_.length)) {
                            state.prevRungEdge_[bidx] = true;
                        }
                        yield Boolean.FALSE;
                    }
                    LadderGrid[] upstreams = upstreamGrids(state, cn);
                    if (upstreams == null) {
                        boolean edge = inBounds(bidx, state.prevRungEdge_.length) && state.prevRungEdge_[bidx];
                        if (inBounds(bidx, state.prevRungEdge_.length)) {
                            state.prevRungEdge_[bidx] = false;
                        }
                        yield edge;
                    }
                    stack.push(new EvalFrame(FrameKind.PULSE_FALLING, bidx));
                    stack.push(new EvalFrame(upstreams));
                    yield null;
                }
                case ALWAYS_ON -> pushUpstreamOrImmediate(state, grid.getInConnectNumber(), stack);
                case ALWAYS_OFF -> Boolean.FALSE;
                case FIRST_SCAN -> (state.scanCount_ == 1L)
                        ? pushUpstreamOrImmediate(state, grid.getInConnectNumber(), stack)
                        : Boolean.FALSE;
                case CLOCK_100MS -> (((state.elapsedTimeNs_ / 1_000_000L) % 100L) < 50L)
                        ? pushUpstreamOrImmediate(state, grid.getInConnectNumber(), stack)
                        : Boolean.FALSE;
                case CLOCK_1S -> (((state.elapsedTimeNs_ / 1_000_000L) % 1000L) < 500L)
                        ? pushUpstreamOrImmediate(state, grid.getInConnectNumber(), stack)
                        : Boolean.FALSE;
                default -> Boolean.FALSE;
            };
        }

        int idx = ladder.addressIndex(grid.getAddress());
        if (!checkRunIo(ladder, state, ioMap, idx, grid)) {
            return Boolean.FALSE;
        }

        LadderIo io = ioMap.get(idx).get(grid.getAddress());
        boolean localOn = switch (block) {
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

        if (!localOn) {
            return Boolean.FALSE;
        }
        int cn = grid.getInConnectNumber();
        if (cn > 1) {
            LadderGrid[] upstreams = upstreamGrids(state, cn);
            if (upstreams == null) {
                return Boolean.FALSE;
            }
            stack.push(new EvalFrame(upstreams));
            return null;
        }
        return Boolean.TRUE;
    }

    private static LadderGrid[] upstreamGrids(LadderExecutionState state, int connectNumber) {
        if ((connectNumber > 1) && (state.outConnectGridArray_ != null)
                && (connectNumber < state.outConnectGridArray_.length)) {
            return state.outConnectGridArray_[connectNumber];
        }
        return null;
    }

    private static Boolean pushUpstreamOrImmediate(LadderExecutionState state, int cn, Deque<EvalFrame> stack) {
        if (cn == 1) {
            return Boolean.TRUE;
        }
        LadderGrid[] upstreams = upstreamGrids(state, cn);
        if (upstreams == null) {
            return Boolean.FALSE;
        }
        stack.push(new EvalFrame(upstreams));
        return null;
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
            if (inBounds(bidx, state.runConnectNumbers_.length)
                    && inBounds(bidx, state.visitedInScan_.length)
                    && (state.runConnectNumbers_[bidx] != 0)) {
                state.visitedInScan_[bidx] = true;
                state.runConnectNumbers_[bidx] = 0;
            }
        }
    }
}
