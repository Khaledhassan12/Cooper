package banzema.productions.cooper.update;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Regression tests for opening the app soon after a release is published. */
public class AutoUpdateCheckTest {
    private static final long MIN = 60_000L;
    private static final long NOW = 1_790_000_000_000L;
    private static final long UP = 5_000_000L;

    @Test public void freshLaunchIgnoresRecentUpToDateResult() {
        assertTrue(AppUpdates.isAutoCheckDue(true, NOW, NOW - MIN, UP, 0, false));
    }
    @Test public void resumeAfterFiveSecondsChecksAgain() {
        assertTrue(AppUpdates.isAutoCheckDue(true, NOW, NOW - 5_000, UP, UP - 5_000, false));
    }
    @Test public void duplicateForegroundRequestIsThrottled() {
        assertFalse(AppUpdates.isAutoCheckDue(true, NOW, NOW - 1_000, UP, UP - 1_000, false));
    }
    @Test public void pendingRequestIsNotDuplicated() {
        assertFalse(AppUpdates.isAutoCheckDue(true, NOW, 0, UP, UP - 10_000, true));
        assertTrue(AppUpdates.isAutoCheckDue(true, NOW, 0, UP, UP - 30_000, true));
    }
    @Test public void backgroundKeepsFifteenMinuteInterval() {
        assertFalse(AppUpdates.isAutoCheckDue(false, NOW, NOW - 14 * MIN, UP, 0, false));
        assertTrue(AppUpdates.isAutoCheckDue(false, NOW, NOW - 15 * MIN, UP, 0, false));
    }
    @Test public void clockChangeAndNeverCheckedAreDue() {
        assertTrue(AppUpdates.isAutoCheckDue(false, NOW, NOW + MIN, UP, 0, false));
        assertTrue(AppUpdates.isAutoCheckDue(false, NOW, 0, UP, 0, false));
    }
    @Test public void failedBackgroundCheckIsThrottledForFiveMinutes() {
        assertFalse(AppUpdates.isAutoCheckDue(false, NOW, 0, UP, UP - 4 * MIN, false));
        assertTrue(AppUpdates.isAutoCheckDue(false, NOW, 0, UP, UP - 5 * MIN, false));
    }
}
