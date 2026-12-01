package ken.mizoguch.ladders;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import ken.mizoguch.decotofu.I18n;

/**
 * Thread-safe tracker for Ladders execution status, edit-since-connect state,
 * and recent runtime/editor error locations.
 */
final class LadderStatusTracker {

    static final int MAX_ERRORS = 50;

    record ErrorLocation(String ladderName, int column, int row, String message) {

        boolean hasCoordinates() {
            return (ladderName != null) && !ladderName.isEmpty() && (column > 0) && (row > 0);
        }
    }

    record Snapshot(
            LadderStatus status,
            String latestError,
            List<String> errors,
            int errorCount,
            boolean needsReconnect,
            List<ErrorLocation> errorLocations) {

        Snapshot(LadderStatus status, String latestError, List<String> errors, int errorCount) {
            this(status, latestError, errors, errorCount, false, List.of());
        }

        boolean hasError() {
            return (latestError != null) && !latestError.isEmpty();
        }
    }

    private LadderStatus status_ = LadderStatus.STOPPED;
    private boolean running_ = false;
    private boolean connected_ = false;
    private boolean dirtySinceConnect_ = false;
    private final Deque<String> errors_ = new ArrayDeque<>();
    private final Deque<ErrorLocation> errorLocations_ = new ArrayDeque<>();
    private int errorCount_ = 0;

    synchronized Snapshot snapshot() {
        return new Snapshot(
                status_,
                errors_.peekLast(),
                List.copyOf(errors_),
                errorCount_,
                dirtySinceConnect_,
                List.copyOf(errorLocations_));
    }

    synchronized Snapshot onReset() {
        running_ = false;
        connected_ = false;
        dirtySinceConnect_ = false;
        status_ = LadderStatus.STOPPED;
        errors_.clear();
        errorLocations_.clear();
        errorCount_ = 0;
        return snapshot();
    }

    synchronized Snapshot onConnectStart() {
        errors_.clear();
        errorLocations_.clear();
        errorCount_ = 0;
        return snapshot();
    }

    synchronized Snapshot onConnectSuccess() {
        connected_ = true;
        dirtySinceConnect_ = false;
        status_ = running_ ? LadderStatus.RUNNING : LadderStatus.CONNECTED;
        return snapshot();
    }

    synchronized Snapshot onConnectFailed(String fallbackMessage) {
        connected_ = false;
        if (errors_.isEmpty()) {
            appendErrorLocked(fallbackMessage, null);
        }
        status_ = running_ ? LadderStatus.RUNNING : LadderStatus.ERROR;
        return snapshot();
    }

    synchronized Snapshot onEdited() {
        if (connected_ || running_) {
            dirtySinceConnect_ = true;
        }
        return snapshot();
    }

    synchronized Snapshot onRunStarted() {
        errors_.clear();
        errorLocations_.clear();
        errorCount_ = 0;
        running_ = true;
        status_ = LadderStatus.RUNNING;
        return snapshot();
    }

    synchronized Snapshot onRunStartFailed(String message) {
        running_ = false;
        appendErrorLocked(message, null);
        status_ = LadderStatus.ERROR;
        return snapshot();
    }

    synchronized Snapshot onStopped(boolean stoppedByError) {
        running_ = false;
        status_ = stoppedByError ? LadderStatus.ERROR : LadderStatus.STOPPED;
        return snapshot();
    }

    synchronized Snapshot recordError(String message) {
        return recordError(message, null);
    }

    synchronized Snapshot recordError(String message, ErrorLocation location) {
        if (appendErrorLocked(message, location) && !running_) {
            status_ = LadderStatus.ERROR;
        }
        return snapshot();
    }

    synchronized Snapshot clearErrors() {
        errors_.clear();
        errorLocations_.clear();
        errorCount_ = 0;
        if (status_ == LadderStatus.ERROR) {
            status_ = running_
                    ? LadderStatus.RUNNING
                    : (connected_ ? LadderStatus.CONNECTED : LadderStatus.STOPPED);
        }
        return snapshot();
    }

    private boolean appendErrorLocked(String message, ErrorLocation location) {
        if (message == null) {
            return false;
        }
        String trimmed = message.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        if (!trimmed.equals(errors_.peekLast())) {
            errors_.addLast(trimmed);
            while (errors_.size() > MAX_ERRORS) {
                errors_.removeFirst();
            }
        }
        if (location != null) {
            ErrorLocation normalized = new ErrorLocation(
                    location.ladderName(), location.column(), location.row(), trimmed);
            if (!normalized.equals(errorLocations_.peekLast())) {
                errorLocations_.addLast(normalized);
                while (errorLocations_.size() > MAX_ERRORS) {
                    errorLocations_.removeFirst();
                }
            }
        }
        errorCount_++;
        return true;
    }

    static String statusI18nKey(LadderStatus status) {
        if (status == null) {
            return "ladder.status.state.stopped";
        }
        return switch (status) {
            case STOPPED -> "ladder.status.state.stopped";
            case CONNECTED -> "ladder.status.state.connected";
            case RUNNING -> "ladder.status.state.running";
            case ERROR -> "ladder.status.state.error";
        };
    }

    static String formatSingleLineError(Snapshot snapshot) {
        if ((snapshot == null) || !snapshot.hasError()) {
            return "";
        }
        String singleLine = snapshot.latestError()
                .replace("\r\n", " ")
                .replace('\r', ' ')
                .replace('\n', ' ')
                .trim();
        if (snapshot.errorCount() > 1) {
            return I18n.get("ladder.status.errorWithCount", singleLine, snapshot.errorCount());
        }
        return singleLine;
    }

    static String formatErrorDetails(Snapshot snapshot) {
        if ((snapshot == null) || (snapshot.errors() == null) || snapshot.errors().isEmpty()) {
            return "";
        }
        return String.join("\n", snapshot.errors());
    }

    static String formatThrowable(Throwable throwable) {
        if (throwable == null) {
            return "";
        }
        String name = throwable.getClass().getSimpleName();
        String msg = throwable.getMessage();
        if ((msg != null) && !msg.trim().isEmpty()) {
            return name + ": " + msg.trim();
        }
        return name;
    }
}
