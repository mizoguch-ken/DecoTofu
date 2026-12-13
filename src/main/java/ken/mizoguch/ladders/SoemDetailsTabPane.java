package ken.mizoguch.ladders;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableCell;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableRow;
import javafx.scene.control.TreeTableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.soem.Soem;

/**
 * Tab 4 of {@link SoemMonitorDialog}: hierarchical SOEM slave details / CoE summary tree
 * with live filtering and direct jump-to-SDO navigation.
 */
final class SoemDetailsTabPane {

    private final SoemMonitorContext context_;
    private final Tab tab_ = new Tab();

    private final Button btnSlaveInfo_ = new Button();
    private final CheckBox chkIncludeSdo_ = new CheckBox();
    private final TextField txtDetailsFilter_ = new TextField();
    private final Button btnDetailsExpand_ = new Button();
    private final Button btnDetailsCollapse_ = new Button();
    private final Button btnDetailsCopy_ = new Button();
    private final Label lblDetailsStatus_ = new Label();
    private final TreeTableView<SoemMonitorModels.DetailRow> treeSlaveInfo_ = new TreeTableView<>();
    private final TreeTableColumn<SoemMonitorModels.DetailRow, String> colDetailItem_ = new TreeTableColumn<>();
    private final TreeTableColumn<SoemMonitorModels.DetailRow, String> colDetailValue_ = new TreeTableColumn<>();
    private final MenuItem menuCopyDetailValue_ = new MenuItem();
    private final MenuItem menuDetailsOpenSdo_ = new MenuItem();
    private final MenuItem menuExpandAll_ = new MenuItem();
    private final MenuItem menuCollapseAll_ = new MenuItem();

    private String detailsStatusKey_;
    private Object[] detailsStatusArgs_;

    SoemDetailsTabPane(SoemMonitorContext context) {
        context_ = context;
        setupUi();
    }

    Tab tab() {
        return tab_;
    }

    private void setupUi() {
        txtDetailsFilter_.setPrefWidth(220.0);
        txtDetailsFilter_.textProperty().addListener((obs, o, n) -> rebuildTreeFromSummary());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox toolbar = new HBox(
                8.0,
                btnSlaveInfo_,
                chkIncludeSdo_,
                txtDetailsFilter_,
                spacer,
                btnDetailsExpand_,
                btnDetailsCollapse_,
                btnDetailsCopy_);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(8.0));

        lblDetailsStatus_.getStyleClass().add("command-input-hint");
        lblDetailsStatus_.setWrapText(true);
        lblDetailsStatus_.setPadding(new Insets(0.0, 8.0, 6.0, 8.0));
        lblDetailsStatus_.setManaged(false);
        lblDetailsStatus_.setVisible(false);

