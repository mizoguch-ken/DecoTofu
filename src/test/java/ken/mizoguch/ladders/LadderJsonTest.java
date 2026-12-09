package ken.mizoguch.ladders;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link LadderJson} and the LadderJson* model classes.
 */
class LadderJsonTest {

    @Test
    void addLadderIgnoresNullAndSortsByIdx() {
        LadderJson json = new LadderJson();

        json.addLadder(null);
        assertNull(json.getLadders());
        json.sortLadders();

        LadderJsonLadder third = new LadderJsonLadder(Integer.valueOf(3), "three", Integer.valueOf(10), Integer.valueOf(8));
        LadderJsonLadder first = new LadderJsonLadder(Integer.valueOf(1), "one", Integer.valueOf(10), Integer.valueOf(8));

        json.addLadder(third);
        json.addLadder(first);
        json.sortLadders();

        assertEquals(2, json.getLadders().size());
        assertSame(first, json.getLadders().get(0));
        assertSame(third, json.getLadders().get(1));
        assertEquals("one", first.getName());
        assertEquals(Integer.valueOf(10), first.getColumn());
        assertEquals(Integer.valueOf(8), first.getRow());
    }

    @Test
    void commentsAreAddedAndSortedByAddress() {
        LadderJson json = new LadderJson();
        LadderJsonComment second = new LadderJsonComment(Integer.valueOf(2), "b", "second", Double.valueOf(2.0));
        LadderJsonComment firstComment = new LadderJsonComment(Integer.valueOf(1), "a", "first", Double.valueOf(1.0));

        json.addComment(second);
        json.addComment(firstComment);
        json.sortComments();

        assertEquals("a", json.getComments().get(0).address());
        assertSame(firstComment, json.getComments().get(0));
        assertEquals(Integer.valueOf(1), json.getComments().get(0).idx());
        assertEquals("first", json.getComments().get(0).comment());
        assertEquals(Double.valueOf(1.0), json.getComments().get(0).value());
        assertSame(second, json.getComments().get(1));

        // null entries are ignored so sorting comments cannot fail
        json.addComment(null);
        assertEquals(2, json.getComments().size());
        json.sortComments();
    }

    @Test
    void historyManagerIntegrationCopiesState() {
        LadderJson json = new LadderJson();
        assertNull(json.getHistoryManager());

        LadderHistoryManager manager = new LadderHistoryManager();
        manager.push(new LadderHistory(LadderCommandType.LADDER_CREATE), -1);

        json.setHistoryManager(manager, -1);
        assertNotNull(json.getHistoryManager());
        assertNotSame(manager.getPasts(), json.getHistoryManager().getPasts());
        assertEquals(1, json.getHistoryManager().getPasts().size());

        json.setHistoryManager(manager, 0);
        assertNull(json.getHistoryManager().getPasts());
        assertEquals(1, manager.getPasts().size());
    }

    @Test
    void commentValueNormalization() {
        assertEquals(Double.valueOf(0.0), new LadderJsonComment(Integer.valueOf(1), "a", "c", Double.NaN).value());
        assertEquals(Double.valueOf(Double.MAX_VALUE),
                new LadderJsonComment(Integer.valueOf(1), "a", "c", Double.POSITIVE_INFINITY).value());
        assertEquals(Double.valueOf(-Double.MAX_VALUE),
                new LadderJsonComment(Integer.valueOf(1), "a", "c", Double.NEGATIVE_INFINITY).value());
        assertEquals(Double.valueOf(5.0), new LadderJsonComment(Integer.valueOf(1), "a", "c", Double.valueOf(5.0)).value());
    }

    @Test
    void commentWithoutValueKeepsNullValue() {
        assertNull(new LadderJsonComment(Integer.valueOf(1), "a", "c", null).value());

        LadderJsonComment parsed = new Gson().fromJson("{\"idx\":1,\"address\":\"a\",\"comment\":\"c\"}",
                LadderJsonComment.class);
        assertEquals(Integer.valueOf(1), parsed.idx());
        assertEquals("a", parsed.address());
        assertEquals("c", parsed.comment());
        assertNull(parsed.value());

        LadderJsonComment valued = new Gson().fromJson("{\"idx\":1,\"address\":\"a\",\"comment\":\"c\",\"value\":5.0}",
                LadderJsonComment.class);
        assertEquals(Double.valueOf(5.0), valued.value());
    }

    @Test
    void blockDefaultsFromLadderGridInitialValues() {
        LadderJsonBlock block = new LadderJsonBlock(Integer.valueOf(2), Integer.valueOf(3));

        assertEquals(Integer.valueOf(2), block.getColumnIndex());
        assertEquals(Integer.valueOf(3), block.getRowIndex());
        assertEquals("EMPTY", block.getBlock());
        assertFalse(block.isVertical());
        assertFalse(block.isVerticalOr());
        assertEquals("", block.getAddress());
        assertNull(block.getComment());
        assertNull(block.getBlockFunctions());
        assertNull(block.getBlockScript());
    }

