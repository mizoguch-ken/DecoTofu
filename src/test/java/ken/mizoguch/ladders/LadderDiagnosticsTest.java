package ken.mizoguch.ladders;

import java.util.List;
import java.util.Locale;
import ken.mizoguch.decotofu.I18n;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LadderDiagnosticsTest {

    @AfterEach
    void tearDown() {
        I18n.resetToSystemDefault();
    }

    private static Ladder newGridLadder(int idx, String name, int cols, int rows) {
        Ladder ladder = new Ladder(idx, name, cols, rows);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                ladder.addLadderGrid(new LadderGrid(c, r));
            }
        }
        ladder.connectGrids();
        return ladder;
    }

    @Test
    void detectsDuplicateContinuousCoilsButAllowsSetResetIncDecAlt() {
        I18n.setLanguage(I18n.LANG_EN);
        Ladder ladder = newGridLadder(1, "Main", 4, 5);

        // Two OUT Y0 rungs (duplicate coil)
        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 1).setAddress("X0");
        ladder.findGrid(2, 1).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(3, 1).setBlock(LadderBlock.OUT);
        ladder.findGrid(3, 1).setAddress("Y0");

        ladder.findGrid(1, 2).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 2).setAddress("X1");
        ladder.findGrid(2, 2).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(3, 2).setBlock(LadderBlock.OUT);
        ladder.findGrid(3, 2).setAddress("Y0");

        // SET M0 + RES M0 must NOT trigger duplicate coil
        ladder.findGrid(1, 3).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 3).setAddress("X2");
        ladder.findGrid(2, 3).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(3, 3).setBlock(LadderBlock.SET);
        ladder.findGrid(3, 3).setAddress("M0");

        ladder.findGrid(1, 4).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 4).setAddress("X3");
        ladder.findGrid(2, 4).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(3, 4).setBlock(LadderBlock.RESET);
        ladder.findGrid(3, 4).setAddress("M0");

        List<LadderDiagnostics.DiagnosticIssue> issues = LadderDiagnostics.analyze(List.of(ladder));
        long dupCount = issues.stream()
                .filter(i -> i.kind() == LadderDiagnostics.IssueKind.DUPLICATE_COIL)
                .count();
        assertEquals(2, dupCount);
        assertTrue(issues.stream().allMatch(i -> "Y0".equals(i.address())));
    }

    @Test
    void detectsDisconnectedBlocksEmptyOperandsAndLocalUnwrittenUnread() {
        I18n.setLanguage(I18n.LANG_EN);
        Ladder ladder = newGridLadder(1, "Main", 4, 4);

        // Row 1: missing operand on TIM
        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 1).setAddress(".localIn");
        ladder.findGrid(2, 1).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(3, 1).setBlock(LadderBlock.TIMER);
        ladder.findGrid(3, 1).setAddress(".localOut");

        // Row 2: disconnected OUT at col 3 (col 2 is EMPTY)
        ladder.findGrid(3, 2).setBlock(LadderBlock.OUT);
        ladder.findGrid(3, 2).setAddress("Y1");

        List<LadderDiagnostics.DiagnosticIssue> issues = LadderDiagnostics.analyze(List.of(ladder));
        assertTrue(issues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.EMPTY_OPERAND)
                && (i.col() == 3) && (i.row() == 1)));
        assertTrue(issues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.DISCONNECTED_BLOCK)
                && (i.col() == 3) && (i.row() == 2)));
        assertTrue(issues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNWRITTEN_INPUT)
                && ".localIn".equals(i.address())));
        assertTrue(issues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNREAD_OUTPUT)
                && ".localOut".equals(i.address())));
    }

    @Test
    void cleanLadderReportsZeroIssues() {
        I18n.setLanguage(Locale.JAPANESE.getLanguage());
        Ladder ladder = newGridLadder(1, "Clean", 4, 3);

        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 1).setAddress("X0");
        ladder.findGrid(2, 1).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(3, 1).setBlock(LadderBlock.ALTERNATE);
        ladder.findGrid(3, 1).setAddress("Y0");

        List<LadderDiagnostics.DiagnosticIssue> issues = LadderDiagnostics.analyze(List.of(ladder));
        assertTrue(issues.isEmpty(), "Expected 0 issues, got: " + issues);
    }
}
