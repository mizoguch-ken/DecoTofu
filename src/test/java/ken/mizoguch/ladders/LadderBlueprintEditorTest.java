package ken.mizoguch.ladders;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless unit tests for pure routing, cycle, and pin compatibility rules in
 * {@link LadderBlueprintEditor}.
 */
class LadderBlueprintEditorTest {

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

    private static LadderBlueprintModel.BlueprintNode dummyNode(String id, int tabIdx, int ladderIdx) {
        return new LadderBlueprintModel.BlueprintNode(
                id, tabIdx, ladderIdx, "Tab", 1, 1,
                LadderBlueprintModel.NodeKind.CONTACT, LadderBlock.LOAD,
                "LD", "X0", "", null,
                List.of(), List.of(), List.of(),
                0, 1, 0.0, 0.0, false, false, false);
    }

    @Test
    void isCompatibleDataConnectionValidatesDirectionScopeAndLiterals() {
        LadderBlueprintModel.BlueprintNode tab1Out = dummyNode("cell:0:5:1", 0, 1);
        LadderBlueprintModel.BlueprintNode tab1In = dummyNode("cell:0:1:2", 0, 1);
        LadderBlueprintModel.BlueprintNode tab2In = dummyNode("cell:1:1:1", 1, 2);

        LadderBlueprintModel.BlueprintPin outGlobal = new LadderBlueprintModel.BlueprintPin(
                "outM0", LadderBlueprintModel.PinKind.DATA_OUT, "OUT", "M0", -1, false, false);
        LadderBlueprintModel.BlueprintPin inSlotPrimary = new LadderBlueprintModel.BlueprintPin(
                "inX0", LadderBlueprintModel.PinKind.DATA_IN, "IN", "X0", -1, false, false);
        LadderBlueprintModel.BlueprintPin inSlot0 = new LadderBlueprintModel.BlueprintPin(
                "inB", LadderBlueprintModel.PinKind.DATA_IN, "B", "0", 0, true, false);
        LadderBlueprintModel.BlueprintPin inExec = new LadderBlueprintModel.BlueprintPin(
                "inExec", LadderBlueprintModel.PinKind.EXEC_IN, "EXEC", "", -2, false, false);

        assertTrue(LadderBlueprintEditor.isCompatibleDataConnection(outGlobal, inSlotPrimary, tab1Out, tab2In));
        assertTrue(LadderBlueprintEditor.isCompatibleDataConnection(inSlot0, outGlobal, tab2In, tab1Out));

        assertFalse(LadderBlueprintEditor.isCompatibleDataConnection(outGlobal, outGlobal, tab1Out, tab1Out));
        assertFalse(LadderBlueprintEditor.isCompatibleDataConnection(inSlotPrimary, inSlot0, tab1In, tab1In));
        assertFalse(LadderBlueprintEditor.isCompatibleDataConnection(outGlobal, inExec, tab1Out, tab1In));

        LadderBlueprintModel.BlueprintPin outEmpty = new LadderBlueprintModel.BlueprintPin(
                "outEmpty", LadderBlueprintModel.PinKind.DATA_OUT, "OUT", "", -1, false, false);
        LadderBlueprintModel.BlueprintPin outLiteral = new LadderBlueprintModel.BlueprintPin(
                "outNum", LadderBlueprintModel.PinKind.DATA_OUT, "OUT", "10", -1, true, false);
        assertFalse(LadderBlueprintEditor.isCompatibleDataConnection(outEmpty, inSlotPrimary, tab1Out, tab1In));
        assertFalse(LadderBlueprintEditor.isCompatibleDataConnection(outLiteral, inSlotPrimary, tab1Out, tab1In));

        String localAddr = LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX + "M0";
        LadderBlueprintModel.BlueprintPin outLocal = new LadderBlueprintModel.BlueprintPin(
                "outLocal", LadderBlueprintModel.PinKind.DATA_OUT, "OUT", localAddr, -1, false, true);
        assertTrue(LadderBlueprintEditor.isCompatibleDataConnection(outLocal, inSlotPrimary, tab1Out, tab1In));
        assertFalse(LadderBlueprintEditor.isCompatibleDataConnection(outLocal, inSlotPrimary, tab1Out, tab2In));
    }

    @Test
    void wouldCreateExecCycleDetectsSelfDirectAndTransitiveCycles() {
        LadderBlueprintModel.BlueprintEdge ab = new LadderBlueprintModel.BlueprintEdge(
                "e1", LadderBlueprintModel.WireKind.EXEC, "A", "A:out", "B", "B:in", "", false);
        LadderBlueprintModel.BlueprintEdge bc = new LadderBlueprintModel.BlueprintEdge(
                "e2", LadderBlueprintModel.WireKind.EXEC, "B", "B:out", "C", "C:in", "", false);
        LadderBlueprintModel.BlueprintGraph graph = new LadderBlueprintModel.BlueprintGraph(
                LadderBlueprintModel.ScopeMode.ACTIVE_TAB, 0,
                List.of(), List.of(), List.of(ab, bc), Map.of());

        assertTrue(LadderBlueprintEditor.wouldCreateExecCycle(graph, "A", "A"));
        assertTrue(LadderBlueprintEditor.wouldCreateExecCycle(graph, "B", "A"));
        assertTrue(LadderBlueprintEditor.wouldCreateExecCycle(graph, "C", "A"));
        assertFalse(LadderBlueprintEditor.wouldCreateExecCycle(graph, "A", "C"));
        assertFalse(LadderBlueprintEditor.wouldCreateExecCycle(graph, "C", "D"));
    }

    @Test
    void findCleanRoutingColumnPrefersTargetFallsBackAndRejectsCollision() {
        // 1. Completely clear grid prefers cT (5)
        Ladder ladder = createGridLadder(1, "Main", 6, 5);
        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 1).setAddress("X0");
        ladder.findGrid(5, 3).setBlock(LadderBlock.OUT);
        ladder.findGrid(5, 3).setAddress("Y0");
        assertEquals(5, LadderBlueprintEditor.findCleanRoutingColumn(ladder, 1, 1, 5, 3));

        // 2. Blocking col 5 at (5,2) forces fallback to an earlier clean column (2..4)
        ladder.findGrid(5, 2).setBlock(LadderBlock.OUT);
        ladder.findGrid(5, 2).setAddress("Y9");
        int fallback = LadderBlueprintEditor.findCleanRoutingColumn(ladder, 1, 1, 5, 3);
        assertTrue((fallback >= 2) && (fallback <= 4), "Expected clean fallback column in 2..4, got " + fallback);

        // 3. Placing an active horizontal rung across row 2 from col 1 to col 5 blocks all vertical drops
        ladder.findGrid(1, 2).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 2).setAddress("X8");
        ladder.findGrid(2, 2).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(3, 2).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(4, 2).setBlock(LadderBlock.CONNECT_LINE);
        assertEquals(-1, LadderBlueprintEditor.findCleanRoutingColumn(ladder, 1, 1, 5, 3));
    }

    @Test
    void findFirstEmptyRowSkipsBlocksAndVerticalWires() {
        Ladder ladder = createGridLadder(1, "Main", 5, 4);
        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(2, 2).setVertical(true);

        assertEquals(3, LadderBlueprintEditor.findFirstEmptyRow(ladder));

        ladder.findGrid(1, 3).setBlock(LadderBlock.OUT);
        assertEquals(-1, LadderBlueprintEditor.findFirstEmptyRow(ladder));
    }
}
