/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputDialog;
import javafx.scene.image.Image;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseDragEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import ken.mizoguch.decotofu.I18n;

/**
 *
 * @author mizoguch-ken
 */
public class LadderPane extends GridPane {

    private Stage stage_;
    private List<Image> icons_;

    private final Ladders ladders_;
    private final LadderCommand ladderCommand_;
    private final Ladder ladder_;

    private final List<LadderGrid> previousGrids_;
    private final double gridMinSize_, gridMaxSize_, gridContentsWidth_, gridContentsHight_;
    private double zoomLevel_ = 1.0;
    private double zoomBaseCellSize_ = -1.0;
    private boolean isChanged_;
    private boolean suppressNextSlashTyped_;

    private static final Pattern PATTERN_INPUT = Pattern.compile("[\\s]*;[\\s]*");
    private static final Pattern PATTERN_BLOCK = Pattern.compile("[\\s]+");

    /**
     *
     * @param ladders
     * @param idx
     * @param name
     * @param gridColumn
     * @param gridRow
     * @param gridMinSize
     * @param gridMaxSize
     * @param gridContentsWidth
     * @param gridContentsHight
     */
    // the constructor calls members which a subclass could override : the class is never subclassed
    @SuppressWarnings("this-escape")
    public LadderPane(Ladders ladders, int idx, String name, int gridColumn, int gridRow, double gridMinSize,
            double gridMaxSize, double gridContentsWidth, double gridContentsHight) {
        ladders_ = ladders;
        if (ladders_ == null) {
            ladderCommand_ = null;
        } else {
            ladderCommand_ = ladders_.getLadderCommand();
        }
        ladder_ = new Ladder(idx, name, gridColumn, gridRow);
        if (ladders_ != null) {
            ladder_.setErrorListener(ladders_::reportError);
            ladder_.setStructuredErrorListener(ladders_::reportError);
        }

        previousGrids_ = new ArrayList<>();
        gridMinSize_ = gridMinSize;
        gridMaxSize_ = gridMaxSize;
        gridContentsWidth_ = gridContentsWidth;
        gridContentsHight_ = gridContentsHight;
        isChanged_ = false;
        suppressNextSlashTyped_ = false;

        createGrids();
    }

    boolean consumeSuppressedSlashTyped() {
        if (suppressNextSlashTyped_) {
            suppressNextSlashTyped_ = false;
            return true;
        }
        return false;
    }

    static String formatGridCommand(LadderGrid grid) {
        if ((grid == null) || (grid.getBlock() == null)) {
            return "";
        }
        LadderBlock block = grid.getBlock();
        StringBuilder defaultValue = new StringBuilder();
        String address = (grid.getAddress() != null) ? grid.getAddress() : "";
        switch (block) {
            case BLOCK_COMMENT -> {
                defaultValue.append(LadderBlock.BLOCK_COMMENT.toCommand());
                if (grid.getComment() != null) {
                    defaultValue.append(grid.getComment());
                }
            }
            case SCRIPT -> {
                defaultValue.append(LadderBlock.SCRIPT.toCommand());
                defaultValue.append(" ");
                defaultValue.append(address).append("; ");
                if (grid.getBlockScript() != null) {
                    defaultValue.append(grid.getBlockScript());
                }
            }
            default -> {
                if ((block == LadderBlock.EMPTY) || (block == LadderBlock.CONTENTS)
                        || (block == LadderBlock.CONNECT_LINE)) {
                    break;
                }
                defaultValue.append(block.toCommand());
                if (!block.hasAddress()) {
                    break;
                }
                defaultValue.append(" ").append(address);
                int ops = Math.min(block.operandCount(), grid.getBlockFunctions().length);
                for (int i = 0; i < ops; i++) {
                    LadderGrid.BlockFunction fn = grid.getBlockFunctions()[i];
                    defaultValue.append(" ");
                    if (fn.isNumber()) {
                        defaultValue.append(LadderNumber.format(fn.getValue(), fn.getRadix()));
                    } else if (fn.getAddress() != null) {
                        defaultValue.append(fn.getAddress());
                    }
                }
            }
        }
        return defaultValue.toString();
    }

    /**
     *
     * @param stage
     * @param icons
     */
    public void startUp(Stage stage, List<Image> icons) {
        stage_ = stage;
        icons_ = icons;
    }

    /**
     *
     * @return
     */
    public boolean cleanUp() {
        getChildren().clear();
        return true;
    }

    /**
     *
     * @return
     */
    public Ladder getLadder() {
        return ladder_;
    }

    /**
     *
     * @return
     */
    public List<LadderGrid> getPreviousGrids() {
        return previousGrids_;
    }

    /**
     *
     * @return
     */
    public boolean isChanged() {
        return isChanged_;
    }

    /**
     *
     * @param isChanged
     */
    public void setChanged(boolean isChanged) {
        isChanged_ = isChanged;
    }

    /**
     *
     */
    public void clearEditing() {
        LadderGridPane gridPane;
        int index, size;

        for (index = 0, size = getChildren().size(); index < size; index++) {
            gridPane = (LadderGridPane) getChildren().get(index);
            gridPane.setEditing(false);
        }
    }

    public void clearErrorHighlights() {
        for (Node child : getChildren()) {
            if (child instanceof LadderGridPane gridPane) {
                gridPane.setErrorHighlight(false);
            }
        }
    }

    public void highlightErrorCell(int column, int row) {
        if ((column > 0) && (row > 0)) {
            LadderGridPane gridPane = findGridPane(column, row);
            if (gridPane != null) {
                gridPane.setErrorHighlight(true);
            }
        }
    }

    public void refreshTheme() {
        for (Node child : getChildren()) {
            if (child instanceof LadderGridPane gridPane) {
                gridPane.refreshTheme();
            }
        }
    }

    public double getZoomLevel() {
        return zoomLevel_;
    }

    public void applyZoom(double zoom, ScrollPane scrollPane) {
        double clamped = Math.max(0.5, Math.min(2.0, zoom));
        if (Math.abs(clamped - 1.0) < 0.01) {
            zoomLevel_ = 1.0;
            zoomBaseCellSize_ = -1.0;
            if (scrollPane != null) {
                scrollPane.setFitToWidth(true);
                scrollPane.setFitToHeight(true);
            }
        } else {
            if (zoomBaseCellSize_ <= 0.0) {
                LadderGridPane sample = findGridPane(1, 1);
                double w = (sample != null) ? sample.getWidth() : 0.0;
                zoomBaseCellSize_ = (w >= gridMinSize_) ? w : Math.max(gridMinSize_, 86.0);
            }
            zoomLevel_ = clamped;
            if (scrollPane != null) {
                scrollPane.setFitToWidth(false);
                scrollPane.setFitToHeight(false);
            }
        }
        for (Node child : getChildren()) {
            if (child instanceof LadderGridPane gp) {
                LadderGrid g = gp.getLadderGrid();
                applyGridPaneSize(gp, g.getColumnIndex(), g.getRowIndex());
            }
        }
        requestLayout();
    }

