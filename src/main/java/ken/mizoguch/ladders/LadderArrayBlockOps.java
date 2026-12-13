package ken.mizoguch.ladders;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Executes block, array, queue, shift-register, and real-time clock instructions without
 * per-scan heap allocations.
 */
final class LadderArrayBlockOps {

    private LadderArrayBlockOps() {
    }

    static boolean execute(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            LadderGrid grid, LadderIo io, LadderBlock block, int bidx) {
        switch (block) {
            case BLOCK_MOVE -> {
                String srcBase = grid.getBlockFunctions()[0].getAddress();
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1),
                        LadderExecutionState.MAX_BLOCK_LEN);
                double[] buf = state.blockScratch_;
                for (int k = 0; k < len; k++) {
                    buf[k] = resolveOrCreateValue(ladder, ioMap, Ladder.offsetAddress(srcBase, k));
                }
                for (int k = 0; k < len; k++) {
                    LadderIo dstIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(grid.getAddress(), k));
                    if (dstIo != null) {
                        dstIo.setValue(buf[k]);
                        state.writtenIoThisScan_.add(dstIo);
                    }
                }
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case FILL_MOVE -> {
                double fillVal = finiteOrZero(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0));
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1),
                        LadderExecutionState.MAX_BLOCK_LEN);
                for (int k = 0; k < len; k++) {
                    LadderIo dstIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(grid.getAddress(), k));
                    if (dstIo != null) {
                        dstIo.setValue(fillVal);
                        state.writtenIoThisScan_.add(dstIo);
                    }
                }
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case ZONE_RESET -> {
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderExecutionState.MAX_BLOCK_LEN);
                for (int k = 0; k < len; k++) {
                    LadderIo dstIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(grid.getAddress(), k));
                    if (dstIo != null) {
                        dstIo.resetValue();
                        state.writtenIoThisScan_.add(dstIo);
                    }
                }
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case ZONE_SET -> {
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderExecutionState.MAX_BLOCK_LEN);
                for (int k = 0; k < len; k++) {
                    LadderIo dstIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(grid.getAddress(), k));
                    if (dstIo != null) {
                        dstIo.setValue(1.0);
                        state.writtenIoThisScan_.add(dstIo);
                    }
                }
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case ARRAY_SUM, ARRAY_MEAN, ARRAY_MIN, ARRAY_MAX -> {
                String srcBase = grid.getBlockFunctions()[0].getAddress();
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1),
                        LadderExecutionState.MAX_BLOCK_LEN);
                if (len == 0) {
                    io.setValue(0.0);
                } else {
                    double sum = 0.0;
                    double min = Double.POSITIVE_INFINITY;
                    double max = Double.NEGATIVE_INFINITY;
                    for (int k = 0; k < len; k++) {
                        double v = finiteOrZero(resolveOrCreateValue(ladder, ioMap, Ladder.offsetAddress(srcBase, k)));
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
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case ARRAY_SORT -> {
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderExecutionState.MAX_BLOCK_LEN);
                double dir = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                double[] vals = state.blockScratch_;
                for (int k = 0; k < len; k++) {
                    vals[k] = finiteOrZero(resolveOrCreateValue(ladder, ioMap,
                            Ladder.offsetAddress(grid.getAddress(), k)));
                }
                Arrays.sort(vals, 0, len);
                boolean descending = Double.isFinite(dir) && (dir != 0.0);
                for (int k = 0; k < len; k++) {
                    LadderIo dstIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(grid.getAddress(), k));
                    if (dstIo != null) {
                        dstIo.setValue(vals[descending ? (len - 1 - k) : k]);
                        state.writtenIoThisScan_.add(dstIo);
                    }
                }
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case ARRAY_SEARCH -> {
                String srcBase = grid.getBlockFunctions()[0].getAddress();
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1),
                        LadderExecutionState.MAX_BLOCK_LEN);
                double key = finiteOrZero(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2));
                int found = -1;
                for (int k = 0; k < len; k++) {
                    double v = finiteOrZero(resolveOrCreateValue(ladder, ioMap, Ladder.offsetAddress(srcBase, k)));
                    if (v == key) {
                        found = k;
                        break;
                    }
                }
                io.setValue(found);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case MULTIPLEX -> {
                String srcBase = grid.getBlockFunctions()[0].getAddress();
                double idxVal = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2),
                        LadderExecutionState.MAX_BLOCK_LEN);
                double res = 0.0;
                if (Double.isFinite(idxVal)) {
                    long sel = (long) idxVal;
                    if ((sel >= 0L) && (sel < len)) {
                        res = finiteOrZero(resolveOrCreateValue(ladder, ioMap,
                                Ladder.offsetAddress(srcBase, (int) sel)));
                    }
                }
                io.setValue(res);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case DEMULTIPLEX -> {
                double idxVal = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                double val = finiteOrZero(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2),
                        LadderExecutionState.MAX_BLOCK_LEN);
                if (Double.isFinite(idxVal)) {
                    long sel = (long) idxVal;
                    if ((sel >= 0L) && (sel < len)) {
                        LadderIo dstIo = resolveOrCreateIo(ladder, ioMap,
                                Ladder.offsetAddress(grid.getAddress(), (int) sel));
                        if (dstIo != null) {
                            dstIo.setValue(val);
                            state.writtenIoThisScan_.add(dstIo);
                        }
                    }
                }
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case FIFO_WRITE -> {
                double val = finiteOrZero(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0));
                int cap = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1),
                        LadderExecutionState.MAX_BLOCK_LEN - 1);
                int cnt = Math.max(0, (int) finiteOrZero(io.getValue()));
                if (cnt < cap) {
                    LadderIo slotIo = resolveOrCreateIo(ladder, ioMap,
                            Ladder.offsetAddress(grid.getAddress(), cnt + 1));
                    if (slotIo != null) {
                        slotIo.setValue(val);
                        state.writtenIoThisScan_.add(slotIo);
                    }
                    io.setValue(cnt + 1);
                    state.writtenIoThisScan_.add(io);
                }
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case FIFO_READ -> {
                String baseAddr = grid.getBlockFunctions()[0].getAddress();
                LadderIo baseIo = resolveOrCreateIo(ladder, ioMap, baseAddr);
                int cap = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1),
                        LadderExecutionState.MAX_BLOCK_LEN - 1);
                int cnt = (baseIo != null) ? Math.min(Math.max(0, (int) finiteOrZero(baseIo.getValue())), cap) : 0;
                if (cnt > 0) {
                    io.setValue(finiteOrZero(resolveOrCreateValue(ladder, ioMap, Ladder.offsetAddress(baseAddr, 1))));
                    for (int k = 1; k < cnt; k++) {
                        LadderIo cur = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(baseAddr, k));
                        double nextVal = finiteOrZero(
                                resolveOrCreateValue(ladder, ioMap, Ladder.offsetAddress(baseAddr, k + 1)));
                        if (cur != null) {
                            cur.setValue(nextVal);
                            state.writtenIoThisScan_.add(cur);
                        }
                    }
                    LadderIo tailIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(baseAddr, cnt));
                    if (tailIo != null) {
                        tailIo.setValue(0.0);
                        state.writtenIoThisScan_.add(tailIo);
                    }
                    baseIo.setValue(cnt - 1);
                    state.writtenIoThisScan_.add(baseIo);
                } else {
                    io.setValue(0.0);
                }
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case LIFO_READ -> {
                String baseAddr = grid.getBlockFunctions()[0].getAddress();
                LadderIo baseIo = resolveOrCreateIo(ladder, ioMap, baseAddr);
                int cap = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1),
                        LadderExecutionState.MAX_BLOCK_LEN - 1);
                int cnt = (baseIo != null) ? Math.min(Math.max(0, (int) finiteOrZero(baseIo.getValue())), cap) : 0;
                if (cnt > 0) {
                    LadderIo topIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(baseAddr, cnt));
                    io.setValue((topIo != null) ? finiteOrZero(topIo.getValue()) : 0.0);
                    if (topIo != null) {
                        topIo.setValue(0.0);
                        state.writtenIoThisScan_.add(topIo);
                    }
                    baseIo.setValue(cnt - 1);
                    state.writtenIoThisScan_.add(baseIo);
                } else {
                    io.setValue(0.0);
                }
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case BIT_SHIFT_LEFT, WORD_SHIFT_LEFT -> {
                double inVal = finiteOrZero(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0));
                double entry = (block == LadderBlock.BIT_SHIFT_LEFT) ? ((inVal != 0.0) ? 1.0 : 0.0) : inVal;
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1),
                        LadderExecutionState.MAX_BLOCK_LEN);
                if (len > 0) {
                    double[] vals = state.blockScratch_;
                    for (int k = 0; k < len; k++) {
                        double cur = finiteOrZero(resolveOrCreateValue(ladder, ioMap,
                                Ladder.offsetAddress(grid.getAddress(), k)));
                        vals[k] = (block == LadderBlock.BIT_SHIFT_LEFT) ? ((cur != 0.0) ? 1.0 : 0.0) : cur;
                    }
                    for (int k = len - 1; k >= 1; k--) {
                        LadderIo dstIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(grid.getAddress(), k));
                        if (dstIo != null) {
                            dstIo.setValue(vals[k - 1]);
                            state.writtenIoThisScan_.add(dstIo);
                        }
                    }
                    LadderIo firstIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(grid.getAddress(), 0));
                    if (firstIo != null) {
                        firstIo.setValue(entry);
                        state.writtenIoThisScan_.add(firstIo);
                    }
                }
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case BIT_SHIFT_RIGHT, WORD_SHIFT_RIGHT -> {
                double inVal = finiteOrZero(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0));
                double entry = (block == LadderBlock.BIT_SHIFT_RIGHT) ? ((inVal != 0.0) ? 1.0 : 0.0) : inVal;
                int len = clampBlockLength(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1),
                        LadderExecutionState.MAX_BLOCK_LEN);
                if (len > 0) {
                    double[] vals = state.blockScratch_;
                    for (int k = 0; k < len; k++) {
                        double cur = finiteOrZero(resolveOrCreateValue(ladder, ioMap,
                                Ladder.offsetAddress(grid.getAddress(), k)));
                        vals[k] = (block == LadderBlock.BIT_SHIFT_RIGHT) ? ((cur != 0.0) ? 1.0 : 0.0) : cur;
                    }
                    for (int k = 0; k < (len - 1); k++) {
                        LadderIo dstIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(grid.getAddress(), k));
                        if (dstIo != null) {
                            dstIo.setValue(vals[k + 1]);
                            state.writtenIoThisScan_.add(dstIo);
                        }
                    }
                    LadderIo lastIo = resolveOrCreateIo(ladder, ioMap,
                            Ladder.offsetAddress(grid.getAddress(), len - 1));
                    if (lastIo != null) {
                        lastIo.setValue(entry);
                        state.writtenIoThisScan_.add(lastIo);
                    }
                }
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            case TIME_READ -> {
                LocalDateTime now = LocalDateTime.now();
                double[] parts = state.blockScratch_;
                parts[0] = now.getYear();
                parts[1] = now.getMonthValue();
                parts[2] = now.getDayOfMonth();
                parts[3] = now.getHour();
                parts[4] = now.getMinute();
                parts[5] = now.getSecond();
                parts[6] = now.getDayOfWeek().getValue();
                for (int k = 0; k < 7; k++) {
                    LadderIo dstIo = resolveOrCreateIo(ladder, ioMap, Ladder.offsetAddress(grid.getAddress(), k));
                    if (dstIo != null) {
                        dstIo.setValue(parts[k]);
                        state.writtenIoThisScan_.add(dstIo);
                    }
                }
                state.runConnectNumbers_[bidx] = 1;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    static int clampBlockLength(double raw, int maxLen) {
        return Double.isFinite(raw) ? Math.max(0, Math.min((int) raw, maxLen)) : 0;
    }

    static LadderIo resolveOrCreateIo(Ladder ladder,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, String addr) {
        if ((addr == null) || addr.isEmpty() || LadderNumber.isNumber(addr)) {
            return null;
        }
        int targetIdx = ladder.addressIndex(addr);
        if ((targetIdx < 0) || (targetIdx >= ioMap.size())) {
            return null;
        }
        return ioMap.get(targetIdx).computeIfAbsent(addr, LadderIo::new);
    }

    static double resolveOrCreateValue(Ladder ladder,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, String addr) {
        LadderIo found = resolveOrCreateIo(ladder, ioMap, addr);
        return (found != null) ? found.getValue() : 0.0;
    }

    static double finiteOrZero(double v) {
        return Double.isFinite(v) ? v : 0.0;
    }
}
