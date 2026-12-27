/*
 * COOPER(voice): the phone's side of the voice commands - one entry of the app's own public
 * surface per command.
 * Modified 2026-12-27 for Cooper.
 */
package banzema.productions.cooper.ui.voice;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;

import banzema.productions.cooper.common.app.models.data.Video;
import banzema.productions.cooper.common.app.models.playback.QueuePlaybackMode;
import banzema.productions.cooper.common.app.models.playback.manager.PlayerConstants;
import banzema.productions.cooper.common.app.models.playback.manager.PlayerUI;
import banzema.productions.cooper.common.app.presenters.PlaybackPresenter;
import banzema.productions.cooper.common.app.presenters.SearchPresenter;
import banzema.productions.cooper.common.app.views.PlaybackView;
import banzema.productions.cooper.common.app.views.ViewManager;
import banzema.productions.cooper.common.misc.VideoDownloads;
import banzema.productions.cooper.common.prefs.PlayerData;
import banzema.productions.cooper.ui.browse.MobileBrowseActivity;
import banzema.productions.cooper.ui.common.ShortsFilter;
import banzema.productions.cooper.ui.notifications.MobileNotificationsActivity;
import banzema.productions.cooper.ui.playback.MiniPlayerBridge;
import banzema.productions.cooper.ui.playback.PlayingReturn;
import banzema.productions.cooper.ui.settings.MobileSettingsActivity;
import khaled.banzema.productions.cooper.R;

/**
 * What a spoken command does on the phone: each one is the same call the app's own control makes.
 *
 * <p>Nothing here reaches past a public entry. Playback goes through the {@link PlaybackView} the
 * presenter already publishes and through {@link PlaybackPresenter}'s own click events (the ones
 * the player's buttons fire), search through {@link SearchPresenter}, downloads through
 * {@link VideoDownloads}, and the pages through the intents their screens already answer.</p>
 *
 * <p>Every method reads the state first, so a sentence states a wish instead of flipping a
 * toggle: "pause" over a paused video changes nothing, "like" on a liked video does not take the
 * like off, "subscribe" on a subscribed channel does not unsubscribe, "shuffle" while already
 * shuffling changes nothing. The player's own guards still apply: a like with no metadata loaded,
 * or without being signed in, says so in the player's voice and changes nothing.</p>
 *
 * <p>COOPER(voice): new for the voice search port. {@link VoiceDispatch} holds the decision; this
 * is the phone's half of it, and {@link #answer} is the one call the sheet's listener makes.</p>
 */
public final class CooperVoiceActions implements VoiceDispatch.Actions {

    private final Context mContext;

    public CooperVoiceActions(Context context) {
        mContext = context;
    }

    /**
     * One spoken sentence, from the sheet's listener to the app's own controls.
     *
     * @param resume lets the video the sheet held go on; passed through to
     *               {@link VoiceDispatch#answer}
     */
    public static VoiceDispatch.Answer answer(Context context, String said, String language, Runnable resume) {
        return new VoiceDispatch(new CooperVoiceActions(context)).answer(said, language, resume);
    }

    /**
     * The same, for a sheet that has already parsed the sentence - with the user's own command
     * words, say - and hands the reading over.
     */
    public static VoiceDispatch.Answer answer(Context context, VoiceAsk ask, Runnable resume) {
        return new VoiceDispatch(new CooperVoiceActions(context)).answer(ask, resume);
    }

    /**
     * Whether there is a video to control, so the parse gate and the dispatch ask one question.
     *
     * <p>This is the question the parser's "playing" flag wants: a video that is open but paused
     * still has its own buttons, and the sheet pauses the video when it opens, so asking the
     * player whether it is <em>playing</em> at that moment would tell the parser there is no video
     * and turn "pause" into a search for the word.</p>
     */
    public static boolean videoOpen(Context context) {
        return isVideoOpen(context);
    }

    // ---------------------------------------------------------------------------------------
    // Playback
    // ---------------------------------------------------------------------------------------

    @Override
    public boolean videoOpen() {
        return isVideoOpen(mContext);
    }