        treeSlaveInfo_.setShowRoot(false);
        treeSlaveInfo_.setColumnResizePolicy(TreeTableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colDetailItem_.setCellValueFactory(p -> ((p.getValue() != null) && (p.getValue().getValue() != null))
                ? p.getValue().getValue().item_
                : null);
        colDetailValue_.setCellValueFactory(p -> ((p.getValue() != null) && (p.getValue().getValue() != null))
                ? p.getValue().getValue().value_
                : null);

        colDetailItem_.setCellFactory(col -> new TreeTableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-section", "soem-mono");
                TreeTableRow<SoemMonitorModels.DetailRow> row = getTableRow();
                SoemMonitorModels.DetailRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                if (data.styleClasses().contains("soem-section") || data.isParentNode()) {
                    getStyleClass().add("soem-section");
                } else if (data.styleClasses().contains("soem-mono")) {
                    getStyleClass().add("soem-mono");
                }
            }
        });

        colDetailValue_.setCellFactory(col -> new TreeTableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("soem-state-op", "soem-state-warn", "soem-state-err", "soem-mono",
                        "soem-section");
                TreeTableRow<SoemMonitorModels.DetailRow> row = getTableRow();
                SoemMonitorModels.DetailRow data = (row != null) ? row.getItem() : null;
                if (empty || (item == null) || (data == null)) {
                    setText(null);
                    return;
                }
                setText(item);
                for (String cls : data.styleClasses()) {
                    if (!"soem-section".equals(cls)) {
                        getStyleClass().add(cls);
                    }
                }
            }
        });

        menuCopyDetailValue_.setOnAction(e -> {
            TreeItem<SoemMonitorModels.DetailRow> selected = treeSlaveInfo_.getSelectionModel().getSelectedItem();
            if ((selected != null) && (selected.getValue() != null)) {
                SoemMonitorModels.DetailRow row = selected.getValue();
                String text = !row.value().isEmpty() ? row.value() : row.item();
                SoemMonitorModels.copyToClipboard(text);
                setDetailsStatus("soem.monitor.diag.copied", text);
            }
        });
        menuDetailsOpenSdo_.setOnAction(e -> {
            TreeItem<SoemMonitorModels.DetailRow> selected = treeSlaveInfo_.getSelectionModel().getSelectedItem();
            if (selected != null) {
                openDetailNodeInSdo(selected);
            }
        });
        menuExpandAll_.setOnAction(e -> setTreeExpanded(treeSlaveInfo_.getRoot(), true, true));
        menuCollapseAll_.setOnAction(e -> setTreeExpanded(treeSlaveInfo_.getRoot(), false, true));

        ContextMenu treeMenu = new ContextMenu(
                menuDetailsOpenSdo_,
                new SeparatorMenuItem(),
                menuCopyDetailValue_,
                menuExpandAll_,
                menuCollapseAll_);
        treeMenu.setOnShowing(e -> {
            TreeItem<SoemMonitorModels.DetailRow> sel = treeSlaveInfo_.getSelectionModel().getSelectedItem();
            boolean hasSel = (sel != null) && (sel.getValue() != null);
            boolean hasTree = (treeSlaveInfo_.getRoot() != null) && !treeSlaveInfo_.getRoot().getChildren().isEmpty();
            boolean hasCoe = hasSel && SoemMonitorModels.COE_OBJ_PATTERN.matcher(sel.getValue().item()).find();
            menuDetailsOpenSdo_.setDisable(!hasCoe);
            menuCopyDetailValue_.setDisable(!hasSel);
            menuExpandAll_.setDisable(!hasTree);
            menuCollapseAll_.setDisable(!hasTree);
        });
        treeSlaveInfo_.setContextMenu(treeMenu);
        treeSlaveInfo_.getColumns().setAll(List.of(colDetailItem_, colDetailValue_));

        VBox.setVgrow(treeSlaveInfo_, Priority.ALWAYS);
        VBox box = new VBox(toolbar, lblDetailsStatus_, treeSlaveInfo_);
        tab_.setClosable(false);
        tab_.setContent(box);

        btnSlaveInfo_.setOnAction(e -> inspectSlaveInfoAsync(chkIncludeSdo_.isSelected()));
        btnDetailsExpand_.setOnAction(e -> setTreeExpanded(treeSlaveInfo_.getRoot(), true, true));
        btnDetailsCollapse_.setOnAction(e -> setTreeExpanded(treeSlaveInfo_.getRoot(), false, true));
        btnDetailsCopy_.setOnAction(e -> {
            if (context_.currentSlaveInfo() != null) {
                SoemMonitorFormatter.DetailNode filtered = SoemMonitorFormatter.filterDetailTree(
                        context_.currentSlaveInfo().root(), txtDetailsFilter_.getText());
                String txt = SoemMonitorFormatter.formatDetailTreeText(filtered);
                SoemMonitorModels.copyToClipboard(txt);
                setDetailsStatus("soem.monitor.diag.copiedAll");
            }
        });
    }

    void applyLocalizedTexts() {
        tab_.setText(I18n.get("soem.monitor.tab.details"));
        btnSlaveInfo_.setText(I18n.get("soem.monitor.diag.slaveInfo"));
        chkIncludeSdo_.setText(I18n.get("soem.monitor.diag.includeSdo"));
        txtDetailsFilter_.setPromptText(I18n.get("soem.monitor.details.filterPrompt"));
        btnDetailsExpand_.setText(I18n.get("soem.monitor.diag.expandAll"));
        btnDetailsCollapse_.setText(I18n.get("soem.monitor.diag.collapseAll"));
        btnDetailsCopy_.setText(I18n.get("soem.monitor.diag.copyAll"));
        colDetailItem_.setText(I18n.get("soem.monitor.diag.col.item"));
        colDetailValue_.setText(I18n.get("soem.monitor.diag.col.value"));
        treeSlaveInfo_.setPlaceholder(new Label(I18n.get("soem.monitor.diag.slaveInfo.empty")));
        menuDetailsOpenSdo_.setText(I18n.get("soem.monitor.details.openInSdo"));
        menuCopyDetailValue_.setText(I18n.get("soem.monitor.diag.copyValue"));
        menuExpandAll_.setText(I18n.get("soem.monitor.diag.expandAll"));
        menuCollapseAll_.setText(I18n.get("soem.monitor.diag.collapseAll"));

        if (detailsStatusKey_ != null) {
            setDetailsStatus(detailsStatusKey_, detailsStatusArgs_);
        }
        String lastJson = context_.lastSlaveInfoJson();
        if (lastJson != null) {
            SoemMonitorFormatter.SlaveInfoSummary summary = SoemMonitorFormatter.parseSlaveInfo(lastJson);
            if (summary != null) {
                context_.setCurrentSlaveInfo(summary);
                rebuildTreeFromSummary();
            }
        }
    }

    void updateControlButtons(boolean running, boolean busy) {
        btnSlaveInfo_.setDisable(!running || busy);
        chkIncludeSdo_.setDisable(!running || busy);
        btnDetailsCopy_.setDisable(context_.currentSlaveInfo() == null);
    }

    void inspectSlaveInfoAsync(boolean includeSdo) {
        Soem soem = context_.currentSoem();
        if ((soem == null) || !soem.isRunning()) {
            return;
        }
        context_.runAsync(false, () -> soem.slaveinfo(includeSdo, true), json -> {
            SoemMonitorFormatter.SlaveInfoSummary summary = SoemMonitorFormatter.parseSlaveInfo(json);
            if (summary != null) {
                context_.onSlaveInfoUpdated(json, summary);
                setDetailsStatus("soem.monitor.diag.slaveInfo.status",
                        summary.slaveCount(), summary.expectedWkc());
            } else {
                setDetailsStatus("soem.monitor.diag.noOutput");
            }
            context_.updateControlButtons();
        });
    }

    void rebuildTreeFromSummary() {
        if (context_.currentSlaveInfo() == null) {
            treeSlaveInfo_.setRoot(null);
            return;
        }
        SoemMonitorFormatter.DetailNode displayRoot = SoemMonitorFormatter.filterDetailTree(
                context_.currentSlaveInfo().root(), txtDetailsFilter_.getText());
        TreeItem<SoemMonitorModels.DetailRow> rootItem = buildTreeItem(displayRoot);
        rootItem.setExpanded(true);
        treeSlaveInfo_.setRoot(rootItem);
    }

    void resetSessionState() {
        treeSlaveInfo_.setRoot(null);
        setDetailsStatus(null);
    }

    private void openDetailNodeInSdo(TreeItem<SoemMonitorModels.DetailRow> selected) {
        if ((selected == null) || (selected.getValue() == null)) {
            return;
        }
        Matcher m = SoemMonitorModels.COE_OBJ_PATTERN.matcher(selected.getValue().item());
        if (!m.find()) {
            return;
        }
        String indexHex = "0x" + m.group(1).toUpperCase(Locale.ROOT);
        String subHex = (m.group(2) != null) ? String.valueOf(Integer.parseInt(m.group(2), 16)) : "0";

        int slaveIdx = 1;
        TreeItem<SoemMonitorModels.DetailRow> cur = selected;
        while (cur != null) {
            SoemMonitorModels.DetailRow dr = cur.getValue();
            if (dr != null) {
                Matcher sm = SoemMonitorModels.SLAVE_HEADER_PATTERN.matcher(dr.item());
                if (sm.find() && cur.getParent() == treeSlaveInfo_.getRoot()) {
                    slaveIdx = Integer.parseInt(sm.group(1));
                    break;
                }
            }
            cur = cur.getParent();
        }
        SoemMonitorFormatter.SdoDataType inferred = inferTypeFromText(selected.getValue().value());
        context_.jumpToSdoTab(slaveIdx, indexHex, subHex, inferred,
                (inferred != null) ? inferred.defaultByteSize() : null);
    }

    private static SoemMonitorFormatter.SdoDataType inferTypeFromText(String valText) {
        if ((valText == null) || valText.isBlank()) {
            return null;
        }
        String upper = valText.toUpperCase(Locale.ROOT);
        if (upper.contains("UNSIGNED8") || upper.contains("BOOLEAN") || upper.contains("BIT")) {
            return SoemMonitorFormatter.SdoDataType.UINT8;
        }
        if (upper.contains("INTEGER8")) {
            return SoemMonitorFormatter.SdoDataType.INT8;
        }
        if (upper.contains("UNSIGNED16")) {
            return SoemMonitorFormatter.SdoDataType.UINT16;
        }
        if (upper.contains("INTEGER16")) {
            return SoemMonitorFormatter.SdoDataType.INT16;
        }
        if (upper.contains("UNSIGNED32")) {
            return SoemMonitorFormatter.SdoDataType.UINT32;
        }
        if (upper.contains("INTEGER32")) {
            return SoemMonitorFormatter.SdoDataType.INT32;
        }
        if (upper.contains("UNSIGNED64") || upper.contains("INTEGER64")) {
            return SoemMonitorFormatter.SdoDataType.UINT64;
        }
        if (upper.contains("REAL32")) {
            return SoemMonitorFormatter.SdoDataType.FLOAT32;
        }
        if (upper.contains("VISIBLE_STR")) {
            return SoemMonitorFormatter.SdoDataType.STRING;
        }
        return null;
    }

    private static TreeItem<SoemMonitorModels.DetailRow> buildTreeItem(SoemMonitorFormatter.DetailNode node) {
        TreeItem<SoemMonitorModels.DetailRow> item = new TreeItem<>(new SoemMonitorModels.DetailRow(node));
        item.setExpanded(node.expanded());
        for (SoemMonitorFormatter.DetailNode child : node.children()) {
            item.getChildren().add(buildTreeItem(child));
        }
        return item;
    }

    private static void setTreeExpanded(TreeItem<SoemMonitorModels.DetailRow> root, boolean expanded,
            boolean isRoot) {
        if (root == null) {
            return;
        }
        if (!isRoot) {
            root.setExpanded(expanded);
        }
        for (TreeItem<SoemMonitorModels.DetailRow> child : root.getChildren()) {
            setTreeExpanded(child, expanded, false);
        }
    }

    private void setDetailsStatus(String key, Object... args) {
        detailsStatusKey_ = key;
        detailsStatusArgs_ = args;
        if ((key == null) || key.isBlank()) {
            lblDetailsStatus_.setText("");
            lblDetailsStatus_.setVisible(false);
            lblDetailsStatus_.setManaged(false);
            return;
        }
        lblDetailsStatus_.setText(I18n.get(key, args));
        lblDetailsStatus_.setVisible(true);
        lblDetailsStatus_.setManaged(true);
    }
}
