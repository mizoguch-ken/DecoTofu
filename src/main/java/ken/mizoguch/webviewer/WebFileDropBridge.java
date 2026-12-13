package ken.mizoguch.webviewer;

import java.util.function.BooleanSupplier;
import javafx.event.EventHandler;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.web.WebView;
import ken.mizoguch.console.Console;
import netscape.javascript.JSObject;

/**
 * Bridges desktop file drag-and-drop events from a JavaFX {@link WebView}
 * into the trusted DOM editor compatibility handle.
 */
final class WebFileDropBridge {

    private final WebView webView_;
    private final BooleanSupplier canDrop_;
    private volatile JSObject editorCompatHandle_;
    private boolean fileDragActive_;

    private final EventHandler<DragEvent> fileDragEnteredFilter_ = event -> handleFileDragHover(event, "enter");
    private final EventHandler<DragEvent> fileDragOverFilter_ = event -> handleFileDragHover(event, "over");
    private final EventHandler<DragEvent> fileDragExitedFilter_ = this::handleFileDragExited;
    private final EventHandler<DragEvent> fileDragDroppedFilter_ = this::handleFileDragDropped;

    WebFileDropBridge(WebView webView, BooleanSupplier canDrop) {
        webView_ = webView;
        canDrop_ = canDrop;
    }

    void attach() {
        if (webView_ != null) {
            webView_.addEventFilter(DragEvent.DRAG_ENTERED, fileDragEnteredFilter_);
            webView_.addEventFilter(DragEvent.DRAG_OVER, fileDragOverFilter_);
            webView_.addEventFilter(DragEvent.DRAG_EXITED, fileDragExitedFilter_);
            webView_.addEventFilter(DragEvent.DRAG_DROPPED, fileDragDroppedFilter_);
        }
    }

    void detach() {
        clearHandle();
        if (webView_ != null) {
            webView_.removeEventFilter(DragEvent.DRAG_ENTERED, fileDragEnteredFilter_);
            webView_.removeEventFilter(DragEvent.DRAG_OVER, fileDragOverFilter_);
            webView_.removeEventFilter(DragEvent.DRAG_EXITED, fileDragExitedFilter_);
            webView_.removeEventFilter(DragEvent.DRAG_DROPPED, fileDragDroppedFilter_);
        }
    }

    void clearHandle() {
        editorCompatHandle_ = null;
        fileDragActive_ = false;
    }

    void setEditorCompatHandle(JSObject handle) {
        editorCompatHandle_ = handle;
    }

    private boolean shouldInterceptFileDrop(DragEvent event) {
        if ((event == null) || (webView_ == null) || (editorCompatHandle_ == null) || !canDrop_.getAsBoolean()) {
            return false;
        }
        if (event.getGestureSource() == webView_) {
            return false;
        }
        Dragboard dragboard = event.getDragboard();
        return (dragboard != null) && dragboard.hasFiles() && !dragboard.getFiles().isEmpty();
    }

    private void handleFileDragHover(DragEvent event, String kind) {
        if (!shouldInterceptFileDrop(event)) {
            return;
        }
        fileDragActive_ = true;
        if (dispatchFileDrag(kind, event)) {
            event.acceptTransferModes(TransferMode.COPY);
        }
        event.consume();
    }

    private void handleFileDragExited(DragEvent event) {
        if (!fileDragActive_) {
            return;
        }
        fileDragActive_ = false;
        if ((webView_ != null) && (editorCompatHandle_ != null)) {
            dispatchFileDrag("leave", event);
        }
        event.consume();
    }

    private void handleFileDragDropped(DragEvent event) {
        if (!shouldInterceptFileDrop(event)) {
            return;
        }
        fileDragActive_ = false;
        WebEditorCompat.PreparedDrop prepared = WebEditorCompat.prepareDroppedFiles(event.getDragboard().getFiles());
        for (String reason : prepared.skippedReasons()) {
            Console.write(WebViewer.class.getName(), reason, false);
        }
        boolean accepted = false;
        if (!prepared.files().isEmpty()) {
            accepted = dispatchFileDrop(event, WebEditorCompat.toDroppedFilesJson(prepared.files()));
        }
        event.setDropCompleted(accepted);
        event.consume();
    }

    private boolean dispatchFileDrag(String kind, DragEvent event) {
        JSObject handle = editorCompatHandle_;
        if ((handle == null) || (webView_ == null) || (event == null)) {
            return false;
        }
        double zoom = webView_.getZoom();
        double clientX = WebEditorCompat.toClientCoord(event.getX(), zoom);
        double clientY = WebEditorCompat.toClientCoord(event.getY(), zoom);
        try {
            Object result = handle.call("dispatchFileDrag", kind, Double.valueOf(clientX), Double.valueOf(clientY));
            return Boolean.TRUE.equals(result);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private boolean dispatchFileDrop(DragEvent event, String filesJson) {
        JSObject handle = editorCompatHandle_;
        if ((handle == null) || (webView_ == null) || (event == null)) {
            return false;
        }
        double zoom = webView_.getZoom();
        double clientX = WebEditorCompat.toClientCoord(event.getX(), zoom);
        double clientY = WebEditorCompat.toClientCoord(event.getY(), zoom);
        try {
            Object result = handle.call(
                    "dispatchFileDrop", Double.valueOf(clientX), Double.valueOf(clientY), filesJson);
            return Boolean.TRUE.equals(result);
        } catch (RuntimeException ex) {
            Console.writeStackTrace(WebViewer.class.getName(), ex);
            return false;
        }
    }
}
