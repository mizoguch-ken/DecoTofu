package ken.mizoguch.ladders;

import com.github.difflib.DiffUtils;
import com.github.difflib.patch.AbstractDelta;
import com.github.difflib.patch.Chunk;
import com.github.difflib.patch.DeltaType;
import com.github.difflib.patch.Patch;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Computes structural row-aligned ladder diagram and I/O comment differences
 * without cascading row-index shifts across inserted or deleted rungs.
 */
final class LadderDiffEngine {

    record CellDiff(
            int tabIndex,
            String tabName,
            int origColumn,
            int origRow,
            int revColumn,
            int revRow,
            LadderGridPane.DifferenceType type) {
    }

    record IoCommentDiff(
            int scopeIdx,
            String address,
            String originalComment,
            String revisedComment,
            Double originalValue,
            Double revisedValue,
            LadderGridPane.DifferenceType type) {
    }

    record TabDiffResult(
            int tabIndex,
            String tabName,
            LadderGridPane.DifferenceType tabStatus,
            List<CellDiff> cellDiffs,
            int insertCount,
            int deleteCount,
            int changeCount) {
    }

    record DiffSummary(
            List<TabDiffResult> tabs,
            List<IoCommentDiff> commentDiffs,
            int totalInserts,
            int totalDeletes,
            int totalChanges) {

        boolean isEmpty() {
            return (totalInserts == 0) && (totalDeletes == 0) && (totalChanges == 0) && commentDiffs.isEmpty();
        }
    }

    private LadderDiffEngine() {
    }

    static DiffSummary compute(LadderJson original, LadderJson revised) {
        List<LadderJsonLadder> origLadders = (original != null && original.getLadders() != null)
                ? original.getLadders()
                : List.of();
        List<LadderJsonLadder> revLadders = (revised != null && revised.getLadders() != null)
                ? revised.getLadders()
                : List.of();

        Map<String, LadderJsonLadder> revByName = new LinkedHashMap<>();
        for (LadderJsonLadder rev : revLadders) {
            if (rev != null) {
                revByName.put(tabKey(rev), rev);
            }
        }

        List<LadderPair> pairs = new ArrayList<>();
        Set<String> seenKeys = new LinkedHashSet<>();
        for (LadderJsonLadder orig : origLadders) {
            if (orig == null) {
                continue;
            }
            String key = tabKey(orig);
            seenKeys.add(key);
            pairs.add(new LadderPair(key, orig, revByName.get(key)));
        }
        for (LadderJsonLadder rev : revLadders) {
            if (rev == null) {
                continue;
            }
            String key = tabKey(rev);
            if (seenKeys.add(key)) {
                pairs.add(new LadderPair(key, null, rev));
            }
        }

        List<TabDiffResult> tabResults = new ArrayList<>();
        int totalInserts = 0;
        int totalDeletes = 0;
        int totalChanges = 0;

        for (int i = 0; i < pairs.size(); i++) {
            LadderPair pair = pairs.get(i);
            TabDiffResult result = computeTabDiff(i, pair.name, pair.original, pair.revised);
            tabResults.add(result);
            totalInserts += result.insertCount();
            totalDeletes += result.deleteCount();
            totalChanges += result.changeCount();
        }

        List<IoCommentDiff> commentDiffs = computeCommentDiffs(original, revised, origLadders, revLadders);
        return new DiffSummary(
                Collections.unmodifiableList(tabResults),
                Collections.unmodifiableList(commentDiffs),
                totalInserts,
                totalDeletes,
                totalChanges);
    }

