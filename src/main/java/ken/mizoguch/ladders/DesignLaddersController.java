/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableRow;
import javafx.scene.control.TreeTableView;
import javafx.scene.control.cell.TextFieldTreeTableCell;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.WindowEvent;
import ken.mizoguch.console.Console;
import ken.mizoguch.console.ConsoleViewerWindow;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.Soem;
import ken.mizoguch.webviewer.StageSettingsPlugin;

/**
 *
 * @author mizoguch-ken
 */
public class DesignLaddersController implements Initializable {

    public DesignLaddersController() {
    }

    @FXML
    private VBox paneRoot;
    // menu
    @FXML
    private MenuBar menuBar;
    // menu file
    @FXML
    private Menu menuFile;
    @FXML
    private MenuItem menuFileNew;
    @FXML
    private MenuItem menuFileOpen;
    @FXML
    private Menu menuFileOpenRecent;
    @FXML
    private MenuItem menuFileRecentFile1;
    @FXML
    private MenuItem menuFileRecentFile2;
    @FXML
    private MenuItem menuFileRecentFile3;
    @FXML
    private MenuItem menuFileRecentFile4;
    @FXML
    private MenuItem menuFileRecentFile5;
    @FXML
    private MenuItem menuFileRecentFile6;
    @FXML
    private MenuItem menuFileRecentFile7;
    @FXML
    private MenuItem menuFileRecentFile8;
    @FXML
    private MenuItem menuFileRecentFile9;
    @FXML
    private MenuItem menuFileRecentFile10;
    @FXML
    private SeparatorMenuItem menuFileRecentSeparator;
    @FXML
    private MenuItem menuFileRecentClear;
    @FXML
    private MenuItem menuFileSave;
    @FXML
    private MenuItem menuFileSaveAs;
    @FXML
    private MenuItem menuFileExportPdf;
    @FXML
    private MenuItem menuFileDifference;
    @FXML
    private MenuItem menuFileClose;
    // menu edit
    @FXML
    private Menu menuEdit;
    @FXML
    private MenuItem menuEditUndo;
    @FXML
    private MenuItem menuEditRedo;
    @FXML
    private MenuItem menuEditCut;
    @FXML
    private MenuItem menuEditCopy;
    @FXML
    private MenuItem menuEditPaste;
    @FXML
    private MenuItem menuEditDelete;
    @FXML
    private MenuItem menuEditBlock;
    @FXML
    private MenuItem menuEditInvertBlock;
    @FXML
    private MenuItem menuEditCycleEdge;
    @FXML
    private Menu menuEditWire;
    @FXML
    private MenuItem menuEditWireLeft;
    @FXML
    private MenuItem menuEditWireRight;
    @FXML
    private MenuItem menuEditWireUp;
    @FXML
    private MenuItem menuEditWireDown;
    @FXML
    private MenuItem menuEditInsertRow;
    @FXML
    private MenuItem menuEditDeleteRow;
    @FXML
    private MenuItem menuEditInsertColumn;
    @FXML
    private MenuItem menuEditDeleteColumn;
    @FXML
    private MenuItem menuEditFindUsages;
    @FXML
    private MenuItem menuEditFindAddress;
    @FXML
    private MenuItem menuEditReplaceAddress;
    // menu command
    @FXML
    private Menu menuCommand;
    // menu tab
    @FXML
    private Menu menuTab;
    @FXML
    private MenuItem menuTabNew;
    @FXML
    private MenuItem menuTabDuplicate;
    @FXML
    private MenuItem menuTabClose;
    @FXML
    private MenuItem menuTabRename;
    @FXML
    private MenuItem menuTabGridSize;
    @FXML
    private MenuItem menuTabMoveLeft;
    @FXML
    private MenuItem menuTabMoveRight;
    @FXML
    private MenuItem menuTabPrevious;
    @FXML
    private MenuItem menuTabNext;
    // menu view
    @FXML
    private Menu menuView;
    @FXML
    private CheckMenuItem menuViewToolbar;
    @FXML
    private CheckMenuItem menuViewIoPanel;
    @FXML
    private CheckMenuItem menuViewStatusBar;
    @FXML
    private CheckMenuItem menuViewBlueprint;
    @FXML
    private MenuItem menuViewZoomIn;
    @FXML
    private MenuItem menuViewZoomOut;
    @FXML
    private MenuItem menuViewZoomReset;
    @FXML
    private MenuItem menuViewExpandAllIo;
    @FXML
    private MenuItem menuViewCollapseAllIo;
    @FXML
    private MenuItem menuViewClearFindResults;
    @FXML
    private Menu menuViewTheme;
    @FXML
    private RadioMenuItem menuViewThemeLight;
    @FXML
    private RadioMenuItem menuViewThemeDark;
    @FXML
    private Menu menuViewLanguage;
    @FXML
    private RadioMenuItem menuViewLanguageAuto;
    @FXML
    private RadioMenuItem menuViewLanguageEnglish;
    @FXML
    private RadioMenuItem menuViewLanguageJapanese;
    @FXML
    private MenuItem menuViewConsole;
    // menu tools
    @FXML
    private Menu menuTools;
    @FXML
    private MenuItem menuToolsConnect;
    @FXML
    private MenuItem menuToolsRun;
    @FXML
    private MenuItem menuToolsStop;
    @FXML
    private MenuItem menuToolsStep;
    @FXML
    private MenuItem menuToolsToggleValue;
    @FXML
    private MenuItem menuToolsResetAllIo;
    @FXML
    private MenuItem menuToolsResetCycleStats;
    @FXML
    private MenuItem menuToolsDiagnostics;
    @FXML
    private MenuItem menuToolsUnusedIo;
    @FXML
    private MenuItem menuToolsSoemMonitor;
    @FXML
    private MenuItem menuToolsIdealCycleTime;
    @FXML
    private MenuItem menuToolsHistoryLimit;
    @FXML
    private CheckMenuItem menuToolsScriptEnable;
    // menu help
    @FXML
    private Menu menuHelp;
    @FXML
    private MenuItem menuHelpShortcuts;
    @FXML
    private MenuItem menuHelpCommands;
    @FXML
    private MenuItem menuHelpLicenses;
    @FXML
    private MenuItem menuHelpAbout;
    // toolbar
    @FXML
    private ToolBar toolBar;
    @FXML
    private Button btnToolNew;
    @FXML
    private Button btnToolOpen;
    @FXML
    private Button btnToolSave;
    @FXML
    private Button btnToolUndo;
    @FXML
    private Button btnToolRedo;
    @FXML
    private Button btnToolConnect;
    @FXML
    private Button btnToolRun;
    @FXML
    private Button btnToolStop;
    @FXML
    private Button btnToolStep;
    @FXML
    private Button btnToolResetIo;
    @FXML
    private ToggleButton btnToolBlueprint;
    @FXML
    private Button btnToolZoomOut;
    @FXML
    private Label lblToolZoom;
    @FXML
    private Button btnToolZoomIn;
    @FXML
    private Button btnToolZoomReset;
    @FXML
    private Button btnToolTheme;
    @FXML
    private Button btnToolConsole;
    // main
    @FXML
    private SplitPane splitIoLadder;
    @FXML
    private SplitPane splitIoIo;
    @FXML
    private HBox boxIoHeader;
    @FXML
    private Label lblIoPanelHeader;
    @FXML
    private TextField txtIoFilter;
    @FXML
    private StackPane ioViewStack;
    @FXML
    private TreeTableView<LadderTreeTableIo> treeTableIo;
    @FXML
    private TreeTableColumn<LadderTreeTableIo, String> treeTableIoAddress;
    @FXML
    private TreeTableColumn<LadderTreeTableIo, String> treeTableIoComment;
    @FXML
    private TreeTableColumn<LadderTreeTableIo, Double> treeTableIoValue;
    @FXML
    private TableView<IoFilteredRow> tableIoFiltered;
    @FXML
    private TableColumn<IoFilteredRow, String> tableIoFilteredScope;
    @FXML
    private TableColumn<IoFilteredRow, String> tableIoFilteredAddress;
    @FXML
    private TableColumn<IoFilteredRow, String> tableIoFilteredComment;
    @FXML
    private TableColumn<IoFilteredRow, String> tableIoFilteredValue;
    @FXML
    private HBox boxFindHeader;
    @FXML
    private Label lblFindResultsHeader;
    @FXML
    private Button btnClearFindResults;
    @FXML
    private TableView<LadderTableIo> tableIo;
    @FXML
    private TableColumn<LadderTableIo, String> tableIoName;
    @FXML
    private TableColumn<LadderTableIo, String> tableIoAddress;
    @FXML
    private TableColumn<LadderTableIo, String> tableIoBlock;
    @FXML
    private TableColumn<LadderTableIo, String> tableIoPosition;
    @FXML
    private StackPane paneLadderContainer;
    @FXML
    private TabPane tabLadder;
    @FXML
    private VBox boxCommandInput;
    @FXML
    private Label lblCommandInputHint;
    @FXML
    private TextField txtCommandInput;
    @FXML
    private Button btnCommandInputScript;
    @FXML
    private Button btnCommandInputOk;
    @FXML
    private Button btnCommandInputCancel;
    // status
    @FXML
    private HBox statusBar;
    @FXML
    private Label lblStatus;
    @FXML
    private Label lblStatusError;
    @FXML
    private Button btnStatusErrorClear;
    @FXML
    private Label lblCycleTime;
    @FXML
    private Label lblMinCycleTime;
    @FXML
    private Label lblMaxCycleTime;
    @FXML
    private Label lblIdealCycleTime;

    static final class IoFilteredRow {

        private final int groupIdx_;
        private final StringProperty scope_;
        private final StringProperty address_;
        private final StringProperty comment_;
        private final StringProperty value_;
        private final LadderTreeTableIo sourceItem_;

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

        /**
         *
         * @return
         */
        public boolean isStageMaximized() {
            return stageMaximized;
        }

        /**
         *
         * @param bln
         * @param update
         */
        public void setStageMaximized(boolean bln, boolean update) {
            if (update || isShowing_) {
                stageMaximized = bln;
                if (update) {
                    if (Platform.isFxApplicationThread()) {
                        stage_.setMaximized(stageMaximized);
                    } else {
                        Platform.runLater(() -> {
                            stage_.setMaximized(stageMaximized);
                        });
                    }
                }
            }
        }

        /**
         *
         * @return
         */
        public double getStageWidth() {
            return stageWidth;
        }

        /**
         *
         * @param value
         * @param update
         */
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

        /**
         *
         * @return
         */
        public double getStageHeight() {
            return stageHeight;
        }

        /**
         *
         * @param value
         * @param update
         */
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

        /**
         *
         * @return
         */
        public double getRootWidth() {
            return rootWidth;
        }

        /**
         *
         * @param value
         * @param update
         */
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

        /**
         *
         * @return
         */
        public double getRootHeight() {
            return rootHeight;
        }

        /**
         *
         * @param value
         * @param update
         */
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

        /**
         *
         * @return
         */
        public double getIoLadderDividerPositions() {
            return ioLadderDividerPositions;
        }

        /**
         *
         * @param value
         * @param update
         */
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

        /**
         *
         * @return
         */
        public double getIoIoDividerPositions() {
            return ioIoDividerPositions;
        }

        /**
         *
         * @param value
         * @param update
         */
        public void setIoIoDividerPositions(double value, boolean update) {
            if (update || isShown_) {
                ioIoDividerPositions = value;
                if (update) {
                    if (Platform.isFxApplicationThread()) {
                        splitIoIo.getDividers().get(0).setPosition(ioIoDividerPositions);
                    } else {
                        Platform.runLater(() -> {
                            splitIoIo.getDividers().get(0).setPosition(ioIoDividerPositions);
                        });
                    }
                }
            }
        }
    }

    private Stage stage_;
    private List<Image> icons_;
    private StageSettings stageSettings_;
    private List<MenuItem> recentFileMenus_;
    private ChangeListener<Number> ioLadderDividerListener_;

    private Ladders ladders_;
    private int historyGeneration_;
    private long idealCycleTime_;
    private Path ladderPath_;

    private CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap_;

    /**
     * isShown_ is read by the ladder cycle thread while the JavaFX application
     * thread updates it on window show/hide, so it must be volatile.
     */
    private volatile boolean isShown_;
    private final AtomicBoolean refreshPending_ = new AtomicBoolean(false);
    private boolean isShowing_;
    private Tab commandInputTab_;
    private LadderPane commandInputPane_;
    private ScrollPane commandInputScrollPane_;
    private LadderGrid commandInputGrid_;
    private LadderGridPane commandInputGridPane_;
    private List<MenuItem> contactCommandItems_;
    private List<MenuItem> outputCommandItems_;
    private Map<LadderCommandCatalog.Category, Menu> commandCategoryMenus_;
    private ToggleGroup languageToggleGroup_;
    private Consumer<Locale> languageListener_;
    private long lastCycleTimeAvg_;
    private long lastMinCycleTime_;
    private long lastMaxCycleTime_;
    private long lastIdealCycleTime_;
    private boolean hasCycleTime_;
    private boolean hasMinCycleTime_;
    private boolean hasMaxCycleTime_;
    private boolean hasIdealCycleTime_;
    private volatile LadderStatusTracker.Snapshot lastStatusSnapshot_ = new LadderStatusTracker.Snapshot(
            LadderStatus.STOPPED, null, List.of(), 0);
    private Tooltip statusErrorTooltip_;
    private Tooltip statusErrorClearTooltip_;
    private StageSettingsPlugin stageSettingsPlugin_;
    private ToggleGroup themeToggleGroup_;
    private LadderTheme currentTheme_ = LadderTheme.LIGHT;
    private double zoomLevel_ = LadderSettingsStore.DEFAULT_ZOOM;
    private boolean toolbarVisible_ = true;
    private DesignLaddersDifferenceController activeDiffController_;
    private LadderPdfOptions lastPdfOptions_ = LadderPdfOptions.DEFAULT;
    private ContextMenu activeContextMenu_;
    private LadderBlueprintPane blueprintPane_;
    private boolean blueprintMode_ = false;
    private Node commandInputAnchorNode_ = null;
    private final AtomicBoolean blueprintRebuildPending_ = new AtomicBoolean(false);
    private volatile Consumer<LadderTheme> themeChangeListener_;
    private volatile Consumer<LadderStatus> statusChangeListener_;

    public void setHostServices(Soem soem, StageSettingsPlugin stageSettings) {
        stageSettingsPlugin_ = stageSettings;
        if (ladders_ != null) {
            ladders_.setHostSoem(soem);
        }
    }

