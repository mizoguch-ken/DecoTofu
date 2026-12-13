package ken.mizoguch.ladders;

import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.Region;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Arc;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

/**
 * Builds and resizes the JavaFX shape nodes for a {@link LadderGridPane} cell.
 * Child indices within {@code grpBlock_} are preserved as an internal contract with
 * {@link LadderGridCellUpdater}.
 */
final class LadderBlockShapeRenderer {

    private LadderBlockShapeRenderer() {
    }

    static void buildShapes(Group grpBlock, LadderBlock block, Paint baseStrokeColor, double baseStrokeWidth,
            Paint contentsFontColor) {
        ObservableList<Node> children = grpBlock.getChildren();
        children.clear();
        if (block == null) {
            return;
        }
        switch (block) {
            case CONTENTS -> {
                Label label = new Label();
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
                label.setFont(Font.font(LadderDefaults.LADDER_DEFAULT_GRID_CONTENTS_HIGHT * 0.618));
                label.setTextFill(contentsFontColor);
                children.add(label); // [0] number
            }
            case BLOCK_COMMENT -> {
                Label label = new Label();
                label.setAlignment(Pos.TOP_LEFT);
                label.setTextAlignment(TextAlignment.LEFT);
                label.setWrapText(true);
                children.add(label); // [0] comment
            }
            case CONNECT_LINE -> children.add(newStrokeLine(baseStrokeColor, baseStrokeWidth)); // [0] -
            case LOAD -> buildContact(children, baseStrokeColor, baseStrokeWidth, false, 0);
            case LOAD_NOT -> buildContact(children, baseStrokeColor, baseStrokeWidth, true, 0);
            case LOAD_RISING -> buildContact(children, baseStrokeColor, baseStrokeWidth, false, 1);
            case LOAD_RISING_NOT -> buildContact(children, baseStrokeColor, baseStrokeWidth, true, 1);
            case LOAD_FALLING -> buildContact(children, baseStrokeColor, baseStrokeWidth, false, -1);
            case LOAD_FALLING_NOT -> buildContact(children, baseStrokeColor, baseStrokeWidth, true, -1);
            case OUT -> buildCoil(children, baseStrokeColor, baseStrokeWidth, false, 0);
            case OUT_NOT -> buildCoil(children, baseStrokeColor, baseStrokeWidth, true, 0);
            case OUT_RISING -> buildCoil(children, baseStrokeColor, baseStrokeWidth, false, 1);
            case OUT_RISING_NOT -> buildCoil(children, baseStrokeColor, baseStrokeWidth, true, 1);
            case OUT_FALLING -> buildCoil(children, baseStrokeColor, baseStrokeWidth, false, -1);
            case OUT_FALLING_NOT -> buildCoil(children, baseStrokeColor, baseStrokeWidth, true, -1);
            default -> {
                if (block.isContact() || block.isOutput()) {
                    buildBoxBlock(children, block, baseStrokeColor, baseStrokeWidth);
                }
            }
        }
    }

    static void layoutWidth(Group grpBlock, LadderBlock block, double width, double baseStrokeWidth) {
        if (block == null) {
            return;
        }
        ObservableList<Node> children = grpBlock.getChildren();
        double width2 = width / 2.0;
        double width3 = width / 3.0;
        double width6 = width / 6.0;
        double width12 = width / 12.0;

        switch (block) {
            case CONTENTS -> ((Region) children.get(0)).setPrefWidth(width);
            case BLOCK_COMMENT -> {
                children.get(0).setLayoutX(baseStrokeWidth);
                ((Region) children.get(0)).setPrefWidth(width - (baseStrokeWidth * 2.0));
            }
            case CONNECT_LINE -> ((Line) children.get(0)).setEndX(width);
            case LOAD -> layoutContactWidth(children, width, width2, width3, width6, width12, baseStrokeWidth, false, false);
            case LOAD_NOT -> layoutContactWidth(children, width, width2, width3, width6, width12, baseStrokeWidth, true, false);
            case LOAD_RISING, LOAD_FALLING -> layoutContactWidth(children, width, width2, width3, width6, width12, baseStrokeWidth, false, true);
            case LOAD_RISING_NOT, LOAD_FALLING_NOT -> layoutContactWidth(children, width, width2, width3, width6, width12, baseStrokeWidth, true, true);
            case OUT -> layoutCoilWidth(children, width, width2, width3, width6, width12, baseStrokeWidth, false, false);
            case OUT_NOT -> layoutCoilWidth(children, width, width2, width3, width6, width12, baseStrokeWidth, true, false);
            case OUT_RISING, OUT_FALLING -> layoutCoilWidth(children, width, width2, width3, width6, width12, baseStrokeWidth, false, true);
            case OUT_RISING_NOT, OUT_FALLING_NOT -> layoutCoilWidth(children, width, width2, width3, width6, width12, baseStrokeWidth, true, true);
            default -> {
                if (block.isContact() || block.isOutput()) {
                    layoutBoxWidth(children, block, width, width3, width6, baseStrokeWidth);
                }
            }
        }
    }