    private static TabDiffResult computeTabDiff(int tabIndex, String tabName,
            LadderJsonLadder orig, LadderJsonLadder rev) {
        if (orig == null) {
            List<CellDiff> diffs = new ArrayList<>();
            Map<Integer, Map<Integer, LadderJsonBlock>> revGrid = indexBlocksByRowCol(rev);
            for (Map.Entry<Integer, Map<Integer, LadderJsonBlock>> rowEntry : revGrid.entrySet()) {
                for (Map.Entry<Integer, LadderJsonBlock> cellEntry : rowEntry.getValue().entrySet()) {
                    if (isNonEmptyBlock(cellEntry.getValue())) {
                        diffs.add(new CellDiff(tabIndex, tabName, -1, -1,
                                cellEntry.getKey(), rowEntry.getKey(), LadderGridPane.DifferenceType.INSERT));
                    }
                }
            }
            return new TabDiffResult(tabIndex, tabName, LadderGridPane.DifferenceType.INSERT,
                    Collections.unmodifiableList(diffs), diffs.size(), 0, 0);
        }

        if (rev == null) {
            List<CellDiff> diffs = new ArrayList<>();
            Map<Integer, Map<Integer, LadderJsonBlock>> origGrid = indexBlocksByRowCol(orig);
            for (Map.Entry<Integer, Map<Integer, LadderJsonBlock>> rowEntry : origGrid.entrySet()) {
                for (Map.Entry<Integer, LadderJsonBlock> cellEntry : rowEntry.getValue().entrySet()) {
                    if (isNonEmptyBlock(cellEntry.getValue())) {
                        diffs.add(new CellDiff(tabIndex, tabName, cellEntry.getKey(), rowEntry.getKey(),
                                -1, -1, LadderGridPane.DifferenceType.DELETE));
                    }
                }
            }
            return new TabDiffResult(tabIndex, tabName, LadderGridPane.DifferenceType.DELETE,
                    Collections.unmodifiableList(diffs), 0, diffs.size(), 0);
        }

        Map<Integer, Map<Integer, LadderJsonBlock>> origGrid = indexBlocksByRowCol(orig);
        Map<Integer, Map<Integer, LadderJsonBlock>> revGrid = indexBlocksByRowCol(rev);

        int maxOrigRow = Math.max((orig.getRow() != null) ? orig.getRow() - 1 : 0, maxKey(origGrid));
        int maxRevRow = Math.max((rev.getRow() != null) ? rev.getRow() - 1 : 0, maxKey(revGrid));

        List<String> origSignatures = buildRowSignatures(origGrid, maxOrigRow);
        List<String> revSignatures = buildRowSignatures(revGrid, maxRevRow);

        Patch<String> patch = DiffUtils.diff(origSignatures, revSignatures);
        List<CellDiff> diffs = new ArrayList<>();
        int inserts = 0;
        int deletes = 0;
        int changes = 0;

        for (AbstractDelta<String> delta : patch.getDeltas()) {
            Chunk<String> src = delta.getSource();
            Chunk<String> tgt = delta.getTarget();
            int origStartRow = src.getPosition() + 1;
            int revStartRow = tgt.getPosition() + 1;
            int origRows = src.getLines().size();
            int revRows = tgt.getLines().size();

            if (delta.getType() == DeltaType.INSERT) {
                for (int rOff = 0; rOff < revRows; rOff++) {
                    int revRow = revStartRow + rOff;
                    for (Map.Entry<Integer, LadderJsonBlock> e : revGrid.getOrDefault(revRow, Map.of()).entrySet()) {
                        if (isNonEmptyBlock(e.getValue())) {
                            diffs.add(new CellDiff(tabIndex, tabName, -1, -1, e.getKey(), revRow,
                                    LadderGridPane.DifferenceType.INSERT));
                            inserts++;
                        }
                    }
                }
            } else if (delta.getType() == DeltaType.DELETE) {
                for (int rOff = 0; rOff < origRows; rOff++) {
                    int origRow = origStartRow + rOff;
                    for (Map.Entry<Integer, LadderJsonBlock> e : origGrid.getOrDefault(origRow, Map.of()).entrySet()) {
                        if (isNonEmptyBlock(e.getValue())) {
                            diffs.add(new CellDiff(tabIndex, tabName, e.getKey(), origRow, -1, -1,
                                    LadderGridPane.DifferenceType.DELETE));
                            deletes++;
                        }
                    }
                }
            } else if (delta.getType() == DeltaType.CHANGE) {
                int paired = Math.min(origRows, revRows);
                for (int p = 0; p < paired; p++) {
                    int origRow = origStartRow + p;
                    int revRow = revStartRow + p;
                    Map<Integer, LadderJsonBlock> oRowMap = origGrid.getOrDefault(origRow, Map.of());
                    Map<Integer, LadderJsonBlock> rRowMap = revGrid.getOrDefault(revRow, Map.of());
                    Set<Integer> cols = new LinkedHashSet<>(oRowMap.keySet());
                    cols.addAll(rRowMap.keySet());
                    List<Integer> sortedCols = new ArrayList<>(cols);
                    Collections.sort(sortedCols);

                    for (int col : sortedCols) {
                        LadderJsonBlock oBlock = oRowMap.get(col);
                        LadderJsonBlock rBlock = rRowMap.get(col);
                        boolean oHas = isNonEmptyBlock(oBlock);
                        boolean rHas = isNonEmptyBlock(rBlock);
                        if (!oHas && rHas) {
                            diffs.add(new CellDiff(tabIndex, tabName, -1, -1, col, revRow,
                                    LadderGridPane.DifferenceType.INSERT));
                            inserts++;
                        } else if (oHas && !rHas) {
                            diffs.add(new CellDiff(tabIndex, tabName, col, origRow, -1, -1,
                                    LadderGridPane.DifferenceType.DELETE));
                            deletes++;
                        } else if (oHas && rHas && !canonicalBlock(oBlock).equals(canonicalBlock(rBlock))) {
                            diffs.add(new CellDiff(tabIndex, tabName, col, origRow, col, revRow,
                                    LadderGridPane.DifferenceType.CHANGE));
                            changes++;
                        }
                    }
                }
                for (int p = paired; p < origRows; p++) {
                    int origRow = origStartRow + p;
                    for (Map.Entry<Integer, LadderJsonBlock> e : origGrid.getOrDefault(origRow, Map.of()).entrySet()) {
                        if (isNonEmptyBlock(e.getValue())) {
                            diffs.add(new CellDiff(tabIndex, tabName, e.getKey(), origRow, -1, -1,
                                    LadderGridPane.DifferenceType.DELETE));
                            deletes++;
                        }
                    }
                }
                for (int p = paired; p < revRows; p++) {
                    int revRow = revStartRow + p;
                    for (Map.Entry<Integer, LadderJsonBlock> e : revGrid.getOrDefault(revRow, Map.of()).entrySet()) {
                        if (isNonEmptyBlock(e.getValue())) {
                            diffs.add(new CellDiff(tabIndex, tabName, -1, -1, e.getKey(), revRow,
                                    LadderGridPane.DifferenceType.INSERT));
                            inserts++;
                        }
                    }
                }
            }
        }

        diffs.sort(Comparator
                .comparingInt((CellDiff d) -> (d.revRow() > 0) ? d.revRow() : d.origRow())
                .thenComparingInt(d -> (d.revColumn() > 0) ? d.revColumn() : d.origColumn()));

        LadderGridPane.DifferenceType status = diffs.isEmpty() ? null : LadderGridPane.DifferenceType.CHANGE;
        return new TabDiffResult(tabIndex, tabName, status, Collections.unmodifiableList(diffs),
                inserts, deletes, changes);
    }

