package ken.mizoguch.ladders;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the scripts of a ladder which comes from a json file
 * ({@link LadderFileStore#countScripts} and {@link LadderFileStore#removeScripts}).
 */
class LadderScriptsTest {

    private static LadderJson ladderJson(String... scripts) {
        LadderJson ladderJson = new LadderJson();
        LadderJsonLadder ladder = new LadderJsonLadder(1, "ladder", 10, 10);
        int index = 0;

        for (String script : scripts) {
            ladder.addBlock(new LadderJsonBlock(index++, 0, "SCRIPT", false, false, "address" + index, null, null,
                    script));
        }
        ladderJson.addLadder(ladder);
        return ladderJson;
    }

    @Test
    void nullAndEmptyLadderJsonHaveNoScript() {
        assertEquals(0, LadderFileStore.countScripts(null));
        assertEquals(0, LadderFileStore.countScripts(new LadderJson()));
        assertEquals(0, LadderFileStore.removeScripts(null));
        assertEquals(0, LadderFileStore.removeScripts(new LadderJson()));
    }

    @Test
    void blocksWithoutScriptAreNotCounted() {
        assertEquals(0, LadderFileStore.countScripts(ladderJson(new String[]{null})));
    }

    @Test
    void scriptBlocksAreCountedAndRemoved() {
        LadderJson ladderJson = ladderJson("value(1);", null, "value(2);");

        assertEquals(2, LadderFileStore.countScripts(ladderJson));
        assertEquals(2, LadderFileStore.removeScripts(ladderJson));
        assertEquals(0, LadderFileStore.countScripts(ladderJson));
        assertEquals(0, LadderFileStore.removeScripts(ladderJson));

        for (LadderJsonBlock block : ladderJson.getLadders().get(0).getBlocks()) {
            assertFalse(block.hasScript());
            assertNull(block.getBlockScript());
        }
    }

    @Test
    void scriptsInsideHistoryDequesAreCountedAndRemoved() {
        LadderJson json = new LadderJson();
        json.addLadder(new LadderJsonLadder(1, "main", 10, 10));

        LadderHistory past = new LadderHistory(LadderCommandType.BLOCK_CHANGE);
        LadderJsonLadder pastOrig = new LadderJsonLadder(1, 9, 1);
        pastOrig.addBlock(new LadderJsonBlock(9, 1, "SCRIPT", false, false, "Y0", null, null, "pastOrig();"));
        LadderJsonLadder pastRev = new LadderJsonLadder(1, 9, 1);
        pastRev.addBlock(new LadderJsonBlock(9, 1, "SCRIPT", false, false, "Y0", null, null, "pastRev();"));
        past.setOriginal(pastOrig);
        past.setRevised(pastRev);

        LadderHistory future = new LadderHistory(LadderCommandType.BLOCK_CHANGE);
        LadderJsonLadder futureRev = new LadderJsonLadder(1, 9, 2);
        futureRev.addBlock(new LadderJsonBlock(9, 2, "SCRIPT", false, false, "Y1", null, null, "futureRev();"));
        future.setRevised(futureRev);

        LadderHistoryManager hm = new LadderHistoryManager();
        hm.push(past, -1);
        hm.push(future, -1);
        hm.undo(-1);
        json.setHistoryManager(hm, -1);

        assertEquals(3, LadderFileStore.countScripts(json));
        assertEquals(3, LadderFileStore.removeScripts(json));
        assertEquals(0, LadderFileStore.countScripts(json));
        assertFalse(pastOrig.getBlocks().get(0).hasScript());
        assertFalse(pastRev.getBlocks().get(0).hasScript());
        assertFalse(futureRev.getBlocks().get(0).hasScript());
    }
}
