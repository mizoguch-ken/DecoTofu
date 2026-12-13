/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableView;
import javafx.scene.image.Image;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import ken.mizoguch.console.Console;
import ken.mizoguch.console.ConsoleViewerWindow;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.webviewer.StageSettingsPlugin;

/**
 * Slim JavaFX FXML controller facade for the ladder designer window, delegating specialized UI
 * subsystems to package-private collaborators while retaining all {@code @FXML} injections and
 * public/package-private contracts.
 *
 * @author mizoguch-ken
 */
public class DesignLaddersController implements Initializable {

    public DesignLaddersController() {
    }

    @FXML
    VBox paneRoot;
    // menu
    @FXML
    MenuBar menuBar;
    // menu file
    @FXML
    Menu menuFile;
    @FXML
    MenuItem menuFileNew;
    @FXML
    MenuItem menuFileOpen;
    @FXML
    Menu menuFileOpenRecent;
    @FXML
    MenuItem menuFileRecentFile1;
    @FXML
    MenuItem menuFileRecentFile2;
    @FXML
    MenuItem menuFileRecentFile3;
    @FXML
    MenuItem menuFileRecentFile4;
    @FXML
    MenuItem menuFileRecentFile5;
    @FXML
    MenuItem menuFileRecentFile6;
    @FXML
    MenuItem menuFileRecentFile7;
    @FXML
    MenuItem menuFileRecentFile8;
    @FXML
    MenuItem menuFileRecentFile9;
    @FXML
    MenuItem menuFileRecentFile10;
    @FXML
    SeparatorMenuItem menuFileRecentSeparator;
    @FXML
    MenuItem menuFileRecentClear;
    @FXML
    MenuItem menuFileSave;
    @FXML
    MenuItem menuFileSaveAs;
    @FXML
    MenuItem menuFileExportPdf;
    @FXML
    MenuItem menuFileDifference;
    @FXML
    MenuItem menuFileClose;
    // menu edit
    @FXML
    Menu menuEdit;
    @FXML
    MenuItem menuEditUndo;
    @FXML
    MenuItem menuEditRedo;
    @FXML
    MenuItem menuEditCut;
    @FXML
    MenuItem menuEditCopy;
    @FXML
    MenuItem menuEditPaste;
    @FXML
    MenuItem menuEditDelete;
    @FXML
    MenuItem menuEditBlock;
    @FXML
    MenuItem menuEditInvertBlock;
    @FXML
    MenuItem menuEditCycleEdge;
    @FXML
    Menu menuEditWire;
    @FXML
    MenuItem menuEditWireLeft;
    @FXML
    MenuItem menuEditWireRight;
    @FXML
    MenuItem menuEditWireUp;
    @FXML
    MenuItem menuEditWireDown;
    @FXML
    MenuItem menuEditInsertRow;
    @FXML
    MenuItem menuEditDeleteRow;
    @FXML
    MenuItem menuEditInsertColumn;
    @FXML
    MenuItem menuEditDeleteColumn;
    @FXML
    MenuItem menuEditFindUsages;
    @FXML
    MenuItem menuEditFindAddress;
    @FXML
    MenuItem menuEditReplaceAddress;
    // menu command
    @FXML
    Menu menuCommand;
    // menu tab
    @FXML
    Menu menuTab;
    @FXML
    MenuItem menuTabNew;
    @FXML
    MenuItem menuTabDuplicate;
    @FXML
    MenuItem menuTabClose;
    @FXML
    MenuItem menuTabRename;
    @FXML
    MenuItem menuTabGridSize;
    @FXML
    MenuItem menuTabMoveLeft;
    @FXML
    MenuItem menuTabMoveRight;
    @FXML
    MenuItem menuTabPrevious;
    @FXML
    MenuItem menuTabNext;
    // menu view
    @FXML
    Menu menuView;
    @FXML
    CheckMenuItem menuViewToolbar;
    @FXML
    CheckMenuItem menuViewIoPanel;
    @FXML
    CheckMenuItem menuViewStatusBar;
    @FXML
    CheckMenuItem menuViewBlueprint;
    @FXML
    MenuItem menuViewZoomIn;
    @FXML
    MenuItem menuViewZoomOut;
    @FXML
    MenuItem menuViewZoomReset;
    @FXML
    MenuItem menuViewExpandAllIo;
    @FXML
    MenuItem menuViewCollapseAllIo;
    @FXML
    MenuItem menuViewClearFindResults;
    @FXML
    Menu menuViewTheme;
    @FXML
    RadioMenuItem menuViewThemeLight;
    @FXML
    RadioMenuItem menuViewThemeDark;
    @FXML
    Menu menuViewLanguage;
    @FXML
    RadioMenuItem menuViewLanguageAuto;
    @FXML
    RadioMenuItem menuViewLanguageEnglish;
    @FXML
    RadioMenuItem menuViewLanguageJapanese;
    @FXML
    MenuItem menuViewConsole;
    // menu tools
    @FXML
    Menu menuTools;
    @FXML
    MenuItem menuToolsConnect;
    @FXML
    MenuItem menuToolsRun;
    @FXML
    MenuItem menuToolsStop;
    @FXML
    MenuItem menuToolsStep;
    @FXML
    MenuItem menuToolsToggleValue;
    @FXML
    MenuItem menuToolsResetAllIo;
    @FXML
    MenuItem menuToolsResetCycleStats;
    @FXML
    MenuItem menuToolsDiagnostics;
    @FXML
    MenuItem menuToolsUnusedIo;
    @FXML
    MenuItem menuToolsSoemMonitor;
    @FXML
    MenuItem menuToolsIdealCycleTime;
    @FXML
    MenuItem menuToolsHistoryLimit;
    @FXML
    CheckMenuItem menuToolsScriptEnable;
    // menu help
    @FXML
    Menu menuHelp;
    @FXML
    MenuItem menuHelpShortcuts;
    @FXML
    MenuItem menuHelpCommands;
    @FXML
    MenuItem menuHelpLicenses;
    @FXML
    MenuItem menuHelpAbout;
    // toolbar
    @FXML
    ToolBar toolBar;
    @FXML
    Button btnToolNew;
    @FXML
    Button btnToolOpen;
    @FXML
    Button btnToolSave;
    @FXML
    Button btnToolUndo;
    @FXML
    Button btnToolRedo;
    @FXML
    Button btnToolConnect;
    @FXML
    Button btnToolRun;
    @FXML
    Button btnToolStop;
    @FXML
    Button btnToolStep;
    @FXML
    Button btnToolResetIo;
    @FXML
    ToggleButton btnToolBlueprint;
    @FXML
    Button btnToolZoomOut;
    @FXML
    Label lblToolZoom;
    @FXML
    Button btnToolZoomIn;
    @FXML
    Button btnToolZoomReset;
    @FXML
    Button btnToolTheme;
    @FXML
    Button btnToolConsole;
    // main
    @FXML
    SplitPane splitIoLadder;
    @FXML
    SplitPane splitIoIo;
    @FXML
    HBox boxIoHeader;
    @FXML
    Label lblIoPanelHeader;
    @FXML
    TextField txtIoFilter;
    @FXML
    StackPane ioViewStack;
    @FXML
    TreeTableView<LadderTreeTableIo> treeTableIo;
    @FXML
    TreeTableColumn<LadderTreeTableIo, String> treeTableIoAddress;
    @FXML
    TreeTableColumn<LadderTreeTableIo, String> treeTableIoComment;
    @FXML
    TreeTableColumn<LadderTreeTableIo, Double> treeTableIoValue;
    @FXML
    TableView<IoFilteredRow> tableIoFiltered;
    @FXML
    TableColumn<IoFilteredRow, String> tableIoFilteredScope;
    @FXML
    TableColumn<IoFilteredRow, String> tableIoFilteredAddress;
    @FXML
    TableColumn<IoFilteredRow, String> tableIoFilteredComment;
    @FXML
    TableColumn<IoFilteredRow, String> tableIoFilteredValue;
    @FXML
    HBox boxFindHeader;
    @FXML
    Label lblFindResultsHeader;
    @FXML
    Button btnClearFindResults;
    @FXML
    TableView<LadderTableIo> tableIo;
    @FXML
    TableColumn<LadderTableIo, String> tableIoName;
    @FXML
    TableColumn<LadderTableIo, String> tableIoAddress;
    @FXML
    TableColumn<LadderTableIo, String> tableIoBlock;
    @FXML
    TableColumn<LadderTableIo, String> tableIoPosition;
    @FXML
    StackPane paneLadderContainer;
    @FXML
    TabPane tabLadder;
    @FXML
    VBox boxCommandInput;
    @FXML
    Label lblCommandInputHint;
    @FXML
    TextField txtCommandInput;
    @FXML
    Button btnCommandInputScript;
    @FXML
    Button btnCommandInputOk;
    @FXML
    Button btnCommandInputCancel;
    // status
    @FXML
    HBox statusBar;
    @FXML
    Label lblStatus;
    @FXML
    Label lblStatusError;
    @FXML
    Button btnStatusErrorClear;
    @FXML
    Label lblCycleTime;
    @FXML
    Label lblMinCycleTime;
    @FXML
    Label lblMaxCycleTime;
    @FXML
    Label lblIdealCycleTime;

