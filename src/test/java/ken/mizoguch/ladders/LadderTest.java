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
}
