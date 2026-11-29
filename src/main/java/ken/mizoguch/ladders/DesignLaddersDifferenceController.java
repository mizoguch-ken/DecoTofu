/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import com.google.gson.Gson;
import com.github.difflib.DiffUtils;
import com.github.difflib.patch.AbstractDelta;
import com.github.difflib.patch.Chunk;
import com.github.difflib.patch.Patch;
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
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import ken.mizoguch.decotofu.I18n;

/**
 *
 * @author mizoguch-ken
 */
public class DesignLaddersDifferenceController implements Initializable {

    public DesignLaddersDifferenceController() {
    }

    @FXML
    private HBox paneRoot;
    // main
    @FXML
    private VBox vboxIoLadderOriginal;
    @FXML
    private Label labelIoLadderOriginal;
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
    private Label labelIoLadderRevised;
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

    private class Deltab {

        Tab tabOriginal;
        int indexOriginal;

        Tab tabRevised;
        int indexRevised;

        private Deltab() {
            tabOriginal = null;
            indexOriginal = -1;

            tabRevised = null;
            indexRevised = -1;
        }
    }

    private Stage stage_;
    private Ladders ladders_;
    private Path pathOriginal_, pathRevised_;
    private Consumer<Locale> languageListener_;
    private final Map<String, Deltab> deltabs_ = new HashMap<>();
    private boolean syncingSplit_, syncingTab_, syncingScroll_;

    public void cleanUp() {
        if (languageListener_ != null) {
            I18n.removeListener(languageListener_);
            languageListener_ = null;
        }
    }

