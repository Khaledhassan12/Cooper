package banzema.productions.cooper.ui.search;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Locale;

/**
 * COOPER(voice): the real ear, Android's own speech recogniser.
 *
 * <p>Ported from 1-play's {@code ui/voice/Listener.kt} (github.com/xskysharma/1-play, GPL-3.0),
 * modified for Cooper: the states moved to the sheet, so this class only reports what it hears.</p>
 *
 * <p>On Android 13 and later the on-device recogniser is preferred (no audio leaves the phone);
 * when it has no model for the language it falls back to the usual service once, inside the first
 * few seconds, which is 1-play's rule for a device whose model lacks the language.</p>
 */
public final class SpeechEar implements VoiceEar {

    private final Context mContext;
    private SpeechRecognizer mRecognizer;
    private Report mReport;
    private boolean mOnDevice;
    private long mStartedAt;

    public SpeechEar(@NonNull Context context) {
        mContext = context.getApplicationContext();
    }

    /** False when the phone has no speech service at all (Android 11+ needs the manifest queries). */
    public static boolean available(@NonNull Context context) {
        return SpeechRecognizer.isRecognitionAvailable(context);
    }

    @Override
    public void start(@NonNull Report report) {
        release();
        mReport = report;
        mStartedAt = android.os.SystemClock.elapsedRealtime();
        mOnDevice = Build.VERSION.SDK_INT >= 33 && onDeviceAvailable();
        SpeechRecognizer recognizer = null;
        try {
            recognizer = mOnDevice && Build.VERSION.SDK_INT >= 31
                    ? SpeechRecognizer.createOnDeviceSpeechRecognizer(mContext)
                    : SpeechRecognizer.createSpeechRecognizer(mContext);
        } catch (RuntimeException ignored) {
            // Below: the sheet is told there is nothing to listen with.
        }
        if (recognizer == null) {
            fail(mContext.getString(khaled.banzema.productions.cooper.R.string.mobile_listen_no_service));
            return;
        }
        mRecognizer = recognizer;
        recognizer.setRecognitionListener(new Ears(recognizer));
        try {
            recognizer.startListening(request());
        } catch (RuntimeException e) {
            fail(mContext.getString(khaled.banzema.productions.cooper.R.string.mobile_listen_no_service));
        }
    }

    private boolean onDeviceAvailable() {
        try {
            return SpeechRecognizer.isOnDeviceRecognitionAvailable(mContext);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private Intent request() {
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language())
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, mContext.getPackageName());
    }

    @Override
    public boolean available() {
        return available(mContext);
    }

    /** The same source as {@link IntentEar}: the app's own language, so both ears parse alike. */
    @NonNull
    @Override
    public String language() {
        return IntentEar.appLanguage(mContext);
    }

    @Override
    public void stop() {
        if (mRecognizer != null) {
            try {
                mRecognizer.stopListening();
            } catch (RuntimeException ignored) {
                // It has already ended.
            }
        }
    }

    @Override
    public void release() {
        SpeechRecognizer recognizer = mRecognizer;
        mRecognizer = null;
        if (recognizer != null) {
            try {
                recognizer.cancel();
            } catch (RuntimeException ignored) {
                // Nothing to cancel.
            }
            try {
                recognizer.destroy();
            } catch (RuntimeException ignored) {
                // Already gone.
            }
        }
    }

    private void fail(String reason) {
        release();
        Report report = mReport;
        if (report != null) {
            report.onFailed(reason);
        }
    }

    private final class Ears implements RecognitionListener {
        private final SpeechRecognizer mMine;

        Ears(SpeechRecognizer mine) {
            mMine = mine;
        }

        /** Calls of a recogniser that was let go of may still arrive. */
        private boolean current() {
            return mRecognizer == mMine;
        }

        @Override
        public void onReadyForSpeech(Bundle params) {
        }

        @Override
        public void onBeginningOfSpeech() {
        }

        @Override
        public void onRmsChanged(float rmsdB) {
            if (current() && mReport != null) {
                mReport.onLevel(Math.max(0f, Math.min(1f, (rmsdB + 2f) / 12f)));
            }
        }

        @Override
        public void onBufferReceived(byte[] buffer) {
        }

        @Override
        public void onEndOfSpeech() {
            if (current() && mReport != null) {
                mReport.onLevel(0f);
            }
        }

        @Override
        public void onPartialResults(Bundle partialResults) {
            String words = first(partialResults);
            if (current() && words != null && mReport != null) {
                mReport.onWords(words);
            }
        }

        @Override
        public void onEvent(int eventType, Bundle params) {
        }

        @Override
        public void onResults(Bundle results) {
            if (!current()) {
                return;
            }
            String words = first(results);
            release();
            if (mReport == null) {
                return;
            }
            if (words == null) {
                mReport.onNothing();
            } else {
                mReport.onHeard(words);
            }
        }

        @Override
        public void onError(int error) {
            if (!current()) {
                return;
            }
            boolean nothing = error == SpeechRecognizer.ERROR_NO_MATCH
                    || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
            // The device's own model may lack this language: then the usual service is asked, once.
            if (mOnDevice && !nothing
                    && android.os.SystemClock.elapsedRealtime() - mStartedAt < 4_000) {
                start(mReport);
                return;
            }
            release();
            if (mReport == null) {
                return;
            }
            if (nothing) {
                mReport.onNothing();
            } else {
                mReport.onFailed(message(error));
            }
        }

        @Nullable
        private String first(@Nullable Bundle bundle) {
            if (bundle == null) {
                return null;
            }
            ArrayList<String> heard = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (heard == null || heard.isEmpty()) {
                return null;
            }
            String words = heard.get(0);
            return words == null || words.trim().isEmpty() ? null : words;
        }
    }

    private String message(int error) {
        int id;
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO:
                id = khaled.banzema.productions.cooper.R.string.mobile_listen_mic_busy;
                break;
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                id = khaled.banzema.productions.cooper.R.string.mobile_listen_no_network;
                break;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                id = khaled.banzema.productions.cooper.R.string.mobile_listen_mic_refused;
                break;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                id = khaled.banzema.productions.cooper.R.string.mobile_listen_busy;
                break;
            default:
                id = khaled.banzema.productions.cooper.R.string.mobile_listen_stopped;
                break;
        }
        return mContext.getString(id);
    }
}
