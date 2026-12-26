package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Ladder}. The blocks which write an io are put in the list of the
 * blocks run by the cycle with {@link Ladder#setOutGrids}, so that the cycle of the ladder
 * is answered without the javafx controls used to connect it.
 */
class LadderTest {

    /**
     * one millisecond of the ladder cycle : the cycle time is used in nanoseconds by the
     * timer blocks of a ladder
     */
    private static final long CYCLE_TIME = 1000000L;

    /**
     * io map as the application builds it : the first index holds the global addresses,
     * an other index holds the addresses local to a ladder
     *
     * @param addresses addresses registered in the global io map
     * @return the io map
     */
    private static CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap(String... addresses) {
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap = new CopyOnWriteArrayList<>();

        ioMap.add(new ConcurrentHashMap<>());
        ioMap.add(new ConcurrentHashMap<>());
        for (String address : addresses) {
            ioMap.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).put(address, new LadderIo(address));
        }
        return ioMap;
    }

    /**
     * block which writes an io : the connect number one makes it the begin of a route, so
     * the cycle runs it without an other block
     *
     * @param column
     * @param row
     * @param block
     * @param address
     * @return the block of the ladder
     */
    private static LadderGrid outGrid(int column, int row, LadderBlock block, String address) {
        LadderGrid grid = new LadderGrid(column, row);

        grid.setBlock(block);
        grid.setAddress(address);
        grid.setInConnectNumber(1);
        return grid;
    }

    /**
     * @param grids
     * @return the list of the blocks run by the cycle
     */
    private static List<LadderGrid> grids(LadderGrid... grids) {
        List<LadderGrid> list = new ArrayList<>();

        for (LadderGrid grid : grids) {
            list.add(grid);
        }
        return list;
    }

    @Test
    void outBlockSetsTheValueOfItsIo() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid out = outGrid(1, 1, LadderBlock.OUT, "OUT");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("OUT");

        ladder.addLadderGrid(out);
        ladder.setOutGrids(grids(out));
        ladder.run(map, CYCLE_TIME);

        assertEquals(1.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("OUT").getValue());
        assertTrue(map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("OUT").isLd());
    }

    @Test
    void blockWithoutItsIoIsIgnored() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid out = outGrid(1, 1, LadderBlock.OUT, "OUT");
        LadderGrid missing = outGrid(2, 1, LadderBlock.OUT, "MISSING");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("OUT");

        ladder.addLadderGrid(out);
        ladder.addLadderGrid(missing);
        ladder.setOutGrids(grids(missing, out));
        // the io of the second block is not registered : the cycle answers the other
        // blocks of the ladder and no io is added by the cycle
        ladder.run(map, CYCLE_TIME);
        ladder.run(map, CYCLE_TIME);

        assertEquals(1.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("OUT").getValue());
        assertFalse(map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).containsKey("MISSING"));
    }

    @Test
    void blockWithANumberAsItsAddressIsIgnored() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid number = outGrid(1, 1, LadderBlock.OUT, "1.5");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("OUT");

        ladder.addLadderGrid(number);
        ladder.setOutGrids(grids(number));
        ladder.run(map, CYCLE_TIME);

        // a number is not an address of the io map : the block is reported and ignored
        assertFalse(map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).containsKey("1.5"));
    }

    @Test
    void blockWithoutTheIoOfItsFunctionIsIgnored() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid addition = outGrid(1, 1, LadderBlock.ADDITION, "SUM");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("SUM");

        addition.getBlockFunctions()[0].setAddress("MISSING");
        addition.getBlockFunctions()[1].setNumber(true);
        addition.getBlockFunctions()[1].setValue(2.0);
        ladder.addLadderGrid(addition);
        ladder.setOutGrids(grids(addition));
        ladder.run(map, CYCLE_TIME);

        // the function of the block has no io : the addition is not run
        assertEquals(0.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SUM").getValue());
    }

    @Test
    void additionWithRegisteredFunctionsSetsItsIo() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid addition = outGrid(1, 1, LadderBlock.ADDITION, "SUM");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("SUM", "A");

        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("A").setValue(3.0);
        addition.getBlockFunctions()[0].setAddress("A");
        addition.getBlockFunctions()[1].setNumber(true);
        addition.getBlockFunctions()[1].setValue(2.0);
        ladder.addLadderGrid(addition);
        ladder.setOutGrids(grids(addition));
        ladder.run(map, CYCLE_TIME);

        assertEquals(5.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SUM").getValue());
    }

    /**
     * the two functions of the block are written as numbers : no io is read by the cycle
     */
    @Test
    void additionWithTwoNumberFunctionsSetsItsIo() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid addition = outGrid(1, 1, LadderBlock.ADDITION, "SUM");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("SUM");

        addition.getBlockFunctions()[0].setNumber(true);
        addition.getBlockFunctions()[0].setValue(3.0);
        addition.getBlockFunctions()[1].setNumber(true);
        addition.getBlockFunctions()[1].setValue(2.0);
        ladder.addLadderGrid(addition);
        ladder.setOutGrids(grids(addition));
        ladder.run(map, CYCLE_TIME);

        assertEquals(5.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SUM").getValue());
    }

    /**
     * the two functions of the block are addresses : the cycle reads the two io of the
     * global addresses of the application
     */
    @Test
    void additionWithTwoIoFunctionsSetsItsIo() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid addition = outGrid(1, 1, LadderBlock.ADDITION, "SUM");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("SUM", "A", "B");

        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("A").setValue(3.0);
        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("B").setValue(2.0);
        addition.getBlockFunctions()[0].setAddress("A");
        addition.getBlockFunctions()[1].setAddress("B");
        ladder.addLadderGrid(addition);
        ladder.setOutGrids(grids(addition));
        ladder.run(map, CYCLE_TIME);

        assertEquals(5.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SUM").getValue());
    }

    /**
     * the io of the second function is local to the ladder : the cycle reads the io map of
     * the ladder for that function and the global io map for the address of the block
     */
    @Test
    void additionWithALocalIoFunctionSetsItsIo() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid addition = outGrid(1, 1, LadderBlock.ADDITION, "SUM");
        String local = LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX + "A";
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("SUM");

        map.get(1).put(local, new LadderIo(local));
        map.get(1).get(local).setValue(3.0);
        addition.getBlockFunctions()[0].setNumber(true);
        addition.getBlockFunctions()[0].setValue(2.0);
        addition.getBlockFunctions()[1].setAddress(local);
        ladder.addLadderGrid(addition);
        ladder.setOutGrids(grids(addition));
        ladder.run(map, CYCLE_TIME);

        assertEquals(5.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SUM").getValue());
    }

    /**
     * a bit block cuts the values of its two functions to their integer part and combines
     * them, whatever the notation of the functions
     */
    @Test
    void bitBlockCombinesItsFunctions() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid and = outGrid(1, 1, LadderBlock.AND_BITS, "AND");
        LadderGrid xor = outGrid(2, 1, LadderBlock.XOR_BITS, "XOR");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("AND", "XOR", "MASK");

        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("MASK").setValue(3.0);
        and.getBlockFunctions()[0].setNumber(true);
        and.getBlockFunctions()[0].setValue(15.0);
        and.getBlockFunctions()[1].setAddress("MASK");
        xor.getBlockFunctions()[0].setNumber(true);
        xor.getBlockFunctions()[0].setValue(15.0);
        xor.getBlockFunctions()[1].setNumber(true);
        xor.getBlockFunctions()[1].setValue(3.0);
        ladder.addLadderGrid(and);
        ladder.addLadderGrid(xor);
        ladder.setOutGrids(grids(and, xor));
        ladder.run(map, CYCLE_TIME);

        assertEquals(3.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("AND").getValue());
        assertEquals(12.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("XOR").getValue());
    }

    /**
     * the shift blocks shift the integer value of their first function by the second one,
     * and the not block inverts the integer value of its function
     */
    @Test
    void shiftAndNotBlocksCalculateTheirIo() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid shift = outGrid(1, 1, LadderBlock.SHIFT_LEFT_BITS, "SFL");
        LadderGrid not = outGrid(2, 1, LadderBlock.NOT_BITS, "NOT");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("SFL", "NOT");

        shift.getBlockFunctions()[0].setNumber(true);
        shift.getBlockFunctions()[0].setValue(1.0);
        shift.getBlockFunctions()[1].setNumber(true);
        shift.getBlockFunctions()[1].setValue(4.0);
        not.getBlockFunctions()[0].setNumber(true);
        not.getBlockFunctions()[0].setValue(0.0);
        ladder.addLadderGrid(shift);
        ladder.addLadderGrid(not);
        ladder.setOutGrids(grids(shift, not));
        ladder.run(map, CYCLE_TIME);

        assertEquals(16.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SFL").getValue());
        assertEquals(-1.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("NOT").getValue());
    }

    @Test
    void blockWithEmptyFunctionAddressIsIgnoredWithoutException() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid move = outGrid(1, 1, LadderBlock.MOVE, "DST");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("DST");

        // functions[0] is not a number and has the initial empty address
        ladder.addLadderGrid(move);
        ladder.setOutGrids(grids(move));
        assertDoesNotThrow(() -> ladder.run(map, CYCLE_TIME));
        assertEquals(0.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("DST").getValue());
    }

    @Test
    void findGridReturnsMatchingGridInConstantTime() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 4; col++) {
                ladder.addLadderGrid(new LadderGrid(col, row));
            }
        }

        LadderGrid found = ladder.findGrid(2, 1);
        assertNotNull(found);
        assertEquals(2, found.getColumnIndex());
        assertEquals(1, found.getRowIndex());
        assertNull(ladder.findGrid(4, 1));
        assertNull(ladder.findGrid(-1, 0));
    }

    private static Ladder newGridLadder(int idx, int column, int row) {
        Ladder ladder = new Ladder(idx, "ladder" + idx, column, row);
        for (int r = 0; r < row; r++) {
            for (int c = 0; c < column; c++) {
                ladder.addLadderGrid(new LadderGrid(c, r));
            }
        }
        ladder.connectGrids();
        return ladder;
    }

    @Test
    void connectLadderRegistersNotBitsOperandAndRuns() {
        Ladder ladder = newGridLadder(1, 3, 2);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        LadderGrid load = ladder.findGrid(1, 1);
        load.setBlock(LadderBlock.LOAD);
        load.setAddress("EN");

        LadderGrid not = ladder.findGrid(2, 1);
        not.setBlock(LadderBlock.NOT_BITS);
        not.setAddress("OUT");
        not.getBlockFunctions()[0].setAddress("SRC");

        assertTrue(ladder.connectLadder(map, null));
        assertTrue(map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).containsKey("EN"));
        assertTrue(map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).containsKey("OUT"));
        assertTrue(map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).containsKey("SRC"));

        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("EN").setValue(1.0);
        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SRC").setValue(0.0);
        ladder.run(map, CYCLE_TIME);

        assertEquals(-1.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("OUT").getValue());
    }

    @Test
    void connectLadderRegistersMixedLocalAndGlobalFunctionsWithoutCarryOver() {
        Ladder ladder = newGridLadder(1, 3, 2);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();
        String localArg = LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX + "localA";

        LadderGrid load = ladder.findGrid(1, 1);
        load.setBlock(LadderBlock.LOAD);
        load.setAddress("EN");

        LadderGrid add = ladder.findGrid(2, 1);
        add.setBlock(LadderBlock.ADDITION);
        add.setAddress("SUM");
        add.getBlockFunctions()[0].setAddress(localArg);
        add.getBlockFunctions()[1].setAddress("globalB");

        assertTrue(ladder.connectLadder(map, null));
        assertTrue(map.get(1).containsKey(localArg));
        assertFalse(map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).containsKey(localArg));
        assertTrue(map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).containsKey("globalB"));
        assertFalse(map.get(1).containsKey("globalB"));

        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("EN").setValue(1.0);
        map.get(1).get(localArg).setValue(4.0);
        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("globalB").setValue(6.0);
        ladder.run(map, CYCLE_TIME);

        assertEquals(10.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SUM").getValue());
    }

    @Test
    void blockWithEmptyAddressIsIgnoredWithoutException() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid emptyAddr = outGrid(1, 1, LadderBlock.OUT, "");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        ladder.addLadderGrid(emptyAddr);
        ladder.setOutGrids(grids(emptyAddr));
        assertDoesNotThrow(() -> ladder.run(map, CYCLE_TIME));
    }

    @Test
    void cyclicContactGraphCompletesWithoutStackOverflow() {
        Ladder ladder = newGridLadder(1, 5, 4);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 1).setAddress("A");
        ladder.findGrid(2, 1).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(2, 1).setVerticalOr(true);
        ladder.findGrid(3, 1).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(3, 1).setVerticalOr(true);
        ladder.findGrid(3, 2).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(3, 2).setVerticalOr(true);
        ladder.findGrid(3, 3).setBlock(LadderBlock.LOAD);
        ladder.findGrid(3, 3).setAddress("D");
        ladder.findGrid(4, 3).setBlock(LadderBlock.OUT);
        ladder.findGrid(4, 3).setAddress("Y");

        ladder.findGrid(2, 2).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(1, 2).setBlock(LadderBlock.CONNECT_LINE);
        ladder.findGrid(1, 2).setVerticalOr(true);
        ladder.findGrid(1, 3).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 3).setAddress("B");
        ladder.findGrid(2, 3).setBlock(LadderBlock.LOAD);
        ladder.findGrid(2, 3).setAddress("C");

        assertFalse(ladder.connectLadder(map, null));

        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("A").setValue(0.0);
        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("B").setValue(1.0);
        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("C").setValue(1.0);
        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("D").setValue(1.0);

        assertDoesNotThrow(() -> ladder.run(map, CYCLE_TIME));
        assertEquals(0.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("Y").getValue());
    }

    @Test
    void divisionByZeroSetsZeroAndDoesNotThrow() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid div = outGrid(1, 1, LadderBlock.DIVISION, "QUOT");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("QUOT", "DIV");

        div.getBlockFunctions()[0].setNumber(true);
        div.getBlockFunctions()[0].setValue(10.0);
        div.getBlockFunctions()[1].setAddress("DIV");
        ladder.addLadderGrid(div);
        ladder.setOutGrids(grids(div));

        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("DIV").setValue(0.0);
        assertDoesNotThrow(() -> ladder.run(map, CYCLE_TIME));
        assertEquals(0.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("QUOT").getValue());

        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("DIV").setValue(Double.NaN);
        assertDoesNotThrow(() -> ladder.run(map, CYCLE_TIME));
        assertEquals(0.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("QUOT").getValue());
    }

    @Test
    void shiftBitsHandlesOutOfRangeShiftCountsSafely() {
        Ladder ladder = new Ladder(1, "ladder", 4, 4);
        LadderGrid shl = outGrid(1, 1, LadderBlock.SHIFT_LEFT_BITS, "SFL");
        LadderGrid shr = outGrid(2, 1, LadderBlock.SHIFT_RIGHT_BITS, "SFR");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("SFL", "SFR", "SRC", "SHIFT");

        shl.getBlockFunctions()[0].setNumber(true);
        shl.getBlockFunctions()[0].setValue(1.0);
        shl.getBlockFunctions()[1].setAddress("SHIFT");

        shr.getBlockFunctions()[0].setAddress("SRC");
        shr.getBlockFunctions()[1].setAddress("SHIFT");

        ladder.addLadderGrid(shl);
        ladder.addLadderGrid(shr);
        ladder.setOutGrids(grids(shl, shr));

        LadderIo src = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SRC");
        LadderIo shift = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SHIFT");
        LadderIo sfl = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SFL");
        LadderIo sfr = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("SFR");

        src.setValue(16.0);
        shift.setValue(64.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(0.0, sfl.getValue());
        assertEquals(0.0, sfr.getValue());

        src.setValue(-16.0);
        shift.setValue(64.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(-1.0, sfr.getValue());

        src.setValue(16.0);
        shift.setValue(-1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(0.0, sfl.getValue());
        assertEquals(0.0, sfr.getValue());

        src.setValue(16.0);
        shift.setValue(3.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(8.0, sfl.getValue());
        assertEquals(2.0, sfr.getValue());
    }

    @Test
    void setFollowedByInactiveResetPreservesRisingEdge() {
        Ladder ladder = newGridLadder(1, 3, 3);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 1).setAddress("EN");
        ladder.findGrid(2, 1).setBlock(LadderBlock.SET);
        ladder.findGrid(2, 1).setAddress("M0");

        ladder.findGrid(1, 2).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 2).setAddress("RST");
        ladder.findGrid(2, 2).setBlock(LadderBlock.RESET);
        ladder.findGrid(2, 2).setAddress("M0");

        assertTrue(ladder.connectLadder(map, null));

        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("EN").setValue(1.0);
        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("RST").setValue(0.0);
        ladder.run(map, CYCLE_TIME);

        LadderIo m0 = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("M0");
        assertTrue(m0.isLd());
        assertTrue(m0.isLdRising());
    }

    @Test
    void scriptBlockRespectsScriptEnableFlag() {
        Ladder ladder = new Ladder(1, "ladder", 4, 3);
        LadderGrid scriptGrid = outGrid(1, 1, LadderBlock.SCRIPT, "S0");
        scriptGrid.setBlockScript("x = 1;");

        List<String> calls = new ArrayList<>();
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();
        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).put("S0", new LadderIo("S0") {
            @Override
            public boolean setScript(String script) {
                calls.add(script);
                return true;
            }
        });

        ladder.addLadderGrid(scriptGrid);
        ladder.setOutGrids(grids(scriptGrid));

        ladder.run(map, CYCLE_TIME, false);
        assertTrue(calls.isEmpty());

        ladder.run(map, CYCLE_TIME, true);
        assertEquals(List.of("x = 1;"), calls);
    }

    @Test
    void errorListenerReceivesConnectAndRuntimeErrorsAcrossCopy() {
        List<String> errors = new ArrayList<>();
        Ladder original = newGridLadder(1, 3, 2);
        original.setErrorListener(errors::add);

        // Numeric address triggers numeric address / connection error
        original.findGrid(1, 1).setBlock(LadderBlock.OUT);
        original.findGrid(1, 1).setAddress("123");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();
        assertFalse(original.connectLadder(map, null));
        assertFalse(errors.isEmpty());

        // Copy retains errorListener and receives missing IO & div-by-zero runtime errors
        errors.clear();
        Ladder copied = original.copy();
        copied.findGrid(1, 1).setBlock(LadderBlock.OUT);
        copied.findGrid(1, 1).setAddress("UNREGISTERED");
        copied.setOutGrids(grids(copied.findGrid(1, 1)));
        copied.run(map, CYCLE_TIME);
        assertTrue(errors.stream().anyMatch(msg -> msg.contains("UNREGISTERED")));

        errors.clear();
        Ladder divLadder = new Ladder(1, "divLadder", 3, 2);
        divLadder.setErrorListener(errors::add);
        LadderGrid div = outGrid(1, 1, LadderBlock.DIVISION, "Q");
        div.getBlockFunctions()[0].setNumber(true);
        div.getBlockFunctions()[0].setValue(10.0);
        div.getBlockFunctions()[1].setNumber(true);
        div.getBlockFunctions()[1].setValue(0.0);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> divMap = ioMap("Q");
        divLadder.addLadderGrid(div);
        divLadder.setOutGrids(grids(div));
        divLadder.run(divMap, CYCLE_TIME);
        assertTrue(errors.stream().anyMatch(msg -> msg.contains("divLadder")));
    }

    @Test
    void counterCountsEveryScanClampsAtPresetAndResetsWithResetBlock() {
        Ladder ladder = newGridLadder(1, 3, 4);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        // Rung 1: LD X0 -> CNT C0 3
        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 1).setAddress("X0");
        LadderGrid cnt = ladder.findGrid(2, 1);
        cnt.setBlock(LadderBlock.COUNTER);
        cnt.setAddress("C0");
        cnt.getBlockFunctions()[0].setNumber(true);
        cnt.getBlockFunctions()[0].setValue(3.0);
        cnt.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);

        // Rung 2: LD X1 -> RES C0
        ladder.findGrid(1, 2).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 2).setAddress("X1");
        ladder.findGrid(2, 2).setBlock(LadderBlock.RESET);
        ladder.findGrid(2, 2).setAddress("C0");

        // Rung 3: LD X2 -> /CNT C1 3
        ladder.findGrid(1, 3).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 3).setAddress("X2");
        LadderGrid cntNot = ladder.findGrid(2, 3);
        cntNot.setBlock(LadderBlock.COUNTER_NOT);
        cntNot.setAddress("C1");
        cntNot.getBlockFunctions()[0].setNumber(true);
        cntNot.getBlockFunctions()[0].setValue(3.0);
        cntNot.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);

        assertTrue(ladder.connectLadder(map, null));

        ConcurrentHashMap<String, LadderIo> globals = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);
        LadderIo x0 = globals.get("X0");
        LadderIo x1 = globals.get("X1");
        LadderIo x2 = globals.get("X2");
        LadderIo c0 = globals.get("C0");
        LadderIo c1 = globals.get("C1");

        // 1. Scan 1 with X0=1 -> count 1
        x0.setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(1.0, c0.getCumulativeValue(), 1e-6);
        assertFalse(c0.isLd());

        // 2. X0=0 holds current count
        x0.setValue(0.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(1.0, c0.getCumulativeValue(), 1e-6);
        assertFalse(c0.isLd());

        // 3. Scan 2 and 3 with X0=1 reach preset 3 and turn C0 ON; extra scans clamp at 3
        x0.setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(2.0, c0.getCumulativeValue(), 1e-6);
        assertFalse(c0.isLd());

        ladder.run(map, CYCLE_TIME);
        assertEquals(3.0, c0.getCumulativeValue(), 1e-6);
        assertTrue(c0.isLd());
        assertEquals(1.0, c0.getValue(), 1e-6);

        ladder.run(map, CYCLE_TIME);
        assertEquals(3.0, c0.getCumulativeValue(), 1e-6);
        assertTrue(c0.isLd());

        // 4. RES C0 resets C0 to 0 while X0=0
        x0.setValue(0.0);
        x1.setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(0.0, c0.getCumulativeValue(), 1e-6);
        assertFalse(c0.isLd());

        // 5. /CNT C1 3 counts per scan while X2=1: ON for counts 1..2, OFF at 3 and clamped at 3
        x2.setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(1.0, c1.getCumulativeValue(), 1e-6);
        assertTrue(c1.isLd());

        ladder.run(map, CYCLE_TIME);
        assertEquals(2.0, c1.getCumulativeValue(), 1e-6);
        assertTrue(c1.isLd());

        ladder.run(map, CYCLE_TIME);
        ladder.run(map, CYCLE_TIME);
        assertEquals(3.0, c1.getCumulativeValue(), 1e-6);
        assertFalse(c1.isLd());
        assertEquals(0.0, c1.getValue(), 1e-6);
    }

    @Test
    void risingEdgeCounterResetByDirectSetValueZeroRequiresFullPresetAgain() {
        Ladder ladder = newGridLadder(1, 3, 2);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        // @LD X0 -> CNT C0 3
        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD_RISING);
        ladder.findGrid(1, 1).setAddress("X0");
        LadderGrid cnt = ladder.findGrid(2, 1);
        cnt.setBlock(LadderBlock.COUNTER);
        cnt.setAddress("C0");
        cnt.getBlockFunctions()[0].setNumber(true);
        cnt.getBlockFunctions()[0].setValue(3.0);
        cnt.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);

        assertTrue(ladder.connectLadder(map, null));

        ConcurrentHashMap<String, LadderIo> globals = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);
        LadderIo x0 = globals.get("X0");
        LadderIo c0 = globals.get("C0");

        // Send 3 rising edges to complete C0 (cv=3, value=1)
        for (int i = 0; i < 3; i++) {
            x0.setValue(1.0);
            ladder.run(map, CYCLE_TIME);
            x0.setValue(0.0);
            ladder.run(map, CYCLE_TIME);
        }
        assertEquals(3.0, c0.getCumulativeValue(), 1e-6);
        assertTrue(c0.isLd());
        assertEquals(1.0, c0.getValue(), 1e-6);

        // Reset C0 via setValue(0.0) (double-click / F8 / IO table edit)
        assertEquals(0.0, Ladders.nextToggleValue(LadderBlock.COUNTER, c0), 1e-6);
        c0.setValue(0.0);
        assertEquals(0.0, c0.getCumulativeValue(), 1e-6);
        assertFalse(c0.isLd());

        // Single edge after reset must count to 1 (NOT jump immediately to preset 3 / output 1!)
        x0.setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(1.0, c0.getCumulativeValue(), 1e-6);
        assertFalse(c0.isLd());
        assertEquals(0.0, c0.getValue(), 1e-6);

        // Two more edges reach preset 3
        x0.setValue(0.0);
        ladder.run(map, CYCLE_TIME);
        x0.setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(2.0, c0.getCumulativeValue(), 1e-6);
        assertFalse(c0.isLd());

        x0.setValue(0.0);
        ladder.run(map, CYCLE_TIME);
        x0.setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(3.0, c0.getCumulativeValue(), 1e-6);
        assertTrue(c0.isLd());
    }

    @Test
    void newPlcInstructionsExecuteAndHoldStateProperly() {
        Ladder ladder = newGridLadder(1, 3, 10);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        // Row 1: @LD X0 -> ALT Y0
        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD_RISING);
        ladder.findGrid(1, 1).setAddress("X0");
        ladder.findGrid(2, 1).setBlock(LadderBlock.ALTERNATE);
        ladder.findGrid(2, 1).setAddress("Y0");

        // Row 2: @LD X1 -> INC D0
        ladder.findGrid(1, 2).setBlock(LadderBlock.LOAD_RISING);
        ladder.findGrid(1, 2).setAddress("X1");
        ladder.findGrid(2, 2).setBlock(LadderBlock.INCREMENT);
        ladder.findGrid(2, 2).setAddress("D0");

        // Row 3: @LD X2 -> DEC D0
        ladder.findGrid(1, 3).setBlock(LadderBlock.LOAD_RISING);
        ladder.findGrid(1, 3).setAddress("X2");
        ladder.findGrid(2, 3).setBlock(LadderBlock.DECREMENT);
        ladder.findGrid(2, 3).setAddress("D0");

        // Row 4: LD X3 -> MOD D1 D2 D3
        ladder.findGrid(1, 4).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 4).setAddress("X3");
        LadderGrid mod = ladder.findGrid(2, 4);
        mod.setBlock(LadderBlock.MODULO);
        mod.setAddress("D1");
        mod.getBlockFunctions()[0].setAddress("D2");
        mod.getBlockFunctions()[1].setAddress("D3");

        // Row 5: LD X3 -> MIN D4 D2 D3
        ladder.findGrid(1, 5).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 5).setAddress("X3");
        LadderGrid min = ladder.findGrid(2, 5);
        min.setBlock(LadderBlock.MINIMUM);
        min.setAddress("D4");
        min.getBlockFunctions()[0].setAddress("D2");
        min.getBlockFunctions()[1].setAddress("D3");

        // Row 6: LD X3 -> MAX D5 D2 D3
        ladder.findGrid(1, 6).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 6).setAddress("X3");
        LadderGrid max = ladder.findGrid(2, 6);
        max.setBlock(LadderBlock.MAXIMUM);
        max.setAddress("D5");
        max.getBlockFunctions()[0].setAddress("D2");
        max.getBlockFunctions()[1].setAddress("D3");

        // Row 7: LD X3 -> ABS D6 D7
        ladder.findGrid(1, 7).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 7).setAddress("X3");
        LadderGrid abs = ladder.findGrid(2, 7);
        abs.setBlock(LadderBlock.ABSOLUTE);
        abs.setAddress("D6");
        abs.getBlockFunctions()[0].setAddress("D7");

        // Row 8: LD X4 -> TOF T0 3
        ladder.findGrid(1, 8).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 8).setAddress("X4");
        LadderGrid tof = ladder.findGrid(2, 8);
        tof.setBlock(LadderBlock.TIMER_OFF);
        tof.setAddress("T0");
        tof.getBlockFunctions()[0].setNumber(true);
        tof.getBlockFunctions()[0].setValue(3.0);
        tof.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);

        // Row 9: LD X5 -> RTO T1 3
        ladder.findGrid(1, 9).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 9).setAddress("X5");
        LadderGrid rto = ladder.findGrid(2, 9);
        rto.setBlock(LadderBlock.TIMER_RETENTIVE);
        rto.setAddress("T1");
        rto.getBlockFunctions()[0].setNumber(true);
        rto.getBlockFunctions()[0].setValue(3.0);
        rto.getBlockFunctions()[0].setRadix(LadderNumber.RADIX_DECIMAL);

        assertTrue(ladder.connectLadder(map, null));

        ConcurrentHashMap<String, LadderIo> globals = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);
        globals.get("D2").setValue(10.0);
        globals.get("D3").setValue(3.0);
        globals.get("D7").setValue(-42.5);
        globals.get("X0").setValue(1.0);
        globals.get("X1").setValue(1.0);
        globals.get("X3").setValue(1.0);
        globals.get("X4").setValue(1.0);
        globals.get("X5").setValue(1.0);

        // Scan 1: X0 rises (ALT -> Y0=1), X1 rises (INC -> D0=1), X3 ON, X4 ON (TOF ON), X5 ON (RTO 1ms)
        ladder.run(map, CYCLE_TIME);
        globals.get("X0").checkEdge();
        globals.get("X1").checkEdge();
        globals.get("X2").checkEdge();
        assertEquals(1.0, globals.get("Y0").getValue(), 1e-6);
        assertEquals(1.0, globals.get("D0").getValue(), 1e-6);
        assertEquals(1.0, globals.get("D1").getValue(), 1e-6);
        assertEquals(3.0, globals.get("D4").getValue(), 1e-6);
        assertEquals(10.0, globals.get("D5").getValue(), 1e-6);
        assertEquals(42.5, globals.get("D6").getValue(), 1e-6);
        assertTrue(globals.get("T0").isLd());
        assertEquals(0.0, globals.get("T0").getCumulativeValue(), 1e-6);
        assertFalse(globals.get("T1").isLd());
        assertEquals(1.0, globals.get("T1").getCumulativeValue(), 1e-6);

        // Scan 2: Drop X1, X4, X5 -> Y0 holds 1.0, T0 off-delay starts (1ms), T1 retains 1.0ms
        globals.get("X1").setValue(0.0);
        globals.get("X4").setValue(0.0);
        globals.get("X5").setValue(0.0);
        ladder.run(map, CYCLE_TIME);
        globals.get("X0").checkEdge();
        globals.get("X1").checkEdge();
        globals.get("X2").checkEdge();
        assertEquals(1.0, globals.get("Y0").getValue(), 1e-6);
        assertTrue(globals.get("T0").isLd());
        assertEquals(1.0, globals.get("T0").getCumulativeValue(), 1e-6);
        assertEquals(1.0, globals.get("T1").getCumulativeValue(), 1e-6);

        // Scan 3: Drop X0, re-raise X1 -> Y0 still holds 1.0, D0 increments to 2.0; T0=2ms (ON), T1 retains 1.0ms
        globals.get("X0").setValue(0.0);
        globals.get("X1").setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        globals.get("X0").checkEdge();
        globals.get("X1").checkEdge();
        globals.get("X2").checkEdge();
        assertEquals(1.0, globals.get("Y0").getValue(), 1e-6);
        assertEquals(2.0, globals.get("D0").getValue(), 1e-6);
        assertTrue(globals.get("T0").isLd());
        assertEquals(2.0, globals.get("T0").getCumulativeValue(), 1e-6);
        assertEquals(1.0, globals.get("T1").getCumulativeValue(), 1e-6);

        // Scan 4: Raise X0 (ALT -> Y0=0), X2 (DEC -> D0=1), X5 (RTO -> T1=2ms); T0 expires to 3ms -> OFF
        globals.get("X0").setValue(1.0);
        globals.get("X2").setValue(1.0);
        globals.get("X5").setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        globals.get("X0").checkEdge();
        globals.get("X1").checkEdge();
        globals.get("X2").checkEdge();
        assertEquals(0.0, globals.get("Y0").getValue(), 1e-6);
        assertEquals(1.0, globals.get("D0").getValue(), 1e-6);
        assertFalse(globals.get("T0").isLd());
        assertEquals(3.0, globals.get("T0").getCumulativeValue(), 1e-6);
        assertFalse(globals.get("T1").isLd());
        assertEquals(2.0, globals.get("T1").getCumulativeValue(), 1e-6);

        // Scan 5: T0 stays OFF (clamped at 3ms); T1 reaches 3ms -> ON
        ladder.run(map, CYCLE_TIME);
        globals.get("X0").checkEdge();
        globals.get("X1").checkEdge();
        globals.get("X2").checkEdge();
        assertFalse(globals.get("T0").isLd());
        assertEquals(3.0, globals.get("T0").getCumulativeValue(), 1e-6);
        assertTrue(globals.get("T1").isLd());
        assertEquals(3.0, globals.get("T1").getCumulativeValue(), 1e-6);

        // MOD by zero sets 0.0 without throwing
        globals.get("D3").setValue(0.0);
        assertDoesNotThrow(() -> ladder.run(map, CYCLE_TIME));
        assertEquals(0.0, globals.get("D1").getValue(), 1e-6);
    }

    private static void setFnNum(LadderGrid grid, int slot, double val) {
        grid.getBlockFunctions()[slot].setNumber(true);
        grid.getBlockFunctions()[slot].setValue(val);
        grid.getBlockFunctions()[slot].setRadix(LadderNumber.RADIX_DECIMAL);
    }

    private static void setFnAddr(LadderGrid grid, int slot, String addr) {
        grid.getBlockFunctions()[slot].setNumber(false);
        grid.getBlockFunctions()[slot].setAddress(addr);
    }

    @Test
    void newContactsAndComparisonsExecuteProperly() {
        Ladder ladder = newGridLadder(1, 5, 11);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        // Row 1: ON -> OUT Y_ON
        ladder.findGrid(1, 1).setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 1).setBlock(LadderBlock.OUT);
        ladder.findGrid(2, 1).setAddress("Y_ON");

        // Row 2: OFF -> OUT Y_OFF
        ladder.findGrid(1, 2).setBlock(LadderBlock.ALWAYS_OFF);
        ladder.findGrid(2, 2).setBlock(LadderBlock.OUT);
        ladder.findGrid(2, 2).setAddress("Y_OFF");

        // Row 3: LD X0 -> INV -> OUT Y_INV
        ladder.findGrid(1, 3).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 3).setAddress("X0");
        ladder.findGrid(2, 3).setBlock(LadderBlock.LOGIC_INVERT);
        ladder.findGrid(3, 3).setBlock(LadderBlock.OUT);
        ladder.findGrid(3, 3).setAddress("Y_INV");

        // Row 4: LD X_EDGE -> LD X_GATE -> MEP -> SET Y_MEP (tests short-circuit edge sync)
        ladder.findGrid(1, 4).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 4).setAddress("X_EDGE");
        ladder.findGrid(2, 4).setBlock(LadderBlock.LOAD);
        ladder.findGrid(2, 4).setAddress("X_GATE");
        ladder.findGrid(3, 4).setBlock(LadderBlock.PULSE_RISING);
        ladder.findGrid(4, 4).setBlock(LadderBlock.OUT);
        ladder.findGrid(4, 4).setAddress("Y_MEP");

        // Row 5: LD X_EDGE -> MEF -> OUT Y_MEF
        ladder.findGrid(1, 5).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 5).setAddress("X_EDGE");
        ladder.findGrid(2, 5).setBlock(LadderBlock.PULSE_FALLING);
        ladder.findGrid(3, 5).setBlock(LadderBlock.OUT);
        ladder.findGrid(3, 5).setAddress("Y_MEF");

        // Row 6..9: RNG, /RNG, BIT, /BIT on D0
        ladder.findGrid(1, 6).setBlock(LadderBlock.COMPARISON_IN_RANGE);
        ladder.findGrid(1, 6).setAddress("D0");
        setFnNum(ladder.findGrid(1, 6), 0, 10.0);
        setFnNum(ladder.findGrid(1, 6), 1, 20.0);
        ladder.findGrid(2, 6).setBlock(LadderBlock.OUT);
        ladder.findGrid(2, 6).setAddress("Y_RNG");

        ladder.findGrid(1, 7).setBlock(LadderBlock.COMPARISON_OUT_RANGE);
        ladder.findGrid(1, 7).setAddress("D0");
        setFnNum(ladder.findGrid(1, 7), 0, 10.0);
        setFnNum(ladder.findGrid(1, 7), 1, 20.0);
        ladder.findGrid(2, 7).setBlock(LadderBlock.OUT);
        ladder.findGrid(2, 7).setAddress("Y_ORNG");

        ladder.findGrid(1, 8).setBlock(LadderBlock.COMPARISON_BIT_TEST);
        ladder.findGrid(1, 8).setAddress("D0");
        setFnNum(ladder.findGrid(1, 8), 0, 2.0);
        ladder.findGrid(2, 8).setBlock(LadderBlock.OUT);
        ladder.findGrid(2, 8).setAddress("Y_BIT");

        ladder.findGrid(1, 9).setBlock(LadderBlock.COMPARISON_BIT_TEST_NOT);
        ladder.findGrid(1, 9).setAddress("D0");
        setFnNum(ladder.findGrid(1, 9), 0, 2.0);
        ladder.findGrid(2, 9).setBlock(LadderBlock.OUT);
        ladder.findGrid(2, 9).setAddress("Y_NBIT");

        assertTrue(ladder.connectLadder(map, null));
        ConcurrentHashMap<String, LadderIo> globals = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);

        // Scan 1: X0=0, X_EDGE=1, X_GATE=0 (X_GATE short-circuits MEP upstream? No, X_EDGE is upstream, X_GATE=0
        // stops rung before MEP! So MEP input was FALSE, then swap X_EDGE=1 & X_GATE=1 transitions MEP input to TRUE).
        // Now also test the opposite short-circuit case: X_EDGE=1 with X_GATE=1 first, then drop X_GATE=0 while keeping X_EDGE?
        // Actually test X_EDGE=1, X_GATE=0 first: Y_MEP should stay 0.
        globals.get("D0").setValue(14.0); // in [10,20], binary 1110 -> bit 2 is 1
        globals.get("X0").setValue(0.0);
        globals.get("X_EDGE").setValue(1.0);
        globals.get("X_GATE").setValue(0.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(1.0, globals.get("Y_ON").getValue(), 1e-6);
        assertEquals(0.0, globals.get("Y_OFF").getValue(), 1e-6);
        assertEquals(1.0, globals.get("Y_INV").getValue(), 1e-6);
        assertEquals(0.0, globals.get("Y_MEP").getValue(), 1e-6);
        assertEquals(0.0, globals.get("Y_MEF").getValue(), 1e-6);
        assertEquals(1.0, globals.get("Y_RNG").getValue(), 1e-6);
        assertEquals(0.0, globals.get("Y_ORNG").getValue(), 1e-6);
        assertEquals(1.0, globals.get("Y_BIT").getValue(), 1e-6);
        assertEquals(0.0, globals.get("Y_NBIT").getValue(), 1e-6);

        // Scan 2: X0=1 (INV -> 0), X_GATE=1 (rises rung before MEP -> pulse!), D0=2 (out range, bit 2 = 0)
        globals.get("X0").setValue(1.0);
        globals.get("X_GATE").setValue(1.0);
        globals.get("D0").setValue(2.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(0.0, globals.get("Y_INV").getValue(), 1e-6);
        assertEquals(1.0, globals.get("Y_MEP").getValue(), 1e-6);
        assertEquals(0.0, globals.get("Y_RNG").getValue(), 1e-6);
        assertEquals(1.0, globals.get("Y_ORNG").getValue(), 1e-6);
        assertEquals(0.0, globals.get("Y_BIT").getValue(), 1e-6);
        assertEquals(1.0, globals.get("Y_NBIT").getValue(), 1e-6);

        // Scan 3: Hold inputs -> MEP turns OFF; drop X_EDGE -> MEF turns ON
        ladder.run(map, CYCLE_TIME);
        assertEquals(0.0, globals.get("Y_MEP").getValue(), 1e-6);
        globals.get("X_EDGE").setValue(0.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(1.0, globals.get("Y_MEF").getValue(), 1e-6);
        ladder.run(map, CYCLE_TIME);
        assertEquals(0.0, globals.get("Y_MEF").getValue(), 1e-6);
    }

    @Test
    void bistablesBitOpsAndNewTimersCountersWorkProperly() {
        Ladder ladder = newGridLadder(1, 3, 12);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        // Row 1: LD X_S -> SR Y_SR R_SR
        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 1).setAddress("X_S");
        ladder.findGrid(2, 1).setBlock(LadderBlock.SR_LATCH);
        ladder.findGrid(2, 1).setAddress("Y_SR");
        setFnAddr(ladder.findGrid(2, 1), 0, "R_SR");

        // Row 2: LD X_S -> RS Y_RS R_RS
        ladder.findGrid(1, 2).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 2).setAddress("X_S");
        ladder.findGrid(2, 2).setBlock(LadderBlock.RS_LATCH);
        ladder.findGrid(2, 2).setAddress("Y_RS");
        setFnAddr(ladder.findGrid(2, 2), 0, "R_RS");

        // Row 3..5: @LD X_B -> BSET / BRST / BINV on D_B
        ladder.findGrid(1, 3).setBlock(LadderBlock.LOAD_RISING);
        ladder.findGrid(1, 3).setAddress("X_B1");
        ladder.findGrid(2, 3).setBlock(LadderBlock.BIT_SET);
        ladder.findGrid(2, 3).setAddress("D_B");
        setFnNum(ladder.findGrid(2, 3), 0, 3.0);

        ladder.findGrid(1, 4).setBlock(LadderBlock.LOAD_RISING);
        ladder.findGrid(1, 4).setAddress("X_B2");
        ladder.findGrid(2, 4).setBlock(LadderBlock.BIT_RESET);
        ladder.findGrid(2, 4).setAddress("D_B");
        setFnNum(ladder.findGrid(2, 4), 0, 0.0);

        ladder.findGrid(1, 5).setBlock(LadderBlock.LOAD_RISING);
        ladder.findGrid(1, 5).setAddress("X_B3");
        ladder.findGrid(2, 5).setBlock(LadderBlock.BIT_INVERT);
        ladder.findGrid(2, 5).setAddress("D_B");
        setFnNum(ladder.findGrid(2, 5), 0, 1.0);

        // Row 6: LD X_TP -> TP T_TP 3
        ladder.findGrid(1, 6).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 6).setAddress("X_TP");
        ladder.findGrid(2, 6).setBlock(LadderBlock.TIMER_PULSE);
        ladder.findGrid(2, 6).setAddress("T_TP");
        setFnNum(ladder.findGrid(2, 6), 0, 3.0);

        // Row 7: LD X_BLK -> BLINK T_BLK 2 2
        ladder.findGrid(1, 7).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 7).setAddress("X_BLK");
        ladder.findGrid(2, 7).setBlock(LadderBlock.TIMER_BLINK);
        ladder.findGrid(2, 7).setAddress("T_BLK");
        setFnNum(ladder.findGrid(2, 7), 0, 2.0);
        setFnNum(ladder.findGrid(2, 7), 1, 2.0);

        // Row 8: LD X_CD -> CTD C_CTD X_LD 2
        ladder.findGrid(1, 8).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 8).setAddress("X_CD");
        ladder.findGrid(2, 8).setBlock(LadderBlock.COUNTER_DOWN);
        ladder.findGrid(2, 8).setAddress("C_CTD");
        setFnAddr(ladder.findGrid(2, 8), 0, "X_LD");
        setFnNum(ladder.findGrid(2, 8), 1, 2.0);

        // Row 9: LD X_CU -> CTUD C_CTUD X_CUD 2
        ladder.findGrid(1, 9).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 9).setAddress("X_CU");
        ladder.findGrid(2, 9).setBlock(LadderBlock.COUNTER_UP_DOWN);
        ladder.findGrid(2, 9).setAddress("C_CTUD");
        setFnAddr(ladder.findGrid(2, 9), 0, "X_CUD");
        setFnNum(ladder.findGrid(2, 9), 1, 2.0);

        assertTrue(ladder.connectLadder(map, null));
        ConcurrentHashMap<String, LadderIo> globals = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);

        // SR vs RS dominance when both S and R are active
        globals.get("X_S").setValue(1.0);
        globals.get("R_SR").setValue(1.0);
        globals.get("R_RS").setValue(1.0);
        globals.get("D_B").setValue(1.0); // 0b0001
        globals.get("X_B1").setValue(1.0);
        globals.get("X_B2").setValue(1.0);
        globals.get("X_B3").setValue(1.0);
        globals.get("X_TP").setValue(1.0);
        globals.get("X_BLK").setValue(1.0);
        globals.get("X_LD").setValue(1.0);
        globals.get("X_CU").setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(1.0, globals.get("Y_SR").getValue(), 1e-6); // Set dominant
        assertEquals(0.0, globals.get("Y_RS").getValue(), 1e-6); // Reset dominant
        assertEquals(10.0, globals.get("D_B").getValue(), 1e-6); // (1 | 8) & ~1 ^ 2 = 0b1010 = 10
        assertTrue(globals.get("T_TP").isLd());
        assertTrue(globals.get("T_BLK").isLd());
        assertEquals(2.0, globals.get("C_CTD").getCumulativeValue(), 1e-6);
        assertEquals(1.0, globals.get("C_CTUD").getCumulativeValue(), 1e-6);

        // Second scan: TP continues after X_TP=0, BLINK continues ON (cv=1ms), CTD=1, CTUD=2(ON)
        globals.get("X_TP").setValue(0.0);
        globals.get("X_LD").setValue(0.0);
        globals.get("X_CD").setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertTrue(globals.get("T_TP").isLd());
        assertTrue(globals.get("T_BLK").isLd());
        assertEquals(1.0, globals.get("C_CTD").getCumulativeValue(), 1e-6);
        assertFalse(globals.get("C_CTD").isLd());
        assertTrue(globals.get("C_CTUD").isLd());

        // Third scan: TP reaches 3ms -> OFF, BLINK enters OFF phase (cv=2ms), CTD hits 0 -> ON, CTUD counts down via X_CUD
        globals.get("X_CU").setValue(0.0);
        globals.get("X_CUD").setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertFalse(globals.get("T_TP").isLd());
        assertFalse(globals.get("T_BLK").isLd());
        assertTrue(globals.get("C_CTD").isLd());
        assertFalse(globals.get("C_CTUD").isLd());
        assertEquals(1.0, globals.get("C_CTUD").getCumulativeValue(), 1e-6);
    }

    @Test
    void dataMathArithmeticAndBitwiseInstructionsComputeAccurateResults() {
        Ladder ladder = newGridLadder(1, 3, 40);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        // Prepare single-block rungs row 1..38 via helper arrays
        LadderGrid x0 = ladder.findGrid(1, 1);
        x0.setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 1).setBlock(LadderBlock.EXCHANGE);
        ladder.findGrid(2, 1).setAddress("DX_A");
        setFnAddr(ladder.findGrid(2, 1), 0, "DX_B");

        Object[][] oneOpSpecs = new Object[][] {
                { LadderBlock.TO_BCD, "R_BCD", 1234.0 },
                { LadderBlock.FROM_BCD, "R_BIN", (double) 0x1234 },
                { LadderBlock.TRUNC, "R_INT", -3.7 },
                { LadderBlock.ROUND, "R_RND", 3.6 },
                { LadderBlock.FLOOR, "R_FLR", -3.2 },
                { LadderBlock.CEIL, "R_CEIL", 3.2 },
                { LadderBlock.TO_DEG, "R_DEG", Math.PI },
                { LadderBlock.TO_RAD, "R_RAD", 180.0 },
                { LadderBlock.NEGATE, "R_NEG", 5.0 },
                { LadderBlock.SQRT, "R_SQR", 16.0 },
                { LadderBlock.EXP, "R_EXP", 0.0 },
                { LadderBlock.LN, "R_LN", Math.E },
                { LadderBlock.LOG10, "R_LOG", 100.0 },
                { LadderBlock.SIN, "R_SIN", Math.PI / 2.0 },
                { LadderBlock.COS, "R_COS", 0.0 },
                { LadderBlock.TAN, "R_TAN", 0.0 },
                { LadderBlock.ASIN, "R_ASIN", 1.0 },
                { LadderBlock.ACOS, "R_ACOS", 1.0 },
                { LadderBlock.ATAN, "R_ATAN", 0.0 },
                { LadderBlock.SWAP_BYTES, "R_SWAP", (double) 0x1234 },
                { LadderBlock.BIT_COUNT, "R_BCNT", 11.0 },
                { LadderBlock.DECODE, "R_DECO", 3.0 },
                { LadderBlock.ENCODE, "R_ENCO", 8.0 }
        };
        int r = 2;
        for (Object[] spec : oneOpSpecs) {
            ladder.findGrid(1, r).setBlock(LadderBlock.ALWAYS_ON);
            LadderGrid g = ladder.findGrid(2, r);
            g.setBlock((LadderBlock) spec[0]);
            g.setAddress((String) spec[1]);
            setFnNum(g, 0, (Double) spec[2]);
            r++;
        }

        // 2-op: POW, SLR, ROL, ROR
        ladder.findGrid(1, r).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid pow = ladder.findGrid(2, r++);
        pow.setBlock(LadderBlock.POWER);
        pow.setAddress("R_POW");
        setFnNum(pow, 0, 2.0);
        setFnNum(pow, 1, 10.0);

        ladder.findGrid(1, r).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid slr = ladder.findGrid(2, r++);
        slr.setBlock(LadderBlock.SHIFT_RIGHT_UNSIGNED);
        slr.setAddress("R_SLR");
        setFnNum(slr, 0, -1.0);
        setFnNum(slr, 1, 24.0);

        ladder.findGrid(1, r).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid rol = ladder.findGrid(2, r++);
        rol.setBlock(LadderBlock.ROTATE_LEFT);
        rol.setAddress("R_ROL");
        setFnNum(rol, 0, 1.0);
        setFnNum(rol, 1, 4.0);

        ladder.findGrid(1, r).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid ror = ladder.findGrid(2, r++);
        ror.setBlock(LadderBlock.ROTATE_RIGHT);
        ror.setAddress("R_ROR");
        setFnNum(ror, 0, 1.0);
        setFnNum(ror, 1, 1.0);

        // 3-op: SEL, LIM, SCL
        ladder.findGrid(1, r).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid sel = ladder.findGrid(2, r++);
        sel.setBlock(LadderBlock.SELECT);
        sel.setAddress("R_SEL");
        setFnAddr(sel, 0, "SEL_G");
        setFnNum(sel, 1, 10.0);
        setFnNum(sel, 2, 20.0);

        ladder.findGrid(1, r).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid lim = ladder.findGrid(2, r++);
        lim.setBlock(LadderBlock.LIMIT);
        lim.setAddress("R_LIM");
        setFnNum(lim, 0, 0.0);
        setFnAddr(lim, 1, "LIM_IN");
        setFnNum(lim, 2, 100.0);

        ladder.findGrid(1, r).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid scl = ladder.findGrid(2, r++);
        scl.setBlock(LadderBlock.SCALE);
        scl.setAddress("R_SCL");
        setFnNum(scl, 0, 50.0);
        setFnAddr(scl, 1, "SCL_MAX");
        setFnNum(scl, 2, 10.0);

        assertTrue(ladder.connectLadder(map, null));
        ConcurrentHashMap<String, LadderIo> globals = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);
        globals.get("DX_A").setValue(11.0);
        globals.get("DX_B").setValue(22.0);
        globals.get("SEL_G").setValue(1.0);
        globals.get("LIM_IN").setValue(150.0);
        globals.get("SCL_MAX").setValue(100.0);

        ladder.run(map, CYCLE_TIME);
        assertEquals(22.0, globals.get("DX_A").getValue(), 1e-6);
        assertEquals(11.0, globals.get("DX_B").getValue(), 1e-6);
        assertEquals(0x1234, globals.get("R_BCD").getValue(), 1e-6);
        assertEquals(1234.0, globals.get("R_BIN").getValue(), 1e-6);
        assertEquals(-3.0, globals.get("R_INT").getValue(), 1e-6);
        assertEquals(4.0, globals.get("R_RND").getValue(), 1e-6);
        assertEquals(-4.0, globals.get("R_FLR").getValue(), 1e-6);
        assertEquals(4.0, globals.get("R_CEIL").getValue(), 1e-6);
        assertEquals(180.0, globals.get("R_DEG").getValue(), 1e-6);
        assertEquals(Math.PI, globals.get("R_RAD").getValue(), 1e-6);
        assertEquals(-5.0, globals.get("R_NEG").getValue(), 1e-6);
        assertEquals(4.0, globals.get("R_SQR").getValue(), 1e-6);
        assertEquals(1.0, globals.get("R_EXP").getValue(), 1e-6);
        assertEquals(1.0, globals.get("R_LN").getValue(), 1e-6);
        assertEquals(2.0, globals.get("R_LOG").getValue(), 1e-6);
        assertEquals(1.0, globals.get("R_SIN").getValue(), 1e-6);
        assertEquals(1.0, globals.get("R_COS").getValue(), 1e-6);
        assertEquals(0.0, globals.get("R_TAN").getValue(), 1e-6);
        assertEquals(Math.PI / 2.0, globals.get("R_ASIN").getValue(), 1e-6);
        assertEquals(0.0, globals.get("R_ACOS").getValue(), 1e-6);
        assertEquals(0.0, globals.get("R_ATAN").getValue(), 1e-6);
        assertEquals(0x3412, globals.get("R_SWAP").getValue(), 1e-6);
        assertEquals(3.0, globals.get("R_BCNT").getValue(), 1e-6);
        assertEquals(8.0, globals.get("R_DECO").getValue(), 1e-6);
        assertEquals(3.0, globals.get("R_ENCO").getValue(), 1e-6);
        assertEquals(1024.0, globals.get("R_POW").getValue(), 1e-6);
        assertEquals(0xFFL, globals.get("R_SLR").getValue(), 1e-6);
        assertEquals(16.0, globals.get("R_ROL").getValue(), 1e-6);
        assertEquals(0x80000000L, globals.get("R_ROR").getValue(), 1e-6);
        assertEquals(20.0, globals.get("R_SEL").getValue(), 1e-6);
        assertEquals(100.0, globals.get("R_LIM").getValue(), 1e-6);
        assertEquals(5.0, globals.get("R_SCL").getValue(), 1e-6);

        // SEL with G=0, LIM below min, and SCL div-by-zero safety
        globals.get("SEL_G").setValue(0.0);
        globals.get("LIM_IN").setValue(-50.0);
        globals.get("SCL_MAX").setValue(0.0);
        assertDoesNotThrow(() -> ladder.run(map, CYCLE_TIME));
        assertEquals(10.0, globals.get("R_SEL").getValue(), 1e-6);
        assertEquals(0.0, globals.get("R_LIM").getValue(), 1e-6);
        assertEquals(0.0, globals.get("R_SCL").getValue(), 1e-6);
    }

    @Test
    void flowControlMcMcrJumpLabelEndNopWorkProperly() {
        // 1. Nested MC / MCR, forward JMP/LBL, NOP, END
        Ladder ladder = newGridLadder(1, 3, 14);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        // Row 1: LD X_MC0 -> MC M0
        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 1).setAddress("X_MC0");
        ladder.findGrid(2, 1).setBlock(LadderBlock.MASTER_CONTROL);
        ladder.findGrid(2, 1).setAddress("M0");

        // Row 2: ON -> OUT Y_IN0
        ladder.findGrid(1, 2).setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 2).setBlock(LadderBlock.OUT);
        ladder.findGrid(2, 2).setAddress("Y_IN0");

        // Row 3: LD X_MC1 -> MC M1
        ladder.findGrid(1, 3).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 3).setAddress("X_MC1");
        ladder.findGrid(2, 3).setBlock(LadderBlock.MASTER_CONTROL);
        ladder.findGrid(2, 3).setAddress("M1");

        // Row 4: ON -> OUT Y_IN1
        ladder.findGrid(1, 4).setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 4).setBlock(LadderBlock.OUT);
        ladder.findGrid(2, 4).setAddress("Y_IN1");

        // Row 5: MCR M1
        ladder.findGrid(1, 5).setBlock(LadderBlock.MASTER_CONTROL_RESET);
        ladder.findGrid(1, 5).setAddress("M1");

        // Row 6: MCR M0
        ladder.findGrid(1, 6).setBlock(LadderBlock.MASTER_CONTROL_RESET);
        ladder.findGrid(1, 6).setAddress("M0");

        // Row 7: LD X_JMP -> JMP L1
        ladder.findGrid(1, 7).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 7).setAddress("X_JMP");
        ladder.findGrid(2, 7).setBlock(LadderBlock.JUMP);
        ladder.findGrid(2, 7).setAddress("L1");

        // Row 8: ON -> INC D_SKIPPED (skipped when X_JMP=1)
        ladder.findGrid(1, 8).setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 8).setBlock(LadderBlock.INCREMENT);
        ladder.findGrid(2, 8).setAddress("D_SKIPPED");

        // Row 9: LBL L1 & Row 10: NOP
        ladder.findGrid(1, 9).setBlock(LadderBlock.LABEL);
        ladder.findGrid(1, 9).setAddress("L1");
        ladder.findGrid(1, 10).setBlock(LadderBlock.NOP);

        // Row 11: LD X_END -> END
        ladder.findGrid(1, 11).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 11).setAddress("X_END");
        ladder.findGrid(2, 11).setBlock(LadderBlock.END);

        // Row 12: ON -> INC D_AFTER_END
        ladder.findGrid(1, 12).setBlock(LadderBlock.ALWAYS_ON);
        ladder.findGrid(2, 12).setBlock(LadderBlock.INCREMENT);
        ladder.findGrid(2, 12).setAddress("D_AFTER_END");

        assertTrue(ladder.connectLadder(map, null));
        ConcurrentHashMap<String, LadderIo> globals = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);

        // M0=1, M1=0, JMP=1, END=1
        globals.get("X_MC0").setValue(1.0);
        globals.get("X_MC1").setValue(0.0);
        globals.get("X_JMP").setValue(1.0);
        globals.get("X_END").setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(1.0, globals.get("Y_IN0").getValue(), 1e-6);
        assertEquals(0.0, globals.get("Y_IN1").getValue(), 1e-6);
        assertEquals(0.0, globals.get("D_SKIPPED").getValue(), 1e-6);
        assertEquals(0.0, globals.get("D_AFTER_END").getValue(), 1e-6);

        // M0=0 shuts down both outer & inner zones even if X_MC1=1; JMP=0 runs D_SKIPPED; END=0 runs D_AFTER_END
        globals.get("X_MC0").setValue(0.0);
        globals.get("X_MC1").setValue(1.0);
        globals.get("X_JMP").setValue(0.0);
        globals.get("X_END").setValue(0.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(0.0, globals.get("Y_IN0").getValue(), 1e-6);
        assertEquals(0.0, globals.get("Y_IN1").getValue(), 1e-6);
        assertEquals(1.0, globals.get("D_SKIPPED").getValue(), 1e-6);
        assertEquals(1.0, globals.get("D_AFTER_END").getValue(), 1e-6);

        // 2. Backward JMP loop hits MAX_JUMPS_PER_SCAN (1024) safely without hanging
        Ladder loopLadder = newGridLadder(1, 3, 5);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> loopMap = ioMap();
        loopLadder.findGrid(1, 1).setBlock(LadderBlock.LABEL);
        loopLadder.findGrid(1, 1).setAddress("BACK");
        loopLadder.findGrid(1, 2).setBlock(LadderBlock.ALWAYS_ON);
        loopLadder.findGrid(2, 2).setBlock(LadderBlock.INCREMENT);
        loopLadder.findGrid(2, 2).setAddress("D_LOOP");
        loopLadder.findGrid(1, 3).setBlock(LadderBlock.ALWAYS_ON);
        loopLadder.findGrid(2, 3).setBlock(LadderBlock.JUMP);
        loopLadder.findGrid(2, 3).setAddress("BACK");

        assertTrue(loopLadder.connectLadder(loopMap, null));
        loopLadder.run(loopMap, CYCLE_TIME);
        assertEquals(1025.0, loopMap.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("D_LOOP").getValue(), 1e-6);
    }

    @Test
    void offsetAddressComputesTrailingDigitOffsetsCleanly() {
        assertEquals("D3", Ladder.offsetAddress("D0", 3));
        assertEquals("D03", Ladder.offsetAddress("D00", 3));
        assertEquals("D10", Ladder.offsetAddress("D09", 1));
        assertEquals("BUF2", Ladder.offsetAddress("BUF", 2));
        assertEquals(".b4", Ladder.offsetAddress(".b0", 4));
        assertEquals("D0", Ladder.offsetAddress("D0", 0));
        assertEquals("", Ladder.offsetAddress(null, 1));
    }

    @Test
    void firstScanAndClockPulsesAndSubroutinesAndLoopsWorkProperly() {
        // 1. FIRST, P01S, P1S special contacts
        Ladder pulseLadder = newGridLadder(1, 3, 5);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> pulseMap = ioMap();
        pulseLadder.findGrid(1, 1).setBlock(LadderBlock.FIRST_SCAN);
        pulseLadder.findGrid(2, 1).setBlock(LadderBlock.OUT);
        pulseLadder.findGrid(2, 1).setAddress("Y_FS");
        pulseLadder.findGrid(1, 2).setBlock(LadderBlock.CLOCK_100MS);
        pulseLadder.findGrid(2, 2).setBlock(LadderBlock.OUT);
        pulseLadder.findGrid(2, 2).setAddress("Y_100");
        pulseLadder.findGrid(1, 3).setBlock(LadderBlock.CLOCK_1S);
        pulseLadder.findGrid(2, 3).setBlock(LadderBlock.OUT);
        pulseLadder.findGrid(2, 3).setAddress("Y_1S");
        assertTrue(pulseLadder.connectLadder(pulseMap, null));
        ConcurrentHashMap<String, LadderIo> pg = pulseMap.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);

        pulseLadder.run(pulseMap, 50_000_000L); // elapsed=0ms -> FIRST=1, P01S=1, P1S=1
        assertEquals(1.0, pg.get("Y_FS").getValue(), 1e-6);
        assertEquals(1.0, pg.get("Y_100").getValue(), 1e-6);
        assertEquals(1.0, pg.get("Y_1S").getValue(), 1e-6);

        pulseLadder.run(pulseMap, 50_000_000L); // elapsed=50ms -> FIRST=0, P01S=0, P1S=1
        assertEquals(0.0, pg.get("Y_FS").getValue(), 1e-6);
        assertEquals(0.0, pg.get("Y_100").getValue(), 1e-6);
        assertEquals(1.0, pg.get("Y_1S").getValue(), 1e-6);

        pulseLadder.run(pulseMap, 400_000_000L); // elapsed=100ms -> P01S=1
        assertEquals(1.0, pg.get("Y_100").getValue(), 1e-6);

        pulseLadder.run(pulseMap, 500_000_000L); // elapsed=500ms -> P1S=0
        assertEquals(0.0, pg.get("Y_1S").getValue(), 1e-6);

        pulseLadder.run(pulseMap, 50_000_000L); // elapsed=1000ms -> P1S=1
        assertEquals(1.0, pg.get("Y_1S").getValue(), 1e-6);

        // 2. Nested CALL/SBR/RET (without END before SBR) & nested FOR/NEXT/BREAK + contact re-eval
        Ladder flowLadder = newGridLadder(1, 3, 20);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> flowMap = ioMap();

        // Main: Row 1 CALL SUB1
        flowLadder.findGrid(1, 1).setBlock(LadderBlock.ALWAYS_ON);
        flowLadder.findGrid(2, 1).setBlock(LadderBlock.CALL);
        flowLadder.findGrid(2, 1).setAddress("SUB1");

        // Row 2..9: Nested FOR D_OUT 2 -> FOR D_IN 5 (= D_IN 2 -> INC D_EQ2; INC D_CNT; = D_IN 3 -> BREAK) -> NEXT -> NEXT
        flowLadder.findGrid(1, 2).setBlock(LadderBlock.ALWAYS_ON);
        flowLadder.findGrid(2, 2).setBlock(LadderBlock.FOR_LOOP);
        flowLadder.findGrid(2, 2).setAddress("D_OUT");
        setFnNum(flowLadder.findGrid(2, 2), 0, 2.0);

        flowLadder.findGrid(1, 3).setBlock(LadderBlock.ALWAYS_ON);
        flowLadder.findGrid(2, 3).setBlock(LadderBlock.FOR_LOOP);
        flowLadder.findGrid(2, 3).setAddress("D_IN");
        setFnNum(flowLadder.findGrid(2, 3), 0, 5.0);

        flowLadder.findGrid(1, 4).setBlock(LadderBlock.COMPARISON_EQUAL);
        flowLadder.findGrid(1, 4).setAddress("D_IN");
        setFnNum(flowLadder.findGrid(1, 4), 0, 2.0);
        flowLadder.findGrid(2, 4).setBlock(LadderBlock.INCREMENT);
        flowLadder.findGrid(2, 4).setAddress("D_EQ2");

        flowLadder.findGrid(1, 5).setBlock(LadderBlock.ALWAYS_ON);
        flowLadder.findGrid(2, 5).setBlock(LadderBlock.INCREMENT);
        flowLadder.findGrid(2, 5).setAddress("D_CNT");

        flowLadder.findGrid(1, 6).setBlock(LadderBlock.COMPARISON_EQUAL);
        flowLadder.findGrid(1, 6).setAddress("D_IN");
        setFnNum(flowLadder.findGrid(1, 6), 0, 3.0);
        flowLadder.findGrid(2, 6).setBlock(LadderBlock.BREAK_LOOP);

        flowLadder.findGrid(1, 7).setBlock(LadderBlock.NEXT_LOOP);
        flowLadder.findGrid(1, 8).setBlock(LadderBlock.NEXT_LOOP);

        // Main after loops
        flowLadder.findGrid(1, 9).setBlock(LadderBlock.ALWAYS_ON);
        flowLadder.findGrid(2, 9).setBlock(LadderBlock.INCREMENT);
        flowLadder.findGrid(2, 9).setAddress("D_MAIN");

        // Subroutines placed after main WITHOUT END (must NOT fall through during normal scan)
        flowLadder.findGrid(1, 10).setBlock(LadderBlock.SUBROUTINE);
        flowLadder.findGrid(1, 10).setAddress("SUB1");
        flowLadder.findGrid(1, 11).setBlock(LadderBlock.ALWAYS_ON);
        flowLadder.findGrid(2, 11).setBlock(LadderBlock.INCREMENT);
        flowLadder.findGrid(2, 11).setAddress("D_S1");
        flowLadder.findGrid(1, 12).setBlock(LadderBlock.ALWAYS_ON);
        flowLadder.findGrid(2, 12).setBlock(LadderBlock.CALL);
        flowLadder.findGrid(2, 12).setAddress("SUB2");
        flowLadder.findGrid(1, 13).setBlock(LadderBlock.LOAD);
        flowLadder.findGrid(1, 13).setAddress("X_EARLY");
        flowLadder.findGrid(2, 13).setBlock(LadderBlock.RETURN);
        flowLadder.findGrid(1, 14).setBlock(LadderBlock.ALWAYS_ON);
        flowLadder.findGrid(2, 14).setBlock(LadderBlock.INCREMENT);
        flowLadder.findGrid(2, 14).setAddress("D_S1_TAIL");
        flowLadder.findGrid(1, 15).setBlock(LadderBlock.RETURN);

        flowLadder.findGrid(1, 16).setBlock(LadderBlock.SUBROUTINE);
        flowLadder.findGrid(1, 16).setAddress("SUB2");
        flowLadder.findGrid(1, 17).setBlock(LadderBlock.ALWAYS_ON);
        flowLadder.findGrid(2, 17).setBlock(LadderBlock.INCREMENT);
        flowLadder.findGrid(2, 17).setAddress("D_S2");
        flowLadder.findGrid(1, 18).setBlock(LadderBlock.RETURN);

        assertTrue(flowLadder.connectLadder(flowMap, null));
        ConcurrentHashMap<String, LadderIo> fg = flowMap.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);

        // Scan 1 with X_EARLY=0: SUB1 runs once, calls SUB2 once, executes tail once; outer loop 2 * inner loop 4 (break at 3) = 8
        flowLadder.run(flowMap, CYCLE_TIME);
        assertEquals(1.0, fg.get("D_MAIN").getValue(), 1e-6);
        assertEquals(1.0, fg.get("D_S1").getValue(), 1e-6);
        assertEquals(1.0, fg.get("D_S2").getValue(), 1e-6);
        assertEquals(1.0, fg.get("D_S1_TAIL").getValue(), 1e-6);
        assertEquals(2.0, fg.get("D_EQ2").getValue(), 1e-6);
        assertEquals(8.0, fg.get("D_CNT").getValue(), 1e-6);

        // Scan 2 with X_EARLY=1: SUB1 returns early before D_S1_TAIL
        fg.get("X_EARLY").setValue(1.0);
        flowLadder.run(flowMap, CYCLE_TIME);
        assertEquals(2.0, fg.get("D_MAIN").getValue(), 1e-6);
        assertEquals(2.0, fg.get("D_S1").getValue(), 1e-6);
        assertEquals(2.0, fg.get("D_S2").getValue(), 1e-6);
        assertEquals(1.0, fg.get("D_S1_TAIL").getValue(), 1e-6);
    }

    @Test
    void blockArrayQueueAndShiftInstructionsWorkProperly() {
        Ladder ladder = newGridLadder(1, 3, 21);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        // Row 1: BMOV (overlapping SRC10..13 -> SRC11..14)
        ladder.findGrid(1, 1).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid bmov = ladder.findGrid(2, 1);
        bmov.setBlock(LadderBlock.BLOCK_MOVE);
        bmov.setAddress("SRC11");
        setFnAddr(bmov, 0, "SRC10");
        setFnNum(bmov, 1, 4.0);

        // Row 2: FMOV F0..F2 = 77
        ladder.findGrid(1, 2).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid fmov = ladder.findGrid(2, 2);
        fmov.setBlock(LadderBlock.FILL_MOVE);
        fmov.setAddress("F0");
        setFnNum(fmov, 0, 77.0);
        setFnNum(fmov, 1, 3.0);

        // Row 3: ZSET M10..M12
        ladder.findGrid(1, 3).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid zset = ladder.findGrid(2, 3);
        zset.setBlock(LadderBlock.ZONE_SET);
        zset.setAddress("M10");
        setFnNum(zset, 0, 3.0);

        // Row 4: LD X_ZRST -> ZRST M10..M11
        ladder.findGrid(1, 4).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 4).setAddress("X_ZRST");
        LadderGrid zrst = ladder.findGrid(2, 4);
        zrst.setBlock(LadderBlock.ZONE_RESET);
        zrst.setAddress("M10");
        setFnNum(zrst, 0, 2.0);

        // Row 5..8: SUM, MEAN, AMIN, AMAX on A0..A3
        Object[][] aggSpecs = {
                { LadderBlock.ARRAY_SUM, "R_SUM" },
                { LadderBlock.ARRAY_MEAN, "R_MEAN" },
                { LadderBlock.ARRAY_MIN, "R_AMIN" },
                { LadderBlock.ARRAY_MAX, "R_AMAX" }
        };
        for (int i = 0; i < aggSpecs.length; i++) {
            int row = 5 + i;
            ladder.findGrid(1, row).setBlock(LadderBlock.ALWAYS_ON);
            LadderGrid g = ladder.findGrid(2, row);
            g.setBlock((LadderBlock) aggSpecs[i][0]);
            g.setAddress((String) aggSpecs[i][1]);
            setFnAddr(g, 0, "A0");
            setFnNum(g, 1, 4.0);
        }

        // Row 9: SORT S0..S3 descending (dir=1)
        ladder.findGrid(1, 9).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid sort = ladder.findGrid(2, 9);
        sort.setBlock(LadderBlock.ARRAY_SORT);
        sort.setAddress("S0");
        setFnNum(sort, 0, 4.0);
        setFnNum(sort, 1, 1.0);

        // Row 10: SER R_SER A0 4 key=A_KEY
        ladder.findGrid(1, 10).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid ser = ladder.findGrid(2, 10);
        ser.setBlock(LadderBlock.ARRAY_SEARCH);
        ser.setAddress("R_SER");
        setFnAddr(ser, 0, "A0");
        setFnNum(ser, 1, 4.0);
        setFnAddr(ser, 2, "A_KEY");

        // Row 11: MUX R_MUX A0 idx=D_IDX 4
        ladder.findGrid(1, 11).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid mux = ladder.findGrid(2, 11);
        mux.setBlock(LadderBlock.MULTIPLEX);
        mux.setAddress("R_MUX");
        setFnAddr(mux, 0, "A0");
        setFnAddr(mux, 1, "D_IDX");
        setFnNum(mux, 2, 4.0);

        // Row 12: DMUX DM0 idx=D_IDX val=99 4
        ladder.findGrid(1, 12).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid dmux = ladder.findGrid(2, 12);
        dmux.setBlock(LadderBlock.DEMULTIPLEX);
        dmux.setAddress("DM0");
        setFnAddr(dmux, 0, "D_IDX");
        setFnNum(dmux, 1, 99.0);
        setFnNum(dmux, 2, 4.0);

        // Row 13..15: FIFW / FIFR / LIFR on Q0 (capacity 3)
        ladder.findGrid(1, 13).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 13).setAddress("X_PUSH");
        LadderGrid fifw = ladder.findGrid(2, 13);
        fifw.setBlock(LadderBlock.FIFO_WRITE);
        fifw.setAddress("Q0");
        setFnAddr(fifw, 0, "Q_VAL");
        setFnNum(fifw, 1, 3.0);

        ladder.findGrid(1, 14).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 14).setAddress("X_FIFR");
        LadderGrid fifr = ladder.findGrid(2, 14);
        fifr.setBlock(LadderBlock.FIFO_READ);
        fifr.setAddress("R_FIFR");
        setFnAddr(fifr, 0, "Q0");
        setFnNum(fifr, 1, 3.0);

        ladder.findGrid(1, 15).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 15).setAddress("X_LIFR");
        LadderGrid lifr = ladder.findGrid(2, 15);
        lifr.setBlock(LadderBlock.LIFO_READ);
        lifr.setAddress("R_LIFR");
        setFnAddr(lifr, 0, "Q0");
        setFnNum(lifr, 1, 3.0);

        // Row 16..19: SFTL, SFTR, WSFL, WSFR
        ladder.findGrid(1, 16).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 16).setAddress("X_SFT");
        LadderGrid sftl = ladder.findGrid(2, 16);
        sftl.setBlock(LadderBlock.BIT_SHIFT_LEFT);
        sftl.setAddress("BSL0");
        setFnAddr(sftl, 0, "BIT_IN");
        setFnNum(sftl, 1, 3.0);

        ladder.findGrid(1, 17).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 17).setAddress("X_SFT");
        LadderGrid sftr = ladder.findGrid(2, 17);
        sftr.setBlock(LadderBlock.BIT_SHIFT_RIGHT);
        sftr.setAddress("BSR0");
        setFnAddr(sftr, 0, "BIT_IN");
        setFnNum(sftr, 1, 3.0);

        ladder.findGrid(1, 18).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 18).setAddress("X_SFT");
        LadderGrid wsfl = ladder.findGrid(2, 18);
        wsfl.setBlock(LadderBlock.WORD_SHIFT_LEFT);
        wsfl.setAddress("WSL0");
        setFnAddr(wsfl, 0, "W_IN");
        setFnNum(wsfl, 1, 3.0);

        ladder.findGrid(1, 19).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 19).setAddress("X_SFT");
        LadderGrid wsfr = ladder.findGrid(2, 19);
        wsfr.setBlock(LadderBlock.WORD_SHIFT_RIGHT);
        wsfr.setAddress("WSR0");
        setFnAddr(wsfr, 0, "W_IN");
        setFnNum(wsfr, 1, 3.0);

        assertTrue(ladder.connectLadder(map, null));
        ConcurrentHashMap<String, LadderIo> globals = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);

        globals.get("SRC10").setValue(1.0);
        globals.get("SRC11").setValue(2.0);
        globals.get("SRC12").setValue(3.0);
        globals.get("SRC13").setValue(4.0);
        globals.get("A0").setValue(10.0);
        globals.get("A1").setValue(30.0);
        globals.get("A2").setValue(20.0);
        globals.get("A3").setValue(40.0);
        globals.get("A_KEY").setValue(20.0);
        globals.get("S0").setValue(5.0);
        globals.get("S1").setValue(2.0);
        globals.get("S2").setValue(9.0);
        globals.get("S3").setValue(1.0);
        globals.get("D_IDX").setValue(2.0);
        globals.get("X_ZRST").setValue(1.0);

        // Enqueue 100 and 200 into Q0 via two push scans, shift once
        globals.get("X_PUSH").setValue(1.0);
        globals.get("Q_VAL").setValue(100.0);
        globals.get("X_SFT").setValue(1.0);
        globals.get("BIT_IN").setValue(1.0);
        globals.get("W_IN").setValue(42.0);
        ladder.run(map, CYCLE_TIME);

        // BMOV overlapping result: SRC11..14 = [1, 2, 3, 4]
        assertEquals(1.0, globals.get("SRC11").getValue(), 1e-6);
        assertEquals(2.0, globals.get("SRC12").getValue(), 1e-6);
        assertEquals(3.0, globals.get("SRC13").getValue(), 1e-6);
        assertEquals(4.0, globals.get("SRC14").getValue(), 1e-6);
        assertEquals(77.0, globals.get("F0").getValue(), 1e-6);
        assertEquals(77.0, globals.get("F2").getValue(), 1e-6);
        // ZSET ran on M10..M12 then ZRST reset M10..M11
        assertEquals(0.0, globals.get("M10").getValue(), 1e-6);
        assertEquals(0.0, globals.get("M11").getValue(), 1e-6);
        assertEquals(1.0, globals.get("M12").getValue(), 1e-6);
        assertEquals(100.0, globals.get("R_SUM").getValue(), 1e-6);
        assertEquals(25.0, globals.get("R_MEAN").getValue(), 1e-6);
        assertEquals(10.0, globals.get("R_AMIN").getValue(), 1e-6);
        assertEquals(40.0, globals.get("R_AMAX").getValue(), 1e-6);
        assertEquals(9.0, globals.get("S0").getValue(), 1e-6);
        assertEquals(1.0, globals.get("S3").getValue(), 1e-6);
        assertEquals(2.0, globals.get("R_SER").getValue(), 1e-6);
        assertEquals(20.0, globals.get("R_MUX").getValue(), 1e-6);
        assertEquals(99.0, globals.get("DM2").getValue(), 1e-6);
        assertEquals(1.0, globals.get("BSL0").getValue(), 1e-6);
        assertEquals(1.0, globals.get("BSR2").getValue(), 1e-6);
        assertEquals(42.0, globals.get("WSL0").getValue(), 1e-6);
        assertEquals(42.0, globals.get("WSR2").getValue(), 1e-6);

        // Push 200 & 300, shift second time with 0 / 88
        globals.get("Q_VAL").setValue(200.0);
        globals.get("BIT_IN").setValue(0.0);
        globals.get("W_IN").setValue(88.0);
        ladder.run(map, CYCLE_TIME);
        globals.get("X_SFT").setValue(0.0);
        globals.get("Q_VAL").setValue(300.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(3.0, globals.get("Q0").getValue(), 1e-6);
        assertEquals(0.0, globals.get("BSL0").getValue(), 1e-6);
        assertEquals(1.0, globals.get("BSL1").getValue(), 1e-6);
        assertEquals(1.0, globals.get("BSR1").getValue(), 1e-6);
        assertEquals(0.0, globals.get("BSR2").getValue(), 1e-6);
        assertEquals(88.0, globals.get("WSL0").getValue(), 1e-6);
        assertEquals(42.0, globals.get("WSL1").getValue(), 1e-6);
        assertEquals(42.0, globals.get("WSR1").getValue(), 1e-6);
        assertEquals(88.0, globals.get("WSR2").getValue(), 1e-6);

        // FIFO dequeue returns 100 (count -> 2), then LIFO pop returns 300 (count -> 1)
        globals.get("X_PUSH").setValue(0.0);
        globals.get("X_FIFR").setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(100.0, globals.get("R_FIFR").getValue(), 1e-6);
        assertEquals(2.0, globals.get("Q0").getValue(), 1e-6);

        globals.get("X_FIFR").setValue(0.0);
        globals.get("X_LIFR").setValue(1.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(300.0, globals.get("R_LIFR").getValue(), 1e-6);
        assertEquals(1.0, globals.get("Q0").getValue(), 1e-6);

        // SER miss -> -1
        globals.get("A_KEY").setValue(999.0);
        ladder.run(map, CYCLE_TIME);
        assertEquals(-1.0, globals.get("R_SER").getValue(), 1e-6);
    }

    @Test
    void processAnalogSystemAndExtraMathBitwiseInstructionsWorkProperly() {
        Ladder ladder = newGridLadder(1, 3, 21);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap();

        // Row 1: PID MV PV SV P0 (parameter block P0..P4)
        ladder.findGrid(1, 1).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 1).setAddress("X_PID");
        LadderGrid pid = ladder.findGrid(2, 1);
        pid.setBlock(LadderBlock.PID_CONTROL);
        pid.setAddress("R_MV");
        setFnAddr(pid, 0, "D_PV");
        setFnAddr(pid, 1, "D_SV");
        setFnAddr(pid, 2, "P0");

        // Row 2: RAMP R_RAMP 0 100 100
        ladder.findGrid(1, 2).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 2).setAddress("X_PID");
        LadderGrid ramp = ladder.findGrid(2, 2);
        ramp.setBlock(LadderBlock.RAMP);
        ramp.setAddress("R_RAMP");
        setFnNum(ramp, 0, 0.0);
        setFnNum(ramp, 1, 100.0);
        setFnNum(ramp, 2, 100.0);

        // Row 3: HYST R_HYST D_IN 10 20
        ladder.findGrid(1, 3).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid hyst = ladder.findGrid(2, 3);
        hyst.setBlock(LadderBlock.HYSTERESIS);
        hyst.setAddress("R_HYST");
        setFnAddr(hyst, 0, "D_IN");
        setFnNum(hyst, 1, 10.0);
        setFnNum(hyst, 2, 20.0);

        // Row 4: DEAD R_DEAD D_IN 10 20
        ladder.findGrid(1, 4).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid dead = ladder.findGrid(2, 4);
        dead.setBlock(LadderBlock.DEADBAND);
        dead.setAddress("R_DEAD");
        setFnAddr(dead, 0, "D_IN");
        setFnNum(dead, 1, 10.0);
        setFnNum(dead, 2, 20.0);

        // Row 5: LPF R_LPF D_IN 90
        ladder.findGrid(1, 5).setBlock(LadderBlock.LOAD);
        ladder.findGrid(1, 5).setAddress("X_LPF");
        LadderGrid lpf = ladder.findGrid(2, 5);
        lpf.setBlock(LadderBlock.LOW_PASS_FILTER);
        lpf.setAddress("R_LPF");
        setFnAddr(lpf, 0, "D_IN");
        setFnNum(lpf, 1, 90.0);

        // Row 6..17: GRAY, GBIN, CMP, ZCP, SIGN, ATAN2, HYPOT, NAND, NOR, XNOR, BREV, TRD, SCAN
        ladder.findGrid(1, 6).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid gray = ladder.findGrid(2, 6);
        gray.setBlock(LadderBlock.TO_GRAY);
        gray.setAddress("R_GRAY");
        setFnNum(gray, 0, 5.0); // 5 ^ 2 = 7

        ladder.findGrid(1, 7).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid gbin = ladder.findGrid(2, 7);
        gbin.setBlock(LadderBlock.FROM_GRAY);
        gbin.setAddress("R_GBIN");
        setFnAddr(gbin, 0, "R_GRAY");

        ladder.findGrid(1, 8).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid cmp = ladder.findGrid(2, 8);
        cmp.setBlock(LadderBlock.COMPARE_3WAY);
        cmp.setAddress("R_CMP");
        setFnNum(cmp, 0, 5.0);
        setFnNum(cmp, 1, 10.0);

        ladder.findGrid(1, 9).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid zcp = ladder.findGrid(2, 9);
        zcp.setBlock(LadderBlock.ZONE_COMPARE);
        zcp.setAddress("R_ZCP");
        setFnAddr(zcp, 0, "D_IN");
        setFnNum(zcp, 1, 10.0);
        setFnNum(zcp, 2, 20.0);

        ladder.findGrid(1, 10).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid sign = ladder.findGrid(2, 10);
        sign.setBlock(LadderBlock.SIGN);
        sign.setAddress("R_SIGN");
        setFnNum(sign, 0, -42.0);

        ladder.findGrid(1, 11).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid atan2 = ladder.findGrid(2, 11);
        atan2.setBlock(LadderBlock.ATAN2);
        atan2.setAddress("R_ATAN2");
        setFnNum(atan2, 0, 1.0);
        setFnNum(atan2, 1, 1.0);

        ladder.findGrid(1, 12).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid hypot = ladder.findGrid(2, 12);
        hypot.setBlock(LadderBlock.HYPOT);
        hypot.setAddress("R_HYPOT");
        setFnNum(hypot, 0, 3.0);
        setFnNum(hypot, 1, 4.0);

        ladder.findGrid(1, 13).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid nand = ladder.findGrid(2, 13);
        nand.setBlock(LadderBlock.NAND_BITS);
        nand.setAddress("R_NAND");
        setFnNum(nand, 0, 6.0);
        setFnNum(nand, 1, 3.0);

        ladder.findGrid(1, 14).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid nor = ladder.findGrid(2, 14);
        nor.setBlock(LadderBlock.NOR_BITS);
        nor.setAddress("R_NOR");
        setFnNum(nor, 0, 1.0);
        setFnNum(nor, 1, 2.0);

        ladder.findGrid(1, 15).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid xnor = ladder.findGrid(2, 15);
        xnor.setBlock(LadderBlock.XNOR_BITS);
        xnor.setAddress("R_XNOR");
        setFnNum(xnor, 0, 5.0);
        setFnNum(xnor, 1, 5.0);

        ladder.findGrid(1, 16).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid brev = ladder.findGrid(2, 16);
        brev.setBlock(LadderBlock.BIT_REVERSE);
        brev.setAddress("R_BREV");
        setFnNum(brev, 0, 1.0);

        ladder.findGrid(1, 17).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid trd = ladder.findGrid(2, 17);
        trd.setBlock(LadderBlock.TIME_READ);
        trd.setAddress("CLK0");

        ladder.findGrid(1, 18).setBlock(LadderBlock.ALWAYS_ON);
        LadderGrid scan = ladder.findGrid(2, 18);
        scan.setBlock(LadderBlock.SCAN_TIME);
        scan.setAddress("R_SCAN");

        assertTrue(ladder.connectLadder(map, null));
        ConcurrentHashMap<String, LadderIo> globals = map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX);
        globals.get("X_PID").setValue(1.0);
        globals.get("X_LPF").setValue(1.0);
        globals.get("D_SV").setValue(30.0);
        globals.get("D_PV").setValue(0.0);
        globals.get("P0").setValue(2.0);  // Kp
        globals.get("P1").setValue(1.0);  // Ki
        globals.get("P2").setValue(0.5);  // Kd
        globals.get("P3").setValue(0.0);  // outMin
        globals.get("P4").setValue(50.0); // outMax
        globals.get("D_IN").setValue(25.0);

        ladder.run(map, 50_000_000L); // 50ms
        assertEquals(50.0, globals.get("R_MV").getValue(), 1e-6); // clamped at P4=50
        assertEquals(50.0, globals.get("R_RAMP").getValue(), 1e-6);
        assertEquals(1.0, globals.get("R_HYST").getValue(), 1e-6);
        assertEquals(5.0, globals.get("R_DEAD").getValue(), 1e-6);
        assertEquals(25.0, globals.get("R_LPF").getValue(), 1e-6);
        assertEquals(7.0, globals.get("R_GRAY").getValue(), 1e-6);
        assertEquals(5.0, globals.get("R_GBIN").getValue(), 1e-6);
        assertEquals(-1.0, globals.get("R_CMP").getValue(), 1e-6);
        assertEquals(1.0, globals.get("R_ZCP").getValue(), 1e-6);
        assertEquals(-1.0, globals.get("R_SIGN").getValue(), 1e-6);
        assertEquals(Math.PI / 4.0, globals.get("R_ATAN2").getValue(), 1e-6);
        assertEquals(5.0, globals.get("R_HYPOT").getValue(), 1e-6);
        assertEquals((double) ~(6L & 3L), globals.get("R_NAND").getValue(), 1e-6);
        assertEquals((double) ~(1L | 2L), globals.get("R_NOR").getValue(), 1e-6);
        assertEquals(-1.0, globals.get("R_XNOR").getValue(), 1e-6);
        assertEquals((double) 0x80000000L, globals.get("R_BREV").getValue(), 1e-6);
        assertTrue(globals.get("CLK0").getValue() >= 2024.0);
        assertTrue(globals.get("CLK6").getValue() >= 1.0 && globals.get("CLK6").getValue() <= 7.0);
        assertEquals(50.0, globals.get("R_SCAN").getValue(), 1e-6);

        // Inside HYST band (15 in [10,20]) retains ON and DEAD outputs 0.0; below lo (5) drops HYST OFF
        globals.get("D_IN").setValue(15.0);
        ladder.run(map, 50_000_000L);
        assertEquals(1.0, globals.get("R_HYST").getValue(), 1e-6);
        assertEquals(0.0, globals.get("R_DEAD").getValue(), 1e-6);
        assertEquals(100.0, globals.get("R_RAMP").getValue(), 1e-6);

        globals.get("D_IN").setValue(5.0);
        ladder.run(map, 10_000_000L);
        assertEquals(0.0, globals.get("R_HYST").getValue(), 1e-6);
        assertEquals(-5.0, globals.get("R_DEAD").getValue(), 1e-6);
        assertEquals(-1.0, globals.get("R_ZCP").getValue(), 1e-6);
        assertTrue(globals.get("R_LPF").getValue() < 25.0);
    }

    @Test
    void invalidDimensionsAreRejectedAndSparseGridsDoNotThrowNpe() {
        assertThrows(IllegalArgumentException.class, () -> new Ladder(1, "bad", 0, 5));
        assertThrows(IllegalArgumentException.class, () -> new Ladder(1, "bad", -1, 5));
        assertThrows(IllegalArgumentException.class, () -> new Ladder(1, "bad", 5, 0));
        assertThrows(IllegalArgumentException.class, () -> new Ladder(1, "bad", 5, -2));
        assertThrows(IllegalArgumentException.class, () -> new Ladder(1, "bad", 50_000, 50_000));

        Ladder ladder = new Ladder(1, "ok", 4, 3);
        assertThrows(IllegalArgumentException.class, () -> ladder.setColumn(0));
        assertThrows(IllegalArgumentException.class, () -> ladder.setColumn(-3));
        assertThrows(IllegalArgumentException.class, () -> ladder.setRow(0));
        assertThrows(IllegalArgumentException.class, () -> ladder.setRow(-1));
        assertThrows(IllegalArgumentException.class, () -> ladder.setColumn(1_000_000_000));
        assertEquals(4, ladder.getColumn());
        assertEquals(3, ladder.getRow());

        // Missing grids do not trigger NPE during connectGrids
        LadderGrid onlyOne = new LadderGrid(1, 1);
        ladder.addLadderGrid(onlyOne);
        assertDoesNotThrow(ladder::connectGrids);
    }

    @Test
    void scanRunnerIgnoresOutOfBoundsGridAfterDimensionShrink() {
        Ladder ladder = new Ladder(1, "shrink", 6, 4);
        LadderGrid staleOut = outGrid(5, 3, LadderBlock.OUT, "OUT");
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("OUT");
        ladder.addLadderGrid(staleOut);
        ladder.setOutGrids(grids(staleOut));

        ladder.setColumn(3);
        ladder.setRow(2);
        assertDoesNotThrow(() -> ladder.run(map, CYCLE_TIME));
    }

    @Test
    void deepLadderChainConnectsAndEvaluatesWithoutStackOverflow() {
        int cols = 5005;
        Ladder ladder = new Ladder(1, "deep", cols, 2);
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> map = ioMap("X0", "Y0");
        map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("X0").setValue(1.0);

        for (int c = 1; c < cols - 1; c++) {
            LadderGrid contact = new LadderGrid(c, 1);
            contact.setBlock(LadderBlock.LOAD);
            contact.setAddress("X0");
            ladder.addLadderGrid(contact);
        }
        LadderGrid coil = new LadderGrid(cols - 1, 1);
        coil.setBlock(LadderBlock.OUT);
        coil.setAddress("Y0");
        ladder.addLadderGrid(coil);

        ladder.connectGrids();
        assertTrue(ladder.connectLadder(map, null));
        ladder.run(map, CYCLE_TIME);
        assertEquals(1.0, map.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).get("Y0").getValue());
    }
}
