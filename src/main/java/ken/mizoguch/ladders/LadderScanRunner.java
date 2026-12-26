package ken.mizoguch.ladders;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Orchestrates a single PLC scan pass over compiled ladder rungs, handling flow control
 * (MC/MCR, JMP/LBL, CALL/SBR/RET, FOR/NEXT/BREAK, END), instruction dispatch, and edge
 * history maintenance.
 */
final class LadderScanRunner {

    private LadderScanRunner() {
    }

    static void run(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, long cycleTime, boolean scriptEnable) {
        state.scanCount_++;
        Arrays.fill(state.runConnectNumbers_, 0);
        Arrays.fill(state.visitedInScan_, false);
        state.writtenIoThisScan_.clear();
        state.mcZones_.clear();
        state.mcStates_.clear();

        List<LadderGrid> outGrids = ladder.getOutGrids();
        boolean mcActive = true;
        int jumpCount = 0;
        boolean endedEarly = false;
        int endedRow = -1;
        int callDepth = 0;
        int callCount = 0;
        int loopDepth = 0;
        int loopIters = 0;

        try {
            for (int index = 0, size = outGrids.size(); index < size; index++) {
                LadderGrid grid = outGrids.get(index);
                LadderBlock block = grid.getBlock();
                int bidx = ladder.blockIndex(grid);
                if ((bidx < 0) || (bidx >= state.visitedInScan_.length) || (bidx >= state.runConnectNumbers_.length)) {
                    continue;
                }
                state.visitedInScan_[bidx] = true;

                if (block == LadderBlock.MASTER_CONTROL_RESET) {
                    mcActive = popMcZone(state, grid.getAddress());
                    state.runConnectNumbers_[bidx] = mcActive ? 1 : -1;
                    continue;
                }
                if ((block == LadderBlock.LABEL) || (block == LadderBlock.NOP)) {
                    state.runConnectNumbers_[bidx] = mcActive ? 1 : -1;
                    continue;
                }
                if (block == LadderBlock.JUMP) {
                    if (mcActive && LadderRungEvaluator.runRouteBegin(ladder, state, ioMap, grid)) {
                        Integer target = (grid.getAddress() != null)
                                ? state.labelIndexMap_.get(grid.getAddress())
                                : null;
                        if ((target != null) && (jumpCount < LadderExecutionState.MAX_JUMPS_PER_SCAN)) {
                            jumpCount++;
                            if (target <= index) {
                                LadderRungEvaluator.markAndClearContactCache(ladder, state);
                            }
                            state.runConnectNumbers_[bidx] = 1;
                            index = target;
                            continue;
                        }
                    }
                    state.runConnectNumbers_[bidx] = -1;
                    continue;
                }
                if (block == LadderBlock.CALL) {
                    if (mcActive && LadderRungEvaluator.runRouteBegin(ladder, state, ioMap, grid)) {
                        String callAddr = grid.getAddress();
                        Integer target = (callAddr != null) ? state.sbrIndexMap_.get(callAddr) : null;
                        if ((target == null) && (callAddr != null)) {
                            target = state.labelIndexMap_.get(callAddr);
                        }
                        if ((target != null) && (callDepth < LadderExecutionState.MAX_CALL_DEPTH)
                                && (callCount < LadderExecutionState.MAX_LOOP_ITERS_PER_SCAN)) {
                            callCount++;
                            state.callReturnStack_[callDepth++] = index;
                            LadderRungEvaluator.markAndClearContactCache(ladder, state);
                            state.runConnectNumbers_[bidx] = 1;
                            index = target;
                            continue;
                        }
                    }
                    state.runConnectNumbers_[bidx] = -1;
                    continue;
                }
                if (block == LadderBlock.SUBROUTINE) {
                    if (callDepth > 0) {
                        LadderRungEvaluator.markAndClearContactCache(ladder, state);
                        index = state.callReturnStack_[--callDepth];
                        continue;
                    }
                    state.runConnectNumbers_[bidx] = mcActive ? 1 : -1;
                    index = state.sbrToRetMap_.getOrDefault(index, size - 1);
                    continue;
                }
                if (block == LadderBlock.RETURN) {
                    if (mcActive && LadderRungEvaluator.runRouteBegin(ladder, state, ioMap, grid)) {
                        state.runConnectNumbers_[bidx] = 1;
                        if (callDepth > 0) {
                            LadderRungEvaluator.markAndClearContactCache(ladder, state);
                            index = state.callReturnStack_[--callDepth];
                            continue;
                        }
                    } else {
                        state.runConnectNumbers_[bidx] = -1;
                    }
                    continue;
                }
                if (block == LadderBlock.NEXT_LOOP) {
                    if (loopDepth > 0) {
                        if (mcActive && (loopIters < LadderExecutionState.MAX_LOOP_ITERS_PER_SCAN)) {
                            loopIters++;
                            int top = loopDepth - 1;
                            state.loopCur_[top]++;
                            if (state.loopCur_[top] < state.loopLimit_[top]) {
                                LadderIo loopVar = state.loopIo_[top];
                                if (loopVar != null) {
                                    loopVar.setValue(state.loopCur_[top]);
                                    state.writtenIoThisScan_.add(loopVar);
                                }
                                LadderRungEvaluator.markAndClearContactCache(ladder, state);
                                state.runConnectNumbers_[bidx] = 1;
                                index = state.loopForIdx_[top];
                                continue;
                            }
                        }
                        loopDepth--;
                        state.loopIo_[loopDepth] = null;
                        state.runConnectNumbers_[bidx] = mcActive ? 1 : -1;
                    } else {
                        state.runConnectNumbers_[bidx] = -1;
                    }
                    continue;
                }
                if (block == LadderBlock.BREAK_LOOP) {
                    if (mcActive && LadderRungEvaluator.runRouteBegin(ladder, state, ioMap, grid)) {
                        state.runConnectNumbers_[bidx] = 1;
                        if (loopDepth > 0) {
                            int top = loopDepth - 1;
                            int nextIdx = state.loopNextIdx_[top];
                            loopDepth--;
                            state.loopIo_[loopDepth] = null;
                            LadderRungEvaluator.markAndClearContactCache(ladder, state);
                            index = nextIdx;
                            continue;
                        }
                    } else {
                        state.runConnectNumbers_[bidx] = -1;
                    }
                    continue;
                }
                if (block == LadderBlock.END) {
                    if (mcActive && LadderRungEvaluator.runRouteBegin(ladder, state, ioMap, grid)) {
                        state.runConnectNumbers_[bidx] = 1;
                        endedEarly = true;
                        endedRow = grid.getRowIndex();
                        break;
                    }
                    state.runConnectNumbers_[bidx] = -1;
                    continue;
                }

                int idx = ladder.addressIndex(grid.getAddress());
                if (!LadderRungEvaluator.checkRunIo(ladder, state, ioMap, idx, grid)) {
                    state.runConnectNumbers_[bidx] = -1;
                    if (block == LadderBlock.MASTER_CONTROL) {
                        state.mcZones_.add((grid.getAddress() != null) ? grid.getAddress() : "");
                        state.mcStates_.add(Boolean.FALSE);
                        mcActive = false;
                    } else if (block == LadderBlock.FOR_LOOP) {
                        Integer nextIdx = state.forToNextMap_.get(index);
                        if (nextIdx != null) {
                            index = nextIdx;
                        }
                    }
                    continue;
                }

                LadderIo io = ioMap.get(idx).get(grid.getAddress());
                boolean rungOn = mcActive && LadderRungEvaluator.runRouteBegin(ladder, state, ioMap, grid);

                if (block == LadderBlock.MASTER_CONTROL) {
                    io.setValue(rungOn ? 1.0 : 0.0);
                    state.writtenIoThisScan_.add(io);
                    state.runConnectNumbers_[bidx] = rungOn ? 1 : -1;
                    state.mcZones_.add(grid.getAddress());
                    state.mcStates_.add(rungOn);
                    mcActive = mcActive && rungOn;
                    continue;
                }
                if (block == LadderBlock.FOR_LOOP) {
                    Integer nextIdx = state.forToNextMap_.get(index);
                    double rawLimit = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                    int limit = Double.isFinite(rawLimit)
                            ? Math.max(0, Math.min((int) rawLimit, LadderExecutionState.MAX_FOR_ITERATIONS))
                            : 0;
                    if (rungOn && (limit > 0) && (nextIdx != null)
                            && (loopDepth < LadderExecutionState.MAX_LOOP_DEPTH)) {
                        state.loopForIdx_[loopDepth] = index;
                        state.loopNextIdx_[loopDepth] = nextIdx;
                        state.loopCur_[loopDepth] = 0;
                        state.loopLimit_[loopDepth] = limit;
                        state.loopIo_[loopDepth] = io;
                        loopDepth++;
                        io.setValue(0.0);
                        state.writtenIoThisScan_.add(io);
                        LadderRungEvaluator.markAndClearContactCache(ladder, state);
                        state.runConnectNumbers_[bidx] = 1;
                    } else {
                        io.setValue(0.0);
                        state.writtenIoThisScan_.add(io);
                        state.runConnectNumbers_[bidx] = -1;
                        if (nextIdx != null) {
                            index = nextIdx;
                        }
                    }
                    continue;
                }

                if (rungOn) {
                    if (!LadderArrayBlockOps.execute(ladder, state, ioMap, grid, io, block, bidx)) {
                        LadderScalarOps.executeOn(ladder, state, ioMap, grid, io, block, bidx, cycleTime,
                                scriptEnable);
                    }
                } else {
                    LadderScalarOps.executeOff(ladder, state, ioMap, grid, io, block, bidx, cycleTime, mcActive);
                }
            }

            // Update edge history for any unvisited MEP/MEF contacts (e.g., short-circuited downstream)
            List<LadderGrid> inGrids = ladder.getInGrids();
            for (int i = 0, inSize = inGrids.size(); i < inSize; i++) {
                LadderGrid inGrid = inGrids.get(i);
                LadderBlock inBlock = inGrid.getBlock();
                if ((inBlock == LadderBlock.PULSE_RISING) || (inBlock == LadderBlock.PULSE_FALLING)) {
                    int bidx = ladder.blockIndex(inGrid);
                    if ((bidx < 0) || (bidx >= state.visitedInScan_.length)
                            || (bidx >= state.runConnectNumbers_.length) || (bidx >= state.prevRungEdge_.length)) {
                        continue;
                    }
                    if (!state.visitedInScan_[bidx] && (state.runConnectNumbers_[bidx] == 0)
                            && (!endedEarly || (inGrid.getRowIndex() <= endedRow))) {
                        state.prevRungEdge_[bidx] = LadderRungEvaluator.runRouteBegin(ladder, state, ioMap, inGrid);
                    }
                }
            }
            state.elapsedTimeNs_ += Math.max(0L, cycleTime);
        } finally {
            Arrays.fill(state.loopIo_, null);
            state.writtenIoThisScan_.clear();
            state.mcZones_.clear();
            state.mcStates_.clear();
        }
    }

    private static boolean popMcZone(LadderExecutionState state, String zoneName) {
        if (zoneName != null) {
            for (int i = state.mcZones_.size() - 1; i >= 0; i--) {
                if (zoneName.equals(state.mcZones_.get(i))) {
                    while (state.mcZones_.size() > i) {
                        state.mcZones_.remove(state.mcZones_.size() - 1);
                        state.mcStates_.remove(state.mcStates_.size() - 1);
                    }
                    break;
                }
            }
        }
        for (Boolean b : state.mcStates_) {
            if (!Boolean.TRUE.equals(b)) {
                return false;
            }
        }
        return true;
    }
}
