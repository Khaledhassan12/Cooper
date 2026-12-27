/*
 * COOPER(voice): the phone's entries behind the voice commands - the page routes, and the
 * nothing-to-control case.
 * Modified 2026-12-27 for Cooper.
 */
package banzema.productions.cooper.ui.voicetests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import banzema.productions.cooper.ui.browse.MobileBrowseActivity;
import banzema.productions.cooper.ui.voice.CooperVoiceActions;
import banzema.productions.cooper.ui.voice.VoiceAsk;
import banzema.productions.cooper.ui.voice.VoiceDispatch;
import banzema.productions.cooper.ui.notifications.MobileNotificationsActivity;
import banzema.productions.cooper.ui.settings.MobileSettingsActivity;

/**
 * The phone's half: a spoken page opens the screen the app already has, and with no video open
 * every command that needs one reports that it cannot be done and touches nothing.
 *
 * <p>The pages are checked by the intent each one starts, because that intent IS the route - the
 * same action and extras the app's own notifications use, so the screen arrives where a tap
 * would have taken it. The playback commands cannot be exercised without a live player; what is
 * checked here is the guard that keeps them from acting on nothing, which is the failure that
 * would otherwise be silent.</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = android.app.Application.class)
public class CooperVoiceActionsTest {

    private Activity mActivity;
    private CooperVoiceActions mActions;

    @Before
    public void setUp() {
        mActivity = Robolectric.buildActivity(Activity.class).setup().get();
        mActions = new CooperVoiceActions(mActivity);
    }

    @Test
    public void downloadsOpensTheDownloadsTabTheWayTheNotificationDoes() {
        assertTrue(mActions.openPage(VoiceAsk.Page.DOWNLOADS));

        Intent started = shadowOf(mActivity).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(MobileBrowseActivity.ACTION_OPEN_DOWNLOADS, started.getAction());
        assertEquals(MobileBrowseActivity.class.getName(), started.getComponent().getClassName());
    }

    @Test
    public void settingsOpensSettings() {
        assertTrue(mActions.openPage(VoiceAsk.Page.SETTINGS));

        Intent started = shadowOf(mActivity).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(MobileSettingsActivity.class.getName(), started.getComponent().getClassName());
    }

    @Test
    public void historyOpensTheHistoryPage() {
        assertTrue(mActions.openPage(VoiceAsk.Page.HISTORY));

        Intent started = shadowOf(mActivity).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(MobileNotificationsActivity.class.getName(), started.getComponent().getClassName());
        assertTrue("the history page, not the plain notifications list",
                started.getBooleanExtra("history", false));
    }

    @Test
    public void shortsOpensTheShortsTabThroughTheNavRoute() {
        assertTrue(mActions.openPage(VoiceAsk.Page.SHORTS));

        Intent started = shadowOf(mActivity).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(MobileBrowseActivity.ACTION_OPEN_TAB, started.getAction());
        assertEquals(MobileBrowseActivity.class.getName(), started.getComponent().getClassName());
        assertEquals(MediaGroup.TYPE_SHORTS, started.getIntExtra("tab_section", MediaGroup.TYPE_UNDEFINED));
    }

    @Test
    public void libraryOpensTheYouScreen() {
        assertTrue(mActions.openPage(VoiceAsk.Page.LIBRARY));

        Intent started = shadowOf(mActivity).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(MobileBrowseActivity.ACTION_OPEN_TAB, started.getAction());
        assertEquals(MobileBrowseActivity.SECTION_LIBRARY,
                started.getIntExtra("tab_section", MediaGroup.TYPE_UNDEFINED));
    }

    @Test
    public void homeAndSubscriptionsOpenTheirTabs() {
        assertTrue(mActions.openPage(VoiceAsk.Page.HOME));

        Intent home = shadowOf(mActivity).getNextStartedActivity();
        assertNotNull(home);
        assertEquals(MobileBrowseActivity.ACTION_OPEN_TAB, home.getAction());
        assertEquals(MediaGroup.TYPE_HOME, home.getIntExtra("tab_section", MediaGroup.TYPE_UNDEFINED));

        assertTrue(mActions.openPage(VoiceAsk.Page.SUBSCRIPTIONS));

        Intent subscriptions = shadowOf(mActivity).getNextStartedActivity();
        assertNotNull(subscriptions);
        assertEquals(MediaGroup.TYPE_SUBSCRIPTIONS,
                subscriptions.getIntExtra("tab_section", MediaGroup.TYPE_UNDEFINED));
    }

    @Test
    public void withTheShortsTabTurnedOffThereIsNoPageToOpen() {
        // Settings > Advanced, the pref ShortsFilter.off reads; set directly so the test does not
        // rebuild the app icon's menu.
        mActivity.getSharedPreferences("orvitube_shorts", android.content.Context.MODE_PRIVATE)
                .edit().putBoolean("off", true).commit();

        assertFalse(mActions.openPage(VoiceAsk.Page.SHORTS));
        assertNull("a page that is turned off must not start anything",
                shadowOf(mActivity).getNextStartedActivity());
    }

    @Test
    public void theOneVideoQuestionTheWiringAsksIsFalseWithNoPlayer() {
        // The parse gate and the dispatch both ask this, so a paused-by-the-sheet video is still
        // "open" and "pause" never comes back as a search.
        assertFalse(CooperVoiceActions.videoOpen(mActivity));
    }

    @Test
    public void theStaticAnswerTakesAReadingTheSheetAlreadyMade() {
        int[] letGo = {0};

        VoiceDispatch.Answer answer = CooperVoiceActions.answer(mActivity,
                banzema.productions.cooper.ui.voice.VoiceAsk.of(
                        banzema.productions.cooper.ui.voice.VoiceCommand.SHOW_PLAYER), () -> letGo[0]++);

        assertTrue("no player, so showing it cannot be done", answer.isCannot());
        assertEquals(0, letGo[0]);
    }

    @Test
    public void withNoVideoOpenEveryPlaybackCommandSaysItCannot() {
        assertFalse(mActions.videoOpen());
        assertFalse(mActions.playing());
        assertFalse(mActions.pause());
        assertFalse(mActions.resume());
        assertFalse(mActions.next());
        assertFalse(mActions.previous());
        assertFalse(mActions.stop());
        assertFalse(mActions.skip(30));
        assertFalse(mActions.download());
        assertFalse(mActions.subscribe());
        assertFalse(mActions.like());
        assertFalse(mActions.repeat());
        assertFalse(mActions.shuffle());
        assertFalse(mActions.showPlayer());

        assertNull("a command with nothing to control must not open a screen",
                shadowOf(mActivity).getNextStartedActivity());
    }

    @Test
    public void aPageThatIsTurnedOffComesBackAsCannotAndLetsNothingGo() {
        int[] letGo = {0};
        mActivity.getSharedPreferences("orvitube_shorts", android.content.Context.MODE_PRIVATE)
                .edit().putBoolean("off", true).commit();

        VoiceDispatch.Answer answer = CooperVoiceActions.answer(mActivity, "open shorts", "en-US", () -> letGo[0]++);

        assertTrue(answer.isCannot());
        assertFalse(answer.isActed());
        assertEquals("a refused command must not let the held video go", 0, letGo[0]);
    }
}
