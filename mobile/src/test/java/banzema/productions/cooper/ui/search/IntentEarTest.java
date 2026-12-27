package banzema.productions.cooper.ui.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.os.Looper;
import android.speech.RecognizerIntent;

import androidx.annotation.NonNull;

import khaled.banzema.productions.cooper.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowActivity;

import java.util.ArrayList;

/**
 * COOPER(voice): the phone's own voice input - the path Cooper's search box already uses - and the
 * language tag that goes with it. The tag is what the parser picks its word table from, so it is
 * checked here rather than assumed.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@LooperMode(LooperMode.Mode.PAUSED)
public class IntentEarTest {

    private Activity mActivity;
    private Recording mRecording;

    @Before
    public void setUp() {
        mActivity = Robolectric.buildActivity(Activity.class).setup().get();
        mActivity.setTheme(R.style.Theme_Cooper);
        mRecording = new Recording();
    }

    @Test
    public void theRecogniserIsAskedInTheAppsOwnLanguage() {
        IntentEar ear = new IntentEar(mActivity, 0x0C02);
        ear.start(mRecording);

        ShadowActivity.IntentForResult started = shadowOf(mActivity).getNextStartedActivityForResult();
        assertNotNull("the phone's voice input must be opened", started);
        Intent intent = started.intent;
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.getAction());

        String tag = intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE);
        assertNotNull("the recogniser must be told which language to listen for", tag);
        assertEquals("the tag must be the app's own, not left to the phone", IntentEar.appLanguage(mActivity), tag);
        assertEquals("and the same tag must reach the parser", tag, ear.language());
    }

    /** Both ears read one source, so the primary ear cannot parse the phone's language instead. */
    @Test
    public void bothEarsAskForTheAppsLanguage() {
        assertEquals(IntentEar.appLanguage(mActivity), new SpeechEar(mActivity).language());
    }

    @Test
    public void theWordsComeBackWithThatSameTag() {
        IntentEar ear = new IntentEar(mActivity, 0x0C02);
        ear.start(mRecording);
        String tag = ear.language();

        Intent answer = new Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS,
                new ArrayList<>(java.util.Collections.singletonList("شغّل موسيقى")));
        ear.result(Activity.RESULT_OK, answer);

        assertEquals("شغّل موسيقى", mRecording.heard);
        assertEquals("the sentence carries the language it was asked for", tag, ear.language());
    }

    @Test
    public void noAnswerIsNothingHeard() {
        IntentEar ear = new IntentEar(mActivity, 0x0C02);
        ear.start(mRecording);
        ear.result(Activity.RESULT_CANCELED, null);
        assertTrue(mRecording.nothing);
        assertEquals(null, mRecording.heard);
    }

    @Test
    public void aRefusedMicrophoneFallsBackToThePhonesVoiceInput() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.RECORD_AUDIO);
        // Opened with the in-app recogniser, which is the ear that asks for the microphone.
        VoiceSheet sheet = VoiceSheet.open(mActivity, new SpeechEar(mActivity), null,
                (said, language, resume) -> { });
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("it asks for the microphone first", sheet.ear() instanceof SpeechEar);
        sheet.permissionAnswered(false);
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("a refusal must fall back to the phone's own voice input, not dead-end",
                sheet.ear() instanceof IntentEar);
        sheet.dialog().dismiss();
    }

    static final class Recording implements VoiceEar.Report {
        String heard;
        boolean nothing;
        boolean failed;
        float level;
        String words = "";

        @Override
        public void onLevel(float level) {
            this.level = level;
        }

        @Override
        public void onWords(@NonNull String words) {
            this.words = words;
        }

        @Override
        public void onHeard(@NonNull String words) {
            this.heard = words;
        }

        @Override
        public void onNothing() {
            nothing = true;
        }

        @Override
        public void onFailed(@NonNull String reason) {
            failed = true;
        }
    }
}