    @Test
    void blockFunctionConversionStopsAtFirstUnusableEntry() {
        LadderGrid.BlockFunction number = new LadderGrid.BlockFunction();
        number.setNumber(true);
        number.setRadix(16);
        number.setValue(256.0);

        LadderGrid.BlockFunction address = new LadderGrid.BlockFunction();
        address.setAddress("X1");

        LadderGrid.BlockFunction empty = new LadderGrid.BlockFunction();
        LadderGrid.BlockFunction afterBreak = new LadderGrid.BlockFunction();
        afterBreak.setAddress("ignored");

        List<LadderGrid.BlockFunction> functions = new ArrayList<>();
        functions.add(number);
        functions.add(address);
        functions.add(empty);
        functions.add(afterBreak);

        LadderJsonBlock block = new LadderJsonBlock(Integer.valueOf(0), Integer.valueOf(0), "LD",
                Boolean.TRUE, Boolean.FALSE, "A", "comment", functions, "script");

        assertEquals("LD", block.getBlock());
        assertTrue(block.isVertical());
        assertFalse(block.isVerticalOr());
        assertEquals("A", block.getAddress());
        assertEquals("comment", block.getComment());
        assertEquals("script", block.getBlockScript());

        List<LadderJsonBlock.JsonBlockFunction> converted = block.getBlockFunctions();
        assertEquals(2, converted.size());
        assertNull(converted.get(0).address());
        assertEquals(Double.valueOf(256.0), converted.get(0).value());
        assertEquals(Integer.valueOf(16), converted.get(0).radix());
        assertEquals("X1", converted.get(1).address());
        assertNull(converted.get(1).value());
        assertNull(converted.get(1).radix());
    }

    @Test
    void blockFunctionNumberWithoutRadixStopsConversion() {
        LadderGrid.BlockFunction numberDefaultRadix = new LadderGrid.BlockFunction();
        numberDefaultRadix.setNumber(true);
        numberDefaultRadix.setValue(9.0);

        LadderGrid.BlockFunction withAddress = new LadderGrid.BlockFunction();
        withAddress.setAddress("Y2");

        List<LadderGrid.BlockFunction> functions = new ArrayList<>();
        functions.add(withAddress);

        LadderJsonBlock block = new LadderJsonBlock(Integer.valueOf(0), Integer.valueOf(0), "OUT",
                Boolean.FALSE, Boolean.FALSE, null, null, functions, null);

        List<LadderJsonBlock.JsonBlockFunction> converted = block.getBlockFunctions();
        assertEquals(1, converted.size());
        assertEquals("Y2", converted.get(0).address());

        functions = new ArrayList<>();
        functions.add(numberDefaultRadix);
        block = new LadderJsonBlock(Integer.valueOf(0), Integer.valueOf(0), "OUT",
                Boolean.FALSE, Boolean.FALSE, null, null, functions, null);
        assertTrue(block.getBlockFunctions().isEmpty());
    }

    @Test
    void ladderBlocksIgnoreNullAndSortByColumnRowKey() {
        LadderJsonLadder ladder = new LadderJsonLadder(Integer.valueOf(1), "main", Integer.valueOf(3), Integer.valueOf(2));

        ladder.addBlock(null);
        assertNull(ladder.getBlocks());

        LadderJsonBlock late = new LadderJsonBlock(Integer.valueOf(1), Integer.valueOf(1));
        LadderJsonBlock early = new LadderJsonBlock(Integer.valueOf(2), Integer.valueOf(0));
        LadderJsonBlock middle = new LadderJsonBlock(Integer.valueOf(0), Integer.valueOf(1));

        ladder.addBlock(late);
        ladder.addBlock(early);
        ladder.addBlock(middle);
        ladder.sortBlocks(3, 0);

        assertEquals(3, ladder.getBlocks().size());
        assertSame(early, ladder.getBlocks().get(0));
        assertSame(middle, ladder.getBlocks().get(1));
        assertSame(late, ladder.getBlocks().get(2));
    }

