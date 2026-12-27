/*
 * COOPER(voice): new for the voice search port. The words the parser reads with: the built-in
 * ones, changed by the ones the user stored. Built once per recognition, never edited.
 */
package banzema.productions.cooper.ui.voice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The words that count, per command, for one language.
 *
 * <p>Built once for a recognition and handed to {@link VoiceWords#of(String, String, boolean,
 * VoiceControls)}, so the parser reads a table instead of the static one it was born with. Two
 * ways in: {@link #defaults(String)} is exactly the built-in words, and {@link #of(String,
 * VoiceOverrides)} starts from those and applies only the commands the user changed.</p>
 *
 * <p>The built-in words are never copied into storage: this class reads them from the parser
 * every time it is built, so a command this build adds works for someone whose stored table
 * predates it, and a word we change here reaches them too.</p>
 *
 * <p>A word that another command already answers to is not taken. It is reported in {@link
 * #collisions()} and the command that had it keeps it, because silently moving a word from Pause
 * to Like would break a command the user never touched.</p>
 */
public final class VoiceControls {

    /** A word the user wanted for one command that another command already answers to. */
    public static final class Collision {

        private final VoiceCommand wanted;
        private final String word;
        private final VoiceCommand claimed;

        private Collision(VoiceCommand wanted, String word, VoiceCommand claimed) {
            this.wanted = wanted;
            this.word = word;
            this.claimed = claimed;
        }

        /** The command the user was giving the word to. */
        public VoiceCommand getWanted() {
            return wanted;
        }

        /** The word as they gave it. */
        public String getWord() {
            return word;
        }

        /** The command that already answers to it, and keeps it. */
        public VoiceCommand getClaimed() {
            return claimed;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Collision)) {
                return false;
            }
            Collision that = (Collision) other;
            return wanted == that.wanted && claimed == that.claimed && word.equals(that.word);
        }

        @Override
        public int hashCode() {
            return (wanted.hashCode() * 31 + claimed.hashCode()) * 31 + word.hashCode();
        }

        @Override
        public String toString() {
            return "\"" + word + "\" already means " + claimed + ", so it was not given to " + wanted;
        }
    }

    private final String language;
    private final Map<VoiceCommand, List<String>> words;
    private final Map<String, VoiceCommand> byWord;
    private final List<Collision> collisions;

    private VoiceControls(String language, Map<VoiceCommand, List<String>> words,
            Map<String, VoiceCommand> byWord, List<Collision> collisions) {
        this.language = language;
        this.words = words;
        this.byWord = byWord;
        this.collisions = collisions;
    }

    /** The built-in words, exactly as the parser has them. */
    public static VoiceControls defaults(String language) {
        return of(language, VoiceOverrides.none(language));
    }

    /** The built-in words, with the commands the user changed replaced by their own. */
    public static VoiceControls of(String language, VoiceOverrides stored) {
        Map<VoiceCommand, List<String>> builtIn = VoiceWords.builtIn(language);
        Map<VoiceCommand, List<String>> matching = new LinkedHashMap<VoiceCommand, List<String>>();
        for (VoiceCommand command : VoiceCommand.values()) {
            List<String> words = new ArrayList<String>();
            for (String word : builtIn.get(command)) {
                words.add(VoiceWords.normalise(word, language));
            }
            matching.put(command, words);
        }
        VoiceOverrides overrides = stored == null ? VoiceOverrides.none(language) : stored;
        boolean changed = sameTable(overrides.language(), language);

        // First every row lets go of the words of ours it took away, across the whole table, and
        // only then does any row add one. A word freed by one row is therefore free for every
        // other row whatever order they come in: a user who empties a row and gives its word to
        // another command is never told the word belongs to a command that has no words left.
        Set<String> withheld = new HashSet<String>();
        if (changed) {
            for (VoiceCommand command : VoiceCommand.values()) {
                VoiceOverrides.Row row = overrides.row(command);
                if (row == null) {
                    continue;
                }
                for (String word : row.getRemoved()) {
                    String normal = VoiceWords.normalise(word, language);
                    // Only the words of this command's own row are its to take away.
                    if (matching.get(command).contains(normal)) {
                        withheld.add(normal);
                    }
                }
            }
        }
        Map<VoiceCommand, List<String>> words = new LinkedHashMap<VoiceCommand, List<String>>();
        Map<String, VoiceCommand> byWord = new LinkedHashMap<String, VoiceCommand>();
        for (VoiceCommand command : VoiceCommand.values()) {
            List<String> mine = new ArrayList<String>();
            for (String word : matching.get(command)) {
                if (withheld.contains(word)) {
                    continue;
                }
                mine.add(word);
                byWord.put(word, command);
            }
            words.put(command, mine);
        }

        // Then their own words, in the order they gave them.
        List<Collision> collisions = new ArrayList<Collision>();
        if (changed) {
            for (VoiceCommand command : VoiceCommand.values()) {
                VoiceOverrides.Row row = overrides.row(command);
                if (row == null) {
                    continue;
                }
                List<String> mine = words.get(command);
                // A word we already read for this command, or one of theirs given twice, is one
                // word: the table it goes into is a set of words, not a list of attempts.
                Set<String> seen = new HashSet<String>(mine);
                for (String typed : row.getWords()) {
                    String word = VoiceWords.normalise(typed, language);
                    if (word.isEmpty()) {
                        continue;
                    }
                    VoiceCommand owner = byWord.get(word);
                    if (owner != null && owner != command) {
                        collisions.add(new Collision(command, typed.trim(), owner));
                        continue;
                    }
                    if (!seen.add(word)) {
                        // The same word given twice, spelled two ways, is one word.
                        continue;
                    }
                    mine.add(word);
                    byWord.put(word, command);
                }
            }
        }
        Map<VoiceCommand, List<String>> frozen = new LinkedHashMap<VoiceCommand, List<String>>();
        for (Map.Entry<VoiceCommand, List<String>> row : words.entrySet()) {
            frozen.put(row.getKey(), Collections.unmodifiableList(row.getValue()));
        }
        return new VoiceControls(language, Collections.unmodifiableMap(frozen),
                Collections.unmodifiableMap(byWord), Collections.unmodifiableList(collisions));
    }

    /** The language these words belong to; a reading in the other language ignores them. */
    public String language() {
        return language;
    }

    /** The words that count for this command, in the order they are read. */
    public List<String> words(VoiceCommand command) {
        List<String> mine = words.get(command);
        return mine == null ? Collections.<String>emptyList() : mine;
    }

    /** The command a phrase answers to, or null when no command does. */
    public VoiceCommand commandFor(String phrase) {
        return byWord.get(VoiceWords.normalise(phrase, language));
    }

    /** The words the user gave that another command already had, in the order they were given. */
    public List<Collision> collisions() {
        return collisions;
    }

    /**
     * What a phrase reads as, in words a settings screen can show: "you said this, it means
     * that".
     *
     * <p>It is the reading the sheet would get, so a command's own words only count while
     * something plays: pass {@code true} to try a word for a video's button.</p>
     */
    public String describe(String said, boolean playing) {
        VoiceAsk ask = VoiceWords.of(said, language, playing, this);
        if (ask == null) {
            return "Nothing was said.";
        }
        return "\"" + said.trim() + "\" reads as " + phrase(ask);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof VoiceControls)) {
            return false;
        }
        VoiceControls that = (VoiceControls) other;
        return (language == null ? that.language == null : language.equals(that.language))
                && words.equals(that.words)
                && collisions.equals(that.collisions);
    }

    @Override
    public int hashCode() {
        return (31 * (language == null ? 0 : language.hashCode()) + words.hashCode()) * 31
                + collisions.hashCode();
    }

    @Override
    public String toString() {
        return "VoiceControls(" + language + ")" + words + (collisions.isEmpty() ? "" : " " + collisions);
    }

    /** The reading, written the way the sheet says it. */
    private static String phrase(VoiceAsk ask) {
        switch (ask.getCommand()) {
            case SEARCH:
                return "Search for \"" + ask.getWords() + "\"";
            case PLAY:
                return "Play \"" + ask.getWords() + "\"";
            case OPEN:
                return "Open " + title(ask.getPage().name());
            case SKIP:
                int seconds = ask.getSeconds();
                int size = Math.abs(seconds);
                return "Skip " + size + (size == 1 ? " second " : " seconds ")
                        + (seconds < 0 ? "back" : "forward");
            default:
                return title(ask.getCommand().name());
        }
    }

    /** PAUSE reads as "Pause", SHOW_PLAYER as "Show player", DOWNLOADS as "Downloads". */
    private static String title(String name) {
        StringBuilder out = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '_') {
                out.append(' ');
            } else if (out.length() == 0) {
                out.append(Character.toUpperCase(c));
            } else {
                out.append(Character.toLowerCase(c));
            }
        }
        return out.toString();
    }

    private static boolean sameTable(String one, String other) {
        return VoiceWords.isArabic(one) == VoiceWords.isArabic(other);
    }
}
