/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import javafx.beans.value.ObservableValue;
import javafx.scene.Group;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

/**
 *
 * @author mizoguch-ken
 */
public class LadderGridPane extends AnchorPane {

    private LadderGrid ladderGrid_;

    private static Paint baseBackGroundColor_ = LadderTheme.LIGHT.baseBg();
    private static Paint baseStrokeColor_ = LadderTheme.LIGHT.stroke();
    private static double baseStrokeWidth_ = LadderTheme.LIGHT.strokeWidth();
    private static Paint contentsBackGroundColor_ = LadderTheme.LIGHT.contentsBg();
    private static Paint contentsFontColor_ = LadderTheme.LIGHT.contentsFg();
    private static Paint editBackGroundColor_ = LadderTheme.LIGHT.editBg();
    private static Paint selectBackGroundColor_ = LadderTheme.LIGHT.selectBg();
    private static Paint selectStrokeColor_ = LadderTheme.LIGHT.selectStroke();
    private static double selectStrokeWidth_ = LadderTheme.LIGHT.selectStrokeWidth();
    private static Paint gridBorderColor_ = LadderTheme.LIGHT.gridBorder();
    private static Paint onColor_ = LadderTheme.LIGHT.onColor();
    private static Paint errorBackGroundColor_ = LadderTheme.LIGHT.errorBg();
    private static Paint errorStrokeColor_ = LadderTheme.LIGHT.errorStroke();
    private static Paint differenceChangeBackGroundColor_ = LadderTheme.LIGHT.diffChange();
    private static Paint differenceDeleteBackGroundColor_ = LadderTheme.LIGHT.diffDelete();
    private static Paint differenceInsertBackGroundColor_ = LadderTheme.LIGHT.diffInsert();
    private static Paint blockTextColor_ = LadderTheme.LIGHT.blockText();
    private static Paint blockCommentTextColor_ = LadderTheme.LIGHT.blockCommentText();

    private final Group grpSelect_, grpLine_, grpBlock_;
    private final Rectangle rectSelect_;
    private final Line lineVertical_, lineVerticalOr_;
    private boolean isEditing_;
    private boolean isErrorHighlight_;
    private DifferenceType differenceType_;
    private int displayRadix_ = LadderNumber.RADIX_DECIMAL;
    private final LadderGridCellUpdater.TooltipBinding tooltipBinding_ = new LadderGridCellUpdater.TooltipBinding();

    /**
     *
     * @return
     */
    public static Paint getBaseBackGroundColor() {
        return baseBackGroundColor_;
    }

    /**
     *
     * @param color
     */
    public static void setBaseBackGroundColor(Paint color) {
        baseBackGroundColor_ = color;
    }

    /**
     *
     * @return
     */
    public static Paint getBaseStrokeColor() {
        return baseStrokeColor_;
    }

    /**
     *
     * @param color
     */
    public static void setBaseStrokeColor(Paint color) {
        baseStrokeColor_ = color;
    }

    /**
     *
     * @return
     */
    public static double getBaseStrokeWidth() {
        return baseStrokeWidth_;
    }

    /**
     *
     * @param strokeWidth
     */
    public static void setBaseStrokeWidth(double strokeWidth) {
        baseStrokeWidth_ = strokeWidth;
    }

    /**
     *
     * @return
     */
    public static Paint getContentsBackGroundColor() {
        return contentsBackGroundColor_;
    }

    /**
     *
     * @param contentsBackGroundColor
     */
    public static void setContentsBackGroundColor(Paint contentsBackGroundColor) {
        contentsBackGroundColor_ = contentsBackGroundColor;
    }

    /**
     *
     * @return
     */
    public static Paint getContentsFontColor() {
        return contentsFontColor_;
    }

    /**
     *
     * @param contentsFontColor
     */
    public static void setContentsFontColor(Paint contentsFontColor) {
        contentsFontColor_ = contentsFontColor;
    }

    /**
     *
     * @return
     */
    public static Paint getEditBackGroundColor() {
        return editBackGroundColor_;
    }

    /**
     *
     * @param editBackGroundColor
     */
    public static void setEditBackGroundColor(Paint editBackGroundColor) {
        editBackGroundColor_ = editBackGroundColor;
    }

    /**
     *
     * @return
     */
    public static Paint getSelectBackGroundColor() {
        return selectBackGroundColor_;
    }

    /**
     *
     * @param selectBackGroundColor
     */
    public static void setSelectBackGroundColor(Paint selectBackGroundColor) {
        selectBackGroundColor_ = selectBackGroundColor;
    }

