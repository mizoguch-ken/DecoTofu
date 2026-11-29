/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.webviewer.plugin;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javafx.concurrent.Worker;
import javafx.scene.image.Image;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;

/**
 *
 * @author mizoguch-ken
 */
public interface WebViewerPlugin {

    // webviewer -> plugin
    public void initialize(WebViewerPlugin webViewer);

    public String functionName();

    public void state(Worker.State state);

    public void close();

    /**
     * Returns the facade object bound onto {@code window.<functionName>} in WebView JavaScript.
     * Built-in plug-ins override this to expose only intended script API methods while hiding host
     * lifecycle and internal accessors.
     */
    public default Object jsApi() {
        return this;
    }

    // plugin -> webviewer
    public Stage stage();

    public List<Image> icons();

    public WebEngine webEngine();

    public Path webPath();

    // console
    public void writeStackTrace(String name, Throwable throwable);

    public void write(String name, String msg, boolean err);

    // localization
    public default Locale locale() {
        String prop = System.getProperty("decotofu.language");
        if (prop != null) {
            String norm = prop.trim().toLowerCase(Locale.ROOT);
            if ("ja".equals(norm) || "japanese".equals(norm)
                    || norm.startsWith("ja-") || norm.startsWith("ja_")) {
                return Locale.JAPANESE;
            }
            return Locale.ENGLISH;
        }
        Locale display = Locale.getDefault(Locale.Category.DISPLAY);
        if ((display != null) && "ja".equalsIgnoreCase(display.getLanguage())) {
            return Locale.JAPANESE;
        }
        return Locale.ENGLISH;
    }

    public default void onLanguageChanged(Locale locale) {
    }
}