    private static boolean isVideoOpen(Context context) {
        PlaybackPresenter presenter = PlaybackPresenter.instance(context);
        PlaybackView player = presenter.getPlayer();
        if (player == null || presenter.getVideo() == null) {
            return false;
        }
        // A player view outlives its screen (the presenter keeps it after the activity is gone),
        // so ask whether the engine is still there: a closed player has released it.
        return player.isEngineInitialized() || presenter.isRunningInBackground()
                || presenter.isInPipMode() || MiniPlayerBridge.isActive();
    }

    @Override
    public boolean playing() {
        PlaybackView player = player();
        return player != null && player.getPlayWhenReady();
    }

    @Override
    public boolean pause() {
        PlaybackView player = player();
        if (player == null) {
            return false;
        }
        if (!player.getPlayWhenReady()) {
            return true; // already paused: the sentence asked for what is there
        }
        player.setPlayWhenReady(false);
        // The player's own click event, so its controllers see the same pause a button gives them.
        PlaybackPresenter.instance(mContext).onPauseClicked();
        return true;
    }

    @Override
    public boolean resume() {
        PlaybackView player = player();
        if (player == null) {
            return false;
        }
        if (player.getPlayWhenReady()) {
            return true; // already playing
        }
        player.setPlayWhenReady(true);
        PlaybackPresenter.instance(mContext).onPlayClicked();
        return true;
    }

    @Override
    public boolean next() {
        if (player() == null) {
            return false;
        }
        // The player's Next: same handlers, so the queue, the suggestions and Shorts all follow.
        PlaybackPresenter.instance(mContext).onNextClicked();
        return true;
    }

    @Override
    public boolean previous() {
        if (player() == null) {
            return false;
        }
        PlaybackPresenter.instance(mContext).onPreviousClicked();
        return true;
    }

    @Override
    public boolean stop() {
        if (player() == null) {
            return false;
        }
        PlaybackPresenter.instance(mContext).forceFinish();
        return true;
    }

    @Override
    public boolean skip(int seconds) {
        PlaybackView player = player();
        if (player == null) {
            return false;
        }
        long durationMs = player.getDurationMs();
        long targetMs = player.getPositionMs() + seconds * 1_000L;
        if (targetMs < 0) {
            targetMs = 0;
        }
        if (durationMs > 0 && targetMs > durationMs) {
            targetMs = durationMs;
        }
        player.setPositionMs(targetMs);
        return true;
    }

    @Override
    public boolean showPlayer() {
        PlaybackPresenter presenter = PlaybackPresenter.instance(mContext);
        Video playing = presenter.getVideo();
        if (playing == null || player() == null) {
            return false;
        }
        // Pinned in the system PiP window or docked as the mini player: the app's own expand path
        // (a card tap on the playing video) hands the video surface back properly.
        if (PlayingReturn.bringToFront(mContext, playing)) {
            return true;
        }
        ViewManager.instance(mContext).movePlayerToForeground(); // no-op when it is already in front
        return true;
    }

    // ---------------------------------------------------------------------------------------
    // Search
    // ---------------------------------------------------------------------------------------

    @Override
    public void search(String words) {
        SearchPresenter.instance(mContext).startSearch(words);
    }

    @Override
    public void play(String words) {
        SearchPresenter.instance(mContext).startPlay(words);
    }

    // ---------------------------------------------------------------------------------------
    // The video's own buttons
    // ---------------------------------------------------------------------------------------

    @Override
    public boolean download() {
        Video video = PlaybackPresenter.instance(mContext).getVideo();
        if (video == null || !VideoDownloads.canDownload(video)) {
            return false; // a live, upcoming or already-local video has no download to make
        }
        // The downloader reads Settings > Downloads itself (DownloadPicker.present: a preset
        // downloads at once, Ask opens the quality picker), so nothing is assumed here.
        VideoDownloads.request(mContext, video);
        return true;
    }

    @Override
    public boolean subscribe() {
        PlaybackView player = player();
        if (player == null) {
            return false;
        }
        int state = stateOf(R.id.action_subscribe);
        if (!VoiceDispatch.Button.shouldClick(state)) {
            return true; // already subscribed: subscribing again is not unsubscribing
        }
        // The player's Subscribe button, handed the state it is in, so the click subscribes.
        PlaybackPresenter.instance(mContext).onButtonClicked(R.id.action_subscribe, state);
        return true;
    }

