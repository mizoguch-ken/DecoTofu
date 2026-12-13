package ken.mizoguch.ladders;

import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Arc;
import javafx.scene.shape.Shape;

/**
 * Updates live I/O indicators, labels, operands, background appearance, and hover tooltips
 * for a {@link LadderGridPane} cell.
 */
final class LadderGridCellUpdater {

    private LadderGridCellUpdater() {
    }

    static final class TooltipBinding {
        private Tooltip tooltip;
        private String lastText;

        void sync(LadderGridPane owner, LadderGrid grid, int displayRadix) {
            LadderBlock block = grid.getBlock();
            if ((block == null) || (block == LadderBlock.EMPTY) || (block == LadderBlock.CONNECT_LINE)
                    || (block == LadderBlock.CONTENTS)) {
                uninstall(owner);
                return;
            }
            String text = buildTooltipText(block, grid, displayRadix);
            if (text.isEmpty()) {
                uninstall(owner);
                return;
            }
            if (!text.equals(lastText)) {
                if (tooltip == null) {
                    tooltip = new Tooltip();
                    tooltip.setWrapText(true);
                    tooltip.setMaxWidth(420.0);
                }
                if (lastText == null) {
                    Tooltip.install(owner, tooltip);
                }
                tooltip.setText(text);
                lastText = text;
            }
        }

        private void uninstall(LadderGridPane owner) {
            if ((tooltip != null) && (lastText != null)) {
                Tooltip.uninstall(owner, tooltip);
                lastText = null;
            }
        }

        private static String buildTooltipText(LadderBlock block, LadderGrid grid, int displayRadix) {
            StringBuilder sb = new StringBuilder();
            if (block == LadderBlock.BLOCK_COMMENT) {
                String comment = grid.getComment();
                if ((comment != null) && !comment.isEmpty()) {
                    sb.append("; ").append(comment);
                }
            } else {
                String cmd = block.toCommand();
                if ((cmd != null) && !cmd.isEmpty()) {
                    sb.append('[').append(cmd).append("] ");
                }
                String addr = grid.getAddress();
                if ((addr != null) && !addr.isEmpty()) {
                    sb.append(addr);
                    if (block.usesIoAddress()) {
                        sb.append(" = ").append(LadderNumber.formatDisplay(grid.getBlockValue(), displayRadix));
                    }
                }
                String comment = grid.getComment();
                if ((comment != null) && !comment.isEmpty()) {
                    sb.append('\n').append(comment);
                }
                if (block == LadderBlock.SCRIPT) {
                    String script = grid.getBlockScript();
                    if ((script != null) && !script.isEmpty()) {
                        String preview = (script.length() > 300) ? (script.substring(0, 300) + "...") : script;
                        sb.append('\n').append(preview);
                    }
                }
            }
            return sb.toString().trim();
        }
    }

    static void updateAppearance(LadderGridPane pane, LadderGrid grid,
            LadderGridPane.DifferenceType differenceType, boolean errorHighlight, boolean editing) {
        Paint bg;
        if (grid.getBlock() == LadderBlock.CONTENTS) {
            bg = LadderGridPane.getContentsBackGroundColor();
            pane.setBorder(dottedBorder());
        } else if (differenceType != null) {
            bg = switch (differenceType) {
                case CHANGE -> LadderGridPane.getDifferenceChangeBackGroundColor();
                case DELETE -> LadderGridPane.getDifferenceDeleteBackGroundColor();
                case INSERT -> LadderGridPane.getDifferenceInsertBackGroundColor();
            };
            pane.setBorder(dottedBorder());
        } else if (errorHighlight) {
            bg = LadderGridPane.getErrorBackGroundColor();
            pane.setBorder(new Border(new BorderStroke(LadderGridPane.getErrorStrokeColor(),
                    BorderStrokeStyle.SOLID, CornerRadii.EMPTY, new BorderWidths(1.8))));
        } else if (editing) {
            bg = LadderGridPane.getEditBackGroundColor();
            pane.setBorder(dottedBorder());
        } else {
            bg = LadderGridPane.getBaseBackGroundColor();
            pane.setBorder(dottedBorder());
        }
        pane.setBackground(new Background(new BackgroundFill(bg, CornerRadii.EMPTY, Insets.EMPTY)));
    }

    private static Border dottedBorder() {
        return new Border(new BorderStroke(LadderGridPane.getGridBorderColor(),
                BorderStrokeStyle.DOTTED, CornerRadii.EMPTY, BorderWidths.DEFAULT));
    }

