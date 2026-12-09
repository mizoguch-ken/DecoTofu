package ken.mizoguch.ladders;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Translates high-level Blueprint canvas operations (adding nodes, dragging
 * execution/data wires, deleting nodes) into undoable {@link LadderCommand}
 * mutations on the backing {@link LadderPane} / {@link LadderGrid}.
 */
final class LadderBlueprintEditor {

    record ActionResult(boolean changed, int targetCol, int targetRow, String messageKey, Object... messageArgs) {
        static ActionResult ok(int col, int row) {
            return new ActionResult(true, col, row, null);
        }

        static ActionResult noop() {
            return new ActionResult(false, -1, -1, null);
        }

        static ActionResult fail(String key, Object... args) {
            return new ActionResult(false, -1, -1, key, args);
        }
    }

    private LadderBlueprintEditor() {
    }

    /**
     * Checks if two Blueprint data pins can be connected by a drag wire.
     */
    static boolean isCompatibleDataConnection(
            LadderBlueprintModel.BlueprintPin a,
            LadderBlueprintModel.BlueprintPin b,
            LadderBlueprintModel.BlueprintNode nodeA,
            LadderBlueprintModel.BlueprintNode nodeB) {
        if ((a == null) || (b == null) || (nodeA == null) || (nodeB == null) || (a == b)) {
            return false;
        }
        LadderBlueprintModel.BlueprintPin outPin;
        LadderBlueprintModel.BlueprintPin inPin;
        LadderBlueprintModel.BlueprintNode outNode;
        LadderBlueprintModel.BlueprintNode inNode;
        if ((a.kind() == LadderBlueprintModel.PinKind.DATA_OUT)
                && (b.kind() == LadderBlueprintModel.PinKind.DATA_IN)) {
            outPin = a;
            outNode = nodeA;
            inPin = b;
            inNode = nodeB;
        } else if ((b.kind() == LadderBlueprintModel.PinKind.DATA_OUT)
                && (a.kind() == LadderBlueprintModel.PinKind.DATA_IN)) {
            outPin = b;
            outNode = nodeB;
            inPin = a;
            inNode = nodeA;
        } else {
            return false;
        }
        String srcAddress = outPin.address();
        if ((srcAddress == null) || srcAddress.isEmpty() || LadderNumber.isNumber(srcAddress)) {
            return false;
        }
        if (LadderBlueprintModel.isLocalAddress(srcAddress) && (outNode.ladderIdx() != inNode.ladderIdx())) {
            return false;
        }
        int slot = inPin.operandSlot();
        return (slot == -1) || ((slot >= 0) && (slot < LadderGrid.LADDER_BLOCK_FUNCTIONS));
    }