    static void layoutHeight(Group grpBlock, LadderBlock block, double height, double baseStrokeWidth) {
        if (block == null) {
            return;
        }
        ObservableList<Node> children = grpBlock.getChildren();
        double height2 = height / 2.0;
        double height4 = height / 4.0;
        double height5 = height / 5.0;
        double height6 = height / 6.0;
        double height8 = height / 8.0;
        double height12 = height / 12.0;

        switch (block) {
            case CONTENTS -> ((Region) children.get(0)).setPrefHeight(height);
            case BLOCK_COMMENT -> {
                ((Labeled) children.get(0)).setFont(Font.font(height6));
                children.get(0).setLayoutY(baseStrokeWidth);
                ((Region) children.get(0)).setPrefHeight(height - (baseStrokeWidth * 2.0));
            }
            case CONNECT_LINE -> {
                ((Line) children.get(0)).setStartY(height2);
                ((Line) children.get(0)).setEndY(height2);
            }
            case LOAD -> layoutContactHeight(children, height, height2, height4, height6, height12, false, 0);
            case LOAD_NOT -> layoutContactHeight(children, height, height2, height4, height6, height12, true, 0);
            case LOAD_RISING -> layoutContactHeight(children, height, height2, height4, height6, height12, false, 1);
            case LOAD_RISING_NOT -> layoutContactHeight(children, height, height2, height4, height6, height12, true, 1);
            case LOAD_FALLING -> layoutContactHeight(children, height, height2, height4, height6, height12, false, -1);
            case LOAD_FALLING_NOT -> layoutContactHeight(children, height, height2, height4, height6, height12, true, -1);
            case OUT -> layoutCoilHeight(children, height, height2, height4, height6, height12, false, 0);
            case OUT_NOT -> layoutCoilHeight(children, height, height2, height4, height6, height12, true, 0);
            case OUT_RISING -> layoutCoilHeight(children, height, height2, height4, height6, height12, false, 1);
            case OUT_RISING_NOT -> layoutCoilHeight(children, height, height2, height4, height6, height12, true, 1);
            case OUT_FALLING -> layoutCoilHeight(children, height, height2, height4, height6, height12, false, -1);
            case OUT_FALLING_NOT -> layoutCoilHeight(children, height, height2, height4, height6, height12, true, -1);
            default -> {
                if (block.isContact() || block.isOutput()) {
                    layoutBoxHeight(children, block, height, height2, height4, height5, height6, height8, height12);
                }
            }
        }
    }

    static void applyThemeStyling(Group grpBlock, LadderBlock block, Paint baseStrokeColor, double baseStrokeWidth,
            Paint contentsFontColor, Paint blockCommentTextColor, Paint blockTextColor) {
        ObservableList<Node> children = grpBlock.getChildren();
        for (int i = 0, size = children.size(); i < size; i++) {
            Node child = children.get(i);
            if (child instanceof Line line) {
                line.setStroke(baseStrokeColor);
                line.setStrokeWidth(baseStrokeWidth);
            } else if (child instanceof Arc arc) {
                arc.setStroke(baseStrokeColor);
                arc.setStrokeWidth(baseStrokeWidth);
            } else if (child instanceof Labeled labeled) {
                if (block == LadderBlock.CONTENTS) {
                    labeled.setTextFill(contentsFontColor);
                } else if ((block == LadderBlock.BLOCK_COMMENT) || (i == 3)) {
                    labeled.setTextFill(blockCommentTextColor);
                } else {
                    labeled.setTextFill(blockTextColor);
                }
            }
        }
    }

