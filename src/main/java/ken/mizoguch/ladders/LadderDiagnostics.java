package ken.mizoguch.ladders;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ken.mizoguch.decotofu.I18n;

/**
 * Pure static analyzer for ladder programs across tabs: checks missing addresses/operands,
 * duplicate continuous/timer/counter coils, unreachable blocks from the left power rail,
 * and unwritten/unread local (#) addresses.
 */
final class LadderDiagnostics {

    enum Severity {
        ERROR,
        WARNING,
        INFO
    }

    enum IssueKind {
        EMPTY_OPERAND,
        DUPLICATE_COIL,
        DISCONNECTED_BLOCK,
        UNWRITTEN_INPUT,
        UNREAD_OUTPUT
    }

    record CellPos(int tabIndex, String tabName, int col, int row, LadderGrid grid) {
    }

    record DiagnosticIssue(
            Severity severity,
            IssueKind kind,
            int tabIndex,
            String tabName,
            int col,
            int row,
            String address,
            String blockLabel,
            String message) {
    }

    private LadderDiagnostics() {
    }

    static List<DiagnosticIssue> analyze(List<Ladder> ladders) {
        if ((ladders == null) || ladders.isEmpty()) {
            return List.of();
        }

        List<DiagnosticIssue> issues = new ArrayList<>();
        // Track continuous coil writes keyed by scopeKey (0:<addr> for global, <idx>:<addr> for local)
        Map<String, List<CellPos>> coilWriters = new LinkedHashMap<>();

        for (int tabIdx = 0; tabIdx < ladders.size(); tabIdx++) {
            Ladder ladder = ladders.get(tabIdx);
            if (ladder == null) {
                continue;
            }
            String tabName = (ladder.getName() != null) ? ladder.getName() : ("#" + (tabIdx + 1));
            int ladderIdx = ladder.getIdx();

            Set<LadderGrid> reachable = findReachableFromLeftRail(ladder);
            Map<String, CellPos> localReaders = new LinkedHashMap<>();
            Map<String, CellPos> localWriters = new LinkedHashMap<>();

            for (LadderGrid grid : ladder.getLadderGrids()) {
                if (grid == null) {
                    continue;
                }
                LadderBlock block = grid.getBlock();
                if ((block == null) || (block == LadderBlock.EMPTY)
                        || (block == LadderBlock.CONTENTS) || (block == LadderBlock.CONNECT_LINE)
                        || (block == LadderBlock.BLOCK_COMMENT)) {
                    continue;
                }

                int col = grid.getColumnIndex();
                int row = grid.getRowIndex();
                String addr = safeTrim(grid.getAddress());
                String label = LadderPane.formatBlockLabel(block);

                // 1. Check reachable from left power rail
                if (!reachable.contains(grid)) {
                    issues.add(new DiagnosticIssue(
                            Severity.WARNING,
                            IssueKind.DISCONNECTED_BLOCK,
                            tabIdx,
                            tabName,
                            col,
                            row,
                            addr,
                            label,
                            I18n.get("ladder.diag.disconnected")));
                }

                // 2. Check missing primary address or operands
                if (addr.isEmpty() || LadderNumber.isNumber(addr)) {
                    issues.add(new DiagnosticIssue(
                            Severity.ERROR,
                            IssueKind.EMPTY_OPERAND,
                            tabIdx,
                            tabName,
                            col,
                            row,
                            addr,
                            label,
                            I18n.get("ladder.diag.emptyAddress")));
                }

                int requiredOperands = operandCount(block);
                LadderGrid.BlockFunction[] fns = grid.getBlockFunctions();
                for (int slot = 0; slot < requiredOperands; slot++) {
                    boolean ok = (fns != null) && (slot < fns.length) && (fns[slot] != null)
                            && (fns[slot].isNumber()
                                    || ((fns[slot].getAddress() != null) && !fns[slot].getAddress().isBlank()));
                    if (!ok) {
                        issues.add(new DiagnosticIssue(
                                Severity.ERROR,
                                IssueKind.EMPTY_OPERAND,
                                tabIdx,
                                tabName,
                                col,
                                row,
                                addr,
                                label,
                                I18n.get("ladder.diag.emptyOperand", slot + 1)));
                    } else if (!fns[slot].isNumber()) {
                        String opAddr = safeTrim(fns[slot].getAddress());
                        if (isLocal(opAddr)) {
                            localReaders.putIfAbsent(opAddr, new CellPos(tabIdx, tabName, col, row, grid));
                        }
                    }
                }

                if ((block == LadderBlock.SCRIPT)
                        && ((grid.getBlockScript() == null) || grid.getBlockScript().isBlank())) {
                    issues.add(new DiagnosticIssue(
                            Severity.ERROR,
                            IssueKind.EMPTY_OPERAND,
                            tabIdx,
                            tabName,
                            col,
                            row,
                            addr,
                            label,
                            I18n.get("ladder.diag.emptyScript")));
                }

                // 3. Collect continuous coil writers & local read/write tracking
                if (!addr.isEmpty() && !LadderNumber.isNumber(addr)) {
                    if (isContinuousCoil(block)) {
                        String key = isLocal(addr) ? (ladderIdx + ":" + addr) : ("0:" + addr);
                        coilWriters.computeIfAbsent(key, k -> new ArrayList<>())
                                .add(new CellPos(tabIdx, tabName, col, row, grid));
                    }
                    if (isLocal(addr)) {
                        if (block.isContact()) {
                            localReaders.putIfAbsent(addr, new CellPos(tabIdx, tabName, col, row, grid));
                        } else {
                            if ((block == LadderBlock.INCREMENT) || (block == LadderBlock.DECREMENT)
                                    || (block == LadderBlock.ALTERNATE)) {
                                // Read-modify-write instructions both read and write their target address
                                localReaders.putIfAbsent(addr, new CellPos(tabIdx, tabName, col, row, grid));
                            }
                            localWriters.putIfAbsent(addr, new CellPos(tabIdx, tabName, col, row, grid));
                        }
                    }
                }
            }

            // 4. Local (#) cross-reference checks within the tab
            for (Map.Entry<String, CellPos> entry : localReaders.entrySet()) {
                if (!localWriters.containsKey(entry.getKey())) {
                    CellPos pos = entry.getValue();
                    issues.add(new DiagnosticIssue(
                            Severity.INFO,
                            IssueKind.UNWRITTEN_INPUT,
                            pos.tabIndex(),
                            pos.tabName(),
                            pos.col(),
                            pos.row(),
                            entry.getKey(),
                            LadderPane.formatBlockLabel(pos.grid().getBlock()),
                            I18n.get("ladder.diag.unwrittenLocal", entry.getKey())));
                }
            }
            for (Map.Entry<String, CellPos> entry : localWriters.entrySet()) {
                if (!localReaders.containsKey(entry.getKey())) {
                    CellPos pos = entry.getValue();
                    issues.add(new DiagnosticIssue(
                            Severity.INFO,
                            IssueKind.UNREAD_OUTPUT,
                            pos.tabIndex(),
                            pos.tabName(),
                            pos.col(),
                            pos.row(),
                            entry.getKey(),
                            LadderPane.formatBlockLabel(pos.grid().getBlock()),
                            I18n.get("ladder.diag.unreadLocal", entry.getKey())));
                }
            }
        }

        // 5. Report duplicate continuous coils (2+ sites writing the same scoped address)
        for (Map.Entry<String, List<CellPos>> entry : coilWriters.entrySet()) {
            List<CellPos> sites = entry.getValue();
            if (sites.size() > 1) {
                for (CellPos pos : sites) {
                    String addr = safeTrim(pos.grid().getAddress());
                    issues.add(new DiagnosticIssue(
                            Severity.WARNING,
                            IssueKind.DUPLICATE_COIL,
                            pos.tabIndex(),
                            pos.tabName(),
                            pos.col(),
                            pos.row(),
                            addr,
                            LadderPane.formatBlockLabel(pos.grid().getBlock()),
                            I18n.get("ladder.diag.duplicateCoil", addr)));
                }
            }
        }

        issues.sort(Comparator.comparing(DiagnosticIssue::severity)
                .thenComparingInt(DiagnosticIssue::tabIndex)
                .thenComparingInt(DiagnosticIssue::row)
                .thenComparingInt(DiagnosticIssue::col)
                .thenComparing(DiagnosticIssue::kind));
        return issues;
    }

