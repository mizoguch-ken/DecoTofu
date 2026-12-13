package ken.mizoguch.ladders;

import java.util.Locale;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import ken.mizoguch.console.ConsoleViewerWindow;
import ken.mizoguch.decotofu.I18n;

/**
 * Binds runtime language switching menu actions and refreshes all localized strings across
 * {@link DesignLaddersController} and its auxiliary windows.
 */
final class LadderLocalizationBinder {

    private final DesignLaddersController c_;
    private ToggleGroup languageToggleGroup_;
    private Consumer<Locale> languageListener_;

    LadderLocalizationBinder(DesignLaddersController controller) {
        c_ = controller;
    }

    void reset() {
        languageToggleGroup_ = null;
        languageListener_ = null;
    }

    void setupLanguageMenu() {
        languageToggleGroup_ = new ToggleGroup();
        c_.menuViewLanguageAuto.setToggleGroup(languageToggleGroup_);
        c_.menuViewLanguageEnglish.setToggleGroup(languageToggleGroup_);
        c_.menuViewLanguageJapanese.setToggleGroup(languageToggleGroup_);
        c_.menuViewLanguageAuto.setOnAction((ActionEvent event) -> I18n.setLanguage(I18n.LANG_AUTO));
        c_.menuViewLanguageEnglish.setOnAction((ActionEvent event) -> I18n.setLanguage(I18n.LANG_EN));
        c_.menuViewLanguageJapanese.setOnAction((ActionEvent event) -> I18n.setLanguage(I18n.LANG_JA));
        updateLanguageMenuSelection();
        if (languageListener_ == null) {
            languageListener_ = locale -> runRefreshLocalizedUi();
            I18n.addListener(languageListener_);
        }
    }

    void cleanup() {
        if (languageListener_ != null) {
            I18n.removeListener(languageListener_);
            languageListener_ = null;
        }
    }

    void runRefreshLocalizedUi() {
        if (Platform.isFxApplicationThread()) {
            refreshLocalizedUi();
        } else {
            Platform.runLater(this::refreshLocalizedUi);
        }
    }

    void updateLanguageMenuSelection() {
        if ((c_.menuViewLanguageAuto == null) || (c_.menuViewLanguageEnglish == null)
                || (c_.menuViewLanguageJapanese == null)) {
            return;
        }
        String setting = I18n.getLanguageSetting();
        if (I18n.LANG_EN.equals(setting)) {
            c_.menuViewLanguageEnglish.setSelected(true);
        } else if (I18n.LANG_JA.equals(setting)) {
            c_.menuViewLanguageJapanese.setSelected(true);
        } else {
            c_.menuViewLanguageAuto.setSelected(true);
        }
    }

