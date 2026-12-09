package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import ken.mizoguch.decotofu.I18n;

/**
 * Single source of truth for all user-enterable ladder block commands, categories,
 * placement constraints, menu labels, and syntax hints.
 */
final class LadderCommandCatalog {

    enum Category {
        CONTACT,
        COMPARISON,
        OUTPUT,
        TIMER_COUNTER,
        DATA,
        BLOCK,
        ARITHMETIC,
        MATH,
        BITWISE,
        PROCESS,
        CONTROL,
        OTHER;

        String title() {
            return I18n.get("command.cat." + name());
        }
    }

    enum Placement {
        CONTACT_SIDE,
        OUTPUT_SIDE
    }

    record CommandSpec(
            LadderBlock block,
            Category category,
            Placement placement,
            String mnemonic,
            String inputPrefix,
            String labelKey,
            String hintKey,
            boolean separatorBefore) {

        String menuLabel() {
            return I18n.get(labelKey);
        }

        String syntaxHint() {
            return I18n.get(hintKey);
        }
    }

    private static final String DEFAULT_HINT_KEY = "command.defaultHint";

    private static final List<CommandSpec> ENTRIES = List.of(
            // Contact (CONTACT_SIDE)
            spec(LadderBlock.LOAD, Category.CONTACT, Placement.CONTACT_SIDE, "LD", "LD ", false),
            spec(LadderBlock.LOAD_NOT, Category.CONTACT, Placement.CONTACT_SIDE, "/LD", "/LD ", false),
            spec(LadderBlock.LOAD_RISING, Category.CONTACT, Placement.CONTACT_SIDE, "@LD", "@LD ", false),
            spec(LadderBlock.LOAD_RISING_NOT, Category.CONTACT, Placement.CONTACT_SIDE, "/@LD", "/@LD ", false),
            spec(LadderBlock.LOAD_FALLING, Category.CONTACT, Placement.CONTACT_SIDE, "%LD", "%LD ", false),
            spec(LadderBlock.LOAD_FALLING_NOT, Category.CONTACT, Placement.CONTACT_SIDE, "/%LD", "/%LD ", false),
            spec(LadderBlock.LOGIC_INVERT, Category.CONTACT, Placement.CONTACT_SIDE, "INV", "INV", true),
            spec(LadderBlock.PULSE_RISING, Category.CONTACT, Placement.CONTACT_SIDE, "MEP", "MEP", false),
            spec(LadderBlock.PULSE_FALLING, Category.CONTACT, Placement.CONTACT_SIDE, "MEF", "MEF", false),
            spec(LadderBlock.ALWAYS_ON, Category.CONTACT, Placement.CONTACT_SIDE, "ON", "ON", true),
            spec(LadderBlock.ALWAYS_OFF, Category.CONTACT, Placement.CONTACT_SIDE, "OFF", "OFF", false),
            spec(LadderBlock.FIRST_SCAN, Category.CONTACT, Placement.CONTACT_SIDE, "FIRST", "FIRST", false),
            spec(LadderBlock.CLOCK_100MS, Category.CONTACT, Placement.CONTACT_SIDE, "P01S", "P01S", true),
            spec(LadderBlock.CLOCK_1S, Category.CONTACT, Placement.CONTACT_SIDE, "P1S", "P1S", false),

            // Comparison (CONTACT_SIDE)
            spec(LadderBlock.COMPARISON_EQUAL, Category.COMPARISON, Placement.CONTACT_SIDE, "=", "= ", false),
            spec(LadderBlock.COMPARISON_NOT_EQUAL, Category.COMPARISON, Placement.CONTACT_SIDE, "<>", "<> ", false),
            spec(LadderBlock.COMPARISON_LESS, Category.COMPARISON, Placement.CONTACT_SIDE, "<", "< ", false),
            spec(LadderBlock.COMPARISON_LESS_EQUAL, Category.COMPARISON, Placement.CONTACT_SIDE, "<=", "<= ", false),
            spec(LadderBlock.COMPARISON_GREATER, Category.COMPARISON, Placement.CONTACT_SIDE, ">", "> ", false),
            spec(LadderBlock.COMPARISON_GREATER_EQUAL, Category.COMPARISON, Placement.CONTACT_SIDE, ">=", ">= ", false),
            spec(LadderBlock.COMPARISON_IN_RANGE, Category.COMPARISON, Placement.CONTACT_SIDE, "RNG", "RNG ", false),
            spec(LadderBlock.COMPARISON_OUT_RANGE, Category.COMPARISON, Placement.CONTACT_SIDE, "/RNG", "/RNG ", false),
            spec(LadderBlock.COMPARISON_AND_BITS, Category.COMPARISON, Placement.CONTACT_SIDE, "&", "& ", true),
            spec(LadderBlock.COMPARISON_OR_BITS, Category.COMPARISON, Placement.CONTACT_SIDE, "|", "| ", false),
            spec(LadderBlock.COMPARISON_XOR_BITS, Category.COMPARISON, Placement.CONTACT_SIDE, "^", "^ ", false),
            spec(LadderBlock.COMPARISON_BIT_TEST, Category.COMPARISON, Placement.CONTACT_SIDE, "BIT", "BIT ", false),
            spec(LadderBlock.COMPARISON_BIT_TEST_NOT, Category.COMPARISON, Placement.CONTACT_SIDE, "/BIT", "/BIT ", false),

            // Output (OUTPUT_SIDE)
            spec(LadderBlock.OUT, Category.OUTPUT, Placement.OUTPUT_SIDE, "OUT", "OUT ", false),
            spec(LadderBlock.OUT_NOT, Category.OUTPUT, Placement.OUTPUT_SIDE, "/OUT", "/OUT ", false),
            spec(LadderBlock.OUT_RISING, Category.OUTPUT, Placement.OUTPUT_SIDE, "@OUT", "@OUT ", false),
            spec(LadderBlock.OUT_RISING_NOT, Category.OUTPUT, Placement.OUTPUT_SIDE, "/@OUT", "/@OUT ", false),
            spec(LadderBlock.OUT_FALLING, Category.OUTPUT, Placement.OUTPUT_SIDE, "%OUT", "%OUT ", false),
            spec(LadderBlock.OUT_FALLING_NOT, Category.OUTPUT, Placement.OUTPUT_SIDE, "/%OUT", "/%OUT ", false),
            spec(LadderBlock.SET, Category.OUTPUT, Placement.OUTPUT_SIDE, "SET", "SET ", true),
            spec(LadderBlock.RESET, Category.OUTPUT, Placement.OUTPUT_SIDE, "RES", "RES ", false),
            spec(LadderBlock.ALTERNATE, Category.OUTPUT, Placement.OUTPUT_SIDE, "ALT", "ALT ", false),
            spec(LadderBlock.SR_LATCH, Category.OUTPUT, Placement.OUTPUT_SIDE, "SR", "SR ", false),
            spec(LadderBlock.RS_LATCH, Category.OUTPUT, Placement.OUTPUT_SIDE, "RS", "RS ", false),
            spec(LadderBlock.BIT_SET, Category.OUTPUT, Placement.OUTPUT_SIDE, "BSET", "BSET ", true),
            spec(LadderBlock.BIT_RESET, Category.OUTPUT, Placement.OUTPUT_SIDE, "BRST", "BRST ", false),
            spec(LadderBlock.BIT_INVERT, Category.OUTPUT, Placement.OUTPUT_SIDE, "BINV", "BINV ", false),

            // Timer / Counter (OUTPUT_SIDE)
            spec(LadderBlock.TIMER, Category.TIMER_COUNTER, Placement.OUTPUT_SIDE, "TIM", "TIM ", false),
            spec(LadderBlock.TIMER_NOT, Category.TIMER_COUNTER, Placement.OUTPUT_SIDE, "/TIM", "/TIM ", false),
            spec(LadderBlock.TIMER_OFF, Category.TIMER_COUNTER, Placement.OUTPUT_SIDE, "TOF", "TOF ", false),
            spec(LadderBlock.TIMER_RETENTIVE, Category.TIMER_COUNTER, Placement.OUTPUT_SIDE, "RTO", "RTO ", false),
            spec(LadderBlock.TIMER_PULSE, Category.TIMER_COUNTER, Placement.OUTPUT_SIDE, "TP", "TP ", false),
            spec(LadderBlock.TIMER_BLINK, Category.TIMER_COUNTER, Placement.OUTPUT_SIDE, "BLINK", "BLINK ", false),
            spec(LadderBlock.COUNTER, Category.TIMER_COUNTER, Placement.OUTPUT_SIDE, "CNT", "CNT ", true),
            spec(LadderBlock.COUNTER_NOT, Category.TIMER_COUNTER, Placement.OUTPUT_SIDE, "/CNT", "/CNT ", false),
            spec(LadderBlock.COUNTER_DOWN, Category.TIMER_COUNTER, Placement.OUTPUT_SIDE, "CTD", "CTD ", false),
            spec(LadderBlock.COUNTER_UP_DOWN, Category.TIMER_COUNTER, Placement.OUTPUT_SIDE, "CTUD", "CTUD ", false),

            // Data Transfer / Selection / Conversion (OUTPUT_SIDE)
            spec(LadderBlock.MOVE, Category.DATA, Placement.OUTPUT_SIDE, "MOV", "MOV ", false),
            spec(LadderBlock.EXCHANGE, Category.DATA, Placement.OUTPUT_SIDE, "XCH", "XCH ", false),
            spec(LadderBlock.SELECT, Category.DATA, Placement.OUTPUT_SIDE, "SEL", "SEL ", false),
            spec(LadderBlock.LIMIT, Category.DATA, Placement.OUTPUT_SIDE, "LIM", "LIM ", false),
            spec(LadderBlock.SCALE, Category.DATA, Placement.OUTPUT_SIDE, "SCL", "SCL ", false),
            spec(LadderBlock.COMPARE_3WAY, Category.DATA, Placement.OUTPUT_SIDE, "CMP", "CMP ", false),
            spec(LadderBlock.ZONE_COMPARE, Category.DATA, Placement.OUTPUT_SIDE, "ZCP", "ZCP ", false),
            spec(LadderBlock.TO_BCD, Category.DATA, Placement.OUTPUT_SIDE, "BCD", "BCD ", true),
            spec(LadderBlock.FROM_BCD, Category.DATA, Placement.OUTPUT_SIDE, "BIN", "BIN ", false),
            spec(LadderBlock.TO_GRAY, Category.DATA, Placement.OUTPUT_SIDE, "GRAY", "GRAY ", false),
            spec(LadderBlock.FROM_GRAY, Category.DATA, Placement.OUTPUT_SIDE, "GBIN", "GBIN ", false),
            spec(LadderBlock.TRUNC, Category.DATA, Placement.OUTPUT_SIDE, "INT", "INT ", true),
            spec(LadderBlock.ROUND, Category.DATA, Placement.OUTPUT_SIDE, "ROUND", "ROUND ", false),
            spec(LadderBlock.FLOOR, Category.DATA, Placement.OUTPUT_SIDE, "FLR", "FLR ", false),
            spec(LadderBlock.CEIL, Category.DATA, Placement.OUTPUT_SIDE, "CEIL", "CEIL ", false),
            spec(LadderBlock.TO_DEG, Category.DATA, Placement.OUTPUT_SIDE, "DEG", "DEG ", true),
            spec(LadderBlock.TO_RAD, Category.DATA, Placement.OUTPUT_SIDE, "RAD", "RAD ", false),
            spec(LadderBlock.TIME_READ, Category.DATA, Placement.OUTPUT_SIDE, "TRD", "TRD ", true),
            spec(LadderBlock.SCAN_TIME, Category.DATA, Placement.OUTPUT_SIDE, "SCAN", "SCAN ", false),

            // Block / Array / Queue / Shift (OUTPUT_SIDE)
            spec(LadderBlock.BLOCK_MOVE, Category.BLOCK, Placement.OUTPUT_SIDE, "BMOV", "BMOV ", false),
            spec(LadderBlock.FILL_MOVE, Category.BLOCK, Placement.OUTPUT_SIDE, "FMOV", "FMOV ", false),
            spec(LadderBlock.ZONE_SET, Category.BLOCK, Placement.OUTPUT_SIDE, "ZSET", "ZSET ", false),
            spec(LadderBlock.ZONE_RESET, Category.BLOCK, Placement.OUTPUT_SIDE, "ZRST", "ZRST ", false),
            spec(LadderBlock.ARRAY_SUM, Category.BLOCK, Placement.OUTPUT_SIDE, "SUM", "SUM ", true),
            spec(LadderBlock.ARRAY_MEAN, Category.BLOCK, Placement.OUTPUT_SIDE, "MEAN", "MEAN ", false),
            spec(LadderBlock.ARRAY_MIN, Category.BLOCK, Placement.OUTPUT_SIDE, "AMIN", "AMIN ", false),
            spec(LadderBlock.ARRAY_MAX, Category.BLOCK, Placement.OUTPUT_SIDE, "AMAX", "AMAX ", false),
            spec(LadderBlock.ARRAY_SORT, Category.BLOCK, Placement.OUTPUT_SIDE, "SORT", "SORT ", false),
            spec(LadderBlock.ARRAY_SEARCH, Category.BLOCK, Placement.OUTPUT_SIDE, "SER", "SER ", false),
            spec(LadderBlock.MULTIPLEX, Category.BLOCK, Placement.OUTPUT_SIDE, "MUX", "MUX ", true),
            spec(LadderBlock.DEMULTIPLEX, Category.BLOCK, Placement.OUTPUT_SIDE, "DMUX", "DMUX ", false),
            spec(LadderBlock.FIFO_WRITE, Category.BLOCK, Placement.OUTPUT_SIDE, "FIFW", "FIFW ", true),
            spec(LadderBlock.FIFO_READ, Category.BLOCK, Placement.OUTPUT_SIDE, "FIFR", "FIFR ", false),
            spec(LadderBlock.LIFO_READ, Category.BLOCK, Placement.OUTPUT_SIDE, "LIFR", "LIFR ", false),
            spec(LadderBlock.BIT_SHIFT_LEFT, Category.BLOCK, Placement.OUTPUT_SIDE, "SFTL", "SFTL ", true),
            spec(LadderBlock.BIT_SHIFT_RIGHT, Category.BLOCK, Placement.OUTPUT_SIDE, "SFTR", "SFTR ", false),
            spec(LadderBlock.WORD_SHIFT_LEFT, Category.BLOCK, Placement.OUTPUT_SIDE, "WSFL", "WSFL ", false),
            spec(LadderBlock.WORD_SHIFT_RIGHT, Category.BLOCK, Placement.OUTPUT_SIDE, "WSFR", "WSFR ", false),

            // Arithmetic (OUTPUT_SIDE)
            spec(LadderBlock.ADDITION, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "ADD", "ADD ", false),
            spec(LadderBlock.SUBTRACTION, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "SUB", "SUB ", false),
            spec(LadderBlock.MULTIPLICATION, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "MUL", "MUL ", false),
            spec(LadderBlock.DIVISION, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "DIV", "DIV ", false),
            spec(LadderBlock.MODULO, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "MOD", "MOD ", false),
            spec(LadderBlock.INCREMENT, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "INC", "INC ", true),
            spec(LadderBlock.DECREMENT, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "DEC", "DEC ", false),
            spec(LadderBlock.MINIMUM, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "MIN", "MIN ", true),
            spec(LadderBlock.MAXIMUM, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "MAX", "MAX ", false),
            spec(LadderBlock.ABSOLUTE, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "ABS", "ABS ", false),
            spec(LadderBlock.NEGATE, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "NEG", "NEG ", false),
            spec(LadderBlock.SIGN, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "SIGN", "SIGN ", false),
            spec(LadderBlock.AVERAGE, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "AVE", "AVE ", true),
            spec(LadderBlock.SQRT, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "SQR", "SQR ", false),
            spec(LadderBlock.POWER, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "POW", "POW ", false),
            spec(LadderBlock.RANDOM, Category.ARITHMETIC, Placement.OUTPUT_SIDE, "RND", "RND ", false),

            // Advanced Math (OUTPUT_SIDE)
            spec(LadderBlock.SIGMOID, Category.MATH, Placement.OUTPUT_SIDE, "SIG", "SIG ", false),
            spec(LadderBlock.EXP, Category.MATH, Placement.OUTPUT_SIDE, "EXP", "EXP ", true),
            spec(LadderBlock.LN, Category.MATH, Placement.OUTPUT_SIDE, "LN", "LN ", false),
            spec(LadderBlock.LOG10, Category.MATH, Placement.OUTPUT_SIDE, "LOG", "LOG ", false),
            spec(LadderBlock.SIN, Category.MATH, Placement.OUTPUT_SIDE, "SIN", "SIN ", true),
            spec(LadderBlock.COS, Category.MATH, Placement.OUTPUT_SIDE, "COS", "COS ", false),
            spec(LadderBlock.TAN, Category.MATH, Placement.OUTPUT_SIDE, "TAN", "TAN ", false),
            spec(LadderBlock.ASIN, Category.MATH, Placement.OUTPUT_SIDE, "ASIN", "ASIN ", true),
            spec(LadderBlock.ACOS, Category.MATH, Placement.OUTPUT_SIDE, "ACOS", "ACOS ", false),
            spec(LadderBlock.ATAN, Category.MATH, Placement.OUTPUT_SIDE, "ATAN", "ATAN ", false),
            spec(LadderBlock.ATAN2, Category.MATH, Placement.OUTPUT_SIDE, "ATAN2", "ATAN2 ", false),
            spec(LadderBlock.HYPOT, Category.MATH, Placement.OUTPUT_SIDE, "HYPOT", "HYPOT ", false),

            // Bitwise (OUTPUT_SIDE)
            spec(LadderBlock.AND_BITS, Category.BITWISE, Placement.OUTPUT_SIDE, "AND", "AND ", false),
            spec(LadderBlock.OR_BITS, Category.BITWISE, Placement.OUTPUT_SIDE, "OR", "OR ", false),
            spec(LadderBlock.XOR_BITS, Category.BITWISE, Placement.OUTPUT_SIDE, "XOR", "XOR ", false),
            spec(LadderBlock.NOT_BITS, Category.BITWISE, Placement.OUTPUT_SIDE, "NOT", "NOT ", false),
            spec(LadderBlock.NAND_BITS, Category.BITWISE, Placement.OUTPUT_SIDE, "NAND", "NAND ", false),
            spec(LadderBlock.NOR_BITS, Category.BITWISE, Placement.OUTPUT_SIDE, "NOR", "NOR ", false),
            spec(LadderBlock.XNOR_BITS, Category.BITWISE, Placement.OUTPUT_SIDE, "XNOR", "XNOR ", false),
            spec(LadderBlock.SHIFT_LEFT_BITS, Category.BITWISE, Placement.OUTPUT_SIDE, "SFL", "SFL ", true),
            spec(LadderBlock.SHIFT_RIGHT_BITS, Category.BITWISE, Placement.OUTPUT_SIDE, "SFR", "SFR ", false),
            spec(LadderBlock.SHIFT_RIGHT_UNSIGNED, Category.BITWISE, Placement.OUTPUT_SIDE, "SLR", "SLR ", false),
            spec(LadderBlock.ROTATE_LEFT, Category.BITWISE, Placement.OUTPUT_SIDE, "ROL", "ROL ", true),
            spec(LadderBlock.ROTATE_RIGHT, Category.BITWISE, Placement.OUTPUT_SIDE, "ROR", "ROR ", false),
            spec(LadderBlock.SWAP_BYTES, Category.BITWISE, Placement.OUTPUT_SIDE, "SWAP", "SWAP ", false),
            spec(LadderBlock.BIT_REVERSE, Category.BITWISE, Placement.OUTPUT_SIDE, "BREV", "BREV ", false),
            spec(LadderBlock.BIT_COUNT, Category.BITWISE, Placement.OUTPUT_SIDE, "BCNT", "BCNT ", true),
            spec(LadderBlock.DECODE, Category.BITWISE, Placement.OUTPUT_SIDE, "DECO", "DECO ", false),
            spec(LadderBlock.ENCODE, Category.BITWISE, Placement.OUTPUT_SIDE, "ENCO", "ENCO ", false),

            // Process / Analog Control (OUTPUT_SIDE)
            spec(LadderBlock.PID_CONTROL, Category.PROCESS, Placement.OUTPUT_SIDE, "PID", "PID ", false),
            spec(LadderBlock.RAMP, Category.PROCESS, Placement.OUTPUT_SIDE, "RAMP", "RAMP ", false),
            spec(LadderBlock.HYSTERESIS, Category.PROCESS, Placement.OUTPUT_SIDE, "HYST", "HYST ", false),
            spec(LadderBlock.DEADBAND, Category.PROCESS, Placement.OUTPUT_SIDE, "DEAD", "DEAD ", false),
            spec(LadderBlock.LOW_PASS_FILTER, Category.PROCESS, Placement.OUTPUT_SIDE, "LPF", "LPF ", false),

            // Control (OUTPUT_SIDE)
            spec(LadderBlock.MASTER_CONTROL, Category.CONTROL, Placement.OUTPUT_SIDE, "MC", "MC ", false),
            spec(LadderBlock.MASTER_CONTROL_RESET, Category.CONTROL, Placement.OUTPUT_SIDE, "MCR", "MCR ", false),
            spec(LadderBlock.JUMP, Category.CONTROL, Placement.OUTPUT_SIDE, "JMP", "JMP ", true),
            spec(LadderBlock.LABEL, Category.CONTROL, Placement.OUTPUT_SIDE, "LBL", "LBL ", false),
            spec(LadderBlock.CALL, Category.CONTROL, Placement.OUTPUT_SIDE, "CALL", "CALL ", true),
            spec(LadderBlock.SUBROUTINE, Category.CONTROL, Placement.OUTPUT_SIDE, "SBR", "SBR ", false),
            spec(LadderBlock.RETURN, Category.CONTROL, Placement.OUTPUT_SIDE, "RET", "RET", false),
            spec(LadderBlock.FOR_LOOP, Category.CONTROL, Placement.OUTPUT_SIDE, "FOR", "FOR ", true),
            spec(LadderBlock.NEXT_LOOP, Category.CONTROL, Placement.OUTPUT_SIDE, "NEXT", "NEXT", false),
            spec(LadderBlock.BREAK_LOOP, Category.CONTROL, Placement.OUTPUT_SIDE, "BREAK", "BREAK", false),
            spec(LadderBlock.END, Category.CONTROL, Placement.OUTPUT_SIDE, "END", "END", true),
            spec(LadderBlock.NOP, Category.CONTROL, Placement.OUTPUT_SIDE, "NOP", "NOP", false),

            // Other
            spec(LadderBlock.BLOCK_COMMENT, Category.OTHER, Placement.CONTACT_SIDE, ";", ";", false),
            spec(LadderBlock.SCRIPT, Category.OTHER, Placement.OUTPUT_SIDE, "SCR", "SCR ", false));