    private void addEventDesign() {
        // root
        stage_.setOnShown((WindowEvent event) -> {
            splitIoLadderOriginal.setDividerPositions(0.382);
            splitIoLadderRevised.setDividerPositions(0.382);
        });
        stage_.setOnHidden((WindowEvent event) -> {
            cleanUp();
        });
        languageListener_ = locale -> {
            if (Platform.isFxApplicationThread()) {
                refreshLocalizedUi();
            } else {
                Platform.runLater(this::refreshLocalizedUi);
            }
        };
        I18n.addListener(languageListener_);

        // split
        splitIoLadderOriginal.getDividers().get(0).positionProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!syncingSplit_ && (newValue != null)) {
                        syncingSplit_ = true;
                        try {
                            splitIoLadderRevised.setDividerPositions(newValue.doubleValue());
                        } finally {
                            syncingSplit_ = false;
                        }
                    }
                });
        splitIoLadderRevised.getDividers().get(0).positionProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!syncingSplit_ && (newValue != null)) {
                        syncingSplit_ = true;
                        try {
                            splitIoLadderOriginal.setDividerPositions(newValue.doubleValue());
                        } finally {
                            syncingSplit_ = false;
                        }
                    }
                });

        // io
        treeTableIoAddressOriginal
                .setCellValueFactory((TreeTableColumn.CellDataFeatures<LadderTreeTableIo, String> param) -> {
                    return param.getValue().getValue().addressProperty();
                });
        treeTableIoCommentOriginal
                .setCellValueFactory((TreeTableColumn.CellDataFeatures<LadderTreeTableIo, String> param) -> {
                    return param.getValue().getValue().commentProperty();
                });
        treeTableIoAddressRevised
                .setCellValueFactory((TreeTableColumn.CellDataFeatures<LadderTreeTableIo, String> param) -> {
                    return param.getValue().getValue().addressProperty();
                });
        treeTableIoCommentRevised
                .setCellValueFactory((TreeTableColumn.CellDataFeatures<LadderTreeTableIo, String> param) -> {
                    return param.getValue().getValue().commentProperty();
                });

        // tabpane
        tabLadderOriginal.getSelectionModel().selectedIndexProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!syncingTab_ && (newValue != null) && (newValue.intValue() >= 0)
                            && (newValue.intValue() < tabLadderOriginal.getTabs().size())) {
                        String name = tabLadderOriginal.getTabs().get(newValue.intValue()).getText();
                        if (deltabs_.containsKey(name) && (deltabs_.get(name).tabRevised != null)) {
                            syncingTab_ = true;
                            try {
                                tabLadderRevised.getSelectionModel().select(deltabs_.get(name).indexRevised);
                            } finally {
                                syncingTab_ = false;
                            }
                        }
                    }
                });
        tabLadderRevised.getSelectionModel().selectedIndexProperty()
                .addListener((ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                    if (!syncingTab_ && (newValue != null) && (newValue.intValue() >= 0)
                            && (newValue.intValue() < tabLadderRevised.getTabs().size())) {
                        String name = tabLadderRevised.getTabs().get(newValue.intValue()).getText();
                        if (deltabs_.containsKey(name) && (deltabs_.get(name).tabOriginal != null)) {
                            syncingTab_ = true;
                            try {
                                tabLadderOriginal.getSelectionModel().select(deltabs_.get(name).indexOriginal);
                            } finally {
                                syncingTab_ = false;
                            }
                        }
                    }
                });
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
        // io
        treeTableIoOriginal.setCache(true);
        treeTableIoRevised.setCache(true);
        refreshLocalizedUi();
    }

    private void refreshLocalizedUi() {
        if (stage_ != null) {
            stage_.setTitle(I18n.get("ladder.diff.title"));
        }
        if (pathOriginal_ == null) {
            labelIoLadderOriginal.setText(I18n.get("ladder.diff.reference"));
        } else {
            labelIoLadderOriginal.setText(I18n.get("ladder.diff.referenceWithPath", pathOriginal_.toString()));
        }
        treeTableIoAddressOriginal.setText(I18n.get("ladder.col.address"));
        treeTableIoCommentOriginal.setText(I18n.get("ladder.col.comment"));

        if (pathRevised_ == null) {
            labelIoLadderRevised.setText(I18n.get("ladder.diff.current"));
        } else {
            labelIoLadderRevised.setText(I18n.get("ladder.diff.currentWithPath", pathRevised_.toString()));
        }
        treeTableIoAddressRevised.setText(I18n.get("ladder.col.address"));
        treeTableIoCommentRevised.setText(I18n.get("ladder.col.comment"));

        String globalLabel = I18n.get("ladder.io.global").replace(" ", "_");
        if ((treeTableIoOriginal.getRoot() != null) && !treeTableIoOriginal.getRoot().getChildren().isEmpty()) {
            treeTableIoOriginal.getRoot().getChildren().get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)
                    .getValue().setAddress(globalLabel);
        }
        if ((treeTableIoRevised.getRoot() != null) && !treeTableIoRevised.getRoot().getChildren().isEmpty()) {
            treeTableIoRevised.getRoot().getChildren().get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)
                    .getValue().setAddress(globalLabel);
        }
    }

    /**
     *
     * @param ladderJsonOriginal
     * @param pathOriginal
     * @param ladderJsonRevised
     * @param pathRevised
     */
    public void diffarence(LadderJson ladderJsonOriginal, Path pathOriginal, LadderJson ladderJsonRevised,
            Path pathRevised) {
        if ((ladderJsonOriginal.getLadders() != null) && (ladderJsonRevised.getLadders() != null)) {
            int columnIndex, columnSize, rowIndex, rowSize;
            int index, size, index2, size2;

            pathOriginal_ = pathOriginal;
            pathRevised_ = pathRevised;
            refreshLocalizedUi();

            // original ladder
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMapOriginal = new CopyOnWriteArrayList<>();
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMapOriginal = new CopyOnWriteArrayList<>();
            List<String> jsonOriginal = new ArrayList<>();

            // original global
            String globalLabel = I18n.get("ladder.io.global").replace(" ", "_");
            treeTableIoOriginal.getRoot().getChildren().add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX,
                    new TreeItem<>(new LadderTreeTableIo(globalLabel, LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)));
            ioMapOriginal.add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, new ConcurrentHashMap<>());
            commentMapOriginal.add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, new ConcurrentHashMap<>());

            // revised ladder
            CopyOnWriteArrayList<ConcurrentHashMap<String, LadderIo>> ioMapRevised = new CopyOnWriteArrayList<>();
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMapRevised = new CopyOnWriteArrayList<>();
            List<String> jsonRevised = new ArrayList<>();

            // revised global
            treeTableIoRevised.getRoot().getChildren().add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX,
                    new TreeItem<>(new LadderTreeTableIo(globalLabel, LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)));
            ioMapRevised.add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, new ConcurrentHashMap<>());
            commentMapRevised.add(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, new ConcurrentHashMap<>());

            // connect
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

            // diff
            Chunk<String> chunk;
            List<LadderJsonBlock> blocksOriginal;
            List<LadderJsonBlock> blocksRevised;
            LadderJsonBlock block;
            Patch<String> patch;
            AbstractDelta<String> delta;
            Tab tab;
            Gson gson = new Gson();

            for (index = 0, size = tabLadderOriginal.getTabs().size(); index < size; index++) {
                tab = tabLadderOriginal.getTabs().get(index);
                if (!deltabs_.containsKey(tab.getText())) {
                    deltabs_.put(tab.getText(), new Deltab());
                }
                deltabs_.get(tab.getText()).tabOriginal = tab;
                deltabs_.get(tab.getText()).indexOriginal = index;
            }

            for (index = 0, size = tabLadderRevised.getTabs().size(); index < size; index++) {
                tab = tabLadderRevised.getTabs().get(index);
                if (!deltabs_.containsKey(tab.getText())) {
                    deltabs_.put(tab.getText(), new Deltab());
                }
                deltabs_.get(tab.getText()).tabRevised = tab;
                deltabs_.get(tab.getText()).indexRevised = index;
            }

            for (Map.Entry<String, Deltab> entry : deltabs_.entrySet()) {
                if ((entry.getValue().tabOriginal != null) && (entry.getValue().tabRevised != null)) {
                    ScrollPane scrollPaneOriginal = (ScrollPane) entry.getValue().tabOriginal.getContent();
                    LadderPane paneOriginal = (LadderPane) scrollPaneOriginal.getContent();
                    ScrollPane scrollPaneRevised = (ScrollPane) entry.getValue().tabRevised.getContent();
                    LadderPane paneRevised = (LadderPane) scrollPaneRevised.getContent();

                    // scroll synchronization
                    scrollPaneOriginal.vvalueProperty().addListener(
                            (ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                                if (!syncingScroll_ && (newValue != null)) {
                                    syncingScroll_ = true;
                                    try {
                                        scrollPaneRevised.setVvalue(newValue.doubleValue());
                                    } finally {
                                        syncingScroll_ = false;
                                    }
                                }
                            });
                    scrollPaneOriginal.hvalueProperty().addListener(
                            (ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                                if (!syncingScroll_ && (newValue != null)) {
                                    syncingScroll_ = true;
                                    try {
                                        scrollPaneRevised.setHvalue(newValue.doubleValue());
                                    } finally {
                                        syncingScroll_ = false;
                                    }
                                }
                            });
                    scrollPaneRevised.vvalueProperty().addListener(
                            (ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                                if (!syncingScroll_ && (newValue != null)) {
                                    syncingScroll_ = true;
                                    try {
                                        scrollPaneOriginal.setVvalue(newValue.doubleValue());
                                    } finally {
                                        syncingScroll_ = false;
                                    }
                                }
                            });
                    scrollPaneRevised.hvalueProperty().addListener(
                            (ObservableValue<? extends Number> observable, Number oldValue, Number newValue) -> {
                                if (!syncingScroll_ && (newValue != null)) {
                                    syncingScroll_ = true;
                                    try {
                                        scrollPaneOriginal.setHvalue(newValue.doubleValue());
                                    } finally {
                                        syncingScroll_ = false;
                                    }
                                }
                            });

                    LadderJsonLadder origJsonLadder = ladderJsonOriginal.getLadders().get(entry.getValue().indexOriginal);
                    LadderJsonLadder revJsonLadder = ladderJsonRevised.getLadders().get(entry.getValue().indexRevised);
                    if ((origJsonLadder == null) || (revJsonLadder == null)
                            || (origJsonLadder.getRow() == null) || (revJsonLadder.getRow() == null)
                            || (origJsonLadder.getColumn() == null) || (revJsonLadder.getColumn() == null)) {
                        continue;
                    }

                    // to match grid size
                    int origRows = origJsonLadder.getRow();
                    int revRows = revJsonLadder.getRow();
                    if (origRows < revRows) {
                        padMissingRows(paneOriginal, origRows, revRows, origJsonLadder.getColumn());
                    } else if (origRows > revRows) {
                        padMissingRows(paneRevised, revRows, origRows, revJsonLadder.getColumn());
                    }

                    // canonical block lists
                    jsonOriginal.clear();
                    blocksOriginal = sortedBlocksCopy(origJsonLadder.getBlocks());
                    for (index = 0, size = blocksOriginal.size(); index < size; index++) {
                        jsonOriginal.add(gson.toJson(blocksOriginal.get(index)));
                    }

                    jsonRevised.clear();
                    blocksRevised = sortedBlocksCopy(revJsonLadder.getBlocks());
                    for (index = 0, size = blocksRevised.size(); index < size; index++) {
                        jsonRevised.add(gson.toJson(blocksRevised.get(index)));
                    }

                    // diff patch
                    patch = DiffUtils.diff(jsonOriginal, jsonRevised);
                    for (index = 0, size = patch.getDeltas().size(); index < size; index++) {
                        delta = patch.getDeltas().get(index);
                        switch (delta.getType()) {
                            case CHANGE:
                                chunk = delta.getSource();
                                markBlocks(paneOriginal, blocksOriginal, chunk, LadderGridPane.DifferenceType.CHANGE);
                                chunk = delta.getTarget();
                                markBlocks(paneRevised, blocksRevised, chunk, LadderGridPane.DifferenceType.CHANGE);
                                break;
                            case DELETE:
                                chunk = delta.getSource();
                                markBlocks(paneOriginal, blocksOriginal, chunk, LadderGridPane.DifferenceType.DELETE);
                                break;
                            case INSERT:
                                chunk = delta.getTarget();
                                markBlocks(paneRevised, blocksRevised, chunk, LadderGridPane.DifferenceType.INSERT);
                                break;
                        }
                    }
                }
            }

            // initial select
            if (!tabLadderRevised.getTabs().isEmpty()) {
                String name = tabLadderRevised.getTabs().get(0).getText();
                if (deltabs_.containsKey(name)) {
                    if (deltabs_.get(name).tabOriginal != null) {
                        tabLadderOriginal.getSelectionModel().select(deltabs_.get(name).indexOriginal);
                    }
                }
            }
        }
    }

    /**
     *
     * @param stage
     * @param ladders
     */
    public void startUp(Stage stage, Ladders ladders) {
        stage_ = stage;
        ladders_ = ladders;

        treeTableIoOriginal.setRoot(new TreeItem<>());
        treeTableIoRevised.setRoot(new TreeItem<>());

        // design
        addEventDesign();
        runInitDesign();
    }

    private static void padMissingRows(LadderPane pane, int fromRow, int toRow, int columnSize) {
        if ((fromRow <= 0) || (fromRow >= toRow)) {
            return;
        }
        for (int rowIndex = fromRow; rowIndex < toRow; rowIndex++) {
            LadderGridPane prevRowPane = pane.findGridPane(0, rowIndex - 1);
            if (prevRowPane == null) {
                break;
            }
            LadderGrid grid = prevRowPane.getLadderGrid();
            LadderGrid gridBuf = null;
            for (int columnIndex = 0; (columnIndex < columnSize) && (grid != null); columnIndex++) {
                LadderGridPane gridPane = pane.addGrid(columnIndex, rowIndex);
                LadderGrid gridNew = gridPane.getLadderGrid();
                gridNew.setLeftLadderGrid(gridBuf);
                gridNew.setUpLadderGrid(grid);
                if (gridBuf != null) {
                    gridBuf.setRightLadderGrid(gridNew);
                }
                gridNew.setDownLadderGrid(grid.getDownLadderGrid());
                if (columnIndex == 0) {
                    gridNew.setBlock(LadderBlock.CONTENTS);
                    gridPane.changeBlock();
                } else {
                    gridPane.changeDifference(LadderGridPane.DifferenceType.DELETE);
                }
                gridBuf = gridNew;
                if (grid.getDownLadderGrid() != null) {
                    grid.getDownLadderGrid().setUpLadderGrid(gridNew);
                }
                grid.setDownLadderGrid(gridNew);
                grid = grid.getRightLadderGrid();
            }
        }
        pane.getLadder().setRow(toRow);
    }

    private static List<LadderJsonBlock> sortedBlocksCopy(List<LadderJsonBlock> source) {
        List<LadderJsonBlock> copy = new ArrayList<>();
        if (source != null) {
            for (LadderJsonBlock block : source) {
                if (block != null) {
                    copy.add(block);
                }
            }
            copy.sort((a, b) -> {
                int r1 = (a.getRowIndex() != null) ? a.getRowIndex() : Integer.MIN_VALUE;
                int r2 = (b.getRowIndex() != null) ? b.getRowIndex() : Integer.MIN_VALUE;
                int cmp = Integer.compare(r1, r2);
                if (cmp != 0) {
                    return cmp;
                }
                int c1 = (a.getColumnIndex() != null) ? a.getColumnIndex() : Integer.MIN_VALUE;
                int c2 = (b.getColumnIndex() != null) ? b.getColumnIndex() : Integer.MIN_VALUE;
                return Integer.compare(c1, c2);
            });
        }
        return copy;
    }

    private static void markBlocks(LadderPane pane, List<LadderJsonBlock> blocks, Chunk<String> chunk,
            LadderGridPane.DifferenceType diffType) {
        if ((blocks == null) || (chunk == null)) {
            return;
        }
        int base = chunk.getPosition();
        for (int i = 0, size = chunk.getLines().size(); i < size; i++) {
            int idx = base + i;
            if ((idx < 0) || (idx >= blocks.size())) {
                continue;
            }
            LadderJsonBlock block = blocks.get(idx);
            if ((block == null) || (block.getColumnIndex() == null) || (block.getRowIndex() == null)) {
                continue;
            }
            LadderGridPane target = pane.findGridPane(block.getColumnIndex(), block.getRowIndex());
            if (target != null) {
                target.changeDifference(diffType);
            }
        }
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
    }
}
