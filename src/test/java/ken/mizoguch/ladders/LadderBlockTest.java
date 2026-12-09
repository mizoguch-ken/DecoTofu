package ken.mizoguch.ladders;

import java.util.HashSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * the classification of the blocks of the ladders, used to run the route of a ladder
 */
class LadderBlockTest {

    @Test
    void contactsAreLoads() {
        assertTrue(LadderBlock.LOAD.isLoad());
        assertTrue(LadderBlock.LOAD_RISING_NOT.isLoad());
        assertTrue(LadderBlock.LOAD_FALLING_NOT.isLoad());
        assertTrue(LadderBlock.LOGIC_INVERT.isLoad());
        assertTrue(LadderBlock.PULSE_RISING.isLoad());
        assertTrue(LadderBlock.PULSE_FALLING.isLoad());
        assertTrue(LadderBlock.ALWAYS_ON.isLoad());
        assertTrue(LadderBlock.ALWAYS_OFF.isLoad());
        assertTrue(LadderBlock.FIRST_SCAN.isLoad());
        assertTrue(LadderBlock.CLOCK_100MS.isLoad());
        assertTrue(LadderBlock.CLOCK_1S.isLoad());
        assertFalse(LadderBlock.COMPARISON_EQUAL.isLoad());
        assertFalse(LadderBlock.OUT.isLoad());
    }

    @Test
    void comparisonsAreComparisons() {
        assertTrue(LadderBlock.COMPARISON_EQUAL.isComparison());
        assertTrue(LadderBlock.COMPARISON_XOR_BITS.isComparison());
        assertTrue(LadderBlock.COMPARISON_IN_RANGE.isComparison());
        assertTrue(LadderBlock.COMPARISON_OUT_RANGE.isComparison());
        assertTrue(LadderBlock.COMPARISON_BIT_TEST.isComparison());
        assertTrue(LadderBlock.COMPARISON_BIT_TEST_NOT.isComparison());
        assertFalse(LadderBlock.LOAD.isComparison());
        assertFalse(LadderBlock.AND_BITS.isComparison());
    }

    /**
     * the route of a ladder stops on a contact or on a comparison, on nothing else
     */
    @Test
    void onlyContactsAndComparisonsStopTheRoute() {
        for (LadderBlock block : LadderBlock.values()) {
            assertEquals(block.isLoad() || block.isComparison(), block.isContact(), block.toCommand());
        }
        assertFalse(LadderBlock.CONNECT_LINE.isContact());
        assertFalse(LadderBlock.OUT.isContact());
        assertFalse(LadderBlock.MOVE.isContact());
        assertFalse(LadderBlock.SCRIPT.isContact());
    }

    @Test
    void getHandlesNullAndCaseInsensitiveCommands() {
        assertEquals(LadderBlock.EMPTY, LadderBlock.get(null));
        assertEquals(LadderBlock.EMPTY, LadderBlock.get("unknown"));
        assertEquals(LadderBlock.LOAD, LadderBlock.get("ld"));
        assertEquals(LadderBlock.LOGIC_INVERT, LadderBlock.get("inv"));
        assertEquals(LadderBlock.SELECT, LadderBlock.get("sel"));
    }

