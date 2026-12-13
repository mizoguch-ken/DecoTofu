package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import ken.mizoguch.decotofu.I18n;

/**
 * Manages the Command menu catalog, contextual enablement, and floating inline command
 * input box with syntax hints and address autocompletion.
 */
final class LadderCommandInputController {

    private final DesignLaddersController controller_;
    private final Menu menuCommand_;
    private final StackPane paneLadderContainer_;
    private final TabPane tabLadder_;
    private final TreeTableView<LadderTreeTableIo> treeTableIo_;
    private final VBox boxCommandInput_;
    private final Label lblCommandInputHint_;
    private final TextField txtCommandInput_;
    private final Button btnCommandInputScript_;
    private final Button btnCommandInputOk_;
    private final Button btnCommandInputCancel_;

    private final List<MenuItem> contactCommandItems_ = new ArrayList<>();
    private final List<MenuItem> outputCommandItems_ = new ArrayList<>();
    private final Map<LadderCommandCatalog.Category, Menu> commandCategoryMenus_ = new EnumMap<>(
            LadderCommandCatalog.Category.class);

    private Tab commandInputTab_;
    private LadderPane commandInputPane_;
    private ScrollPane commandInputScrollPane_;
    private LadderGrid commandInputGrid_;
    private LadderGridPane commandInputGridPane_;
    private Node commandInputAnchorNode_;

    LadderCommandInputController(DesignLaddersController controller, Menu menuCommand,
            StackPane paneLadderContainer, TabPane tabLadder, TreeTableView<LadderTreeTableIo> treeTableIo,
            VBox boxCommandInput, Label lblCommandInputHint, TextField txtCommandInput,
            Button btnCommandInputScript, Button btnCommandInputOk, Button btnCommandInputCancel) {
        controller_ = controller;
        menuCommand_ = menuCommand;
        paneLadderContainer_ = paneLadderContainer;
        tabLadder_ = tabLadder;
        treeTableIo_ = treeTableIo;
        boxCommandInput_ = boxCommandInput;
        lblCommandInputHint_ = lblCommandInputHint;
        txtCommandInput_ = txtCommandInput;
        btnCommandInputScript_ = btnCommandInputScript;
        btnCommandInputOk_ = btnCommandInputOk;
        btnCommandInputCancel_ = btnCommandInputCancel;
    }

