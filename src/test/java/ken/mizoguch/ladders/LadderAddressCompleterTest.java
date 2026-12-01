package ken.mizoguch.ladders;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless unit tests for {@link LadderAddressCompleter}.
 */
class LadderAddressCompleterTest {

    @Test
    void suggestsPrefixBeforeSubstringAndCommentMatches() {
        List<LadderAddressCompleter.Suggestion> candidates = List.of(
                new LadderAddressCompleter.Suggestion("AUX_X0", "Auxiliary", false),
                new LadderAddressCompleter.Suggestion("X00", "Start Button", false),
                new LadderAddressCompleter.Suggestion("X10", "Motor Sensor", false),
                new LadderAddressCompleter.Suggestion("M0", "Start Latch", false));

        List<LadderAddressCompleter.Suggestion> xMatches = LadderAddressCompleter.suggest("LD X", 4, candidates);
        assertEquals(3, xMatches.size());
        assertEquals("X00", xMatches.get(0).address());
        assertEquals("X10", xMatches.get(1).address());
        assertEquals("AUX_X0", xMatches.get(2).address());

        List<LadderAddressCompleter.Suggestion> commentMatches = LadderAddressCompleter.suggest(
                "LD start", 8, candidates);
        assertEquals(2, commentMatches.size());
        assertEquals("M0", commentMatches.get(0).address());
        assertEquals("X00", commentMatches.get(1).address());
    }

    @Test
    void ignoresCommandTokenAndCommentSectionAndAppliesReplacementCleanly() {
        List<LadderAddressCompleter.Suggestion> candidates = List.of(
                new LadderAddressCompleter.Suggestion("D100", "Speed", false));

        // Caret on mnemonic token or inside comment after semicolon yields empty
        assertTrue(LadderAddressCompleter.suggest("LD D", 2, candidates).isEmpty());
        assertTrue(LadderAddressCompleter.suggest("MOV D10 D20 ; D1", 16, candidates).isEmpty());
        assertTrue(LadderAddressCompleter.suggest("; D100 comment", 6, candidates).isEmpty());

        String replaced = LadderAddressCompleter.applySuggestion("MOV D1 D20 ; move", 6, "D100");
        assertEquals("MOV D100 D20 ; move", replaced);
    }
}
