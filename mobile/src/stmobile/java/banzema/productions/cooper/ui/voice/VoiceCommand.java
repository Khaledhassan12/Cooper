/*
 * Ported from 1-play (https://github.com/xskysharma/1-play),
 * app/src/main/java/com/streamtube/app/ui/voice/VoiceWords.kt, Copyright (C) Aakash Sharma,
 * licensed under the GNU GPL v3. Modified for Cooper: Java instead of Kotlin, and the command set
 * grew from nine to fifteen so the words for a video's own buttons count as well.
 */
package banzema.productions.cooper.ui.voice;

/**
 * What someone asked for by voice.
 *
 * <p>The words that act on a video ({@link #PAUSE}, {@link #RESUME}, {@link #NEXT},
 * {@link #PREVIOUS}, {@link #STOP}, {@link #SKIP}, {@link #SUBSCRIBE}, {@link #LIKE},
 * {@link #DOWNLOAD}, {@link #SHOW_PLAYER}, {@link #REPEAT}, {@link #SHUFFLE}) only count while
 * something plays: with nothing playing "next" is a search like any other. That is 1-play's rule
 * and the reason "pause" said over a silent screen comes back as a search. {@link #SEARCH},
 * {@link #PLAY} and {@link #OPEN} work at any time.</p>
 */
public enum VoiceCommand {
    /** Find the words and show the results. */
    SEARCH,
    /** Find the words and play the first video that comes back. */
    PLAY,
    /** Go to a page of the app. */
    OPEN,
    /** Move inside the video by seconds; negative goes back. */
    SKIP,
    PAUSE,
    RESUME,
    NEXT,
    PREVIOUS,
    STOP,
    /** Subscribe to the channel of the video playing. */
    SUBSCRIBE,
    /** Like the video playing. */
    LIKE,
    /** Save the video playing for offline: the quality picker opens, as it does from the menu. */
    DOWNLOAD,
    /** Bring the video playing back over the whole screen. */
    SHOW_PLAYER,
    /** Cycle the repeat mode of the queue. */
    REPEAT,
    /** Shuffle the queue. */
    SHUFFLE
}
