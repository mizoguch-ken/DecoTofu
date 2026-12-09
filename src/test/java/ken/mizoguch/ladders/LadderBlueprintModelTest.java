package ken.mizoguch.ladders;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless unit tests for {@link LadderBlueprintModel}.
 */
class LadderBlueprintModelTest {

    private static Ladder createGridLadder(int idx, String name, int cols, int rows) {
        Ladder ladder = new Ladder(idx, name, cols, rows);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                LadderGrid grid = new LadderGrid(c, r);
                if ((c == 0) || (r == 0)) {
                    grid.setBlock(LadderBlock.CONTENTS);
                } else {
                    grid.setBlock(LadderBlock.EMPTY);
                }
                ladder.addLadderGrid(grid);
            }
        }
        ladder.connectGrids();
        return ladder;
    }

    private static void setBlock(Ladder ladder, int col, int row, LadderBlock block, String address) {
        LadderGrid g = ladder.findGrid(col, row);
        assertNotNull(g, "Grid must exist at (" + col + "," + row + ")");
        g.setBlock(block);
        if (address != null) {
            g.setAddress(address);
        }
    }

    private static void fillConnectLine(Ladder ladder, int fromCol, int toColExclusive, int row) {
        for (int c = fromCol; c < toColExclusive; c++) {
            ladder.findGrid(c, row).setBlock(LadderBlock.CONNECT_LINE);
        }
    }

    @Test
    void emptyLadderProducesEmptyGraph() {
        Ladder ladder = createGridLadder(1, "Main", 6, 4);
        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);

        assertEquals(LadderBlueprintModel.ScopeMode.ACTIVE_TAB, graph.scopeMode());
        assertEquals(0, graph.activeTabIndex());
        assertTrue(graph.tabFrames().isEmpty());
        assertTrue(graph.nodes().isEmpty());
        assertTrue(graph.edges().isEmpty());
    }

    @Test
    void seriesAndChainBuildsRailAndIncreasingDepths() {
        Ladder ladder = createGridLadder(1, "Main", 6, 4);
        setBlock(ladder, 1, 1, LadderBlock.LOAD, "X0");
        setBlock(ladder, 2, 1, LadderBlock.LOAD, "X1");
        fillConnectLine(ladder, 3, 5, 1);
        setBlock(ladder, 5, 1, LadderBlock.OUT, "Y0");

        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);

        assertEquals(4, graph.nodes().size()); // 1 POWER_RAIL + 3 logic nodes
        LadderBlueprintModel.BlueprintNode n0 = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, 1));
        LadderBlueprintModel.BlueprintNode n1 = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 1));
        LadderBlueprintModel.BlueprintNode nOut = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 5, 1));
        assertNotNull(n0);
        assertNotNull(n1);
        assertNotNull(nOut);

        assertEquals(1, n0.depth());
        assertEquals(2, n1.depth());
        assertEquals(3, nOut.depth());
        assertFalse(n0.disconnected());
        assertFalse(n1.disconnected());
        assertFalse(nOut.disconnected());
        assertFalse(n0.cycleError());
        assertFalse(nOut.cycleError());

        List<LadderBlueprintModel.BlueprintEdge> execEdges = graph.edges().stream()
                .filter(e -> e.kind() == LadderBlueprintModel.WireKind.EXEC)
                .toList();
        assertEquals(3, execEdges.size());
        String railId = LadderBlueprintModel.railNodeId(0, n0.rungGroup());
        assertTrue(execEdges.stream().anyMatch(e -> e.fromNodeId().equals(railId) && e.toNodeId().equals(n0.id())));
        assertTrue(execEdges.stream().anyMatch(e -> e.fromNodeId().equals(n0.id()) && e.toNodeId().equals(n1.id())));
        assertTrue(execEdges.stream().anyMatch(e -> e.fromNodeId().equals(n1.id()) && e.toNodeId().equals(nOut.id())));
    }

    @Test
    void parallelOrBranchMergesIntoOutputAndStacksLanes() {
        Ladder ladder = createGridLadder(1, "Main", 6, 4);
        setBlock(ladder, 1, 1, LadderBlock.LOAD, "X0");
        setBlock(ladder, 1, 2, LadderBlock.LOAD, "X1");
        ladder.findGrid(2, 1).setVerticalOr(true);
        ladder.findGrid(2, 2).setVertical(true);
        fillConnectLine(ladder, 2, 5, 1);
        setBlock(ladder, 5, 1, LadderBlock.OUT, "Y0");

        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);

        LadderBlueprintModel.BlueprintNode nTop = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, 1));
        LadderBlueprintModel.BlueprintNode nBot = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, 2));
        LadderBlueprintModel.BlueprintNode nOut = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 5, 1));
        assertNotNull(nTop);
        assertNotNull(nBot);
        assertNotNull(nOut);

        assertEquals(nTop.rungGroup(), nBot.rungGroup());
        assertEquals(nTop.rungGroup(), nOut.rungGroup());
        assertTrue(nBot.y() > nTop.y(), "Parallel branches at same depth must stack vertically");

        String railId = LadderBlueprintModel.railNodeId(0, nTop.rungGroup());
        List<LadderBlueprintModel.BlueprintEdge> execEdges = graph.edges().stream()
                .filter(e -> e.kind() == LadderBlueprintModel.WireKind.EXEC)
                .toList();
        assertTrue(execEdges.stream().anyMatch(e -> e.fromNodeId().equals(railId) && e.toNodeId().equals(nTop.id())));
        assertTrue(execEdges.stream().anyMatch(e -> e.fromNodeId().equals(railId) && e.toNodeId().equals(nBot.id())));
        assertTrue(execEdges.stream().anyMatch(e -> e.fromNodeId().equals(nTop.id()) && e.toNodeId().equals(nOut.id())));
        assertTrue(execEdges.stream().anyMatch(e -> e.fromNodeId().equals(nBot.id()) && e.toNodeId().equals(nOut.id())));
    }

    @Test
    void multiRungAndStandaloneCommentLayout() {
        Ladder ladder = createGridLadder(1, "Main", 6, 5);
        setBlock(ladder, 1, 1, LadderBlock.LOAD, "X0");
        fillConnectLine(ladder, 2, 5, 1);
        setBlock(ladder, 5, 1, LadderBlock.OUT, "Y0");

        setBlock(ladder, 1, 2, LadderBlock.BLOCK_COMMENT, null);
        ladder.findGrid(1, 2).setComment("Safety interlock");

        setBlock(ladder, 1, 3, LadderBlock.LOAD, "X1");
        fillConnectLine(ladder, 2, 5, 3);
        setBlock(ladder, 5, 3, LadderBlock.OUT, "Y1");

        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);

        long railCount = graph.nodes().stream()
                .filter(n -> n.kind() == LadderBlueprintModel.NodeKind.POWER_RAIL)
                .count();
        long commentCount = graph.nodes().stream()
                .filter(n -> n.kind() == LadderBlueprintModel.NodeKind.COMMENT)
                .count();
        assertEquals(2, railCount);
        assertEquals(1, commentCount);

        LadderBlueprintModel.BlueprintNode n0 = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, 1));
        LadderBlueprintModel.BlueprintNode n1 = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, 3));
        assertNotEquals(n0.rungGroup(), n1.rungGroup());
    }

    @Test
    void detectsDisconnectedBlockAndExecCycle() {
        Ladder ladder = createGridLadder(1, "Main", 6, 5);
        // Rung 1: isolated disconnected contact on row 1 col 3
        setBlock(ladder, 3, 1, LadderBlock.LOAD, "X9");

        // Rung 2 (rows 2..4): 2-node feedback cycle disconnected from RAIL
        // A=(2,2) -> outNet=(3,2) -> down to B=(3,3) -> outNet=(4,3) -> down/left/up to inNet=(2,2)
        setBlock(ladder, 2, 2, LadderBlock.LOAD, "X0");
        setBlock(ladder, 3, 3, LadderBlock.LOAD, "X1");
        ladder.findGrid(3, 2).setVerticalOr(true);
        ladder.findGrid(3, 3).setVertical(true);

        ladder.findGrid(4, 3).setVerticalOr(true);
        ladder.findGrid(4, 4).setVertical(true);
        ladder.findGrid(2, 4).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(3, 4).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(2, 2).setVerticalOr(true);
        ladder.findGrid(2, 3).setVertical(true);
        ladder.findGrid(2, 3).setVerticalOr(true);
        ladder.findGrid(2, 4).setVertical(true);

        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);

        LadderBlueprintModel.BlueprintNode disc = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 3, 1));
        LadderBlueprintModel.BlueprintNode cycA = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 2));
        LadderBlueprintModel.BlueprintNode cycB = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 3, 3));
        assertNotNull(disc);
        assertNotNull(cycA);
        assertNotNull(cycB);

        assertTrue(disc.disconnected());
        assertFalse(disc.cycleError());
        assertTrue(cycA.disconnected());
        assertTrue(cycB.disconnected());
        assertTrue(cycA.cycleError());
        assertTrue(cycB.cycleError());
        assertTrue(graph.edges().stream().anyMatch(LadderBlueprintModel.BlueprintEdge::cycleError));
    }

    @Test
    void scopedDataDependenciesGlobalVsLocalAndCrossTab() {
        String localAddr = LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX + "L0";

        Ladder tab1 = createGridLadder(1, "Main", 6, 5);
        setBlock(tab1, 1, 1, LadderBlock.LOAD, "X0");
        fillConnectLine(tab1, 2, 5, 1);
        setBlock(tab1, 5, 1, LadderBlock.OUT, "M0");

        setBlock(tab1, 1, 2, LadderBlock.LOAD, "X1");
        fillConnectLine(tab1, 2, 5, 2);
        setBlock(tab1, 5, 2, LadderBlock.OUT, localAddr);

        setBlock(tab1, 1, 3, LadderBlock.LOAD, localAddr);
        fillConnectLine(tab1, 2, 5, 3);
        setBlock(tab1, 5, 3, LadderBlock.OUT, "Y0");

        Ladder tab2 = createGridLadder(2, "Sub", 6, 4);
        setBlock(tab2, 1, 1, LadderBlock.LOAD, "M0");
        fillConnectLine(tab2, 2, 5, 1);
        setBlock(tab2, 5, 1, LadderBlock.OUT, "Y1");

        setBlock(tab2, 1, 2, LadderBlock.LOAD, localAddr);
        fillConnectLine(tab2, 2, 5, 2);
        setBlock(tab2, 5, 2, LadderBlock.OUT, "Y2");

        // ACTIVE_TAB = 0 (Main): OUT M0 gets cross-tab badge to Sub; local address stays intra-tab
        LadderBlueprintModel.BlueprintGraph mainGraph = LadderBlueprintModel.buildGraph(
                List.of(tab1, tab2), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);
        LadderBlueprintModel.BlueprintNode mainOutM0 = mainGraph.nodesById()
                .get(LadderBlueprintModel.cellNodeId(0, 5, 1));
        LadderBlueprintModel.BlueprintNode mainOutLocal = mainGraph.nodesById()
                .get(LadderBlueprintModel.cellNodeId(0, 5, 2));
        LadderBlueprintModel.BlueprintNode mainLdLocal = mainGraph.nodesById()
                .get(LadderBlueprintModel.cellNodeId(0, 1, 3));

        assertEquals(1, mainOutM0.crossTabRefs().size());
        assertFalse(mainOutM0.crossTabRefs().get(0).writer());
        assertEquals(1, mainOutM0.crossTabRefs().get(0).targetTabIndex());
        assertTrue(mainOutLocal.crossTabRefs().isEmpty());
        assertTrue(mainGraph.edges().stream().anyMatch(e ->
                (e.kind() == LadderBlueprintModel.WireKind.DATA)
                        && e.fromNodeId().equals(mainOutLocal.id())
                        && e.toNodeId().equals(mainLdLocal.id())));

        // ACTIVE_TAB = 1 (Sub): LD M0 gets cross-tab badge from Main; local LD does not
        LadderBlueprintModel.BlueprintGraph subGraph = LadderBlueprintModel.buildGraph(
                List.of(tab1, tab2), 1, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);
        LadderBlueprintModel.BlueprintNode subLdM0 = subGraph.nodesById()
                .get(LadderBlueprintModel.cellNodeId(1, 1, 1));
        LadderBlueprintModel.BlueprintNode subLdLocal = subGraph.nodesById()
                .get(LadderBlueprintModel.cellNodeId(1, 1, 2));
        assertEquals(1, subLdM0.crossTabRefs().size());
        assertTrue(subLdM0.crossTabRefs().get(0).writer());
        assertEquals(0, subLdM0.crossTabRefs().get(0).targetTabIndex());
        assertTrue(subLdLocal.crossTabRefs().isEmpty());

        // ALL_TABS: 2 frames, DATA_CROSS_TAB exists ONLY for global M0, never for .L0
        LadderBlueprintModel.BlueprintGraph allGraph = LadderBlueprintModel.buildGraph(
                List.of(tab1, tab2), 0, LadderBlueprintModel.ScopeMode.ALL_TABS, null);
        assertEquals(2, allGraph.tabFrames().size());
        List<LadderBlueprintModel.BlueprintEdge> crossEdges = allGraph.edges().stream()
                .filter(e -> e.kind() == LadderBlueprintModel.WireKind.DATA_CROSS_TAB)
                .toList();
        assertEquals(1, crossEdges.size());
        assertEquals("M0", crossEdges.get(0).address());
    }

    @Test
    void selfHoldingFeedbackAndMultiOperandPins() {
        Ladder ladder = createGridLadder(1, "Main", 6, 5);
        // Rung 1: Self-holding LD X0 OR LD M0 -> OUT M0
        setBlock(ladder, 1, 1, LadderBlock.LOAD, "X0");
        setBlock(ladder, 1, 2, LadderBlock.LOAD, "M0");
        ladder.findGrid(2, 1).setVerticalOr(true);
        ladder.findGrid(2, 2).setVertical(true);
        fillConnectLine(ladder, 2, 5, 1);
        setBlock(ladder, 5, 1, LadderBlock.OUT, "M0");

        // Rung 2: ADD D0 D1 10
        setBlock(ladder, 1, 3, LadderBlock.LOAD, "X1");
        fillConnectLine(ladder, 2, 5, 3);
        LadderGrid add = ladder.findGrid(5, 3);
        add.setBlock(LadderBlock.ADDITION);
        add.setAddress("D0");
        add.getBlockFunctions()[0].setAddress("D1");
        add.getBlockFunctions()[1].setNumber(true);
        add.getBlockFunctions()[1].setValue(10.0);
        add.getBlockFunctions()[1].setRadix(LadderNumber.RADIX_DECIMAL);

        // Rung 3: = D0 5 -> TIM T0 1000
        LadderGrid cmp = ladder.findGrid(1, 4);
        cmp.setBlock(LadderBlock.COMPARISON_EQUAL);
        cmp.setAddress("D0");
        cmp.getBlockFunctions()[0].setNumber(true);
        cmp.getBlockFunctions()[0].setValue(5.0);
        cmp.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);
        fillConnectLine(ladder, 2, 5, 4);
        LadderGrid tim = ladder.findGrid(5, 4);
        tim.setBlock(LadderBlock.TIMER);
        tim.setAddress("T0");
        tim.getBlockFunctions()[0].setNumber(true);
        tim.getBlockFunctions()[0].setValue(1000.0);
        tim.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);

        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);

        // Self-holding M0 -> DATA_FEEDBACK edge
        assertTrue(graph.edges().stream().anyMatch(e ->
                (e.kind() == LadderBlueprintModel.WireKind.DATA_FEEDBACK) && "M0".equals(e.address())));

        LadderBlueprintModel.BlueprintNode addNode = graph.nodesById()
                .get(LadderBlueprintModel.cellNodeId(0, 5, 3));
        LadderBlueprintModel.BlueprintNode cmpNode = graph.nodesById()
                .get(LadderBlueprintModel.cellNodeId(0, 1, 4));
        assertEquals(3, addNode.inputPins().size()); // EXEC + A + B
        assertEquals(1, addNode.outputPins().size()); // OUT (D0)
        assertFalse(addNode.inputPins().get(1).numericLiteral()); // D1
        assertTrue(addNode.inputPins().get(2).numericLiteral()); // 10.0

        // DATA edge from ADD D0 to = D0 5
        assertTrue(graph.edges().stream().anyMatch(e ->
                (e.kind() == LadderBlueprintModel.WireKind.DATA)
                        && e.fromNodeId().equals(addNode.id())
                        && e.toNodeId().equals(cmpNode.id())
                        && "D0".equals(e.address())));

        // Numeric literals never produce DATA edges
        assertFalse(graph.edges().stream().anyMatch(e ->
                (e.kind() != LadderBlueprintModel.WireKind.EXEC) && LadderNumber.isNumber(e.address())));
    }

    @Test
    void evaluateLiveConductionTimerCumulativeAndTraceChain() {
        Ladder ladder = createGridLadder(1, "Main", 6, 4);
        setBlock(ladder, 1, 1, LadderBlock.LOAD, "X0");
        LadderGrid cmp = ladder.findGrid(2, 1);
        cmp.setBlock(LadderBlock.COMPARISON_EQUAL);
        cmp.setAddress("D0");
        cmp.getBlockFunctions()[0].setNumber(true);
        cmp.getBlockFunctions()[0].setValue(5.0);
        cmp.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);
        fillConnectLine(ladder, 3, 5, 1);
        LadderGrid tim = ladder.findGrid(5, 1);
        tim.setBlock(LadderBlock.TIMER);
        tim.setAddress("T0");
        tim.getBlockFunctions()[0].setNumber(true);
        tim.getBlockFunctions()[0].setValue(1000.0);
        tim.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);

        // Unrelated rung 2
        setBlock(ladder, 1, 2, LadderBlock.LOAD, "X9");
        fillConnectLine(ladder, 2, 5, 2);
        setBlock(ladder, 5, 2, LadderBlock.OUT, "Y9");

        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);

        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap = new CopyOnWriteArrayList<>();
        ioMap.add(new ConcurrentHashMap<>()); // global index 0
        ioMap.add(new ConcurrentHashMap<>()); // ladder index 1

        LadderIo x0 = new LadderIo("X0");
        LadderIo d0 = new LadderIo("D0");
        LadderIo t0 = new LadderIo("T0");
        LadderIo x9 = new LadderIo("X9");
        LadderIo y9 = new LadderIo("Y9");
        ioMap.get(0).put("X0", x0);
        ioMap.get(0).put("D0", d0);
        ioMap.get(0).put("T0", t0);
        ioMap.get(0).put("X9", x9);
        ioMap.get(0).put("Y9", y9);

        String idX0 = LadderBlueprintModel.cellNodeId(0, 1, 1);
        String idCmp = LadderBlueprintModel.cellNodeId(0, 2, 1);
        String idTim = LadderBlueprintModel.cellNodeId(0, 5, 1);
        String idY9 = LadderBlueprintModel.cellNodeId(0, 5, 2);
        String railId = LadderBlueprintModel.railNodeId(0, graph.nodesById().get(idX0).rungGroup());

        // 1. Stopped -> nothing energized
        x0.setValue(1.0);
        d0.setValue(5.0);
        LadderBlueprintModel.LiveSnapshot stopped = LadderBlueprintModel.evaluateLive(graph, ioMap, false, null);
        assertFalse(stopped.nodeStates().get(railId).outEnergized());
        assertFalse(stopped.nodeStates().get(idX0).inEnergized());
        assertTrue(stopped.energizedEdgeIds().isEmpty());

        // 2. Running, X0=1, D0=0 -> X0 conducts, cmp receives power but does not conduct
        d0.setValue(0.0);
        LadderBlueprintModel.LiveSnapshot partial = LadderBlueprintModel.evaluateLive(graph, ioMap, true, null);
        assertTrue(partial.nodeStates().get(idX0).outEnergized());
        assertTrue(partial.nodeStates().get(idCmp).inEnergized());
        assertFalse(partial.nodeStates().get(idCmp).outEnergized());
        assertFalse(partial.nodeStates().get(idTim).inEnergized());

        // 3. Running, X0=1, D0=5, T0 cumulative active -> full chain energized + countdown text
        d0.setValue(5.0);
        t0.setValueTimer(1.0, 1000.0, 420_000_000L);
        LadderBlueprintModel.LiveSnapshot full = LadderBlueprintModel.evaluateLive(graph, ioMap, true, null);
        assertTrue(full.nodeStates().get(idCmp).outEnergized());
        assertTrue(full.nodeStates().get(idTim).inEnergized());
        assertEquals("580", full.nodeStates().get(idTim).cumulativeText());
        assertFalse(full.energizedEdgeIds().isEmpty());

        // 4. Trace chain from cmp covers rung 1 only and excludes rung 2
        LadderBlueprintModel.TraceResult trace = LadderBlueprintModel.collectTraceChain(graph, idCmp);
        assertTrue(trace.nodeIds().contains(railId));
        assertTrue(trace.nodeIds().contains(idX0));
        assertTrue(trace.nodeIds().contains(idCmp));
        assertTrue(trace.nodeIds().contains(idTim));
        assertFalse(trace.nodeIds().contains(idY9));
    }

    @Test
    void timerAndCounterCumulativeClampsAtPresetAndFormatsCleanly() {
        Ladder ladder = createGridLadder(1, "Main", 6, 6);

        setBlock(ladder, 1, 1, LadderBlock.LOAD, "X0");
        fillConnectLine(ladder, 2, 5, 1);
        LadderGrid tim = ladder.findGrid(5, 1);
        tim.setBlock(LadderBlock.TIMER);
        tim.setAddress("T0");
        tim.getBlockFunctions()[0].setNumber(true);
        tim.getBlockFunctions()[0].setValue(1000.0);
        tim.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);

        setBlock(ladder, 1, 2, LadderBlock.LOAD, "X1");
        fillConnectLine(ladder, 2, 5, 2);
        LadderGrid timNot = ladder.findGrid(5, 2);
        timNot.setBlock(LadderBlock.TIMER_NOT);
        timNot.setAddress("T1");
        timNot.getBlockFunctions()[0].setNumber(true);
        timNot.getBlockFunctions()[0].setValue(500.0);
        timNot.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);

        setBlock(ladder, 1, 3, LadderBlock.LOAD, "X2");
        fillConnectLine(ladder, 2, 5, 3);
        LadderGrid cnt = ladder.findGrid(5, 3);
        cnt.setBlock(LadderBlock.COUNTER);
        cnt.setAddress("C0");
        cnt.getBlockFunctions()[0].setNumber(true);
        cnt.getBlockFunctions()[0].setValue(3.0);
        cnt.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);

        setBlock(ladder, 1, 4, LadderBlock.LOAD, "X3");
        fillConnectLine(ladder, 2, 5, 4);
        LadderGrid timDyn = ladder.findGrid(5, 4);
        timDyn.setBlock(LadderBlock.TIMER);
        timDyn.setAddress("T2");
        timDyn.getBlockFunctions()[0].setAddress("D0");

        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);

        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap = new CopyOnWriteArrayList<>();
        ioMap.add(new ConcurrentHashMap<>());
        ioMap.add(new ConcurrentHashMap<>());

        LadderIo t0 = new LadderIo("T0");
        LadderIo t1 = new LadderIo("T1");
        LadderIo c0 = new LadderIo("C0");
        LadderIo t2 = new LadderIo("T2");
        LadderIo d0 = new LadderIo("D0");
        d0.setValue(200.0);
        ioMap.get(0).put("T0", t0);
        ioMap.get(0).put("T1", t1);
        ioMap.get(0).put("C0", c0);
        ioMap.get(0).put("T2", t2);
        ioMap.get(0).put("D0", d0);

        String idT0 = LadderBlueprintModel.cellNodeId(0, 5, 1);
        String idT1 = LadderBlueprintModel.cellNodeId(0, 5, 2);
        String idC0 = LadderBlueprintModel.cellNodeId(0, 5, 3);
        String idT2 = LadderBlueprintModel.cellNodeId(0, 5, 4);

        // Idle: remaining equals preset
        LadderBlueprintModel.LiveSnapshot idle = LadderBlueprintModel.evaluateLive(graph, ioMap, true, null);
        assertEquals("1000", idle.nodeStates().get(idT0).cumulativeText());
        assertEquals("3", idle.nodeStates().get(idC0).cumulativeText());

        // Mid-count countdown: 1000 - 420.75 = 579.25 -> ceils cleanly to 580; 3 - 1 = 2
        t0.setValueTimer(1.0, 1000.0, 420_750_000L);
        c0.setValueCounter(1.0, 3.0);
        LadderBlueprintModel.LiveSnapshot mid = LadderBlueprintModel.evaluateLive(graph, ioMap, true, null);
        assertEquals("580", mid.nodeStates().get(idT0).cumulativeText());
        assertEquals("2", mid.nodeStates().get(idC0).cumulativeText());

        // Nearly expired: does not prematurely round down to 0 before timeout
        t0.setValueTimer(1.0, 1000.0, 579_000_000L);
        LadderBlueprintModel.LiveSnapshot nearlyDone = LadderBlueprintModel.evaluateLive(graph, ioMap, true, null);
        assertEquals("1", nearlyDone.nodeStates().get(idT0).cumulativeText());

        // Past preset stays at 0 for TIM, /TIM, CNT, and register-preset TIM
        t0.setValueTimer(1.0, 1000.0, 2_000_000_000L);
        t1.setValueTimerNot(1.0, 500.0, 900_000_000L);
        c0.setValueCounter(1.0, 3.0);
        c0.setValueCounter(1.0, 3.0);
        c0.setValueCounter(1.0, 3.0);
        t2.setValueTimer(1.0, 200.0, 900_000_000L);

        LadderBlueprintModel.LiveSnapshot expired = LadderBlueprintModel.evaluateLive(graph, ioMap, true, null);
        assertEquals("0", expired.nodeStates().get(idT0).cumulativeText());
        assertEquals("0", expired.nodeStates().get(idT1).cumulativeText());
        assertEquals("0", expired.nodeStates().get(idC0).cumulativeText());
        assertEquals("0", expired.nodeStates().get(idT2).cumulativeText());

        // Double-click / setValue(0.0) reset on CNT restores full remaining count in Blueprint
        c0.setValue(0.0);
        LadderBlueprintModel.LiveSnapshot afterReset = LadderBlueprintModel.evaluateLive(graph, ioMap, true, null);
        assertEquals("0", afterReset.nodeStates().get(idC0).formattedValue());
        assertEquals("3", afterReset.nodeStates().get(idC0).cumulativeText());
    }

    @Test
    void newPlcInstructionsHaveExpectedPinsKindsAndTimerCountdown() {
        Ladder ladder = createGridLadder(1, "NewCmds", 6, 8);

        setBlock(ladder, 1, 1, LadderBlock.LOAD, "X0");
        fillConnectLine(ladder, 2, 5, 1);
        setBlock(ladder, 5, 1, LadderBlock.ALTERNATE, "Y0");

        setBlock(ladder, 1, 2, LadderBlock.LOAD, "X1");
        fillConnectLine(ladder, 2, 5, 2);
        setBlock(ladder, 5, 2, LadderBlock.INCREMENT, "D0");

        setBlock(ladder, 1, 3, LadderBlock.LOAD, "X2");
        fillConnectLine(ladder, 2, 5, 3);
        LadderGrid mod = ladder.findGrid(5, 3);
        mod.setBlock(LadderBlock.MODULO);
        mod.setAddress("D1");
        mod.getBlockFunctions()[0].setAddress("D0");
        mod.getBlockFunctions()[1].setNumber(true);
        mod.getBlockFunctions()[1].setValue(5.0);

        setBlock(ladder, 1, 4, LadderBlock.LOAD, "X3");
        fillConnectLine(ladder, 2, 5, 4);
        LadderGrid abs = ladder.findGrid(5, 4);
        abs.setBlock(LadderBlock.ABSOLUTE);
        abs.setAddress("D2");
        abs.getBlockFunctions()[0].setAddress("D1");

        setBlock(ladder, 1, 5, LadderBlock.LOAD, "X4");
        fillConnectLine(ladder, 2, 5, 5);
        LadderGrid tof = ladder.findGrid(5, 5);
        tof.setBlock(LadderBlock.TIMER_OFF);
        tof.setAddress("T0");
        tof.getBlockFunctions()[0].setNumber(true);
        tof.getBlockFunctions()[0].setValue(500.0);

        setBlock(ladder, 1, 6, LadderBlock.LOAD, "X5");
        fillConnectLine(ladder, 2, 5, 6);
        LadderGrid rto = ladder.findGrid(5, 6);
        rto.setBlock(LadderBlock.TIMER_RETENTIVE);
        rto.setAddress("T1");
        rto.getBlockFunctions()[0].setNumber(true);
        rto.getBlockFunctions()[0].setValue(800.0);

        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);

        assertEquals(LadderBlueprintModel.NodeKind.OUTPUT,
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 5, 1)).kind());
        assertEquals(LadderBlueprintModel.NodeKind.ARITHMETIC,
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 5, 2)).kind());
        assertEquals(3, graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 5, 3)).inputPins().size());
        assertEquals(2, graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 5, 4)).inputPins().size());
        assertEquals(LadderBlueprintModel.NodeKind.TIMER_COUNTER,
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 5, 5)).kind());
        assertEquals(LadderBlueprintModel.NodeKind.TIMER_COUNTER,
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 5, 6)).kind());

        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap = new CopyOnWriteArrayList<>();
        ioMap.add(new ConcurrentHashMap<>());
        ioMap.add(new ConcurrentHashMap<>());
        LadderIo t0 = new LadderIo("T0");
        LadderIo t1 = new LadderIo("T1");
        ioMap.get(0).put("T0", t0);
        ioMap.get(0).put("T1", t1);

        t0.setValueTimerOff(1.0, 500.0, 10_000_000L);
        t0.setValueTimerOff(0.0, 500.0, 120_000_000L);
        t1.setValueTimerRetentive(1.0, 800.0, 300_000_000L);

        LadderBlueprintModel.LiveSnapshot live = LadderBlueprintModel.evaluateLive(graph, ioMap, true, null);
        assertEquals("380", live.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 5, 5)).cumulativeText());
        assertEquals("500", live.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 5, 6)).cumulativeText());
    }

    @Test
    void threeOperandPinsControlNodesAddresslessLiveLogicAndNewTimerCountdownsWork() {
        Ladder ladder = createGridLadder(1, "ExpandedBP", 6, 17);

        // Row 1: SELECT (3-op)
        setBlock(ladder, 1, 1, LadderBlock.ALWAYS_ON, null);
        LadderGrid sel = ladder.findGrid(2, 1);
        sel.setBlock(LadderBlock.SELECT);
        sel.setAddress("D_SEL");
        sel.getBlockFunctions()[0].setAddress("X_G");
        sel.getBlockFunctions()[1].setNumber(true);
        sel.getBlockFunctions()[1].setValue(10.0);
        sel.getBlockFunctions()[2].setNumber(true);
        sel.getBlockFunctions()[2].setValue(20.0);

        // Row 2: LIMIT (3-op)
        setBlock(ladder, 1, 2, LadderBlock.ALWAYS_ON, null);
        LadderGrid lim = ladder.findGrid(2, 2);
        lim.setBlock(LadderBlock.LIMIT);
        lim.setAddress("D_LIM");
        lim.getBlockFunctions()[0].setNumber(true);
        lim.getBlockFunctions()[0].setValue(0.0);
        lim.getBlockFunctions()[1].setAddress("D_IN");
        lim.getBlockFunctions()[2].setNumber(true);
        lim.getBlockFunctions()[2].setValue(100.0);

        // Row 3: SCALE (3-op)
        setBlock(ladder, 1, 3, LadderBlock.ALWAYS_ON, null);
        LadderGrid scl = ladder.findGrid(2, 3);
        scl.setBlock(LadderBlock.SCALE);
        scl.setAddress("D_SCL");
        scl.getBlockFunctions()[0].setAddress("D_IN");
        scl.getBlockFunctions()[1].setNumber(true);
        scl.getBlockFunctions()[1].setValue(100.0);
        scl.getBlockFunctions()[2].setNumber(true);
        scl.getBlockFunctions()[2].setValue(10.0);

        // Row 4..9: Control nodes MC, MCR, JMP, LBL, END, NOP
        setBlock(ladder, 1, 4, LadderBlock.MASTER_CONTROL, "MC0");
        setBlock(ladder, 1, 5, LadderBlock.MASTER_CONTROL_RESET, "MC0");
        setBlock(ladder, 1, 6, LadderBlock.JUMP, "L0");
        setBlock(ladder, 1, 7, LadderBlock.LABEL, "L0");
        setBlock(ladder, 1, 8, LadderBlock.END, null);
        setBlock(ladder, 1, 9, LadderBlock.NOP, null);

        // Row 10: ALWAYS_ON -> OUT Y_ON
        setBlock(ladder, 1, 10, LadderBlock.ALWAYS_ON, null);
        setBlock(ladder, 2, 10, LadderBlock.OUT, "Y_ON");

        // Row 11: ALWAYS_OFF -> OUT Y_OFF
        setBlock(ladder, 1, 11, LadderBlock.ALWAYS_OFF, null);
        setBlock(ladder, 2, 11, LadderBlock.OUT, "Y_OFF");

        // Row 12: LD X0 -> LOGIC_INVERT -> OUT Y_INV
        setBlock(ladder, 1, 12, LadderBlock.LOAD, "X0");
        setBlock(ladder, 2, 12, LadderBlock.LOGIC_INVERT, null);
        setBlock(ladder, 3, 12, LadderBlock.OUT, "Y_INV");

        // Row 13..16: RNG (swapped max/min), /RNG, BIT, /BIT -> OUT
        LadderGrid rng = ladder.findGrid(1, 13);
        rng.setBlock(LadderBlock.COMPARISON_IN_RANGE);
        rng.setAddress("D_CMP");
        rng.getBlockFunctions()[0].setNumber(true);
        rng.getBlockFunctions()[0].setValue(20.0);
        rng.getBlockFunctions()[1].setNumber(true);
        rng.getBlockFunctions()[1].setValue(10.0);
        setBlock(ladder, 2, 13, LadderBlock.OUT, "Y_RNG");

        LadderGrid orng = ladder.findGrid(1, 14);
        orng.setBlock(LadderBlock.COMPARISON_OUT_RANGE);
        orng.setAddress("D_CMP");
        orng.getBlockFunctions()[0].setNumber(true);
        orng.getBlockFunctions()[0].setValue(10.0);
        orng.getBlockFunctions()[1].setNumber(true);
        orng.getBlockFunctions()[1].setValue(20.0);
        setBlock(ladder, 2, 14, LadderBlock.OUT, "Y_ORNG");

        LadderGrid bit = ladder.findGrid(1, 15);
        bit.setBlock(LadderBlock.COMPARISON_BIT_TEST);
        bit.setAddress("D_CMP");
        bit.getBlockFunctions()[0].setNumber(true);
        bit.getBlockFunctions()[0].setValue(2.0);
        setBlock(ladder, 2, 15, LadderBlock.OUT, "Y_BIT");

        LadderGrid nbit = ladder.findGrid(1, 16);
        nbit.setBlock(LadderBlock.COMPARISON_BIT_TEST_NOT);
        nbit.setAddress("D_CMP");
        nbit.getBlockFunctions()[0].setNumber(true);
        nbit.getBlockFunctions()[0].setValue(2.0);
        setBlock(ladder, 2, 16, LadderBlock.OUT, "Y_NBIT");

        // Second ladder tab for new timers/counters remaining-only display checks
        Ladder tcLadder = createGridLadder(2, "NewTC", 5, 6);
        setBlock(tcLadder, 1, 1, LadderBlock.ALWAYS_ON, null);
        LadderGrid tp = tcLadder.findGrid(2, 1);
        tp.setBlock(LadderBlock.TIMER_PULSE);
        tp.setAddress("T_TP");
        tp.getBlockFunctions()[0].setNumber(true);
        tp.getBlockFunctions()[0].setValue(500.0);

        setBlock(tcLadder, 1, 2, LadderBlock.ALWAYS_ON, null);
        LadderGrid blk = tcLadder.findGrid(2, 2);
        blk.setBlock(LadderBlock.TIMER_BLINK);
        blk.setAddress("T_BLK");
        blk.getBlockFunctions()[0].setNumber(true);
        blk.getBlockFunctions()[0].setValue(500.0);
        blk.getBlockFunctions()[1].setNumber(true);
        blk.getBlockFunctions()[1].setValue(300.0);

        setBlock(tcLadder, 1, 3, LadderBlock.ALWAYS_ON, null);
        LadderGrid ctd = tcLadder.findGrid(2, 3);
        ctd.setBlock(LadderBlock.COUNTER_DOWN);
        ctd.setAddress("C_CTD");
        ctd.getBlockFunctions()[0].setAddress("X_LD");
        ctd.getBlockFunctions()[1].setNumber(true);
        ctd.getBlockFunctions()[1].setValue(5.0);

        setBlock(tcLadder, 1, 4, LadderBlock.ALWAYS_ON, null);
        LadderGrid ctud = tcLadder.findGrid(2, 4);
        ctud.setBlock(LadderBlock.COUNTER_UP_DOWN);
        ctud.setAddress("C_CTUD");
        ctud.getBlockFunctions()[0].setAddress("X_CD");
        ctud.getBlockFunctions()[1].setNumber(true);
        ctud.getBlockFunctions()[1].setValue(5.0);

        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder, tcLadder), 0, LadderBlueprintModel.ScopeMode.ALL_TABS, null);

        // 1. Verify 3-op pins
        LadderBlueprintModel.BlueprintNode nSel = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 1));
        assertEquals(List.of("EXEC", "SEL", "IN0", "IN1"),
                nSel.inputPins().stream().map(LadderBlueprintModel.BlueprintPin::label).toList());
        LadderBlueprintModel.BlueprintNode nLim = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 2));
        assertEquals(List.of("EXEC", "MIN", "IN", "MAX"),
                nLim.inputPins().stream().map(LadderBlueprintModel.BlueprintPin::label).toList());
        LadderBlueprintModel.BlueprintNode nScl = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 3));
        assertEquals(List.of("EXEC", "IN", "IN_MAX", "OUT_MAX"),
                nScl.inputPins().stream().map(LadderBlueprintModel.BlueprintPin::label).toList());

        // 2. Verify CONTROL kinds and DATA_OUT rules
        LadderBlueprintModel.BlueprintNode nMc = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, 4));
        assertEquals(LadderBlueprintModel.NodeKind.CONTROL, nMc.kind());
        assertEquals(1, nMc.outputPins().size());
        for (int row = 5; row <= 9; row++) {
            LadderBlueprintModel.BlueprintNode ctrl = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, row));
            assertEquals(LadderBlueprintModel.NodeKind.CONTROL, ctrl.kind());
            assertTrue(ctrl.outputPins().isEmpty(), "Exec-only control node should have no DATA_OUT: " + ctrl.block());
        }

        // 3. Addressless contacts only have EXEC input pin (no DATA_IN)
        assertEquals(1, graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, 10)).inputPins().size());
        assertEquals(1, graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, 11)).inputPins().size());
        assertEquals(1, graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 12)).inputPins().size());

        // 4. Live evaluation checks
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap = new CopyOnWriteArrayList<>();
        ioMap.add(new ConcurrentHashMap<>());
        ioMap.add(new ConcurrentHashMap<>());
        ioMap.add(new ConcurrentHashMap<>());
        ConcurrentHashMap<String, LadderIo> globals = ioMap.get(0);
        LadderIo x0 = new LadderIo("X0");
        LadderIo dCmp = new LadderIo("D_CMP");
        LadderIo tTp = new LadderIo("T_TP");
        LadderIo tBlk = new LadderIo("T_BLK");
        LadderIo cCtd = new LadderIo("C_CTD");
        LadderIo cCtud = new LadderIo("C_CTUD");
        globals.put("X0", x0);
        globals.put("D_CMP", dCmp);
        globals.put("T_TP", tTp);
        globals.put("T_BLK", tBlk);
        globals.put("C_CTD", cCtd);
        globals.put("C_CTUD", cCtud);

        x0.setValue(0.0);
        dCmp.setValue(14.0); // in [10,20], binary 1110 -> bit 2 = 1
        tTp.setValueTimerPulse(1.0, 500.0, 150_000_000L);
        tBlk.setValueTimerBlink(1.0, 500.0, 300.0, 10_000_000L);
        tBlk.setValueTimerBlink(1.0, 500.0, 300.0, 120_000_000L); // ON phase cv=120 -> 380 left
        cCtd.setValueCounterDown(0.0, 1.0, 5.0);
        cCtd.setValueCounterDown(1.0, 0.0, 5.0); // raw cv=4 remaining
        cCtud.setValueCounterUpDown(1.0, 0.0, 5.0);
        cCtud.setValueCounterUpDown(1.0, 0.0, 5.0); // cv=2 -> 3 remaining

        LadderBlueprintModel.LiveSnapshot snap1 = LadderBlueprintModel.evaluateLive(graph, ioMap, true, null);
        assertTrue(snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 2, 10)).inEnergized());
        assertFalse(snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 2, 11)).inEnergized());
        assertTrue(snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 2, 12)).outEnergized());
        assertTrue(snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 3, 12)).inEnergized());
        assertTrue(snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 2, 13)).inEnergized());
        assertFalse(snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 2, 14)).inEnergized());
        assertTrue(snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 2, 15)).inEnergized());
        assertFalse(snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 2, 16)).inEnergized());

        String tpText = snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(1, 2, 1)).cumulativeText();
        String blkOnText = snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(1, 2, 2)).cumulativeText();
        String ctdText = snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(1, 2, 3)).cumulativeText();
        String ctudText = snap1.nodeStates().get(LadderBlueprintModel.cellNodeId(1, 2, 4)).cumulativeText();
        assertEquals("350", tpText);
        assertEquals("380", blkOnText);
        assertEquals("4", ctdText);
        assertEquals("3", ctudText);
        assertFalse(tpText.contains("/") || blkOnText.contains("/") || ctdText.contains("/") || ctudText.contains("/"));

        // Flip X0=1 (INV stops downstream Y_INV) and advance BLINK into OFF phase (cv=600 -> 200ms left)
        x0.setValue(1.0);
        tBlk.setValueTimerBlink(1.0, 500.0, 300.0, 480_000_000L);
        LadderBlueprintModel.LiveSnapshot snap2 = LadderBlueprintModel.evaluateLive(graph, ioMap, true, null);
        assertFalse(snap2.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 2, 12)).outEnergized());
        assertFalse(snap2.nodeStates().get(LadderBlueprintModel.cellNodeId(0, 3, 12)).inEnergized());
        assertEquals("200", snap2.nodeStates().get(LadderBlueprintModel.cellNodeId(1, 2, 2)).cumulativeText());
    }

    @Test
    void wave2BlockProcessFlowAndSpecialClockContactsHaveExpectedPinsAndKinds() {
        Ladder ladder = createGridLadder(1, "Wave2BP", 5, 18);

        // Row 1..3: Addressless clock/pulse contacts FIRST, P01S, P1S
        setBlock(ladder, 1, 1, LadderBlock.FIRST_SCAN, null);
        setBlock(ladder, 2, 1, LadderBlock.OUT, "Y0");
        setBlock(ladder, 1, 2, LadderBlock.CLOCK_100MS, null);
        setBlock(ladder, 2, 2, LadderBlock.OUT, "Y1");
        setBlock(ladder, 1, 3, LadderBlock.CLOCK_1S, null);
        setBlock(ladder, 2, 3, LadderBlock.OUT, "Y2");

        // Row 4..9: Control blocks CALL, SBR, RET, FOR, NEXT, BREAK
        setBlock(ladder, 1, 4, LadderBlock.CALL, "SUB0");
        setBlock(ladder, 1, 5, LadderBlock.SUBROUTINE, "SUB0");
        setBlock(ladder, 1, 6, LadderBlock.RETURN, null);
        setBlock(ladder, 1, 7, LadderBlock.ALWAYS_ON, null);
        LadderGrid forGrid = ladder.findGrid(2, 7);
        forGrid.setBlock(LadderBlock.FOR_LOOP);
        forGrid.setAddress("D_I");
        forGrid.getBlockFunctions()[0].setNumber(true);
        forGrid.getBlockFunctions()[0].setValue(5.0);
        setBlock(ladder, 1, 8, LadderBlock.NEXT_LOOP, null);
        setBlock(ladder, 1, 9, LadderBlock.BREAK_LOOP, null);

        // Row 10..16: New 3-op instructions PID, RAMP, HYST, SER, MUX, DMUX, ZCP
        Object[][] threeOpSpecs = {
                { LadderBlock.PID_CONTROL, "R_MV", "D_PV", "D_SV", "P0" },
                { LadderBlock.RAMP, "R_RMP", "0", "100", "500" },
                { LadderBlock.HYSTERESIS, "R_HYST", "D_IN", "10", "20" },
                { LadderBlock.ARRAY_SEARCH, "R_SER", "D10", "4", "99" },
                { LadderBlock.MULTIPLEX, "R_MUX", "D10", "D_IDX", "4" },
                { LadderBlock.DEMULTIPLEX, "D20", "D_IDX", "5", "4" },
                { LadderBlock.ZONE_COMPARE, "R_ZCP", "D_IN", "10", "20" }
        };
        for (int i = 0; i < threeOpSpecs.length; i++) {
            int row = 10 + i;
            setBlock(ladder, 1, row, LadderBlock.ALWAYS_ON, null);
            LadderGrid g = ladder.findGrid(2, row);
            g.setBlock((LadderBlock) threeOpSpecs[i][0]);
            g.setAddress((String) threeOpSpecs[i][1]);
            for (int slot = 0; slot < 3; slot++) {
                String tok = (String) threeOpSpecs[i][2 + slot];
                if (LadderNumber.isNumber(tok)) {
                    g.getBlockFunctions()[slot].setNumber(true);
                    g.getBlockFunctions()[slot].setValue(Double.parseDouble(tok));
                } else {
                    g.getBlockFunctions()[slot].setAddress(tok);
                }
            }
        }

        LadderBlueprintModel.BlueprintGraph graph = LadderBlueprintModel.buildGraph(
                List.of(ladder), 0, LadderBlueprintModel.ScopeMode.ACTIVE_TAB, null);

        // 1. Addressless special contacts only have EXEC pin
        for (int row = 1; row <= 3; row++) {
            LadderBlueprintModel.BlueprintNode n = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, row));
            assertEquals(LadderBlueprintModel.NodeKind.CONTACT, n.kind());
            assertEquals(1, n.inputPins().size());
        }

        // 2. Control nodes kind and pins
        for (int row : new int[] { 4, 5, 6, 8, 9 }) {
            LadderBlueprintModel.BlueprintNode ctrl = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 1, row));
            assertEquals(LadderBlueprintModel.NodeKind.CONTROL, ctrl.kind());
            assertTrue(ctrl.outputPins().isEmpty());
        }
        LadderBlueprintModel.BlueprintNode nFor = graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 7));
        assertEquals(LadderBlueprintModel.NodeKind.CONTROL, nFor.kind());
        assertEquals(List.of("EXEC", "CNT"),
                nFor.inputPins().stream().map(LadderBlueprintModel.BlueprintPin::label).toList());
        assertEquals(List.of("IDX"),
                nFor.outputPins().stream().map(LadderBlueprintModel.BlueprintPin::label).toList());

        // 3. New 3-op pins and NodeKind.ARITHMETIC mapping (BLOCK / PROCESS / DATA)
        assertEquals(List.of("EXEC", "PV", "SV", "PARAM"),
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 10)).inputPins().stream()
                        .map(LadderBlueprintModel.BlueprintPin::label).toList());
        assertEquals(List.of("MV"),
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 10)).outputPins().stream()
                        .map(LadderBlueprintModel.BlueprintPin::label).toList());
        assertEquals(LadderBlueprintModel.NodeKind.ARITHMETIC,
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 10)).kind());

        assertEquals(List.of("EXEC", "START", "END", "T(ms)"),
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 11)).inputPins().stream()
                        .map(LadderBlueprintModel.BlueprintPin::label).toList());
        assertEquals(List.of("EXEC", "IN", "LOW", "HIGH"),
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 12)).inputPins().stream()
                        .map(LadderBlueprintModel.BlueprintPin::label).toList());
        assertEquals(List.of("EXEC", "SRC", "N", "KEY"),
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 13)).inputPins().stream()
                        .map(LadderBlueprintModel.BlueprintPin::label).toList());
        assertEquals(List.of("IDX"),
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 13)).outputPins().stream()
                        .map(LadderBlueprintModel.BlueprintPin::label).toList());
        assertEquals(LadderBlueprintModel.NodeKind.ARITHMETIC,
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 13)).kind());

        assertEquals(List.of("EXEC", "SRC", "IDX", "N"),
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 14)).inputPins().stream()
                        .map(LadderBlueprintModel.BlueprintPin::label).toList());
        assertEquals(List.of("EXEC", "IDX", "VAL", "N"),
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 15)).inputPins().stream()
                        .map(LadderBlueprintModel.BlueprintPin::label).toList());
        assertEquals(List.of("BASE"),
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 15)).outputPins().stream()
                        .map(LadderBlueprintModel.BlueprintPin::label).toList());
        assertEquals(List.of("EXEC", "IN", "LO", "HI"),
                graph.nodesById().get(LadderBlueprintModel.cellNodeId(0, 2, 16)).inputPins().stream()
                        .map(LadderBlueprintModel.BlueprintPin::label).toList());
    }
}
