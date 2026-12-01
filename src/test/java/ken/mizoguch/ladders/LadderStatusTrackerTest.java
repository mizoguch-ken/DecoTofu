package ken.mizoguch.ladders;

import ken.mizoguch.decotofu.I18n;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless unit tests for {@link LadderStatus} and {@link LadderStatusTracker}.
 */
class LadderStatusTrackerTest {

    @AfterEach
    void restoreLanguage() {
        I18n.resetToSystemDefault();
    }

    @Test
    void connectRunAndStopLifecycleTransitions() {
        LadderStatusTracker tracker = new LadderStatusTracker();
        assertEquals(LadderStatus.STOPPED, tracker.snapshot().status());
        assertFalse(tracker.snapshot().hasError());

        tracker.onConnectStart();
        LadderStatusTracker.Snapshot connected = tracker.onConnectSuccess();
        assertEquals(LadderStatus.CONNECTED, connected.status());
        assertFalse(connected.hasError());

        LadderStatusTracker.Snapshot running = tracker.onRunStarted();
        assertEquals(LadderStatus.RUNNING, running.status());
        assertFalse(running.hasError());

        LadderStatusTracker.Snapshot stopped = tracker.onStopped(false);
        assertEquals(LadderStatus.STOPPED, stopped.status());
        assertFalse(stopped.hasError());
    }

    @Test
    void connectFailurePreservesRecordedErrorOrUsesFallback() {
        LadderStatusTracker tracker = new LadderStatusTracker();

        tracker.onConnectStart();
        tracker.recordError("ladder1 : Connection failed [1:1]");
        LadderStatusTracker.Snapshot failedWithSpecific = tracker.onConnectFailed("fallback");
        assertEquals(LadderStatus.ERROR, failedWithSpecific.status());
        assertEquals("ladder1 : Connection failed [1:1]", failedWithSpecific.latestError());

        tracker.onConnectStart();
        LadderStatusTracker.Snapshot failedWithFallback = tracker.onConnectFailed("fallback");
        assertEquals(LadderStatus.ERROR, failedWithFallback.status());
        assertEquals("fallback", failedWithFallback.latestError());
        assertEquals(1, failedWithFallback.errorCount());

        // Subsequent successful connect clears previous connect errors
        tracker.onConnectStart();
        LadderStatusTracker.Snapshot recovered = tracker.onConnectSuccess();
        assertEquals(LadderStatus.CONNECTED, recovered.status());
        assertFalse(recovered.hasError());
    }

    @Test
    void runtimeErrorWhileRunningAndStopPreservesErrorsUntilCleared() {
        LadderStatusTracker tracker = new LadderStatusTracker();
        tracker.onConnectSuccess();
        tracker.onRunStarted();

        LadderStatusTracker.Snapshot withErr = tracker.recordError("Division by zero");
        assertEquals(LadderStatus.RUNNING, withErr.status());
        assertTrue(withErr.hasError());
        assertEquals("Division by zero", withErr.latestError());

        // Clean stop preserves the runtime error so the user can inspect it
        LadderStatusTracker.Snapshot stoppedAfterTransientErr = tracker.onStopped(false);
        assertEquals(LadderStatus.STOPPED, stoppedAfterTransientErr.status());
        assertTrue(stoppedAfterTransientErr.hasError());

        // Stopping due to repeated errors enters ERROR state
        tracker.onRunStarted();
        tracker.recordError("fatal 1");
        LadderStatusTracker.Snapshot stoppedByErr = tracker.onStopped(true);
        assertEquals(LadderStatus.ERROR, stoppedByErr.status());
        assertEquals("fatal 1", stoppedByErr.latestError());

        // Clearing errors restores CONNECTED/STOPPED appropriately
        LadderStatusTracker.Snapshot cleared = tracker.clearErrors();
        assertEquals(LadderStatus.CONNECTED, cleared.status());
        assertFalse(cleared.hasError());
        assertTrue(cleared.errors().isEmpty());

        LadderStatusTracker.Snapshot reset = tracker.onReset();
        assertEquals(LadderStatus.STOPPED, reset.status());
        assertEquals(LadderStatus.STOPPED, tracker.clearErrors().status());

        // Failed run start sets ERROR state
        LadderStatusTracker.Snapshot startFailed = tracker.onRunStartFailed("not connected");
        assertEquals(LadderStatus.ERROR, startFailed.status());
        assertEquals("not connected", startFailed.latestError());
        assertEquals(LadderStatus.STOPPED, tracker.clearErrors().status());
    }

