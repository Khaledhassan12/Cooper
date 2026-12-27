package banzema.productions.cooper.ui.search;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.color.MaterialColors;

import banzema.productions.cooper.ui.common.Haptics;
import banzema.productions.cooper.ui.common.SheetGlass;
import banzema.productions.cooper.ui.voice.VoiceDispatch;
import khaled.banzema.productions.cooper.R;

/**
 * COOPER(voice): the listening sheet - a dark glass card pinned to the bottom of the screen, the
 * heard words in a box that keeps its two lines, a microphone between bars that move with the
 * voice, and three example commands underneath. Tapping outside or Back closes it.
 *
 * <p>Ported from 1-play's {@code ui/voice/VoicePanel.kt} (github.com/xskysharma/1-play, GPL-3.0),
 * modified for Cooper: rewritten in Java on Views instead of Compose, on Cooper's glass, accent
 * and type; the words come from a {@link VoiceEar} so a test can feed them; and the video is held
 * through a {@link Playback} the caller supplies.</p>
 *
 * <p>The sheet owns nothing but the conversation: it hands the sentence back with a runnable that
 * lets the video go on, exactly as 1-play does, because only the caller's parser can say whether
 * the sentence was about playback ("pause" must not resume what it just paused).</p>
 */
public final class VoiceSheet {

    /** What the card is showing. */
    public enum State {
        /** Nothing heard yet: the invitation, or "try again" after silence. */
        IDLE,
        /** The microphone is open. */
        LISTENING,
        /** The sentence ended; the words are being settled. */
        THINKING,
        /** Nothing can be heard: no permission, no speech service, or the recogniser stopped. */
        FAILED,
        /** The sentence is in hand; the card closes. */
        DONE
    }

    /** Where the sheet's result goes. */
    public interface Listener {
        /**
         * The sheet has closed. {@code said} is the sentence, or null when nothing was heard;
         * {@code language} is the tag the recogniser heard it in, for the parser; {@code resume}
         * lets the video go on and does nothing when nothing was held.
         */
        void onClosed(@Nullable String said, @NonNull String language, @NonNull Runnable resume);
    }

    /** The video the sheet holds while it listens (Cooper's mini player, by default). */
    public interface Playback {
        /**
         * Whether a video is playing, as the caller's player reports it - the sheet never decides
         * this itself. The wiring answers it from the app's live player
         * ({@code MiniPlayerBridge.getPlayer()}), because the parser only emits playback controls
         * while something really plays.
         */
        boolean isPlaying();

        /** Pauses if something is playing; true when it did, so the sheet knows it may resume. */
        boolean hold();

        void resume();
    }

    private static final int REQUEST_MICROPHONE = 0x0C01;
    /** The phone's own voice input ({@link IntentEar}); the caller forwards its result. */
    private static final int REQUEST_VOICE = 0x0C02;
    /** The sheet on screen, so the caller's onActivityResult reaches the right one. */
    @Nullable private static VoiceSheet sLive;

    private final Activity mActivity;
    private VoiceEar mEar;
    @Nullable private final Playback mPlayback;
    private final Listener mListener;
    private final BottomSheetDialog mDialog;
    private final View mCard;
    private final TextView mLabel;
    private final TextView mWords;
    private final VoiceOrb mOrb;
    private final ImageButton mMic;

    private State mState = State.IDLE;
    private String mHeard = "";
    private String mProblem = "";
    private boolean mMissed;
    private float mLevel;
    private final boolean mHeld;
    /** COOPER(voice-addition): how long the landed words are held before the card closes. */
    private static final long LAND_MS = 180;
    /** COOPER(voice-addition): 1-play's pressable: sink 0.97, tween(110) in, spring(0.55, 400) out, 90ms minimum. */
    private static final float PRESS_SINK = 0.97f;
    private static final long PRESS_IN_MS = 110;
    private static final long PRESS_MIN_MS = 90;
    private static final float PRESS_DAMPING = 0.55f;
    private static final float PRESS_STIFFNESS = 400f;
    private float mPress;
    private long mPressedAt;
    private ValueAnimator mPressAnimator;
    private boolean mAnswered;
    /** True between a sentence landing and the card closing: the addition the frames show. */
    private boolean mLanding;
    /** Set by {@link #answer(VoiceDispatch.Answer)} when the card stays up to say its verdict. */
    private boolean mRefused;
    /** True when the card is up only to speak an answer: the sheet then lets the video go. */
    private boolean mOwnsHold;
    private boolean mResumed;