    static boolean updateBlockIo(Group grpBlock, LadderGrid grid, int displayRadix, Paint onColor) {
        LadderBlock block = grid.getBlock();
        ObservableList<Node> children = grpBlock.getChildren();
        switch (block) {
            case LOAD, LOAD_RISING, LOAD_FALLING -> {
                setOnFill((Shape) children.get(0), grid.isBlockLd(), onColor);
                ((Labeled) children.get(2)).setText(LadderNumber.formatDisplay(grid.getBlockValue(), displayRadix));
                return true;
            }
            case LOAD_NOT, LOAD_RISING_NOT, LOAD_FALLING_NOT -> {
                setOnFill((Shape) children.get(0), !grid.isBlockLd(), onColor);
                ((Labeled) children.get(2)).setText(LadderNumber.formatDisplay(grid.getBlockValue(), displayRadix));
                return true;
            }
            case ALWAYS_ON -> {
                setOnFill((Shape) children.get(0), true, onColor);
                ((Labeled) children.get(2)).setText("");
                return true;
            }
            case LOGIC_INVERT, PULSE_RISING, PULSE_FALLING, ALWAYS_OFF -> {
                setOnFill((Shape) children.get(0), false, onColor);
                ((Labeled) children.get(2)).setText("");
                return true;
            }
            case OUT, OUT_NOT, OUT_RISING, OUT_RISING_NOT, OUT_FALLING, OUT_FALLING_NOT -> {
                boolean energized = grid.isBlockLd();
                setOnFill((Shape) children.get(0), energized, onColor);
                setOnFill((Shape) children.get(5), energized, onColor);
                setOnFill((Shape) children.get(6), energized, onColor);
                ((Labeled) children.get(2)).setText(LadderNumber.formatDisplay(grid.getBlockValue(), displayRadix));
                return true;
            }
            default -> {
                if (block.isComparison()) {
                    boolean energized = LadderComparisonEvaluator.isEnergized(
                            block, grid.getBlockValue(), grid.getBlockFunctions());
                    setOnFill((Shape) children.get(0), energized, onColor);
                    ((Labeled) children.get(2)).setText(LadderNumber.formatDisplay(grid.getBlockValue(), displayRadix));
                    return true;
                }
                if (block.isOutput()) {
                    if (block.usesIoAddress()) {
                        setOnFill((Shape) children.get(0), grid.isBlockLd(), onColor);
                        ((Labeled) children.get(2)).setText(
                                LadderNumber.formatDisplay(grid.getBlockValue(), displayRadix));
                    } else {
                        setOnFill((Shape) children.get(0), false, onColor);
                        ((Labeled) children.get(2)).setText("");
                    }
                    return true;
                }
                return false;
            }
        }
    }

    private static void setOnFill(Shape shape, boolean energized, Paint onColor) {
        shape.setFill(energized ? onColor : null);
        if (!(shape instanceof Arc)) {
            shape.setStroke(energized ? onColor : null);
        }
    }

    static void updateContents(Group grpBlock, LadderGrid grid) {
        if (grid.getBlock() != LadderBlock.CONTENTS) {
            return;
        }
        ObservableList<Node> children = grpBlock.getChildren();
        if ((grid.getColumnIndex() == 0) && (grid.getRowIndex() == 0)) {
            ((Labeled) children.get(0)).setText("0");
        } else if (grid.getColumnIndex() == 0) {
            ((Labeled) children.get(0)).setText(Integer.toString(grid.getRowIndex()));
        } else if (grid.getRowIndex() == 0) {
            ((Labeled) children.get(0)).setText(Integer.toString(grid.getColumnIndex()));
        }
    }

    static boolean updateAddress(Group grpBlock, LadderGrid grid) {
        LadderBlock block = grid.getBlock();
        if (block == null) {
            return false;
        }
        if (block.hasAddress()) {
            ((Labeled) grpBlock.getChildren().get(1)).setText(grid.getAddress());
            return true;
        }
        if (block.isContact() || block.isOutput()) {
            ((Labeled) grpBlock.getChildren().get(1)).setText("");
            return true;
        }
        return false;
    }

    static boolean updateComment(Group grpBlock, LadderGrid grid) {
        LadderBlock block = grid.getBlock();
        if (block == null) {
            return false;
        }
        if (block == LadderBlock.BLOCK_COMMENT) {
            ((Labeled) grpBlock.getChildren().get(0)).setText(grid.getComment());
            return true;
        }
        if (block.isContact() || block.isOutput()) {
            ((Labeled) grpBlock.getChildren().get(3)).setText(grid.getComment());
            return true;
        }
        return false;
    }