    @Test
    void metadataCoversAllBlocksWithUniqueMnemonics() {
        assertEquals(156, LadderBlock.values().length);
        Set<String> seenCommands = new HashSet<>();
        for (LadderBlock block : LadderBlock.values()) {
            String cmd = block.toCommand();
            assertNotNull(cmd);
            if ((block != LadderBlock.CONTENTS) && (block != LadderBlock.EMPTY) && (block != LadderBlock.CONNECT_LINE)) {
                assertFalse(cmd.isBlank(), "Blank mnemonic for " + block);
                assertTrue(seenCommands.add(cmd), "Duplicate mnemonic: " + cmd);
                assertEquals(block, LadderBlock.get(cmd));
            }
            if (block.usesIoAddress()) {
                assertTrue(block.hasAddress(), "usesIoAddress implies hasAddress: " + block);
            }
            if (block.isControl()) {
                assertTrue(block.isOutput(), "Control block should be output: " + block);
            }
        }

        // Control classification and address properties
        assertTrue(LadderBlock.MASTER_CONTROL.isControl());
        assertTrue(LadderBlock.MASTER_CONTROL.hasAddress());
        assertTrue(LadderBlock.MASTER_CONTROL.usesIoAddress());

        assertTrue(LadderBlock.MASTER_CONTROL_RESET.isControl());
        assertTrue(LadderBlock.MASTER_CONTROL_RESET.hasAddress());
        assertFalse(LadderBlock.MASTER_CONTROL_RESET.usesIoAddress());

        assertTrue(LadderBlock.JUMP.isControl());
        assertTrue(LadderBlock.LABEL.isControl());
        assertFalse(LadderBlock.JUMP.usesIoAddress());
        assertFalse(LadderBlock.LABEL.usesIoAddress());

        assertTrue(LadderBlock.CALL.isControl());
        assertTrue(LadderBlock.SUBROUTINE.isControl());
        assertFalse(LadderBlock.CALL.usesIoAddress());
        assertFalse(LadderBlock.SUBROUTINE.usesIoAddress());
        assertTrue(LadderBlock.FOR_LOOP.isControl());
        assertTrue(LadderBlock.FOR_LOOP.usesIoAddress());
        assertTrue(LadderBlock.RETURN.isControl());
        assertFalse(LadderBlock.RETURN.hasAddress());
        assertTrue(LadderBlock.NEXT_LOOP.isControl());
        assertFalse(LadderBlock.NEXT_LOOP.hasAddress());
        assertTrue(LadderBlock.BREAK_LOOP.isControl());
        assertFalse(LadderBlock.BREAK_LOOP.hasAddress());

        assertTrue(LadderBlock.END.isControl());
        assertFalse(LadderBlock.END.hasAddress());
        assertFalse(LadderBlock.NOP.hasAddress());

        // Addressless contacts
        assertFalse(LadderBlock.LOGIC_INVERT.hasAddress());
        assertFalse(LadderBlock.PULSE_RISING.hasAddress());
        assertFalse(LadderBlock.PULSE_FALLING.hasAddress());
        assertFalse(LadderBlock.ALWAYS_ON.hasAddress());
        assertFalse(LadderBlock.ALWAYS_OFF.hasAddress());
        assertFalse(LadderBlock.FIRST_SCAN.hasAddress());
        assertFalse(LadderBlock.CLOCK_100MS.hasAddress());
        assertFalse(LadderBlock.CLOCK_1S.hasAddress());

        // Timers and counters
        assertTrue(LadderBlock.TIMER_PULSE.isTimerOrCounter());
        assertTrue(LadderBlock.TIMER_BLINK.isTimerOrCounter());
        assertTrue(LadderBlock.COUNTER_DOWN.isTimerOrCounter());
        assertTrue(LadderBlock.COUNTER_UP_DOWN.isTimerOrCounter());
        assertFalse(LadderBlock.ADDITION.isTimerOrCounter());

        // Operand counts across 0..3
        assertEquals(0, LadderBlock.LOAD.operandCount());
        assertEquals(0, LadderBlock.LOGIC_INVERT.operandCount());
        assertEquals(0, LadderBlock.END.operandCount());
        assertEquals(0, LadderBlock.TIME_READ.operandCount());
        assertEquals(0, LadderBlock.SCAN_TIME.operandCount());
        assertEquals(1, LadderBlock.COMPARISON_BIT_TEST.operandCount());
        assertEquals(1, LadderBlock.TIMER_PULSE.operandCount());
        assertEquals(1, LadderBlock.EXCHANGE.operandCount());
        assertEquals(1, LadderBlock.SIN.operandCount());
        assertEquals(1, LadderBlock.FOR_LOOP.operandCount());
        assertEquals(1, LadderBlock.ZONE_RESET.operandCount());
        assertEquals(2, LadderBlock.COMPARISON_IN_RANGE.operandCount());
        assertEquals(2, LadderBlock.COMPARISON_OUT_RANGE.operandCount());
        assertEquals(2, LadderBlock.TIMER_BLINK.operandCount());
        assertEquals(2, LadderBlock.COUNTER_DOWN.operandCount());
        assertEquals(2, LadderBlock.COUNTER_UP_DOWN.operandCount());
        assertEquals(2, LadderBlock.POWER.operandCount());
        assertEquals(2, LadderBlock.ROTATE_LEFT.operandCount());
        assertEquals(2, LadderBlock.BLOCK_MOVE.operandCount());
        assertEquals(2, LadderBlock.LOW_PASS_FILTER.operandCount());
        assertEquals(3, LadderBlock.SELECT.operandCount());
        assertEquals(3, LadderBlock.LIMIT.operandCount());
        assertEquals(3, LadderBlock.SCALE.operandCount());
        assertEquals(3, LadderBlock.PID_CONTROL.operandCount());
        assertEquals(3, LadderBlock.ARRAY_SEARCH.operandCount());
        assertEquals(3, LadderBlock.ZONE_COMPARE.operandCount());

        // Address-only operand slots
        for (LadderBlock b : new LadderBlock[] {
                LadderBlock.EXCHANGE, LadderBlock.BLOCK_MOVE, LadderBlock.ARRAY_SUM, LadderBlock.ARRAY_MEAN,
                LadderBlock.ARRAY_MIN, LadderBlock.ARRAY_MAX, LadderBlock.ARRAY_SEARCH, LadderBlock.MULTIPLEX,
                LadderBlock.FIFO_READ, LadderBlock.LIFO_READ }) {
            assertTrue(b.requiresAddressOperand(0), "Slot 0 should require address: " + b);
            assertFalse(b.requiresAddressOperand(1), "Slot 1 should allow numeric: " + b);
        }
        assertFalse(LadderBlock.ADDITION.requiresAddressOperand(0));

        // Vendor aliases never collide with canonical commands and resolve case-insensitively
        assertFalse(LadderBlock.aliases().isEmpty());
        for (var entry : LadderBlock.aliases().entrySet()) {
            assertFalse(seenCommands.contains(entry.getKey()), "Alias collides with canonical command: " + entry.getKey());
            assertEquals(entry.getValue(), LadderBlock.get(entry.getKey()));
            assertEquals(entry.getValue(), LadderBlock.get(entry.getKey().toLowerCase()));
        }
    }
}
