/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the file in the editor.
 */
package ken.mizoguch.ladders;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * the blocks of a ladder : the name of the enum is the name used by the json representation of a
 * ladder, and the command is the text shown in the ladder and written by the import and the export
 * of the ladder.
 *
 * @author mizoguch-ken
 */
public enum LadderBlock {
    // Contents
    CONTENTS(""),
    // Empty
    EMPTY(""),
    // Comment
    BLOCK_COMMENT(";"),
    // Connect
    CONNECT_LINE(""),
    // Load
    LOAD("LD"),
    LOAD_NOT("/LD"),
    LOAD_RISING("@LD"),
    LOAD_RISING_NOT("/@LD"),
    LOAD_FALLING("%LD"),
    LOAD_FALLING_NOT("/%LD"),
    LOGIC_INVERT("INV"),
    PULSE_RISING("MEP"),
    PULSE_FALLING("MEF"),
    ALWAYS_ON("ON"),
    ALWAYS_OFF("OFF"),
    FIRST_SCAN("FIRST"),
    CLOCK_100MS("P01S"),
    CLOCK_1S("P1S"),
    // Out
    OUT("OUT"),
    OUT_NOT("/OUT"),
    OUT_RISING("@OUT"),
    OUT_RISING_NOT("/@OUT"),
    OUT_FALLING("%OUT"),
    OUT_FALLING_NOT("/%OUT"),
    // Load Function
    COMPARISON_EQUAL("="),
    COMPARISON_NOT_EQUAL("<>"),
    COMPARISON_LESS("<"),
    COMPARISON_LESS_EQUAL("<="),
    COMPARISON_GREATER(">"),
    COMPARISON_GREATER_EQUAL(">="),
    COMPARISON_AND_BITS("&"),
    COMPARISON_OR_BITS("|"),
    COMPARISON_XOR_BITS("^"),
    COMPARISON_IN_RANGE("RNG"),
    COMPARISON_OUT_RANGE("/RNG"),
    COMPARISON_BIT_TEST("BIT"),
    COMPARISON_BIT_TEST_NOT("/BIT"),
    // Out Function
    SET("SET"),
    RESET("RES"),
    ALTERNATE("ALT"),
    SR_LATCH("SR"),
    RS_LATCH("RS"),
    BIT_SET("BSET"),
    BIT_RESET("BRST"),
    BIT_INVERT("BINV"),
    AND_BITS("AND"),
    OR_BITS("OR"),
    XOR_BITS("XOR"),
    NOT_BITS("NOT"),
    NAND_BITS("NAND"),
    NOR_BITS("NOR"),
    XNOR_BITS("XNOR"),
    ADDITION("ADD"),
    SUBTRACTION("SUB"),
    MULTIPLICATION("MUL"),
    DIVISION("DIV"),
    MODULO("MOD"),
    INCREMENT("INC"),
    DECREMENT("DEC"),
    MINIMUM("MIN"),
    MAXIMUM("MAX"),
    ABSOLUTE("ABS"),
    NEGATE("NEG"),
    SIGN("SIGN"),
    SQRT("SQR"),
    POWER("POW"),
    AVERAGE("AVE"),
    EXP("EXP"),
    LN("LN"),
    LOG10("LOG"),
    SIN("SIN"),
    COS("COS"),
    TAN("TAN"),
    ASIN("ASIN"),
    ACOS("ACOS"),
    ATAN("ATAN"),
    ATAN2("ATAN2"),
    HYPOT("HYPOT"),
    SHIFT_LEFT_BITS("SFL"),
    SHIFT_RIGHT_BITS("SFR"),
    SHIFT_RIGHT_UNSIGNED("SLR"),
    ROTATE_LEFT("ROL"),
    ROTATE_RIGHT("ROR"),
    SWAP_BYTES("SWAP"),
    BIT_REVERSE("BREV"),
    BIT_COUNT("BCNT"),
    DECODE("DECO"),
    ENCODE("ENCO"),
    SIGMOID("SIG"),
    RANDOM("RND"),
    TIMER("TIM"),
    TIMER_NOT("/TIM"),
    TIMER_OFF("TOF"),
    TIMER_RETENTIVE("RTO"),
    TIMER_PULSE("TP"),
    TIMER_BLINK("BLINK"),
    COUNTER("CNT"),
    COUNTER_NOT("/CNT"),
    COUNTER_DOWN("CTD"),
    COUNTER_UP_DOWN("CTUD"),
    MOVE("MOV"),
    EXCHANGE("XCH"),
    SELECT("SEL"),
    LIMIT("LIM"),
    SCALE("SCL"),
    TO_BCD("BCD"),
    FROM_BCD("BIN"),
    TO_GRAY("GRAY"),
    FROM_GRAY("GBIN"),
    COMPARE_3WAY("CMP"),
    ZONE_COMPARE("ZCP"),
    TRUNC("INT"),
    ROUND("ROUND"),
    FLOOR("FLR"),
    CEIL("CEIL"),
    TO_DEG("DEG"),
    TO_RAD("RAD"),
    BLOCK_MOVE("BMOV"),
    FILL_MOVE("FMOV"),
    ZONE_RESET("ZRST"),
    ZONE_SET("ZSET"),
    ARRAY_SUM("SUM"),
    ARRAY_MEAN("MEAN"),
    ARRAY_MIN("AMIN"),
    ARRAY_MAX("AMAX"),
    ARRAY_SORT("SORT"),
    ARRAY_SEARCH("SER"),
    MULTIPLEX("MUX"),
    DEMULTIPLEX("DMUX"),
    FIFO_WRITE("FIFW"),
    FIFO_READ("FIFR"),
    LIFO_READ("LIFR"),
    BIT_SHIFT_LEFT("SFTL"),
    BIT_SHIFT_RIGHT("SFTR"),
    WORD_SHIFT_LEFT("WSFL"),
    WORD_SHIFT_RIGHT("WSFR"),
    PID_CONTROL("PID"),
    RAMP("RAMP"),
    HYSTERESIS("HYST"),
    DEADBAND("DEAD"),
    LOW_PASS_FILTER("LPF"),
    TIME_READ("TRD"),
    SCAN_TIME("SCAN"),
    MASTER_CONTROL("MC"),
    MASTER_CONTROL_RESET("MCR"),
    JUMP("JMP"),
    LABEL("LBL"),
    CALL("CALL"),
    SUBROUTINE("SBR"),
    RETURN("RET"),
    FOR_LOOP("FOR"),
    NEXT_LOOP("NEXT"),
    BREAK_LOOP("BREAK"),
    END("END"),
    NOP("NOP"),
    // Collaboration
    SCRIPT("SCR");

