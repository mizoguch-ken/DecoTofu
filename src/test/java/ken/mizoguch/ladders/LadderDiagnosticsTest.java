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

    @Test
    void detectsFlowControlMismatchesAndExchangeAndBitRmwAndAddresslessBlocks() {
        I18n.setLanguage(I18n.LANG_EN);
        Ladder ladder = newGridLadder(1, "Flow", 4, 9);

        // Row 1: ON -> JMP MISSING_LBL (unmatched JMP)
        ladder.findGrid(1, 1).setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 1).setBlock(LadderBlock.JUMP);
        ladder.findGrid(2, 1).setAddress("MISSING_LBL");

        // Row 2: MCR ORPHAN_MC (unmatched MCR)
        ladder.findGrid(1, 2).setBlock(LadderBlock.MASTER_CONTROL_RESET);
        ladder.findGrid(1, 2).setAddress("ORPHAN_MC");

        // Row 3..4: Nested MC OUTER -> MC INNER -> MCR INNER -> (OUTER left unclosed)
        ladder.findGrid(1, 3).setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 3).setBlock(LadderBlock.MASTER_CONTROL);
        ladder.findGrid(2, 3).setAddress("OUTER");

        ladder.findGrid(1, 4).setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 4).setBlock(LadderBlock.MASTER_CONTROL);
        ladder.findGrid(2, 4).setAddress("INNER");

        ladder.findGrid(1, 5).setBlock(LadderBlock.MASTER_CONTROL_RESET);
        ladder.findGrid(1, 5).setAddress("INNER");

        // Row 6: INV -> BSET .bitLocal 1 (addressless INV allowed; BSET is RMW so .bitLocal is both read and written)
        ladder.findGrid(1, 6).setBlock(LadderBlock.LOGIC_INVERT);
        ladder.findGrid(2, 6).setBlock(LadderBlock.BIT_SET);
        ladder.findGrid(2, 6).setAddress(".bitLocal");
        ladder.findGrid(2, 6).getBlockFunctions()[0].setNumber(true);
        ladder.findGrid(2, 6).getBlockFunctions()[0].setValue(1.0);

        // Row 7: NOP -> XCH D1 123 (XCH second operand numeric triggers EMPTY_OPERAND error)
        ladder.findGrid(1, 7).setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 7).setBlock(LadderBlock.EXCHANGE);
        ladder.findGrid(2, 7).setAddress("D1");
        ladder.findGrid(2, 7).getBlockFunctions()[0].setNumber(true);
        ladder.findGrid(2, 7).getBlockFunctions()[0].setValue(123.0);

        // Row 8: XCH .xchA .xchB (both locals treated as RMW -> neither unwritten nor unread) + END
        ladder.findGrid(1, 8).setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 8).setBlock(LadderBlock.EXCHANGE);
        ladder.findGrid(2, 8).setAddress(".xchA");
        ladder.findGrid(2, 8).getBlockFunctions()[0].setAddress(".xchB");
        ladder.findGrid(3, 8).setBlock(LadderBlock.CONNECT_LINE);

        List<LadderDiagnostics.DiagnosticIssue> issues = LadderDiagnostics.analyze(List.of(ladder));
        assertTrue(issues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNMATCHED_FLOW)
                && "MISSING_LBL".equals(i.address())));
        assertTrue(issues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNMATCHED_FLOW)
                && "ORPHAN_MC".equals(i.address())));
        assertTrue(issues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNMATCHED_FLOW)
                && "OUTER".equals(i.address())));
        assertFalse(issues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNMATCHED_FLOW)
                && "INNER".equals(i.address())));
        assertTrue(issues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.EMPTY_OPERAND)
                && "D1".equals(i.address())));
        // Addressless INV, local BSET, and local XCH pair must not emit spurious missing address or local read/write warnings
        assertFalse(issues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.EMPTY_OPERAND)
                && "INV".equals(i.blockLabel())));
        assertFalse(issues.stream().anyMatch(i -> ".bitLocal".equals(i.address())));
        assertFalse(issues.stream().anyMatch(i -> ".xchA".equals(i.address()) || ".xchB".equals(i.address())));

        // Clean tab with balanced MC/MCR, defined JMP/LBL, INV, END, NOP has zero issues
        Ladder clean = newGridLadder(2, "CleanFlow", 4, 7);
        clean.findGrid(1, 1).setBlock(LadderBlock.LOGIC_INVERT);
        clean.findGrid(2, 1).setBlock(LadderBlock.MASTER_CONTROL);
        clean.findGrid(2, 1).setAddress("Z1");
        clean.findGrid(1, 2).setBlock(LadderBlock.ALWAYS_ON);
        clean.findGrid(2, 2).setBlock(LadderBlock.JUMP);
        clean.findGrid(2, 2).setAddress("L_DONE");
        clean.findGrid(1, 3).setBlock(LadderBlock.NOP);
        clean.findGrid(1, 4).setBlock(LadderBlock.LABEL);
        clean.findGrid(1, 4).setAddress("L_DONE");
        clean.findGrid(1, 5).setBlock(LadderBlock.MASTER_CONTROL_RESET);
        clean.findGrid(1, 5).setAddress("Z1");
        clean.findGrid(1, 6).setBlock(LadderBlock.END);

        List<LadderDiagnostics.DiagnosticIssue> cleanIssues = LadderDiagnostics.analyze(List.of(clean));
        assertTrue(cleanIssues.isEmpty(), "Expected 0 issues for clean flow program, got: " + cleanIssues);
    }

    @Test
    void detectsSubroutineLoopMismatchesAndBlockOperandAddressErrors() {
        I18n.setLanguage(I18n.LANG_EN);
        Ladder bad = newGridLadder(1, "SubLoopBad", 4, 10);

        // Row 1: ON -> CALL MISSING_SUB (no SBR or LBL)
        bad.findGrid(1, 1).setBlock(LadderBlock.ALWAYS_ON);
        bad.findGrid(2, 1).setBlock(LadderBlock.CALL);
        bad.findGrid(2, 1).setAddress("MISSING_SUB");

        // Row 2: RET without any SBR in this tab
        bad.findGrid(1, 2).setBlock(LadderBlock.RETURN);

        // Row 3: NEXT without open FOR
        bad.findGrid(1, 3).setBlock(LadderBlock.NEXT_LOOP);

        // Row 4: BREAK outside any FOR..NEXT
        bad.findGrid(1, 4).setBlock(LadderBlock.BREAK_LOOP);

        // Row 5: Unclosed FOR D_LOOP 5
        bad.findGrid(1, 5).setBlock(LadderBlock.ALWAYS_ON);
        bad.findGrid(2, 5).setBlock(LadderBlock.FOR_LOOP);
        bad.findGrid(2, 5).setAddress("D_LOOP");
        bad.findGrid(2, 5).getBlockFunctions()[0].setNumber(true);
        bad.findGrid(2, 5).getBlockFunctions()[0].setValue(5.0);

        // Row 6..8: BMOV / SUM / FIFR with numeric slot 0
        bad.findGrid(1, 6).setBlock(LadderBlock.ALWAYS_ON);
        bad.findGrid(2, 6).setBlock(LadderBlock.BLOCK_MOVE);
        bad.findGrid(2, 6).setAddress("D10");
        bad.findGrid(2, 6).getBlockFunctions()[0].setNumber(true);
        bad.findGrid(2, 6).getBlockFunctions()[0].setValue(1.0);
        bad.findGrid(2, 6).getBlockFunctions()[1].setNumber(true);
        bad.findGrid(2, 6).getBlockFunctions()[1].setValue(4.0);

        bad.findGrid(1, 7).setBlock(LadderBlock.ALWAYS_ON);
        bad.findGrid(2, 7).setBlock(LadderBlock.ARRAY_SUM);
        bad.findGrid(2, 7).setAddress("D20");
        bad.findGrid(2, 7).getBlockFunctions()[0].setNumber(true);
        bad.findGrid(2, 7).getBlockFunctions()[0].setValue(2.0);
        bad.findGrid(2, 7).getBlockFunctions()[1].setNumber(true);
        bad.findGrid(2, 7).getBlockFunctions()[1].setValue(4.0);

        bad.findGrid(1, 8).setBlock(LadderBlock.ALWAYS_ON);
        bad.findGrid(2, 8).setBlock(LadderBlock.FIFO_READ);
        bad.findGrid(2, 8).setAddress("D30");
        bad.findGrid(2, 8).getBlockFunctions()[0].setNumber(true);
        bad.findGrid(2, 8).getBlockFunctions()[0].setValue(3.0);
        bad.findGrid(2, 8).getBlockFunctions()[1].setNumber(true);
        bad.findGrid(2, 8).getBlockFunctions()[1].setValue(4.0);

        List<LadderDiagnostics.DiagnosticIssue> badIssues = LadderDiagnostics.analyze(List.of(bad));
        assertTrue(badIssues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNMATCHED_FLOW)
                && "MISSING_SUB".equals(i.address())));
        assertTrue(badIssues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNMATCHED_FLOW)
                && "RET".equals(i.blockLabel())));
        assertTrue(badIssues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNMATCHED_FLOW)
                && "NEXT".equals(i.blockLabel())));
        assertTrue(badIssues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNMATCHED_FLOW)
                && "BREAK".equals(i.blockLabel())));
        assertTrue(badIssues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.UNMATCHED_FLOW)
                && "FOR".equals(i.blockLabel()) && "D_LOOP".equals(i.address())));
        assertTrue(badIssues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.EMPTY_OPERAND)
                && "D10".equals(i.address())));
        assertTrue(badIssues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.EMPTY_OPERAND)
                && "D20".equals(i.address())));
        assertTrue(badIssues.stream().anyMatch(i -> (i.kind() == LadderDiagnostics.IssueKind.EMPTY_OPERAND)
                && "D30".equals(i.address())));

        // Clean balanced tab with CALL/SBR/RET, FOR/BREAK/NEXT, FIRST/P01S/P1S, BMOV, PID -> 0 issues
        Ladder good = newGridLadder(2, "SubLoopClean", 4, 10);
        good.findGrid(1, 1).setBlock(LadderBlock.FIRST_SCAN);
        good.findGrid(2, 1).setBlock(LadderBlock.CALL);
        good.findGrid(2, 1).setAddress("SUB_INIT");

        good.findGrid(1, 2).setBlock(LadderBlock.CLOCK_100MS);
        good.findGrid(2, 2).setBlock(LadderBlock.FOR_LOOP);
        good.findGrid(2, 2).setAddress("D_I");
        good.findGrid(2, 2).getBlockFunctions()[0].setNumber(true);
        good.findGrid(2, 2).getBlockFunctions()[0].setValue(4.0);

        good.findGrid(1, 3).setBlock(LadderBlock.CLOCK_1S);
        good.findGrid(2, 3).setBlock(LadderBlock.BREAK_LOOP);

        good.findGrid(1, 4).setBlock(LadderBlock.NEXT_LOOP);

        good.findGrid(1, 5).setBlock(LadderBlock.ALWAYS_ON);
        good.findGrid(2, 5).setBlock(LadderBlock.BLOCK_MOVE);
        good.findGrid(2, 5).setAddress("D100");
        good.findGrid(2, 5).getBlockFunctions()[0].setAddress("D200");
        good.findGrid(2, 5).getBlockFunctions()[1].setNumber(true);
        good.findGrid(2, 5).getBlockFunctions()[1].setValue(4.0);

        good.findGrid(1, 6).setBlock(LadderBlock.ALWAYS_ON);
        good.findGrid(2, 6).setBlock(LadderBlock.PID_CONTROL);
        good.findGrid(2, 6).setAddress("MV0");
        good.findGrid(2, 6).getBlockFunctions()[0].setAddress("PV0");
        good.findGrid(2, 6).getBlockFunctions()[1].setAddress("SV0");
        good.findGrid(2, 6).getBlockFunctions()[2].setAddress("P0");

        good.findGrid(1, 7).setBlock(LadderBlock.SUBROUTINE);
        good.findGrid(1, 7).setAddress("SUB_INIT");
        good.findGrid(1, 8).setBlock(LadderBlock.RETURN);

        List<LadderDiagnostics.DiagnosticIssue> goodIssues = LadderDiagnostics.analyze(List.of(good));
        assertTrue(goodIssues.isEmpty(), "Expected 0 issues for clean program, got: " + goodIssues);
    }
}
