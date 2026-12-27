package banzema.productions.cooper.search;

import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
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

import java.io.File;
import java.io.FileOutputStream;

import banzema.productions.cooper.ui.search.VoiceSheet;

/**
 * COOPER(voice): the visual pass. Renders the real sheet with real pixels (Robolectric's native
 * graphics) in light, dark, landscape and Arabic RTL, and writes the PNGs to
 * {@code build/reports/voice-sheet/}. Not an assertion suite: it exists so the look can be looked
 * at. {@link VoiceSheetTest} is the one that fails when the behaviour breaks.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class VoiceSheetShotsTest {

    private ActivityController<Activity> mController;
    private Activity mActivity;
    private VoiceSheetTest.FakeEar mEar;
    private VoiceSheetTest.FakePlayback mPlayback;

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
        mController.pause().stop().destroy();
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    public void light() throws Exception {
        shot("voice-sheet-light");
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    public void dark() throws Exception {
        shot("voice-sheet-dark");
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    public void landscape() throws Exception {
        shot("voice-sheet-landscape");
    }

    @Test
    @Config(qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
    public void arabicRightToLeft() throws Exception {
        shot("voice-sheet-ar-rtl");
    }

    /** Draws the sheet over the page it sits on, at the bottom, as the phone would show it. */
    private void shot(@NonNull String name) throws Exception {
        VoiceSheet sheet = VoiceSheet.open(mActivity, mEar, mPlayback, (said, language, resume) -> { });
        mEar.report.onWords(mActivity.getString(R.string.mobile_listen_sample_words));
        shadowOf(Looper.getMainLooper()).idle();

        View card = sheet.card();
        int width = mActivity.getResources().getDisplayMetrics().widthPixels;
        int height = mActivity.getResources().getDisplayMetrics().heightPixels;
        card.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST));
        card.layout(0, 0, width, card.getMeasuredHeight());

        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(ContextCompat.getColor(mActivity, R.color.mobile_color_surface));
        canvas.save();
        canvas.translate(0, height - card.getMeasuredHeight());
        card.draw(canvas);
        canvas.restore();

        File dir = new File("build/reports/voice-sheet");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File file = new File(dir, name + ".png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        sheet.dialog().dismiss();
        System.out.println("wrote " + file.getAbsolutePath() + " " + width + "x" + height
                + " card=" + card.getMeasuredHeight() + "px");
    }
}