    private void applyGridPaneSize(LadderGridPane gridPane, int columnIndex, int rowIndex) {
        if (Math.abs(zoomLevel_ - 1.0) < 0.01) {
            if ((columnIndex == 0) && (rowIndex == 0)) {
                gridPane.setMinSize(gridContentsWidth_, gridContentsHight_);
                gridPane.setPrefSize(gridContentsWidth_, gridContentsHight_);
                gridPane.setMaxSize(gridContentsWidth_, gridContentsHight_);
            } else if (columnIndex == 0) {
                gridPane.setMinSize(gridContentsWidth_, gridMinSize_);
                gridPane.setPrefSize(gridContentsWidth_, gridMaxSize_);
                gridPane.setMaxSize(gridContentsWidth_, gridMaxSize_);
            } else if (rowIndex == 0) {
                gridPane.setMinSize(gridMinSize_, gridContentsHight_);
                gridPane.setPrefSize(gridMaxSize_, gridContentsHight_);
                gridPane.setMaxSize(gridMaxSize_, gridContentsHight_);
            } else {
                gridPane.setMinSize(gridMinSize_, gridMinSize_);
                gridPane.setPrefSize(gridMaxSize_, gridMaxSize_);
                gridPane.setMaxSize(gridMaxSize_, gridMaxSize_);
            }
        } else {
            double cw = gridContentsWidth_ * zoomLevel_;
            double ch = gridContentsHight_ * zoomLevel_;
            double cell = Math.max(gridMinSize_ * 0.5, zoomBaseCellSize_ * zoomLevel_);
            if ((columnIndex == 0) && (rowIndex == 0)) {
                gridPane.setMinSize(cw, ch);
                gridPane.setPrefSize(cw, ch);
                gridPane.setMaxSize(cw, ch);
            } else if (columnIndex == 0) {
                gridPane.setMinSize(cw, cell);
                gridPane.setPrefSize(cw, cell);
                gridPane.setMaxSize(cw, cell);
            } else if (rowIndex == 0) {
                gridPane.setMinSize(cell, ch);
                gridPane.setPrefSize(cell, ch);
                gridPane.setMaxSize(cell, ch);
            } else {
                gridPane.setMinSize(cell, cell);
                gridPane.setPrefSize(cell, cell);
                gridPane.setMaxSize(cell, cell);
            }
        }
    }

    ScrollPane findOwningScrollPane() {
        Parent p = getParent();
        while (p != null) {
            if (p instanceof ScrollPane sp) {
                return sp;
            }
            p = p.getParent();
        }
        return null;
    }

    /**
     *
     * @param address
     * @param comment
     */
    public void setComments(String address, String comment) {
        LadderGridPane grid;
        int index, size;

        for (index = 0, size = getChildren().size(); index < size; index++) {
            grid = (LadderGridPane) getChildren().get(index);
            if (address.equals(grid.getLadderGrid().getAddress())) {
                grid.getLadderGrid().setComment(comment);
                grid.changeComment();
            }
        }
    }

    /**
     *
     * @param ioMap
     * @param scrollPane
     */
    public void refreshView(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, ScrollPane scrollPane) {
        LadderGrid grid;
        LadderGridPane gridPane;
        double viewMinX, viewMinY, viewMaxX, viewMaxY;
        double gridMinX, gridMinY, gridMaxX, gridMaxY;
        String address;
        int idx, index, size;

        viewMinX = -scrollPane.getViewportBounds().getMinX();
        viewMinY = -scrollPane.getViewportBounds().getMinY();
        viewMaxX = scrollPane.getViewportBounds().getWidth() + viewMinX;
        viewMaxY = scrollPane.getViewportBounds().getHeight() + viewMinY;

        for (index = 0, size = ladder_.getInGrids().size(); index < size; index++) {
            grid = ladder_.getInGrids().get(index);
            if (grid == null) {
                continue;
            }
            gridPane = findGridPane(grid);
            if (gridPane == null) {
                continue;
            }
            gridMinX = gridPane.getBoundsInParent().getMinX() + gridPane.getWidth();
            gridMinY = gridPane.getBoundsInParent().getMinY() + gridPane.getHeight();
            gridMaxX = gridPane.getBoundsInParent().getMaxX() - gridPane.getWidth();
            gridMaxY = gridPane.getBoundsInParent().getMaxY() - gridPane.getHeight();
            if (!((gridMinX > viewMinX) && (gridMinY > viewMinY) && (gridMaxX < viewMaxX)
                    && (gridMaxY < viewMaxY))) {
                continue;
            }

            LadderBlock block = grid.getBlock();
            if (!block.usesIoAddress()) {
                if (block == LadderBlock.ALWAYS_ON) {
                    grid.setBlockLd(true);
                    gridPane.changeBlockIO();
                } else if (block == LadderBlock.ALWAYS_OFF) {
                    grid.setBlockLd(false);
                    gridPane.changeBlockIO();
                }
                continue;
            }

            address = grid.getAddress();
            idx = resolveIoScopeIdx(address);
            LadderIo io = ((address != null) && (idx >= 0) && (idx < ioMap.size())) ? ioMap.get(idx).get(address)
                    : null;
            if (io == null) {
                continue;
            }

            if (block.isLoad()) {
                grid.setBlockValue(io.getValue());
                grid.setBlockLd(io.isLd());
                gridPane.setDisplayRadix(ladders_.getDisplayRadix(ladder_.getIdx(), address));
                gridPane.changeBlockIO();
            } else if (block.isComparison()) {
                grid.setBlockValue(io.getValue());
                syncOperandValuesFromIo(grid, ioMap);
                gridPane.setDisplayRadix(ladders_.getDisplayRadix(ladder_.getIdx(), address));
                gridPane.changeBlockIO();
                gridPane.changeBlockFunction();
            }
        }

        for (index = 0, size = ladder_.getOutGrids().size(); index < size; index++) {
            grid = ladder_.getOutGrids().get(index);
            if (grid == null) {
                continue;
            }
            LadderBlock block = grid.getBlock();
            if (!block.usesIoAddress()) {
                continue;
            }
            gridPane = findGridPane(grid);
            address = grid.getAddress();
            idx = resolveIoScopeIdx(address);
            LadderIo io = ((address != null) && (idx >= 0) && (idx < ioMap.size())) ? ioMap.get(idx).get(address)
                    : null;
            if ((gridPane != null) && (io != null)) {
                gridMinX = gridPane.getBoundsInParent().getMinX() + gridPane.getWidth();
                gridMinY = gridPane.getBoundsInParent().getMinY() + gridPane.getHeight();
                gridMaxX = gridPane.getBoundsInParent().getMaxX() - gridPane.getWidth();
                gridMaxY = gridPane.getBoundsInParent().getMaxY() - gridPane.getHeight();

                if ((gridMinX > viewMinX) && (gridMinY > viewMinY) && (gridMaxX < viewMaxX)
                        && (gridMaxY < viewMaxY)) {
                    grid.setBlockValue(io.getValue());
                    grid.setBlockLd(io.isLd());
                    if (block.isTimerOrCounter()) {
                        if (hasAnyNumericOperand(grid, block)) {
                            grid.setCumulativeValue(io.getCumulativeValue());
                        }
                        syncOperandValuesFromIo(grid, ioMap);
                        gridPane.setDisplayRadix(ladders_.getDisplayRadix(ladder_.getIdx(), address));
                        gridPane.changeBlockIO();
                        gridPane.changeBlockFunction();
                    } else if (block.isOutput()) {
                        gridPane.setDisplayRadix(ladders_.getDisplayRadix(ladder_.getIdx(), address));
                        gridPane.changeBlockIO();
                    }
                }
            }
        }
    }

