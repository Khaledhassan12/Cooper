package banzema.productions.cooper.ui.search;

import androidx.annotation.NonNull;

/**
 * COOPER(voice): where the listening sheet gets its words from.
 *
 * <p>One sentence per {@link #start(Report)}. The sheet never touches the microphone itself, so a
 * test can feed it words, a level and a failure without a device: {@code SpeechEar} is the real
 * one (Android's own recogniser), and a fake is a dozen lines.</p>
 *
 * <p>Ported from 1-play's {@code ui/voice/Listener.kt} (github.com/xskysharma/1-play, GPL-3.0),
 * modified for Cooper: the callbacks are one interface instead of Compose state, and the sheet owns
 * the states (1-play's Listener owned them).</p>
 */
public interface VoiceEar {

    /** Starts listening. Called again to try again; the previous sentence is dropped. */
    void start(@NonNull Report report);

    /** The person says they are done: take what was heard so far and answer. */
    void stop();

    /** Lets the microphone and the recogniser go. Nothing arrives after this. */
    void release();

    /** False when this phone has no speech service at all. */
    boolean available();

    /** The language the sentence is heard in, as a BCP 47 tag ("ar-EG"), for the parser. */
    @NonNull
    String language();

    /** What the ear tells the sheet. Every call is on the main thread. */
    interface Report {
        /** Loudness, 0 quiet to 1 loud, for the bars. */
        void onLevel(float level);

        /** The words so far, as they arrive. */
        void onWords(@NonNull String words);

        /** The sentence, finished. */
        void onHeard(@NonNull String words);

        /** Nothing was heard before the sentence ended. */
        void onNothing();

        /** The recogniser could not go on; {@code reason} is for the person to read. */
        void onFailed(@NonNull String reason);
    }
}
