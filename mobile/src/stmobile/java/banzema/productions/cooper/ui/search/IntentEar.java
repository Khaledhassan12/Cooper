package banzema.productions.cooper.ui.search;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.speech.RecognizerIntent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.googlecommon.common.locale.LocaleManager;

import java.util.ArrayList;
import java.util.Locale;

import khaled.banzema.productions.cooper.R;

/**
 * COOPER(voice): the ear that uses the phone's own voice input, the way Cooper's search box
 * already does it - {@code RecognizerIntent.ACTION_RECOGNIZE_SPEECH} as an activity, no
 * RECORD_AUDIO permission of our own (the recogniser app owns the microphone), nothing to pay for.
 *
 * <p>Two things it does not have, and {@link SpeechEar} does: words arriving as they are spoken,
 * and a loudness level. So the sheet only falls back to this ear when it cannot listen in-process.</p>
 *
 * <p>The trap this closes: {@code RecognizerIntent} answers with text and no language, and the
 * parser picks its word table from the tag. The tag is therefore the app's own language setting
 * ({@code LocaleManager}), not the phone's default - with the phone in English, an Arabic sentence
 * must still be parsed with the Arabic table.</p>
 */
public final class IntentEar implements VoiceEar {

    private final Activity mActivity;
    private final int mRequestCode;
    private Report mReport;
    private String mLanguage;

    IntentEar(@NonNull Activity activity, int requestCode) {
        mActivity = activity;
        mRequestCode = requestCode;
    }

    /** The language Cooper is set to, as a BCP 47 tag: what the recogniser is asked for and what the parser gets. */
    @NonNull
    public static String appLanguage(@NonNull Context context) {
        try {
            LocaleManager locale = LocaleManager.instance();
            String language = locale.getLanguage();
            String country = locale.getCountry();
            if (language == null || language.isEmpty()) {
                return Locale.getDefault().toLanguageTag();
            }
            return country == null || country.isEmpty() ? language : language + "-" + country;
        } catch (RuntimeException e) {
            // The language manager is not up yet: the phone's own language is the next best answer.
            return Locale.getDefault().toLanguageTag();
        }
    }

    @Override
    public void start(@NonNull Report report) {
        mReport = report;
        mLanguage = appLanguage(mActivity);
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, mLanguage)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, mActivity.getString(R.string.mobile_listen_hint));
        try {
            mActivity.startActivityForResult(intent, mRequestCode);
        } catch (ActivityNotFoundException e) {
            report.onFailed(mActivity.getString(R.string.mobile_listen_no_service));
        }
    }

    /** The recogniser app owns the sentence once it is open: there is nothing to stop here. */
    @Override
    public void stop() {
    }

    @Override
    public void release() {
        mReport = null;
    }

    @Override
    public boolean available() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        return intent.resolveActivity(mActivity.getPackageManager()) != null;
    }

    @NonNull
    @Override
    public String language() {
        return mLanguage != null ? mLanguage : appLanguage(mActivity);
    }

    /** The recogniser app came back: the words, or nothing. */
    void result(int resultCode, @Nullable Intent data) {
        Report report = mReport;
        if (report == null) {
            return;
        }
        ArrayList<String> heard = data == null || resultCode != Activity.RESULT_OK
                ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        String words = heard == null || heard.isEmpty() ? null : heard.get(0);
        if (words == null || words.trim().isEmpty()) {
            report.onNothing();
        } else {
            report.onHeard(words);
        }
    }
}