    private int resolveIoScopeIdx(String address) {
        if ((address != null) && address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
            return ladder_.getIdx();
        }
        return LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
    }

    private static boolean hasAnyNumericOperand(LadderGrid grid, LadderBlock block) {
        int ops = Math.min(block.operandCount(), grid.getBlockFunctions().length);
        for (int i = 0; i < ops; i++) {
            if (grid.getBlockFunctions()[i].isNumber()) {
                return true;
            }
        }
        return false;
    }

    private void syncOperandValuesFromIo(LadderGrid grid, CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap) {
        int ops = Math.min(grid.getBlock().operandCount(), grid.getBlockFunctions().length);
        for (int i = 0; i < ops; i++) {
            LadderGrid.BlockFunction fn = grid.getBlockFunctions()[i];
            if (!fn.isNumber()) {
                String opAddr = fn.getAddress();
                int opIdx = resolveIoScopeIdx(opAddr);
                if ((opAddr != null) && (opIdx >= 0) && (opIdx < ioMap.size()) && ioMap.get(opIdx).containsKey(opAddr)) {
                    fn.setValue(ioMap.get(opIdx).get(opAddr).getValue());
                }
            }
        }
    }

    /**
     *
     * @param event
     * @param scrollPane
     * @return
     */
    public boolean onKeyPressed(KeyEvent event, ScrollPane scrollPane) {
        boolean changed = false;
        suppressNextSlashTyped_ = false;

        if ((ladders_ != null) && (!previousGrids_.isEmpty())) {
            LadderGrid grid, previousGrid;
            LadderGridPane gridPane, previousGridPane;

            switch (event.getCode()) {
                case ENTER:
                    if (!event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        if (previousGrids_.size() == 1) {
                            previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                            if ((previousGrid.getColumnIndex() > 0) && (previousGrid.getRowIndex() > 0)) {
                                String defaultCommand = formatGridCommand(previousGrid);
                                if (ladders_.getDesignController() != null) {
                                    ladders_.openCommandInput(this, scrollPane, defaultCommand, true, null);
                                } else {
                                    previousGridPane = findGridPane(previousGrid);
                                    changed = keyInput(defaultCommand, previousGrid, previousGridPane);
                                    if (stage_ != null) {
                                        stage_.requestFocus();
                                    }
                                }
                            }
                        }
                    }
                    break;
                case LEFT:
                    if (event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if (previousGrid.getColumnIndex() > 0) {
                            ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getLeftLadderGrid(), true);
                        }
                    } else if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if ((previousGrid.getColumnIndex() > 1) && (previousGrid.getRowIndex() > 0)) {
                            grid = previousGrid.getLeftLadderGrid();
                            gridPane = findGridPane(grid);
                            ladderCommand_.blockChangeConnectLineLeft(ladder_, previousGrid, grid, gridPane,
                                    grid.getBlock() != LadderBlock.CONNECT_LINE);
                            ladderCommand_.blockChangeSelect(scrollPane, this, grid, false);
                            changed = true;
                        }
                    } else if (!event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if (previousGrid.getColumnIndex() > 0) {
                            ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getLeftLadderGrid(), false);
                        }
                    }
                    break;
                case UP:
                    if (event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if (previousGrid.getRowIndex() > 0) {
                            if (previousGrid.getColumnIndex() == 0) {
                                ladderCommand_.blockChangeSelectRow(scrollPane, this, previousGrid.getRowIndex(),
                                        previousGrid.getUpLadderGrid(), true);
                            } else {
                                ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getUpLadderGrid(),
                                        true);
                            }
                        }
                    } else if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if ((previousGrid.getColumnIndex() > 1) && (previousGrid.getRowIndex() > 1)) {
                            grid = previousGrid.getUpLadderGrid();
                            gridPane = findGridPane(grid);
                            previousGridPane = findGridPane(previousGrid);
                            ladderCommand_.blockChangeVerticalOrVertical(ladder_, previousGrid, previousGridPane, grid,
                                    gridPane, !previousGrid.isVertical());
                            ladderCommand_.blockChangeSelect(scrollPane, this, grid, false);
                            changed = true;
                        }
                    } else if (!event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if (previousGrid.getRowIndex() > 0) {
                            ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getUpLadderGrid(), false);
                        }
                    }
                    break;
                case RIGHT:
                    if (event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if (previousGrid.getColumnIndex() < (ladder_.getColumn() - 1)) {
                            ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getRightLadderGrid(), true);
                        }
                    } else if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if ((previousGrid.getColumnIndex() > 0)
                                && (previousGrid.getColumnIndex() < (ladder_.getColumn() - 1))
                                && (previousGrid.getRowIndex() > 0)) {
                            grid = previousGrid.getRightLadderGrid();
                            if (grid != null) {
                                previousGridPane = findGridPane(previousGrid);
                                ladderCommand_.blockChangeConnectLineRight(ladder_, previousGrid, grid, previousGridPane,
                                        previousGrid.getBlock() != LadderBlock.CONNECT_LINE);
                                ladderCommand_.blockChangeSelect(scrollPane, this, grid, false);
                                changed = true;
                            }
                        }
                    } else if (!event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if (previousGrid.getColumnIndex() < (ladder_.getColumn() - 1)) {
                            ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getRightLadderGrid(),
                                    false);
                        }
                    }
                    break;
                case DOWN:
                    if (event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if (previousGrid.getRowIndex() < (ladder_.getRow() - 1)) {
                            if (previousGrid.getColumnIndex() == 0) {
                                ladderCommand_.blockChangeSelectRow(scrollPane, this, previousGrid.getRowIndex(),
                                        previousGrid.getDownLadderGrid(), true);
                            } else {
                                ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getDownLadderGrid(),
                                        true);
                            }
                        }
                    } else if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if ((previousGrid.getColumnIndex() > 1) && (previousGrid.getRowIndex() > 0)
                                && (previousGrid.getRowIndex() < (ladder_.getRow() - 1))) {
                            grid = previousGrid.getDownLadderGrid();
                            if (grid != null) {
                                gridPane = findGridPane(grid);
                                previousGridPane = findGridPane(previousGrid);
                                ladderCommand_.blockChangeVerticalVerticalOr(ladder_, previousGrid, previousGridPane,
                                        grid, gridPane, !grid.isVertical());
                                ladderCommand_.blockChangeSelect(scrollPane, this, grid, false);
                                changed = true;
                            }
                        }
                    } else if (!event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if (previousGrid.getRowIndex() < (ladder_.getRow() - 1)) {
                            ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getDownLadderGrid(), false);
                        }
                    }
                    break;
                case SLASH:
                    if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if ((previousGrid.getColumnIndex() > 0) && (previousGrid.getRowIndex() > 0)) {
                            previousGridPane = findGridPane(previousGrid);
                            // change
                            switch (previousGrid.getBlock()) {
                                case LOAD:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.LOAD_RISING);
                                    changed = true;
                                    break;
                                case LOAD_NOT:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.LOAD_RISING_NOT);
                                    changed = true;
                                    break;
                                case LOAD_RISING:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.LOAD_FALLING);
                                    changed = true;
                                    break;
                                case LOAD_RISING_NOT:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.LOAD_FALLING_NOT);
                                    changed = true;
                                    break;
                                case LOAD_FALLING:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.LOAD);
                                    changed = true;
                                    break;
                                case LOAD_FALLING_NOT:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.LOAD_NOT);
                                    changed = true;
                                    break;
                                case OUT:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.OUT_RISING);
                                    changed = true;
                                    break;
                                case OUT_NOT:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.OUT_RISING_NOT);
                                    changed = true;
                                    break;
                                case OUT_RISING:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.OUT_FALLING);
                                    changed = true;
                                    break;
                                case OUT_RISING_NOT:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.OUT_FALLING_NOT);
                                    changed = true;
                                    break;
                                case OUT_FALLING:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.OUT);
                                    changed = true;
                                    break;
                                case OUT_FALLING_NOT:
                                    ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane,
                                            LadderBlock.OUT_NOT);
                                    changed = true;
                                    break;
                                default:
                                    break;
                            }
                        }
                    } else if (!event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        if (invertSelectedBlock()) {
                            changed = true;
                            suppressNextSlashTyped_ = true;
                        }
                    }
                    break;
                case C:
                    if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                        // copy
                        ladderCommand_.blocksCopy(previousGrids_);
                    }
                    break;
                case F:
                    if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if ((previousGrid.getBlock() != LadderBlock.CONTENTS)
                                && (previousGrid.getBlock() != LadderBlock.EMPTY)
                                && (previousGrid.getBlock() != LadderBlock.CONNECT_LINE)) {
                            Set<String> addresses = new LinkedHashSet<>();
                            String mainAddress = previousGrid.getAddress();
                            if ((mainAddress != null) && !mainAddress.isEmpty()) {
                                addresses.add(mainAddress);
                            }
                            for (int i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                                LadderGrid.BlockFunction fn = previousGrid.getBlockFunctions()[i];
                                if ((fn != null) && !fn.isNumber()) {
                                    String fnAddress = fn.getAddress();
                                    if ((fnAddress != null) && !fnAddress.isEmpty()) {
                                        addresses.add(fnAddress);
                                    }
                                }
                            }
                            if (ladders_.getDesignController() != null) {
                                ladders_.getDesignController().setIoPanelVisible(true);
                            }
                            ladders_.getTableIo().getItems().clear();
                            for (String addr : addresses) {
                                addTableIo(addr, previousGrid);
                            }
                        }
                    }
                    break;
                case V:
                    if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if ((previousGrid.getColumnIndex() > 0) && (previousGrid.getRowIndex() > 0)) {
                            // paste
                            changed = ladderCommand_.blockPaste(this, previousGrid);
                        }
                    }
                    break;
                case X:
                    if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                        // cut
                        if (ladderCommand_.blocksCut(this, previousGrids_)) {
                            changed = true;
                        }
                    }
                    break;
                case DELETE:
                    if (event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if (previousGrid.getRowIndex() > 0) {
                            if (ladderCommand_.ladderRemoveRow(this, previousGrid)) {
                                if (previousGrid.getDownLadderGrid() != null) {
                                    ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getDownLadderGrid(),
                                            false);
                                } else if (previousGrid.getUpLadderGrid() != null) {
                                    ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getUpLadderGrid(),
                                            false);
                                } else {
                                    ladderCommand_.blockChangeSelect(scrollPane, this, null, false);
                                }
                                changed = true;
                            }
                        }
                    } else if (!event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        // delete block
                        if (ladderCommand_.blocksClear(this, previousGrids_)) {
                            changed = true;
                        }
                    }
                    break;
                case INSERT:
                    if (event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        previousGrid = previousGrids_.get(previousGrids_.size() - 1);
                        if (previousGrid.getRowIndex() > 0) {
                            // insert line
                            if (ladderCommand_.ladderInsertRow(this, previousGrid)) {
                                if (previousGrid.getUpLadderGrid() != null) {
                                    ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getUpLadderGrid(),
                                            false);
                                } else if (previousGrid.getDownLadderGrid() != null) {
                                    ladderCommand_.blockChangeSelect(scrollPane, this, previousGrid.getDownLadderGrid(),
                                            false);
                                } else {
                                    ladderCommand_.blockChangeSelect(scrollPane, this, null, false);
                                }
                                changed = true;
                            }
                        }
                    }
                    break;
                default:
                    break;
            }
        }
        isChanged_ |= changed;
        return changed;
    }

    public boolean invertSelectedBlock() {
        if ((ladders_ == null) || (ladderCommand_ == null) || previousGrids_.isEmpty()) {
            return false;
        }
        LadderGrid previousGrid = previousGrids_.get(previousGrids_.size() - 1);
        if ((previousGrid.getColumnIndex() <= 0) || (previousGrid.getRowIndex() <= 0)) {
            return false;
        }
        LadderGridPane previousGridPane = findGridPane(previousGrid);
        LadderBlock inverted = invertedBlock(previousGrid.getBlock());
        if (inverted == null) {
            return false;
        }
        ladderCommand_.blockChangeBlock(ladder_, previousGrid, previousGridPane, inverted);
        isChanged_ = true;
        return true;
    }

    private static LadderBlock invertedBlock(LadderBlock block) {
        if (block == null) {
            return null;
        }
        return switch (block) {
            case LOAD -> LadderBlock.LOAD_NOT;
            case LOAD_NOT -> LadderBlock.LOAD;
            case LOAD_RISING -> LadderBlock.LOAD_RISING_NOT;
            case LOAD_RISING_NOT -> LadderBlock.LOAD_RISING;
            case LOAD_FALLING -> LadderBlock.LOAD_FALLING_NOT;
            case LOAD_FALLING_NOT -> LadderBlock.LOAD_FALLING;
            case PULSE_RISING -> LadderBlock.PULSE_FALLING;
            case PULSE_FALLING -> LadderBlock.PULSE_RISING;
            case ALWAYS_ON -> LadderBlock.ALWAYS_OFF;
            case ALWAYS_OFF -> LadderBlock.ALWAYS_ON;
            case CLOCK_100MS -> LadderBlock.CLOCK_1S;
            case CLOCK_1S -> LadderBlock.CLOCK_100MS;
            case OUT -> LadderBlock.OUT_NOT;
            case OUT_NOT -> LadderBlock.OUT;
            case OUT_RISING -> LadderBlock.OUT_RISING_NOT;
            case OUT_RISING_NOT -> LadderBlock.OUT_RISING;
            case OUT_FALLING -> LadderBlock.OUT_FALLING_NOT;
            case OUT_FALLING_NOT -> LadderBlock.OUT_FALLING;
            case COMPARISON_EQUAL -> LadderBlock.COMPARISON_NOT_EQUAL;
            case COMPARISON_NOT_EQUAL -> LadderBlock.COMPARISON_EQUAL;
            case COMPARISON_LESS -> LadderBlock.COMPARISON_GREATER_EQUAL;
            case COMPARISON_LESS_EQUAL -> LadderBlock.COMPARISON_GREATER;
            case COMPARISON_GREATER -> LadderBlock.COMPARISON_LESS_EQUAL;
            case COMPARISON_GREATER_EQUAL -> LadderBlock.COMPARISON_LESS;
            case COMPARISON_IN_RANGE -> LadderBlock.COMPARISON_OUT_RANGE;
            case COMPARISON_OUT_RANGE -> LadderBlock.COMPARISON_IN_RANGE;
            case COMPARISON_BIT_TEST -> LadderBlock.COMPARISON_BIT_TEST_NOT;
            case COMPARISON_BIT_TEST_NOT -> LadderBlock.COMPARISON_BIT_TEST;
            case SET -> LadderBlock.RESET;
            case RESET -> LadderBlock.SET;
            case SR_LATCH -> LadderBlock.RS_LATCH;
            case RS_LATCH -> LadderBlock.SR_LATCH;
            case BIT_SET -> LadderBlock.BIT_RESET;
            case BIT_RESET -> LadderBlock.BIT_SET;
            case ZONE_SET -> LadderBlock.ZONE_RESET;
            case ZONE_RESET -> LadderBlock.ZONE_SET;
            case INCREMENT -> LadderBlock.DECREMENT;
            case DECREMENT -> LadderBlock.INCREMENT;
            case MINIMUM -> LadderBlock.MAXIMUM;
            case MAXIMUM -> LadderBlock.MINIMUM;
            case ARRAY_MIN -> LadderBlock.ARRAY_MAX;
            case ARRAY_MAX -> LadderBlock.ARRAY_MIN;
            case TO_BCD -> LadderBlock.FROM_BCD;
            case FROM_BCD -> LadderBlock.TO_BCD;
            case TO_GRAY -> LadderBlock.FROM_GRAY;
            case FROM_GRAY -> LadderBlock.TO_GRAY;
            case FLOOR -> LadderBlock.CEIL;
            case CEIL -> LadderBlock.FLOOR;
            case TO_DEG -> LadderBlock.TO_RAD;
            case TO_RAD -> LadderBlock.TO_DEG;
            case NAND_BITS -> LadderBlock.NOR_BITS;
            case NOR_BITS -> LadderBlock.NAND_BITS;
            case ROTATE_LEFT -> LadderBlock.ROTATE_RIGHT;
            case ROTATE_RIGHT -> LadderBlock.ROTATE_LEFT;
            case BIT_SHIFT_LEFT -> LadderBlock.BIT_SHIFT_RIGHT;
            case BIT_SHIFT_RIGHT -> LadderBlock.BIT_SHIFT_LEFT;
            case WORD_SHIFT_LEFT -> LadderBlock.WORD_SHIFT_RIGHT;
            case WORD_SHIFT_RIGHT -> LadderBlock.WORD_SHIFT_LEFT;
            case DECODE -> LadderBlock.ENCODE;
            case ENCODE -> LadderBlock.DECODE;
            case FIFO_READ -> LadderBlock.LIFO_READ;
            case LIFO_READ -> LadderBlock.FIFO_READ;
            case TIMER -> LadderBlock.TIMER_NOT;
            case TIMER_NOT -> LadderBlock.TIMER;
            case COUNTER -> LadderBlock.COUNTER_NOT;
            case COUNTER_NOT -> LadderBlock.COUNTER;
            case MASTER_CONTROL -> LadderBlock.MASTER_CONTROL_RESET;
            case MASTER_CONTROL_RESET -> LadderBlock.MASTER_CONTROL;
            case JUMP -> LadderBlock.LABEL;
            case LABEL -> LadderBlock.JUMP;
            default -> null;
        };
    }

    enum InputResult {
        APPLIED,
        NO_CHANGE,
        INVALID_SYNTAX
    }

    static String formatBlockLabel(LadderBlock block) {
        if (block == null) {
            return "";
        }
        String cmd = block.toCommand();
        return ((cmd != null) && !cmd.isEmpty()) ? cmd : block.toString();
    }

    private boolean keyInput(String defaultValue, LadderGrid grid, LadderGridPane gridPane) {
        TextInputDialog alert = new TextInputDialog(defaultValue);

        alert.initOwner(stage_);
        if ((icons_ != null) && !icons_.isEmpty()) {
            ((Stage) alert.getDialogPane().getScene().getWindow()).getIcons().addAll(icons_);
        }
        alert.setTitle(I18n.get("ladder.input.title"));
        alert.setHeaderText(null);
        alert.setContentText(null);
        alert.setGraphic(null);
        Optional<String> result = alert.showAndWait();

        return result.filter(text -> applyBlockInput(text, grid, gridPane, null)).isPresent();
    }

    public boolean applyBlockInput(String inputText, LadderGrid grid, LadderGridPane gridPane) {
        return applyBlockInput(inputText, grid, gridPane, null);
    }

    public boolean applyBlockInput(String inputText, LadderGrid grid, LadderGridPane gridPane, ScrollPane scrollPane) {
        return applyBlockInputResult(inputText, grid, gridPane, scrollPane) == InputResult.APPLIED;
    }

    InputResult applyBlockInputResult(String inputText, LadderGrid grid, LadderGridPane gridPane,
            ScrollPane scrollPane) {
        if ((ladders_ == null) || (ladderCommand_ == null) || (inputText == null)
                || inputText.trim().isEmpty() || (grid == null) || (gridPane == null)) {
            return InputResult.INVALID_SYNTAX;
        }
        LadderBlock block = LadderBlock.EMPTY;
        String[] mInput, mBlock;
        int cInput, columnIndex, idx, index;
        LadderGrid nextSelectGrid = null;
        String pendingComment = null;
        int pendingCommentIdx = LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;

        String trimmed = inputText.trim();
        String[] firstSplit = PATTERN_INPUT.split(trimmed, 2);
        if (firstSplit.length > 0) {
            String[] headTokens = PATTERN_BLOCK.split(firstSplit[0]);
            if ((headTokens.length >= 1) && (LadderBlock.get(headTokens[0]) == LadderBlock.SCRIPT)) {
                mInput = firstSplit;
            } else {
                mInput = PATTERN_INPUT.split(trimmed);
            }
        } else {
            mInput = PATTERN_INPUT.split(trimmed);
        }
        columnIndex = grid.getColumnIndex();
        idx = LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
        for (cInput = 0; cInput < mInput.length; cInput++) {
            switch (cInput) {
                case 0 -> {
                    mBlock = PATTERN_BLOCK.split(mInput[cInput]);
                    if ((columnIndex > 0) && (mBlock.length >= 1) && !mBlock[0].isEmpty()) {
                        LadderBlock candidate = LadderBlock.get(mBlock[0]);
                        boolean sideOk = candidate.isContact()
                                ? (columnIndex < (ladder_.getColumn() - 1))
                                : (candidate.isOutput() && (columnIndex < ladder_.getColumn()));
                        if (sideOk) {
                            if (!candidate.hasAddress()) {
                                if (mBlock.length == 1) {
                                    block = candidate;
                                }
                            } else if (candidate == LadderBlock.SCRIPT) {
                                if ((mInput.length >= 2) && !mInput[1].isEmpty()
                                        && (mBlock.length >= 2) && !mBlock[1].isEmpty()
                                        && !LadderNumber.isNumber(mBlock[1])) {
                                    block = LadderBlock.SCRIPT;
                                }
                            } else {
                                int needed = 2 + candidate.operandCount();
                                if ((mBlock.length >= needed) && !LadderNumber.isNumber(mBlock[1])) {
                                    boolean tokensOk = true;
                                    for (int t = 1; t < needed; t++) {
                                        if (mBlock[t].isEmpty()) {
                                            tokensOk = false;
                                            break;
                                        }
                                    }
                                    if (tokensOk) {
                                        for (int op = 0; op < candidate.operandCount(); op++) {
                                            if (candidate.requiresAddressOperand(op)
                                                    && LadderNumber.isNumber(mBlock[2 + op])) {
                                                tokensOk = false;
                                                break;
                                            }
                                        }
                                    }
                                    if (tokensOk) {
                                        block = candidate;
                                    }
                                }
                            }
                        }
                    }

                    if (block == LadderBlock.EMPTY) {
                        if ((columnIndex < (ladder_.getColumn() - 1)) && (mInput.length == 2)
                                && mInput[0].isEmpty() && !mInput[1].isEmpty()) {
                            block = LadderBlock.BLOCK_COMMENT;
                        } else {
                            return InputResult.INVALID_SYNTAX;
                        }
                    }

                    ladderCommand_.blockChangeStart();
                    if (block != LadderBlock.BLOCK_COMMENT) {
                        if (block.isOutput()) {
                            if (!ladder_.checkGridOut(grid)) {
                                ladderCommand_.blockChangeEnd(ladder_.getColumn(), ladder_.getRow());
                                return InputResult.INVALID_SYNTAX;
                            }
                            for (index = columnIndex; index < (ladder_.getColumn() - 1); index++) {
                                if (grid.getBlock() != LadderBlock.CONNECT_LINE) {
                                    ladderCommand_.blockChangeOriginal(ladder_, grid);
                                    ladderCommand_.blockClear(ladder_, grid, gridPane);
                                    ladderCommand_.blockChangeBlock(ladder_, grid, gridPane,
                                            LadderBlock.CONNECT_LINE);
                                    ladderCommand_.blockChangeRevised(ladder_, grid);
                                }
                                grid = grid.getRightLadderGrid();
                                gridPane = findGridPane(grid);
                            }
                        }

                        ladderCommand_.blockChangeOriginal(ladder_, grid);
                        if (grid.getBlock() != block) {
                            ladderCommand_.blockClear(ladder_, grid, gridPane);
                            ladderCommand_.blockChangeBlock(ladder_, grid, gridPane, block);
                        }

                        if (block.hasAddress()) {
                            String targetAddress = mBlock[1];
                            if (block.usesIoAddress()
                                    && targetAddress.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
                                idx = ladder_.getIdx();
                            }
                            ladderCommand_.blockChangeAddress(ladder_, grid, gridPane, targetAddress);
                            if (block.usesIoAddress() && ladders_.isComment(idx, targetAddress)) {
                                ladderCommand_.blockChangeComment(ladder_, grid, gridPane,
                                        ladders_.getComment(idx, targetAddress));
                            } else {
                                ladderCommand_.blockChangeComment(ladder_, grid, gridPane,
                                        LadderGrid.LADDER_GRID_INITIAL_COMMENT);
                            }
                        } else {
                            ladderCommand_.blockChangeAddress(ladder_, grid, gridPane,
                                    LadderGrid.LADDER_GRID_INITIAL_ADDRESS);
                            ladderCommand_.blockChangeComment(ladder_, grid, gridPane,
                                    LadderGrid.LADDER_GRID_INITIAL_COMMENT);
                        }

                        int ops = block.operandCount();
                        for (int op = 0; op < ops; op++) {
                            ladderCommand_.blockChangeFunctionValue(ladder_, grid, gridPane, mBlock[2 + op], op);
                        }
                        for (int op = ops; op < LadderGrid.LADDER_BLOCK_FUNCTIONS; op++) {
                            grid.getBlockFunctions()[op].clear();
                        }
                        grid.setBlockScript(LadderGrid.LADDER_GRID_INITIAL_BLOCK_SCRIPT);

                        if (block.isContact()) {
                            nextSelectGrid = grid.getRightLadderGrid();
                        }
                    }
                }
                case 1 -> {
                    if (block == LadderBlock.BLOCK_COMMENT) {
                        ladderCommand_.blockChangeOriginal(ladder_, grid);
                        if (grid.getBlock() != block) {
                            ladderCommand_.blockClear(ladder_, grid, gridPane);
                            ladderCommand_.blockChangeBlock(ladder_, grid, gridPane, block);
                        }
                        ladderCommand_.blockChangeComment(ladder_, grid, gridPane, mInput[cInput]);
                        for (int op = 0; op < LadderGrid.LADDER_BLOCK_FUNCTIONS; op++) {
                            grid.getBlockFunctions()[op].clear();
                        }
                        grid.setBlockScript(LadderGrid.LADDER_GRID_INITIAL_BLOCK_SCRIPT);
                        nextSelectGrid = grid.getRightLadderGrid();
                    } else if (block == LadderBlock.SCRIPT) {
                        ladderCommand_.blockChangeScript(ladder_, grid, gridPane, mInput[cInput]);
                    } else if (block != LadderBlock.EMPTY) {
                        if (ladderCommand_.blockChangeComment(ladder_, grid, gridPane, mInput[cInput])
                                && block.usesIoAddress()) {
                            pendingComment = mInput[cInput];
                            pendingCommentIdx = idx;
                        }
                    }
                }
                case 2 -> {
                    if (block == LadderBlock.SCRIPT) {
                        if (ladderCommand_.blockChangeComment(ladder_, grid, gridPane, mInput[cInput])) {
                            pendingComment = mInput[cInput];
                            pendingCommentIdx = idx;
                        }
                    }
                }
                default -> {
                }
            }
        }
        ladderCommand_.blockChangeRevised(ladder_, grid);
        boolean blockChanged = ladderCommand_.blockChangeEnd(ladder_.getColumn(), ladder_.getRow());
        boolean commentChanged = (pendingComment != null)
                && ladders_.changeComment(pendingCommentIdx, grid.getAddress(), pendingComment);
        if (blockChanged || commentChanged) {
            gridPane.setErrorHighlight(false);
            if (nextSelectGrid != null) {
                ladderCommand_.blockChangeSelect(scrollPane, this, nextSelectGrid, false);
            }
            isChanged_ = true;
            return InputResult.APPLIED;
        }
        return InputResult.NO_CHANGE;
    }

    boolean applyScriptBlock(LadderGrid targetGrid, ScrollPane scrollPane, String address,
            String script, String comment) {
        if ((ladders_ == null) || (ladderCommand_ == null) || (targetGrid == null)
                || (address == null) || address.isBlank() || LadderNumber.isNumber(address)
                || (script == null) || script.isBlank()) {
            return false;
        }
        String trimmedAddr = address.trim();
        if (!ladder_.checkGridOut(targetGrid)) {
            return false;
        }
        int idx = trimmedAddr.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                ? ladder_.getIdx()
                : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;

        ladderCommand_.blockChangeStart();
        LadderGrid grid = targetGrid;
        LadderGridPane gridPane = findGridPane(grid);
        for (int c = targetGrid.getColumnIndex(); c < (ladder_.getColumn() - 1); c++) {
            if (grid.getBlock() != LadderBlock.CONNECT_LINE) {
                ladderCommand_.blockChangeOriginal(ladder_, grid);
                ladderCommand_.blockClear(ladder_, grid, gridPane);
                ladderCommand_.blockChangeBlock(ladder_, grid, gridPane, LadderBlock.CONNECT_LINE);
                ladderCommand_.blockChangeRevised(ladder_, grid);
            }
            grid = grid.getRightLadderGrid();
            gridPane = findGridPane(grid);
        }

        ladderCommand_.blockChangeOriginal(ladder_, grid);
        if (grid.getBlock() != LadderBlock.SCRIPT) {
            ladderCommand_.blockClear(ladder_, grid, gridPane);
            ladderCommand_.blockChangeBlock(ladder_, grid, gridPane, LadderBlock.SCRIPT);
        }
        ladderCommand_.blockChangeAddress(ladder_, grid, gridPane, trimmedAddr);
        String resolvedComment = (comment != null)
                ? comment
                : (ladders_.isComment(idx, trimmedAddr)
                        ? ladders_.getComment(idx, trimmedAddr)
                        : LadderGrid.LADDER_GRID_INITIAL_COMMENT);
        ladderCommand_.blockChangeComment(ladder_, grid, gridPane, resolvedComment);
        for (int op = 0; op < LadderGrid.LADDER_BLOCK_FUNCTIONS; op++) {
            grid.getBlockFunctions()[op].clear();
        }
        ladderCommand_.blockChangeScript(ladder_, grid, gridPane, script);
        ladderCommand_.blockChangeRevised(ladder_, grid);

        boolean blockChanged = ladderCommand_.blockChangeEnd(ladder_.getColumn(), ladder_.getRow());
        boolean commentChanged = (comment != null) && ladders_.changeComment(idx, trimmedAddr, comment);
        if (blockChanged || commentChanged) {
            if (gridPane != null) {
                gridPane.setErrorHighlight(false);
            }
            ladderCommand_.blockChangeSelect(scrollPane, this, grid, false);
            isChanged_ = true;
            return true;
        }
        return false;
    }

    private void createGrids() {
        LadderGrid[] gridUps = new LadderGrid[ladder_.getColumn()];
        LadderGrid grid, gridLeft;
        int columnIndex, columnSize, rowIndex, rowSize;

        columnSize = ladder_.getColumn();
        rowSize = ladder_.getRow();
        for (rowIndex = 0; rowIndex < rowSize; rowIndex++) {
            gridLeft = null;
            for (columnIndex = 0; columnIndex < columnSize; columnIndex++) {
                grid = addGrid(columnIndex, rowIndex).getLadderGrid();
                grid.setLeftLadderGrid(gridLeft);
                grid.setUpLadderGrid(gridUps[columnIndex]);
                if (gridLeft != null) {
                    gridLeft.setRightLadderGrid(grid);
                }
                if (gridUps[columnIndex] != null) {
                    gridUps[columnIndex].setDownLadderGrid(grid);
                }
                gridUps[columnIndex] = grid;
                gridLeft = grid;
            }
        }
    }

    /**
     *
     * @param columnIndex
     * @param rowIndex
     * @return
     */
    public LadderGridPane addGrid(int columnIndex, int rowIndex) {
        return addGrid(columnIndex, rowIndex, 1, 1);
    }

    /**
     *
     * @param columnIndex
     * @param rowIndex
     * @param colspan
     * @param rowspan
     * @return
     */
    public LadderGridPane addGrid(int columnIndex, int rowIndex, int colspan, int rowspan) {
        LadderGridPane gridPane = new LadderGridPane(columnIndex, rowIndex, colspan, rowspan);
        LadderGrid grid = gridPane.getLadderGrid();

        gridPane.setCache(true);
        if ((columnIndex == 0) || (rowIndex == 0)) {
            grid.setBlock(LadderBlock.CONTENTS);
            gridPane.changeBlock();
        }
        applyGridPaneSize(gridPane, columnIndex, rowIndex);

        if (ladders_ != null) {
            gridPane.setOnMouseClicked((MouseEvent event) -> {
                event.consume();
                suppressNextSlashTyped_ = false;
                if (event.getButton() == MouseButton.PRIMARY) {
                    switch (event.getClickCount()) {
                        case 1:
                            if (event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                                if ((grid.getColumnIndex() == 0)) {
                                    ladderCommand_.blockChangeSelectRow(null, this, grid.getRowIndex(), grid, true);
                                } else {
                                    ladderCommand_.blockChangeSelect(null, this, grid, true);
                                }
                            } else if (!event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                                ladderCommand_.blockChangeSelect(null, this, grid, false);
                            }
                            break;
                        case 2:
                            if ((grid.getColumnIndex() > 0) && (grid.getRowIndex() > 0)) {
                                if (event.isShortcutDown() || ladders_.isCycling()) {
                                    if ((grid.getBlock() != null) && grid.getBlock().usesIoAddress()
                                            && !LadderNumber.isNumber(grid.getAddress())) {
                                        int idx = LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
                                        String gridAddress = grid.getAddress();

                                        if ((gridAddress != null) && !gridAddress.isEmpty()) {
                                            if (gridAddress.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
                                                idx = ladder_.getIdx();
                                            }
                                            LadderIo io = ladders_.getIoStore().io(idx, gridAddress);
                                            if (io != null) {
                                                double nextValue = Ladders.nextToggleValue(grid.getBlock(), io);
                                                ladders_.setValue(idx, gridAddress, nextValue);
                                                if (!ladders_.isCycling() && (ladders_.getDesignController() != null)) {
                                                    ladders_.getDesignController().refreshLadder();
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    ScrollPane sp = findOwningScrollPane();
                                    ladderCommand_.blockChangeSelect(sp, this, grid, false);
                                    if (grid.getBlock() == LadderBlock.SCRIPT) {
                                        ladders_.openScriptEditor(this, sp, grid);
                                    } else {
                                        ladders_.openCommandInput(this, sp, formatGridCommand(grid), true, null);
                                    }
                                }
                            }
                            break;
                    }
                }
            });
            gridPane.setOnContextMenuRequested((ContextMenuEvent event) -> {
                if (!previousGrids_.contains(grid)) {
                    ladderCommand_.blockChangeSelect(findOwningScrollPane(), this, grid, false);
                }
                ladders_.showGridContextMenu(this, gridPane, findOwningScrollPane(), event);
                event.consume();
            });
            gridPane.setOnDragDetected((MouseEvent event) -> {
                event.consume();
                startFullDrag();
            });
            gridPane.setOnMouseDragEntered((MouseDragEvent event) -> {
                event.consume();
                suppressNextSlashTyped_ = false;
                if (event.getButton() == MouseButton.PRIMARY) {
                    if (event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        if ((grid.getColumnIndex() == 0)) {
                            ladderCommand_.blockChangeSelectRow(null, this, grid.getRowIndex(), grid, true);
                        } else {
                            ladderCommand_.blockChangeSelect(null, this, grid, true);
                        }
                    } else if (!event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown()) {
                        ladderCommand_.blockChangeSelect(null, this, grid, false);
                    }
                }
            });
        }
        add(gridPane, columnIndex, rowIndex, colspan, rowspan);
        ladder_.addLadderGrid(grid);
        return gridPane;
    }

    private void addTableIo(String address, LadderGrid previousGrid) {
        if ((address != null) && !address.isEmpty()) {
            TableView<LadderTableIo> tableIo;
            LadderGrid grid;
            int idx, siz, index, size, i;

            tableIo = ladders_.getTableIo();
            if (address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
                for (index = 0, size = getChildren().size(); index < size; index++) {
                    grid = ((LadderGridPane) getChildren().get(index)).getLadderGrid();
                    if (grid.getBlock() == LadderBlock.BLOCK_COMMENT) {
                        continue;
                    }
                    if (address.equals(grid.getAddress())) {
                        tableIo.getItems().add(new LadderTableIo(ladder_.getName(), address,
                                formatBlockLabel(grid.getBlock()),
                                grid.getColumnIndex(), grid.getRowIndex()));
                        if ((previousGrid.getColumnIndex() == grid.getColumnIndex())
                                && (previousGrid.getRowIndex() == grid.getRowIndex())) {
                            int sel = tableIo.getItems().size() - 1;
                            Platform.runLater(() -> {
                                tableIo.scrollTo(sel);
                                tableIo.getSelectionModel().select(sel);
                            });
                        }
                    } else {
                        for (i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                            if (address.equals(grid.getBlockFunctions()[i].getAddress())) {
                                tableIo.getItems().add(new LadderTableIo(ladder_.getName(), address,
                                        formatBlockLabel(grid.getBlock()), grid.getColumnIndex(), grid.getRowIndex()));
                                if ((previousGrid.getColumnIndex() == grid.getColumnIndex())
                                        && (previousGrid.getRowIndex() == grid.getRowIndex())) {
                                    int sel = tableIo.getItems().size() - 1;
                                    Platform.runLater(() -> {
                                        tableIo.scrollTo(sel);
                                        tableIo.getSelectionModel().select(sel);
                                    });
                                }
                                break;
                            }
                        }
                    }
                }
            } else {
                LadderPane pane;

                for (idx = 0, siz = ladders_.getTabLadder().getTabs().size(); idx < siz; idx++) {
                    pane = (LadderPane) ((ScrollPane) ladders_.getTabLadder().getTabs().get(idx).getContent())
                            .getContent();
                    for (index = 0, size = pane.getChildren().size(); index < size; index++) {
                        grid = ((LadderGridPane) pane.getChildren().get(index)).getLadderGrid();
                        if (grid.getBlock() == LadderBlock.BLOCK_COMMENT) {
                            continue;
                        }
                        if (address.equals(grid.getAddress())) {
                            tableIo.getItems().add(new LadderTableIo(pane.getLadder().getName(), address,
                                    formatBlockLabel(grid.getBlock()), grid.getColumnIndex(), grid.getRowIndex()));
                            if ((ladder_.getIdx() == pane.getLadder().getIdx())
                                    && (previousGrid.getColumnIndex() == grid.getColumnIndex())
                                    && (previousGrid.getRowIndex() == grid.getRowIndex())) {
                                int sel = tableIo.getItems().size() - 1;
                                Platform.runLater(() -> {
                                    tableIo.scrollTo(sel);
                                    tableIo.getSelectionModel().select(sel);
                                });
                            }
                        } else {
                            for (i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                                if (address.equals(grid.getBlockFunctions()[i].getAddress())) {
                                    tableIo.getItems().add(new LadderTableIo(pane.getLadder().getName(), address,
                                            formatBlockLabel(grid.getBlock()), grid.getColumnIndex(),
                                            grid.getRowIndex()));
                                    if ((ladder_.getIdx() == pane.getLadder().getIdx())
                                            && (previousGrid.getColumnIndex() == grid.getColumnIndex())
                                            && (previousGrid.getRowIndex() == grid.getRowIndex())) {
                                        int sel = tableIo.getItems().size() - 1;
                                        Platform.runLater(() -> {
                                            tableIo.scrollTo(sel);
                                            tableIo.getSelectionModel().select(sel);
                                        });
                                    }
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     *
     * @param grid
     * @return
     */
    public LadderGridPane findGridPane(LadderGrid grid) {
        if (grid != null) {
            return findGridPane(grid.getColumnIndex(), grid.getRowIndex());
        }
        return null;
    }

    /**
     *
     * @param column
     * @param row
     * @return
     */
    public LadderGridPane findGridPane(int column, int row) {
        LadderGrid findGrid;
        LadderGridPane findGridPane;
        int index, size;

        size = getChildren().size();
        if ((column >= 0) && (column < ladder_.getColumn()) && (row >= 0)) {
            index = column + (row * ladder_.getColumn());
            if ((index >= 0) && (index < size)) {
                findGridPane = (LadderGridPane) getChildren().get(index);
                findGrid = findGridPane.getLadderGrid();
                if ((findGrid.getColumnIndex() == column) && (findGrid.getRowIndex() == row)) {
                    return findGridPane;
                }
            }
        }
        for (index = 0; index < size; index++) {
            findGridPane = (LadderGridPane) getChildren().get(index);
            findGrid = findGridPane.getLadderGrid();
            if ((findGrid.getColumnIndex() == column) && (findGrid.getRowIndex() == row)) {
                return findGridPane;
            }
        }
        return null;
    }

    /**
     *
     * @param gridPane
     * @param columnIndex
     */
    public void setGridColumnIndex(LadderGridPane gridPane, int columnIndex) {
        setColumnIndex(gridPane, columnIndex);
    }

    /**
     *
     * @param gridPane
     * @param rowIndex
     */
    public void setGridRowIndex(LadderGridPane gridPane, int rowIndex) {
        setRowIndex(gridPane, rowIndex);
    }
}