    private final String command_;

    /**
     * the block of every command : the first block of the enum keeps the command when several
     * blocks hold it, as the search of the blocks used to answer
     */
    private static final Map<String, LadderBlock> COMMANDS_ = new HashMap<>();
    private static final Map<String, LadderBlock> ALIASES_;

    static {
        for (LadderBlock block : LadderBlock.values()) {
            COMMANDS_.putIfAbsent(block.command_, block);
        }
        Map<String, LadderBlock> aliases = new LinkedHashMap<>();
        // Contacts & clock/pulse aliases (MELSEC / Omron / IEC / AB)
        aliases.put("LDI", LOAD_NOT);
        aliases.put("XIO", LOAD_NOT);
        aliases.put("LDN", LOAD_NOT);
        aliases.put("XIC", LOAD);
        aliases.put("LDP", LOAD_RISING);
        aliases.put("UP", LOAD_RISING);
        aliases.put("LDF", LOAD_FALLING);
        aliases.put("DOWN", LOAD_FALLING);
        aliases.put("LDPI", LOAD_RISING_NOT);
        aliases.put("LDFI", LOAD_FALLING_NOT);
        aliases.put("ONS", PULSE_RISING);
        aliases.put("R_TRIG", PULSE_RISING);
        aliases.put("OSF", PULSE_FALLING);
        aliases.put("F_TRIG", PULSE_FALLING);
        aliases.put("SM400", ALWAYS_ON);
        aliases.put("P_ON", ALWAYS_ON);
        aliases.put("SM401", ALWAYS_OFF);
        aliases.put("P_OFF", ALWAYS_OFF);
        aliases.put("SM402", FIRST_SCAN);
        aliases.put("P_FIRST_CYCLE", FIRST_SCAN);
        aliases.put("S:FS", FIRST_SCAN);
        aliases.put("FS", FIRST_SCAN);
        aliases.put("SM410", CLOCK_100MS);
        aliases.put("P_0_1S", CLOCK_100MS);
        aliases.put("SM412", CLOCK_1S);
        aliases.put("P_1S", CLOCK_1S);
        // Comparison aliases
        aliases.put("EQ", COMPARISON_EQUAL);
        aliases.put("EQU", COMPARISON_EQUAL);
        aliases.put("==", COMPARISON_EQUAL);
        aliases.put("NE", COMPARISON_NOT_EQUAL);
        aliases.put("NEQ", COMPARISON_NOT_EQUAL);
        aliases.put("!=", COMPARISON_NOT_EQUAL);
        aliases.put("LT", COMPARISON_LESS);
        aliases.put("LES", COMPARISON_LESS);
        aliases.put("LE", COMPARISON_LESS_EQUAL);
        aliases.put("LEQ", COMPARISON_LESS_EQUAL);
        aliases.put("GT", COMPARISON_GREATER);
        aliases.put("GRT", COMPARISON_GREATER);
        aliases.put("GE", COMPARISON_GREATER_EQUAL);
        aliases.put("GEQ", COMPARISON_GREATER_EQUAL);
        aliases.put("BAND", COMPARISON_IN_RANGE);
        aliases.put("TST", COMPARISON_BIT_TEST);
        // Coil / Timer / Counter aliases
        aliases.put("OTE", OUT);
        aliases.put("OUTN", OUT_NOT);
        aliases.put("PLS", OUT_RISING);
        aliases.put("DIFU", OUT_RISING);
        aliases.put("OSR", OUT_RISING);
        aliases.put("PLF", OUT_FALLING);
        aliases.put("DIFD", OUT_FALLING);
        aliases.put("OTL", SET);
        aliases.put("RST", RESET);
        aliases.put("OTU", RESET);
        aliases.put("FF", ALTERNATE);
        aliases.put("TOG", ALTERNATE);
        aliases.put("KEEP", SR_LATCH);
        aliases.put("TON", TIMER);
        aliases.put("TONR", TIMER_RETENTIVE);
        aliases.put("STIM", TIMER_RETENTIVE);
        aliases.put("TTIM", TIMER_RETENTIVE);
        aliases.put("CTU", COUNTER);
        aliases.put("FLK", TIMER_BLINK);
        aliases.put("FLICKER", TIMER_BLINK);
        // Data / Block / Shift / Queue / Process aliases
        aliases.put("MOVE", MOVE);
        aliases.put("EXCH", EXCHANGE);
        aliases.put("LIMIT", LIMIT);
        aliases.put("CLAMP", LIMIT);
        aliases.put("SCALE", SCALE);
        aliases.put("GRY", TO_GRAY);
        aliases.put("XFER", BLOCK_MOVE);
        aliases.put("COP", BLOCK_MOVE);
        aliases.put("FLL", FILL_MOVE);
        aliases.put("FILL", FILL_MOVE);
        aliases.put("RSTA", ZONE_RESET);
        aliases.put("ZRES", ZONE_RESET);
        aliases.put("SETA", ZONE_SET);
        aliases.put("WSUM", ARRAY_SUM);
        aliases.put("SRCH", ARRAY_SEARCH);
        aliases.put("FIND", ARRAY_SEARCH);
        aliases.put("FSC", ARRAY_SEARCH);
        aliases.put("SRT", ARRAY_SORT);
        aliases.put("FFL", FIFO_WRITE);
        aliases.put("PUSH", FIFO_WRITE);
        aliases.put("FFU", FIFO_READ);
        aliases.put("FIFO", FIFO_READ);
        aliases.put("LFU", LIFO_READ);
        aliases.put("FPOP", LIFO_READ);
        aliases.put("POP", LIFO_READ);
        aliases.put("LIFO", LIFO_READ);
        aliases.put("SFT", BIT_SHIFT_LEFT);
        aliases.put("BSL", BIT_SHIFT_LEFT);
        aliases.put("BSR", BIT_SHIFT_RIGHT);
        aliases.put("WSFT", WORD_SHIFT_LEFT);
        aliases.put("DEDB", DEADBAND);
        aliases.put("FILT", LOW_PASS_FILTER);
        aliases.put("EMA", LOW_PASS_FILTER);
        aliases.put("DATERD", TIME_READ);
        aliases.put("DATE", TIME_READ);
        aliases.put("RTC", TIME_READ);
        // Math / Bitwise / Control aliases
        aliases.put("SQRT", SQRT);
        aliases.put("EXPT", POWER);
        aliases.put("AVG", AVERAGE);
        aliases.put("TRUNC", TRUNC);
        aliases.put("FLOOR", FLOOR);
        aliases.put("SGN", SIGN);
        aliases.put("SHL", SHIFT_LEFT_BITS);
        aliases.put("SL", SHIFT_LEFT_BITS);
        aliases.put("SHR", SHIFT_RIGHT_BITS);
        aliases.put("ASR", SHIFT_RIGHT_BITS);
        aliases.put("LSR", SHIFT_RIGHT_UNSIGNED);
        aliases.put("WAND", AND_BITS);
        aliases.put("WOR", OR_BITS);
        aliases.put("WXOR", XOR_BITS);
        aliases.put("XNR", XNOR_BITS);
        aliases.put("CML", NOT_BITS);
        aliases.put("MVN", NOT_BITS);
        aliases.put("SUMB", BIT_COUNT);
        aliases.put("POPCNT", BIT_COUNT);
        aliases.put("FEND", END);
        aliases.put("JSR", CALL);
        aliases.put("SBS", CALL);
        aliases.put("SBN", SUBROUTINE);
        aliases.put("SUBR", SUBROUTINE);
        aliases.put("SRET", RETURN);
        aliases.put("CJ", JUMP);
        ALIASES_ = Collections.unmodifiableMap(aliases);
    }