    @Test
    void duplicateCollapseCapacityLimitAndFormattingHelpers() {
        LadderStatusTracker tracker = new LadderStatusTracker();
        tracker.recordError(null);
        tracker.recordError("   ");
        assertEquals(LadderStatus.STOPPED, tracker.snapshot().status());

        tracker.recordError("same\r\nerror");
        tracker.recordError("same\r\nerror");
        LadderStatusTracker.Snapshot dupSnap = tracker.snapshot();
        assertEquals(1, dupSnap.errors().size());
        assertEquals(2, dupSnap.errorCount());

        I18n.setLanguage(I18n.LANG_EN);
        assertEquals("same error (2 errors)", LadderStatusTracker.formatSingleLineError(dupSnap));
        assertEquals("same\r\nerror", LadderStatusTracker.formatErrorDetails(dupSnap));

        for (int i = 0; i < LadderStatusTracker.MAX_ERRORS + 10; i++) {
            tracker.recordError("err-" + i);
        }
        LadderStatusTracker.Snapshot capped = tracker.snapshot();
        assertEquals(LadderStatusTracker.MAX_ERRORS, capped.errors().size());
        assertEquals("err-" + (LadderStatusTracker.MAX_ERRORS + 9), capped.latestError());

        assertEquals("", LadderStatusTracker.formatThrowable(null));
        assertEquals("IllegalStateException", LadderStatusTracker.formatThrowable(new IllegalStateException()));
        assertEquals("IllegalArgumentException: bad",
                LadderStatusTracker.formatThrowable(new IllegalArgumentException("  bad  ")));
    }

    @Test
    void statusI18nKeysResolveInEnglishAndJapanese() {
        for (LadderStatus status : LadderStatus.values()) {
            String key = LadderStatusTracker.statusI18nKey(status);
            I18n.setLanguage(I18n.LANG_EN);
            String enVal = I18n.get(key);
            assertNotNull(enVal);
            assertFalse(enVal.isEmpty());
            assertNotEquals(key, enVal);

            I18n.setLanguage(I18n.LANG_JA);
            String jaVal = I18n.get(key);
            assertNotNull(jaVal);
            assertFalse(jaVal.isEmpty());
            assertNotEquals(key, jaVal);
            assertNotEquals(enVal, jaVal);
        }
        assertEquals("ladder.status.state.stopped", LadderStatusTracker.statusI18nKey(null));
    }

    @Test
    void needsReconnectAndStructuredErrorLocationsTrackLifecycle() {
        LadderStatusTracker tracker = new LadderStatusTracker();
        assertFalse(tracker.snapshot().needsReconnect());

        // Edits before first connect do not set needsReconnect
        assertFalse(tracker.onEdited().needsReconnect());

        // Edits after connect set needsReconnect until next connect or reset
        tracker.onConnectSuccess();
        assertFalse(tracker.snapshot().needsReconnect());
        assertTrue(tracker.onEdited().needsReconnect());
        assertFalse(tracker.onConnectSuccess().needsReconnect());

        tracker.onEdited();
        assertTrue(tracker.snapshot().needsReconnect());
        assertFalse(tracker.onReset().needsReconnect());

        LadderStatusTracker.ErrorLocation loc = new LadderStatusTracker.ErrorLocation(
                "Main", 2, 3, "Unregistered IO");
        LadderStatusTracker.Snapshot withLoc = tracker.recordError("Main : error", loc);
        assertEquals(1, withLoc.errorLocations().size());
        assertTrue(withLoc.errorLocations().get(0).hasCoordinates());
        assertEquals("Main", withLoc.errorLocations().get(0).ladderName());

        assertTrue(tracker.clearErrors().errorLocations().isEmpty());
    }
}