    private static void buildContact(ObservableList<Node> children, Paint stroke, double strokeWidth,
            boolean negated, int edgeDirection) {
        addCommonHeader(children);
        children.add(newStrokeLine(stroke, strokeWidth)); // [4] -
        children.add(newStrokeLine(stroke, strokeWidth)); // [5] -|
        children.add(newStrokeLine(stroke, strokeWidth)); // [6] -| |
        children.add(newStrokeLine(stroke, strokeWidth)); // [7] -| |-
        if (negated) {
            children.add(newStrokeLine(stroke, strokeWidth)); // [8] slash
        }
        if (edgeDirection != 0) {
            children.add(newStrokeLine(stroke, strokeWidth));
            children.add(newStrokeLine(stroke, strokeWidth));
            children.add(newStrokeLine(stroke, strokeWidth));
        }
    }

    private static void buildCoil(ObservableList<Node> children, Paint stroke, double strokeWidth,
            boolean negated, int edgeDirection) {
        addCommonHeader(children);
        children.add(newStrokeLine(stroke, strokeWidth)); // [4] -
        children.add(newStrokeArc(stroke, strokeWidth, 90.0)); // [5] -(
        children.add(newStrokeArc(stroke, strokeWidth, 270.0)); // [6] -( )
        if (negated) {
            children.add(newStrokeLine(stroke, strokeWidth)); // [7] slash
        }
        if (edgeDirection != 0) {
            children.add(newStrokeLine(stroke, strokeWidth));
            children.add(newStrokeLine(stroke, strokeWidth));
            children.add(newStrokeLine(stroke, strokeWidth));
        }
    }

    private static void buildBoxBlock(ObservableList<Node> children, LadderBlock block,
            Paint stroke, double strokeWidth) {
        int opSlots = (block == LadderBlock.SCRIPT) ? 1 : block.operandCount();
        boolean isContact = block.isContact();
        boolean hasSlash = (block == LadderBlock.TIMER_NOT) || (block == LadderBlock.COUNTER_NOT);

        addCommonHeader(children);
        for (int i = 0; i < opSlots; i++) {
            Label lblOp = new Label();
            lblOp.setAlignment(Pos.CENTER);
            lblOp.setTextAlignment(((block == LadderBlock.SCRIPT) || block.isTimerOrCounter())
                    ? TextAlignment.CENTER
                    : TextAlignment.LEFT);
            children.add(lblOp); // operand [4 .. 4 + opSlots - 1]
        }

        int lineCount = isContact ? 4 : (hasSlash ? 4 : 3);
        for (int i = 0; i < lineCount; i++) {
            children.add(newStrokeLine(stroke, strokeWidth));
        }

        String cmdText = switch (block) {
            case TIMER_NOT -> LadderBlock.TIMER.toCommand();
            case COUNTER_NOT -> LadderBlock.COUNTER.toCommand();
            default -> block.toCommand();
        };
        Label lblCmd = new Label(cmdText);
        lblCmd.setAlignment(Pos.CENTER);
        lblCmd.setTextAlignment(TextAlignment.CENTER);
        children.add(lblCmd); // command [last]
    }

    private static void addCommonHeader(ObservableList<Node> children) {
        children.add(new Rectangle()); // [0] I/O
        Label lblAddr = new Label();
        lblAddr.setAlignment(Pos.CENTER);
        lblAddr.setTextAlignment(TextAlignment.LEFT);
        children.add(lblAddr); // [1] address
        Label lblVal = new Label();
        lblVal.setAlignment(Pos.CENTER_RIGHT);
        lblVal.setTextAlignment(TextAlignment.RIGHT);
        children.add(lblVal); // [2] value
        Label lblComment = new Label();
        lblComment.setAlignment(Pos.CENTER);
        lblComment.setTextAlignment(TextAlignment.CENTER);
        children.add(lblComment); // [3] comment
    }

