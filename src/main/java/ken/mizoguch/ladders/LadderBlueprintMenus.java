package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import ken.mizoguch.decotofu.I18n;

/**
 * Node creation palette popup and context menus (node, wire, and canvas background)
 * for {@link LadderBlueprintPane}.
 */
final class LadderBlueprintMenus {

    enum PaletteAction {
        ADD_NEW_RUNG,
        INSERT_SERIES_CONTACT,
        ADD_PARALLEL_BRANCH,
        ADD_CONNECTED_OUTPUT,
        CONNECT_FROM_CONTACT_AUTO
    }

    interface MenuHost {
        boolean isCycling();

        void showToast(String message, boolean error);

        void onPaletteChoice(PaletteAction action, LadderBlueprintModel.BlueprintNode sourceNode, LadderBlock block);

        void onEditNode(LadderBlueprintModel.BlueprintNode node, LadderBlueprintNodeCard card);

        void onInvertNode(LadderBlueprintModel.BlueprintNode node);

        void onCycleEdgeNode(LadderBlueprintModel.BlueprintNode node);

        void onToggleNodeValue(LadderBlueprintModel.BlueprintNode node);

        void onFindNodeUsages(LadderBlueprintModel.BlueprintNode node);

        void onJumpToLadderView(LadderBlueprintModel.BlueprintNode node);

        void onDeleteNode(LadderBlueprintModel.BlueprintNode node, boolean preserveWire);

        void onDisconnectEdge(LadderBlueprintModel.BlueprintEdge edge);

        void onAutoLayout();

        void onFitView();
    }

    private final MenuHost host_;
    private ContextMenu activeContextMenu_;
    private Popup palettePopup_;

    LadderBlueprintMenus(MenuHost host) {
        host_ = host;
    }

    void showAddNodePalette(
            Node ownerNode,
            PaletteAction action,
            LadderBlueprintModel.BlueprintNode sourceNode,
            Point2D screenPos) {
        if (host_.isCycling()) {
            host_.showToast(I18n.get("blueprint.error.cyclingReadOnly"), true);
            return;
        }
        if (palettePopup_ != null) {
            palettePopup_.hide();
        }
        Popup popup = new Popup();
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);

        boolean contactsOnly = (action == PaletteAction.INSERT_SERIES_CONTACT)
                || (action == PaletteAction.ADD_PARALLEL_BRANCH);
        boolean outputsOnly = (action == PaletteAction.ADD_CONNECTED_OUTPUT);
        boolean fromContact = (action == PaletteAction.CONNECT_FROM_CONTACT_AUTO);

        List<LadderCommandCatalog.CommandSpec> available = new ArrayList<>();
        for (LadderCommandCatalog.CommandSpec spec : LadderCommandCatalog.entries()) {
            if (contactsOnly && !spec.block().isContact()) {
                continue;
            }
            if (outputsOnly && (spec.block().isContact() || (spec.block() == LadderBlock.BLOCK_COMMENT))) {
                continue;
            }
            if (fromContact && (spec.block() == LadderBlock.BLOCK_COMMENT)) {
                continue;
            }
            available.add(spec);
        }

        VBox box = new VBox(6.0);
        box.setPadding(new Insets(8.0));
        box.setPrefWidth(290.0);
        box.getStyleClass().add("blueprint-palette");

        Label title = new Label(I18n.get("blueprint.palette.title"));
        title.getStyleClass().add("blueprint-palette-title");

        TextField filterField = new TextField();
        filterField.setPromptText(I18n.get("blueprint.palette.prompt"));
        filterField.getStyleClass().add("blueprint-search-field");

