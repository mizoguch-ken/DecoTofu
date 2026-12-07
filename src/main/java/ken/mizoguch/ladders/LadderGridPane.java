/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Arc;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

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
    private Tooltip blockTooltip_;
    private String lastTooltipText_;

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
        Paint bg;
        if (ladderGrid_.getBlock() == LadderBlock.CONTENTS) {
            bg = contentsBackGroundColor_;
            setBorder(new Border(
                    new BorderStroke(gridBorderColor_, BorderStrokeStyle.DOTTED, CornerRadii.EMPTY, BorderWidths.DEFAULT)));
        } else if (differenceType_ != null) {
            bg = switch (differenceType_) {
                case CHANGE -> differenceChangeBackGroundColor_;
                case DELETE -> differenceDeleteBackGroundColor_;
                case INSERT -> differenceInsertBackGroundColor_;
            };
            setBorder(new Border(
                    new BorderStroke(gridBorderColor_, BorderStrokeStyle.DOTTED, CornerRadii.EMPTY, BorderWidths.DEFAULT)));
        } else if (isErrorHighlight_) {
            bg = errorBackGroundColor_;
            setBorder(new Border(
                    new BorderStroke(errorStrokeColor_, BorderStrokeStyle.SOLID, CornerRadii.EMPTY, new BorderWidths(1.8))));
        } else if (isEditing_) {
            bg = editBackGroundColor_;
            setBorder(new Border(
                    new BorderStroke(gridBorderColor_, BorderStrokeStyle.DOTTED, CornerRadii.EMPTY, BorderWidths.DEFAULT)));
        } else {
            bg = baseBackGroundColor_;
            setBorder(new Border(
                    new BorderStroke(gridBorderColor_, BorderStrokeStyle.DOTTED, CornerRadii.EMPTY, BorderWidths.DEFAULT)));
        }
        setBackground(new Background(new BackgroundFill(bg, CornerRadii.EMPTY, Insets.EMPTY)));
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
        LadderBlock block = ladderGrid_.getBlock();
        for (int i = 0, size = grpBlock_.getChildren().size(); i < size; i++) {
            Node child = grpBlock_.getChildren().get(i);
            if (child instanceof Line line) {
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
            } else if (child instanceof Arc arc) {
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
            } else if (child instanceof Labeled labeled) {
                if (block == LadderBlock.CONTENTS) {
                    labeled.setTextFill(contentsFontColor_);
                } else if (block == LadderBlock.BLOCK_COMMENT) {
                    labeled.setTextFill(blockCommentTextColor_);
                } else if (i == 3) {
                    labeled.setTextFill(blockCommentTextColor_);
                } else {
                    labeled.setTextFill(blockTextColor_);
                }
            }
        }
    }

    private void setOnFill(Shape shape, boolean energized) {
        shape.setFill(energized ? onColor_ : null);
        if (!(shape instanceof Arc)) {
            shape.setStroke(energized ? onColor_ : null);
        }
    }

    private String formatDisplayValue() {
        return LadderNumber.formatDisplay(ladderGrid_.getBlockValue(), displayRadix_);
    }

    private void updateBlockTooltip() {
        LadderBlock block = ladderGrid_.getBlock();
        if ((block == null) || (block == LadderBlock.EMPTY) || (block == LadderBlock.CONNECT_LINE)
                || (block == LadderBlock.CONTENTS)) {
            if ((blockTooltip_ != null) && (lastTooltipText_ != null)) {
                Tooltip.uninstall(this, blockTooltip_);
                lastTooltipText_ = null;
            }
            return;
        }
        StringBuilder sb = new StringBuilder();
        if (block == LadderBlock.BLOCK_COMMENT) {
            String comment = ladderGrid_.getComment();
            if ((comment != null) && !comment.isEmpty()) {
                sb.append("; ").append(comment);
            }
        } else {
            String cmd = block.toCommand();
            if ((cmd != null) && !cmd.isEmpty()) {
                sb.append('[').append(cmd).append("] ");
            }
            String addr = ladderGrid_.getAddress();
            if ((addr != null) && !addr.isEmpty()) {
                sb.append(addr).append(" = ").append(formatDisplayValue());
            }
            String comment = ladderGrid_.getComment();
            if ((comment != null) && !comment.isEmpty()) {
                sb.append('\n').append(comment);
            }
            if (block == LadderBlock.SCRIPT) {
                String script = ladderGrid_.getBlockScript();
                if ((script != null) && !script.isEmpty()) {
                    String preview = (script.length() > 300) ? (script.substring(0, 300) + "...") : script;
                    sb.append('\n').append(preview);
                }
            }
        }
        String text = sb.toString().trim();
        if (text.isEmpty()) {
            if ((blockTooltip_ != null) && (lastTooltipText_ != null)) {
                Tooltip.uninstall(this, blockTooltip_);
                lastTooltipText_ = null;
            }
            return;
        }
        if (!text.equals(lastTooltipText_)) {
            if (blockTooltip_ == null) {
                blockTooltip_ = new Tooltip();
                blockTooltip_.setWrapText(true);
                blockTooltip_.setMaxWidth(420.0);
            }
            if (lastTooltipText_ == null) {
                Tooltip.install(this, blockTooltip_);
            }
            blockTooltip_.setText(text);
            lastTooltipText_ = text;
        }
    }

    /**
     *
     */
    public void changeBlock() {
        Rectangle rectangle;
        Line line;
        Arc arc;
        Label label;

        grpBlock_.getChildren().clear();
        switch (ladderGrid_.getBlock()) {
            case CONTENTS:
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                label.setFont(Font.font(LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_HIGHT * 0.618));
                label.setTextFill(contentsFontColor_);
                grpBlock_.getChildren().add(label); // number

                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeContents();
                break;
            case BLOCK_COMMENT:
                label = new Label();
                label.setAlignment(Pos.TOP_LEFT);
                label.setTextAlignment(TextAlignment.LEFT);
                label.setWrapText(true);
                grpBlock_.getChildren().add(label); // comment

                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeComment();
                break;
            case CONNECT_LINE:
                // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -

                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                break;
            case LOAD:
                // address value
                // -| |-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case LOAD_NOT:
                // address value
                // -|/|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|/|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case LOAD_RISING:
                // address value
                // -|↑|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|↑|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case LOAD_RISING_NOT:
                // address value
                // -|/↑|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|/|-
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|/↑|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case LOAD_FALLING:
                // address value
                // -|↓|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|↓|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case LOAD_FALLING_NOT:
                // address value
                // -|/↓|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|/|-
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|/↓|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case OUT:
                // address value
                // -( )
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(90.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -(
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(270.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -( )

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case OUT_NOT:
                // address value
                // -( )
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(90.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -(
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(270.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -( )
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -(/)

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case OUT_RISING:
                // address value
                // -(↑)
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(90.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -(
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(270.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -( )
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -(↑)

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case OUT_RISING_NOT:
                // address value
                // -(/↑)
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(90.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -(
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(270.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -( )
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -(/)
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -(/↑)

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case OUT_FALLING:
                // address value
                // -(↓)
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(90.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -(
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(270.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -( )
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -(↓)

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case OUT_FALLING_NOT:
                // address value
                // -(/↓)
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(90.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -(
                arc = new Arc();
                arc.setStroke(baseStrokeColor_);
                arc.setStrokeWidth(baseStrokeWidth_);
                arc.setStartAngle(270.0);
                arc.setLength(180.0);
                grpBlock_.getChildren().add(arc); // -( )
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -(/)
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line);
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -(/↓)

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case COMPARISON_EQUAL:
                // address value
                // -|= address|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                label = new Label(LadderBlock.COMPARISON_EQUAL.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|=|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case COMPARISON_NOT_EQUAL:
                // address value
                // -|<> address|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                label = new Label(LadderBlock.COMPARISON_NOT_EQUAL.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|<>|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case COMPARISON_LESS:
                // address value
                // -|< address|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                label = new Label(LadderBlock.COMPARISON_LESS.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|<|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case COMPARISON_LESS_EQUAL:
                // address value
                // -|<= address|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                label = new Label(LadderBlock.COMPARISON_LESS_EQUAL.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|<=|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case COMPARISON_GREATER:
                // address value
                // -|> address|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                label = new Label(LadderBlock.COMPARISON_GREATER.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|>|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case COMPARISON_GREATER_EQUAL:
                // address value
                // -|>= address|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                label = new Label(LadderBlock.COMPARISON_GREATER_EQUAL.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|>=|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case COMPARISON_AND_BITS:
                // address value
                // -|& address|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                label = new Label(LadderBlock.COMPARISON_AND_BITS.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|&|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case COMPARISON_OR_BITS:
                // address value
                // -|| address|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                label = new Label(LadderBlock.COMPARISON_OR_BITS.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|||-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case COMPARISON_XOR_BITS:
                // address value
                // -|^ address|-
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |-
                label = new Label(LadderBlock.COMPARISON_XOR_BITS.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|^|-

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case SET:
                // address value
                // -|SET|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.SET.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|SET|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case RESET:
                // address value
                // -|RES|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.RESET.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|RES|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case AND_BITS:
                // address value
                // -|AND address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.AND_BITS.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|AND|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case OR_BITS:
                // address value
                // -|OR address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.OR_BITS.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|OR|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case XOR_BITS:
                // address value
                // -|XOR address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.XOR_BITS.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|XOR|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case NOT_BITS:
            case ABSOLUTE:
                // address value
                // -|NOT address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(ladderGrid_.getBlock().toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|NOT|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case ADDITION:
                // address value
                // -|ADD address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.ADDITION.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|ADD|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case SUBTRACTION:
                // address value
                // -|SUB address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.SUBTRACTION.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|SUB|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case MULTIPLICATION:
                // address value
                // -|MUL address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.MULTIPLICATION.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|MUL|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case DIVISION:
            case MODULO:
            case MINIMUM:
            case MAXIMUM:
                // address value
                // -|DIV address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(ladderGrid_.getBlock().toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label);

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case AVERAGE:
                // address value
                // -|AVE address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.AVERAGE.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|AVE|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case SHIFT_LEFT_BITS:
                // address value
                // -|SFL address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.SHIFT_LEFT_BITS.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|SFL|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case SHIFT_RIGHT_BITS:
                // address value
                // -|SFR address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.SHIFT_RIGHT_BITS.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|SFR|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case SIGMOID:
                // address value
                // -|SIG address address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.SIGMOID.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|SIG|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case RANDOM:
            case ALTERNATE:
            case INCREMENT:
            case DECREMENT:
                // address value
                // -|RND|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(ladderGrid_.getBlock().toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label);

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                break;
            case TIMER:
            case TIMER_OFF:
            case TIMER_RETENTIVE:
                // address value
                // -|TIM time|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // time
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(ladderGrid_.getBlock().toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label);

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case TIMER_NOT:
                // address value
                // -|/TIM time|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // time
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|/|
                label = new Label(LadderBlock.TIMER.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|/TIM|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case COUNTER:
                // address value
                // -|CNT count|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // count
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.COUNTER.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|CNT|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case COUNTER_NOT:
                // address value
                // -|/CNT count|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // count
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|/|
                label = new Label(LadderBlock.COUNTER.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|/CNT|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case MOVE:
                // address value
                // -|MOV address|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.MOVE.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|MOV|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockFunction();
                break;
            case SCRIPT:
                // address value
                // -|SCR function|
                // comment
                rectangle = new Rectangle();
                grpBlock_.getChildren().add(rectangle); // I/O
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.LEFT);
                grpBlock_.getChildren().add(label); // address
                label = new Label();
                label.setAlignment(Pos.CENTER_RIGHT);
                label.setTextAlignment(TextAlignment.RIGHT);
                grpBlock_.getChildren().add(label); // value
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // comment
                label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // function
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -|
                line = new Line();
                line.setStroke(baseStrokeColor_);
                line.setStrokeWidth(baseStrokeWidth_);
                grpBlock_.getChildren().add(line); // -| |
                label = new Label(LadderBlock.SCRIPT.toCommand());
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                grpBlock_.getChildren().add(label); // -|SCR|

                changeBlockIO();
                changeBlockWidth(getWidth());
                changeBlockHeight(getHeight());
                changeAddress();
                changeComment();
                changeBlockScript();
                break;
            default:
                break;
        }
        applyBlockThemeStyling();
        updateCellAppearance();
        updateBlockTooltip();
    }

    /**
     *
     */
    public void changeBlockIO() {
        LadderBlock block = ladderGrid_.getBlock();
        boolean energized;
        switch (block) {
            case LOAD, LOAD_RISING, LOAD_FALLING -> {
                energized = ladderGrid_.isBlockLd();
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case LOAD_NOT, LOAD_RISING_NOT, LOAD_FALLING_NOT -> {
                energized = !ladderGrid_.isBlockLd();
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case OUT, OUT_NOT, OUT_RISING, OUT_RISING_NOT, OUT_FALLING, OUT_FALLING_NOT -> {
                energized = ladderGrid_.isBlockLd();
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                setOnFill((Shape) grpBlock_.getChildren().get(5), energized);
                setOnFill((Shape) grpBlock_.getChildren().get(6), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case COMPARISON_EQUAL -> {
                energized = ladderGrid_.getBlockValue() == ladderGrid_.getBlockFunctions()[0].getValue();
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case COMPARISON_NOT_EQUAL -> {
                energized = ladderGrid_.getBlockValue() != ladderGrid_.getBlockFunctions()[0].getValue();
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case COMPARISON_LESS -> {
                energized = ladderGrid_.getBlockValue() < ladderGrid_.getBlockFunctions()[0].getValue();
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case COMPARISON_LESS_EQUAL -> {
                energized = ladderGrid_.getBlockValue() <= ladderGrid_.getBlockFunctions()[0].getValue();
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case COMPARISON_GREATER -> {
                energized = ladderGrid_.getBlockValue() > ladderGrid_.getBlockFunctions()[0].getValue();
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case COMPARISON_GREATER_EQUAL -> {
                energized = ladderGrid_.getBlockValue() >= ladderGrid_.getBlockFunctions()[0].getValue();
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case COMPARISON_AND_BITS -> {
                energized = (((long) ladderGrid_.getBlockValue())
                        & ((long) ladderGrid_.getBlockFunctions()[0].getValue())) != 0;
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case COMPARISON_OR_BITS -> {
                energized = (((long) ladderGrid_.getBlockValue())
                        | ((long) ladderGrid_.getBlockFunctions()[0].getValue())) != 0;
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case COMPARISON_XOR_BITS -> {
                energized = (((long) ladderGrid_.getBlockValue())
                        ^ ((long) ladderGrid_.getBlockFunctions()[0].getValue())) != 0;
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            case SET, RESET, ALTERNATE, INCREMENT, DECREMENT,
                    AND_BITS, OR_BITS, XOR_BITS, NOT_BITS, ABSOLUTE,
                    ADDITION, SUBTRACTION, MULTIPLICATION, DIVISION, MODULO,
                    MINIMUM, MAXIMUM, AVERAGE,
                    SHIFT_LEFT_BITS, SHIFT_RIGHT_BITS, SIGMOID, RANDOM,
                    TIMER, TIMER_NOT, TIMER_OFF, TIMER_RETENTIVE,
                    COUNTER, COUNTER_NOT, MOVE, SCRIPT -> {
                energized = ladderGrid_.isBlockLd();
                setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                updateBlockTooltip();
            }
            default -> {
            }
        }
    }

    private void changeBlockWidth(double width) {
        double width2 = width / 2.0;
        double width3 = width / 3.0;
        double width6 = width / 6.0;
        double width12 = width / 12.0;

        switch (ladderGrid_.getBlock()) {
            case CONTENTS:
                ((Region) grpBlock_.getChildren().get(0)).setPrefWidth(width);
                break;
            case BLOCK_COMMENT:
                grpBlock_.getChildren().get(0).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(0)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                break;
            case CONNECT_LINE:
                ((Line) grpBlock_.getChildren().get(0)).setEndX(width);
                break;
            case LOAD:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width);
                break;
            case LOAD_NOT:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width6);
                break;
            case LOAD_RISING:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setEndX(width2 - width12);
                ((Line) grpBlock_.getChildren().get(10)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(10)).setEndX(width2 + width12);
                break;
            case LOAD_RISING_NOT:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(9)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setEndX(width2);
                ((Line) grpBlock_.getChildren().get(10)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(10)).setEndX(width2 - width12);
                ((Line) grpBlock_.getChildren().get(11)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(11)).setEndX(width2 + width12);
                break;
            case LOAD_FALLING:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setEndX(width2 - width12);
                ((Line) grpBlock_.getChildren().get(10)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(10)).setEndX(width2 + width12);
                break;
            case LOAD_FALLING_NOT:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(9)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setEndX(width2);
                ((Line) grpBlock_.getChildren().get(10)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(10)).setEndX(width2 - width12);
                ((Line) grpBlock_.getChildren().get(11)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(11)).setEndX(width2 + width12);
                break;
            case OUT:
                grpBlock_.getChildren().get(0).setLayoutX(width3);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterX(width3);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterX(width - width3);
                break;
            case OUT_NOT:
                grpBlock_.getChildren().get(0).setLayoutX(width3);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterX(width3);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterX(width - width3);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width3);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width3);
                break;
            case OUT_RISING:
                grpBlock_.getChildren().get(0).setLayoutX(width3);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterX(width3);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterX(width - width3);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width2);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width2 - width12);
                ((Line) grpBlock_.getChildren().get(9)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setEndX(width2 + width12);
                break;
            case OUT_RISING_NOT:
                grpBlock_.getChildren().get(0).setLayoutX(width3);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterX(width3);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterX(width - width3);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width3);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width3);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setEndX(width2 - width12);
                ((Line) grpBlock_.getChildren().get(10)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(10)).setEndX(width2 + width12);
                break;
            case OUT_FALLING:
                grpBlock_.getChildren().get(0).setLayoutX(width3);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterX(width3);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterX(width - width3);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width2);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width2 - width12);
                ((Line) grpBlock_.getChildren().get(9)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setEndX(width2 + width12);
                break;
            case OUT_FALLING_NOT:
                grpBlock_.getChildren().get(0).setLayoutX(width3);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterX(width3);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusX(width6);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterX(width - width3);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width3);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width3);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(9)).setEndX(width2 - width12);
                ((Line) grpBlock_.getChildren().get(10)).setStartX(width2);
                ((Line) grpBlock_.getChildren().get(10)).setEndX(width2 + width12);
                break;
            case COMPARISON_EQUAL:
            case COMPARISON_NOT_EQUAL:
            case COMPARISON_LESS:
            case COMPARISON_LESS_EQUAL:
            case COMPARISON_GREATER:
            case COMPARISON_GREATER_EQUAL:
            case COMPARISON_AND_BITS:
            case COMPARISON_OR_BITS:
            case COMPARISON_XOR_BITS:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                grpBlock_.getChildren().get(4).setLayoutX(width6 + baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(4)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(5)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width - width6);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width - width6);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width);
                grpBlock_.getChildren().get(9).setLayoutX(width6 + baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(9)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
                break;
            case SET:
            case RESET:
            case ALTERNATE:
            case INCREMENT:
            case DECREMENT:
            case RANDOM:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(4)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(5)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setStartX(width - width3 + width6);
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width - width3 + width6);
                grpBlock_.getChildren().get(7).setLayoutX(width6 + baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(7)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
                break;
            case AND_BITS:
            case OR_BITS:
            case XOR_BITS:
            case ADDITION:
            case SUBTRACTION:
            case MULTIPLICATION:
            case DIVISION:
            case MODULO:
            case MINIMUM:
            case MAXIMUM:
            case AVERAGE:
            case SHIFT_LEFT_BITS:
            case SHIFT_RIGHT_BITS:
            case SIGMOID:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                grpBlock_.getChildren().get(4).setLayoutX(width6 + baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(4)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
                grpBlock_.getChildren().get(5).setLayoutX(width6 + baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(5)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width - width3 + width6);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width - width3 + width6);
                grpBlock_.getChildren().get(9).setLayoutX(width6 + baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(9)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
                break;
            case NOT_BITS:
            case ABSOLUTE:
            case TIMER:
            case TIMER_OFF:
            case TIMER_RETENTIVE:
            case COUNTER:
            case MOVE:
            case SCRIPT:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                grpBlock_.getChildren().get(4).setLayoutX(width6 + baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(4)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(5)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width3 + width6);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width - width3 + width6);
                grpBlock_.getChildren().get(8).setLayoutX(width6 + baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(8)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
                break;
            case TIMER_NOT:
            case COUNTER_NOT:
                grpBlock_.getChildren().get(0).setLayoutX(width6);
                ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
                grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
                grpBlock_.getChildren().get(2).setLayoutX(width - width3);
                ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
                grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
                grpBlock_.getChildren().get(4).setLayoutX(width6 + baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(4)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
                ((Line) grpBlock_.getChildren().get(5)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setStartX(width6);
                ((Line) grpBlock_.getChildren().get(6)).setEndX(width6);
                ((Line) grpBlock_.getChildren().get(7)).setStartX(width - width3 + width6);
                ((Line) grpBlock_.getChildren().get(7)).setEndX(width - width3 + width6);
                ((Line) grpBlock_.getChildren().get(8)).setStartX(width - width3 + width6);
                ((Line) grpBlock_.getChildren().get(8)).setEndX(width6);
                grpBlock_.getChildren().get(9).setLayoutX(width6 + baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(9)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
                break;
            default:
                break;
        }
    }

    private void changeBlockHeight(double height) {
        double height2 = height / 2.0;
        double height4 = height / 4.0;
        double height5 = height / 5.0;
        double height6 = height / 6.0;
        double height12 = height / 12.0;

        switch (ladderGrid_.getBlock()) {
            case CONTENTS:
                ((Region) grpBlock_.getChildren().get(0)).setPrefHeight(height);
                break;
            case BLOCK_COMMENT:
                ((Labeled) grpBlock_.getChildren().get(0)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(0).setLayoutY(baseStrokeWidth_);
                ((Region) grpBlock_.getChildren().get(0)).setPrefHeight(height - (baseStrokeWidth_ * 2.0));
                break;
            case CONNECT_LINE:
                ((Line) grpBlock_.getChildren().get(0)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(0)).setEndY(height2);
                break;
            case LOAD:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(5)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(5)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height2);
                break;
            case LOAD_NOT:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(5)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(5)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height - height4);
                break;
            case LOAD_RISING:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(5)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(5)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(9)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(9)).setEndY(height4 + height12);
                ((Line) grpBlock_.getChildren().get(10)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(10)).setEndY(height4 + height12);
                break;
            case LOAD_RISING_NOT:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(5)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(5)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(9)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(9)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(10)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(10)).setEndY(height4 + height12);
                ((Line) grpBlock_.getChildren().get(11)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(11)).setEndY(height4 + height12);
                break;
            case LOAD_FALLING:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(5)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(5)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(9)).setStartY(height - height4);
                ((Line) grpBlock_.getChildren().get(9)).setEndY(height - height4 - height12);
                ((Line) grpBlock_.getChildren().get(10)).setStartY(height - height4);
                ((Line) grpBlock_.getChildren().get(10)).setEndY(height - height4 - height12);
                break;
            case LOAD_FALLING_NOT:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(5)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(5)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(9)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(9)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(10)).setStartY(height - height4);
                ((Line) grpBlock_.getChildren().get(10)).setEndY(height - height4 - height12);
                ((Line) grpBlock_.getChildren().get(11)).setStartY(height - height4);
                ((Line) grpBlock_.getChildren().get(11)).setEndY(height - height4 - height12);
                break;
            case OUT:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterY(height2);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterY(height2);
                break;
            case OUT_NOT:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterY(height2);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height - height4);
                break;
            case OUT_RISING:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterY(height2);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height4 + height12);
                ((Line) grpBlock_.getChildren().get(9)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(9)).setEndY(height4 + height12);
                break;
            case OUT_RISING_NOT:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterY(height2);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(9)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(9)).setEndY(height4 + height12);
                ((Line) grpBlock_.getChildren().get(10)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(10)).setEndY(height4 + height12);
                break;
            case OUT_FALLING:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterY(height2);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height - height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height - height4 - height12);
                ((Line) grpBlock_.getChildren().get(9)).setStartY(height - height4);
                ((Line) grpBlock_.getChildren().get(9)).setEndY(height - height4 - height12);
                break;
            case OUT_FALLING_NOT:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Arc) grpBlock_.getChildren().get(5)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(5)).setCenterY(height2);
                ((Arc) grpBlock_.getChildren().get(6)).setRadiusY(height4);
                ((Arc) grpBlock_.getChildren().get(6)).setCenterY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(9)).setStartY(height - height4);
                ((Line) grpBlock_.getChildren().get(9)).setEndY(height - height4 - height12);
                ((Line) grpBlock_.getChildren().get(10)).setStartY(height - height4);
                ((Line) grpBlock_.getChildren().get(10)).setEndY(height - height4 - height12);
                break;
            case COMPARISON_EQUAL:
            case COMPARISON_NOT_EQUAL:
            case COMPARISON_LESS:
            case COMPARISON_LESS_EQUAL:
            case COMPARISON_GREATER:
            case COMPARISON_GREATER_EQUAL:
            case COMPARISON_AND_BITS:
            case COMPARISON_OR_BITS:
            case COMPARISON_XOR_BITS:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(4)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(4).setLayoutY(height2 - height12);
                ((Region) grpBlock_.getChildren().get(4)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(5)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(5)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height2);
                ((Labeled) grpBlock_.getChildren().get(9)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(9).setLayoutY(height5);
                ((Region) grpBlock_.getChildren().get(9)).setPrefHeight(height6);
                break;
            case SET:
            case RESET:
            case ALTERNATE:
            case INCREMENT:
            case DECREMENT:
            case RANDOM:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(4)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(4)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(5)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(5)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height - height4);
                ((Labeled) grpBlock_.getChildren().get(7)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(7).setLayoutY(height5);
                ((Region) grpBlock_.getChildren().get(7)).setPrefHeight(height6);
                break;
            case AND_BITS:
            case OR_BITS:
            case XOR_BITS:
            case ADDITION:
            case SUBTRACTION:
            case MULTIPLICATION:
            case DIVISION:
            case MODULO:
            case MINIMUM:
            case MAXIMUM:
            case AVERAGE:
            case SHIFT_LEFT_BITS:
            case SHIFT_RIGHT_BITS:
            case SIGMOID:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(4)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(4).setLayoutY(height2 - height12);
                ((Region) grpBlock_.getChildren().get(4)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(5)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(5).setLayoutY(height2 + height12);
                ((Region) grpBlock_.getChildren().get(5)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height - height4);
                ((Labeled) grpBlock_.getChildren().get(9)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(9).setLayoutY(height5);
                ((Region) grpBlock_.getChildren().get(9)).setPrefHeight(height6);
                break;
            case NOT_BITS:
            case ABSOLUTE:
            case TIMER:
            case TIMER_OFF:
            case TIMER_RETENTIVE:
            case COUNTER:
            case MOVE:
            case SCRIPT:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(4)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(4).setLayoutY(height2 - height12);
                ((Region) grpBlock_.getChildren().get(4)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(5)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(5)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height - height4);
                ((Labeled) grpBlock_.getChildren().get(8)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(8).setLayoutY(height5);
                ((Region) grpBlock_.getChildren().get(8)).setPrefHeight(height6);
                break;
            case TIMER_NOT:
            case COUNTER_NOT:
                grpBlock_.getChildren().get(0).setLayoutY(height4);
                ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
                ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
                ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(3).setLayoutY(height - height4);
                ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);
                ((Labeled) grpBlock_.getChildren().get(4)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(4).setLayoutY(height2 - height12);
                ((Region) grpBlock_.getChildren().get(4)).setPrefHeight(height6);
                ((Line) grpBlock_.getChildren().get(5)).setStartY(height2);
                ((Line) grpBlock_.getChildren().get(5)).setEndY(height2);
                ((Line) grpBlock_.getChildren().get(6)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(6)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(7)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(7)).setEndY(height - height4);
                ((Line) grpBlock_.getChildren().get(8)).setStartY(height4);
                ((Line) grpBlock_.getChildren().get(8)).setEndY(height - height4);
                ((Labeled) grpBlock_.getChildren().get(9)).setFont(Font.font(height6));
                grpBlock_.getChildren().get(9).setLayoutY(height5);
                ((Region) grpBlock_.getChildren().get(9)).setPrefHeight(height6);
                break;
            default:
                break;
        }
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
        switch (ladderGrid_.getBlock()) {
            case CONTENTS:
                updateCellAppearance();
                if ((ladderGrid_.getColumnIndex() == 0) && (ladderGrid_.getRowIndex() == 0)) {
                    ((Labeled) grpBlock_.getChildren().get(0)).setText("0");
                } else if (ladderGrid_.getColumnIndex() == 0) {
                    ((Labeled) grpBlock_.getChildren().get(0)).setText(Integer.toString(ladderGrid_.getRowIndex()));
                } else if (ladderGrid_.getRowIndex() == 0) {
                    ((Labeled) grpBlock_.getChildren().get(0)).setText(Integer.toString(ladderGrid_.getColumnIndex()));
                }
                break;
            default:
                break;
        }
    }

    /**
     *
     */
    public void changeAddress() {
        switch (ladderGrid_.getBlock()) {
            case LOAD:
            case LOAD_NOT:
            case LOAD_RISING:
            case LOAD_RISING_NOT:
            case LOAD_FALLING:
            case LOAD_FALLING_NOT:
            case OUT:
            case OUT_NOT:
            case OUT_RISING:
            case OUT_RISING_NOT:
            case OUT_FALLING:
            case OUT_FALLING_NOT:
            case COMPARISON_EQUAL:
            case COMPARISON_NOT_EQUAL:
            case COMPARISON_LESS:
            case COMPARISON_LESS_EQUAL:
            case COMPARISON_GREATER:
            case COMPARISON_GREATER_EQUAL:
            case COMPARISON_AND_BITS:
            case COMPARISON_OR_BITS:
            case COMPARISON_XOR_BITS:
            case SET:
            case RESET:
            case ALTERNATE:
            case INCREMENT:
            case DECREMENT:
            case AND_BITS:
            case OR_BITS:
            case XOR_BITS:
            case NOT_BITS:
            case ABSOLUTE:
            case ADDITION:
            case SUBTRACTION:
            case MULTIPLICATION:
            case DIVISION:
            case MODULO:
            case MINIMUM:
            case MAXIMUM:
            case AVERAGE:
            case SHIFT_LEFT_BITS:
            case SHIFT_RIGHT_BITS:
            case SIGMOID:
            case RANDOM:
            case TIMER:
            case TIMER_NOT:
            case TIMER_OFF:
            case TIMER_RETENTIVE:
            case COUNTER:
            case COUNTER_NOT:
            case MOVE:
            case SCRIPT:
                ((Labeled) grpBlock_.getChildren().get(1)).setText(ladderGrid_.getAddress());
                updateBlockTooltip();
                break;
            default:
                break;
        }
    }

    /**
     *
     */
    public void changeComment() {
        switch (ladderGrid_.getBlock()) {
            case BLOCK_COMMENT:
                ((Labeled) grpBlock_.getChildren().get(0)).setText(ladderGrid_.getComment());
                updateBlockTooltip();
                break;
            case LOAD:
            case LOAD_NOT:
            case LOAD_RISING:
            case LOAD_RISING_NOT:
            case LOAD_FALLING:
            case LOAD_FALLING_NOT:
            case OUT:
            case OUT_NOT:
            case OUT_RISING:
            case OUT_RISING_NOT:
            case OUT_FALLING:
            case OUT_FALLING_NOT:
            case COMPARISON_EQUAL:
            case COMPARISON_NOT_EQUAL:
            case COMPARISON_LESS:
            case COMPARISON_LESS_EQUAL:
            case COMPARISON_GREATER:
            case COMPARISON_GREATER_EQUAL:
            case COMPARISON_AND_BITS:
            case COMPARISON_OR_BITS:
            case COMPARISON_XOR_BITS:
            case SET:
            case RESET:
            case ALTERNATE:
            case INCREMENT:
            case DECREMENT:
            case AND_BITS:
            case OR_BITS:
            case XOR_BITS:
            case NOT_BITS:
            case ABSOLUTE:
            case ADDITION:
            case SUBTRACTION:
            case MULTIPLICATION:
            case DIVISION:
            case MODULO:
            case MINIMUM:
            case MAXIMUM:
            case AVERAGE:
            case SHIFT_LEFT_BITS:
            case SHIFT_RIGHT_BITS:
            case SIGMOID:
            case RANDOM:
            case TIMER:
            case TIMER_NOT:
            case TIMER_OFF:
            case TIMER_RETENTIVE:
            case COUNTER:
            case COUNTER_NOT:
            case MOVE:
            case SCRIPT:
                ((Labeled) grpBlock_.getChildren().get(3)).setText(ladderGrid_.getComment());
                updateBlockTooltip();
                break;
            default:
                break;
        }
    }

    /**
     *
     */
    public void changeBlockFunction() {
        switch (ladderGrid_.getBlock()) {
            case COMPARISON_EQUAL:
            case COMPARISON_NOT_EQUAL:
            case COMPARISON_LESS:
            case COMPARISON_LESS_EQUAL:
            case COMPARISON_GREATER:
            case COMPARISON_GREATER_EQUAL:
            case COMPARISON_AND_BITS:
            case COMPARISON_OR_BITS:
            case COMPARISON_XOR_BITS:
            case NOT_BITS:
            case ABSOLUTE:
            case MOVE:
                if (ladderGrid_.getBlockFunctions()[0].isNumber()) {
                    ((Labeled) grpBlock_.getChildren().get(4)).setText(LadderNumber.format(
                            ladderGrid_.getBlockFunctions()[0].getValue(),
                            ladderGrid_.getBlockFunctions()[0].getRadix()));
                } else {
                    ((Labeled) grpBlock_.getChildren().get(4)).setText(ladderGrid_.getBlockFunctions()[0].getAddress());
                }
                break;
            case AND_BITS:
            case OR_BITS:
            case XOR_BITS:
            case ADDITION:
            case SUBTRACTION:
            case MULTIPLICATION:
            case DIVISION:
            case MODULO:
            case MINIMUM:
            case MAXIMUM:
            case AVERAGE:
            case SHIFT_LEFT_BITS:
            case SHIFT_RIGHT_BITS:
            case SIGMOID:
                if (ladderGrid_.getBlockFunctions()[0].isNumber()) {
                    ((Labeled) grpBlock_.getChildren().get(4)).setText(LadderNumber.format(
                            ladderGrid_.getBlockFunctions()[0].getValue(),
                            ladderGrid_.getBlockFunctions()[0].getRadix()));
                } else {
                    ((Labeled) grpBlock_.getChildren().get(4)).setText(ladderGrid_.getBlockFunctions()[0].getAddress());
                }

                if (ladderGrid_.getBlockFunctions()[1].isNumber()) {
                    ((Labeled) grpBlock_.getChildren().get(5)).setText(LadderNumber.format(
                            ladderGrid_.getBlockFunctions()[1].getValue(),
                            ladderGrid_.getBlockFunctions()[1].getRadix()));
                } else {
                    ((Labeled) grpBlock_.getChildren().get(5)).setText(ladderGrid_.getBlockFunctions()[1].getAddress());
                }
                break;
            case TIMER:
            case TIMER_RETENTIVE:
            case COUNTER:
                if (ladderGrid_.getBlockFunctions()[0].isNumber()) {
                    double remaining = ladderGrid_.getBlockFunctions()[0].getValue()
                            - ladderGrid_.getCumulativeValue();
                    if (!ladderGrid_.isBlockLd() && (remaining > 0.0)) {
                        ((Labeled) grpBlock_.getChildren().get(4)).setText(LadderNumber.format(
                                remaining,
                                ladderGrid_.getBlockFunctions()[0].getRadix()));
                    } else {
                        ((Labeled) grpBlock_.getChildren().get(4)).setText("0");
                    }
                } else {
                    ((Labeled) grpBlock_.getChildren().get(4)).setText(ladderGrid_.getBlockFunctions()[0].getAddress());
                }
                break;
            case TIMER_NOT:
            case TIMER_OFF:
            case COUNTER_NOT:
                if (ladderGrid_.getBlockFunctions()[0].isNumber()) {
                    double remaining = ladderGrid_.getBlockFunctions()[0].getValue()
                            - ladderGrid_.getCumulativeValue();
                    if (remaining > 0.0) {
                        ((Labeled) grpBlock_.getChildren().get(4)).setText(LadderNumber.format(
                                remaining,
                                ladderGrid_.getBlockFunctions()[0].getRadix()));
                    } else {
                        ((Labeled) grpBlock_.getChildren().get(4)).setText("0");
                    }
                } else {
                    ((Labeled) grpBlock_.getChildren().get(4)).setText(ladderGrid_.getBlockFunctions()[0].getAddress());
                }
                break;
            default:
                break;
        }
    }

    /**
     *
     */
    public void changeBlockScript() {
        switch (ladderGrid_.getBlock()) {
            case SCRIPT:
                ((Labeled) grpBlock_.getChildren().get(4)).setText(ladderGrid_.getBlockScript());
                updateBlockTooltip();
                break;
            default:
                break;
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
