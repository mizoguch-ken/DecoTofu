package ken.mizoguch.ladders;

import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableRow;
import javafx.scene.control.TreeTableView;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import ken.mizoguch.decotofu.I18n;

/**
 * Controller for side-by-side structural ladder comparison.
 */
public class DesignLaddersDifferenceController implements Initializable {

    @FXML
    private VBox paneRoot;
    @FXML
    private HBox diffToolbar;
    @FXML
    private Label lblDiffSummary;
    @FXML
    private Button btnDiffPrev;
    @FXML
    private Button btnDiffNext;
    @FXML
    private Button btnDiffSwap;
    @FXML
    private Label lblLegendInsert;
    @FXML
    private Label lblLegendDelete;
    @FXML
    private Label lblLegendChange;
    @FXML
    private SplitPane splitSides;
    @FXML
    private VBox vboxIoLadderOriginal;
    @FXML
    private Label lblOriginalHeader;
    @FXML
    private SplitPane splitIoLadderOriginal;
    @FXML
    private TreeTableView<LadderTreeTableIo> treeTableIoOriginal;
    @FXML
    private TreeTableColumn<LadderTreeTableIo, String> treeTableIoAddressOriginal;
    @FXML
    private TreeTableColumn<LadderTreeTableIo, String> treeTableIoCommentOriginal;
    @FXML
    private TabPane tabLadderOriginal;
    @FXML
    private VBox vboxIoLadderRevised;
    @FXML
    private Label lblRevisedHeader;
    @FXML
    private SplitPane splitIoLadderRevised;
    @FXML
    private TreeTableView<LadderTreeTableIo> treeTableIoRevised;
    @FXML
    private TreeTableColumn<LadderTreeTableIo, String> treeTableIoAddressRevised;
    @FXML
    private TreeTableColumn<LadderTreeTableIo, String> treeTableIoCommentRevised;
    @FXML
    private TabPane tabLadderRevised;

    private static final class Deltab {

        Tab tabOriginal;
        int indexOriginal = -1;
        Tab tabRevised;
        int indexRevised = -1;
    }

    private Stage stage_;
    private Ladders ladders_;
    private LadderJson jsonOriginal_, jsonRevised_;
    private Path pathOriginal_, pathRevised_;
    private LadderTheme theme_ = LadderTheme.LIGHT;
    private Consumer<Locale> languageListener_;
    private final Map<String, Deltab> deltabs_ = new HashMap<>();
    private final List<LadderDiffEngine.CellDiff> allCellDiffs_ = new ArrayList<>();
    private final Map<String, LadderGridPane.DifferenceType> commentDiffOrig_ = new HashMap<>();
    private final Map<String, LadderGridPane.DifferenceType> commentDiffRev_ = new HashMap<>();
    private LadderDiffEngine.DiffSummary lastSummary_;
    private int currentDiffIndex_ = -1;
    private boolean syncingSplit_, syncingTab_, syncingScroll_;

    public DesignLaddersDifferenceController() {
    }

    public void cleanUp() {
        if (languageListener_ != null) {
            I18n.removeListener(languageListener_);
            languageListener_ = null;
        }
    }

    public void startUp(Stage stage, Ladders ladders) {
        stage_ = stage;
        ladders_ = ladders;
        if ((ladders_ != null) && (ladders_.getDesignController() != null)) {
            theme_ = ladders_.getDesignController().getTheme();
        }
        applyTheme(theme_);

        treeTableIoOriginal.setRoot(new TreeItem<>());
        treeTableIoRevised.setRoot(new TreeItem<>());

        addEventDesign();
        refreshLocalizedUi();
    }

    public void applyTheme(LadderTheme theme) {
        theme_ = (theme != null) ? theme : LadderTheme.LIGHT;
        if ((stage_ != null) && (stage_.getScene() != null)) {
            LadderTheme.applyToScene(stage_.getScene(), theme_);
        }
        refreshTabPaneThemes(tabLadderOriginal);
        refreshTabPaneThemes(tabLadderRevised);
        treeTableIoOriginal.refresh();
        treeTableIoRevised.refresh();
    }