    /**
     *
     * @return
     */
    public static Paint getSelectStrokeColor() {
        return selectStrokeColor_;
    }

    /**
     *
     * @param color
     */
    public static void setSelectStrokeColor(Paint color) {
        selectStrokeColor_ = color;
    }

    /**
     *
     * @return
     */
    public static double getSelectStrokeWidth() {
        return selectStrokeWidth_;
    }

    /**
     *
     * @param strokeWidth
     */
    public static void setSelectStrokeWidth(double strokeWidth) {
        selectStrokeWidth_ = strokeWidth;
    }

    /**
     *
     * @return
     */
    public static Paint getGridBorderColor() {
        return gridBorderColor_;
    }

    /**
     *
     * @param color
     */
    public static void setGridBorderColor(Paint color) {
        gridBorderColor_ = color;
    }

    /**
     *
     * @return
     */
    public static Paint getOnColor() {
        return onColor_;
    }

    /**
     *
     * @param color
     */
    public static void setOnColor(Paint color) {
        onColor_ = color;
    }

    /**
     *
     * @return
     */
    public static Paint getDifferenceChangeBackGroundColor() {
        return differenceChangeBackGroundColor_;
    }

    /**
     *
     * @param differenceChangeBackGroundColor
     */
    public static void setDifferenceChangeBackGroundColor(Paint differenceChangeBackGroundColor) {
        differenceChangeBackGroundColor_ = differenceChangeBackGroundColor;
    }

    /**
     *
     * @return
     */
    public static Paint getDifferenceDeleteBackGroundColor() {
        return differenceDeleteBackGroundColor_;
    }

    /**
     *
     * @param differenceDeleteBackGroundColor
     */
    public static void setDifferenceDeleteBackGroundColor(Paint differenceDeleteBackGroundColor) {
        differenceDeleteBackGroundColor_ = differenceDeleteBackGroundColor;
    }

    /**
     *
     * @return
     */
    public static Paint getDifferenceInsertBackGroundColor() {
        return differenceInsertBackGroundColor_;
    }

    /**
     *
     * @param differenceInsertBackGroundColor
     */
    public static void setDifferenceInsertBackGroundColor(Paint differenceInsertBackGroundColor) {
        differenceInsertBackGroundColor_ = differenceInsertBackGroundColor;
    }

    public static Paint getErrorBackGroundColor() {
        return errorBackGroundColor_;
    }

    public static void setErrorBackGroundColor(Paint errorBackGroundColor) {
        errorBackGroundColor_ = errorBackGroundColor;
    }

    public static Paint getErrorStrokeColor() {
        return errorStrokeColor_;
    }

    public static void setErrorStrokeColor(Paint errorStrokeColor) {
        errorStrokeColor_ = errorStrokeColor;
    }

    public static Paint getBlockTextColor() {
        return blockTextColor_;
    }

    public static void setBlockTextColor(Paint blockTextColor) {
        blockTextColor_ = blockTextColor;
    }

    public static Paint getBlockCommentTextColor() {
        return blockCommentTextColor_;
    }

    public static void setBlockCommentTextColor(Paint blockCommentTextColor) {
        blockCommentTextColor_ = blockCommentTextColor;
    }

    /**
     *
     * @param columnIndex
     * @param rowIndex
     */
    public LadderGridPane(int columnIndex, int rowIndex) {
        this(columnIndex, rowIndex, 1, 1, null, null, null, null);
    }

    /**
     *
     * @param columnIndex
     * @param rowIndex
     * @param colspan
     * @param rowspan
     */
    public LadderGridPane(int columnIndex, int rowIndex, int colspan, int rowspan) {
        this(columnIndex, rowIndex, colspan, rowspan, null, null, null, null);
    }

