package ken.mizoguch.ladders;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import ken.mizoguch.decotofu.I18n;

/**
 * Pure headless analyzer, layout engine, and live evaluator that converts
 * DecoTofu {@link Ladder} grids into a Blueprint-style node/pin graph without
 * requiring a JavaFX scene graph.
 */
final class LadderBlueprintModel {

    static final double NODE_WIDTH = 210.0;
    static final double RAIL_WIDTH = 128.0;
    static final double NODE_BASE_HEIGHT = 76.0;
    static final double PIN_ROW_HEIGHT = 22.0;
    static final double EXTRA_INFO_HEIGHT = 20.0;

    static final double MARGIN_X = 48.0;
    static final double MARGIN_Y = 44.0;
    static final double COL_STEP = 270.0;
    static final double ROW_STEP = 122.0;
    static final double RUNG_GAP = 44.0;
    static final double TAB_FRAME_PADDING = 36.0;
    static final double TAB_FRAME_HEADER = 34.0;
    static final double TAB_GAP = 56.0;

    enum NodeKind {
        POWER_RAIL,
        CONTACT,
        COMPARISON,
        OUTPUT,
        TIMER_COUNTER,
        ARITHMETIC,
        BITWISE,
        CONTROL,
        SCRIPT,
        COMMENT
    }

    enum PinKind {
        EXEC_IN,
        EXEC_OUT,
        DATA_IN,
        DATA_OUT
    }

    enum WireKind {
        EXEC,
        DATA,
        DATA_FEEDBACK,
        DATA_CROSS_TAB
    }

    enum DataWireDisplayMode {
        FOCUS,
        ALL,
        OFF
    }

    enum ScopeMode {
        ACTIVE_TAB,
        ALL_TABS
    }

    record BlueprintPin(
            String id,
            PinKind kind,
            String label,
            String address,
            int operandSlot,
            boolean numericLiteral,
            boolean localScope) {
    }

    record CrossTabRef(
            int targetTabIndex,
            String targetTabName,
            int targetCol,
            int targetRow,
            String address,
            boolean writer) {
    }

    record BlueprintNode(
            String id,
            int tabIndex,
            int ladderIdx,
            String tabName,
            int col,
            int row,
            NodeKind kind,
            LadderBlock block,
            String title,
            String address,
            String comment,
            String scriptSnippet,
            List<BlueprintPin> inputPins,
            List<BlueprintPin> outputPins,
            List<CrossTabRef> crossTabRefs,
            int rungGroup,
            int depth,
            double x,
            double y,
            boolean customPositioned,
            boolean disconnected,
            boolean cycleError) {
    }

    record BlueprintEdge(
            String id,
            WireKind kind,
            String fromNodeId,
            String fromPinId,
            String toNodeId,
            String toPinId,
            String address,
            boolean cycleError) {
    }

    record TabFrame(
            int tabIndex,
            int ladderIdx,
            String tabName,
            double x,
            double y,
            double width,
            double height) {
    }

    record BlueprintGraph(
            ScopeMode scopeMode,
            int activeTabIndex,
            List<TabFrame> tabFrames,
            List<BlueprintNode> nodes,
            List<BlueprintEdge> edges,
            Map<String, BlueprintNode> nodesById) {
    }

    record LiveNodeState(
            boolean inEnergized,
            boolean outEnergized,
            String formattedValue,
            String cumulativeText,
            boolean hasValue) {
    }

    record LiveSnapshot(
            Map<String, LiveNodeState> nodeStates,
            Set<String> energizedEdgeIds) {
    }

    record TraceResult(
            Set<String> nodeIds,
            Set<String> edgeIds) {
    }

    @FunctionalInterface
    interface RadixResolver {
        int displayRadix(int ladderIdx, String address);
    }

    /**
     * Pure grid topology analysis for a single {@link Ladder}.
     */
    static final class LadderAnalysis {
        final int cols;
        final int rows;
        final int railNetId = 0;
        final int[] ufParent;
        final Map<String, AnalyzedBlock> blocksByCellKey;
        final List<AnalyzedBlock> blocks;
        final Map<Integer, List<AnalyzedBlock>> netProducers;
        final Map<Integer, List<AnalyzedBlock>> netConsumers;
        final Set<Integer> activeNets;
        final Set<String> cycleCells;
        final Set<String> cycleEdgeKeys;
        final Set<String> disconnectedCells;
        final List<RungComponent> rungComponents;
        final List<AnalyzedBlock> commentBlocks;

        LadderAnalysis(
                int cols,
                int rows,
                int[] ufParent,
                Map<String, AnalyzedBlock> blocksByCellKey,
                List<AnalyzedBlock> blocks,
                Map<Integer, List<AnalyzedBlock>> netProducers,
                Map<Integer, List<AnalyzedBlock>> netConsumers,
                Set<Integer> activeNets,
                Set<String> cycleCells,
                Set<String> cycleEdgeKeys,
                Set<String> disconnectedCells,
                List<RungComponent> rungComponents,
                List<AnalyzedBlock> commentBlocks) {
            this.cols = cols;
            this.rows = rows;
            this.ufParent = ufParent;
            this.blocksByCellKey = blocksByCellKey;
            this.blocks = blocks;
            this.netProducers = netProducers;
            this.netConsumers = netConsumers;
            this.activeNets = activeNets;
            this.cycleCells = cycleCells;
            this.cycleEdgeKeys = cycleEdgeKeys;
            this.disconnectedCells = disconnectedCells;
            this.rungComponents = rungComponents;
            this.commentBlocks = commentBlocks;
        }

        int junctionNet(int col, int row) {
            if ((col < 1) || (col >= cols) || (row < 1) || (row >= rows)) {
                return -1;
            }
            int idx = 1 + (row * cols) + col;
            if ((idx < 0) || (idx >= ufParent.length)) {
                return -1;
            }
            return findRoot(ufParent, idx);
        }
    }

    static final class AnalyzedBlock {
        final LadderGrid grid;
        final int col;
        final int row;
        final String cellKey;
        final boolean comment;
        final int inNet;
        final int outNet;
        int rungGroup = -1;
        int depth = 1;

        AnalyzedBlock(LadderGrid grid, int inNet, int outNet) {
            this.grid = grid;
            this.col = grid.getColumnIndex();
            this.row = grid.getRowIndex();
            this.cellKey = cellKey(col, row);
            this.comment = (grid.getBlock() == LadderBlock.BLOCK_COMMENT);
            this.inNet = inNet;
            this.outNet = outNet;
        }
    }

    static final class RungComponent {
        final int rungIndex;
        final List<AnalyzedBlock> blocks;
        final boolean hasRailEntry;
        final int minRow;
        final int maxRow;
        final int minCol;

        RungComponent(int rungIndex, List<AnalyzedBlock> blocks, boolean hasRailEntry,
                int minRow, int maxRow, int minCol) {
            this.rungIndex = rungIndex;
            this.blocks = blocks;
            this.hasRailEntry = hasRailEntry;
            this.minRow = minRow;
            this.maxRow = maxRow;
            this.minCol = minCol;
        }
    }

    private record DataRef(
            String nodeId,
            String pinId,
            String scopeKey,
            String rawAddress,
            int tabIndex,
            int ladderIdx,
            String tabName,
            int col,
            int row,
            int rungGroup) {
    }

    private record DraftNode(
            String id,
            int tabIndex,
            int ladderIdx,
            String tabName,
            int col,
            int row,
            NodeKind kind,
            LadderBlock block,
            String title,
            String address,
            String comment,
            String scriptSnippet,
            List<BlueprintPin> inputPins,
            List<BlueprintPin> outputPins,
            int rungGroup,
            int depth,
            double relX,
            double relY,
            boolean customPositioned,
            boolean disconnected,
            boolean cycleError) {
    }

    private LadderBlueprintModel() {
    }

    static String railNodeId(int tabIndex, int rungGroup) {
        return "rail:" + tabIndex + ":" + rungGroup;
    }

    static String cellNodeId(int tabIndex, int col, int row) {
        return "cell:" + tabIndex + ":" + col + ":" + row;
    }

    static String execInPinId(String nodeId) {
        return nodeId + ":in:exec";
    }

    static String execOutPinId(String nodeId) {
        return nodeId + ":out:exec";
    }

    static String dataInPinId(String nodeId, int slot) {
        return nodeId + ":in:" + slot;
    }

    static String dataOutPinId(String nodeId, int slot) {
        return nodeId + ":out:" + slot;
    }

    static String cellKey(int col, int row) {
        return col + "," + row;
    }

    static double estimateNodeHeight(BlueprintNode node) {
        if (node == null) {
            return NODE_BASE_HEIGHT;
        }
        int rows = Math.max(node.inputPins().size(), node.outputPins().size());
        double extra = 0.0;
        if ((node.comment() != null) && !node.comment().isBlank()) {
            extra += EXTRA_INFO_HEIGHT;
        }
        if ((node.scriptSnippet() != null) && !node.scriptSnippet().isBlank()) {
            extra += EXTRA_INFO_HEIGHT;
        }
        if (!node.crossTabRefs().isEmpty()) {
            extra += 22.0;
        }
        return Math.max(NODE_BASE_HEIGHT, 44.0 + (Math.max(1, rows) * PIN_ROW_HEIGHT) + extra);
    }