    private static List<IoCommentDiff> computeCommentDiffs(LadderJson original, LadderJson revised,
            List<LadderJsonLadder> origLadders, List<LadderJsonLadder> revLadders) {
        Map<Integer, String> origScopeNames = buildScopeNames(origLadders);
        Map<Integer, String> revScopeNames = buildScopeNames(revLadders);

        Map<CommentKey, LadderJsonComment> origComments = indexComments(original, origScopeNames);
        Map<CommentKey, LadderJsonComment> revComments = indexComments(revised, revScopeNames);

        Set<CommentKey> allKeys = new LinkedHashSet<>(origComments.keySet());
        allKeys.addAll(revComments.keySet());

        List<IoCommentDiff> result = new ArrayList<>();
        for (CommentKey key : allKeys) {
            LadderJsonComment o = origComments.get(key);
            LadderJsonComment r = revComments.get(key);
            if ((o == null) && (r != null)) {
                result.add(new IoCommentDiff(safeInt(r.idx()), r.address(), null, r.comment(), null, r.value(),
                        LadderGridPane.DifferenceType.INSERT));
            } else if ((o != null) && (r == null)) {
                result.add(new IoCommentDiff(safeInt(o.idx()), o.address(), o.comment(), null, o.value(), null,
                        LadderGridPane.DifferenceType.DELETE));
            } else if ((o != null) && (r != null)) {
                String oc = normStr(o.comment());
                String rc = normStr(r.comment());
                if (!Objects.equals(oc, rc) || !doubleEqual(o.value(), r.value())) {
                    result.add(new IoCommentDiff(safeInt(r.idx()), r.address(), o.comment(), r.comment(),
                            o.value(), r.value(), LadderGridPane.DifferenceType.CHANGE));
                }
            }
        }
        return result;
    }

    private static Map<Integer, String> buildScopeNames(List<LadderJsonLadder> ladders) {
        Map<Integer, String> map = new HashMap<>();
        map.put(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, "@GLOBAL");
        for (LadderJsonLadder ladder : ladders) {
            if ((ladder != null) && (ladder.getIdx() != null)) {
                map.put(ladder.getIdx(), tabKey(ladder));
            }
        }
        return map;
    }