    private static Set<LadderGrid> findReachableFromLeftRail(Ladder ladder) {
        Set<LadderGrid> visited = new HashSet<>();
        Deque<LadderGrid> queue = new ArrayDeque<>();
        int rows = ladder.getRow();
        for (int row = 1; row < rows; row++) {
            LadderGrid start = ladder.findGrid(1, row);
            if ((start != null) && isTraversable(start) && visited.add(start)) {
                queue.add(start);
            }
        }
        while (!queue.isEmpty()) {
            LadderGrid g = queue.poll();
            LadderGrid l = g.getLeftLadderGrid();
            LadderGrid r = g.getRightLadderGrid();
            LadderGrid u = g.getUpLadderGrid();
            LadderGrid d = g.getDownLadderGrid();

            if ((l != null) && (l.getColumnIndex() >= 1) && (l.getBlock() == LadderBlock.CONNECT_LINE)
                    && visited.add(l)) {
                queue.add(l);
            }
            if ((u != null) && (u.getRowIndex() >= 1) && g.isVertical() && isTraversable(u) && visited.add(u)) {
                queue.add(u);
            }
            if ((d != null) && (d.getRowIndex() < rows) && g.isVerticalOr() && isTraversable(d) && visited.add(d)) {
                queue.add(d);
            }
            if ((r != null) && isTraversable(r)) {
                if (((g.getBlock() == LadderBlock.CONNECT_LINE) || g.getBlock().isContact()) && visited.add(r)) {
                    queue.add(r);
                }
            }
        }
        return visited;
    }

