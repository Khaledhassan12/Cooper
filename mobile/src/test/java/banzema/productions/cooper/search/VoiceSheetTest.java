package banzema.productions.cooper.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;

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
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.LooperMode;

import java.util.ArrayList;
import java.util.List;

import banzema.productions.cooper.ui.search.VoiceEar;
import banzema.productions.cooper.ui.search.VoiceSheet;
import banzema.productions.cooper.ui.voice.VoiceDispatch;

/**
 * COOPER(voice): the listening sheet without a microphone. A {@link FakeEar} feeds the words, so
 * every state and every close is a real render of the real sheet.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
// Real text layout: the card's height is only meaningful with real glyphs.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class VoiceSheetTest {

    private ActivityController<Activity> mController;
    private Activity mActivity;
    private FakeEar mEar;
    private FakePlayback mPlayback;
    private VoiceSheet mSheet;
    private final List<String> mClosed = new ArrayList<>();
    private Runnable mResume;
    private String mLanguage;

    @Before
    public void setUp() {
        mController = Robolectric.buildActivity(Activity.class).setup();
        mActivity = mController.get();
        mActivity.setTheme(R.style.Theme_Cooper);
        mEar = new FakeEar();
        mPlayback = new FakePlayback();
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.RECORD_AUDIO);
    }

    @After
    public void tearDown() {
        if (mSheet != null && mSheet.dialog().isShowing()) {
            mSheet.dialog().dismiss();
        }
        mController.pause().stop().destroy();
    }

    private void open() {
        mSheet = VoiceSheet.open(mActivity, mEar, mPlayback, (said, language, resume) -> {
            mClosed.add(said);
            mLanguage = language;
            mResume = resume;
        });
        shadowOf(Looper.getMainLooper()).idle();
    }

    private TextView label() {
        return mSheet.dialog().findViewById(R.id.voice_label);
    }

    private TextView words() {
        return mSheet.dialog().findViewById(R.id.voice_words);
    }

    @Test
    public void opensListeningWithTheMicrophoneOpen() {
        open();
        assertTrue(mSheet.dialog().isShowing());
        assertEquals(VoiceSheet.State.LISTENING, mSheet.state());
        assertEquals(1, mEar.started);
        assertEquals(mActivity.getString(R.string.mobile_listen_label_listening), label().getText().toString());
        assertEquals(mActivity.getString(R.string.mobile_listen_done_speaking),
                mSheet.dialog().findViewById(R.id.voice_mic).getContentDescription().toString());
        assertTrue(mClosed.isEmpty());
        assertEquals("the sentence's language comes from the ear", "en", mEar.language());
    }

    @Test
    public void asksForTheMicrophoneWhenItIsDenied() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.RECORD_AUDIO);
        // The in-app recogniser is the ear that needs the microphone; opened with it directly.
        mSheet = VoiceSheet.open(mActivity, new banzema.productions.cooper.ui.search.SpeechEar(mActivity),
                mPlayback, (said, language, resume) -> {
                    mClosed.add(said);
                    mLanguage = language;
                    mResume = resume;
                });
        shadowOf(Looper.getMainLooper()).idle();
        assertNotNull("the sheet must ask for the microphone",
                shadowOf(mActivity).getLastRequestedPermission());
        assertTrue(containsMicrophone(
                shadowOf(mActivity).getLastRequestedPermission().requestedPermissions));
        assertEquals(VoiceSheet.State.FAILED, mSheet.state());
        assertEquals(0, mEar.started);
        assertEquals(mActivity.getString(R.string.mobile_listen_allow), words().getText().toString());
    }

    private static boolean containsMicrophone(String[] permissions) {
        for (String permission : permissions) {
            if (Manifest.permission.RECORD_AUDIO.equals(permission)) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void showsTheWordsAsTheyArrive() {
        open();
        mEar.report.onWords("play lo-fi");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("play lo-fi", words().getText().toString());
        assertEquals(VoiceSheet.State.LISTENING, mSheet.state());
        mEar.report.onWords("play lo-fi music");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("play lo-fi music", words().getText().toString());
    }

    @Test
    public void theCardKeepsItsHeightAsTheWordsGrow() {
        open();
        int empty = measureCard();
        mEar.report.onWords("play");
        shadowOf(Looper.getMainLooper()).idle();
        int oneWord = measureCard();
        mEar.report.onWords("play that lo-fi music mix from the other night, the long one");
        shadowOf(Looper.getMainLooper()).idle();
        int manyWords = measureCard();
        assertEquals("one word must not shrink the card", empty, oneWord);
        assertEquals("two lines must not grow the card", empty, manyWords);
    }

    private int measureCard() {
        View card = mSheet.card();
        int width = mActivity.getResources().getDisplayMetrics().widthPixels;
        // Without this the second measure of the same specs answers with the first one's height.
        card.forceLayout();
        card.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        card.layout(0, 0, card.getMeasuredWidth(), card.getMeasuredHeight());
        return card.getMeasuredHeight();
    }

    @Test
    public void pressingTheMicrophoneWhileListeningSettlesTheSentence() {
        open();
        mSheet.dialog().findViewById(R.id.voice_mic).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, mEar.stopped);
        assertEquals(VoiceSheet.State.THINKING, mSheet.state());
    }

    @Test
    public void backClosesItAndHandsOverTheResume() {
        open();
        mSheet.dialog().onBackPressed();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(mSheet.dialog().isShowing());
        assertEquals(1, mClosed.size());
        assertNull(mClosed.get(0));
        assertNotNull(mResume);
        assertEquals("the sheet never resumes on its own", 0, mPlayback.resumed);
        mResume.run();
        assertEquals(1, mPlayback.resumed);
    }

    @Test
    public void tappingOutsideClosesIt() {
        open();
        // An outside tap is the window's cancel-on-touch-outside; the tap itself lands there.
        assertTrue("the sheet must be dismissible by a tap beside it",
                shadowOf(mSheet.dialog()).isCancelableOnTouchOutside());
        mSheet.dialog().cancel();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(mSheet.dialog().isShowing());
        assertEquals(1, mClosed.size());
        assertNull(mClosed.get(0));
    }

    @Test
    public void aSentenceAboutPlaybackIsHandedOverWithoutResuming() {
        open();
        mEar.report.onHeard("pause");
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(mSheet.dialog().isShowing());
        assertEquals("pause", mClosed.get(0));
        assertEquals("en", mLanguage);
        assertEquals(VoiceSheet.State.DONE, mSheet.state());
        assertEquals("pause must not resume what it paused", 0, mPlayback.resumed);
        mResume.run();
        assertEquals(1, mPlayback.resumed);
    }

    /** The approved addition: the words land with a small swell while the card holds. */
    @Test
    public void theWordsLandAndAreHeld() {
        open();
        mEar.report.onHeard("play lo-fi music");
        // Read before the looper runs: the landing starts in the same call that hears the sentence.
        assertTrue("the sentence must land, not just close the card", mSheet.landing());
        assertTrue("and the card must still be up for it", mSheet.dialog().isShowing());
        assertEquals("the sentence is the one held", "play lo-fi music", words().getText().toString());
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse("then it goes", mSheet.dialog().isShowing());
        assertEquals("with the sentence it held", "play lo-fi music", mClosed.get(0));
    }

    @Test
    public void holdsTheVideoWhileItListens() {
        open();
        assertEquals(1, mPlayback.held);
        assertEquals("the video is paused while the microphone is open", 1, mPlayback.paused);
    }

    @Test
    public void closesWhenTheScreenGoesToTheBackground() {
        open();
        mController.pause();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(mSheet.dialog().isShowing());
        assertEquals(1, mClosed.size());
        assertNull(mClosed.get(0));
    }

    /** 1-play's pressable: sink to 0.97 with tween(110) in, spring back within 420ms. */
    @Test
    public void theMicrophoneSinksAndSpringsBack() {
        open();
        View mic = mSheet.dialog().findViewById(R.id.voice_mic);
        long down = android.os.SystemClock.uptimeMillis();
        mic.dispatchTouchEvent(android.view.MotionEvent.obtain(down, down,
                android.view.MotionEvent.ACTION_DOWN, 1f, 1f, 0));
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(110));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("the microphone must sink to 0.97 within 110ms", 0.97f, mic.getScaleX(), 0.005f);

        long up = android.os.SystemClock.uptimeMillis();
        mic.dispatchTouchEvent(android.view.MotionEvent.obtain(down, up,
                android.view.MotionEvent.ACTION_UP, 1f, 1f, 0));
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(420));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("and spring back to full size", 1f, mic.getScaleX(), 0.01f);
    }

    /** The dispatcher's line ("cannot do that", "didn't catch that") is shown in the sheet's own card. */
    @Test
    public void showAnswerKeepsTheCardOpenWithSpeakAgain() {
        open();
        mSheet.showAnswer(mActivity.getString(R.string.mobile_listen_cannot));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("the card stays open for the answer", mSheet.dialog().isShowing());
        assertEquals(mActivity.getString(R.string.mobile_listen_cannot), words().getText().toString());
        assertEquals(mActivity.getString(R.string.mobile_listen_speak_again),
                mSheet.dialog().findViewById(R.id.voice_mic).getContentDescription().toString());
        assertTrue("an answer is not a close", mClosed.isEmpty());
    }

    /**
     * The honest moment: a sentence Cooper cannot do must be answered on the card, not watched
     * vanishing as if it worked. The dispatcher refuses from inside onClosed.
     */
    @Test
    public void aCannotSentenceIsAnsweredAndCanBeTriedAgain() {
        mSheet = VoiceSheet.open(mActivity, mEar, mPlayback, (said, language, resume) -> {
            mClosed.add(said);
            mLanguage = language;
            mResume = resume;
            mSheet.answer(VoiceDispatch.Answer.CANNOT);
        });
        shadowOf(Looper.getMainLooper()).idle();

        mEar.report.onHeard("do a barrel roll");
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("the card must stay up to say it cannot", mSheet.dialog().isShowing());
        assertEquals(mActivity.getString(R.string.mobile_listen_cannot), words().getText().toString());
        assertEquals("the sentence was handed over once", "do a barrel roll", mClosed.get(0));
        assertEquals("and the microphone offers another go",
                mActivity.getString(R.string.mobile_listen_speak_again),
                mSheet.dialog().findViewById(R.id.voice_mic).getContentDescription().toString());
        assertEquals("the video is still held while the answer is read", 0, mPlayback.resumed);

        // A second attempt: the refusal must not leave a dead microphone behind.
        mSheet.dialog().findViewById(R.id.voice_mic).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("the refusal must not kill the microphone", 2, mEar.started);
        assertEquals(VoiceSheet.State.LISTENING, mSheet.state());

        mSheet.dialog().onBackPressed();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse("then the card goes", mSheet.dialog().isShowing());
        assertEquals("letting the video go, exactly once", 1, mPlayback.resumed);
    }

    /** The other refusal: the words were not a command at all, said on the card the same way. */
    @Test
    public void anUnmatchedSentenceSaysSoAndCanBeTriedAgain() {
        mSheet = VoiceSheet.open(mActivity, mEar, mPlayback, (said, language, resume) -> {
            mClosed.add(said);
            mResume = resume;
            mSheet.answer(VoiceDispatch.Answer.UNMATCHED);
        });
        shadowOf(Looper.getMainLooper()).idle();

        mEar.report.onHeard("nice weather today");
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("the card stays up", mSheet.dialog().isShowing());
        assertEquals(mActivity.getString(R.string.mobile_listen_unmatched),
                words().getText().toString());
        assertEquals("the video is still held while it is read", 0, mPlayback.resumed);

        mSheet.dialog().findViewById(R.id.voice_mic).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("the microphone asks again", 2, mEar.started);

        mSheet.dialog().onBackPressed();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("and the video goes once the card does", 1, mPlayback.resumed);
    }

    /** ACTED: nothing to say, so the card closes and hands the video back as it always did. */
    @Test
    public void anActedSentenceClosesTheCard() {
        mSheet = VoiceSheet.open(mActivity, mEar, mPlayback, (said, language, resume) -> {
            mClosed.add(said);
            mResume = resume;
            mSheet.answer(VoiceDispatch.Answer.ACTED);
        });
        shadowOf(Looper.getMainLooper()).idle();

        mEar.report.onHeard("play lo-fi music");
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse("acted: the card goes", mSheet.dialog().isShowing());
        assertNotNull("and the resume goes to the caller", mResume);
        assertEquals("the sheet does not run it: after ACTED the dispatcher owns the video",
                0, mPlayback.resumed);
    }

    @Test
    public void silenceShowsTryAgainAndKeepsTheCard() {
        open();
        mEar.report.onNothing();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(VoiceSheet.State.IDLE, mSheet.state());
        assertEquals(mActivity.getString(R.string.mobile_listen_retry), words().getText().toString());
        assertTrue(mSheet.dialog().isShowing());
    }

    @Test
    public void aFailureIsShownWithItsReasonAndTheMicrophoneAsksAgain() {
        open();
        mEar.report.onFailed("The speech service stopped.");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(VoiceSheet.State.FAILED, mSheet.state());
        assertEquals("The speech service stopped.", words().getText().toString());
        assertEquals(mActivity.getString(R.string.mobile_listen_speak_again),
                mSheet.dialog().findViewById(R.id.voice_mic).getContentDescription().toString());
        mSheet.dialog().findViewById(R.id.voice_mic).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2, mEar.started);
        assertEquals(VoiceSheet.State.LISTENING, mSheet.state());
    }

    /** Feeds the sheet words without a microphone. */
    static final class FakeEar implements VoiceEar {
        Report report;
        int started;
        int stopped;
        int released;

        @Override
        public void start(@NonNull Report report) {
            this.report = report;
            started++;
        }

        @Override
        public void stop() {
            stopped++;
        }

        @Override
        public void release() {
            released++;
        }

        @Override
        public boolean available() {
            return true;
        }

        @NonNull
        @Override
        public String language() {
            return "en";
        }
    }

    /** Stands in for the video. */
    static final class FakePlayback implements VoiceSheet.Playback {
        boolean playing = true;
        int held;
        int paused;
        int resumed;

        @Override
        public boolean isPlaying() {
            return playing;
        }

        @Override
        public boolean hold() {
            held++;
            if (playing) {
                paused++;
            }
            return playing;
        }

        @Override
        public void resume() {
            resumed++;
        }
    }
}