    @Test
    void ladderConstructorVariants() {
        LadderJsonLadder single = new LadderJsonLadder(Integer.valueOf(7));
        assertEquals(Integer.valueOf(7), single.getIdx());
        assertNull(single.getName());

        LadderJsonLadder named = new LadderJsonLadder(Integer.valueOf(7), "name");
        assertEquals("name", named.getName());

        LadderJsonLadder indexes = new LadderJsonLadder(Integer.valueOf(7), Integer.valueOf(1), Integer.valueOf(2));
        assertEquals(Integer.valueOf(1), indexes.getColumnIndex());
        assertEquals(Integer.valueOf(2), indexes.getRowIndex());

        LadderJsonLadder addressed = new LadderJsonLadder(Integer.valueOf(7), "%IX1.0", "comment");
        assertEquals("%IX1.0", addressed.getAddress());
        assertEquals("comment", addressed.getComment());
    }

    @Test
    void newPlcInstructionEnumNamesAndCommandsRoundTripThroughJson() {
        Gson gson = new Gson();
        LadderBlock[] newBlocks = {
                LadderBlock.ALTERNATE,
                LadderBlock.INCREMENT,
                LadderBlock.DECREMENT,
                LadderBlock.MODULO,
                LadderBlock.MINIMUM,
                LadderBlock.MAXIMUM,
                LadderBlock.ABSOLUTE,
                LadderBlock.TIMER_OFF,
                LadderBlock.TIMER_RETENTIVE
        };
        for (LadderBlock block : newBlocks) {
            LadderJsonBlock jsonBlock = new LadderJsonBlock(Integer.valueOf(3), Integer.valueOf(1),
                    block.toString(), Boolean.FALSE, Boolean.FALSE, "D0", null, null, null);
            String serialized = gson.toJson(jsonBlock);
            LadderJsonBlock restored = gson.fromJson(serialized, LadderJsonBlock.class);
            assertEquals(block, LadderBlock.valueOf(restored.getBlock()));
            assertEquals(block, LadderBlock.get(block.toCommand()));
        }
    }

    @Test
    void threeOperandAndAddresslessBlocksRoundTripAndLegacyTwoOpJsonRemainsReadable() {
        Gson gson = new Gson();

        // 3-operand SELECT block
        LadderGrid.BlockFunction selFn = new LadderGrid.BlockFunction();
        selFn.setAddress("X0");
        LadderGrid.BlockFunction in0Fn = new LadderGrid.BlockFunction();
        in0Fn.setNumber(true);
        in0Fn.setValue(10.0);
        in0Fn.setRadix(LadderNumber.RADIX_DECIMAL);
        LadderGrid.BlockFunction in1Fn = new LadderGrid.BlockFunction();
        in1Fn.setAddress("D2");

        LadderJsonBlock selBlock = new LadderJsonBlock(Integer.valueOf(2), Integer.valueOf(1),
                LadderBlock.SELECT.toString(), Boolean.FALSE, Boolean.FALSE,
                "D0", null, List.of(selFn, in0Fn, in1Fn), null);
        String selJson = gson.toJson(selBlock);
        LadderJsonBlock selRestored = gson.fromJson(selJson, LadderJsonBlock.class);
        assertEquals(LadderBlock.SELECT.toString(), selRestored.getBlock());
        assertEquals("D0", selRestored.getAddress());
        assertEquals(3, selRestored.getBlockFunctions().size());
        assertEquals("X0", selRestored.getBlockFunctions().get(0).address());
        assertEquals(Double.valueOf(10.0), selRestored.getBlockFunctions().get(1).value());
        assertEquals("D2", selRestored.getBlockFunctions().get(2).address());

        // Addressless blocks (INV, END, NOP)
        for (LadderBlock block : new LadderBlock[] { LadderBlock.LOGIC_INVERT, LadderBlock.END, LadderBlock.NOP }) {
            LadderJsonBlock addrless = new LadderJsonBlock(Integer.valueOf(1), Integer.valueOf(1),
                    block.toString(), Boolean.FALSE, Boolean.FALSE, null, null, null, null);
            LadderJsonBlock restored = gson.fromJson(gson.toJson(addrless), LadderJsonBlock.class);
            assertEquals(block, LadderBlock.valueOf(restored.getBlock()));
            assertNull(restored.getAddress());
        }

        // Legacy 2-operand JSON block remains readable
        String legacyJson = "{\"columnIndex\":2,\"rowIndex\":1,\"block\":\"ADDITION\",\"address\":\"D0\","
                + "\"blockFunctions\":[{\"address\":\"D1\"},{\"number\":true,\"value\":5.0,\"radix\":10}]}";
        LadderJsonBlock legacyRestored = gson.fromJson(legacyJson, LadderJsonBlock.class);
        assertEquals(LadderBlock.ADDITION.toString(), legacyRestored.getBlock());
        assertEquals(2, legacyRestored.getBlockFunctions().size());
        assertEquals("D1", legacyRestored.getBlockFunctions().get(0).address());
        assertEquals(Double.valueOf(5.0), legacyRestored.getBlockFunctions().get(1).value());
    }
}