    private static Line newStrokeLine(Paint stroke, double strokeWidth) {
        Line line = new Line();
        line.setStroke(stroke);
        line.setStrokeWidth(strokeWidth);
        return line;
    }

    private static Arc newStrokeArc(Paint stroke, double strokeWidth, double startAngle) {
        Arc arc = new Arc();
        arc.setStroke(stroke);
        arc.setStrokeWidth(strokeWidth);
        arc.setStartAngle(startAngle);
        arc.setLength(180.0);
        return arc;
    }

    private static void layoutContactWidth(ObservableList<Node> children, double width, double width2, double width3,
            double width6, double width12, double strokeWidth, boolean negated, boolean hasEdge) {
        children.get(0).setLayoutX(width6);
        ((Rectangle) children.get(0)).setWidth(width - width3);
        layoutHeaderTextWidth(children, width, width3, strokeWidth);
        ((Line) children.get(4)).setEndX(width6);
        ((Line) children.get(5)).setStartX(width6);
        ((Line) children.get(5)).setEndX(width6);
        ((Line) children.get(6)).setStartX(width - width6);
        ((Line) children.get(6)).setEndX(width - width6);
        ((Line) children.get(7)).setStartX(width - width6);
        ((Line) children.get(7)).setEndX(width);
        int nextIdx = 8;
        if (negated) {
            ((Line) children.get(nextIdx)).setStartX(width - width6);
            ((Line) children.get(nextIdx)).setEndX(width6);
            nextIdx++;
        }
        if (hasEdge) {
            layoutEdgeArrowWidth(children, nextIdx, width2, width12);
        }
    }

    private static void layoutCoilWidth(ObservableList<Node> children, double width, double width2, double width3,
            double width6, double width12, double strokeWidth, boolean negated, boolean hasEdge) {
        children.get(0).setLayoutX(width3);
        ((Rectangle) children.get(0)).setWidth(width3);
        layoutHeaderTextWidth(children, width, width3, strokeWidth);
        ((Line) children.get(4)).setEndX(width6);
        ((Arc) children.get(5)).setRadiusX(width6);
        ((Arc) children.get(5)).setCenterX(width3);
        ((Arc) children.get(6)).setRadiusX(width6);
        ((Arc) children.get(6)).setCenterX(width - width3);
        int nextIdx = 7;
        if (negated) {
            ((Line) children.get(nextIdx)).setStartX(width - width3);
            ((Line) children.get(nextIdx)).setEndX(width3);
            nextIdx++;
        }
        if (hasEdge) {
            layoutEdgeArrowWidth(children, nextIdx, width2, width12);
        }
    }

    private static void layoutHeaderTextWidth(ObservableList<Node> children, double width, double width3,
            double strokeWidth) {
        children.get(1).setLayoutX(strokeWidth);
        ((Region) children.get(1)).setPrefWidth(width - width3);
        children.get(2).setLayoutX(width - width3);
        ((Region) children.get(2)).setPrefWidth(width3 - strokeWidth);
        children.get(3).setLayoutX(strokeWidth);
        ((Region) children.get(3)).setPrefWidth(width - (strokeWidth * 2.0));
    }

    private static void layoutEdgeArrowWidth(ObservableList<Node> children, int startIdx, double width2,
            double width12) {
        ((Line) children.get(startIdx)).setStartX(width2);
        ((Line) children.get(startIdx)).setEndX(width2);
        ((Line) children.get(startIdx + 1)).setStartX(width2);
        ((Line) children.get(startIdx + 1)).setEndX(width2 - width12);
        ((Line) children.get(startIdx + 2)).setStartX(width2);
        ((Line) children.get(startIdx + 2)).setEndX(width2 + width12);
    }

