package ken.mizoguch.webviewer;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.scene.Scene;
import javafx.scene.control.Dialog;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.web.PopupFeatures;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.WindowEvent;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.ladders.LadderTheme;
import ken.mizoguch.webviewer.dbg.Dbg;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;

/**
 * Manages child popup {@link WebViewer} stages, theme/origin/locale propagation,
 * popup PDF interception, and alert/confirm/prompt dialog configuration.
 */
final class WebPopupManager {

    private static final int MAX_POPUP_STAGES = 8;

    private final List<Stage> popupStages_ = new ArrayList<>();
    private final List<WebViewer> popupViewers_ = new ArrayList<>();
    private volatile AtomicInteger activePopupCount_ = new AtomicInteger(0);

    void setSharedPopupCounter(AtomicInteger counter) {
        if (counter != null) {
            activePopupCount_ = counter;
        }
    }

    WebEngine createPopup(
            PopupFeatures param,
            WebEngine openerEngine,
            WebViewer owner,
            List<Image> icons,
            Path webPath,
            LadderTheme theme,
            Collection<String> trustedOrigins,
            WebViewer.DownloadHost downloadHost,
            WebPluginManager pluginManager) {
        if (activePopupCount_.get() >= MAX_POPUP_STAGES) {
            return null;
        }
        String openerLocation = openerEngine.getLocation();
        boolean trustedOpener = owner.isLocationTrusted(openerLocation);
        Stage stage = new Stage(StageStyle.DECORATED);
        WebView view = new WebView();
        WebViewer viewer = new WebViewer(view);
        final boolean[] popupShowedLoading = { false };
        viewer.configureAsPopupChild(
                activePopupCount_,
                webPath,
                openerLocation,
                theme,
                trustedOrigins,
                downloadHost,
                createPopupPdfHost(stage, viewer, owner, popupShowedLoading));

        Scene popupScene = new Scene(view);
        LadderTheme.applyToScene(popupScene, theme);
        popupScene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            KeyCode code = event.getCode();
            boolean toggleShortcut = (code == KeyCode.F12)
                    || (event.isShortcutDown() && event.isShiftDown() && !event.isAltDown() && (code == KeyCode.I));
            if (toggleShortcut && (viewer.findPlugin("dbg") instanceof Dbg dbg)) {
                if (dbg.isDevtools()) {
                    dbg.devtoolsClose();
                } else {
                    dbg.devtools();
                }
                event.consume();
            }
        });
        stage.setScene(popupScene);
        if ((icons != null) && !icons.isEmpty()) {
            stage.getIcons().addAll(icons);
        }
        stage.setResizable(param.isResizable());
        activePopupCount_.incrementAndGet();
        popupStages_.add(stage);
        popupViewers_.add(viewer);
        stage.setOnHidden((WindowEvent event) -> {
            popupStages_.remove(stage);
            popupViewers_.remove(viewer);
            activePopupCount_.updateAndGet(c -> Math.max(0, c - 1));
            if (popupShowedLoading[0]) {
                popupShowedLoading[0] = false;
                WebViewer.PdfHost target = owner.pdfHost();
                if (target != null) {
                    target.onPdfNavigationStarted();
                }
            }
            viewer.cleanUp();
        });
        viewer.startUpPopup(stage, icons, webPath,
                trustedOpener ? pluginManager.snapshotPlugins() : List.of());

        stage.show();
        return view.getEngine();
    }

    private static WebViewer.PdfHost createPopupPdfHost(
            Stage popupStage,
            WebViewer popupViewer,
            WebViewer owner,
            boolean[] popupShowedLoading) {
        return new WebViewer.PdfHost() {
            @Override
            public void onPdfNavigationStarted() {
                if (!popupShowedLoading[0]) {
                    return;
                }
                popupShowedLoading[0] = false;
                WebViewer.PdfHost target = owner.pdfHost();
                if (target != null) {
                    target.onPdfNavigationStarted();
                }
            }

            @Override
            public void onPdfLoading(String url, String suggestedTitle) {
                WebViewer.PdfHost target = owner.pdfHost();
                if (target != null) {
                    popupShowedLoading[0] = true;
                    target.onPdfLoading(url, suggestedTitle);
                }
            }

            @Override
            public void onPdfLoaded(WebPdfLoader.PdfDocument document, boolean replacedWebDocument) {
                popupShowedLoading[0] = false;
                WebViewer.PdfHost target = owner.pdfHost();
                if (target != null) {
                    target.onPdfLoaded(document, false);
                }
                if (!popupViewer.hasCommittedDocument()) {
                    if (popupStage.isShowing()) {
                        popupStage.close();
                    }
                } else if (replacedWebDocument && popupViewer.canGoBack()) {
                    popupViewer.goBack();
                }
            }

            @Override
            public void onPdfLoadFailed(String url, String detail) {
                popupShowedLoading[0] = false;
                WebViewer.PdfHost target = owner.pdfHost();
                if (target != null) {
                    target.onPdfLoadFailed(url, detail);
                }
                if (!popupViewer.hasCommittedDocument() && popupStage.isShowing()) {
                    popupStage.close();
                }
            }
        };
    }

    void applyThemeToPopups(LadderTheme theme) {
        for (WebViewer popup : new ArrayList<>(popupViewers_)) {
            popup.setTheme(theme);
        }
        for (Stage popupStage : new ArrayList<>(popupStages_)) {
            if ((popupStage != null) && (popupStage.getScene() != null)) {
                LadderTheme.applyToScene(popupStage.getScene(), theme);
            }
        }
    }

    void propagateTrustedOrigins(Collection<String> snapshot, boolean reloadPopupsIfChanged) {
        for (WebViewer popup : new ArrayList<>(popupViewers_)) {
            boolean wasTrusted = popup.isCurrentLocationTrusted();
            popup.setTrustedOrigins(snapshot, reloadPopupsIfChanged);
            boolean nowTrusted = popup.isCurrentLocationTrusted();
            if (reloadPopupsIfChanged && (wasTrusted != nowTrusted)
                    && !popup.isLoading() && !popup.isOnErrorPage()) {
                popup.reload();
            }
        }
    }

    void propagateLanguageChanged(Locale locale) {
        for (WebViewer popup : new ArrayList<>(popupViewers_)) {
            popup.notifyPopupLanguageChanged(locale);
        }
    }

    void cleanUp() {
        List<WebViewer> popups = new ArrayList<>(popupViewers_);
        for (Stage popupStage : new ArrayList<>(popupStages_)) {
            try {
                popupStage.close();
            } catch (Exception ex) {
                Console.writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
        for (WebViewer popup : popups) {
            try {
                popup.cleanUp();
            } catch (Exception ex) {
                Console.writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
        popupStages_.clear();
        popupViewers_.clear();
    }

    void cleanUpNonUi() {
        List<WebViewer> popups = new ArrayList<>(popupViewers_);
        popupStages_.clear();
        popupViewers_.clear();
        for (WebViewer popup : popups) {
            try {
                popup.cleanUpNonUi();
            } catch (Exception ex) {
                Console.writeStackTrace(WebViewer.class.getName(), ex);
            }
        }
    }

    static void configureDialog(
            Stage owner, List<Image> icons, LadderTheme theme, Dialog<?> dialog, String titleKey) {
        if (owner != null) {
            dialog.initOwner(owner);
        }
        if ((icons != null) && !icons.isEmpty()) {
            ((Stage) dialog.getDialogPane().getScene().getWindow()).getIcons().addAll(icons);
        }
        dialog.setResizable(true);
        dialog.setTitle(I18n.get(titleKey));
        dialog.getDialogPane().setHeaderText(null);
        LadderTheme.applyToScene(dialog.getDialogPane().getScene(), theme);
    }
}
