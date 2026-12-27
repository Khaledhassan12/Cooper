/*
 * COOPER(voice): the one place the user's voice words are kept. Added with the voice words
 * screen, which reads and writes them through this class and keeps no key of its own.
 */
package banzema.productions.cooper.ui.voice;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * The words the user changed, kept in one preference for the whole app.
 *
 * <p>One file, {@code cooper_voice_words_preferences}, one key, {@code table}, holding
 * {@link VoiceOverridesCodec}'s text. {@link #read(Context, String)} gives back the table for a
 * language and {@link #write(Context, VoiceOverrides)} keeps one; {@code null} clears the key.
 * Every caller goes through here - the settings page and anything else that reads the words - so
 * there is one copy of the stored words in the app and a reset that is written is a reset that
 * survives a restart.</p>
 *
 * <p><b>Two tables in one key.</b> The codec's text names the language it belongs to, and the
 * screen edits two tables (English and Arabic), so the key holds one codec document per language
 * the user has changed, separated by {@link #BETWEEN}. Reading a language takes its own document
 * and leaves the other alone: writing Arabic can never drop the English words, and the codec still
 * refuses to read one language's document as the other. A single document on its own is read the
 * same way, so text written before this class existed is not lost.</p>
 *
 * <p><b>What it was called before.</b> The settings page first wrote
 * {@code cooper_voice_preferences} with a key per language. {@link #read} moves those words here
 * the first time anything asks, and then removes the old keys, so words someone already changed
 * are still his after the move.</p>
 */
public final class VoiceStore {

    /**
     * The preference file, and the only key in it.
     *
     * <p>The name ends in {@code _preferences.xml} on purpose: {@code Utils.BACKUP_PREFS} carries
     * every preference whose name ends that way, so the words ride along with the rest of the
     * app's settings without a line of new backup code.</p>
     */
    public static final String FILE = "cooper_voice_words_preferences";
    public static final String KEY = "table";

    /** Between two codec documents in the one key. A codec document has no line like it. */
    static final String BETWEEN = "-- and --";

    /** Where the settings page kept the words before this class: one key per language. */
    static final String LEGACY_FILE = "cooper_voice_preferences";
    static final String LEGACY_ENGLISH = "words_en";
    static final String LEGACY_ARABIC = "words_ar";

    private static final String LANGUAGE = "language=";

    private VoiceStore() {
    }

    /** The words stored for {@code language}; the built-in words when nothing is stored for it. */
    public static VoiceOverrides read(Context context, String language) {
        migrate(context);
        return VoiceOverridesCodec.decode(documentFor(prefs(context).getString(KEY, null), language), language);
    }

    /**
     * Keeps {@code overrides}, replacing the table of its own language; {@code null} clears the key.
     *
     * <p>It moves the old preference first, exactly as {@link #read} does: a write that arrives
     * before any read - another screen, a worker, a test - must not land on top of words that were
     * still waiting to be moved, so the order of two calls cannot decide whether his words
     * survive. The move itself writes through {@link #writeNow}, because going through this method
     * would be the two of them calling each other.</p>
     */
    public static void write(Context context, VoiceOverrides overrides) {
        migrate(context);
        writeNow(context, overrides);
    }

    private static void writeNow(Context context, VoiceOverrides overrides) {
        SharedPreferences prefs = prefs(context);
        if (overrides == null) {
            prefs.edit().remove(KEY).apply();
            return;
        }
        String text = VoiceOverridesCodec.encode(overrides);
        prefs.edit().putString(KEY, withDocument(prefs.getString(KEY, null), text, overrides.language())).apply();
    }

    /** The file as it lands on disk, which is the name a backup would have to know. */
    public static String xmlFile() {
        return FILE + ".xml";
    }

    // ---------------------------------------------------------------------------------------------
    // The one key, and the documents in it
    // ---------------------------------------------------------------------------------------------

    /** The codec document in {@code stored} that belongs to {@code language}, or null. */
    private static String documentFor(String stored, String language) {
        for (String document : documents(stored)) {
            String written = languageOf(document);
            if (written != null && VoiceWords.isArabic(written) == VoiceWords.isArabic(language)) {
                return document;
            }
        }
        return null;
    }

    /** {@code stored} with the document of {@code language} replaced by {@code text}. */
    private static String withDocument(String stored, String text, String language) {
        List<String> kept = new ArrayList<String>();
        for (String document : documents(stored)) {
            String written = languageOf(document);
            if (written == null || VoiceWords.isArabic(written) != VoiceWords.isArabic(language)) {
                kept.add(document);
            }
        }
        kept.add(text);
        StringBuilder out = new StringBuilder();
        for (String document : kept) {
            if (out.length() > 0) {
                out.append('\n').append(BETWEEN).append('\n');
            }
            out.append(document);
        }
        return out.toString();
    }

    /** The documents in {@code stored}: one, unless both languages have words. */
    private static List<String> documents(String stored) {
        List<String> out = new ArrayList<String>();
        if (stored == null || stored.trim().isEmpty()) {
            return out;
        }
        for (String part : stored.split("\n" + BETWEEN + "\n")) {
            if (!part.trim().isEmpty()) {
                out.add(part);
            }
        }
        return out;
    }

    /** The language a codec document names, or null when it names none. */
    private static String languageOf(String document) {
        for (String line : document.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(LANGUAGE)) {
                return trimmed.substring(LANGUAGE.length()).trim();
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------
    // The words the settings page wrote before this class existed
    // ---------------------------------------------------------------------------------------------

    /**
     * Moves the words of the old preference into this one, once.
     *
     * <p>It runs only while the key is empty, so it can never overwrite words the user has changed
     * since; the old keys go after the move, so it cannot run twice. A phone that never had the
     * old file does nothing at all. {@link #read} and {@link #write} both call it, so neither has
     * to arrive first.</p>
     */
    static void migrate(Context context) {
        SharedPreferences prefs = prefs(context);
        if (prefs.contains(KEY)) {
            return;
        }
        SharedPreferences legacy = context.getSharedPreferences(LEGACY_FILE, Context.MODE_PRIVATE);
        boolean moved = false;
        for (String[] pair : new String[][] {
                {LEGACY_ENGLISH, VoiceWordsEditor.ENGLISH},
                {LEGACY_ARABIC, VoiceWordsEditor.ARABIC}}) {
            String text = legacy.getString(pair[0], null);
            if (text == null) {
                continue;
            }
            VoiceOverrides words = VoiceOverridesCodec.decode(text, pair[1]);
            if (words.size() > 0) {
                writeNow(context, words);
                moved = true;
            }
        }
        if (moved || legacy.getAll().isEmpty()) {
            legacy.edit().clear().apply();
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
