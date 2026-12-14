package ken.mizoguch.webviewer.dbg;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;

/**
 * The licenses of the third-party libraries bundled with {@link Dbg}.
 *
 * <p>Reads {@code licenses.txt} from this package and displays it in a non-modal, searchable,
 * theme-synchronized JavaFX window.
 *
 * @author mizoguch-ken
 */
public class Licenses {

    private static final String LICENSES_FILE = "licenses.txt";
    private static final double DEFAULT_WIDTH = 680.0;
    private static final double DEFAULT_HEIGHT = 460.0;
    private static final double MIN_WIDTH = 440.0;
    private static final double MIN_HEIGHT = 320.0;

    private static final Map<Object, DialogEntry> OPEN_DIALOGS = new LinkedHashMap<>();
    private static volatile String cachedBundledText_;

    private final String licenses_;

    private static final class DialogEntry {

        private final Stage stage;
        private WebViewerPlugin host;
        private final Runnable refreshLocale;
        private final Consumer<String> applyTheme;
        private List<int[]> matches = List.of();
        private int matchIndex = -1;
        private boolean copied;

        private DialogEntry(Stage stage, WebViewerPlugin host,
                Runnable refreshLocale, Consumer<String> applyTheme) {
            this.stage = stage;
            this.host = host;
            this.refreshLocale = refreshLocale;
            this.applyTheme = applyTheme;
        }
    }

    /**
     * Loads the bundled {@code licenses.txt} resource.
     */
    public Licenses() {
        licenses_ = licensesText(Licenses.class);
    }

    /**
     * Creates a license viewer for the given text.
     *
     * @param licenses license text to display
     */
    public Licenses(String licenses) {
        licenses_ = (licenses == null) ? "" : licenses;
    }

    private static String licensesText(Class<?> owner) {
        if (owner == Licenses.class) {
            String cached = cachedBundledText_;
            if (cached != null) {
                return cached;
            }
        }
        try (InputStream in = owner.getResourceAsStream(LICENSES_FILE)) {
            String text = (in == null) ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
            if (owner == Licenses.class) {
                cachedBundledText_ = text;
            }
            return text;
        } catch (IOException ex) {
            return "";
        }
    }

    /**
     * @return license text held by this dialog
     */
    public String text() {
        return licenses_;
    }

    /**
     * Shows the licenses window without a host owner.
     */
    public void show() {
        show(null);
    }

    /**
     * Shows the licenses window owned by the given host and synced with its theme and locale.
     *
     * @param host host {@link WebViewerPlugin}, may be {@code null}
     */
    public void show(WebViewerPlugin host) {
        runOnFx(() -> showStage(host));
    }

    static void applyThemeToOpenDialogs(String theme) {
        String normalized = DbgSupport.normalizeTheme(theme);
        runOnFx(() -> {
            for (DialogEntry entry : OPEN_DIALOGS.values()) {
                entry.applyTheme.accept(normalized);
            }
        });
    }

    static void refreshOpenDialogsLocale() {
        runOnFx(() -> {
            for (DialogEntry entry : OPEN_DIALOGS.values()) {
                entry.refreshLocale.run();
            }
        });
    }

    static void closeOpenDialogs(WebViewerPlugin host) {
        if (host == null) {
            return;
        }
        runOnFx(() -> {
            List<Map.Entry<Object, DialogEntry>> matches = new ArrayList<>();
            for (Map.Entry<Object, DialogEntry> entry : OPEN_DIALOGS.entrySet()) {
                if (entry.getValue().host == host) {
                    matches.add(entry);
                }
            }
            for (Map.Entry<Object, DialogEntry> entry : matches) {
                OPEN_DIALOGS.remove(entry.getKey());
                entry.getValue().stage.close();
            }
        });
    }

    private static final class DialogKey {

        private final Object baseKey;
        private final WebViewerPlugin host;

        private DialogKey(Object baseKey, WebViewerPlugin host) {
            this.baseKey = baseKey;
            this.host = host;
        }