    static double estimateNodeWidth(BlueprintNode node) {
        if (node == null) {
            return NODE_WIDTH;
        }
        return (node.kind() == NodeKind.POWER_RAIL) ? RAIL_WIDTH : NODE_WIDTH;
    }

    /**
     * Pure grid topology analyzer for a single {@link Ladder}.
     * Does not mutate the ladder or depend on prior {@code connectLadder()} calls.
     */
    static LadderAnalysis analyzeLadder(Ladder ladder) {
        if (ladder == null) {
            return new LadderAnalysis(0, 0, new int[1], Map.of(), List.of(),
                    Map.of(), Map.of(), Set.of(), Set.of(), Set.of(), Set.of(), List.of(), List.of());
        }
        int cols = Math.max(1, ladder.getColumn());
        int rows = Math.max(1, ladder.getRow());
        int junctionCount = 1 + (cols * rows);
        int[] parent = new int[junctionCount];
        for (int i = 0; i < junctionCount; i++) {
            parent[i] = i;
        }

        LadderGrid[][] matrix = new LadderGrid[cols][rows];
        for (LadderGrid grid : ladder.getLadderGrids()) {
            if (grid == null) {
                continue;
            }
            int c = grid.getColumnIndex();
            int r = grid.getRowIndex();
            if ((c >= 0) && (c < cols) && (r >= 0) && (r < rows)) {
                matrix[c][r] = grid;
            }
        }

        // Column 1 left junctions are wired directly to the left power bus (RAIL = 0).
        for (int r = 1; r < rows; r++) {
            union(parent, 0, 1 + (r * cols) + 1);
        }
        // Horizontal pass-through and vertical OR/branch wires.
        for (int r = 1; r < rows; r++) {
            for (int c = 1; c < cols; c++) {
                LadderGrid grid = matrix[c][r];
                if (grid == null) {
                    continue;
                }
                int jCur = 1 + (r * cols) + c;
                if ((grid.getBlock() == LadderBlock.CONNECT_LINE) && ((c + 1) < cols)) {
                    int jRight = 1 + (r * cols) + (c + 1);
                    union(parent, jCur, jRight);
                }
                if (grid.isVertical() && (r > 1)) {
                    int jUp = 1 + ((r - 1) * cols) + c;
                    union(parent, jCur, jUp);
                }
                if (grid.isVerticalOr() && ((r + 1) < rows)) {
                    int jDown = 1 + ((r + 1) * cols) + c;
                    union(parent, jCur, jDown);
                }
            }
        }

        Map<String, AnalyzedBlock> blocksByCellKey = new LinkedHashMap<>();
        List<AnalyzedBlock> logicBlocks = new ArrayList<>();
        List<AnalyzedBlock> commentBlocks = new ArrayList<>();
        Map<Integer, List<AnalyzedBlock>> netProducers = new HashMap<>();
        Map<Integer, List<AnalyzedBlock>> netConsumers = new HashMap<>();
        Set<Integer> activeNets = new HashSet<>();
        activeNets.add(0);

        for (int r = 1; r < rows; r++) {
            for (int c = 1; c < cols; c++) {
                LadderGrid grid = matrix[c][r];
                if (grid == null) {
                    continue;
                }
                LadderBlock block = grid.getBlock();
                if ((block == null) || (block == LadderBlock.EMPTY)
                        || (block == LadderBlock.CONTENTS) || (block == LadderBlock.CONNECT_LINE)) {
                    continue;
                }
                if (block == LadderBlock.BLOCK_COMMENT) {
                    AnalyzedBlock cb = new AnalyzedBlock(grid, -1, -1);
                    commentBlocks.add(cb);
                    blocksByCellKey.put(cb.cellKey, cb);
                    continue;
                }
                int inNet = findRoot(parent, 1 + (r * cols) + c);
                int outNet = (block.isContact() && ((c + 1) < cols))
                        ? findRoot(parent, 1 + (r * cols) + (c + 1))
                        : -1;
                AnalyzedBlock ab = new AnalyzedBlock(grid, inNet, outNet);
                logicBlocks.add(ab);
                blocksByCellKey.put(ab.cellKey, ab);
                if (inNet >= 0) {
                    netConsumers.computeIfAbsent(inNet, k -> new ArrayList<>()).add(ab);
                    activeNets.add(inNet);
                }
                if (outNet >= 0) {
                    netProducers.computeIfAbsent(outNet, k -> new ArrayList<>()).add(ab);
                    activeNets.add(outNet);
                }
            }
        }

        // Build adjacency among logicBlocks (across non-RAIL nets) to compute cycle detection,
        // reachability from RAIL, and rung connected components.
        int n = logicBlocks.size();
        Map<String, Integer> blockIdxMap = new HashMap<>();
        for (int i = 0; i < n; i++) {
            blockIdxMap.put(logicBlocks.get(i).cellKey, i);
        }
        List<List<Integer>> adjOut = new ArrayList<>(n);
        int[] compParent = new int[n];
        for (int i = 0; i < n; i++) {
            adjOut.add(new ArrayList<>());
            compParent[i] = i;
        }
        for (int i = 0; i < n; i++) {
            AnalyzedBlock src = logicBlocks.get(i);
            if (src.outNet > 0) {
                List<AnalyzedBlock> consumers = netConsumers.getOrDefault(src.outNet, List.of());
                for (AnalyzedBlock dst : consumers) {
                    int j = blockIdxMap.get(dst.cellKey);
                    adjOut.get(i).add(j);
                    union(compParent, i, j);
                }
            }
        }
        // Also union blocks that merely read the same non-RAIL net (e.g., broken parallel stubs)
        for (Map.Entry<Integer, List<AnalyzedBlock>> entry : netConsumers.entrySet()) {
            if (entry.getKey() <= 0) {
                continue;
            }
            List<AnalyzedBlock> group = entry.getValue();
            if (group.size() > 1) {
                int first = blockIdxMap.get(group.get(0).cellKey);
                for (int k = 1; k < group.size(); k++) {
                    union(compParent, first, blockIdxMap.get(group.get(k).cellKey));
                }
            }
        }
        // Same-net producers also share a rung component.
        for (Map.Entry<Integer, List<AnalyzedBlock>> entry : netProducers.entrySet()) {
            if (entry.getKey() <= 0) {
                continue;
            }
            List<AnalyzedBlock> group = entry.getValue();
            if (group.size() > 1) {
                int first = blockIdxMap.get(group.get(0).cellKey);
                for (int k = 1; k < group.size(); k++) {
                    union(compParent, first, blockIdxMap.get(group.get(k).cellKey));
                }
            }
        }

        // Reachability from RAIL (net 0)
        boolean[] reachable = new boolean[n];
        Deque<Integer> bfs = new ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            if (logicBlocks.get(i).inNet == 0) {
                reachable[i] = true;
                bfs.add(i);
            }
        }
        while (!bfs.isEmpty()) {
            int cur = bfs.poll();
            for (int nxt : adjOut.get(cur)) {
                if (!reachable[nxt]) {
                    reachable[nxt] = true;
                    bfs.add(nxt);
                }
            }
        }
        Set<String> disconnectedCells = new HashSet<>();
        for (int i = 0; i < n; i++) {
            if (!reachable[i]) {
                disconnectedCells.add(logicBlocks.get(i).cellKey);
            }
        }

        // Cycle detection (3-color DFS)
        int[] color = new int[n];
        Deque<Integer> stack = new ArrayDeque<>();
        Set<String> cycleCells = new HashSet<>();
        Set<String> cycleEdgeKeys = new HashSet<>();
        for (int i = 0; i < n; i++) {
            if (color[i] == 0) {
                detectCycles(i, adjOut, color, stack, logicBlocks, cycleCells, cycleEdgeKeys);
            }
        }

