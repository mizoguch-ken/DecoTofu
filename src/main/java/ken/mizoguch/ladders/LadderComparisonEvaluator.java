package ken.mizoguch.ladders;

/**
 * Evaluates ladder comparison instructions using the shared overflow/NaN-safe semantics
 * across both the scan engine and cell UI indicator rendering.
 */
final class LadderComparisonEvaluator {

    private LadderComparisonEvaluator() {
    }

    static boolean isEnergized(LadderBlock block, double value, LadderGrid.BlockFunction[] fns) {
        if ((block == null) || (fns == null) || (fns.length < 1)) {
            return false;
        }
        double op0 = fns[0].getValue();
        double op1 = (fns.length > 1) ? fns[1].getValue() : 0.0;
        return isEnergized(block, value, op0, op1);
    }

    static boolean isEnergized(LadderBlock block, double value, double op0, double op1) {
        if (block == null) {
            return false;
        }
        return switch (block) {
            case COMPARISON_EQUAL -> value == op0;
            case COMPARISON_NOT_EQUAL -> value != op0;
            case COMPARISON_LESS -> value < op0;
            case COMPARISON_LESS_EQUAL -> value <= op0;
            case COMPARISON_GREATER -> value > op0;
            case COMPARISON_GREATER_EQUAL -> value >= op0;
            case COMPARISON_AND_BITS -> (((long) value) & ((long) op0)) != 0L;
            case COMPARISON_OR_BITS -> (((long) value) | ((long) op0)) != 0L;
            case COMPARISON_XOR_BITS -> (((long) value) ^ ((long) op0)) != 0L;
            case COMPARISON_IN_RANGE -> {
                double lo = Math.min(op0, op1);
                double hi = Math.max(op0, op1);
                yield Double.isFinite(value) && Double.isFinite(lo) && Double.isFinite(hi)
                        && (value >= lo) && (value <= hi);
            }
            case COMPARISON_OUT_RANGE -> {
                double lo = Math.min(op0, op1);
                double hi = Math.max(op0, op1);
                yield Double.isFinite(value) && Double.isFinite(lo) && Double.isFinite(hi)
                        && ((value < lo) || (value > hi));
            }
            case COMPARISON_BIT_TEST -> {
                if (!Double.isFinite(value) || !Double.isFinite(op0)) {
                    yield false;
                }
                long bit = (long) op0;
                yield (bit >= 0L) && (bit < 64L) && ((((long) value) & (1L << bit)) != 0L);
            }
            case COMPARISON_BIT_TEST_NOT -> {
                if (!Double.isFinite(value) || !Double.isFinite(op0)) {
                    yield false;
                }
                long bit = (long) op0;
                yield !((bit >= 0L) && (bit < 64L) && ((((long) value) & (1L << bit)) != 0L));
            }
            default -> false;
        };
    }
}
