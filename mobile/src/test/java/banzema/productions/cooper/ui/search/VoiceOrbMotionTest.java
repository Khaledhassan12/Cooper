package banzema.productions.cooper.ui.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;

import khaled.banzema.productions.cooper.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;

/**
 * COOPER(voice): the orb's motion as numbers, not as a picture. Each check is written against
 * 1-play's own constants, so removing the spring, the breath or the bar shape turns it red.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class VoiceOrbMotionTest {

    private static final int FRAME_MS = 33;

    private Activity mActivity;
    private VoiceOrb mOrb;

    @Before
    public void setUp() {
        mActivity = Robolectric.buildActivity(Activity.class).setup().get();
        mActivity.setTheme(R.style.Theme_Cooper);
        mOrb = new VoiceOrb(mActivity);
        mOrb.setLive(true);
    }

    private void frames(int count) {
        for (int i = 0; i < count; i++) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(FRAME_MS));
            mOrb.advance();
        }
    }

    /** 1-play: animateFloatAsState(level, spring(dampingRatio = 0.7f, stiffness = 420f)). */
    @Test
    public void theBarsFollowTheVoiceThroughASpring() {
        mOrb.setLevel(1f);
        frames(2); // the first frame only starts the clock
        assertTrue("the bars must lag the microphone, not jump with it, was " + mOrb.level(),
                mOrb.level() < 0.9f);
        frames(20);
        assertEquals("the spring must close on the voice", 1f, mOrb.level(), 0.02f);
    }

    /** 1-play: radius 38dp + level x 9dp + 1.5dp x sin(t x 2pi / 2.4). */
    @Test
    public void theGlowBreathesOnTwoPointFourSeconds() {
        float dp = mActivity.getResources().getDisplayMetrics().density;
        mOrb.setLevel(0f);
        float quiet = mOrb.glowRadius(0.6);   // sin = 1: the top of the breath
        float exhaled = mOrb.glowRadius(1.8); // sin = -1: the bottom of it
        assertEquals("the breath must reach 38dp + 1.5dp", 39.5f * dp, quiet, 0.01f * dp);
        assertEquals("the breath must fall back to 38dp - 1.5dp", 36.5f * dp, exhaled, 0.01f * dp);
        assertTrue("the glow must move on its own", quiet - exhaled > 2.9f * dp);
    }

    /** 1-play: the glow grows with the voice too, by 9dp at full loudness. */
    @Test
    public void theGlowGrowsWithTheVoice() {
        float dp = mActivity.getResources().getDisplayMetrics().density;
        float quiet = mOrb.glowRadius(0.6);
        mOrb.setLevel(1f);
        frames(24);
        float loud = mOrb.glowRadius(0.6);
        // 9dp at full loudness; the spring's small overshoot is allowed for.
        assertTrue("full loudness must add about 9dp, was " + (loud - quiet) / dp + "dp",
                loud - quiet > 8 * dp && loud - quiet < 10.5f * dp);
    }

    /** 1-play's bars: 5dp + wave x fade x 62dp, so the first bar reaches the tallest. */
    @Test
    public void theBarsAreTallerNearTheMicrophone() {
        float dp = mActivity.getResources().getDisplayMetrics().density;
        mOrb.setLevel(1f);
        frames(24);
        float near = mOrb.barHeight(0, 0.4);
        float far = mOrb.barHeight(10, 0.4);
        assertTrue("the bar nearest the microphone must be the tallest", near > far);
        assertTrue("a bar must stay between its floor and its ceiling",
                near > 5 * dp && near < 5 * dp + 62 * dp);
    }
}