    private LadderBlock(final String command) {
        command_ = command;
    }

    public String toCommand() {
        return command_;
    }

    /**
     * the block reads the value of its address as a contact : -| |-, -|/|- ...
     *
     * @return true when the block is a contact
     */
    public boolean isLoad() {
        return switch (this) {
            case LOAD, LOAD_NOT, LOAD_RISING, LOAD_RISING_NOT, LOAD_FALLING, LOAD_FALLING_NOT,
                    LOGIC_INVERT, PULSE_RISING, PULSE_FALLING, ALWAYS_ON, ALWAYS_OFF,
                    FIRST_SCAN, CLOCK_100MS, CLOCK_1S ->
                true;
            default ->
                false;
        };
    }

    /**
     * the block compares or calculates the value of its address : =, <>, <, &, ...
     *
     * @return true when the block is a comparison
     */
    public boolean isComparison() {
        return switch (this) {
            case COMPARISON_EQUAL, COMPARISON_NOT_EQUAL, COMPARISON_LESS, COMPARISON_LESS_EQUAL,
                    COMPARISON_GREATER, COMPARISON_GREATER_EQUAL, COMPARISON_AND_BITS,
                    COMPARISON_OR_BITS, COMPARISON_XOR_BITS,
                    COMPARISON_IN_RANGE, COMPARISON_OUT_RANGE, COMPARISON_BIT_TEST,
                    COMPARISON_BIT_TEST_NOT ->
                true;
            default ->
                false;
        };
    }