    void bindEvents() {
        txtCommandInput_.setOnAction((ActionEvent event) -> commitCommandInput());
        btnCommandInputOk_.setOnAction((ActionEvent event) -> commitCommandInput());
        btnCommandInputCancel_.setOnAction((ActionEvent event) -> closeCommandInput(true));
        if (btnCommandInputScript_ != null) {
            btnCommandInputScript_.setOnAction((ActionEvent event) -> {
                LadderPane pane = commandInputPane_;
                ScrollPane sp = commandInputScrollPane_;
                LadderGrid grid = commandInputGrid_;
                if ((pane != null) && (grid != null)) {
                    String typed = txtCommandInput_.getText();
                    if ((grid.getBlock() != LadderBlock.SCRIPT) && (typed != null) && !typed.trim().isEmpty()) {
                        String[] tokens = typed.trim().split("\\s+", 3);
                        if ((tokens.length >= 2) && tokens[0].equalsIgnoreCase("SCR")
                                && ((grid.getAddress() == null) || grid.getAddress().isEmpty())) {
                            grid.setAddress(tokens[1]);
                        }
                    }
                    controller_.openScriptEditorDialog(pane, sp, grid);
                }
            });
        }
        LadderAddressCompleter.attach(txtCommandInput_, this::collectAddressSuggestions, this::isCommandInputActive);
        txtCommandInput_.textProperty().addListener((obs, oldVal, newVal) -> {
            if (isCommandInputActive()) {
                lblCommandInputHint_.setText(LadderCommandCatalog.hintForInput(newVal));
                lblCommandInputHint_.getStyleClass().remove("command-input-error");
                updateCommandScriptButton(newVal);
            }
        });
        txtCommandInput_.addEventFilter(KeyEvent.KEY_PRESSED, (KeyEvent event) -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                event.consume();
                closeCommandInput(true);
            }
        });
        boxCommandInput_.addEventHandler(KeyEvent.KEY_PRESSED, (KeyEvent event) -> {
            if (boxCommandInput_.isVisible() && (event.isShortcutDown() || event.isAltDown()
                    || (event.getCode() == KeyCode.DELETE) || (event.getCode() == KeyCode.INSERT)
                    || event.getCode().isFunctionKey())) {
                event.consume();
            }
        });
    }

    void populateCommandMenu() {
        if (menuCommand_ == null) {
            return;
        }
        menuCommand_.getItems().clear();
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
            menuCommand_.getItems().add(subMenu);
        }
        menuCommand_.getItems().add(new SeparatorMenuItem());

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
                menuCommand_.getItems().add(item);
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
        Menu subMenu = commandCategoryMenus_.get(category);
        if (subMenu != null) {
            subMenu.setDisable(disabled);
        }
    }

    void updateCommandMenuEnablement() {
        LadderPane pane = controller_.selectedLadderPane();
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
        for (MenuItem item : contactCommandItems_) {
            item.setDisable(!allowContact);
        }
        for (MenuItem item : outputCommandItems_) {
            item.setDisable(!allowOutput);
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
            txtCommandInput_.setText(spec.inputPrefix());
            lblCommandInputHint_.setText(spec.syntaxHint());
            lblCommandInputHint_.getStyleClass().remove("command-input-error");
            updateCommandScriptButton(spec.inputPrefix());
            txtCommandInput_.requestFocus();
            txtCommandInput_.deselect();
            txtCommandInput_.positionCaret(txtCommandInput_.getText().length());
            return;
        }
        Tab tab = controller_.selectedTab();
        ScrollPane scrollPane = ((tab != null) && (tab.getContent() instanceof ScrollPane sp)) ? sp : null;
        LadderPane pane = controller_.selectedLadderPane();
        showCommandInput(pane, scrollPane, spec.inputPrefix(), false, spec.syntaxHint(), null);
    }

    private void updateCommandScriptButton(String text) {
        if (btnCommandInputScript_ == null) {
            return;
        }
        String trimmed = (text == null) ? "" : text.trim().toUpperCase(Locale.ROOT);
        boolean showScript = trimmed.equals("SCR") || trimmed.startsWith("SCR ")
                || ((commandInputGrid_ != null) && (commandInputGrid_.getBlock() == LadderBlock.SCRIPT)
                        && trimmed.isEmpty());
        btnCommandInputScript_.setVisible(showScript);
        btnCommandInputScript_.setManaged(showScript);
    }

    boolean isCommandInputActive() {
        return (boxCommandInput_ != null) && boxCommandInput_.isVisible() && (commandInputPane_ != null);
    }

    boolean showCommandInput(LadderPane pane, ScrollPane scrollPane, String initialText,
            boolean selectAll, String customHint, Node customAnchorNode) {
        if ((pane == null) || (boxCommandInput_ == null) || (txtCommandInput_ == null)) {
            return false;
        }
        if (pane.getPreviousGrids().isEmpty()
                && (pane.getLadder().getColumn() > 1) && (pane.getLadder().getRow() > 1)) {
            LadderGrid firstEditable = pane.getLadder().findGrid(1, 1);
            if (firstEditable != null) {
                controller_.getLadders().getLadderCommand().blockChangeSelect(scrollPane, pane, firstEditable, false);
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

        commandInputTab_ = controller_.selectedTab();
        commandInputPane_ = pane;
        commandInputScrollPane_ = scrollPane;
        commandInputGrid_ = targetGrid;
        commandInputGridPane_ = targetGridPane;
        commandInputAnchorNode_ = customAnchorNode;
        final Node effectiveAnchor = (customAnchorNode != null) ? customAnchorNode : targetGridPane;

        String text = (initialText != null) ? initialText : "";
        txtCommandInput_.setText(text);
        lblCommandInputHint_.setText((customHint != null) ? customHint : LadderCommandCatalog.hintForInput(text));
        lblCommandInputHint_.getStyleClass().remove("command-input-error");
        updateCommandScriptButton(text);

        boxCommandInput_.setVisible(true);
        boxCommandInput_.toFront();
        positionCommandInput(effectiveAnchor);
        Platform.runLater(() -> {
            Node currentAnchor = (commandInputAnchorNode_ != null) ? commandInputAnchorNode_ : commandInputGridPane_;
            if (isCommandInputActive() && (currentAnchor == effectiveAnchor)) {
                positionCommandInput(effectiveAnchor);
            }
        });

        txtCommandInput_.requestFocus();
        if (selectAll && !text.isEmpty()) {
            txtCommandInput_.selectAll();
        } else {
            txtCommandInput_.deselect();
            txtCommandInput_.positionCaret(text.length());
        }
        return true;
    }

    private void positionCommandInput(Node anchorNode) {
        if ((anchorNode == null) || (paneLadderContainer_ == null) || (boxCommandInput_ == null)) {
            return;
        }
        Bounds gridSceneBounds = anchorNode.localToScene(anchorNode.getBoundsInLocal());
        if (gridSceneBounds == null) {
            return;
        }
        Bounds gridLocal = paneLadderContainer_.sceneToLocal(gridSceneBounds);
        if (gridLocal == null) {
            return;
        }
        double containerWidth = paneLadderContainer_.getWidth();
        double containerHeight = paneLadderContainer_.getHeight();
        if ((containerWidth <= 0.0) || (containerHeight <= 0.0)) {
            return;
        }
        boxCommandInput_.applyCss();
        boxCommandInput_.autosize();
        double boxWidth = boxCommandInput_.getWidth();
        if (boxWidth <= 0.0) {
            boxWidth = boxCommandInput_.prefWidth(-1);
        }
        double boxHeight = boxCommandInput_.getHeight();
        if (boxHeight <= 0.0) {
            boxHeight = boxCommandInput_.prefHeight(-1);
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

        boxCommandInput_.setTranslateX(x);
        boxCommandInput_.setTranslateY(y);
    }

    private void commitCommandInput() {
        if (!isCommandInputActive()) {
            return;
        }
        String text = txtCommandInput_.getText();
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
                controller_.getLadders().setChanged(true);
                if (tab != null) {
                    tab.setText(pane.getLadder().getName() + " *");
                }
                controller_.getLadders().setTitle();
                closeCommandInput(true);
                controller_.scheduleBlueprintRebuild();
                break;
            case NO_CHANGE:
                closeCommandInput(true);
                break;
            case INVALID_SYNTAX:
                lblCommandInputHint_.setText(
                        I18n.get("ladder.input.invalidSyntax", LadderCommandCatalog.hintForInput(text)));
                if (!lblCommandInputHint_.getStyleClass().contains("command-input-error")) {
                    lblCommandInputHint_.getStyleClass().add("command-input-error");
                }
                txtCommandInput_.requestFocus();
                txtCommandInput_.deselect();
                txtCommandInput_.positionCaret(txtCommandInput_.getText().length());
                break;
        }
    }

    void closeCommandInput(boolean restoreFocus) {
        ScrollPane scrollPane = commandInputScrollPane_;
        commandInputTab_ = null;
        commandInputPane_ = null;
        commandInputScrollPane_ = null;
        commandInputGrid_ = null;
        commandInputGridPane_ = null;
        commandInputAnchorNode_ = null;
        if (boxCommandInput_ != null) {
            boxCommandInput_.setVisible(false);
        }
        if (btnCommandInputScript_ != null) {
            btnCommandInputScript_.setVisible(false);
            btnCommandInputScript_.setManaged(false);
        }
        if (txtCommandInput_ != null) {
            txtCommandInput_.clear();
        }
        if (restoreFocus) {
            if (controller_.isBlueprintMode() && (controller_.getBlueprintPane() != null)) {
                controller_.getBlueprintPane().requestFocus();
            } else if (scrollPane != null) {
                scrollPane.requestFocus();
            } else if (tabLadder_ != null) {
                tabLadder_.requestFocus();
            }
        }
    }

    private Collection<LadderAddressCompleter.Suggestion> collectAddressSuggestions() {
        List<LadderAddressCompleter.Suggestion> list = new ArrayList<>();
        if ((treeTableIo_ == null) || (treeTableIo_.getRoot() == null)) {
            return list;
        }
        ObservableList<TreeItem<LadderTreeTableIo>> groups = treeTableIo_.getRoot().getChildren();
        if (!groups.isEmpty()) {
            collectGroupSuggestions(groups.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX), false, list);
        }
        LadderPane active = controller_.selectedLadderPane();
        int activeIdx = (active != null) ? active.getLadder().getIdx() : -1;
        if ((activeIdx > 0) && (activeIdx < groups.size())) {
            collectGroupSuggestions(groups.get(activeIdx), true, list);
        }
        return list;
    }

    private static void collectGroupSuggestions(TreeItem<LadderTreeTableIo> group, boolean local,
            List<LadderAddressCompleter.Suggestion> out) {
        for (TreeItem<LadderTreeTableIo> child : group.getChildren()) {
            LadderTreeTableIo row = child.getValue();
            if ((row != null) && (row.getAddress() != null) && !row.getAddress().isBlank()) {
                out.add(new LadderAddressCompleter.Suggestion(row.getAddress(), row.getComment(), local));
            }
        }
    }

    void refreshLocalizedCommandInput() {
        txtCommandInput_.setPromptText(I18n.get("ladder.input.prompt"));
        btnCommandInputScript_.setText(I18n.get("ladder.input.script"));
        btnCommandInputOk_.setText(I18n.get("ladder.input.ok"));
        btnCommandInputCancel_.setText(I18n.get("ladder.input.cancel"));
        if (isCommandInputActive()) {
            lblCommandInputHint_.setText(LadderCommandCatalog.hintForInput(txtCommandInput_.getText()));
            lblCommandInputHint_.getStyleClass().remove("command-input-error");
        }
    }
}