        ListView<LadderCommandCatalog.CommandSpec> listView = new ListView<>();
        listView.setPrefHeight(250.0);
        listView.setItems(FXCollections.observableArrayList(available));
        if (!available.isEmpty()) {
            listView.getSelectionModel().selectFirst();
        }
        listView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(LadderCommandCatalog.CommandSpec item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || (item == null)) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label badge = new Label(item.mnemonic());
                    badge.getStyleClass().addAll(
                            "blueprint-palette-mnemonic",
                            LadderBlueprintCanvasRenderer.headerKindClass(
                                    LadderBlueprintModel.classifyBlock(item.block())));
                    badge.setMinWidth(46.0);
                    badge.setAlignment(Pos.CENTER);
                    Label desc = new Label(item.menuLabel());
                    desc.getStyleClass().add("blueprint-palette-item-text");
                    HBox row = new HBox(8.0, badge, desc);
                    row.setAlignment(Pos.CENTER_LEFT);
                    setText(null);
                    setGraphic(row);
                }
            }
        });

        Runnable commitSpec = () -> {
            LadderCommandCatalog.CommandSpec chosen = listView.getSelectionModel().getSelectedItem();
            if ((chosen == null) && !listView.getItems().isEmpty()) {
                chosen = listView.getItems().get(0);
            }
            popup.hide();
            if (chosen != null) {
                host_.onPaletteChoice(action, sourceNode, chosen.block());
            }
        };

        filterField.textProperty().addListener((obs, o, n) -> {
            String q = (n == null) ? "" : n.trim().toLowerCase(Locale.ROOT);
            List<LadderCommandCatalog.CommandSpec> filtered = new ArrayList<>();
            for (LadderCommandCatalog.CommandSpec spec : available) {
                if (q.isEmpty()
                        || spec.mnemonic().toLowerCase(Locale.ROOT).contains(q)
                        || spec.menuLabel().toLowerCase(Locale.ROOT).contains(q)
                        || spec.category().title().toLowerCase(Locale.ROOT).contains(q)) {
                    filtered.add(spec);
                }
            }
            listView.setItems(FXCollections.observableArrayList(filtered));
            if (!filtered.isEmpty()) {
                listView.getSelectionModel().selectFirst();
            }
        });

        filterField.setOnAction(e -> commitSpec.run());
        filterField.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() == KeyCode.DOWN) {
                int idx = Math.min(listView.getItems().size() - 1,
                        Math.max(0, listView.getSelectionModel().getSelectedIndex() + 1));
                listView.getSelectionModel().select(idx);
                listView.scrollTo(idx);
                ev.consume();
            } else if (ev.getCode() == KeyCode.UP) {
                int idx = Math.max(0, listView.getSelectionModel().getSelectedIndex() - 1);
                listView.getSelectionModel().select(idx);
                listView.scrollTo(idx);
                ev.consume();
            }
        });
        listView.setOnMouseClicked(ev -> {
            if ((ev.getButton() == MouseButton.PRIMARY) && (ev.getClickCount() >= 1)
                    && (listView.getSelectionModel().getSelectedItem() != null)) {
                commitSpec.run();
            }
        });
        listView.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ENTER) {
                commitSpec.run();
                ev.consume();
            }
        });

        box.getChildren().addAll(title, filterField, listView);
        popup.getContent().add(box);
        palettePopup_ = popup;
        popup.show(ownerNode, screenPos.getX(), screenPos.getY());
        filterField.requestFocus();
    }

    void showNodeContextMenu(
            LadderBlueprintModel.BlueprintNode node,
            LadderBlueprintNodeCard card,
            double screenX,
            double screenY) {
        hideActiveContextMenu();
        ContextMenu menu = new ContextMenu();
        boolean cycling = host_.isCycling();

        MenuItem miEdit = new MenuItem(I18n.get("blueprint.ctx.edit"));
        miEdit.setDisable(cycling);
        miEdit.setOnAction(e -> host_.onEditNode(node, card));
        menu.getItems().add(miEdit);

        if ((node.block() != null) && node.block().isContact()) {
            MenuItem miSeries = new MenuItem(I18n.get("blueprint.ctx.insertAfter"));
            miSeries.setDisable(cycling);
            miSeries.setOnAction(e -> showAddNodePalette(
                    card, PaletteAction.INSERT_SERIES_CONTACT, node, new Point2D(screenX, screenY)));

            MenuItem miBranch = new MenuItem(I18n.get("blueprint.ctx.addParallel"));
            miBranch.setDisable(cycling);
            miBranch.setOnAction(e -> showAddNodePalette(
                    card, PaletteAction.ADD_PARALLEL_BRANCH, node, new Point2D(screenX, screenY)));

            MenuItem miOut = new MenuItem(I18n.get("blueprint.ctx.addOutput"));
            miOut.setDisable(cycling);
            miOut.setOnAction(e -> showAddNodePalette(
                    card, PaletteAction.ADD_CONNECTED_OUTPUT, node, new Point2D(screenX, screenY)));

            menu.getItems().addAll(new SeparatorMenuItem(), miSeries, miBranch, miOut);
        }

        MenuItem miInvert = new MenuItem(I18n.get("blueprint.ctx.invert"));
        miInvert.setDisable(cycling || !DesignLaddersController.isInvertibleBlock(node.block()));
        miInvert.setOnAction(e -> host_.onInvertNode(node));

        MenuItem miEdge = new MenuItem(I18n.get("blueprint.ctx.cycleEdge"));
        miEdge.setDisable(cycling || !DesignLaddersController.isEdgeCyclableBlock(node.block()));
        miEdge.setOnAction(e -> host_.onCycleEdgeNode(node));

        MenuItem miToggle = new MenuItem(I18n.get("blueprint.ctx.toggleValue"));
        miToggle.setDisable(node.address().isEmpty() || LadderNumber.isNumber(node.address()));
        miToggle.setOnAction(e -> host_.onToggleNodeValue(node));

        MenuItem miFind = new MenuItem(I18n.get("blueprint.ctx.findUsages"));
        miFind.setDisable(node.address().isEmpty());
        miFind.setOnAction(e -> host_.onFindNodeUsages(node));

        MenuItem miJump = new MenuItem(I18n.get("blueprint.ctx.showInLadder"));
        miJump.setOnAction(e -> host_.onJumpToLadderView(node));

        menu.getItems().addAll(new SeparatorMenuItem(), miInvert, miEdge, miToggle, miFind, miJump);

        MenuItem miDelete = new MenuItem(I18n.get("blueprint.ctx.delete"));
        miDelete.setDisable(cycling);
        miDelete.setOnAction(e -> host_.onDeleteNode(node, false));
        menu.getItems().addAll(new SeparatorMenuItem(), miDelete);

        if ((node.block() != null) && node.block().isContact()) {
            MenuItem miDelKeep = new MenuItem(I18n.get("blueprint.ctx.deleteKeepWire"));
            miDelKeep.setDisable(cycling);
            miDelKeep.setOnAction(e -> host_.onDeleteNode(node, true));
            menu.getItems().add(miDelKeep);
        }

        activeContextMenu_ = menu;
        menu.show(card, screenX, screenY);
    }

    void showWireContextMenu(
            LadderBlueprintModel.BlueprintEdge edge,
            Node anchor,
            double screenX,
            double screenY) {
        hideActiveContextMenu();
        ContextMenu menu = new ContextMenu();
        MenuItem miDisc = new MenuItem(I18n.get("blueprint.ctx.disconnect"));
        miDisc.setDisable(host_.isCycling());
        miDisc.setOnAction(e -> host_.onDisconnectEdge(edge));
        menu.getItems().add(miDisc);
        activeContextMenu_ = menu;
        menu.show(anchor, screenX, screenY);
    }

    void showCanvasContextMenu(Node viewportOwner, double screenX, double screenY) {
        hideActiveContextMenu();
        ContextMenu menu = new ContextMenu();
        MenuItem miAdd = new MenuItem(I18n.get("blueprint.action.addNode"));
        miAdd.setDisable(host_.isCycling());
        miAdd.setOnAction(e -> showAddNodePalette(
                viewportOwner, PaletteAction.ADD_NEW_RUNG, null, new Point2D(screenX, screenY)));
        MenuItem miAuto = new MenuItem(I18n.get("blueprint.action.autoLayout"));
        miAuto.setOnAction(e -> host_.onAutoLayout());
        MenuItem miFit = new MenuItem(I18n.get("blueprint.action.fitView"));
        miFit.setOnAction(e -> host_.onFitView());
        menu.getItems().addAll(miAdd, new SeparatorMenuItem(), miAuto, miFit);
        activeContextMenu_ = menu;
        menu.show(viewportOwner, screenX, screenY);
    }

    private void hideActiveContextMenu() {
        if (activeContextMenu_ != null) {
            activeContextMenu_.hide();
        }
    }
}