    /**
     * the block runs on the value of its address and stops the route when its value is
     * not run : a contact or a comparison
     *
     * @return true when the block is a contact or a comparison
     */
    public boolean isContact() {
        return isLoad() || isComparison();
    }

    /**
     * @return true when the block is a program flow control instruction
     */
    public boolean isControl() {
        return switch (this) {
            case MASTER_CONTROL, MASTER_CONTROL_RESET, JUMP, LABEL,
                    CALL, SUBROUTINE, RETURN, FOR_LOOP, NEXT_LOOP, BREAK_LOOP,
                    END, NOP ->
                true;
            default -> false;
        };
    }

    /**
     * @return true when the block belongs on the output side of a rung
     */
    public boolean isOutput() {
        return (this != CONTENTS) && (this != EMPTY) && (this != BLOCK_COMMENT)
                && (this != CONNECT_LINE) && !isContact();
    }

    /**
     * @return true when the block uses cumulative timer or counter state
     */
    public boolean isTimerOrCounter() {
        return switch (this) {
            case TIMER, TIMER_NOT, TIMER_OFF, TIMER_RETENTIVE, TIMER_PULSE, TIMER_BLINK,
                    COUNTER, COUNTER_NOT, COUNTER_DOWN, COUNTER_UP_DOWN ->
                true;
            default -> false;
        };
    }

    /**
     * @return true when the block accepts a primary address or label/zone/subroutine identifier
     */
    public boolean hasAddress() {
        return switch (this) {
            case CONTENTS, EMPTY, BLOCK_COMMENT, CONNECT_LINE,
                    LOGIC_INVERT, PULSE_RISING, PULSE_FALLING, ALWAYS_ON, ALWAYS_OFF,
                    FIRST_SCAN, CLOCK_100MS, CLOCK_1S,
                    RETURN, NEXT_LOOP, BREAK_LOOP, END, NOP ->
                false;
            default -> true;
        };
    }