    private final Runnable mResume = new Runnable() {
        @Override
        public void run() {
            if (mHeld && !mResumed) {
                mResumed = true;
                if (mPlayback != null) {
                    mPlayback.resume();
                }
            }
        }
    };

    private final Application.ActivityLifecycleCallbacks mLife = new Application.ActivityLifecycleCallbacks() {
        @Override
        public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle state) {
        }

        @Override
        public void onActivityStarted(@NonNull Activity activity) {
        }

        @Override
        public void onActivityResumed(@NonNull Activity activity) {
        }

        @Override
        public void onActivityPaused(@NonNull Activity activity) {
            // The screen went to the background: the microphone must not stay open behind it.
            if (activity == mActivity) {
                close(null);
            }
        }

        @Override
        public void onActivityStopped(@NonNull Activity activity) {
        }

        @Override
        public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {
        }

        @Override
        public void onActivityDestroyed(@NonNull Activity activity) {
            if (activity == mActivity) {
                close(null);
            }
        }
    };

    private final VoiceEar.Report mEars = new VoiceEar.Report() {
        @Override
        public void onLevel(float level) {
            mLevel = level;
            if (mState == State.LISTENING) {
                mOrb.setLevel(level);
            }
        }

        @Override
        public void onWords(@NonNull String words) {
            if (mAnswered) {
                return;
            }
            mHeard = words;
            setState(State.LISTENING);
        }

        @Override
        public void onHeard(@NonNull String words) {
            if (mAnswered) {
                return;
            }
            mEar.release();
            mLevel = 0f;
            close(words);
        }

        @Override
        public void onNothing() {
            if (mAnswered) {
                return;
            }
            mHeard = "";
            mMissed = true;
            mLevel = 0f;
            setState(State.IDLE);
        }

        @Override
        public void onFailed(@NonNull String reason) {
            if (mAnswered) {
                return;
            }
            mHeard = "";
            mProblem = reason;
            mLevel = 0f;
            setState(State.FAILED);
        }
    };

    private VoiceSheet(@NonNull Activity activity, @NonNull VoiceEar ear, @Nullable Playback playback,
                       @NonNull Listener listener) {
        mActivity = activity;
        mEar = ear;
        mPlayback = playback;
        mListener = listener;

        mDialog = Haptics.watch(new BottomSheetDialog(activity));
        View content = LayoutInflater.from(activity).inflate(R.layout.sheet_mobile_voice, null);
        mCard = content;
        mDialog.setContentView(content);
        mDialog.setCanceledOnTouchOutside(true);
        BottomSheetBehavior<?> behavior = mDialog.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);

        mLabel = content.findViewById(R.id.voice_label);
        mWords = content.findViewById(R.id.voice_words);
        mOrb = content.findViewById(R.id.voice_orb);
        mMic = content.findViewById(R.id.voice_mic);

        mLabel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        mMic.setOnClickListener(v -> press());
        bindPress();
        mOrb.setAccent(MaterialColors.getColor(activity, R.attr.cooperAccent, 0xFFFF453A),
                MaterialColors.getColor(activity, R.attr.cooperAccentDeep, 0xFFD7372D));

        // Cooper's glass: the page behind is copied once and blurred under the card.
        mDialog.setOnShowListener(d -> {
            SheetGlass.frost(mDialog, true);
            arrive();
        });
        mDialog.setOnDismissListener(d -> {
            if (sLive == this) {
                sLive = null;
            }
            if (mOwnsHold) {
                mResume.run(); // the video the answer kept waiting; runs once, guarded
            }
            unlisten();
            if (!mAnswered) {
                close(null);
            }
            mEar.release();
        });

        sLive = this;
        // Otherwise the microphone hears the video.
        mHeld = playback != null && playback.hold();

        render();
    }

    /**
     * Opens the sheet: asks for the microphone if it is missing, holds the video, and starts
     * listening. {@code playback} may be null when nothing can be playing.
     */
    @NonNull
    public static VoiceSheet open(@NonNull Activity activity, @Nullable Playback playback,
                                  @NonNull Listener listener) {
        return open(activity, choose(activity), playback, listener);
    }

    /**
     * The best ear this phone has: the in-app recogniser (words as they arrive, a loudness level)
     * when Cooper may use the microphone and a speech service is there, otherwise the phone's own
     * voice input - the path Cooper's search box already uses on devices where the first is not.
     */
    @NonNull
    private static VoiceEar choose(@NonNull Activity activity) {
        // The in-app recogniser first, because it is the one that can show words as they arrive
        // and bars that follow the voice. It asks for the microphone itself; if that is refused the
        // sheet falls back to the phone's own voice input (see permissionAnswered).
        if (SpeechEar.available(activity)) {
            return new SpeechEar(activity);
        }
        return new IntentEar(activity, REQUEST_VOICE);
    }

    /**
     * The caller forwards its activity result here; true when the sheet took it. A phone whose
     * voice input answers with words needs nothing else.
     */
    public static boolean onActivityResult(int requestCode, int resultCode, @Nullable android.content.Intent data) {
        VoiceSheet sheet = sLive;
        if (sheet == null || requestCode != REQUEST_VOICE || !(sheet.mEar instanceof IntentEar)) {
            return false;
        }
        ((IntentEar) sheet.mEar).result(resultCode, data);
        return true;
    }

    /** Opens the sheet with the given ear (a test feeds its own). */
    @NonNull
    public static VoiceSheet open(@NonNull Activity activity, @NonNull VoiceEar ear,
                                  @Nullable Playback playback, @NonNull Listener listener) {
        VoiceSheet sheet = new VoiceSheet(activity, ear, playback, listener);
        sheet.shown();
        sheet.listen();
        sheet.mDialog.show();
        return sheet;
    }

    /** The ear this sheet listens with: the in-app recogniser, or the phone's own voice input. */
    @NonNull
    VoiceEar ear() {
        return mEar;
    }

    /** The card itself, for measuring and for the screenshots. */
    @NonNull
    public View card() {
        return mCard;
    }

    @NonNull
    public BottomSheetDialog dialog() {
        return mDialog;
    }

    @NonNull
    public State state() {
        return mState;
    }

    /** The words on the card: what was heard so far, or empty. */
    @NonNull
    public String words() {
        return mHeard;
    }

    /**
     * Shows a line in the words box and leaves the card open with "Speak again" on the microphone:
     * the sheet's way of answering a sentence it understood nothing of ("didn't catch that") or a
     * command this build does not have yet. The dispatcher says which words; the sheet says them.
     */
    public void showAnswer(@NonNull CharSequence line) {
        if (mAnswered) {
            return;
        }
        mHeard = "";
        mProblem = line.toString();
        mMissed = false;
        mLevel = 0f;
        mEar.release();
        setState(State.FAILED);
    }

    /**
     * COOPER(voice): what the dispatcher did with the sentence. Call it from inside
     * {@link Listener#onClosed} - that is the only moment the sheet is still up.
     *
     * <p>{@link VoiceDispatch.Answer#ACTED} closes the card as it always did. {@code CANNOT} and
     * {@code UNMATCHED} keep it up with the sheet's own line ("Cooper can't do that yet", "I
     * didn't catch a command") and "Speak again", because a refusal has to be readable and a
     * second attempt has to be possible. A card kept up this way still owns the video: when it
     * finally closes, the sheet lets it go, exactly once.</p>
     */
    public void answer(@NonNull VoiceDispatch.Answer outcome) {
        if (outcome == VoiceDispatch.Answer.ACTED) {
            return; // nothing to say: the close already on its way stands
        }
        mRefused = true;
        mOwnsHold = true;
        mHeard = "";
        mProblem = mActivity.getString(outcome == VoiceDispatch.Answer.CANNOT
                ? R.string.mobile_listen_cannot
                : R.string.mobile_listen_unmatched);
        mMissed = false;
        mLevel = 0f;
        mLanding = false;
        mEar.release();
        setState(State.FAILED);
        fadeWords();
        // The card stays up to be read and tried again: the next sentence is a fresh round.
        mAnswered = false;
    }

    /** Forward the activity's permission answer here (the wiring piece does this). */
    public void permissionAnswered(boolean granted) {
        if (mAnswered) {
            return;
        }
        if (granted) {
            listen();
        } else {
            // Refused: the phone's own voice input still works without the permission, and its
            // recogniser app owns the microphone.
            mEar.release();
            mEar = new IntentEar(mActivity, REQUEST_VOICE);
            listen();
        }
    }

    /** Opens the microphone, or says why it cannot be opened. */
    private void listen() {
        // Only the in-app recogniser needs the microphone; the phone's own voice input owns it.
        if (mEar instanceof SpeechEar && !mayUseMicrophone()) {
            mProblem = mActivity.getString(R.string.mobile_listen_allow);
            setState(State.FAILED);
            try {
                mActivity.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},
                        REQUEST_MICROPHONE);
            } catch (RuntimeException ignored) {
                // The activity is gone: the message on the card is the whole answer.
            }
            return;
        }
        if (!mEar.available()) {
            mProblem = mActivity.getString(R.string.mobile_listen_no_service);
            setState(State.FAILED);
            return;
        }
        mHeard = "";
        mMissed = false;
        mProblem = "";
        mLevel = 0f;
        setState(State.LISTENING);
        mEar.start(mEars);
    }

    private boolean mayUseMicrophone() {
        return ContextCompat.checkSelfPermission(mActivity, android.Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** The microphone: done when it is listening, otherwise speak again. */
    private void press() {
        if (mState == State.LISTENING) {
            mEar.stop();
            setState(State.THINKING);
            return;
        }
        if (mState == State.THINKING || mState == State.DONE) {
            return;
        }
        listen();
    }

    private void close(@Nullable String said) {
        if (mAnswered) {
            return;
        }
        mAnswered = true;
        final String tag = mEar.language();
        if (said != null) {
            mHeard = said;
            mState = State.DONE;
            render();
            // COOPER(voice-addition): a sentence lands and is held for a moment; a dismissal does not.
            land();
            final String saidWords = said;
            mDialog.getWindow().getDecorView().postDelayed(() -> {
                mLanding = false;
                mRefused = false;
                mListener.onClosed(saidWords, tag, mResume);
                // A dispatcher that cannot do it says so from inside onClosed, and the card stays
                // up for the answer instead of vanishing as if the sentence had worked.
                if (!mRefused && mDialog.isShowing()) {
                    mDialog.dismiss();
                }
            }, LAND_MS);
            return;
        }
        mListener.onClosed(null, tag, mResume);
        if (mDialog.isShowing()) {
            mDialog.dismiss();
        }
    }

    private void setState(State state) {
        mState = state;
        render();
    }

    private void render() {
        mLabel.setText(mState == State.LISTENING ? R.string.mobile_listen_label_listening
                : mState == State.THINKING || mState == State.DONE ? R.string.mobile_listen_label_thinking
                : R.string.mobile_listen_label_idle);

        boolean blank = TextUtils.isEmpty(mHeard);
        CharSequence body;
        if (!blank) {
            body = mHeard;
        } else if (mState == State.FAILED) {
            body = mProblem;
            fadeWords();
        } else if (mMissed) {
            body = mActivity.getString(R.string.mobile_listen_retry);
            fadeWords();
        } else {
            body = mActivity.getString(R.string.mobile_listen_hint);
        }
        boolean problem = mState == State.FAILED;
        // The same two lines whether it is empty or full, so the card never changes height.
        mWords.setText(body);
        mWords.setTextSize(TypedValue.COMPLEX_UNIT_SP, problem ? 16 : 23);
        mWords.setMaxLines(problem ? 3 : 2);
        mWords.setTextColor(blank
                ? ContextCompat.getColor(mActivity, R.color.mobile_color_on_surface_secondary)
                : ContextCompat.getColor(mActivity, R.color.mobile_color_on_surface));
        mWords.setTypeface(null, blank ? android.graphics.Typeface.NORMAL : android.graphics.Typeface.BOLD);

        // The bars keep moving through DONE: the sentence has landed but the card is still up.
        boolean live = mState == State.LISTENING || mState == State.THINKING || mState == State.DONE;
        mOrb.setThinking(mState == State.THINKING);
        mOrb.setLive(live);
        mOrb.setLevel(mState == State.LISTENING ? mLevel : 0f);

        mMic.setImageResource(mState == State.THINKING || mState == State.DONE
                ? R.drawable.ic_mobile_check : R.drawable.ic_mobile_mic);
        mMic.setContentDescription(mActivity.getString(mState == State.LISTENING
                ? R.string.mobile_listen_done_speaking : R.string.mobile_listen_speak_again));
        mMic.setEnabled(mState != State.DONE);
    }

    /**
     * 1-play's {@code pressable}: the microphone sinks to 0.97 while a finger is down, a soft
     * highlight comes up behind it, and both spring back on release. A quick tap is held for
     * 90ms so it is seen. Copied from {@code ui/components/Motion.kt} in 1-play.
     */
    private void bindPress() {
        mMic.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    mPressedAt = SystemClock.uptimeMillis();
                    animatePress(1f, PRESS_IN_MS);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    long held = SystemClock.uptimeMillis() - mPressedAt;
                    long wait = held < PRESS_MIN_MS ? PRESS_MIN_MS - held : 0;
                    view.postDelayed(() -> animatePress(0f, 0), wait);
                    break;
                default:
                    break;
            }
            return false; // the click and the ripple still happen
        });
    }

    private void animatePress(float target, long tweenMs) {
        if (mPressAnimator != null) {
            mPressAnimator.cancel();
        }
        final float from = mPress;
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        if (tweenMs > 0) {
            // Compose's tween(110) eases fast out, slow in.
            animator.setDuration(tweenMs);
            animator.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f));
            animator.addUpdateListener(a -> setPress(from + (target - from) * a.getAnimatedFraction()));
        } else {
            // spring(dampingRatio = 0.55f, stiffness = 400f), integrated over the frame time.
            final float[] state = {from, 0f};
            final long[] last = {0};
            animator.setDuration(420);
            animator.addUpdateListener(a -> {
                long now = SystemClock.uptimeMillis();
                if (last[0] != 0) {
                    float dt = Math.min(0.05f, (now - last[0]) / 1000f);
                    float omega = (float) Math.sqrt(PRESS_STIFFNESS);
                    float damping = 2 * PRESS_DAMPING * omega;
                    float accel = -PRESS_STIFFNESS * (state[0] - target) - damping * state[1];
                    state[1] += accel * dt;
                    state[0] += state[1] * dt;
                    setPress(state[0]);
                }
                last[0] = now;
            });
        }
        mPressAnimator = animator;
        animator.start();
    }

    private void setPress(float press) {
        mPress = Math.max(0f, Math.min(1f, press));
        float scale = 1f - (1f - PRESS_SINK) * mPress;
        mMic.setScaleX(scale);
        mMic.setScaleY(scale);
        mOrb.setPressed(mPress);
    }

    /**
     * COOPER(voice-addition): the sentence lands - the words box swells by 2% and settles, and the
     * microphone's check pops in. Cheap: two short animations, nothing runs afterwards.
     */
    /** True from the moment a sentence lands until the card closes: the hold the additions add. */
    public boolean landing() {
        return mLanding;
    }

    private void land() {
        mLanding = true;
        ObjectAnimator up = ObjectAnimator.ofFloat(mWords, "scaleX", 1f, 1.02f);
        ObjectAnimator upY = ObjectAnimator.ofFloat(mWords, "scaleY", 1f, 1.02f);
        ObjectAnimator down = ObjectAnimator.ofFloat(mWords, "scaleX", 1.02f, 1f);
        ObjectAnimator downY = ObjectAnimator.ofFloat(mWords, "scaleY", 1.02f, 1f);
        up.setDuration(90); upY.setDuration(90); down.setDuration(90); downY.setDuration(90);
        down.setStartDelay(90); downY.setStartDelay(90);
        AnimatorSet set = new AnimatorSet();
        set.playTogether(up, upY, down, downY);
        set.start();
        mMic.setScaleX(0.85f);
        mMic.setScaleY(0.85f);
        mMic.animate().scaleX(1f).scaleY(1f).setDuration(220)
                .setInterpolator(new OvershootInterpolator(1.4f)).start();
    }

    /**
     * COOPER(voice-addition): a line that arrives without a sentence - "didn't catch that", or the
     * dispatcher's answer - fades in instead of appearing, so the card reads as answering.
     */
    private void fadeWords() {
        mWords.setAlpha(0f);
        mWords.animate().alpha(1f).setDuration(200).start();
    }

    /** COOPER(voice-addition): the card's content arrives rather than blinking into place. */
    private void arrive() {
        View[] parts = {mLabel, mWords, mCard.findViewById(R.id.voice_orb), mMic};
        for (int i = 0; i < parts.length; i++) {
            parts[i].setAlpha(0f);
            parts[i].animate().alpha(1f).setDuration(160).setStartDelay(40L * i).start();
        }
    }

    private void unlisten() {
        try {
            mActivity.getApplication().unregisterActivityLifecycleCallbacks(mLife);
        } catch (RuntimeException ignored) {
            // Never registered.
        }
    }

    /** One sheet per activity: the callback is registered while it shows. */
    void shown() {
        mActivity.getApplication().registerActivityLifecycleCallbacks(mLife);
    }
}
