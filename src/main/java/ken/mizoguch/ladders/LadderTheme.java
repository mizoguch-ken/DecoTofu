package ken.mizoguch.ladders;

import java.net.URL;
import java.util.Locale;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;

/**
 * Application visual theme definitions (Light / Dark) with synchronized JavaFX CSS
 * stylesheets and ladder-grid rendering palettes.
 */
public enum LadderTheme {
    LIGHT(
            "light",
            "/css/decotofu-light.css",
            Color.web("#FFFFFF"),
            Color.web("#1E3A5F"),
            1.7,
            Color.web("#F1F5F9"),
            Color.web("#334155"),
            Color.web("#CBD5E1"),
            Color.web("#FEF3C7"),
            Color.rgb(37, 99, 235, 0.14),
            Color.web("#2563EB"),
            2.0,
            Color.web("#86EFAC"),
            Color.web("#FEE2E2"),
            Color.web("#DC2626"),
            Color.web("#DCFCE7"),
            Color.web("#FEE2E2"),
            Color.web("#FEF3C7"),
            Color.web("#0F172A"),
            Color.web("#475569")),
    DARK(
            "dark",
            "/css/decotofu-dark.css",
            Color.web("#1E242B"),
            Color.web("#93C5FD"),
            1.7,
            Color.web("#151A20"),
            Color.web("#94A3B8"),
            Color.web("#334155"),
            Color.web("#423315"),
            Color.rgb(96, 165, 250, 0.22),
            Color.web("#60A5FA"),
            2.0,
            Color.web("#166534"),
            Color.web("#451A1A"),
            Color.web("#F87171"),
            Color.web("#14532D"),
            Color.web("#7F1D1D"),
            Color.web("#713F12"),
            Color.web("#E2E8F0"),
            Color.web("#94A3B8"));

    private final String id_;
    private final String stylesheetResource_;
    private final Paint baseBg_;
    private final Paint stroke_;
    private final double strokeWidth_;
    private final Paint contentsBg_;
    private final Paint contentsFg_;
    private final Paint gridBorder_;
    private final Paint editBg_;
    private final Paint selectBg_;
    private final Paint selectStroke_;
    private final double selectStrokeWidth_;
    private final Paint onColor_;
    private final Paint errorBg_;
    private final Paint errorStroke_;
    private final Paint diffInsert_;
    private final Paint diffDelete_;
    private final Paint diffChange_;
    private final Paint blockText_;
    private final Paint blockCommentText_;

    LadderTheme(
            String id,
            String stylesheetResource,
            Paint baseBg,
            Paint stroke,
            double strokeWidth,
            Paint contentsBg,
            Paint contentsFg,
            Paint gridBorder,
            Paint editBg,
            Paint selectBg,
            Paint selectStroke,
            double selectStrokeWidth,
            Paint onColor,
            Paint errorBg,
            Paint errorStroke,
            Paint diffInsert,
            Paint diffDelete,
            Paint diffChange,
            Paint blockText,
            Paint blockCommentText) {
        id_ = id;
        stylesheetResource_ = stylesheetResource;
        baseBg_ = baseBg;
        stroke_ = stroke;
        strokeWidth_ = strokeWidth;
        contentsBg_ = contentsBg;
        contentsFg_ = contentsFg;
        gridBorder_ = gridBorder;
        editBg_ = editBg;
        selectBg_ = selectBg;
        selectStroke_ = selectStroke;
        selectStrokeWidth_ = selectStrokeWidth;
        onColor_ = onColor;
        errorBg_ = errorBg;
        errorStroke_ = errorStroke;
        diffInsert_ = diffInsert;
        diffDelete_ = diffDelete;
        diffChange_ = diffChange;
        blockText_ = blockText;
        blockCommentText_ = blockCommentText;
    }

    public String id() {
        return id_;
    }

    public String stylesheetResource() {
        return stylesheetResource_;
    }

    public Paint baseBg() {
        return baseBg_;
    }

    public Paint stroke() {
        return stroke_;
    }

    public double strokeWidth() {
        return strokeWidth_;
    }

    public Paint contentsBg() {
        return contentsBg_;
    }

    public Paint contentsFg() {
        return contentsFg_;
    }

    public Paint gridBorder() {
        return gridBorder_;
    }

    public Paint editBg() {
        return editBg_;
    }

    public Paint selectBg() {
        return selectBg_;
    }

    public Paint selectStroke() {
        return selectStroke_;
    }

    public double selectStrokeWidth() {
        return selectStrokeWidth_;
    }

    public Paint onColor() {
        return onColor_;
    }

    public Paint errorBg() {
        return errorBg_;
    }

    public Paint errorStroke() {
        return errorStroke_;
    }

    public Paint diffInsert() {
        return diffInsert_;
    }

    public Paint diffDelete() {
        return diffDelete_;
    }

    public Paint diffChange() {
        return diffChange_;
    }

    public Paint blockText() {
        return blockText_;
    }

    public Paint blockCommentText() {
        return blockCommentText_;
    }

    public static LadderTheme parse(String value) {
        if (value == null) {
            return LIGHT;
        }
        if ("dark".equalsIgnoreCase(value.trim().toLowerCase(Locale.ROOT))) {
            return DARK;
        }
        return LIGHT;
    }

    public static String resolveStylesheetUrl(LadderTheme theme) {
        LadderTheme effective = (theme != null) ? theme : LIGHT;
        URL url = LadderTheme.class.getResource(effective.stylesheetResource_);
        return (url != null) ? url.toExternalForm() : null;
    }

    public static void applyToScene(Scene scene, LadderTheme theme) {
        if (scene == null) {
            return;
        }
        LadderTheme effective = (theme != null) ? theme : LIGHT;
        for (LadderTheme candidate : values()) {
            String candidateUrl = resolveStylesheetUrl(candidate);
            if (candidateUrl != null) {
                scene.getStylesheets().remove(candidateUrl);
            }
        }
        String url = resolveStylesheetUrl(effective);
        if ((url != null) && !scene.getStylesheets().contains(url)) {
            scene.getStylesheets().add(url);
        }
    }

    public static void applyToGridDefaults(LadderTheme theme) {
        LadderTheme effective = (theme != null) ? theme : LIGHT;
        LadderGridPane.setBaseBackGroundColor(effective.baseBg_);
        LadderGridPane.setBaseStrokeColor(effective.stroke_);
        LadderGridPane.setBaseStrokeWidth(effective.strokeWidth_);
        LadderGridPane.setContentsBackGroundColor(effective.contentsBg_);
        LadderGridPane.setContentsFontColor(effective.contentsFg_);
        LadderGridPane.setGridBorderColor(effective.gridBorder_);
        LadderGridPane.setEditBackGroundColor(effective.editBg_);
        LadderGridPane.setSelectBackGroundColor(effective.selectBg_);
        LadderGridPane.setSelectStrokeColor(effective.selectStroke_);
        LadderGridPane.setSelectStrokeWidth(effective.selectStrokeWidth_);
        LadderGridPane.setOnColor(effective.onColor_);
        LadderGridPane.setErrorBackGroundColor(effective.errorBg_);
        LadderGridPane.setErrorStrokeColor(effective.errorStroke_);
        LadderGridPane.setDifferenceInsertBackGroundColor(effective.diffInsert_);
        LadderGridPane.setDifferenceDeleteBackGroundColor(effective.diffDelete_);
        LadderGridPane.setDifferenceChangeBackGroundColor(effective.diffChange_);
        LadderGridPane.setBlockTextColor(effective.blockText_);
        LadderGridPane.setBlockCommentTextColor(effective.blockCommentText_);
    }
}