    /**
     * @return true when the primary address refers to a registered I/O variable
     */
    public boolean usesIoAddress() {
        return hasAddress()
                && (this != MASTER_CONTROL_RESET)
                && (this != JUMP)
                && (this != LABEL)
                && (this != CALL)
                && (this != SUBROUTINE);
    }

    /**
     * @return number of function operand slots (0..3) required by this block
     */
    public int operandCount() {
        return switch (this) {
            case SELECT, LIMIT, SCALE,
                    ARRAY_SEARCH, MULTIPLEX, DEMULTIPLEX,
                    PID_CONTROL, RAMP, HYSTERESIS, DEADBAND, ZONE_COMPARE ->
                3;
            case COMPARISON_IN_RANGE, COMPARISON_OUT_RANGE,
                    AND_BITS, OR_BITS, XOR_BITS, NAND_BITS, NOR_BITS, XNOR_BITS,
                    ADDITION, SUBTRACTION, MULTIPLICATION, DIVISION, MODULO,
                    MINIMUM, MAXIMUM, AVERAGE, POWER, ATAN2, HYPOT,
                    SHIFT_LEFT_BITS, SHIFT_RIGHT_BITS, SHIFT_RIGHT_UNSIGNED,
                    ROTATE_LEFT, ROTATE_RIGHT, SIGMOID,
                    TIMER_BLINK, COUNTER_DOWN, COUNTER_UP_DOWN,
                    BLOCK_MOVE, FILL_MOVE, ARRAY_SUM, ARRAY_MEAN, ARRAY_MIN, ARRAY_MAX, ARRAY_SORT,
                    FIFO_WRITE, FIFO_READ, LIFO_READ,
                    BIT_SHIFT_LEFT, BIT_SHIFT_RIGHT, WORD_SHIFT_LEFT, WORD_SHIFT_RIGHT,
                    LOW_PASS_FILTER, COMPARE_3WAY ->
                2;
            case COMPARISON_EQUAL, COMPARISON_NOT_EQUAL, COMPARISON_LESS, COMPARISON_LESS_EQUAL,
                    COMPARISON_GREATER, COMPARISON_GREATER_EQUAL,
                    COMPARISON_AND_BITS, COMPARISON_OR_BITS, COMPARISON_XOR_BITS,
                    COMPARISON_BIT_TEST, COMPARISON_BIT_TEST_NOT,
                    SR_LATCH, RS_LATCH, BIT_SET, BIT_RESET, BIT_INVERT,
                    NOT_BITS, ABSOLUTE, NEGATE, SIGN, SQRT,
                    EXP, LN, LOG10, SIN, COS, TAN, ASIN, ACOS, ATAN,
                    SWAP_BYTES, BIT_REVERSE, BIT_COUNT, DECODE, ENCODE,
                    TIMER, TIMER_NOT, TIMER_OFF, TIMER_RETENTIVE, TIMER_PULSE,
                    COUNTER, COUNTER_NOT,
                    MOVE, EXCHANGE, TO_BCD, FROM_BCD, TO_GRAY, FROM_GRAY,
                    TRUNC, ROUND, FLOOR, CEIL, TO_DEG, TO_RAD,
                    FOR_LOOP, ZONE_RESET, ZONE_SET ->
                1;
            default -> 0;
        };
    }

    /**
     * @param slot 0-based operand slot index
     * @return true when this operand slot must reference a symbolic I/O address rather than a numeric literal
     */
    public boolean requiresAddressOperand(int slot) {
        if (slot != 0) {
            return false;
        }
        return switch (this) {
            case EXCHANGE, BLOCK_MOVE, ARRAY_SUM, ARRAY_MEAN, ARRAY_MIN, ARRAY_MAX,
                    ARRAY_SEARCH, MULTIPLEX, FIFO_READ, LIFO_READ ->
                true;
            default -> false;
        };
    }

    /**
     * @return read-only map of standard PLC vendor mnemonic aliases to canonical {@link LadderBlock} values
     */
    public static Map<String, LadderBlock> aliases() {
        return ALIASES_;
    }

    /**
     *
     * @param command command of a block, without case
     * @return the block of the command, EMPTY when no block holds the command
     */
    public static LadderBlock get(String command) {
        if (command == null) {
            return EMPTY;
        }
        String key = command.toUpperCase(Locale.ROOT);
        LadderBlock block = COMMANDS_.get(key);
        if (block != null) {
            return block;
        }
        block = ALIASES_.get(key);
        return (block != null) ? block : EMPTY;
    }
}