    /**
     * Checks if adding an execution edge from {@code sourceNodeId} to {@code targetNodeId}
     * would create a directed cycle in {@code graph}.
     */
    static boolean wouldCreateExecCycle(
            LadderBlueprintModel.BlueprintGraph graph,
            String sourceNodeId,
            String targetNodeId) {
        if ((graph == null) || (sourceNodeId == null) || (targetNodeId == null)) {
            return false;
        }
        if (sourceNodeId.equals(targetNodeId)) {
            return true;
        }
        Map<String, List<String>> execAdj = new HashMap<>();
        for (LadderBlueprintModel.BlueprintEdge e : graph.edges()) {
            if (e.kind() == LadderBlueprintModel.WireKind.EXEC) {
                execAdj.computeIfAbsent(e.fromNodeId(), k -> new ArrayList<>()).add(e.toNodeId());
            }
        }
        Set<String> visited = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        visited.add(targetNodeId);
        queue.add(targetNodeId);
        while (!queue.isEmpty()) {
            String cur = queue.poll();
            for (String next : execAdj.getOrDefault(cur, List.of())) {
                if (sourceNodeId.equals(next)) {
                    return true;
                }
                if (visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        return false;
    }

    /**
     * Finds a collision-free vertical routing column {@code k} ({@code cS + 1 <= k <= cT})
     * to connect a contact's output at {@code (cS, rS)} to a target block's input at {@code (cT, rT)},
     * preferring {@code cT} first and then scanning {@code cS + 1 .. cT - 1}.
     * Returns {@code -1} if no clean routing column exists without colliding with unrelated nets.
     */
    static int findCleanRoutingColumn(Ladder ladder, int cS, int rS, int cT, int rT) {
        if (ladder == null) {
            return -1;
        }
        int cols = ladder.getColumn();
        int rows = ladder.getRow();
        if ((cS < 1) || (cS >= cT) || (cT >= cols)
                || (rS < 1) || (rS >= rows) || (rT < 1) || (rT >= rows)) {
            return -1;
        }
        LadderBlueprintModel.LadderAnalysis analysis = LadderBlueprintModel.analyzeLadder(ladder);
        int outNetS = analysis.junctionNet(cS + 1, rS);
        int inNetT = analysis.junctionNet(cT, rT);

        List<Integer> candidates = new ArrayList<>();
        candidates.add(cT);
        for (int k = cS + 1; k < cT; k++) {
            candidates.add(k);
        }
        for (int k : candidates) {
            if (isRoutingColumnClean(ladder, analysis, cS, rS, cT, rT, k, outNetS, inNetT)) {
                return k;
            }
        }
        return -1;
    }

    private static boolean isRoutingColumnClean(
            Ladder ladder,
            LadderBlueprintModel.LadderAnalysis analysis,
            int cS,
            int rS,
            int cT,
            int rT,
            int k,
            int outNetS,
            int inNetT) {
        // 1. Horizontal segment along row rS from cS+1 to k-1
        for (int c = cS + 1; c < k; c++) {
            LadderGrid g = ladder.findGrid(c, rS);
            if (!isPassThroughMutableCell(g, analysis, outNetS, inNetT)) {
                return false;
            }
        }
        // 2. Horizontal segment along row rT from k to cT-1
        for (int c = k; c < cT; c++) {
            LadderGrid g = ladder.findGrid(c, rT);
            if (!isPassThroughMutableCell(g, analysis, outNetS, inNetT)) {
                return false;
            }
        }
        if (rS == rT) {
            return true;
        }
        // 3. Vertical drop along column k between rMin and rMax
        int rMin = Math.min(rS, rT);
        int rMax = Math.max(rS, rT);
        for (int r = rMin; r <= rMax; r++) {
            LadderGrid g = ladder.findGrid(k, r);
            if (g == null) {
                return false;
            }
            int net = analysis.junctionNet(k, r);
            if (r == rS) {
                if (!isAllowedNet(analysis, net, outNetS, inNetT)) {
                    return false;
                }
            } else if (r == rT) {
                if (!isAllowedNet(analysis, net, outNetS, inNetT)) {
                    return false;
                }
            } else {
                LadderBlock b = g.getBlock();
                if ((b != LadderBlock.EMPTY)
                        && !((b == LadderBlock.CONNECT_LINE) && ((net == outNetS) || (net == inNetT)))) {
                    return false;
                }
                if (!isAllowedNet(analysis, net, outNetS, inNetT)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isPassThroughMutableCell(
            LadderGrid g,
            LadderBlueprintModel.LadderAnalysis analysis,
            int outNetS,
            int inNetT) {
        if (g == null) {
            return false;
        }
        LadderBlock b = g.getBlock();
        if ((b != LadderBlock.EMPTY) && (b != LadderBlock.CONNECT_LINE)) {
            return false;
        }
        int netL = analysis.junctionNet(g.getColumnIndex(), g.getRowIndex());
        int netR = (g.getColumnIndex() + 1 < analysis.cols)
                ? analysis.junctionNet(g.getColumnIndex() + 1, g.getRowIndex())
                : -1;
        if (g.isVertical() || g.isVerticalOr() || (b == LadderBlock.CONNECT_LINE)) {
            return isAllowedNet(analysis, netL, outNetS, inNetT)
                    && ((netR < 0) || isAllowedNet(analysis, netR, outNetS, inNetT));
        }
        return isAllowedNet(analysis, netL, outNetS, inNetT);
    }

    private static boolean isAllowedNet(
            LadderBlueprintModel.LadderAnalysis analysis,
            int net,
            int outNetS,
            int inNetT) {
        if (net < 0) {
            return false;
        }
        if ((net == outNetS) || (net == inNetT)) {
            return true;
        }
        return !analysis.activeNets.contains(net);
    }

    /**
     * Finds the first row {@code >= 1} whose editable columns {@code 1 .. cols-1} are completely
     * empty and free of vertical wires, or {@code -1} when none exists.
     */
    static int findFirstEmptyRow(Ladder ladder) {
        if (ladder == null) {
            return -1;
        }
        int cols = ladder.getColumn();
        int rows = ladder.getRow();
        for (int r = 1; r < rows; r++) {
            if (isRowEmpty(ladder, r, cols)) {
                return r;
            }
        }
        return -1;
    }

    private static boolean isRowEmpty(Ladder ladder, int row, int cols) {
        for (int c = 1; c < cols; c++) {
            LadderGrid g = ladder.findGrid(c, row);
            if ((g == null) || (g.getBlock() != LadderBlock.EMPTY) || g.isVertical() || g.isVerticalOr()) {
                return false;
            }
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // Live grid mutations (routed through LadderCommand for full Undo/Redo)
    // -------------------------------------------------------------------------

    static ActionResult addNodeNewRung(
            Ladders ladders,
            LadderPane pane,
            LadderBlock block,
            String overrideAddressOrComment) {
        if ((ladders == null) || (pane == null) || (block == null) || ladders.isCycling()) {
            return ActionResult.fail("blueprint.error.cyclingReadOnly");
        }
        LadderCommand cmd = ladders.getLadderCommand();
        Ladder ladder = pane.getLadder();
        if ((cmd == null) || (ladder == null)) {
            return ActionResult.noop();
        }

        // Structural row allocation MUST happen BEFORE blockChangeStart()
        int targetRow = findFirstEmptyRow(ladder);
        if (targetRow < 0) {
            if (!cmd.ladderInsertRow(pane, null)) {
                return ActionResult.fail("blueprint.error.cannotRouteWire");
            }
            targetRow = ladder.getRow() - 1;
        }

        int cols = ladder.getColumn();
        int targetCol = (block == LadderBlock.BLOCK_COMMENT || block.isContact()) ? 1 : (cols - 1);

        Set<LadderGrid> recorded = new LinkedHashSet<>();
        cmd.blockChangeStart();
        try {
            if (!block.isContact() && (block != LadderBlock.BLOCK_COMMENT)) {
                for (int c = 1; c < targetCol; c++) {
                    LadderGrid wire = ladder.findGrid(c, targetRow);
                    LadderGridPane wireGp = pane.findGridPane(wire);
                    if ((wire != null) && (wireGp != null) && (wire.getBlock() != LadderBlock.CONNECT_LINE)) {
                        recordOriginalOnce(cmd, ladder, recorded, wire);
                        cmd.blockClear(ladder, wire, wireGp);
                        cmd.blockChangeBlock(ladder, wire, wireGp, LadderBlock.CONNECT_LINE);
                    }
                }
            }
            LadderGrid targetGrid = ladder.findGrid(targetCol, targetRow);
            LadderGridPane targetGp = pane.findGridPane(targetGrid);
            if ((targetGrid == null) || (targetGp == null)) {
                return ActionResult.fail("blueprint.error.cannotRouteWire");
            }
            recordOriginalOnce(cmd, ladder, recorded, targetGrid);
            applyDefaultNodeConfig(cmd, ladders, ladder, targetGrid, targetGp, block, overrideAddressOrComment);
        } finally {
            finishRecordedBatch(cmd, ladder, recorded);
        }
        pane.setChanged(true);
        return ActionResult.ok(targetCol, targetRow);
    }

    static ActionResult insertContactAfter(
            Ladders ladders,
            LadderPane pane,
            LadderGrid sourceContact,
            LadderBlock newBlock) {
        if ((ladders == null) || (pane == null) || (sourceContact == null) || (newBlock == null)) {
            return ActionResult.noop();
        }
        if (ladders.isCycling()) {
            return ActionResult.fail("blueprint.error.cyclingReadOnly");
        }
        if ((sourceContact.getBlock() == null) || !sourceContact.getBlock().isContact() || !newBlock.isContact()) {
            return ActionResult.fail("blueprint.error.cannotRouteWire");
        }
        LadderCommand cmd = ladders.getLadderCommand();
        Ladder ladder = pane.getLadder();
        int cNew = sourceContact.getColumnIndex() + 1;
        int r = sourceContact.getRowIndex();

        // Grow column BEFORE blockChangeStart() if needed
        LadderGrid candidate = (cNew < (ladder.getColumn() - 1)) ? ladder.findGrid(cNew, r) : null;
        if ((candidate == null) || ((candidate.getBlock() != LadderBlock.EMPTY)
                && (candidate.getBlock() != LadderBlock.CONNECT_LINE))) {
            LadderGrid insertRef = (cNew < ladder.getColumn()) ? ladder.findGrid(cNew, r) : null;
            if (!cmd.ladderInsertColumn(pane, insertRef)) {
                return ActionResult.fail("blueprint.error.maxColumns");
            }
        }

        LadderGrid targetGrid = ladder.findGrid(cNew, r);
        LadderGridPane targetGp = pane.findGridPane(targetGrid);
        if ((targetGrid == null) || (targetGp == null)) {
            return ActionResult.fail("blueprint.error.cannotRouteWire");
        }

        Set<LadderGrid> recorded = new LinkedHashSet<>();
        cmd.blockChangeStart();
        try {
            recordOriginalOnce(cmd, ladder, recorded, targetGrid);
            applyDefaultNodeConfig(cmd, ladders, ladder, targetGrid, targetGp, newBlock, null);
        } finally {
            finishRecordedBatch(cmd, ladder, recorded);
        }
        pane.setChanged(true);
        return ActionResult.ok(cNew, r);
    }

    static ActionResult addParallelBranch(
            Ladders ladders,
            LadderPane pane,
            LadderGrid sourceContact,
            LadderBlock newBlock) {
        if ((ladders == null) || (pane == null) || (sourceContact == null) || (newBlock == null)) {
            return ActionResult.noop();
        }
        if (ladders.isCycling()) {
            return ActionResult.fail("blueprint.error.cyclingReadOnly");
        }
        if ((sourceContact.getBlock() == null) || !sourceContact.getBlock().isContact() || !newBlock.isContact()) {
            return ActionResult.fail("blueprint.error.cannotRouteWire");
        }
        LadderCommand cmd = ladders.getLadderCommand();
        Ladder ladder = pane.getLadder();
        int c = sourceContact.getColumnIndex();
        int r = sourceContact.getRowIndex();
        if ((c < 1) || ((c + 1) >= ladder.getColumn())) {
            return ActionResult.fail("blueprint.error.cannotRouteWire");
        }

        // Insert a row at r+1 BEFORE blockChangeStart() whenever r+1 is absent or occupied
        boolean needInsertRow = ((r + 1) >= ladder.getRow());
        if (!needInsertRow) {
            LadderGrid belowSame = ladder.findGrid(c, r + 1);
            LadderGrid belowRight = ladder.findGrid(c + 1, r + 1);
            if ((belowSame == null) || (belowRight == null)
                    || (belowSame.getBlock() != LadderBlock.EMPTY)
                    || belowSame.isVertical() || belowSame.isVerticalOr()
                    || (belowRight.getBlock() != LadderBlock.EMPTY)
                    || belowRight.isVertical() || belowRight.isVerticalOr()) {
                needInsertRow = true;
            }
        }
        if (needInsertRow) {
            LadderGrid insertRef = ((r + 1) < ladder.getRow()) ? ladder.findGrid(1, r + 1) : null;
            if (!cmd.ladderInsertRow(pane, insertRef)) {
                return ActionResult.fail("blueprint.error.cannotRouteWire");
            }
        }

        int branchRow = r + 1;
        LadderGrid topSame = ladder.findGrid(c, r);
        LadderGrid botSame = ladder.findGrid(c, branchRow);
        LadderGrid topRight = ladder.findGrid(c + 1, r);
        LadderGrid botRight = ladder.findGrid(c + 1, branchRow);
        LadderGridPane topSameGp = pane.findGridPane(topSame);
        LadderGridPane botSameGp = pane.findGridPane(botSame);
        LadderGridPane topRightGp = pane.findGridPane(topRight);
        LadderGridPane botRightGp = pane.findGridPane(botRight);
        if ((topSame == null) || (botSame == null) || (topRight == null) || (botRight == null)
                || (botSameGp == null)) {
            return ActionResult.fail("blueprint.error.cannotRouteWire");
        }

        Set<LadderGrid> recorded = new LinkedHashSet<>();
        cmd.blockChangeStart();
        try {
            recordOriginalOnce(cmd, ladder, recorded, botSame);
            recordOriginalOnce(cmd, ladder, recorded, topRight);
            recordOriginalOnce(cmd, ladder, recorded, botRight);
            if (c > 1) {
                recordOriginalOnce(cmd, ladder, recorded, topSame);
            }

            applyDefaultNodeConfig(cmd, ladders, ladder, botSame, botSameGp, newBlock, null);
            if ((c > 1) && (topSameGp != null)) {
                cmd.blockChangeVerticalOrVertical(ladder, botSame, botSameGp, topSame, topSameGp, true);
            }
            if ((topRightGp != null) && (botRightGp != null)) {
                cmd.blockChangeVerticalOrVertical(ladder, botRight, botRightGp, topRight, topRightGp, true);
            }
        } finally {
            finishRecordedBatch(cmd, ladder, recorded);
        }
        pane.setChanged(true);
        return ActionResult.ok(c, branchRow);
    }

    static ActionResult addConnectedOutput(
            Ladders ladders,
            LadderPane pane,
            LadderGrid sourceContact,
            LadderBlock outputBlock) {
        if ((ladders == null) || (pane == null) || (sourceContact == null) || (outputBlock == null)) {
            return ActionResult.noop();
        }
        if (ladders.isCycling()) {
            return ActionResult.fail("blueprint.error.cyclingReadOnly");
        }
        if ((sourceContact.getBlock() == null) || !sourceContact.getBlock().isContact()
                || outputBlock.isContact() || (outputBlock == LadderBlock.BLOCK_COMMENT)) {
            return ActionResult.fail("blueprint.error.cannotRouteWire");
        }
        LadderCommand cmd = ladders.getLadderCommand();
        Ladder ladder = pane.getLadder();
        int cS = sourceContact.getColumnIndex();
        int rS = sourceContact.getRowIndex();
        int outCol = ladder.getColumn() - 1;
        if ((cS + 1) > outCol) {
            return ActionResult.fail("blueprint.error.cannotRouteWire");
        }

        boolean sameRowFree = true;
        LadderGrid sameRowOut = ladder.findGrid(outCol, rS);
        if ((sameRowOut == null) || (sameRowOut.getBlock() != LadderBlock.EMPTY)) {
            sameRowFree = false;
        }
        for (int c = cS + 1; sameRowFree && (c < outCol); c++) {
            LadderGrid g = ladder.findGrid(c, rS);
            if ((g == null) || ((g.getBlock() != LadderBlock.EMPTY) && (g.getBlock() != LadderBlock.CONNECT_LINE))) {
                sameRowFree = false;
            }
        }

        if (sameRowFree) {
            Set<LadderGrid> recorded = new LinkedHashSet<>();
            cmd.blockChangeStart();
            try {
                for (int c = cS + 1; c < outCol; c++) {
                    LadderGrid wire = ladder.findGrid(c, rS);
                    LadderGridPane wireGp = pane.findGridPane(wire);
                    if ((wire != null) && (wireGp != null) && (wire.getBlock() != LadderBlock.CONNECT_LINE)) {
                        recordOriginalOnce(cmd, ladder, recorded, wire);
                        cmd.blockClear(ladder, wire, wireGp);
                        cmd.blockChangeBlock(ladder, wire, wireGp, LadderBlock.CONNECT_LINE);
                    }
                }
                LadderGridPane outGp = pane.findGridPane(sameRowOut);
                recordOriginalOnce(cmd, ladder, recorded, sameRowOut);
                applyDefaultNodeConfig(cmd, ladders, ladder, sameRowOut, outGp, outputBlock, null);
            } finally {
                finishRecordedBatch(cmd, ladder, recorded);
            }
            pane.setChanged(true);
            return ActionResult.ok(outCol, rS);
        }

        // Branch down onto rS + 1 (insert row BEFORE blockChangeStart if needed)
        boolean needInsertRow = ((rS + 1) >= ladder.getRow());
        if (!needInsertRow) {
            for (int c = cS + 1; c <= outCol; c++) {
                LadderGrid g = ladder.findGrid(c, rS + 1);
                if ((g == null) || (g.getBlock() != LadderBlock.EMPTY) || g.isVertical() || g.isVerticalOr()) {
                    needInsertRow = true;
                    break;
                }
            }
        }
        if (needInsertRow) {
            LadderGrid insertRef = ((rS + 1) < ladder.getRow()) ? ladder.findGrid(1, rS + 1) : null;
            if (!cmd.ladderInsertRow(pane, insertRef)) {
                return ActionResult.fail("blueprint.error.cannotRouteWire");
            }
        }

        int targetRow = rS + 1;
        outCol = ladder.getColumn() - 1;
        LadderGrid topDrop = ladder.findGrid(cS + 1, rS);
        LadderGrid botDrop = ladder.findGrid(cS + 1, targetRow);
        LadderGridPane topDropGp = pane.findGridPane(topDrop);
        LadderGridPane botDropGp = pane.findGridPane(botDrop);
        LadderGrid outGrid = ladder.findGrid(outCol, targetRow);
        LadderGridPane outGp = pane.findGridPane(outGrid);
        if ((topDrop == null) || (botDrop == null) || (outGrid == null) || (outGp == null)) {
            return ActionResult.fail("blueprint.error.cannotRouteWire");
        }

        Set<LadderGrid> recorded = new LinkedHashSet<>();
        cmd.blockChangeStart();
        try {
            recordOriginalOnce(cmd, ladder, recorded, topDrop);
            recordOriginalOnce(cmd, ladder, recorded, botDrop);
            if ((topDropGp != null) && (botDropGp != null)) {
                cmd.blockChangeVerticalOrVertical(ladder, botDrop, botDropGp, topDrop, topDropGp, true);
            }
            for (int c = cS + 1; c < outCol; c++) {
                LadderGrid wire = ladder.findGrid(c, targetRow);
                LadderGridPane wireGp = pane.findGridPane(wire);
                if ((wire != null) && (wireGp != null) && (wire.getBlock() != LadderBlock.CONNECT_LINE)) {
                    recordOriginalOnce(cmd, ladder, recorded, wire);
                    cmd.blockClear(ladder, wire, wireGp);
                    cmd.blockChangeBlock(ladder, wire, wireGp, LadderBlock.CONNECT_LINE);
                }
            }
            recordOriginalOnce(cmd, ladder, recorded, outGrid);
            applyDefaultNodeConfig(cmd, ladders, ladder, outGrid, outGp, outputBlock, null);
        } finally {
            finishRecordedBatch(cmd, ladder, recorded);
        }
        pane.setChanged(true);
        return ActionResult.ok(outCol, targetRow);
    }

    static ActionResult connectExecWire(
            Ladders ladders,
            LadderPane pane,
            LadderBlueprintModel.BlueprintGraph graph,
            LadderGrid sourceOrNullForRail,
            LadderGrid target) {
        if ((ladders == null) || (pane == null) || (target == null)) {
            return ActionResult.noop();
        }
        if (ladders.isCycling()) {
            return ActionResult.fail("blueprint.error.cyclingReadOnly");
        }
        LadderCommand cmd = ladders.getLadderCommand();
        Ladder ladder = pane.getLadder();
        int tabIdx = Math.max(0, ladder.getIdx() - 1);
        String targetNodeId = LadderBlueprintModel.cellNodeId(tabIdx, target.getColumnIndex(), target.getRowIndex());

        if (sourceOrNullForRail != null) {
            if (sourceOrNullForRail == target) {
                return ActionResult.fail("blueprint.error.cycle");
            }
            String srcNodeId = LadderBlueprintModel.cellNodeId(
                    tabIdx, sourceOrNullForRail.getColumnIndex(), sourceOrNullForRail.getRowIndex());
            if (wouldCreateExecCycle(graph, srcNodeId, targetNodeId)) {
                return ActionResult.fail("blueprint.error.cycle");
            }
            if ((sourceOrNullForRail.getBlock() == null) || !sourceOrNullForRail.getBlock().isContact()) {
                return ActionResult.fail("blueprint.error.cannotRouteWire");
            }
            int cS = sourceOrNullForRail.getColumnIndex();
            int rS = sourceOrNullForRail.getRowIndex();
            int cT = target.getColumnIndex();
            int rT = target.getRowIndex();

            if (cS < cT) {
                int k = findCleanRoutingColumn(ladder, cS, rS, cT, rT);
                if (k < 0) {
                    return ActionResult.fail("blueprint.error.cannotRouteWire");
                }
                Set<LadderGrid> recorded = new LinkedHashSet<>();
                cmd.blockChangeStart();
                try {
                    for (int c = cS + 1; c < k; c++) {
                        setConnectLineInBatch(cmd, ladder, pane, recorded, c, rS);
                    }
                    for (int c = k; c < cT; c++) {
                        setConnectLineInBatch(cmd, ladder, pane, recorded, c, rT);
                    }
                    if (rS != rT) {
                        int rMin = Math.min(rS, rT);
                        int rMax = Math.max(rS, rT);
                        for (int r = rMin; r < rMax; r++) {
                            LadderGrid upper = ladder.findGrid(k, r);
                            LadderGrid lower = ladder.findGrid(k, r + 1);
                            LadderGridPane upperGp = pane.findGridPane(upper);
                            LadderGridPane lowerGp = pane.findGridPane(lower);
                            if ((upper != null) && (lower != null) && (upperGp != null) && (lowerGp != null)) {
                                recordOriginalOnce(cmd, ladder, recorded, upper);
                                recordOriginalOnce(cmd, ladder, recorded, lower);
                                cmd.blockChangeVerticalOrVertical(ladder, lower, lowerGp, upper, upperGp, true);
                            }
                        }
                    }
                } finally {
                    finishRecordedBatch(cmd, ladder, recorded);
                }
                pane.setChanged(true);
                return ActionResult.ok(cT, rT);
            }

            // If target is an isolated contact with cS >= cT, try relocating target right of source
            if (target.getBlock().isContact()) {
                int newCol = cS + 1;
                if (newCol >= (ladder.getColumn() - 1)) {
                    LadderGrid ref = (newCol < ladder.getColumn()) ? ladder.findGrid(newCol, rT) : null;
                    if (!cmd.ladderInsertColumn(pane, ref)) {
                        return ActionResult.fail("blueprint.error.maxColumns");
                    }
                }
                LadderGrid dst = ladder.findGrid(newCol, rT);
                LadderGridPane dstGp = pane.findGridPane(dst);
                LadderGridPane srcTargetGp = pane.findGridPane(target);
                if ((dst != null) && (dstGp != null) && (srcTargetGp != null)
                        && ((dst.getBlock() == LadderBlock.EMPTY) || (dst.getBlock() == LadderBlock.CONNECT_LINE))
                        && !dst.isVertical() && !dst.isVerticalOr()) {
                    // Check routing along rS -> rT at newCol if rS != rT
                    if (rS == rT) {
                        Set<LadderGrid> recorded = new LinkedHashSet<>();
                        cmd.blockChangeStart();
                        try {
                            copyBlockIntoCell(cmd, ladder, recorded, target, srcTargetGp, dst, dstGp);
                            cmd.blockClear(ladder, target, srcTargetGp);
                            ladder.getBlueprintLayout().remove(cT, rT);
                        } finally {
                            finishRecordedBatch(cmd, ladder, recorded);
                        }
                        pane.setChanged(true);
                        return ActionResult.ok(newCol, rT);
                    }
                }
            }
            return ActionResult.fail("blueprint.error.cannotRouteWire");
        }

        // Rail -> target: fill horizontal CONNECT_LINE along (1 .. cT-1, rT)
        int cT = target.getColumnIndex();
        int rT = target.getRowIndex();
        if (cT <= 1) {
            return ActionResult.noop();
        }
        LadderBlueprintModel.LadderAnalysis analysis = LadderBlueprintModel.analyzeLadder(ladder);
        int inNetT = analysis.junctionNet(cT, rT);
        for (int c = 1; c < cT; c++) {
            LadderGrid g = ladder.findGrid(c, rT);
            if ((g == null) || ((g.getBlock() != LadderBlock.EMPTY) && (g.getBlock() != LadderBlock.CONNECT_LINE))) {
                return ActionResult.fail("blueprint.error.cannotRouteWire");
            }
            int net = analysis.junctionNet(c, rT);
            if ((net != 0) && (net != inNetT) && analysis.activeNets.contains(net)) {
                return ActionResult.fail("blueprint.error.cannotRouteWire");
            }
        }
        Set<LadderGrid> recorded = new LinkedHashSet<>();
        cmd.blockChangeStart();
        try {
            for (int c = 1; c < cT; c++) {
                setConnectLineInBatch(cmd, ladder, pane, recorded, c, rT);
            }
        } finally {
            finishRecordedBatch(cmd, ladder, recorded);
        }
        pane.setChanged(true);
        return ActionResult.ok(cT, rT);
    }

    static ActionResult disconnectExecWire(
            Ladders ladders,
            LadderPane pane,
            LadderGrid sourceOrNullForRail,
            LadderGrid target) {
        if ((ladders == null) || (pane == null) || (target == null)) {
            return ActionResult.noop();
        }
        if (ladders.isCycling()) {
            return ActionResult.fail("blueprint.error.cyclingReadOnly");
        }
        LadderCommand cmd = ladders.getLadderCommand();
        Ladder ladder = pane.getLadder();
        int cT = target.getColumnIndex();
        int rT = target.getRowIndex();
        LadderGrid left = (cT > 1) ? ladder.findGrid(cT - 1, rT) : null;

        // 1. If left cell is CONNECT_LINE and no unrelated branch holds target's input vertical wire
        if ((left != null) && (left.getBlock() == LadderBlock.CONNECT_LINE)) {
            LadderGridPane leftGp = pane.findGridPane(left);
            Set<LadderGrid> recorded = new LinkedHashSet<>();
            cmd.blockChangeStart();
            try {
                recordOriginalOnce(cmd, ladder, recorded, left);
                cmd.blockClear(ladder, left, leftGp);
                // If source is on a different row and connected vertically at cT, sever the vertical link to target
                if (sourceOrNullForRail != null) {
                    severVerticalLinkOnCell(cmd, ladder, pane, recorded, target, sourceOrNullForRail.getRowIndex());
                }
            } finally {
                finishRecordedBatch(cmd, ladder, recorded);
            }
            pane.setChanged(true);
            return ActionResult.ok(cT, rT);
        }

        // 2. Vertical link directly at target (e.g., source on another row drops straight onto target's column cT)
        if ((sourceOrNullForRail != null) && (sourceOrNullForRail.getRowIndex() != rT)) {
            if ((sourceOrNullForRail.getRowIndex() < rT && target.isVertical())
                    || (sourceOrNullForRail.getRowIndex() > rT && target.isVerticalOr())) {
                Set<LadderGrid> recorded = new LinkedHashSet<>();
                cmd.blockChangeStart();
                try {
                    severVerticalLinkOnCell(cmd, ladder, pane, recorded, target, sourceOrNullForRail.getRowIndex());
                } finally {
                    finishRecordedBatch(cmd, ladder, recorded);
                }
                pane.setChanged(true);
                return ActionResult.ok(cT, rT);
            }
        }

        // 3. Adjacent horizontal contacts (source at cT-1, rT -> target at cT, rT): shift target right if empty
        if (target.getBlock().isContact() && ((cT + 1) < (ladder.getColumn() - 1))) {
            LadderGrid right = ladder.findGrid(cT + 1, rT);
            LadderGridPane targetGp = pane.findGridPane(target);
            LadderGridPane rightGp = pane.findGridPane(right);
            if ((right != null) && (targetGp != null) && (rightGp != null)
                    && (right.getBlock() == LadderBlock.EMPTY) && !right.isVertical() && !right.isVerticalOr()) {
                Set<LadderGrid> recorded = new LinkedHashSet<>();
                cmd.blockChangeStart();
                try {
                    copyBlockIntoCell(cmd, ladder, recorded, target, targetGp, right, rightGp);
                    cmd.blockClear(ladder, target, targetGp);
                    LadderBlueprintLayout.Position prevPos = ladder.getBlueprintLayout().remove(cT, rT);
                    if (prevPos != null) {
                        ladder.getBlueprintLayout().put(cT + 1, rT, prevPos.x(), prevPos.y());
                    }
                } finally {
                    finishRecordedBatch(cmd, ladder, recorded);
                }
                pane.setChanged(true);
                return ActionResult.ok(cT + 1, rT);
            }
        }

        return ActionResult.fail("blueprint.error.cannotDisconnect");
    }

    static ActionResult connectDataPin(
            Ladders ladders,
            LadderPane targetPane,
            String sourceAddress,
            int sourceLadderIdx,
            LadderGrid targetGrid,
            int targetPinSlot) {
        if ((ladders == null) || (targetPane == null) || (targetGrid == null)
                || (sourceAddress == null) || sourceAddress.isEmpty() || LadderNumber.isNumber(sourceAddress)) {
            return ActionResult.noop();
        }
        if (ladders.isCycling()) {
            return ActionResult.fail("blueprint.error.cyclingReadOnly");
        }
        Ladder targetLadder = targetPane.getLadder();
        if (LadderBlueprintModel.isLocalAddress(sourceAddress) && (sourceLadderIdx != targetLadder.getIdx())) {
            return ActionResult.fail("blueprint.error.localAddressCrossTab");
        }
        LadderCommand cmd = ladders.getLadderCommand();
        LadderGridPane targetGp = targetPane.findGridPane(targetGrid);
        if ((cmd == null) || (targetGp == null)) {
            return ActionResult.noop();
        }

        boolean changed;
        if (targetPinSlot == -1) {
            changed = cmd.blockChangeAddress(targetLadder, targetGrid, targetGp, sourceAddress);
        } else if ((targetPinSlot >= 0) && (targetPinSlot < LadderGrid.LADDER_BLOCK_FUNCTIONS)) {
            changed = cmd.blockChangeFunctionValue(targetLadder, targetGrid, targetGp, sourceAddress, targetPinSlot);
        } else {
            return ActionResult.noop();
        }
        if (changed) {
            targetPane.setChanged(true);
            return ActionResult.ok(targetGrid.getColumnIndex(), targetGrid.getRowIndex());
        }
        return ActionResult.noop();
    }

    static ActionResult deleteNode(
            Ladders ladders,
            LadderPane pane,
            LadderGrid targetGrid,
            boolean preserveSeriesWire) {
        if ((ladders == null) || (pane == null) || (targetGrid == null)) {
            return ActionResult.noop();
        }
        if (ladders.isCycling()) {
            return ActionResult.fail("blueprint.error.cyclingReadOnly");
        }
        if ((targetGrid.getColumnIndex() <= 0) || (targetGrid.getRowIndex() <= 0)) {
            return ActionResult.noop();
        }
        LadderCommand cmd = ladders.getLadderCommand();
        Ladder ladder = pane.getLadder();
        LadderGridPane targetGp = pane.findGridPane(targetGrid);
        if ((cmd == null) || (targetGp == null)) {
            return ActionResult.noop();
        }

        boolean wasContact = (targetGrid.getBlock() != null) && targetGrid.getBlock().isContact();
        Set<LadderGrid> recorded = new LinkedHashSet<>();
        cmd.blockChangeStart();
        try {
            recordOriginalOnce(cmd, ladder, recorded, targetGrid);
            cmd.blockClear(ladder, targetGrid, targetGp);
            if (preserveSeriesWire && wasContact) {
                cmd.blockChangeBlock(ladder, targetGrid, targetGp, LadderBlock.CONNECT_LINE);
            } else {
                // Clean up orphaned vertical stubs on empty cells
                if (targetGrid.isVertical()) {
                    LadderGrid up = targetGrid.getUpLadderGrid();
                    LadderGridPane upGp = pane.findGridPane(up);
                    if ((up != null) && (upGp != null) && !hasOtherVerticalUse(up)) {
                        recordOriginalOnce(cmd, ladder, recorded, up);
                        cmd.blockChangeVerticalOrVertical(ladder, targetGrid, targetGp, up, upGp, false);
                    }
                }
                if (targetGrid.isVerticalOr()) {
                    LadderGrid down = targetGrid.getDownLadderGrid();
                    LadderGridPane downGp = pane.findGridPane(down);
                    if ((down != null) && (downGp != null) && !hasOtherVerticalUse(down)) {
                        recordOriginalOnce(cmd, ladder, recorded, down);
                        cmd.blockChangeVerticalVerticalOr(ladder, targetGrid, targetGp, down, downGp, false);
                    }
                }
            }
            ladder.getBlueprintLayout().remove(targetGrid.getColumnIndex(), targetGrid.getRowIndex());
        } finally {
            finishRecordedBatch(cmd, ladder, recorded);
        }
        pane.setChanged(true);
        return ActionResult.ok(targetGrid.getColumnIndex(), targetGrid.getRowIndex());
    }

    private static boolean hasOtherVerticalUse(LadderGrid g) {
        return (g != null) && (g.getBlock() != LadderBlock.EMPTY);
    }

    private static void severVerticalLinkOnCell(
            LadderCommand cmd,
            Ladder ladder,
            LadderPane pane,
            Set<LadderGrid> recorded,
            LadderGrid target,
            int sourceRow) {
        if (sourceRow < target.getRowIndex()) {
            LadderGrid up = target.getUpLadderGrid();
            LadderGridPane targetGp = pane.findGridPane(target);
            LadderGridPane upGp = pane.findGridPane(up);
            if ((up != null) && (targetGp != null) && (upGp != null) && target.isVertical()) {
                recordOriginalOnce(cmd, ladder, recorded, target);
                recordOriginalOnce(cmd, ladder, recorded, up);
                cmd.blockChangeVerticalOrVertical(ladder, target, targetGp, up, upGp, false);
            }
        } else if (sourceRow > target.getRowIndex()) {
            LadderGrid down = target.getDownLadderGrid();
            LadderGridPane targetGp = pane.findGridPane(target);
            LadderGridPane downGp = pane.findGridPane(down);
            if ((down != null) && (targetGp != null) && (downGp != null) && target.isVerticalOr()) {
                recordOriginalOnce(cmd, ladder, recorded, target);
                recordOriginalOnce(cmd, ladder, recorded, down);
                cmd.blockChangeVerticalVerticalOr(ladder, target, targetGp, down, downGp, false);
            }
        }
    }

    private static void setConnectLineInBatch(
            LadderCommand cmd,
            Ladder ladder,
            LadderPane pane,
            Set<LadderGrid> recorded,
            int col,
            int row) {
        LadderGrid g = ladder.findGrid(col, row);
        LadderGridPane gp = pane.findGridPane(g);
        if ((g != null) && (gp != null) && (g.getBlock() != LadderBlock.CONNECT_LINE)) {
            recordOriginalOnce(cmd, ladder, recorded, g);
            cmd.blockClear(ladder, g, gp);
            cmd.blockChangeBlock(ladder, g, gp, LadderBlock.CONNECT_LINE);
        }
    }

    private static void copyBlockIntoCell(
            LadderCommand cmd,
            Ladder ladder,
            Set<LadderGrid> recorded,
            LadderGrid src,
            LadderGridPane srcGp,
            LadderGrid dst,
            LadderGridPane dstGp) {
        recordOriginalOnce(cmd, ladder, recorded, src);
        recordOriginalOnce(cmd, ladder, recorded, dst);
        LadderJsonBlock snapshot = cmd.backupBlock(src);
        cmd.blockClear(ladder, dst, dstGp);
        if (snapshot != null) {
            cmd.blockChangeBlock(ladder, dst, dstGp, src.getBlock());
            if ((snapshot.getAddress() != null) && !snapshot.getAddress().isEmpty()) {
                cmd.blockChangeAddress(ladder, dst, dstGp, snapshot.getAddress());
            }
            if ((snapshot.getComment() != null) && !snapshot.getComment().isEmpty()) {
                cmd.blockChangeComment(ladder, dst, dstGp, snapshot.getComment());
            }
            if (snapshot.getBlockFunctions() != null) {
                cmd.blockChangeFunction(ladder, dst, dstGp, snapshot.getBlockFunctions());
            }
            if (snapshot.getBlockScript() != null) {
                cmd.blockChangeScript(ladder, dst, dstGp, snapshot.getBlockScript());
            }
        }
    }

    private static void applyDefaultNodeConfig(
            LadderCommand cmd,
            Ladders ladders,
            Ladder ladder,
            LadderGrid grid,
            LadderGridPane gp,
            LadderBlock block,
            String overrideAddressOrComment) {
        if (grid.getBlock() != block) {
            cmd.blockClear(ladder, grid, gp);
            cmd.blockChangeBlock(ladder, grid, gp, block);
        }
        String custom = (overrideAddressOrComment != null) ? overrideAddressOrComment.trim() : "";
        if (block == LadderBlock.BLOCK_COMMENT) {
            String commentText = custom.isEmpty() ? "comment" : (custom.startsWith(";") ? custom.substring(1).trim() : custom);
            cmd.blockChangeComment(ladder, grid, gp, commentText);
            return;
        }
        String defaultAddr = defaultAddressFor(block, custom);
        if (block.hasAddress() && !defaultAddr.isEmpty()) {
            cmd.blockChangeAddress(ladder, grid, gp, defaultAddr);
            if (block.usesIoAddress()) {
                int idx = LadderBlueprintModel.isLocalAddress(defaultAddr)
                        ? ladder.getIdx()
                        : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
                if ((ladders != null) && ladders.isComment(idx, defaultAddr)) {
                    cmd.blockChangeComment(ladder, grid, gp, ladders.getComment(idx, defaultAddr));
                }
            }
        }
        if (block == LadderBlock.SCRIPT) {
            cmd.blockChangeScript(ladder, grid, gp, "/* script */");
            return;
        }
        if (block.isComparison()) {
            if ((block == LadderBlock.COMPARISON_IN_RANGE) || (block == LadderBlock.COMPARISON_OUT_RANGE)) {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "0", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "100", 1);
            } else {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "0", 0);
            }
            return;
        }
        switch (block) {
            case TIMER, TIMER_NOT, TIMER_OFF, TIMER_RETENTIVE, TIMER_PULSE ->
                cmd.blockChangeFunctionValue(ladder, grid, gp, "1000", 0);
            case TIMER_BLINK -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "500", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "500", 1);
            }
            case COUNTER, COUNTER_NOT -> cmd.blockChangeFunctionValue(ladder, grid, gp, "10", 0);
            case COUNTER_DOWN, COUNTER_UP_DOWN -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "X1", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "10", 1);
            }
            case SR_LATCH, RS_LATCH -> cmd.blockChangeFunctionValue(ladder, grid, gp, "X1", 0);
            case BIT_SET, BIT_RESET, BIT_INVERT -> cmd.blockChangeFunctionValue(ladder, grid, gp, "0", 0);
            case MOVE -> cmd.blockChangeFunctionValue(ladder, grid, gp, "1", 0);
            case EXCHANGE -> cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 0);
            case SELECT -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "X0", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 1);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D2", 2);
            }
            case LIMIT -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "0", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 1);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "100", 2);
            }
            case SCALE -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "100", 1);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "100", 2);
            }
            case FOR_LOOP -> cmd.blockChangeFunctionValue(ladder, grid, gp, "5", 0);
            case BLOCK_MOVE, ARRAY_SUM, ARRAY_MEAN, ARRAY_MIN, ARRAY_MAX -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D10", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "4", 1);
            }
            case FILL_MOVE, WORD_SHIFT_LEFT, WORD_SHIFT_RIGHT -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "0", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "4", 1);
            }
            case ZONE_RESET, ZONE_SET -> cmd.blockChangeFunctionValue(ladder, grid, gp, "4", 0);
            case ARRAY_SORT -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "4", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "0", 1);
            }
            case ARRAY_SEARCH -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D10", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "4", 1);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "0", 2);
            }
            case MULTIPLEX -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D10", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 1);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "4", 2);
            }
            case DEMULTIPLEX -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D2", 1);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "4", 2);
            }
            case FIFO_WRITE -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "8", 1);
            }
            case FIFO_READ, LIFO_READ -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D10", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "8", 1);
            }
            case BIT_SHIFT_LEFT, BIT_SHIFT_RIGHT -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "X0", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "8", 1);
            }
            case PID_CONTROL -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D2", 1);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "P0", 2);
            }
            case RAMP -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "0", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "100", 1);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "1000", 2);
            }
            case HYSTERESIS, DEADBAND, ZONE_COMPARE -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "10", 1);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "20", 2);
            }
            case LOW_PASS_FILTER -> {
                cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 0);
                cmd.blockChangeFunctionValue(ladder, grid, gp, "200", 1);
            }
            default -> {
                int opCount = block.operandCount();
                if (opCount == 1) {
                    cmd.blockChangeFunctionValue(ladder, grid, gp, "1", 0);
                } else if (opCount >= 2) {
                    cmd.blockChangeFunctionValue(ladder, grid, gp, "D1", 0);
                    cmd.blockChangeFunctionValue(ladder, grid, gp, "1", 1);
                }
            }
        }
    }

    private static String defaultAddressFor(LadderBlock block, String overrideAddress) {
        if ((block == null) || !block.hasAddress()) {
            return "";
        }
        if ((overrideAddress != null) && !overrideAddress.isEmpty() && !LadderNumber.isNumber(overrideAddress)) {
            return overrideAddress;
        }
        if (block.isLoad()) {
            return "X0";
        }
        if (block.isComparison()) {
            return "D0";
        }
        return switch (block) {
            case TIMER, TIMER_NOT, TIMER_OFF, TIMER_RETENTIVE, TIMER_PULSE, TIMER_BLINK -> "T0";
            case COUNTER, COUNTER_NOT, COUNTER_DOWN, COUNTER_UP_DOWN -> "C0";
            case MASTER_CONTROL, MASTER_CONTROL_RESET -> "MC0";
            case JUMP, LABEL -> "L0";
            case CALL, SUBROUTINE -> "SUB0";
            case HYSTERESIS, BIT_SHIFT_LEFT, BIT_SHIFT_RIGHT, ZONE_SET, ZONE_RESET -> "M0";
            case MOVE, EXCHANGE, SELECT, LIMIT, SCALE, TO_BCD, FROM_BCD, TO_GRAY, FROM_GRAY,
                    COMPARE_3WAY, ZONE_COMPARE,
                    TRUNC, ROUND, FLOOR, CEIL, TO_DEG, TO_RAD,
                    FOR_LOOP, BLOCK_MOVE, FILL_MOVE, ARRAY_SUM, ARRAY_MEAN, ARRAY_MIN, ARRAY_MAX,
                    ARRAY_SORT, ARRAY_SEARCH, MULTIPLEX, DEMULTIPLEX,
                    FIFO_WRITE, FIFO_READ, LIFO_READ, WORD_SHIFT_LEFT, WORD_SHIFT_RIGHT,
                    PID_CONTROL, RAMP, DEADBAND, LOW_PASS_FILTER, TIME_READ, SCAN_TIME,
                    ADDITION, SUBTRACTION, MULTIPLICATION, DIVISION, MODULO,
                    INCREMENT, DECREMENT, MINIMUM, MAXIMUM, AVERAGE, ABSOLUTE, NEGATE, SIGN, SQRT, POWER,
                    EXP, LN, LOG10, SIN, COS, TAN, ASIN, ACOS, ATAN, ATAN2, HYPOT,
                    AND_BITS, OR_BITS, XOR_BITS, NOT_BITS, NAND_BITS, NOR_BITS, XNOR_BITS,
                    SHIFT_LEFT_BITS, SHIFT_RIGHT_BITS, SHIFT_RIGHT_UNSIGNED,
                    ROTATE_LEFT, ROTATE_RIGHT, SWAP_BYTES, BIT_REVERSE, BIT_COUNT, DECODE, ENCODE,
                    BIT_SET, BIT_RESET, BIT_INVERT, RANDOM, SIGMOID -> "D0";
            default -> "Y0";
        };
    }

    private static void recordOriginalOnce(
            LadderCommand cmd,
            Ladder ladder,
            Set<LadderGrid> recorded,
            LadderGrid grid) {
        if ((grid != null) && recorded.add(grid)) {
            cmd.blockChangeOriginal(ladder, grid);
        }
    }

    private static void finishRecordedBatch(LadderCommand cmd, Ladder ladder, Set<LadderGrid> recorded) {
        for (LadderGrid g : recorded) {
            cmd.blockChangeRevised(ladder, g);
        }
        cmd.blockChangeEnd(ladder.getColumn(), ladder.getRow());
    }
}