        // Group into ordered rung components
        Map<Integer, List<AnalyzedBlock>> rawGroups = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            int root = findRoot(compParent, i);
            rawGroups.computeIfAbsent(root, k -> new ArrayList<>()).add(logicBlocks.get(i));
        }
        List<RungComponent> rungComponents = new ArrayList<>();
        List<List<AnalyzedBlock>> sortedGroups = new ArrayList<>(rawGroups.values());
        sortedGroups.sort(Comparator
                .comparingInt((List<AnalyzedBlock> g) -> g.stream().mapToInt(b -> b.row).min().orElse(0))
                .thenComparingInt(g -> g.stream().mapToInt(b -> b.col).min().orElse(0)));

        for (int rIdx = 0; rIdx < sortedGroups.size(); rIdx++) {
            List<AnalyzedBlock> group = sortedGroups.get(rIdx);
            group.sort(Comparator.comparingInt((AnalyzedBlock b) -> b.row).thenComparingInt(b -> b.col));
            boolean hasRail = false;
            int minRow = Integer.MAX_VALUE;
            int maxRow = Integer.MIN_VALUE;
            int minCol = Integer.MAX_VALUE;
            for (AnalyzedBlock b : group) {
                b.rungGroup = rIdx;
                if (b.inNet == 0) {
                    hasRail = true;
                }
                if (b.row < minRow) {
                    minRow = b.row;
                }
                if (b.row > maxRow) {
                    maxRow = b.row;
                }
                if (b.col < minCol) {
                    minCol = b.col;
                }
            }
            computeDepthsForRung(group, blockIdxMap, adjOut);
            rungComponents.add(new RungComponent(rIdx, Collections.unmodifiableList(group),
                    hasRail, minRow, maxRow, minCol));
        }

        return new LadderAnalysis(
                cols,
                rows,
                parent,
                Collections.unmodifiableMap(blocksByCellKey),
                Collections.unmodifiableList(logicBlocks),
                Collections.unmodifiableMap(netProducers),
                Collections.unmodifiableMap(netConsumers),
                Collections.unmodifiableSet(activeNets),
                Collections.unmodifiableSet(cycleCells),
                Collections.unmodifiableSet(cycleEdgeKeys),
                Collections.unmodifiableSet(disconnectedCells),
                Collections.unmodifiableList(rungComponents),
                Collections.unmodifiableList(commentBlocks));
    }

    private static void detectCycles(
            int start,
            List<List<Integer>> adjOut,
            int[] color,
            Deque<Integer> stack,
            List<AnalyzedBlock> blocks,
            Set<String> cycleCells,
            Set<String> cycleEdgeKeys) {
        int[] nextEdge = new int[color.length];
        color[start] = 1;
        stack.push(start);
        while (!stack.isEmpty()) {
            int u = stack.peek();
            List<Integer> outs = adjOut.get(u);
            if (nextEdge[u] >= outs.size()) {
                stack.pop();
                color[u] = 2;
                continue;
            }
            int v = outs.get(nextEdge[u]++);
            if (color[v] == 1) {
                cycleEdgeKeys.add(blocks.get(u).cellKey + "->" + blocks.get(v).cellKey);
                cycleCells.add(blocks.get(u).cellKey);
                cycleCells.add(blocks.get(v).cellKey);
                for (int member : stack) {
                    cycleCells.add(blocks.get(member).cellKey);
                    if (member == v) {
                        break;
                    }
                }
            } else if (color[v] == 0) {
                color[v] = 1;
                stack.push(v);
            }
        }
    }

    private static void computeDepthsForRung(
            List<AnalyzedBlock> group,
            Map<String, Integer> blockIdxMap,
            List<List<Integer>> adjOut) {
        Map<Integer, AnalyzedBlock> inGroup = new HashMap<>();
        for (AnalyzedBlock ab : group) {
            inGroup.put(blockIdxMap.get(ab.cellKey), ab);
            ab.depth = (ab.inNet == 0) ? 1 : Math.max(1, ab.col);
        }
        // Relax shortest/longest acyclic path up to group.size() rounds (handles DAG + safe on cycles).
        for (int pass = 0; pass < group.size(); pass++) {
            boolean updated = false;
            for (AnalyzedBlock ab : group) {
                if (ab.inNet == 0) {
                    ab.depth = 1;
                }
                int u = blockIdxMap.get(ab.cellKey);
                for (int v : adjOut.get(u)) {
                    AnalyzedBlock dst = inGroup.get(v);
                    if ((dst != null) && (dst != ab)) {
                        int candidate = Math.min(group.size() + 2, ab.depth + 1);
                        if (dst.inNet != 0) {
                            if (pass == 0) {
                                dst.depth = candidate;
                                updated = true;
                            } else if (candidate > dst.depth) {
                                dst.depth = candidate;
                                updated = true;
                            }
                        }
                    }
                }
            }
            if (!updated && (pass > 0)) {
                break;
            }
        }
    }

    /**
     * Build the full Blueprint graph from the current ladders list.
     */
    static BlueprintGraph buildGraph(
            List<Ladder> allLadders,
            int activeTabIndex,
            ScopeMode scopeMode,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        ScopeMode effectiveScope = (scopeMode != null) ? scopeMode : ScopeMode.ACTIVE_TAB;
        List<Ladder> safeLadders = (allLadders != null) ? allLadders : List.of();
        int clampedActive = (safeLadders.isEmpty())
                ? -1
                : Math.max(0, Math.min(activeTabIndex, safeLadders.size() - 1));

        List<LadderAnalysis> analyses = new ArrayList<>(safeLadders.size());
        for (Ladder ladder : safeLadders) {
            analyses.add(analyzeLadder(ladder));
        }

        // Index ALL data writers & readers across ALL tabs for cross-tab portal badges and ALL_TABS wires.
        Map<String, List<DataRef>> allWriters = new HashMap<>();
        Map<String, List<DataRef>> allReaders = new HashMap<>();
        for (int tabIdx = 0; tabIdx < safeLadders.size(); tabIdx++) {
            Ladder ladder = safeLadders.get(tabIdx);
            LadderAnalysis analysis = analyses.get(tabIdx);
            int ladderIdx = ladder.getIdx();
            String tabName = ladder.getName();
            for (AnalyzedBlock ab : analysis.blocks) {
                String nodeId = cellNodeId(tabIdx, ab.col, ab.row);
                List<BlueprintPin> inputs = new ArrayList<>();
                List<BlueprintPin> outputs = new ArrayList<>();
                buildPins(ab.grid, nodeId, ladderIdx, inputs, outputs);
                for (BlueprintPin pin : outputs) {
                    String sk = scopeKey(ladderIdx, pin.address());
                    if (sk != null) {
                        allWriters.computeIfAbsent(sk, k -> new ArrayList<>()).add(new DataRef(
                                nodeId, pin.id(), sk, pin.address(), tabIdx, ladderIdx, tabName,
                                ab.col, ab.row, ab.rungGroup));
                    }
                }
                for (BlueprintPin pin : inputs) {
                    if (!pin.numericLiteral()) {
                        String sk = scopeKey(ladderIdx, pin.address());
                        if (sk != null) {
                            allReaders.computeIfAbsent(sk, k -> new ArrayList<>()).add(new DataRef(
                                    nodeId, pin.id(), sk, pin.address(), tabIdx, ladderIdx, tabName,
                                    ab.col, ab.row, ab.rungGroup));
                        }
                    }
                }
            }
        }

        List<TabFrame> tabFrames = new ArrayList<>();
        List<BlueprintNode> finalNodes = new ArrayList<>();
        List<BlueprintEdge> edges = new ArrayList<>();
        Set<String> seenEdgeIds = new HashSet<>();

        double nextTabY = MARGIN_Y;
        for (int tabIdx = 0; tabIdx < safeLadders.size(); tabIdx++) {
            if ((effectiveScope == ScopeMode.ACTIVE_TAB) && (tabIdx != clampedActive)) {
                continue;
            }
            Ladder ladder = safeLadders.get(tabIdx);
            LadderAnalysis analysis = analyses.get(tabIdx);
            int ladderIdx = ladder.getIdx();
            String tabName = ladder.getName();
            LadderBlueprintLayout manualLayout = ladder.getBlueprintLayout();

            List<DraftNode> tabDrafts = new ArrayList<>();
            Map<Integer, String> railIdsByRung = new HashMap<>();

            // Build merged vertical band ordering across rung components and comment rows
            double cursorY = (effectiveScope == ScopeMode.ALL_TABS) ? TAB_FRAME_HEADER + 16.0 : MARGIN_Y;
            double originX = (effectiveScope == ScopeMode.ALL_TABS) ? TAB_FRAME_PADDING : MARGIN_X;

            Map<Integer, List<AnalyzedBlock>> commentsByRow = new HashMap<>();
            for (AnalyzedBlock cb : analysis.commentBlocks) {
                commentsByRow.computeIfAbsent(cb.row, k -> new ArrayList<>()).add(cb);
            }

            // Build bands (rung components + standalone comment rows) sorted by row
            record LayoutBand(int sortRow, int sortCol, RungComponent rung, AnalyzedBlock standaloneComment) {
            }
            List<LayoutBand> bands = new ArrayList<>();
            Set<Integer> rowsWithRung = new HashSet<>();
            for (RungComponent rc : analysis.rungComponents) {
                bands.add(new LayoutBand(rc.minRow, rc.minCol, rc, null));
                for (AnalyzedBlock b : rc.blocks) {
                    rowsWithRung.add(b.row);
                }
            }
            for (AnalyzedBlock cb : analysis.commentBlocks) {
                if (!rowsWithRung.contains(cb.row)) {
                    bands.add(new LayoutBand(cb.row, cb.col, null, cb));
                }
            }
            bands.sort(Comparator.comparingInt(LayoutBand::sortRow).thenComparingInt(LayoutBand::sortCol));

            Map<Integer, Double> rungTopY = new HashMap<>();
            Map<Integer, Integer> rungMaxDepth = new HashMap<>();

            for (LayoutBand band : bands) {
                if (band.standaloneComment() != null) {
                    AnalyzedBlock cb = band.standaloneComment();
                    String nodeId = cellNodeId(tabIdx, cb.col, cb.row);
                    String commentText = (cb.grid.getComment() != null) ? cb.grid.getComment() : "";
                    double autoX = originX;
                    double autoY = cursorY;
                    LadderBlueprintLayout.Position manual = manualLayout.get(cb.col, cb.row);
                    double x = (manual != null) ? manual.x() : autoX;
                    double y = (manual != null) ? manual.y() : autoY;
                    tabDrafts.add(new DraftNode(
                            nodeId, tabIdx, ladderIdx, tabName, cb.col, cb.row,
                            NodeKind.COMMENT, LadderBlock.BLOCK_COMMENT,
                            ";", "", commentText, null,
                            List.of(), List.of(),
                            -1, 0, x, y, manual != null, false, false));
                    cursorY += ROW_STEP * 0.78;
                    continue;
                }

                RungComponent rc = band.rung();
                rungTopY.put(rc.rungIndex, cursorY);

                // Bucket blocks in this rung by depth so parallel OR branches stack vertically without collision
                Map<Integer, List<AnalyzedBlock>> byDepth = new LinkedHashMap<>();
                int maxDepth = 1;
                for (AnalyzedBlock ab : rc.blocks) {
                    byDepth.computeIfAbsent(ab.depth, k -> new ArrayList<>()).add(ab);
                    if (ab.depth > maxDepth) {
                        maxDepth = ab.depth;
                    }
                }
                rungMaxDepth.put(rc.rungIndex, maxDepth);

                int maxStack = 1;
                for (List<AnalyzedBlock> bucket : byDepth.values()) {
                    bucket.sort(Comparator.comparingInt((AnalyzedBlock b) -> b.row).thenComparingInt(b -> b.col));
                    if (bucket.size() > maxStack) {
                        maxStack = bucket.size();
                    }
                }

                if (rc.hasRailEntry) {
                    String rId = railNodeId(tabIdx, rc.rungIndex);
                    railIdsByRung.put(rc.rungIndex, rId);
                    String rowTag = (rc.minRow == rc.maxRow)
                            ? ("R" + rc.minRow)
                            : ("R" + rc.minRow + "-" + rc.maxRow);
                    String railTitle = I18n.get("blueprint.rail.label") + " " + rowTag;
                    List<BlueprintPin> railOut = List.of(
                            new BlueprintPin(execOutPinId(rId), PinKind.EXEC_OUT, "", "", -2, false, false));
                    tabDrafts.add(new DraftNode(
                            rId, tabIdx, ladderIdx, tabName, 0, rc.minRow,
                            NodeKind.POWER_RAIL, LadderBlock.EMPTY,
                            railTitle, "", "", null,
                            List.of(), railOut,
                            rc.rungIndex, 0,
                            originX, cursorY, false, false, false));
                }

                double rungOriginX = rc.hasRailEntry ? (originX + RAIL_WIDTH + 60.0) : originX;
                for (Map.Entry<Integer, List<AnalyzedBlock>> depthEntry : byDepth.entrySet()) {
                    int depth = depthEntry.getKey();
                    List<AnalyzedBlock> bucket = depthEntry.getValue();
                    for (int lane = 0; lane < bucket.size(); lane++) {
                        AnalyzedBlock ab = bucket.get(lane);
                        String nodeId = cellNodeId(tabIdx, ab.col, ab.row);
                        List<BlueprintPin> inPins = new ArrayList<>();
                        List<BlueprintPin> outPins = new ArrayList<>();
                        buildPins(ab.grid, nodeId, ladderIdx, inPins, outPins);
                        NodeKind kind = classifyBlock(ab.grid.getBlock());
                        String addr = nonNull(ab.grid.getAddress());
                        String comment = resolveBlockComment(ab.grid, ladderIdx, addr, commentMap);
                        String scriptSnippet = extractScriptSnippet(ab.grid);
                        double autoX = rungOriginX + (Math.max(0, depth - 1) * COL_STEP);
                        double autoY = cursorY + (lane * ROW_STEP);
                        LadderBlueprintLayout.Position manual = manualLayout.get(ab.col, ab.row);
                        double x = (manual != null) ? manual.x() : autoX;
                        double y = (manual != null) ? manual.y() : autoY;
                        boolean disconn = analysis.disconnectedCells.contains(ab.cellKey);
                        boolean cyc = analysis.cycleCells.contains(ab.cellKey);
                        tabDrafts.add(new DraftNode(
                                nodeId, tabIdx, ladderIdx, tabName, ab.col, ab.row,
                                kind, ab.grid.getBlock(),
                                formatTitle(ab.grid.getBlock()), addr, comment, scriptSnippet,
                                Collections.unmodifiableList(inPins),
                                Collections.unmodifiableList(outPins),
                                ab.rungGroup, depth, x, y, manual != null, disconn, cyc));
                    }
                }

                // Place inline comments that live on the same row as this rung to the right of maxDepth
                double commentColX = rungOriginX + (maxDepth * COL_STEP);
                int inlineCommentOffset = 0;
                Set<Integer> rungRows = new HashSet<>();
                for (AnalyzedBlock ab : rc.blocks) {
                    rungRows.add(ab.row);
                }
                List<AnalyzedBlock> inlineComments = new ArrayList<>();
                for (Integer r : rungRows) {
                    List<AnalyzedBlock> cbs = commentsByRow.get(r);
                    if (cbs != null) {
                        inlineComments.addAll(cbs);
                    }
                }
                inlineComments.sort(Comparator.comparingInt((AnalyzedBlock b) -> b.row).thenComparingInt(b -> b.col));
                for (AnalyzedBlock cb : inlineComments) {
                    String nodeId = cellNodeId(tabIdx, cb.col, cb.row);
                    double autoX = commentColX;
                    double autoY = cursorY + (inlineCommentOffset * (ROW_STEP * 0.78));
                    inlineCommentOffset++;
                    LadderBlueprintLayout.Position manual = manualLayout.get(cb.col, cb.row);
                    double x = (manual != null) ? manual.x() : autoX;
                    double y = (manual != null) ? manual.y() : autoY;
                    tabDrafts.add(new DraftNode(
                            nodeId, tabIdx, ladderIdx, tabName, cb.col, cb.row,
                            NodeKind.COMMENT, LadderBlock.BLOCK_COMMENT,
                            ";", "", nonNull(cb.grid.getComment()), null,
                            List.of(), List.of(),
                            rc.rungIndex, maxDepth + 1, x, y, manual != null, false, false));
                }

                int totalLanes = Math.max(maxStack, inlineCommentOffset);
                cursorY += (totalLanes * ROW_STEP) + RUNG_GAP;
            }

            // Compute TabFrame bounding box in ALL_TABS mode and offset draft coordinates into scene coordinates
            double frameOffsetX = 0.0;
            double frameOffsetY = 0.0;
            if (effectiveScope == ScopeMode.ALL_TABS) {
                double minX = 0.0;
                double minY = 0.0;
                double maxX = 480.0;
                double maxY = Math.max(180.0, cursorY + TAB_FRAME_PADDING);
                if (!tabDrafts.isEmpty()) {
                    minX = Double.POSITIVE_INFINITY;
                    minY = Double.POSITIVE_INFINITY;
                    maxX = Double.NEGATIVE_INFINITY;
                    maxY = Double.NEGATIVE_INFINITY;
                    for (DraftNode d : tabDrafts) {
                        double w = (d.kind() == NodeKind.POWER_RAIL) ? RAIL_WIDTH : NODE_WIDTH;
                        double extraH = ((d.comment() != null && !d.comment().isBlank()) ? EXTRA_INFO_HEIGHT : 0.0)
                                + ((d.scriptSnippet() != null && !d.scriptSnippet().isBlank()) ? EXTRA_INFO_HEIGHT : 0.0)
                                + EXTRA_INFO_HEIGHT;
                        double h = Math.max(NODE_BASE_HEIGHT,
                                44.0 + (Math.max(1, Math.max(d.inputPins().size(), d.outputPins().size())) * PIN_ROW_HEIGHT) + extraH);
                        minX = Math.min(minX, d.relX());
                        minY = Math.min(minY, d.relY());
                        maxX = Math.max(maxX, d.relX() + w);
                        maxY = Math.max(maxY, d.relY() + h);
                    }
                }
                double shiftX = (minX < TAB_FRAME_PADDING) ? (TAB_FRAME_PADDING - minX) : 0.0;
                double shiftY = (minY < (TAB_FRAME_HEADER + 16.0)) ? ((TAB_FRAME_HEADER + 16.0) - minY) : 0.0;
                frameOffsetX = MARGIN_X + shiftX;
                frameOffsetY = nextTabY + shiftY;
                double frameW = Math.max(520.0, maxX + shiftX + TAB_FRAME_PADDING);
                double frameH = Math.max(200.0, maxY + shiftY + TAB_FRAME_PADDING);
                tabFrames.add(new TabFrame(tabIdx, ladderIdx, tabName, MARGIN_X, nextTabY, frameW, frameH));
                nextTabY += frameH + TAB_GAP;
            }

            // Materialize final BlueprintNodes with cross-tab ref badges attached
            for (DraftNode d : tabDrafts) {
                List<CrossTabRef> refs = collectCrossTabRefs(d, allWriters, allReaders);
                finalNodes.add(new BlueprintNode(
                        d.id(), d.tabIndex(), d.ladderIdx(), d.tabName(),
                        d.col(), d.row(), d.kind(), d.block(),
                        d.title(), d.address(), d.comment(), d.scriptSnippet(),
                        d.inputPins(), d.outputPins(),
                        refs, d.rungGroup(), d.depth(),
                        d.relX() + frameOffsetX, d.relY() + frameOffsetY,
                        d.customPositioned(), d.disconnected(), d.cycleError()));
            }

            // Emit EXEC edges for this tab
            for (AnalyzedBlock ab : analysis.blocks) {
                String targetId = cellNodeId(tabIdx, ab.col, ab.row);
                String targetInPin = execInPinId(targetId);
                if (ab.inNet == 0) {
                    String railId = railIdsByRung.get(ab.rungGroup);
                    if (railId != null) {
                        addEdge(edges, seenEdgeIds, WireKind.EXEC,
                                railId, execOutPinId(railId), targetId, targetInPin, "", false);
                    }
                }
                if (ab.outNet > 0) {
                    String srcOutPin = execOutPinId(targetId);
                    for (AnalyzedBlock downstream : analysis.netConsumers.getOrDefault(ab.outNet, List.of())) {
                        String dstId = cellNodeId(tabIdx, downstream.col, downstream.row);
                        boolean edgeCyc = analysis.cycleEdgeKeys.contains(ab.cellKey + "->" + downstream.cellKey);
                        addEdge(edges, seenEdgeIds, WireKind.EXEC,
                                targetId, srcOutPin, dstId, execInPinId(dstId), "", edgeCyc);
                    }
                }
            }
        }

        // Emit DATA / DATA_FEEDBACK / DATA_CROSS_TAB edges among visible nodes
        Map<String, BlueprintNode> nodesById = new LinkedHashMap<>();
        for (BlueprintNode node : finalNodes) {
            nodesById.put(node.id(), node);
        }

        for (Map.Entry<String, List<DataRef>> readerEntry : allReaders.entrySet()) {
            String sk = readerEntry.getKey();
            List<DataRef> writers = allWriters.get(sk);
            if ((writers == null) || writers.isEmpty()) {
                continue;
            }
            for (DataRef reader : readerEntry.getValue()) {
                BlueprintNode readerNode = nodesById.get(reader.nodeId());
                if (readerNode == null) {
                    continue;
                }
                for (DataRef writer : writers) {
                    BlueprintNode writerNode = nodesById.get(writer.nodeId());
                    if (writerNode == null) {
                        continue;
                    }
                    WireKind wireKind;
                    if (writer.tabIndex() != reader.tabIndex()) {
                        wireKind = WireKind.DATA_CROSS_TAB;
                    } else if (writer.nodeId().equals(reader.nodeId())
                            || ((writer.rungGroup() == reader.rungGroup())
                                    && (writer.rungGroup() >= 0)
                                    && (writer.col() >= reader.col()))) {
                        wireKind = WireKind.DATA_FEEDBACK;
                    } else {
                        wireKind = WireKind.DATA;
                    }
                    addEdge(edges, seenEdgeIds, wireKind,
                            writer.nodeId(), writer.pinId(),
                            reader.nodeId(), reader.pinId(),
                            writer.rawAddress(), false);
                }
            }
        }

        return new BlueprintGraph(
                effectiveScope,
                clampedActive,
                Collections.unmodifiableList(tabFrames),
                Collections.unmodifiableList(finalNodes),
                Collections.unmodifiableList(edges),
                Collections.unmodifiableMap(nodesById));
    }

    private static List<CrossTabRef> collectCrossTabRefs(
            DraftNode draft,
            Map<String, List<DataRef>> allWriters,
            Map<String, List<DataRef>> allReaders) {
        if ((draft.kind() == NodeKind.POWER_RAIL) || (draft.kind() == NodeKind.COMMENT)) {
            return List.of();
        }
        List<CrossTabRef> refs = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (BlueprintPin outPin : draft.outputPins()) {
            String sk = scopeKey(draft.ladderIdx(), outPin.address());
            if (sk == null) {
                continue;
            }
            for (DataRef reader : allReaders.getOrDefault(sk, List.of())) {
                if (reader.tabIndex() != draft.tabIndex()) {
                    String key = "R:" + reader.tabIndex() + ":" + reader.col() + ":" + reader.row() + ":" + reader.rawAddress();
                    if (seen.add(key)) {
                        refs.add(new CrossTabRef(reader.tabIndex(), reader.tabName(),
                                reader.col(), reader.row(), reader.rawAddress(), false));
                    }
                }
            }
        }
        for (BlueprintPin inPin : draft.inputPins()) {
            if (inPin.numericLiteral()) {
                continue;
            }
            String sk = scopeKey(draft.ladderIdx(), inPin.address());
            if (sk == null) {
                continue;
            }
            for (DataRef writer : allWriters.getOrDefault(sk, List.of())) {
                if (writer.tabIndex() != draft.tabIndex()) {
                    String key = "W:" + writer.tabIndex() + ":" + writer.col() + ":" + writer.row() + ":" + writer.rawAddress();
                    if (seen.add(key)) {
                        refs.add(new CrossTabRef(writer.tabIndex(), writer.tabName(),
                                writer.col(), writer.row(), writer.rawAddress(), true));
                    }
                }
            }
        }
        return refs.isEmpty() ? List.of() : Collections.unmodifiableList(refs);
    }

    private static void addEdge(
            List<BlueprintEdge> edges,
            Set<String> seenEdgeIds,
            WireKind kind,
            String fromNodeId,
            String fromPinId,
            String toNodeId,
            String toPinId,
            String address,
            boolean cycleError) {
        String baseId = kind.name() + ":" + fromPinId + "->" + toPinId;
        String edgeId = baseId;
        int suffix = 1;
        while (!seenEdgeIds.add(edgeId)) {
            edgeId = baseId + "#" + (++suffix);
        }
        edges.add(new BlueprintEdge(edgeId, kind, fromNodeId, fromPinId, toNodeId, toPinId, address, cycleError));
    }

    private static void buildPins(
            LadderGrid grid,
            String nodeId,
            int ladderIdx,
            List<BlueprintPin> inputs,
            List<BlueprintPin> outputs) {
        LadderBlock block = grid.getBlock();
        if ((block == null) || (block == LadderBlock.EMPTY)
                || (block == LadderBlock.CONTENTS) || (block == LadderBlock.CONNECT_LINE)
                || (block == LadderBlock.BLOCK_COMMENT)) {
            return;
        }
        inputs.add(new BlueprintPin(execInPinId(nodeId), PinKind.EXEC_IN, "EXEC", "", -2, false, false));
        String addr = nonNull(grid.getAddress());
        boolean localAddr = isLocalAddress(addr);
        LadderGrid.BlockFunction[] fns = grid.getBlockFunctions();

        if (block.isLoad()) {
            if (block.hasAddress()) {
                inputs.add(new BlueprintPin(dataInPinId(nodeId, -1), PinKind.DATA_IN, "IN", addr, -1, false, localAddr));
            }
            outputs.add(new BlueprintPin(execOutPinId(nodeId), PinKind.EXEC_OUT, "THEN", "", -2, false, false));
            return;
        }
        if (block.isComparison()) {
            if ((block == LadderBlock.COMPARISON_IN_RANGE) || (block == LadderBlock.COMPARISON_OUT_RANGE)) {
                inputs.add(new BlueprintPin(dataInPinId(nodeId, -1), PinKind.DATA_IN, "IN", addr, -1, false, localAddr));
                inputs.add(functionPinAt(nodeId, fns, 0, "MIN"));
                inputs.add(functionPinAt(nodeId, fns, 1, "MAX"));
            } else if ((block == LadderBlock.COMPARISON_BIT_TEST) || (block == LadderBlock.COMPARISON_BIT_TEST_NOT)) {
                inputs.add(new BlueprintPin(dataInPinId(nodeId, -1), PinKind.DATA_IN, "IN", addr, -1, false, localAddr));
                inputs.add(functionPinAt(nodeId, fns, 0, "BIT"));
            } else {
                inputs.add(new BlueprintPin(dataInPinId(nodeId, -1), PinKind.DATA_IN, "A", addr, -1, false, localAddr));
                inputs.add(functionPinAt(nodeId, fns, 0, "B"));
            }
            outputs.add(new BlueprintPin(execOutPinId(nodeId), PinKind.EXEC_OUT, "TRUE", "", -2, false, false));
            return;
        }

        switch (block) {
            case MASTER_CONTROL_RESET, JUMP, LABEL, CALL, SUBROUTINE, RETURN,
                    NEXT_LOOP, BREAK_LOOP, END, NOP -> {
                // Exec-only flow control instructions (no IO data value pin)
            }
            case OUT, OUT_NOT, OUT_RISING, OUT_RISING_NOT, OUT_FALLING, OUT_FALLING_NOT,
                    SET, RESET, ALTERNATE, INCREMENT, DECREMENT, RANDOM, SCRIPT, MASTER_CONTROL,
                    TIME_READ, SCAN_TIME ->
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            case FOR_LOOP -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "CNT"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "IDX",
                        addr, -1, false, localAddr));
            }
            case SR_LATCH, RS_LATCH -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "R"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case BIT_SET, BIT_RESET, BIT_INVERT -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "BIT"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case MOVE -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "SRC"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "DST",
                        addr, -1, false, localAddr));
            }
            case EXCHANGE -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "B->A"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case TIMER, TIMER_NOT, TIMER_OFF, TIMER_RETENTIVE -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "SV(ms)"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "Q",
                        addr, -1, false, localAddr));
            }
            case TIMER_PULSE -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "PT(ms)"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "Q",
                        addr, -1, false, localAddr));
            }
            case TIMER_BLINK -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "ON(ms)"));
                inputs.add(functionPinAt(nodeId, fns, 1, "OFF(ms)"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "Q",
                        addr, -1, false, localAddr));
            }
            case COUNTER, COUNTER_NOT -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "PV"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "Q",
                        addr, -1, false, localAddr));
            }
            case COUNTER_DOWN -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "LD"));
                inputs.add(functionPinAt(nodeId, fns, 1, "PV"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "Q",
                        addr, -1, false, localAddr));
            }
            case COUNTER_UP_DOWN -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "CD"));
                inputs.add(functionPinAt(nodeId, fns, 1, "PV"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "Q",
                        addr, -1, false, localAddr));
            }
            case SELECT -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "SEL"));
                inputs.add(functionPinAt(nodeId, fns, 1, "IN0"));
                inputs.add(functionPinAt(nodeId, fns, 2, "IN1"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case LIMIT -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "MIN"));
                inputs.add(functionPinAt(nodeId, fns, 1, "IN"));
                inputs.add(functionPinAt(nodeId, fns, 2, "MAX"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case SCALE -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "IN"));
                inputs.add(functionPinAt(nodeId, fns, 1, "IN_MAX"));
                inputs.add(functionPinAt(nodeId, fns, 2, "OUT_MAX"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case ZONE_COMPARE -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "IN"));
                inputs.add(functionPinAt(nodeId, fns, 1, "LO"));
                inputs.add(functionPinAt(nodeId, fns, 2, "HI"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case BLOCK_MOVE, ARRAY_SUM, ARRAY_MEAN, ARRAY_MIN, ARRAY_MAX -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "SRC"));
                inputs.add(functionPinAt(nodeId, fns, 1, "N"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "DST",
                        addr, -1, false, localAddr));
            }
            case FILL_MOVE, WORD_SHIFT_LEFT, WORD_SHIFT_RIGHT -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "VAL"));
                inputs.add(functionPinAt(nodeId, fns, 1, "N"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "DST",
                        addr, -1, false, localAddr));
            }
            case BIT_SHIFT_LEFT, BIT_SHIFT_RIGHT -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "BIT"));
                inputs.add(functionPinAt(nodeId, fns, 1, "N"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "DST",
                        addr, -1, false, localAddr));
            }
            case ZONE_RESET, ZONE_SET -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "N"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "DST",
                        addr, -1, false, localAddr));
            }
            case ARRAY_SORT -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "N"));
                inputs.add(functionPinAt(nodeId, fns, 1, "DIR"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "DST",
                        addr, -1, false, localAddr));
            }
            case ARRAY_SEARCH -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "SRC"));
                inputs.add(functionPinAt(nodeId, fns, 1, "N"));
                inputs.add(functionPinAt(nodeId, fns, 2, "KEY"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "IDX",
                        addr, -1, false, localAddr));
            }
            case MULTIPLEX -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "SRC"));
                inputs.add(functionPinAt(nodeId, fns, 1, "IDX"));
                inputs.add(functionPinAt(nodeId, fns, 2, "N"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case DEMULTIPLEX -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "IDX"));
                inputs.add(functionPinAt(nodeId, fns, 1, "VAL"));
                inputs.add(functionPinAt(nodeId, fns, 2, "N"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "BASE",
                        addr, -1, false, localAddr));
            }
            case FIFO_WRITE -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "VAL"));
                inputs.add(functionPinAt(nodeId, fns, 1, "MAX"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "BASE",
                        addr, -1, false, localAddr));
            }
            case FIFO_READ, LIFO_READ -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "BASE"));
                inputs.add(functionPinAt(nodeId, fns, 1, "MAX"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case PID_CONTROL -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "PV"));
                inputs.add(functionPinAt(nodeId, fns, 1, "SV"));
                inputs.add(functionPinAt(nodeId, fns, 2, "PARAM"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "MV",
                        addr, -1, false, localAddr));
            }
            case RAMP -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "START"));
                inputs.add(functionPinAt(nodeId, fns, 1, "END"));
                inputs.add(functionPinAt(nodeId, fns, 2, "T(ms)"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case HYSTERESIS, DEADBAND -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "IN"));
                inputs.add(functionPinAt(nodeId, fns, 1, "LOW"));
                inputs.add(functionPinAt(nodeId, fns, 2, "HIGH"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            case LOW_PASS_FILTER -> {
                inputs.add(functionPinAt(nodeId, fns, 0, "IN"));
                inputs.add(functionPinAt(nodeId, fns, 1, "TAU"));
                outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                        addr, -1, false, localAddr));
            }
            default -> {
                int opCount = block.operandCount();
                if (opCount == 1) {
                    inputs.add(functionPinAt(nodeId, fns, 0, "SRC"));
                } else if (opCount == 2) {
                    inputs.add(functionPinAt(nodeId, fns, 0, "A"));
                    inputs.add(functionPinAt(nodeId, fns, 1, "B"));
                } else {
                    for (int slot = 0; slot < opCount; slot++) {
                        inputs.add(functionPinAt(nodeId, fns, slot, "P" + (slot + 1)));
                    }
                }
                if (block.isOutput()) {
                    outputs.add(new BlueprintPin(dataOutPinId(nodeId, -1), PinKind.DATA_OUT, "OUT",
                            addr, -1, false, localAddr));
                }
            }
        }
    }

    private static BlueprintPin functionPinAt(
            String nodeId,
            LadderGrid.BlockFunction[] fns,
            int slot,
            String label) {
        LadderGrid.BlockFunction fn = ((fns != null) && (slot >= 0) && (slot < fns.length)) ? fns[slot] : null;
        return functionPin(nodeId, fn, slot, label);
    }

    private static BlueprintPin functionPin(
            String nodeId,
            LadderGrid.BlockFunction fn,
            int slot,
            String label) {
        if (fn != null) {
            if (fn.isNumber()) {
                int radix = (fn.getRadix() > 0) ? fn.getRadix() : LadderNumber.RADIX_DECIMAL;
                String lit = LadderNumber.formatDisplay(fn.getValue(), radix);
                return new BlueprintPin(dataInPinId(nodeId, slot), PinKind.DATA_IN, label, lit, slot, true, false);
            }
            String fnAddr = nonNull(fn.getAddress());
            return new BlueprintPin(dataInPinId(nodeId, slot), PinKind.DATA_IN, label, fnAddr, slot,
                    false, isLocalAddress(fnAddr));
        }
        return new BlueprintPin(dataInPinId(nodeId, slot), PinKind.DATA_IN, label, "", slot, false, false);
    }

    /**
     * Evaluate live energized states and IO values across all nodes and edges.
     */
    static LiveSnapshot evaluateLive(
            BlueprintGraph graph,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            boolean running,
            RadixResolver radixResolver) {
        if (graph == null) {
            return new LiveSnapshot(Map.of(), Set.of());
        }
        Map<String, List<BlueprintEdge>> outgoingExec = new HashMap<>();
        for (BlueprintEdge edge : graph.edges()) {
            if (edge.kind() == WireKind.EXEC) {
                outgoingExec.computeIfAbsent(edge.fromNodeId(), k -> new ArrayList<>()).add(edge);
            }
        }

        Map<String, Boolean> inEnergized = new HashMap<>();
        Map<String, Boolean> outEnergized = new HashMap<>();
        Map<String, Boolean> contactConducts = new HashMap<>();

        // Precompute contact/comparison conduction and values
        Map<String, String> valueTexts = new HashMap<>();
        Map<String, String> cumulativeTexts = new HashMap<>();
        Map<String, Boolean> hasValues = new HashMap<>();

        for (BlueprintNode node : graph.nodes()) {
            if (node.kind() == NodeKind.POWER_RAIL) {
                inEnergized.put(node.id(), running);
                outEnergized.put(node.id(), running);
                continue;
            }
            if (node.kind() == NodeKind.COMMENT) {
                inEnergized.put(node.id(), false);
                outEnergized.put(node.id(), false);
                continue;
            }
            LadderIo primaryIo = ((node.block() != null) && node.block().usesIoAddress())
                    ? lookupIo(ioMap, node.ladderIdx(), node.address())
                    : null;
            int radix = ((radixResolver != null) && (node.block() != null) && node.block().usesIoAddress())
                    ? radixResolver.displayRadix(node.ladderIdx(), node.address())
                    : LadderNumber.RADIX_DECIMAL;
            if (primaryIo != null) {
                hasValues.put(node.id(), Boolean.TRUE);
                valueTexts.put(node.id(), LadderNumber.formatDisplay(primaryIo.getValue(), radix));
                if (node.block().isTimerOrCounter()) {
                    String cumText = formatCumulativeText(node, primaryIo, ioMap);
                    if (!cumText.isEmpty()) {
                        cumulativeTexts.put(node.id(), cumText);
                    }
                }
            } else {
                hasValues.put(node.id(), Boolean.FALSE);
                valueTexts.put(node.id(), "");
            }

            if (running && (node.block() != null) && node.block().isContact()) {
                contactConducts.put(node.id(), evaluateContactConduction(node, primaryIo, ioMap));
            } else {
                contactConducts.put(node.id(), Boolean.FALSE);
            }
        }

        // Propagate EXEC energization from POWER_RAIL nodes using BFS (cycle-safe)
        Deque<String> queue = new ArrayDeque<>();
        for (BlueprintNode node : graph.nodes()) {
            if ((node.kind() == NodeKind.POWER_RAIL) && Boolean.TRUE.equals(outEnergized.get(node.id()))) {
                queue.add(node.id());
            }
        }
        propagateExecWave(queue, outgoingExec, graph.nodesById(), inEnergized, outEnergized, contactConducts);

        // Propagate LOGIC_INVERT (INV) branches left-to-right when their input rail/branch is OFF
        if (running) {
            List<BlueprintNode> invertNodes = new ArrayList<>();
            for (BlueprintNode node : graph.nodes()) {
                if ((node.block() == LadderBlock.LOGIC_INVERT) && !node.disconnected()) {
                    invertNodes.add(node);
                }
            }
            invertNodes.sort(Comparator.comparingInt(BlueprintNode::col).thenComparingInt(BlueprintNode::row));
            for (BlueprintNode invNode : invertNodes) {
                if (!Boolean.TRUE.equals(inEnergized.get(invNode.id()))
                        && !Boolean.TRUE.equals(outEnergized.get(invNode.id()))) {
                    outEnergized.put(invNode.id(), Boolean.TRUE);
                    queue.add(invNode.id());
                    propagateExecWave(queue, outgoingExec, graph.nodesById(), inEnergized, outEnergized, contactConducts);
                }
            }
        }

        Map<String, LiveNodeState> nodeStates = new LinkedHashMap<>();
        for (BlueprintNode node : graph.nodes()) {
            boolean inOn = Boolean.TRUE.equals(inEnergized.get(node.id()));
            boolean outOn = Boolean.TRUE.equals(outEnergized.get(node.id()));
            nodeStates.put(node.id(), new LiveNodeState(
                    inOn,
                    outOn,
                    valueTexts.getOrDefault(node.id(), ""),
                    cumulativeTexts.getOrDefault(node.id(), ""),
                    Boolean.TRUE.equals(hasValues.get(node.id()))));
        }

        Set<String> energizedEdges = new HashSet<>();
        for (BlueprintEdge edge : graph.edges()) {
            if (edge.kind() == WireKind.EXEC) {
                if (running && Boolean.TRUE.equals(outEnergized.get(edge.fromNodeId()))) {
                    energizedEdges.add(edge.id());
                }
            } else {
                BlueprintNode srcNode = graph.nodesById().get(edge.fromNodeId());
                if (running && (srcNode != null)) {
                    LadderIo io = lookupIo(ioMap, srcNode.ladderIdx(), edge.address());
                    if ((io != null) && io.isLd()) {
                        energizedEdges.add(edge.id());
                    }
                }
            }
        }

        return new LiveSnapshot(Collections.unmodifiableMap(nodeStates), Collections.unmodifiableSet(energizedEdges));
    }

    private static void propagateExecWave(
            Deque<String> queue,
            Map<String, List<BlueprintEdge>> outgoingExec,
            Map<String, BlueprintNode> nodesById,
            Map<String, Boolean> inEnergized,
            Map<String, Boolean> outEnergized,
            Map<String, Boolean> contactConducts) {
        while (!queue.isEmpty()) {
            String srcId = queue.poll();
            if (!Boolean.TRUE.equals(outEnergized.get(srcId))) {
                continue;
            }
            for (BlueprintEdge edge : outgoingExec.getOrDefault(srcId, List.of())) {
                BlueprintNode dst = nodesById.get(edge.toNodeId());
                if (dst == null) {
                    continue;
                }
                boolean wasIn = Boolean.TRUE.equals(inEnergized.get(dst.id()));
                if (!wasIn) {
                    inEnergized.put(dst.id(), Boolean.TRUE);
                    boolean nextOut = ((dst.block() != null) && dst.block().isContact())
                            ? Boolean.TRUE.equals(contactConducts.get(dst.id()))
                            : Boolean.TRUE;
                    outEnergized.put(dst.id(), nextOut);
                    if (nextOut) {
                        queue.add(dst.id());
                    }
                }
            }
        }
    }

    private static boolean evaluateContactConduction(
            BlueprintNode node,
            LadderIo primaryIo,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap) {
        LadderBlock block = node.block();
        if (block == null) {
            return false;
        }
        if (block == LadderBlock.ALWAYS_ON) {
            return true;
        }
        if ((block == LadderBlock.ALWAYS_OFF) || (block == LadderBlock.LOGIC_INVERT)
                || (block == LadderBlock.PULSE_RISING) || (block == LadderBlock.PULSE_FALLING)
                || (block == LadderBlock.FIRST_SCAN) || (block == LadderBlock.CLOCK_100MS)
                || (block == LadderBlock.CLOCK_1S)) {
            return false;
        }
        if (primaryIo == null) {
            return false;
        }
        if (block.isLoad()) {
            return switch (block) {
                case LOAD -> primaryIo.isLd();
                case LOAD_NOT -> !primaryIo.isLd();
                case LOAD_RISING -> primaryIo.isLdRising();
                case LOAD_RISING_NOT -> !primaryIo.isLdRising();
                case LOAD_FALLING -> primaryIo.isLdFalling();
                case LOAD_FALLING_NOT -> !primaryIo.isLdFalling();
                default -> false;
            };
        }
        if (block.isComparison()) {
            double rhs = resolveOperandValue(node, 0, ioMap);
            if (!Double.isFinite(rhs)) {
                return false;
            }
            double lhs = primaryIo.getValue();
            if (!Double.isFinite(lhs)) {
                return false;
            }
            if ((block == LadderBlock.COMPARISON_IN_RANGE) || (block == LadderBlock.COMPARISON_OUT_RANGE)) {
                double max = resolveOperandValue(node, 1, ioMap);
                if (!Double.isFinite(max)) {
                    return false;
                }
                double lo = Math.min(rhs, max);
                double hi = Math.max(rhs, max);
                boolean inRange = (lhs >= lo) && (lhs <= hi);
                return (block == LadderBlock.COMPARISON_IN_RANGE) ? inRange : !inRange;
            }
            if ((block == LadderBlock.COMPARISON_BIT_TEST) || (block == LadderBlock.COMPARISON_BIT_TEST_NOT)) {
                long bitIdx = (long) rhs;
                boolean bitSet = (bitIdx >= 0L) && (bitIdx < 64L)
                        && ((((long) lhs) & (1L << bitIdx)) != 0L);
                return (block == LadderBlock.COMPARISON_BIT_TEST) ? bitSet : !bitSet;
            }
            return switch (block) {
                case COMPARISON_EQUAL -> lhs == rhs;
                case COMPARISON_NOT_EQUAL -> lhs != rhs;
                case COMPARISON_LESS -> lhs < rhs;
                case COMPARISON_LESS_EQUAL -> lhs <= rhs;
                case COMPARISON_GREATER -> lhs > rhs;
                case COMPARISON_GREATER_EQUAL -> lhs >= rhs;
                case COMPARISON_AND_BITS -> (((long) lhs) & ((long) rhs)) != 0L;
                case COMPARISON_OR_BITS -> (((long) lhs) | ((long) rhs)) != 0L;
                case COMPARISON_XOR_BITS -> (((long) lhs) ^ ((long) rhs)) != 0L;
                default -> false;
            };
        }
        return false;
    }

    private static double resolveOperandValue(
            BlueprintNode node,
            int slot,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap) {
        for (BlueprintPin pin : node.inputPins()) {
            if (pin.operandSlot() == slot) {
                if (pin.numericLiteral()) {
                    LadderNumber.Value parsed = LadderNumber.parse(pin.address());
                    return (parsed != null) ? parsed.getValue() : Double.NaN;
                }
                LadderIo rhsIo = lookupIo(ioMap, node.ladderIdx(), pin.address());
                return (rhsIo != null) ? rhsIo.getValue() : Double.NaN;
            }
        }
        return Double.NaN;
    }

    private static String formatCumulativeText(
            BlueprintNode node,
            LadderIo primaryIo,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap) {
        double rawCv = primaryIo.getCumulativeValue();
        if (!Double.isFinite(rawCv)) {
            return "";
        }
        double clamped = Math.max(0.0, rawCv);
        LadderBlock block = node.block();
        if (block == LadderBlock.COUNTER_DOWN) {
            return LadderNumber.formatDisplay(clamped, LadderNumber.RADIX_DECIMAL);
        }
        boolean isTimer = (block == LadderBlock.TIMER) || (block == LadderBlock.TIMER_NOT)
                || (block == LadderBlock.TIMER_OFF) || (block == LadderBlock.TIMER_RETENTIVE)
                || (block == LadderBlock.TIMER_PULSE) || (block == LadderBlock.TIMER_BLINK);
        int presetSlot = (block == LadderBlock.COUNTER_UP_DOWN) ? 1 : 0;
        double preset = resolveOperandValue(node, presetSlot, ioMap);
        if (block == LadderBlock.TIMER_BLINK) {
            double offMs = resolveOperandValue(node, 1, ioMap);
            if (Double.isFinite(preset) && Double.isFinite(offMs) && !primaryIo.isLd() && (clamped > 0.0)) {
                preset = Math.max(0.0, preset) + Math.max(0.0, offMs);
            }
        }
        if (Double.isFinite(preset)) {
            double maxPreset = Math.max(0.0, preset);
            double remaining;
            if (clamped >= maxPreset) {
                remaining = 0.0;
            } else if (clamped <= 0.0) {
                remaining = maxPreset;
            } else {
                double rawRem = maxPreset - clamped;
                if (isTimer) {
                    remaining = (maxPreset >= 10.0)
                            ? Math.ceil(rawRem)
                            : (Math.ceil(rawRem * 10.0) / 10.0);
                    remaining = Math.min(maxPreset, remaining);
                } else {
                    remaining = rawRem;
                }
            }
            return LadderNumber.formatDisplay(remaining, LadderNumber.RADIX_DECIMAL);
        }
        double displayCv = (isTimer && (clamped >= 10.0)) ? Math.floor(clamped) : clamped;
        return LadderNumber.formatDisplay(displayCv, LadderNumber.RADIX_DECIMAL);
    }

    static LadderIo lookupIo(
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            int ladderIdx,
            String address) {
        if ((ioMap == null) || (address == null) || address.isEmpty() || LadderNumber.isNumber(address)) {
            return null;
        }
        int idx = isLocalAddress(address) ? ladderIdx : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
        if ((idx < 0) || (idx >= ioMap.size())) {
            return null;
        }
        ConcurrentHashMap<String, LadderIo> map = ioMap.get(idx);
        return (map != null) ? map.get(address) : null;
    }

    /**
     * Collect upstream and downstream connected nodes/edges (both EXEC and DATA) from a selected node.
     */
    static TraceResult collectTraceChain(BlueprintGraph graph, String selectedNodeId) {
        if ((graph == null) || (selectedNodeId == null) || !graph.nodesById().containsKey(selectedNodeId)) {
            return new TraceResult(Set.of(), Set.of());
        }
        Map<String, List<BlueprintEdge>> outAdj = new HashMap<>();
        Map<String, List<BlueprintEdge>> inAdj = new HashMap<>();
        for (BlueprintEdge e : graph.edges()) {
            outAdj.computeIfAbsent(e.fromNodeId(), k -> new ArrayList<>()).add(e);
            inAdj.computeIfAbsent(e.toNodeId(), k -> new ArrayList<>()).add(e);
        }

        Set<String> nodeIds = new LinkedHashSet<>();
        Set<String> edgeIds = new LinkedHashSet<>();
        nodeIds.add(selectedNodeId);

        // Upstream BFS
        Set<String> visitedUp = new HashSet<>();
        Deque<String> upQueue = new ArrayDeque<>();
        visitedUp.add(selectedNodeId);
        upQueue.add(selectedNodeId);
        while (!upQueue.isEmpty()) {
            String cur = upQueue.poll();
            for (BlueprintEdge e : inAdj.getOrDefault(cur, List.of())) {
                edgeIds.add(e.id());
                nodeIds.add(e.fromNodeId());
                if (visitedUp.add(e.fromNodeId())) {
                    upQueue.add(e.fromNodeId());
                }
            }
        }

        // Downstream BFS
        Set<String> visitedDown = new HashSet<>();
        Deque<String> downQueue = new ArrayDeque<>();
        visitedDown.add(selectedNodeId);
        downQueue.add(selectedNodeId);
        while (!downQueue.isEmpty()) {
            String cur = downQueue.poll();
            for (BlueprintEdge e : outAdj.getOrDefault(cur, List.of())) {
                edgeIds.add(e.id());
                nodeIds.add(e.toNodeId());
                if (visitedDown.add(e.toNodeId())) {
                    downQueue.add(e.toNodeId());
                }
            }
        }

        return new TraceResult(Collections.unmodifiableSet(nodeIds), Collections.unmodifiableSet(edgeIds));
    }

    static NodeKind classifyBlock(LadderBlock block) {
        if (block == null) {
            return NodeKind.COMMENT;
        }
        if (block == LadderBlock.BLOCK_COMMENT) {
            return NodeKind.COMMENT;
        }
        if (block == LadderBlock.SCRIPT) {
            return NodeKind.SCRIPT;
        }
        LadderCommandCatalog.CommandSpec spec = LadderCommandCatalog.findByBlock(block);
        if (spec == null) {
            return NodeKind.OUTPUT;
        }
        return switch (spec.category()) {
            case CONTACT -> NodeKind.CONTACT;
            case COMPARISON -> NodeKind.COMPARISON;
            case OUTPUT -> NodeKind.OUTPUT;
            case TIMER_COUNTER -> NodeKind.TIMER_COUNTER;
            case DATA, BLOCK, ARITHMETIC, MATH, PROCESS -> NodeKind.ARITHMETIC;
            case BITWISE -> NodeKind.BITWISE;
            case CONTROL -> NodeKind.CONTROL;
            case OTHER -> (block == LadderBlock.BLOCK_COMMENT) ? NodeKind.COMMENT : NodeKind.SCRIPT;
        };
    }

    static String scopeKey(int ladderIdx, String address) {
        if ((address == null) || address.isEmpty() || LadderNumber.isNumber(address)) {
            return null;
        }
        int scopeIdx = isLocalAddress(address) ? ladderIdx : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
        return scopeIdx + ":" + address;
    }

    static boolean isLocalAddress(String address) {
        return (address != null) && address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX);
    }

    private static String resolveBlockComment(
            LadderGrid grid,
            int ladderIdx,
            String address,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        if ((commentMap != null) && !address.isEmpty()
                && (grid.getBlock() != null) && grid.getBlock().usesIoAddress()) {
            int idx = isLocalAddress(address) ? ladderIdx : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
            if ((idx >= 0) && (idx < commentMap.size())) {
                ConcurrentHashMap<String, String> map = commentMap.get(idx);
                if (map != null) {
                    String mapped = map.get(address);
                    if ((mapped != null) && !mapped.isEmpty()) {
                        return mapped;
                    }
                }
            }
        }
        return nonNull(grid.getComment());
    }

    private static String extractScriptSnippet(LadderGrid grid) {
        if ((grid.getBlock() != LadderBlock.SCRIPT) || (grid.getBlockScript() == null)) {
            return null;
        }
        String raw = grid.getBlockScript().trim();
        if (raw.isEmpty()) {
            return "";
        }
        int nl = raw.indexOf('\n');
        String firstLine = (nl >= 0) ? raw.substring(0, nl).trim() : raw;
        return (firstLine.length() > 42) ? (firstLine.substring(0, 39) + "...") : firstLine;
    }

    private static String formatTitle(LadderBlock block) {
        String label = LadderPane.formatBlockLabel(block);
        return label.isEmpty() ? Objects.toString(block, "") : label;
    }

    private static String nonNull(String s) {
        return (s != null) ? s : "";
    }

    private static int findRoot(int[] parent, int x) {
        while (parent[x] != x) {
            parent[x] = parent[parent[x]];
            x = parent[x];
        }
        return x;
    }

    private static void union(int[] parent, int a, int b) {
        int ra = findRoot(parent, a);
        int rb = findRoot(parent, b);
        if (ra != rb) {
            if (ra < rb) {
                parent[rb] = ra;
            } else {
                parent[ra] = rb;
            }
        }
    }
}