    void refreshLocalizedUi() {
        // menu file
        c_.menuFile.setText(I18n.get("menu.file"));
        c_.menuFileNew.setText(I18n.get("menu.file.new"));
        c_.menuFileOpen.setText(I18n.get("menu.file.open"));
        c_.menuFileOpenRecent.setText(I18n.get("menu.file.openRecent"));
        c_.menuFileRecentClear.setText(I18n.get("menu.file.recentClear"));
        c_.menuFileSave.setText(I18n.get("menu.file.save"));
        c_.menuFileSaveAs.setText(I18n.get("menu.file.saveAs"));
        c_.menuFileExportPdf.setText(I18n.get("menu.file.exportPdf"));
        c_.menuFileDifference.setText(I18n.get("menu.file.difference"));
        c_.menuFileClose.setText(I18n.get("menu.file.close"));

        // menu edit
        c_.menuEdit.setText(I18n.get("menu.edit"));
        c_.menuEditUndo.setText(I18n.get("menu.edit.undo"));
        c_.menuEditRedo.setText(I18n.get("menu.edit.redo"));
        c_.menuEditCut.setText(I18n.get("menu.edit.cut"));
        c_.menuEditCopy.setText(I18n.get("menu.edit.copy"));
        c_.menuEditPaste.setText(I18n.get("menu.edit.paste"));
        c_.menuEditDelete.setText(I18n.get("menu.edit.delete"));
        c_.menuEditBlock.setText(I18n.get("menu.edit.block"));
        c_.menuEditInvertBlock.setText(I18n.get("menu.edit.invertBlock"));
        c_.menuEditCycleEdge.setText(I18n.get("menu.edit.cycleEdge"));
        c_.menuEditWire.setText(I18n.get("menu.edit.wire"));
        c_.menuEditWireLeft.setText(I18n.get("menu.edit.wireLeft"));
        c_.menuEditWireRight.setText(I18n.get("menu.edit.wireRight"));
        c_.menuEditWireUp.setText(I18n.get("menu.edit.wireUp"));
        c_.menuEditWireDown.setText(I18n.get("menu.edit.wireDown"));
        c_.menuEditInsertRow.setText(I18n.get("menu.edit.insertRow"));
        c_.menuEditDeleteRow.setText(I18n.get("menu.edit.deleteRow"));
        c_.menuEditInsertColumn.setText(I18n.get("menu.edit.insertColumn"));
        c_.menuEditDeleteColumn.setText(I18n.get("menu.edit.deleteColumn"));
        c_.menuEditFindUsages.setText(I18n.get("menu.edit.findUsages"));
        c_.menuEditFindAddress.setText(I18n.get("menu.edit.findAddress"));
        c_.menuEditReplaceAddress.setText(I18n.get("menu.edit.replaceAddress"));

        // menu command
        c_.menuCommand.setText(I18n.get("menu.command"));
        c_.commandInput_.populateCommandMenu();

        // menu tab
        c_.menuTab.setText(I18n.get("menu.tab"));
        c_.menuTabNew.setText(I18n.get("menu.tab.new"));
        c_.menuTabDuplicate.setText(I18n.get("menu.tab.duplicate"));
        c_.menuTabClose.setText(I18n.get("menu.tab.close"));
        c_.menuTabRename.setText(I18n.get("menu.tab.rename"));
        c_.menuTabGridSize.setText(I18n.get("menu.tab.gridSize"));
        c_.menuTabMoveLeft.setText(I18n.get("menu.tab.moveLeft"));
        c_.menuTabMoveRight.setText(I18n.get("menu.tab.moveRight"));
        c_.menuTabPrevious.setText(I18n.get("menu.tab.previous"));
        c_.menuTabNext.setText(I18n.get("menu.tab.next"));

        // menu view
        c_.menuView.setText(I18n.get("menu.view"));
        c_.menuViewToolbar.setText(I18n.get("menu.view.toolbar"));
        c_.menuViewIoPanel.setText(I18n.get("menu.view.ioPanel"));
        c_.menuViewStatusBar.setText(I18n.get("menu.view.statusBar"));
        if (c_.menuViewBlueprint != null) {
            c_.menuViewBlueprint.setText(I18n.get("menu.view.blueprint"));
        }
        c_.menuViewZoomIn.setText(I18n.get("menu.view.zoomIn"));
        c_.menuViewZoomOut.setText(I18n.get("menu.view.zoomOut"));
        c_.menuViewZoomReset.setText(I18n.get("menu.view.zoomReset"));
        c_.menuViewExpandAllIo.setText(I18n.get("menu.view.expandAllIo"));
        c_.menuViewCollapseAllIo.setText(I18n.get("menu.view.collapseAllIo"));
        c_.menuViewClearFindResults.setText(I18n.get("menu.view.clearFindResults"));
        c_.menuViewTheme.setText(I18n.get("menu.view.theme"));
        c_.menuViewThemeLight.setText(I18n.get("menu.view.theme.light"));
        c_.menuViewThemeDark.setText(I18n.get("menu.view.theme.dark"));
        c_.menuViewLanguage.setText(I18n.get("menu.view.language"));
        c_.menuViewLanguageAuto.setText(I18n.get("menu.view.language.auto"));
        c_.menuViewLanguageEnglish.setText(I18n.get("menu.view.language.en"));
        c_.menuViewLanguageJapanese.setText(I18n.get("menu.view.language.ja"));
        c_.menuViewConsole.setText(I18n.get("menu.view.console"));
        updateLanguageMenuSelection();

        // menu tools
        c_.menuTools.setText(I18n.get("menu.tools"));
        c_.menuToolsConnect.setText(I18n.get("menu.tools.connect"));
        c_.menuToolsRun.setText(I18n.get("menu.tools.run"));
        c_.menuToolsStop.setText(I18n.get("menu.tools.stop"));
        c_.menuToolsStep.setText(I18n.get("menu.tools.step"));
        c_.menuToolsToggleValue.setText(I18n.get("menu.tools.toggleValue"));
        c_.menuToolsResetAllIo.setText(I18n.get("menu.tools.resetAllIo"));
        c_.menuToolsResetCycleStats.setText(I18n.get("menu.tools.resetCycleStats"));
        c_.menuToolsDiagnostics.setText(I18n.get("menu.tools.diagnostics"));
        c_.menuToolsUnusedIo.setText(I18n.get("menu.tools.unusedIo"));
        c_.menuToolsSoemMonitor.setText(I18n.get("menu.tools.soemMonitor"));
        c_.menuToolsIdealCycleTime.setText(I18n.get("menu.tools.idealCycleTime"));
        c_.menuToolsHistoryLimit.setText(I18n.get("menu.tools.historyLimit"));
        c_.menuToolsScriptEnable.setText(I18n.get("menu.tools.scriptEnable"));

        // menu help
        c_.menuHelp.setText(I18n.get("menu.help"));
        c_.menuHelpShortcuts.setText(I18n.get("menu.help.shortcuts"));
        c_.menuHelpCommands.setText(I18n.get("menu.help.commands"));
        c_.menuHelpLicenses.setText(I18n.get("menu.help.licenses"));
        c_.menuHelpAbout.setText(I18n.get("menu.help.about"));

        // toolbar
        c_.btnToolNew.setText(I18n.get("ladder.toolbar.new"));
        c_.btnToolNew.setTooltip(new Tooltip(I18n.get("menu.file.new") + " (Ctrl+N)"));
        c_.btnToolOpen.setText(I18n.get("ladder.toolbar.open"));
        c_.btnToolOpen.setTooltip(new Tooltip(I18n.get("menu.file.open") + " (Ctrl+O)"));
        c_.btnToolSave.setText(I18n.get("ladder.toolbar.save"));
        c_.btnToolSave.setTooltip(new Tooltip(I18n.get("menu.file.save") + " (Ctrl+S)"));
        c_.btnToolUndo.setText(I18n.get("ladder.toolbar.undo"));
        c_.btnToolUndo.setTooltip(new Tooltip(I18n.get("menu.edit.undo") + " (Ctrl+Z)"));
        c_.btnToolRedo.setText(I18n.get("ladder.toolbar.redo"));
        c_.btnToolRedo.setTooltip(new Tooltip(I18n.get("menu.edit.redo") + " (Ctrl+Y)"));
        c_.btnToolConnect.setText(I18n.get("ladder.toolbar.connect"));
        c_.btnToolConnect.setTooltip(new Tooltip(I18n.get("menu.tools.connect") + " (F7)"));
        c_.btnToolRun.setText(I18n.get("ladder.toolbar.run"));
        c_.btnToolRun.setTooltip(new Tooltip(I18n.get("menu.tools.run") + " (F5)"));
        c_.btnToolStop.setText(I18n.get("ladder.toolbar.stop"));
        c_.btnToolStop.setTooltip(new Tooltip(I18n.get("menu.tools.stop") + " (Shift+F5)"));
        if (c_.btnToolStep != null) {
            c_.btnToolStep.setText(I18n.get("ladder.toolbar.step"));
            c_.btnToolStep.setTooltip(new Tooltip(I18n.get("menu.tools.step") + " (F10)"));
        }
        if (c_.btnToolResetIo != null) {
            c_.btnToolResetIo.setText(I18n.get("ladder.toolbar.resetIo"));
            c_.btnToolResetIo.setTooltip(new Tooltip(I18n.get("menu.tools.resetAllIo") + " (Ctrl+Shift+R)"));
        }
        if (c_.btnToolBlueprint != null) {
            c_.btnToolBlueprint.setText(I18n.get("ladder.toolbar.blueprint"));
            c_.btnToolBlueprint.setTooltip(new Tooltip(I18n.get("ladder.toolbar.blueprintTooltip")));
        }
        c_.btnToolZoomOut.setTooltip(new Tooltip(I18n.get("menu.view.zoomOut") + " (Ctrl+-)"));
        c_.btnToolZoomIn.setTooltip(new Tooltip(I18n.get("menu.view.zoomIn") + " (Ctrl+=)"));
        c_.btnToolZoomReset.setTooltip(new Tooltip(I18n.get("menu.view.zoomReset") + " (Ctrl+0)"));
        c_.btnToolTheme.setText(I18n.get((c_.getCurrentTheme() == LadderTheme.DARK)
                ? "ladder.toolbar.themeLight"
                : "ladder.toolbar.themeDark"));
        c_.btnToolTheme.setTooltip(new Tooltip(I18n.get("menu.view.theme")));
        c_.btnToolConsole.setText(I18n.get("ladder.toolbar.console"));
        c_.btnToolConsole.setTooltip(new Tooltip(I18n.get("menu.view.console") + " (Ctrl+Shift+C)"));

        // inline command input
        c_.commandInput_.refreshLocalizedCommandInput();

        // io headers & global root label
        c_.lblIoPanelHeader.setText(I18n.get("ladder.panel.io"));
        c_.txtIoFilter.setPromptText(I18n.get("ladder.panel.ioFilterPrompt"));
        c_.lblFindResultsHeader.setText(I18n.get("ladder.panel.findResults"));
        c_.btnClearFindResults.setText(I18n.get("ladder.panel.clear"));
        c_.treeTableIoAddress.setText(I18n.get("ladder.col.address"));
        c_.treeTableIoComment.setText(I18n.get("ladder.col.comment"));
        c_.treeTableIoValue.setText(I18n.get("ladder.col.value"));
        c_.tableIoFilteredScope.setText(I18n.get("ladder.col.name"));
        c_.tableIoFilteredAddress.setText(I18n.get("ladder.col.address"));
        c_.tableIoFilteredComment.setText(I18n.get("ladder.col.comment"));
        c_.tableIoFilteredValue.setText(I18n.get("ladder.col.value"));
        c_.tableIoName.setText(I18n.get("ladder.col.name"));
        c_.tableIoAddress.setText(I18n.get("ladder.col.address"));
        c_.tableIoBlock.setText(I18n.get("ladder.col.block"));
        c_.tableIoPosition.setText(I18n.get("ladder.col.position"));
        if (c_.treeTableIo.getRoot() != null) {
            ObservableList<TreeItem<LadderTreeTableIo>> roots = c_.treeTableIo.getRoot().getChildren();
            if ((roots != null) && (roots.size() > LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX)) {
                LadderTreeTableIo globalIo = roots.get(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX).getValue();
                if (globalIo != null) {
                    globalIo.setAddress(I18n.get("ladder.io.global").replace(" ", "_"));
                    c_.treeTableIo.refresh();
                }
            }
        }
        c_.ioPanel_.refreshIoFilter();

        // status bar
        c_.statusBar_.refreshLocalizedStatus();

        ConsoleViewerWindow.refreshLocalizedUi();
        SoemMonitorDialog.refreshLocalizedUi();
        c_.blueprint_.refreshLocalizedUi();
    }
}