    private static void layoutBoxWidth(ObservableList<Node> children, LadderBlock block,
            double width, double width3, double width6, double strokeWidth) {
        int opSlots = (block == LadderBlock.SCRIPT) ? 1 : block.operandCount();
        boolean isContact = block.isContact();
        boolean hasSlash = (block == LadderBlock.TIMER_NOT) || (block == LadderBlock.COUNTER_NOT);

        children.get(0).setLayoutX(width6);
        ((Rectangle) children.get(0)).setWidth(width - width3);
        layoutHeaderTextWidth(children, width, width3, strokeWidth);
        for (int i = 0; i < opSlots; i++) {
            children.get(4 + i).setLayoutX(width6 + strokeWidth);
            ((Region) children.get(4 + i)).setPrefWidth(width - width3 - (strokeWidth * 2.0));
        }
        int lineBase = 4 + opSlots;
        ((Line) children.get(lineBase)).setEndX(width6);
        ((Line) children.get(lineBase + 1)).setStartX(width6);
        ((Line) children.get(lineBase + 1)).setEndX(width6);
        if (isContact) {
            ((Line) children.get(lineBase + 2)).setStartX(width - width6);
            ((Line) children.get(lineBase + 2)).setEndX(width - width6);
            ((Line) children.get(lineBase + 3)).setStartX(width - width6);
            ((Line) children.get(lineBase + 3)).setEndX(width);
        } else {
            ((Line) children.get(lineBase + 2)).setStartX(width - width3 + width6);
            ((Line) children.get(lineBase + 2)).setEndX(width - width3 + width6);
            if (hasSlash) {
                ((Line) children.get(lineBase + 3)).setStartX(width - width3 + width6);
                ((Line) children.get(lineBase + 3)).setEndX(width6);
            }
        }
        int cmdIdx = children.size() - 1;
        children.get(cmdIdx).setLayoutX(width6 + strokeWidth);
        ((Region) children.get(cmdIdx)).setPrefWidth(width - width3 - (strokeWidth * 2.0));
    }

    private static void layoutContactHeight(ObservableList<Node> children, double height, double height2,
            double height4, double height6, double height12, boolean negated, int edgeDirection) {
        layoutHeaderTextHeight(children, height, height2, height4, height6);
        ((Line) children.get(4)).setStartY(height2);
        ((Line) children.get(4)).setEndY(height2);
        ((Line) children.get(5)).setStartY(height4);
        ((Line) children.get(5)).setEndY(height - height4);
        ((Line) children.get(6)).setStartY(height4);
        ((Line) children.get(6)).setEndY(height - height4);
        ((Line) children.get(7)).setStartY(height2);
        ((Line) children.get(7)).setEndY(height2);
        int nextIdx = 8;
        if (negated) {
            ((Line) children.get(nextIdx)).setStartY(height4);
            ((Line) children.get(nextIdx)).setEndY(height - height4);
            nextIdx++;
        }
        if (edgeDirection != 0) {
            layoutEdgeArrowHeight(children, nextIdx, height, height4, height12, edgeDirection);
        }
    }

    private static void layoutCoilHeight(ObservableList<Node> children, double height, double height2,
            double height4, double height6, double height12, boolean negated, int edgeDirection) {
        layoutHeaderTextHeight(children, height, height2, height4, height6);
        ((Line) children.get(4)).setStartY(height2);
        ((Line) children.get(4)).setEndY(height2);
        ((Arc) children.get(5)).setRadiusY(height4);
        ((Arc) children.get(5)).setCenterY(height2);
        ((Arc) children.get(6)).setRadiusY(height4);
        ((Arc) children.get(6)).setCenterY(height2);
        int nextIdx = 7;
        if (negated) {
            ((Line) children.get(nextIdx)).setStartY(height4);
            ((Line) children.get(nextIdx)).setEndY(height - height4);
            nextIdx++;
        }
        if (edgeDirection != 0) {
            layoutEdgeArrowHeight(children, nextIdx, height, height4, height12, edgeDirection);
        }
    }