    static void updateBlockFunction(Group grpBlock, LadderGrid grid) {
        LadderBlock block = grid.getBlock();
        if (block == null) {
            return;
        }
        ObservableList<Node> children = grpBlock.getChildren();
        LadderGrid.BlockFunction[] fns = grid.getBlockFunctions();
        switch (block) {
            case TIMER, TIMER_RETENTIVE, COUNTER -> {
                if (fns[0].isNumber()) {
                    double remaining = fns[0].getValue() - grid.getCumulativeValue();
                    if (!grid.isBlockLd() && (remaining > 0.0)) {
                        ((Labeled) children.get(4)).setText(LadderNumber.format(remaining, fns[0].getRadix()));
                    } else {
                        ((Labeled) children.get(4)).setText("0");
                    }
                } else {
                    ((Labeled) children.get(4)).setText(fns[0].getAddress());
                }
            }
            case TIMER_NOT, TIMER_OFF, TIMER_PULSE, COUNTER_NOT -> {
                if (fns[0].isNumber()) {
                    double remaining = fns[0].getValue() - grid.getCumulativeValue();
                    if (remaining > 0.0) {
                        ((Labeled) children.get(4)).setText(LadderNumber.format(remaining, fns[0].getRadix()));
                    } else {
                        ((Labeled) children.get(4)).setText("0");
                    }
                } else {
                    ((Labeled) children.get(4)).setText(fns[0].getAddress());
                }
            }
            case TIMER_BLINK -> {
                if (fns[0].isNumber() && fns[1].isNumber()) {
                    double onMs = fns[0].getValue();
                    double offMs = fns[1].getValue();
                    double cv = grid.getCumulativeValue();
                    if (grid.isBlockLd() && (onMs > 0.0) && (offMs > 0.0) && (cv < onMs)) {
                        double remOn = Math.max(0.0, onMs - cv);
                        ((Labeled) children.get(4)).setText(LadderNumber.format(remOn, fns[0].getRadix()));
                        ((Labeled) children.get(5)).setText(LadderNumber.format(offMs, fns[1].getRadix()));
                    } else if (!grid.isBlockLd() && (cv > 0.0) && (onMs > 0.0) && (offMs > 0.0) && (cv >= onMs)) {
                        double remOff = Math.max(0.0, (onMs + offMs) - cv);
                        ((Labeled) children.get(4)).setText("0");
                        ((Labeled) children.get(5)).setText(LadderNumber.format(remOff, fns[1].getRadix()));
                    } else {
                        ((Labeled) children.get(4)).setText(formatOperandText(fns[0]));
                        ((Labeled) children.get(5)).setText(formatOperandText(fns[1]));
                    }
                } else {
                    ((Labeled) children.get(4)).setText(formatOperandText(fns[0]));
                    ((Labeled) children.get(5)).setText(formatOperandText(fns[1]));
                }
            }
            case COUNTER_DOWN -> {
                ((Labeled) children.get(4)).setText(formatOperandText(fns[0]));
                if (fns[1].isNumber()) {
                    double cv = Math.max(0.0, grid.getCumulativeValue());
                    ((Labeled) children.get(5)).setText(LadderNumber.format(cv, fns[1].getRadix()));
                } else {
                    ((Labeled) children.get(5)).setText(fns[1].getAddress());
                }
            }
            case COUNTER_UP_DOWN -> {
                ((Labeled) children.get(4)).setText(formatOperandText(fns[0]));
                if (fns[1].isNumber()) {
                    double remaining = fns[1].getValue() - grid.getCumulativeValue();
                    if (!grid.isBlockLd() && (remaining > 0.0)) {
                        ((Labeled) children.get(5)).setText(LadderNumber.format(remaining, fns[1].getRadix()));
                    } else {
                        ((Labeled) children.get(5)).setText("0");
                    }
                } else {
                    ((Labeled) children.get(5)).setText(fns[1].getAddress());
                }
            }
            default -> {
                int count = Math.min(block.operandCount(), fns.length);
                for (int i = 0; i < count; i++) {
                    ((Labeled) children.get(4 + i)).setText(formatOperandText(fns[i]));
                }
            }
        }
    }

    static boolean updateBlockScript(Group grpBlock, LadderGrid grid) {
        if (grid.getBlock() == LadderBlock.SCRIPT) {
            ((Labeled) grpBlock.getChildren().get(4)).setText(grid.getBlockScript());
            return true;
        }
        return false;
    }

    private static String formatOperandText(LadderGrid.BlockFunction fn) {
        if (fn.isNumber()) {
            return LadderNumber.format(fn.getValue(), fn.getRadix());
        }
        return fn.getAddress();
    }
}
