package ken.mizoguch.ladders;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Executes scalar output, math, bitwise, timer, counter, process-control, and off-rung
 * ladder instructions.
 */
final class LadderScalarOps {

    private LadderScalarOps() {
    }

    static void executeOn(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            LadderGrid grid, LadderIo io, LadderBlock block, int bidx, long cycleTime, boolean scriptEnable) {
        switch (block) {
            case OUT -> {
                io.setValue(1);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case OUT_NOT -> {
                io.setValueNot(0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case OUT_RISING -> {
                io.setValueRising(1);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case OUT_RISING_NOT -> {
                io.setValueRisingNot(0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case OUT_FALLING -> {
                io.setValueFalling(1);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case OUT_FALLING_NOT -> {
                io.setValueFallingNot(0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SET -> {
                io.setValue(1);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case RESET -> {
                io.resetValue();
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ALTERNATE -> {
                io.setValue(io.isLd() ? 0.0 : 1.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SR_LATCH -> {
                io.setValue(1);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case RS_LATCH -> {
                io.setValue((LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0) != 0.0) ? 0.0 : 1.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case BIT_SET, BIT_RESET, BIT_INVERT -> {
                double curVal = io.getValue();
                long curBits = Double.isFinite(curVal) ? (long) curVal : 0L;
                double bitVal = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                if (Double.isFinite(bitVal)) {
                    long bit = (long) bitVal;
                    if ((bit >= 0L) && (bit < 64L)) {
                        if (block == LadderBlock.BIT_SET) {
                            curBits |= (1L << bit);
                        } else if (block == LadderBlock.BIT_RESET) {
                            curBits &= ~(1L << bit);
                        } else {
                            curBits ^= (1L << bit);
                        }
                    }
                }
                io.setValue(curBits);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case INCREMENT -> {
                double cur = io.getValue();
                io.setValue(Double.isFinite(cur) ? (cur + 1.0) : 1.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case DECREMENT -> {
                double cur = io.getValue();
                io.setValue(Double.isFinite(cur) ? (cur - 1.0) : -1.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case AND_BITS -> {
                io.setValue((long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        & (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case OR_BITS -> {
                io.setValue((long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        | (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case XOR_BITS -> {
                io.setValue((long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        ^ (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case NOT_BITS -> {
                io.setValue(~(long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ABSOLUTE -> {
                io.setValue(Math.abs(
                        LadderArrayBlockOps.finiteOrZero(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0))));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case NEGATE -> {
                double res = LadderArrayBlockOps
                        .finiteOrZero(-LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0));
                io.setValue((res == 0.0) ? 0.0 : res);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SQRT -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue((v >= 0.0) ? LadderArrayBlockOps.finiteOrZero(Math.sqrt(v)) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case POWER -> {
                io.setValue(LadderArrayBlockOps.finiteOrZero(
                        Math.pow(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                                LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1))));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ADDITION -> {
                io.setValue(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        + LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SUBTRACTION -> {
                io.setValue(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        - LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case MULTIPLICATION -> {
                io.setValue(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        * LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case DIVISION -> {
                double divisor = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                if ((divisor == 0.0) || !Double.isFinite(divisor)) {
                    io.setValue(0.0);
                    state.writeDivZeroError(ladder, grid);
                } else {
                    io.setValue(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0) / divisor);
                }
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case MODULO -> {
                double divisor = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                if ((divisor == 0.0) || !Double.isFinite(divisor)) {
                    io.setValue(0.0);
                    state.writeDivZeroError(ladder, grid);
                } else {
                    io.setValue(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0) % divisor);
                }
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case MINIMUM -> {
                io.setValue(Math.min(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1)));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case MAXIMUM -> {
                io.setValue(Math.max(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1)));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case AVERAGE -> {
                io.setValue((LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        + LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1)) / 2.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SHIFT_LEFT_BITS -> {
                long lhs = (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                long shift = (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                io.setValue(((shift < 0L) || (shift >= 64L)) ? 0L : (lhs << shift));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SHIFT_RIGHT_BITS -> {
                long lhs = (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                long shift = (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                long res = (shift < 0L) ? 0L : ((shift >= 64L) ? ((lhs < 0L) ? -1L : 0L) : (lhs >> shift));
                io.setValue(res);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SHIFT_RIGHT_UNSIGNED -> {
                long lhs = ((long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)) & 0xFFFFFFFFL;
                long shift = (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                io.setValue(((shift < 0L) || (shift >= 32L)) ? 0L : (lhs >>> shift));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ROTATE_LEFT -> {
                int lhs = (int) (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                int shift = (int) (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                io.setValue(Integer.rotateLeft(lhs, shift) & 0xFFFFFFFFL);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ROTATE_RIGHT -> {
                int lhs = (int) (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                int shift = (int) (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                io.setValue(Integer.rotateRight(lhs, shift) & 0xFFFFFFFFL);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SWAP_BYTES -> {
                long v = ((long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)) & 0xFFFFL;
                io.setValue(((v & 0xFFL) << 8) | ((v >>> 8) & 0xFFL));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case BIT_COUNT -> {
                io.setValue(Long.bitCount((long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case DECODE -> {
                double nVal = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                long n = Double.isFinite(nVal) ? (long) nVal : -1L;
                io.setValue(((n >= 0L) && (n < 64L)) ? (double) (1L << n) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ENCODE -> {
                double srcVal = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                long src = Double.isFinite(srcVal) ? (long) srcVal : 0L;
                io.setValue((src == 0L) ? -1.0 : (double) (63 - Long.numberOfLeadingZeros(src)));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SIGMOID -> {
                io.setValue((Math.tanh(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        * LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1) / 2.0) + 1.0) / 2.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case EXP -> {
                io.setValue(LadderArrayBlockOps.finiteOrZero(
                        Math.exp(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0))));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case LN -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue((Double.isFinite(v) && (v > 0.0)) ? LadderArrayBlockOps.finiteOrZero(Math.log(v)) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case LOG10 -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue((Double.isFinite(v) && (v > 0.0)) ? LadderArrayBlockOps.finiteOrZero(Math.log10(v)) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SIN -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue(Double.isFinite(v) ? LadderArrayBlockOps.finiteOrZero(Math.sin(v)) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case COS -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue(Double.isFinite(v) ? LadderArrayBlockOps.finiteOrZero(Math.cos(v)) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TAN -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue(Double.isFinite(v) ? LadderArrayBlockOps.finiteOrZero(Math.tan(v)) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ASIN -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue((Double.isFinite(v) && (v >= -1.0) && (v <= 1.0)) ? Math.asin(v) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ACOS -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue((Double.isFinite(v) && (v >= -1.0) && (v <= 1.0)) ? Math.acos(v) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ATAN -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue(Double.isFinite(v) ? Math.atan(v) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case RANDOM -> {
                io.setValue(Math.random());
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TIMER -> {
                io.setValueTimer(1, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TIMER_NOT -> {
                io.setValueTimerNot(1, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TIMER_OFF -> {
                io.setValueTimerOff(1, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TIMER_RETENTIVE -> {
                io.setValueTimerRetentive(1, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TIMER_PULSE -> {
                io.setValueTimerPulse(1, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TIMER_BLINK -> {
                io.setValueTimerBlink(1, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case COUNTER -> {
                io.setValueCounter(1, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case COUNTER_NOT -> {
                io.setValueCounterNot(1, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case COUNTER_DOWN -> {
                io.setValueCounterDown(1.0, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case COUNTER_UP_DOWN -> {
                io.setValueCounterUpDown(1.0, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case MOVE -> {
                io.setValue(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case EXCHANGE -> {
                String addr2 = grid.getBlockFunctions()[0].getAddress();
                LadderIo io2 = ioMap.get(ladder.addressIndex(addr2)).get(addr2);
                double v1 = io.getValue();
                double v2 = io2.getValue();
                if (io == io2) {
                    state.writtenIoThisScan_.add(io);
                } else {
                    io.setValue(v2);
                    io2.setValue(v1);
                    state.writtenIoThisScan_.add(io);
                    state.writtenIoThisScan_.add(io2);
                }
                state.runConnectNumbers_[bidx] = 1;
            }
            case SELECT -> {
                double g = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                double val = (Double.isFinite(g) && (g != 0.0))
                        ? LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2)
                        : LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                io.setValue(LadderArrayBlockOps.finiteOrZero(val));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case LIMIT -> {
                double a = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                double in = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                double b = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2);
                double lo = Math.min(a, b);
                double hi = Math.max(a, b);
                double res = Math.max(lo, Math.min(hi, in));
                io.setValue(LadderArrayBlockOps.finiteOrZero(res));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SCALE -> {
                double in = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                double inMax = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                double outMax = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2);
                if ((inMax == 0.0) || !Double.isFinite(inMax)) {
                    io.setValue(0.0);
                    state.writeDivZeroError(ladder, grid);
                } else {
                    io.setValue(LadderArrayBlockOps.finiteOrZero((in / inMax) * outMax));
                }
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TO_BCD -> {
                io.setValue(toBcd(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case FROM_BCD -> {
                io.setValue(fromBcd(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TRUNC -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue(Double.isFinite(v) ? (double) (long) v : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ROUND -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue(Double.isFinite(v) ? (double) Math.round(v) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case FLOOR -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue(Double.isFinite(v) ? Math.floor(v) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case CEIL -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue(Double.isFinite(v) ? Math.ceil(v) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TO_DEG -> {
                io.setValue(LadderArrayBlockOps.finiteOrZero(
                        Math.toDegrees(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0))));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TO_RAD -> {
                io.setValue(LadderArrayBlockOps.finiteOrZero(
                        Math.toRadians(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0))));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case NAND_BITS -> {
                io.setValue(~((long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        & (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1)));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case NOR_BITS -> {
                io.setValue(~((long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        | (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1)));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case XNOR_BITS -> {
                io.setValue(~((long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0)
                        ^ (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1)));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case BIT_REVERSE -> {
                int val = (int) (long) LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue(Integer.reverse(val) & 0xFFFFFFFFL);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SIGN -> {
                double v = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                io.setValue(Double.isFinite(v) ? Math.signum(v) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ATAN2 -> {
                io.setValue(LadderArrayBlockOps.finiteOrZero(
                        Math.atan2(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                                LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1))));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case HYPOT -> {
                io.setValue(LadderArrayBlockOps.finiteOrZero(
                        Math.hypot(LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                                LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1))));
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case TO_GRAY -> {
                double raw = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                long v = Double.isFinite(raw) ? (long) raw : -1L;
                io.setValue((v >= 0L) ? (double) (v ^ (v >>> 1)) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case FROM_GRAY -> {
                double raw = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                long g = Double.isFinite(raw) ? (long) raw : -1L;
                if (g < 0L) {
                    io.setValue(0.0);
                } else {
                    for (int shift = 1; shift < 64; shift <<= 1) {
                        g ^= (g >>> shift);
                    }
                    io.setValue((double) g);
                }
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case COMPARE_3WAY -> {
                double a = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                double b = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                io.setValue((Double.isFinite(a) && Double.isFinite(b)) ? (double) Double.compare(a, b) : 0.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case ZONE_COMPARE -> {
                double in = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                double a = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                double b = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2);
                if (Double.isFinite(in) && Double.isFinite(a) && Double.isFinite(b)) {
                    double lo = Math.min(a, b);
                    double hi = Math.max(a, b);
                    io.setValue((in < lo) ? -1.0 : ((in > hi) ? 1.0 : 0.0));
                } else {
                    io.setValue(0.0);
                }
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case PID_CONTROL -> {
                double pv = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                double sv = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                if (grid.getBlockFunctions()[2].isNumber()) {
                    io.setValuePid(true, pv, sv, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2),
                            0.0, 0.0, 0.0, 0.0, false, cycleTime);
                } else {
                    String pBase = grid.getBlockFunctions()[2].getAddress();
                    double kp = LadderArrayBlockOps.resolveOrCreateValue(ladder, ioMap, Ladder.offsetAddress(pBase, 0));
                    double ki = LadderArrayBlockOps.resolveOrCreateValue(ladder, ioMap, Ladder.offsetAddress(pBase, 1));
                    double kd = LadderArrayBlockOps.resolveOrCreateValue(ladder, ioMap, Ladder.offsetAddress(pBase, 2));
                    double outMin = LadderArrayBlockOps.resolveOrCreateValue(ladder, ioMap,
                            Ladder.offsetAddress(pBase, 3));
                    double outMax = LadderArrayBlockOps.resolveOrCreateValue(ladder, ioMap,
                            Ladder.offsetAddress(pBase, 4));
                    boolean clamped = Double.isFinite(outMin) && Double.isFinite(outMax) && (outMin != outMax);
                    io.setValuePid(true, pv, sv, kp, ki, kd, outMin, outMax, clamped, cycleTime);
                }
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case RAMP -> {
                io.setValueRamp(true, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1),
                        LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case HYSTERESIS -> {
                double in = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                double a = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                double b = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2);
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
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case DEADBAND -> {
                double in = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0);
                double a = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1);
                double b = LadderRungEvaluator.functionValue(ladder, ioMap, grid, 2);
                if (Double.isFinite(in) && Double.isFinite(a) && Double.isFinite(b)) {
                    double lo = Math.min(a, b);
                    double hi = Math.max(a, b);
                    if (in < lo) {
                        io.setValue(LadderArrayBlockOps.finiteOrZero(in - lo));
                    } else if (in > hi) {
                        io.setValue(LadderArrayBlockOps.finiteOrZero(in - hi));
                    } else {
                        io.setValue(0.0);
                    }
                } else {
                    io.setValue(0.0);
                }
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case LOW_PASS_FILTER -> {
                io.setValueLowPassFilter(true, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SCAN_TIME -> {
                io.setValue(Math.max(0L, cycleTime) / 1_000_000.0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            case SCRIPT -> {
                if (scriptEnable) {
                    io.setScript(grid.getBlockScript());
                }
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = 1;
            }
            default -> {
            }
        }
    }

    static void executeOff(Ladder ladder, LadderExecutionState state,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            LadderGrid grid, LadderIo io, LadderBlock block, int bidx, long cycleTime, boolean mcActive) {
        switch (block) {
            case OUT -> {
                io.setValue(0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case OUT_NOT -> {
                io.setValueNot(1);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case OUT_RISING -> {
                io.setValueRising(0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case OUT_RISING_NOT -> {
                io.setValueRisingNot(1);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case OUT_FALLING -> {
                io.setValueFalling(0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case OUT_FALLING_NOT -> {
                io.setValueFallingNot(1);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case SR_LATCH, RS_LATCH -> {
                if (mcActive && (LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0) != 0.0)) {
                    io.setValue(0);
                    state.writtenIoThisScan_.add(io);
                } else if (!state.writtenIoThisScan_.contains(io)) {
                    io.checkEdge();
                }
                state.runConnectNumbers_[bidx] = -1;
            }
            case TIMER -> {
                io.setValueTimer(0, 0, 0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case TIMER_NOT -> {
                io.setValueTimerNot(0, 0, 0);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case TIMER_OFF -> {
                io.setValueTimerOff(0, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case TIMER_PULSE -> {
                io.setValueTimerPulse(0, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case TIMER_BLINK -> {
                io.setValueTimerBlink(0, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                        LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1), cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case COUNTER_DOWN -> {
                if (mcActive) {
                    io.setValueCounterDown(0.0, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                            LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                    state.writtenIoThisScan_.add(io);
                } else if (!state.writtenIoThisScan_.contains(io)) {
                    io.checkEdge();
                }
                state.runConnectNumbers_[bidx] = -1;
            }
            case COUNTER_UP_DOWN -> {
                if (mcActive) {
                    io.setValueCounterUpDown(0.0, LadderRungEvaluator.functionValue(ladder, ioMap, grid, 0),
                            LadderRungEvaluator.functionValue(ladder, ioMap, grid, 1));
                    state.writtenIoThisScan_.add(io);
                } else if (!state.writtenIoThisScan_.contains(io)) {
                    io.checkEdge();
                }
                state.runConnectNumbers_[bidx] = -1;
            }
            case PID_CONTROL -> {
                io.setValuePid(false, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, false, cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case RAMP -> {
                io.setValueRamp(false, 0.0, 0.0, 0.0, cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            case LOW_PASS_FILTER -> {
                io.setValueLowPassFilter(false, 0.0, 0.0, cycleTime);
                state.writtenIoThisScan_.add(io);
                state.runConnectNumbers_[bidx] = -1;
            }
            default -> {
                if (!state.writtenIoThisScan_.contains(io)) {
                    io.checkEdge();
                }
                state.runConnectNumbers_[bidx] = -1;
            }
        }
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
}
