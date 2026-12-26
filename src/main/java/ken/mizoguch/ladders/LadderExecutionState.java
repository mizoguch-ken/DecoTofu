package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;

/**
 * Holds compiled topology tables, per-scan zero-allocation scratch buffers, and error state
 * for a {@link Ladder} instance.
 */
final class LadderExecutionState {

    static final int MAX_JUMPS_PER_SCAN = 1024;
    static final int MAX_BLOCK_LEN = 1024;
    static final int MAX_PREREGISTER_LEN = 256;
    static final int MAX_CALL_DEPTH = 32;
    static final int MAX_LOOP_DEPTH = 32;
    static final int MAX_FOR_ITERATIONS = 1024;
    static final int MAX_LOOP_ITERS_PER_SCAN = 4096;

    final Map<Integer, List<LadderGrid>> inConnectGrids_ = new HashMap<>();
    final Map<Integer, List<LadderGrid>> outConnectGrids_ = new HashMap<>();
    LadderGrid[][] outConnectGridArray_ = new LadderGrid[0][];
    final Map<String, Integer> labelIndexMap_ = new HashMap<>();
    final Map<String, Integer> sbrIndexMap_ = new HashMap<>();
    final Map<Integer, Integer> sbrToRetMap_ = new HashMap<>();
    final Map<Integer, Integer> forToNextMap_ = new HashMap<>();
    final List<String> mcZones_ = new ArrayList<>();
    final List<Boolean> mcStates_ = new ArrayList<>();

    int[] connectNumbers_;
    int[] runConnectNumbers_;
    boolean[] prevRungEdge_;
    boolean[] visitedInScan_;

    final int[] callReturnStack_ = new int[MAX_CALL_DEPTH];
    final int[] loopForIdx_ = new int[MAX_LOOP_DEPTH];
    final int[] loopNextIdx_ = new int[MAX_LOOP_DEPTH];
    final int[] loopCur_ = new int[MAX_LOOP_DEPTH];
    final int[] loopLimit_ = new int[MAX_LOOP_DEPTH];
    final LadderIo[] loopIo_ = new LadderIo[MAX_LOOP_DEPTH];
    final double[] blockScratch_ = new double[MAX_BLOCK_LEN];

    long scanCount_;
    long elapsedTimeNs_;
    final Set<String> runIoErrorSet_ = new HashSet<>();
    final Set<String> runDivZeroErrorSet_ = new HashSet<>();
    final Set<LadderIo> writtenIoThisScan_ = Collections.newSetFromMap(new IdentityHashMap<>());
    final List<LadderStatusTracker.ErrorLocation> connectErrorLocations_ = new ArrayList<>();
    boolean isConnectFailed_;
    volatile Consumer<String> errorListener_;
    volatile BiConsumer<String, LadderStatusTracker.ErrorLocation> structuredErrorListener_;

    LadderExecutionState(int column, int row) {
        resize(column, row);
    }

    void resize(int column, int row) {
        Ladder.validateDimensions(column, row);
        int size = Math.multiplyExact(column, row);
        connectNumbers_ = new int[size];
        runConnectNumbers_ = new int[size];
        prevRungEdge_ = new boolean[size];
        visitedInScan_ = new boolean[size];
    }

    void resetForConnect(int cellCount) {
        if (connectNumbers_.length != cellCount) {
            connectNumbers_ = new int[cellCount];
        } else {
            Arrays.fill(connectNumbers_, 0);
        }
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
    }

    void resetAfterConnect(int cellCount) {
        runConnectNumbers_ = new int[cellCount];
        prevRungEdge_ = new boolean[cellCount];
        visitedInScan_ = new boolean[cellCount];
        scanCount_ = 0L;
        elapsedTimeNs_ = 0L;
    }

    void copyErrorListenersFrom(LadderExecutionState src) {
        errorListener_ = src.errorListener_;
        structuredErrorListener_ = src.structuredErrorListener_;
    }

    void writeNumericAddressError(Ladder ladder, LadderGrid grid) {
        writeLog(ladder, I18n.get("log.ladder.numericAddress", grid.getColumnIndex(), grid.getRowIndex()),
                true, grid, true);
        isConnectFailed_ = true;
    }

    void writeConnectError(Ladder ladder, LadderGrid grid) {
        writeLog(ladder, I18n.get("log.ladder.connectionFailed", grid.getColumnIndex(), grid.getRowIndex()),
                true, grid, true);
        isConnectFailed_ = true;
    }

    void writeConnectError(Ladder ladder, LadderGrid grid, LadderGrid next) {
        String msg = I18n.get("log.ladder.connectionFailedEdge", grid.getColumnIndex(), grid.getRowIndex(),
                next.getColumnIndex(), next.getRowIndex());
        writeLog(ladder, msg, true, grid, true);
        if (next != null) {
            String name = ladder.getName();
            connectErrorLocations_.add(new LadderStatusTracker.ErrorLocation(
                    name, next.getColumnIndex(), next.getRowIndex(), name + " : " + msg));
        }
        isConnectFailed_ = true;
    }

    void writeDivZeroError(Ladder ladder, LadderGrid grid) {
        String key = grid.getColumnIndex() + "," + grid.getRowIndex();
        if (runDivZeroErrorSet_.add(key)) {
            writeLog(ladder, I18n.get("log.ladder.divisionByZero", grid.getColumnIndex(), grid.getRowIndex()),
                    true, grid, false);
        }
    }

    void writeCycleError(Ladder ladder, LadderGrid grid) {
        writeLog(ladder, I18n.get("log.ladder.cycleGraphLoop", grid.getColumnIndex(), grid.getRowIndex()),
                true, grid, true);
        isConnectFailed_ = true;
    }

    boolean writeRunIoError(Ladder ladder, LadderGrid grid, String address) {
        if (runIoErrorSet_.add(address)) {
            writeLog(ladder, I18n.get("log.ladder.noIo", address), true, grid, false);
        }
        return false;
    }

    void writeLog(Ladder ladder, final String msg, final boolean err, LadderGrid grid, boolean connectError) {
        String name = ladder.getName();
        String formatted = name + " : " + msg;
        Console.write(Ladder.class.getName(), formatted, err);
        LadderStatusTracker.ErrorLocation loc = (grid != null)
                ? new LadderStatusTracker.ErrorLocation(name, grid.getColumnIndex(), grid.getRowIndex(), formatted)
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