    static final class IoFilteredRow {

        final int groupIdx_;
        final StringProperty scope_;
        final StringProperty address_;
        final StringProperty comment_;
        final StringProperty value_;
        final LadderTreeTableIo sourceItem_;

        IoFilteredRow(int groupIdx, String scope, LadderTreeTableIo source) {
            groupIdx_ = groupIdx;
            scope_ = new SimpleStringProperty(scope);
            sourceItem_ = source;
            address_ = new SimpleStringProperty((source.getAddress() != null) ? source.getAddress() : "");
            comment_ = new SimpleStringProperty((source.getComment() != null) ? source.getComment() : "");
            value_ = new SimpleStringProperty(
                    LadderNumber.formatDisplay(source.getValue(), source.getDisplayRadix()));
        }
    }

    /**
     * stage settings
     */
    public class StageSettings {

        public StageSettings() {
        }

        private boolean stageMaximized;
        private double stageX = Double.NaN;
        private double stageY = Double.NaN;
        private double stageWidth, stageHeight, rootWidth, rootHeight, ioLadderDividerPositions, ioIoDividerPositions;

        public double getStageX() {
            return stageX;
        }

        public void setStageX(double value, boolean update) {
            if (update || isShowing_) {
                stageX = value;
                if (update && Double.isFinite(stageX)) {
                    if (Platform.isFxApplicationThread()) {
                        stage_.setX(stageX);
                    } else {
                        Platform.runLater(() -> stage_.setX(stageX));
                    }
                }
            }
        }