    /**
     *
     * @param columnIndex
     * @param rowIndex
     * @param colspan
     * @param rowspan
     * @param leftLadderGrid
     * @param upLadderGrid
     * @param rightLadderGrid
     * @param downLadderGrid
     */
    // the constructor calls members which a subclass could override : the class is never subclassed
    @SuppressWarnings("this-escape")
    public LadderGridPane(int columnIndex, int rowIndex, int colspan, int rowspan, LadderGrid leftLadderGrid,
            LadderGrid upLadderGrid, LadderGrid rightLadderGrid, LadderGrid downLadderGrid) {
        ladderGrid_ = new LadderGrid(columnIndex, rowIndex, colspan, rowspan, leftLadderGrid, upLadderGrid,
                rightLadderGrid, downLadderGrid);

        grpSelect_ = new Group();
        grpLine_ = new Group();
        grpBlock_ = new Group();

        setBorder(new Border(
                new BorderStroke(gridBorderColor_, BorderStrokeStyle.DOTTED, CornerRadii.EMPTY, BorderWidths.DEFAULT)));

        rectSelect_ = new Rectangle();
        rectSelect_.setFill(null);
        rectSelect_.setStrokeWidth(selectStrokeWidth_);
        grpSelect_.getChildren().add(rectSelect_);

        lineVertical_ = new Line();
        lineVertical_.setStrokeWidth(baseStrokeWidth_);
        lineVerticalOr_ = new Line();
        lineVerticalOr_.setStrokeWidth(baseStrokeWidth_);
        grpLine_.getChildren().addAll(lineVertical_, lineVerticalOr_);
        isEditing_ = false;

        super.getChildren().addAll(grpSelect_, grpLine_, grpBlock_);

        init();
    }