    private static Map<CommentKey, LadderJsonComment> indexComments(LadderJson json,
            Map<Integer, String> scopeNames) {
        Map<CommentKey, LadderJsonComment> map = new LinkedHashMap<>();
        if ((json == null) || (json.getComments() == null)) {
            return map;
        }
        for (LadderJsonComment c : json.getComments()) {
            if ((c == null) || (c.address() == null)) {
                continue;
            }
            int idx = safeInt(c.idx());
            String scope = scopeNames.getOrDefault(idx, "#" + idx);
            map.put(new CommentKey(scope, c.address()), c);
        }
        return map;
    }

    private static Map<Integer, Map<Integer, LadderJsonBlock>> indexBlocksByRowCol(LadderJsonLadder ladder) {
        Map<Integer, Map<Integer, LadderJsonBlock>> grid = new TreeMap<>();
        if ((ladder == null) || (ladder.getBlocks() == null)) {
            return grid;
        }
        for (LadderJsonBlock block : ladder.getBlocks()) {
            if ((block == null) || (block.getRowIndex() == null) || (block.getColumnIndex() == null)) {
                continue;
            }
            int row = block.getRowIndex();
            int col = block.getColumnIndex();
            if ((row <= 0) || (col <= 0)) {
                continue;
            }
            grid.computeIfAbsent(row, k -> new TreeMap<>()).put(col, block);
        }
        return grid;
    }

    private static List<String> buildRowSignatures(Map<Integer, Map<Integer, LadderJsonBlock>> grid, int maxRow) {
        List<String> lines = new ArrayList<>(Math.max(0, maxRow));
        for (int row = 1; row <= maxRow; row++) {
            Map<Integer, LadderJsonBlock> cells = grid.get(row);
            if ((cells == null) || cells.isEmpty()) {
                lines.add("");
                continue;
            }
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<Integer, LadderJsonBlock> entry : cells.entrySet()) {
                LadderJsonBlock block = entry.getValue();
                if (!isNonEmptyBlock(block)) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append(';');
                }
                sb.append(entry.getKey()).append('=').append(canonicalBlock(block));
            }
            lines.add(sb.toString());
        }
        return lines;
    }

    private static boolean isNonEmptyBlock(LadderJsonBlock block) {
        if (block == null) {
            return false;
        }
        String type = block.getBlock();
        boolean vertical = Boolean.TRUE.equals(block.isVertical());
        boolean verticalOr = Boolean.TRUE.equals(block.isVerticalOr());
        if ("CONTENTS".equals(type)) {
            return false;
        }
        if (((type == null) || "EMPTY".equals(type)) && !vertical && !verticalOr) {
            return false;
        }
        return true;
    }

    private static String canonicalBlock(LadderJsonBlock block) {
        StringBuilder sb = new StringBuilder();
        sb.append(normStr(block.getBlock()))
                .append('|').append(Boolean.TRUE.equals(block.isVertical()))
                .append('|').append(Boolean.TRUE.equals(block.isVerticalOr()))
                .append('|').append(normStr(block.getAddress()))
                .append('|').append(normStr(block.getComment()))
                .append('|').append(normStr(block.getBlockScript()))
                .append('|');
        List<LadderJsonBlock.JsonBlockFunction> fns = block.getBlockFunctions();
        if (fns != null) {
            for (LadderJsonBlock.JsonBlockFunction fn : fns) {
                if (fn == null) {
                    sb.append("null,");
                } else {
                    sb.append(normStr(fn.address())).append(':')
                            .append(fn.value()).append(':')
                            .append(fn.radix()).append(',');
                }
            }
        }
        return sb.toString();
    }

    private static int maxKey(Map<Integer, ?> map) {
        int max = 0;
        for (int k : map.keySet()) {
            if (k > max) {
                max = k;
            }
        }
        return max;
    }

    private static String tabKey(LadderJsonLadder ladder) {
        String name = ladder.getName();
        if ((name != null) && !name.isBlank()) {
            return name;
        }
        return "#" + safeInt(ladder.getIdx());
    }

    private static int safeInt(Integer v) {
        return (v != null) ? v : 0;
    }

    private static String normStr(String s) {
        return (s == null) ? "" : s;
    }

    private static boolean doubleEqual(Double a, Double b) {
        if (Objects.equals(a, b)) {
            return true;
        }
        if ((a == null) || (b == null)) {
            return false;
        }
        return Double.compare(a, b) == 0;
    }

    private record LadderPair(String name, LadderJsonLadder original, LadderJsonLadder revised) {
    }

    private record CommentKey(String scope, String address) {
    }
}
