/*
 * COOPER(voice): new for the voice search port. The stored words as text, so the settings screen
 * can keep them in a preference without this package ever touching Android.
 */
package banzema.productions.cooper.ui.voice;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes and reads the user's words as text.
 *
 * <p>One line per command the user changed, with the words of ours they took away marked
 * {@code -} and their own marked {@code +}:</p>
 *
 * <pre>
 * cooper-voice-words v1
 * language=ar-EG
 * subscribe=-اشترك,+اشتركلي
 * pause=
 * </pre>
 *
 * <p>Reading is forgiving on purpose. A line that is not a row, a command this build no longer
 * has, a word with nothing in it: all ignored. A version this build does not know, a missing
 * header, or anything else unexpected gives back no words at all rather than throwing, because a
 * preference that cannot be read must not be able to break the sheet.</p>
 */
public final class VoiceOverridesCodec {

    /** Bump when the shape changes; a version this build does not know is not read. */
    public static final int SCHEMA_VERSION = 1;

    /** The first line of every stored table. */
    public static final String HEADER = "cooper-voice-words v" + SCHEMA_VERSION;

    private static final String LANGUAGE = "language=";

    private VoiceOverridesCodec() {
    }

    /** The words as text, ready for a preference. */
    public static String encode(VoiceOverrides overrides) {
        StringBuilder out = new StringBuilder(HEADER).append('\n');
        if (overrides == null) {
            return out.toString();
        }
        if (overrides.language() != null) {
            out.append(LANGUAGE).append(overrides.language()).append('\n');
        }
        for (VoiceCommand command : VoiceCommand.values()) {
            if (!overrides.has(command)) {
                continue;
            }
            VoiceOverrides.Row row = overrides.row(command);
            out.append(command.name()).append('=');
            boolean first = true;
            for (String word : row.getRemoved()) {
                out.append(first ? "" : ",").append('-').append(clean(word));
                first = false;
            }
            for (String word : row.getWords()) {
                out.append(first ? "" : ",").append('+').append(clean(word));
                first = false;
            }
            out.append('\n');
        }
        return out.toString();
    }

    /**
     * The words back, for the table of {@code language}.
     *
     * <p>The text says which table it came from. A table that came from the other language is
     * not read here: the result is no words for this language, so the words of one language can
     * never leak into the other.</p>
     */
    public static VoiceOverrides decode(String stored, String language) {
        try {
            return parse(stored, language);
        } catch (RuntimeException e) {
            return VoiceOverrides.none(language);
        }
    }

    private static VoiceOverrides parse(String stored, String language) {
        if (stored == null) {
            return VoiceOverrides.none(language);
        }
        String[] lines = stored.split("\n");
        if (lines.length == 0 || !HEADER.equals(lines[0].trim())) {
            return VoiceOverrides.none(language);
        }
        Map<VoiceCommand, VoiceOverrides.Row> rows = new EnumMap<VoiceCommand, VoiceOverrides.Row>(VoiceCommand.class);
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.toLowerCase(Locale.ROOT).startsWith(LANGUAGE)) {
                String written = line.substring(LANGUAGE.length()).trim();
                if (!written.isEmpty() && !sameTable(written, language)) {
                    return VoiceOverrides.none(language);
                }
                continue;
            }
            int split = line.indexOf('=');
            if (split <= 0) {
                continue;
            }
            VoiceCommand command = command(line.substring(0, split).trim());
            if (command == null) {
                continue;
            }
            rows.put(command, row(line.substring(split + 1)));
        }
        return VoiceOverrides.of(language, rows);
    }

    /** Whether two language tags are read with the same words; see {@link VoiceWords#of}. */
    private static boolean sameTable(String one, String other) {
        return VoiceWords.isArabic(one) == VoiceWords.isArabic(other);
    }

    private static VoiceOverrides.Row row(String value) {
        List<String> removed = new ArrayList<String>();
        List<String> words = new ArrayList<String>();
        for (String token : value.split(",")) {
            String item = token.trim();
            if (item.isEmpty()) {
                continue;
            }
            char mark = item.charAt(0);
            if (mark == '-' || mark == '+') {
                String word = item.substring(1).trim();
                if (word.isEmpty()) {
                    continue;
                }
                (mark == '-' ? removed : words).add(word);
            } else {
                // An older or hand-written row without a mark: read as one of the user's words.
                words.add(item);
            }
        }
        return VoiceOverrides.Row.of(removed, words);
    }

    private static VoiceCommand command(String name) {
        if (name.isEmpty()) {
            return null;
        }
        try {
            return VoiceCommand.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** A word cannot carry the marks this format uses, so they become spaces. */
    private static String clean(String word) {
        StringBuilder out = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            out.append(c == '\n' || c == '\r' || c == ',' ? ' ' : c);
        }
        return out.toString().trim();
    }
}