    private static final Map<LadderBlock, CommandSpec> BY_BLOCK = buildByBlock();
    private static final Map<Category, List<CommandSpec>> BY_CATEGORY = buildByCategory();

    private LadderCommandCatalog() {
    }

    private static CommandSpec spec(LadderBlock block, Category category, Placement placement,
            String mnemonic, String inputPrefix, boolean separatorBefore) {
        return new CommandSpec(block, category, placement, mnemonic, inputPrefix,
                "command.label." + block.name(), "command.hint." + block.name(), separatorBefore);
    }

    private static Map<LadderBlock, CommandSpec> buildByBlock() {
        Map<LadderBlock, CommandSpec> map = new EnumMap<>(LadderBlock.class);
        for (CommandSpec entry : ENTRIES) {
            map.put(entry.block(), entry);
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<Category, List<CommandSpec>> buildByCategory() {
        Map<Category, List<CommandSpec>> grouped = new EnumMap<>(Category.class);
        for (Category category : Category.values()) {
            grouped.put(category, new ArrayList<>());
        }
        for (CommandSpec entry : ENTRIES) {
            grouped.get(entry.category()).add(entry);
        }
        Map<Category, List<CommandSpec>> immutable = new EnumMap<>(Category.class);
        for (Map.Entry<Category, List<CommandSpec>> entry : grouped.entrySet()) {
            immutable.put(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
        }
        return Collections.unmodifiableMap(immutable);
    }

    static List<CommandSpec> entries() {
        return ENTRIES;
    }

    static List<CommandSpec> entries(Category category) {
        List<CommandSpec> list = (category != null) ? BY_CATEGORY.get(category) : null;
        return (list != null) ? list : List.of();
    }

    static CommandSpec findByBlock(LadderBlock block) {
        return (block != null) ? BY_BLOCK.get(block) : null;
    }

    static CommandSpec findByInput(String rawInput) {
        if (rawInput == null) {
            return null;
        }
        String trimmed = rawInput.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.startsWith(";")) {
            return BY_BLOCK.get(LadderBlock.BLOCK_COMMENT);
        }
        int tokenEnd = 0;
        while (tokenEnd < trimmed.length()) {
            char ch = trimmed.charAt(tokenEnd);
            if (Character.isWhitespace(ch) || (ch == ';')) {
                break;
            }
            tokenEnd++;
        }
        if (tokenEnd == 0) {
            return null;
        }
        LadderBlock block = LadderBlock.get(trimmed.substring(0, tokenEnd));
        return (block != LadderBlock.EMPTY) ? BY_BLOCK.get(block) : null;
    }

    static String hintForInput(String rawInput) {
        CommandSpec spec = findByInput(rawInput);
        return (spec != null) ? spec.syntaxHint() : I18n.get(DEFAULT_HINT_KEY);
    }
}