    public LadderTheme getCurrentTheme() {
        return currentTheme_;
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
        statusChangeListener_ = listener;
        if (listener != null) {
            LadderStatusTracker.Snapshot snapshot = lastStatusSnapshot_;
            LadderStatus current = ((snapshot != null) && (snapshot.status() != null))
                    ? snapshot.status()
                    : LadderStatus.STOPPED;
            listener.accept(current);
        }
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

    private void initBlueprintPane() {
        if ((blueprintPane_ != null) || (paneLadderContainer == null)) {
            return;
        }
        blueprintPane_ = new LadderBlueprintPane(createBlueprintHost());
        blueprintPane_.setVisible(false);
        blueprintPane_.setManaged(false);
        blueprintPane_.applyTheme(currentTheme_);
        int insertIdx = paneLadderContainer.getChildren().indexOf(tabLadder);
        if (insertIdx >= 0) {
            paneLadderContainer.getChildren().add(insertIdx + 1, blueprintPane_);
        } else {
            paneLadderContainer.getChildren().add(0, blueprintPane_);
        }
        if (boxCommandInput != null) {
            boxCommandInput.toFront();
        }
    }

    private LadderBlueprintPane.BlueprintHost createBlueprintHost() {
        return new LadderBlueprintPane.BlueprintHost() {
            @Override
            public Ladders getLadders() {
                return ladders_;
            }

            @Override
            public List<LadderPane> getAllLadderPanes() {
                List<LadderPane> panes = new ArrayList<>();
                if (tabLadder != null) {
                    for (Tab tab : tabLadder.getTabs()) {
                        if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane lp)) {
                            panes.add(lp);
                        }
                    }
                }
                return panes;
            }

            @Override
            public int getActiveTabIndex() {
                return (tabLadder != null) ? tabLadder.getSelectionModel().getSelectedIndex() : -1;
            }

            @Override
            public CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> getIoMap() {
                return (ladders_ != null) ? ladders_.getIoMap() : new CopyOnWriteArrayList<>();
            }

            @Override
            public CopyOnWriteArrayList<ConcurrentHashMap<String, String>> getCommentMap() {
                return (ladders_ != null) ? ladders_.getCommentMap() : new CopyOnWriteArrayList<>();
            }

            @Override
            public boolean isCycling() {
                return (ladders_ != null) && ladders_.isCycling();
            }

            @Override
            public int getDisplayRadix(int ladderIdx, String address) {
                return (ladders_ != null) ? ladders_.getDisplayRadix(ladderIdx, address) : LadderNumber.RADIX_DECIMAL;
            }

            @Override
            public void onSelectTab(int tabIndex) {
                if ((tabLadder != null) && (tabIndex >= 0) && (tabIndex < tabLadder.getTabs().size())) {
                    tabLadder.getSelectionModel().select(tabIndex);
                }
            }

            @Override
            public void onCreateNewTab() {
                if (ladders_ != null) {
                    ladders_.ladderNewTab();
                }
            }

            @Override
            public void onSelectCell(int tabIndex, int col, int row) {
                selectGridInTab(tabIndex, col, row, false);
            }

            @Override
            public void onEditCell(int tabIndex, int col, int row, Node anchorNode,
                    String initialTextOverride, boolean selectAll) {
                if ((tabLadder == null) || (tabIndex < 0) || (tabIndex >= tabLadder.getTabs().size())) {
                    return;
                }
                Tab tab = tabLadder.getTabs().get(tabIndex);
                if (!((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane))) {
                    return;
                }
                LadderGrid grid = pane.getLadder().findGrid(col, row);
                if (grid == null) {
                    return;
                }
                tabLadder.getSelectionModel().select(tabIndex);
                ladders_.getLadderCommand().blockChangeSelect(sp, pane, grid, false);
                if (grid.getBlock() == LadderBlock.SCRIPT) {
                    openScriptEditorDialog(pane, sp, grid);
                    scheduleBlueprintRebuild();
                } else {
                    String initial = (initialTextOverride != null)
                            ? initialTextOverride
                            : LadderPane.formatGridCommand(grid);
                    showCommandInput(pane, sp, initial, selectAll, null, anchorNode);
                }
            }

            @Override
            public void onInvertCell(int tabIndex, int col, int row) {
                if (selectGridInTab(tabIndex, col, row, true)) {
                    invertSelectedBlockInActivePane();
                    scheduleBlueprintRebuild();
                }
            }

            @Override
            public void onCycleEdgeCell(int tabIndex, int col, int row) {
                if (selectGridInTab(tabIndex, col, row, true)) {
                    dispatchPaneKey(KeyCode.SLASH, false, true, false);
                    scheduleBlueprintRebuild();
                }
            }

            @Override
            public void onToggleValue(int tabIndex, int col, int row) {
                if (selectGridInTab(tabIndex, col, row, true)) {
                    toggleSelectedBlockValue();
                    refreshLadder();
                }
            }

            @Override
            public void onFindUsages(int tabIndex, int col, int row) {
                if (selectGridInTab(tabIndex, col, row, true)) {
                    dispatchPaneKey(KeyCode.F, false, true, false);
                }
            }

            @Override
            public void onJumpToLadderView(int tabIndex, int col, int row) {
                setBlueprintMode(false);
                selectGridInTab(tabIndex, col, row, true);
            }

            @Override
            public void onMutated(LadderPane pane) {
                markPaneEdited(pane);
                refreshIoFilter();
            }

            @Override
            public void onStatusFeedback(String message, boolean error) {
                if (error && (message != null) && !message.isEmpty() && (ladders_ != null)) {
                    ladders_.reportError(message);
                }
            }

            @Override
            public void onZoomChanged(double zoom) {
                if (lblToolZoom != null) {
                    lblToolZoom.setText(Math.round(zoom * 100.0) + "%");
                }
            }
        };
    }

    private boolean selectGridInTab(int tabIndex, int col, int row, boolean switchTab) {
        if ((tabLadder == null) || (ladders_ == null)
                || (tabIndex < 0) || (tabIndex >= tabLadder.getTabs().size())) {
            return false;
        }
        Tab tab = tabLadder.getTabs().get(tabIndex);
        if (!((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane))) {
            return false;
        }
        LadderGrid grid = pane.getLadder().findGrid(col, row);
        if (grid == null) {
            return false;
        }
        if (switchTab && (tabLadder.getSelectionModel().getSelectedIndex() != tabIndex)) {
            tabLadder.getSelectionModel().select(tabIndex);
        }
        ladders_.getLadderCommand().blockChangeSelect(sp, pane, grid, false);
        return true;
    }

    void jumpToCellInActiveView(int tabIndex, int col, int row) {
        if (!selectGridInTab(tabIndex, col, row, true)) {
            return;
        }
        if (blueprintMode_ && (blueprintPane_ != null)) {
            blueprintPane_.focusCell(tabIndex, col, row);
        } else if (stage_ != null) {
            stage_.requestFocus();
        }
    }

    boolean isBlueprintMode() {
        return blueprintMode_;
    }

    LadderBlueprintPane getBlueprintPane() {
        return blueprintPane_;
    }

    void setBlueprintMode(boolean enabled) {
        initBlueprintPane();
        closeCommandInput(false);
        blueprintMode_ = enabled;
        if (menuViewBlueprint != null) {
            menuViewBlueprint.setSelected(enabled);
        }
        if (btnToolBlueprint != null) {
            btnToolBlueprint.setSelected(enabled);
        }
        if (tabLadder != null) {
            tabLadder.setVisible(!enabled);
            tabLadder.setManaged(!enabled);
        }
        if (blueprintPane_ != null) {
            blueprintPane_.setVisible(enabled);
            blueprintPane_.setManaged(enabled);
        }
        if (boxCommandInput != null) {
            boxCommandInput.toFront();
        }
        if (enabled && (blueprintPane_ != null)) {
            blueprintPane_.applyTheme(currentTheme_);
            blueprintPane_.rebuildGraph(true);
            LadderPane pane = selectedLadderPane();
            if ((pane != null) && !pane.getPreviousGrids().isEmpty()) {
                LadderGrid sel = pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1);
                blueprintPane_.selectCellWithoutMove(
                        tabLadder.getSelectionModel().getSelectedIndex(),
                        sel.getColumnIndex(),
                        sel.getRowIndex());
            }
            if (lblToolZoom != null) {
                lblToolZoom.setText(Math.round(blueprintPane_.getZoom() * 100.0) + "%");
            }
            blueprintPane_.requestFocus();
        } else if (!enabled) {
            if (lblToolZoom != null) {
                lblToolZoom.setText(Math.round(zoomLevel_ * 100.0) + "%");
            }
            if (tabLadder != null) {
                tabLadder.requestFocus();
            }
        }
    }

    void scheduleBlueprintRebuild() {
        if (!blueprintMode_ || (blueprintPane_ == null)) {
            return;
        }
        if (blueprintRebuildPending_.compareAndSet(false, true)) {
            Platform.runLater(() -> {
                blueprintRebuildPending_.set(false);
                if (blueprintMode_ && (blueprintPane_ != null)) {
                    blueprintPane_.rebuildGraph(true);
                }
            });
        }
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
        if (activeDiffController_ != null) {
            activeDiffController_.applyTheme(currentTheme_);
        }
        if (blueprintPane_ != null) {
            blueprintPane_.applyTheme(currentTheme_);
        }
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
        if (blueprintMode_ && (blueprintPane_ != null)) {
            blueprintPane_.setZoom(zoomLevel_);
            if (lblToolZoom != null) {
                lblToolZoom.setText(Math.round(blueprintPane_.getZoom() * 100.0) + "%");
            }
        } else if (lblToolZoom != null) {
            lblToolZoom.setText(Math.round(zoomLevel_ * 100.0) + "%");
        }
    }

    private void setToolbarVisible(boolean visible) {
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
        if ((pane == null) || (grid == null) || (ladders_ == null) || ladders_.isCycling()) {
            return false;
        }
        closeCommandInput(false);
        String initialAddr = (grid.getAddress() != null) ? grid.getAddress() : "";
        String initialScript = (grid.getBlockScript() != null) ? grid.getBlockScript() : "";
        String initialComment = "";
        if (!initialAddr.isEmpty()) {
            int idx = initialAddr.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                    ? pane.getLadder().getIdx()
                    : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
            if (ladders_.isComment(idx, initialAddr)) {
                initialComment = ladders_.getComment(idx, initialAddr);
            }
        }
        Optional<LadderScriptEditorDialog.Result> res = LadderScriptEditorDialog.show(
                stage_, icons_, currentTheme_, initialAddr, initialScript, initialComment);
        if (stage_ != null) {
            stage_.requestFocus();
        }
        if (res.isPresent()) {
            LadderScriptEditorDialog.Result r = res.get();
            if (pane.applyScriptBlock(grid, scrollPane, r.address(), r.script(), r.comment())) {
                markPaneEdited(pane);
                refreshIoFilter();
                scheduleBlueprintRebuild();
                return true;
            }
        }
        return false;
    }

    void showGridContextMenu(LadderPane pane, LadderGridPane gridPane, ScrollPane scrollPane,
            ContextMenuEvent event) {
        if (activeContextMenu_ != null) {
            activeContextMenu_.hide();
        }
        activeContextMenu_ = LadderContextMenuBuilder.buildGridContextMenu(this, ladders_, pane, gridPane, scrollPane);
        if (!activeContextMenu_.getItems().isEmpty()) {
            activeContextMenu_.show(gridPane, event.getScreenX(), event.getScreenY());
        }
    }

    private void markPaneEdited(LadderPane pane) {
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

    private Tab selectedTab() {
        return tabLadder.getSelectionModel().getSelectedItem();
    }

    private LadderPane selectedLadderPane() {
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
        if (ladders_.isCycling()) {
            return;
        }
        closeCommandInput(false);
        LadderIoToolsDialogs.showReplaceAddressDialog(
                stage_, icons_, currentTheme_, ladders_, selectedTab(), initialFind);
        refreshIoFilter();
        scheduleBlueprintRebuild();
    }

    void setAllIoExpanded(boolean expanded) {
        if (treeTableIo.getRoot() != null) {
            for (TreeItem<LadderTreeTableIo> item : treeTableIo.getRoot().getChildren()) {
                item.setExpanded(expanded);
            }
        }
    }

    void jumpToTableIo(LadderTableIo tblIo) {
        if (tblIo == null) {
            return;
        }
        for (int index = 0, size = tabLadder.getTabs().size(); index < size; index++) {
            ScrollPane scrollPane = (ScrollPane) tabLadder.getTabs().get(index).getContent();
            LadderPane pane = (LadderPane) scrollPane.getContent();
            if (pane.getLadder().getName().equals(tblIo.getName())) {
                LadderGridPane gridPane = pane.findGridPane(tblIo.getColumn(), tblIo.getRow());
                if (gridPane != null) {
                    tabLadder.getSelectionModel().select(index);
                    ladders_.getLadderCommand().blockChangeSelect(scrollPane, pane,
                            gridPane.getLadderGrid(), false);
                    if (blueprintMode_ && (blueprintPane_ != null)) {
                        blueprintPane_.focusCell(index, tblIo.getColumn(), tblIo.getRow());
                    }
                }
                break;
            }
        }
    }

    void promptTabGridSize(LadderPane pane) {
        if ((pane == null) || ladders_.isCycling()) {
            return;
        }
        Ladder ladder = pane.getLadder();
        int curCols = ladder.getColumn();
        int curRows = ladder.getRow();

        Dialog<int[]> dialog = new Dialog<>();
        if (stage_ != null) {
            dialog.initOwner(stage_);
        }
        if ((icons_ != null) && !icons_.isEmpty() && (dialog.getDialogPane().getScene() != null)
                && (dialog.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(icons_);
        }
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), currentTheme_);
        dialog.setTitle(I18n.get("ladder.dialog.gridSize.title"));

        ButtonType okType = new ButtonType(I18n.get("ladder.input.ok"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelType = new ButtonType(I18n.get("ladder.input.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(okType, cancelType);

        Spinner<Integer> spCols = new Spinner<>(LadderCommand.MIN_GRID_COLUMNS, LadderCommand.MAX_GRID_COLUMNS,
                Math.max(LadderCommand.MIN_GRID_COLUMNS, Math.min(LadderCommand.MAX_GRID_COLUMNS, curCols)));
        spCols.setEditable(true);
        Spinner<Integer> spRows = new Spinner<>(2, 500, Math.max(2, curRows));
        spRows.setEditable(true);

        GridPane gridPane = new GridPane();
        gridPane.setHgap(10.0);
        gridPane.setVgap(10.0);
        gridPane.setPadding(new Insets(12.0));
        gridPane.add(new Label(I18n.get("ladder.dialog.gridSize.columns")), 0, 0);
        gridPane.add(spCols, 1, 0);
        gridPane.add(new Label(I18n.get("ladder.dialog.gridSize.rows")), 0, 1);
        gridPane.add(spRows, 1, 1);

        dialog.getDialogPane().setContent(gridPane);
        dialog.setResultConverter(btn -> (btn == okType)
                ? new int[] { spCols.getValue(), spRows.getValue() }
                : null);

        Optional<int[]> res = dialog.showAndWait();
        if (stage_ != null) {
            stage_.requestFocus();
        }
        res.ifPresent(dims -> {
            int targetCols = dims[0];
            int targetRows = dims[1];
            boolean edited = false;
            LadderCommand cmd = ladders_.getLadderCommand();
            while (ladder.getColumn() < targetCols) {
                if (!cmd.ladderInsertColumn(pane, null)) {
                    break;
                }
                edited = true;
            }
            while ((ladder.getColumn() > targetCols) && (ladder.getColumn() > LadderCommand.MIN_GRID_COLUMNS)) {
                LadderGrid lastCol = ladder.findGrid(ladder.getColumn() - 1, Math.max(1, ladder.getRow() - 1));
                if (!cmd.ladderRemoveColumn(pane, lastCol)) {
                    break;
                }
                edited = true;
            }
            while (ladder.getRow() < targetRows) {
                if (!cmd.ladderInsertRow(pane, null)) {
                    break;
                }
                edited = true;
            }
            while ((ladder.getRow() > targetRows) && (ladder.getRow() > 2)) {
                LadderGrid lastRow = ladder.findGrid(0, ladder.getRow() - 1);
                if (!cmd.ladderRemoveRow(pane, lastRow)) {
                    break;
                }
                edited = true;
            }
            if (edited) {
                pane.applyZoom(zoomLevel_, pane.findOwningScrollPane());
                markPaneEdited(pane);
            }
        });
    }

    private Collection<LadderAddressCompleter.Suggestion> collectAddressSuggestions() {
        List<LadderAddressCompleter.Suggestion> list = new ArrayList<>();
        if ((treeTableIo == null) || (treeTableIo.getRoot() == null)) {
            return list;
        }
        ObservableList<TreeItem<LadderTreeTableIo>> groups = treeTableIo.getRoot().getChildren();
        if (!groups.isEmpty()) {
            for (TreeItem<LadderTreeTableIo> child : groups.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).getChildren()) {
                LadderTreeTableIo row = child.getValue();
                if ((row != null) && (row.getAddress() != null) && !row.getAddress().isBlank()) {
                    list.add(new LadderAddressCompleter.Suggestion(row.getAddress(), row.getComment(), false));
                }
            }
        }
        LadderPane active = selectedLadderPane();
        int activeIdx = (active != null) ? active.getLadder().getIdx() : -1;
        if ((activeIdx > 0) && (activeIdx < groups.size())) {
            for (TreeItem<LadderTreeTableIo> child : groups.get(activeIdx).getChildren()) {
                LadderTreeTableIo row = child.getValue();
                if ((row != null) && (row.getAddress() != null) && !row.getAddress().isBlank()) {
                    list.add(new LadderAddressCompleter.Suggestion(row.getAddress(), row.getComment(), true));
                }
            }
        }
        return list;
    }

    private void refreshIoFilter() {
        if ((txtIoFilter == null) || (tableIoFiltered == null) || (treeTableIo == null)) {
            return;
        }
        String raw = txtIoFilter.getText();
        String query = (raw == null) ? "" : raw.trim().toLowerCase(Locale.ROOT);
        boolean filtering = !query.isEmpty();

        treeTableIo.setVisible(!filtering);
        treeTableIo.setManaged(!filtering);
        tableIoFiltered.setVisible(filtering);
        tableIoFiltered.setManaged(filtering);

        if (!filtering) {
            tableIoFiltered.getItems().clear();
            return;
        }

        List<IoFilteredRow> matches = new ArrayList<>();
        TreeItem<LadderTreeTableIo> root = treeTableIo.getRoot();
        if (root != null) {
            ObservableList<TreeItem<LadderTreeTableIo>> groups = root.getChildren();
            for (int gIdx = 0; gIdx < groups.size(); gIdx++) {
                TreeItem<LadderTreeTableIo> group = groups.get(gIdx);
                String scopeName = (group.getValue() != null) ? group.getValue().getAddress() : ("#" + gIdx);
                for (TreeItem<LadderTreeTableIo> child : group.getChildren()) {
                    LadderTreeTableIo row = child.getValue();
                    if (row == null) {
                        continue;
                    }
                    String addr = (row.getAddress() != null) ? row.getAddress() : "";
                    String cmt = (row.getComment() != null) ? row.getComment() : "";
                    if (addr.toLowerCase(Locale.ROOT).contains(query)
                            || cmt.toLowerCase(Locale.ROOT).contains(query)
                            || scopeName.toLowerCase(Locale.ROOT).contains(query)) {
                        matches.add(new IoFilteredRow(gIdx, scopeName, row));
                    }
                }
            }
        }
        tableIoFiltered.getItems().setAll(matches);
    }

    private void populateCommandMenu() {
        if (menuCommand == null) {
            return;
        }
        if (contactCommandItems_ == null) {
            contactCommandItems_ = new ArrayList<>();
        }
        if (outputCommandItems_ == null) {
            outputCommandItems_ = new ArrayList<>();
        }
        if (commandCategoryMenus_ == null) {
            commandCategoryMenus_ = new EnumMap<>(LadderCommandCatalog.Category.class);
        }
        menuCommand.getItems().clear();
        contactCommandItems_.clear();
        outputCommandItems_.clear();
        commandCategoryMenus_.clear();

        LadderCommandCatalog.Category[] submenuCategories = {
                LadderCommandCatalog.Category.CONTACT,
                LadderCommandCatalog.Category.COMPARISON,
                LadderCommandCatalog.Category.OUTPUT,
                LadderCommandCatalog.Category.TIMER_COUNTER,
                LadderCommandCatalog.Category.DATA,
                LadderCommandCatalog.Category.BLOCK,
                LadderCommandCatalog.Category.ARITHMETIC,
                LadderCommandCatalog.Category.MATH,
                LadderCommandCatalog.Category.BITWISE,
                LadderCommandCatalog.Category.PROCESS,
                LadderCommandCatalog.Category.CONTROL
        };
        for (LadderCommandCatalog.Category category : submenuCategories) {
            Menu subMenu = new Menu(category.title());
            subMenu.setMnemonicParsing(false);
            commandCategoryMenus_.put(category, subMenu);
            menuCommand.getItems().add(subMenu);
        }
        menuCommand.getItems().add(new SeparatorMenuItem());

        for (LadderCommandCatalog.CommandSpec spec : LadderCommandCatalog.entries()) {
            MenuItem item = new MenuItem(spec.menuLabel());
            item.setMnemonicParsing(false);
            item.setOnAction((ActionEvent event) -> openCommandFromMenu(spec));
            if (spec.placement() == LadderCommandCatalog.Placement.CONTACT_SIDE) {
                contactCommandItems_.add(item);
            } else {
                outputCommandItems_.add(item);
            }
            if (spec.category() == LadderCommandCatalog.Category.OTHER) {
                menuCommand.getItems().add(item);
            } else {
                Menu subMenu = commandCategoryMenus_.get(spec.category());
                if (spec.separatorBefore()) {
                    subMenu.getItems().add(new SeparatorMenuItem());
                }
                subMenu.getItems().add(item);
            }
        }
    }

    private void setCommandCategoryDisabled(LadderCommandCatalog.Category category, boolean disabled) {
        if (commandCategoryMenus_ != null) {
            Menu subMenu = commandCategoryMenus_.get(category);
            if (subMenu != null) {
                subMenu.setDisable(disabled);
            }
        }
    }

    private void updateCommandMenuEnablement() {
        LadderPane pane = selectedLadderPane();
        boolean allowContact = false;
        boolean allowOutput = false;
        if (pane != null) {
            LadderGrid target = null;
            if (pane.getPreviousGrids().isEmpty()) {
                if ((pane.getLadder().getColumn() > 1) && (pane.getLadder().getRow() > 1)) {
                    target = pane.getLadder().findGrid(1, 1);
                }
            } else if (pane.getPreviousGrids().size() == 1) {
                target = pane.getPreviousGrids().get(0);
            }
            boolean editable = (target != null) && (target.getColumnIndex() > 0) && (target.getRowIndex() > 0);
            allowContact = editable && (target.getColumnIndex() < (pane.getLadder().getColumn() - 1));
            allowOutput = editable && pane.getLadder().checkGridOut(target);
        }
        if (contactCommandItems_ != null) {
            for (MenuItem item : contactCommandItems_) {
                item.setDisable(!allowContact);
            }
        }
        if (outputCommandItems_ != null) {
            for (MenuItem item : outputCommandItems_) {
                item.setDisable(!allowOutput);
            }
        }
        setCommandCategoryDisabled(LadderCommandCatalog.Category.CONTACT, !allowContact);
        setCommandCategoryDisabled(LadderCommandCatalog.Category.COMPARISON, !allowContact);
        setCommandCategoryDisabled(LadderCommandCatalog.Category.OUTPUT, !allowOutput);
        setCommandCategoryDisabled(LadderCommandCatalog.Category.TIMER_COUNTER, !allowOutput);
        setCommandCategoryDisabled(LadderCommandCatalog.Category.DATA, !allowOutput);
        setCommandCategoryDisabled(LadderCommandCatalog.Category.BLOCK, !allowOutput);
        setCommandCategoryDisabled(LadderCommandCatalog.Category.ARITHMETIC, !allowOutput);
        setCommandCategoryDisabled(LadderCommandCatalog.Category.MATH, !allowOutput);
        setCommandCategoryDisabled(LadderCommandCatalog.Category.BITWISE, !allowOutput);
        setCommandCategoryDisabled(LadderCommandCatalog.Category.PROCESS, !allowOutput);
        setCommandCategoryDisabled(LadderCommandCatalog.Category.CONTROL, !allowOutput);
    }

    private void openCommandFromMenu(LadderCommandCatalog.CommandSpec spec) {
        if (spec == null) {
            return;
        }
        if (isCommandInputActive()) {
            txtCommandInput.setText(spec.inputPrefix());
            lblCommandInputHint.setText(spec.syntaxHint());
            lblCommandInputHint.getStyleClass().remove("command-input-error");
            updateCommandScriptButton(spec.inputPrefix());
            txtCommandInput.requestFocus();
            txtCommandInput.deselect();
            txtCommandInput.positionCaret(txtCommandInput.getText().length());
            return;
        }
        Tab tab = selectedTab();
        ScrollPane scrollPane = ((tab != null) && (tab.getContent() instanceof ScrollPane sp)) ? sp : null;
        LadderPane pane = selectedLadderPane();
        showCommandInput(pane, scrollPane, spec.inputPrefix(), false, spec.syntaxHint());
    }

    private void updateCommandScriptButton(String text) {
        if (btnCommandInputScript == null) {
            return;
        }
        String trimmed = (text == null) ? "" : text.trim().toUpperCase(Locale.ROOT);
        boolean showScript = trimmed.equals("SCR") || trimmed.startsWith("SCR ")
                || ((commandInputGrid_ != null) && (commandInputGrid_.getBlock() == LadderBlock.SCRIPT)
                        && trimmed.isEmpty());
        btnCommandInputScript.setVisible(showScript);
        btnCommandInputScript.setManaged(showScript);
    }

    boolean isCommandInputActive() {
        return (boxCommandInput != null) && boxCommandInput.isVisible() && (commandInputPane_ != null);
    }

    boolean showCommandInput(LadderPane pane, ScrollPane scrollPane, String initialText,
            boolean selectAll, String customHint) {
        return showCommandInput(pane, scrollPane, initialText, selectAll, customHint, null);
    }

    boolean showCommandInput(LadderPane pane, ScrollPane scrollPane, String initialText,
            boolean selectAll, String customHint, Node customAnchorNode) {
        if ((pane == null) || (boxCommandInput == null) || (txtCommandInput == null)) {
            return false;
        }
        if (pane.getPreviousGrids().isEmpty()
                && (pane.getLadder().getColumn() > 1) && (pane.getLadder().getRow() > 1)) {
            LadderGrid firstEditable = pane.getLadder().findGrid(1, 1);
            if (firstEditable != null) {
                ladders_.getLadderCommand().blockChangeSelect(scrollPane, pane, firstEditable, false);
            }
        }
        if (pane.getPreviousGrids().size() != 1) {
            return false;
        }
        LadderGrid targetGrid = pane.getPreviousGrids().get(0);
        if ((targetGrid.getColumnIndex() <= 0) || (targetGrid.getRowIndex() <= 0)) {
            return false;
        }
        LadderGridPane targetGridPane = pane.findGridPane(targetGrid);
        if (targetGridPane == null) {
            return false;
        }

        commandInputTab_ = selectedTab();
        commandInputPane_ = pane;
        commandInputScrollPane_ = scrollPane;
        commandInputGrid_ = targetGrid;
        commandInputGridPane_ = targetGridPane;
        commandInputAnchorNode_ = customAnchorNode;
        final Node effectiveAnchor = (customAnchorNode != null) ? customAnchorNode : targetGridPane;

        String text = (initialText != null) ? initialText : "";
        txtCommandInput.setText(text);
        lblCommandInputHint.setText((customHint != null) ? customHint : LadderCommandCatalog.hintForInput(text));
        lblCommandInputHint.getStyleClass().remove("command-input-error");
        updateCommandScriptButton(text);

        boxCommandInput.setVisible(true);
        boxCommandInput.toFront();
        positionCommandInput(effectiveAnchor);
        Platform.runLater(() -> {
            Node currentAnchor = (commandInputAnchorNode_ != null) ? commandInputAnchorNode_ : commandInputGridPane_;
            if (isCommandInputActive() && (currentAnchor == effectiveAnchor)) {
                positionCommandInput(effectiveAnchor);
            }
        });

        txtCommandInput.requestFocus();
        if (selectAll && !text.isEmpty()) {
            txtCommandInput.selectAll();
        } else {
            txtCommandInput.deselect();
            txtCommandInput.positionCaret(text.length());
        }
        return true;
    }

    private void positionCommandInput(Node anchorNode) {
        if ((anchorNode == null) || (paneLadderContainer == null) || (boxCommandInput == null)) {
            return;
        }
        Bounds gridSceneBounds = anchorNode.localToScene(anchorNode.getBoundsInLocal());
        if (gridSceneBounds == null) {
            return;
        }
        Bounds gridLocal = paneLadderContainer.sceneToLocal(gridSceneBounds);
        if (gridLocal == null) {
            return;
        }
        double containerWidth = paneLadderContainer.getWidth();
        double containerHeight = paneLadderContainer.getHeight();
        if ((containerWidth <= 0.0) || (containerHeight <= 0.0)) {
            return;
        }
        boxCommandInput.applyCss();
        boxCommandInput.autosize();
        double boxWidth = boxCommandInput.getWidth();
        if (boxWidth <= 0.0) {
            boxWidth = boxCommandInput.prefWidth(-1);
        }
        double boxHeight = boxCommandInput.getHeight();
        if (boxHeight <= 0.0) {
            boxHeight = boxCommandInput.prefHeight(-1);
        }
        double padding = 6.0;
        double maxX = Math.max(padding, containerWidth - boxWidth - padding);
        double x = Math.max(padding, Math.min(gridLocal.getMinX(), maxX));

        double yBelow = gridLocal.getMaxY() + 4.0;
        double yAbove = gridLocal.getMinY() - boxHeight - 4.0;
        double maxY = Math.max(padding, containerHeight - boxHeight - padding);
        double y = ((yBelow + boxHeight) <= (containerHeight - padding))
                ? yBelow
                : ((yAbove >= padding) ? yAbove : Math.max(padding, Math.min(yBelow, maxY)));

        boxCommandInput.setTranslateX(x);
        boxCommandInput.setTranslateY(y);
    }

    private void commitCommandInput() {
        if (!isCommandInputActive()) {
            return;
        }
        String text = txtCommandInput.getText();
        if ((text == null) || text.trim().isEmpty()) {
            closeCommandInput(true);
            return;
        }
        LadderPane pane = commandInputPane_;
        Tab tab = commandInputTab_;
        LadderPane.InputResult result = pane.applyBlockInputResult(text, commandInputGrid_,
                commandInputGridPane_, commandInputScrollPane_);
        switch (result) {
            case APPLIED:
                ladders_.setChanged(true);
                if (tab != null) {
                    tab.setText(pane.getLadder().getName() + " *");
                }
                ladders_.setTitle();
                closeCommandInput(true);
                scheduleBlueprintRebuild();
                break;
            case NO_CHANGE:
                closeCommandInput(true);
                break;
            case INVALID_SYNTAX:
                lblCommandInputHint.setText(I18n.get("ladder.input.invalidSyntax", LadderCommandCatalog.hintForInput(text)));
                if (!lblCommandInputHint.getStyleClass().contains("command-input-error")) {
                    lblCommandInputHint.getStyleClass().add("command-input-error");
                }
                txtCommandInput.requestFocus();
                txtCommandInput.deselect();
                txtCommandInput.positionCaret(txtCommandInput.getText().length());
                break;
        }
    }

    private void closeCommandInput(boolean restoreFocus) {
        ScrollPane scrollPane = commandInputScrollPane_;
        commandInputTab_ = null;
        commandInputPane_ = null;
        commandInputScrollPane_ = null;
        commandInputGrid_ = null;
        commandInputGridPane_ = null;
        commandInputAnchorNode_ = null;
        if (boxCommandInput != null) {
            boxCommandInput.setVisible(false);
        }
        if (btnCommandInputScript != null) {
            btnCommandInputScript.setVisible(false);
            btnCommandInputScript.setManaged(false);
        }
        if (txtCommandInput != null) {
            txtCommandInput.clear();
        }
        if (restoreFocus) {
            if (blueprintMode_ && (blueprintPane_ != null)) {
                blueprintPane_.requestFocus();
            } else if (scrollPane != null) {
                scrollPane.requestFocus();
            } else if (tabLadder != null) {
                tabLadder.requestFocus();
            }
        }
    }

    private void attachIoLadderDividerListener() {
        if (!splitIoLadder.getDividers().isEmpty()) {
            if (ioLadderDividerListener_ == null) {
                ioLadderDividerListener_ = (ObservableValue<? extends Number> observable, Number oldValue,
                        Number newValue) -> {
                    if (newValue != null) {
                        stageSettings_.setIoLadderDividerPositions(newValue.doubleValue(), false);
                    }
                };
            }
            var posProp = splitIoLadder.getDividers().get(0).positionProperty();
            posProp.removeListener(ioLadderDividerListener_);
            posProp.addListener(ioLadderDividerListener_);
        }
    }

    void setIoPanelVisible(boolean visible) {
        boolean currentlyVisible = splitIoLadder.getItems().contains(splitIoIo);
        if (visible && !currentlyVisible) {
            splitIoLadder.getItems().add(0, splitIoIo);
            attachIoLadderDividerListener();
            stageSettings_.setIoLadderDividerPositions(stageSettings_.getIoLadderDividerPositions(), true);
        } else if (!visible && currentlyVisible) {
            if (!splitIoLadder.getDividers().isEmpty()) {
                stageSettings_.setIoLadderDividerPositions(
                        splitIoLadder.getDividers().get(0).getPosition(), false);
            }
            splitIoLadder.getItems().remove(splitIoIo);
        }
        if (menuViewIoPanel != null) {
            menuViewIoPanel.setSelected(visible);
        }
    }

    private void setStatusBarVisible(boolean visible) {
        statusBar.setVisible(visible);
        statusBar.setManaged(visible);
        if (menuViewStatusBar != null) {
            menuViewStatusBar.setSelected(visible);
        }
    }

    boolean canToggleSelectedBlockValue() {
        LadderPane pane = selectedLadderPane();
        if ((pane == null) || (pane.getPreviousGrids().size() != 1)) {
            return false;
        }
        LadderGrid grid = pane.getPreviousGrids().get(0);
        if ((grid == null) || (grid.getBlock() == null) || !grid.getBlock().usesIoAddress()) {
            return false;
        }
        String address = grid.getAddress();
        if ((address == null) || address.isEmpty() || LadderNumber.isNumber(address)) {
            return false;
        }
        int idx = address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                ? pane.getLadder().getIdx()
                : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
        return ladders_.getValue(idx, address) != null;
    }

    void toggleSelectedBlockValue() {
        LadderPane pane = selectedLadderPane();
        if ((pane == null) || (pane.getPreviousGrids().size() != 1)) {
            return;
        }
        LadderGrid grid = pane.getPreviousGrids().get(0);
        if ((grid == null) || (grid.getBlock() == null) || !grid.getBlock().usesIoAddress()) {
            return;
        }
        String address = grid.getAddress();
        if ((address == null) || address.isEmpty() || LadderNumber.isNumber(address)) {
            return;
        }
        int idx = address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                ? pane.getLadder().getIdx()
                : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
        LadderIo io = ladders_.getIoStore().io(idx, address);
        if (io != null) {
            ladders_.setValue(idx, address, Ladders.nextToggleValue(grid.getBlock(), io));
            if (!ladders_.isCycling()) {
                refreshLadder();
            }
        }
    }

    private void addMatchingAddressRows(LadderPane pane, String address) {
        for (int index = 0, size = pane.getChildren().size(); index < size; index++) {
            LadderGrid grid = ((LadderGridPane) pane.getChildren().get(index)).getLadderGrid();
            if (grid.getBlock() == LadderBlock.BLOCK_COMMENT) {
                continue;
            }
            boolean matched = address.equals(grid.getAddress());
            if (!matched) {
                LadderGrid.BlockFunction[] functions = grid.getBlockFunctions();
                if (functions != null) {
                    for (int i = 0; i < LadderGrid.LADDER_BLOCK_FUNCTIONS; i++) {
                        if (!functions[i].isNumber() && address.equals(functions[i].getAddress())) {
                            matched = true;
                            break;
                        }
                    }
                }
            }
            if (matched) {
                tableIo.getItems().add(new LadderTableIo(pane.getLadder().getName(), address,
                        LadderPane.formatBlockLabel(grid.getBlock()), grid.getColumnIndex(), grid.getRowIndex()));
            }
        }
    }

    boolean findSelectedTreeTableIo() {
        TreeItem<LadderTreeTableIo> selectedItem = treeTableIo.getSelectionModel().getSelectedItem();
        if ((selectedItem == null) || (selectedItem.getParent() == null)) {
            return false;
        }
        LadderTreeTableIo treTableIo = selectedItem.getValue();
        LadderTreeTableIo treTableIoParent = selectedItem.getParent().getValue();
        if ((treTableIo == null) || (treTableIoParent == null)
                || (treTableIoParent == treeTableIo.getRoot().getValue())) {
            return false;
        }

        String address = treTableIo.getAddress();
        if ((address == null) || address.isEmpty()) {
            return false;
        }
        tableIo.getItems().clear();
        if (address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
            for (int index = 0, size = tabLadder.getTabs().size(); index < size; index++) {
                LadderPane pane = (LadderPane) ((ScrollPane) tabLadder.getTabs().get(index).getContent()).getContent();
                if (pane.getLadder().getName().replace(" ", "_").equals(treTableIoParent.getAddress())) {
                    addMatchingAddressRows(pane, address);
                    break;
                }
            }
        } else {
            for (int idx = 0, siz = tabLadder.getTabs().size(); idx < siz; idx++) {
                LadderPane pane = (LadderPane) ((ScrollPane) tabLadder.getTabs().get(idx).getContent()).getContent();
                addMatchingAddressRows(pane, address);
            }
        }
        return true;
    }

    private void findBlocksByQuery(String query) {
        if ((query == null) || query.trim().isEmpty()) {
            return;
        }
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        setIoPanelVisible(true);
        tableIo.getItems().clear();
        for (int idx = 0, siz = tabLadder.getTabs().size(); idx < siz; idx++) {
            LadderPane pane = (LadderPane) ((ScrollPane) tabLadder.getTabs().get(idx).getContent()).getContent();
            for (int i = 0, size = pane.getChildren().size(); i < size; i++) {
                LadderGrid grid = ((LadderGridPane) pane.getChildren().get(i)).getLadderGrid();
                if (matchesSearchQuery(grid, normalized)) {
                    String addr = grid.getAddress();
                    String displayAddress = ((addr != null) && !addr.isEmpty()) ? addr : grid.getComment();
                    tableIo.getItems().add(new LadderTableIo(pane.getLadder().getName(), displayAddress,
                            LadderPane.formatBlockLabel(grid.getBlock()), grid.getColumnIndex(), grid.getRowIndex()));
                }
            }
        }
    }

    private TextInputDialog createUtilityInputDialog(String title, String contentText, String initialValue) {
        TextInputDialog dialog = new TextInputDialog(initialValue);
        dialog.initOwner(stage_);
        dialog.initStyle(StageStyle.UTILITY);
        if ((icons_ != null) && !icons_.isEmpty()) {
            ((Stage) dialog.getDialogPane().getScene().getWindow()).getIcons().addAll(icons_);
        }
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setContentText(contentText);
        dialog.setGraphic(null);
        return dialog;
    }

    private void promptFindAddress() {
        Optional<String> result = createUtilityInputDialog(
                I18n.get("ladder.dialog.findAddress.title"),
                I18n.get("ladder.dialog.findAddress.prompt"),
                "").showAndWait();
        if (stage_ != null) {
            stage_.requestFocus();
        }
        result.ifPresent(this::findBlocksByQuery);
    }

    private void promptIdealCycleTime() {
        Optional<String> result = createUtilityInputDialog(
                I18n.get("ladder.dialog.idealCycleTime.title"),
                I18n.get("ladder.dialog.idealCycleTime.prompt"),
                Long.toString(ladders_.getIdealCycleTime())).showAndWait();
        if (stage_ != null) {
            stage_.requestFocus();
        }
        result.ifPresent(text -> {
            Long parsed = parseIdealCycleTime(text);
            if (parsed != null) {
                ladders_.setIdealCycleTime(parsed);
            } else {
                String msg = I18n.get("log.ladder.invalidIdealCycleTime", text);
                Console.write(DesignLaddersController.class.getName(), msg, true);
                if (ladders_ != null) {
                    ladders_.reportError(msg);
                }
            }
        });
    }

    private void promptHistoryLimit() {
        Optional<String> result = createUtilityInputDialog(
                I18n.get("ladder.dialog.historyLimit.title"),
                I18n.get("ladder.dialog.historyLimit.prompt"),
                Integer.toString(ladders_.getHistoryGeneration())).showAndWait();
        if (stage_ != null) {
            stage_.requestFocus();
        }
        result.ifPresent(text -> {
            Integer parsed = parseHistoryLimit(text);
            if (parsed != null) {
                ladders_.setHistoryGeneration(parsed);
            } else {
                String msg = I18n.get("log.ladder.invalidHistoryLimit", text);
                Console.write(DesignLaddersController.class.getName(), msg, true);
                if (ladders_ != null) {
                    ladders_.reportError(msg);
                }
            }
        });
    }

    private void addEventDesign() {
        // root
        stage_.setOnShowing((WindowEvent event) -> {
            stageSettings_.setStageMaximized(stageSettings_.isStageMaximized(), true);
            if (LadderSettingsStore.isVisibleOnAnyScreen(
                    stageSettings_.getStageX(), stageSettings_.getStageY(),
                    stageSettings_.getStageWidth(), stageSettings_.getStageHeight())) {
                stageSettings_.setStageX(stageSettings_.getStageX(), true);
                stageSettings_.setStageY(stageSettings_.getStageY(), true);
            }
            stageSettings_.setStageWidth(stageSettings_.getStageWidth(), true);
            stageSettings_.setStageHeight(stageSettings_.getStageHeight(), true);
            stageSettings_.setRootWidth(stageSettings_.getRootWidth(), true);
            stageSettings_.setRootHeight(stageSettings_.getRootHeight(), true);
            applyTheme(currentTheme_);
            isShowing_ = true;
        });
        stage_.setOnShown((WindowEvent event) -> {
            stageSettings_.setIoLadderDividerPositions(stageSettings_.getIoLadderDividerPositions(), true);
            stageSettings_.setIoIoDividerPositions(stageSettings_.getIoIoDividerPositions(), true);
            applyZoom(zoomLevel_);
            isShown_ = true;
        });
        stage_.setOnHiding((WindowEvent event) -> {
            isShowing_ = false;
        });
        stage_.setOnHidden((WindowEvent event) -> {
            isShown_ = false;
        });
        stage_.maximizedProperty()
                .addListener((ObservableValue<? extends Boolean> observable, Boolean oldValue, Boolean newValue) -> {
                    if (newValue != null) {
                        stageSettings_.setStageMaximized(newValue, false);
                        if (!newValue) {
                            stageSettings_.setStageWidth(stageSettings_.getStageWidth(), false);
                            stageSettings_.setStageHeight(stageSettings_.getStageHeight(), false);
                        }
                    }
                });
        stage_.xProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings_.isStageMaximized() && !stage_.isMaximized()
                            && !stage_.isIconified() && Double.isFinite(stage_.getX())) {
                        stageSettings_.setStageX(stage_.getX(), false);
                    }
                });
        stage_.yProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings_.isStageMaximized() && !stage_.isMaximized()
                            && !stage_.isIconified() && Double.isFinite(stage_.getY())) {
                        stageSettings_.setStageY(stage_.getY(), false);
                    }
                });
        stage_.widthProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings_.isStageMaximized()) {
                        stageSettings_.setStageWidth(stage_.getWidth(), false);
                        stageSettings_.setRootWidth(paneRoot.getWidth(), false);
                    }
                });
        stage_.heightProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!stageSettings_.isStageMaximized()) {
                        stageSettings_.setStageHeight(stage_.getHeight(), false);
                        stageSettings_.setRootHeight(paneRoot.getHeight(), false);
                    }
                });
        attachIoLadderDividerListener();
        splitIoIo.getDividers().get(0).positionProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (newValue != null) {
                        stageSettings_.setIoIoDividerPositions(newValue.doubleValue(), false);
                    }
                });

        // menu file
        menuFile.setOnShowing((event) -> {
            boolean hasRecent = recentFileMenus_.stream()
                    .anyMatch(m -> (m.getText() != null) && !m.getText().isEmpty());
            menuFileOpenRecent.setDisable(!hasRecent);
            menuFileRecentClear.setDisable(!hasRecent);
        });
        menuFileNew.setOnAction((ActionEvent event) -> {
            closeCommandInput(false);
            ladders_.fileNew();
        });
        menuFileOpen.setOnAction((ActionEvent event) -> {
            closeCommandInput(false);
            if (ladders_.fileOpen(null)) {
                addRecentFile(ladders_.getFilePath().toString());
            }
        });
        menuFileSave.setOnAction((ActionEvent event) -> {
            if (ladders_.fileSave()) {
                addRecentFile(ladders_.getFilePath().toString());
            }
        });
        menuFileSaveAs.setOnAction((ActionEvent event) -> {
            if (ladders_.fileSaveAs()) {
                addRecentFile(ladders_.getFilePath().toString());
            }
        });
        menuFileExportPdf.setOnAction((ActionEvent event) -> {
            Optional<LadderPdfOptions> opts = PdfExportOptionsDialog.show(stage_, icons_, currentTheme_, lastPdfOptions_);
            if (opts.isPresent()) {
                lastPdfOptions_ = opts.get();
                ladders_.exportPdf(lastPdfOptions_);
            }
        });
        menuFileDifference.setOnAction((ActionEvent event) -> {
            // ladder
            try {
                File fcfile = ladders_.getFileStore()
                        .getFileChooser(I18n.get("ladder.fileFilter.json"), "*.json", null)
                        .showOpenDialog(stage_);
                if (fcfile != null) {
                    Path file = fcfile.toPath();
                    LadderJson originalJson = ladders_.ladderJsonOpen(file);
                    if (originalJson != null) {
                        Stage stage = new Stage(StageStyle.DECORATED);
                        FXMLLoader loader = new FXMLLoader(
                                this.getClass().getClassLoader().getResource("fxml/DesignLaddersDifference.fxml"));
                        Parent root = (Parent) loader.load();
                        DesignLaddersDifferenceController ladderDifferenceController = (DesignLaddersDifferenceController) loader
                                .getController();
                        stage.setScene(new Scene(root));
                        if ((icons_ != null) && !icons_.isEmpty()) {
                            stage.getIcons().addAll(icons_);
                        }
                        activeDiffController_ = ladderDifferenceController;
                        ladderDifferenceController.startUp(stage, ladders_);
                        try {
                            ladderDifferenceController.diffarence(originalJson, file,
                                    ladders_.ladderJsonSave(tabLadder), ladders_.getFilePath());
                            stage.setTitle(I18n.get("ladder.diff.title"));
                            stage.showAndWait();
                        } finally {
                            activeDiffController_ = null;
                            ladderDifferenceController.cleanUp();
                        }
                    }
                }
            } catch (IOException ex) {
                Console.writeStackTrace(DesignLaddersController.class.getName(), ex);
            }
        });
        for (MenuItem recentFileMenu : recentFileMenus_) {
            recentFileMenu.setOnAction((ActionEvent event) -> {
                closeCommandInput(false);
                String pathText = recentFileMenu.getText();
                if ((pathText != null) && !pathText.isEmpty()) {
                    try {
                        if (ladders_.fileOpen(Paths.get(pathText))) {
                            addRecentFile(ladders_.getFilePath().toString());
                        }
                    } catch (InvalidPathException ex) {
                        Console.writeStackTrace(DesignLaddersController.class.getName(), ex);
                    }
                }
            });
        }
        menuFileRecentClear.setOnAction((ActionEvent event) -> {
            for (MenuItem recentFileMenu : recentFileMenus_) {
                recentFileMenu.setText("");
            }
            runViewRecentFile();
        });
        menuFileClose.setOnAction((ActionEvent event) -> {
            if (stage_ != null) {
                stage_.hide();
            }
        });

        // menu edit
        menuEdit.setOnShowing((event) -> {
            LadderCommand cmd = ladders_.getLadderCommand();
            menuEditUndo.setDisable((cmd == null) || !cmd.canUndo());
            menuEditRedo.setDisable((cmd == null) || !cmd.canRedo());

            LadderPane pane = selectedLadderPane();
            List<LadderGrid> selected = (pane != null) ? pane.getPreviousGrids() : List.of();
            boolean hasSelection = !selected.isEmpty();
            boolean singleCell = (selected.size() == 1)
                    && (selected.get(0).getColumnIndex() > 0)
                    && (selected.get(0).getRowIndex() > 0);
            boolean singleEditableRow = !selected.isEmpty()
                    && (selected.get(selected.size() - 1).getRowIndex() > 0);
            boolean hasGridCell = hasSelection && selected.stream()
                    .anyMatch(g -> (g.getColumnIndex() > 0) && (g.getRowIndex() > 0));
            LadderBlock singleBlock = singleCell ? selected.get(0).getBlock() : null;

            menuEditCut.setDisable(!hasSelection);
            menuEditCopy.setDisable(!hasSelection);
            menuEditPaste.setDisable(!singleCell || (cmd == null) || !cmd.hasCopyBuffer());
            menuEditDelete.setDisable(!hasSelection);
            menuEditBlock.setDisable(!singleCell);
            menuEditInvertBlock.setDisable(!singleCell || !isInvertibleBlock(singleBlock));
            menuEditCycleEdge.setDisable(!singleCell || !isEdgeCyclableBlock(singleBlock));

            boolean canWireLeft = singleCell && (selected.get(0).getColumnIndex() > 1);
            boolean canWireRight = singleCell && (selected.get(0).getColumnIndex() < (pane.getLadder().getColumn() - 1));
            boolean canWireUp = singleCell && (selected.get(0).getColumnIndex() > 1)
                    && (selected.get(0).getRowIndex() > 1);
            boolean canWireDown = singleCell && (selected.get(0).getColumnIndex() > 1)
                    && (selected.get(0).getRowIndex() < (pane.getLadder().getRow() - 1));
            menuEditWireLeft.setDisable(!canWireLeft);
            menuEditWireRight.setDisable(!canWireRight);
            menuEditWireUp.setDisable(!canWireUp);
            menuEditWireDown.setDisable(!canWireDown);
            menuEditWire.setDisable(!canWireLeft && !canWireRight && !canWireUp && !canWireDown);

            menuEditInsertRow.setDisable(!singleEditableRow);
            menuEditDeleteRow.setDisable(!singleEditableRow || (pane.getLadder().getRow() <= 2));
            boolean cycling = ladders_.isCycling();
            menuEditInsertColumn.setDisable(cycling || (pane == null)
                    || (pane.getLadder().getColumn() >= LadderCommand.MAX_GRID_COLUMNS));
            menuEditDeleteColumn.setDisable(cycling || !singleCell
                    || (pane.getLadder().getColumn() <= LadderCommand.MIN_GRID_COLUMNS));

            TreeItem<LadderTreeTableIo> treeSel = treeTableIo.getSelectionModel().getSelectedItem();
            boolean canFindTreeIo = treeTableIo.isFocused() && (treeSel != null)
                    && (treeSel.getParent() != null) && (treeSel.getParent().getParent() != null);
            menuEditFindUsages.setDisable(!hasGridCell && !canFindTreeIo);
            menuEditFindAddress.setDisable(tabLadder.getTabs().isEmpty());
            menuEditReplaceAddress.setDisable(cycling || tabLadder.getTabs().isEmpty());
        });
        menuEdit.setOnHidden((event) -> {
            menuEditUndo.setDisable(false);
            menuEditRedo.setDisable(false);
            menuEditCut.setDisable(false);
            menuEditCopy.setDisable(false);
            menuEditPaste.setDisable(false);
            menuEditDelete.setDisable(false);
            menuEditBlock.setDisable(false);
            menuEditInvertBlock.setDisable(false);
            menuEditCycleEdge.setDisable(false);
            menuEditWire.setDisable(false);
            menuEditWireLeft.setDisable(false);
            menuEditWireRight.setDisable(false);
            menuEditWireUp.setDisable(false);
            menuEditWireDown.setDisable(false);
            menuEditInsertRow.setDisable(false);
            menuEditDeleteRow.setDisable(false);
            menuEditInsertColumn.setDisable(false);
            menuEditDeleteColumn.setDisable(false);
            menuEditFindUsages.setDisable(false);
            menuEditFindAddress.setDisable(false);
            menuEditReplaceAddress.setDisable(false);
        });
        menuEditUndo.setOnAction((ActionEvent event) -> {
            closeCommandInput(false);
            Tab tab = selectedTab();
            LadderPane pane = selectedLadderPane();
            ladders_.undo(tab, pane);
            scheduleBlueprintRebuild();
        });
        menuEditRedo.setOnAction((ActionEvent event) -> {
            closeCommandInput(false);
            Tab tab = selectedTab();
            LadderPane pane = selectedLadderPane();
            ladders_.redo(tab, pane);
            scheduleBlueprintRebuild();
        });
        menuEditCut.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.X, false, true, false);
        });
        menuEditCopy.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.C, false, true, false);
        });
        menuEditPaste.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.V, false, true, false);
        });
        menuEditDelete.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.DELETE, false, false, false);
        });
        menuEditBlock.setOnAction((ActionEvent event) -> {
            Tab tab = selectedTab();
            LadderPane pane = selectedLadderPane();
            if ((tab != null) && (tab.getContent() instanceof ScrollPane scrollPane) && (pane != null)
                    && (pane.getPreviousGrids().size() == 1)) {
                LadderGrid grid = pane.getPreviousGrids().get(0);
                if (grid.getBlock() == LadderBlock.SCRIPT) {
                    openScriptEditorDialog(pane, scrollPane, grid);
                } else {
                    showCommandInput(pane, scrollPane, LadderPane.formatGridCommand(grid), true, null);
                }
            }
        });
        menuEditInvertBlock.setOnAction((ActionEvent event) -> {
            invertSelectedBlockInActivePane();
        });
        menuEditCycleEdge.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.SLASH, false, true, false);
        });
        menuEditWireLeft.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.LEFT, false, true, false);
        });
        menuEditWireRight.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.RIGHT, false, true, false);
        });
        menuEditWireUp.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.UP, false, true, false);
        });
        menuEditWireDown.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.DOWN, false, true, false);
        });
        menuEditInsertRow.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.INSERT, true, false, false);
        });
        menuEditDeleteRow.setOnAction((ActionEvent event) -> {
            dispatchPaneKey(KeyCode.DELETE, true, false, false);
        });
        menuEditInsertColumn.setOnAction((ActionEvent event) -> {
            Tab tab = selectedTab();
            LadderPane pane = selectedLadderPane();
            if ((tab != null) && (tab.getContent() instanceof ScrollPane scrollPane) && (pane != null)) {
                LadderGrid grid = pane.getPreviousGrids().isEmpty()
                        ? null
                        : pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1);
                insertColumnInActivePane(pane, scrollPane, grid);
            }
        });
        menuEditDeleteColumn.setOnAction((ActionEvent event) -> {
            Tab tab = selectedTab();
            LadderPane pane = selectedLadderPane();
            if ((tab != null) && (tab.getContent() instanceof ScrollPane scrollPane) && (pane != null)
                    && !pane.getPreviousGrids().isEmpty()) {
                LadderGrid grid = pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1);
                deleteColumnInActivePane(pane, scrollPane, grid);
            }
        });
        menuEditFindUsages.setOnAction((ActionEvent event) -> {
            if (!treeTableIo.isFocused() || !findSelectedTreeTableIo()) {
                dispatchPaneKey(KeyCode.F, false, true, false);
            }
        });
        menuEditFindAddress.setOnAction((ActionEvent event) -> {
            promptFindAddress();
        });
        menuEditReplaceAddress.setOnAction((ActionEvent event) -> {
            openReplaceAddressDialog(null);
        });

        // menu command
        populateCommandMenu();
        menuCommand.setOnShowing((event) -> {
            updateCommandMenuEnablement();
        });

        // menu tab
        menuTab.setOnShowing((event) -> {
            int count = tabLadder.getTabs().size();
            int selIdx = tabLadder.getSelectionModel().getSelectedIndex();
            boolean cycling = ladders_.isCycling();

            menuTabDuplicate.setDisable(cycling || (selIdx < 0));
            menuTabClose.setDisable(cycling || (count <= 0) || (selIdx < 0));
            menuTabRename.setDisable(selIdx < 0);
            menuTabGridSize.setDisable(cycling || (selIdx < 0));
            menuTabMoveLeft.setDisable(cycling || (selIdx <= 0));
            menuTabMoveRight.setDisable(cycling || (selIdx < 0) || (selIdx >= (count - 1)));
            menuTabPrevious.setDisable(count <= 1);
            menuTabNext.setDisable(count <= 1);
        });
        menuTab.setOnHidden((event) -> {
            boolean cycling = ladders_.isCycling();
            menuTabDuplicate.setDisable(cycling);
            menuTabClose.setDisable(cycling);
            menuTabRename.setDisable(false);
            menuTabGridSize.setDisable(cycling);
            menuTabMoveLeft.setDisable(cycling);
            menuTabMoveRight.setDisable(cycling);
            menuTabPrevious.setDisable(false);
            menuTabNext.setDisable(false);
        });
        menuTabNew.setOnAction((ActionEvent event) -> {
            ladders_.ladderNewTab();
        });
        menuTabDuplicate.setOnAction((ActionEvent event) -> {
            closeCommandInput(false);
            LadderPane pane = selectedLadderPane();
            if (!ladders_.isCycling() && (pane != null)) {
                ladders_.ladderDuplicateTab(pane);
            }
        });
        menuTabClose.setOnAction((ActionEvent event) -> {
            closeCommandInput(false);
            if (!ladders_.isCycling() && (selectedTab() != null)) {
                ladders_.ladderRemoveTab(tabLadder.getSelectionModel().getSelectedIndex());
            }
        });
        menuTabRename.setOnAction((ActionEvent event) -> {
            LadderPane pane = selectedLadderPane();
            if (pane != null) {
                ladders_.ladderChangeTabName(pane);
            }
        });
        menuTabGridSize.setOnAction((ActionEvent event) -> {
            promptTabGridSize(selectedLadderPane());
        });
        menuTabMoveLeft.setOnAction((ActionEvent event) -> {
            LadderPane pane = selectedLadderPane();
            if (!ladders_.isCycling() && (pane != null)) {
                ladders_.ladderMoveLeft(pane.getLadder());
            }
        });
        menuTabMoveRight.setOnAction((ActionEvent event) -> {
            LadderPane pane = selectedLadderPane();
            if (!ladders_.isCycling() && (pane != null)) {
                ladders_.ladderMoveRight(pane.getLadder());
            }
        });
        menuTabPrevious.setOnAction((ActionEvent event) -> {
            if (tabLadder.getTabs().size() > 1) {
                ladders_.ladderChangeSelectPrevious(tabLadder);
            }
        });
        menuTabNext.setOnAction((ActionEvent event) -> {
            if (tabLadder.getTabs().size() > 1) {
                ladders_.ladderChangeSelectNext(tabLadder);
            }
        });

        // menu view
        menuView.setOnShowing((event) -> {
            boolean ioVisible = splitIoLadder.getItems().contains(splitIoIo);
            boolean hasIoRoots = (treeTableIo.getRoot() != null) && !treeTableIo.getRoot().getChildren().isEmpty();
            menuViewToolbar.setSelected(toolbarVisible_);
            menuViewIoPanel.setSelected(ioVisible);
            menuViewStatusBar.setSelected(statusBar.isVisible());
            if (menuViewBlueprint != null) {
                menuViewBlueprint.setSelected(blueprintMode_);
            }
            menuViewZoomIn.setDisable(zoomLevel_ >= LadderSettingsStore.MAX_ZOOM - 1e-6);
            menuViewZoomOut.setDisable(zoomLevel_ <= LadderSettingsStore.MIN_ZOOM + 1e-6);
            menuViewZoomReset.setDisable(Math.abs(zoomLevel_ - LadderSettingsStore.DEFAULT_ZOOM) < 1e-6);
            menuViewExpandAllIo.setDisable(!ioVisible || !hasIoRoots);
            menuViewCollapseAllIo.setDisable(!ioVisible || !hasIoRoots);
            menuViewClearFindResults.setDisable(tableIo.getItems().isEmpty());
            updateLanguageMenuSelection();
        });
        menuViewToolbar.setOnAction((ActionEvent event) -> {
            setToolbarVisible(menuViewToolbar.isSelected());
        });
        menuViewIoPanel.setOnAction((ActionEvent event) -> {
            setIoPanelVisible(menuViewIoPanel.isSelected());
        });
        menuViewStatusBar.setOnAction((ActionEvent event) -> {
            setStatusBarVisible(menuViewStatusBar.isSelected());
        });
        if (menuViewBlueprint != null) {
            menuViewBlueprint.setOnAction((ActionEvent event) -> {
                setBlueprintMode(menuViewBlueprint.isSelected());
            });
        }
        menuViewZoomIn.setOnAction((ActionEvent event) -> applyZoom(zoomLevel_ + 0.1));
        menuViewZoomOut.setOnAction((ActionEvent event) -> applyZoom(zoomLevel_ - 0.1));
        menuViewZoomReset.setOnAction((ActionEvent event) -> applyZoom(LadderSettingsStore.DEFAULT_ZOOM));
        menuViewExpandAllIo.setOnAction((ActionEvent event) -> setAllIoExpanded(true));
        menuViewCollapseAllIo.setOnAction((ActionEvent event) -> setAllIoExpanded(false));
        menuViewClearFindResults.setOnAction((ActionEvent event) -> {
            tableIo.getItems().clear();
        });
        themeToggleGroup_ = new ToggleGroup();
        menuViewThemeLight.setToggleGroup(themeToggleGroup_);
        menuViewThemeDark.setToggleGroup(themeToggleGroup_);
        menuViewThemeLight.setOnAction((ActionEvent event) -> applyTheme(LadderTheme.LIGHT));
        menuViewThemeDark.setOnAction((ActionEvent event) -> applyTheme(LadderTheme.DARK));
        menuViewConsole.setOnAction((ActionEvent event) -> {
            ConsoleViewerWindow.show(stage_, icons_, getThemeStylesheetUrl());
        });
        languageToggleGroup_ = new ToggleGroup();
        menuViewLanguageAuto.setToggleGroup(languageToggleGroup_);
        menuViewLanguageEnglish.setToggleGroup(languageToggleGroup_);
        menuViewLanguageJapanese.setToggleGroup(languageToggleGroup_);
        menuViewLanguageAuto.setOnAction((ActionEvent event) -> I18n.setLanguage(I18n.LANG_AUTO));
        menuViewLanguageEnglish.setOnAction((ActionEvent event) -> I18n.setLanguage(I18n.LANG_EN));
        menuViewLanguageJapanese.setOnAction((ActionEvent event) -> I18n.setLanguage(I18n.LANG_JA));
        updateLanguageMenuSelection();
        if (languageListener_ == null) {
            languageListener_ = locale -> runRefreshLocalizedUi();
            I18n.addListener(languageListener_);
        }

        // menu tools
        menuTools.setOnShowing((event) -> {
            boolean cycling = ladders_.isCycling();
            menuToolsRun.setDisable(cycling);
            menuToolsStop.setDisable(!cycling);
            menuToolsStep.setDisable(cycling);
            menuToolsToggleValue.setDisable(!canToggleSelectedBlockValue());
            menuToolsUnusedIo.setDisable(cycling);
            menuToolsScriptEnable.setSelected(ladders_.isScriptEnable());
        });
        menuTools.setOnHidden((event) -> {
            menuToolsToggleValue.setDisable(false);
            menuToolsUnusedIo.setDisable(false);
        });
        menuToolsConnect.setOnAction((ActionEvent event) -> {
            ladders_.connectLadder();
        });
        menuToolsRun.setOnAction((ActionEvent event) -> {
            if (!ladders_.isCycling() && ((ladders_.getLadders() == null) || ladders_.needsReconnect())
                    && !ladders_.connectLadder()) {
                return;
            }
            ladders_.runStartLadder();
        });
        menuToolsStop.setOnAction((ActionEvent event) -> {
            ladders_.stopLadder();
        });
        menuToolsStep.setOnAction((ActionEvent event) -> {
            ladders_.stepLadder();
        });
        menuToolsToggleValue.setOnAction((ActionEvent event) -> {
            toggleSelectedBlockValue();
        });
        menuToolsResetAllIo.setOnAction((ActionEvent event) -> {
            ladders_.resetAllIo();
        });
        menuToolsResetCycleStats.setOnAction((ActionEvent event) -> {
            ladders_.resetCycleStatistics();
        });
        menuToolsDiagnostics.setOnAction((ActionEvent event) -> {
            LadderIoToolsDialogs.showDiagnosticsDialog(stage_, icons_, currentTheme_, ladders_,
                    this::jumpToCellInActiveView);
        });
        menuToolsUnusedIo.setOnAction((ActionEvent event) -> {
            LadderIoToolsDialogs.showUnusedIoDialog(stage_, icons_, currentTheme_, ladders_);
            refreshIoFilter();
        });
        menuToolsSoemMonitor.setOnAction((ActionEvent event) -> {
            SoemMonitorDialog.show(stage_, icons_, currentTheme_, ladders_);
        });
        menuToolsIdealCycleTime.setOnAction((ActionEvent event) -> {
            promptIdealCycleTime();
        });
        menuToolsHistoryLimit.setOnAction((ActionEvent event) -> {
            promptHistoryLimit();
        });
        menuToolsScriptEnable.setOnAction((ActionEvent event) -> {
            ladders_.setScriptEnable(menuToolsScriptEnable.isSelected());
        });

        // menu help
        menuHelpShortcuts.setOnAction((ActionEvent event) -> {
            LadderHelpDialogs.showShortcutsDialog(stage_, icons_, currentTheme_);
        });
        menuHelpCommands.setOnAction((ActionEvent event) -> {
            LadderHelpDialogs.showCommandReferenceDialog(stage_, icons_, currentTheme_);
        });
        menuHelpLicenses.setOnAction((ActionEvent event) -> {
            if (stageSettingsPlugin_ != null) {
                stageSettingsPlugin_.showLicenses();
            } else {
                LadderHelpDialogs.showLicensesDialog(stage_, icons_, currentTheme_);
            }
        });
        menuHelpAbout.setOnAction((ActionEvent event) -> {
            LadderHelpDialogs.showAboutDialog(stage_, icons_, currentTheme_);
        });

        // toolbar
        btnToolNew.setOnAction(e -> menuFileNew.fire());
        btnToolOpen.setOnAction(e -> menuFileOpen.fire());
        btnToolSave.setOnAction(e -> menuFileSave.fire());
        btnToolUndo.setOnAction(e -> menuEditUndo.fire());
        btnToolRedo.setOnAction(e -> menuEditRedo.fire());
        btnToolConnect.setOnAction(e -> menuToolsConnect.fire());
        btnToolRun.setOnAction(e -> menuToolsRun.fire());
        btnToolStop.setOnAction(e -> menuToolsStop.fire());
        if (btnToolStep != null) {
            btnToolStep.setOnAction(e -> menuToolsStep.fire());
        }
        if (btnToolResetIo != null) {
            btnToolResetIo.setOnAction(e -> menuToolsResetAllIo.fire());
        }
        if (btnToolBlueprint != null) {
            btnToolBlueprint.setOnAction(e -> setBlueprintMode(btnToolBlueprint.isSelected()));
        }
        btnToolZoomOut.setOnAction(e -> applyZoom(zoomLevel_ - 0.1));
        btnToolZoomIn.setOnAction(e -> applyZoom(zoomLevel_ + 0.1));
        btnToolZoomReset.setOnAction(e -> applyZoom(LadderSettingsStore.DEFAULT_ZOOM));
        btnToolTheme.setOnAction(e -> applyTheme(
                (currentTheme_ == LadderTheme.DARK) ? LadderTheme.LIGHT : LadderTheme.DARK));
        btnToolConsole.setOnAction(e -> menuViewConsole.fire());

        // io
        treeTableIo.setRowFactory(tv -> new TreeTableRow<>() {
            private final Tooltip rowTooltip = new Tooltip();

            @Override
            protected void updateItem(LadderTreeTableIo item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || (item == null) || (getTreeItem() == null)
                        || (getTreeItem().getParent() == null)
                        || (getTreeItem().getParent() == tv.getRoot())) {
                    setTooltip(null);
                    return;
                }
                String tip = buildIoRowTooltip(item.getAddress());
                if ((tip != null) && !tip.isEmpty()) {
                    rowTooltip.setText(tip);
                    setTooltip(rowTooltip);
                } else {
                    setTooltip(null);
                }
            }
        });
        treeTableIo.setOnContextMenuRequested((ContextMenuEvent event) -> {
            if (activeContextMenu_ != null) {
                activeContextMenu_.hide();
            }
            activeContextMenu_ = LadderContextMenuBuilder.buildIoTreeContextMenu(this, ladders_, treeTableIo);
            if (!activeContextMenu_.getItems().isEmpty()) {
                activeContextMenu_.show(treeTableIo, event.getScreenX(), event.getScreenY());
            }
            event.consume();
        });
        treeTableIo.setOnKeyPressed((KeyEvent event) -> {
            if (!event.isShiftDown() && event.isShortcutDown() && !event.isAltDown()) {
                if (event.getCode() == KeyCode.F) {
                    if (findSelectedTreeTableIo()) {
                        event.consume();
                    }
                }
            } else if (!event.isShortcutDown() && !event.isAltDown()) {
                if (event.getCode() == KeyCode.DELETE) {
                    event.consume();
                }
            }
        });
        treeTableIoAddress.setCellFactory((param) -> {
            return new TextFieldTreeTableCell<>(new LadderAddressStringConverter());
        });
        treeTableIoAddress.setCellValueFactory((param) -> {
            return param.getValue().getValue().addressProperty();
        });
        treeTableIoAddress.setOnEditCommit((event) -> {
            if ((event.getOldValue() != null) && (event.getNewValue() != null)
                    && !event.getOldValue().equals(event.getNewValue())) {
                TreeItem<LadderTreeTableIo> parent = event.getRowValue().getParent();

                if (parent == event.getTreeTableView().getRoot()) {
                    // tab name
                    int idx;
                    ObservableList<TreeItem<LadderTreeTableIo>> ovTreeTable = event.getTreeTableView().getRoot()
                            .getChildren();
                    for (idx = 0; idx < ovTreeTable.size(); idx++) {
                        if (ovTreeTable.get(idx) == event.getRowValue()) {
                            break;
                        }
                    }
                    if ((LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX < idx) && (idx < ovTreeTable.size())
                            && ladders_.ladderChangeTabName(idx, event.getNewValue())) {
                        return;
                    }
                } else {
                    // address
                    int idx;
                    ObservableList<TreeItem<LadderTreeTableIo>> ovTreeTable = event.getTreeTableView().getRoot()
                            .getChildren();
                    for (idx = 0; idx < ovTreeTable.size(); idx++) {
                        if (ovTreeTable.get(idx) == parent) {
                            break;
                        }
                    }
                    if (idx < ovTreeTable.size()) {
                        int oldIdx = LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
                        if (event.getOldValue().startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
                            oldIdx = idx;
                        }

                        int newIdx = LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
                        if (event.getNewValue().startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
                            newIdx = idx;
                        }

                        ladders_.changeAddress(oldIdx, event.getOldValue(), newIdx, event.getNewValue());
                    }
                }
            }
            treeTableIo.refresh();
        });
        treeTableIoComment.setCellFactory((param) -> new TextFieldTreeTableCell<>(new LadderCommentStringConverter()) {
            @Override
            public void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || (item == null)) {
                    ((LadderCommentStringConverter) getConverter()).toString("");
                    setText(null);
                }
            }
        });
        treeTableIoComment.setCellValueFactory((param) -> {
            return param.getValue().getValue().commentProperty();
        });
        treeTableIoComment.setOnEditCommit((event) -> {
            if ((event.getOldValue() != null) && (event.getNewValue() != null)
                    && !event.getOldValue().equals(event.getNewValue())) {
                TreeItem<LadderTreeTableIo> parent = event.getRowValue().getParent();

                if ((parent != null) && (parent != event.getTreeTableView().getRoot())) {
                    // comment
                    int idx;
                    ObservableList<TreeItem<LadderTreeTableIo>> ovTreeTable = event.getTreeTableView().getRoot()
                            .getChildren();
                    for (idx = 0; idx < ovTreeTable.size(); idx++) {
                        if (ovTreeTable.get(idx) == parent) {
                            break;
                        }
                    }
                    if ((idx < ovTreeTable.size()) && ladders_.changeComment(idx,
                            event.getRowValue().getValue().getAddress(), event.getNewValue())) {
                        return;
                    }
                }
            }
            treeTableIo.refresh();
        });
        treeTableIoValue.setCellFactory((param) -> new TextFieldTreeTableCell<>(new LadderValueStringConverter()) {
            @Override
            public void updateItem(Double item, boolean empty) {
                LadderValueStringConverter conv = (LadderValueStringConverter) getConverter();
                TreeTableRow<LadderTreeTableIo> row = getTableRow();
                LadderTreeTableIo rowIo = (row != null) ? row.getItem() : null;
                int radix = (rowIo != null) ? rowIo.getDisplayRadix() : LadderNumber.RADIX_DECIMAL;
                conv.setRadix(radix);
                super.updateItem(item, empty);
                if (empty || (item == null)) {
                    setText(null);
                } else if (!isEditing()) {
                    setText(LadderNumber.formatDisplay(item, radix));
                }
            }

            @Override
            public void commitEdit(Double newValue) {
                LadderValueStringConverter conv = (LadderValueStringConverter) getConverter();
                TreeTableRow<LadderTreeTableIo> row = getTableRow();
                LadderTreeTableIo rowIo = (row != null) ? row.getItem() : null;
                if (rowIo != null) {
                    rowIo.setDisplayRadix(conv.getRadix());
                }
                super.commitEdit(newValue);
            }
        });
        treeTableIoValue.setCellValueFactory((param) -> {
            return param.getValue().getValue().valueProperty().asObject();
        });
        treeTableIoValue.setOnEditCommit((event) -> {
            if ((event.getOldValue() != null) && (event.getNewValue() != null)) {
                TreeItem<LadderTreeTableIo> parent = event.getRowValue().getParent();

                if ((parent != null) && (parent != event.getTreeTableView().getRoot())) {
                    ObservableList<TreeItem<LadderTreeTableIo>> ovTreeTable = event.getTreeTableView().getRoot()
                            .getChildren();
                    int idx;
                    for (idx = 0; idx < ovTreeTable.size(); idx++) {
                        if (ovTreeTable.get(idx) == parent) {
                            break;
                        }
                    }
                    if (idx < ovTreeTable.size()) {
                        String ioAddress = event.getRowValue().getValue().getAddress();
                        if ((ioAddress != null) && !ioAddress.isEmpty()) {
                            int targetIdx = ioAddress.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                                    ? idx
                                    : LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX;
                            ladders_.setValue(targetIdx, ioAddress, event.getNewValue());
                            if (!ladders_.isCycling()) {
                                refreshLadder();
                            }
                            treeTableIo.refresh();
                            return;
                        }
                    }
                }
            }
            treeTableIo.refresh();
        });
        tableIo.setOnKeyPressed((KeyEvent event) -> {
            if (!event.isShortcutDown() && !event.isAltDown() && (event.getCode() == KeyCode.DELETE)) {
                event.consume();
            }
        });
        tableIo.setOnKeyReleased((KeyEvent event) -> {
            switch (event.getCode()) {
                case UP:
                case DOWN:
                    event.consume();
                    jumpToTableIo(tableIo.getSelectionModel().getSelectedItem());
                    break;
                default:
                    break;
            }
        });
        tableIo.setOnMouseClicked((MouseEvent event) -> {
            event.consume();
            if (event.getClickCount() == 1) {
                jumpToTableIo(tableIo.getSelectionModel().getSelectedItem());
            }
        });
        tableIoName.setCellValueFactory((param) -> {
            return param.getValue().nameProperty();
        });
        tableIoAddress.setCellValueFactory((param) -> {
            return param.getValue().addressProperty();
        });
        tableIoBlock.setCellValueFactory((param) -> {
            return param.getValue().blockProperty();
        });
        tableIoPosition.setCellValueFactory((param) -> {
            return param.getValue().positionProperty();
        });
        tableIo.setOnContextMenuRequested((ContextMenuEvent event) -> {
            if (activeContextMenu_ != null) {
                activeContextMenu_.hide();
            }
            activeContextMenu_ = LadderContextMenuBuilder.buildFindTableContextMenu(this, tableIo);
            if (!activeContextMenu_.getItems().isEmpty()) {
                activeContextMenu_.show(tableIo, event.getScreenX(), event.getScreenY());
            }
            event.consume();
        });
        if (btnClearFindResults != null) {
            btnClearFindResults.setOnAction(e -> tableIo.getItems().clear());
        }

        if (tableIoFiltered != null) {
            tableIoFilteredScope.setCellValueFactory(p -> p.getValue().scope_);
            tableIoFilteredAddress.setCellValueFactory(p -> p.getValue().address_);
            tableIoFilteredComment.setCellValueFactory(p -> p.getValue().comment_);
            tableIoFilteredValue.setCellValueFactory(p -> p.getValue().value_);
            tableIoFiltered.setOnMouseClicked((MouseEvent event) -> {
                if (event.getClickCount() == 2) {
                    IoFilteredRow row = tableIoFiltered.getSelectionModel().getSelectedItem();
                    if ((row != null) && (row.sourceItem_ != null) && (row.sourceItem_.getAddress() != null)) {
                        String addr = row.sourceItem_.getAddress();
                        tableIo.getItems().clear();
                        if (addr.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX) && (row.groupIdx_ > 0)) {
                            int tabIdx = row.groupIdx_ - 1;
                            if ((tabIdx >= 0) && (tabIdx < tabLadder.getTabs().size())
                                    && (tabLadder.getTabs().get(tabIdx).getContent() instanceof ScrollPane sp)
                                    && (sp.getContent() instanceof LadderPane lp)) {
                                addMatchingAddressRows(lp, addr);
                            }
                        } else {
                            for (Tab tab : tabLadder.getTabs()) {
                                if ((tab.getContent() instanceof ScrollPane sp)
                                        && (sp.getContent() instanceof LadderPane lp)) {
                                    addMatchingAddressRows(lp, addr);
                                }
                            }
                        }
                    }
                }
            });
        }
        if (txtIoFilter != null) {
            txtIoFilter.textProperty().addListener((obs, o, n) -> refreshIoFilter());
        }

        // ladder
        tabLadder.getTabs().addListener((ListChangeListener<Tab>) change -> {
            while (change.next()) {
                if (change.wasAdded()) {
                    for (Tab addedTab : change.getAddedSubList()) {
                        attachTabEnhancements(addedTab);
                    }
                }
            }
            scheduleBlueprintRebuild();
        });
        for (Tab existingTab : tabLadder.getTabs()) {
            attachTabEnhancements(existingTab);
        }
        tabLadder.addEventFilter(ScrollEvent.SCROLL, (ScrollEvent event) -> {
            if (event.isControlDown() || event.isShortcutDown()) {
                double delta = (event.getDeltaY() > 0.0) ? 0.1 : ((event.getDeltaY() < 0.0) ? -0.1 : 0.0);
                if (delta != 0.0) {
                    applyZoom(zoomLevel_ + delta);
                    event.consume();
                }
            }
        });
        tabLadder.addEventFilter(KeyEvent.KEY_PRESSED, (KeyEvent event) -> {
            if ((tabLadder.getSelectionModel().getSelectedItem() != null) && ladders_.isEditorKey(event)) {
                event.consume();
                ScrollPane scrollPane = (ScrollPane) tabLadder.getSelectionModel().getSelectedItem().getContent();
                LadderPane pane = (LadderPane) scrollPane.getContent();
                ladders_.onKeyPressed(pane, event, scrollPane);
            }
        });
        tabLadder.addEventFilter(KeyEvent.KEY_TYPED, (KeyEvent event) -> {
            if (tabLadder.getSelectionModel().getSelectedItem() != null) {
                ScrollPane scrollPane = (ScrollPane) tabLadder.getSelectionModel().getSelectedItem().getContent();
                LadderPane pane = (LadderPane) scrollPane.getContent();
                if (ladders_.onKeyTyped(pane, event, scrollPane)) {
                    event.consume();
                }
            }
        });
        tabLadder.addEventFilter(MouseEvent.MOUSE_PRESSED, (MouseEvent event) -> {
            if (isCommandInputActive()) {
                closeCommandInput(false);
            }
        });
        tabLadder.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (isCommandInputActive()) {
                closeCommandInput(false);
            }
            scheduleBlueprintRebuild();
        });

        // inline command input
        txtCommandInput.setOnAction((ActionEvent event) -> commitCommandInput());
        btnCommandInputOk.setOnAction((ActionEvent event) -> commitCommandInput());
        btnCommandInputCancel.setOnAction((ActionEvent event) -> closeCommandInput(true));
        if (btnCommandInputScript != null) {
            btnCommandInputScript.setOnAction((ActionEvent event) -> {
                LadderPane pane = commandInputPane_;
                ScrollPane sp = commandInputScrollPane_;
                LadderGrid grid = commandInputGrid_;
                if ((pane != null) && (grid != null)) {
                    String typed = txtCommandInput.getText();
                    if ((grid.getBlock() != LadderBlock.SCRIPT) && (typed != null) && !typed.trim().isEmpty()) {
                        String[] tokens = typed.trim().split("\\s+", 3);
                        if ((tokens.length >= 2) && tokens[0].equalsIgnoreCase("SCR")
                                && ((grid.getAddress() == null) || grid.getAddress().isEmpty())) {
                            grid.setAddress(tokens[1]);
                        }
                    }
                    openScriptEditorDialog(pane, sp, grid);
                }
            });
        }
        LadderAddressCompleter.attach(txtCommandInput, this::collectAddressSuggestions, this::isCommandInputActive);
        txtCommandInput.textProperty().addListener((obs, oldVal, newVal) -> {
            if (isCommandInputActive()) {
                lblCommandInputHint.setText(LadderCommandCatalog.hintForInput(newVal));
                lblCommandInputHint.getStyleClass().remove("command-input-error");
                updateCommandScriptButton(newVal);
            }
        });
        txtCommandInput.addEventFilter(KeyEvent.KEY_PRESSED, (KeyEvent event) -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                event.consume();
                closeCommandInput(true);
            }
        });
        boxCommandInput.addEventHandler(KeyEvent.KEY_PRESSED, (KeyEvent event) -> {
            if (boxCommandInput.isVisible() && (event.isShortcutDown() || event.isAltDown()
                    || (event.getCode() == KeyCode.DELETE) || (event.getCode() == KeyCode.INSERT)
                    || event.getCode().isFunctionKey())) {
                event.consume();
            }
        });
    }

    private void attachTabEnhancements(Tab tab) {
        if (tab == null) {
            return;
        }
        ContextMenu placeholder = new ContextMenu();
        placeholder.setOnShowing(e -> {
            ContextMenu built = LadderContextMenuBuilder.buildTabContextMenu(this, ladders_, tabLadder, tab);
            placeholder.getItems().setAll(built.getItems());
        });
        tab.setContextMenu(placeholder);
        if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane)) {
            if (Math.abs(zoomLevel_ - LadderSettingsStore.DEFAULT_ZOOM) > 1e-6) {
                pane.applyZoom(zoomLevel_, sp);
            }
        }
    }

    private String buildIoRowTooltip(String address) {
        if ((address == null) || address.isEmpty() || (ladders_ == null)) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (LadderRegisterSoemIo reg : ladders_.getRegisterSoemIn()) {
            if (address.equals(reg.address())) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(I18n.get("ladder.io.tooltip.soem", "IN", reg.slave(), reg.bitsOffset(),
                        "0x" + Long.toHexString(reg.bitsMask()).toUpperCase(Locale.ROOT)));
            }
        }
        for (LadderRegisterSoemIo reg : ladders_.getRegisterSoemOut()) {
            if (address.equals(reg.address())) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(I18n.get("ladder.io.tooltip.soem", "OUT", reg.slave(), reg.bitsOffset(),
                        "0x" + Long.toHexString(reg.bitsMask()).toUpperCase(Locale.ROOT)));
            }
        }
        String bounds = ladders_.getTelemetry().formatWritableBounds(address);
        if (bounds != null) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(I18n.get("ladder.io.tooltip.bounds", bounds));
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    private void runRefreshLocalizedUi() {
        if (Platform.isFxApplicationThread()) {
            refreshLocalizedUi();
        } else {
            Platform.runLater(this::refreshLocalizedUi);
        }
    }

    private void updateLanguageMenuSelection() {
        if ((menuViewLanguageAuto == null) || (menuViewLanguageEnglish == null)
                || (menuViewLanguageJapanese == null)) {
            return;
        }
        String setting = I18n.getLanguageSetting();
        if (I18n.LANG_EN.equals(setting)) {
            menuViewLanguageEnglish.setSelected(true);
        } else if (I18n.LANG_JA.equals(setting)) {
            menuViewLanguageJapanese.setSelected(true);
        } else {
            menuViewLanguageAuto.setSelected(true);
        }
    }

    private void refreshLocalizedUi() {
        // menu file
        menuFile.setText(I18n.get("menu.file"));
        menuFileNew.setText(I18n.get("menu.file.new"));
        menuFileOpen.setText(I18n.get("menu.file.open"));
        menuFileOpenRecent.setText(I18n.get("menu.file.openRecent"));
        menuFileRecentClear.setText(I18n.get("menu.file.recentClear"));
        menuFileSave.setText(I18n.get("menu.file.save"));
        menuFileSaveAs.setText(I18n.get("menu.file.saveAs"));
        menuFileExportPdf.setText(I18n.get("menu.file.exportPdf"));
        menuFileDifference.setText(I18n.get("menu.file.difference"));
        menuFileClose.setText(I18n.get("menu.file.close"));

        // menu edit
        menuEdit.setText(I18n.get("menu.edit"));
        menuEditUndo.setText(I18n.get("menu.edit.undo"));
        menuEditRedo.setText(I18n.get("menu.edit.redo"));
        menuEditCut.setText(I18n.get("menu.edit.cut"));
        menuEditCopy.setText(I18n.get("menu.edit.copy"));
        menuEditPaste.setText(I18n.get("menu.edit.paste"));
        menuEditDelete.setText(I18n.get("menu.edit.delete"));
        menuEditBlock.setText(I18n.get("menu.edit.block"));
        menuEditInvertBlock.setText(I18n.get("menu.edit.invertBlock"));
        menuEditCycleEdge.setText(I18n.get("menu.edit.cycleEdge"));
        menuEditWire.setText(I18n.get("menu.edit.wire"));
        menuEditWireLeft.setText(I18n.get("menu.edit.wireLeft"));
        menuEditWireRight.setText(I18n.get("menu.edit.wireRight"));
        menuEditWireUp.setText(I18n.get("menu.edit.wireUp"));
        menuEditWireDown.setText(I18n.get("menu.edit.wireDown"));
        menuEditInsertRow.setText(I18n.get("menu.edit.insertRow"));
        menuEditDeleteRow.setText(I18n.get("menu.edit.deleteRow"));
        menuEditInsertColumn.setText(I18n.get("menu.edit.insertColumn"));
        menuEditDeleteColumn.setText(I18n.get("menu.edit.deleteColumn"));
        menuEditFindUsages.setText(I18n.get("menu.edit.findUsages"));
        menuEditFindAddress.setText(I18n.get("menu.edit.findAddress"));
        menuEditReplaceAddress.setText(I18n.get("menu.edit.replaceAddress"));

        // menu command
        menuCommand.setText(I18n.get("menu.command"));
        populateCommandMenu();

        // menu tab
        menuTab.setText(I18n.get("menu.tab"));
        menuTabNew.setText(I18n.get("menu.tab.new"));
        menuTabDuplicate.setText(I18n.get("menu.tab.duplicate"));
        menuTabClose.setText(I18n.get("menu.tab.close"));
        menuTabRename.setText(I18n.get("menu.tab.rename"));
        menuTabGridSize.setText(I18n.get("menu.tab.gridSize"));
        menuTabMoveLeft.setText(I18n.get("menu.tab.moveLeft"));
        menuTabMoveRight.setText(I18n.get("menu.tab.moveRight"));
        menuTabPrevious.setText(I18n.get("menu.tab.previous"));
        menuTabNext.setText(I18n.get("menu.tab.next"));

        // menu view
        menuView.setText(I18n.get("menu.view"));
        menuViewToolbar.setText(I18n.get("menu.view.toolbar"));
        menuViewIoPanel.setText(I18n.get("menu.view.ioPanel"));
        menuViewStatusBar.setText(I18n.get("menu.view.statusBar"));
        if (menuViewBlueprint != null) {
            menuViewBlueprint.setText(I18n.get("menu.view.blueprint"));
        }
        menuViewZoomIn.setText(I18n.get("menu.view.zoomIn"));
        menuViewZoomOut.setText(I18n.get("menu.view.zoomOut"));
        menuViewZoomReset.setText(I18n.get("menu.view.zoomReset"));
        menuViewExpandAllIo.setText(I18n.get("menu.view.expandAllIo"));
        menuViewCollapseAllIo.setText(I18n.get("menu.view.collapseAllIo"));
        menuViewClearFindResults.setText(I18n.get("menu.view.clearFindResults"));
        menuViewTheme.setText(I18n.get("menu.view.theme"));
        menuViewThemeLight.setText(I18n.get("menu.view.theme.light"));
        menuViewThemeDark.setText(I18n.get("menu.view.theme.dark"));
        menuViewLanguage.setText(I18n.get("menu.view.language"));
        menuViewLanguageAuto.setText(I18n.get("menu.view.language.auto"));
        menuViewLanguageEnglish.setText(I18n.get("menu.view.language.en"));
        menuViewLanguageJapanese.setText(I18n.get("menu.view.language.ja"));
        menuViewConsole.setText(I18n.get("menu.view.console"));
        updateLanguageMenuSelection();

        // menu tools
        menuTools.setText(I18n.get("menu.tools"));
        menuToolsConnect.setText(I18n.get("menu.tools.connect"));
        menuToolsRun.setText(I18n.get("menu.tools.run"));
        menuToolsStop.setText(I18n.get("menu.tools.stop"));
        menuToolsStep.setText(I18n.get("menu.tools.step"));
        menuToolsToggleValue.setText(I18n.get("menu.tools.toggleValue"));
        menuToolsResetAllIo.setText(I18n.get("menu.tools.resetAllIo"));
        menuToolsResetCycleStats.setText(I18n.get("menu.tools.resetCycleStats"));
        menuToolsDiagnostics.setText(I18n.get("menu.tools.diagnostics"));
        menuToolsUnusedIo.setText(I18n.get("menu.tools.unusedIo"));
        menuToolsSoemMonitor.setText(I18n.get("menu.tools.soemMonitor"));
        menuToolsIdealCycleTime.setText(I18n.get("menu.tools.idealCycleTime"));
        menuToolsHistoryLimit.setText(I18n.get("menu.tools.historyLimit"));
        menuToolsScriptEnable.setText(I18n.get("menu.tools.scriptEnable"));

        // menu help
        menuHelp.setText(I18n.get("menu.help"));
        menuHelpShortcuts.setText(I18n.get("menu.help.shortcuts"));
        menuHelpCommands.setText(I18n.get("menu.help.commands"));
        menuHelpLicenses.setText(I18n.get("menu.help.licenses"));
        menuHelpAbout.setText(I18n.get("menu.help.about"));

        // toolbar
        btnToolNew.setText(I18n.get("ladder.toolbar.new"));
        btnToolNew.setTooltip(new Tooltip(I18n.get("menu.file.new") + " (Ctrl+N)"));
        btnToolOpen.setText(I18n.get("ladder.toolbar.open"));
        btnToolOpen.setTooltip(new Tooltip(I18n.get("menu.file.open") + " (Ctrl+O)"));
        btnToolSave.setText(I18n.get("ladder.toolbar.save"));
        btnToolSave.setTooltip(new Tooltip(I18n.get("menu.file.save") + " (Ctrl+S)"));
        btnToolUndo.setText(I18n.get("ladder.toolbar.undo"));
        btnToolUndo.setTooltip(new Tooltip(I18n.get("menu.edit.undo") + " (Ctrl+Z)"));
        btnToolRedo.setText(I18n.get("ladder.toolbar.redo"));
        btnToolRedo.setTooltip(new Tooltip(I18n.get("menu.edit.redo") + " (Ctrl+Y)"));
        btnToolConnect.setText(I18n.get("ladder.toolbar.connect"));
        btnToolConnect.setTooltip(new Tooltip(I18n.get("menu.tools.connect") + " (F7)"));
        btnToolRun.setText(I18n.get("ladder.toolbar.run"));
        btnToolRun.setTooltip(new Tooltip(I18n.get("menu.tools.run") + " (F5)"));
        btnToolStop.setText(I18n.get("ladder.toolbar.stop"));
        btnToolStop.setTooltip(new Tooltip(I18n.get("menu.tools.stop") + " (Shift+F5)"));
        if (btnToolStep != null) {
            btnToolStep.setText(I18n.get("ladder.toolbar.step"));
            btnToolStep.setTooltip(new Tooltip(I18n.get("menu.tools.step") + " (F10)"));
        }
        if (btnToolResetIo != null) {
            btnToolResetIo.setText(I18n.get("ladder.toolbar.resetIo"));
            btnToolResetIo.setTooltip(new Tooltip(I18n.get("menu.tools.resetAllIo") + " (Ctrl+Shift+R)"));
        }
        if (btnToolBlueprint != null) {
            btnToolBlueprint.setText(I18n.get("ladder.toolbar.blueprint"));
            btnToolBlueprint.setTooltip(new Tooltip(I18n.get("ladder.toolbar.blueprintTooltip")));
        }
        btnToolZoomOut.setTooltip(new Tooltip(I18n.get("menu.view.zoomOut") + " (Ctrl+-)"));
        btnToolZoomIn.setTooltip(new Tooltip(I18n.get("menu.view.zoomIn") + " (Ctrl+=)"));
        btnToolZoomReset.setTooltip(new Tooltip(I18n.get("menu.view.zoomReset") + " (Ctrl+0)"));
        btnToolTheme.setText(I18n.get((currentTheme_ == LadderTheme.DARK)
                ? "ladder.toolbar.themeLight"
                : "ladder.toolbar.themeDark"));
        btnToolTheme.setTooltip(new Tooltip(I18n.get("menu.view.theme")));
        btnToolConsole.setText(I18n.get("ladder.toolbar.console"));
        btnToolConsole.setTooltip(new Tooltip(I18n.get("menu.view.console") + " (Ctrl+Shift+C)"));

        // inline command input
        txtCommandInput.setPromptText(I18n.get("ladder.input.prompt"));
        btnCommandInputScript.setText(I18n.get("ladder.input.script"));
        btnCommandInputOk.setText(I18n.get("ladder.input.ok"));
        btnCommandInputCancel.setText(I18n.get("ladder.input.cancel"));
        if (isCommandInputActive()) {
            lblCommandInputHint.setText(LadderCommandCatalog.hintForInput(txtCommandInput.getText()));
            lblCommandInputHint.getStyleClass().remove("command-input-error");
        }

        // io headers & global root label
        lblIoPanelHeader.setText(I18n.get("ladder.panel.io"));
        txtIoFilter.setPromptText(I18n.get("ladder.panel.ioFilterPrompt"));
        lblFindResultsHeader.setText(I18n.get("ladder.panel.findResults"));
        btnClearFindResults.setText(I18n.get("ladder.panel.clear"));
        treeTableIoAddress.setText(I18n.get("ladder.col.address"));
        treeTableIoComment.setText(I18n.get("ladder.col.comment"));
        treeTableIoValue.setText(I18n.get("ladder.col.value"));
        tableIoFilteredScope.setText(I18n.get("ladder.col.name"));
        tableIoFilteredAddress.setText(I18n.get("ladder.col.address"));
        tableIoFilteredComment.setText(I18n.get("ladder.col.comment"));
        tableIoFilteredValue.setText(I18n.get("ladder.col.value"));
        tableIoName.setText(I18n.get("ladder.col.name"));
        tableIoAddress.setText(I18n.get("ladder.col.address"));
        tableIoBlock.setText(I18n.get("ladder.col.block"));
        tableIoPosition.setText(I18n.get("ladder.col.position"));
        if (treeTableIo.getRoot() != null) {
            ObservableList<TreeItem<LadderTreeTableIo>> roots = treeTableIo.getRoot().getChildren();
            if ((roots != null) && (roots.size() > LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)) {
                LadderTreeTableIo globalIo = roots.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).getValue();
                if (globalIo != null) {
                    globalIo.setAddress(I18n.get("ladder.io.global").replace(" ", "_"));
                    treeTableIo.refresh();
                }
            }
        }
        refreshIoFilter();

        // status bar
        applyStatusDisplay(lastStatusSnapshot_);
        lblCycleTime.setText(hasCycleTime_
                ? I18n.get("ladder.status.cycleTimeValue", LadderTimeFormat.formatDuration(lastCycleTimeAvg_))
                : I18n.get("ladder.status.cycleTime"));
        lblMinCycleTime.setText(hasMinCycleTime_
                ? I18n.get("ladder.status.minCycleTimeValue", LadderTimeFormat.formatDuration(lastMinCycleTime_))
                : I18n.get("ladder.status.minCycleTime"));
        lblMaxCycleTime.setText(hasMaxCycleTime_
                ? I18n.get("ladder.status.maxCycleTimeValue", LadderTimeFormat.formatDuration(lastMaxCycleTime_))
                : I18n.get("ladder.status.maxCycleTime"));
        lblIdealCycleTime.setText(hasIdealCycleTime_
                ? I18n.get("ladder.status.idealCycleTimeValue", LadderTimeFormat.formatDuration(lastIdealCycleTime_))
                : I18n.get("ladder.status.idealCycleTime"));
        updateOverrunStyle();

        ConsoleViewerWindow.refreshLocalizedUi();
        SoemMonitorDialog.refreshLocalizedUi();
        if (blueprintPane_ != null) {
            blueprintPane_.refreshLocalizedUi();
        }
    }

    private void runInitDesign() {
        if (Platform.isFxApplicationThread()) {
            initDesign();
        } else {
            Platform.runLater(() -> {
                initDesign();
            });
        }
    }

    private void initDesign() {
        setToolbarVisible(toolbarVisible_);
        menuViewIoPanel.setSelected(splitIoLadder.getItems().contains(splitIoIo));
        menuViewStatusBar.setSelected(statusBar.isVisible());
        initBlueprintPane();
        setBlueprintMode(blueprintMode_);
        menuToolsStop.setDisable(true);
        if (btnToolStop != null) {
            btnToolStop.setDisable(true);
        }
        menuToolsScriptEnable.setSelected(ladders_.isScriptEnable());
        treeTableIo.setCache(true);
        tableIo.setCache(true);

        statusErrorTooltip_ = new Tooltip();
        statusErrorTooltip_.setWrapText(true);
        statusErrorTooltip_.setMaxWidth(480.0);
        statusErrorClearTooltip_ = new Tooltip();
        if (btnStatusErrorClear != null) {
            btnStatusErrorClear.setOnAction((ActionEvent event) -> {
                if (ladders_ != null) {
                    ladders_.clearStatusErrors();
                }
            });
        }
        if (lblStatusError != null) {
            lblStatusError.setOnMouseClicked((MouseEvent event) -> {
                showStatusErrorDialog();
            });
        }
        if (ladders_ != null) {
            lastStatusSnapshot_ = ladders_.getStatusSnapshot();
        }
        applyTheme(currentTheme_);
        applyZoom(zoomLevel_);
        refreshLocalizedUi();
    }

    void updateStatus(LadderStatusTracker.Snapshot snapshot) {
        LadderStatusTracker.Snapshot resolved = (snapshot != null)
                ? snapshot
                : new LadderStatusTracker.Snapshot(LadderStatus.STOPPED, null, List.of(), 0);
        lastStatusSnapshot_ = resolved;
        Runnable apply = () -> applyStatusDisplay(resolved);
        if (Platform.isFxApplicationThread()) {
            apply.run();
        } else {
            try {
                Platform.runLater(apply);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    private void applyStatusDisplay(LadderStatusTracker.Snapshot snapshot) {
        LadderStatusTracker.Snapshot effective = (snapshot != null)
                ? snapshot
                : new LadderStatusTracker.Snapshot(LadderStatus.STOPPED, null, List.of(), 0);
        LadderStatus status = (effective.status() != null) ? effective.status() : LadderStatus.STOPPED;
        boolean hasError = effective.hasError();
        boolean modified = effective.needsReconnect()
                && ((status == LadderStatus.CONNECTED) || (status == LadderStatus.RUNNING));

        if (lblStatus != null) {
            String statusText = I18n.get(LadderStatusTracker.statusI18nKey(status));
            if (modified) {
                statusText = statusText + " " + I18n.get("ladder.status.modified");
            }
            lblStatus.setText(statusText);
            lblStatus.getStyleClass().removeAll("status-stopped", "status-connected",
                    "status-running", "status-error", "status-modified");
            String stateClass = switch (status) {
                case CONNECTED -> "status-connected";
                case RUNNING -> hasError ? "status-modified" : "status-running";
                case ERROR -> "status-error";
                case STOPPED -> "status-stopped";
            };
            lblStatus.getStyleClass().add(stateClass);
            if (modified && !lblStatus.getStyleClass().contains("status-modified")) {
                lblStatus.getStyleClass().add("status-modified");
            }
        }

        if (lblStatusError != null) {
            if (hasError) {
                lblStatusError.setText(LadderStatusTracker.formatSingleLineError(effective));
                if (statusErrorTooltip_ != null) {
                    statusErrorTooltip_.setText(
                            I18n.get("ladder.status.errorTooltip", LadderStatusTracker.formatErrorDetails(effective)));
                    lblStatusError.setTooltip(statusErrorTooltip_);
                }
            } else {
                lblStatusError.setText("");
                lblStatusError.setTooltip(null);
            }
        }

        if (btnStatusErrorClear != null) {
            btnStatusErrorClear.setVisible(hasError);
            btnStatusErrorClear.setManaged(hasError);
            if (hasError && (statusErrorClearTooltip_ != null)) {
                statusErrorClearTooltip_.setText(I18n.get("ladder.status.clearErrorTooltip"));
                btnStatusErrorClear.setTooltip(statusErrorClearTooltip_);
            } else {
                btnStatusErrorClear.setTooltip(null);
            }
        }
        Consumer<LadderStatus> statusListener = statusChangeListener_;
        if (statusListener != null) {
            statusListener.accept(status);
        }
        scheduleBlueprintRebuild();
    }

    private void showStatusErrorDialog() {
        LadderStatusTracker.Snapshot snapshot = lastStatusSnapshot_;
        if ((snapshot == null) || !snapshot.hasError()) {
            return;
        }
        Dialog<Void> dialog = new Dialog<>();
        if (stage_ != null) {
            dialog.initOwner(stage_);
        }
        if ((icons_ != null) && !icons_.isEmpty() && (dialog.getDialogPane().getScene() != null)
                && (dialog.getDialogPane().getScene().getWindow() instanceof Stage dlgStage)) {
            dlgStage.getIcons().addAll(icons_);
        }
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), currentTheme_);
        dialog.setResizable(true);
        dialog.setTitle(I18n.get("ladder.dialog.error.title"));
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);

        VBox content = new VBox(8.0);
        content.setPadding(new Insets(8.0));
        Label hdr = new Label(I18n.get(LadderStatusTracker.statusI18nKey(snapshot.status())));
        hdr.setStyle("-fx-font-weight: bold;");
        content.getChildren().add(hdr);

        List<LadderStatusTracker.ErrorLocation> locs = snapshot.errorLocations();
        if ((locs != null) && !locs.isEmpty()) {
            Label jumpHint = new Label(I18n.get("ladder.dialog.error.jumpHint"));
            ListView<LadderStatusTracker.ErrorLocation> listLoc = new ListView<>();
            listLoc.getItems().setAll(locs);
            listLoc.setPrefHeight(130.0);
            listLoc.setCellFactory(lv -> new ListCell<>() {
                @Override
                protected void updateItem(LadderStatusTracker.ErrorLocation item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || (item == null)) {
                        setText(null);
                    } else if (item.hasCoordinates()) {
                        setText(item.ladderName() + " [" + item.column() + ", " + item.row() + "] " + item.message());
                    } else {
                        setText(item.message());
                    }
                }
            });
            listLoc.setOnMouseClicked(ev -> {
                LadderStatusTracker.ErrorLocation sel = listLoc.getSelectionModel().getSelectedItem();
                if ((sel != null) && sel.hasCoordinates()) {
                    jumpToErrorLocation(sel);
                }
            });
            content.getChildren().addAll(jumpHint, listLoc);
        }

        String details = LadderStatusTracker.formatErrorDetails(snapshot);
        TextArea area = new TextArea(details);
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefRowCount(8);
        area.setPrefColumnCount(58);
        VBox.setVgrow(area, Priority.ALWAYS);

        Button btnCopy = new Button(I18n.get("ladder.dialog.error.copy"));
        btnCopy.setOnAction(e -> {
            ClipboardContent cc = new ClipboardContent();
            cc.putString(details);
            Clipboard.getSystemClipboard().setContent(cc);
        });
        Button btnClear = new Button(I18n.get("ladder.dialog.error.clear"));
        btnClear.setOnAction(e -> {
            if (ladders_ != null) {
                ladders_.clearStatusErrors();
            }
            dialog.close();
        });
        HBox actionRow = new HBox(8.0, btnCopy, btnClear);
        content.getChildren().addAll(area, actionRow);

        dialog.getDialogPane().setContent(content);
        dialog.showAndWait();
        if (stage_ != null) {
            stage_.requestFocus();
        }
    }

    private void jumpToErrorLocation(LadderStatusTracker.ErrorLocation loc) {
        if ((loc == null) || !loc.hasCoordinates() || (tabLadder == null)) {
            return;
        }
        for (int i = 0; i < tabLadder.getTabs().size(); i++) {
            Tab tab = tabLadder.getTabs().get(i);
            if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane)) {
                if (pane.getLadder().getName().equals(loc.ladderName())) {
                    LadderGrid grid = pane.getLadder().findGrid(loc.column(), loc.row());
                    if (grid != null) {
                        tabLadder.getSelectionModel().select(i);
                        ladders_.getLadderCommand().blockChangeSelect(sp, pane, grid, false);
                        if (blueprintMode_ && (blueprintPane_ != null)) {
                            blueprintPane_.focusCell(i, loc.column(), loc.row());
                        }
                    }
                    break;
                }
            }
        }
    }

    /**
     *
     * @return
     */
    public Ladders getLadders() {
        return ladders_;
    }

    /**
     *
     * @return
     */
    public TabPane getTabLadder() {
        return tabLadder;
    }

    /**
     *
     * @return
     */
    public TreeTableView<LadderTreeTableIo> getTreeTableIo() {
        return treeTableIo;
    }

    /**
     *
     * @return
     */
    public TableView<LadderTableIo> getTableIo() {
        return tableIo;
    }

    /**
     *
     * @param historyGeneration
     */
    public void setHistoryGeneration(int historyGeneration) {
        historyGeneration_ = historyGeneration;
    }

    /**
     *
     * @param idealCycleTime
     */
    public void setIdealCycleTime(long idealCycleTime) {
        idealCycleTime_ = idealCycleTime;
        lastIdealCycleTime_ = idealCycleTime;
        hasIdealCycleTime_ = true;
        final long value = idealCycleTime;
        Platform.runLater(() -> {
            lblIdealCycleTime.setText(I18n.get("ladder.status.idealCycleTimeValue",
                    LadderTimeFormat.formatDuration(value)));
            updateOverrunStyle();
        });
    }

    /**
     *
     * @param bln
     */
    public void runViewRunning(boolean bln) {
        if (Platform.isFxApplicationThread()) {
            viewRunning(bln);
        } else {
            Platform.runLater(() -> {
                viewRunning(bln);
            });
        }
    }

    private void viewRunning(boolean bln) {
        menuTabClose.setDisable(bln);
        menuTabMoveLeft.setDisable(bln);
        menuTabMoveRight.setDisable(bln);
        menuToolsRun.setDisable(bln);
        menuToolsStop.setDisable(!bln);
        menuToolsStep.setDisable(bln);
        if (btnToolRun != null) {
            btnToolRun.setDisable(bln);
        }
        if (btnToolStop != null) {
            btnToolStop.setDisable(!bln);
        }
        if (btnToolStep != null) {
            btnToolStep.setDisable(bln);
        }
        if (btnToolUndo != null) {
            btnToolUndo.setDisable(bln);
        }
        if (btnToolRedo != null) {
            btnToolRedo.setDisable(bln);
        }
    }

    /**
     *
     * @param minCycleTime
     */
    public void setMinCycleTime(long minCycleTime) {
        Runnable apply = () -> {
            lastMinCycleTime_ = minCycleTime;
            hasMinCycleTime_ = true;
            if (lblMinCycleTime != null) {
                lblMinCycleTime.setText(I18n.get("ladder.status.minCycleTimeValue",
                        LadderTimeFormat.formatDuration(minCycleTime)));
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

    /**
     *
     * @param maxCycleTime
     */
    public void setMaxCycleTime(long maxCycleTime) {
        Runnable apply = () -> {
            lastMaxCycleTime_ = maxCycleTime;
            hasMaxCycleTime_ = true;
            if (lblMaxCycleTime != null) {
                lblMaxCycleTime.setText(I18n.get("ladder.status.maxCycleTimeValue",
                        LadderTimeFormat.formatDuration(maxCycleTime)));
                updateOverrunStyle();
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

    void resetCycleTimeDisplay() {
        Runnable reset = () -> {
            hasCycleTime_ = false;
            hasMinCycleTime_ = false;
            hasMaxCycleTime_ = false;
            lastCycleTimeAvg_ = 0L;
            lastMinCycleTime_ = 0L;
            lastMaxCycleTime_ = 0L;
            if (lblCycleTime != null) {
                lblCycleTime.setText(I18n.get("ladder.status.cycleTime"));
            }
            if (lblMinCycleTime != null) {
                lblMinCycleTime.setText(I18n.get("ladder.status.minCycleTime"));
            }
            if (lblMaxCycleTime != null) {
                lblMaxCycleTime.setText(I18n.get("ladder.status.maxCycleTime"));
            }
            updateOverrunStyle();
        };
        if (Platform.isFxApplicationThread()) {
            reset.run();
        } else {
            try {
                Platform.runLater(reset);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    private void updateOverrunStyle() {
        if (lblCycleTime != null) {
            boolean avgOver = hasCycleTime_ && LadderTimeFormat.isOverrun(lastCycleTimeAvg_, idealCycleTime_);
            lblCycleTime.getStyleClass().remove("cycle-overrun");
            if (avgOver) {
                lblCycleTime.getStyleClass().add("cycle-overrun");
            }
        }
        if (lblMaxCycleTime != null) {
            boolean maxOver = hasMaxCycleTime_ && LadderTimeFormat.isOverrun(lastMaxCycleTime_, idealCycleTime_);
            lblMaxCycleTime.getStyleClass().remove("cycle-overrun");
            if (maxOver) {
                lblMaxCycleTime.getStyleClass().add("cycle-overrun");
            }
        }
    }

    void refreshLadder() {
        if (!Platform.isFxApplicationThread()) {
            try {
                Platform.runLater(this::refreshLadder);
            } catch (IllegalStateException ignored) {
            }
            return;
        }
        if (ladders_ == null) {
            return;
        }
        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap = ladders_.getIoMap();
        Tab selectedTab = selectedTab();
        if ((selectedTab != null) && (selectedTab.getContent() instanceof ScrollPane sp)
                && (sp.getContent() instanceof LadderPane pane)) {
            pane.refreshView(ioMap, sp);
        }
        if (blueprintMode_ && (blueprintPane_ != null)) {
            blueprintPane_.refreshLiveValues(ioMap, ladders_.isCycling() || ladders_.hasStepped());
        }
        syncTreeTableIoValues(ioMap, false);
        if (treeTableIo != null) {
            treeTableIo.refresh();
        }
        refreshIoFilter();
    }

    private void syncTreeTableIoValues(
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMap,
            boolean expandedOnly) {
        if ((treeTableIo == null) || (treeTableIo.getRoot() == null) || (ioMap == null)) {
            return;
        }
        ObservableList<TreeItem<LadderTreeTableIo>> ladderRows = treeTableIo.getRoot().getChildren();
        for (int ladderIndex = 0; ladderIndex < ladderRows.size(); ladderIndex++) {
            TreeItem<LadderTreeTableIo> ladderRow = ladderRows.get(ladderIndex);
            if ((expandedOnly && !ladderRow.isExpanded()) || (ladderIndex >= ioMap.size())) {
                continue;
            }
            ConcurrentHashMap<String, LadderIo> ladderIoMap = ioMap.get(ladderIndex);
            for (TreeItem<LadderTreeTableIo> ioRow : ladderRow.getChildren()) {
                LadderTreeTableIo tableIo = ioRow.getValue();
                if (tableIo == null) {
                    continue;
                }
                LadderIo ladderIo = ladderIoMap.get(tableIo.getAddress());
                if (ladderIo == null) {
                    // the io of the row is not registered any more : the cycle does
                    // not answer it, so the value of the row is left as it is
                    continue;
                }
                double value = ladderIo.getValue();
                if (value != tableIo.getValue()) {
                    tableIo.setValue(value);
                }
            }
        }
    }

    /**
     *
     * @param cumulativeCycleTime
     * @param cumulativeCycleTimeCount
     */
    public void refreshLadder(long cumulativeCycleTime, long cumulativeCycleTimeCount) {
        if (isShown_ && refreshPending_.compareAndSet(false, true)) {
            try {
                Platform.runLater(() -> {
                    try {
                        // cycletime
                        long avg = cumulativeCycleTime / Math.max(1, cumulativeCycleTimeCount);
                        lastCycleTimeAvg_ = avg;
                        hasCycleTime_ = true;
                        lblCycleTime.setText(I18n.get("ladder.status.cycleTimeValue",
                                LadderTimeFormat.formatDuration(avg)));
                        updateOverrunStyle();

                        // io map
                        ioMap_ = ladders_.getIoMap();

                        // ladder refresh : the variables of the refresh are local, because the
                        // refresh of the next cycle can be queued before this one is done
                        Tab selectedTab = tabLadder.getSelectionModel().getSelectedItem();

                        if (selectedTab != null) {
                            ScrollPane selectedScrollPane = (ScrollPane) selectedTab.getContent();

                            ((LadderPane) selectedScrollPane.getContent()).refreshView(ioMap_, selectedScrollPane);
                        }
                        if (blueprintMode_ && (blueprintPane_ != null)) {
                            blueprintPane_.refreshLiveValues(ioMap_, ladders_.isCycling() || ladders_.hasStepped());
                        }

                        syncTreeTableIoValues(ioMap_, true);
                        if ((txtIoFilter != null) && !txtIoFilter.getText().isBlank()) {
                            refreshIoFilter();
                        }
                    } finally {
                        refreshPending_.set(false);
                    }
                });
            } catch (IllegalStateException ex) {
                refreshPending_.set(false);
            }
        }
    }

    /**
     *
     * @param filename
     */
    public void addRecentFile(String filename) {
        if ((filename != null) && !filename.isEmpty()) {
            List<String> recent = new ArrayList<>();
            recent.add(filename);
            for (MenuItem recentFileMenu : recentFileMenus_) {
                String existing = recentFileMenu.getText();
                if ((existing != null) && !existing.isEmpty() && !existing.equals(filename)) {
                    recent.add(existing);
                    if (recent.size() >= recentFileMenus_.size()) {
                        break;
                    }
                }
            }
            for (int i = 0; i < recentFileMenus_.size(); i++) {
                recentFileMenus_.get(i).setText((i < recent.size()) ? recent.get(i) : "");
            }
            runViewRecentFile();
        }
    }

    private void runViewRecentFile() {
        if (Platform.isFxApplicationThread()) {
            viewRecentFile();
        } else {
            Platform.runLater(() -> {
                viewRecentFile();
            });
        }
    }

    private void viewRecentFile() {
        boolean hasRecent = false;
        for (MenuItem recentFileMenu : recentFileMenus_) {
            String text = recentFileMenu.getText();
            boolean visible = (text != null) && !text.isEmpty();
            recentFileMenu.setVisible(visible);
            if (visible) {
                hasRecent = true;
            }
        }
        if (menuFileOpenRecent != null) {
            menuFileOpenRecent.setDisable(!hasRecent);
        }
        if (menuFileRecentSeparator != null) {
            menuFileRecentSeparator.setVisible(hasRecent);
        }
        if (menuFileRecentClear != null) {
            menuFileRecentClear.setDisable(!hasRecent);
        }
    }

    private void initProperties() {
        // stage
        stageSettings_.setStageMaximized(false, true);
        stageSettings_.setStageX(Double.NaN, false);
        stageSettings_.setStageY(Double.NaN, false);
        stageSettings_.setStageWidth(640.0, true);
        stageSettings_.setStageHeight(480.0, true);
        stageSettings_.setRootWidth(640.0, true);
        stageSettings_.setRootHeight(480.0, true);
        stageSettings_.setIoLadderDividerPositions(0.382, true);
        stageSettings_.setIoIoDividerPositions(0.618, true);

        // history generation & cycle time
        historyGeneration_ = -1;
        idealCycleTime_ = 0;

        // appearance & panels
        currentTheme_ = LadderTheme.LIGHT;
        zoomLevel_ = LadderSettingsStore.DEFAULT_ZOOM;
        toolbarVisible_ = true;
        blueprintMode_ = false;

        // ladder scripts
        ladders_.setScriptEnable(true);
        if (menuToolsScriptEnable != null) {
            menuToolsScriptEnable.setSelected(true);
        }
        if (menuViewToolbar != null) {
            menuViewToolbar.setSelected(true);
        }
        if (menuViewIoPanel != null) {
            menuViewIoPanel.setSelected(true);
        }
        if (menuViewStatusBar != null) {
            menuViewStatusBar.setSelected(true);
        }
        if (menuViewBlueprint != null) {
            menuViewBlueprint.setSelected(false);
        }
        if (btnToolBlueprint != null) {
            btnToolBlueprint.setSelected(false);
        }

        // menu
        for (MenuItem recentFileMenu : recentFileMenus_) {
            recentFileMenu.setText("");
        }
    }

    private boolean loadProperties(Path propertyFile) {
        LadderSettingsStore.LoadResult loaded = LadderSettingsStore.load(propertyFile, recentFileMenus_.size());
        if (loaded.loaded()) {
            LadderSettingsStore.Settings s = loaded.settings();
            stageSettings_.setStageMaximized(s.stageMaximized, true);
            stageSettings_.setStageX(s.stageX, false);
            stageSettings_.setStageY(s.stageY, false);
            stageSettings_.setStageWidth(s.stageWidth, true);
            stageSettings_.setStageHeight(s.stageHeight, true);
            stageSettings_.setRootWidth(s.rootWidth, true);
            stageSettings_.setRootHeight(s.rootHeight, true);
            stageSettings_.setIoLadderDividerPositions(s.dividerIoLadder, true);
            stageSettings_.setIoIoDividerPositions(s.dividerIoIo, true);
            ladders_.setWorkFilePath(s.workFilePath);

            ladders_.setHistoryGeneration(s.historyGeneration);
            ladders_.setIdealCycleTime(s.idealCycleTime);
            ladders_.setScriptEnable(s.scriptEnable);

            currentTheme_ = (s.theme != null) ? s.theme : LadderTheme.LIGHT;
            zoomLevel_ = LadderSettingsStore.clampZoom(s.zoomLevel);
            toolbarVisible_ = s.viewToolbar;
            setIoPanelVisible(s.viewIoPanel);
            setStatusBarVisible(s.viewStatusBar);
            blueprintMode_ = s.viewBlueprint;

            for (int i = 0; i < recentFileMenus_.size(); i++) {
                recentFileMenus_.get(i).setText(s.recentFiles.get(i));
            }
            return true;
        }
        stageSettings_.setStageMaximized(stageSettings_.isStageMaximized(), true);
        stageSettings_.setStageWidth(stageSettings_.getStageWidth(), true);
        stageSettings_.setStageHeight(stageSettings_.getStageHeight(), true);
        stageSettings_.setRootWidth(stageSettings_.getRootWidth(), true);
        stageSettings_.setRootHeight(stageSettings_.getRootHeight(), true);
        stageSettings_.setIoLadderDividerPositions(stageSettings_.getIoLadderDividerPositions(), true);
        stageSettings_.setIoIoDividerPositions(stageSettings_.getIoIoDividerPositions(), true);
        return false;
    }

    private boolean saveProperties(Path propertyFile) {
        LadderSettingsStore.Settings s = new LadderSettingsStore.Settings();
        s.stageMaximized = stageSettings_.isStageMaximized();
        s.stageX = stageSettings_.getStageX();
        s.stageY = stageSettings_.getStageY();
        s.stageWidth = stageSettings_.getStageWidth();
        s.stageHeight = stageSettings_.getStageHeight();
        s.rootWidth = stageSettings_.getRootWidth();
        s.rootHeight = stageSettings_.getRootHeight();
        s.dividerIoLadder = stageSettings_.getIoLadderDividerPositions();
        s.dividerIoIo = stageSettings_.getIoIoDividerPositions();
        s.workFilePath = ladders_.getWorkFilePath();
        s.historyGeneration = ladders_.getHistoryGeneration();
        s.idealCycleTime = ladders_.getIdealCycleTime();
        s.scriptEnable = ladders_.isScriptEnable();
        s.theme = currentTheme_;
        s.zoomLevel = zoomLevel_;
        s.viewToolbar = toolbarVisible_;
        s.viewIoPanel = (splitIoLadder != null) && splitIoLadder.getItems().contains(splitIoIo);
        s.viewStatusBar = (statusBar != null) && statusBar.isVisible();
        s.viewBlueprint = blueprintMode_;
        for (MenuItem recentFileMenu : recentFileMenus_) {
            String text = recentFileMenu.getText();
            s.recentFiles.add((text != null) ? text : "");
        }
        return LadderSettingsStore.save(propertyFile, s);
    }

    public Stage getStage() {
        return stage_;
    }

    /**
     *
     * @param stage
     * @param icons
     * @param currentPath
     */
    public void startUp(Stage stage, List<Image> icons, Path currentPath) {
        stage_ = stage;
        icons_ = icons;

        // ladder path
        ladderPath_ = currentPath.resolve("ladder");
        if (!Files.exists(ladderPath_)) {
            try {
                Files.createDirectories(ladderPath_);
            } catch (IOException ex) {
                Console.writeStackTrace(DesignLaddersController.class.getName(), ex);
            }
        }

        // load properties
        initProperties();
        loadProperties(ladderPath_.resolve("properties.xml"));

        // design
        addEventDesign();
        runInitDesign();
        runViewRecentFile();

        // ladders
        ladders_.startUp(stage_, icons_, ladderPath_);
        ladders_.setHistoryGeneration(historyGeneration_);
        ladders_.setIdealCycleTime(idealCycleTime_);
    }

    /**
     *
     * @return
     */
    public boolean cleanUp() {
        // save check
        ButtonType response = ladders_.fileSavedCheck();
        if (response == ButtonType.YES) {
            if (ladders_.fileSave()) {
                addRecentFile(ladders_.getFilePath().toString());
            } else {
                return false;
            }
        } else if ((response == ButtonType.CANCEL) || (response == ButtonType.CLOSE)) {
            return false;
        }

        // save properties
        if (ladderPath_ != null) {
            saveProperties(ladderPath_.resolve("properties.xml"));
        }

        // clean up
        if (languageListener_ != null) {
            I18n.removeListener(languageListener_);
            languageListener_ = null;
        }
        themeChangeListener_ = null;
        statusChangeListener_ = null;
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
        ioLadderDividerListener_ = null;
        recentFileMenus_ = List.of(menuFileRecentFile1, menuFileRecentFile2, menuFileRecentFile3,
                menuFileRecentFile4, menuFileRecentFile5, menuFileRecentFile6, menuFileRecentFile7,
                menuFileRecentFile8, menuFileRecentFile9, menuFileRecentFile10);

        ladders_ = new Ladders(this);
        historyGeneration_ = -1;
        idealCycleTime_ = 0;
        ladderPath_ = null;

        ioMap_ = null;

        refreshPending_.set(false);
        isShowing_ = false;
        isShown_ = false;
        commandInputTab_ = null;
        commandInputPane_ = null;
        commandInputScrollPane_ = null;
        commandInputGrid_ = null;
        commandInputGridPane_ = null;
        commandInputAnchorNode_ = null;
        blueprintMode_ = false;
        blueprintRebuildPending_.set(false);
        contactCommandItems_ = new ArrayList<>();
        outputCommandItems_ = new ArrayList<>();
        commandCategoryMenus_ = new EnumMap<>(LadderCommandCatalog.Category.class);
        languageToggleGroup_ = null;
        languageListener_ = null;
        lastCycleTimeAvg_ = 0L;
        lastMinCycleTime_ = 0L;
        lastMaxCycleTime_ = 0L;
        lastIdealCycleTime_ = 0L;
        hasCycleTime_ = false;
        hasMinCycleTime_ = false;
        hasMaxCycleTime_ = false;
        hasIdealCycleTime_ = false;
    }
}