        public double getStageY() {
            return stageY;
        }

        public void setStageY(double value, boolean update) {
            if (update || isShowing_) {
                stageY = value;
                if (update && Double.isFinite(stageY)) {
                    if (Platform.isFxApplicationThread()) {
                        stage_.setY(stageY);
                    } else {
                        Platform.runLater(() -> stage_.setY(stageY));
                    }
                }
            }
        }

        public boolean isStageMaximized() {
            return stageMaximized;
        }

        public void setStageMaximized(boolean bln, boolean update) {
            if (update || isShowing_) {
                stageMaximized = bln;
                if (update) {
                    if (Platform.isFxApplicationThread()) {
                        stage_.setMaximized(stageMaximized);
                    } else {
                        Platform.runLater(() -> stage_.setMaximized(stageMaximized));
                    }
                }
            }
        }

        public double getStageWidth() {
            return stageWidth;
        }

        public void setStageWidth(double value, boolean update) {
            if (update || isShowing_) {
                stageWidth = value;
                if (update) {
                    if (Platform.isFxApplicationThread()) {
                        if (!stageMaximized) {
                            stage_.setWidth(stageWidth);
                        }
                    } else {
                        Platform.runLater(() -> {
                            if (!stageMaximized) {
                                stage_.setWidth(stageWidth);
                            }
                        });
                    }
                }
            }
        }

        public double getStageHeight() {
            return stageHeight;
        }

        public void setStageHeight(double value, boolean update) {
            if (update || isShowing_) {
                stageHeight = value;
                if (update) {
                    if (Platform.isFxApplicationThread()) {
                        if (!stageMaximized) {
                            stage_.setHeight(stageHeight);
                        }
                    } else {
                        Platform.runLater(() -> {
                            if (!stageMaximized) {
                                stage_.setHeight(stageHeight);
                            }
                        });
                    }
                }
            }
        }

        public double getRootWidth() {
            return rootWidth;
        }

        public void setRootWidth(double value, boolean update) {
            if (update || isShowing_) {
                rootWidth = value;
                if (update) {
                    if (Platform.isFxApplicationThread()) {
                        if (!stageMaximized) {
                            paneRoot.setPrefWidth(rootWidth);
                        }
                    } else {
                        Platform.runLater(() -> {
                            if (!stageMaximized) {
                                paneRoot.setPrefWidth(rootWidth);
                            }
                        });
                    }
                }
            }
        }

        public double getRootHeight() {
            return rootHeight;
        }

        public void setRootHeight(double value, boolean update) {
            if (update || isShowing_) {
                rootHeight = value;
                if (update) {
                    if (Platform.isFxApplicationThread()) {
                        if (!stageMaximized) {
                            paneRoot.setPrefHeight(rootHeight);
                        }
                    } else {
                        Platform.runLater(() -> {
                            if (!stageMaximized) {
                                paneRoot.setPrefHeight(rootHeight);
                            }
                        });
                    }
                }
            }
        }

        public double getIoLadderDividerPositions() {
            return ioLadderDividerPositions;
        }

        public void setIoLadderDividerPositions(double value, boolean update) {
            if (update || isShown_) {
                ioLadderDividerPositions = value;
                if (update) {
                    if (Platform.isFxApplicationThread()) {
                        if (!splitIoLadder.getDividers().isEmpty()) {
                            splitIoLadder.getDividers().get(0).setPosition(ioLadderDividerPositions);
                        }
                    } else {
                        Platform.runLater(() -> {
                            if (!splitIoLadder.getDividers().isEmpty()) {
                                splitIoLadder.getDividers().get(0).setPosition(ioLadderDividerPositions);
                            }
                        });
                    }
                }
            }
        }