    private void init() {
        changeBlock();
        changeEditing();
        changeStrokeSelect();
        changeStrokeVertical();
        changeStrokeVerticalOr();

        widthProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (newValue != null) {
                        changeWidth(newValue.doubleValue());
                    }
                });
        heightProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (newValue != null) {
                        changeHeight(newValue.doubleValue());
                    }
                });
    }

    /**
     *
     */
    public void clear() {
        ladderGrid_.clear();
        isErrorHighlight_ = false;
        differenceType_ = null;
        displayRadix_ = LadderNumber.RADIX_DECIMAL;
        changeBlock();
        updateCellAppearance();
    }

    /**
     *
     * @return
     */
    public LadderGridPane copy() {
        return (new LadderGridPane(ladderGrid_.getColumnIndex(), ladderGrid_.getRowIndex(), ladderGrid_.getColSpan(),
                ladderGrid_.getRowSpan(), ladderGrid_.getLeftLadderGrid(), ladderGrid_.getUpLadderGrid(),
                ladderGrid_.getRightLadderGrid(), ladderGrid_.getDownLadderGrid()));
    }

    /**
     *
     * @return
     */
    public LadderGrid getLadderGrid() {
        return ladderGrid_;
    }

    /**
     *
     * @return
     */
    public boolean isEditing() {
        return isEditing_;
    }

    /**
     *
     * @param isEditing
     */
    public void setEditing(boolean isEditing) {
        if (isEditing_ != isEditing) {
            isEditing_ = isEditing;
            changeEditing();
        }
    }

    /**
     *
     */
    public void changeEditing() {
        updateCellAppearance();
    }

    public boolean isErrorHighlight() {
        return isErrorHighlight_;
    }

    public void setErrorHighlight(boolean errorHighlight) {
        if (isErrorHighlight_ != errorHighlight) {
            isErrorHighlight_ = errorHighlight;
            updateCellAppearance();
        }
    }

    public void setDisplayRadix(int displayRadix) {
        if (displayRadix_ != displayRadix) {
            displayRadix_ = displayRadix;
        }
    }

    public void updateCellAppearance() {
        LadderGridCellUpdater.updateAppearance(this, ladderGrid_, differenceType_, isErrorHighlight_, isEditing_);
    }

    public void refreshTheme() {
        lineVertical_.setStrokeWidth(baseStrokeWidth_);
        lineVerticalOr_.setStrokeWidth(baseStrokeWidth_);
        changeStrokeVertical();
        changeStrokeVerticalOr();

        rectSelect_.setStrokeWidth(selectStrokeWidth_);
        changeStrokeSelect();
        changeBackGroundSelect();

        applyBlockThemeStyling();
        changeBlockIO();
        updateCellAppearance();
    }

    private void applyBlockThemeStyling() {
        LadderBlockShapeRenderer.applyThemeStyling(
                grpBlock_, ladderGrid_.getBlock(), baseStrokeColor_, baseStrokeWidth_,
                contentsFontColor_, blockCommentTextColor_, blockTextColor_);
    }

    private void updateBlockTooltip() {
        tooltipBinding_.sync(this, ladderGrid_, displayRadix_);
    }

    /**
     *
     */
    public void changeBlock() {
        LadderBlock block = ladderGrid_.getBlock();
        LadderBlockShapeRenderer.buildShapes(
                grpBlock_, block, baseStrokeColor_, baseStrokeWidth_, contentsFontColor_);
        if (block != null) {
            switch (block) {
                case CONTENTS -> {
                    changeBlockWidth(getWidth());
                    changeBlockHeight(getHeight());
                    changeContents();
                }
                case BLOCK_COMMENT -> {
                    changeBlockWidth(getWidth());
                    changeBlockHeight(getHeight());
                    changeComment();
                }
                case CONNECT_LINE -> {
                    changeBlockWidth(getWidth());
                    changeBlockHeight(getHeight());
                }
                default -> {
                    if (block.isContact() || block.isOutput()) {
                        changeBlockIO();
                        changeBlockWidth(getWidth());
                        changeBlockHeight(getHeight());
                        changeAddress();
                        changeComment();
                        if (block == LadderBlock.SCRIPT) {
                            changeBlockScript();
                        } else if (block.operandCount() > 0) {
                            changeBlockFunction();
                        }
                    }
                }
            }
        }
        applyBlockThemeStyling();
        updateCellAppearance();
        updateBlockTooltip();
    }

    /**
     *
     */
    public void changeBlockIO() {
        if (LadderGridCellUpdater.updateBlockIo(grpBlock_, ladderGrid_, displayRadix_, onColor_)) {
            updateBlockTooltip();
        }
    }

    private void changeBlockWidth(double width) {
        LadderBlockShapeRenderer.layoutWidth(grpBlock_, ladderGrid_.getBlock(), width, baseStrokeWidth_);
    }

    private void changeBlockHeight(double height) {
        LadderBlockShapeRenderer.layoutHeight(grpBlock_, ladderGrid_.getBlock(), height, baseStrokeWidth_);
    }

    private void changeWidth(double width) {
        changeBlockWidth(width);

        rectSelect_.setLayoutX(selectStrokeWidth_);
        rectSelect_.setWidth(width - (selectStrokeWidth_ * 2.0));
    }

    private void changeHeight(double height) {
        double height2 = height / 2.0;

        changeBlockHeight(height);

        rectSelect_.setLayoutY(selectStrokeWidth_);
        rectSelect_.setHeight(height - (selectStrokeWidth_ * 2.0));
        lineVertical_.setEndY(height2);
        lineVerticalOr_.setStartY(height2);
        lineVerticalOr_.setEndY(height);
    }

    /**
     *
     */
    public void changeBackGroundSelect() {
        if (ladderGrid_.isSelectRange()) {
            rectSelect_.setFill(selectBackGroundColor_);
        } else {
            rectSelect_.setFill(null);
        }
    }

    /**
     *
     */
    public void changeStrokeSelect() {
        if (ladderGrid_.isSelect()) {
            rectSelect_.setStroke(selectStrokeColor_);
        } else {
            rectSelect_.setStroke(null);
        }
    }

    /**
     *
     */
    public void changeStrokeVertical() {
        if (ladderGrid_.isVertical()) {
            lineVertical_.setStroke(baseStrokeColor_);
        } else {
            lineVertical_.setStroke(null);
        }
    }

    /**
     *
     */
    public void changeStrokeVerticalOr() {
        if (ladderGrid_.isVerticalOr()) {
            lineVerticalOr_.setStroke(baseStrokeColor_);
        } else {
            lineVerticalOr_.setStroke(null);
        }
    }

    /**
     *
     */
    public void changeContents() {
        if (ladderGrid_.getBlock() == LadderBlock.CONTENTS) {
            updateCellAppearance();
            LadderGridCellUpdater.updateContents(grpBlock_, ladderGrid_);
        }
    }

    /**
     *
     */
    public void changeAddress() {
        if (LadderGridCellUpdater.updateAddress(grpBlock_, ladderGrid_)) {
            updateBlockTooltip();
        }
    }

    /**
     *
     */
    public void changeComment() {
        if (LadderGridCellUpdater.updateComment(grpBlock_, ladderGrid_)) {
            updateBlockTooltip();
        }
    }

    /**
     *
     */
    public void changeBlockFunction() {
        LadderGridCellUpdater.updateBlockFunction(grpBlock_, ladderGrid_);
    }

    /**
     *
     */
    public void changeBlockScript() {
        if (LadderGridCellUpdater.updateBlockScript(grpBlock_, ladderGrid_)) {
            updateBlockTooltip();
        }
    }

    /**
     * the kind of the difference of a block, which the difference view of two ladders shows
     */
    public enum DifferenceType {

        CHANGE,
        DELETE,
        INSERT
    }

    /**
     *
     * @param type
     */
    public void changeDifference(DifferenceType type) {
        differenceType_ = type;
        updateCellAppearance();
    }
}
