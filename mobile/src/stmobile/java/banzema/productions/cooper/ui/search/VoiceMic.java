/*
 * COOPER(voice wiring): the microphone, where he asked for it - above the Search lens in the bottom
 * bar, and fixed above the Search bubble when the bar folds into it - and the one place a sentence
 * leaves the sheet.
 *
 * <p>What this file owns: the button, its place, the sheet being opened, the two activity answers
 * coming back, and the read of a sentence through the signed seam before the dispatch sees it. What
 * it does not own: the sheet, the words of an answer (the sheet has its own strings), and whether a
 * command is acted on (the dispatch decides, and runs the video's runnable itself).</p>
 */
package banzema.productions.cooper.ui.search;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import banzema.productions.cooper.common.app.presenters.PlaybackPresenter;
import banzema.productions.cooper.ui.browse.MobileBrowseActivity;
import banzema.productions.cooper.ui.common.Glass;
import banzema.productions.cooper.ui.common.Motion;
import banzema.productions.cooper.ui.common.NavLens;
import banzema.productions.cooper.ui.voice.CooperVoiceActions;
import banzema.productions.cooper.ui.voice.VoiceAsk;
import banzema.productions.cooper.ui.voice.VoiceControls;
import banzema.productions.cooper.ui.voice.VoiceOverrides;
import banzema.productions.cooper.ui.voice.VoiceDispatch;
import banzema.productions.cooper.ui.voice.VoiceStore;
import banzema.productions.cooper.ui.voice.VoiceWords;
import khaled.banzema.productions.cooper.R;

import java.lang.ref.WeakReference;

/**
 * The way into the voice sheet: one small glass microphone above the Search lens, on every screen
 * that shows the bar (Browse, a channel, Search).
 *
 * <p>His placement, in his words: the microphone above the search lens icon, and when a scroll
 * folds the bar into the Search bubble in the corner, the microphone stays fixed above that bubble.
 * So it is one button in one place: over the lens column, above whatever that column holds at the
 * moment - the bar, the Search bubble, or the mini player card when it covers the corner. With the
 * Search item moved off the bar in Settings, the lens column is the top bar's search field, and the
 * mic sits under it rather than disappearing with no explanation.</p>
 *
 * <p>The sentence is read here, not by the sheet: {@link VoiceWords} against the table built from
 * what he stored ({@link VoiceStore}), and the reading goes to the dispatch. The dispatch says what
 * happened to it - acted, cannot, unmatched - and the sheet says the words for the last two.</p>
 */
public final class VoiceMic {

    private static final String TAG = "CooperVoice";

    /** The mic whose sheet is on screen, so the activity's answers reach the right one. */
    @Nullable
    private static WeakReference<VoiceMic> sShowing;

    private final Activity mActivity;
    private final View mMic;
    private final View mBar;
    private final BottomNavigationView mTabs;
    @Nullable
    private final View mSearchBubble;
    @Nullable
    private final View mMiniCard;
    @Nullable
    private final View mTopSearch;
    private final AppPlayback mPlayback;
    private final int mGap;
    private final int mMargin;

    @Nullable
    private VoiceSheet mSheet;

    /** Where the mic was last put, so a still frame does not touch the view again. */
    private boolean mShown;
    private int mAtX = Integer.MIN_VALUE;
    private int mAtY = Integer.MIN_VALUE;
    private int mWasX;
    private int mWasY;
    /** Set by {@link #anchor()}: the mic goes under the top bar's field, not over a lens. */
    private boolean mBelow;
    // Kept between frames: placing runs on every draw, so it allocates nothing.
    private final Rect mAnchor = new Rect();
    private final int[] mColumnAt = new int[2];
    private final int[] mCardAt = new int[2];
    private final int[] mLeftAt = new int[2];
    private final int[] mParentAt = new int[2];
    private final int[] mMicAt = new int[2];