        public double getIoIoDividerPositions() {
            return ioIoDividerPositions;
        }

        public void setIoIoDividerPositions(double value, boolean update) {
            if (update || isShown_) {
                ioIoDividerPositions = value;
                if (update) {
                    if (Platform.isFxApplicationThread()) {
                        splitIoIo.getDividers().get(0).setPosition(ioIoDividerPositions);
                    } else {
                        Platform.runLater(() -> splitIoIo.getDividers().get(0).setPosition(ioIoDividerPositions));
                    }
                }
            }
        }
    }

    private Stage stage_;
    private List<Image> icons_;
    StageSettings stageSettings_;
    private Ladders ladders_;
    private int historyGeneration_;
    private Path ladderPath_;

    /**
     * isShown_ is read by the ladder cycle thread while the JavaFX application
     * thread updates it on window show/hide, so it must be volatile.
     */
    volatile boolean isShown_;
    volatile boolean isShowing_;
    private StageSettingsPlugin stageSettingsPlugin_;
    private LadderTheme currentTheme_ = LadderTheme.LIGHT;
    private double zoomLevel_ = LadderSettingsStore.DEFAULT_ZOOM;
    private boolean toolbarVisible_ = true;
    private ContextMenu activeContextMenu_;
    private volatile Consumer<LadderTheme> themeChangeListener_;

    LadderBlueprintHostCoordinator blueprint_;
    LadderCommandInputController commandInput_;
    LadderIoPanelController ioPanel_;
    LadderStatusBarController statusBar_;
    LadderLocalizationBinder localization_;
    LadderUtilityDialogs dialogs_;
    private LadderDesignEventBinder eventBinder_;

    public void setHostServices(Soem soem, StageSettingsPlugin stageSettings) {
        stageSettingsPlugin_ = stageSettings;
        if (ladders_ != null) {
            ladders_.setHostSoem(soem);
        }
    }

    StageSettingsPlugin getStageSettingsPlugin() {
        return stageSettingsPlugin_;
    }

    List<Image> getIcons() {
        return icons_;
    }

    boolean isShown() {
        return isShown_;
    }

    public LadderTheme getCurrentTheme() {
        return currentTheme_;
    }

    void setCurrentThemeRaw(LadderTheme theme) {
        currentTheme_ = (theme != null) ? theme : LadderTheme.LIGHT;
    }

