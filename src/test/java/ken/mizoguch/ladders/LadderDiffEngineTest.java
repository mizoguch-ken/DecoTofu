package ken.mizoguch.ladders;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless unit tests for {@link LadderDiffEngine}.
 */
class LadderDiffEngineTest {

    private static LadderJson createSingleTabJson(String tabName, int cols, int rows, LadderJsonBlock... blocks) {
        LadderJson json = new LadderJson();
        LadderJsonLadder ladder = new LadderJsonLadder(1, tabName, cols, rows);
        for (LadderJsonBlock b : blocks) {
            ladder.addBlock(b);
        }
        json.addLadder(ladder);
        return json;
    }

    @Test
    void insertingRowAvoidsFalseShiftCascadeOnSubsequentRows() {
        LadderJson orig = createSingleTabJson("Main", 10, 6,
                new LadderJsonBlock(1, 1, "LOAD", false, false, "X0", null, null, null),
                new LadderJsonBlock(9, 1, "OUT", false, false, "Y0", null, null, null),
                new LadderJsonBlock(1, 2, "LOAD", false, false, "X1", null, null, null),
                new LadderJsonBlock(9, 2, "OUT", false, false, "Y1", null, null, null));

        // Insert a rung at row 2 shifting original row 2 down to row 3
        LadderJson rev = createSingleTabJson("Main", 10, 7,
                new LadderJsonBlock(1, 1, "LOAD", false, false, "X0", null, null, null),
                new LadderJsonBlock(9, 1, "OUT", false, false, "Y0", null, null, null),
                new LadderJsonBlock(1, 2, "LOAD", false, false, "X9", null, null, null),
                new LadderJsonBlock(9, 2, "OUT", false, false, "Y9", null, null, null),
                new LadderJsonBlock(1, 3, "LOAD", false, false, "X1", null, null, null),
                new LadderJsonBlock(9, 3, "OUT", false, false, "Y1", null, null, null));

        LadderDiffEngine.DiffSummary summary = LadderDiffEngine.compute(orig, rev);
        assertEquals(2, summary.totalInserts());
        assertEquals(0, summary.totalDeletes());
        assertEquals(0, summary.totalChanges());

        List<LadderDiffEngine.CellDiff> diffs = summary.tabs().get(0).cellDiffs();
        assertEquals(2, diffs.size());
        assertTrue(diffs.stream().allMatch(d ->
                (d.type() == LadderGridPane.DifferenceType.INSERT) && (d.revRow() == 2)));
    }

    @Test
    void modifiedCellInPlaceProducesSingleChangeAndCommentDiffsAreCaptured() {
        LadderJson orig = createSingleTabJson("Main", 10, 5,
                new LadderJsonBlock(1, 1, "LOAD", false, false, "X0", null, null, null),
                new LadderJsonBlock(9, 1, "OUT", false, false, "Y0", null, null, null));
        orig.addComment(new LadderJsonComment(0, "X0", "Old Start", 0.0));
        orig.addComment(new LadderJsonComment(0, "OLD", "Removed", 1.0));

        LadderJson rev = createSingleTabJson("Main", 10, 5,
                new LadderJsonBlock(1, 1, "LOAD_NOT", false, false, "X0", null, null, null),
                new LadderJsonBlock(9, 1, "OUT", false, false, "Y0", null, null, null));
        rev.addComment(new LadderJsonComment(0, "X0", "New Start", 0.0));
        rev.addComment(new LadderJsonComment(0, "NEW", "Added", 2.0));

        LadderDiffEngine.DiffSummary summary = LadderDiffEngine.compute(orig, rev);
        assertEquals(0, summary.totalInserts());
        assertEquals(0, summary.totalDeletes());
        assertEquals(1, summary.totalChanges());

        LadderDiffEngine.CellDiff cell = summary.tabs().get(0).cellDiffs().get(0);
        assertEquals(LadderGridPane.DifferenceType.CHANGE, cell.type());
        assertEquals(1, cell.origColumn());
        assertEquals(1, cell.origRow());
        assertEquals(1, cell.revColumn());
        assertEquals(1, cell.revRow());

        assertEquals(3, summary.commentDiffs().size());
        assertTrue(summary.commentDiffs().stream().anyMatch(c ->
                "X0".equals(c.address()) && (c.type() == LadderGridPane.DifferenceType.CHANGE)));
        assertTrue(summary.commentDiffs().stream().anyMatch(c ->
                "OLD".equals(c.address()) && (c.type() == LadderGridPane.DifferenceType.DELETE)));
        assertTrue(summary.commentDiffs().stream().anyMatch(c ->
                "NEW".equals(c.address()) && (c.type() == LadderGridPane.DifferenceType.INSERT)));
    }

    @Test
    void addedAndRemovedTabsAreDetectedCorrectly() {
        LadderJson orig = new LadderJson();
        LadderJsonLadder oldOnly = new LadderJsonLadder(1, "Legacy", 10, 5);
        oldOnly.addBlock(new LadderJsonBlock(1, 1, "LOAD", false, false, "X0", null, null, null));
        orig.addLadder(oldOnly);

        LadderJson rev = new LadderJson();
        LadderJsonLadder newOnly = new LadderJsonLadder(1, "Fresh", 10, 5);
        newOnly.addBlock(new LadderJsonBlock(1, 1, "LOAD", false, false, "X1", null, null, null));
        rev.addLadder(newOnly);

        LadderDiffEngine.DiffSummary summary = LadderDiffEngine.compute(orig, rev);
        assertEquals(2, summary.tabs().size());
        assertEquals(LadderGridPane.DifferenceType.DELETE, summary.tabs().get(0).tabStatus());
        assertEquals(LadderGridPane.DifferenceType.INSERT, summary.tabs().get(1).tabStatus());
        assertEquals(1, summary.totalDeletes());
        assertEquals(1, summary.totalInserts());
    }
}