    /**
     * Wires the microphone of one screen: the button, the bar it sits over, the Search bubble the
     * bar folds into, the mini card that may cover the corner, and the top bar's search field for
     * when Search is not on the bar.
     *
     * @return the wiring, or null when this screen's layout has no microphone
     */
    @Nullable
    public static VoiceMic attach(@NonNull Activity activity, @NonNull View bar,
                                  @NonNull BottomNavigationView tabs, @Nullable View searchBubble,
                                  @Nullable View miniCard, @IdRes int topSearch, int blurSource) {
        View mic = activity.findViewById(R.id.mobile_voice_mic);
        if (mic == null) {
            return null;
        }
        Glass.blur(mic, activity.findViewById(blurSource));
        return new VoiceMic(activity, mic, bar, tabs, searchBubble, miniCard,
                topSearch == 0 ? null : activity.findViewById(topSearch));
    }

    private VoiceMic(Activity activity, View mic, View bar, BottomNavigationView tabs,
                     @Nullable View searchBubble, @Nullable View miniCard, @Nullable View topSearch) {
        mActivity = activity;
        mMic = mic;
        mBar = bar;
        mTabs = tabs;
        mSearchBubble = searchBubble;
        mMiniCard = miniCard;
        mTopSearch = topSearch;
        mPlayback = new AppPlayback();
        float density = activity.getResources().getDisplayMetrics().density;
        mGap = Math.round(8 * density);
        mMargin = Math.round(12 * density);
        mMic.setOnClickListener(v -> {
            Motion.pop(v);
            open();
        });
        // The bar slides, folds and comes back, the card rides it, and the bubble is moved by its
        // own morph: none of that reports a layout, so the mic is placed before every draw.
        mMic.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                place();
                return true;
            }
        });
        // The sheet closes itself on a pause and hands the sentence over from a post on its own
        // dialog, which a view detached by a rotation never runs. If that happens the hold would
        // never be released, so the screen going away releases it here.
        activity.getApplication().registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityDestroyed(Activity destroyed) {
                if (destroyed != mActivity) {
                    return;
                }
                destroyed.getApplication().unregisterActivityLifecycleCallbacks(this);
                mSheet = null;
                VoiceMic showing = sShowing == null ? null : sShowing.get();
                if (showing == VoiceMic.this) {
                    sShowing = null;
                }
                mPlayback.resume();
            }

            @Override
            public void onActivityCreated(Activity a, Bundle state) {
            }

            @Override
            public void onActivityStarted(Activity a) {
            }

            @Override
            public void onActivityResumed(Activity a) {
            }

            @Override
            public void onActivityPaused(Activity a) {
            }

            @Override
            public void onActivityStopped(Activity a) {
            }

            @Override
            public void onActivitySaveInstanceState(Activity a, Bundle state) {
            }
        });
    }

    /** Opens the sheet, with the video held; the sentence comes back to {@link #onClosed}. */
    private void open() {
        if (mSheet != null || mActivity.isFinishing() || mActivity.isDestroyed()) {
            return;
        }
        sShowing = new WeakReference<VoiceMic>(this);
        mSheet = VoiceSheet.open(mActivity, mPlayback, new VoiceSheet.Listener() {
            @Override
            public void onClosed(@Nullable String said, @NonNull String language,
                                 @NonNull Runnable resume) {
                VoiceSheet closed = mSheet;
                mSheet = null;
                VoiceMic showing = sShowing == null ? null : sShowing.get();
                if (showing == VoiceMic.this) {
                    sShowing = null;
                }
                if (closed == null) {
                    resume.run(); // nothing to answer to: the video still goes on
                    return;
                }
                handOver(closed, said, language, resume);
            }
        });
    }

    /**
     * One sentence, read and handed over.
     *
     * <p>Nothing here runs the video's runnable: the dispatch runs or holds it for a command it
     * acted on, and for the two it could not act on the sheet holds the line and releases the hold
     * when it closes. The one case the wiring resumes by itself is a card closed with no sentence
     * at all (Back, an outside tap, silence, a failure), where nothing was asked.</p>
     */
    private void handOver(@NonNull VoiceSheet sheet, @Nullable String said,
                          @NonNull String language, @NonNull Runnable resume) {
        if (said == null) {
            resume.run();
            return;
        }
        VoiceAsk ask = read(said, language);
        if (ask == null) {
            showAnswer(sheet, VoiceDispatch.Answer.UNMATCHED);
            return;
        }
        VoiceDispatch.Answer answer;
        try {
            answer = dispatch(ask, resume);
        } catch (RuntimeException failure) {
            // A dispatch that falls over must not leave the card silent and the video paused.
            Log.e(TAG, "the voice dispatch failed on a heard sentence", failure);
            showAnswer(sheet, VoiceDispatch.Answer.CANNOT);
            return;
        }
        if (answer == null || answer == VoiceDispatch.Answer.ACTED) {
            return; // it ran the runnable, or kept the video paused on purpose
        }
        showAnswer(sheet, answer);
    }

    /**
     * The sentence as a command, read with the table built from the words he stored for the app's
     * language.
     *
     * <p>The parser's "playing" flag is whether a video is OPEN, not whether it is playing: the
     * sheet pauses the video the moment it opens, so asking the player here would tell the parser
     * there is nothing to control, and "pause" would come back as a search for the word "pause".
     * The answer comes from the dispatch's own {@link CooperVoiceActions#videoOpen(android.content.Context)}, so
     * the parse gate and the dispatch can never disagree about it.</p>
     *
     * <p>Null when the sentence holds no command at all.</p>
     */
    @Nullable
    private VoiceAsk read(@NonNull String said, @NonNull String language) {
        VoiceOverrides stored = VoiceStore.read(mActivity, language);
        VoiceControls controls = VoiceControls.of(language, stored);
        return VoiceWords.of(said, language, CooperVoiceActions.videoOpen(mActivity), controls);
    }

    // ---------------------------------------------------------------------------------
    // The two calls into the pieces this file does not own
    // ---------------------------------------------------------------------------------

    /** The dispatch's verdict on one reading: acted, cannot, or unmatched. */
    @NonNull
    private VoiceDispatch.Answer dispatch(@NonNull VoiceAsk ask, @NonNull Runnable resume) {
        return CooperVoiceActions.answer(mActivity, ask, resume);
    }

    /**
     * The card's own answer to a sentence nobody acted on. The wiring passes the outcome and never
     * the words: mobile_listen_cannot and mobile_listen_unmatched are the sheet's strings, and the
     * sheet keeps the card up and releases the video's hold when it closes.
     */
    private void showAnswer(@NonNull VoiceSheet sheet, @NonNull VoiceDispatch.Answer answer) {
        sheet.answer(answer);
    }

    // ---------------------------------------------------------------------------------
    // Placement
    // ---------------------------------------------------------------------------------

    /**
     * Puts the mic over the lens column: centred on the Search lens, its bottom {@code gap} above
     * the top of whatever holds that column now - or under the top bar's field when Search lives
     * up there - and hidden when there is nothing to sit on.
     */
    private void place() {
        if (!mMic.isAttachedToWindow() || mMic.getWidth() == 0) {
            return;
        }
        if (!anchor()) {
            if (mShown) {
                mShown = false;
                mMic.setVisibility(View.INVISIBLE);
            }
            return;
        }
        View parent = (View) mMic.getParent();
        if (parent == null) {
            return;
        }
        parent.getLocationOnScreen(mParentAt);
        mMic.getLocationOnScreen(mMicAt);

        int x = mAnchor.centerX() - mMic.getWidth() / 2;
        int y = mBelow ? mAnchor.bottom + mGap : mAnchor.top - mGap - mMic.getHeight();
        // Kept on the screen it floats over: the corner bubble sits at the edge already.
        x = Math.max(mParentAt[0] + mMargin,
                Math.min(x, mParentAt[0] + parent.getWidth() - mMargin - mMic.getWidth()));
        y = Math.max(mParentAt[1] + mMargin, y);

        if (mShown && x == mAtX && y == mAtY && mMicAt[0] == mWasX && mMicAt[1] == mWasY) {
            return;
        }
        mMic.setTranslationX(mMic.getTranslationX() + (x - mMicAt[0]));
        mMic.setTranslationY(mMic.getTranslationY() + (y - mMicAt[1]));
        mAtX = x;
        mAtY = y;
        mMic.getLocationOnScreen(mMicAt);
        mWasX = mMicAt[0];
        mWasY = mMicAt[1];
        if (!mShown) {
            mShown = true;
            mMic.setVisibility(View.VISIBLE);
        }
    }

    /**
     * The lens column as it stands, in screen coordinates: the Search bubble, else the bar's Search
     * tab, else the top bar's search field (the mic goes under that one). False when the screen has
     * none of the three.
     */
    private boolean anchor() {
        mBelow = false;
        View column;
        float centre;
        if (mSearchBubble != null && mSearchBubble.getVisibility() == View.VISIBLE) {
            column = mSearchBubble;
            centre = left(mSearchBubble) + column.getWidth() / 2f;
        } else if (mBar.getVisibility() == View.VISIBLE && searchLens() != null) {
            column = mBar;
            centre = left(mBar) + NavLens.centreInBar(searchLens(), mBar);
        } else if (mTopSearch != null && mTopSearch.getVisibility() == View.VISIBLE) {
            // Search lives in the top bar (Settings > Customization): the mic sits under its field,
            // so voice is still one tap away and not silently missing.
            column = mTopSearch;
            centre = left(mTopSearch) + column.getWidth() / 2f;
            mBelow = true;
        } else {
            return false;
        }
        column.getLocationOnScreen(mColumnAt);
        mAnchor.set(Math.round(centre) - 1, mColumnAt[1],
                Math.round(centre) + 1, mColumnAt[1] + column.getHeight());
        // The mini card rides above the bar and covers this corner: the mic goes over it too.
        if (!mBelow && mMiniCard != null && mMiniCard.getVisibility() == View.VISIBLE) {
            mMiniCard.getLocationOnScreen(mCardAt);
            mAnchor.top = Math.min(mAnchor.top, mCardAt[1]);
        }
        return true;
    }

    /** The view's left edge on the screen, translation counted, as the rect above is measured. */
    private float left(View view) {
        view.getLocationOnScreen(mLeftAt);
        return mLeftAt[0];
    }

    /** The bar's Search tab, or null when this bar has none (Search lives in the top bar). */
    @Nullable
    private View searchLens() {
        View lens = mTabs.findViewById(MobileBrowseActivity.SEARCH_ITEM_ID);
        return lens != null && lens.getWidth() > 0 ? lens : null;
    }

    // ---------------------------------------------------------------------------------
    // What the activity hands back
    // ---------------------------------------------------------------------------------

    /**
     * The activity's permission answer. The sheet asks for the microphone itself when the in-app
     * recogniser needs it, so its answer comes here; a result for anything else, or with no sheet
     * open, is left alone.
     */
    public static void permissionResult(@NonNull String[] permissions,
                                        @NonNull int[] grantResults) {
        VoiceMic showing = sShowing == null ? null : sShowing.get();
        if (showing == null || showing.mSheet == null || !asksForMicrophone(permissions)) {
            return;
        }
        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        showing.mSheet.permissionAnswered(granted);
    }

    private static boolean asksForMicrophone(String[] permissions) {
        for (String permission : permissions) {
            if (android.Manifest.permission.RECORD_AUDIO.equals(permission)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The activity's result, for the sheet's phone-voice-input path; true when the sheet took it
     * (it checks its own request code), so the screen's own results are untouched.
     */
    public static boolean activityResult(int requestCode, int resultCode, @Nullable Intent data) {
        return VoiceSheet.onActivityResult(requestCode, resultCode, data);
    }

    /**
     * The video the sheet holds: the app's own player, paused and played the way the player screen's
     * own button does it ({@link PlaybackPresenter#onPauseClicked()} and {@link
     * PlaybackPresenter#onPlayClicked()}), so the card's play state and the sheet can never
     * disagree. {@link #isPlaying()} asks the same player {@link #hold()} pauses.
     */
    private final class AppPlayback implements VoiceSheet.Playback {

        private boolean mHeld;

        @Override
        public boolean isPlaying() {
            return PlaybackPresenter.instance(mActivity).isPlaying();
        }

        @Override
        public boolean hold() {
            if (!isPlaying()) {
                return false;
            }
            PlaybackPresenter.instance(mActivity).onPauseClicked();
            mHeld = true;
            return true;
        }

        @Override
        public void resume() {
            if (!mHeld) {
                return;
            }
            mHeld = false;
            PlaybackPresenter.instance(mActivity).onPlayClicked();
        }
    }
}
