package ken.mizoguch.ladders;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableView;
import ken.mizoguch.decotofu.I18n;

/**
 * Serializes and deserializes ladder sheets, grid cells, comments, and blueprint layouts to
 * and from JSON snapshots for file persistence, diffing, and undo/redo replay.
 */
final class LadderSnapshotCodec {

    private LadderSnapshotCodec() {
    }

    static void backupLadders(LadderJson ladderJson, TabPane tabPane) {
        for (int index = 0, size = tabPane.getTabs().size(); index < size; index++) {
            Tab tab = tabPane.getTabs().get(index);
            LadderPane pane = (LadderPane) ((ScrollPane) tab.getContent()).getContent();
            ladderJson.addLadder(backupLadder(pane));
        }
        ladderJson.sortLadders();
    }

    static LadderJsonLadder backupLadder(LadderPane pane) {
        Ladder ladder = pane.getLadder();
        LadderJsonLadder jsonLadder = new LadderJsonLadder(ladder.getIdx(), ladder.getName(), ladder.getColumn(),
                ladder.getRow());
        backupBlocks(jsonLadder, pane);
        if (!ladder.getBlueprintLayout().isEmpty()) {
            jsonLadder.setBlueprintLayout(ladder.getBlueprintLayout().toJsonMap());
        }
        return jsonLadder;
    }

    static void backupBlocks(LadderJsonLadder jsonLadder, LadderPane pane) {
        for (Node node : pane.getChildren()) {
            LadderGridPane ladderGridPane = (LadderGridPane) node;
            jsonLadder.addBlock(backupBlock(ladderGridPane.getLadderGrid()));
        }
        if (jsonLadder.getBlocks() != null) {
            jsonLadder.sortBlocks(jsonLadder.getColumn(), jsonLadder.getRow());
        }
    }

    static void backupBlocksRow(LadderJsonLadder jsonLadder, LadderPane pane, int rowIndex) {
        for (Node node : pane.getChildren()) {
            LadderGridPane ladderGridPane = (LadderGridPane) node;
            LadderGrid grid = ladderGridPane.getLadderGrid();
            if (grid.getRowIndex() == rowIndex) {
                jsonLadder.addBlock(backupBlock(grid));
            }
        }
    }

    static void backupBlocksColumn(LadderJsonLadder jsonLadder, LadderPane pane, int columnIndex) {
        for (Node node : pane.getChildren()) {
            LadderGridPane ladderGridPane = (LadderGridPane) node;
            LadderGrid grid = ladderGridPane.getLadderGrid();
            if ((grid.getColumnIndex() == columnIndex) && (grid.getRowIndex() > 0)) {
                jsonLadder.addBlock(backupBlock(grid));
            }
        }
    }