    @Override
    public boolean like() {
        PlaybackView player = player();
        if (player == null) {
            return false;
        }
        int state = stateOf(R.id.action_thumbs_up);
        if (!VoiceDispatch.Button.shouldClick(state)) {
            return true; // already liked: saying "like" again must not take the like off
        }
        PlaybackPresenter.instance(mContext).onButtonClicked(R.id.action_thumbs_up, state);
        return true;
    }

    @Override
    public boolean repeat() {
        PlaybackView player = player();
        if (player == null) {
            return false;
        }
        // The repeat button cycles from the mode it is showing, so it is read before it is clicked.
        PlaybackPresenter.instance(mContext).onButtonClicked(R.id.action_repeat, stateOf(R.id.action_repeat));
        return true;
    }

    @Override
    public boolean shuffle() {
        PlaybackView player = player();
        if (player == null) {
            return false;
        }
        PlayerData data = PlayerData.instance(mContext);
        // The player's own read (MobilePlaybackActivity.isShuffling): the stored mode OR a shuffle
        // scoped to the queue that is playing. Without the second half, a playlist shuffle reads
        // as "not shuffling" and a sentence would quietly turn on a shuffle that outlives it.
        if (data.getPlaybackMode() == PlayerConstants.PLAYBACK_MODE_SHUFFLE
                || QueuePlaybackMode.coversQueueOf(PlaybackPresenter.instance(mContext).getVideo())) {
            // Already shuffling, and this is where a spoken command parts from the button: the tap
            // toggles (toggleShuffleMode), a sentence states a wish, so it changes nothing.
            return true;
        }
        // What the repeat picker's Shuffle row does, so the button shows the mode it is playing in.
        data.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_SHUFFLE);
        player.setButtonState(R.id.action_repeat, PlayerConstants.PLAYBACK_MODE_SHUFFLE);
        return true;
    }

    // ---------------------------------------------------------------------------------------
    // Pages
    // ---------------------------------------------------------------------------------------

    @Override
    public boolean openPage(VoiceAsk.Page page) {
        if (page == null) {
            return false;
        }
        switch (page) {
            case DOWNLOADS:
                mContext.startActivity(downloadsIntent());
                return true;
            case SETTINGS:
                mContext.startActivity(MobileSettingsActivity.intent(mContext, null));
                return true;
            case HISTORY:
                mContext.startActivity(MobileNotificationsActivity.historyIntent(mContext));
                return true;
            case SHORTS:
                if (ShortsFilter.off(mContext)) {
                    return false; // Settings > Advanced turned the Shorts tab off: there is no page
                }
                mContext.startActivity(MobileBrowseActivity.tabIntent(mContext, MediaGroup.TYPE_SHORTS));
                return true;
            case LIBRARY:
                mContext.startActivity(MobileBrowseActivity.tabIntent(mContext, MobileBrowseActivity.SECTION_LIBRARY));
                return true;
            case HOME:
                mContext.startActivity(MobileBrowseActivity.tabIntent(mContext, MediaGroup.TYPE_HOME));
                return true;
            case SUBSCRIPTIONS:
                mContext.startActivity(MobileBrowseActivity.tabIntent(mContext, MediaGroup.TYPE_SUBSCRIPTIONS));
                return true;
            default:
                return false;
        }
    }

    /** The Downloads tab, opened the way the download notification opens it. */
    private Intent downloadsIntent() {
        return new Intent(mContext, MobileBrowseActivity.class)
                .setAction(MobileBrowseActivity.ACTION_OPEN_DOWNLOADS)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
    }

    /**
     * The state the player's own button is in, as the phone's tap reads it: a button that is not
     * available right now counts as off, which is what the click handlers expect.
     */
    private int stateOf(int buttonId) {
        PlaybackView player = player();
        if (player == null) {
            return PlayerUI.BUTTON_OFF;
        }
        return VoiceDispatch.Button.clickState(player.getButtonState(buttonId));
    }

    @Nullable
    private PlaybackView player() {
        return PlaybackPresenter.instance(mContext).getPlayer();
    }
}
