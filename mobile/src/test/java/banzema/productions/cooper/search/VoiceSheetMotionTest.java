package banzema.productions.cooper.search;

import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import khaled.banzema.productions.cooper.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowSystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;

import banzema.productions.cooper.ui.search.VoiceSheet;

/**
 * COOPER(voice): the motion, as real frames. Each test steps the real sheet one frame at a time
 * on Robolectric's clock and writes the frames to {@code build/reports/voice-motion/}; the GIFs
 * in the report are those frames stitched together. This is the proof that the sheet moves, and
 * how: a claim that it matches 1-play is not proof.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class VoiceSheetMotionTest {

    private static final int FRAME_MS = 33; // ~30fps, enough to read the motion

    private ActivityController<Activity> mController;
    private Activity mActivity;
    private VoiceSheetTest.FakeEar mEar;
    private VoiceSheetTest.FakePlayback mPlayback;
    private VoiceSheet mSheet;

    @Before
    public void setUp() {
        mController = Robolectric.buildActivity(Activity.class).setup();
        mActivity = mController.get();
        mActivity.setTheme(R.style.Theme_Cooper);
        mEar = new VoiceSheetTest.FakeEar();
        mPlayback = new VoiceSheetTest.FakePlayback();
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
    }

    @After
    public void tearDown() {
        if (mSheet != null && mSheet.dialog().isShowing()) {
            mSheet.dialog().dismiss();
        }
        mController.pause().stop().destroy();
    }

    private void open() {
        mSheet = VoiceSheet.open(mActivity, mEar, mPlayback, (said, language, resume) -> { });
        shadowOf(Looper.getMainLooper()).idle();
    }

    /** The loudness spring following a voice that rises and falls, with the breathing glow. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    public void listening() throws Exception {
        open();
        for (int i = 0; i < 36; i++) {
            // A voice: loud in the middle of the sentence, quiet at its ends.
            float level = (float) Math.max(0, Math.sin(i / 36.0 * Math.PI));
            mEar.report.onLevel(level);
            frame("listening", i);
        }
    }

    /** The sentence ends: the bars wave on their own while the words are settled. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    public void thinking() throws Exception {
        open();
        mEar.report.onWords("play lo-fi");
        mSheet.dialog().findViewById(R.id.voice_mic).performClick(); // done speaking -> THINKING
        for (int i = 0; i < 24; i++) {
            frame("thinking", i);
        }
    }

    /** The microphone's press: sink to 0.97, the highlight behind it, and the spring back. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    public void press() throws Exception {
        open();
        View mic = mSheet.dialog().findViewById(R.id.voice_mic);
        long down = android.os.SystemClock.uptimeMillis();
        mic.dispatchTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, 1f, 1f, 0));
        for (int i = 0; i < 4; i++) {
            frame("press", i);
        }
        long up = android.os.SystemClock.uptimeMillis();
        mic.dispatchTouchEvent(MotionEvent.obtain(down, up, MotionEvent.ACTION_UP, 1f, 1f, 0));
        for (int i = 4; i < 16; i++) {
            frame("press", i);
        }
    }

    /** ADDITION: the card's content arrives rather than blinking into place. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    public void additionArrival() throws Exception {
        open();
        for (int i = 0; i < 10; i++) {
            frame("addition-arrival", i);
        }
    }

    /** ADDITION: the sentence lands - the words swell, the check pops in, then the card goes. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    public void additionWordsLanding() throws Exception {
        open();
        mEar.report.onWords("play lo-fi music");
        frame("addition-landing", 0);
        mEar.report.onHeard("play lo-fi music");
        for (int i = 1; i < 10; i++) {
            frame("addition-landing", i);
        }
    }

    /** ADDITION: silence settles - the bars fall to a flat line and the retry hint fades in. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    public void additionSilence() throws Exception {
        open();
        mEar.report.onLevel(0.8f);
        for (int i = 0; i < 3; i++) {
            frame("addition-silence", i);
        }
        mEar.report.onNothing();
        for (int i = 3; i < 12; i++) {
            frame("addition-silence", i);
        }
    }

    /** One frame: advance the clock, let the posted work run, then draw the card as the phone would. */
    private void frame(@NonNull String name, int index) throws Exception {
        ShadowSystemClock.advanceBy(Duration.ofMillis(FRAME_MS));
        shadowOf(Looper.getMainLooper()).idle();

        View card = mSheet.card();
        int width = mActivity.getResources().getDisplayMetrics().widthPixels;
        int height = mActivity.getResources().getDisplayMetrics().heightPixels;
        card.forceLayout();
        card.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        card.layout(0, 0, width, card.getMeasuredHeight());

        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(ContextCompat.getColor(mActivity, R.color.mobile_color_surface));
        canvas.save();
        canvas.translate(0, height - card.getMeasuredHeight());
        card.draw(canvas);
        canvas.restore();

        File dir = new File("build/reports/voice-motion/" + name);
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, String.format("frame-%02d.png", index)))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