    private static void layoutHeaderTextHeight(ObservableList<Node> children, double height, double height2,
            double height4, double height6) {
        children.get(0).setLayoutY(height4);
        ((Rectangle) children.get(0)).setHeight(height - height2);
        Font font = Font.font(height6);
        ((Labeled) children.get(1)).setFont(font);
        ((Region) children.get(1)).setPrefHeight(height6);
        ((Labeled) children.get(2)).setFont(font);
        ((Region) children.get(2)).setPrefHeight(height6);
        ((Labeled) children.get(3)).setFont(font);
        children.get(3).setLayoutY(height - height4);
        ((Region) children.get(3)).setPrefHeight(height6);
    }

    private static void layoutEdgeArrowHeight(ObservableList<Node> children, int startIdx,
            double height, double height4, double height12, int edgeDirection) {
        ((Line) children.get(startIdx)).setStartY(height4);
        ((Line) children.get(startIdx)).setEndY(height - height4);
        double wingStart = (edgeDirection > 0) ? height4 : (height - height4);
        double wingEnd = (edgeDirection > 0) ? (height4 + height12) : (height - height4 - height12);
        ((Line) children.get(startIdx + 1)).setStartY(wingStart);
        ((Line) children.get(startIdx + 1)).setEndY(wingEnd);
        ((Line) children.get(startIdx + 2)).setStartY(wingStart);
        ((Line) children.get(startIdx + 2)).setEndY(wingEnd);
    }

    private static void layoutBoxHeight(ObservableList<Node> children, LadderBlock block,
            double height, double height2, double height4, double height5, double height6,
            double height8, double height12) {
        int opSlots = (block == LadderBlock.SCRIPT) ? 1 : block.operandCount();
        boolean isContact = block.isContact();
        boolean hasSlash = (block == LadderBlock.TIMER_NOT) || (block == LadderBlock.COUNTER_NOT);

        layoutHeaderTextHeight(children, height, height2, height4, height6);

        int cmdIdx = children.size() - 1;
        if (opSlots >= 3) {
            Font op3Font = Font.font(height8 * 0.9);
            ((Labeled) children.get(cmdIdx)).setFont(op3Font);
            children.get(cmdIdx).setLayoutY(height4);
            ((Region) children.get(cmdIdx)).setPrefHeight(height8);
            for (int i = 0; i < 3; i++) {
                ((Labeled) children.get(4 + i)).setFont(op3Font);
                children.get(4 + i).setLayoutY(height4 + ((i + 1) * height8));
                ((Region) children.get(4 + i)).setPrefHeight(height8);
            }
        } else {
            Font stdFont = Font.font(height6);
            ((Labeled) children.get(cmdIdx)).setFont(stdFont);
            children.get(cmdIdx).setLayoutY((isContact && (opSlots == 0)) ? (height2 - height12) : height5);
            ((Region) children.get(cmdIdx)).setPrefHeight(height6);
            if (opSlots >= 1) {
                ((Labeled) children.get(4)).setFont(stdFont);
                children.get(4).setLayoutY(height2 - height12);
                ((Region) children.get(4)).setPrefHeight(height6);
            }
            if (opSlots >= 2) {
                ((Labeled) children.get(5)).setFont(stdFont);
                children.get(5).setLayoutY(height2 + height12);
                ((Region) children.get(5)).setPrefHeight(height6);
            }
        }

        int lineBase = 4 + opSlots;
        ((Line) children.get(lineBase)).setStartY(height2);
        ((Line) children.get(lineBase)).setEndY(height2);
        ((Line) children.get(lineBase + 1)).setStartY(height4);
        ((Line) children.get(lineBase + 1)).setEndY(height - height4);
        ((Line) children.get(lineBase + 2)).setStartY(height4);
        ((Line) children.get(lineBase + 2)).setEndY(height - height4);
        if (isContact) {
            ((Line) children.get(lineBase + 3)).setStartY(height2);
            ((Line) children.get(lineBase + 3)).setEndY(height2);
        } else if (hasSlash) {
            ((Line) children.get(lineBase + 3)).setStartY(height4);
            ((Line) children.get(lineBase + 3)).setEndY(height - height4);
        }
    }
}