    private static boolean isTraversable(LadderGrid grid) {
        LadderBlock block = grid.getBlock();
        return (block != null)
                && (block != LadderBlock.EMPTY)
                && (block != LadderBlock.CONTENTS)
                && (block != LadderBlock.BLOCK_COMMENT);
    }

    private static boolean isContinuousCoil(LadderBlock block) {
        return switch (block) {
            case OUT, OUT_NOT, OUT_RISING, OUT_RISING_NOT, OUT_FALLING, OUT_FALLING_NOT,
                    TIMER, TIMER_NOT, TIMER_OFF, TIMER_RETENTIVE, COUNTER, COUNTER_NOT ->
                true;
            default -> false;
        };
    }

    private static int operandCount(LadderBlock block) {
        if (block.isComparison()) {
            return 1;
        }
        return switch (block) {
            case NOT_BITS, ABSOLUTE, TIMER, TIMER_NOT, TIMER_OFF, TIMER_RETENTIVE,
                    COUNTER, COUNTER_NOT, MOVE ->
                1;
            case AND_BITS, OR_BITS, XOR_BITS, ADDITION, SUBTRACTION, MULTIPLICATION,
                    DIVISION, MODULO, MINIMUM, MAXIMUM, AVERAGE, SHIFT_LEFT_BITS,
                    SHIFT_RIGHT_BITS, SIGMOID ->
                2;
            default -> 0;
        };
    }

    private static boolean isLocal(String address) {
        return (address != null) && address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX);
    }

    private static String safeTrim(String s) {
        return (s != null) ? s.trim() : "";
    }
}