        @Override
        public int hashCode() {
            return (31 * Objects.hashCode(baseKey)) + System.identityHashCode(host);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof DialogKey other)) {
                return false;
            }
            return Objects.equals(baseKey, other.baseKey) && (host == other.host);
        }
    }

    private Object dialogKey() {
        return (getClass() == Licenses.class) ? licenses_ : getClass();
    }

    private void showStage(WebViewerPlugin host) {
        Object key = new DialogKey(dialogKey(), host);
        DialogEntry existing = OPEN_DIALOGS.get(key);
        if ((existing != null) && existing.stage.isShowing()) {
            if (host != null) {
                existing.host = host;
            }
            existing.applyTheme.accept(DbgSupport.resolveTheme(existing.host));
            existing.refreshLocale.run();
            existing.stage.toFront();
            existing.stage.requestFocus();
            return;
        }

        Stage stage = new Stage(StageStyle.DECORATED);
        if ((host != null) && (host.stage() != null)) {
            stage.initOwner(host.stage());
        }
        if (host != null) {
            List<Image> icons = host.icons();
            if ((icons != null) && !icons.isEmpty()) {
                stage.getIcons().addAll(icons);
            }
        }
        stage.setResizable(true);
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);

        TextField searchField = new TextField();
        HBox.setHgrow(searchField, Priority.ALWAYS);

        Button prevBtn = new Button();
        Button nextBtn = new Button();
        Label matchLabel = new Label();
        matchLabel.getStyleClass().add("web-find-status");
        Button copyBtn = new Button();

        HBox toolBar = new HBox(6.0, searchField, prevBtn, nextBtn, matchLabel, copyBtn);
        toolBar.setAlignment(Pos.CENTER_LEFT);
        toolBar.getStyleClass().add("tool-bar");

        TextArea textArea = new TextArea(licenses_);
        textArea.setEditable(false);
        textArea.setWrapText(true);
        VBox.setVgrow(textArea, Priority.ALWAYS);

        Label summaryLabel = new Label();
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button closeBtn = new Button();
        closeBtn.setOnAction(e -> stage.close());

        HBox footer = new HBox(8.0, summaryLabel, spacer, closeBtn);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.getStyleClass().add("status-bar");

        VBox root = new VBox(toolBar, textArea, footer);
        Scene scene = new Scene(root, DEFAULT_WIDTH, DEFAULT_HEIGHT);
        stage.setScene(scene);

        final int lineCount = countLines(licenses_);
        final DialogEntry[] holder = new DialogEntry[1];
        Runnable updateMatchesLabel = () -> {
            DialogEntry entry = holder[0];
            if (entry == null) {
                return;
            }
            String q = searchField.getText();
            if ((q == null) || q.isEmpty()) {
                matchLabel.setText("");
                prevBtn.setDisable(true);
                nextBtn.setDisable(true);
                return;
            }
            if (entry.matches.isEmpty()) {
                matchLabel.setText(DbgSupport.msg(entry.host, "dbg.licenses.noMatches"));
                prevBtn.setDisable(true);
                nextBtn.setDisable(true);
            } else {
                matchLabel.setText(DbgSupport.msg(
                        entry.host, "dbg.licenses.matches", entry.matchIndex + 1, entry.matches.size()));
                prevBtn.setDisable(false);
                nextBtn.setDisable(false);
            }
        };

        Runnable refreshLocale = () -> {
            DialogEntry entry = holder[0];
            if (entry == null) {
                return;
            }
            WebViewerPlugin currentHost = entry.host;
            String baseTitle = DbgSupport.msg(currentHost, "dbg.licenses.title");
            String fn = (currentHost != null) ? currentHost.functionName() : null;
            stage.setTitle(((fn != null) && !fn.isEmpty()) ? (baseTitle + " - " + fn) : baseTitle);
            searchField.setPromptText(DbgSupport.msg(currentHost, "dbg.licenses.searchPrompt"));
            prevBtn.setText(DbgSupport.msg(currentHost, "dbg.licenses.prev"));
            nextBtn.setText(DbgSupport.msg(currentHost, "dbg.licenses.next"));
            copyBtn.setText(DbgSupport.msg(
                    currentHost, entry.copied ? "dbg.licenses.copied" : "dbg.licenses.copyAll"));
            closeBtn.setText(DbgSupport.msg(currentHost, "dbg.licenses.close"));
            summaryLabel.setText(DbgSupport.msg(
                    currentHost, "dbg.licenses.summary", lineCount, licenses_.length()));
            updateMatchesLabel.run();
        };

        Consumer<String> applyTheme = theme -> {
            DialogEntry entry = holder[0];
            WebViewerPlugin currentHost = (entry != null) ? entry.host : host;
            DbgSupport.applyThemeToScene(scene, currentHost, theme);
        };

        DialogEntry entry = new DialogEntry(stage, host, refreshLocale, applyTheme);
        holder[0] = entry;

        searchField.textProperty().addListener((obs, oldVal, newVal) -> {
            entry.matches = findMatches(licenses_, newVal);
            entry.matchIndex = entry.matches.isEmpty() ? -1 : 0;
            applySelection(textArea, entry);
            updateMatchesLabel.run();
        });
        searchField.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ENTER) {
                stepMatch(textArea, entry, ev.isShiftDown() ? -1 : 1);
                updateMatchesLabel.run();
                ev.consume();
            } else if (ev.getCode() == KeyCode.ESCAPE) {
                if (!searchField.getText().isEmpty()) {
                    searchField.clear();
                } else {
                    stage.close();
                }
                ev.consume();
            }
        });
        prevBtn.setOnAction(e -> {
            stepMatch(textArea, entry, -1);
            updateMatchesLabel.run();
        });
        nextBtn.setOnAction(e -> {
            stepMatch(textArea, entry, 1);
            updateMatchesLabel.run();
        });
        copyBtn.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(licenses_);
            Clipboard.getSystemClipboard().setContent(content);
            entry.copied = true;
            copyBtn.setText(DbgSupport.msg(entry.host, "dbg.licenses.copied"));
        });

        applyTheme.accept(null);
        refreshLocale.run();

        stage.setOnHidden(e -> OPEN_DIALOGS.remove(key));
        OPEN_DIALOGS.put(key, entry);
        stage.show();
        stage.toFront();
    }

    private static void stepMatch(TextArea textArea, DialogEntry entry, int delta) {
        if (entry.matches.isEmpty()) {
            return;
        }
        int size = entry.matches.size();
        entry.matchIndex = ((entry.matchIndex + delta) % size + size) % size;
        applySelection(textArea, entry);
    }

    private static void applySelection(TextArea textArea, DialogEntry entry) {
        if (entry.matches.isEmpty() || (entry.matchIndex < 0) || (entry.matchIndex >= entry.matches.size())) {
            textArea.deselect();
            return;
        }
        int[] span = entry.matches.get(entry.matchIndex);
        textArea.selectRange(span[0], span[1]);
    }

    private static List<int[]> findMatches(String text, String query) {
        if ((text == null) || text.isEmpty() || (query == null) || query.isEmpty()) {
            return List.of();
        }
        List<int[]> matches = new ArrayList<>();
        int qLen = query.length();
        int maxStart = text.length() - qLen;
        int i = 0;
        while (i <= maxStart) {
            if (text.regionMatches(true, i, query, 0, qLen)) {
                matches.add(new int[]{i, i + qLen});
                i += qLen;
            } else {
                i++;
            }
        }
        return matches;
    }

    private static int countLines(String text) {
        if ((text == null) || text.isEmpty()) {
            return 0;
        }
        int lines = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                lines++;
            }
        }
        return lines;
    }

    private static void runOnFx(Runnable task) {
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            try {
                Platform.runLater(task);
            } catch (IllegalStateException ignored) {
            }
        }
    }
}