    static LadderJsonBlock backupBlock(LadderGrid grid) {
        LadderBlock block = grid.getBlock();
        if (block == LadderBlock.EMPTY) {
            if (grid.isVertical() || grid.isVerticalOr()) {
                return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                        block.toString(),
                        grid.isVertical(), grid.isVerticalOr(),
                        null, null, null, null);
            }
            return null;
        }
        if (block == LadderBlock.BLOCK_COMMENT) {
            if (grid.getComment() != null) {
                return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                        block.toString(),
                        grid.isVertical(), grid.isVerticalOr(),
                        null, grid.getComment(), null, null);
            }
            return null;
        }
        if (block == LadderBlock.CONNECT_LINE) {
            return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                    block.toString(),
                    grid.isVertical(), grid.isVerticalOr(),
                    null, null, null, null);
        }
        if (block == LadderBlock.SCRIPT) {
            return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                    block.toString(),
                    grid.isVertical(), grid.isVerticalOr(),
                    grid.getAddress(), null, null, grid.getBlockScript());
        }
        if ((block != null) && (block.isContact() || block.isOutput())) {
            String addr = block.hasAddress() ? grid.getAddress() : null;
            List<LadderGrid.BlockFunction> fns = (block.operandCount() > 0)
                    ? Arrays.asList(grid.getBlockFunctions())
                    : null;
            return new LadderJsonBlock(grid.getColumnIndex(), grid.getRowIndex(),
                    block.toString(),
                    grid.isVertical(), grid.isVerticalOr(),
                    addr, null, fns, null);
        }
        return null;
    }

    static void backupComments(LadderJson ladderJson, CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        for (int idx = 0; idx < commentMap.size(); idx++) {
            for (Map.Entry<String, String> entry : commentMap.get(idx).entrySet()) {
                LadderIo io = (idx < ioMap.size()) ? ioMap.get(idx).get(entry.getKey()) : null;
                ladderJson.addComment(new LadderJsonComment(idx, entry.getKey(), entry.getValue(),
                        (io != null) ? io.getValue() : 0.0));
            }
        }
        ladderJson.sortComments();
    }

    static boolean restoreLadders(LadderEditTransaction tx, LadderStructureEditor editor,
            LadderBlockMutator mutator, Ladders defaultLadders, LadderJson ladderJson, boolean isEditing) {
        return restoreLadders(tx, editor, mutator, defaultLadders, defaultLadders.getTabLadder(),
                defaultLadders.getTreeTableIo(), defaultLadders.getIoMap(),
                defaultLadders.getCommentMap(), defaultLadders.getScriptIoMap(), ladderJson, isEditing);
    }

    static boolean restoreLadders(LadderEditTransaction tx, LadderStructureEditor editor, LadderBlockMutator mutator,
            Ladders ladders, TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> scriptIoMap, LadderJson ladderJson,
            boolean isEditing) {
        if ((ladderJson == null) || (ladderJson.getLadders() == null) || ladderJson.getLadders().isEmpty()) {
            return false;
        }
        for (int index = 0, size = ladderJson.getLadders().size(); index < size; index++) {
            LadderJsonLadder jsonLadder = ladderJson.getLadders().get(index);
            if (!restoreLadder(tx, editor, mutator, ladders, tabPane, treeTableView, ioMap, commentMap, scriptIoMap,
                    jsonLadder, isEditing)) {
                return false;
            }
        }
        return true;
    }

    static boolean restoreLadder(LadderEditTransaction tx, LadderStructureEditor editor, LadderBlockMutator mutator,
            Ladders ladders, TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> scriptIoMap, LadderJsonLadder jsonLadder,
            boolean isEditing) {
        if ((jsonLadder == null) || (jsonLadder.getIdx() == null) || (jsonLadder.getName() == null)
                || (jsonLadder.getColumn() == null) || (jsonLadder.getRow() == null)) {
            tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[idx][name][column][row]"), true);
            return false;
        }
        int idx = jsonLadder.getIdx();
        int column = jsonLadder.getColumn();
        int row = jsonLadder.getRow();
        if ((column < 2) || (column > 256) || (row < 2) || (row > 10000) || ((long) column * row > 500_000L)
                || (idx != (tabPane.getTabs().size() + 1))) {
            tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[idx][name][column][row]"), true);
            return false;
        }
        LadderPane pane = editor.ladderCreate(ladders, tabPane, treeTableView, ioMap, commentMap, scriptIoMap, idx,
                jsonLadder.getName(), column, row,
                LadderDefaults.LADDER_DEFAULT_GRID_MIN_SIZE, LadderDefaults.LADDER_DEFAULT_GRID_MAX_SIZE,
                LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_WIDTH, LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_HIGHT);
        if (!restoreBlocks(tx, mutator, jsonLadder, pane, isEditing, commentMap)) {
            return false;
        }
        if ((pane != null) && (jsonLadder.getBlueprintLayout() != null)) {
            pane.getLadder().getBlueprintLayout().fromJsonMap(jsonLadder.getBlueprintLayout());
        }
        return true;
    }

    static boolean restoreBlocks(LadderEditTransaction tx, LadderBlockMutator mutator, Ladders ladders,
            LadderJsonLadder jsonLadder, LadderPane pane, boolean isEditing) {
        return restoreBlocks(tx, mutator, jsonLadder, pane, isEditing,
                (ladders != null) ? ladders.getCommentMap() : null);
    }

    static boolean restoreBlocks(LadderEditTransaction tx, LadderBlockMutator mutator,
            LadderJsonLadder jsonLadder, LadderPane pane, boolean isEditing,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        if (jsonLadder.getBlocks() != null) {
            for (int index = 0, size = jsonLadder.getBlocks().size(); index < size; index++) {
                if (!restoreBlock(tx, mutator, jsonLadder.getBlocks().get(index), pane, isEditing, false,
                        commentMap)) {
                    return false;
                }
            }
        }
        return true;
    }

    static boolean restoreBlocks(LadderEditTransaction tx, LadderBlockMutator mutator, Ladders ladders,
            LadderJsonLadder jsonLadderOriginal, LadderJsonLadder jsonLadderRevised,
            LadderPane pane, boolean isEditing, boolean isVerticalCheck) {
        CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap = (ladders != null)
                ? ladders.getCommentMap()
                : null;
        if ((jsonLadderRevised != null) && (jsonLadderRevised.getBlocks() != null)) {
            for (LadderJsonBlock jsonBlock : jsonLadderRevised.getBlocks()) {
                if ((jsonBlock == null) || !restoreBlock(tx, mutator,
                        new LadderJsonBlock(jsonBlock.getColumnIndex(), jsonBlock.getRowIndex()),
                        pane, isEditing, isVerticalCheck, commentMap)) {
                    return false;
                }
            }
        }
        if ((jsonLadderOriginal != null) && (jsonLadderOriginal.getBlocks() != null)) {
            for (LadderJsonBlock jsonBlock : jsonLadderOriginal.getBlocks()) {
                if (!restoreBlock(tx, mutator, jsonBlock, pane, isEditing, isVerticalCheck, commentMap)) {
                    return false;
                }
            }
        }
        return true;
    }

    static boolean restoreBlock(LadderEditTransaction tx, LadderBlockMutator mutator, Ladders ladders,
            LadderJsonBlock jsonBlock, LadderPane pane, boolean isEditing, boolean isVerticalCheck) {
        return restoreBlock(tx, mutator, jsonBlock, pane, isEditing, isVerticalCheck,
                (ladders != null) ? ladders.getCommentMap() : null);
    }

    private static boolean restoreBlock(LadderEditTransaction tx, LadderBlockMutator mutator,
            LadderJsonBlock jsonBlock, LadderPane pane, boolean isEditing,
            boolean isVerticalCheck, CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        if ((jsonBlock == null) || (jsonBlock.getColumnIndex() == null) || (jsonBlock.getRowIndex() == null)
                || (jsonBlock.getColumnIndex() <= 0) || (jsonBlock.getRowIndex() <= 0)) {
            tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[columnIndex][rowIndex]"), true);
            return false;
        }
        LadderGrid grid = pane.getLadder().findGrid(jsonBlock.getColumnIndex(), jsonBlock.getRowIndex());
        LadderGridPane gridPane = pane.findGridPane(grid);
        if ((grid == null) || (gridPane == null)) {
            tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[columnIndex][rowIndex]"), true);
            return false;
        }

        if (jsonBlock.getBlock() == null) {
            tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[block]"), true);
            return false;
        }
        LadderBlock blockType;
        try {
            blockType = LadderBlock.valueOf(jsonBlock.getBlock());
        } catch (IllegalArgumentException ex) {
            tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[block]"), true);
            return false;
        }
        if (blockType == LadderBlock.CONTENTS) {
            tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[block]"), true);
            return false;
        }
        if (jsonBlock.isVertical() == null) {
            tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[vertical]"), true);
            return false;
        }
        if (jsonBlock.isVerticalOr() == null) {
            tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[verticalOr]"), true);
            return false;
        }
        if (blockType == LadderBlock.BLOCK_COMMENT) {
            if (jsonBlock.getComment() == null) {
                tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[comment]"), true);
                return false;
            }
        } else if (blockType == LadderBlock.SCRIPT) {
            if (jsonBlock.getAddress() == null) {
                tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[address]"), true);
                return false;
            }
        } else if (blockType.isContact() || blockType.isOutput()) {
            if (blockType.hasAddress() && (jsonBlock.getAddress() == null)) {
                tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[address]"), true);
                return false;
            }
            if (blockType.operandCount() > 0) {
                List<LadderJsonBlock.JsonBlockFunction> blockFunctions = jsonBlock.getBlockFunctions();
                if (blockFunctions == null) {
                    tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat",
                            "[blockFunctionAddress][blockFunctionValue][blockFunctionValueRadix]"), true);
                    return false;
                }
                int fnCount = Math.min(blockFunctions.size(), LadderGrid.LADDER_BLOCK_FUNCTIONS);
                for (int i = 0; i < fnCount; i++) {
                    LadderJsonBlock.JsonBlockFunction jsonFn = blockFunctions.get(i);
                    if ((jsonFn == null)
                            || ((jsonFn.address() == null)
                                    && ((jsonFn.value() == null) || (jsonFn.radix() == null)))) {
                        tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat",
                                "[blockFunctionAddress][blockFunctionValue][blockFunctionValueRadix]"), true);
                        return false;
                    }
                }
            }
        }

        mutator.blockChangeBlock(pane.getLadder(), grid, gridPane, blockType);

        mutator.blockChangeVertical(pane.getLadder(), grid, gridPane, jsonBlock.isVertical());
        if (isVerticalCheck && (grid.getUpLadderGrid() != null)) {
            grid.getUpLadderGrid().setVerticalOr(jsonBlock.isVertical());
            LadderGridPane upGridPane = pane.findGridPane(grid.getUpLadderGrid());
            if (upGridPane != null) {
                upGridPane.changeStrokeVerticalOr();
            }
        }

        mutator.blockChangeVerticalOr(pane.getLadder(), grid, gridPane, jsonBlock.isVerticalOr());
        if (isVerticalCheck && (grid.getDownLadderGrid() != null)) {
            grid.getDownLadderGrid().setVertical(jsonBlock.isVerticalOr());
            LadderGridPane downGridPane = pane.findGridPane(grid.getDownLadderGrid());
            if (downGridPane != null) {
                downGridPane.changeStrokeVertical();
            }
        }

        LadderBlock restoredBlock = grid.getBlock();
        if ((restoredBlock == LadderBlock.EMPTY) || (restoredBlock == LadderBlock.CONNECT_LINE)) {
            clearCellFields(grid);
        } else if (restoredBlock == LadderBlock.BLOCK_COMMENT) {
            mutator.blockChangeComment(pane.getLadder(), grid, gridPane, jsonBlock.getComment());
            clearCellFields(grid);
        } else if (restoredBlock == LadderBlock.SCRIPT) {
            mutator.blockChangeAddress(pane.getLadder(), grid, gridPane, jsonBlock.getAddress(), commentMap);
            for (int i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                grid.getBlockFunctions()[i].clear();
            }
            mutator.blockChangeScript(pane.getLadder(), grid, gridPane, jsonBlock.getBlockScript());
        } else if ((restoredBlock != null) && (restoredBlock.isContact() || restoredBlock.isOutput())) {
            if (restoredBlock.hasAddress()) {
                mutator.blockChangeAddress(pane.getLadder(), grid, gridPane, jsonBlock.getAddress(),
                        restoredBlock.usesIoAddress() ? commentMap : null);
            } else {
                mutator.blockChangeAddress(pane.getLadder(), grid, gridPane,
                        LadderGrid.LADDER_GRID_INITIAL_ADDRESS, null);
            }

            if (restoredBlock.operandCount() > 0) {
                if (!mutator.blockChangeFunction(pane.getLadder(), grid, gridPane, jsonBlock.getBlockFunctions())) {
                    tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat",
                            "[blockFunctionAddress][blockFunctionValue][blockFunctionValueRadix]"), true);
                    return false;
                }
            } else {
                for (int i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                    grid.getBlockFunctions()[i].clear();
                }
            }
            grid.setBlockScript(LadderGrid.LADDER_GRID_INITIAL_BLOCK_SCRIPT);
        }
        if (isEditing) {
            gridPane.setEditing(true);
        }
        return true;
    }

    private static void clearCellFields(LadderGrid grid) {
        grid.setAddress(LadderGrid.LADDER_GRID_INITIAL_ADDRESS);
        grid.setBlockValue(LadderGrid.LADDER_GRID_INITIAL_BLOCK_VALUE);
        for (int i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
            grid.getBlockFunctions()[i].clear();
        }
        grid.setBlockScript(LadderGrid.LADDER_GRID_INITIAL_BLOCK_SCRIPT);
    }

    static boolean restoreComments(LadderEditTransaction tx, LadderStructureEditor editor, Ladders defaultLadders,
            LadderJson ladderJson) {
        return restoreComments(tx, editor, defaultLadders, defaultLadders.getTabLadder(),
                defaultLadders.getTreeTableIo(), defaultLadders.getIoMap(),
                defaultLadders.getCommentMap(), ladderJson);
    }

    static boolean restoreComments(LadderEditTransaction tx, LadderStructureEditor editor, Ladders ladders,
            TabPane tabPane, TreeTableView<LadderTreeTableIo> treeTableView,
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap, LadderJson ladderJson) {
        if ((ladderJson != null) && (ladderJson.getComments() != null)) {
            for (int index = 0, size = ladderJson.getComments().size(); index < size; index++) {
                LadderJsonComment jsonComment = ladderJson.getComments().get(index);
                if ((jsonComment == null) || (jsonComment.idx() == null) || (jsonComment.address() == null)
                        || (jsonComment.comment() == null)) {
                    tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[idx][address][comment]"), true);
                    return false;
                }
                int idx = jsonComment.idx();
                if ((idx < 0) || (idx >= commentMap.size()) || (idx >= ioMap.size())) {
                    tx.writeLog(I18n.get("log.ladder.unexpectedDataFormat", "[idx]"), true);
                    return false;
                }
                editor.changeComment(tabPane, treeTableView, ioMap, commentMap, idx, jsonComment.address(),
                        jsonComment.comment());
                if (jsonComment.value() != null) {
                    if ((ladders != null) && (ioMap == ladders.getIoMap())) {
                        ladders.setInitialValue(idx, jsonComment.address(), jsonComment.value());
                    } else {
                        LadderIo io = ioMap.get(idx).get(jsonComment.address());
                        if (io != null) {
                            io.setValue(jsonComment.value());
                        }
                        if ((treeTableView != null) && (treeTableView.getRoot() != null)) {
                            ObservableList<TreeItem<LadderTreeTableIo>> ladderRows = treeTableView.getRoot().getChildren();
                            if (idx < ladderRows.size()) {
                                for (TreeItem<LadderTreeTableIo> row : ladderRows.get(idx).getChildren()) {
                                    if ((row.getValue() != null)
                                            && jsonComment.address().equals(row.getValue().getAddress())) {
                                        row.getValue().setValue(jsonComment.value());
                                        break;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return true;
    }
}