    public void setTheme(LadderTheme theme) {
        if ((theme == null) || (theme == currentTheme_)) {
            return;
        }
        Runnable apply = () -> {
            if (theme != currentTheme_) {
                applyTheme(theme);
            }
        };
        if (Platform.isFxApplicationThread()) {
            apply.run();
        } else {
            try {
                Platform.runLater(apply);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    public void setThemeChangeListener(Consumer<LadderTheme> listener) {
        themeChangeListener_ = listener;
    }

    public void setStatusChangeListener(Consumer<LadderStatus> listener) {
        statusBar_.setStatusChangeListener(listener);
    }

    public void showSoemMonitor(Stage owner) {
        SoemMonitorDialog.show((owner != null) ? owner : stage_, icons_, currentTheme_, ladders_);
    }

    public String getThemeStylesheetUrl() {
        return LadderTheme.resolveStylesheetUrl(currentTheme_);
    }

    LadderTheme getTheme() {
        return currentTheme_;
    }

    double getZoomLevel() {
        return zoomLevel_;
    }

    void setZoomLevelRaw(double zoom) {
        zoomLevel_ = zoom;
    }

    boolean isToolbarVisible() {
        return toolbarVisible_;
    }

    void setToolbarVisibleRaw(boolean visible) {
        toolbarVisible_ = visible;
    }

    void jumpToCellInActiveView(int tabIndex, int col, int row) {
        blueprint_.jumpToCellInActiveView(tabIndex, col, row);
    }

    boolean isBlueprintMode() {
        return blueprint_.isBlueprintMode();
    }

    LadderBlueprintPane getBlueprintPane() {
        return blueprint_.getBlueprintPane();
    }

    void setBlueprintMode(boolean enabled) {
        blueprint_.setBlueprintMode(enabled);
    }

    void scheduleBlueprintRebuild() {
        blueprint_.scheduleRebuild();
    }

    void focusCellIfBlueprint(int tabIndex, int col, int row) {
        blueprint_.focusCellIfBlueprint(tabIndex, col, row);
    }

    void refreshBlueprintLiveValues(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap, boolean active) {
        blueprint_.refreshLiveValues(ioMap, active);
    }

    void applyTheme(LadderTheme theme) {
        currentTheme_ = (theme != null) ? theme : LadderTheme.LIGHT;
        LadderTheme.applyToGridDefaults(currentTheme_);
        if ((stage_ != null) && (stage_.getScene() != null)) {
            LadderTheme.applyToScene(stage_.getScene(), currentTheme_);
        }
        if (tabLadder != null) {
            for (Tab tab : tabLadder.getTabs()) {
                if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane)) {
                    pane.refreshTheme();
                }
            }
        }
        if (menuViewThemeLight != null) {
            menuViewThemeLight.setSelected(currentTheme_ == LadderTheme.LIGHT);
        }
        if (menuViewThemeDark != null) {
            menuViewThemeDark.setSelected(currentTheme_ == LadderTheme.DARK);
        }
        if (btnToolTheme != null) {
            btnToolTheme.setText(I18n.get((currentTheme_ == LadderTheme.DARK)
                    ? "ladder.toolbar.themeLight"
                    : "ladder.toolbar.themeDark"));
        }
        String cssUrl = getThemeStylesheetUrl();
        ConsoleViewerWindow.applyStylesheet(cssUrl);
        SoemMonitorDialog.applyTheme(currentTheme_);
        dialogs_.applyThemeToActiveDiff(currentTheme_);
        blueprint_.applyTheme(currentTheme_);
        Consumer<LadderTheme> themeListener = themeChangeListener_;
        if (themeListener != null) {
            themeListener.accept(currentTheme_);
        }
    }

    void applyZoom(double zoom) {
        zoomLevel_ = LadderSettingsStore.clampZoom(zoom);
        if (tabLadder != null) {
            for (Tab tab : tabLadder.getTabs()) {
                if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane)) {
                    pane.applyZoom(zoomLevel_, sp);
                }
            }
        }
        blueprint_.applyZoom(zoomLevel_);
    }

    void setToolbarVisible(boolean visible) {
        toolbarVisible_ = visible;
        if (toolBar != null) {
            toolBar.setVisible(visible);
            toolBar.setManaged(visible);
        }
        if (menuViewToolbar != null) {
            menuViewToolbar.setSelected(visible);
        }
    }

    boolean openScriptEditorDialog(LadderPane pane, ScrollPane scrollPane, LadderGrid grid) {
        return dialogs_.openScriptEditorDialog(pane, scrollPane, grid);
    }

    void showManagedContextMenu(ContextMenu menu, Node anchor, double screenX, double screenY) {
        if (activeContextMenu_ != null) {
            activeContextMenu_.hide();
        }
        activeContextMenu_ = menu;
        if ((activeContextMenu_ != null) && !activeContextMenu_.getItems().isEmpty()) {
            activeContextMenu_.show(anchor, screenX, screenY);
        }
    }

    void showGridContextMenu(LadderPane pane, LadderGridPane gridPane, ScrollPane scrollPane,
            ContextMenuEvent event) {
        showManagedContextMenu(
                LadderContextMenuBuilder.buildGridContextMenu(this, ladders_, pane, gridPane, scrollPane),
                gridPane, event.getScreenX(), event.getScreenY());
    }

    void markPaneEdited(LadderPane pane) {
        if (pane == null) {
            return;
        }
        ladders_.setChanged(true);
        for (Tab t : tabLadder.getTabs()) {
            if ((t.getContent() instanceof ScrollPane sp) && (sp.getContent() == pane)) {
                t.setText(pane.getLadder().getName() + " *");
                break;
            }
        }
        ladders_.setTitle();
    }

    static boolean isInvertibleBlock(LadderBlock block) {
        if (block == null) {
            return false;
        }
        return switch (block) {
            case LOAD, LOAD_NOT, LOAD_RISING, LOAD_RISING_NOT, LOAD_FALLING, LOAD_FALLING_NOT,
                    PULSE_RISING, PULSE_FALLING, ALWAYS_ON, ALWAYS_OFF, CLOCK_100MS, CLOCK_1S,
                    OUT, OUT_NOT, OUT_RISING, OUT_RISING_NOT, OUT_FALLING, OUT_FALLING_NOT,
                    COMPARISON_EQUAL, COMPARISON_NOT_EQUAL, COMPARISON_LESS, COMPARISON_LESS_EQUAL,
                    COMPARISON_GREATER, COMPARISON_GREATER_EQUAL,
                    COMPARISON_IN_RANGE, COMPARISON_OUT_RANGE, COMPARISON_BIT_TEST,
                    COMPARISON_BIT_TEST_NOT,
                    SET, RESET, SR_LATCH, RS_LATCH, BIT_SET, BIT_RESET,
                    ZONE_SET, ZONE_RESET,
                    INCREMENT, DECREMENT, MINIMUM, MAXIMUM, ARRAY_MIN, ARRAY_MAX,
                    TO_BCD, FROM_BCD, TO_GRAY, FROM_GRAY, FLOOR, CEIL, TO_DEG, TO_RAD,
                    NAND_BITS, NOR_BITS,
                    ROTATE_LEFT, ROTATE_RIGHT, BIT_SHIFT_LEFT, BIT_SHIFT_RIGHT,
                    WORD_SHIFT_LEFT, WORD_SHIFT_RIGHT, DECODE, ENCODE,
                    FIFO_READ, LIFO_READ,
                    TIMER, TIMER_NOT, COUNTER, COUNTER_NOT,
                    MASTER_CONTROL, MASTER_CONTROL_RESET, JUMP, LABEL -> true;
            default -> false;
        };
    }

    static boolean isEdgeCyclableBlock(LadderBlock block) {
        if (block == null) {
            return false;
        }
        return switch (block) {
            case LOAD, LOAD_NOT, LOAD_RISING, LOAD_RISING_NOT, LOAD_FALLING, LOAD_FALLING_NOT,
                    OUT, OUT_NOT, OUT_RISING, OUT_RISING_NOT, OUT_FALLING, OUT_FALLING_NOT -> true;
            default -> false;
        };
    }

    static Long parseIdealCycleTime(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            long value = Long.parseLong(trimmed);
            return (value >= 0L) ? value : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    static Integer parseHistoryLimit(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            int value = Integer.parseInt(trimmed);
            return (value >= -1) ? value : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    static boolean matchesSearchQuery(LadderGrid grid, String normalizedQuery) {
        if ((grid == null) || (normalizedQuery == null) || normalizedQuery.isEmpty()) {
            return false;
        }
        LadderBlock block = grid.getBlock();
        if ((block == null) || (block == LadderBlock.CONTENTS)
                || (block == LadderBlock.EMPTY) || (block == LadderBlock.CONNECT_LINE)) {
            return false;
        }
        String address = grid.getAddress();
        if ((address != null) && address.toLowerCase(Locale.ROOT).contains(normalizedQuery)) {
            return true;
        }
        String comment = grid.getComment();
        if ((comment != null) && comment.toLowerCase(Locale.ROOT).contains(normalizedQuery)) {
            return true;
        }
        LadderGrid.BlockFunction[] functions = grid.getBlockFunctions();
        if (functions != null) {
            for (LadderGrid.BlockFunction fn : functions) {
                if ((fn != null) && !fn.isNumber()) {
                    String fnAddr = fn.getAddress();
                    if ((fnAddr != null) && fnAddr.toLowerCase(Locale.ROOT).contains(normalizedQuery)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    Tab selectedTab() {
        return tabLadder.getSelectionModel().getSelectedItem();
    }

    LadderPane selectedLadderPane() {
        Tab tab = selectedTab();
        if ((tab != null) && (tab.getContent() instanceof ScrollPane scrollPane)
                && (scrollPane.getContent() instanceof LadderPane pane)) {
            return pane;
        }
        return null;
    }

    void dispatchPaneKey(KeyCode code, boolean shift, boolean shortcut, boolean alt) {
        if (isCommandInputActive()) {
            return;
        }
        Tab tab = selectedTab();
        if ((tab != null) && (tab.getContent() instanceof ScrollPane scrollPane)
                && (scrollPane.getContent() instanceof LadderPane pane)) {
            boolean isMac = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
            boolean ctrlDown = shortcut && !isMac;
            boolean metaDown = shortcut && isMac;
            ladders_.onKeyPressed(pane,
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, ctrlDown, alt, metaDown),
                    scrollPane);
        }
    }

    void invertSelectedBlockInActivePane() {
        LadderPane pane = selectedLadderPane();
        if ((pane != null) && pane.invertSelectedBlock()) {
            markPaneEdited(pane);
            scheduleBlueprintRebuild();
        }
    }

    void insertColumnInActivePane(LadderPane pane, ScrollPane scrollPane, LadderGrid grid) {
        if ((pane == null) || ladders_.isCycling()) {
            return;
        }
        if (ladders_.getLadderCommand().ladderInsertColumn(pane, grid)) {
            if (grid != null) {
                LadderGrid next = pane.getLadder().findGrid(grid.getColumnIndex(), Math.max(1, grid.getRowIndex()));
                if (next != null) {
                    ladders_.getLadderCommand().blockChangeSelect(scrollPane, pane, next, false);
                }
            }
            markPaneEdited(pane);
            scheduleBlueprintRebuild();
        }
    }

    void deleteColumnInActivePane(LadderPane pane, ScrollPane scrollPane, LadderGrid grid) {
        if ((pane == null) || (grid == null) || ladders_.isCycling()) {
            return;
        }
        int col = grid.getColumnIndex();
        int row = Math.max(1, grid.getRowIndex());
        if (ladders_.getLadderCommand().ladderRemoveColumn(pane, grid)) {
            LadderGrid next = pane.getLadder().findGrid(col, row);
            if (next == null) {
                next = pane.getLadder().findGrid(Math.max(1, col - 1), row);
            }
            if (next != null) {
                ladders_.getLadderCommand().blockChangeSelect(scrollPane, pane, next, false);
            }
            markPaneEdited(pane);
            scheduleBlueprintRebuild();
        }
    }

    void openReplaceAddressDialog(String initialFind) {
        dialogs_.openReplaceAddressDialog(initialFind);
    }

    void setAllIoExpanded(boolean expanded) {
        ioPanel_.setAllIoExpanded(expanded);
    }

    void jumpToTableIo(LadderTableIo tblIo) {
        ioPanel_.jumpToTableIo(tblIo);
    }

    void promptTabGridSize(LadderPane pane) {
        dialogs_.promptTabGridSize(pane);
    }

    void refreshIoFilter() {
        ioPanel_.refreshIoFilter();
    }

    void refreshFilteredIoIfNonBlank() {
        ioPanel_.refreshFilteredIfNonBlank();
    }

    void syncTreeTableIoValues(CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            boolean expandedOnly) {
        ioPanel_.syncTreeTableIoValues(ioMap, expandedOnly);
    }

    boolean isCommandInputActive() {
        return commandInput_.isCommandInputActive();
    }

    boolean showCommandInput(LadderPane pane, ScrollPane scrollPane, String initialText,
            boolean selectAll, String customHint) {
        return commandInput_.showCommandInput(pane, scrollPane, initialText, selectAll, customHint, null);
    }

    boolean showCommandInput(LadderPane pane, ScrollPane scrollPane, String initialText,
            boolean selectAll, String customHint, Node customAnchorNode) {
        return commandInput_.showCommandInput(pane, scrollPane, initialText, selectAll, customHint, customAnchorNode);
    }

    void closeCommandInput(boolean restoreFocus) {
        commandInput_.closeCommandInput(restoreFocus);
    }

    void setIoPanelVisible(boolean visible) {
        ioPanel_.setIoPanelVisible(visible);
    }

    void setStatusBarVisible(boolean visible) {
        statusBar.setVisible(visible);
        statusBar.setManaged(visible);
        if (menuViewStatusBar != null) {
            menuViewStatusBar.setSelected(visible);
        }
    }

    boolean canToggleSelectedBlockValue() {
        return ioPanel_.canToggleSelectedBlockValue();
    }

    void toggleSelectedBlockValue() {
        ioPanel_.toggleSelectedBlockValue();
    }

    boolean findSelectedTreeTableIo() {
        return ioPanel_.findSelectedTreeTableIo();
    }

    private void runInitDesign() {
        if (Platform.isFxApplicationThread()) {
            initDesign();
        } else {
            Platform.runLater(this::initDesign);
        }
    }

    private void initDesign() {
        setToolbarVisible(toolbarVisible_);
        menuViewIoPanel.setSelected(splitIoLadder.getItems().contains(splitIoIo));
        menuViewStatusBar.setSelected(statusBar.isVisible());
        blueprint_.initBlueprintPane();
        setBlueprintMode(isBlueprintMode());
        menuToolsStop.setDisable(true);
        if (btnToolStop != null) {
            btnToolStop.setDisable(true);
        }
        menuToolsScriptEnable.setSelected(ladders_.isScriptEnable());
        treeTableIo.setCache(true);
        tableIo.setCache(true);
        statusBar_.initStatusControls();
        applyTheme(currentTheme_);
        applyZoom(zoomLevel_);
        localization_.refreshLocalizedUi();
    }

    void updateStatus(LadderStatusTracker.Snapshot snapshot) {
        statusBar_.updateStatus(snapshot);
    }

    public Ladders getLadders() {
        return ladders_;
    }

    public TabPane getTabLadder() {
        return tabLadder;
    }

    public TreeTableView<LadderTreeTableIo> getTreeTableIo() {
        return treeTableIo;
    }

    public TableView<LadderTableIo> getTableIo() {
        return tableIo;
    }

    public void setHistoryGeneration(int historyGeneration) {
        historyGeneration_ = historyGeneration;
    }

    public void setIdealCycleTime(long idealCycleTime) {
        statusBar_.setIdealCycleTime(idealCycleTime);
    }

    public void runViewRunning(boolean bln) {
        statusBar_.runViewRunning(bln);
    }

    public void setMinCycleTime(long minCycleTime) {
        statusBar_.setMinCycleTime(minCycleTime);
    }

    public void setMaxCycleTime(long maxCycleTime) {
        statusBar_.setMaxCycleTime(maxCycleTime);
    }

    void resetCycleTimeDisplay() {
        statusBar_.resetCycleTimeDisplay();
    }

    void refreshLadder() {
        statusBar_.refreshLadder();
    }

    public void refreshLadder(long cumulativeCycleTime, long cumulativeCycleTimeCount) {
        statusBar_.refreshLadder(cumulativeCycleTime, cumulativeCycleTimeCount);
    }

    public void addRecentFile(String filename) {
        dialogs_.addRecentFile(filename);
    }

    public Stage getStage() {
        return stage_;
    }

    public void startUp(Stage stage, List<Image> icons, Path currentPath) {
        stage_ = stage;
        icons_ = icons;

        ladderPath_ = currentPath.resolve("ladder");
        if (!Files.exists(ladderPath_)) {
            try {
                Files.createDirectories(ladderPath_);
            } catch (IOException ex) {
                Console.writeStackTrace(DesignLaddersController.class.getName(), ex);
            }
        }

        dialogs_.initProperties();
        dialogs_.loadProperties(ladderPath_.resolve("properties.xml"));

        eventBinder_.bindEvents();
        runInitDesign();
        dialogs_.runViewRecentFile();

        ladders_.startUp(stage_, icons_, ladderPath_);
        ladders_.setHistoryGeneration(historyGeneration_);
        ladders_.setIdealCycleTime(statusBar_.getIdealCycleTime());
    }

    public boolean cleanUp() {
        var response = ladders_.fileSavedCheck();
        if (response == javafx.scene.control.ButtonType.YES) {
            if (ladders_.fileSave()) {
                addRecentFile(ladders_.getFilePath().toString());
            } else {
                return false;
            }
        } else if ((response == javafx.scene.control.ButtonType.CANCEL)
                || (response == javafx.scene.control.ButtonType.CLOSE)) {
            return false;
        }

        if (ladderPath_ != null) {
            dialogs_.saveProperties(ladderPath_.resolve("properties.xml"));
        }

        localization_.cleanup();
        themeChangeListener_ = null;
        statusBar_.clearStatusChangeListener();
        ConsoleViewerWindow.closeIfShowing();
        SoemMonitorDialog.closeIfShowing();
        LadderIoToolsDialogs.closeDiagnosticsIfShowing();
        ladders_.cleanUp();

        return true;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        stage_ = null;
        icons_ = null;
        stageSettings_ = new StageSettings();
        ladders_ = new Ladders(this);
        historyGeneration_ = -1;
        ladderPath_ = null;
        isShowing_ = false;
        isShown_ = false;

        blueprint_ = new LadderBlueprintHostCoordinator(this, paneLadderContainer, tabLadder, boxCommandInput,
                menuViewBlueprint, btnToolBlueprint, lblToolZoom);
        blueprint_.reset();
        commandInput_ = new LadderCommandInputController(this, menuCommand, paneLadderContainer, tabLadder, treeTableIo,
                boxCommandInput, lblCommandInputHint, txtCommandInput, btnCommandInputScript,
                btnCommandInputOk, btnCommandInputCancel);
        ioPanel_ = new LadderIoPanelController(this, stageSettings_, splitIoLadder, splitIoIo, menuViewIoPanel,
                tabLadder, txtIoFilter, treeTableIo, treeTableIoAddress, treeTableIoComment, treeTableIoValue,
                tableIoFiltered, tableIoFilteredScope, tableIoFilteredAddress, tableIoFilteredComment,
                tableIoFilteredValue, btnClearFindResults, tableIo, tableIoName, tableIoAddress,
                tableIoBlock, tableIoPosition);
        statusBar_ = new LadderStatusBarController(this, tabLadder, treeTableIo, lblStatus, lblStatusError,
                btnStatusErrorClear, lblCycleTime, lblMinCycleTime, lblMaxCycleTime, lblIdealCycleTime,
                menuTabClose, menuTabMoveLeft, menuTabMoveRight, menuToolsRun, menuToolsStop, menuToolsStep,
                btnToolRun, btnToolStop, btnToolStep, btnToolUndo, btnToolRedo);
        statusBar_.reset();
        localization_ = new LadderLocalizationBinder(this);
        localization_.reset();
        dialogs_ = new LadderUtilityDialogs(this);
        dialogs_.setRecentFileMenus(List.of(menuFileRecentFile1, menuFileRecentFile2, menuFileRecentFile3,
                menuFileRecentFile4, menuFileRecentFile5, menuFileRecentFile6, menuFileRecentFile7,
                menuFileRecentFile8, menuFileRecentFile9, menuFileRecentFile10));
        eventBinder_ = new LadderDesignEventBinder(this);
    }
}