    private static void refreshTabPaneThemes(TabPane tabPane) {
        for (Tab tab : tabPane.getTabs()) {
            if ((tab.getContent() instanceof ScrollPane sp) && (sp.getContent() instanceof LadderPane pane)) {
                pane.refreshTheme();
            }
        }
    }

    private void addEventDesign() {
        stage_.setOnShown((WindowEvent event) -> {
            splitSides.setDividerPositions(0.5);
            splitIoLadderOriginal.setDividerPositions(0.32);
            splitIoLadderRevised.setDividerPositions(0.32);
        });
        stage_.setOnHidden((WindowEvent event) -> cleanUp());

        languageListener_ = locale -> {
            if (Platform.isFxApplicationThread()) {
                refreshLocalizedUi();
            } else {
                Platform.runLater(this::refreshLocalizedUi);
            }
        };
        I18n.addListener(languageListener_);

        splitIoLadderOriginal.getDividers().get(0).positionProperty()
                .addListener((ObservableValue<? extends Number> obs, Number oldVal, Number newVal) -> {
                    if (!syncingSplit_ && (newVal != null)) {
                        syncingSplit_ = true;
                        try {
                            splitIoLadderRevised.setDividerPositions(newVal.doubleValue());
                        } finally {
                            syncingSplit_ = false;
                        }
                    }
                });
        splitIoLadderRevised.getDividers().get(0).positionProperty()
                .addListener((ObservableValue<? extends Number> obs, Number oldVal, Number newVal) -> {
                    if (!syncingSplit_ && (newVal != null)) {
                        syncingSplit_ = true;
                        try {
                            splitIoLadderOriginal.setDividerPositions(newVal.doubleValue());
                        } finally {
                            syncingSplit_ = false;
                        }
                    }
                });

        treeTableIoAddressOriginal.setCellValueFactory(p -> p.getValue().getValue().addressProperty());
        treeTableIoCommentOriginal.setCellValueFactory(p -> p.getValue().getValue().commentProperty());
        treeTableIoAddressRevised.setCellValueFactory(p -> p.getValue().getValue().addressProperty());
        treeTableIoCommentRevised.setCellValueFactory(p -> p.getValue().getValue().commentProperty());

        installDiffRowFactory(treeTableIoOriginal, commentDiffOrig_);
        installDiffRowFactory(treeTableIoRevised, commentDiffRev_);

        tabLadderOriginal.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (!syncingTab_ && (newTab != null) && (newTab.getUserData() instanceof String rawName)) {
                Deltab dt = deltabs_.get(rawName);
                if ((dt != null) && (dt.tabRevised != null) && (dt.indexRevised >= 0)) {
                    syncingTab_ = true;
                    try {
                        tabLadderRevised.getSelectionModel().select(dt.indexRevised);
                    } finally {
                        syncingTab_ = false;
                    }
                }
            }
        });
        tabLadderRevised.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (!syncingTab_ && (newTab != null) && (newTab.getUserData() instanceof String rawName)) {
                Deltab dt = deltabs_.get(rawName);
                if ((dt != null) && (dt.tabOriginal != null) && (dt.indexOriginal >= 0)) {
                    syncingTab_ = true;
                    try {
                        tabLadderOriginal.getSelectionModel().select(dt.indexOriginal);
                    } finally {
                        syncingTab_ = false;
                    }
                }
            }
        });

        btnDiffPrev.setOnAction(e -> navigateDiff(-1));
        btnDiffNext.setOnAction(e -> navigateDiff(1));
        btnDiffSwap.setOnAction(e -> swapSides());
    }

    private void installDiffRowFactory(TreeTableView<LadderTreeTableIo> treeTable,
            Map<String, LadderGridPane.DifferenceType> diffMap) {
        treeTable.setRowFactory(tv -> new TreeTableRow<>() {
            @Override
            protected void updateItem(LadderTreeTableIo item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || (item == null) || (getTreeItem() == null) || (getTreeItem().getParent() == null)) {
                    setBackground(null);
                    return;
                }
                TreeItem<LadderTreeTableIo> parent = getTreeItem().getParent();
                if ((parent.getParent() == null)) {
                    // group node itself
                    setBackground(null);
                    return;
                }
                TreeItem<LadderTreeTableIo> root = tv.getRoot();
                int scopeIdx = (root != null) ? root.getChildren().indexOf(parent) : -1;
                if (scopeIdx < 0) {
                    setBackground(null);
                    return;
                }
                String scopeName = (scopeIdx == LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)
                        ? "@GLOBAL"
                        : parent.getValue().getAddress();
                LadderGridPane.DifferenceType type = diffMap.get(scopeName + ":" + item.getAddress());
                if (type == null) {
                    type = diffMap.get(scopeIdx + ":" + item.getAddress());
                }
                Paint fill = switch (type) {
                    case INSERT -> theme_.diffInsert();
                    case DELETE -> theme_.diffDelete();
                    case CHANGE -> theme_.diffChange();
                    case null -> null;
                };
                if (fill != null) {
                    setBackground(new Background(new BackgroundFill(fill, CornerRadii.EMPTY, Insets.EMPTY)));
                } else {
                    setBackground(null);
                }
            }
        });
    }

    private void refreshLocalizedUi() {
        String origName = (pathOriginal_ != null) ? pathOriginal_.getFileName().toString() : I18n.get("ladder.diff.original");
        String revName = (pathRevised_ != null) ? pathRevised_.getFileName().toString() : I18n.get("ladder.diff.revised");

        lblOriginalHeader.setText(I18n.get("ladder.diff.originalHeader", origName));
        lblOriginalHeader.setTooltip((pathOriginal_ != null) ? new Tooltip(pathOriginal_.toString()) : null);
        lblRevisedHeader.setText(I18n.get("ladder.diff.revisedHeader", revName));
        lblRevisedHeader.setTooltip((pathRevised_ != null) ? new Tooltip(pathRevised_.toString()) : null);

        treeTableIoAddressOriginal.setText(I18n.get("ladder.col.address"));
        treeTableIoCommentOriginal.setText(I18n.get("ladder.col.comment"));
        treeTableIoAddressRevised.setText(I18n.get("ladder.col.address"));
        treeTableIoCommentRevised.setText(I18n.get("ladder.col.comment"));

        btnDiffPrev.setText(I18n.get("ladder.diff.prev"));
        btnDiffNext.setText(I18n.get("ladder.diff.next"));
        btnDiffSwap.setText(I18n.get("ladder.diff.swap"));
        lblLegendInsert.setText(I18n.get("ladder.diff.legend.insert"));
        lblLegendDelete.setText(I18n.get("ladder.diff.legend.delete"));
        lblLegendChange.setText(I18n.get("ladder.diff.legend.change"));

        String globalLabel = I18n.get("ladder.io.global").replace(" ", "_");
        updateGlobalGroupLabel(treeTableIoOriginal, globalLabel);
        updateGlobalGroupLabel(treeTableIoRevised, globalLabel);

        updateSummaryLabel();
    }

    private static void updateGlobalGroupLabel(TreeTableView<LadderTreeTableIo> treeTable, String globalLabel) {
        if ((treeTable.getRoot() != null)
                && (treeTable.getRoot().getChildren().size() > LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)) {
            treeTable.getRoot().getChildren().get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)
                    .getValue().setAddress(globalLabel);
        }
    }

    private void updateSummaryLabel() {
        if (lastSummary_ == null) {
            lblDiffSummary.setText(I18n.get("ladder.diff.none"));
            return;
        }
        int totalDiffs = allCellDiffs_.size() + commentDiffOrig_.size() + commentDiffRev_.size();
        if (lastSummary_.isEmpty()) {
            lblDiffSummary.setText(I18n.get("ladder.diff.none"));
        } else {
            String base = I18n.get("ladder.diff.summary",
                    lastSummary_.totalInserts(),
                    lastSummary_.totalDeletes(),
                    lastSummary_.totalChanges());
            if (!allCellDiffs_.isEmpty() && (currentDiffIndex_ >= 0)) {
                lblDiffSummary.setText(base + "  (" + (currentDiffIndex_ + 1) + " / " + allCellDiffs_.size() + ")");
            } else {
                lblDiffSummary.setText(base);
            }
        }
        btnDiffPrev.setDisable(allCellDiffs_.isEmpty());
        btnDiffNext.setDisable(allCellDiffs_.isEmpty());
        if (totalDiffs < 0) {
            lblDiffSummary.setText("");
        }
    }

    public void difference(LadderJson ladderJsonOriginal, Path pathOriginal,
            LadderJson ladderJsonRevised, Path pathRevised) {
        diffarence(ladderJsonOriginal, pathOriginal, ladderJsonRevised, pathRevised);
    }

    public void diffarence(LadderJson ladderJsonOriginal, Path pathOriginal,
            LadderJson ladderJsonRevised, Path pathRevised) {
        if ((ladderJsonOriginal == null) || (ladderJsonRevised == null)
                || (ladderJsonOriginal.getLadders() == null) || (ladderJsonRevised.getLadders() == null)) {
            return;
        }

        jsonOriginal_ = ladderJsonOriginal;
        jsonRevised_ = ladderJsonRevised;
        pathOriginal_ = pathOriginal;
        pathRevised_ = pathRevised;

        tabLadderOriginal.getTabs().clear();
        tabLadderRevised.getTabs().clear();
        treeTableIoOriginal.getRoot().getChildren().clear();
        treeTableIoRevised.getRoot().getChildren().clear();
        deltabs_.clear();
        allCellDiffs_.clear();
        commentDiffOrig_.clear();
        commentDiffRev_.clear();
        currentDiffIndex_ = -1;

        String globalLabel = I18n.get("ladder.io.global").replace(" ", "_");

        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMapOriginal = new CopyOnWriteArrayList<>();
        CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMapOriginal = new CopyOnWriteArrayList<>();
        treeTableIoOriginal.getRoot().getChildren().add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX,
                new TreeItem<>(new LadderTreeTableIo(globalLabel, LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)));
        ioMapOriginal.add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, new ConcurrentHashMap<>());
        commentMapOriginal.add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, new ConcurrentHashMap<>());

        CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMapRevised = new CopyOnWriteArrayList<>();
        CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMapRevised = new CopyOnWriteArrayList<>();
        treeTableIoRevised.getRoot().getChildren().add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX,
                new TreeItem<>(new LadderTreeTableIo(globalLabel, LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)));
        ioMapRevised.add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, new ConcurrentHashMap<>());
        commentMapRevised.add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, new ConcurrentHashMap<>());

        if (!ladders_.ladderJsonLoad(null, tabLadderOriginal, treeTableIoOriginal, ioMapOriginal,
                commentMapOriginal, null, ladderJsonOriginal)) {
            return;
        }
        ladders_.checkConnectLadder(tabLadderOriginal, treeTableIoOriginal, ioMapOriginal);

        if (!ladders_.ladderJsonLoad(null, tabLadderRevised, treeTableIoRevised, ioMapRevised,
                commentMapRevised, null, ladderJsonRevised)) {
            return;
        }
        ladders_.checkConnectLadder(tabLadderRevised, treeTableIoRevised, ioMapRevised);

        indexTabs(tabLadderOriginal, true);
        indexTabs(tabLadderRevised, false);

        for (Deltab dt : deltabs_.values()) {
            if ((dt.tabOriginal != null) && (dt.tabRevised != null)) {
                ScrollPane spOrig = (ScrollPane) dt.tabOriginal.getContent();
                ScrollPane spRev = (ScrollPane) dt.tabRevised.getContent();
                linkScrollSync(spOrig, spRev);
            }
        }

        lastSummary_ = LadderDiffEngine.compute(ladderJsonOriginal, ladderJsonRevised);

        for (LadderDiffEngine.TabDiffResult tabResult : lastSummary_.tabs()) {
            Deltab dt = deltabs_.get(tabResult.tabName());
            if (dt == null) {
                continue;
            }
            applyTabBadge(dt.tabOriginal, tabResult.tabName(), tabResult.tabStatus());
            applyTabBadge(dt.tabRevised, tabResult.tabName(), tabResult.tabStatus());

            LadderPane paneOrig = (dt.tabOriginal != null)
                    ? (LadderPane) ((ScrollPane) dt.tabOriginal.getContent()).getContent()
                    : null;
            LadderPane paneRev = (dt.tabRevised != null)
                    ? (LadderPane) ((ScrollPane) dt.tabRevised.getContent()).getContent()
                    : null;

            for (LadderDiffEngine.CellDiff diff : tabResult.cellDiffs()) {
                allCellDiffs_.add(diff);
                if ((paneOrig != null) && (diff.origColumn() > 0) && (diff.origRow() > 0)) {
                    LadderGridPane gp = paneOrig.findGridPane(diff.origColumn(), diff.origRow());
                    if (gp != null) {
                        gp.changeDifference(diff.type());
                    }
                }
                if ((paneRev != null) && (diff.revColumn() > 0) && (diff.revRow() > 0)) {
                    LadderGridPane gp = paneRev.findGridPane(diff.revColumn(), diff.revRow());
                    if (gp != null) {
                        gp.changeDifference(diff.type());
                    }
                }
            }
        }

        Map<Integer, String> origScopeNames = buildScopeNameMap(ladderJsonOriginal.getLadders());
        Map<Integer, String> revScopeNames = buildScopeNameMap(ladderJsonRevised.getLadders());
        for (LadderDiffEngine.IoCommentDiff cd : lastSummary_.commentDiffs()) {
            String keyOrig = origScopeNames.getOrDefault(cd.scopeIdx(), String.valueOf(cd.scopeIdx()))
                    + ":" + cd.address();
            String keyRev = revScopeNames.getOrDefault(cd.scopeIdx(), String.valueOf(cd.scopeIdx()))
                    + ":" + cd.address();
            if (cd.type() == LadderGridPane.DifferenceType.DELETE) {
                commentDiffOrig_.put(keyOrig, cd.type());
                commentDiffOrig_.put(cd.scopeIdx() + ":" + cd.address(), cd.type());
            } else if (cd.type() == LadderGridPane.DifferenceType.INSERT) {
                commentDiffRev_.put(keyRev, cd.type());
                commentDiffRev_.put(cd.scopeIdx() + ":" + cd.address(), cd.type());
            } else {
                commentDiffOrig_.put(keyOrig, cd.type());
                commentDiffOrig_.put(cd.scopeIdx() + ":" + cd.address(), cd.type());
                commentDiffRev_.put(keyRev, cd.type());
                commentDiffRev_.put(cd.scopeIdx() + ":" + cd.address(), cd.type());
            }
        }

        applyTheme(theme_);
        refreshLocalizedUi();
        if (!allCellDiffs_.isEmpty()) {
            navigateDiff(1);
        }
    }

    private void indexTabs(TabPane tabPane, boolean original) {
        for (int i = 0; i < tabPane.getTabs().size(); i++) {
            Tab tab = tabPane.getTabs().get(i);
            LadderPane pane = (LadderPane) ((ScrollPane) tab.getContent()).getContent();
            String rawName = pane.getLadder().getName();
            tab.setUserData(rawName);
            Deltab dt = deltabs_.computeIfAbsent(rawName, k -> new Deltab());
            if (original) {
                dt.tabOriginal = tab;
                dt.indexOriginal = i;
            } else {
                dt.tabRevised = tab;
                dt.indexRevised = i;
            }
        }
    }

    private static Map<Integer, String> buildScopeNameMap(List<LadderJsonLadder> ladders) {
        Map<Integer, String> map = new HashMap<>();
        map.put(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, "@GLOBAL");
        if (ladders != null) {
            for (LadderJsonLadder ladder : ladders) {
                if ((ladder != null) && (ladder.getIdx() != null) && (ladder.getName() != null)) {
                    map.put(ladder.getIdx(), ladder.getName().replace(" ", "_"));
                }
            }
        }
        return map;
    }

    private static void applyTabBadge(Tab tab, String rawName, LadderGridPane.DifferenceType status) {
        if (tab == null) {
            return;
        }
        if (status == null) {
            tab.setText(rawName);
            return;
        }
        String prefix = switch (status) {
            case INSERT -> "[+] ";
            case DELETE -> "[-] ";
            case CHANGE -> "[~] ";
        };
        tab.setText(prefix + rawName);
    }

    private void linkScrollSync(ScrollPane spA, ScrollPane spB) {
        spA.vvalueProperty().addListener((obs, oldVal, newVal) -> {
            if (!syncingScroll_ && (newVal != null)) {
                syncingScroll_ = true;
                try {
                    spB.setVvalue(newVal.doubleValue());
                } finally {
                    syncingScroll_ = false;
                }
            }
        });
        spB.vvalueProperty().addListener((obs, oldVal, newVal) -> {
            if (!syncingScroll_ && (newVal != null)) {
                syncingScroll_ = true;
                try {
                    spA.setVvalue(newVal.doubleValue());
                } finally {
                    syncingScroll_ = false;
                }
            }
        });
        spA.hvalueProperty().addListener((obs, oldVal, newVal) -> {
            if (!syncingScroll_ && (newVal != null)) {
                syncingScroll_ = true;
                try {
                    spB.setHvalue(newVal.doubleValue());
                } finally {
                    syncingScroll_ = false;
                }
            }
        });
        spB.hvalueProperty().addListener((obs, oldVal, newVal) -> {
            if (!syncingScroll_ && (newVal != null)) {
                syncingScroll_ = true;
                try {
                    spA.setHvalue(newVal.doubleValue());
                } finally {
                    syncingScroll_ = false;
                }
            }
        });
    }

    private void navigateDiff(int step) {
        if (allCellDiffs_.isEmpty()) {
            return;
        }
        int size = allCellDiffs_.size();
        if (currentDiffIndex_ < 0) {
            currentDiffIndex_ = (step >= 0) ? 0 : (size - 1);
        } else {
            currentDiffIndex_ = (currentDiffIndex_ + step + size) % size;
        }
        LadderDiffEngine.CellDiff diff = allCellDiffs_.get(currentDiffIndex_);
        Deltab dt = deltabs_.get(diff.tabName());
        if (dt != null) {
            syncingTab_ = true;
            try {
                if ((dt.tabOriginal != null) && (dt.indexOriginal >= 0)) {
                    tabLadderOriginal.getSelectionModel().select(dt.indexOriginal);
                }
                if ((dt.tabRevised != null) && (dt.indexRevised >= 0)) {
                    tabLadderRevised.getSelectionModel().select(dt.indexRevised);
                }
            } finally {
                syncingTab_ = false;
            }
            if ((dt.tabOriginal != null) && (diff.origColumn() > 0) && (diff.origRow() > 0)) {
                selectCellInTab(dt.tabOriginal, diff.origColumn(), diff.origRow());
            }
            if ((dt.tabRevised != null) && (diff.revColumn() > 0) && (diff.revRow() > 0)) {
                selectCellInTab(dt.tabRevised, diff.revColumn(), diff.revRow());
            }
        }
        updateSummaryLabel();
    }

    private void selectCellInTab(Tab tab, int col, int row) {
        if (!(tab.getContent() instanceof ScrollPane sp) || !(sp.getContent() instanceof LadderPane pane)) {
            return;
        }
        LadderGrid grid = pane.getLadder().findGrid(col, row);
        if (grid != null) {
            ladders_.getLadderCommand().blockChangeSelect(sp, pane, grid, false);
        }
    }

    private void swapSides() {
        if ((jsonOriginal_ == null) || (jsonRevised_ == null)) {
            return;
        }
        LadderJson tmpJson = jsonOriginal_;
        Path tmpPath = pathOriginal_;
        diffarence(jsonRevised_, pathRevised_, tmpJson, tmpPath);
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
    }
}
