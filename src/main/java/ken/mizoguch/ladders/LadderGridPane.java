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
                sb.append(addr);
                if (block.usesIoAddress()) {
                    sb.append(" = ").append(formatDisplayValue());
                }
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
            default:
                LadderBlock curBlock = ladderGrid_.getBlock();
                if ((curBlock != null) && (curBlock.isContact() || curBlock.isOutput())) {
                    buildBoxBlock(curBlock);
                }
                break;
        }
        applyBlockThemeStyling();
        updateCellAppearance();
        updateBlockTooltip();
    }

    private void buildBoxBlock(LadderBlock block) {
        int opSlots = (block == LadderBlock.SCRIPT) ? 1 : block.operandCount();
        boolean isContact = block.isContact();
        boolean hasSlash = (block == LadderBlock.TIMER_NOT) || (block == LadderBlock.COUNTER_NOT);

        grpBlock_.getChildren().add(new Rectangle()); // I/O [0]
        Label lblAddr = new Label();
        lblAddr.setAlignment(Pos.CENTER);
        lblAddr.setTextAlignment(TextAlignment.LEFT);
        grpBlock_.getChildren().add(lblAddr); // address [1]
        Label lblVal = new Label();
        lblVal.setAlignment(Pos.CENTER_RIGHT);
        lblVal.setTextAlignment(TextAlignment.RIGHT);
        grpBlock_.getChildren().add(lblVal); // value [2]
        Label lblComment = new Label();
        lblComment.setAlignment(Pos.CENTER);
        lblComment.setTextAlignment(TextAlignment.CENTER);
        grpBlock_.getChildren().add(lblComment); // comment [3]

        for (int i = 0; i < opSlots; i++) {
            Label lblOp = new Label();
            lblOp.setAlignment(Pos.CENTER);
            lblOp.setTextAlignment(((block == LadderBlock.SCRIPT) || block.isTimerOrCounter())
                    ? TextAlignment.CENTER
                    : TextAlignment.LEFT);
            grpBlock_.getChildren().add(lblOp); // operand [4 .. 4 + opSlots - 1]
        }

        int lineCount = isContact ? 4 : (hasSlash ? 4 : 3);
        for (int i = 0; i < lineCount; i++) {
            Line boxLine = new Line();
            boxLine.setStroke(baseStrokeColor_);
            boxLine.setStrokeWidth(baseStrokeWidth_);
            grpBlock_.getChildren().add(boxLine);
        }

        String cmdText = switch (block) {
            case TIMER_NOT -> LadderBlock.TIMER.toCommand();
            case COUNTER_NOT -> LadderBlock.COUNTER.toCommand();
            default -> block.toCommand();
        };
        Label lblCmd = new Label(cmdText);
        lblCmd.setAlignment(Pos.CENTER);
        lblCmd.setTextAlignment(TextAlignment.CENTER);
        grpBlock_.getChildren().add(lblCmd); // command [last]

        changeBlockIO();
        changeBlockWidth(getWidth());
        changeBlockHeight(getHeight());
        changeAddress();
        changeComment();
        if (block == LadderBlock.SCRIPT) {
            changeBlockScript();
        } else if (opSlots > 0) {
            changeBlockFunction();
        }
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
            case ALWAYS_ON -> {
                setOnFill((Shape) grpBlock_.getChildren().get(0), true);
                ((Labeled) grpBlock_.getChildren().get(2)).setText("");
                updateBlockTooltip();
            }
            case LOGIC_INVERT, PULSE_RISING, PULSE_FALLING, ALWAYS_OFF -> {
                setOnFill((Shape) grpBlock_.getChildren().get(0), false);
                ((Labeled) grpBlock_.getChildren().get(2)).setText("");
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
            default -> {
                if (block.isComparison()) {
                    energized = evaluateComparisonEnergized(block);
                    setOnFill((Shape) grpBlock_.getChildren().get(0), energized);
                    ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                    updateBlockTooltip();
                } else if (block.isOutput()) {
                    if (block.usesIoAddress()) {
                        setOnFill((Shape) grpBlock_.getChildren().get(0), ladderGrid_.isBlockLd());
                        ((Labeled) grpBlock_.getChildren().get(2)).setText(formatDisplayValue());
                    } else {
                        setOnFill((Shape) grpBlock_.getChildren().get(0), false);
                        ((Labeled) grpBlock_.getChildren().get(2)).setText("");
                    }
                    updateBlockTooltip();
                }
            }
        }
    }

    private boolean evaluateComparisonEnergized(LadderBlock block) {
        double v = ladderGrid_.getBlockValue();
        LadderGrid.BlockFunction[] fns = ladderGrid_.getBlockFunctions();
        double op0 = fns[0].getValue();
        return switch (block) {
            case COMPARISON_EQUAL -> v == op0;
            case COMPARISON_NOT_EQUAL -> v != op0;
            case COMPARISON_LESS -> v < op0;
            case COMPARISON_LESS_EQUAL -> v <= op0;
            case COMPARISON_GREATER -> v > op0;
            case COMPARISON_GREATER_EQUAL -> v >= op0;
            case COMPARISON_AND_BITS -> (((long) v) & ((long) op0)) != 0L;
            case COMPARISON_OR_BITS -> (((long) v) | ((long) op0)) != 0L;
            case COMPARISON_XOR_BITS -> (((long) v) ^ ((long) op0)) != 0L;
            case COMPARISON_IN_RANGE -> {
                double op1 = fns[1].getValue();
                double lo = Math.min(op0, op1);
                double hi = Math.max(op0, op1);
                yield Double.isFinite(v) && Double.isFinite(lo) && Double.isFinite(hi) && (v >= lo) && (v <= hi);
            }
            case COMPARISON_OUT_RANGE -> {
                double op1 = fns[1].getValue();
                double lo = Math.min(op0, op1);
                double hi = Math.max(op0, op1);
                yield Double.isFinite(v) && Double.isFinite(lo) && Double.isFinite(hi) && ((v < lo) || (v > hi));
            }
            case COMPARISON_BIT_TEST -> {
                if (!Double.isFinite(v) || !Double.isFinite(op0)) {
                    yield false;
                }
                long bit = (long) op0;
                yield (bit >= 0L) && (bit < 64L) && ((((long) v) & (1L << bit)) != 0L);
            }
            case COMPARISON_BIT_TEST_NOT -> {
                if (!Double.isFinite(v) || !Double.isFinite(op0)) {
                    yield false;
                }
                long bit = (long) op0;
                yield !((bit >= 0L) && (bit < 64L) && ((((long) v) & (1L << bit)) != 0L));
            }
            default -> false;
        };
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
            default:
                LadderBlock curBlock = ladderGrid_.getBlock();
                if ((curBlock != null) && (curBlock.isContact() || curBlock.isOutput())) {
                    layoutBoxWidth(curBlock, width);
                }
                break;
        }
    }

    private void layoutBoxWidth(LadderBlock block, double width) {
        int opSlots = (block == LadderBlock.SCRIPT) ? 1 : block.operandCount();
        boolean isContact = block.isContact();
        boolean hasSlash = (block == LadderBlock.TIMER_NOT) || (block == LadderBlock.COUNTER_NOT);
        double width3 = width / 3.0;
        double width6 = width / 6.0;

        grpBlock_.getChildren().get(0).setLayoutX(width6);
        ((Rectangle) grpBlock_.getChildren().get(0)).setWidth(width - width3);
        grpBlock_.getChildren().get(1).setLayoutX(baseStrokeWidth_);
        ((Region) grpBlock_.getChildren().get(1)).setPrefWidth(width - width3);
        grpBlock_.getChildren().get(2).setLayoutX(width - width3);
        ((Region) grpBlock_.getChildren().get(2)).setPrefWidth(width3 - baseStrokeWidth_);
        grpBlock_.getChildren().get(3).setLayoutX(baseStrokeWidth_);
        ((Region) grpBlock_.getChildren().get(3)).setPrefWidth(width - (baseStrokeWidth_ * 2.0));
        for (int i = 0; i < opSlots; i++) {
            grpBlock_.getChildren().get(4 + i).setLayoutX(width6 + baseStrokeWidth_);
            ((Region) grpBlock_.getChildren().get(4 + i)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
        }
        int lineBase = 4 + opSlots;
        ((Line) grpBlock_.getChildren().get(lineBase)).setEndX(width6);
        ((Line) grpBlock_.getChildren().get(lineBase + 1)).setStartX(width6);
        ((Line) grpBlock_.getChildren().get(lineBase + 1)).setEndX(width6);
        if (isContact) {
            ((Line) grpBlock_.getChildren().get(lineBase + 2)).setStartX(width - width6);
            ((Line) grpBlock_.getChildren().get(lineBase + 2)).setEndX(width - width6);
            ((Line) grpBlock_.getChildren().get(lineBase + 3)).setStartX(width - width6);
            ((Line) grpBlock_.getChildren().get(lineBase + 3)).setEndX(width);
        } else {
            ((Line) grpBlock_.getChildren().get(lineBase + 2)).setStartX(width - width3 + width6);
            ((Line) grpBlock_.getChildren().get(lineBase + 2)).setEndX(width - width3 + width6);
            if (hasSlash) {
                ((Line) grpBlock_.getChildren().get(lineBase + 3)).setStartX(width - width3 + width6);
                ((Line) grpBlock_.getChildren().get(lineBase + 3)).setEndX(width6);
            }
        }
        int cmdIdx = grpBlock_.getChildren().size() - 1;
        grpBlock_.getChildren().get(cmdIdx).setLayoutX(width6 + baseStrokeWidth_);
        ((Region) grpBlock_.getChildren().get(cmdIdx)).setPrefWidth(width - width3 - (baseStrokeWidth_ * 2.0));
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
            default:
                LadderBlock curBlock = ladderGrid_.getBlock();
                if ((curBlock != null) && (curBlock.isContact() || curBlock.isOutput())) {
                    layoutBoxHeight(curBlock, height);
                }
                break;
        }
    }

    private void layoutBoxHeight(LadderBlock block, double height) {
        int opSlots = (block == LadderBlock.SCRIPT) ? 1 : block.operandCount();
        boolean isContact = block.isContact();
        boolean hasSlash = (block == LadderBlock.TIMER_NOT) || (block == LadderBlock.COUNTER_NOT);
        double height2 = height / 2.0;
        double height4 = height / 4.0;
        double height5 = height / 5.0;
        double height6 = height / 6.0;
        double height8 = height / 8.0;
        double height12 = height / 12.0;

        grpBlock_.getChildren().get(0).setLayoutY(height4);
        ((Rectangle) grpBlock_.getChildren().get(0)).setHeight(height - height2);
        ((Labeled) grpBlock_.getChildren().get(1)).setFont(Font.font(height6));
        ((Region) grpBlock_.getChildren().get(1)).setPrefHeight(height6);
        ((Labeled) grpBlock_.getChildren().get(2)).setFont(Font.font(height6));
        ((Region) grpBlock_.getChildren().get(2)).setPrefHeight(height6);
        ((Labeled) grpBlock_.getChildren().get(3)).setFont(Font.font(height6));
        grpBlock_.getChildren().get(3).setLayoutY(height - height4);
        ((Region) grpBlock_.getChildren().get(3)).setPrefHeight(height6);

        int cmdIdx = grpBlock_.getChildren().size() - 1;
        if (opSlots >= 3) {
            Font op3Font = Font.font(height8 * 0.9);
            ((Labeled) grpBlock_.getChildren().get(cmdIdx)).setFont(op3Font);
            grpBlock_.getChildren().get(cmdIdx).setLayoutY(height4);
            ((Region) grpBlock_.getChildren().get(cmdIdx)).setPrefHeight(height8);
            for (int i = 0; i < 3; i++) {
                ((Labeled) grpBlock_.getChildren().get(4 + i)).setFont(op3Font);
                grpBlock_.getChildren().get(4 + i).setLayoutY(height4 + ((i + 1) * height8));
                ((Region) grpBlock_.getChildren().get(4 + i)).setPrefHeight(height8);
            }
        } else {
            Font stdFont = Font.font(height6);
            ((Labeled) grpBlock_.getChildren().get(cmdIdx)).setFont(stdFont);
            if (isContact && (opSlots == 0)) {
                grpBlock_.getChildren().get(cmdIdx).setLayoutY(height2 - height12);
            } else {
                grpBlock_.getChildren().get(cmdIdx).setLayoutY(height5);
            }
            ((Region) grpBlock_.getChildren().get(cmdIdx)).setPrefHeight(height6);
            if (opSlots >= 1) {
                ((Labeled) grpBlock_.getChildren().get(4)).setFont(stdFont);
                grpBlock_.getChildren().get(4).setLayoutY(height2 - height12);
                ((Region) grpBlock_.getChildren().get(4)).setPrefHeight(height6);
            }
            if (opSlots >= 2) {
                ((Labeled) grpBlock_.getChildren().get(5)).setFont(stdFont);
                grpBlock_.getChildren().get(5).setLayoutY(height2 + height12);
                ((Region) grpBlock_.getChildren().get(5)).setPrefHeight(height6);
            }
        }

        int lineBase = 4 + opSlots;
        ((Line) grpBlock_.getChildren().get(lineBase)).setStartY(height2);
        ((Line) grpBlock_.getChildren().get(lineBase)).setEndY(height2);
        ((Line) grpBlock_.getChildren().get(lineBase + 1)).setStartY(height4);
        ((Line) grpBlock_.getChildren().get(lineBase + 1)).setEndY(height - height4);
        ((Line) grpBlock_.getChildren().get(lineBase + 2)).setStartY(height4);
        ((Line) grpBlock_.getChildren().get(lineBase + 2)).setEndY(height - height4);
        if (isContact) {
            ((Line) grpBlock_.getChildren().get(lineBase + 3)).setStartY(height2);
            ((Line) grpBlock_.getChildren().get(lineBase + 3)).setEndY(height2);
        } else if (hasSlash) {
            ((Line) grpBlock_.getChildren().get(lineBase + 3)).setStartY(height4);
            ((Line) grpBlock_.getChildren().get(lineBase + 3)).setEndY(height - height4);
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
        LadderBlock block = ladderGrid_.getBlock();
        if (block == null) {
            return;
        }
        if (block.hasAddress()) {
            ((Labeled) grpBlock_.getChildren().get(1)).setText(ladderGrid_.getAddress());
            updateBlockTooltip();
        } else if (block.isContact() || block.isOutput()) {
            ((Labeled) grpBlock_.getChildren().get(1)).setText("");
            updateBlockTooltip();
        }
    }

    /**
     *
     */
    public void changeComment() {
        LadderBlock block = ladderGrid_.getBlock();
        if (block == null) {
            return;
        }
        if (block == LadderBlock.BLOCK_COMMENT) {
            ((Labeled) grpBlock_.getChildren().get(0)).setText(ladderGrid_.getComment());
            updateBlockTooltip();
        } else if (block.isContact() || block.isOutput()) {
            ((Labeled) grpBlock_.getChildren().get(3)).setText(ladderGrid_.getComment());
            updateBlockTooltip();
        }
    }

    /**
     *
     */
    public void changeBlockFunction() {
        LadderBlock block = ladderGrid_.getBlock();
        if (block == null) {
            return;
        }
        LadderGrid.BlockFunction[] fns = ladderGrid_.getBlockFunctions();
        switch (block) {
            case TIMER, TIMER_RETENTIVE, COUNTER -> {
                if (fns[0].isNumber()) {
                    double remaining = fns[0].getValue() - ladderGrid_.getCumulativeValue();
                    if (!ladderGrid_.isBlockLd() && (remaining > 0.0)) {
                        ((Labeled) grpBlock_.getChildren().get(4)).setText(
                                LadderNumber.format(remaining, fns[0].getRadix()));
                    } else {
                        ((Labeled) grpBlock_.getChildren().get(4)).setText("0");
                    }
                } else {
                    ((Labeled) grpBlock_.getChildren().get(4)).setText(fns[0].getAddress());
                }
            }
            case TIMER_NOT, TIMER_OFF, TIMER_PULSE, COUNTER_NOT -> {
                if (fns[0].isNumber()) {
                    double remaining = fns[0].getValue() - ladderGrid_.getCumulativeValue();
                    if (remaining > 0.0) {
                        ((Labeled) grpBlock_.getChildren().get(4)).setText(
                                LadderNumber.format(remaining, fns[0].getRadix()));
                    } else {
                        ((Labeled) grpBlock_.getChildren().get(4)).setText("0");
                    }
                } else {
                    ((Labeled) grpBlock_.getChildren().get(4)).setText(fns[0].getAddress());
                }
            }
            case TIMER_BLINK -> {
                if (fns[0].isNumber() && fns[1].isNumber()) {
                    double onMs = fns[0].getValue();
                    double offMs = fns[1].getValue();
                    double cv = ladderGrid_.getCumulativeValue();
                    if (ladderGrid_.isBlockLd() && (onMs > 0.0) && (offMs > 0.0) && (cv < onMs)) {
                        double remOn = Math.max(0.0, onMs - cv);
                        ((Labeled) grpBlock_.getChildren().get(4)).setText(
                                LadderNumber.format(remOn, fns[0].getRadix()));
                        ((Labeled) grpBlock_.getChildren().get(5)).setText(
                                LadderNumber.format(offMs, fns[1].getRadix()));
                    } else if (!ladderGrid_.isBlockLd() && (cv > 0.0) && (onMs > 0.0) && (offMs > 0.0)
                            && (cv >= onMs)) {
                        double remOff = Math.max(0.0, (onMs + offMs) - cv);
                        ((Labeled) grpBlock_.getChildren().get(4)).setText("0");
                        ((Labeled) grpBlock_.getChildren().get(5)).setText(
                                LadderNumber.format(remOff, fns[1].getRadix()));
                    } else {
                        ((Labeled) grpBlock_.getChildren().get(4)).setText(formatOperandText(fns[0]));
                        ((Labeled) grpBlock_.getChildren().get(5)).setText(formatOperandText(fns[1]));
                    }
                } else {
                    ((Labeled) grpBlock_.getChildren().get(4)).setText(formatOperandText(fns[0]));
                    ((Labeled) grpBlock_.getChildren().get(5)).setText(formatOperandText(fns[1]));
                }
            }
            case COUNTER_DOWN -> {
                ((Labeled) grpBlock_.getChildren().get(4)).setText(formatOperandText(fns[0]));
                if (fns[1].isNumber()) {
                    double cv = Math.max(0.0, ladderGrid_.getCumulativeValue());
                    ((Labeled) grpBlock_.getChildren().get(5)).setText(
                            LadderNumber.format(cv, fns[1].getRadix()));
                } else {
                    ((Labeled) grpBlock_.getChildren().get(5)).setText(fns[1].getAddress());
                }
            }
            case COUNTER_UP_DOWN -> {
                ((Labeled) grpBlock_.getChildren().get(4)).setText(formatOperandText(fns[0]));
                if (fns[1].isNumber()) {
                    double remaining = fns[1].getValue() - ladderGrid_.getCumulativeValue();
                    if (!ladderGrid_.isBlockLd() && (remaining > 0.0)) {
                        ((Labeled) grpBlock_.getChildren().get(5)).setText(
                                LadderNumber.format(remaining, fns[1].getRadix()));
                    } else {
                        ((Labeled) grpBlock_.getChildren().get(5)).setText("0");
                    }
                } else {
                    ((Labeled) grpBlock_.getChildren().get(5)).setText(fns[1].getAddress());
                }
            }
            default -> {
                int count = Math.min(block.operandCount(), fns.length);
                for (int i = 0; i < count; i++) {
                    ((Labeled) grpBlock_.getChildren().get(4 + i)).setText(formatOperandText(fns[i]));
                }
            }
        }
    }

    private static String formatOperandText(LadderGrid.BlockFunction fn) {
        if (fn.isNumber()) {
            return LadderNumber.format(fn.getValue(), fn.getRadix());
        }
        return fn.getAddress();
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
